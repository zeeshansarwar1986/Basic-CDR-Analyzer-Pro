package com.cdr.analyzer

import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.engine.AutoColumnDetectionEngine
import com.cdr.analyzer.engine.InvestigationIntelligenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class InvestigationIntelligenceEngineTest {

    private fun ts(year: Int, month: Int, day: Int, hour: Int, min: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, min).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun headerDetectionFixesDirectionAndNetworkVolume() {
        val headers = listOf(
            "MSISDN", "B Number", "Call Type", "Direction", "Start Time", "End Time",
            "Duration Seconds", "IMSI", "IMEI", "LAC ID", "Cell ID", "Cell Sector",
            "Site ID", "Latitude", "Longitude", "Network Volume"
        )
        val res = AutoColumnDetectionEngine.detect(headers, emptyList())
        assertEquals(3, res.mapping.fieldToColumnIndex["EVENT_TYPE"]) // Direction beats Call Type!
        assertNull(res.mapping.fieldToColumnIndex["OPERATOR"]) // Network Volume must NOT map to OPERATOR!
        assertNull(res.mapping.fieldToColumnIndex["TIME"]) // End Time must NOT map when Start Time already mapped!
    }

    @Test
    fun computesAllSevenInvestigationModulesAccurately() {
        val records = listOf(
            CdrRecordEntity(
                recordId = 1, caseId = 1, sourceFileId = 1, originalFilename = "jazz.xlsx", originalRowNumber = 2,
                importDate = 0, originalRawRecord = "r1",
                callingNumber = "03001111111", calledNumber = "03212222222",
                callTimestamp = ts(2026, 12, 1, 10, 0), durationSeconds = 120, eventType = "OUTGOING",
                imei = "356938035643809", imsi = "410011111111111", cellId = "C1", lac = "100",
                location = "Kot Addu", latitude = 30.507, longitude = 70.956
            ),
            CdrRecordEntity(
                recordId = 2, caseId = 1, sourceFileId = 1, originalFilename = "jazz.xlsx", originalRowNumber = 3,
                importDate = 0, originalRawRecord = "r2",
                callingNumber = "03212222222", calledNumber = "03001111111",
                callTimestamp = ts(2026, 12, 1, 23, 30), durationSeconds = 300, eventType = "INCOMING",
                imei = "356938035643809", imsi = "410012222222222", cellId = "C2", lac = "100",
                location = "Layyah", latitude = 30.697, longitude = 70.943
            ),
            CdrRecordEntity(
                recordId = 3, caseId = 1, sourceFileId = 2, originalFilename = "zong.xlsx", originalRowNumber = 2,
                importDate = 0, originalRawRecord = "r3",
                callingNumber = "03001111111", calledNumber = "03212222222",
                callTimestamp = ts(2026, 12, 3, 2, 15), durationSeconds = 900, eventType = "OUTGOING",
                imei = "356938035643800", imsi = "410011111111111", cellId = "C1", lac = "100",
                location = "Kot Addu", latitude = 30.507, longitude = 70.956
            )
        )

        val inv = InvestigationIntelligenceEngine.analyze(1, records)

        // 1. Call Intelligence
        assertEquals(1, inv.call.incomingCalls)
        assertEquals(2, inv.call.outgoingCalls)
        assertEquals(3, inv.call.answeredCalls)
        assertEquals(1320L, inv.call.totalDurationSeconds)
        assertEquals(900L, inv.call.longestCall?.durationSeconds)
        assertEquals(120L, inv.call.shortestAnsweredCall?.durationSeconds)
        assertEquals(1, inv.call.repeatedPairs.size)

        // 2. Contact Intelligence
        assertEquals(2, inv.contacts.totalUniqueContacts)
        assertEquals(2, inv.contacts.commonContactsCount)

        // 3. Timeline Intelligence
        assertEquals(1, inv.timeline.dayActivityCount)
        assertEquals(2, inv.timeline.nightActivityCount)
        assertTrue(inv.timeline.longestSilenceGaps.isNotEmpty())

        // 4. Device & SIM Intelligence
        assertEquals(2, inv.devices.imeiList.size)
        assertEquals(2, inv.devices.imsiList.size)
        assertEquals(1, inv.devices.imeisWithMultipleImsis.size)
        assertEquals(1, inv.devices.imsisWithMultipleImeis.size)
        assertTrue(inv.devices.changeHistory.isNotEmpty())

        // 5. Tower & Network Intelligence
        assertEquals(2, inv.network.uniqueCellCount)
        assertEquals(2, inv.network.geoPointCount)
        assertTrue(inv.network.transitions.isNotEmpty())
        assertTrue(inv.network.disclaimer.contains("NOT exact GPS"))

        // 6. Communication Network Graph
        assertEquals(2, inv.graph.nodes.size)
        assertEquals(1, inv.graph.edges.size)
        assertNotNull(inv.graph.centralHubNumber)

        // 7. Anomaly Indicators & Disclaimer
        val recordsWithNightAnomaly = records + CdrRecordEntity(
            recordId = 4, caseId = 1, sourceFileId = 2, originalFilename = "zong.xlsx", originalRowNumber = 3,
            importDate = 0, originalRawRecord = "r4",
            callingNumber = "03001111111", calledNumber = "03212222222",
            callTimestamp = ts(2026, 12, 3, 3, 45), durationSeconds = 45, eventType = "OUTGOING"
        )
        val invWithNight = InvestigationIntelligenceEngine.analyze(1, recordsWithNightAnomaly)
        assertTrue(invWithNight.anomalies.items.any { it.category == "NIGHT_ACTIVITY" })
    }
}
