package com.cdr.analyzer.engine

import com.cdr.analyzer.data.model.CdrField
import com.cdr.analyzer.data.model.ColumnMappingConfig
import com.cdr.analyzer.data.model.DurationFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

data class AutoDetectionResult(
    val mapping: ColumnMappingConfig,
    val mappingConfidence: Double,
    val detectedDateFormat: String?,
    val detectedTimeFormat: String?,
    val detectedDurationFormat: DurationFormat,
    val detectedOperator: String?,
    val operatorConfidence: Double,
    val warnings: List<String>
)

/**
 * Full Auto Column Detection Engine that inspects column headers AND sample rows.
 * Never guesses an operator from an ambiguous structure.
 */
object AutoColumnDetectionEngine {

    private val HEADER_ALIASES: Map<CdrField, List<String>> = mapOf(
        CdrField.CALLING_NUMBER to listOf(
            "call_org_num", "a_party", "a_number", "aparty", "anumber", "calling", "calling_number",
            "calling_no", "caller", "caller_id", "source", "src", "origin", "msisdn",
            "from", "from_number", "call_from", "sub_a"
        ),
        CdrField.CALLED_NUMBER to listOf(
            "call_dialed_num", "b_number", "b_party", "bparty", "bnumber", "called", "called_number",
            "called_no", "callee", "destination", "dest", "dst", "to", "to_number",
            "dialed", "dialled", "call_to", "sub_b", "other_party"
        ),
        CdrField.DATE_TIME to listOf(
            "start_time", "datetime", "date_time", "timestamp", "call_timestamp", "call_datetime",
            "event_time", "date_and_time", "strt_tm", "call_date_time"
        ),
        CdrField.DATE to listOf(
            "date", "call_date", "event_date", "dt", "start_date", "strt_dt"
        ),
        CdrField.TIME to listOf(
            "time", "call_time", "event_time_only", "tm", "start_tm"
        ),
        CdrField.DURATION to listOf(
            "duration_seconds", "duration_sec", "duration", "dur", "call_duration", "sec", "secs",
            "seconds", "call_dur", "bill_sec", "length"
        ),
        CdrField.EVENT_TYPE to listOf(
            "direction", "call_direction", "event_type", "call_type", "type", "dir",
            "service", "service_type", "event", "activity", "in_out"
        ),
        CdrField.IMEI to listOf(
            "imei", "imei_no", "imei_number", "device_id", "handset_imei", "a_imei"
        ),
        CdrField.IMSI to listOf(
            "imsi", "imsi_no", "imsi_number", "sim_id", "a_imsi"
        ),
        CdrField.CELL_ID to listOf(
            "cell_id", "cellid", "cid", "cell", "tower_id", "cell_code", "lac_cell", "eci", "nci"
        ),
        CdrField.LAC to listOf(
            "lac_id", "lac", "location_area", "location_area_code"
        ),
        CdrField.MCC to listOf(
            "mcc", "mobile_country_code", "country_code_mcc"
        ),
        CdrField.MNC to listOf(
            "mnc", "mobile_network_code", "network_code_mnc"
        ),
        CdrField.TAC to listOf(
            "tac", "tac_id", "tracking_area", "tracking_area_code"
        ),
        CdrField.CGI to listOf(
            "cgi", "cell_global_id", "cell_global_identity"
        ),
        CdrField.ECGI to listOf(
            "ecgi", "eutran_cgi", "e_utran_cgi", "eutran_cell_global_id"
        ),
        CdrField.ENODEB_ID to listOf(
            "enodeb_id", "enodeb", "enb_id", "enb", "e_nodeb_id"
        ),
        CdrField.GNODEB_ID to listOf(
            "gnodeb_id", "gnodeb", "gnb_id", "gnb", "g_nodeb_id"
        ),
        CdrField.LOCATION to listOf(
            "location", "site_id", "site", "site_name", "address", "cell_address", "tower_location",
            "area", "city", "site_address"
        ),
        CdrField.LATITUDE to listOf("latitude", "lat"),
        CdrField.LONGITUDE to listOf("longitude", "lon", "lng", "long"),
        CdrField.OPERATOR to listOf("operator", "network", "carrier", "telco", "provider")
    )

