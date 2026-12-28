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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdr.analyzer.data.local.entity.DuplicateDetectionResultEntity
import com.cdr.analyzer.data.model.CrossFileComparisonSummary
import com.cdr.analyzer.data.model.DuplicateHandlingMode
import com.cdr.analyzer.ui.components.FileComparisonBarChart
import com.cdr.analyzer.ui.components.TimelineActivityChart
import com.cdr.analyzer.ui.theme.DupPurple
import com.cdr.analyzer.ui.theme.NavyPrimary
import com.cdr.analyzer.ui.theme.TealAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ComparisonScreen(
    comparison: CrossFileComparisonSummary?,
    duplicates: List<DuplicateDetectionResultEntity>,
    duplicateMode: DuplicateHandlingMode,
    onDuplicateModeChange: (DuplicateHandlingMode) -> Unit,
    onConfirmDuplicateGroup: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onExportCombinedPdf: () -> Unit,
    onExportCombinedExcel: () -> Unit,
    onExportFilePdf: (Long) -> Unit,
    onExportFileExcel: (Long) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cross-File Comparison", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Unified multi-file analysis with non-destructive duplicate handling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh comparison")
                }
            }
        }

        if (comparison == null || comparison.totalFiles == 0) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("No Files Imported Yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("Import one or more CSV files into the active case to compare contacts, IMEIs, IMSIs, Cell IDs, and activity timelines.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            return@LazyColumn
        }

        // Combined KPI Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiMiniCard("Files", "${comparison.totalFiles}", Modifier.weight(1f))
                KpiMiniCard("Records", "${comparison.totalRecords}", Modifier.weight(1f))
                KpiMiniCard("Unique #", "${comparison.uniquePhoneNumbers}", Modifier.weight(1f))
                KpiMiniCard("Common", "${comparison.commonContacts.size}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiMiniCard("IMEIs", "${comparison.sharedImeis.size}", Modifier.weight(1f))
                KpiMiniCard("IMSIs", "${comparison.sharedImsis.size}", Modifier.weight(1f))
                KpiMiniCard("Cell IDs", "${comparison.commonCellIds.size}", Modifier.weight(1f))
                KpiMiniCard("Overlaps", "${comparison.overlappingRecordsCount}", Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            val first = comparison.firstActivity?.let { dateFmt.format(Date(it)) } ?: "N/A"
            val last = comparison.lastActivity?.let { dateFmt.format(Date(it)) } ?: "N/A"
            Text("Activity Window: $first  →  $last", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Combined report exports
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportCombinedPdf, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Description, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Combined PDF")
                }
                OutlinedButton(onClick = onExportCombinedExcel, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.TableChart, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Combined Excel")
                }
            }
        }

        // File-to-file comparison bar chart
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Source-Wise Call Volume", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    FileComparisonBarChart(sourceStats = comparison.sourceStats)
                }
            }
        }

        // Activity timeline chart
        if (comparison.timeline.isNotEmpty()) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Activity Timeline Comparison", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        TimelineActivityChart(buckets = comparison.timeline)
                    }
                }
            }
        }

        // Duplicate management policy
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Duplicate Management Policy", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Original records are NEVER deleted automatically. Choose how flagged duplicates affect analytics:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DuplicateHandlingMode.entries) { mode ->
                            FilterChip(
                                selected = duplicateMode == mode,
                                onClick = { onDuplicateModeChange(mode) },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }
                    val groups = duplicates.groupBy { it.duplicateGroupId }
                    if (groups.isEmpty()) {
                        Text("No duplicate records detected.", style = MaterialTheme.typography.bodySmall, color = TealAccent)
                    } else {
                        Text("${duplicates.size} flagged record(s) across ${groups.size} group(s).", style = MaterialTheme.typography.labelMedium, color = DupPurple)
                        groups.entries.take(10).forEach { (groupId, itemsInGroup) ->
                            val confirmed = itemsInGroup.any { it.isConfirmed }
                            val reason = itemsInGroup.first().matchReason
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$groupId • ${itemsInGroup.size} dup(s)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (confirmed) "Confirmed" else "Probable", style = MaterialTheme.typography.bodySmall)
                                    Spacer(Modifier.width(6.dp))
                                    Switch(
                                        checked = confirmed,
                                        onCheckedChange = { onConfirmDuplicateGroup(groupId, it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Source-wise stats + individual file reports
        item {
            Text("Source-Wise Statistics & Individual Reports", style = MaterialTheme.typography.titleMedium)
        }
        items(comparison.sourceStats, key = { it.fileId }) { s ->
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(s.fileName, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                    Text(
                        "Profile: ${s.profileName ?: "Auto-Detected"} • Operator: ${s.operatorName ?: "Unspecified"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Records: ${s.totalRecords} • In: ${s.incomingCount} • Out: ${s.outgoingCount} • SMS: ${s.smsCount} • Duration: ${s.totalDurationSeconds}s • Unique: ${s.uniqueNumbersCount} • Dups: ${s.duplicateCount}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        OutlinedButton(onClick = { onExportFilePdf(s.fileId) }, modifier = Modifier.weight(1f)) {
                            Text("File PDF")
                        }
                        OutlinedButton(onClick = { onExportFileExcel(s.fileId) }, modifier = Modifier.weight(1f)) {
                            Text("File Excel")
                        }
                    }
                }
            }
        }

        // Common Contacts table
        if (comparison.commonContacts.isNotEmpty()) {
            item { Text("Common Contacts Across Files", style = MaterialTheme.typography.titleMedium) }
            items(comparison.commonContacts.take(25)) { c ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(c.phoneNumber, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Sources: ${c.fileNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${c.totalInteractions} calls", style = MaterialTheme.typography.labelMedium)
                            Text("${c.totalDurationSeconds}s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Shared Identifiers (IMEI / IMSI / Cell ID)
        val allShared = comparison.sharedImeis + comparison.sharedImsis + comparison.commonCellIds
        if (allShared.isNotEmpty()) {
            item { Text("Shared Identifiers (IMEI / IMSI / Cell ID)", style = MaterialTheme.typography.titleMedium) }
            items(allShared.take(30)) { id ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${id.identifierType}: ${id.value}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("In: ${id.fileNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${id.occurrenceCount}x", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun KpiMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = NavyPrimary)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
