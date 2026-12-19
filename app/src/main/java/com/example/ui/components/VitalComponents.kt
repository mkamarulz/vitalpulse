package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BloodPressureReading
import com.example.data.model.BmiCategory
import com.example.data.model.BpCategory
import com.example.data.model.HealthMetrics
import com.example.ui.theme.AmberCaution
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldHealthy
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoTertiary
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCoralContainer
import com.example.ui.theme.OnEmeraldContainer
import com.example.ui.theme.OnIndigoContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatShortDateTime(millis: Long): String {
    if (millis <= 0L) return "—"
    return SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(millis))
}

fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return "—"
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
}

fun formatTimeOnly(millis: Long): String {
    if (millis <= 0L) return "—"
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}

fun formatCountdown(targetMillis: Long): String {
    val diff = targetMillis - System.currentTimeMillis()
    if (diff <= 0L) return "Due now"
    val mins = diff / 60_000L
    val hours = mins / 60L
    val days = hours / 24L
    return when {
        days >= 2 -> "In $days days"
        days == 1L -> "Tomorrow"
        hours >= 1 -> "In ${hours}h ${mins % 60}m"
        else -> "In ${mins.coerceAtLeast(1)}m"
    }
}

fun bpStatusColors(category: BpCategory): Triple<Color, Color, Color> = when (category) {
    BpCategory.NORMAL -> Triple(EmeraldContainer, OnEmeraldContainer, EmeraldHealthy)
    BpCategory.ELEVATED -> Triple(AmberContainer, OnAmberContainer, AmberCaution)
    BpCategory.STAGE_1 -> Triple(AmberContainer, OnAmberContainer, AmberCaution)
    BpCategory.STAGE_2 -> Triple(CoralContainer, OnCoralContainer, CoralHeart)
    BpCategory.CRISIS -> Triple(CoralContainer, OnCoralContainer, CoralHeart)
}

fun bmiStatusColors(category: BmiCategory): Triple<Color, Color, Color> = when (category) {
    BmiCategory.UNDERWEIGHT -> Triple(IndigoContainer, OnIndigoContainer, IndigoTertiary)
    BmiCategory.NORMAL -> Triple(EmeraldContainer, OnEmeraldContainer, EmeraldHealthy)
    BmiCategory.OVERWEIGHT -> Triple(AmberContainer, OnAmberContainer, AmberCaution)
    BmiCategory.OBESE -> Triple(CoralContainer, OnCoralContainer, CoralHeart)
}

@Composable
fun StatusBadge(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = containerColor,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun LoadingStateBox(message: String = "Syncing health records...") {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ErrorStateBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun BmiGaugeArc(
    bmi: Double,
    modifier: Modifier = Modifier,
) {
    val category = HealthMetrics.bmiCategory(bmi)
    val (_, _, accentColor) = bmiStatusColors(category)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    // Map BMI 14..38 onto 0..1
    val fraction = ((bmi.toFloat() - 14f) / 24f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(160.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(
            modifier = Modifier
                .size(220.dp)
                .padding(top = 12.dp),
        ) {
            val strokeWidth = 18.dp.toPx()
            val arcDiameter = size.width - strokeWidth
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            val arcSize = Size(arcDiameter, arcDiameter)

            // Segmented clinical reference track (180 degrees)
            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            drawArc(
                color = IndigoTertiary.copy(alpha = 0.45f),
                startAngle = 180f,
                sweepAngle = 33.75f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
            )
            drawArc(
                color = EmeraldHealthy.copy(alpha = 0.65f),
                startAngle = 213.75f,
                sweepAngle = 48.75f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
            )
            drawArc(
                color = AmberCaution.copy(alpha = 0.65f),
                startAngle = 262.5f,
                sweepAngle = 37.5f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
            )
            drawArc(
                color = CoralHeart.copy(alpha = 0.65f),
                startAngle = 300f,
                sweepAngle = 60f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Indicator dot along arc
            val angleRad = Math.toRadians((180f + fraction * 180f).toDouble())
            val radius = arcDiameter / 2f
            val cx = size.width / 2f
            val cy = size.width / 2f
            val dotX = cx + (radius * kotlin.math.cos(angleRad)).toFloat()
            val dotY = cy + (radius * kotlin.math.sin(angleRad)).toFloat()

            drawCircle(
                color = Color.White,
                radius = 12.dp.toPx(),
                center = Offset(dotX, dotY),
            )
            drawCircle(
                color = accentColor,
                radius = 8.dp.toPx(),
                center = Offset(dotX, dotY),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 18.dp),
        ) {
            Text(
                text = if (bmi > 0.0) String.format(Locale.getDefault(), "%.1f", bmi) else "—",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "BMI kg/m²",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun BloodPressureTrendChart(
    readings: List<BloodPressureReading>,
    modifier: Modifier = Modifier,
) {
    val chronological = readings.sortedBy { it.recordedAtMillis }.takeLast(10)
    if (chronological.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(100.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Log at least 2 readings to see your systolic & diastolic trend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val sysColor = CoralHeart
    val diaColor = IndigoTertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            val minVal = (chronological.minOf { it.diastolic } - 10).coerceAtLeast(30).toFloat()
            val maxVal = (chronological.maxOf { it.systolic } + 10).coerceAtMost(240).toFloat()
            val range = (maxVal - minVal).coerceAtLeast(20f)
            val stepX = size.width / (chronological.size - 1).coerceAtLeast(1)

            // Reference horizontal lines
            repeat(3) { i ->
                val y = size.height * (i / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val sysPath = Path()
            val diaPath = Path()

            chronological.forEachIndexed { idx, r ->
                val x = idx * stepX
                val sysY = size.height - ((r.systolic - minVal) / range) * size.height
                val diaY = size.height - ((r.diastolic - minVal) / range) * size.height
                if (idx == 0) {
                    sysPath.moveTo(x, sysY)
                    diaPath.moveTo(x, diaY)
                } else {
                    sysPath.lineTo(x, sysY)
                    diaPath.lineTo(x, diaY)
                }
            }

            drawPath(
                path = sysPath,
                color = sysColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = diaPath,
                color = diaColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            chronological.forEachIndexed { idx, r ->
                val x = idx * stepX
                val sysY = size.height - ((r.systolic - minVal) / range) * size.height
                val diaY = size.height - ((r.diastolic - minVal) / range) * size.height
                drawCircle(color = sysColor, radius = 4.dp.toPx(), center = Offset(x, sysY))
                drawCircle(color = diaColor, radius = 4.dp.toPx(), center = Offset(x, diaY))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LegendDot(sysColor, "Systolic (mmHg)")
            LegendDot(diaColor, "Diastolic (mmHg)")
        }
    }
}

@Composable
fun HeartRateWaveChart(
    samples: List<Int>,
    modifier: Modifier = Modifier,
) {
    val lineColor = CoralHeart
    val fillTop = CoralHeart.copy(alpha = 0.25f)
    val fillBottom = Color.Transparent

    if (samples.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(84.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Waiting for live smartwatch BPM samples...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .padding(vertical = 6.dp),
    ) {
        val minBpm = (samples.minOrNull() ?: 50) - 8
        val maxBpm = (samples.maxOrNull() ?: 120) + 8
        val range = (maxBpm - minBpm).coerceAtLeast(15).toFloat()
        val stepX = size.width / (samples.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        samples.forEachIndexed { idx, bpm ->
            val x = idx * stepX
            val y = size.height - ((bpm - minBpm) / range) * size.height
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(fillTop, fillBottom)),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