    val DATE_TIME_PATTERNS = listOf(
        "uuuu-MM-dd HH:mm:ss",
        "uuuu/MM/dd HH:mm:ss",
        "dd/MM/uuuu HH:mm:ss",
        "dd-MM-uuuu HH:mm:ss",
        "MM/dd/uuuu HH:mm:ss",
        "dd/MM/uuuu HH:mm",
        "uuuu-MM-dd HH:mm",
        "uuuu-MM-dd'T'HH:mm:ss",
        "dd-MMM-uuuu HH:mm:ss"
    )

    val DATE_PATTERNS = listOf(
        "uuuu-MM-dd",
        "dd/MM/uuuu",
        "dd-MM-uuuu",
        "MM/dd/uuuu",
        "uuuu/MM/dd",
        "dd-MMM-uuuu",
        "dd MMM uuuu"
    )

    val TIME_PATTERNS = listOf(
        "HH:mm:ss",
        "HH:mm",
        "hh:mm:ss a",
        "hh:mm a"
    )

    // Operator signatures require BOTH distinctive header tokens AND high match threshold.
    private val OPERATOR_HEADER_SIGNATURES = mapOf(
        "Jazz" to listOf("a_party", "b_party", "strt_tm", "lac_id", "cell_id", "site_location"),
        "Zong" to listOf("calling_number", "called_number", "call_type", "duration_sec", "cgi"),
        "Telenor" to listOf("a_number", "b_number", "start_date", "start_time", "call_dur", "site_address"),
        "Ufone" to listOf("msisdn", "b_number", "event_date", "event_time", "dur", "cell_address")
    )

