package com.drop.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.*
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) = DropField(
    value, { if (it.length <= 80) onChange(it) }, label, modifier,
    KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
)

/** Shows the date and opens a calendar to change it, no earlier than [first] and no later than today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(date: LocalDate, first: LocalDate, onPick: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.raised)
            .clickable(onClickLabel = "Change date") { open = true }.heightIn(min = 56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(20.dp), tint = Ink.accent)
        Spacer(Modifier.width(12.dp))
        Text("Date", Modifier.weight(1f), color = Ink.muted)
        Text(dayName(date), style = MaterialTheme.typography.titleSmall)
        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.padding(start = 4.dp).size(20.dp), tint = Ink.muted)
    }
    if (!open) return
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.toPicker(),
        yearRange = minOf(first.year, date.year)..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.fromPicker().let { it == today || it in first..today }
            override fun isSelectableYear(year: Int) = year in first.year..today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton({ state.selectedDateMillis?.let { onPick(it.fromPicker()) }; open = false }, enabled = state.selectedDateMillis != null) { Text("OK") }
        },
        dismissButton = { TextButton({ open = false }) { Text("Cancel") } },
        colors = DatePickerDefaults.colors(containerColor = Ink.card),
    ) { DatePicker(state, colors = DatePickerDefaults.colors(containerColor = Ink.card)) }
}

/** Says so when a date belongs to a month that's already finished. */
@Composable
private fun OlderMonthNote(months: List<MonthSummary>, date: LocalDate) {
    val month = months.lastOrNull { dateOf(it.month.startedAt) <= date } ?: return
    if (month.month.endedAt != null) Text(
        "Counts in your ${month.month.range()} month.", style = MaterialTheme.typography.bodySmall, color = Ink.muted,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSheet(
    months: List<MonthSummary>,
    people: List<String>,
    money: MoneyFormat,
    onExpense: (String, Long, LocalDate?) -> Unit,
    onIncome: (String, Long, LocalDate?) -> Unit,
    onSalary: (Long, LocalDate?) -> Unit,
    onDismiss: () -> Unit,
) {
    var received by rememberSaveable { mutableStateOf(false) }
    var salary by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val amount = parseAmount(amountText)
    val isSalary = received && salary
    // Null is today, even if the sheet stays open past midnight.
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val current = months.last()
    // A salary has to start its month after the last one did.
    val first = if (isSalary) dateOf(current.month.startedAt).plusDays(1) else dateOf(months.first().month.startedAt)
    val date = picked?.takeIf { it >= first }
    val ready = amount != null && (isSalary || name.isNotBlank())

    val submit = {
        if (ready) {
            when {
                isSalary -> confirming = true
                received -> { onIncome(name, amount, date); onDismiss() }
                else -> { onExpense(name, amount, date); onDismiss() }
            }
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (!isSalary) focus.requestFocus() }

    Sheet(onDismiss) {
        PillTabs(listOf(false to "− Spent", true to "+ Received"), received, { received = it })
        if (received) {
            Text("From who?", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("A person", !salary) { salary = false }
                Chip("Salary", salary) { salary = true }
            }
        }
        if (!isSalary) NameField(name, { name = it }, if (received) "Name" else "Item", Modifier.focusRequester(focus))
        if (received && !salary) {
            val matches = people.filter { it.contains(name.trim(), ignoreCase = true) && !it.equals(name.trim(), ignoreCase = true) }.take(5)
            if (matches.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                matches.forEach { Chip(it, false) { name = it } }
            }
        }
        AmountField(amountText, { amountText = it }, if (received) "Amount" else "Price", submit)
        DateRow(date ?: LocalDate.now(), first) { day -> picked = day.takeIf { it != LocalDate.now() } }
        if (!isSalary) OlderMonthNote(months, date ?: LocalDate.now())
        if (isSalary) Text(
            "This ends the current month and starts a new one.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MainButton(if (isSalary) "Start new month" else "Save", ready) { submit() }
    }

    if (confirming && amount != null) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text("Start new month?") },
        text = {
            // Anything from the salary's date on moves to the new month with it.
            val moving = if (date == null) emptyList() else current.entries.filter { dateOf(it.at) >= date }
            val left = current.leftMinor + moving.sumOf { if (it.isIncome) -it.amountMinor else it.amountMinor }
            Text(
                "The month from ${dateOf(current.month.startedAt).short()} ends ${date?.let { "on ${it.short()}" } ?: "today"}. " +
                    (if (moving.isEmpty()) "" else "What you added from that day on moves to the new month. ") +
                    if (left >= 0) "${money.full(left)} left over carries into the new month."
                    else "You overspent by ${money.full(-left)}, which comes out of the new month.",
            )
        },
        confirmButton = { TextButton({ onSalary(amount, date); onDismiss() }) { Text("Start new month") } },
        dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditSheet(
    entry: Entry,
    months: List<MonthSummary>,
    onSave: (title: String, amount: Long, category: Category?, date: LocalDate?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable(entry.id) { mutableStateOf(entry.title) }
    var amountText by rememberSaveable(entry.id) { mutableStateOf(plainAmount(entry.amountMinor)) }
    var picked by rememberSaveable(entry.id) { mutableStateOf<Category?>(null) }
    var newDate by rememberSaveable(entry.id) { mutableStateOf<LocalDate?>(null) }
    val amount = parseAmount(amountText)
    val save = { if (amount != null && title.isNotBlank()) { onSave(title, amount, picked, newDate); onDismiss() } }

    Sheet(onDismiss) {
        NameField(title, { title = it }, if (entry.isIncome) "Name" else "Item")
        AmountField(amountText, { amountText = it }, if (entry.isIncome) "Amount" else "Price", save)
        val date = newDate ?: dateOf(entry.at)
        DateRow(date, dateOf(months.first().month.startedAt)) { newDate = it }
        OlderMonthNote(months, date)
        if (!entry.isIncome) {
            Text("Group", style = MaterialTheme.typography.titleMedium)
            val shown = picked ?: entry.category?.let(Category::of)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { c ->
                    Chip(c.label, shown == c, c) { picked = c }
                }
            }
            Text(
                "Pick a different group and it's remembered for this item.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MainButton("Save", amount != null && title.isNotBlank()) { save() }
        TextButton(
            { onDelete(); onDismiss() },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Delete") }
    }
}
