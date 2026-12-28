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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.cdr.analyzer.data.local.entity.CsvColumnMappingHistoryEntity
import com.cdr.analyzer.data.local.entity.CsvFormatProfileEntity
import com.cdr.analyzer.data.model.DurationFormat
import com.cdr.analyzer.engine.CsvParserUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfilesScreen(
    profiles: List<CsvFormatProfileEntity>,
    history: List<CsvColumnMappingHistoryEntity>,
    onCreateProfile: (
        name: String,
        operatorName: String?,
        delimiter: String,
        encoding: String,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat,
        headersText: String
    ) -> Unit,
    onUpdateProfile: (CsvFormatProfileEntity) -> Unit,
    onDeleteProfile: (CsvFormatProfileEntity) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<CsvFormatProfileEntity?>(null) }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CSV Format Profiles", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Saved structural templates matched by header signature, delimiter & patterns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        if (profiles.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("No Saved Profiles Yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Import a CSV and choose 'Save as reusable new CSV profile', or tap 'New' to define a custom template.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        } else {
            items(profiles, key = { it.profileId }) { p ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.profileName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Operator: ${p.operatorName ?: "Unspecified (Structural Match)"} • Used ${p.usageCount}x",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = { editingProfile = p }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                                }
                                IconButton(onClick = { onDeleteProfile(p) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                                }
                            }
                        }
                        Text(
                            text = "Delimiter: ${CsvParserUtils.displayDelimiter(p.delimiter)} • Encoding: ${p.encoding} • Duration: ${p.durationFormat}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Date: ${p.dateFormat ?: "Auto"} • Time: ${p.timeFormat ?: "Auto"} • Sig: ${p.columnHeaderSignature.take(12)}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Last used: ${fmt.format(Date(p.lastUsedDate))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Mapping Change History", style = MaterialTheme.typography.titleMedium)
                }
            }
            items(history.take(15), key = { it.historyId }) { h ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("${h.fileName} — ${h.changeReason}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Confidence: ${(h.confidenceScore * 100).toInt()}% • ${fmt.format(Date(h.changedAt))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCreateDialog) {
        ProfileEditorDialog(
            title = "Create Custom CSV Profile",
            initial = null,
            onDismiss = { showCreateDialog = false },
            onSave = { name, op, delim, enc, dFmt, tFmt, durFmt, headers ->
                onCreateProfile(name, op, delim, enc, dFmt, tFmt, durFmt, headers)
                showCreateDialog = false
            }
        )
    }

    editingProfile?.let { existing ->
        ProfileEditorDialog(
            title = "Edit CSV Profile",
            initial = existing,
            onDismiss = { editingProfile = null },
            onSave = { name, op, delim, enc, dFmt, tFmt, durFmt, _ ->
                onUpdateProfile(
                    existing.copy(
                        profileName = name,
                        operatorName = op,
                        delimiter = delim,
                        encoding = enc,
                        dateFormat = dFmt,
                        timeFormat = tFmt,
                        durationFormat = durFmt.name
                    )
                )
                editingProfile = null
            }
        )
    }
}

@Composable
private fun ProfileEditorDialog(
    title: String,
    initial: CsvFormatProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        operatorName: String?,
        delimiter: String,
        encoding: String,
        dateFormat: String?,
        timeFormat: String?,
        durationFormat: DurationFormat,
        headersText: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.profileName ?: "") }
    var op by remember { mutableStateOf(initial?.operatorName ?: "") }
    var delimiter by remember { mutableStateOf(initial?.delimiter ?: ",") }
    var encoding by remember { mutableStateOf(initial?.encoding ?: "UTF-8") }
    var dateFmt by remember { mutableStateOf(initial?.dateFormat ?: "uuuu-MM-dd") }
    var timeFmt by remember { mutableStateOf(initial?.timeFormat ?: "HH:mm:ss") }
    var headersText by remember { mutableStateOf("calling_number, called_number, date, time, duration, event_type, imei, imsi, cell_id") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Profile Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = op, onValueChange = { op = it }, label = { Text("Operator Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = delimiter, onValueChange = { delimiter = it.take(1).ifEmpty { "," } }, label = { Text("Delimiter") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = encoding, onValueChange = { encoding = it }, label = { Text("Encoding") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dateFmt, onValueChange = { dateFmt = it }, label = { Text("Date Format") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = timeFmt, onValueChange = { timeFmt = it }, label = { Text("Time Format") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                if (initial == null) {
                    OutlinedTextField(
                        value = headersText,
                        onValueChange = { headersText = it },
                        label = { Text("Headers (comma-separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) {
                    onSave(
                        name.trim(),
                        op.trim().takeIf { it.isNotEmpty() },
                        delimiter,
                        encoding.trim().ifEmpty { "UTF-8" },
                        dateFmt.trim().takeIf { it.isNotEmpty() },
                        timeFmt.trim().takeIf { it.isNotEmpty() },
                        runCatching { DurationFormat.valueOf(initial?.durationFormat ?: "SECONDS") }.getOrDefault(DurationFormat.SECONDS),
                        headersText
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
