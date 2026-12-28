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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdr.analyzer.data.local.entity.CdrCaseEntity
import com.cdr.analyzer.data.model.DashboardSummary
import com.cdr.analyzer.ui.components.QualityGauge
import com.cdr.analyzer.ui.theme.BrightEmerald
import com.cdr.analyzer.ui.theme.DeepGreen
import com.cdr.analyzer.ui.theme.FontScaleOption
import com.cdr.analyzer.ui.theme.MintContainer
import com.cdr.analyzer.ui.theme.NavyPrimary
import com.cdr.analyzer.ui.theme.QualityGood
import com.cdr.analyzer.ui.theme.TealAccent

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    cases: List<CdrCaseEntity>,
    licenseTier: String?,
    fontScaleOption: FontScaleOption,
    onFontScaleChange: (FontScaleOption) -> Unit,
    onSelectCase: (Long) -> Unit,
    onCreateCase: (String, String) -> Unit,
    onNavigateImport: () -> Unit,
    onNavigateIntel: () -> Unit,
    onNavigateProfiles: () -> Unit,
    onNavigateComparison: () -> Unit,
    onNavigateQuality: () -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit
) {
    var showNewCaseDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Modern Green & White Gradient Header Banner
        item {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(BrightEmerald, NavyPrimary, DeepGreen)
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Basic CDR Analyzer Pro",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Text(
                                text = "100% Offline • ${summary.totalRecordsCount} normalized records",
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
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showNewCaseDialog = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text("New Case", color = Color.White)
                        }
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

        // Case selector strip
        if (cases.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = NavyPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Active Case", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cases.take(3).forEach { c ->
                                FilterChip(
                                    selected = c.caseId == summary.activeCaseId,
                                    onClick = { onSelectCase(c.caseId) },
                                    label = { Text(c.caseName, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2x3 Bilingual Investigation Analysis Dashboard (matching user design)
        item {
            Text(
                text = "Investigation Analysis Dashboard",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InvestigationTile(
                        title = "Contact Intelligence",
                        urdu = "رابطوں کا تجزیہ",
                        bg = Color(0xFFE6F7EE),
                        icon = Icons.Default.FolderOpen,
                        onClick = onNavigateIntel,
                        modifier = Modifier.weight(1f)
                    )
                    InvestigationTile(
                        title = "Call Intelligence",
                        urdu = "کال اور دورانیہ",
                        bg = Color(0xFFEFF6FF),
                        icon = Icons.Default.Description,
                        onClick = onNavigateIntel,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InvestigationTile(
                        title = "Device Intelligence",
                        urdu = "IMEI / IMSI",
                        bg = Color(0xFFFFF7ED),
                        icon = Icons.Default.Memory,
                        onClick = onNavigateIntel,
                        modifier = Modifier.weight(1f)
                    )
                    InvestigationTile(
                        title = "Timeline Intelligence",
                        urdu = "وقت اور سرگرمی",
                        bg = Color(0xFFF5F3FF),
                        icon = Icons.Default.FormatSize,
                        onClick = onNavigateIntel,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InvestigationTile(
                        title = "Evidence & Reports",
                        urdu = "تفتیشی رپورٹ",
                        bg = Color(0xFFFEF2F2),
                        icon = Icons.Default.TableChart,
                        onClick = onNavigateIntel,
                        modifier = Modifier.weight(1f)
                    )
                    InvestigationTile(
                        title = "Network Intelligence",
                        urdu = "Cell ID / Tower",
                        bg = Color(0xFFECFEFF),
                        icon = Icons.Default.Verified,
                        onClick = onNavigateIntel,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // REQUIRED CORE DASHBOARD CARD 1: Saved CSV Profiles
        item {
            DashboardFeatureCard(
                title = "Saved CSV Profiles",
                subtitle = "Intelligent Auto Format Memory & Operator Templates",
                primaryMetric = "${summary.savedProfilesCount} Profiles",
                detail = "Automatically matches headers, delimiters, encoding, and date/time formats.",
                icon = Icons.Default.Memory,
                accentColor = NavyPrimary,
                onClick = onNavigateProfiles
            )
        }

        // REQUIRED CORE DASHBOARD CARD 2: Multi-File Case Comparison
        item {
            DashboardFeatureCard(
                title = "Multi-File Case Comparison",
                subtitle = "Cross-File Contacts, IMEI, IMSI, Cell ID & Duplicate Engine",
                primaryMetric = "${summary.totalFilesCount} Files • ${summary.commonContactsCount} Common",
                detail = "${summary.totalDuplicatesCount} duplicate record(s) flagged non-destructively across cases.",
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                accentColor = TealAccent,
                onClick = onNavigateComparison
            )
        }

        // REQUIRED CORE DASHBOARD CARD 3: Data Quality Score
        item {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateQuality),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QualityGauge(
                        score = summary.averageQualityScore ?: 0.0,
                        size = 76.dp,
                        strokeWidth = 8.dp,
                        label = if (summary.averageQualityScore != null) "/ 100" else "No Data"
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = QualityGood, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Data Quality Score", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Weighted completeness, date/time, phone, duration, event type & consistency scoring.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap to inspect invalid, incomplete & duplicate logs →",
                            style = MaterialTheme.typography.labelMedium,
                            color = NavyPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Quick actions
        item {
            Text("Quick Actions", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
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
                Text("Import Multiple CSV Files")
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
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showNewCaseDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewCaseDialog = false },
            title = { Text("Create Investigation Case") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Case Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateCase(name, desc)
                            showNewCaseDialog = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewCaseDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DashboardFeatureCard(
    title: String,
    subtitle: String,
    primaryMetric: String,
    detail: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = primaryMetric,
                style = MaterialTheme.typography.titleLarge,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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

