package com.cdr.analyzer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import java.io.File
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.cdr.analyzer.data.local.LicenseManager
import com.cdr.analyzer.ui.screens.ActivationScreen
import com.cdr.analyzer.ui.screens.DashboardScreen
import com.cdr.analyzer.ui.screens.ImportScreen
import com.cdr.analyzer.ui.screens.InvModule
import com.cdr.analyzer.ui.screens.InvestigationScreen
import com.cdr.analyzer.ui.screens.TowerMapScreen
import com.cdr.analyzer.ui.theme.BasicCdrTheme
import com.cdr.analyzer.ui.theme.FontScaleOption
import com.cdr.analyzer.viewmodel.MainViewModel

private enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Home", Icons.Default.Dashboard),
    IMPORT("Import", Icons.Default.UploadFile),
    INTEL("Intel", Icons.Default.Policy),
    TOWERS("Towers", Icons.Default.CellTower)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var fontScaleOption by remember {
                mutableStateOf(
                    runCatching { LicenseManager.getFontScaleOption(this) }
                        .getOrDefault(FontScaleOption.NORMAL)
                )
            }
            var licenseState by remember {
                mutableStateOf(
                    runCatching { LicenseManager.getLicenseState(this) }
                        .getOrElse { LicenseManager.LicenseState(false, "CDR-ERROR-INIT") }
                )
            }
            var crashTrace by remember { mutableStateOf(CdrAnalyzerApp.getLastCrash(this)) }

            BasicCdrTheme(fontScaleOption = fontScaleOption) {
                // Show readable recovery dialog if a previous unexpected crash was captured
                crashTrace?.let { trace ->
                    AlertDialog(
                        onDismissRequest = {
                            CdrAnalyzerApp.clearLastCrash(this)
                            crashTrace = null
                        },
                        title = { Text("Previous Error Details") },
                        text = {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                Text(
                                    text = "The app recovered from a previous error. You can copy this log:",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Text(
                                    text = trace.take(1500),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        },
                        confirmButton = {
                            Button(onClick = {
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("CDR Error Log", trace))
                                CdrAnalyzerApp.clearLastCrash(this)
                                crashTrace = null
                            }) { Text("Copy & Dismiss") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                CdrAnalyzerApp.clearLastCrash(this)
                                crashTrace = null
                            }) { Text("Dismiss") }
                        }
                    )
                }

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
                var selectedIntelModule by remember { mutableStateOf(InvModule.CALL) }
                val snackbarHostState = remember { SnackbarHostState() }

                val summary by viewModel.dashboardSummary.collectAsState()
                val profiles by viewModel.profiles.collectAsState()
                val pendingImports by viewModel.pendingImports.collectAsState()
                val investigationSummary by viewModel.investigationSummary.collectAsState()
                val analystFindings by viewModel.analystFindings.collectAsState()
                val towerDashboard by viewModel.towerDashboard.collectAsState()
                val towerFilter by viewModel.towerFilter.collectAsState()
                val towerRefCount by viewModel.towerReferenceCount.collectAsState()
                val towerDataSources by viewModel.towerDataSources.collectAsState()
                val towerImportHistory by viewModel.towerImportHistory.collectAsState()
                val isBusy by viewModel.isBusy.collectAsState()
                val statusMsg by viewModel.statusMessage.collectAsState()
                val exportedFile by viewModel.lastExportedFile.collectAsState()

                LaunchedEffect(currentTab) {
                    if (currentTab == AppTab.INTEL) {
                        viewModel.refreshInvestigation()
                    } else if (currentTab == AppTab.TOWERS) {
                        viewModel.refreshTowerDashboard()
                    }
                }

                LaunchedEffect(statusMsg) {
                    statusMsg?.let {
                        snackbarHostState.showSnackbar(it)
                        viewModel.clearStatus()
                    }
                }

                var pendingReportFile by remember { mutableStateOf<File?>(null) }

                val saveReportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("*/*")
                ) { targetUri ->
                    val src = pendingReportFile
                    if (targetUri != null && src != null) {
                        try {
                            contentResolver.openOutputStream(targetUri)?.use { out ->
                                src.inputStream().use { inp -> inp.copyTo(out) }
                            }
                            viewModel.notifyStatus("Saved report: ${src.name}")
                        } catch (t: Throwable) {
                            viewModel.notifyStatus("Save failed: ${t.message}")
                        }
                    }
                    pendingReportFile = null
                }

                LaunchedEffect(exportedFile) {
                    exportedFile?.let { file ->
                        pendingReportFile = file
                        viewModel.clearLastExportedFile()
                    }
                }

                pendingReportFile?.let { file ->
                    AlertDialog(
                        onDismissRequest = { pendingReportFile = null },
                        title = { Text("Report Ready") },
                        text = {
                            Text(
                                "File: ${file.name}\nChoose whether to download/save it to your device or share it.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        confirmButton = {
                            Button(onClick = { saveReportLauncher.launch(file.name) }) {
                                Text("Save / Download")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                try {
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
                                } catch (t: Throwable) {
                                    viewModel.notifyStatus("Could not share file: ${t.message}")
                                } finally {
                                    pendingReportFile = null
                                }
                            }) { Text("Share") }
                        }
                    )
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
                                licenseTier = licenseState.tier,
                                fontScaleOption = fontScaleOption,
                                onFontScaleChange = { opt ->
                                    fontScaleOption = opt
                                    LicenseManager.setFontScaleOption(this@MainActivity, opt)
                                },
                                onNavigateImport = { currentTab = AppTab.IMPORT },
                                onOpenModule = { mod ->
                                    selectedIntelModule = mod
                                    currentTab = AppTab.INTEL
                                },
                                onExportPdf = { viewModel.exportPdfReport(null) },
                                onExportExcel = { viewModel.exportExcelReport(null) },
                                onResetApp = viewModel::resetAppData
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
                                activeModule = selectedIntelModule,
                                onModuleChange = { selectedIntelModule = it },
                                analystFindings = analystFindings,
                                onAnalystFindingsChange = viewModel::setAnalystFindings,
                                onRefresh = viewModel::refreshInvestigation,
                                onExportPdf = { viewModel.exportPdfReport(null) },
                                onExportExcel = { viewModel.exportExcelReport(null) }
                            )
                            AppTab.TOWERS -> TowerMapScreen(
                                dashboard = towerDashboard,
                                filter = towerFilter,
                                towerReferenceCount = towerRefCount,
                                towerDataSources = towerDataSources,
                                towerImportHistory = towerImportHistory,
                                onFilterChange = viewModel::applyTowerFilter,
                                onImportTowerFile = viewModel::importTowerReference,
                                onExportTowerDbCsv = viewModel::exportTowerReferenceCsv,
                                onRefresh = viewModel::refreshTowerDashboard,
                                onExportPdf = viewModel::exportTowerPdf,
                                onExportExcel = viewModel::exportTowerExcel,
                                onExportKml = viewModel::exportTowerKml,
                                onExportHtmlMap = viewModel::exportTowerHtmlMap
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
