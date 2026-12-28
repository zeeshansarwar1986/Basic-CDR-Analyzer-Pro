package com.cdr.analyzer.data.model

/** Canonical target fields supported by the CDR normalization engine. */
enum class CdrField(val displayName: String, val mandatory: Boolean = false) {
    CALLING_NUMBER("Calling Number (A-Party)", mandatory = true),
    CALLED_NUMBER("Called Number (B-Party)", mandatory = true),
    DATE("Date", mandatory = false),
    TIME("Time", mandatory = false),
    DATE_TIME("Date & Time", mandatory = false),
    DURATION("Duration", mandatory = false),
    EVENT_TYPE("Event Type / Direction", mandatory = false),
    IMEI("IMEI", mandatory = false),
    IMSI("IMSI", mandatory = false),
    CELL_ID("Cell ID", mandatory = false),
    LAC("LAC", mandatory = false),
    MCC("MCC (Mobile Country Code)", mandatory = false),
    MNC("MNC (Mobile Network Code)", mandatory = false),
    TAC("TAC (Tracking Area Code)", mandatory = false),
    CGI("CGI", mandatory = false),
    ECGI("ECGI", mandatory = false),
    ENODEB_ID("eNodeB ID", mandatory = false),
    GNODEB_ID("gNodeB ID", mandatory = false),
    LOCATION("Location / Site", mandatory = false),
    LATITUDE("Latitude", mandatory = false),
    LONGITUDE("Longitude", mandatory = false),
    OPERATOR("Operator", mandatory = false),
    IGNORE("Ignore / Unmapped", mandatory = false)
}

enum class ValidationStatus {
    VALID,
    WARNING,
    INVALID,
    DUPLICATE
}

enum class DuplicateHandlingMode(val displayName: String, val description: String) {
    KEEP_ALL("Keep All Records", "Include every record in all analytical calculations."),
    MARK_PROBABLE("Mark Probable Duplicates", "Flag probable duplicates while keeping all records visible."),
    EXCLUDE_CONFIRMED_FROM_ANALYSIS(
        "Exclude Confirmed Duplicates",
        "Exclude user-confirmed duplicates from selected analytics without deleting raw data."
    )
}

enum class DurationFormat(val displayName: String) {
    SECONDS("Seconds (e.g. 125)"),
    HH_MM_SS("HH:MM:SS (e.g. 00:02:05)"),
    MM_SS("MM:SS (e.g. 02:05)"),
    MINUTES("Minutes (e.g. 2.5)")
}

data class ColumnMappingConfig(
    /** Map from canonical field name -> 0-based column index */
    val fieldToColumnIndex: Map<String, Int> = emptyMap(),
    /** Original header names at each index for validation/display */
    val headers: List<String> = emptyList(),
    /** Indices of columns that could not be mapped */
    val unrecognizedColumnIndices: List<Int> = emptyList()
)

data class CsvInspectionResult(
    val fileName: String,
    val delimiter: String,
    val encoding: String,
    val headers: List<String>,
    val headerSignature: String,
    val sampleRows: List<List<String>>,
    val detectedDateFormat: String?,
    val detectedTimeFormat: String?,
    val detectedDurationFormat: DurationFormat,
    val detectedOperator: String?,
    val operatorConfidence: Double,
    val matchedProfileId: Long?,
    val matchedProfileName: String?,
    val profileMatchScore: Double,
    val suggestedMapping: ColumnMappingConfig,
    val mappingConfidence: Double,
    val requiresConfirmation: Boolean,
    val warnings: List<String> = emptyList()
)

data class FieldValidationStat(
    val fieldName: String,
    val applicableCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val missingCount: Int,
    val accuracyPercent: Double
)

data class QualityScoreBreakdown(
    val overallScore: Double,
    val completenessScore: Double,
    val validityScore: Double,
    val mandatoryCompletenessScore: Double,
    val dateTimeValidityScore: Double,
    val phoneValidityScore: Double,
    val durationValidityScore: Double,
    val eventTypeValidityScore: Double,
    val consistencyScore: Double,
    val applicableWeights: Map<String, Double>,
    val totalRecords: Int,
    val validRecords: Int,
    val warningRecords: Int,
    val invalidRecords: Int,
    val incompleteRecords: Int,
    val duplicateRecords: Int,
    val unrecognizedColumns: List<String>,
    val missingMandatoryFields: List<String>,
    val normalizationWarnings: List<String>,
    val fieldStats: List<FieldValidationStat>,
    val recommendations: List<String>
)

data class SourceFileStats(
    val fileId: Long,
    val fileName: String,
    val operatorName: String?,
    val profileName: String?,
    val totalRecords: Int,
    val incomingCount: Int,
    val outgoingCount: Int,
    val smsCount: Int,
    val otherCount: Int,
    val totalDurationSeconds: Long,
    val uniqueNumbersCount: Int,
    val duplicateCount: Int,
    val firstActivity: Long?,
    val lastActivity: Long?,
    val qualityScore: Double?
)

data class CommonContactEntry(
    val phoneNumber: String,
    val fileCount: Int,
    val fileNames: List<String>,
    val totalInteractions: Int,
    val totalDurationSeconds: Long,
    val perFileCounts: Map<Long, Int>
)

data class SharedIdentifierEntry(
    val identifierType: String, // IMEI, IMSI, CELL_ID
    val value: String,
    val fileNames: List<String>,
    val occurrenceCount: Int
)

data class TimelineBucket(
    val dayLabel: String, // yyyy-MM-dd
    val perFileCounts: Map<Long, Int>,
    val totalCount: Int
)

data class CrossFileComparisonSummary(
    val caseId: Long,
    val totalFiles: Int,
    val totalRecords: Int,
    val uniquePhoneNumbers: Int,
    val commonContacts: List<CommonContactEntry>,
    val sourceStats: List<SourceFileStats>,
    val sharedImeis: List<SharedIdentifierEntry>,
    val sharedImsis: List<SharedIdentifierEntry>,
    val commonCellIds: List<SharedIdentifierEntry>,
    val overlappingRecordsCount: Int,
    val firstActivity: Long?,
    val lastActivity: Long?,
    val timeline: List<TimelineBucket>,
    val computedAt: Long
)

data class DashboardSummary(
    val activeCaseName: String?,
    val activeCaseId: Long?,
    val savedProfilesCount: Int,
    val totalCasesCount: Int,
    val totalFilesCount: Int,
    val totalRecordsCount: Int,
    val averageQualityScore: Double?,
    val totalDuplicatesCount: Int,
    val commonContactsCount: Int
)
