package com.drop.expenses.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMM")
private val DAY_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy")

fun LocalDate.short(): String = format(DAY)
fun dateOf(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()

fun dayName(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(if (date.year == today.year) DAY else DAY_YEAR)
}

fun Month.range(): String = "${dateOf(startedAt).short()} – ${endedAt?.let { dateOf(it).short() } ?: "today"}"

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun EntryRow(entry: Entry, money: MoneyFormat, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (entry.isIncome) "👤" else Category.of(entry.category).emoji, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    entry.isIncome -> "Received"
                    entry.category == null -> "Sorting…"
                    else -> Category.of(entry.category).label
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            (if (entry.isIncome) "+" else "−") + money.full(entry.amountMinor),
            fontWeight = FontWeight.Medium,
            color = if (entry.isIncome) LocalExtras.current.moneyIn else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun AmountField(value: String, onChange: (String) -> Unit, label: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { new -> if (new.length <= 16 && new.all { it.isDigit() || it == '.' || it == ',' }) onChange(new) },
        label = { Text(label) },
        singleLine = true,
        isError = value.isNotEmpty() && parseAmount(value) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions { onDone() },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun SalaryDialog(month: Month, onSave: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(plainAmount(month.salaryMinor)) }
    val amount = parseAmount(text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val save = { if (amount != null) { onSave(amount); onDismiss() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fix this month's salary") },
        text = { AmountField(text, { text = it }, "Salary", save, Modifier.focusRequester(focus)) },
        confirmButton = { TextButton(onClick = save, enabled = amount != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
