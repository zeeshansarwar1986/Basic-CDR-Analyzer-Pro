package com.cdr.analyzer.data.repository

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.cdr.analyzer.data.local.CdrDatabase
import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.CsvColumnMappingHistoryEntity
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.local.entity.FileComparisonResultEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.local.entity.RecordValidationLogEntity
import com.cdr.analyzer.data.model.ColumnMappingConfig
import com.cdr.analyzer.data.model.CrossFileComparisonSummary
import com.cdr.analyzer.data.model.CsvInspectionResult
import com.cdr.analyzer.data.model.DuplicateHandlingMode
import com.cdr.analyzer.data.model.DurationFormat
import com.cdr.analyzer.data.model.InvestigationSummary
import com.cdr.analyzer.data.model.TowerFilterState
import com.cdr.analyzer.data.model.TowerImportSummary
import com.cdr.analyzer.data.model.TowerIntelligenceDashboard
import com.cdr.analyzer.data.local.entity.MapFilterHistoryEntity
import com.cdr.analyzer.data.local.entity.PhoneTowerEventEntity
import com.cdr.analyzer.data.local.entity.TowerActivityEntity
import com.cdr.analyzer.data.local.entity.TowerCoordinateEntity
import com.cdr.analyzer.data.local.entity.TowerDataSourceEntity
import com.cdr.analyzer.data.local.entity.TowerImportHistoryEntity
import com.cdr.analyzer.data.local.entity.TowerReferenceEntity
import com.cdr.analyzer.data.local.entity.TowerVerificationLogEntity
import com.cdr.analyzer.engine.CsvFormatMemoryEngine
import com.cdr.analyzer.engine.CsvParserUtils
import com.cdr.analyzer.engine.CrossFileComparisonEngine
import com.cdr.analyzer.engine.DuplicateDetectionEngine
import com.cdr.analyzer.engine.InvestigationIntelligenceEngine
import com.cdr.analyzer.engine.RecordNormalizerAndValidator
import com.cdr.analyzer.engine.TowerIntelligenceEngine
import com.cdr.analyzer.engine.XlsxParserUtils
import com.cdr.analyzer.report.CaseReportPayload
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class ImportCommitOptions(
    val caseId: Long,
    val uri: Uri,
    val fileName: String,
    val delimiter: String,
    val encoding: String,
    val headers: List<String>,
    val mapping: ColumnMappingConfig,
    val dateFormat: String?,
    val timeFormat: String?,
    val durationFormat: DurationFormat,
    val operatorName: String?,
    val selectedProfileId: Long?,
    val saveAsNewProfileName: String?,
    val updateExistingProfile: Boolean,
    val confidenceScore: Double
)

/**
 * Central offline repository integrating Room persistence with:
 * - Intelligent Auto Format Memory (CSVFormatProfiles + CSVColumnMappingHistory)
 * - Multi-CSV Import & Cross-File Comparison (FileComparisonResults + DuplicateDetectionResults)
 * - Data Quality Score & Validation Engine (DataQualityReports + RecordValidationLogs)
 */
class CdrRepository(private val db: CdrDatabase) {

    private val gson = Gson()

    fun observeCases(): Flow<List<CdrCaseEntity>> = db.caseDao().observeAllCases()
    fun observeCaseCount(): Flow<Int> = db.caseDao().observeCaseCount()
    fun observeProfiles(): Flow<List<CsvFormatProfileEntity>> = db.profileDao().observeAllProfiles()
    fun observeProfileCount(): Flow<Int> = db.profileDao().observeProfileCount()
    fun observeTotalFileCount(): Flow<Int> = db.importedFileDao().observeTotalFileCount()
    fun observeTotalRecordCount(): Flow<Int> = db.recordDao().observeTotalRecordCount()
    fun observeTotalDuplicateCount(): Flow<Int> = db.recordDao().observeTotalDuplicateRecordCount()
    fun observeAverageQualityScore(): Flow<Double?> = db.qualityReportDao().observeAverageQualityScore()
    fun observeFilesForCase(caseId: Long): Flow<List<ImportedFileEntity>> = db.importedFileDao().observeFilesForCase(caseId)
    fun observeAllFiles(): Flow<List<ImportedFileEntity>> = db.importedFileDao().observeAllFiles()
    fun observeComparisonForCase(caseId: Long): Flow<FileComparisonResultEntity?> = db.fileComparisonDao().observeLatestForCase(caseId)
    fun observeDuplicatesForCase(caseId: Long): Flow<List<DuplicateDetectionResultEntity>> = db.duplicateDao().observeForCase(caseId)
    fun observeQualityReportsForCase(caseId: Long): Flow<List<DataQualityReportEntity>> = db.qualityReportDao().observeReportsForCase(caseId)
    fun observeMappingHistory(): Flow<List<CsvColumnMappingHistoryEntity>> = db.mappingHistoryDao().observeRecentHistory(50)

