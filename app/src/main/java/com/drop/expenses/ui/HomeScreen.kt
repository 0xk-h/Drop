package com.drop.expenses.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.*

@Composable
fun Welcome(onStart: (Long) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = parseAmount(text)
    val start = { if (amount != null) onStart(amount) }
    Column(modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text("Enter your salary to start", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Your month runs from one salary to the next. Add the next one when it arrives and a new month begins.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountField(text, { text = it }, "Salary", start)
        Button(start, enabled = amount != null, modifier = Modifier.fillMaxWidth()) { Text("Start month") }
    }
}

@Composable
fun HomeScreen(current: MonthSummary, money: MoneyFormat, onEntry: (Entry) -> Unit, onSalary: () -> Unit, onSeeAll: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Balance left", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    money.full(current.leftMinor),
                    style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.SemiBold,
                    color = if (current.leftMinor < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Since ${dayName(dateOf(current.month.startedAt)).lowercaseIfWord()}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Panel {
                    AmountLine("Salary", money.full(current.month.salaryMinor), Modifier.clickable(onClickLabel = "Fix salary", onClick = onSalary))
                    if (current.carriedMinor != 0L) AmountLine(
                        if (current.carriedMinor > 0) "Left over from last month" else "Overspent last month",
                        money.full(current.carriedMinor),
                    )
                    if (current.receivedMinor > 0) AmountLine("Received", "+" + money.full(current.receivedMinor))
                    AmountLine("Spent", (if (current.spentMinor > 0) "−" else "") + money.full(current.spentMinor))
                }
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (current.entries.isNotEmpty()) TextButton(onSeeAll) { Text("See all") }
                }
            }
        }
        if (current.entries.isEmpty()) item {
            Text(
                "Nothing yet this month. Tap + to add what you spend.",
                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(current.entries.take(10), key = { it.id }) { EntryRow(it, money) { onEntry(it) } }
    }
}

private fun String.lowercaseIfWord() = if (first().isLetter()) lowercase() else this

@Composable
private fun AmountLine(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Medium)
    }
}
