package com.cdr.analyzer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cdr.analyzer.data.model.SourceFileStats
import com.cdr.analyzer.data.model.TimelineBucket
import com.cdr.analyzer.ui.theme.NavyPrimary
import com.cdr.analyzer.ui.theme.QualityBad
import com.cdr.analyzer.ui.theme.QualityGood
import com.cdr.analyzer.ui.theme.QualityWarn
import com.cdr.analyzer.ui.theme.TealAccent

fun qualityColor(score: Double): Color = when {
    score >= 85.0 -> QualityGood
    score >= 65.0 -> QualityWarn
    else -> QualityBad
}

@Composable
fun QualityGauge(
    score: Double,
    size: Dp = 96.dp,
    strokeWidth: Dp = 10.dp,
    label: String = "Quality"
) {
    val activeColor = qualityColor(score)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val sweep = ((score.coerceIn(0.0, 100.0) / 100.0) * 360.0).toFloat()

    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "%.0f".format(score),
                style = MaterialTheme.typography.titleLarge,
                color = activeColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun FileComparisonBarChart(
    sourceStats: List<SourceFileStats>,
    modifier: Modifier = Modifier
) {
    if (sourceStats.isEmpty()) return
    val maxRecords = sourceStats.maxOf { it.totalRecords }.coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(color = NavyPrimary, text = "Incoming")
            LegendDot(color = TealAccent, text = "Outgoing")
            LegendDot(color = QualityWarn, text = "SMS / Other")
        }
        sourceStats.forEach { stat ->
            val inRatio = stat.incomingCount.toFloat() / maxRecords
            val outRatio = stat.outgoingCount.toFloat() / maxRecords
            val otherRatio = (stat.smsCount + stat.otherCount).toFloat() / maxRecords

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stat.fileName,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${stat.totalRecords} recs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                ) {
                    val corner = CornerRadius(6f, 6f)
                    drawRoundRect(color = trackColor, size = size, cornerRadius = corner)
                    var startX = 0f
                    val inW = size.width * inRatio
                    val outW = size.width * outRatio
                    val otherW = size.width * otherRatio
                    if (inW > 0f) {
                        drawRoundRect(
                            color = NavyPrimary,
                            topLeft = Offset(startX, 0f),
                            size = Size(inW, size.height),
                            cornerRadius = corner
                        )
                        startX += inW
                    }
                    if (outW > 0f) {
                        drawRoundRect(
                            color = TealAccent,
                            topLeft = Offset(startX, 0f),
                            size = Size(outW, size.height),
                            cornerRadius = corner
                        )
                        startX += outW
                    }
                    if (otherW > 0f) {
                        drawRoundRect(
                            color = QualityWarn,
                            topLeft = Offset(startX, 0f),
                            size = Size(otherW, size.height),
                            cornerRadius = corner
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineActivityChart(
    buckets: List<TimelineBucket>,
    modifier: Modifier = Modifier
) {
    val recent = buckets.takeLast(14)
    if (recent.isEmpty()) return
    val maxCount = recent.maxOf { it.totalCount }.coerceAtLeast(1)
    val barColor = NavyPrimary

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val count = recent.size
            val gap = 8f
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(6f)
            recent.forEachIndexed { idx, bucket ->
                val h = (bucket.totalCount.toFloat() / maxCount) * (size.height - 8f)
                val x = idx * (barWidth + gap)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barWidth, h.coerceAtLeast(3f)),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = recent.first().dayLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Peak: $maxCount/day",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = recent.last().dayLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(8.dp)) { drawCircle(color = color) }
        Spacer(Modifier.width(4.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall)
    }
}
