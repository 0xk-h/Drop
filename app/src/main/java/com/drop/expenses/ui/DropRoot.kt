package com.drop.expenses.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
    var adding by rememberSaveable { mutableStateOf(false) }
    if (!state.loaded) return

    val current = state.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Drop") },
            )
        },
        floatingActionButton = {
            if (current != null) FloatingActionButton({ adding = true }) { Icon(Icons.Filled.Add, "Add") }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            when {
                current == null -> Welcome(vm::startMonth)
                else -> HomeScreen(current, state.money)
            }
        }
    }

    if (current != null) {
        if (adding) AddSheet(vm::addExpense) { adding = false }
    }
}
