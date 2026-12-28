package com.cdr.analyzer.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "cdr_cases")
data class CdrCaseEntity(
    @PrimaryKey(autoGenerate = true) val caseId: Long = 0,
    val caseName: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 1. CSVFormatProfiles — stores reusable structural CSV mapping profiles.
 */
@Entity(
    tableName = "CSVFormatProfiles",
    indices = [
        Index(value = ["columnHeaderSignature"]),
        Index(value = ["operatorName"]),
        Index(value = ["lastUsedDate"])
    ]
)
data class CsvFormatProfileEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "profileId") val profileId: Long = 0,
    @ColumnInfo(name = "profileName") val profileName: String,
    @ColumnInfo(name = "operatorName") val operatorName: String? = null,
    @ColumnInfo(name = "columnHeaderSignature") val columnHeaderSignature: String,
    @ColumnInfo(name = "columnMappingConfig") val columnMappingConfig: String, // JSON of ColumnMappingConfig
    @ColumnInfo(name = "delimiter") val delimiter: String = ",",
    @ColumnInfo(name = "encoding") val encoding: String = "UTF-8",
    @ColumnInfo(name = "dateFormat") val dateFormat: String? = null,
    @ColumnInfo(name = "timeFormat") val timeFormat: String? = null,
    @ColumnInfo(name = "durationFormat") val durationFormat: String = "SECONDS",
    @ColumnInfo(name = "createdDate") val createdDate: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "lastUsedDate") val lastUsedDate: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "usageCount") val usageCount: Int = 1
)

