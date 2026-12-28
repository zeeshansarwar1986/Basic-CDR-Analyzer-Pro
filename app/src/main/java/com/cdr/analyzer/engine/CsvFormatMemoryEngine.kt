package com.cdr.analyzer.engine

import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.model.ColumnMappingConfig
import com.cdr.analyzer.data.model.CsvInspectionResult
import com.cdr.analyzer.data.model.DurationFormat
import com.google.gson.Gson

data class ProfileMatch(
    val profile: CsvFormatProfileEntity,
    val score: Double, // 0.0..1.0 structural compatibility
    val exactSignatureMatch: Boolean
)

/**
 * Intelligent Auto Format Memory Engine.
 * Matches incoming CSV structures against saved CSVFormatProfiles by structural
 * compatibility (signature, header set overlap, column positions, delimiter).
 * Never matches solely on operator name.
 */
object CsvFormatMemoryEngine {

    private val gson = Gson()
    const val AUTO_APPLY_THRESHOLD = 0.85
    const val CONFIRMATION_THRESHOLD = 0.80

    fun findBestMatchingProfile(
        headers: List<String>,
        delimiter: String,
        savedProfiles: List<CsvFormatProfileEntity>
    ): ProfileMatch? {
        if (savedProfiles.isEmpty() || headers.isEmpty()) return null
        val signature = CsvParserUtils.buildHeaderSignature(headers, delimiter)
        val normHeaders = headers.map { CsvParserUtils.normalizeHeader(it) }
        val normSet = normHeaders.toSet()

        var best: ProfileMatch? = null

        for (profile in savedProfiles) {
            if (profile.columnHeaderSignature == signature) {
                return ProfileMatch(profile = profile, score = 1.0, exactSignatureMatch = true)
            }

            val profileConfig = runCatching {
                gson.fromJson(profile.columnMappingConfig, ColumnMappingConfig::class.java)
            }.getOrNull() ?: continue

            val profileNormHeaders = profileConfig.headers.map { CsvParserUtils.normalizeHeader(it) }
            val profileSet = profileNormHeaders.toSet()
            if (profileSet.isEmpty()) continue

            val intersection = normSet.intersect(profileSet).size.toDouble()
            val union = normSet.union(profileSet).size.toDouble()
            val jaccard = if (union > 0) intersection / union else 0.0

            val positionMatches = normHeaders.indices.count { i ->
                i < profileNormHeaders.size && normHeaders[i] == profileNormHeaders[i]
            }.toDouble()
            val maxLen = maxOf(normHeaders.size, profileNormHeaders.size).toDouble()
            val positionalScore = if (maxLen > 0) positionMatches / maxLen else 0.0

            val delimiterBonus = if (profile.delimiter == delimiter) 0.10 else 0.0
            val totalScore = (jaccard * 0.60 + positionalScore * 0.30 + delimiterBonus).coerceIn(0.0, 0.99)

            if (totalScore >= 0.72 && (best == null || totalScore > best.score)) {
                best = ProfileMatch(profile = profile, score = totalScore, exactSignatureMatch = false)
            }
        }
        return best
    }

