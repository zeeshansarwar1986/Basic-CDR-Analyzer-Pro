package com.cdr.analyzer.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cdr.analyzer.data.model.AnomalySeverity
import com.cdr.analyzer.data.model.InvestigationSummary
import com.cdr.analyzer.data.model.NetworkGraphReport
import com.cdr.analyzer.data.model.TowerUsage
import com.cdr.analyzer.ui.theme.BrightEmerald
import com.cdr.analyzer.ui.theme.DeepGreen
import com.cdr.analyzer.ui.theme.MintContainer
import com.cdr.analyzer.ui.theme.NavyPrimary
import com.cdr.analyzer.ui.theme.QualityBad
import com.cdr.analyzer.ui.theme.QualityWarn
import com.cdr.analyzer.ui.theme.TealAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class InvModule(val title: String) {
    CALL("Call"),
    CONTACTS("Contacts"),
    TIMELINE("Timeline"),
    DEVICES("Device/SIM"),
    NETWORK("Tower"),
    GRAPH("Graph & Anomalies")
}

@Composable
fun InvestigationScreen(
    summary: InvestigationSummary?,
    analystFindings: String,
    onAnalystFindingsChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit
) {
    var activeModule by remember { mutableStateOf(InvModule.CALL) }
    var topLimit by remember { mutableIntStateOf(10) }
    var timelinePeriod by remember { mutableStateOf("DAILY") }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        Text("Investigation Intelligence", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text(
                            text = if (summary != null) "${summary.totalRecords} records analyzed across 6 modules" else "Import CDR files to start analysis",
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

        // Module switcher chips (6 recommended modules)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(InvModule.entries) { m ->
                    FilterChip(
                        selected = activeModule == m,
                        onClick = { activeModule = m },
                        label = { Text(m.title, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }

        if (summary == null || summary.totalRecords == 0) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("No Investigation Data Yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("Import one or more CSV or Excel (.xlsx) CDR files to activate all 6 investigation intelligence modules.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            return@LazyColumn
        }

        when (activeModule) {
            InvModule.CALL -> {
                val c = summary.call
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InvKpi("Incoming", "${c.incomingCalls}", Modifier.weight(1f))
                        InvKpi("Outgoing", "${c.outgoingCalls}", Modifier.weight(1f))
                        InvKpi("Missed", "${c.missedCalls}", Modifier.weight(1f))
                        InvKpi("Answered", "${c.answeredCalls}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InvKpi("SMS", "${c.smsCount}", Modifier.weight(1f))
                        InvKpi("Data", "${c.dataCount}", Modifier.weight(1f))
                        InvKpi("Total Dur", "${c.totalDurationSeconds}s", Modifier.weight(1f))
                        InvKpi("Avg Dur", "${c.averageDurationSeconds}s", Modifier.weight(1f))
                    }
                }
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Call Highlights", style = MaterialTheme.typography.titleMedium)
                            Text("First Call: ${c.firstCall?.timestamp?.let { dateFmt.format(Date(it)) } ?: "N/A"}", style = MaterialTheme.typography.bodySmall)
                            Text("Last Call: ${c.lastCall?.timestamp?.let { dateFmt.format(Date(it)) } ?: "N/A"}", style = MaterialTheme.typography.bodySmall)
                            Text("Longest Call: ${c.longestCall?.durationSeconds ?: 0}s (${c.longestCall?.callingNumber ?: "N/A"} → ${c.longestCall?.calledNumber ?: "N/A"})", style = MaterialTheme.typography.bodySmall)
                            Text("Shortest Answered: ${c.shortestAnsweredCall?.durationSeconds ?: 0}s", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (c.repeatedPairs.isNotEmpty()) {
                    item { Text("Repeated Call Pairs", style = MaterialTheme.typography.titleMedium) }
                    items(c.repeatedPairs.take(15)) { p ->
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${p.callingNumber} → ${p.calledNumber}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                Text("${p.count}x • ${p.totalDurationSeconds}s", style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
                            }
                        }
                    }
                }
            }

            InvModule.CONTACTS -> {
                val ct = summary.contacts
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InvKpi("Unique", "${ct.totalUniqueContacts}", Modifier.weight(1f))
                        InvKpi("Common", "${ct.commonContactsCount}", Modifier.weight(1f))
                        InvKpi("New", "${ct.newContacts.size}", Modifier.weight(1f))
                        InvKpi("Dormant", "${ct.dormantContacts.size}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 50).forEach { limit ->
                            FilterChip(selected = topLimit == limit, onClick = { topLimit = limit }, label = { Text("Top $limit") })
                        }
                    }
                }
                items(ct.topContacts.take(topLimit)) { s ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.phoneNumber, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                Text("In: ${s.incomingCalls} • Out: ${s.outgoingCalls} • Files: ${s.fileCount}" +
                                    (if (s.isNewRecent) " • NEW" else "") +
                                    (if (s.isDormant) " • DORMANT" else "") +
                                    (if (s.hasFrequencySpike) " • SPIKE" else ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${s.totalCalls} calls", style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
                                Text("${s.totalDurationSeconds}s", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            InvModule.TIMELINE -> {
                val tl = summary.timeline
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InvKpi("Day", "${tl.dayActivityCount}", Modifier.weight(1f))
                        InvKpi("Night", "${tl.nightActivityCount}", Modifier.weight(1f))
                        InvKpi("Night %", "${tl.nightActivityPercent}%", Modifier.weight(1f))
                        InvKpi("Gaps", "${tl.longestSilenceGaps.size}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(tl.timingShiftSummary, style = MaterialTheme.typography.bodySmall, color = NavyPrimary)
                }
                item {
                    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("24-Hour Activity Distribution", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            HourlyHistogram(tl.hourlyCounts)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("DAILY", "WEEKLY", "MONTHLY").forEach { p ->
                            FilterChip(selected = timelinePeriod == p, onClick = { timelinePeriod = p }, label = { Text(p) })
                        }
                    }
                }
                val buckets = when (timelinePeriod) {
                    "WEEKLY" -> tl.weekly
                    "MONTHLY" -> tl.monthly
                    else -> tl.daily
                }
                items(buckets.takeLast(15)) { b ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(b.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("${b.count} events • ${b.durationSeconds}s", style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
                        }
                    }
                }
                if (tl.longestSilenceGaps.isNotEmpty()) {
                    item { Text("Longest Silence Gaps", style = MaterialTheme.typography.titleMedium) }
                    items(tl.longestSilenceGaps.take(5)) { g ->
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Text(
                                "${g.gapHours}h gap: ${dateFmt.format(Date(g.startTimestamp))} → ${dateFmt.format(Date(g.endTimestamp))}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            InvModule.DEVICES -> {
                val dv = summary.devices
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InvKpi("IMEIs", "${dv.imeiList.size}", Modifier.weight(1f))
                        InvKpi("IMSIs", "${dv.imsiList.size}", Modifier.weight(1f))
                        InvKpi("Multi-SIM", "${dv.imeisWithMultipleImsis.size}", Modifier.weight(1f))
                        InvKpi("Changes", "${dv.changeHistory.size}", Modifier.weight(1f))
                    }
                }
                item { Text("IMEI Usage & Linked IMSIs", style = MaterialTheme.typography.titleMedium) }
                items(dv.imeiList.take(20)) { link ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("IMEI: ${link.identifier} (${link.usageCount}x)", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Text("Linked IMSIs: ${link.linkedValues.joinToString(", ").ifEmpty { "None" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (dv.changeHistory.isNotEmpty()) {
                    item { Text("Device / SIM Change History", style = MaterialTheme.typography.titleMedium) }
                    items(dv.changeHistory.take(15)) { ch ->
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${ch.changeType} • ${dateFmt.format(Date(ch.timestamp))}", style = MaterialTheme.typography.labelMedium, color = QualityWarn)
                                Text("${ch.previousValue} → ${ch.newValue} (${ch.sourceFile} #${ch.rowNumber})", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            InvModule.NETWORK -> {
                val net = summary.network
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))) {
                        Text(
                            "⚠ ${net.disclaimer}",
                            style = MaterialTheme.typography.bodySmall,
                            color = QualityWarn,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InvKpi("Cells", "${net.uniqueCellCount}", Modifier.weight(1f))
                        InvKpi("LACs", "${net.uniqueLacCount}", Modifier.weight(1f))
                        InvKpi("Geo Pts", "${net.geoPointCount}", Modifier.weight(1f))
                        InvKpi("Handoffs", "${net.transitions.size}", Modifier.weight(1f))
                    }
                }
                if (net.geoPointCount >= 2) {
                    item {
                        ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(14.dp)) {
                                Text("Approximate Tower Sector Plot (Offline)", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                TowerSectorPlot(net.towers)
                            }
                        }
                    }
                }
                items(net.towers.take(20)) { t ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Cell: ${t.cellId} • LAC: ${t.lac ?: "N/A"} (${t.usageCount}x)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            t.location?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            if (t.latitude != null && t.longitude != null) {
                                Text("Coords: ${t.latitude}, ${t.longitude}", style = MaterialTheme.typography.bodySmall, color = NavyPrimary)
                            }
                        }
                    }
                }
            }

            InvModule.GRAPH -> {
                val g = summary.graph
                val an = summary.anomalies
                item {
                    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Communication Network Graph", style = MaterialTheme.typography.titleMedium)
                            Text("Central Hub: ${g.centralHubNumber ?: "N/A"} • Nodes: ${g.nodes.size} • Links: ${g.edges.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            NetworkGraphCanvas(g)
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))) {
                        Text("⚠ ${an.disclaimer}", style = MaterialTheme.typography.bodySmall, color = QualityWarn, fontWeight = FontWeight.Medium, modifier = Modifier.padding(12.dp))
                    }
                }
                items(an.items) { a ->
                    val col = when (a.severity) {
                        AnomalySeverity.HIGH -> QualityBad
                        AnomalySeverity.MEDIUM -> QualityWarn
                        AnomalySeverity.INFO -> NavyPrimary
                    }
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("[${a.severity}] ${a.title}", style = MaterialTheme.typography.labelMedium, color = col, fontWeight = FontWeight.Bold)
                            Text(a.description, style = MaterialTheme.typography.bodySmall)
                            a.evidenceRef?.let { Text("Ref: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }

        // Analyst Findings & Investigation Report Export
        item {
            ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Evidence & Investigation Report", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = analystFindings,
                        onValueChange = onAnalystFindingsChange,
                        label = { Text("Analyst Findings / Notes") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onExportPdf, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Description, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("PDF Report")
                        }
                        OutlinedButton(onClick = onExportExcel, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.TableChart, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Excel (.xlsx)")
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun InvKpi(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = NavyPrimary)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HourlyHistogram(counts: List<Int>) {
    val maxVal = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
        val gap = 3f
        val barW = ((size.width - gap * 23) / 24f).coerceAtLeast(3f)
        counts.forEachIndexed { hr, c ->
            val h = (c.toFloat() / maxVal) * (size.height - 6f)
            val color = if (hr >= 22 || hr < 6) DeepGreen else BrightEmerald
            drawRoundRect(
                color = color,
                topLeft = Offset(hr * (barW + gap), size.height - h),
                size = Size(barW, h.coerceAtLeast(2f)),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("00:00", style = MaterialTheme.typography.bodySmall)
        Text("06:00", style = MaterialTheme.typography.bodySmall)
        Text("12:00", style = MaterialTheme.typography.bodySmall)
        Text("18:00", style = MaterialTheme.typography.bodySmall)
        Text("23:00", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TowerSectorPlot(towers: List<TowerUsage>) {
    val geo = towers.filter { it.latitude != null && it.longitude != null }
    if (geo.isEmpty()) return
    val minLat = geo.minOf { it.latitude!! }
    val maxLat = geo.maxOf { it.latitude!! }
    val minLon = geo.minOf { it.longitude!! }
    val maxLon = geo.maxOf { it.longitude!! }
    val latSpan = (maxLat - minLat).takeIf { it > 0.0001 } ?: 0.01
    val lonSpan = (maxLon - minLon).takeIf { it > 0.0001 } ?: 0.01

    Canvas(modifier = Modifier.fillMaxWidth().height(150.dp).background(MintContainer.copy(alpha = 0.35f), RoundedCornerShape(12.dp))) {
        val pad = 22f
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        val pts = geo.map { t ->
            val x = pad + (((t.longitude!! - minLon) / lonSpan) * w).toFloat()
            val y = pad + h - (((t.latitude!! - minLat) / latSpan) * h).toFloat()
            Offset(x, y) to t
        }
        pts.forEach { (pt, t) ->
            val radius = (6f + t.usageCount.coerceAtMost(12)).coerceAtMost(18f)
            drawCircle(color = NavyPrimary.copy(alpha = 0.22f), radius = radius * 1.6f, center = pt)
            drawCircle(color = NavyPrimary, radius = radius * 0.6f, center = pt)
        }
    }
}

@Composable
private fun NetworkGraphCanvas(graph: NetworkGraphReport, sizeByDegree: Boolean = true) {
    val nodes = graph.nodes.take(12)
    if (nodes.isEmpty()) return
    val maxDeg = nodes.maxOf { it.degree }.coerceAtLeast(1)
    Canvas(modifier = Modifier.fillMaxWidth().height(200.dp).background(MintContainer.copy(alpha = 0.25f), RoundedCornerShape(14.dp))) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) * 0.36f
        val pos = HashMap<String, Offset>()
        nodes.forEachIndexed { idx, n ->
            if (idx == 0) {
                pos[n.phoneNumber] = center
            } else {
                val angle = (2.0 * PI * (idx - 1)) / (nodes.size - 1).coerceAtLeast(1)
                pos[n.phoneNumber] = Offset(
                    x = center.x + (radius * cos(angle)).toFloat(),
                    y = center.y + (radius * sin(angle)).toFloat()
                )
            }
        }
        graph.edges.forEach { e ->
            val p1 = pos[e.source] ?: return@forEach
            val p2 = pos[e.target] ?: return@forEach
            drawLine(color = TealAccent.copy(alpha = 0.55f), start = p1, end = p2, strokeWidth = (1.5f + e.weight).coerceAtMost(6f))
        }
        nodes.forEachIndexed { idx, n ->
            val p = pos[n.phoneNumber] ?: return@forEachIndexed
            val nodeColor = if (idx == 0 || n.isHub) DeepGreen else BrightEmerald
            val r = if (sizeByDegree) (8f + (n.degree.toFloat() / maxDeg) * 10f) else if (idx == 0) 13f else 9f
            drawCircle(color = nodeColor, radius = r, center = p)
            drawCircle(color = Color.White, radius = r * 0.36f, center = p)
        }
    }
}
