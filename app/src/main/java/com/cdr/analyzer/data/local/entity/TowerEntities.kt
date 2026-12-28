package com.cdr.analyzer.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 1. TowerReference — authorized cell tower registry keyed by composite network identifiers.
 * Never assumes Cell ID alone is globally unique.
 */
@Entity(
    tableName = "TowerReference",
    indices = [
        Index(value = ["mcc", "mnc", "lac", "cellId"]),
        Index(value = ["mcc", "mnc", "tac", "cellId"]),
        Index(value = ["cgi"]),
        Index(value = ["ecgi"]),
        Index(value = ["operatorName"]),
        Index(value = ["verificationStatus"])
    ]
)
data class TowerReferenceEntity(
    @PrimaryKey(autoGenerate = true) val towerId: Long = 0,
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
    val networkTechnology: String? = null, // 2G, 3G, 4G, 5G
    val locationName: String? = null,
    val coordinateSource: String = "UNVERIFIED_USER_IMPORT",
    val verificationStatus: String = "UNVERIFIED", // VERIFIED, UNVERIFIED, UNAVAILABLE
    val lastUpdated: Long = System.currentTimeMillis()
)

/**
 * 2. TowerCoordinates — verified/unverified geographic coordinates bound to TowerReference.
 */
@Entity(
    tableName = "TowerCoordinates",
    indices = [
        Index(value = ["towerId"], unique = true),
        Index(value = ["verificationStatus"])
    ]
)
data class TowerCoordinateEntity(
    @PrimaryKey(autoGenerate = true) val coordId: Long = 0,
    val towerId: Long,
    val latitude: Double,
    val longitude: Double,
    val coordinateSource: String,
    val verificationStatus: String = "UNVERIFIED", // VERIFIED, UNVERIFIED
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 3. TowerActivity — aggregated call activity per tower per case.
 */
@Entity(
    tableName = "TowerActivity",
    indices = [
        Index(value = ["caseId"]),
        Index(value = ["towerId"]),
        Index(value = ["cellId"])
    ]
)
data class TowerActivityEntity(
    @PrimaryKey(autoGenerate = true) val activityId: Long = 0,
    val caseId: Long,
    val towerId: Long? = null,
    val cellId: String,
    val totalRecords: Int,
    val incomingCalls: Int,
    val outgoingCalls: Int,
    val smsEvents: Int,
    val totalDurationSeconds: Long,
    val uniqueContacts: Int,
    val firstActivity: Long? = null,
    val lastActivity: Long? = null,
    val computedAt: Long = System.currentTimeMillis()
)

/**
 * 4. TowerDataSources — metadata registry for authorized tower datasets.
 */
@Entity(tableName = "TowerDataSources")
data class TowerDataSourceEntity(
    @PrimaryKey(autoGenerate = true) val sourceId: Long = 0,
    val sourceName: String,
    val providerType: String = "CSV_XLSX_IMPORT",
    val isVerifiedSource: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 5. TowerImportHistory — audit trail for tower dataset imports.
 */
@Entity(
    tableName = "TowerImportHistory",
    indices = [Index(value = ["importedAt"])]
)
data class TowerImportHistoryEntity(
    @PrimaryKey(autoGenerate = true) val importId: Long = 0,
    val fileName: String,
    val sourceName: String,
    val totalRows: Int,
    val insertedCount: Int,
    val updatedCount: Int,
    val skippedVerifiedOverwriteCount: Int,
    val duplicateCount: Int,
    val invalidCount: Int,
    val importedAt: Long = System.currentTimeMillis()
)

/**
 * 6. TowerVerificationLogs — records verification decisions & protected-coordinate events.
 */
@Entity(
    tableName = "TowerVerificationLogs",
    indices = [Index(value = ["towerId"]), Index(value = ["loggedAt"])]
)
data class TowerVerificationLogEntity(
    @PrimaryKey(autoGenerate = true) val logId: Long = 0,
    val towerId: Long,
    val previousStatus: String,
    val newStatus: String,
    val reason: String,
    val loggedAt: Long = System.currentTimeMillis()
)

/**
 * 7. PhoneTowerEvents — links historical CDR records to matched tower identifiers.
 * Always preserves original CDR source file & row number.
 */
@Entity(
    tableName = "PhoneTowerEvents",
    indices = [
        Index(value = ["caseId"]),
        Index(value = ["phoneNumber"]),
        Index(value = ["eventTimestamp"]),
        Index(value = ["cellId"])
    ]
)
data class PhoneTowerEventEntity(
    @PrimaryKey(autoGenerate = true) val eventId: Long = 0,
    val caseId: Long,
    val recordId: Long,
    val towerId: Long? = null,
    val phoneNumber: String,
    val cellId: String,
    val lac: String? = null,
    val tac: String? = null,
    val direction: String? = null,
    val durationSeconds: Long = 0,
    val eventTimestamp: Long? = null,
    val sourceFileName: String,
    val originalRowNumber: Int
)

/**
 * 8. MapFilterHistory — persists recent multi-filter combinations used on the map.
 */
@Entity(
    tableName = "MapFilterHistory",
    indices = [Index(value = ["appliedAt"])]
)
data class MapFilterHistoryEntity(
    @PrimaryKey(autoGenerate = true) val filterId: Long = 0,
    val caseId: Long,
    val filterSummary: String,
    val filterJson: String,
    val appliedAt: Long = System.currentTimeMillis()
)
