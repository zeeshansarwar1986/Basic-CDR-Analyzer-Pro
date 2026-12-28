package com.cdr.analyzer.engine

import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.model.AnomalyItem
import com.cdr.analyzer.data.model.AnomalyReport
import com.cdr.analyzer.data.model.AnomalySeverity
import com.cdr.analyzer.data.model.CallEventRef
import com.cdr.analyzer.data.model.CallIntelligenceReport
import com.cdr.analyzer.data.model.ContactIntelligenceReport
import com.cdr.analyzer.data.model.ContactStat
import com.cdr.analyzer.data.model.DeviceChangeEvent
import com.cdr.analyzer.data.model.DeviceIntelligenceReport
import com.cdr.analyzer.data.model.DuplicateHandlingMode
import com.cdr.analyzer.data.model.GraphEdge
import com.cdr.analyzer.data.model.GraphNode
import com.cdr.analyzer.data.model.IdentifierLink
import com.cdr.analyzer.data.model.InvestigationSummary
import com.cdr.analyzer.data.model.NetworkGraphReport
import com.cdr.analyzer.data.model.NetworkIntelligenceReport
import com.cdr.analyzer.data.model.PeriodCount
import com.cdr.analyzer.data.model.RepeatedCallPair
import com.cdr.analyzer.data.model.SilenceGap
import com.cdr.analyzer.data.model.TimelineIntelligenceReport
import com.cdr.analyzer.data.model.TowerTransition
import com.cdr.analyzer.data.model.TowerUsage
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin Investigation Intelligence Engine.
 * Computes all 7 investigative analytics modules from normalized CDR records
 * without ever modifying original raw records.
 */
object InvestigationIntelligenceEngine {

