package com.drop.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drop.expenses.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** What the analytics pages are showing. [monthIndex] is null when you picked the dates yourself. */
class Period(val label: String, val stats: MonthStats, val monthIndex: Int?, val back: (() -> Unit)?, val forward: (() -> Unit)?)

val SpanSaver = listSaver<Span?, Long>(
    save = { span -> span?.let { listOf(it.from.toEpochDay(), it.to.toEpochDay()) } ?: emptyList() },
    restore = { if (it.size == 2) Span(LocalDate.ofEpochDay(it[0]), LocalDate.ofEpochDay(it[1])) else null },
)

private val MONTH = DateTimeFormatter.ofPattern("LLLL yyyy")
private val WITH_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy")

fun Span.label(today: LocalDate = LocalDate.now()): String {
    fun name(day: LocalDate) = if (from.year == today.year && to.year == today.year) day.short() else day.format(WITH_YEAR)
    return when {
        wholeMonths == 1 -> from.format(MONTH)
        wholeMonths == 12 && from.monthValue == 1 -> from.year.toString()
        from == to -> dayName(from, today)
        else -> "${name(from)} – ${if (to == today) "today" else name(to)}"
    }
}

/** Arrows step to the time before or after; the dates between them open the choices. */
@Composable
fun PeriodPager(period: Period, onPick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ period.back?.invoke() }, enabled = period.back != null) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Earlier") }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).background(Ink.card).clickable(onClickLabel = "Change dates", onClick = onPick)
                    .heightIn(min = 44.dp).padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp), tint = Ink.accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    period.label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleSmall.fontSize),
                )
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(20.dp), tint = Ink.muted)
            }
        }
        IconButton({ period.forward?.invoke() }, enabled = period.forward != null) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Later") }
    }
}

/** [onChoose] gets null for the running salary month. */
@Composable
fun PeriodSheet(months: List<MonthSummary>, chosen: Span?, onChoose: (Span?) -> Unit, onDismiss: () -> Unit) {
    var choosingDates by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val firstDay = minOf(dateOf(months.first().month.startedAt), today)
    if (choosingDates) {
        DatesDialog(chosen, firstDay, today, { onChoose(it); onDismiss() }, onDismiss)
        return
    }
    val monthStart = today.withDayOfMonth(1)
    val choices = listOf(
        "Salary month" to null,
        "Last 7 days" to Span(today.minusDays(6), today),
        "Last 30 days" to Span(today.minusDays(29), today),
        "Calendar month" to Span(monthStart, monthStart.plusMonths(1).minusDays(1)),
        "Last 3 calendar months" to Span(monthStart.minusMonths(2), monthStart.plusMonths(1).minusDays(1)),
        "This year" to Span(today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear())),
        "Everything" to Span(firstDay, today),
    )
    val current = choices.firstOrNull { it.second == chosen }
    Sheet(onDismiss) {
        Text("Show", style = MaterialTheme.typography.titleLarge)
        Column {
            choices.forEach { choice ->
                val (name, span) = choice
                Choice(name, span?.label(today) ?: months.last().month.range(), choice == current) { onChoose(span); onDismiss() }
            }
            Choice("Choose dates", if (current == null) chosen!!.label(today) else "Any day to any day", current == null) { choosingDates = true }
        }
    }
}

@Composable
private fun Choice(name: String, dates: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (on) Ink.accent else Ink.text, fontWeight = FontWeight.Medium)
        Text(dates, style = MaterialTheme.typography.bodySmall, color = Ink.muted)
        Spacer(Modifier.width(8.dp))
        if (on) Icon(Icons.Rounded.Check, "Showing now", Modifier.size(20.dp), tint = Ink.accent) else Spacer(Modifier.width(20.dp))
    }
}

/** The date picker works in UTC midnights, whatever the phone's time zone. */
private fun LocalDate.toPicker() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.fromPicker(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatesDialog(chosen: Span?, firstDay: LocalDate, today: LocalDate, onChoose: (Span) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = chosen?.let { it.from.coerceIn(firstDay, today).toPicker() },
        initialSelectedEndDateMillis = chosen?.let { it.to.coerceIn(firstDay, today).toPicker() },
        initialDisplayedMonthMillis = (chosen?.to?.coerceIn(firstDay, today) ?: today).toPicker(),
        yearRange = firstDay.year..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.fromPicker() in firstDay..today
            override fun isSelectableYear(year: Int) = year in firstDay.year..today.year
        },
    )
    val from = state.selectedStartDateMillis?.fromPicker()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        // One day on its own is fine too.
        confirmButton = { TextButton({ from?.let { onChoose(Span(it, state.selectedEndDateMillis?.fromPicker() ?: it)) } }, enabled = from != null) { Text("Show") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        colors = DatePickerDefaults.colors(containerColor = Ink.card),
    ) {
        DateRangePicker(
            state, Modifier.weight(1f),
            title = { Text("Choose dates", Modifier.padding(start = 24.dp, top = 20.dp), style = MaterialTheme.typography.labelMedium, color = Ink.muted) },
            headline = {
                Text(
                    from?.let { Span(it, state.selectedEndDateMillis?.fromPicker() ?: it).label(today) } ?: "First day, then last day",
                    Modifier.padding(start = 24.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge,
                )
            },
            colors = DatePickerDefaults.colors(containerColor = Ink.card, dayInSelectionRangeContainerColor = Ink.markQuiet, dayInSelectionRangeContentColor = Ink.text),
        )
    }
}
