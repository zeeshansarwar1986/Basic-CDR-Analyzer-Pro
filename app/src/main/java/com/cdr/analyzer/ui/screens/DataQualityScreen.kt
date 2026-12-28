package com.cdr.analyzer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdr.analyzer.data.local.entity.CdrRecordEntity
import com.cdr.analyzer.data.local.entity.DataQualityReportEntity
import com.cdr.analyzer.data.local.entity.ImportedFileEntity
import com.cdr.analyzer.data.model.ColumnMappingConfig
import com.cdr.analyzer.data.model.DurationFormat
import com.cdr.analyzer.report.ReportGenerator
import com.cdr.analyzer.ui.components.QualityGauge
import com.cdr.analyzer.ui.components.qualityColor
import com.cdr.analyzer.ui.theme.DupPurple
import com.cdr.analyzer.ui.theme.QualityBad
import com.cdr.analyzer.ui.theme.QualityGood
import com.cdr.analyzer.ui.theme.QualityWarn
import com.google.gson.Gson

@Composable
fun DataQualityScreen(
    files: List<ImportedFileEntity>,
    reports: List<DataQualityReportEntity>,
    filteredRecords: List<CdrRecordEntity>,
    onLoadRecords: (fileId: Long?, status: String?) -> Unit,
    onExportValidationCsv: (Long) -> Unit,
    onReprocessFile: (ImportedFileEntity, ColumnMappingConfig, String?, String?, DurationFormat) -> Unit
) {
    var selectedFileId by remember(files) { mutableStateOf(files.firstOrNull()?.fileId) }
    var selectedStatus by remember { mutableStateOf<String?>(null) }
    var showReprocessDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedFileId, selectedStatus) {
        onLoadRecords(selectedFileId, selectedStatus)
    }

    val selectedFile = files.firstOrNull { it.fileId == selectedFileId }
    val selectedReport = reports.firstOrNull { it.fileId == selectedFileId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Data Quality & Validation", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Weighted quality score from applicable fields only. Raw CSV rows are never modified.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (files.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("No Imported Files", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("Import a CSV file to generate its automated Data Quality Report.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            return@LazyColumn
        }

        // File selector chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.fileId }) { f ->
                    FilterChip(
                        selected = f.fileId == selectedFileId,
                        onClick = { selectedFileId = f.fileId },
                        label = { Text(f.fileName, maxLines = 1) }
                    )
                }
            }
        }

        if (selectedReport != null && selectedFile != null) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QualityGauge(score = selectedReport.overallScore, size = 96.dp, label = "Overall")
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Completeness: ${"%.1f".format(selectedReport.completenessScore)}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Validity: ${"%.1f".format(selectedReport.validityScore)}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Valid: ${selectedReport.validRecords} • Warn: ${selectedReport.warningRecords} • Invalid: ${selectedReport.invalidRecords} • Incomplete: ${selectedReport.incompleteRecords} • Dup: ${selectedFile.duplicateRows}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Export CSV & Reprocess actions
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onExportValidationCsv(selectedFile.fileId) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export Log CSV")
                    }
                    OutlinedButton(
                        onClick = { showReprocessDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Correct & Reprocess")
                    }
                }
            }

            // Weighted score factors
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Weighted Assessment Breakdown", style = MaterialTheme.typography.titleMedium)
                        ScoreBar("Mandatory Completeness (30%)", selectedReport.mandatoryCompletenessScore)
                        ScoreBar("Date & Time Validity (20%)", selectedReport.dateTimeValidityScore)
                        ScoreBar("Phone Number Validity (20%)", selectedReport.phoneValidityScore)
                        ScoreBar("Duration Validity (10%)", selectedReport.durationValidityScore)
                        ScoreBar("Event Type Validity (10%)", selectedReport.eventTypeValidityScore)
                        ScoreBar("Data Consistency (10%)", selectedReport.consistencyScore)
                    }
                }
            }

            // Warnings & Recommendations
            val warnings = ReportGenerator.parseStringList(selectedReport.normalizationWarningsJson)
            val recs = ReportGenerator.parseStringList(selectedReport.recommendationsJson)
            if (warnings.isNotEmpty() || recs.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (warnings.isNotEmpty()) {
                                Text("Warnings", style = MaterialTheme.typography.titleMedium, color = QualityWarn)
                                warnings.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall) }
                                Spacer(Modifier.height(6.dp))
                            }
                            if (recs.isNotEmpty()) {
                                Text("Recommended Actions", style = MaterialTheme.typography.titleMedium)
                                recs.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }

            // Field-wise stats
            val fieldStats = ReportGenerator.parseFieldStats(selectedReport.fieldStatsJson)
            if (fieldStats.isNotEmpty()) {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Field-Wise Validation Statistics", style = MaterialTheme.typography.titleMedium)
                            fieldStats.forEach { fs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(fs.fieldName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        "Valid ${fs.validCount} • Invalid ${fs.invalidCount} • Missing ${fs.missingCount} (${"%.1f".format(fs.accuracyPercent)}%)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = qualityColor(fs.accuracyPercent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Record Validation Browser with Status Filters
        item {
            Text("Inspect Records by Validation Status", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            val filters = listOf(null to "ALL", "VALID" to "VALID", "WARNING" to "WARNING", "INVALID" to "INVALID", "DUPLICATE" to "DUPLICATE")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = selectedStatus == key,
                        onClick = { selectedStatus = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        items(filteredRecords.take(80), key = { it.recordId }) { rec ->
            val statusColor = when (rec.validationStatus) {
                "VALID" -> QualityGood
                "WARNING" -> QualityWarn
                "INVALID" -> QualityBad
                "DUPLICATE" -> DupPurple
                else -> MaterialTheme.colorScheme.onSurface
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Row #${rec.originalRowNumber} • ${rec.originalFilename}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(rec.validationStatus, style = MaterialTheme.typography.labelMedium, color = statusColor, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "${rec.callingNumber ?: "MISSING"} → ${rec.calledNumber ?: "MISSING"} • ${rec.eventType ?: "N/A"} • ${rec.durationSeconds ?: 0}s",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Raw: ${rec.originalRawRecord}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showReprocessDialog && selectedFile != null) {
        var dateFmt by remember(selectedFile.fileId) { mutableStateOf(selectedFile.dateFormat ?: "") }
        var timeFmt by remember(selectedFile.fileId) { mutableStateOf(selectedFile.timeFormat ?: "") }
        var durFmt by remember(selectedFile.fileId) {
            mutableStateOf(
                runCatching { DurationFormat.valueOf(selectedFile.durationFormat) }
                    .getOrDefault(DurationFormat.SECONDS)
            )
        }
        AlertDialog(
            onDismissRequest = { showReprocessDialog = false },
            title = { Text("Correct Formats & Reprocess") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Original raw CSV rows will NOT be modified. Adjust parsing formats for '${selectedFile.fileName}' and re-run validation:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = dateFmt,
                        onValueChange = { dateFmt = it },
                        label = { Text("Date Format (e.g. uuuu-MM-dd or dd/MM/uuuu)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = timeFmt,
                        onValueChange = { timeFmt = it },
                        label = { Text("Time Format (e.g. HH:mm:ss)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Duration Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DurationFormat.entries) { fmt ->
                            FilterChip(
                                selected = durFmt == fmt,
                                onClick = { durFmt = fmt },
                                label = { Text(fmt.name) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cfg = runCatching {
                            Gson().fromJson(selectedFile.mappingConfigJson, ColumnMappingConfig::class.java)
                        }.getOrNull() ?: ColumnMappingConfig()
                        onReprocessFile(
                            selectedFile,
                            cfg,
                            dateFmt.trim().takeIf { it.isNotEmpty() },
                            timeFmt.trim().takeIf { it.isNotEmpty() },
                            durFmt
                        )
                        showReprocessDialog = false
                    }
                ) { Text("Reprocess") }
            },
            dismissButton = {
                TextButton(onClick = { showReprocessDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ScoreBar(label: String, score: Double) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("${"%.1f".format(score)}%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = qualityColor(score))
        }
        LinearProgressIndicator(
            progress = { (score / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = qualityColor(score)
        )
    }
}
