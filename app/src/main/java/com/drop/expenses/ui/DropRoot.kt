package com.drop.expenses.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.drop.expenses.DropViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DropRoot(vm: DropViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var analytics by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var fixingSalary by rememberSaveable { mutableStateOf(false) }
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
        topBar = {
            TopAppBar(
                title = { Text(if (analytics && current != null) "Analytics" else "Drop") },
            )
        },
        bottomBar = {
            if (current != null) NavigationBar {
                NavigationBarItem(!analytics, { analytics = false }, { Icon(Icons.Filled.Home, null) }, label = { Text("Home") })
                NavigationBarItem(analytics, { analytics = true }, { Icon(Icons.Filled.BarChart, null) }, label = { Text("Analytics") })
            }
        },
        floatingActionButton = {
            if (current != null) FloatingActionButton({ adding = true }) { Icon(Icons.Filled.Add, "Add") }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            when {
                current == null -> Welcome(vm::startMonth)
                analytics -> AnalyticsScreen(state.months, state.money) { editingId = it.id }
                else -> HomeScreen(current, state.money, { editingId = it.id }, { fixingSalary = true }, { analytics = true })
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
}
