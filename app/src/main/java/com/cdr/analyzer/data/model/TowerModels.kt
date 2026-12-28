package com.cdr.analyzer.data.model

/** Supported map provider abstractions — core analysis never requires a paid key. */
enum class TowerMapProviderType(val displayName: String) {
    OFFLINE_CANVAS("Offline Map Canvas (Free)"),
    OPEN_STREET_MAP("OpenStreetMap (OSM)"),
    GOOGLE_MAPS("Google Maps SDK")
}

enum class MapViewStyle(val label: String) {
    STANDARD("Standard"),
    SATELLITE("Satellite")
}

enum class TowerVerificationStatus(val label: String) {
    VERIFIED("Verified"),
    UNVERIFIED("Unverified"),
    UNAVAILABLE("Tower Location Not Available")
}

data class TowerFilterState(
    val phoneNumber: String = "",
    val operator: String = "",
    val mcc: String = "",
    val mnc: String = "",
    val lac: String = "",
    val tac: String = "",
    val cellId: String = "",
    val technology: String = "",
    val dateFrom: String = "", // yyyy-MM-dd
    val dateTo: String = "",   // yyyy-MM-dd
    val includeIncoming: Boolean = true,
    val includeOutgoing: Boolean = true,
    val includeSms: Boolean = true,
    val verificationStatus: String = "" // "", VERIFIED, UNVERIFIED, UNAVAILABLE
)

/** Parsed tower identity extracted from a CDR record (never assumes Cell ID alone is unique). */
data class ExtractedTowerKey(
    val mcc: String? = null,
    val mnc: String? = null,
    val lac: String? = null,
    val tac: String? = null,
    val cellId: String,
    val cgi: String? = null,
    val ecgi: String? = null,
    val eNodeBId: String? = null,
    val gNodeBId: String? = null,
    val operatorName: String? = null,
    val networkTechnology: String? = null
) {
    fun compositeKey(): String = when {
        !cgi.isNullOrBlank() -> "CGI:$cgi"
        !ecgi.isNullOrBlank() -> "ECGI:$ecgi"
        !tac.isNullOrBlank() -> "TAC:${mcc.orEmpty()}|${mnc.orEmpty()}|$tac|$cellId"
        else -> "LAC:${mcc.orEmpty()}|${mnc.orEmpty()}|${lac.orEmpty()}|$cellId"
    }
}

/** Combined tower metadata + historical call activity for map display and bottom panel. */
data class MappedTowerInfo(
    val compositeKey: String,
    val towerId: Long?,
    val mcc: String?,
    val mnc: String?,
    val lac: String?,
    val tac: String?,
    val cellId: String,
    val cgi: String?,
    val ecgi: String?,
    val eNodeBId: String?,
    val gNodeBId: String?,
    val operatorName: String?,
    val networkTechnology: String?,
    val locationName: String?,
    val latitude: Double?,
    val longitude: Double?,
    val coordinateSource: String?,
    val verificationStatus: TowerVerificationStatus,
    val totalRecords: Int,
    val incomingCalls: Int,
    val outgoingCalls: Int,
    val smsEvents: Int,
    val totalDurationSeconds: Long,
    val uniqueContactCount: Int,
    val firstActivity: Long?,
    val lastActivity: Long?,
    val dailyCounts: Map<String, Int>,
    val hourlyCounts: List<Int> // 24 buckets
) {
    val hasCoordinates: Boolean get() = latitude != null && longitude != null
    val locationLabel: String get() =
        if (hasCoordinates) "${"%.5f".format(latitude)}, ${"%.5f".format(longitude)}"
        else "Tower Location Not Available"
}

data class TowerTimelineEvent(
    val recordId: Long,
    val towerCompositeKey: String,
    val cellId: String,
    val phoneNumber: String,
    val otherParty: String?,
    val direction: String?,
    val durationSeconds: Long,
    val timestamp: Long?,
    val dayLabel: String,
    val sourceFileName: String,
    val originalRowNumber: Int,
    val hasVerifiedLocation: Boolean
)

data class TowerCluster(
    val clusterId: String,
    val latitude: Double,
    val longitude: Double,
    val towers: List<MappedTowerInfo>,
    val totalRecords: Int
)

data class TowerIntelligenceDashboard(
    val totalDetectedTowers: Int,
    val verifiedTowersCount: Int,
    val unverifiedTowersCount: Int,
    val unavailableLocationsCount: Int,
    val totalAssociatedRecords: Int,
    val mappedTowers: List<MappedTowerInfo>,
    val unmatchedTowers: List<MappedTowerInfo>,
    val clusters: List<TowerCluster>,
    val timelineEvents: List<TowerTimelineEvent>,
    val operatorDistribution: Map<String, Int>,
    val technologyDistribution: Map<String, Int>,
    val dailyTowerActivity: Map<String, Int>,
    val disclaimer: String = "A tower-associated record represents an approximate network connection event — NOT exact GPS location or proof of continuous physical movement."
)

data class TowerImportSummary(
    val fileName: String,
    val totalRows: Int,
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedVerifiedOverwriteCount: Int,
    val duplicateCount: Int,
    val invalidCount: Int
)
