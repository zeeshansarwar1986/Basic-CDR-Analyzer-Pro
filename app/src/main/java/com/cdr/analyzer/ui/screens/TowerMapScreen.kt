package com.cdr.analyzer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.hypot
import com.cdr.analyzer.data.model.MapViewStyle
import com.cdr.analyzer.data.model.MappedTowerInfo
import com.cdr.analyzer.data.model.TowerFilterState
import com.cdr.analyzer.data.model.TowerIntelligenceDashboard
import com.cdr.analyzer.data.model.TowerMapProviderType
import com.cdr.analyzer.data.model.TowerVerificationStatus
import com.cdr.analyzer.ui.theme.BrightEmerald
import com.cdr.analyzer.ui.theme.DeepGreen
import com.cdr.analyzer.ui.theme.MintContainer
import com.cdr.analyzer.ui.theme.NavyPrimary
import com.cdr.analyzer.ui.theme.QualityGood
import com.cdr.analyzer.ui.theme.QualityWarn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TowerMapScreen(
    dashboard: TowerIntelligenceDashboard?,
    filter: TowerFilterState,
    towerReferenceCount: Int = 0,
    towerDataSources: List<com.cdr.analyzer.data.local.entity.TowerDataSourceEntity> = emptyList(),
    towerImportHistory: List<com.cdr.analyzer.data.local.entity.TowerImportHistoryEntity> = emptyList(),
    onFilterChange: (TowerFilterState) -> Unit,
    onImportTowerFile: (Uri, String, Boolean) -> Unit,
    onExportTowerDbCsv: () -> Unit = {},
    onRefresh: () -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit,
    onExportKml: () -> Unit = {},
    onExportHtmlMap: () -> Unit = {}
) {
    var provider by remember { mutableStateOf(TowerMapProviderType.OFFLINE_CANVAS) }
    var mapStyle by remember { mutableStateOf(MapViewStyle.STANDARD) }
    var selectedTowerKey by remember { mutableStateOf<String?>(null) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var isFullScreenMap by remember { mutableStateOf(false) }
    var timelineSelectedTowerOnly by remember { mutableStateOf(false) }
    val dtFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val selectedTower: MappedTowerInfo? = dashboard?.let { d ->
        (d.mappedTowers + d.unmatchedTowers).firstOrNull { it.compositeKey == selectedTowerKey }
            ?: d.mappedTowers.firstOrNull()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(BrightEmerald, NavyPrimary, DeepGreen)))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CellTower, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Tower Intelligence Map", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        }
                        Text(
                            text = "Authorized Cell ID reference & historical activity map",
                            style = MaterialTheme.typography.bodySmall,
                            color = MintContainer
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
                    }
                }
            }
        }

        // Action Bar: Filters, Import Tower DB, Style toggle
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = showFilterDialog,
                        onClick = { showFilterDialog = true },
                        leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Filters & Phone") }
                    )
                }
                item {
                    FilterChip(
                        selected = showImportDialog,
                        onClick = { showImportDialog = true },
                        leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Import Tower DB") }
                    )
                }
                item {
                    FilterChip(
                        selected = mapStyle == MapViewStyle.SATELLITE,
                        onClick = { mapStyle = if (mapStyle == MapViewStyle.STANDARD) MapViewStyle.SATELLITE else MapViewStyle.STANDARD },
                        leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(mapStyle.label) }
                    )
                }
                items(TowerMapProviderType.entries) { p ->
                    FilterChip(
                        selected = provider == p,
                        onClick = { provider = p },
                        label = { Text(p.name.substringBefore("_")) }
                    )
                }
            }
        }

        // Mandatory accuracy disclaimer
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))) {
                Text(
                    text = "⚠ ${dashboard?.disclaimer ?: "Tower-associated records represent approximate sector connections, NOT exact GPS location or continuous physical tracking."}",
                    style = MaterialTheme.typography.bodySmall,
                    color = QualityWarn,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Tower Statistics Dashboard (4 KPIs)
        if (dashboard != null) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TowerKpi("Detected", "${dashboard.totalDetectedTowers}", NavyPrimary, Modifier.weight(1f))
                    TowerKpi("Verified", "${dashboard.verifiedTowersCount}", QualityGood, Modifier.weight(1f))
                    TowerKpi("Unmatched", "${dashboard.unavailableLocationsCount}", QualityWarn, Modifier.weight(1f))
                    TowerKpi("Records", "${dashboard.totalAssociatedRecords}", DeepGreen, Modifier.weight(1f))
                }
            }

            // Detailed Tower Intelligence Statistics Card
            if (dashboard.totalDetectedTowers > 0) {
                item {
                    val topTowers = (dashboard.mappedTowers + dashboard.unmatchedTowers)
                        .sortedByDescending { it.totalRecords }
                        .take(5)
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Tower Intelligence Statistics", style = MaterialTheme.typography.titleMedium, color = DeepGreen)

                            // Operator-wise distribution
                            if (dashboard.operatorDistribution.isNotEmpty()) {
                                Text("Operator Distribution", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(dashboard.operatorDistribution.entries.sortedByDescending { it.value }) { (op, cnt) ->
                                        Surface(shape = RoundedCornerShape(8.dp), color = MintContainer.copy(alpha = 0.65f)) {
                                            Text("$op: $cnt", style = MaterialTheme.typography.labelSmall, color = DeepGreen, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }

                            // Network technology distribution
                            if (dashboard.technologyDistribution.isNotEmpty()) {
                                Text("Network Technology", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(dashboard.technologyDistribution.entries.sortedByDescending { it.value }) { (tech, cnt) ->
                                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                            Text("$tech: $cnt", style = MaterialTheme.typography.labelSmall, color = NavyPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }

                            // Most frequently observed towers + Incoming/Outgoing comparison bars
                            Text("Most Observed Towers (In / Out)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            val maxRecs = (topTowers.maxOfOrNull { it.totalRecords } ?: 1).coerceAtLeast(1)
                            topTowers.forEach { t ->
                                val inW = (t.incomingCalls.toFloat() / maxRecs).coerceIn(0f, 1f)
                                val outW = (t.outgoingCalls.toFloat() / maxRecs).coerceIn(0f, 1f)
                                Column(
                                    modifier = Modifier.fillMaxWidth().clickable { selectedTowerKey = t.compositeKey },
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "Cell ${t.cellId}${t.operatorName?.let { " ($it)" } ?: ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            "${t.totalRecords} • In ${t.incomingCalls} / Out ${t.outgoingCalls}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    val remW = (1f - inW - outW).coerceAtLeast(0f)
                                    Row(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                        if (inW > 0f) Box(Modifier.weight(inW).height(7.dp).background(QualityGood))
                                        if (outW > 0f) Box(Modifier.weight(outW).height(7.dp).background(NavyPrimary))
                                        if (remW > 0f) Spacer(Modifier.weight(remW))
                                    }
                                }
                            }

                            // Daily tower activity summary
                            if (dashboard.dailyTowerActivity.isNotEmpty()) {
                                Text("Daily Tower Activity", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(dashboard.dailyTowerActivity.entries.toList()) { (day, cnt) ->
                                        Surface(shape = RoundedCornerShape(8.dp), color = MintContainer.copy(alpha = 0.5f)) {
                                            Text("$day: $cnt", style = MaterialTheme.typography.labelSmall, color = DeepGreen, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Pan/Zoom Tower Map Canvas (NO continuous tracking paths!)
            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTablet = maxWidth >= 600.dp
                    val mapHeight = if (isTablet) 320.dp else 210.dp
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Interactive Tower Map (${provider.displayName})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text(
                                    text = "${dashboard.clusters.size} cluster(s)" + if (isTablet) " • Tablet" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { isFullScreenMap = true },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Fullscreen, contentDescription = "Full Screen Map", tint = NavyPrimary)
                                }
                            }
                            if (provider != TowerMapProviderType.OFFLINE_CANVAS) {
                                Text(
                                    text = "Provider abstraction active: using free offline canvas fallback (no paid API key required).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NavyPrimary
                                )
                            }
                            if (dashboard.mappedTowers.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .background(MintContainer.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Tower Location Not Available — import verified coordinates or CDR with Lat/Lon.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
                                }
                            } else {
                                InteractiveOfflineTowerMap(
                                    towers = dashboard.mappedTowers,
                                    selectedKey = selectedTower?.compositeKey,
                                    satellite = mapStyle == MapViewStyle.SATELLITE,
                                    mapHeight = mapHeight,
                                    onSelectTower = { selectedTowerKey = it }
                                )
                                Text(
                                    text = "Tap marker/cluster to inspect • Pinch/drag or use +/- to zoom • Green = Verified, Amber = Unverified.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Selected Tower Bottom Inspection Panel
            selectedTower?.let { t ->
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Tower Details: Cell ${t.cellId}", style = MaterialTheme.typography.titleMedium, color = DeepGreen)
                                val statusColor = if (t.verificationStatus == TowerVerificationStatus.VERIFIED) QualityGood else QualityWarn
                                Text(t.verificationStatus.name, style = MaterialTheme.typography.labelMedium, color = statusColor, fontWeight = FontWeight.Bold)
                            }
                            Text("MCC/MNC: ${t.mcc ?: "-"}/${t.mnc ?: "-"} • LAC: ${t.lac ?: "-"} • TAC: ${t.tac ?: "-"}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            if (t.cgi != null || t.ecgi != null || t.eNodeBId != null || t.gNodeBId != null) {
                                Text(
                                    listOfNotNull(
                                        t.cgi?.let { "CGI: $it" },
                                        t.ecgi?.let { "ECGI: $it" },
                                        t.eNodeBId?.let { "eNodeB: $it" },
                                        t.gNodeBId?.let { "gNodeB: $it" }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("Operator: ${t.operatorName ?: "Unknown"} • Tech: ${t.networkTechnology ?: "Unknown"}", style = MaterialTheme.typography.bodySmall)
                            Text("Coordinates: ${t.locationLabel}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = NavyPrimary)
                            t.coordinateSource?.let { Text("Source: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            t.locationName?.let { Text("Location: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Records: ${t.totalRecords} • In: ${t.incomingCalls} • Out: ${t.outgoingCalls} • SMS: ${t.smsEvents} • Dur: ${t.totalDurationSeconds}s • Unique #: ${t.uniqueContactCount}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Activity: ${t.firstActivity?.let { dtFmt.format(Date(it)) } ?: "-"} → ${t.lastActivity?.let { dtFmt.format(Date(it)) } ?: "-"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (t.dailyCounts.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text("Daily Activity", style = MaterialTheme.typography.labelMedium, color = DeepGreen, fontWeight = FontWeight.SemiBold)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(t.dailyCounts.entries.toList()) { (day, cnt) ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MintContainer.copy(alpha = 0.65f)
                                        ) {
                                            Text(
                                                text = "$day: $cnt",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DeepGreen,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (t.hourlyCounts.any { it > 0 }) {
                                Spacer(Modifier.height(6.dp))
                                Text("Hourly Activity (00h–23h UTC)", style = MaterialTheme.typography.labelMedium, color = DeepGreen, fontWeight = FontWeight.SemiBold)
                                val maxH = (t.hourlyCounts.maxOrNull() ?: 1).coerceAtLeast(1)
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(42.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    t.hourlyCounts.forEachIndexed { hr, cnt ->
                                        val frac = (cnt.toFloat() / maxH.toFloat()).coerceIn(0f, 1f)
                                        val barColor = if (hr in 22..23 || hr in 0..5) QualityWarn else NavyPrimary
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height((frac * 36f).coerceAtLeast(if (cnt > 0) 4f else 1f).dp)
                                                .background(
                                                    if (cnt > 0) barColor else MaterialTheme.colorScheme.surfaceVariant,
                                                    RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)
                                                )
                                        )
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("00h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("06h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("12h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("18h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("23h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Note: Represents a network connection event, not proof of exact physical position.",
                                style = MaterialTheme.typography.bodySmall,
                                color = QualityWarn
                            )
                        }
                    }
                }
            }

            // Selectable Tower List
            if (dashboard.mappedTowers.isNotEmpty()) {
                item { Text("Mapped Towers (Tap to Highlight)", style = MaterialTheme.typography.titleMedium) }
                items(dashboard.mappedTowers.take(20), key = { it.compositeKey }) { t ->
                    val isSel = selectedTower?.compositeKey == t.compositeKey
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { selectedTowerKey = t.compositeKey },
                        colors = CardDefaults.cardColors(containerColor = if (isSel) MintContainer else MaterialTheme.colorScheme.surface)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Cell ${t.cellId} • LAC ${t.lac ?: "-"}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(t.locationName ?: t.locationLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Text("${t.totalRecords} recs", style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
                        }
                    }
                }
            }

            // Unmatched Cell IDs (Displayed Separately)
            if (dashboard.unmatchedTowers.isNotEmpty()) {
                item { Text("Unmatched Cell IDs (Tower Location Not Available)", style = MaterialTheme.typography.titleMedium, color = QualityWarn) }
                items(dashboard.unmatchedTowers.take(15), key = { "u_${it.compositeKey}" }) { t ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { selectedTowerKey = t.compositeKey },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Cell ${t.cellId} • LAC ${t.lac ?: "-"}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("Location Not Available (${t.totalRecords})", style = MaterialTheme.typography.bodySmall, color = QualityWarn)
                        }
                    }
                }
            }

            // Synchronized Tower Activity Timeline (Chronological, discrete events only)
            if (dashboard.timelineEvents.isNotEmpty()) {
                val towerLookup = (dashboard.mappedTowers + dashboard.unmatchedTowers).associateBy { it.compositeKey }
                val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                val allEv = dashboard.timelineEvents
                val displayedEv = if (timelineSelectedTowerOnly && selectedTower != null) {
                    allEv.filter { it.towerCompositeKey == selectedTower.compositeKey }
                } else {
                    allEv
                }
                val firstEvTs = allEv.mapNotNull { it.timestamp }.minOrNull()
                val lastEvTs = allEv.mapNotNull { it.timestamp }.maxOrNull()
                val inCnt = displayedEv.count { it.direction.orEmpty().equals("INCOMING", true) }
                val outCnt = displayedEv.count { it.direction.orEmpty().equals("OUTGOING", true) }
                val smsCnt = displayedEv.count { it.direction.orEmpty().startsWith("SMS", true) }
                val totalDir = (inCnt + outCnt + smsCnt).coerceAtLeast(1)
                val towerCounts = allEv.groupingBy { it.towerCompositeKey }.eachCount()
                    .entries.sortedByDescending { it.value }.take(8)

                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (filter.phoneNumber.isNotBlank()) "Phone Timeline: ${filter.phoneNumber}" else "Synchronized Tower Activity Timeline",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DeepGreen
                                )
                                if (filter.phoneNumber.isNotBlank()) {
                                    TextButton(onClick = { onFilterChange(filter.copy(phoneNumber = "")) }) {
                                        Text("Clear")
                                    }
                                }
                            }
                            Text(
                                text = "First: ${firstEvTs?.let { dtFmt.format(Date(it)) } ?: "-"}  →  Last: ${lastEvTs?.let { dtFmt.format(Date(it)) } ?: "-"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            // Incoming / Outgoing / SMS Distribution Bar
                            Row(
                                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                                horizontalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                if (inCnt > 0) Box(Modifier.weight(inCnt.toFloat() / totalDir).fillMaxSize().background(QualityGood))
                                if (outCnt > 0) Box(Modifier.weight(outCnt.toFloat() / totalDir).fillMaxSize().background(NavyPrimary))
                                if (smsCnt > 0) Box(Modifier.weight(smsCnt.toFloat() / totalDir).fillMaxSize().background(QualityWarn))
                            }
                            Text(
                                text = "In: $inCnt  •  Out: $outCnt  •  SMS: $smsCnt  •  Showing: ${displayedEv.size}/${allEv.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            // Historical activity filter toggle
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = !timelineSelectedTowerOnly,
                                    onClick = { timelineSelectedTowerOnly = false },
                                    label = { Text("All Events") }
                                )
                                FilterChip(
                                    selected = timelineSelectedTowerOnly,
                                    onClick = { timelineSelectedTowerOnly = true },
                                    enabled = selectedTower != null,
                                    label = { Text("Selected Tower") }
                                )
                            }
                            // Tower-wise event count chips
                            if (towerCounts.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(towerCounts) { (tKey, cnt) ->
                                        val cId = towerLookup[tKey]?.cellId ?: tKey
                                        FilterChip(
                                            selected = selectedTower?.compositeKey == tKey,
                                            onClick = { selectedTowerKey = tKey },
                                            label = { Text("Cell $cId ($cnt)", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                items(displayedEv.take(30)) { ev ->
                    val highlighted = ev.towerCompositeKey == selectedTower?.compositeKey
                    val towerInfo = towerLookup[ev.towerCompositeKey]
                    val dateTimeLabel = ev.timestamp?.let { timeFmt.format(Date(it)) } ?: ev.dayLabel.ifBlank { "-" }
                    val locLabel = towerInfo?.locationName ?: towerInfo?.locationLabel ?: "Tower Location Not Available"
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { selectedTowerKey = ev.towerCompositeKey },
                        colors = CardDefaults.cardColors(containerColor = if (highlighted) MintContainer else MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$dateTimeLabel • Cell ${ev.cellId}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text("${ev.direction ?: "-"} • ${ev.durationSeconds}s", style = MaterialTheme.typography.bodySmall, color = NavyPrimary)
                            }
                            Text("Tower: $locLabel", style = MaterialTheme.typography.bodySmall, color = if (towerInfo?.hasCoordinates == true) DeepGreen else QualityWarn)
                            Text("${ev.phoneNumber}${ev.otherParty?.let { " ↔ $it" } ?: ""} • Ref: ${ev.sourceFileName} #${ev.originalRowNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Export Tower Analysis Reports
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onExportPdf, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.Description, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Tower PDF")
                        }
                        OutlinedButton(onClick = onExportExcel, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.TableChart, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Tower Excel")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onExportKml, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.CellTower, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Tower KML")
                        }
                        OutlinedButton(onClick = onExportHtmlMap, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.Layers, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("HTML Map")
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    if (showFilterDialog) {
        val availablePhones = remember(dashboard) {
            dashboard?.timelineEvents
                ?.flatMap { listOfNotNull(it.phoneNumber.takeIf { p -> p.isNotBlank() }, it.otherParty?.takeIf { p -> p.isNotBlank() }) }
                ?.distinct()
                ?.take(12)
                .orEmpty()
        }
        TowerFilterDialog(
            initial = filter,
            availablePhones = availablePhones,
            onDismiss = { showFilterDialog = false },
            onApply = { updated ->
                onFilterChange(updated)
                showFilterDialog = false
            }
        )
    }

    if (showImportDialog) {
        TowerDbImportDialog(
            referenceCount = towerReferenceCount,
            dataSources = towerDataSources,
            importHistory = towerImportHistory,
            onDismiss = { showImportDialog = false },
            onPickFile = { uri, sourceName, verified ->
                onImportTowerFile(uri, sourceName, verified)
            },
            onExportCsv = onExportTowerDbCsv
        )
    }

    if (isFullScreenMap && dashboard != null) {
        Dialog(
            onDismissRequest = { isFullScreenMap = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Full-screen top bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeepGreen)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tower Map • ${dashboard.mappedTowers.size} towers",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = mapStyle == MapViewStyle.SATELLITE,
                                onClick = {
                                    mapStyle = if (mapStyle == MapViewStyle.STANDARD) MapViewStyle.SATELLITE else MapViewStyle.STANDARD
                                },
                                label = { Text(mapStyle.label) }
                            )
                            IconButton(onClick = { isFullScreenMap = false }) {
                                Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Full Screen", tint = Color.White)
                            }
                        }
                    }

                    // Full-screen interactive map canvas
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp)) {
                        if (dashboard.mappedTowers.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Tower Location Not Available", style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            InteractiveOfflineTowerMap(
                                towers = dashboard.mappedTowers,
                                selectedKey = selectedTower?.compositeKey,
                                satellite = mapStyle == MapViewStyle.SATELLITE,
                                mapHeight = 520.dp,
                                fillMaxSize = true,
                                onSelectTower = { selectedTowerKey = it }
                            )
                        }
                    }

                    // Pinned bottom information panel for selected tower
                    selectedTower?.let { t ->
                        Surface(
                            tonalElevation = 6.dp,
                            shadowElevation = 8.dp,
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Cell ${t.cellId} • ${t.operatorName ?: "Unknown"}", style = MaterialTheme.typography.titleMedium, color = DeepGreen)
                                    val statusColor = if (t.verificationStatus == TowerVerificationStatus.VERIFIED) QualityGood else QualityWarn
                                    Text(t.verificationStatus.name, style = MaterialTheme.typography.labelMedium, color = statusColor, fontWeight = FontWeight.Bold)
                                }
                                Text("MCC/MNC: ${t.mcc ?: "-"}/${t.mnc ?: "-"} • LAC: ${t.lac ?: "-"} • TAC: ${t.tac ?: "-"} • ${t.networkTechnology ?: "-"}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                Text("Coords: ${t.locationLabel}", style = MaterialTheme.typography.bodySmall, color = NavyPrimary, fontWeight = FontWeight.Medium)
                                Text("Records: ${t.totalRecords} • In: ${t.incomingCalls} • Out: ${t.outgoingCalls} • Dur: ${t.totalDurationSeconds}s", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text("Activity: ${t.firstActivity?.let { dtFmt.format(Date(it)) } ?: "-"} → ${t.lastActivity?.let { dtFmt.format(Date(it)) } ?: "-"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TowerKpi(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InteractiveOfflineTowerMap(
    towers: List<MappedTowerInfo>,
    selectedKey: String?,
    satellite: Boolean,
    mapHeight: Dp = 210.dp,
    fillMaxSize: Boolean = false,
    onSelectTower: (String) -> Unit = {}
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val textMeasurer = rememberTextMeasurer()

    val minLat = towers.minOf { it.latitude!! }
    val maxLat = towers.maxOf { it.latitude!! }
    val minLon = towers.minOf { it.longitude!! }
    val maxLon = towers.maxOf { it.longitude!! }
    val latSpan = (maxLat - minLat).takeIf { it > 0.0005 } ?: 0.02
    val lonSpan = (maxLon - minLon).takeIf { it > 0.0005 } ?: 0.02
    val bgColor = if (satellite) Color(0xFF0D2B22) else Color(0xFFEAF7F0)
    val gridColor = if (satellite) Color.White.copy(alpha = 0.08f) else Color(0xFF047857).copy(alpha = 0.12f)
    val labelColor = if (satellite) Color.White else DeepGreen

    val boxModifier = if (fillMaxSize) {
        Modifier.fillMaxSize()
    } else {
        Modifier.fillMaxWidth().height(mapHeight)
    }

    Box(modifier = boxModifier.clip(RoundedCornerShape(14.dp)).background(bgColor)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(towers, scale, offsetX, offsetY) {
                    detectTapGestures { tap ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val pad = 42f
                        val hit = towers.minByOrNull { t ->
                            val nx = (t.longitude!! - minLon) / lonSpan
                            val ny = 1.0 - (t.latitude!! - minLat) / latSpan
                            val cx = w / 2f + ((pad + nx * (w - pad * 2)).toFloat() - w / 2f) * scale + offsetX
                            val cy = h / 2f + ((pad + ny * (h - pad * 2)).toFloat() - h / 2f) * scale + offsetY
                            hypot(tap.x - cx, tap.y - cy)
                        }
                        if (hit != null) {
                            val nx = (hit.longitude!! - minLon) / lonSpan
                            val ny = 1.0 - (hit.latitude!! - minLat) / latSpan
                            val cx = w / 2f + ((pad + nx * (w - pad * 2)).toFloat() - w / 2f) * scale + offsetX
                            val cy = h / 2f + ((pad + ny * (h - pad * 2)).toFloat() - h / 2f) * scale + offsetY
                            if (hypot(tap.x - cx, tap.y - cy) <= 56f) {
                                onSelectTower(hit.compositeKey)
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(0.8f, 5.0f)
                        offsetX += pan.x
                        offsetY += pan.y
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            for (i in 1..4) {
                drawLine(gridColor, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, h * i / 5f), Offset(w, h * i / 5f), strokeWidth = 1f)
            }
            val pad = 42f
            val points = towers.map { t ->
                val nx = (t.longitude!! - minLon) / lonSpan
                val ny = 1.0 - (t.latitude!! - minLat) / latSpan
                val cx = w / 2f + ((pad + nx * (w - pad * 2)).toFloat() - w / 2f) * scale + offsetX
                val cy = h / 2f + ((pad + ny * (h - pad * 2)).toFloat() - h / 2f) * scale + offsetY
                Triple(t, cx, cy)
            }

            // Screen-space clustering when zoomed out to prevent marker congestion
            val clusterThreshold = if (scale < 1.8f) 46f else 0f
            val visited = BooleanArray(points.size)
            for (i in points.indices) {
                if (visited[i]) continue
                visited[i] = true
                val cluster = mutableListOf(points[i])
                if (clusterThreshold > 0f) {
                    for (j in i + 1 until points.size) {
                        if (visited[j]) continue
                        if (hypot(points[i].second - points[j].second, points[i].third - points[j].third) <= clusterThreshold) {
                            visited[j] = true
                            cluster.add(points[j])
                        }
                    }
                }
                val avgX = cluster.map { it.second }.average().toFloat()
                val avgY = cluster.map { it.third }.average().toFloat()
                if (cluster.size > 1) {
                    val hasSelected = cluster.any { it.first.compositeKey == selectedKey }
                    val r = (18f + cluster.size * 2f).coerceAtMost(30f)
                    val cColor = if (hasSelected) Color(0xFF065F46) else Color(0xFF047857)
                    drawCircle(color = cColor.copy(alpha = 0.25f), radius = r + 8f, center = Offset(avgX, avgY))
                    drawCircle(color = cColor, radius = r, center = Offset(avgX, avgY))
                    val txt = textMeasurer.measure("${cluster.size}", TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                    drawText(txt, topLeft = Offset(avgX - txt.size.width / 2f, avgY - txt.size.height / 2f))
                } else {
                    val t = cluster.first().first
                    val isSel = t.compositeKey == selectedKey
                    val markerColor = if (t.verificationStatus == TowerVerificationStatus.VERIFIED) Color(0xFF047857) else Color(0xFFD97706)
                    val baseR = (8f + t.totalRecords.coerceAtMost(10)).coerceAtMost(18f)
                    // Approximate sector coverage halo (NOT exact GPS!)
                    drawCircle(color = markerColor.copy(alpha = if (isSel) 0.35f else 0.18f), radius = baseR * 1.9f, center = Offset(avgX, avgY))
                    drawCircle(color = markerColor, radius = if (isSel) baseR + 2f else baseR * 0.72f, center = Offset(avgX, avgY))
                    drawCircle(color = Color.White, radius = baseR * 0.28f, center = Offset(avgX, avgY))
                    if (isSel || scale >= 1.5f || towers.size <= 8) {
                        val lbl = textMeasurer.measure(t.cellId, TextStyle(color = labelColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold))
                        drawText(lbl, topLeft = Offset(avgX - lbl.size.width / 2f, avgY + baseR + 4f))
                    }
                }
            }
        }

        // Accessible Zoom +/- & Reset overlay controls
        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(shape = RoundedCornerShape(10.dp), tonalElevation = 4.dp, shadowElevation = 4.dp) {
                Column {
                    IconButton(onClick = { scale = (scale * 1.25f).coerceAtMost(5.0f) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { scale = (scale / 1.25f).coerceAtLeast(0.8f) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { scale = 1f; offsetX = 0f; offsetY = 0f }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Reset View", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TowerFilterDialog(
    initial: TowerFilterState,
    availablePhones: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onApply: (TowerFilterState) -> Unit
) {
    var phone by remember { mutableStateOf(initial.phoneNumber) }
    var op by remember { mutableStateOf(initial.operator) }
    var mcc by remember { mutableStateOf(initial.mcc) }
    var mnc by remember { mutableStateOf(initial.mnc) }
    var lac by remember { mutableStateOf(initial.lac) }
    var tac by remember { mutableStateOf(initial.tac) }
    var cell by remember { mutableStateOf(initial.cellId) }
    var tech by remember { mutableStateOf(initial.technology) }
    var verStatus by remember { mutableStateOf(initial.verificationStatus) }
    var dateFrom by remember { mutableStateOf(initial.dateFrom) }
    var dateTo by remember { mutableStateOf(initial.dateTo) }
    var inc by remember { mutableStateOf(initial.includeIncoming) }
    var out by remember { mutableStateOf(initial.includeOutgoing) }
    var sms by remember { mutableStateOf(initial.includeSms) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Phone & Tower Map Filters") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { OutlinedTextField(phone, { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                if (availablePhones.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(availablePhones) { num ->
                                FilterChip(
                                    selected = phone == num,
                                    onClick = { phone = if (phone == num) "" else num },
                                    label = { Text(num, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
                item { OutlinedTextField(op, { op = it }, label = { Text("Operator") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(mcc, { mcc = it }, label = { Text("MCC") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(mnc, { mnc = it }, label = { Text("MNC") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(lac, { lac = it }, label = { Text("LAC") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(tac, { tac = it }, label = { Text("TAC") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                item { OutlinedTextField(cell, { cell = it }, label = { Text("Cell ID") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item {
                    Text("Network Technology", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("" to "All", "2G" to "2G", "3G" to "3G", "4G" to "4G", "5G" to "5G")) { (valCode, lbl) ->
                            FilterChip(
                                selected = tech.equals(valCode, true),
                                onClick = { tech = valCode },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                item {
                    Text("Tower Verification Status", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(
                            listOf(
                                "" to "All",
                                "VERIFIED" to "Verified",
                                "UNVERIFIED" to "Unverified",
                                "UNAVAILABLE" to "Unavailable"
                            )
                        ) { (valCode, lbl) ->
                            FilterChip(
                                selected = verStatus.equals(valCode, true),
                                onClick = { verStatus = valCode },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(dateFrom, { dateFrom = it }, label = { Text("From yyyy-MM-dd") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(dateTo, { dateTo = it }, label = { Text("To yyyy-MM-dd") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(inc, { inc = it }); Text("In", style = MaterialTheme.typography.bodySmall)
                        Checkbox(out, { out = it }); Text("Out", style = MaterialTheme.typography.bodySmall)
                        Checkbox(sms, { sms = it }); Text("SMS", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onApply(
                    initial.copy(
                        phoneNumber = phone,
                        operator = op,
                        mcc = mcc,
                        mnc = mnc,
                        lac = lac,
                        tac = tac,
                        cellId = cell,
                        technology = tech,
                        verificationStatus = verStatus,
                        dateFrom = dateFrom,
                        dateTo = dateTo,
                        includeIncoming = inc,
                        includeOutgoing = out,
                        includeSms = sms
                    )
                )
            }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = { onApply(TowerFilterState()) }) { Text("Reset") }
        }
    )
}

@Composable
private fun TowerDbImportDialog(
    referenceCount: Int,
    dataSources: List<com.cdr.analyzer.data.local.entity.TowerDataSourceEntity>,
    importHistory: List<com.cdr.analyzer.data.local.entity.TowerImportHistoryEntity>,
    onDismiss: () -> Unit,
    onPickFile: (Uri, String, Boolean) -> Unit,
    onExportCsv: () -> Unit
) {
    var sourceName by remember { mutableStateOf("Authorized Tower Dataset") }
    var verified by remember { mutableStateOf(false) }
    val dtFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPickFile(uri, sourceName.ifBlank { "Tower Import" }, verified)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DeepGreen)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Tower Database Management", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text("Authorized reference import, export & audit history", style = MaterialTheme.typography.bodySmall, color = MintContainer)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White)
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // KPI Row
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TowerKpi("Towers", "$referenceCount", NavyPrimary, Modifier.weight(1f))
                            TowerKpi("Sources", "${dataSources.size}", QualityGood, Modifier.weight(1f))
                            TowerKpi("Imports", "${importHistory.size}", DeepGreen, Modifier.weight(1f))
                        }
                    }

                    // Import Card
                    item {
                        ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Import Tower Reference (CSV / Excel)", style = MaterialTheme.typography.titleMedium, color = DeepGreen)
                                Text(
                                    "Validates Cell ID, MCC/MNC, LAC/TAC, coordinates, detects duplicates, and updates existing entries.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = sourceName,
                                    onValueChange = { sourceName = it },
                                    label = { Text("Data Source Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(verified, { verified = it })
                                    Text("Authorized & Verified Source", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    "⚠ Verified coordinates are never overwritten automatically by unverified imports.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = QualityWarn
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            picker.launch(
                                                arrayOf(
                                                    "text/*",
                                                    "text/csv",
                                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                    "*/*"
                                                )
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Import File")
                                    }
                                    OutlinedButton(
                                        onClick = onExportCsv,
                                        enabled = referenceCount > 0,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export CSV")
                                    }
                                }
                            }
                        }
                    }

                    // Data Sources
                    if (dataSources.isNotEmpty()) {
                        item { Text("Registered Data Sources", style = MaterialTheme.typography.titleMedium) }
                        items(dataSources) { src ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(src.sourceName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${src.providerType} • ${dtFmt.format(Date(src.createdAt))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        if (src.isVerifiedSource) "VERIFIED" else "UNVERIFIED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (src.isVerifiedSource) QualityGood else QualityWarn,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Import / Update History
                    item { Text("Import & Update History", style = MaterialTheme.typography.titleMedium) }
                    if (importHistory.isEmpty()) {
                        item {
                            Text(
                                "No tower reference files imported yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(importHistory) { h ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(h.fileName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        Text(dtFmt.format(Date(h.importedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("Source: ${h.sourceName} • Rows: ${h.totalRows}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "+${h.insertedCount} added • ~${h.updatedCount} updated • ${h.skippedVerifiedOverwriteCount} verified protected • ${h.duplicateCount} dup • ${h.invalidCount} invalid",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
