package com.cdr.analyzer.engine

import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.RecordValidationLogEntity
import com.cdr.analyzer.data.model.CdrField
import com.cdr.analyzer.data.model.ColumnMappingConfig
import com.cdr.analyzer.data.model.DurationFormat
import com.cdr.analyzer.data.model.FieldValidationStat
import com.cdr.analyzer.data.model.QualityScoreBreakdown
import com.cdr.analyzer.data.model.ValidationStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

data class ValidationBatchResult(
    val records: List<CdrRecordEntity>,
    val validationLogs: List<RecordValidationLogEntity>,
    val quality: QualityScoreBreakdown
)

/**
 * Normalizes raw CSV rows into CdrRecordEntity while keeping originalRawRecord 100% immutable,
 * and computes the weighted Data Quality Score from applicable fields only.
 */
object RecordNormalizerAndValidator {

    private val PHONE_CLEAN_REGEX = Regex("[^0-9+]")
    private val VALID_PHONE_REGEX = Regex("^\\+?\\d{6,15}$")
    private val VALID_IMEI_REGEX = Regex("^\\d{15}$")
    private val VALID_IMSI_REGEX = Regex("^\\d{14,15}$")
    private val VALID_CELL_ID_REGEX = Regex("^[A-Za-z0-9_\\-:/]{2,32}$")

    // Initial suggested weights (re-normalized across applicable components only)
    const val WEIGHT_MANDATORY_COMPLETENESS = 0.30
    const val WEIGHT_DATETIME_VALIDITY = 0.20
    const val WEIGHT_PHONE_VALIDITY = 0.20
    const val WEIGHT_DURATION_VALIDITY = 0.10
    const val WEIGHT_EVENT_VALIDITY = 0.10
    const val WEIGHT_CONSISTENCY = 0.10

