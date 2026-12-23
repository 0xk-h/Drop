package com.drop.expenses.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.MonthStats
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

/** [parts] stacks the bar in colours; they should add up to [amountMinor]. */
data class Column(val label: String, val amountMinor: Long, val parts: List<Slice>? = null)

/** Rounds up to a tidy top for the axis: 1, 2, 3, 4, 6, 8 or 10 times a power of ten. */
fun axisTop(maxMinor: Long): Long {
    if (maxMinor <= 100) return 100
    val power = 10.0.pow(ceil(log10(maxMinor.toDouble())) - 1)
    return listOf(1, 2, 3, 4, 6, 8, 10).map { (it * power).toLong() }.first { it >= maxMinor }
}

/** [average] draws a dashed line across the bars, named and numbered. */
@Composable
fun ColumnChart(
    columns: List<Column>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    axisLabel: (Long) -> String,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    average: Pair<Long, String>? = null,
) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = Ink.muted)
    val top = axisTop(columns.maxOfOrNull { it.amountMinor } ?: 0)
    val ticks = listOf(top, top / 2).map { it to measurer.measure(axisLabel(it), style) }
    val gutter = ticks.maxOf { it.second.size.width }
    val select by rememberUpdatedState(onSelect)

    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics { contentDescription = description }
            .pointerInput(columns.size, gutter) {
                val left = gutter + 10.dp.toPx()
                detectTapGestures { tap ->
                    val slot = (size.width - left) / columns.size
                    if (tap.x >= left) select(((tap.x - left) / slot).toInt().coerceIn(columns.indices))
                }
            },
    ) {
        val left = gutter + 10.dp.toPx()
        val labelHeight = ticks.first().second.size.height
        val plotTop = labelHeight / 2f
        val bottom = size.height - labelHeight - 8.dp.toPx()
        ticks.forEach { (value, text) ->
            val y = bottom - (bottom - plotTop) * value / top
            drawLine(Ink.line, Offset(left, y), Offset(size.width, y), 1.dp.toPx())
            drawText(text, topLeft = Offset(gutter - text.size.width.toFloat(), y - text.size.height / 2f))
        }

        val slot = (size.width - left) / columns.size
        val width = minOf(24.dp.toPx(), slot - 2.dp.toPx()).coerceAtLeast(1.dp.toPx())
        columns.forEachIndexed { i, column ->
            if (column.amountMinor <= 0) return@forEachIndexed
            val barHeight = ((bottom - plotTop) * column.amountMinor / top).coerceAtLeast(2.dp.toPx())
            val x = left + slot * i + (slot - width) / 2
            val radius = CornerRadius(minOf(4.dp.toPx(), width / 2, barHeight))
            val bar = Path().apply {
                addRoundRect(RoundRect(Rect(Offset(x, bottom - barHeight), Size(width, barHeight)), topLeft = radius, topRight = radius))
            }
            val lit = selected == null || selected == i
            if (column.parts == null) drawPath(bar, if (lit) Ink.mark else Ink.markQuiet) else clipPath(bar) {
                val gap = 2.dp.toPx()
                var from = bottom
                column.parts.filter { it.amountMinor > 0 }.forEach { part ->
                    val tall = barHeight * part.amountMinor / column.amountMinor
                    // The gap sits under each part, except the one on the baseline.
                    val shownTall = if (from == bottom) tall else (tall - gap).coerceAtLeast(1f)
                    drawRect(part.color, Offset(x, from - tall), Size(width, shownTall), alpha = if (lit) 1f else 0.3f)
                    from -= tall
                }
            }
        }
        drawLine(Ink.line, Offset(left, bottom), Offset(size.width, bottom), 1.dp.toPx())

        average?.let { (value, name) ->
            val y = bottom - (bottom - plotTop) * value / top
            drawLine(
                Ink.muted, Offset(left, y), Offset(size.width, y), 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
            val text = measurer.measure(name, style.copy(color = Ink.text))
            val at = Offset(left, (y - text.size.height - 3.dp.toPx()).coerceAtLeast(0f))
            drawRoundRect(Ink.card, at, Size(text.size.width + 8.dp.toPx(), text.size.height.toFloat()), CornerRadius(4.dp.toPx()))
            drawText(text, topLeft = at + Offset(4.dp.toPx(), 0f))
        }

        // As many labels as fit without touching, always including the first.
        val texts = columns.map { measurer.measure(it.label, style) }
        val widest = texts.maxOf { it.size.width } + 10.dp.toPx()
        val every = ceil(widest / slot).toInt().coerceAtLeast(1)
        for (i in columns.indices step every) {
            val text = texts[i]
            val x = left + slot * (i + 0.5f) - text.size.width / 2f
            drawText(text, topLeft = Offset(x.coerceIn(left, maxOf(left, size.width - text.size.width)), size.height - text.size.height))
        }
    }
}

