package com.cdr.analyzer.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.local.entity.RecordValidationLogEntity
import com.cdr.analyzer.data.model.CrossFileComparisonSummary
import com.cdr.analyzer.data.model.FieldValidationStat
import com.cdr.analyzer.data.model.InvestigationSummary
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CaseReportPayload(
    val caseEntity: CdrCaseEntity,
    val files: List<ImportedFileEntity>,
    val comparison: CrossFileComparisonSummary,
    val qualityReports: List<DataQualityReportEntity>,
    val duplicates: List<DuplicateDetectionResultEntity>,
    val validationLogs: List<RecordValidationLogEntity>,
    val isIndividualFileReport: Boolean = false,
    val investigation: InvestigationSummary? = null,
    val analystFindings: String = ""
)

/**
 * Generates combined case reports and individual file reports in PDF and genuine Excel (.xlsx OOXML)
 * plus CSV validation exports — 100% offline with zero third-party Office bloat.
 */
object ReportGenerator {

    private val gson = Gson()
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    /** Builds plain structured summary text (also used for unit test verification & fallback preview). */
    fun buildSummaryLines(payload: CaseReportPayload): List<String> {
        val lines = mutableListOf<String>()
        val title = if (payload.isIndividualFileReport) "INDIVIDUAL FILE CDR REPORT" else "COMBINED CASE CDR REPORT"
        lines.add("$title — ${payload.caseEntity.caseName}")
        lines.add("Generated: ${dateFmt.format(Date())}")
        lines.add("Number of Files Analyzed: ${payload.files.size}")
        lines.add("Total Records: ${payload.comparison.totalRecords}")
        lines.add("Unique Phone Numbers: ${payload.comparison.uniquePhoneNumbers}")
        lines.add("Common Contacts Across Files: ${payload.comparison.commonContacts.size}")
        lines.add("Shared IMEIs: ${payload.comparison.sharedImeis.size}")
        lines.add("Shared IMSIs: ${payload.comparison.sharedImsis.size}")
        lines.add("Common Cell IDs: ${payload.comparison.commonCellIds.size}")
        lines.add("Overlapping Records: ${payload.comparison.overlappingRecordsCount}")

        val avgQuality = if (payload.qualityReports.isNotEmpty()) {
            payload.qualityReports.map { it.overallScore }.average()
        } else 0.0
        lines.add("Average Data Quality Score: ${"%.1f".format(avgQuality)} / 100")

        val dupConfirmed = payload.duplicates.count { it.isConfirmed }
        val dupCross = payload.duplicates.count { it.isCrossFile }
        lines.add("Duplicate Detection Summary: ${payload.duplicates.size} flagged ($dupCross cross-file, $dupConfirmed confirmed)")

        lines.add("--- CSV FORMAT PROFILES USED ---")
        payload.files.forEach { f ->
            lines.add("• ${f.fileName} | Profile: ${f.profileNameSnapshot ?: "Auto-Detected (Unsaved)"} | Operator: ${f.operatorName ?: "Unspecified"} | Delimiter: ${f.delimiter} | Encoding: ${f.encoding} | Quality: ${"%.1f".format(f.qualityScore)}")
        }

        lines.add("--- SOURCE-WISE COMPARISON ---")
        payload.comparison.sourceStats.forEach { s ->
            lines.add("• ${s.fileName}: Records=${s.totalRecords}, In=${s.incomingCount}, Out=${s.outgoingCount}, SMS=${s.smsCount}, Duration=${s.totalDurationSeconds}s, Unique=${s.uniqueNumbersCount}, Dups=${s.duplicateCount}")
        }

        if (payload.comparison.commonContacts.isNotEmpty()) {
            lines.add("--- COMMON CONTACTS (TOP 25) ---")
            payload.comparison.commonContacts.take(25).forEach { c ->
                lines.add("• ${c.phoneNumber}: in ${c.fileCount} files (${c.fileNames.joinToString(", ")}), ${c.totalInteractions} calls, ${c.totalDurationSeconds}s")
            }
        }

        lines.add("--- VALIDATION STATISTICS & IMPORT WARNINGS ---")
        payload.qualityReports.forEach { q ->
            val fname = payload.files.firstOrNull { it.fileId == q.fileId }?.fileName ?: "File #${q.fileId}"
            lines.add("• $fname: Overall=${"%.1f".format(q.overallScore)}%, Completeness=${"%.1f".format(q.completenessScore)}%, Validity=${"%.1f".format(q.validityScore)}%, Valid=${q.validRecords}, Warning=${q.warningRecords}, Invalid=${q.invalidRecords}, Incomplete=${q.incompleteRecords}, Duplicates=${q.duplicateRecords}")
            val warnings = parseStringList(q.normalizationWarningsJson)
            warnings.forEach { w -> lines.add("   ! Warning: $w") }
        }

        payload.investigation?.let { inv ->
            lines.add("--- INVESTIGATION REPORT: CALL SUMMARY ---")
            lines.add("Incoming=${inv.call.incomingCalls}, Outgoing=${inv.call.outgoingCalls}, Missed=${inv.call.missedCalls}, Answered=${inv.call.answeredCalls}, SMS=${inv.call.smsCount}, Data=${inv.call.dataCount}")
            lines.add("Total Duration=${inv.call.totalDurationSeconds}s, Average=${inv.call.averageDurationSeconds}s, Longest=${inv.call.longestCall?.durationSeconds ?: 0}s, Shortest Answered=${inv.call.shortestAnsweredCall?.durationSeconds ?: 0}s")
            if (inv.call.repeatedPairs.isNotEmpty()) {
                lines.add("Repeated Pairs (top 5): " + inv.call.repeatedPairs.take(5).joinToString("; ") { "${it.callingNumber}->${it.calledNumber} (${it.count}x)" })
            }

            lines.add("--- CONTACT INTELLIGENCE ---")
            lines.add("Unique=${inv.contacts.totalUniqueContacts}, Common=${inv.contacts.commonContactsCount}, New=${inv.contacts.newContacts.size}, Dormant=${inv.contacts.dormantContacts.size}, Spiked=${inv.contacts.spikedContacts.size}")
            inv.contacts.topContacts.take(10).forEach { c ->
                lines.add("• ${c.phoneNumber}: Calls=${c.totalCalls}, In=${c.incomingCalls}, Out=${c.outgoingCalls}, Dur=${c.totalDurationSeconds}s")
            }

            lines.add("--- TIMELINE INTELLIGENCE ---")
            lines.add("Day=${inv.timeline.dayActivityCount}, Night=${inv.timeline.nightActivityCount} (${inv.timeline.nightActivityPercent}%), Silence Gaps=${inv.timeline.longestSilenceGaps.size}")
            lines.add("Shift: ${inv.timeline.timingShiftSummary}")

            lines.add("--- DEVICE & SIM INTELLIGENCE (IMEI / IMSI) ---")
            lines.add("Unique IMEIs=${inv.devices.imeiList.size}, Unique IMSIs=${inv.devices.imsiList.size}, Multi-IMSI IMEIs=${inv.devices.imeisWithMultipleImsis.size}, Multi-IMEI IMSIs=${inv.devices.imsisWithMultipleImeis.size}, Changes=${inv.devices.changeHistory.size}")

            lines.add("--- TOWER & NETWORK ANALYSIS ---")
            lines.add("Unique Cells=${inv.network.uniqueCellCount}, Unique LACs=${inv.network.uniqueLacCount}, Geo Points=${inv.network.geoPointCount}, Transitions=${inv.network.transitions.size}")
            lines.add("DISCLAIMER: ${inv.network.disclaimer}")

            lines.add("--- COMMUNICATION NETWORK GRAPH ---")
            lines.add("Nodes=${inv.graph.nodes.size}, Edges=${inv.graph.edges.size}, Central Hub=${inv.graph.centralHubNumber ?: "N/A"}, Cross-File Bridges=${inv.graph.sharedBridgeCount}")

            lines.add("--- ANOMALY INDICATORS ---")
            lines.add("DISCLAIMER: ${inv.anomalies.disclaimer}")
            if (inv.anomalies.items.isEmpty()) {
                lines.add("No notable anomalies detected.")
            } else {
                inv.anomalies.items.take(12).forEach { a ->
                    lines.add("• [${a.severity}] ${a.title}: ${a.description}" + (a.evidenceRef?.let { " (Ref: $it)" } ?: ""))
                }
            }
        }

        lines.add("--- EVIDENCE REFERENCE ---")
        payload.files.forEach { f ->
            lines.add("• ${f.fileName}: Rows=${f.totalRows}, Imported=${dateFmt.format(Date(f.importedAt))}, Delimiter=${f.delimiter}, Encoding=${f.encoding}")
        }

        lines.add("--- ANALYST FINDINGS ---")
        lines.add(payload.analystFindings.ifBlank { "No analyst notes recorded yet." })
        return lines
    }