@Entity(
    tableName = "imported_files",
    foreignKeys = [
        ForeignKey(
            entity = CdrCaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CsvFormatProfileEntity::class,
            parentColumns = ["profileId"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["caseId"]),
        Index(value = ["profileId"]),
        Index(value = ["fileName"])
    ]
)
data class ImportedFileEntity(
    @PrimaryKey(autoGenerate = true) val fileId: Long = 0,
    val caseId: Long,
    val fileName: String,
    val sourceUri: String = "",
    val operatorName: String? = null,
    val profileId: Long? = null,
    val profileNameSnapshot: String? = null,
    val delimiter: String = ",",
    val encoding: String = "UTF-8",
    val headerRowJson: String = "[]",
    val mappingConfigJson: String = "{}",
    val dateFormat: String? = null,
    val timeFormat: String? = null,
    val durationFormat: String = "SECONDS",
    val totalRows: Int = 0,
    val validRows: Int = 0,
    val warningRows: Int = 0,
    val invalidRows: Int = 0,
    val duplicateRows: Int = 0,
    val qualityScore: Double = 0.0,
    val importWarningsJson: String = "[]",
    val importedAt: Long = System.currentTimeMillis()
)

/**
 * Normalized CDR record preserving full original source tracking and immutable raw row.
 */
@Entity(
    tableName = "cdr_records",
    foreignKeys = [
        ForeignKey(
            entity = CdrCaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ImportedFileEntity::class,
            parentColumns = ["fileId"],
            childColumns = ["sourceFileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["caseId"]),
        Index(value = ["sourceFileId"]),
        Index(value = ["callingNumber"]),
        Index(value = ["calledNumber"]),
        Index(value = ["callTimestamp"]),
        Index(value = ["imei"]),
        Index(value = ["imsi"]),
        Index(value = ["cellId"]),
        Index(value = ["validationStatus"]),
        Index(value = ["duplicateGroupId"])
    ]
)
data class CdrRecordEntity(
    @PrimaryKey(autoGenerate = true) val recordId: Long = 0,
    val caseId: Long,
    val sourceFileId: Long,
    val originalFilename: String,
    val originalRowNumber: Int,
    val importDate: Long,
    /** Immutable original raw CSV row — NEVER modified during cleaning or validation. */
    val originalRawRecord: String,
    // Normalized fields
    val callingNumber: String? = null,
    val calledNumber: String? = null,
    val callDateRaw: String? = null,
    val callTimeRaw: String? = null,
    val callTimestamp: Long? = null,
    val durationSeconds: Long? = null,
    val eventType: String? = null, // INCOMING, OUTGOING, SMS_IN, SMS_OUT, MISSED, DATA, UNKNOWN
    val imei: String? = null,
    val imsi: String? = null,
    val cellId: String? = null,
    val lac: String? = null,
    val location: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val operatorName: String? = null,
    val validationStatus: String = "VALID", // VALID, WARNING, INVALID, DUPLICATE
    val duplicateGroupId: String? = null,
    val isConfirmedDuplicate: Boolean = false,
    val isExcludedFromAnalysis: Boolean = false
)

/**
 * 2. CSVColumnMappingHistory — audit log of auto/manual mapping changes and profile updates.
 */
@Entity(
    tableName = "CSVColumnMappingHistory",
    foreignKeys = [
        ForeignKey(
            entity = CsvFormatProfileEntity::class,
            parentColumns = ["profileId"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = ImportedFileEntity::class,
            parentColumns = ["fileId"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["profileId"]),
        Index(value = ["fileId"]),
        Index(value = ["changedAt"])
    ]
)
data class CsvColumnMappingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val historyId: Long = 0,
    val profileId: Long? = null,
    val fileId: Long? = null,
    val fileName: String,
    val previousMappingJson: String? = null,
    val appliedMappingJson: String,
    val confidenceScore: Double,
    val userApproved: Boolean = true,
    val changeReason: String = "IMPORT_CONFIRMATION",
    val changedAt: Long = System.currentTimeMillis()
)

/**
 * 3. FileComparisonResults — cached cross-file comparison snapshots for a case.
 */
@Entity(
    tableName = "FileComparisonResults",
    foreignKeys = [
        ForeignKey(
            entity = CdrCaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["caseId"]),
        Index(value = ["computedAt"])
    ]
)
data class FileComparisonResultEntity(
    @PrimaryKey(autoGenerate = true) val comparisonId: Long = 0,
    val caseId: Long,
    val totalFiles: Int,
    val totalRecords: Int,
    val uniquePhoneNumbers: Int,
    val commonContactsCount: Int,
    val sharedImeiCount: Int,
    val sharedImsiCount: Int,
    val commonCellIdCount: Int,
    val overlappingRecordsCount: Int,
    val firstActivity: Long? = null,
    val lastActivity: Long? = null,
    val summaryJson: String, // serialized CrossFileComparisonSummary
    val computedAt: Long = System.currentTimeMillis()
)

/**
 * 4. DuplicateDetectionResults — flags probable/confirmed duplicates without deleting originals.
 */
@Entity(
    tableName = "DuplicateDetectionResults",
    foreignKeys = [
        ForeignKey(
            entity = CdrCaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CdrRecordEntity::class,
            parentColumns = ["recordId"],
            childColumns = ["recordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["caseId"]),
        Index(value = ["recordId"]),
        Index(value = ["duplicateGroupId"]),
        Index(value = ["isConfirmed"])
    ]
)
data class DuplicateDetectionResultEntity(
    @PrimaryKey(autoGenerate = true) val duplicateId: Long = 0,
    val caseId: Long,
    val recordId: Long,
    val primaryRecordId: Long,
    val duplicateGroupId: String,
    val matchReason: String, // EXACT_COMPOSITE, CROSS_FILE_OVERLAP, NEAR_TIMESTAMP
    val similarityScore: Double = 1.0,
    val isCrossFile: Boolean = false,
    val isConfirmed: Boolean = false,
    val handlingAction: String = "MARK_PROBABLE", // KEEP_ALL, MARK_PROBABLE, EXCLUDE_CONFIRMED_FROM_ANALYSIS
    val detectedAt: Long = System.currentTimeMillis()
)

/**
 * 5. DataQualityReports — stores per-file weighted quality assessment reports.
 */
@Entity(
    tableName = "DataQualityReports",
    foreignKeys = [
        ForeignKey(
            entity = ImportedFileEntity::class,
            parentColumns = ["fileId"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CdrCaseEntity::class,
            parentColumns = ["caseId"],
            childColumns = ["caseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["fileId"], unique = true),
        Index(value = ["caseId"]),
        Index(value = ["overallScore"])
    ]
)
data class DataQualityReportEntity(
    @PrimaryKey(autoGenerate = true) val reportId: Long = 0,
    val fileId: Long,
    val caseId: Long,
    val overallScore: Double,
    val completenessScore: Double,
    val validityScore: Double,
    val mandatoryCompletenessScore: Double,
    val dateTimeValidityScore: Double,
    val phoneValidityScore: Double,
    val durationValidityScore: Double,
    val eventTypeValidityScore: Double,
    val consistencyScore: Double,
    val totalRecords: Int,
    val validRecords: Int,
    val warningRecords: Int,
    val invalidRecords: Int,
    val incompleteRecords: Int,
    val duplicateRecords: Int,
    val unrecognizedColumnsJson: String = "[]",
    val missingMandatoryFieldsJson: String = "[]",
    val normalizationWarningsJson: String = "[]",
    val fieldStatsJson: String = "[]",
    val recommendationsJson: String = "[]",
    val generatedAt: Long = System.currentTimeMillis()
)

/**
 * 6. RecordValidationLogs — detailed per-record validation error/warning audit log.
 */
@Entity(
    tableName = "RecordValidationLogs",
    foreignKeys = [
        ForeignKey(
            entity = ImportedFileEntity::class,
            parentColumns = ["fileId"],
            childColumns = ["fileId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = CdrRecordEntity::class,
            parentColumns = ["recordId"],
            childColumns = ["recordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["fileId"]),
        Index(value = ["recordId"]),
        Index(value = ["severity"]),
        Index(value = ["fieldName"])
    ]
)
data class RecordValidationLogEntity(
    @PrimaryKey(autoGenerate = true) val logId: Long = 0,
    val fileId: Long,
    val recordId: Long,
    val originalRowNumber: Int,
    val fieldName: String,
    val rawValue: String? = null,
    val severity: String, // ERROR, WARNING, DUPLICATE
    val ruleCode: String,
    val message: String,
    val loggedAt: Long = System.currentTimeMillis()
)