    suspend fun ensureDefaultCase(): CdrCaseEntity = withContext(Dispatchers.IO) {
        val existing = db.caseDao().getAllCases()
        if (existing.isNotEmpty()) return@withContext existing.first()
        val id = db.caseDao().insertCase(
            CdrCaseEntity(
                caseName = "Primary Investigation Case",
                description = "Default offline multi-file CDR analysis workspace."
            )
        )
        db.caseDao().getCaseById(id)!!
    }

    suspend fun createCase(name: String, description: String = ""): Long = withContext(Dispatchers.IO) {
        db.caseDao().insertCase(CdrCaseEntity(caseName = name.trim(), description = description.trim()))
    }

    // ---- Feature 21: Profile CRUD ----

    suspend fun saveProfile(
        profileName: String,
        operatorName: String?,
        headers: List<String>,
        mapping: ColumnMappingConfig,
        delimiter: String,
        encoding: String,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat
    ): Long = withContext(Dispatchers.IO) {
        val signature = CsvParserUtils.buildHeaderSignature(headers, delimiter)
        val now = System.currentTimeMillis()
        db.profileDao().insertProfile(
            CsvFormatProfileEntity(
                profileName = profileName.trim(),
                operatorName = operatorName?.trim()?.takeIf { it.isNotEmpty() },
                columnHeaderSignature = signature,
                columnMappingConfig = gson.toJson(mapping),
                delimiter = delimiter,
                encoding = encoding,
                dateFormat = dateFormat?.takeIf { it.isNotBlank() },
                timeFormat = timeFormat?.takeIf { it.isNotBlank() },
                durationFormat = durationFormat.name,
                createdDate = now,
                lastUsedDate = now,
                usageCount = 1
            )
        )
    }

    suspend fun updateProfile(profile: CsvFormatProfileEntity) = withContext(Dispatchers.IO) {
        db.profileDao().updateProfile(profile)
    }

    suspend fun deleteProfile(profile: CsvFormatProfileEntity) = withContext(Dispatchers.IO) {
        db.profileDao().deleteProfile(profile)
    }

    // ---- Auto Recognition Workflow ----

    suspend fun inspectCsvUri(
        contentResolver: ContentResolver,
        uri: Uri,
        forcedProfileId: Long? = null
    ): CsvInspectionResult = withContext(Dispatchers.IO) {
        val fileName = resolveDisplayName(contentResolver, uri)
        val sampleBytes = contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(4096)
            val read = stream.read(buf)
            if (read > 0) buf.copyOf(read) else ByteArray(0)
        } ?: ByteArray(0)

        if (XlsxParserUtils.isLegacyXlsBytes(sampleBytes) || fileName.lowercase().endsWith(".xls")) {
            throw IllegalArgumentException("Legacy Excel (.xls) is not supported yet. Please save as .xlsx or .csv.")
        }

        val isXlsx = XlsxParserUtils.isXlsxBytes(sampleBytes) || XlsxParserUtils.isXlsxFileName(fileName)
        val profiles = db.profileDao().getAllProfiles()
        val forcedProfile = forcedProfileId?.let { id -> profiles.firstOrNull { it.profileId == id } }