/** Spending added up day by day, against the month before. Drag along it to read a day. */
@Composable
fun PaceChart(
    current: List<Long>,
    before: List<Long>?,
    day: Int?,
    onDay: (Int?) -> Unit,
    axisLabel: (Long) -> String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = Ink.muted)
    val top = axisTop(maxOf(current.last(), before?.last() ?: 0))
    val ticks = listOf(top, top / 2).map { it to measurer.measure(axisLabel(it), style) }
    val gutter = ticks.maxOf { it.second.size.width }
    val days = maxOf(current.size, before?.size ?: 0, 2)
    val pick by rememberUpdatedState(onDay)
    val shown by rememberUpdatedState(day)

    Canvas(
        modifier.fillMaxWidth().height(200.dp)
            .semantics { contentDescription = description }
            .pointerInput(days, gutter) {
                val left = gutter + 10.dp.toPx()
                fun at(x: Float) = Math.round((x - left) / (size.width - left) * (days - 1)).coerceIn(0, days - 1)
                detectTapGestures { tap -> at(tap.x).let { pick(if (it == shown) null else it) } }
            }
            .pointerInput(days, gutter) {
                val left = gutter + 10.dp.toPx()
                detectHorizontalDragGestures(onDragEnd = { pick(null) }, onDragCancel = { pick(null) }) { change, _ ->
                    pick(Math.round((change.position.x - left) / (size.width - left) * (days - 1)).coerceIn(0, days - 1))
                }
            },
    ) {
        val left = gutter + 10.dp.toPx()
        val right = size.width - 6.dp.toPx()
        val labelHeight = ticks.first().second.size.height
        val plotTop = labelHeight / 2f
        val bottom = size.height - labelHeight - 8.dp.toPx()
        fun x(i: Int) = left + (right - left) * i / (days - 1)
        fun y(value: Long) = bottom - (bottom - plotTop) * value / top

        ticks.forEach { (value, text) ->
            drawLine(Ink.line, Offset(left, y(value)), Offset(size.width, y(value)), 1.dp.toPx())
            drawText(text, topLeft = Offset(gutter - text.size.width.toFloat(), y(value) - text.size.height / 2f))
        }
        drawLine(Ink.line, Offset(left, bottom), Offset(size.width, bottom), 1.dp.toPx())

        fun line(values: List<Long>) = Path().apply {
            values.forEachIndexed { i, v -> if (i == 0) moveTo(x(0), y(v)) else lineTo(x(i), y(v)) }
        }
        val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        before?.let { drawPath(line(it), Ink.before, style = stroke) }
        val area = line(current).apply { lineTo(x(current.lastIndex), bottom); lineTo(x(0), bottom); close() }
        drawPath(area, Ink.mark, alpha = 0.12f)
        drawPath(line(current), Ink.mark, style = stroke)

        fun dot(i: Int, value: Long, color: Color) {
            drawCircle(Ink.card, 6.5.dp.toPx(), Offset(x(i), y(value)))
            drawCircle(color, 4.5.dp.toPx(), Offset(x(i), y(value)))
        }
        if (day == null) dot(current.lastIndex, current.last(), Ink.mark) else {
            drawLine(Ink.muted, Offset(x(day), plotTop), Offset(x(day), bottom), 1.dp.toPx())
            before?.getOrNull(day)?.let { dot(day, it, Ink.before) }
            current.getOrNull(day)?.let { dot(day, it, Ink.mark) }
        }

        listOf(0, (days - 1) / 2, days - 1).distinct().forEach { i ->
            val text = measurer.measure("Day ${i + 1}", style)
            val tx = (x(i) - text.size.width / 2f).coerceIn(left, size.width - text.size.width)
            drawText(text, topLeft = Offset(tx, size.height - text.size.height))
        }
    }
}

@Composable
fun LegendKey(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 14.dp, height = 3.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ink.muted)
    }
}

