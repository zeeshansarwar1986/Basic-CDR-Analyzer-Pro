package com.cdr.analyzer.engine

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/**
 * Low-memory streaming pure-Kotlin OOXML (.xlsx) reader using SAXParser.
 * Works identically on Android (all API 26+) and JVM unit tests with zero OOM risk from DOM trees.
 * Handles:
 *  - xl/sharedStrings.xml (shared string table)
 *  - inline strings (<is><t>)
 *  - sparse cell references (e.g. A2, B2, E2, G2 skipping blank F2)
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

    fun isLegacyXlsBytes(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 4) return false
        return headerBytes[0] == 0xD0.toByte() &&
            headerBytes[1] == 0xCF.toByte() &&
            headerBytes[2] == 0x11.toByte() &&
            headerBytes[3] == 0xE0.toByte()
    }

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

        val sharedStrings = sharedStringsXml?.let { parseSharedStringsSax(it) } ?: emptyList()
        return parseWorksheetRowsSax(sheetBytes, sharedStrings, maxRows)
    }

    fun rowToCsvLine(cells: List<String>): String =
        cells.joinToString(",") { cell ->
            val clean = cell.replace("\r", " ").replace("\n", " ").replace("\u0000", "")
            if (clean.contains(',') || clean.contains('"')) {
                "\"${clean.replace("\"", "\"\"")}\""
            } else clean
        }

    private fun parseSharedStringsSax(xmlBytes: ByteArray): List<String> {
        val list = ArrayList<String>()
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newSAXParser()
        parser.parse(ByteArrayInputStream(xmlBytes), object : DefaultHandler() {
            private var inSi = false
            private var inT = false
            private val sb = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = qName?.substringAfter(':') ?: return
                if (tag == "si") {
                    inSi = true
                    sb.setLength(0)
                } else if (tag == "t" && inSi) {
                    inT = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inT) sb.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = qName?.substringAfter(':') ?: return
                if (tag == "t") {
                    inT = false
                } else if (tag == "si") {
                    inSi = false
                    list.add(sb.toString())
                }
            }
        })
        return list
    }

    private fun parseWorksheetRowsSax(
        xmlBytes: ByteArray,
        sharedStrings: List<String>,
        maxRows: Int
    ): List<Pair<Int, List<String>>> {
        val result = ArrayList<Pair<Int, List<String>>>()
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newSAXParser()
        try {
            parser.parse(ByteArrayInputStream(xmlBytes), object : DefaultHandler() {
                private var headerColCount = 0
                private var currentRowNum = 0
                private var currentColIdx = -1
                private var currentCellType = ""
                private var inValue = false
                private var inInlineText = false
                private val cellText = StringBuilder()
                private val rowMap = HashMap<Int, String>()
                private var maxColIdx = -1
                private var rowCounter = 0

                override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                    val tag = qName?.substringAfter(':') ?: return
                    when (tag) {
                        "row" -> {
                            rowCounter++
                            currentRowNum = attributes?.getValue("r")?.toIntOrNull() ?: rowCounter
                            rowMap.clear()
                            maxColIdx = -1
                        }
                        "c" -> {
                            val ref = attributes?.getValue("r").orEmpty()
                            currentColIdx = columnRefToIndex(ref).takeIf { it >= 0 } ?: (maxColIdx + 1)
                            currentCellType = attributes?.getValue("t").orEmpty()
                            cellText.setLength(0)
                        }
                        "v" -> {
                            inValue = true
                            cellText.setLength(0)
                        }
                        "t" -> {
                            if (currentCellType == "inlineStr") {
                                inInlineText = true
                            }
                        }
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inValue || inInlineText) {
                        cellText.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String?) {
                    val tag = qName?.substringAfter(':') ?: return
                    when (tag) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> {
                            val raw = cellText.toString().trim()
                            val value = when (currentCellType) {
                                "s" -> {
                                    val idx = raw.toIntOrNull()
                                    if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                                }
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                else -> raw
                            }
                            if (currentColIdx >= 0) {
                                rowMap[currentColIdx] = value
                                if (currentColIdx > maxColIdx) maxColIdx = currentColIdx
                            }
                            currentCellType = ""
                        }
                        "row" -> {
                            if (rowMap.values.any { it.isNotBlank() }) {
                                val totalCols = maxOf(maxColIdx + 1, headerColCount)
                                if (result.isEmpty()) headerColCount = totalCols
                                val ordered = MutableList(totalCols) { col -> rowMap[col] ?: "" }
                                result.add(currentRowNum to ordered)
                                if (result.size >= maxRows) {
                                    throw StopSaxParsingException()
                                }
                            }
                        }
                    }
                }
            })
        } catch (_: StopSaxParsingException) {
            // Early exit when maxRows reached
        }
        return result
    }

    private class StopSaxParsingException : RuntimeException()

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
