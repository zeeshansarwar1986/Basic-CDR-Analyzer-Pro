package com.cdr.analyzer.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.cdr.analyzer.data.model.TowerIntelligenceDashboard
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates Tower Intelligence Reports in PDF and Excel (.xlsx OOXML) formats.
 */
object TowerReportGenerator {

    private val dtFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun buildLines(
        caseName: String,
        selectedPhone: String?,
        dashboard: TowerIntelligenceDashboard
    ): List<String> {
        val out = mutableListOf<String>()
        out.add("TOWER INTELLIGENCE & CALL ACTIVITY REPORT")
        out.add("Case: $caseName | Generated: ${dtFmt.format(Date())}")
        if (!selectedPhone.isNullOrBlank()) {
            out.add("Filtered Phone Number: $selectedPhone")
        }
        out.add("LIMITATION: ${dashboard.disclaimer}")
        out.add("--- SUMMARY ---")
        out.add("Detected Towers: ${dashboard.totalDetectedTowers}")
        out.add("Verified Locations: ${dashboard.verifiedTowersCount}")
        out.add("Unverified Locations: ${dashboard.unverifiedTowersCount}")
        out.add("Unmatched (No Coordinates): ${dashboard.unavailableLocationsCount}")
        val totalIn = (dashboard.mappedTowers + dashboard.unmatchedTowers).sumOf { it.incomingCalls }
        val totalOut = (dashboard.mappedTowers + dashboard.unmatchedTowers).sumOf { it.outgoingCalls }
        val totalSms = (dashboard.mappedTowers + dashboard.unmatchedTowers).sumOf { it.smsEvents }
        out.add("Total Associated Records: ${dashboard.totalAssociatedRecords} (In: $totalIn | Out: $totalOut | SMS: $totalSms)")

        out.add("--- MAPPED TOWERS ---")
        dashboard.mappedTowers.forEach { t ->
            val extra = listOfNotNull(
                t.cgi?.let { "CGI=$it" },
                t.ecgi?.let { "ECGI=$it" },
                t.eNodeBId?.let { "eNB=$it" },
                t.gNodeBId?.let { "gNB=$it" }
            ).joinToString(" ")
            out.add(
                "Cell=${t.cellId} | LAC=${t.lac ?: "-"} | TAC=${t.tac ?: "-"} | " +
                    "MCC/MNC=${t.mcc ?: "-"}/${t.mnc ?: "-"} | ${t.operatorName ?: "-"} | " +
                    "${t.networkTechnology ?: "-"} | Coords=${t.locationLabel} | " +
                    "Status=${t.verificationStatus.name} | Recs=${t.totalRecords} (In:${t.incomingCalls}, Out:${t.outgoingCalls}, SMS:${t.smsEvents}) | Dur=${t.totalDurationSeconds}s" +
                    if (extra.isNotEmpty()) " | $extra" else ""
            )
        }

        if (dashboard.unmatchedTowers.isNotEmpty()) {
            out.add("--- UNMATCHED CELL IDs (TOWER LOCATION NOT AVAILABLE) ---")
            dashboard.unmatchedTowers.forEach { t ->
                out.add("Cell=${t.cellId} | LAC=${t.lac ?: "-"} | TAC=${t.tac ?: "-"} | Recs=${t.totalRecords} | Status=Tower Location Not Available")
            }
        }

        if (dashboard.timelineEvents.isNotEmpty()) {
            out.add("--- HISTORICAL TIMELINE & SOURCE REFERENCES (FIRST 40) ---")
            dashboard.timelineEvents.take(40).forEach { e ->
                val ts = e.timestamp?.let { dtFmt.format(Date(it)) } ?: e.dayLabel
                out.add("$ts | Cell=${e.cellId} | ${e.phoneNumber} | ${e.direction ?: "-"} | ${e.durationSeconds}s | Ref=${e.sourceFileName} #Row ${e.originalRowNumber}")
            }
        }
        return out
    }

