package com.drop.expenses.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

data class Column(val label: String, val amountMinor: Long)

/** Rounds up to a tidy top for the axis: 1, 2, 4, 5 or 10 times a power of ten. */
fun axisTop(maxMinor: Long): Long {
    if (maxMinor <= 100) return 100
    val power = 10.0.pow(ceil(log10(maxMinor.toDouble())) - 1)
    return listOf(1, 2, 4, 5, 10).map { (it * power).toLong() }.first { it >= maxMinor }
}

@Composable
fun ColumnChart(
    columns: List<Column>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    axisLabel: (Long) -> String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val baseline = MaterialTheme.colorScheme.outline
    val colors = LocalExtras.current
    val top = axisTop(columns.maxOfOrNull { it.amountMinor } ?: 0)
    val ticks = listOf(top, top / 2).map { it to measurer.measure(axisLabel(it), style) }
    val gutter = ticks.maxOf { it.second.size.width }
    val select by rememberUpdatedState(onSelect)

    Canvas(
        modifier.fillMaxWidth().height(180.dp)
            .semantics { contentDescription = description }
            .pointerInput(columns.size, gutter) {
                val left = gutter + 8.dp.toPx()
                detectTapGestures { tap ->
                    val slot = (size.width - left) / columns.size
                    if (tap.x >= left) select(((tap.x - left) / slot).toInt().coerceIn(columns.indices))
                }
            },
    ) {
        val left = gutter + 8.dp.toPx()
        val labelHeight = ticks.first().second.size.height
        val plotTop = labelHeight / 2f
        val bottom = size.height - labelHeight - 6.dp.toPx()
        val hairline = 1.dp.toPx()

        ticks.forEach { (value, text) ->
            val y = bottom - (bottom - plotTop) * value / top
            drawLine(grid, Offset(left, y), Offset(size.width, y), hairline)
            drawText(text, topLeft = Offset(gutter - text.size.width.toFloat(), y - text.size.height / 2f))
        }

        val slot = (size.width - left) / columns.size
        val width = minOf(24.dp.toPx(), slot - 2.dp.toPx()).coerceAtLeast(1.dp.toPx())
        columns.forEachIndexed { i, column ->
            if (column.amountMinor <= 0) return@forEachIndexed
            val height = ((bottom - plotTop) * column.amountMinor / top).coerceAtLeast(2.dp.toPx())
            val x = left + slot * i + (slot - width) / 2
            val radius = CornerRadius(minOf(4.dp.toPx(), width / 2, height))
            val bar = Path().apply {
                addRoundRect(RoundRect(Rect(Offset(x, bottom - height), Size(width, height)), topLeft = radius, topRight = radius))
            }
            drawPath(bar, if (selected == null || selected == i) colors.bar else colors.barMuted)
        }
        drawLine(baseline, Offset(left, bottom), Offset(size.width, bottom), hairline)

        // As many labels as fit without touching, always including the first.
        val texts = columns.map { measurer.measure(it.label, style) }
        val widest = texts.maxOf { it.size.width } + 12.dp.toPx()
        val every = ceil(widest / slot).toInt().coerceAtLeast(1)
        for (i in columns.indices step every) {
            val text = texts[i]
            val x = left + slot * (i + 0.5f) - text.size.width / 2f
            drawText(text, topLeft = Offset(x.coerceIn(left, maxOf(left, size.width - text.size.width)), size.height - text.size.height))
        }
    }
}

/** A single horizontal bar, filled to [share] of its width. */
@Composable
fun ShareBar(share: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp)) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0.01f, 1f))
                .background(LocalExtras.current.bar, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
        )
    }
}