    private val DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC)
    private val MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM").withZone(ZoneOffset.UTC)

    fun analyze(
        caseId: Long,
        allRecords: List<CdrRecordEntity>,
        duplicateMode: DuplicateHandlingMode = DuplicateHandlingMode.MARK_PROBABLE,
        specificDateFilter: String? = null
    ): InvestigationSummary {
        val baseRecords = when (duplicateMode) {
            DuplicateHandlingMode.EXCLUDE_CONFIRMED_FROM_ANALYSIS ->
                allRecords.filter { !it.isExcludedFromAnalysis && !it.isConfirmedDuplicate }
            else -> allRecords
        }
        val records = if (!specificDateFilter.isNullOrBlank()) {
            baseRecords.filter { r ->
                val ts = r.callTimestamp ?: return@filter false
                DAY_FMT.format(Instant.ofEpochMilli(ts)) == specificDateFilter
            }
        } else baseRecords

        val call = computeCallIntelligence(records)
        val contacts = computeContactIntelligence(records)
        val timeline = computeTimelineIntelligence(records)
        val devices = computeDeviceIntelligence(records)
        val network = computeNetworkIntelligence(records)
        val graph = computeNetworkGraph(records)
        val anomalies = computeAnomalies(records, contacts, timeline, call)

        return InvestigationSummary(
            caseId = caseId,
            totalRecords = records.size,
            call = call,
            contacts = contacts,
            timeline = timeline,
            devices = devices,
            network = network,
            graph = graph,
            anomalies = anomalies
        )
    }

    // ---- 1. Call Intelligence ----
    private fun computeCallIntelligence(records: List<CdrRecordEntity>): CallIntelligenceReport {
        var incoming = 0
        var outgoing = 0
        var missed = 0
        var answered = 0
        var sms = 0
        var data = 0
        var totalDur = 0L
        var durCount = 0

        var longest: CdrRecordEntity? = null
        var shortestAnswered: CdrRecordEntity? = null
        var first: CdrRecordEntity? = null
        var last: CdrRecordEntity? = null
        val pairMap = HashMap<String, Pair<Int, Long>>()

        for (r in records) {
            when (r.eventType) {
                "INCOMING" -> incoming++
                "OUTGOING" -> outgoing++
                "MISSED" -> missed++
                "SMS_IN", "SMS_OUT" -> sms++
                "DATA" -> data++
            }
            val dur = r.durationSeconds ?: 0L
            if (r.eventType == "INCOMING" || r.eventType == "OUTGOING") {
                if (dur > 0) {
                    answered++
                    if (shortestAnswered == null || dur < (shortestAnswered.durationSeconds ?: Long.MAX_VALUE)) {
                        shortestAnswered = r
                    }
                }
            }
            if (dur > 0) {
                totalDur += dur
                durCount++
                if (longest == null || dur > (longest.durationSeconds ?: -1L)) {
                    longest = r
                }
            }
            val ts = r.callTimestamp
            if (ts != null) {
                if (first == null || ts < (first.callTimestamp ?: Long.MAX_VALUE)) first = r
                if (last == null || ts > (last.callTimestamp ?: Long.MIN_VALUE)) last = r
            }
            val a = r.callingNumber
            val b = r.calledNumber
            if (!a.isNullOrBlank() && !b.isNullOrBlank()) {
                val key = "$a->$b"
                val cur = pairMap[key] ?: (0 to 0L)
                pairMap[key] = (cur.first + 1) to (cur.second + dur)
            }
        }

        val repeated = pairMap.entries
            .filter { it.value.first >= 2 }
            .map { (k, v) ->
                val parts = k.split("->")
                RepeatedCallPair(parts[0], parts.getOrElse(1) { "" }, v.first, v.second)
            }
            .sortedWith(compareByDescending<RepeatedCallPair> { it.count }.thenByDescending { it.totalDurationSeconds })
            .take(20)

        val avgDur = if (durCount > 0) round1(totalDur.toDouble() / durCount) else 0.0

        return CallIntelligenceReport(
            incomingCalls = incoming,
            outgoingCalls = outgoing,
            missedCalls = missed,
            answeredCalls = answered,
            smsCount = sms,
            dataCount = data,
            totalDurationSeconds = totalDur,
            averageDurationSeconds = avgDur,
            longestCall = longest?.toRef(),
            shortestAnsweredCall = shortestAnswered?.toRef(),
            firstCall = first?.toRef(),
            lastCall = last?.toRef(),
            repeatedPairs = repeated
        )
    }

    // ---- 2. Contact Intelligence ----
    private fun computeContactIntelligence(records: List<CdrRecordEntity>): ContactIntelligenceReport {
        val timestamps = records.mapNotNull { it.callTimestamp }
        val minTs = timestamps.minOrNull()
        val maxTs = timestamps.maxOrNull()
        val splitTs = if (minTs != null && maxTs != null && maxTs > minTs) {
            minTs + ((maxTs - minTs) * 0.70).toLong()
        } else null

        data class Acc(
            var total: Int = 0,
            var incoming: Int = 0,
            var outgoing: Int = 0,
            var dur: Long = 0L,
            var first: Long? = null,
            var last: Long? = null,
            val files: MutableSet<Long> = HashSet(),
            var earlyCount: Int = 0,
            var recentCount: Int = 0
        )

        val map = HashMap<String, Acc>()
        for (r in records) {
            val dur = r.durationSeconds ?: 0L
            val ts = r.callTimestamp
            val nums = listOfNotNull(r.callingNumber, r.calledNumber).distinct()
            for (n in nums) {
                if (n.equals("internet", ignoreCase = true)) continue
                val acc = map.getOrPut(n) { Acc() }
                acc.total++
                if (r.eventType == "INCOMING") acc.incoming++
                if (r.eventType == "OUTGOING") acc.outgoing++
                acc.dur += dur
                acc.files.add(r.sourceFileId)
                if (ts != null) {
                    if (acc.first == null || ts < acc.first!!) acc.first = ts
                    if (acc.last == null || ts > acc.last!!) acc.last = ts
                    if (splitTs != null) {
                        if (ts >= splitTs) acc.recentCount++ else acc.earlyCount++
                    }
                }
            }
        }

        val allStats = map.entries.map { (num, a) ->
            val isNew = splitTs != null && a.first != null && a.first!! >= splitTs
            val isDormant = splitTs != null && a.last != null && a.last!! < splitTs && a.earlyCount >= 2
            val isSpike = splitTs != null && a.recentCount >= 4 && a.recentCount >= a.earlyCount * 2
            ContactStat(
                phoneNumber = num,
                totalCalls = a.total,
                incomingCalls = a.incoming,
                outgoingCalls = a.outgoing,
                totalDurationSeconds = a.dur,
                firstSeen = a.first,
                lastSeen = a.last,
                fileCount = a.files.size,
                isCommonAcrossFiles = a.files.size >= 2,
                isNewRecent = isNew,
                isDormant = isDormant,
                hasFrequencySpike = isSpike
            )
        }.sortedWith(compareByDescending<ContactStat> { it.totalCalls }.thenByDescending { it.totalDurationSeconds })

        return ContactIntelligenceReport(
            totalUniqueContacts = allStats.size,
            topContacts = allStats.take(50),
            commonContactsCount = allStats.count { it.isCommonAcrossFiles },
            newContacts = allStats.filter { it.isNewRecent }.take(20),
            dormantContacts = allStats.filter { it.isDormant }.take(20),
            spikedContacts = allStats.filter { it.hasFrequencySpike }.take(20)
        )
    }

    // ---- 3. Timeline Intelligence ----
    private fun computeTimelineIntelligence(records: List<CdrRecordEntity>): TimelineIntelligenceReport {
        val daily = sortedMapOf<String, Pair<Int, Long>>()
        val weekly = sortedMapOf<String, Pair<Int, Long>>()
        val monthly = sortedMapOf<String, Pair<Int, Long>>()
        val hourly = IntArray(24)
        var dayCount = 0
        var nightCount = 0
        var earlyNight = 0
        var earlyTotal = 0
        var lateNight = 0
        var lateTotal = 0

        val timed = records.mapNotNull { r -> r.callTimestamp?.let { it to (r.durationSeconds ?: 0L) } }
            .sortedBy { it.first }
        val midTs = if (timed.size >= 2) timed[timed.size / 2].first else null
        val weekFields = WeekFields.of(Locale.ENGLISH)

        for ((ts, dur) in timed) {
            val zdt = Instant.ofEpochMilli(ts).atZone(ZoneOffset.UTC)
            val dayKey = DAY_FMT.format(zdt)
            val weekKey = "${zdt.get(weekFields.weekBasedYear())}-W%02d".format(zdt.get(weekFields.weekOfWeekBasedYear()))
            val monthKey = MONTH_FMT.format(zdt)

            daily[dayKey] = ((daily[dayKey]?.first ?: 0) + 1) to ((daily[dayKey]?.second ?: 0L) + dur)
            weekly[weekKey] = ((weekly[weekKey]?.first ?: 0) + 1) to ((weekly[weekKey]?.second ?: 0L) + dur)
            monthly[monthKey] = ((monthly[monthKey]?.first ?: 0) + 1) to ((monthly[monthKey]?.second ?: 0L) + dur)

            val hr = zdt.hour
            hourly[hr]++
            val isNight = hr >= 22 || hr < 6
            if (isNight) nightCount++ else dayCount++

            if (midTs != null) {
                if (ts < midTs) {
                    earlyTotal++
                    if (isNight) earlyNight++
                } else {
                    lateTotal++
                    if (isNight) lateNight++
                }
            }
        }

        val gaps = ArrayList<SilenceGap>()
        for (i in 1 until timed.size) {
            val diffMs = timed[i].first - timed[i - 1].first
            val hours = diffMs / 3_600_000.0
            if (hours >= 2.0) {
                gaps.add(SilenceGap(timed[i - 1].first, timed[i].first, round1(hours)))
            }
        }
        val topGaps = gaps.sortedByDescending { it.gapHours }.take(10)

        val totalTimed = dayCount + nightCount
        val nightPct = if (totalTimed > 0) round1((nightCount.toDouble() / totalTimed) * 100.0) else 0.0

        val shiftSummary = if (earlyTotal >= 3 && lateTotal >= 3) {
            val eRatio = (earlyNight.toDouble() / earlyTotal) * 100.0
            val lRatio = (lateNight.toDouble() / lateTotal) * 100.0
            val delta = lRatio - eRatio
            when {
                delta >= 15.0 -> "Night activity increased (+${round1(delta)}%) in the recent half."
                delta <= -15.0 -> "Night activity decreased (${round1(delta)}%) in the recent half."
                else -> "Day/Night communication pattern remained relatively stable."
            }
        } else {
            "Insufficient timeline span to evaluate pattern shifts."
        }

        return TimelineIntelligenceReport(
            daily = daily.map { PeriodCount(it.key, it.value.first, it.value.second) },
            weekly = weekly.map { PeriodCount(it.key, it.value.first, it.value.second) },
            monthly = monthly.map { PeriodCount(it.key, it.value.first, it.value.second) },
            hourlyCounts = hourly.toList(),
            dayActivityCount = dayCount,
            nightActivityCount = nightCount,
            nightActivityPercent = nightPct,
            longestSilenceGaps = topGaps,
            timingShiftSummary = shiftSummary
        )
    }

    // ---- 4. Device & SIM Intelligence ----
    private fun computeDeviceIntelligence(records: List<CdrRecordEntity>): DeviceIntelligenceReport {
        data class Acc(
            var count: Int = 0,
            val linked: MutableSet<String> = HashSet(),
            val files: MutableSet<String> = HashSet(),
            var first: Long? = null,
            var last: Long? = null
        )

        val imeiMap = HashMap<String, Acc>()
        val imsiMap = HashMap<String, Acc>()

        for (r in records) {
            val ts = r.callTimestamp
            val imei = r.imei?.takeIf { it.isNotBlank() }
            val imsi = r.imsi?.takeIf { it.isNotBlank() }
            if (imei != null) {
                val a = imeiMap.getOrPut(imei) { Acc() }
                a.count++
                imsi?.let { a.linked.add(it) }
                a.files.add(r.originalFilename)
                if (ts != null) {
                    if (a.first == null || ts < a.first!!) a.first = ts
                    if (a.last == null || ts > a.last!!) a.last = ts
                }
            }
            if (imsi != null) {
                val a = imsiMap.getOrPut(imsi) { Acc() }
                a.count++
                imei?.let { a.linked.add(it) }
                a.files.add(r.originalFilename)
                if (ts != null) {
                    if (a.first == null || ts < a.first!!) a.first = ts
                    if (a.last == null || ts > a.last!!) a.last = ts
                }
            }
        }

        val imeiLinks = imeiMap.map { (id, a) ->
            IdentifierLink(id, a.count, a.linked.toList(), a.files.toList(), a.first, a.last)
        }.sortedByDescending { it.usageCount }

        val imsiLinks = imsiMap.map { (id, a) ->
            IdentifierLink(id, a.count, a.linked.toList(), a.files.toList(), a.first, a.last)
        }.sortedByDescending { it.usageCount }

        // Detect chronological IMEI / IMSI changes per file
        val changes = ArrayList<DeviceChangeEvent>()
        val sortedByTime = records.filter { it.callTimestamp != null }.sortedBy { it.callTimestamp }
        var prevImei: String? = null
        var prevImsi: String? = null
        for (r in sortedByTime) {
            val ts = r.callTimestamp ?: continue
            val imei = r.imei?.takeIf { it.isNotBlank() }
            val imsi = r.imsi?.takeIf { it.isNotBlank() }
            if (imei != null) {
                if (prevImei != null && prevImei != imei) {
                    changes.add(DeviceChangeEvent(ts, "IMEI_CHANGE", prevImei, imei, r.originalFilename, r.originalRowNumber))
                }
                prevImei = imei
            }
            if (imsi != null) {
                if (prevImsi != null && prevImsi != imsi) {
                    changes.add(DeviceChangeEvent(ts, "IMSI_CHANGE", prevImsi, imsi, r.originalFilename, r.originalRowNumber))
                }
                prevImsi = imsi
            }
        }

        return DeviceIntelligenceReport(
            imeiList = imeiLinks,
            imsiList = imsiLinks,
            imeisWithMultipleImsis = imeiLinks.filter { it.linkedValues.size >= 2 },
            imsisWithMultipleImeis = imsiLinks.filter { it.linkedValues.size >= 2 },
            changeHistory = changes.take(50)
        )
    }

    // ---- 5. Tower & Network Intelligence ----
    private fun computeNetworkIntelligence(records: List<CdrRecordEntity>): NetworkIntelligenceReport {
        data class Acc(
            var lac: String? = null,
            var location: String? = null,
            var lat: Double? = null,
            var lon: Double? = null,
            var count: Int = 0,
            var dur: Long = 0L,
            var first: Long? = null,
            var last: Long? = null
        )

        val towerMap = HashMap<String, Acc>()
        val lacSet = HashSet<String>()

        for (r in records) {
            val cell = r.cellId?.takeIf { it.isNotBlank() } ?: continue
            r.lac?.takeIf { it.isNotBlank() }?.let { lacSet.add(it) }
            val a = towerMap.getOrPut(cell) { Acc() }
            if (a.lac == null) a.lac = r.lac
            if (a.location == null) a.location = r.location
            if (a.lat == null) a.lat = r.latitude
            if (a.lon == null) a.lon = r.longitude
            a.count++
            a.dur += r.durationSeconds ?: 0L
            val ts = r.callTimestamp
            if (ts != null) {
                if (a.first == null || ts < a.first!!) a.first = ts
                if (a.last == null || ts > a.last!!) a.last = ts
            }
        }

        val towers = towerMap.map { (cell, a) ->
            TowerUsage(cell, a.lac, a.location, a.lat, a.lon, a.count, a.dur, a.first, a.last)
        }.sortedByDescending { it.usageCount }

        val transitionsMap = HashMap<String, Int>()
        val timedCells = records.filter { it.callTimestamp != null && !it.cellId.isNullOrBlank() }
            .sortedBy { it.callTimestamp }
        for (i in 1 until timedCells.size) {
            val prev = timedCells[i - 1].cellId!!
            val curr = timedCells[i].cellId!!
            if (prev != curr) {
                val key = "$prev->$curr"
                transitionsMap[key] = (transitionsMap[key] ?: 0) + 1
            }
        }
        val transitions = transitionsMap.entries
            .map { (k, count) ->
                val p = k.split("->")
                TowerTransition(p[0], p.getOrElse(1) { "" }, count)
            }
            .sortedByDescending { it.count }
            .take(25)

        return NetworkIntelligenceReport(
            towers = towers,
            transitions = transitions,
            uniqueCellCount = towers.size,
            uniqueLacCount = lacSet.size,
            geoPointCount = towers.count { it.latitude != null && it.longitude != null }
        )
    }

    // ---- 6. Communication Network Graph ----
    private fun computeNetworkGraph(records: List<CdrRecordEntity>): NetworkGraphReport {
        val edgeMap = HashMap<String, Pair<Int, Long>>()
        val nodeInteractions = HashMap<String, Int>()
        val nodeDuration = HashMap<String, Long>()
        val nodeNeighbors = HashMap<String, MutableSet<String>>()
        val nodeFiles = HashMap<String, MutableSet<Long>>()

        for (r in records) {
            val a = r.callingNumber?.takeIf { it.isNotBlank() && !it.equals("internet", true) } ?: continue
            val b = r.calledNumber?.takeIf { it.isNotBlank() && !it.equals("internet", true) } ?: continue
            if (a == b) continue
            val dur = r.durationSeconds ?: 0L
            val key = if (a <= b) "$a|$b" else "$b|$a"
            val cur = edgeMap[key] ?: (0 to 0L)
            edgeMap[key] = (cur.first + 1) to (cur.second + dur)

            for (n in listOf(a, b)) {
                nodeInteractions[n] = (nodeInteractions[n] ?: 0) + 1
                nodeDuration[n] = (nodeDuration[n] ?: 0L) + dur
                nodeFiles.getOrPut(n) { HashSet() }.add(r.sourceFileId)
            }
            nodeNeighbors.getOrPut(a) { HashSet() }.add(b)
            nodeNeighbors.getOrPut(b) { HashSet() }.add(a)
        }

        val maxDegree = nodeNeighbors.values.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        val nodes = nodeNeighbors.entries.map { (num, neighbors) ->
            val deg = neighbors.size
            val centrality = round1((deg.toDouble() / maxDegree) * 100.0) / 100.0
            GraphNode(
                phoneNumber = num,
                degree = deg,
                totalInteractions = nodeInteractions[num] ?: 0,
                totalDurationSeconds = nodeDuration[num] ?: 0L,
                centralityScore = centrality,
                isHub = deg == maxDegree && deg >= 2,
                fileCount = nodeFiles[num]?.size ?: 1
            )
        }.sortedWith(compareByDescending<GraphNode> { it.degree }.thenByDescending { it.totalInteractions })
            .take(30)

        val topSet = nodes.map { it.phoneNumber }.toSet()
        val edges = edgeMap.entries.map { (k, v) ->
            val parts = k.split("|")
            GraphEdge(parts[0], parts[1], v.first, v.second)
        }.filter { it.source in topSet && it.target in topSet }
            .sortedByDescending { it.weight }
            .take(40)

        return NetworkGraphReport(
            nodes = nodes,
            edges = edges,
            centralHubNumber = nodes.firstOrNull()?.phoneNumber,
            sharedBridgeCount = nodes.count { it.fileCount >= 2 }
        )
    }

    // ---- 7. Anomaly Detection ----
    private fun computeAnomalies(
        records: List<CdrRecordEntity>,
        contacts: ContactIntelligenceReport,
        timeline: TimelineIntelligenceReport,
        call: CallIntelligenceReport
    ): AnomalyReport {
        val items = mutableListOf<AnomalyItem>()

        // 1. Unusual daily volume spikes (> mean + 2*stdDev)
        if (timeline.daily.size >= 4) {
            val counts = timeline.daily.map { it.count.toDouble() }
            val mean = counts.average()
            val std = sqrt(counts.map { (it - mean) * (it - mean) }.average())
            val threshold = mean + 2.0 * std
            timeline.daily.filter { it.count > threshold && it.count >= 5 }.forEach { d ->
                items.add(
                    AnomalyItem(
                        category = "VOLUME_SPIKE",
                        severity = AnomalySeverity.HIGH,
                        title = "Call Volume Spike on ${d.label}",
                        description = "${d.count} records observed vs daily average of ${round1(mean)}."
                    )
                )
            }
        }

        // 2. Sudden contact frequency surges
        contacts.spikedContacts.take(5).forEach { c ->
            items.add(
                AnomalyItem(
                    category = "CONTACT_SURGE",
                    severity = AnomalySeverity.MEDIUM,
                    title = "Sudden Surge with ${c.phoneNumber}",
                    description = "Recent interactions increased sharply (${c.totalCalls} total calls)."
                )
            )
        }

        // 3. Unusual night-time activity
        if (timeline.nightActivityCount >= 3 && timeline.nightActivityPercent >= 30.0) {
            items.add(
                AnomalyItem(
                    category = "NIGHT_ACTIVITY",
                    severity = AnomalySeverity.MEDIUM,
                    title = "Elevated Night Activity (${timeline.nightActivityPercent}%)",
                    description = "${timeline.nightActivityCount} events occurred between 22:00 and 05:59."
                )
            )
        }

        // 4. Unusually long calls
        val durations = records.mapNotNull { it.durationSeconds }.filter { it > 0 }.map { it.toDouble() }
        if (durations.size >= 5) {
            val mean = durations.average()
            val std = sqrt(durations.map { (it - mean) * (it - mean) }.average())
            val outlierThr = maxOf(600.0, mean + 2.0 * std)
            records.filter { (it.durationSeconds ?: 0L) > outlierThr }.take(5).forEach { r ->
                items.add(
                    AnomalyItem(
                        category = "LONG_DURATION",
                        severity = AnomalySeverity.INFO,
                        title = "Unusually Long Call (${r.durationSeconds}s)",
                        description = "${r.callingNumber ?: "N/A"} → ${r.calledNumber ?: "N/A"} (avg ${round1(mean)}s).",
                        evidenceRef = "${r.originalFilename} #Row ${r.originalRowNumber}"
                    )
                )
            }
        }

        // 5. Timing shift
        if (timeline.timingShiftSummary.contains("increased") || timeline.timingShiftSummary.contains("decreased")) {
            items.add(
                AnomalyItem(
                    category = "PATTERN_SHIFT",
                    severity = AnomalySeverity.INFO,
                    title = "Activity Pattern Shift",
                    description = timeline.timingShiftSummary
                )
            )
        }

        // 6. Invalid / incomplete record indicator
        val invalidCount = records.count { it.validationStatus == "INVALID" }
        if (invalidCount > 0) {
            items.add(
                AnomalyItem(
                    category = "DATA_QUALITY",
                    severity = AnomalySeverity.MEDIUM,
                    title = "$invalidCount Incomplete or Invalid Record(s)",
                    description = "Review validation logs to verify data consistency before drawing conclusions."
                )
            )
        }

        return AnomalyReport(items = items)
    }

    private fun CdrRecordEntity.toRef(): CallEventRef = CallEventRef(
        recordId = recordId,
        originalFilename = originalFilename,
        originalRowNumber = originalRowNumber,
        callingNumber = callingNumber,
        calledNumber = calledNumber,
        timestamp = callTimestamp,
        durationSeconds = durationSeconds,
        eventType = eventType
    )

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}
