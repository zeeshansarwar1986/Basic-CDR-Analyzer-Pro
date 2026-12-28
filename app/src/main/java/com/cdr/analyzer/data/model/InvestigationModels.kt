package com.cdr.analyzer.data.model

/** Complete investigative suite calculated from active case CDR records. */
data class InvestigationSummary(
    val caseId: Long,
    val totalRecords: Int,
    val call: CallIntelligenceReport,
    val contacts: ContactIntelligenceReport,
    val timeline: TimelineIntelligenceReport,
    val devices: DeviceIntelligenceReport,
    val network: NetworkIntelligenceReport,
    val graph: NetworkGraphReport,
    val anomalies: AnomalyReport,
    val computedAt: Long = System.currentTimeMillis()
)

// ---- 1. Call Intelligence ----
data class RepeatedCallPair(
    val callingNumber: String,
    val calledNumber: String,
    val count: Int,
    val totalDurationSeconds: Long
)

data class CallEventRef(
    val recordId: Long,
    val originalFilename: String,
    val originalRowNumber: Int,
    val callingNumber: String?,
    val calledNumber: String?,
    val timestamp: Long?,
    val durationSeconds: Long?,
    val eventType: String?
)

data class CallIntelligenceReport(
    val incomingCalls: Int,
    val outgoingCalls: Int,
    val missedCalls: Int,
    val answeredCalls: Int,
    val smsCount: Int,
    val dataCount: Int,
    val totalDurationSeconds: Long,
    val averageDurationSeconds: Double,
    val longestCall: CallEventRef?,
    val shortestAnsweredCall: CallEventRef?,
    val firstCall: CallEventRef?,
    val lastCall: CallEventRef?,
    val repeatedPairs: List<RepeatedCallPair>
)

// ---- 2. Contact Intelligence ----
data class ContactStat(
    val phoneNumber: String,
    val totalCalls: Int,
    val incomingCalls: Int,
    val outgoingCalls: Int,
    val totalDurationSeconds: Long,
    val firstSeen: Long?,
    val lastSeen: Long?,
    val fileCount: Int,
    val isCommonAcrossFiles: Boolean,
    val isNewRecent: Boolean,
    val isDormant: Boolean,
    val hasFrequencySpike: Boolean
)

data class ContactIntelligenceReport(
    val totalUniqueContacts: Int,
    val topContacts: List<ContactStat>, // up to 50 (UI toggles Top 10 / 20 / 50)
    val commonContactsCount: Int,
    val newContacts: List<ContactStat>,
    val dormantContacts: List<ContactStat>,
    val spikedContacts: List<ContactStat>
)

// ---- 3. Timeline Intelligence ----
data class PeriodCount(
    val label: String,
    val count: Int,
    val durationSeconds: Long
)

data class SilenceGap(
    val startTimestamp: Long,
    val endTimestamp: Long,
    val gapHours: Double
)

data class TimelineIntelligenceReport(
    val daily: List<PeriodCount>,
    val weekly: List<PeriodCount>,
    val monthly: List<PeriodCount>,
    val hourlyCounts: List<Int>, // 24 buckets (0..23)
    val dayActivityCount: Int,   // 06:00 - 21:59
    val nightActivityCount: Int, // 22:00 - 05:59
    val nightActivityPercent: Double,
    val longestSilenceGaps: List<SilenceGap>,
    val timingShiftSummary: String
)

// ---- 4. Device & SIM Intelligence ----
data class IdentifierLink(
    val identifier: String,
    val usageCount: Int,
    val linkedValues: List<String>,
    val fileNames: List<String>,
    val firstSeen: Long?,
    val lastSeen: Long?
)

data class DeviceChangeEvent(
    val timestamp: Long,
    val changeType: String, // IMEI_CHANGE, IMSI_CHANGE
    val previousValue: String,
    val newValue: String,
    val sourceFile: String,
    val rowNumber: Int
)

data class DeviceIntelligenceReport(
    val imeiList: List<IdentifierLink>,
    val imsiList: List<IdentifierLink>,
    val imeisWithMultipleImsis: List<IdentifierLink>,
    val imsisWithMultipleImeis: List<IdentifierLink>,
    val changeHistory: List<DeviceChangeEvent>
)

// ---- 5. Tower & Network Intelligence ----
data class TowerUsage(
    val cellId: String,
    val lac: String?,
    val location: String?,
    val latitude: Double?,
    val longitude: Double?,
    val usageCount: Int,
    val totalDurationSeconds: Long,
    val firstSeen: Long?,
    val lastSeen: Long?
)

data class TowerTransition(
    val fromCell: String,
    val toCell: String,
    val count: Int
)

data class NetworkIntelligenceReport(
    val towers: List<TowerUsage>,
    val transitions: List<TowerTransition>,
    val uniqueCellCount: Int,
    val uniqueLacCount: Int,
    val geoPointCount: Int,
    val disclaimer: String = "Tower / Cell ID records indicate approximate sector coverage, NOT exact GPS location."
)

// ---- 6. Communication Network Graph ----
data class GraphNode(
    val phoneNumber: String,
    val degree: Int,
    val totalInteractions: Int,
    val totalDurationSeconds: Long,
    val centralityScore: Double, // 0..1 normalized
    val isHub: Boolean,
    val fileCount: Int
)

data class GraphEdge(
    val source: String,
    val target: String,
    val weight: Int,
    val totalDurationSeconds: Long
)

data class NetworkGraphReport(
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>,
    val centralHubNumber: String?,
    val sharedBridgeCount: Int
)

// ---- 7. Anomaly Detection ----
enum class AnomalySeverity { INFO, MEDIUM, HIGH }

data class AnomalyItem(
    val category: String,
    val severity: AnomalySeverity,
    val title: String,
    val description: String,
    val evidenceRef: String? = null
)

data class AnomalyReport(
    val items: List<AnomalyItem>,
    val disclaimer: String = "These are analytical indicators only, NOT proof of wrongdoing or criminal intent."
)