    fun exportPdf(
        caseName: String,
        selectedPhone: String?,
        dashboard: TowerIntelligenceDashboard,
        outputFile: File
    ): File {
        outputFile.parentFile?.mkdirs()
        val pdf = PdfDocument()
        val w = 595
        val h = 842
        val margin = 32f
        val bg = Paint().apply { color = Color.parseColor("#047857") }
        val head = Paint().apply { color = Color.WHITE; textSize = 14f; isFakeBoldText = true; isAntiAlias = true }
        val sec = Paint().apply { color = Color.parseColor("#064E3B"); textSize = 10.5f; isFakeBoldText = true; isAntiAlias = true }
        val body = Paint().apply { color = Color.parseColor("#0F241C"); textSize = 8f; isAntiAlias = true }

        var pageNo = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
        var c = page.canvas
        c.drawRect(0f, 0f, w.toFloat(), 58f, bg)
        c.drawText("Tower Intelligence Report — $caseName", margin, 34f, head)

        var y = 74f
        // Draw vector map snapshot of mapped towers (discrete sector markers only, no tracking paths)
        val mapped = dashboard.mappedTowers.filter { it.latitude != null && it.longitude != null }
        if (mapped.isNotEmpty()) {
            val mapTop = y
            val mapBottom = y + 140f
            val mapLeft = margin
            val mapRight = w - margin
            val mapBg = Paint().apply { color = Color.parseColor("#EAF7F0") }
            val border = Paint().apply { color = Color.parseColor("#047857"); style = Paint.Style.STROKE; strokeWidth = 1f }
            val grid = Paint().apply { color = Color.parseColor("#B7E4C7"); strokeWidth = 0.6f }
            c.drawRect(mapLeft, mapTop, mapRight, mapBottom, mapBg)
            c.drawRect(mapLeft, mapTop, mapRight, mapBottom, border)
            for (i in 1..3) {
                val gx = mapLeft + (mapRight - mapLeft) * i / 4f
                val gy = mapTop + (mapBottom - mapTop) * i / 4f
                c.drawLine(gx, mapTop, gx, mapBottom, grid)
                c.drawLine(mapLeft, gy, mapRight, gy, grid)
            }
            val minLat = mapped.minOf { it.latitude!! }
            val maxLat = mapped.maxOf { it.latitude!! }
            val minLon = mapped.minOf { it.longitude!! }
            val maxLon = mapped.maxOf { it.longitude!! }
            val latSpan = (maxLat - minLat).takeIf { it > 0.0005 } ?: 0.02
            val lonSpan = (maxLon - minLon).takeIf { it > 0.0005 } ?: 0.02
            val pad = 18f
            val verifiedPaint = Paint().apply { color = Color.parseColor("#047857"); isAntiAlias = true }
            val unverifiedPaint = Paint().apply { color = Color.parseColor("#D97706"); isAntiAlias = true }
            val haloPaint = Paint().apply { color = Color.argb(40, 4, 120, 87); isAntiAlias = true }
            val lblPaint = Paint().apply { color = Color.parseColor("#064E3B"); textSize = 6.5f; isAntiAlias = true }

            mapped.take(30).forEach { t ->
                val nx = ((t.longitude!! - minLon) / lonSpan).toFloat()
                val ny = (1.0 - (t.latitude!! - minLat) / latSpan).toFloat()
                val cx = mapLeft + pad + nx * (mapRight - mapLeft - pad * 2)
                val cy = mapTop + pad + ny * (mapBottom - mapTop - pad * 2)
                c.drawCircle(cx, cy, 10f, haloPaint)
                c.drawCircle(cx, cy, 4f, if (t.verificationStatus.name == "VERIFIED") verifiedPaint else unverifiedPaint)
                c.drawText(t.cellId, cx + 6f, cy + 2f, lblPaint)
            }
            c.drawText(
                "Map Snapshot (${mapped.size} towers • Green=Verified, Amber=Unverified • Discrete events only, NO tracking paths)",
                mapLeft + 6f,
                mapBottom - 5f,
                lblPaint
            )
            y = mapBottom + 18f
        }

        for (line in buildLines(caseName, selectedPhone, dashboard)) {
            if (y > h - 38f) {
                pdf.finishPage(page)
                pageNo++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
                c = page.canvas
                y = 36f
            }
            val isSec = line.startsWith("---")
            c.drawText(line.take(105), margin, y, if (isSec) sec else body)
            y += 13f
        }
        pdf.finishPage(page)
        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        pdf.close()
        return outputFile
    }

