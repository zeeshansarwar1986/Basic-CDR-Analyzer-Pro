package com.cdr.analyzer

import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.model.DuplicateHandlingMode
import com.cdr.analyzer.data.model.DurationFormat
import com.cdr.analyzer.engine.CrossFileComparisonEngine
import com.cdr.analyzer.engine.CsvFormatMemoryEngine
import com.cdr.analyzer.engine.CsvParserUtils
import com.cdr.analyzer.engine.DuplicateDetectionEngine
import com.cdr.analyzer.engine.RecordNormalizerAndValidator
import com.cdr.analyzer.report.CaseReportPayload
import com.cdr.analyzer.report.ReportGenerator
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class CdrAnalyzerCoreEnginesTest {

    private val gson = Gson()

    @Test
    fun test1_autoProfileRecognitionOnReimport() {
        val sampleLines = listOf(
            "A_Party,B_Party,Strt_Tm,Duration,Call_Type,IMEI,IMSI,Cell_ID,LAC_ID",
            "03001234567,03219876543,2026-12-01 10:15:00,120,Outgoing,356938035643809,410011234567890,CELL001,100"
        )
        val rawBytes = sampleLines.joinToString("\n").toByteArray(Charsets.UTF_8)

        val first = CsvFormatMemoryEngine.inspectCsv(
            fileName = "jazz_file_1.csv",
            sampleBytes = rawBytes,
            sampleLines = sampleLines,
            savedProfiles = emptyList()
        )
        assertNull(first.matchedProfileId)
        assertTrue(first.mappingConfidence >= 0.85)

        val savedProfile = CsvFormatProfileEntity(
            profileId = 42L,
            profileName = "Jazz Standard Export",
            operatorName = first.detectedOperator,
            columnHeaderSignature = first.headerSignature,
            columnMappingConfig = gson.toJson(first.suggestedMapping),
            delimiter = first.delimiter,
            encoding = first.encoding,
            dateFormat = first.detectedDateFormat,
            timeFormat = first.detectedTimeFormat,
            durationFormat = first.detectedDurationFormat.name
        )

        val second = CsvFormatMemoryEngine.inspectCsv(
            fileName = "jazz_file_2.csv",
            sampleBytes = rawBytes,
            sampleLines = sampleLines,
            savedProfiles = listOf(savedProfile)
        )
        assertEquals(42L, second.matchedProfileId)
        assertEquals("Jazz Standard Export", second.matchedProfileName)
        assertEquals(1.0, second.profileMatchScore, 0.001)
        assertFalse(second.requiresConfirmation)
    }

    @Test
    fun test2_ambiguousStructureDoesNotAssumeOperator() {
        val lines = listOf(
            "col1,col2,col3,col4",
            "03001112222,03003334444,2026-12-01 08:00:00,45"
        )
        val inspection = CsvFormatMemoryEngine.inspectCsv(
            fileName = "unknown.csv",
            sampleBytes = lines.joinToString("\n").toByteArray(),
            sampleLines = lines,
            savedProfiles = emptyList()
        )
        assertNull(inspection.detectedOperator)
        assertTrue(inspection.requiresConfirmation)
    }

    @Test
    fun test3_and_4_multiFormatImportSourceReferencesAndCrossFileComparison() {
        val file1Lines = listOf(
            "A_Party,B_Party,Date_Time,Duration,Direction,IMEI,IMSI,Cell_ID",
            "03001111111,03009999999,2026-12-01 09:00:00,60,Outgoing,356938035643809,410011234567890,C-101",
            "03002222222,03001111111,2026-12-01 09:30:00,120,Incoming,356938035643809,410011234567890,C-102"
        )
        val file2Lines = listOf(
            "Calling_Number;Called_Number;Date;Time;Duration;Call_Type;IMEI;IMSI;CGI",
            "03003333333;03009999999;01/12/2026;10:00:00;00:01:30;MO;356938035643809;410011234567890;C-101",
            "03009999999;03004444444;02/12/2026;11:00:00;00:00:45;MT;356938035643800;410019999999999;C-205"
        )

        val ins1 = CsvFormatMemoryEngine.inspectCsv("file1.csv", file1Lines.joinToString("\n").toByteArray(), file1Lines, emptyList())
        val ins2 = CsvFormatMemoryEngine.inspectCsv("file2.csv", file2Lines.joinToString("\n").toByteArray(), file2Lines, emptyList())
        assertEquals(",", ins1.delimiter)
        assertEquals(";", ins2.delimiter)

        val res1 = RecordNormalizerAndValidator.normalizeAndValidate(
            caseId = 1, fileId = 10, fileName = "file1.csv", importDate = 1000L,
            headers = ins1.headers, rawRows = listOf(2 to file1Lines[1], 3 to file1Lines[2]),
            delimiter = ins1.delimiter, mapping = ins1.suggestedMapping,
            dateFormat = ins1.detectedDateFormat, timeFormat = ins1.detectedTimeFormat,
            durationFormat = ins1.detectedDurationFormat, defaultOperator = "Jazz"
        )
        val res2 = RecordNormalizerAndValidator.normalizeAndValidate(
            caseId = 1, fileId = 20, fileName = "file2.csv", importDate = 2000L,
            headers = ins2.headers, rawRows = listOf(2 to file2Lines[1], 3 to file2Lines[2]),
            delimiter = ins2.delimiter, mapping = ins2.suggestedMapping,
            dateFormat = ins2.detectedDateFormat, timeFormat = ins2.detectedTimeFormat,
            durationFormat = ins2.detectedDurationFormat, defaultOperator = "Zong"
        )

        // Verify source references & immutable raw records preserved
        assertEquals("file1.csv", res1.records[0].originalFilename)
        assertEquals(2, res1.records[0].originalRowNumber)
        assertEquals(10L, res1.records[0].sourceFileId)
        assertEquals(file1Lines[1], res1.records[0].originalRawRecord)
        assertEquals(90L, res2.records[0].durationSeconds)

        val allRecords = res1.records.mapIndexed { i, r -> r.copy(recordId = (i + 1).toLong()) } +
            res2.records.mapIndexed { i, r -> r.copy(recordId = (i + 10).toLong()) }

        val files = listOf(
            ImportedFileEntity(fileId = 10, caseId = 1, fileName = "file1.csv", qualityScore = res1.quality.overallScore, operatorName = "Jazz"),
            ImportedFileEntity(fileId = 20, caseId = 1, fileName = "file2.csv", qualityScore = res2.quality.overallScore, operatorName = "Zong")
        )
        val comparison = CrossFileComparisonEngine.compare(caseId = 1, files = files, allRecords = allRecords)

        assertEquals(2, comparison.totalFiles)
        assertEquals(4, comparison.totalRecords)
        assertTrue(comparison.commonContacts.any { it.phoneNumber == "03009999999" })
        assertTrue(comparison.sharedImeis.any { it.value == "356938035643809" })
        assertTrue(comparison.sharedImsis.any { it.value == "410011234567890" })
        assertTrue(comparison.commonCellIds.any { it.value == "C-101" })
    }

    @Test
    fun test5_duplicateDetectionPreservesOriginalRecords() {
        val lines = listOf(
            "Calling_Number,Called_Number,Date_Time,Duration,Event_Type",
            "03001112222,03003334444,2026-12-01 12:00:00,60,Outgoing",
            "03001112222,03003334444,2026-12-01 12:00:00,60,Outgoing"
        )
        val ins = CsvFormatMemoryEngine.inspectCsv("dup.csv", lines.joinToString("\n").toByteArray(), lines, emptyList())
        val res = RecordNormalizerAndValidator.normalizeAndValidate(
            1, 1, "dup.csv", 1000L, ins.headers,
            listOf(2 to lines[1], 3 to lines[2]),
            ",", ins.suggestedMapping, ins.detectedDateFormat, ins.detectedTimeFormat,
            DurationFormat.SECONDS, null
        )
        val withIds = res.records.mapIndexed { idx, r -> r.copy(recordId = (idx + 1).toLong()) }
        val dupScan = DuplicateDetectionEngine.detectDuplicates(1, withIds, DuplicateHandlingMode.MARK_PROBABLE)

        assertEquals(1, dupScan.totalDuplicateGroups)
        assertEquals(1, dupScan.duplicateRecordIds.size)
        // Original records list is untouched
        assertEquals(2, withIds.size)
    }

    @Test
    fun test6_and_7_invalidIncompleteRecordsAndApplicableWeightedQualityScore() {
        val minimalValidLines = listOf(
            "Calling_Number,Called_Number,Date_Time",
            "03001234567,03219876543,2026-12-01 10:00:00"
        )
        val minIns = CsvFormatMemoryEngine.inspectCsv("min.csv", minimalValidLines.joinToString("\n").toByteArray(), minimalValidLines, emptyList())
        val minRes = RecordNormalizerAndValidator.normalizeAndValidate(
            1, 1, "min.csv", 1000L, minIns.headers,
            listOf(2 to minimalValidLines[1]),
            ",", minIns.suggestedMapping, minIns.detectedDateFormat, minIns.detectedTimeFormat,
            DurationFormat.SECONDS, null
        )
        // Missing optional fields (Duration, Event Type, IMEI, IMSI, Cell ID) MUST NOT unfairly lower score!
        assertEquals(100.0, minRes.quality.overallScore, 0.01)

        val badLines = listOf(
            "Calling_Number,Called_Number,Date_Time,Duration,Event_Type,IMEI",
            ",03219876543,BAD_DATE,-5,UNKNOWN,12345",
            "03001234567,abc,2026-12-01 10:00:00,not_a_number,Outgoing,356938035643809"
        )
        val badIns = CsvFormatMemoryEngine.inspectCsv("bad.csv", badLines.joinToString("\n").toByteArray(), badLines, emptyList())
        val badRes = RecordNormalizerAndValidator.normalizeAndValidate(
            1, 2, "bad.csv", 1000L, badIns.headers,
            listOf(2 to badLines[1], 3 to badLines[2]),
            ",", badIns.suggestedMapping, badIns.detectedDateFormat, badIns.detectedTimeFormat,
            DurationFormat.SECONDS, null
        )
        assertEquals(2, badRes.quality.invalidRecords)
        assertEquals(1, badRes.quality.incompleteRecords)
        assertEquals(75.0, badRes.quality.mandatoryCompletenessScore, 0.01)
        assertEquals(0.0, badRes.quality.durationValidityScore, 0.01)
        assertEquals(50.0, badRes.quality.dateTimeValidityScore, 0.01)
        assertTrue("Expected overall score < 65.0, got ${badRes.quality.overallScore}", badRes.quality.overallScore < 65.0)
        // Raw records are NEVER modified during validation
        assertEquals(badLines[1], badRes.records[0].originalRawRecord)
        assertEquals(badLines[2], badRes.records[1].originalRawRecord)
    }

    @Test
    fun test8_reportGeneratorIncludesAllThreeFeaturesAndCreatesValidXlsx() {
        val caseEntity = CdrCaseEntity(caseId = 1, caseName = "Case Alpha")
        val file = ImportedFileEntity(
            fileId = 1, caseId = 1, fileName = "jazz.csv",
            profileNameSnapshot = "Jazz Export v1", operatorName = "Jazz", qualityScore = 94.5
        )
        val quality = DataQualityReportEntity(
            fileId = 1, caseId = 1, overallScore = 94.5, completenessScore = 96.0, validityScore = 93.0,
            mandatoryCompletenessScore = 100.0, dateTimeValidityScore = 95.0, phoneValidityScore = 98.0,
            durationValidityScore = 90.0, eventTypeValidityScore = 92.0, consistencyScore = 90.0,
            totalRecords = 10, validRecords = 9, warningRecords = 1, invalidRecords = 0, incompleteRecords = 0, duplicateRecords = 1,
            normalizationWarningsJson = "[\"Minor warning: 1 unrecognized column\"]"
        )
        val comp = CrossFileComparisonEngine.compare(1, listOf(file), emptyList(), overlappingRecordsCount = 1)
        val payload = CaseReportPayload(caseEntity, listOf(file), comp, listOf(quality), emptyList(), emptyList())

        val lines = ReportGenerator.buildSummaryLines(payload).joinToString("\n")
        assertTrue(lines.contains("Jazz Export v1"))
        assertTrue(lines.contains("Number of Files Analyzed: 1"))
        assertTrue(lines.contains("SOURCE-WISE COMPARISON"))
        assertTrue(lines.contains("Duplicate Detection Summary"))
        assertTrue(lines.contains("Average Data Quality Score: 94.5"))
        assertTrue(lines.contains("Minor warning: 1 unrecognized column"))

        val tempXlsx = File.createTempFile("cdr_test_", ".xlsx")
        try {
            ReportGenerator.generateExcelXlsxReport(payload, tempXlsx)
            assertTrue(tempXlsx.exists() && tempXlsx.length() > 500)
            ZipFile(tempXlsx).use { zip ->
                assertNotNull(zip.getEntry("[Content_Types].xml"))
                assertNotNull(zip.getEntry("xl/workbook.xml"))
                assertNotNull(zip.getEntry("xl/worksheets/sheet1.xml"))
                assertNotNull(zip.getEntry("xl/worksheets/sheet5.xml"))
            }
        } finally {
            tempXlsx.delete()
        }
    }

    @Test
    fun test10_largeDatasetPerformance10000Rows() {
        val header = "Calling_Number,Called_Number,Date_Time,Duration,Event_Type"
        val rows = ArrayList<Pair<Int, String>>(10_000)
        for (i in 1..10_000) {
            val a = "0300%07d".format(i % 2000)
            val b = "0321%07d".format((i * 7) % 3000)
            val day = "%02d".format((i % 28) + 1)
            val raw = "$a,$b,2026-12-$day 10:15:00,${i % 300},Outgoing"
            rows.add((i + 1) to raw)
        }
        val ins = CsvFormatMemoryEngine.inspectCsv("large.csv", header.toByteArray(), listOf(header, rows[0].second), emptyList())
        val start = System.currentTimeMillis()
        val res = RecordNormalizerAndValidator.normalizeAndValidate(
            1, 1, "large.csv", start, ins.headers, rows,
            ",", ins.suggestedMapping, ins.detectedDateFormat, ins.detectedTimeFormat,
            DurationFormat.SECONDS, null
        )
        val withIds = res.records.mapIndexed { idx, r -> r.copy(recordId = (idx + 1).toLong()) }
        val dups = DuplicateDetectionEngine.detectDuplicates(1, withIds)
        val comp = CrossFileComparisonEngine.compare(
            1,
            listOf(ImportedFileEntity(fileId = 1, caseId = 1, fileName = "large.csv", qualityScore = res.quality.overallScore)),
            withIds,
            dups.crossFileOverlapCount
        )
        val elapsedMs = System.currentTimeMillis() - start

        assertEquals(10_000, res.records.size)
        assertEquals(10_000, comp.totalRecords)
        assertTrue("Expected < 15s for 10k rows, took ${elapsedMs}ms", elapsedMs < 15_000)
    }
}
