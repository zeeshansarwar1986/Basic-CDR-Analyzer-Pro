package com.cdr.analyzer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdr.analyzer.data.model.DashboardSummary
import com.cdr.analyzer.ui.theme.BrightEmerald
import com.cdr.analyzer.ui.theme.DeepGreen
import com.cdr.analyzer.ui.theme.FontScaleOption
import com.cdr.analyzer.ui.theme.MintContainer
import com.cdr.analyzer.ui.theme.NavyPrimary
import com.cdr.analyzer.ui.theme.QualityBad

/**
 * Clean, focused CDR Intelligence Pro Dashboard.
 * Contains ONLY the updated Investigation Analysis Dashboard (2x3 bilingual grid),
 * Accessibility Text Size (S/M/L/XL), CDR Import, PDF/Excel Report actions, and Reset App.
 */
@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    licenseTier: String?,
    fontScaleOption: FontScaleOption,
    onFontScaleChange: (FontScaleOption) -> Unit,
    onNavigateImport: () -> Unit,
    onOpenModule: (InvModule) -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit,
    onResetApp: () -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Modern Green & White Gradient Header
        item {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(BrightEmerald, NavyPrimary, DeepGreen)))
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CDR Intelligence Pro",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Text(
                            text = "100% Offline • ${summary.totalRecordsCount} CDR records • ${summary.totalFilesCount} file(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MintContainer
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${licenseTier ?: "PRO"} ACTIVE",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Accessibility Font Size Bar (for low-vision users)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FormatSize, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Text Size", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text("فونٹ سائز", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FontScaleOption.entries.forEach { opt ->
                            FilterChip(
                                selected = fontScaleOption == opt,
                                onClick = { onFontScaleChange(opt) },
                                label = { Text(opt.code, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }
            }
        }

        // 2x3 Bilingual Investigation Analysis Dashboard
        item {
            Text(
                text = "Investigation Analysis Dashboard",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InvestigationTile(
                        title = "Contact Intelligence",
                        urdu = "رابطوں کا تجزیہ",
                        bg = Color(0xFFE6F7EE),
                        icon = Icons.Default.Group,
                        onClick = { onOpenModule(InvModule.CONTACTS) },
                        modifier = Modifier.weight(1f)
                    )
                    InvestigationTile(
                        title = "Call Intelligence",
                        urdu = "کال اور دورانیہ",
                        bg = Color(0xFFEFF6FF),
                        icon = Icons.Default.Call,
                        onClick = { onOpenModule(InvModule.CALL) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InvestigationTile(
                        title = "Device Intelligence",
                        urdu = "IMEI / IMSI",
                        bg = Color(0xFFFFF7ED),
                        icon = Icons.Default.PhoneAndroid,
                        onClick = { onOpenModule(InvModule.DEVICES) },
                        modifier = Modifier.weight(1f)
                    )
                    InvestigationTile(
                        title = "Timeline Intelligence",
                        urdu = "وقت اور سرگرمی",
                        bg = Color(0xFFF5F3FF),
                        icon = Icons.Default.Schedule,
                        onClick = { onOpenModule(InvModule.TIMELINE) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InvestigationTile(
                        title = "Evidence & Reports",
                        urdu = "تفتیشی رپورٹ",
                        bg = Color(0xFFFEF2F2),
                        icon = Icons.Default.Description,
                        onClick = { onOpenModule(InvModule.GRAPH) },
                        modifier = Modifier.weight(1f)
                    )
                    InvestigationTile(
                        title = "Network Intelligence",
                        urdu = "Cell ID / Tower",
                        bg = Color(0xFFECFEFF),
                        icon = Icons.Default.CellTower,
                        onClick = { onOpenModule(InvModule.NETWORK) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Direct Actions: Import CDR, Open Network Graph, Export PDF/Excel
        item {
            OutlinedButton(
                onClick = { onOpenModule(InvModule.GRAPH) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Network Graph & Anomalies")
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onNavigateImport,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Import CDR Files (CSV / Excel .xlsx)")
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExportPdf,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF Report")
                }
                OutlinedButton(
                    onClick = onExportExcel,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Excel (.xlsx)")
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showResetDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = QualityBad)
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reset App Data / ایپ ری سیٹ کریں")
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset All App Data?") },
            text = {
                Text(
                    "This will permanently delete all imported CDR files, records, analysis results, and tower reference data from this device. Your one-time license activation will remain active.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetApp()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = QualityBad)
                ) { Text("Reset Now") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun InvestigationTile(
    title: String,
    urdu: String,
    bg: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Icon(icon, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(22.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = DeepGreen, fontWeight = FontWeight.Bold)
            Text(urdu, style = MaterialTheme.typography.bodySmall, color = Color(0xFF335246))
        }
    }
}
