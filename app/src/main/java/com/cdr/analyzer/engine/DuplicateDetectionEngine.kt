package com.cdr.analyzer.engine

import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.model.DuplicateHandlingMode

data class DuplicateScanSummary(
    val results: List<DuplicateDetectionResultEntity>,
    val duplicateRecordIds: Set<Long>,
    val duplicateGroupByRecordId: Map<Long, String>,
    val crossFileOverlapCount: Int,
    val totalDuplicateGroups: Int
)

/**
 * Detects probable duplicates within and across files without EVER deleting original records.
 * Uses composite normalized key: calling + called + timestamp + duration + eventType.
 */
object DuplicateDetectionEngine {

    fun detectDuplicates(
        caseId: Long,
        records: List<CdrRecordEntity>,
        mode: DuplicateHandlingMode = DuplicateHandlingMode.MARK_PROBABLE
    ): DuplicateScanSummary {
        if (records.size < 2) {
            return DuplicateScanSummary(emptyList(), emptySet(), emptyMap(), 0, 0)
        }

        val buckets = LinkedHashMap<String, MutableList<CdrRecordEntity>>()
        for (rec in records) {
            val calling = rec.callingNumber ?: continue
            val called = rec.calledNumber ?: continue
            val ts = rec.callTimestamp ?: rec.callDateRaw?.let { it.hashCode().toLong() } ?: continue
            val dur = rec.durationSeconds ?: -1L
            val evt = rec.eventType ?: "NA"
            val key = "$calling|$called|$ts|$dur|$evt"
            buckets.getOrPut(key) { ArrayList() }.add(rec)
        }

        val results = ArrayList<DuplicateDetectionResultEntity>()
        val duplicateIds = HashSet<Long>()
        val groupMap = HashMap<Long, String>()
        var crossFileOverlap = 0
        var groupIndex = 0

        for ((_, group) in buckets) {
            if (group.size < 2) continue
            groupIndex++
            val groupId = "DUP-%04d".format(groupIndex)
            val primary = group.first()
            val distinctFiles = group.map { it.sourceFileId }.distinct()
            val isCrossFile = distinctFiles.size > 1
            if (isCrossFile) crossFileOverlap += (group.size - 1)

            for (dup in group.drop(1)) {
                duplicateIds.add(dup.recordId)
                groupMap[dup.recordId] = groupId
                groupMap[primary.recordId] = groupId
                results.add(
                    DuplicateDetectionResultEntity(
                        caseId = caseId,
                        recordId = dup.recordId,
                        primaryRecordId = primary.recordId,
                        duplicateGroupId = groupId,
                        matchReason = if (isCrossFile) "CROSS_FILE_OVERLAP" else "EXACT_COMPOSITE",
                        similarityScore = 1.0,
                        isCrossFile = isCrossFile,
                        isConfirmed = false,
                        handlingAction = mode.name
                    )
                )
            }
        }

        return DuplicateScanSummary(
            results = results,
            duplicateRecordIds = duplicateIds,
            duplicateGroupByRecordId = groupMap,
            crossFileOverlapCount = crossFileOverlap,
            totalDuplicateGroups = groupIndex
        )
    }
}
