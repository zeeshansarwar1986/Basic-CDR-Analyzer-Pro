package com.cdr.analyzer.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.model.CdrField
import com.cdr.analyzer.data.model.ColumnMappingConfig
import com.cdr.analyzer.data.model.DurationFormat
import com.cdr.analyzer.engine.CsvParserUtils
import com.cdr.analyzer.ui.theme.NavyPrimary
import com.cdr.analyzer.ui.theme.QualityGood
import com.cdr.analyzer.ui.theme.QualityWarn
import com.cdr.analyzer.viewmodel.PendingImportItem

@Composable
fun ImportScreen(
    pendingImports: List<PendingImportItem>,
    savedProfiles: List<CsvFormatProfileEntity>,
    onFilesSelected: (List<android.net.Uri>) -> Unit,
    onApplyProfile: (Int, Long) -> Unit,
    onRemovePending: (Int) -> Unit,
    onCommitImport: (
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
    ) -> Unit
) {
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onFilesSelected(uris)
    }

    var editingIndex by remember { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Multi-File Import & Mapping", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Supports CSV and Excel (.xlsx) CDR files. Auto Profile Recognition applies saved mappings or runs full Auto Column Detection per file.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    filePicker.launch(
                        arrayOf(
                            "text/*",
                            "text/csv",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.ms-excel",
                            "*/*"
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Select CSV or Excel (.xlsx) Files")
            }
        }

        if (pendingImports.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Import Workflow", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text("1. Select one or more telecom CSV files (different operators/formats allowed).", style = MaterialTheme.typography.bodySmall)
                        Text("2. System auto-detects encoding, delimiter, headers & matches saved CSVFormatProfiles.", style = MaterialTheme.typography.bodySmall)
                        Text("3. Review confidence %, adjust column mapping if needed, and save as a reusable profile.", style = MaterialTheme.typography.bodySmall)
                        Text("4. Records are normalized while preserving original raw rows & source file metadata.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            itemsIndexed(pendingImports) { idx, item ->
                val ins = item.inspection
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ins.fileName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemovePending(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove")
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val isGood = ins.mappingConfidence >= 0.80
                            Icon(
                                imageVector = if (ins.matchedProfileId != null) Icons.Default.CheckCircle
                                else if (isGood) Icons.Default.AutoAwesome else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (isGood) QualityGood else QualityWarn
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    ins.matchedProfileName != null -> "Matched Profile: ${ins.matchedProfileName} (${(ins.profileMatchScore * 100).toInt()}%)"
                                    else -> "Auto-Detected Mapping (${(ins.mappingConfidence * 100).toInt()}% confidence)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isGood) QualityGood else QualityWarn,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Text(
                            text = "Delimiter: ${CsvParserUtils.displayDelimiter(ins.delimiter)} • Encoding: ${ins.encoding} • Columns: ${ins.headers.size}" +
                                (ins.detectedOperator?.let { " • Operator: $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (ins.detectedDateFormat != null || ins.detectedTimeFormat != null) {
                            Text(
                                text = "Date: ${ins.detectedDateFormat ?: "Auto"} • Time: ${ins.detectedTimeFormat ?: "Combined/Auto"} • Duration: ${ins.detectedDurationFormat.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        ins.warnings.forEach { w ->
                            Text("⚠ $w", style = MaterialTheme.typography.bodySmall, color = QualityWarn)
                        }

                        // Saved profile switcher
                        if (savedProfiles.isNotEmpty()) {
                            var expanded by remember { mutableStateOf(false) }
                            OutlinedButton(onClick = { expanded = true }) {
                                Text("Select Saved Profile")
                            }
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                savedProfiles.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text("${p.profileName} (${p.operatorName ?: "Generic"})") },
                                        onClick = {
                                            expanded = false
                                            onApplyProfile(idx, p.profileId)
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { editingIndex = idx },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Review & Map")
                            }
                            Button(
                                onClick = {
                                    onCommitImport(
                                        idx,
                                        ins.suggestedMapping,
                                        ins.delimiter,
                                        ins.encoding,
                                        ins.detectedDateFormat,
                                        ins.detectedTimeFormat,
                                        ins.detectedDurationFormat,
                                        ins.detectedOperator,
                                        null,
                                        false
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Import Now")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    editingIndex?.let { idx ->
        pendingImports.getOrNull(idx)?.let { item ->
            MappingConfirmationDialog(
                item = item,
                onDismiss = { editingIndex = null },
                onConfirm = { mapping, dateFmt, timeFmt, durFmt, operatorName, saveNewName, updateExisting ->
                    onCommitImport(
                        idx,
                        mapping,
                        item.inspection.delimiter,
                        item.inspection.encoding,
                        dateFmt,
                        timeFmt,
                        durFmt,
                        operatorName,
                        saveNewName,
                        updateExisting
                    )
                    editingIndex = null
                }
            )
        }
    }
}

@Composable
private fun MappingConfirmationDialog(
    item: PendingImportItem,
    onDismiss: () -> Unit,
    onConfirm: (
        mapping: ColumnMappingConfig,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat,
        operatorName: String?,
        saveNewProfileName: String?,
        updateExistingProfile: Boolean
    ) -> Unit
) {
    val ins = item.inspection
    var fieldMap by remember { mutableStateOf(ins.suggestedMapping.fieldToColumnIndex.toMutableMap()) }
    var dateFmt by remember { mutableStateOf(ins.detectedDateFormat ?: "") }
    var timeFmt by remember { mutableStateOf(ins.detectedTimeFormat ?: "") }
    var durFmt by remember { mutableStateOf(ins.detectedDurationFormat) }
    var operator by remember { mutableStateOf(ins.detectedOperator ?: "") }
    var saveNewProfile by remember { mutableStateOf(ins.matchedProfileId == null) }
    var newProfileName by remember { mutableStateOf(if (ins.matchedProfileName == null) "Profile - ${ins.fileName.substringBeforeLast('.')}" else "") }
    var updateExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm Column Mapping") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text(
                        text = "${ins.fileName} • Confidence: ${(ins.mappingConfidence * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                item {
                    OutlinedTextField(
                        value = operator,
                        onValueChange = { operator = it },
                        label = { Text("Operator Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dateFmt,
                            onValueChange = { dateFmt = it },
                            label = { Text("Date Format") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = timeFmt,
                            onValueChange = { timeFmt = it },
                            label = { Text("Time Format") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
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
                item {
                    Text("Column Assignments", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                itemsIndexed(ins.headers) { colIdx, headerName ->
                    val currentFieldName = fieldMap.entries.firstOrNull { it.value == colIdx }?.key ?: CdrField.IGNORE.name
                    var menuOpen by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(headerName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            val sample = ins.sampleRows.firstOrNull()?.getOrNull(colIdx).orEmpty()
                            if (sample.isNotEmpty()) {
                                Text("e.g. $sample", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        TextButton(onClick = { menuOpen = true }) {
                            Text(CdrField.entries.firstOrNull { it.name == currentFieldName }?.displayName?.substringBefore(" (") ?: "Ignore")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            CdrField.entries.forEach { field ->
                                DropdownMenuItem(
                                    text = { Text(field.displayName) },
                                    onClick = {
                                        menuOpen = false
                                        val updated = fieldMap.toMutableMap()
                                        updated.entries.removeAll { it.value == colIdx }
                                        if (field != CdrField.IGNORE) {
                                            updated[field.name] = colIdx
                                        }
                                        fieldMap = updated
                                    }
                                )
                            }
                        }
                    }
                }
                item {
                    if (ins.matchedProfileId != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = updateExisting, onCheckedChange = { updateExisting = it })
                            Text("Update saved profile '${ins.matchedProfileName}'", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = saveNewProfile, onCheckedChange = { saveNewProfile = it })
                        Text("Save as reusable new CSV profile", style = MaterialTheme.typography.bodySmall)
                    }
                    if (saveNewProfile) {
                        OutlinedTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it },
                            label = { Text("New Profile Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val used = fieldMap.values.toSet()
                    val unrec = ins.headers.indices.filter { it !in used }
                    onConfirm(
                        ColumnMappingConfig(fieldMap, ins.headers, unrec),
                        dateFmt.takeIf { it.isNotBlank() },
                        timeFmt.takeIf { it.isNotBlank() },
                        durFmt,
                        operator.takeIf { it.isNotBlank() },
                        if (saveNewProfile && newProfileName.isNotBlank()) newProfileName else null,
                        updateExisting
                    )
                }
            ) { Text("Confirm & Import") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
