package com.cdr.analyzer

import com.cdr.analyzer.engine.CsvFormatMemoryEngine
import com.cdr.analyzer.engine.RecordNormalizerAndValidator
import com.cdr.analyzer.engine.XlsxParserUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RealXlsxCdrTest {

    @Test
    fun columnRefConversionHandlesSingleAndMultiLetterColumns() {
        assertEquals(0, XlsxParserUtils.columnRefToIndex("A1"))
        assertEquals(5, XlsxParserUtils.columnRefToIndex("F2"))
        assertEquals(6, XlsxParserUtils.columnRefToIndex("G2"))
        assertEquals(25, XlsxParserUtils.columnRefToIndex("Z10"))
        assertEquals(26, XlsxParserUtils.columnRefToIndex("AA1"))
    }

    @Test
    fun parsesAllFourRealUploadedCdrXlsxFiles() {
        val dir = File("/home/antigravity/upload/fc7a69a8-bf2c-4adc-930b-d4601e238d16")
        if (!dir.exists()) return
        val xlsxFiles = dir.listFiles { f -> f.name.endsWith(".xlsx") }?.sortedBy { it.name } ?: return
        assertTrue("Expected 4 uploaded xlsx files", xlsxFiles.size == 4)

        for (file in xlsxFiles) {
            val rows = file.inputStream().use { XlsxParserUtils.readFirstSheetRows(it) }
            assertTrue("${file.name} should have header + data rows", rows.size >= 2)

            val csvLines = rows.map { (_, cells) -> XlsxParserUtils.rowToCsvLine(cells) }
            val inspection = CsvFormatMemoryEngine.inspectCsv(
                fileName = file.name,
                sampleBytes = ByteArray(0),
                sampleLines = csvLines.take(35),
                savedProfiles = emptyList()
            )
            assertTrue(
                "${file.name} mapping confidence too low: ${inspection.mappingConfidence}, mapped=${inspection.suggestedMapping.fieldToColumnIndex}",
                inspection.mappingConfidence >= 0.70
            )
            assertTrue(
                "${file.name} missing CALLING_NUMBER in ${inspection.suggestedMapping.fieldToColumnIndex}",
                "CALLING_NUMBER" in inspection.suggestedMapping.fieldToColumnIndex
            )
            assertTrue(
                "${file.name} missing CALLED_NUMBER in ${inspection.suggestedMapping.fieldToColumnIndex}",
                "CALLED_NUMBER" in inspection.suggestedMapping.fieldToColumnIndex
            )

            val dataRows = rows.drop(1).map { (rNum, cells) -> rNum to XlsxParserUtils.rowToCsvLine(cells) }
            val validated = RecordNormalizerAndValidator.normalizeAndValidate(
                caseId = 1,
                fileId = 1,
                fileName = file.name,
                importDate = System.currentTimeMillis(),
                headers = inspection.headers,
                rawRows = dataRows,
                delimiter = ",",
                mapping = inspection.suggestedMapping,
                dateFormat = inspection.detectedDateFormat,
                timeFormat = inspection.detectedTimeFormat,
                durationFormat = inspection.detectedDurationFormat,
                defaultOperator = null
            )
            assertEquals("${file.name} record count mismatch", dataRows.size, validated.records.size)
            println("REAL_XLSX_OK | ${file.name} | rows=${validated.records.size} | conf=${"%.0f".format(inspection.mappingConfidence * 100)}% | quality=${validated.quality.overallScore} | valid=${validated.quality.validRecords} warn=${validated.quality.warningRecords} inv=${validated.quality.invalidRecords} | mapped=${inspection.suggestedMapping.fieldToColumnIndex}")
        }
    }
}
