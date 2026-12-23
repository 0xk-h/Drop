package com.drop.expenses.ui

import androidx.activity.compose.BackHandler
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
    if (!state.loaded) return

    val current = state.current
    Scaffold(
        bottomBar = { if (current != null) BottomBar(analytics, { analytics = it }) { adding = true } },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (current == null || !analytics) Header(state.money.currency) { pickingCurrency = true }
            when {
                current == null -> Welcome(vm::startMonth)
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
            current, state.people, state.money,
            onExpense = { title, amount -> vm.addExpense(title, amount) },
            onIncome = { person, amount -> vm.addIncome(person, amount) },
            onSalary = { vm.startMonth(it) },
            onDismiss = { adding = false },
        )
        if (fixingSalary) SalaryDialog(current.month, { vm.setSalary(current.month, it) }) { fixingSalary = false }
    }
    state.months.firstNotNullOfOrNull { m -> m.entries.find { it.id == editingId } }?.let { entry ->
        EditSheet(
            entry,
            onSave = { title, amount, category -> vm.edit(entry, title, amount, category) },
            onDelete = { vm.delete(entry) },
            onDismiss = { editingId = null },
        )
    }
    if (pickingCurrency) CurrencyDialog(state.money.currency, vm::setCurrency) { pickingCurrency = false }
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