    /** Generates a multi-page A4 PDF report using Android PdfDocument. */
    fun generatePdfReport(payload: CaseReportPayload, outputFile: File): File {
        outputFile.parentFile?.mkdirs()
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val lineHeight = 14f

        val headerBgPaint = Paint().apply { color = Color.parseColor("#1E3A8A") }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 15f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#DBEAFE")
            textSize = 9.5f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 8.5f
            isAntiAlias = true
        }
        val footerPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
            isAntiAlias = true
        }

        val allLines = buildSummaryLines(payload)
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        // First page banner
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 66f, headerBgPaint)
        canvas.drawText("Basic CDR Analyzer Pro", margin, 28f, titlePaint)
        val bannerSub = if (payload.isIndividualFileReport) "Individual File Analytical Report" else "Multi-File Case Comparison & Data Quality Report"
        canvas.drawText(bannerSub, margin, 46f, subtitlePaint)

        var y = 88f
        for (line in allLines) {
            if (y > pageHeight - 48f) {
                canvas.drawText("Page $pageNum — Generated offline by Basic CDR Analyzer Pro", margin, pageHeight - 20f, footerPaint)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 40f
            }
            val isSection = line.startsWith("---")
            val wrapped = wrapText(line, if (isSection) 78 else 96)
            for (chunk in wrapped) {
                if (y > pageHeight - 48f) {
                    canvas.drawText("Page $pageNum — Generated offline by Basic CDR Analyzer Pro", margin, pageHeight - 20f, footerPaint)
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 40f
                }
                canvas.drawText(chunk, margin, y, if (isSection) sectionPaint else bodyPaint)
                y += if (isSection) lineHeight + 2f else lineHeight
            }
        }
        canvas.drawText("Page $pageNum — Generated offline by Basic CDR Analyzer Pro", margin, pageHeight - 20f, footerPaint)
        pdf.finishPage(page)

        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        pdf.close()
        return outputFile
    }

    /**
     * Generates a genuine multi-sheet Excel (.xlsx OOXML) workbook using pure Kotlin ZipOutputStream.
     */
    fun generateExcelXlsxReport(payload: CaseReportPayload, outputFile: File): File {
        outputFile.parentFile?.mkdirs()

        val summaryRows = buildList<List<String>> {
            add(listOf("Metric", "Value"))
            add(listOf("Case Name", payload.caseEntity.caseName))
            add(listOf("Report Type", if (payload.isIndividualFileReport) "Individual File" else "Combined Case"))
            add(listOf("Generated At", dateFmt.format(Date())))
            add(listOf("Number of Files Analyzed", payload.files.size.toString()))
            add(listOf("Total Records", payload.comparison.totalRecords.toString()))
            add(listOf("Unique Phone Numbers", payload.comparison.uniquePhoneNumbers.toString()))
            add(listOf("Common Contacts", payload.comparison.commonContacts.size.toString()))
            add(listOf("Shared IMEIs", payload.comparison.sharedImeis.size.toString()))
            add(listOf("Shared IMSIs", payload.comparison.sharedImsis.size.toString()))
            add(listOf("Common Cell IDs", payload.comparison.commonCellIds.size.toString()))
            add(listOf("Overlapping Records", payload.comparison.overlappingRecordsCount.toString()))
            val avgQ = if (payload.qualityReports.isNotEmpty()) payload.qualityReports.map { it.overallScore }.average() else 0.0
            add(listOf("Average Data Quality Score", "%.1f".format(avgQ)))
            add(listOf("Flagged Duplicates", payload.duplicates.size.toString()))
            add(listOf("Cross-File Duplicates", payload.duplicates.count { it.isCrossFile }.toString()))
            add(listOf("Confirmed Duplicates", payload.duplicates.count { it.isConfirmed }.toString()))
        }

        val sourceRows = buildList<List<String>> {
            add(listOf("File Name", "CSV Format Profile", "Operator", "Delimiter", "Encoding", "Total Records", "Incoming", "Outgoing", "SMS", "Other", "Total Duration (s)", "Unique Numbers", "Duplicates", "Quality Score"))
            payload.comparison.sourceStats.forEach { s ->
                val f = payload.files.firstOrNull { it.fileId == s.fileId }
                add(listOf(
                    s.fileName,
                    s.profileName ?: "Auto-Detected",
                    s.operatorName ?: "Unspecified",
                    f?.delimiter ?: ",",
                    f?.encoding ?: "UTF-8",
                    s.totalRecords.toString(),
                    s.incomingCount.toString(),
                    s.outgoingCount.toString(),
                    s.smsCount.toString(),
                    s.otherCount.toString(),
                    s.totalDurationSeconds.toString(),
                    s.uniqueNumbersCount.toString(),
                    s.duplicateCount.toString(),
                    "%.1f".format(s.qualityScore ?: 0.0)
                ))
            }
        }

        val commonContactRows = buildList<List<String>> {
            add(listOf("Phone Number", "Files Count", "Source Files", "Total Interactions", "Total Duration (s)"))
            payload.comparison.commonContacts.forEach { c ->
                add(listOf(c.phoneNumber, c.fileCount.toString(), c.fileNames.joinToString("; "), c.totalInteractions.toString(), c.totalDurationSeconds.toString()))
            }
        }

        val qualityRows = buildList<List<String>> {
            add(listOf("File Name", "Overall Score", "Completeness %", "Validity %", "Mandatory %", "Date/Time %", "Phone %", "Duration %", "Event Type %", "Consistency %", "Total", "Valid", "Warning", "Invalid", "Incomplete", "Duplicates", "Warnings"))
            payload.qualityReports.forEach { q ->
                val fname = payload.files.firstOrNull { it.fileId == q.fileId }?.fileName ?: "File #${q.fileId}"
                val warnings = parseStringList(q.normalizationWarningsJson).joinToString(" | ")
                add(listOf(
                    fname,
                    "%.1f".format(q.overallScore),
                    "%.1f".format(q.completenessScore),
                    "%.1f".format(q.validityScore),
                    "%.1f".format(q.mandatoryCompletenessScore),
                    "%.1f".format(q.dateTimeValidityScore),
                    "%.1f".format(q.phoneValidityScore),
                    "%.1f".format(q.durationValidityScore),
                    "%.1f".format(q.eventTypeValidityScore),
                    "%.1f".format(q.consistencyScore),
                    q.totalRecords.toString(),
                    q.validRecords.toString(),
                    q.warningRecords.toString(),
                    q.invalidRecords.toString(),
                    q.incompleteRecords.toString(),
                    q.duplicateRecords.toString(),
                    warnings
                ))
            }
        }

        val duplicateRows = buildList<List<String>> {
            add(listOf("Group ID", "Record ID", "Primary Record ID", "Match Reason", "Cross-File", "Confirmed", "Handling Action"))
            payload.duplicates.forEach { d ->
                add(listOf(d.duplicateGroupId, d.recordId.toString(), d.primaryRecordId.toString(), d.matchReason, d.isCrossFile.toString(), d.isConfirmed.toString(), d.handlingAction))
            }
        }

        val investigationRows = buildList<List<String>> {
            add(listOf("Section", "Metric / Indicator", "Value / Details"))
            payload.investigation?.let { inv ->
                add(listOf("Call Summary", "Incoming / Outgoing / Missed / Answered", "${inv.call.incomingCalls} / ${inv.call.outgoingCalls} / ${inv.call.missedCalls} / ${inv.call.answeredCalls}"))
                add(listOf("Call Summary", "Total / Average Duration (s)", "${inv.call.totalDurationSeconds} / ${inv.call.averageDurationSeconds}"))
                add(listOf("Call Summary", "Longest Call (s)", "${inv.call.longestCall?.durationSeconds ?: 0}"))
                add(listOf("Contacts", "Unique / Common / New / Dormant / Spiked", "${inv.contacts.totalUniqueContacts} / ${inv.contacts.commonContactsCount} / ${inv.contacts.newContacts.size} / ${inv.contacts.dormantContacts.size} / ${inv.contacts.spikedContacts.size}"))
                add(listOf("Timeline", "Day / Night Activity (%)", "${inv.timeline.dayActivityCount} / ${inv.timeline.nightActivityCount} (${inv.timeline.nightActivityPercent}%)"))
                add(listOf("Timeline", "Pattern Shift", inv.timeline.timingShiftSummary))
                add(listOf("IMEI / IMSI", "Unique IMEIs / IMSIs / Changes", "${inv.devices.imeiList.size} / ${inv.devices.imsiList.size} / ${inv.devices.changeHistory.size}"))
                add(listOf("IMEI / IMSI", "Multi-IMSI IMEIs / Multi-IMEI IMSIs", "${inv.devices.imeisWithMultipleImsis.size} / ${inv.devices.imsisWithMultipleImeis.size}"))
                add(listOf("Tower Analysis", "Unique Cells / LACs / Geo Points", "${inv.network.uniqueCellCount} / ${inv.network.uniqueLacCount} / ${inv.network.geoPointCount}"))
                add(listOf("Tower Disclaimer", "Notice", inv.network.disclaimer))
                add(listOf("Network Graph", "Nodes / Edges / Central Hub", "${inv.graph.nodes.size} / ${inv.graph.edges.size} / ${inv.graph.centralHubNumber ?: "N/A"}"))
            }
            add(listOf("Analyst Findings", "Notes", payload.analystFindings.ifBlank { "No analyst notes recorded." }))
        }

        val anomalyRows = buildList<List<String>> {
            add(listOf("Category", "Severity", "Title", "Description", "Evidence Reference"))
            payload.investigation?.anomalies?.let { rep ->
                add(listOf("DISCLAIMER", "INFO", "Analytical Notice", rep.disclaimer, ""))
                rep.items.forEach { a ->
                    add(listOf(a.category, a.severity.name, a.title, a.description, a.evidenceRef.orEmpty()))
                }
            }
        }

        val sheets = listOf(
            "Summary" to summaryRows,
            "Source Comparison" to sourceRows,
            "Common Contacts" to commonContactRows,
            "Data Quality" to qualityRows,
            "Duplicates" to duplicateRows,
            "Investigation" to investigationRows,
            "Anomalies" to anomalyRows
        )

        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            writeZipText(zip, "[Content_Types].xml", buildContentTypesXml(sheets.size))
            writeZipText(zip, "_rels/.rels", buildRootRelsXml())
            writeZipText(zip, "xl/workbook.xml", buildWorkbookXml(sheets.map { it.first }))
            writeZipText(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            sheets.forEachIndexed { idx, (_, rows) ->
                writeZipText(zip, "xl/worksheets/sheet${idx + 1}.xml", buildWorksheetXml(rows))
            }
        }
        return outputFile
    }

    /** Exports per-record validation logs to CSV for offline audit. */
    fun exportValidationCsv(logs: List<RecordValidationLogEntity>, outputFile: File): File {
        outputFile.parentFile?.mkdirs()
        outputFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("RowNumber,FieldName,Severity,RuleCode,RawValue,Message\n")
            for (log in logs) {
                writer.write(
                    listOf(
                        log.originalRowNumber.toString(),
                        csvEscape(log.fieldName),
                        csvEscape(log.severity),
                        csvEscape(log.ruleCode),
                        csvEscape(log.rawValue.orEmpty()),
                        csvEscape(log.message)
                    ).joinToString(",") + "\n"
                )
            }
        }
        return outputFile
    }

    fun parseStringList(json: String): List<String> = runCatching {
        gson.fromJson<List<String>>(json, object : TypeToken<List<String>>() {}.type)
    }.getOrDefault(emptyList())

    fun parseFieldStats(json: String): List<FieldValidationStat> = runCatching {
        gson.fromJson<List<FieldValidationStat>>(json, object : TypeToken<List<FieldValidationStat>>() {}.type)
    }.getOrDefault(emptyList())

    private fun csvEscape(value: String): String =
        if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else value

    private fun wrapText(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = mutableListOf<String>()
        var idx = 0
        while (idx < text.length) {
            val end = minOf(idx + maxChars, text.length)
            out.add(text.substring(idx, end))
            idx = end
        }
        return out
    }

    private fun writeZipText(zip: ZipOutputStream, entryName: String, content: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun columnRef(colIndex: Int): String {
        var idx = colIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.insert(0, ('A' + (idx % 26)))
            idx = (idx / 26) - 1
        }
        return sb.toString()
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildRootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun buildWorkbookXml(sheetNames: List<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
        sheetNames.forEachIndexed { idx, name ->
            append("""<sheet name="${xmlEscape(name.take(31))}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("</Relationships>")
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            append("""<row r="$rNum">""")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${columnRef(cIdx)}$rNum"
                append("""<c r="$ref" t="inlineStr"><is><t>${xmlEscape(cell)}</t></is></c>""")
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }
}