    fun detect(headers: List<String>, sampleRows: List<List<String>>): AutoDetectionResult {
        val mapping = mutableMapOf<String, Int>()
        val usedIndices = mutableSetOf<Int>()
        val warnings = mutableListOf<String>()

        val normHeaders = headers.map { CsvParserUtils.normalizeHeader(it) }
        val nonMappingTokens = setOf(
            "network_volume", "volume", "end_date", "end_time", "cell_sector",
            "sector", "node_id", "port", "azimuth", "ip", "ip_address"
        )

        // Pass 1: exact normalized header matching ordered by field alias priority
        for ((field, aliases) in HEADER_ALIASES) {
            if (field.name in mapping) continue
            // Don't map standalone DATE/TIME if DATE_TIME is already matched (avoid grabbing End Date/End Time)
            if ((field == CdrField.DATE || field == CdrField.TIME) && CdrField.DATE_TIME.name in mapping) {
                continue
            }
            for (alias in aliases) {
                val matchedIdx = normHeaders.indices.firstOrNull { idx ->
                    idx !in usedIndices && normHeaders[idx] == alias
                }
                if (matchedIdx != null) {
                    mapping[field.name] = matchedIdx
                    usedIndices.add(matchedIdx)
                    break
                }
            }
        }

        // Pass 2: fuzzy substring header matching for remaining columns (skipping known technical non-mapped fields)
        headers.forEachIndexed { idx, _ ->
            if (idx in usedIndices) return@forEachIndexed
            val norm = normHeaders[idx]
            if (norm.isEmpty() || norm in nonMappingTokens) return@forEachIndexed
            val bestField = HEADER_ALIASES.entries
                .filter { (f, _) ->
                    f.name !in mapping &&
                        !((f == CdrField.DATE || f == CdrField.TIME) && CdrField.DATE_TIME.name in mapping)
                }
                .firstOrNull { (_, aliases) ->
                    aliases.any { alias ->
                        alias.length >= 4 && (norm.contains(alias) || alias.contains(norm))
                    }
                }?.key
            if (bestField != null) {
                mapping[bestField.name] = idx
                usedIndices.add(idx)
            }
        }

        // Pass 3: content-pattern fallback for IMEI, IMSI, Duration, DateTime if still unmapped
        if (sampleRows.isNotEmpty()) {
            headers.indices.filter { it !in usedIndices }.forEach { idx ->
                val values = sampleRows.mapNotNull { it.getOrNull(idx)?.trim() }.filter { it.isNotEmpty() }
                if (values.isEmpty()) return@forEach
                when {
                    CdrField.IMEI.name !in mapping && values.count { it.matches(Regex("^\\d{15}$")) } >= (values.size * 0.7) -> {
                        val headerHint = CsvParserUtils.normalizeHeader(headers[idx])
                        if (headerHint.contains("imei") || headerHint.contains("device")) {
                            mapping[CdrField.IMEI.name] = idx
                            usedIndices.add(idx)
                        }
                    }
                    CdrField.DATE_TIME.name !in mapping && CdrField.DATE.name !in mapping &&
                        values.count { detectSingleDateTimeFormat(it) != null } >= (values.size * 0.7) -> {
                        mapping[CdrField.DATE_TIME.name] = idx
                        usedIndices.add(idx)
                    }
                    CdrField.DATE.name !in mapping && CdrField.DATE_TIME.name !in mapping &&
                        values.count { detectSingleDateFormat(it) != null } >= (values.size * 0.7) -> {
                        mapping[CdrField.DATE.name] = idx
                        usedIndices.add(idx)
                    }
                    CdrField.TIME.name !in mapping && CdrField.DATE_TIME.name !in mapping &&
                        values.count { detectSingleTimeFormat(it) != null } >= (values.size * 0.7) -> {
                        mapping[CdrField.TIME.name] = idx
                        usedIndices.add(idx)
                    }
                    CdrField.DURATION.name !in mapping &&
                        values.count { it.matches(Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")) } >= (values.size * 0.7) -> {
                        mapping[CdrField.DURATION.name] = idx
                        usedIndices.add(idx)
                    }
                }
            }
        }

        val unrecognized = headers.indices.filter { it !in usedIndices }

        // Detect date, time, and duration formats from sample rows
        val detectedDateFormat = mapping[CdrField.DATE_TIME.name]?.let { col ->
            detectDateTimeFormat(sampleRows.mapNotNull { it.getOrNull(col) })
        } ?: mapping[CdrField.DATE.name]?.let { col ->
            detectDateFormat(sampleRows.mapNotNull { it.getOrNull(col) })
        }

        val detectedTimeFormat = mapping[CdrField.TIME.name]?.let { col ->
            detectTimeFormat(sampleRows.mapNotNull { it.getOrNull(col) })
        }

        val detectedDurationFormat = mapping[CdrField.DURATION.name]?.let { col ->
            detectDurationFormat(sampleRows.mapNotNull { it.getOrNull(col) })
        } ?: DurationFormat.SECONDS

        // Detect operator strictly from unambiguous structural/content evidence
        val (detectedOperator, operatorConfidence) = detectOperatorUnambiguously(headers, sampleRows, mapping)

        // Compute overall mapping confidence (0.0..1.0)
        val hasCalling = CdrField.CALLING_NUMBER.name in mapping
        val hasCalled = CdrField.CALLED_NUMBER.name in mapping
        val hasDateOrDateTime = CdrField.DATE_TIME.name in mapping || CdrField.DATE.name in mapping
        val hasDuration = CdrField.DURATION.name in mapping
        val hasEvent = CdrField.EVENT_TYPE.name in mapping

        var score = 0.0
        if (hasCalling) score += 0.25 else warnings.add("Calling number (A-Party) column could not be auto-detected.")
        if (hasCalled) score += 0.25 else warnings.add("Called number (B-Party) column could not be auto-detected.")
        if (hasDateOrDateTime) score += 0.20 else warnings.add("Date/Timestamp column could not be auto-detected.")
        if (hasDuration) score += 0.15
        if (hasEvent) score += 0.10
        if (headers.isNotEmpty()) {
            val mappedRatio = (headers.size - unrecognized.size).toDouble() / headers.size
            score += 0.05 * mappedRatio
        }
        val confidence = score.coerceIn(0.0, 1.0)

        if (unrecognized.isNotEmpty()) {
            val names = unrecognized.mapNotNull { headers.getOrNull(it) }.joinToString(", ")
            warnings.add("Unrecognized columns (${unrecognized.size}): $names")
        }

        return AutoDetectionResult(
            mapping = ColumnMappingConfig(
                fieldToColumnIndex = mapping,
                headers = headers,
                unrecognizedColumnIndices = unrecognized
            ),
            mappingConfidence = confidence,
            detectedDateFormat = detectedDateFormat,
            detectedTimeFormat = detectedTimeFormat,
            detectedDurationFormat = detectedDurationFormat,
            detectedOperator = detectedOperator,
            operatorConfidence = operatorConfidence,
            warnings = warnings
        )
    }

    private fun detectOperatorUnambiguously(
        headers: List<String>,
        sampleRows: List<List<String>>,
        mapping: Map<String, Int>
    ): Pair<String?, Double> {
        // 1. Check explicit operator column values first
        mapping[CdrField.OPERATOR.name]?.let { col ->
            val values = sampleRows.mapNotNull { it.getOrNull(col)?.trim() }.filter { it.isNotEmpty() }
            if (values.isNotEmpty()) {
                val top = values.groupingBy { it }.eachCount().maxByOrNull { it.value }
                if (top != null && top.value.toDouble() / values.size >= 0.8) {
                    return top.key to (top.value.toDouble() / values.size)
                }
            }
        }

        // 2. Compare normalized headers against known telecom operator signatures.
        // Never assume an operator if confidence < 0.70 or if two operators tie closely.
        val normHeaders = headers.map { CsvParserUtils.normalizeHeader(it) }.toSet()
        val scores = OPERATOR_HEADER_SIGNATURES.mapValues { (_, sig) ->
            val matched = sig.count { it in normHeaders }
            matched.toDouble() / sig.size
        }.entries.sortedByDescending { it.value }

        val best = scores.firstOrNull() ?: return null to 0.0
        val second = scores.getOrNull(1)?.value ?: 0.0
        return if (best.value >= 0.70 && (best.value - second) >= 0.20) {
            best.key to best.value
        } else {
            null to 0.0 // Ambiguous — do NOT assume operator
        }
    }

    fun detectDateTimeFormat(samples: List<String>): String? {
        val clean = samples.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return null
        return DATE_TIME_PATTERNS.firstOrNull { pattern ->
            val fmt = strictFormatter(pattern)
            clean.count { runCatching { LocalDateTime.parse(it, fmt) }.isSuccess } >= (clean.size * 0.6)
        }
    }

    fun detectDateFormat(samples: List<String>): String? {
        val clean = samples.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return null
        return DATE_PATTERNS.firstOrNull { pattern ->
            val fmt = strictFormatter(pattern)
            clean.count { runCatching { LocalDate.parse(it, fmt) }.isSuccess } >= (clean.size * 0.6)
        }
    }

    fun detectTimeFormat(samples: List<String>): String? {
        val clean = samples.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return null
        return TIME_PATTERNS.firstOrNull { pattern ->
            val fmt = strictFormatter(pattern)
            clean.count { runCatching { LocalTime.parse(it, fmt) }.isSuccess } >= (clean.size * 0.6)
        }
    }

    private fun detectSingleDateTimeFormat(value: String): String? =
        DATE_TIME_PATTERNS.firstOrNull { runCatching { LocalDateTime.parse(value, strictFormatter(it)) }.isSuccess }

    private fun detectSingleDateFormat(value: String): String? =
        DATE_PATTERNS.firstOrNull { runCatching { LocalDate.parse(value, strictFormatter(it)) }.isSuccess }

    private fun detectSingleTimeFormat(value: String): String? =
        TIME_PATTERNS.firstOrNull { runCatching { LocalTime.parse(value, strictFormatter(it)) }.isSuccess }

    fun detectDurationFormat(samples: List<String>): DurationFormat {
        val clean = samples.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return DurationFormat.SECONDS
        val hhmmss = clean.count { it.matches(Regex("^\\d{1,2}:\\d{2}:\\d{2}$")) }
        val mmss = clean.count { it.matches(Regex("^\\d{1,3}:\\d{2}$")) }
        val decimal = clean.count { it.matches(Regex("^\\d+\\.\\d+$")) }
        return when {
            hhmmss >= clean.size * 0.6 -> DurationFormat.HH_MM_SS
            mmss >= clean.size * 0.6 -> DurationFormat.MM_SS
            decimal >= clean.size * 0.6 -> DurationFormat.MINUTES
            else -> DurationFormat.SECONDS
        }
    }

    fun strictFormatter(pattern: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)
}
