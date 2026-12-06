package com.jeremysu0818.orbis.ui.charts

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/** One arc of the donut chart. */
data class DonutSegment(
    val fraction: Float,
    val color: Color,
    /** Accessibility label, e.g. "Food & drink: $120.00 (34%)". */
    val description: String,
)

/**
 * Donut chart drawn with plain Canvas (no chart library). Segments are stroked
 * arcs with small gaps; the whole chart exposes a merged accessibility
 * description listing every segment.
 */
@Composable
fun DonutChart(
    segments: List<DonutSegment>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    chartSize: Dp = 180.dp,
    strokeFraction: Float = 0.18f,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    center: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier.size(chartSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics(mergeDescendants = true) {
                    this.contentDescription = contentDescription
                },
        ) {
            val dimension = min(chartSize.toPx(), this.size.minDimension)
            val stroke = dimension * strokeFraction
            val diameter = dimension - stroke
            val topLeft = Offset(
                (this.size.width - diameter) / 2f,
                (this.size.height - diameter) / 2f,
            )
            val arcSize = Size(diameter, diameter)

            // Track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )

            if (segments.isEmpty()) return@Canvas

            val gapDegrees = if (segments.size > 1) 2.5f else 0f
            var start = -90f
            for (segment in segments) {
                val sweep = (segment.fraction * 360f - gapDegrees).coerceAtLeast(0.5f)
                drawArc(
                    color = segment.color,
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt),
                )
                start += segment.fraction * 360f
            }
        }
        center?.invoke()
    }
}

/** One bar of the trend chart. */
data class BarDatum(
    val value: Float,
    val color: Color,
    /** Accessibility label for this bar. */
    val description: String,
)

/**
 * Vertical bar chart drawn with plain Canvas. Bars scale to a "nice" round
 * axis maximum and quiet gridlines carry the labelled amount ticks, so the
 * chart reads like a small almanac plate instead of a bare sparkline.
 */
@Composable
fun BarChart(
    bars: List<BarDatum>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
    barColor: Color = MaterialTheme.colorScheme.primary,
    baselineColor: Color = MaterialTheme.colorScheme.outlineVariant,
    gridColor: Color = MaterialTheme.colorScheme.outlineVariant,
    cornerRadius: Dp = 3.dp,
    /**
     * Axis captions, one per bar (empty strings skip a slot). Drawn in a band
     * under the baseline so sparse series stay readable.
     */
    labels: List<String> = emptyList(),
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** Formats one Y-axis tick (minor currency units) for the active locale. */
    axisValueLabel: (Long) -> String = { it.toString() },
) {
    val density = LocalDensity.current
    val labelBand = with(density) { 18.dp.toPx() }
    val labelSize = with(density) { 10.sp.toPx() }
    val axis = remember(bars) {
        ChartAxis.ticks(bars.maxOfOrNull { it.value.toDouble() } ?: 0.0)
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height + 18.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            },
    ) {
        val baselineY = size.height - labelBand
        val yTickPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            isUnderlineText = false
            color = labelColor.toArgb()
            textSize = labelSize
            textAlign = android.graphics.Paint.Align.RIGHT
        }
        val tickTexts = axis.values.map { axisValueLabel(it.toLong()) }
        // Left gutter sized to the widest tick so labels never sit on bars.
        val yGap = 6.dp.toPx()
        val gutter = if (axis.hasData) {
            tickTexts.maxOf { yTickPaint.measureText(it) } + yGap
        } else {
            0f
        }
        val plotLeft = gutter
        val plotTop = labelSize
        val plotHeight = (baselineY - plotTop).coerceAtLeast(1f)

        // Quiet gridlines at every tick above the baseline.
        if (axis.hasData) {
            axis.values.forEachIndexed { index, tick ->
                if (index == 0) return@forEachIndexed
                val y = baselineY - (tick / axis.max).toFloat() * plotHeight
                drawLine(
                    color = gridColor,
                    start = Offset(plotLeft, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                )
            }
        }

        // Baseline
        drawLine(
            color = baselineColor,
            start = Offset(plotLeft, baselineY),
            end = Offset(size.width, baselineY),
            strokeWidth = 2f,
        )

        val slotWidth = (size.width - plotLeft).coerceAtLeast(1f) /
            bars.size.coerceAtLeast(1)
        val gap = (slotWidth * 0.25f).coerceIn(1f, 8f)
        val barWidth = (slotWidth - gap).coerceAtLeast(1f)
        val radius = cornerRadius.toPx().coerceAtMost(barWidth / 2f)

        for ((index, bar) in bars.withIndex()) {
            val barHeight = if (axis.hasData) {
                (bar.value / axis.max).toFloat() * plotHeight
            } else {
                0f
            }
            val left = plotLeft + index * (barWidth + gap) + gap / 2f
            val top = baselineY - barHeight.coerceAtLeast(if (bar.value > 0) 2f else 0f)
            if (bar.value > 0) {
                drawRoundRect(
                    color = bar.color,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight.coerceAtLeast(2f)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                )
            } else {
                // Zero-value marker dot on the baseline.
                drawCircle(
                    color = baselineColor,
                    radius = 1.5f,
                    center = Offset(left + barWidth / 2f, baselineY - 1.5f),
                )
            }
        }

        // Y-axis ticks, vertically centred on their gridline.
        if (axis.hasData) {
            val metrics = yTickPaint.fontMetrics
            tickTexts.forEachIndexed { index, text ->
                val tick = axis.values[index]
                val y = baselineY - (tick / axis.max).toFloat() * plotHeight
                drawContext.canvas.nativeCanvas.drawText(
                    text,
                    plotLeft - yGap,
                    y - (metrics.ascent + metrics.descent) / 2f,
                    yTickPaint,
                )
            }
        }

        if (labels.size == bars.size && labels.any { it.isNotEmpty() }) {
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                isUnderlineText = false
                color = labelColor.toArgb()
                textSize = labelSize
                textAlign = android.graphics.Paint.Align.CENTER
            }
            labels.forEachIndexed { index, text ->
                if (text.isEmpty()) return@forEachIndexed
                val center = plotLeft + index * (barWidth + gap) + gap / 2f + barWidth / 2f
                drawContext.canvas.nativeCanvas.drawText(text, center, baselineY + labelSize, paint)
            }
        }
    }
}

/** Legend row used next to the donut chart. */
@Composable
fun ChartLegendRow(
    color: Color,
    label: String,
    value: String,
    trailing: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(12.dp)
                .background(color, RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (trailing != null) {
                androidx.compose.material3.Text(
                    text = trailing,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        androidx.compose.material3.Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Simple labeled statistic row (e.g. average daily expense). */
@Composable
fun StatLine(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        androidx.compose.material3.Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.material3.Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}