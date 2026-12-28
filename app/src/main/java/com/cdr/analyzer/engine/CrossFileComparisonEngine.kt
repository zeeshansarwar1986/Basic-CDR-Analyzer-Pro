package com.cdr.analyzer.engine

import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.model.CommonContactEntry
import com.cdr.analyzer.data.model.CrossFileComparisonSummary
import com.cdr.analyzer.data.model.DuplicateHandlingMode
import com.cdr.analyzer.data.model.SharedIdentifierEntry
import com.cdr.analyzer.data.model.SourceFileStats
import com.cdr.analyzer.data.model.TimelineBucket
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Multi-File Cross-Comparison Engine.
 * Combines normalized CDR records across heterogeneous telecom files and computes
 * common contacts, shared IMEIs/IMSIs/Cell IDs, activity timelines, and source-wise statistics.
 */
object CrossFileComparisonEngine {

    private val DAY_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC)

    fun compare(
        caseId: Long,
        files: List<ImportedFileEntity>,
        allRecords: List<CdrRecordEntity>,
        overlappingRecordsCount: Int = 0,
        duplicateMode: DuplicateHandlingMode = DuplicateHandlingMode.MARK_PROBABLE
    ): CrossFileComparisonSummary {
        val activeRecords = when (duplicateMode) {
            DuplicateHandlingMode.EXCLUDE_CONFIRMED_FROM_ANALYSIS ->
                allRecords.filter { !it.isExcludedFromAnalysis && !it.isConfirmedDuplicate }
            else -> allRecords
        }

        val fileNameById = files.associate { it.fileId to it.fileName }
        val recordsByFile = activeRecords.groupBy { it.sourceFileId }

        val sourceStats = files.map { f ->
            val recs = recordsByFile[f.fileId].orEmpty()
            val numbers = HashSet<String>()
            var incoming = 0
            var outgoing = 0
            var sms = 0
            var other = 0
            var durationSum = 0L
            var minTs: Long? = null
            var maxTs: Long? = null
            var dupCount = 0

            for (r in recs) {
                r.callingNumber?.let { numbers.add(it) }
                r.calledNumber?.let { numbers.add(it) }
                when (r.eventType) {
                    "INCOMING" -> incoming++
                    "OUTGOING" -> outgoing++
                    "SMS_IN", "SMS_OUT" -> sms++
                    else -> other++
                }
                durationSum += r.durationSeconds ?: 0L
                val ts = r.callTimestamp
                if (ts != null) {
                    if (minTs == null || ts < minTs) minTs = ts
                    if (maxTs == null || ts > maxTs) maxTs = ts
                }
                if (r.duplicateGroupId != null) dupCount++
            }

            SourceFileStats(
                fileId = f.fileId,
                fileName = f.fileName,
                operatorName = f.operatorName,
                profileName = f.profileNameSnapshot,
                totalRecords = recs.size,
                incomingCount = incoming,
                outgoingCount = outgoing,
                smsCount = sms,
                otherCount = other,
                totalDurationSeconds = durationSum,
                uniqueNumbersCount = numbers.size,
                duplicateCount = dupCount,
                firstActivity = minTs,
                lastActivity = maxTs,
                qualityScore = f.qualityScore
            )
        }

        // Track phone numbers -> per-file counts & duration
        val phoneFileCounts = HashMap<String, MutableMap<Long, Int>>()
        val phoneDuration = HashMap<String, Long>()
        val imeiFiles = HashMap<String, MutableSet<Long>>()
        val imeiCounts = HashMap<String, Int>()
        val imsiFiles = HashMap<String, MutableSet<Long>>()
        val imsiCounts = HashMap<String, Int>()
        val cellFiles = HashMap<String, MutableSet<Long>>()
        val cellCounts = HashMap<String, Int>()
        val timelineMap = sortedMapOf<String, MutableMap<Long, Int>>()

        var globalFirst: Long? = null
        var globalLast: Long? = null

        for (r in activeRecords) {
            val dur = r.durationSeconds ?: 0L
            val numbersInRow = listOfNotNull(r.callingNumber, r.calledNumber).distinct()
            for (num in numbersInRow) {
                val m = phoneFileCounts.getOrPut(num) { HashMap() }
                m[r.sourceFileId] = (m[r.sourceFileId] ?: 0) + 1
                phoneDuration[num] = (phoneDuration[num] ?: 0L) + dur
            }

            r.imei?.takeIf { it.isNotBlank() }?.let {
                imeiFiles.getOrPut(it) { HashSet() }.add(r.sourceFileId)
                imeiCounts[it] = (imeiCounts[it] ?: 0) + 1
            }
            r.imsi?.takeIf { it.isNotBlank() }?.let {
                imsiFiles.getOrPut(it) { HashSet() }.add(r.sourceFileId)
                imsiCounts[it] = (imsiCounts[it] ?: 0) + 1
            }
            r.cellId?.takeIf { it.isNotBlank() }?.let {
                cellFiles.getOrPut(it) { HashSet() }.add(r.sourceFileId)
                cellCounts[it] = (cellCounts[it] ?: 0) + 1
            }

            val ts = r.callTimestamp
            if (ts != null) {
                if (globalFirst == null || ts < globalFirst) globalFirst = ts
                if (globalLast == null || ts > globalLast) globalLast = ts
                val day = DAY_FORMATTER.format(Instant.ofEpochMilli(ts))
                val bucket = timelineMap.getOrPut(day) { HashMap() }
                bucket[r.sourceFileId] = (bucket[r.sourceFileId] ?: 0) + 1
            }
        }

        val commonContacts = phoneFileCounts.entries
            .filter { it.value.size >= 2 }
            .map { (num, countsMap) ->
                CommonContactEntry(
                    phoneNumber = num,
                    fileCount = countsMap.size,
                    fileNames = countsMap.keys.mapNotNull { fileNameById[it] },
                    totalInteractions = countsMap.values.sum(),
                    totalDurationSeconds = phoneDuration[num] ?: 0L,
                    perFileCounts = countsMap
                )
            }
            .sortedWith(compareByDescending<CommonContactEntry> { it.fileCount }.thenByDescending { it.totalInteractions })
            .take(100)

        fun buildShared(type: String, map: Map<String, Set<Long>>, counts: Map<String, Int>): List<SharedIdentifierEntry> =
            map.entries
                .filter { it.value.size >= 2 }
                .map { (value, fIds) ->
                    SharedIdentifierEntry(
                        identifierType = type,
                        value = value,
                        fileNames = fIds.mapNotNull { fileNameById[it] },
                        occurrenceCount = counts[value] ?: 0
                    )
                }
                .sortedByDescending { it.occurrenceCount }
                .take(100)

        val timeline = timelineMap.entries.map { (day, perFile) ->
            TimelineBucket(
                dayLabel = day,
                perFileCounts = perFile,
                totalCount = perFile.values.sum()
            )
        }

        return CrossFileComparisonSummary(
            caseId = caseId,
            totalFiles = files.size,
            totalRecords = activeRecords.size,
            uniquePhoneNumbers = phoneFileCounts.size,
            commonContacts = commonContacts,
            sourceStats = sourceStats,
            sharedImeis = buildShared("IMEI", imeiFiles, imeiCounts),
            sharedImsis = buildShared("IMSI", imsiFiles, imsiCounts),
            commonCellIds = buildShared("CELL_ID", cellFiles, cellCounts),
            overlappingRecordsCount = overlappingRecordsCount,
            firstActivity = globalFirst,
            lastActivity = globalLast,
            timeline = timeline,
            computedAt = System.currentTimeMillis()
        )
    }
}
