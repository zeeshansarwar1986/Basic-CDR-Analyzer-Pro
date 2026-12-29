package com.cdr.analyzer

import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.TowerCoordinateEntity
import com.cdr.analyzer.data.local.entity.TowerReferenceEntity
import com.cdr.analyzer.data.model.TowerFilterState
import com.cdr.analyzer.data.model.TowerVerificationStatus
import com.cdr.analyzer.engine.TowerIntelligenceEngine
import com.cdr.analyzer.report.TowerReportGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipFile

class TowerIntelligenceEngineTest {

    private fun ts(y: Int, m: Int, d: Int, h: Int, min: Int = 0): Long =
        LocalDateTime.of(y, m, d, h, min).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun matchesLacTacProtectsVerifiedAndExportsReport() {
        val refs = listOf(
            TowerReferenceEntity(
                towerId = 10, mcc = "410", mnc = "01", lac = "43602", cellId = "14342",
                operatorName = "Zong", networkTechnology = "3G", locationName = "Layyah Site",
                coordinateSource = "Verified Registry", verificationStatus = "VERIFIED"
            ),
            TowerReferenceEntity(
                towerId = 20, mcc = "410", mnc = "01", tac = "9001", cellId = "204B301",
                operatorName = "Jazz", networkTechnology = "4G", locationName = "Kot Addu 4G",
                coordinateSource = "Verified Registry", verificationStatus = "VERIFIED"
            )
        )
        val coords = listOf(
            TowerCoordinateEntity(coordId = 1, towerId = 10, latitude = 30.69795, longitude = 70.94308, coordinateSource = "Verified Registry", verificationStatus = "VERIFIED"),
            TowerCoordinateEntity(coordId = 2, towerId = 20, latitude = 30.50725, longitude = 70.956185, coordinateSource = "Verified Registry", verificationStatus = "VERIFIED")
        )
        val records = listOf(
            CdrRecordEntity(
                recordId = 1, caseId = 1, sourceFileId = 1, originalFilename = "zong.xlsx", originalRowNumber = 2,
                importDate = 0, originalRawRecord = "r1",
                callingNumber = "03128801414", calledNumber = "03001112222",
                callTimestamp = ts(2026, 12, 1, 9, 0), durationSeconds = 120, eventType = "OUTGOING",
                imsi = "410011234567890", lac = "43602", cellId = "14342"
            ),
            CdrRecordEntity(
                recordId = 2, caseId = 1, sourceFileId = 2, originalFilename = "jazz.xlsx", originalRowNumber = 3,
                importDate = 0, originalRawRecord = "r2",
                callingNumber = "03036270852", calledNumber = "03116668542",
                callTimestamp = ts(2026, 12, 2, 14, 0), durationSeconds = 60, eventType = "INCOMING",
                imsi = "410011234567890", lac = "9001", cellId = "204B301", location = "Kot Addu (4G)"
            ),
            CdrRecordEntity(
                recordId = 3, caseId = 1, sourceFileId = 2, originalFilename = "jazz.xlsx", originalRowNumber = 4,
                importDate = 0, originalRawRecord = "r3",
                callingNumber = "03036270852", calledNumber = "03459998888",
                callTimestamp = ts(2026, 12, 3, 20, 0), durationSeconds = 30, eventType = "OUTGOING",
                imsi = "410011234567890", lac = "77777", cellId = "99999"
            )
        )

        val dash = TowerIntelligenceEngine.buildDashboard(records, refs, coords)
        assertEquals(3, dash.totalDetectedTowers)
        assertEquals(2, dash.verifiedTowersCount)
        assertEquals(1, dash.unavailableLocationsCount)
        assertEquals(3, dash.totalAssociatedRecords)
        assertEquals("Tower Location Not Available", dash.unmatchedTowers.first().locationLabel)
        assertEquals(TowerVerificationStatus.UNAVAILABLE, dash.unmatchedTowers.first().verificationStatus)

        // Verified coordinate overwrite protection
        assertFalse(TowerIntelligenceEngine.mayOverwrite("VERIFIED", incomingVerified = false))
        assertTrue(TowerIntelligenceEngine.mayOverwrite("VERIFIED", incomingVerified = true))
        assertTrue(TowerIntelligenceEngine.mayOverwrite("UNVERIFIED", incomingVerified = false))

        // Phone number + direction simultaneous filter
        val filtered = TowerIntelligenceEngine.buildDashboard(
            records, refs, coords,
            TowerFilterState(phoneNumber = "03036270852", includeOutgoing = false)
        )
        assertEquals(1, filtered.totalAssociatedRecords)
        assertEquals("204B301", filtered.mappedTowers.first().cellId)

        // Date range + event type filter (only 2026-12-01..2026-12-02 and INCOMING only)
        val dateFiltered = TowerIntelligenceEngine.buildDashboard(
            records, refs, coords,
            TowerFilterState(dateFrom = "2026-12-01", dateTo = "2026-12-02", includeOutgoing = false, includeIncoming = true, includeSms = false)
        )
        assertEquals(1, dateFiltered.totalAssociatedRecords)
        assertEquals("204B301", dateFiltered.mappedTowers.first().cellId)

        // Daily & hourly call activity populated on selected tower
        val t4g = dash.mappedTowers.first { it.cellId == "204B301" }
        assertEquals(1, t4g.dailyCounts["2026-12-02"])
        assertEquals(1, t4g.hourlyCounts[14])

        // Timeline sync keys exist in mapped + unmatched towers
        val allKeys = (dash.mappedTowers + dash.unmatchedTowers).map { it.compositeKey }.toSet()
        assertTrue(dash.timelineEvents.all { it.towerCompositeKey in allKeys })

        // Report text & Excel export check
        val reportLines = TowerReportGenerator.buildLines("Case Alpha", "03036270852", dash).joinToString("\n")
        assertTrue(reportLines.contains("NOT exact GPS"))
        assertTrue(reportLines.contains("Tower Location Not Available"))

        val tmp = File.createTempFile("tower_report_", ".xlsx")
        try {
            TowerReportGenerator.exportXlsx("Case Alpha", null, dash, tmp)
            ZipFile(tmp).use { zip ->
                assertNotNull(zip.getEntry("xl/workbook.xml"))
                assertNotNull(zip.getEntry("xl/worksheets/sheet1.xml"))
                assertNotNull(zip.getEntry("xl/worksheets/sheet3.xml"))
            }
        } finally {
            tmp.delete()
        }

        // Offline KML export check
        val tmpKml = File.createTempFile("tower_map_", ".kml")
        try {
            TowerReportGenerator.exportKml("Case Alpha", dash, tmpKml)
            val kml = tmpKml.readText(Charsets.UTF_8)
            assertTrue(kml.contains("<kml"))
            assertTrue(kml.contains("<Placemark>"))
            assertTrue(kml.contains("70.956185,30.50725,0"))
            assertTrue(kml.contains("NOT exact GPS"))
        } finally {
            tmpKml.delete()
        }

        // Offline self-contained Interactive HTML Map export check
        val tmpHtml = File.createTempFile("tower_map_", ".html")
        try {
            TowerReportGenerator.exportInteractiveHtmlMap("Case Alpha", dash, tmpHtml)
            val html = tmpHtml.readText(Charsets.UTF_8)
            assertTrue(html.contains("<!DOCTYPE html>"))
            assertTrue(html.contains("204B301"))
            assertTrue(html.contains("Tower Location Not Available"))
            assertTrue(html.contains("NOT exact GPS"))
        } finally {
            tmpHtml.delete()
        }
    }

