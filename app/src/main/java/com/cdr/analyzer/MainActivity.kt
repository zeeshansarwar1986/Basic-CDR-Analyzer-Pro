package com.cdr.analyzer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.FileProvider
import com.cdr.analyzer.data.local.LicenseManager
import com.cdr.analyzer.ui.screens.ActivationScreen
import com.cdr.analyzer.ui.screens.ComparisonScreen
import com.cdr.analyzer.ui.screens.DashboardScreen
import com.cdr.analyzer.ui.screens.DataQualityScreen
import com.cdr.analyzer.ui.screens.ImportScreen
import com.cdr.analyzer.ui.screens.InvestigationScreen
import com.cdr.analyzer.ui.screens.ProfilesScreen
import com.cdr.analyzer.ui.theme.BasicCdrTheme
import com.cdr.analyzer.viewmodel.MainViewModel

private enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Home", Icons.Default.Dashboard),
    IMPORT("Import", Icons.Default.UploadFile),
    INTEL("Intel", Icons.Default.Policy),
    COMPARE("Compare", Icons.AutoMirrored.Filled.CompareArrows),
    QUALITY("Quality", Icons.Default.Verified),
    PROFILES("Profiles", Icons.Default.Memory)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var fontScaleOption by remember { mutableStateOf(LicenseManager.getFontScaleOption(this)) }
            var licenseState by remember { mutableStateOf(LicenseManager.getLicenseState(this)) }

            BasicCdrTheme(fontScaleOption = fontScaleOption) {
                if (!licenseState.isActivated) {
                    ActivationScreen(
                        deviceId = licenseState.deviceId,
                        fontScaleOption = fontScaleOption,
                        onFontScaleChange = { opt ->
                            fontScaleOption = opt
                            LicenseManager.setFontScaleOption(this, opt)
                        },
                        onActivate = { key ->
                            val result = LicenseManager.tryActivate(this, key)
                            result.fold(
                                onSuccess = { activated ->
                                    licenseState = activated
                                    null
                                },
                                onFailure = { err ->
                                    err.message ?: "Invalid activation key."
                                }
                            )
                        }
                    )
                    return@BasicCdrTheme
                }

                var currentTab by remember { mutableStateOf(AppTab.DASHBOARD) }
                val snackbarHostState = remember { SnackbarHostState() }

                val summary by viewModel.dashboardSummary.collectAsState()
                val cases by viewModel.cases.collectAsState()
                val profiles by viewModel.profiles.collectAsState()
                val history by viewModel.mappingHistory.collectAsState()
                val pendingImports by viewModel.pendingImports.collectAsState()
                val caseFiles by viewModel.caseFiles.collectAsState()
                val comparison by viewModel.comparisonSummary.collectAsState()
                val duplicates by viewModel.duplicates.collectAsState()
                val duplicateMode by viewModel.duplicateMode.collectAsState()
                val qualityReports by viewModel.qualityReports.collectAsState()
                val filteredRecords by viewModel.filteredRecords.collectAsState()
                val investigationSummary by viewModel.investigationSummary.collectAsState()
                val analystFindings by viewModel.analystFindings.collectAsState()
                val isBusy by viewModel.isBusy.collectAsState()
                val statusMsg by viewModel.statusMessage.collectAsState()
                val exportedFile by viewModel.lastExportedFile.collectAsState()

                LaunchedEffect(currentTab) {
                    if (currentTab == AppTab.INTEL && investigationSummary == null) {
                        viewModel.refreshInvestigation()
                    }
                }

                LaunchedEffect(statusMsg) {
                    statusMsg?.let {
                        snackbarHostState.showSnackbar(it)
                        viewModel.clearStatus()
                    }
                }

                LaunchedEffect(exportedFile) {
                    exportedFile?.let { file ->
                        val uri = FileProvider.getUriForFile(
                            this@MainActivity,
                            "${packageName}.fileprovider",
                            file
                        )
                        val mime = when {
                            file.name.endsWith(".pdf") -> "application/pdf"
                            file.name.endsWith(".xlsx") -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            else -> "text/csv"
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = mime
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(share, "Share ${file.name}"))
                        viewModel.clearLastExportedFile()
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            AppTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (currentTab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                summary = summary,
                                cases = cases,
                                licenseTier = licenseState.tier,
                                fontScaleOption = fontScaleOption,
                                onFontScaleChange = { opt ->
                                    fontScaleOption = opt
                                    LicenseManager.setFontScaleOption(this@MainActivity, opt)
                                },
                                onSelectCase = viewModel::selectCase,
                                onCreateCase = viewModel::createCase,
                                onNavigateImport = { currentTab = AppTab.IMPORT },
                                onNavigateIntel = { currentTab = AppTab.INTEL },
                                onNavigateProfiles = { currentTab = AppTab.PROFILES },
                                onNavigateComparison = { currentTab = AppTab.COMPARE },
                                onNavigateQuality = { currentTab = AppTab.QUALITY },
                                onExportPdf = { viewModel.exportPdfReport(null) },
                                onExportExcel = { viewModel.exportExcelReport(null) }
                            )
                            AppTab.IMPORT -> ImportScreen(
                                pendingImports = pendingImports,
                                savedProfiles = profiles,
                                onFilesSelected = viewModel::inspectSelectedFiles,
                                onApplyProfile = viewModel::reinspectPendingWithProfile,
                                onRemovePending = viewModel::removePendingImport,
                                onCommitImport = viewModel::commitPendingImport
                            )
                            AppTab.INTEL -> InvestigationScreen(
                                summary = investigationSummary,
                                analystFindings = analystFindings,
                                onAnalystFindingsChange = viewModel::setAnalystFindings,
                                onRefresh = viewModel::refreshInvestigation,
                                onExportPdf = { viewModel.exportPdfReport(null) },
                                onExportExcel = { viewModel.exportExcelReport(null) }
                            )
                            AppTab.PROFILES -> ProfilesScreen(
                                profiles = profiles,
                                history = history,
                                onCreateProfile = viewModel::createCustomProfile,
                                onUpdateProfile = viewModel::updateProfile,
                                onDeleteProfile = viewModel::deleteProfile
                            )
                            AppTab.COMPARE -> ComparisonScreen(
                                comparison = comparison,
                                duplicates = duplicates,
                                duplicateMode = duplicateMode,
                                onDuplicateModeChange = viewModel::setDuplicateMode,
                                onConfirmDuplicateGroup = viewModel::confirmDuplicateGroup,
                                onRefresh = viewModel::refreshComparison,
                                onExportCombinedPdf = { viewModel.exportPdfReport(null) },
                                onExportCombinedExcel = { viewModel.exportExcelReport(null) },
                                onExportFilePdf = { viewModel.exportPdfReport(it) },
                                onExportFileExcel = { viewModel.exportExcelReport(it) }
                            )
                            AppTab.QUALITY -> DataQualityScreen(
                                files = caseFiles,
                                reports = qualityReports,
                                filteredRecords = filteredRecords,
                                onLoadRecords = viewModel::loadFilteredRecords,
                                onExportValidationCsv = viewModel::exportValidationCsv,
                                onReprocessFile = viewModel::reprocessFileWithFormat
                            )
                        }

                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
    }
}