    fun normalizeAndValidate(
        caseId: Long,
        fileId: Long,
        fileName: String,
        importDate: Long,
        headers: List<String>,
        rawRows: List<Pair<Int, String>>, // (1-based row number, raw line)
        delimiter: String,
        mapping: ColumnMappingConfig,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat,
        defaultOperator: String?,
        existingDuplicateCount: Int = 0
    ): ValidationBatchResult {
        val records = ArrayList<CdrRecordEntity>(rawRows.size)
        val logs = ArrayList<RecordValidationLogEntity>()
        val fieldMap = mapping.fieldToColumnIndex

        val hasCallingMapped = CdrField.CALLING_NUMBER.name in fieldMap
        val hasCalledMapped = CdrField.CALLED_NUMBER.name in fieldMap
        val hasDateTimeMapped = CdrField.DATE_TIME.name in fieldMap
        val hasDateMapped = CdrField.DATE.name in fieldMap
        val hasTimeMapped = CdrField.TIME.name in fieldMap
        val hasDurationMapped = CdrField.DURATION.name in fieldMap
        val hasEventMapped = CdrField.EVENT_TYPE.name in fieldMap
        val hasImeiMapped = CdrField.IMEI.name in fieldMap
        val hasImsiMapped = CdrField.IMSI.name in fieldMap
        val hasCellMapped = CdrField.CELL_ID.name in fieldMap ||
            CdrField.CGI.name in fieldMap ||
            CdrField.ECGI.name in fieldMap

        val missingMandatoryFields = mutableListOf<String>()
        if (!hasCallingMapped) missingMandatoryFields.add(CdrField.CALLING_NUMBER.displayName)
        if (!hasCalledMapped) missingMandatoryFields.add(CdrField.CALLED_NUMBER.displayName)

        val unrecognizedColumns = mapping.unrecognizedColumnIndices.mapNotNull { headers.getOrNull(it) }
        val normalizationWarnings = mutableListOf<String>()

        // Track field-wise stats
        var callingValid = 0; var callingInvalid = 0; var callingMissing = 0
        var calledValid = 0; var calledInvalid = 0; var calledMissing = 0
        var dtValid = 0; var dtInvalid = 0; var dtMissing = 0
        var durValid = 0; var durInvalid = 0; var durMissing = 0
        var eventValid = 0; var eventInvalid = 0; var eventMissing = 0
        var imeiValid = 0; var imeiInvalid = 0; var imeiMissing = 0
        var imsiValid = 0; var imsiInvalid = 0; var imsiMissing = 0
        var cellValid = 0; var cellInvalid = 0; var cellMissing = 0

        var mandatoryPresentSlots = 0
        var mandatoryTotalSlots = 0
        var optionalPresentSlots = 0
        var optionalTotalSlots = 0
        var columnCountMismatchRows = 0

        var validRecords = 0
        var warningRecords = 0
        var invalidRecords = 0
        var incompleteRecords = 0

        val dateTimeFormatters = buildList {
            if (!dateFormat.isNullOrBlank()) {
                runCatching { AutoColumnDetectionEngine.strictFormatter(dateFormat) }.getOrNull()?.let { add(it) }
            }
            AutoColumnDetectionEngine.DATE_TIME_PATTERNS.forEach { p ->
                runCatching { AutoColumnDetectionEngine.strictFormatter(p) }.getOrNull()?.let { add(it) }
            }
        }
        val dateFormatters = buildList {
            if (!dateFormat.isNullOrBlank()) {
                runCatching { AutoColumnDetectionEngine.strictFormatter(dateFormat) }.getOrNull()?.let { add(it) }
            }
            AutoColumnDetectionEngine.DATE_PATTERNS.forEach { p ->
                runCatching { AutoColumnDetectionEngine.strictFormatter(p) }.getOrNull()?.let { add(it) }
            }
        }
        val timeFormatters = buildList {
            if (!timeFormat.isNullOrBlank()) {
                runCatching { AutoColumnDetectionEngine.strictFormatter(timeFormat) }.getOrNull()?.let { add(it) }
            }
            AutoColumnDetectionEngine.TIME_PATTERNS.forEach { p ->
                runCatching { AutoColumnDetectionEngine.strictFormatter(p) }.getOrNull()?.let { add(it) }
            }
        }

        val capLogsPerFile = 2500

        for ((rowNum, rawLine) in rawRows) {
            val cols = CsvParserUtils.parseLine(rawLine, delimiter)
            if (headers.isNotEmpty() && cols.size != headers.size) {
                columnCountMismatchRows++
            }

            fun rawAt(field: CdrField): String? {
                val idx = fieldMap[field.name] ?: return null
                return cols.getOrNull(idx)?.trim()?.takeIf { it.isNotEmpty() }
            }

            var rowHasError = false
            var rowHasWarning = false
            var rowIncomplete = false

            // 1. Calling number (mandatory)
            val rawCalling = rawAt(CdrField.CALLING_NUMBER)
            val normCalling = normalizePhone(rawCalling)
            mandatoryTotalSlots++
            when {
                rawCalling == null -> {
                    callingMissing++
                    rowIncomplete = true
                    rowHasError = true
                    if (logs.size < capLogsPerFile) logs.add(
                        RecordValidationLogEntity(
                            fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                            fieldName = "CALLING_NUMBER", rawValue = null,
                            severity = "ERROR", ruleCode = "MISSING_CALLING_NUMBER",
                            message = "Missing mandatory calling number (A-Party)"
                        )
                    )
                }
                !VALID_PHONE_REGEX.matches(normCalling ?: "") -> {
                    callingInvalid++
                    mandatoryPresentSlots++
                    rowHasError = true
                    if (logs.size < capLogsPerFile) logs.add(
                        RecordValidationLogEntity(
                            fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                            fieldName = "CALLING_NUMBER", rawValue = rawCalling,
                            severity = "ERROR", ruleCode = "INVALID_PHONE",
                            message = "Invalid calling phone number format: '$rawCalling'"
                        )
                    )
                }
                else -> {
                    callingValid++
                    mandatoryPresentSlots++
                }
            }

            // 2. Called number (mandatory)
            val rawCalled = rawAt(CdrField.CALLED_NUMBER)
            val normCalled = normalizePhone(rawCalled)
            mandatoryTotalSlots++
            when {
                rawCalled == null -> {
                    calledMissing++
                    rowIncomplete = true
                    rowHasError = true
                    if (logs.size < capLogsPerFile) logs.add(
                        RecordValidationLogEntity(
                            fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                            fieldName = "CALLED_NUMBER", rawValue = null,
                            severity = "ERROR", ruleCode = "MISSING_CALLED_NUMBER",
                            message = "Missing mandatory called number (B-Party)"
                        )
                    )
                }
                !VALID_PHONE_REGEX.matches(normCalled ?: "") -> {
                    calledInvalid++
                    mandatoryPresentSlots++
                    rowHasError = true
                    if (logs.size < capLogsPerFile) logs.add(
                        RecordValidationLogEntity(
                            fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                            fieldName = "CALLED_NUMBER", rawValue = rawCalled,
                            severity = "ERROR", ruleCode = "INVALID_PHONE",
                            message = "Invalid called phone number format: '$rawCalled'"
                        )
                    )
                }
                else -> {
                    calledValid++
                    mandatoryPresentSlots++
                }
            }

            // 3. Date & Time
            val rawDateTime = rawAt(CdrField.DATE_TIME)
            val rawDate = rawAt(CdrField.DATE)
            val rawTime = rawAt(CdrField.TIME)
            var parsedTimestamp: Long? = null

            if (hasDateTimeMapped || hasDateMapped || hasTimeMapped) {
                if (rawDateTime != null) {
                    val ldt = parseDateTime(rawDateTime, dateTimeFormatters)
                    if (ldt != null) {
                        parsedTimestamp = ldt.toInstant(ZoneOffset.UTC).toEpochMilli()
                        dtValid++
                    } else {
                        dtInvalid++
                        rowHasError = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "DATE_TIME", rawValue = rawDateTime,
                                severity = "ERROR", ruleCode = "INVALID_DATETIME",
                                message = "Unparseable date/time value: '$rawDateTime'"
                            )
                        )
                    }
                } else if (rawDate != null) {
                    val ld = parseDate(rawDate, dateFormatters)
                    val lt = if (rawTime != null) parseTime(rawTime, timeFormatters) else LocalTime.MIDNIGHT
                    if (ld != null && (rawTime == null || lt != null)) {
                        parsedTimestamp = LocalDateTime.of(ld, lt ?: LocalTime.MIDNIGHT)
                            .toInstant(ZoneOffset.UTC).toEpochMilli()
                        dtValid++
                        if (hasTimeMapped && rawTime == null) {
                            rowHasWarning = true
                        }
                    } else {
                        dtInvalid++
                        rowHasError = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "DATE_TIME", rawValue = "$rawDate ${rawTime.orEmpty()}".trim(),
                                severity = "ERROR", ruleCode = "INVALID_DATE_OR_TIME",
                                message = "Invalid date/time: '$rawDate' '${rawTime.orEmpty()}'"
                            )
                        )
                    }
                } else {
                    dtMissing++
                    rowIncomplete = true
                    rowHasWarning = true
                    if (logs.size < capLogsPerFile) logs.add(
                        RecordValidationLogEntity(
                            fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                            fieldName = "DATE_TIME", rawValue = null,
                            severity = "WARNING", ruleCode = "MISSING_DATETIME",
                            message = "Missing date/timestamp value"
                        )
                    )
                }
            }

            // 4. Duration (optional unless mapped)
            val rawDuration = rawAt(CdrField.DURATION)
            var parsedDuration: Long? = null
            if (hasDurationMapped) {
                optionalTotalSlots++
                if (rawDuration == null) {
                    durMissing++
                    rowHasWarning = true
                } else {
                    optionalPresentSlots++
                    val secs = parseDurationSeconds(rawDuration, durationFormat)
                    if (secs != null && secs >= 0) {
                        parsedDuration = secs
                        durValid++
                    } else {
                        durInvalid++
                        rowHasError = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "DURATION", rawValue = rawDuration,
                                severity = "ERROR", ruleCode = "INVALID_DURATION",
                                message = "Invalid call duration: '$rawDuration'"
                            )
                        )
                    }
                }
            }

            // 5. Event type (optional unless mapped)
            val rawEvent = rawAt(CdrField.EVENT_TYPE)
            var normEvent: String? = null
            if (hasEventMapped) {
                optionalTotalSlots++
                if (rawEvent == null) {
                    eventMissing++
                    rowHasWarning = true
                } else {
                    optionalPresentSlots++
                    normEvent = normalizeEventType(rawEvent)
                    if (normEvent != "UNKNOWN") {
                        eventValid++
                    } else {
                        eventInvalid++
                        rowHasWarning = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "EVENT_TYPE", rawValue = rawEvent,
                                severity = "WARNING", ruleCode = "UNKNOWN_EVENT_TYPE",
                                message = "Unrecognized event type: '$rawEvent'"
                            )
                        )
                    }
                }
            }

            // 6. Optional IMEI
            val rawImei = rawAt(CdrField.IMEI)?.replace(Regex("[^0-9]"), "")?.takeIf { it.isNotEmpty() }
            if (hasImeiMapped) {
                optionalTotalSlots++
                when {
                    rawImei == null -> imeiMissing++
                    !VALID_IMEI_REGEX.matches(rawImei) -> {
                        imeiInvalid++
                        optionalPresentSlots++
                        rowHasWarning = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "IMEI", rawValue = rawImei,
                                severity = "WARNING", ruleCode = "INVALID_IMEI",
                                message = "IMEI should be 15 digits: '$rawImei'"
                            )
                        )
                    }
                    !passesLuhnCheck(rawImei) -> {
                        imeiValid++ // structurally 15 digits; soft checksum warning only
                        optionalPresentSlots++
                        rowHasWarning = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "IMEI", rawValue = rawImei,
                                severity = "WARNING", ruleCode = "IMEI_LUHN_WARN",
                                message = "IMEI failed Luhn check digit: '$rawImei'"
                            )
                        )
                    }
                    else -> {
                        imeiValid++
                        optionalPresentSlots++
                    }
                }
            }

            // 7. Optional IMSI
            val rawImsi = rawAt(CdrField.IMSI)?.replace(Regex("[^0-9]"), "")?.takeIf { it.isNotEmpty() }
            if (hasImsiMapped) {
                optionalTotalSlots++
                when {
                    rawImsi == null -> imsiMissing++
                    !VALID_IMSI_REGEX.matches(rawImsi) -> {
                        imsiInvalid++
                        optionalPresentSlots++
                        rowHasWarning = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "IMSI", rawValue = rawImsi,
                                severity = "WARNING", ruleCode = "INVALID_IMSI",
                                message = "IMSI should be 14–15 digits: '$rawImsi'"
                            )
                        )
                    }
                    else -> {
                        imsiValid++
                        optionalPresentSlots++
                    }
                }
            }

            // 8. Optional Cell ID (falls back to CGI / ECGI when no dedicated Cell ID column exists)
            val rawCell = rawAt(CdrField.CELL_ID) ?: rawAt(CdrField.CGI) ?: rawAt(CdrField.ECGI)
            if (hasCellMapped) {
                optionalTotalSlots++
                when {
                    rawCell == null -> cellMissing++
                    !VALID_CELL_ID_REGEX.matches(rawCell) -> {
                        cellInvalid++
                        optionalPresentSlots++
                        rowHasWarning = true
                        if (logs.size < capLogsPerFile) logs.add(
                            RecordValidationLogEntity(
                                fileId = fileId, recordId = 0, originalRowNumber = rowNum,
                                fieldName = "CELL_ID", rawValue = rawCell,
                                severity = "WARNING", ruleCode = "INVALID_CELL_ID",
                                message = "Suspicious Cell ID format: '$rawCell'"
                            )
                        )
                    }
                    else -> {
                        cellValid++
                        optionalPresentSlots++
                    }
                }
            }

            val status = when {
                rowHasError -> {
                    invalidRecords++
                    ValidationStatus.INVALID
                }
                rowHasWarning -> {
                    warningRecords++
                    ValidationStatus.WARNING
                }
                else -> {
                    validRecords++
                    ValidationStatus.VALID
                }
            }
            if (rowIncomplete) incompleteRecords++

            records.add(
                CdrRecordEntity(
                    caseId = caseId,
                    sourceFileId = fileId,
                    originalFilename = fileName,
                    originalRowNumber = rowNum,
                    importDate = importDate,
                    originalRawRecord = rawLine,
                    callingNumber = normCalling,
                    calledNumber = normCalled,
                    callDateRaw = rawDate ?: rawDateTime,
                    callTimeRaw = rawTime,
                    callTimestamp = parsedTimestamp,
                    durationSeconds = parsedDuration,
                    eventType = normEvent,
                    imei = rawImei,
                    imsi = rawImsi,
                    cellId = rawCell,
                    lac = rawAt(CdrField.LAC),
                    location = rawAt(CdrField.LOCATION),
                    latitude = rawAt(CdrField.LATITUDE)?.toDoubleOrNull(),
                    longitude = rawAt(CdrField.LONGITUDE)?.toDoubleOrNull(),
                    operatorName = rawAt(CdrField.OPERATOR) ?: defaultOperator,
                    validationStatus = status.name
                )
            )
        }

        val total = rawRows.size
        if (columnCountMismatchRows > 0) {
            normalizationWarnings.add("$columnCountMismatchRows row(s) had a different column count than the header row.")
        }
        if (unrecognizedColumns.isNotEmpty()) {
            normalizationWarnings.add("Unrecognized columns (${unrecognizedColumns.size}): ${unrecognizedColumns.joinToString(", ")}")
        }
        if (missingMandatoryFields.isNotEmpty()) {
            normalizationWarnings.add("Missing mandatory column mappings: ${missingMandatoryFields.joinToString(", ")}")
        }

        // Compute weighted score from APPLICABLE fields only (missing optional columns do NOT penalize score!)
        val mandatoryCompletenessScore = if (mandatoryTotalSlots > 0) {
            (mandatoryPresentSlots.toDouble() / mandatoryTotalSlots) * 100.0
        } else 0.0

        val phoneApplicable = callingValid + callingInvalid + calledValid + calledInvalid
        val phoneValidityScore = if (phoneApplicable > 0) {
            ((callingValid + calledValid).toDouble() / phoneApplicable) * 100.0
        } else 0.0

        val dtApplicable = if (hasDateTimeMapped || hasDateMapped || hasTimeMapped) dtValid + dtInvalid else 0
        val dateTimeValidityScore = if (dtApplicable > 0) (dtValid.toDouble() / dtApplicable) * 100.0 else 0.0

        val durApplicable = if (hasDurationMapped) durValid + durInvalid else 0
        val durationValidityScore = if (durApplicable > 0) (durValid.toDouble() / durApplicable) * 100.0 else 0.0

        val eventApplicable = if (hasEventMapped) eventValid + eventInvalid else 0
        val eventTypeValidityScore = if (eventApplicable > 0) (eventValid.toDouble() / eventApplicable) * 100.0 else 0.0

        val consistencyPenalty = if (total > 0) {
            val mismatchRate = columnCountMismatchRows.toDouble() / total
            val dupRate = existingDuplicateCount.toDouble() / total
            ((mismatchRate * 0.7) + (dupRate * 0.3)).coerceIn(0.0, 1.0)
        } else 0.0
        val consistencyScore = (1.0 - consistencyPenalty) * 100.0

        val applicableWeights = mutableMapOf<String, Double>()
        applicableWeights["Mandatory Completeness"] = WEIGHT_MANDATORY_COMPLETENESS
        applicableWeights["Phone Validity"] = WEIGHT_PHONE_VALIDITY
        if (hasDateTimeMapped || hasDateMapped || hasTimeMapped) applicableWeights["Date/Time Validity"] = WEIGHT_DATETIME_VALIDITY
        if (hasDurationMapped) applicableWeights["Duration Validity"] = WEIGHT_DURATION_VALIDITY
        if (hasEventMapped) applicableWeights["Event Type Validity"] = WEIGHT_EVENT_VALIDITY
        applicableWeights["Data Consistency"] = WEIGHT_CONSISTENCY

        val weightSum = applicableWeights.values.sum().takeIf { it > 0.0 } ?: 1.0
        val normalizedWeights = applicableWeights.mapValues { it.value / weightSum }

        var overall = 0.0
        overall += (normalizedWeights["Mandatory Completeness"] ?: 0.0) * mandatoryCompletenessScore
        overall += (normalizedWeights["Phone Validity"] ?: 0.0) * phoneValidityScore
        overall += (normalizedWeights["Date/Time Validity"] ?: 0.0) * dateTimeValidityScore
        overall += (normalizedWeights["Duration Validity"] ?: 0.0) * durationValidityScore
        overall += (normalizedWeights["Event Type Validity"] ?: 0.0) * eventTypeValidityScore
        overall += (normalizedWeights["Data Consistency"] ?: 0.0) * consistencyScore

        // Separate completeness and validity percentages
        val totalCompletenessSlots = mandatoryTotalSlots + optionalTotalSlots
        val totalCompletenessPresent = mandatoryPresentSlots + optionalPresentSlots
        val completenessScore = if (totalCompletenessSlots > 0) {
            (totalCompletenessPresent.toDouble() / totalCompletenessSlots) * 100.0
        } else mandatoryCompletenessScore

        val validChecks = callingValid + calledValid + dtValid + durValid + eventValid + imeiValid + imsiValid + cellValid
        val totalChecks = validChecks + callingInvalid + calledInvalid + dtInvalid + durInvalid + eventInvalid + imeiInvalid + imsiInvalid + cellInvalid
        val validityScore = if (totalChecks > 0) (validChecks.toDouble() / totalChecks) * 100.0 else 0.0

        val fieldStats = buildList {
            fun addStat(name: String, v: Int, inv: Int, m: Int) {
                val app = v + inv
                val acc = if (app > 0) (v.toDouble() / app) * 100.0 else 100.0
                add(FieldValidationStat(name, app, v, inv, m, round1(acc)))
            }
            addStat("Calling Number", callingValid, callingInvalid, callingMissing)
            addStat("Called Number", calledValid, calledInvalid, calledMissing)
            if (hasDateTimeMapped || hasDateMapped || hasTimeMapped) addStat("Date / Time", dtValid, dtInvalid, dtMissing)
            if (hasDurationMapped) addStat("Duration", durValid, durInvalid, durMissing)
            if (hasEventMapped) addStat("Event Type", eventValid, eventInvalid, eventMissing)
            if (hasImeiMapped) addStat("IMEI", imeiValid, imeiInvalid, imeiMissing)
            if (hasImsiMapped) addStat("IMSI", imsiValid, imsiInvalid, imsiMissing)
            if (hasCellMapped) addStat("Cell ID", cellValid, cellInvalid, cellMissing)
        }

        val recommendations = buildList {
            if (missingMandatoryFields.isNotEmpty()) {
                add("Map missing mandatory column(s): ${missingMandatoryFields.joinToString(", ")} and reprocess the file.")
            }
            if (callingInvalid + calledInvalid > 0) {
                add("Review ${callingInvalid + calledInvalid} invalid phone number(s) — check delimiter or column alignment.")
            }
            if (dtInvalid > 0) {
                add("Verify date/time format configuration for $dtInvalid unparseable timestamp(s).")
            }
            if (durInvalid > 0) {
                add("Adjust Duration Format setting (Seconds / HH:MM:SS / MM:SS / Minutes) for $durInvalid invalid duration(s).")
            }
            if (unrecognizedColumns.isNotEmpty()) {
                add("Review ${unrecognizedColumns.size} unrecognized column(s) and save an updated CSV mapping profile if needed.")
            }
            if (columnCountMismatchRows > 0) {
                add("Inspect $columnCountMismatchRows malformed row(s) with mismatched column counts.")
            }
            if (existingDuplicateCount > 0) {
                add("Review $existingDuplicateCount probable duplicate record(s) before excluding from analysis.")
            }
            if (isEmpty()) {
                add("Data quality looks strong. No corrective actions required.")
            }
        }

        val quality = QualityScoreBreakdown(
            overallScore = round1(overall.coerceIn(0.0, 100.0)),
            completenessScore = round1(completenessScore.coerceIn(0.0, 100.0)),
            validityScore = round1(validityScore.coerceIn(0.0, 100.0)),
            mandatoryCompletenessScore = round1(mandatoryCompletenessScore),
            dateTimeValidityScore = round1(dateTimeValidityScore),
            phoneValidityScore = round1(phoneValidityScore),
            durationValidityScore = round1(durationValidityScore),
            eventTypeValidityScore = round1(eventTypeValidityScore),
            consistencyScore = round1(consistencyScore),
            applicableWeights = normalizedWeights.mapValues { round1(it.value * 100.0) },
            totalRecords = total,
            validRecords = validRecords,
            warningRecords = warningRecords,
            invalidRecords = invalidRecords,
            incompleteRecords = incompleteRecords,
            duplicateRecords = existingDuplicateCount,
            unrecognizedColumns = unrecognizedColumns,
            missingMandatoryFields = missingMandatoryFields,
            normalizationWarnings = normalizationWarnings,
            fieldStats = fieldStats,
            recommendations = recommendations
        )

        return ValidationBatchResult(records = records, validationLogs = logs, quality = quality)
    }

    fun normalizePhone(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(PHONE_CLEAN_REGEX, "")
        return cleaned.takeIf { it.isNotEmpty() }
    }

    fun normalizeEventType(raw: String): String {
        val v = raw.trim().lowercase()
        return when {
            v.contains("in") && v.contains("sms") || v == "mt_sms" || v == "sms_in" -> "SMS_IN"
            v.contains("out") && v.contains("sms") || v == "mo_sms" || v == "sms_out" -> "SMS_OUT"
            v.contains("sms") || v.contains("msg") -> "SMS_OUT"
            v.contains("miss") || v.contains("unans") -> "MISSED"
            v.contains("in") || v == "mt" || v == "moc_in" || v == "incoming" || v == "rec" -> "INCOMING"
            v.contains("out") || v == "mo" || v == "moc" || v == "outgoing" || v == "dial" -> "OUTGOING"
            v.contains("data") || v.contains("gprs") || v.contains("internet") -> "DATA"
            v == "voice" || v == "call" -> "OUTGOING"
            else -> "UNKNOWN"
        }
    }

    fun parseDurationSeconds(raw: String, format: DurationFormat): Long? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        return when {
            clean.matches(Regex("^\\d{1,2}:\\d{2}:\\d{2}$")) -> {
                val parts = clean.split(":").map { it.toLongOrNull() ?: return null }
                parts[0] * 3600 + parts[1] * 60 + parts[2]
            }
            clean.matches(Regex("^\\d{1,3}:\\d{2}$")) -> {
                val parts = clean.split(":").map { it.toLongOrNull() ?: return null }
                parts[0] * 60 + parts[1]
            }
            format == DurationFormat.MINUTES -> {
                clean.toDoubleOrNull()?.let { (it * 60.0).roundToInt().toLong() }
            }
            else -> clean.toLongOrNull() ?: clean.toDoubleOrNull()?.roundToInt()?.toLong()
        }
    }

    private fun parseDateTime(raw: String, formatters: List<java.time.format.DateTimeFormatter>): LocalDateTime? {
        for (fmt in formatters) {
            runCatching { return LocalDateTime.parse(raw, fmt) }
        }
        return null
    }

    private fun parseDate(raw: String, formatters: List<java.time.format.DateTimeFormatter>): LocalDate? {
        for (fmt in formatters) {
            runCatching { return LocalDate.parse(raw, fmt) }
        }
        return null
    }

    private fun parseTime(raw: String, formatters: List<java.time.format.DateTimeFormatter>): LocalTime? {
        for (fmt in formatters) {
            runCatching { return LocalTime.parse(raw, fmt) }
        }
        return null
    }

    fun passesLuhnCheck(digits: String): Boolean {
        if (digits.isEmpty() || !digits.all { it.isDigit() }) return false
        var sum = 0
        var doubleIt = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (doubleIt) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            doubleIt = !doubleIt
        }
        return sum % 10 == 0
    }

    private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0
}