    /** Full Auto Recognition Workflow combining saved profile memory + fallback auto detection. */
    fun inspectCsv(
        fileName: String,
        sampleBytes: ByteArray,
        sampleLines: List<String>,
        savedProfiles: List<CsvFormatProfileEntity>,
        forcedProfile: CsvFormatProfileEntity? = null
    ): CsvInspectionResult {
        val encoding = forcedProfile?.encoding ?: CsvParserUtils.detectEncoding(sampleBytes)
        val cleanLines = sampleLines.map { CsvParserUtils.stripBom(it) }.filter { it.isNotBlank() }
        val delimiter = forcedProfile?.delimiter ?: CsvParserUtils.detectDelimiter(cleanLines)
        val headers = cleanLines.firstOrNull()?.let { CsvParserUtils.parseLine(it, delimiter) } ?: emptyList()
        val sampleRows = cleanLines.drop(1).take(30).map { CsvParserUtils.parseLine(it, delimiter) }
        val signature = CsvParserUtils.buildHeaderSignature(headers, delimiter)

        val matchedProfile = if (forcedProfile != null) {
            ProfileMatch(forcedProfile, 1.0, forcedProfile.columnHeaderSignature == signature)
        } else {
            findBestMatchingProfile(headers, delimiter, savedProfiles)
        }

        if (matchedProfile != null && (matchedProfile.score >= AUTO_APPLY_THRESHOLD || forcedProfile != null)) {
            val savedConfig = runCatching {
                gson.fromJson(matchedProfile.profile.columnMappingConfig, ColumnMappingConfig::class.java)
            }.getOrNull()

            if (savedConfig != null) {
                val validMapping = savedConfig.fieldToColumnIndex.filterValues { it in headers.indices }
                val usedCols = validMapping.values.toSet()
                val unrecognized = headers.indices.filter { it !in usedCols }
                val durationFmt = runCatching {
                    DurationFormat.valueOf(matchedProfile.profile.durationFormat)
                }.getOrDefault(DurationFormat.SECONDS)

                val warnings = mutableListOf<String>()
                if (!matchedProfile.exactSignatureMatch) {
                    warnings.add("Matched profile '${matchedProfile.profile.profileName}' with ${(matchedProfile.score * 100).toInt()}% structural compatibility.")
                }

                return CsvInspectionResult(
                    fileName = fileName,
                    delimiter = delimiter,
                    encoding = encoding,
                    headers = headers,
                    headerSignature = signature,
                    sampleRows = sampleRows,
                    detectedDateFormat = matchedProfile.profile.dateFormat
                        ?: AutoColumnDetectionEngine.detectDateFormat(
                            validMapping["DATE"]?.let { c -> sampleRows.mapNotNull { it.getOrNull(c) } } ?: emptyList()
                        ),
                    detectedTimeFormat = matchedProfile.profile.timeFormat,
                    detectedDurationFormat = durationFmt,
                    detectedOperator = matchedProfile.profile.operatorName,
                    operatorConfidence = if (matchedProfile.profile.operatorName != null) matchedProfile.score else 0.0,
                    matchedProfileId = matchedProfile.profile.profileId,
                    matchedProfileName = matchedProfile.profile.profileName,
                    profileMatchScore = matchedProfile.score,
                    suggestedMapping = ColumnMappingConfig(
                        fieldToColumnIndex = validMapping,
                        headers = headers,
                        unrecognizedColumnIndices = unrecognized
                    ),
                    mappingConfidence = matchedProfile.score,
                    requiresConfirmation = !matchedProfile.exactSignatureMatch && forcedProfile == null,
                    warnings = warnings
                )
            }
        }

        // No strong saved profile match -> run full Auto Column Detection Engine
        val auto = AutoColumnDetectionEngine.detect(headers, sampleRows)
        val warnings = auto.warnings.toMutableList()
        if (matchedProfile != null) {
            warnings.add("Partial profile match: '${matchedProfile.profile.profileName}' (${(matchedProfile.score * 100).toInt()}%). Review before saving.")
        }

        return CsvInspectionResult(
            fileName = fileName,
            delimiter = delimiter,
            encoding = encoding,
            headers = headers,
            headerSignature = signature,
            sampleRows = sampleRows,
            detectedDateFormat = auto.detectedDateFormat,
            detectedTimeFormat = auto.detectedTimeFormat,
            detectedDurationFormat = auto.detectedDurationFormat,
            detectedOperator = auto.detectedOperator,
            operatorConfidence = auto.operatorConfidence,
            matchedProfileId = matchedProfile?.profile?.profileId,
            matchedProfileName = matchedProfile?.profile?.profileName,
            profileMatchScore = matchedProfile?.score ?: 0.0,
            suggestedMapping = auto.mapping,
            mappingConfidence = auto.mappingConfidence,
            requiresConfirmation = auto.mappingConfidence < CONFIRMATION_THRESHOLD || auto.warnings.isNotEmpty(),
            warnings = warnings
        )
    }
}
