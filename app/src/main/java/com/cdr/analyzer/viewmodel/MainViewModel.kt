package com.cdr.analyzer.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cdr.analyzer.CdrAnalyzerApp
import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.CsvColumnMappingHistoryEntity
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.model.ColumnMappingConfig
import com.cdr.analyzer.data.model.CrossFileComparisonSummary
import com.cdr.analyzer.data.model.CsvInspectionResult
import com.cdr.analyzer.data.model.DashboardSummary
import com.cdr.analyzer.data.model.DuplicateHandlingMode
import com.cdr.analyzer.data.model.DurationFormat
import com.cdr.analyzer.data.model.InvestigationSummary
import com.cdr.analyzer.data.repository.ImportCommitOptions
import com.cdr.analyzer.report.ReportGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PendingImportItem(
    val uri: Uri,
    val inspection: CsvInspectionResult
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as CdrAnalyzerApp).repository

    private val _activeCaseId = MutableStateFlow<Long?>(null)
    val activeCaseId: StateFlow<Long?> = _activeCaseId.asStateFlow()

    private val _duplicateMode = MutableStateFlow(DuplicateHandlingMode.MARK_PROBABLE)
    val duplicateMode: StateFlow<DuplicateHandlingMode> = _duplicateMode.asStateFlow()

    private val _pendingImports = MutableStateFlow<List<PendingImportItem>>(emptyList())
    val pendingImports: StateFlow<List<PendingImportItem>> = _pendingImports.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _lastExportedFile = MutableStateFlow<File?>(null)
    val lastExportedFile: StateFlow<File?> = _lastExportedFile.asStateFlow()

    private val _filteredRecords = MutableStateFlow<List<CdrRecordEntity>>(emptyList())
    val filteredRecords: StateFlow<List<CdrRecordEntity>> = _filteredRecords.asStateFlow()

    private val _investigationSummary = MutableStateFlow<InvestigationSummary?>(null)
    val investigationSummary: StateFlow<InvestigationSummary?> = _investigationSummary.asStateFlow()

    private val _analystFindings = MutableStateFlow("")
    val analystFindings: StateFlow<String> = _analystFindings.asStateFlow()

    val cases: StateFlow<List<CdrCaseEntity>> = repo.observeCases()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profiles: StateFlow<List<CsvFormatProfileEntity>> = repo.observeProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mappingHistory: StateFlow<List<CsvColumnMappingHistoryEntity>> = repo.observeMappingHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val caseFiles: StateFlow<List<ImportedFileEntity>> = _activeCaseId
        .flatMapLatest { id -> if (id != null) repo.observeFilesForCase(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val comparisonSummary: StateFlow<CrossFileComparisonSummary?> = _activeCaseId
        .flatMapLatest { id ->
            if (id != null) repo.observeComparisonForCase(id).map { repo.decodeComparisonSummary(it) }
            else flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val duplicates: StateFlow<List<DuplicateDetectionResultEntity>> = _activeCaseId
        .flatMapLatest { id -> if (id != null) repo.observeDuplicatesForCase(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val qualityReports: StateFlow<List<DataQualityReportEntity>> = _activeCaseId
        .flatMapLatest { id -> if (id != null) repo.observeQualityReportsForCase(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardSummary: StateFlow<DashboardSummary> = combine(
        cases,
        _activeCaseId,
        repo.observeProfileCount(),
        repo.observeTotalFileCount(),
        repo.observeTotalRecordCount(),
        repo.observeAverageQualityScore(),
        repo.observeTotalDuplicateCount(),
        comparisonSummary
    ) { arr ->
        val caseList = arr[0] as List<CdrCaseEntity>
        val activeId = arr[1] as Long?
        val profileCount = arr[2] as Int
        val fileCount = arr[3] as Int
        val recCount = arr[4] as Int
        val avgQuality = arr[5] as Double?
        val dupCount = arr[6] as Int
        val comp = arr[7] as CrossFileComparisonSummary?
        val activeCase = caseList.firstOrNull { it.caseId == activeId } ?: caseList.firstOrNull()
        DashboardSummary(
            activeCaseName = activeCase?.caseName,
            activeCaseId = activeCase?.caseId,
            savedProfilesCount = profileCount,
            totalCasesCount = caseList.size,
            totalFilesCount = fileCount,
            totalRecordsCount = recCount,
            averageQualityScore = avgQuality,
            totalDuplicatesCount = dupCount,
            commonContactsCount = comp?.commonContacts?.size ?: 0
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DashboardSummary(null, null, 0, 0, 0, 0, null, 0, 0)
    )

    init {
        viewModelScope.launch {
            val defaultCase = repo.ensureDefaultCase()
            _activeCaseId.value = defaultCase.caseId
        }
    }

    fun selectCase(caseId: Long) {
        _activeCaseId.value = caseId
    }

    fun createCase(name: String, description: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            val newId = repo.createCase(name, description)
            _activeCaseId.value = newId
            _statusMessage.value = "Created case '$name'"
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    fun clearLastExportedFile() {
        _lastExportedFile.value = null
    }

    // ---- Feature 21: Profile Management ----

    fun createCustomProfile(
        name: String,
        operatorName: String?,
        delimiter: String,
        encoding: String,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat,
        headersText: String
    ) {
        if (name.isBlank()) return
        val headers = headersText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val effectiveHeaders = if (headers.isNotEmpty()) headers else listOf("calling_number", "called_number", "date_time", "duration", "event_type")
        val mapping = com.cdr.analyzer.engine.AutoColumnDetectionEngine.detect(effectiveHeaders, emptyList()).mapping
        viewModelScope.launch {
            repo.saveProfile(
                profileName = name,
                operatorName = operatorName,
                headers = effectiveHeaders,
                mapping = mapping,
                delimiter = delimiter,
                encoding = encoding,
                dateFormat = dateFormat,
                timeFormat = timeFormat,
                durationFormat = durationFormat
            )
            _statusMessage.value = "Saved custom profile '$name'"
        }
    }

    fun updateProfile(profile: CsvFormatProfileEntity) {
        viewModelScope.launch {
            repo.updateProfile(profile.copy(lastUsedDate = System.currentTimeMillis()))
            _statusMessage.value = "Updated profile '${profile.profileName}'"
        }
    }

    fun deleteProfile(profile: CsvFormatProfileEntity) {
        viewModelScope.launch {
            repo.deleteProfile(profile)
            _statusMessage.value = "Deleted profile '${profile.profileName}'"
        }
    }

    // ---- Feature 21 & 22: Multi-CSV Inspection & Import ----

    fun inspectSelectedFiles(uris: List<Uri>, forcedProfileId: Long? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val cr = getApplication<Application>().contentResolver
                val inspected = mutableListOf<PendingImportItem>()
                val errors = mutableListOf<String>()
                for (uri in uris) {
                    try {
                        val res = repo.inspectCsvUri(cr, uri, forcedProfileId)
                        inspected.add(PendingImportItem(uri = uri, inspection = res))
                    } catch (t: Throwable) {
                        errors.add(t.message ?: "Unreadable file")
                    }
                }
                if (inspected.isNotEmpty()) {
                    _pendingImports.value = _pendingImports.value + inspected
                }
                _statusMessage.value = when {
                    inspected.isNotEmpty() && errors.isEmpty() -> "Inspected ${inspected.size} file(s)."
                    inspected.isNotEmpty() -> "Inspected ${inspected.size} file(s); ${errors.size} failed: ${errors.first()}"
                    else -> "Could not read file: ${errors.firstOrNull() ?: "Unknown error"}"
                }
            } catch (t: Throwable) {
                _statusMessage.value = "Failed to inspect file: ${t.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun reinspectPendingWithProfile(index: Int, profileId: Long) {
        val current = _pendingImports.value.getOrNull(index) ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val cr = getApplication<Application>().contentResolver
                val updated = repo.inspectCsvUri(cr, current.uri, profileId)
                _pendingImports.value = _pendingImports.value.toMutableList().apply {
                    this[index] = current.copy(inspection = updated)
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun removePendingImport(index: Int) {
        _pendingImports.value = _pendingImports.value.toMutableList().apply {
            if (index in indices) removeAt(index)
        }
    }

    fun commitPendingImport(
        index: Int,
        mapping: ColumnMappingConfig,
        delimiter: String,
        encoding: String,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat,
        operatorName: String?,
        saveAsNewProfileName: String?,
        updateExistingProfile: Boolean
    ) {
        val item = _pendingImports.value.getOrNull(index) ?: return
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val cr = getApplication<Application>().contentResolver
                val imported = repo.importCsvFile(
                    cr,
                    ImportCommitOptions(
                        caseId = caseId,
                        uri = item.uri,
                        fileName = item.inspection.fileName,
                        delimiter = delimiter,
                        encoding = encoding,
                        headers = item.inspection.headers,
                        mapping = mapping,
                        dateFormat = dateFormat,
                        timeFormat = timeFormat,
                        durationFormat = durationFormat,
                        operatorName = operatorName,
                        selectedProfileId = item.inspection.matchedProfileId,
                        saveAsNewProfileName = saveAsNewProfileName,
                        updateExistingProfile = updateExistingProfile,
                        confidenceScore = item.inspection.mappingConfidence
                    )
                )
                removePendingImport(index)
                _statusMessage.value = "Imported '${imported.fileName}' (${imported.totalRows} rows, Quality ${"%.1f".format(imported.qualityScore)})"
            } catch (e: Exception) {
                _statusMessage.value = "Import error: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    // ---- Feature 22: Duplicate Handling & Comparison ----

    fun setDuplicateMode(mode: DuplicateHandlingMode) {
        _duplicateMode.value = mode
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.refreshDuplicatesAndComparison(caseId, mode)
                _statusMessage.value = "Applied duplicate policy: ${mode.displayName}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun confirmDuplicateGroup(groupId: String, confirmed: Boolean) {
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            repo.confirmDuplicateGroup(caseId, groupId, confirmed, _duplicateMode.value)
        }
    }

    fun refreshComparison() {
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.refreshDuplicatesAndComparison(caseId, _duplicateMode.value)
                _investigationSummary.value = repo.computeInvestigationSummary(caseId, _duplicateMode.value)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun setAnalystFindings(text: String) {
        _analystFindings.value = text
    }

    fun refreshInvestigation() {
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                _investigationSummary.value = repo.computeInvestigationSummary(caseId, _duplicateMode.value)
            } finally {
                _isBusy.value = false
            }
        }
    }

    // ---- Feature 23: Validation Records & Reprocessing ----

    fun loadFilteredRecords(fileId: Long?, status: String?) {
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            _filteredRecords.value = repo.getRecordsByStatus(fileId, caseId, status)
        }
    }

    fun reprocessFileWithFormat(
        file: ImportedFileEntity,
        mapping: ColumnMappingConfig,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.reprocessFile(file.fileId, mapping, dateFormat, timeFormat, durationFormat)
                _investigationSummary.value = repo.computeInvestigationSummary(file.caseId, _duplicateMode.value)
                _statusMessage.value = "Reprocessed '${file.fileName}' with updated mapping."
            } finally {
                _isBusy.value = false
            }
        }
    }

    // ---- Report Exports (PDF / Excel .xlsx / Validation CSV) ----

    fun exportPdfReport(fileId: Long? = null) {
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val payload = repo.buildReportPayload(caseId, fileId, _analystFindings.value)
                if (payload == null) {
                    _statusMessage.value = "No imported files available to report."
                    return@launch
                }
                val dir = File(getApplication<Application>().cacheDir, "reports")
                val suffix = if (fileId != null) "file_$fileId" else "case_$caseId"
                val out = File(dir, "CDR_Report_${suffix}_${System.currentTimeMillis()}.pdf")
                withContext(Dispatchers.IO) { ReportGenerator.generatePdfReport(payload, out) }
                _lastExportedFile.value = out
                _statusMessage.value = "PDF report saved: ${out.name}"
            } catch (e: Exception) {
                _statusMessage.value = "PDF export failed: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportExcelReport(fileId: Long? = null) {
        val caseId = _activeCaseId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val payload = repo.buildReportPayload(caseId, fileId, _analystFindings.value)
                if (payload == null) {
                    _statusMessage.value = "No imported files available to report."
                    return@launch
                }
                val dir = File(getApplication<Application>().cacheDir, "reports")
                val suffix = if (fileId != null) "file_$fileId" else "case_$caseId"
                val out = File(dir, "CDR_Report_${suffix}_${System.currentTimeMillis()}.xlsx")
                withContext(Dispatchers.IO) { ReportGenerator.generateExcelXlsxReport(payload, out) }
                _lastExportedFile.value = out
                _statusMessage.value = "Excel (.xlsx) report saved: ${out.name}"
            } catch (e: Exception) {
                _statusMessage.value = "Excel export failed: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun exportValidationCsv(fileId: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val logs = repo.getValidationLogsForFile(fileId)
                val dir = File(getApplication<Application>().cacheDir, "reports")
                val out = File(dir, "Validation_Log_file_${fileId}_${System.currentTimeMillis()}.csv")
                withContext(Dispatchers.IO) { ReportGenerator.exportValidationCsv(logs, out) }
                _lastExportedFile.value = out
                _statusMessage.value = "Validation CSV exported (${logs.size} entries)."
            } catch (e: Exception) {
                _statusMessage.value = "Validation CSV export failed: ${e.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }
}