/** Every day of the month, brighter where more was spent. */
@Composable
fun SpendCalendar(stats: MonthStats, selected: Int?, onSelect: (Int) -> Unit, money: (Long) -> String) {
    val firstOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val blanks = Math.floorMod(stats.firstDay.dayOfWeek.value - firstOfWeek.value, 7)
    // Steps by rank, so one huge day like rent doesn't wash out all the others.
    val ranked = stats.daily.filter { it > 0 }.distinct().sorted()
    fun step(amount: Long) = ranked.indexOf(amount) * Ink.heat.size / ranked.size

    Row(Modifier.clearAndSetSemantics { }) {
        repeat(7) {
            Text(
                firstOfWeek.plus(it.toLong()).getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall, color = Ink.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    (0 until blanks + stats.days).chunked(7).forEach { week ->
        Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(7) { column ->
                val day = week.getOrNull(column)?.minus(blanks)
                if (day == null || day < 0) Spacer(Modifier.weight(1f)) else {
                    val amount = stats.daily[day]
                    val date = stats.date(day)
                    val level = if (amount > 0) step(amount) else -1
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        Modifier.weight(1f).height(42.dp).clip(shape)
                            .background(if (level < 0) Ink.raised else Ink.heat[level])
                            .then(if (selected == day) Modifier.border(2.dp, Ink.text, shape) else Modifier)
                            .selectable(selected == day) { onSelect(day) }
                            .semantics { contentDescription = "${date.short()}, ${money(amount)}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            date.dayOfMonth.toString(), Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelMedium,
                            color = when { level < 0 -> Ink.muted; level < 2 -> Color.White; else -> Ink.onAccent },
                        )
                    }
                }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics { },
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Less", style = MaterialTheme.typography.labelSmall, color = Ink.muted)
        (listOf(Ink.raised) + Ink.heat).forEach { Box(Modifier.size(12.dp).background(it, RoundedCornerShape(3.dp))) }
        Text("More", style = MaterialTheme.typography.labelSmall, color = Ink.muted)
    }
}

data class Slice(val label: String, val color: Color, val amountMinor: Long)

/** The slice at a point around the circle, where [turn] runs clockwise from the top, 0 to 1. */
fun sliceAt(amounts: List<Long>, turn: Float): Int? {
    val whole = amounts.sum()
    if (whole <= 0) return null
    var end = 0L
    amounts.forEachIndexed { i, amount ->
        end += amount
        if (amount > 0 && turn * whole < end) return i
    }
    return amounts.indexOfLast { it > 0 }
}

/** A pie with room in the middle for the figures. Tap a slice to pick it, or the middle to clear. */
@Composable
fun PieChart(
    slices: List<Slice>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    middle: @Composable ColumnScope.() -> Unit,
) {
    val pick by rememberUpdatedState(onSelect)
    val shown by rememberUpdatedState(selected)
    Box(modifier.size(240.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = description }.pointerInput(slices) {
                detectTapGestures { tap ->
                    val x = tap.x - size.width / 2f
                    val y = tap.y - size.height / 2f
                    val distance = hypot(x, y)
                    val turn = ((Math.toDegrees(atan2(y, x).toDouble()) + 450) % 360 / 360).toFloat()
                    when {
                        distance > size.width / 2f -> Unit
                        distance < size.width / 2f - 44.dp.toPx() -> pick(null)
                        else -> sliceAt(slices.map { it.amountMinor }, turn).let { pick(if (it == shown) null else it) }
                    }
                }
            },
        ) {
            val ring = 32.dp.toPx()
            val radius = (size.width - ring) / 2 - 2.dp.toPx()
            val whole = slices.sumOf { it.amountMinor }.toFloat()
            val gap = if (slices.count { it.amountMinor > 0 } > 1) Math.toDegrees(2.dp.toPx() / radius.toDouble()).toFloat() else 0f
            var start = -90f
            slices.forEachIndexed { i, slice ->
                val sweep = 360f * slice.amountMinor / whole
                if (slice.amountMinor > 0) drawArc(
                    slice.color, start + gap / 2, (sweep - gap).coerceAtLeast(0.6f), useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius), size = Size(radius * 2, radius * 2),
                    alpha = if (selected == null || selected == i) 1f else 0.3f, style = Stroke(ring),
                )
                start += sweep
            }
        }
        Column(Modifier.width(140.dp), horizontalAlignment = Alignment.CenterHorizontally, content = middle)
    }
}

/** One bar split into parts. The rows beside it carry the names and figures. */
@Composable
fun SplitBar(parts: List<Pair<Color, Long>>, description: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(12.dp).clip(CircleShape).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val whole = parts.sumOf { it.second }.toFloat()
        parts.filter { it.second > 0 }.forEach { (color, value) ->
            Box(Modifier.weight((value / whole).coerceAtLeast(0.004f)).fillMaxHeight().background(color))
        }
    }
}

/** How much of [whole] has been used. */
@Composable
fun Meter(used: Long, whole: Long, modifier: Modifier = Modifier) {
    val over = used > whole
    val share = if (whole <= 0) (if (used > 0) 1f else 0f) else (used.toFloat() / whole).coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(if (over) Ink.bad.copy(alpha = 0.25f) else Ink.markQuiet)) {
        if (share > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceAtLeast(0.02f)).background(if (over) Ink.bad else Ink.accent, CircleShape))
    }
}
