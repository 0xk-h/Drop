package com.drop.expenses.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.drop.expenses.DropViewModel
import com.drop.expenses.PendingImport
import java.time.LocalDate
import java.util.Currency

private val CURRENCIES = listOf("INR", "USD", "EUR", "GBP", "AED", "AUD", "CAD", "JPY", "LKR", "MYR", "SGD")

@Composable
fun DropRoot(vm: DropViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var analytics by rememberSaveable { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(Section.OVERVIEW) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var fixingSalary by rememberSaveable { mutableStateOf(false) }
    var pickingCurrency by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.notices.collect { notice ->
            val result = snackbar.showSnackbar(
                notice.text, if (notice.undo != null) "Undo" else null, duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
        }
    }
    BackHandler(analytics) { analytics = false }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::export) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::readImport) }
    // Phones disagree on what type a CSV is, so any file can be picked and it's checked after.
    val openFile = { importer.launch(arrayOf("*/*")) }
    val pending by vm.importing.collectAsStateWithLifecycle()
    if (!state.loaded) return

    val current = state.current
    Scaffold(
        bottomBar = { if (current != null) BottomBar(analytics, { analytics = it }) { adding = true } },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (current == null || !analytics) Header(
                state.money.currency, { pickingCurrency = true },
                onExport = { exporter.launch("drop-${LocalDate.now()}.csv") }.takeIf { current != null }, onImport = openFile,
            )
            when {
                current == null -> Welcome(openFile) { vm.startMonth(it) }
                analytics -> AnalyticsScreen(state.months, state.money, section, { section = it }) { editingId = it.id }
                else -> HomeScreen(state.months, state.money, { editingId = it.id }, { fixingSalary = true }) {
                    section = Section.HISTORY
                    analytics = true
                }
            }
        }
    }

    if (current != null) {
        if (adding) AddSheet(
            state.months, state.people, state.money,
            onExpense = { title, amount, date -> vm.addExpense(title, amount, date) },
            onIncome = { person, amount, date -> vm.addIncome(person, amount, date) },
            onSalary = { amount, date -> vm.startMonth(amount, date) },
            onDismiss = { adding = false },
        )
        if (fixingSalary) SalaryDialog(current.month, { vm.setSalary(current.month, it) }) { fixingSalary = false }
    }
    state.months.firstNotNullOfOrNull { m -> m.entries.find { it.id == editingId } }?.let { entry ->
        EditSheet(
            entry, state.months,
            onSave = { title, amount, category, date -> vm.edit(entry, title, amount, category, date) },
            onDelete = { vm.delete(entry) },
            onDismiss = { editingId = null },
        )
    }
    pending?.let { ImportDialog(it, state.money.currency.takeIf { current != null }, vm::confirmImport, vm::cancelImport) }
    if (pickingCurrency) CurrencyDialog(state.money.currency, vm::setCurrency) { pickingCurrency = false }
}

/** [currency] is null when nothing's been added yet, and the file's own is used. */
@Composable
private fun ImportDialog(pending: PendingImport, currency: String?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val plan = pending.plan
    val salaries = plan.months.count { it.salaryMinor > 0 }
    val found = listOfNotNull(
        plan.entries.size.takeIf { it > 0 }?.let { if (it == 1) "1 entry" else "$it entries" },
        salaries.takeIf { it > 0 }?.let { if (it == 1) "1 salary" else "$it salaries" },
    )
    val lines = listOfNotNull(
        if (found.isEmpty()) "This adds the groups you've taught the app." else "This adds ${found.joinToString(" and ")} to what's here. Nothing gets replaced.",
        "${plan.alreadyHere} already here will be skipped.".takeIf { plan.alreadyHere > 0 },
        "Some entries are from before your first salary, so they go in a month with no salary. What it overspends comes out of later months.".takeIf { plan.monthWithoutSalary },
        pending.file.currency?.takeIf { currency != null && it != currency }?.let { "The file is in $it. Its amounts will show as $currency without being converted." },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import this file?") },
        text = { Text(lines.joinToString("\n\n")) },
        confirmButton = { TextButton(onConfirm) { Text("Import") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BottomBar(analytics: Boolean, onSwitch: (Boolean) -> Unit, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Ink.card).navigationBarsPadding().height(72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarItem("Home", Icons.Rounded.Home, !analytics) { onSwitch(false) }
        FilledIconButton(onAdd, Modifier.size(56.dp), shape = RoundedCornerShape(20.dp)) {
            Icon(Icons.Rounded.Add, "Add", Modifier.size(28.dp))
        }
        BarItem("Analytics", Icons.Rounded.Insights, analytics) { onSwitch(true) }
    }
}

@Composable
private fun RowScope.BarItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) Ink.accent else Ink.muted
    Column(
        Modifier.weight(1f).fillMaxHeight().selectable(selected, role = Role.Tab, onClick = onClick),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun CurrencyDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Currency") },
        text = {
            LazyColumn {
                items((listOf(selected) + CURRENCIES).distinct()) { code ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(code); onDismiss() }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(code == selected, null, Modifier.padding(8.dp))
                        Text("$code  ${Currency.getInstance(code).displayName}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