        val (effectiveSampleBytes, sampleLines) = if (isXlsx) {
            val xlsxRows = contentResolver.openInputStream(uri)?.use { stream ->
                XlsxParserUtils.readFirstSheetRows(stream, maxRows = 35)
            } ?: emptyList()
            val csvLines = xlsxRows.map { (_, cells) -> XlsxParserUtils.rowToCsvLine(cells) }
            ByteArray(0) to csvLines
        } else {
            val encoding = CsvParserUtils.detectEncoding(sampleBytes)
            val charset = CsvParserUtils.resolveCharset(encoding)
            val lines = contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, charset)).useLines { seq ->
                    seq.take(35).map { line ->
                        line.replace("\u0000", "").take(8192)
                    }.toList()
                }
            } ?: emptyList()
            sampleBytes to lines
        }

        if (sampleLines.isEmpty()) {
            throw IllegalArgumentException("The selected file '$fileName' appears to be empty or unreadable.")
        }

        val result = CsvFormatMemoryEngine.inspectCsv(
            fileName = fileName,
            sampleBytes = effectiveSampleBytes,
            sampleLines = sampleLines,
            savedProfiles = profiles,
            forcedProfile = forcedProfile
        )
        if (isXlsx) result.copy(encoding = "XLSX-OOXML", delimiter = ",") else result
    }

    // ---- Streaming Multi-File Import with Batched Room Inserts ----

    suspend fun importCsvFile(
        contentResolver: ContentResolver,
        options: ImportCommitOptions
    ): ImportedFileEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var effectiveProfileId = options.selectedProfileId
        var effectiveProfileName: String? = null
        var previousMappingJson: String? = null

        val signature = CsvParserUtils.buildHeaderSignature(options.headers, options.delimiter)

        if (!options.saveAsNewProfileName.isNullOrBlank()) {
            effectiveProfileId = saveProfile(
                profileName = options.saveAsNewProfileName,
                operatorName = options.operatorName,
                headers = options.headers,
                mapping = options.mapping,
                delimiter = options.delimiter,
                encoding = options.encoding,
                dateFormat = options.dateFormat,
                timeFormat = options.timeFormat,
                durationFormat = options.durationFormat
            )
            effectiveProfileName = options.saveAsNewProfileName.trim()
        } else if (effectiveProfileId != null) {
            val existing = db.profileDao().getProfileById(effectiveProfileId)
            if (existing != null) {
                previousMappingJson = existing.columnMappingConfig
                effectiveProfileName = existing.profileName
                if (options.updateExistingProfile) {
                    db.profileDao().updateProfile(
                        existing.copy(
                            columnHeaderSignature = signature,
                            columnMappingConfig = gson.toJson(options.mapping),
                            delimiter = options.delimiter,
                            encoding = options.encoding,
                            dateFormat = options.dateFormat,
                            timeFormat = options.timeFormat,
                            durationFormat = options.durationFormat.name,
                            operatorName = options.operatorName ?: existing.operatorName,
                            lastUsedDate = now,
                            usageCount = existing.usageCount + 1
                        )
                    )
                } else {
                    db.profileDao().recordUsage(effectiveProfileId, now)
                }
            }
        }

        // Insert placeholder file entity first so records have valid FK
        val fileId = db.importedFileDao().insertFile(
            ImportedFileEntity(
                caseId = options.caseId,
                fileName = options.fileName,
                sourceUri = options.uri.toString(),
                operatorName = options.operatorName,
                profileId = effectiveProfileId,
                profileNameSnapshot = effectiveProfileName,
                delimiter = options.delimiter,
                encoding = options.encoding,
                headerRowJson = gson.toJson(options.headers),
                mappingConfigJson = gson.toJson(options.mapping),
                dateFormat = options.dateFormat,
                timeFormat = options.timeFormat,
                durationFormat = options.durationFormat.name,
                importedAt = now
            )
        )

        // Log mapping history
        db.mappingHistoryDao().insertHistory(
            CsvColumnMappingHistoryEntity(
                profileId = effectiveProfileId,
                fileId = fileId,
                fileName = options.fileName,
                previousMappingJson = previousMappingJson,
                appliedMappingJson = gson.toJson(options.mapping),
                confidenceScore = options.confidenceScore,
                userApproved = true,
                changeReason = when {
                    !options.saveAsNewProfileName.isNullOrBlank() -> "NEW_PROFILE_SAVED"
                    options.updateExistingProfile -> "PROFILE_UPDATED"
                    effectiveProfileId != null -> "PROFILE_REUSED"
                    else -> "MANUAL_CONFIRMATION"
                },
                changedAt = now
            )
        )

        // Stream raw lines preserving exact row numbers and immutable raw rows
        val probeBytes = contentResolver.openInputStream(options.uri)?.use { stream ->
            val buf = ByteArray(8)
            val r = stream.read(buf)
            if (r > 0) buf.copyOf(r) else ByteArray(0)
        } ?: ByteArray(0)
        val isXlsx = options.encoding == "XLSX-OOXML" ||
            XlsxParserUtils.isXlsxBytes(probeBytes) ||
            XlsxParserUtils.isXlsxFileName(options.fileName)

        val rawRows = ArrayList<Pair<Int, String>>()
        if (isXlsx) {
            val allRows = contentResolver.openInputStream(options.uri)?.use { stream ->
                XlsxParserUtils.readFirstSheetRows(stream, maxRows = Int.MAX_VALUE)
            } ?: emptyList()
            allRows.drop(1).forEach { (rowNum, cells) ->
                rawRows.add(rowNum to XlsxParserUtils.rowToCsvLine(cells))
            }
        } else {
            val charset = CsvParserUtils.resolveCharset(options.encoding)
            contentResolver.openInputStream(options.uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, charset)).useLines { seq ->
                    var rowNum = 0
                    seq.forEach { rawLine ->
                        rowNum++
                        if (rowNum == 1) return@forEach // skip header line
                        if (rawLine.isNotBlank()) {
                            rawRows.add(rowNum to rawLine.replace("\u0000", ""))
                        }
                    }
                }
            }
        }

        val validationResult = RecordNormalizerAndValidator.normalizeAndValidate(
            caseId = options.caseId,
            fileId = fileId,
            fileName = options.fileName,
            importDate = now,
            headers = options.headers,
            rawRows = rawRows,
            delimiter = options.delimiter,
            mapping = options.mapping,
            dateFormat = options.dateFormat,
            timeFormat = options.timeFormat,
            durationFormat = options.durationFormat,
            defaultOperator = options.operatorName
        )

        // Batched inserts (500 rows/chunk) for smooth large-dataset performance
        val rowToRecordId = HashMap<Int, Long>(validationResult.records.size)
        validationResult.records.chunked(500).forEach { chunk ->
            val ids = db.recordDao().insertRecords(chunk)
            chunk.forEachIndexed { idx, rec -> rowToRecordId[rec.originalRowNumber] = ids[idx] }
        }

        val resolvedLogs = validationResult.validationLogs.mapNotNull { log ->
            val recId = rowToRecordId[log.originalRowNumber] ?: return@mapNotNull null
            log.copy(recordId = recId)
        }
        resolvedLogs.chunked(500).forEach { chunk ->
            db.validationLogDao().insertLogs(chunk)
        }

        // Persist Data Quality Report
        val q = validationResult.quality
        db.qualityReportDao().insertReport(
            DataQualityReportEntity(
                fileId = fileId,
                caseId = options.caseId,
                overallScore = q.overallScore,
                completenessScore = q.completenessScore,
                validityScore = q.validityScore,
                mandatoryCompletenessScore = q.mandatoryCompletenessScore,
                dateTimeValidityScore = q.dateTimeValidityScore,
                phoneValidityScore = q.phoneValidityScore,
                durationValidityScore = q.durationValidityScore,
                eventTypeValidityScore = q.eventTypeValidityScore,
                consistencyScore = q.consistencyScore,
                totalRecords = q.totalRecords,
                validRecords = q.validRecords,
                warningRecords = q.warningRecords,
                invalidRecords = q.invalidRecords,
                incompleteRecords = q.incompleteRecords,
                duplicateRecords = q.duplicateRecords,
                unrecognizedColumnsJson = gson.toJson(q.unrecognizedColumns),
                missingMandatoryFieldsJson = gson.toJson(q.missingMandatoryFields),
                normalizationWarningsJson = gson.toJson(q.normalizationWarnings),
                fieldStatsJson = gson.toJson(q.fieldStats),
                recommendationsJson = gson.toJson(q.recommendations),
                generatedAt = now
            )
        )

        val updatedFile = db.importedFileDao().getFileById(fileId)!!.copy(
            totalRows = q.totalRecords,
            validRows = q.validRecords,
            warningRows = q.warningRecords,
            invalidRows = q.invalidRecords,
            duplicateRows = q.duplicateRecords,
            qualityScore = q.overallScore,
            importWarningsJson = gson.toJson(q.normalizationWarnings)
        )
        db.importedFileDao().updateFile(updatedFile)

        // Update case timestamp, run duplicate detection and cross-file comparison
        db.caseDao().getCaseById(options.caseId)?.let {
            db.caseDao().updateCase(it.copy(updatedAt = now))
        }
        refreshDuplicatesAndComparison(options.caseId)
        db.importedFileDao().getFileById(fileId) ?: updatedFile
    }

    /** Reprocess an already imported file after mapping corrections without modifying raw rows. */
    suspend fun reprocessFile(
        fileId: Long,
        newMapping: ColumnMappingConfig,
        newDateFormat: String?,
        newTimeFormat: String?,
        newDurationFormat: DurationFormat
    ) = withContext(Dispatchers.IO) {
        val file = db.importedFileDao().getFileById(fileId) ?: return@withContext
        val existingRecords = db.recordDao().getRecordsForFile(fileId)
        val headers = runCatching {
            gson.fromJson(file.headerRowJson, Array<String>::class.java).toList()
        }.getOrDefault(emptyList())
        val rawRows = existingRecords.map { it.originalRowNumber to it.originalRawRecord }

        val res = RecordNormalizerAndValidator.normalizeAndValidate(
            caseId = file.caseId,
            fileId = fileId,
            fileName = file.fileName,
            importDate = file.importedAt,
            headers = headers,
            rawRows = rawRows,
            delimiter = file.delimiter,
            mapping = newMapping,
            dateFormat = newDateFormat,
            timeFormat = newTimeFormat,
            durationFormat = newDurationFormat,
            defaultOperator = file.operatorName
        )

        db.validationLogDao().deleteForFile(fileId)
        db.recordDao().deleteRecordsForFile(fileId)

        val rowToRecordId = HashMap<Int, Long>(res.records.size)
        res.records.chunked(500).forEach { chunk ->
            val ids = db.recordDao().insertRecords(chunk)
            chunk.forEachIndexed { idx, rec -> rowToRecordId[rec.originalRowNumber] = ids[idx] }
        }
        val logs = res.validationLogs.mapNotNull { l ->
            val id = rowToRecordId[l.originalRowNumber] ?: return@mapNotNull null
            l.copy(recordId = id)
        }
        logs.chunked(500).forEach { db.validationLogDao().insertLogs(it) }

        val q = res.quality
        db.qualityReportDao().insertReport(
            DataQualityReportEntity(
                fileId = fileId,
                caseId = file.caseId,
                overallScore = q.overallScore,
                completenessScore = q.completenessScore,
                validityScore = q.validityScore,
                mandatoryCompletenessScore = q.mandatoryCompletenessScore,
                dateTimeValidityScore = q.dateTimeValidityScore,
                phoneValidityScore = q.phoneValidityScore,
                durationValidityScore = q.durationValidityScore,
                eventTypeValidityScore = q.eventTypeValidityScore,
                consistencyScore = q.consistencyScore,
                totalRecords = q.totalRecords,
                validRecords = q.validRecords,
                warningRecords = q.warningRecords,
                invalidRecords = q.invalidRecords,
                incompleteRecords = q.incompleteRecords,
                duplicateRecords = q.duplicateRecords,
                unrecognizedColumnsJson = gson.toJson(q.unrecognizedColumns),
                missingMandatoryFieldsJson = gson.toJson(q.missingMandatoryFields),
                normalizationWarningsJson = gson.toJson(q.normalizationWarnings),
                fieldStatsJson = gson.toJson(q.fieldStats),
                recommendationsJson = gson.toJson(q.recommendations)
            )
        )
        db.importedFileDao().updateFile(
            file.copy(
                mappingConfigJson = gson.toJson(newMapping),
                dateFormat = newDateFormat,
                timeFormat = newTimeFormat,
                durationFormat = newDurationFormat.name,
                validRows = q.validRecords,
                warningRows = q.warningRecords,
                invalidRows = q.invalidRecords,
                qualityScore = q.overallScore,
                importWarningsJson = gson.toJson(q.normalizationWarnings)
            )
        )
        refreshDuplicatesAndComparison(file.caseId)
    }

    suspend fun refreshDuplicatesAndComparison(
        caseId: Long,
        mode: DuplicateHandlingMode = DuplicateHandlingMode.MARK_PROBABLE
    ): CrossFileComparisonSummary = withContext(Dispatchers.IO) {
        val files = db.importedFileDao().getFilesForCase(caseId)
        val records = db.recordDao().getRecordsForCase(caseId)

        val dupSummary = DuplicateDetectionEngine.detectDuplicates(caseId, records, mode)
        db.duplicateDao().deleteForCase(caseId)
        if (dupSummary.results.isNotEmpty()) {
            dupSummary.results.chunked(500).forEach { db.duplicateDao().insertAll(it) }
        }

        // Apply non-destructive duplicate markers
        when (mode) {
            DuplicateHandlingMode.KEEP_ALL -> db.recordDao().clearAnalysisExclusionsForCase(caseId)
            DuplicateHandlingMode.MARK_PROBABLE -> db.recordDao().clearAnalysisExclusionsForCase(caseId)
            DuplicateHandlingMode.EXCLUDE_CONFIRMED_FROM_ANALYSIS -> db.recordDao().excludeConfirmedDuplicatesForCase(caseId)
        }

        val updatedDupCountsByFile = HashMap<Long, Int>()
        for (rec in records) {
            val groupId = dupSummary.duplicateGroupByRecordId[rec.recordId]
            if (groupId != null) {
                val isDupRow = rec.recordId in dupSummary.duplicateRecordIds
                if (isDupRow) {
                    updatedDupCountsByFile[rec.sourceFileId] = (updatedDupCountsByFile[rec.sourceFileId] ?: 0) + 1
                    db.recordDao().updateValidationAndDuplicate(rec.recordId, "DUPLICATE", groupId)
                }
            }
        }
        files.forEach { f ->
            val dCount = updatedDupCountsByFile[f.fileId] ?: 0
            if (f.duplicateRows != dCount) {
                db.importedFileDao().updateFile(f.copy(duplicateRows = dCount))
            }
        }

        val freshFiles = db.importedFileDao().getFilesForCase(caseId)
        val freshRecords = db.recordDao().getRecordsForCase(caseId)
        val summary = CrossFileComparisonEngine.compare(
            caseId = caseId,
            files = freshFiles,
            allRecords = freshRecords,
            overlappingRecordsCount = dupSummary.crossFileOverlapCount,
            duplicateMode = mode
        )

        db.fileComparisonDao().deleteForCase(caseId)
        db.fileComparisonDao().insertResult(
            FileComparisonResultEntity(
                caseId = caseId,
                totalFiles = summary.totalFiles,
                totalRecords = summary.totalRecords,
                uniquePhoneNumbers = summary.uniquePhoneNumbers,
                commonContactsCount = summary.commonContacts.size,
                sharedImeiCount = summary.sharedImeis.size,
                sharedImsiCount = summary.sharedImsis.size,
                commonCellIdCount = summary.commonCellIds.size,
                overlappingRecordsCount = summary.overlappingRecordsCount,
                firstActivity = summary.firstActivity,
                lastActivity = summary.lastActivity,
                summaryJson = gson.toJson(summary),
                computedAt = summary.computedAt
            )
        )
        summary
    }

    suspend fun confirmDuplicateGroup(
        caseId: Long,
        groupId: String,
        confirmed: Boolean,
        mode: DuplicateHandlingMode
    ) = withContext(Dispatchers.IO) {
        db.duplicateDao().updateGroupConfirmation(groupId, confirmed, mode.name)
        val dups = db.duplicateDao().getForCase(caseId).filter { it.duplicateGroupId == groupId }
        for (d in dups) {
            db.recordDao().updateDuplicateFlags(
                recordId = d.recordId,
                confirmed = confirmed,
                excluded = confirmed && mode == DuplicateHandlingMode.EXCLUDE_CONFIRMED_FROM_ANALYSIS
            )
        }
        refreshDuplicatesAndComparison(caseId, mode)
    }

    suspend fun getRecordsByStatus(fileId: Long?, caseId: Long, status: String?): List<CdrRecordEntity> =
        withContext(Dispatchers.IO) {
            when {
                fileId != null && !status.isNullOrBlank() -> db.recordDao().getRecordsByFileAndStatus(fileId, status)
                fileId != null -> db.recordDao().getRecordsPreviewForFile(fileId)
                !status.isNullOrBlank() -> db.recordDao().getRecordsByCaseAndStatus(caseId, status)
                else -> db.recordDao().getRecordsForCase(caseId).take(500)
            }
        }

    suspend fun getValidationLogsForFile(fileId: Long): List<RecordValidationLogEntity> =
        withContext(Dispatchers.IO) { db.validationLogDao().getLogsForFile(fileId, 2000) }

    suspend fun computeInvestigationSummary(
        caseId: Long,
        duplicateMode: DuplicateHandlingMode = DuplicateHandlingMode.MARK_PROBABLE
    ): InvestigationSummary = withContext(Dispatchers.IO) {
        val records = db.recordDao().getRecordsForCase(caseId)
        InvestigationIntelligenceEngine.analyze(caseId, records, duplicateMode)
    }

    suspend fun buildReportPayload(
        caseId: Long,
        fileId: Long? = null,
        analystFindings: String = ""
    ): CaseReportPayload? =
        withContext(Dispatchers.IO) {
            val caseEntity = db.caseDao().getCaseById(caseId) ?: return@withContext null
            val allFiles = db.importedFileDao().getFilesForCase(caseId)
            val targetFiles = if (fileId != null) allFiles.filter { it.fileId == fileId } else allFiles
            if (targetFiles.isEmpty()) return@withContext null

            val allRecords = if (fileId != null) db.recordDao().getRecordsForFile(fileId) else db.recordDao().getRecordsForCase(caseId)
            val dups = db.duplicateDao().getForCase(caseId)
            val reports = if (fileId != null) {
                listOfNotNull(db.qualityReportDao().getReportForFile(fileId))
            } else {
                db.qualityReportDao().getReportsForCase(caseId)
            }
            val logs = if (fileId != null) {
                db.validationLogDao().getLogsForFile(fileId, 1000)
            } else {
                targetFiles.flatMap { db.validationLogDao().getLogsForFile(it.fileId, 250) }
            }
            val comparison = CrossFileComparisonEngine.compare(
                caseId = caseId,
                files = targetFiles,
                allRecords = allRecords,
                overlappingRecordsCount = dups.count { it.isCrossFile }
            )
            val investigation = InvestigationIntelligenceEngine.analyze(caseId, allRecords)

            CaseReportPayload(
                caseEntity = caseEntity,
                files = targetFiles,
                comparison = comparison,
                qualityReports = reports,
                duplicates = dups,
                validationLogs = logs,
                isIndividualFileReport = fileId != null,
                investigation = investigation,
                analystFindings = analystFindings
            )
        }

    fun decodeComparisonSummary(entity: FileComparisonResultEntity?): CrossFileComparisonSummary? =
        entity?.let {
            runCatching { gson.fromJson(it.summaryJson, CrossFileComparisonSummary::class.java) }.getOrNull()
        }

    suspend fun computeTowerDashboard(
        caseId: Long,
        filter: TowerFilterState = TowerFilterState()
    ): TowerIntelligenceDashboard = withContext(Dispatchers.IO) {
        val records = db.recordDao().getRecordsForCase(caseId)
        val refs = db.towerReferenceDao().getAllTowers()
        val coords = db.towerCoordinateDao().getAllCoordinates()
        val dashboard = TowerIntelligenceEngine.buildDashboard(records, refs, coords, filter)

        // Persist aggregated TowerActivity & PhoneTowerEvents snapshot
        db.towerActivityDao().deleteForCase(caseId)
        val activities = (dashboard.mappedTowers + dashboard.unmatchedTowers).map { t ->
            TowerActivityEntity(
                caseId = caseId,
                towerId = t.towerId,
                cellId = t.cellId,
                totalRecords = t.totalRecords,
                incomingCalls = t.incomingCalls,
                outgoingCalls = t.outgoingCalls,
                smsEvents = t.smsEvents,
                totalDurationSeconds = t.totalDurationSeconds,
                uniqueContacts = t.uniqueContactCount,
                firstActivity = t.firstActivity,
                lastActivity = t.lastActivity
            )
        }
        if (activities.isNotEmpty()) db.towerActivityDao().insertAll(activities)

        db.phoneTowerEventDao().deleteForCase(caseId)
        val events = dashboard.timelineEvents.take(2000).map { ev ->
            PhoneTowerEventEntity(
                caseId = caseId,
                recordId = ev.recordId,
                phoneNumber = ev.phoneNumber,
                cellId = ev.cellId,
                direction = ev.direction,
                durationSeconds = ev.durationSeconds,
                eventTimestamp = ev.timestamp,
                sourceFileName = ev.sourceFileName,
                originalRowNumber = ev.originalRowNumber
            )
        }
        if (events.isNotEmpty()) db.phoneTowerEventDao().insertAll(events)

        val filterDesc = listOfNotNull(
            filter.phoneNumber.takeIf { it.isNotBlank() }?.let { "phone=$it" },
            filter.operator.takeIf { it.isNotBlank() }?.let { "op=$it" },
            filter.lac.takeIf { it.isNotBlank() }?.let { "lac=$it" },
            filter.tac.takeIf { it.isNotBlank() }?.let { "tac=$it" },
            filter.cellId.takeIf { it.isNotBlank() }?.let { "cell=$it" }
        ).joinToString(", ")
        if (filterDesc.isNotEmpty()) {
            db.mapFilterHistoryDao().insert(
                MapFilterHistoryEntity(caseId = caseId, filterSummary = filterDesc, filterJson = gson.toJson(filter))
            )
        }

        dashboard
    }

    suspend fun importTowerReferenceFile(
        contentResolver: ContentResolver,
        uri: Uri,
        sourceName: String,
        markVerified: Boolean
    ): TowerImportSummary = withContext(Dispatchers.IO) {
        val fileName = resolveDisplayName(contentResolver, uri)
        val probe = contentResolver.openInputStream(uri)?.use { s ->
            val buf = ByteArray(8)
            val r = s.read(buf)
            if (r > 0) buf.copyOf(r) else ByteArray(0)
        } ?: ByteArray(0)

        val isXlsx = XlsxParserUtils.isXlsxBytes(probe) || XlsxParserUtils.isXlsxFileName(fileName)
        val allRows: List<List<String>> = if (isXlsx) {
            contentResolver.openInputStream(uri)?.use { s ->
                XlsxParserUtils.readFirstSheetRows(s).map { it.second }
            } ?: emptyList()
        } else {
            contentResolver.openInputStream(uri)?.use { s ->
                val lines = BufferedReader(InputStreamReader(s, Charsets.UTF_8)).useLines { it.toList() }
                    .map { CsvParserUtils.stripBom(it) }.filter { it.isNotBlank() }
                val delim = CsvParserUtils.detectDelimiter(lines)
                lines.map { CsvParserUtils.parseLine(it, delim) }
            } ?: emptyList()
        }

        if (allRows.size < 2) {
            return@withContext TowerImportSummary(fileName, 0, 0, 0, 0, 0, 0)
        }

        val headers = allRows.first()
        val dataRows = allRows.drop(1)
        val (parsed, invalidCount) = TowerIntelligenceEngine.parseReferenceRows(headers, dataRows, sourceName, markVerified)

        db.towerDataSourceDao().insert(
            TowerDataSourceEntity(sourceName = sourceName, isVerifiedSource = markVerified)
        )

        var inserted = 0
        var updated = 0
        var skippedVerified = 0
        var duplicates = 0
        val seenKeys = HashSet<String>()

        for (row in parsed) {
            val dupKey = "${row.mcc}|${row.mnc}|${row.lac}|${row.tac}|${row.cellId}"
            if (!seenKeys.add(dupKey)) {
                duplicates++
                continue
            }
            val existingList = db.towerReferenceDao().findByCellId(row.cellId)
            val existing = existingList.firstOrNull {
                it.mcc == row.mcc && it.mnc == row.mnc && it.lac == row.lac && it.tac == row.tac
            }
            if (existing == null) {
                val status = if (row.isVerified) "VERIFIED" else if (row.latitude != null) "UNVERIFIED" else "UNAVAILABLE"
                val newId = db.towerReferenceDao().insertTower(
                    TowerReferenceEntity(
                        mcc = row.mcc, mnc = row.mnc, lac = row.lac, tac = row.tac,
                        cellId = row.cellId, cgi = row.cgi, ecgi = row.ecgi,
                        eNodeBId = row.eNodeBId, gNodeBId = row.gNodeBId,
                        operatorName = row.operatorName, networkTechnology = row.networkTechnology,
                        locationName = row.locationName, coordinateSource = sourceName,
                        verificationStatus = status
                    )
                )
                if (row.latitude != null && row.longitude != null) {
                    db.towerCoordinateDao().insertOrUpdate(
                        TowerCoordinateEntity(
                            towerId = newId, latitude = row.latitude, longitude = row.longitude,
                            coordinateSource = sourceName,
                            verificationStatus = if (row.isVerified) "VERIFIED" else "UNVERIFIED"
                        )
                    )
                }
                inserted++
            } else {
                val existingCoord = db.towerCoordinateDao().getForTower(existing.towerId)
                val existingStatus = existingCoord?.verificationStatus ?: existing.verificationStatus
                if (!TowerIntelligenceEngine.mayOverwrite(existingStatus, row.isVerified)) {
                    skippedVerified++
                    db.towerVerificationLogDao().insert(
                        TowerVerificationLogEntity(
                            towerId = existing.towerId,
                            previousStatus = existingStatus,
                            newStatus = existingStatus,
                            reason = "Skipped unverified overwrite from $fileName"
                        )
                    )
                } else {
                    if (row.latitude != null && row.longitude != null) {
                        val newStatus = if (row.isVerified) "VERIFIED" else "UNVERIFIED"
                        db.towerCoordinateDao().insertOrUpdate(
                            TowerCoordinateEntity(
                                coordId = existingCoord?.coordId ?: 0,
                                towerId = existing.towerId,
                                latitude = row.latitude,
                                longitude = row.longitude,
                                coordinateSource = sourceName,
                                verificationStatus = newStatus
                            )
                        )
                        db.towerReferenceDao().updateTower(
                            existing.copy(
                                operatorName = row.operatorName ?: existing.operatorName,
                                networkTechnology = row.networkTechnology ?: existing.networkTechnology,
                                locationName = row.locationName ?: existing.locationName,
                                coordinateSource = sourceName,
                                verificationStatus = newStatus,
                                lastUpdated = System.currentTimeMillis()
                            )
                        )
                        updated++
                    }
                }
            }
        }

        db.towerImportHistoryDao().insert(
            TowerImportHistoryEntity(
                fileName = fileName, sourceName = sourceName, totalRows = dataRows.size,
                insertedCount = inserted, updatedCount = updated,
                skippedVerifiedOverwriteCount = skippedVerified,
                duplicateCount = duplicates, invalidCount = invalidCount
            )
        )

        TowerImportSummary(fileName, dataRows.size, inserted, updated, skippedVerified, duplicates, invalidCount)
    }

    fun observeTowerReferenceCount(): Flow<Int> = db.towerReferenceDao().observeCount()

    fun observeTowerDataSources(): Flow<List<com.cdr.analyzer.data.local.entity.TowerDataSourceEntity>> =
        db.towerDataSourceDao().observeAll()

    fun observeTowerImportHistory(): Flow<List<TowerImportHistoryEntity>> =
        db.towerImportHistoryDao().observeRecent()

    /** Exports all stored tower reference records & coordinates as a CSV file. */
    suspend fun exportTowerReferenceCsv(outputFile: java.io.File): java.io.File = withContext(Dispatchers.IO) {
        val towers = db.towerReferenceDao().getAllTowers()
        val coords = db.towerCoordinateDao().getAllCoordinates().associateBy { it.towerId }
        outputFile.parentFile?.mkdirs()
        outputFile.bufferedWriter(Charsets.UTF_8).use { w ->
            w.write("TowerID,MCC,MNC,LAC,TAC,CellID,CGI,ECGI,eNodeB_ID,gNodeB_ID,Latitude,Longitude,Operator,Technology,Location,Source,VerificationStatus,LastUpdated\n")
            fun esc(v: String?): String {
                val s = v.orEmpty()
                return if (',' in s || '"' in s || '\n' in s) "\"${s.replace("\"", "\"\"")}\"" else s
            }
            for (t in towers) {
                val c = coords[t.towerId]
                w.write(
                    listOf(
                        t.towerId.toString(),
                        esc(t.mcc), esc(t.mnc), esc(t.lac), esc(t.tac), esc(t.cellId),
                        esc(t.cgi), esc(t.ecgi), esc(t.eNodeBId), esc(t.gNodeBId),
                        c?.latitude?.toString().orEmpty(), c?.longitude?.toString().orEmpty(),
                        esc(t.operatorName), esc(t.networkTechnology), esc(t.locationName),
                        esc(c?.coordinateSource ?: t.coordinateSource),
                        esc(c?.verificationStatus ?: t.verificationStatus),
                        t.lastUpdated.toString()
                    ).joinToString(",") + "\n"
                )
            }
        }
        outputFile
    }

    /** Completely resets all imported CDR, analysis, profile, and tower data in Room, keeping app license intact. */
    suspend fun resetAllData(): CdrCaseEntity = withContext(Dispatchers.IO) {
        db.clearAllTables()
        ensureDefaultCase()
    }

    private fun resolveDisplayName(contentResolver: ContentResolver, uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0)
                if (!name.isNullOrBlank()) return name
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "imported_cdr.csv"
    }
}
