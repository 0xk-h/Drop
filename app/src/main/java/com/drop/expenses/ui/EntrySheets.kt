package com.drop.expenses.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSheet(
    current: MonthSummary,
    people: List<String>,
    money: MoneyFormat,
    onExpense: (String, Long) -> Unit,
    onIncome: (String, Long) -> Unit,
    onSalary: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var received by rememberSaveable { mutableStateOf(false) }
    var salary by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val amount = parseAmount(amountText)
    val isSalary = received && salary
    val ready = amount != null && (isSalary || name.isNotBlank())

    val submit = {
        if (ready) {
            when {
                isSalary -> confirming = true
                received -> { onIncome(name, amount); onDismiss() }
                else -> { onExpense(name, amount); onDismiss() }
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
            Text(
                "The month from ${dateOf(current.month.startedAt).short()} ends today. " +
                    if (current.leftMinor >= 0) "${money.full(current.leftMinor)} left over carries into the new month."
                    else "You overspent by ${money.full(-current.leftMinor)}, which comes out of the new month.",
            )
        },
        confirmButton = { TextButton({ onSalary(amount); onDismiss() }) { Text("Start new month") } },
        dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditSheet(
    entry: Entry,
    onSave: (title: String, amount: Long, category: Category?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable(entry.id) { mutableStateOf(entry.title) }
    var amountText by rememberSaveable(entry.id) { mutableStateOf(plainAmount(entry.amountMinor)) }
    var picked by rememberSaveable(entry.id) { mutableStateOf<Category?>(null) }
    val amount = parseAmount(amountText)
    val save = { if (amount != null && title.isNotBlank()) { onSave(title, amount, picked); onDismiss() } }

    Sheet(onDismiss) {
        NameField(title, { title = it }, if (entry.isIncome) "Name" else "Item")
        AmountField(amountText, { amountText = it }, if (entry.isIncome) "Amount" else "Price", save)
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