    @Test
    fun parsesTowerReferenceCsvRowsAndRejectsBadCoordinates() {
        val headers = listOf("MCC", "MNC", "LAC", "Cell ID", "Latitude", "Longitude", "Operator")
        val rows = listOf(
            listOf("410", "01", "43602", "14342", "30.6979", "70.9430", "Zong"),
            listOf("410", "01", "43602", "14343", "195.0", "70.9430", "Zong"), // invalid lat
            listOf("410", "01", "43602", "", "30.50", "70.95", "Zong") // missing cell
        )
        val (valid, invalidCount) = TowerIntelligenceEngine.parseReferenceRows(headers, rows, "OpenCell", markVerified = true)
        assertEquals(1, valid.size)
        assertEquals(2, invalidCount)
        assertTrue(valid.first().isVerified)
    }

    @Test
    fun extractsAllTowerIdentifiersAndPreventsGlobalCellIdCollision() {
        val headers = listOf("A_Party", "B_Party", "MCC", "MNC", "LAC", "TAC", "Cell ID", "CGI", "ECGI", "eNodeB ID", "gNodeB ID")
        val detection = com.cdr.analyzer.engine.AutoColumnDetectionEngine.detect(headers, emptyList())
        val mapped = detection.mapping.fieldToColumnIndex
        assertEquals(2, mapped[com.cdr.analyzer.data.model.CdrField.MCC.name])
        assertEquals(3, mapped[com.cdr.analyzer.data.model.CdrField.MNC.name])
        assertEquals(4, mapped[com.cdr.analyzer.data.model.CdrField.LAC.name])
        assertEquals(5, mapped[com.cdr.analyzer.data.model.CdrField.TAC.name])
        assertEquals(6, mapped[com.cdr.analyzer.data.model.CdrField.CELL_ID.name])
        assertEquals(7, mapped[com.cdr.analyzer.data.model.CdrField.CGI.name])
        assertEquals(8, mapped[com.cdr.analyzer.data.model.CdrField.ECGI.name])
        assertEquals(9, mapped[com.cdr.analyzer.data.model.CdrField.ENODEB_ID.name])
        assertEquals(10, mapped[com.cdr.analyzer.data.model.CdrField.GNODEB_ID.name])

        val rec5g = CdrRecordEntity(
            recordId = 101, caseId = 1, sourceFileId = 1, originalFilename = "nr.csv", originalRowNumber = 2,
            importDate = 0,
            originalRawRecord = """{"MCC":"410","MNC":"04","TAC":"5501","ECGI":"410-04-5501-204B301","eNodeB_ID":"7812","gNodeB_ID":"90041"}""",
            callingNumber = "03001112222", calledNumber = "03121112222",
            cellId = "204B301", operatorName = "Zong"
        )
        val key = TowerIntelligenceEngine.extractTowerKey(rec5g)
        assertNotNull(key)
        assertEquals("410", key!!.mcc)
        assertEquals("04", key.mnc)
        assertEquals("5501", key.tac)
        assertEquals("204B301", key.cellId)
        assertEquals("410-04-5501-204B301", key.ecgi)
        assertEquals("7812", key.eNodeBId)
        assertEquals("90041", key.gNodeBId)
        assertEquals("5G", key.networkTechnology)
        assertEquals("Zong", key.operatorName)

        // Same Cell ID under two different LACs must NOT match the wrong tower
        val refs = listOf(
            TowerReferenceEntity(towerId = 1, mcc = "410", mnc = "01", lac = "100", cellId = "555", operatorName = "Jazz"),
            TowerReferenceEntity(towerId = 2, mcc = "410", mnc = "04", lac = "200", cellId = "555", operatorName = "Zong")
        )
        val mismatchKey = TowerIntelligenceEngine.extractTowerKey(
            CdrRecordEntity(
                recordId = 102, caseId = 1, sourceFileId = 1, originalFilename = "x.csv", originalRowNumber = 3,
                importDate = 0, originalRawRecord = "", imsi = "410031234567890", lac = "300", cellId = "555"
            )
        )!!
        assertEquals(null, TowerIntelligenceEngine.matchTower(mismatchKey, refs))
    }
}