    fun exportXlsx(
        caseName: String,
        selectedPhone: String?,
        dashboard: TowerIntelligenceDashboard,
        outputFile: File
    ): File {
        outputFile.parentFile?.mkdirs()
        val summarySheet = listOf(
            listOf("Field", "Value"),
            listOf("Case Name", caseName),
            listOf("Selected Phone", selectedPhone.orEmpty()),
            listOf("Detected Towers", dashboard.totalDetectedTowers.toString()),
            listOf("Verified Locations", dashboard.verifiedTowersCount.toString()),
            listOf("Unverified Locations", dashboard.unverifiedTowersCount.toString()),
            listOf("Unmatched Locations", dashboard.unavailableLocationsCount.toString()),
            listOf("Associated Records", dashboard.totalAssociatedRecords.toString()),
            listOf("Disclaimer", dashboard.disclaimer)
        )
        val towersSheet = buildList {
            add(listOf("Cell ID", "LAC", "TAC", "MCC", "MNC", "Operator", "Tech", "Latitude", "Longitude", "Source", "Status", "Records", "Incoming", "Outgoing", "SMS", "Duration(s)"))
            (dashboard.mappedTowers + dashboard.unmatchedTowers).forEach { t ->
                add(listOf(
                    t.cellId, t.lac.orEmpty(), t.tac.orEmpty(), t.mcc.orEmpty(), t.mnc.orEmpty(),
                    t.operatorName.orEmpty(), t.networkTechnology.orEmpty(),
                    t.latitude?.toString() ?: "N/A", t.longitude?.toString() ?: "N/A",
                    t.coordinateSource.orEmpty(), t.verificationStatus.name,
                    t.totalRecords.toString(), t.incomingCalls.toString(), t.outgoingCalls.toString(),
                    t.smsEvents.toString(), t.totalDurationSeconds.toString()
                ))
            }
        }
        val timelineSheet = buildList {
            add(listOf("Date", "Cell ID", "Phone", "Direction", "Duration(s)", "Source File", "Row"))
            dashboard.timelineEvents.forEach { e ->
                add(listOf(e.dayLabel, e.cellId, e.phoneNumber, e.direction.orEmpty(), e.durationSeconds.toString(), e.sourceFileName, e.originalRowNumber.toString()))
            }
        }

        val sheets = listOf("Summary" to summarySheet, "Towers" to towersSheet, "Timeline" to timelineSheet)
        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            putText(zip, "[Content_Types].xml", contentTypes(sheets.size))
            putText(zip, "_rels/.rels", rootRels())
            putText(zip, "xl/workbook.xml", workbookXml(sheets.map { it.first }))
            putText(zip, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            sheets.forEachIndexed { idx, (_, rows) -> putText(zip, "xl/worksheets/sheet${idx + 1}.xml", sheetXml(rows)) }
        }
        return outputFile
    }

    private fun putText(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun colRef(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.insert(0, ('A' + (i % 26)))
            i = (i / 26) - 1
        }
        return sb.toString()
    }

    private fun contentTypes(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (i in 1..count) append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        append("</Types>")
    }

    private fun rootRels(): String =
        """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

    private fun workbookXml(names: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
        names.forEachIndexed { idx, n -> append("""<sheet name="${esc(n)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""") }
        append("</sheets></workbook>")
    }

    private fun workbookRels(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..count) append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        append("</Relationships>")
    }

    private fun sheetXml(rows: List<List<String>>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { r, row ->
            append("""<row r="${r + 1}">""")
            row.forEachIndexed { c, cell ->
                append("""<c r="${colRef(c)}${r + 1}" t="inlineStr"><is><t>${esc(cell)}</t></is></c>""")
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }
}
