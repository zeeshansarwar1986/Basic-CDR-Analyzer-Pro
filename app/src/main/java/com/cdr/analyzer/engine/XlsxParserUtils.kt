package com.cdr.analyzer.engine

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Pure-Kotlin offline OOXML (.xlsx) reader.
 * Zero heavy Apache POI dependency — works on Android & JVM unit tests identically.
 * Properly handles:
 *  - xl/sharedStrings.xml (shared string table)
 *  - inline strings (<is><t>)
 *  - sparse cell references (e.g. A2, B2, E2, G2 skipping blank F2)
 *  - CSV-safe serialization of each row so originalRawRecord stays intact
 */
object XlsxParserUtils {

    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

    fun isXlsxBytes(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 4) return false
        return headerBytes[0] == ZIP_MAGIC[0] &&
            headerBytes[1] == ZIP_MAGIC[1] &&
            headerBytes[2] == ZIP_MAGIC[2] &&
            headerBytes[3] == ZIP_MAGIC[3]
    }

    fun isXlsxFileName(fileName: String): Boolean =
        fileName.lowercase().endsWith(".xlsx")

    /** Legacy binary OLE2 Excel (.xls) magic bytes */
    fun isLegacyXlsBytes(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 4) return false
        return headerBytes[0] == 0xD0.toByte() &&
            headerBytes[1] == 0xCF.toByte() &&
            headerBytes[2] == 0x11.toByte() &&
            headerBytes[3] == 0xE0.toByte()
    }

    /**
     * Reads the first worksheet from an .xlsx InputStream and returns
     * pairs of (1-based Excel row number, ordered cell values preserving blank sparse columns).
     * Pass maxRows = 35 for fast preview/inspection, or Int.MAX_VALUE for full import.
     */
    fun readFirstSheetRows(input: InputStream, maxRows: Int = Int.MAX_VALUE): List<Pair<Int, List<String>>> {
        var sharedStringsXml: ByteArray? = null
        var firstSheetXml: ByteArray? = null
        var preferredSheetXml: ByteArray? = null

        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                when {
                    name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                        sharedStringsXml = zip.readBytes()
                    }
                    name.equals("xl/worksheets/sheet1.xml", ignoreCase = true) -> {
                        preferredSheetXml = zip.readBytes()
                    }
                    name.startsWith("xl/worksheets/sheet", ignoreCase = true) && name.endsWith(".xml", ignoreCase = true) -> {
                        if (firstSheetXml == null) firstSheetXml = zip.readBytes()
                    }
                }
                zip.closeEntry()
            }
        }

        val sheetBytes = preferredSheetXml ?: firstSheetXml
            ?: throw IllegalArgumentException("No worksheet found inside Excel (.xlsx) file.")

        val sharedStrings = sharedStringsXml?.let { parseSharedStrings(it) } ?: emptyList()
        return parseWorksheetRows(sheetBytes, sharedStrings, maxRows)
    }

    /** Formats a row of cell values as an RFC-4180 CSV line so downstream engines stay unified. */
    fun rowToCsvLine(cells: List<String>): String =
        cells.joinToString(",") { cell ->
            val clean = cell.replace("\r", " ").replace("\n", " ")
            if (clean.contains(',') || clean.contains('"')) {
                "\"${clean.replace("\"", "\"\"")}\""
            } else clean
        }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val siNodes = doc.getElementsByTagName("si")
        val list = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val si = siNodes.item(i) as? Element ?: continue
            val tNodes = si.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent ?: "")
            }
            list.add(sb.toString())
        }
        return list
    }

    private fun parseWorksheetRows(
        xmlBytes: ByteArray,
        sharedStrings: List<String>,
        maxRows: Int
    ): List<Pair<Int, List<String>>> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val rowNodes = doc.getElementsByTagName("row")
        val result = ArrayList<Pair<Int, List<String>>>()
        var headerColCount = 0

        for (i in 0 until rowNodes.length) {
            if (result.size >= maxRows) break
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val rowNum = rowEl.getAttribute("r").toIntOrNull() ?: (i + 1)
            val cellNodes = rowEl.getElementsByTagName("c")
            val cellMap = HashMap<Int, String>(cellNodes.length)
            var maxColIdx = -1

            for (j in 0 until cellNodes.length) {
                val cEl = cellNodes.item(j) as? Element ?: continue
                val ref = cEl.getAttribute("r")
                val colIdx = columnRefToIndex(ref).takeIf { it >= 0 } ?: j
                val cellType = cEl.getAttribute("t")

                val value = when (cellType) {
                    "s" -> {
                        val idx = cEl.getElementsByTagName("v").item(0)?.textContent?.trim()?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "inlineStr" -> {
                        val tNodes = cEl.getElementsByTagName("t")
                        val sb = StringBuilder()
                        for (k in 0 until tNodes.length) sb.append(tNodes.item(k).textContent ?: "")
                        sb.toString()
                    }
                    "b" -> if (cEl.getElementsByTagName("v").item(0)?.textContent?.trim() == "1") "TRUE" else "FALSE"
                    else -> {
                        cEl.getElementsByTagName("v").item(0)?.textContent?.trim() ?: ""
                    }
                }
                cellMap[colIdx] = value
                if (colIdx > maxColIdx) maxColIdx = colIdx
            }

            if (cellMap.values.none { it.isNotBlank() }) continue
            val totalCols = maxOf(maxColIdx + 1, headerColCount)
            if (result.isEmpty()) headerColCount = totalCols

            val ordered = MutableList(totalCols) { col -> cellMap[col] ?: "" }
            result.add(rowNum to ordered)
        }
        return result
    }

    /** Converts Excel cell ref like "AA12" -> 0-based column index 26. */
    fun columnRefToIndex(ref: String): Int {
        if (ref.isBlank()) return -1
        var result = 0
        var foundLetter = false
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                foundLetter = true
                result = result * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                foundLetter = true
                result = result * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return if (foundLetter) result - 1 else -1
    }
}
