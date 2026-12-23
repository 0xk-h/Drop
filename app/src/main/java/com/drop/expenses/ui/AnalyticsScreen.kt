package com.drop.expenses.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.*
import java.time.ZoneId

@Composable
fun AnalyticsScreen(months: List<MonthSummary>, money: MoneyFormat, onEntry: (Entry) -> Unit) {
    // Null follows the running month, so starting a new one moves the screen along.
    var chosenId by rememberSaveable { mutableStateOf<Long?>(null) }
    val index = months.indexOfFirst { it.month.id == chosenId }.takeIf { it >= 0 } ?: months.lastIndex
    val shown = months[index]
    val choose = { i: Int -> chosenId = months[i].month.id.takeIf { i != months.lastIndex } }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                IconButton({ choose(index - 1) }, enabled = index > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month")
                }
                Text(shown.month.range(), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                IconButton({ choose(index + 1) }, enabled = index < months.lastIndex) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month")
                }
            }
        }
        item { SpendingPanel(shown, money, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        if (shown.byCategory.isNotEmpty()) item {
            GroupsPanel(shown, money, onEntry, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
        if (shown.byPerson.isNotEmpty()) item {
            Panel(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text("Received from", style = MaterialTheme.typography.titleMedium)
                shown.byPerson.forEach { (person, total) ->
                    Row(Modifier.padding(top = 12.dp)) {
                        Text(person, Modifier.weight(1f))
                        Text(money.full(total), fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        if (months.size > 1) item { ComparePanel(months, index, money, choose, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }

        item { Text("History", Modifier.padding(start = 16.dp, top = 16.dp), style = MaterialTheme.typography.titleMedium) }
        if (shown.entries.isEmpty()) item { Text("Nothing added in this month.", Modifier.padding(16.dp), color = muted) }
        shown.entries.groupBy { dateOf(it.at) }.forEach { (day, entries) ->
            item(key = "day-$day") {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)) {
                    Text(dayName(day), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = muted)
                    val spent = entries.filter { !it.isIncome }.sumOf { it.amountMinor }
                    if (spent > 0) Text("${money.full(spent)} spent", style = MaterialTheme.typography.labelLarge, color = muted)
                }
            }
            items(entries, key = { it.id }) { EntryRow(it, money) { onEntry(it) } }
        }
    }
}

@Composable
private fun SpendingPanel(shown: MonthSummary, money: MoneyFormat, modifier: Modifier) {
    val buckets = remember(shown) { spendingOverTime(shown, System.currentTimeMillis(), ZoneId.systemDefault()) }
    var selected by remember(shown.month.id) { mutableStateOf<Int?>(null) }
    val weekly = buckets.any { it.from != it.to }
    val picked = selected?.let(buckets::getOrNull)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Panel(modifier) {
        Text(
            when {
                picked == null -> "Spent this month"
                picked.from == picked.to -> "Spent on ${picked.from.short()}"
                else -> "Spent ${picked.from.short()} – ${picked.to.short()}"
            },
            color = muted,
        )
        Text(
            money.full(picked?.amountMinor ?: shown.spentMinor),
            style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold,
        )
        if (shown.spentMinor > 0) {
            Spacer(Modifier.height(16.dp))
            Text(if (weekly) "Each week" else "Each day", style = MaterialTheme.typography.labelMedium, color = muted)
            Spacer(Modifier.height(8.dp))
            val top = buckets.maxBy { it.amountMinor }
            ColumnChart(
                buckets.map { Column(it.from.short(), it.amountMinor) },
                selected, { selected = if (selected == it) null else it }, money::axis,
                "Spending from ${shown.month.range()}. Highest: ${money.full(top.amountMinor)}, ${top.from.short()}.",
            )
        }
    }
}

@Composable
private fun GroupsPanel(shown: MonthSummary, money: MoneyFormat, onEntry: (Entry) -> Unit, modifier: Modifier) {
    var open by rememberSaveable(shown.month.id) { mutableStateOf<Category?>(null) }
    val biggest = shown.byCategory.first().second.sumOf { it.amountMinor }
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Text("Groups", Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
        shown.byCategory.forEach { (category, entries) ->
            val total = entries.sumOf { it.amountMinor }
            Column(
                Modifier.fillMaxWidth()
                    .clickable(onClickLabel = if (open == category) "Hide items" else "Show items") {
                        open = category.takeIf { open != category }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Row {
                    Text("${category.emoji}  ${category.label}", Modifier.weight(1f))
                    Text(money.full(total), fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(6.dp))
                ShareBar(total.toFloat() / biggest)
            }
            if (open == category) entries.forEach { EntryRow(it, money) { onEntry(it) } }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ComparePanel(months: List<MonthSummary>, index: Int, money: MoneyFormat, onChoose: (Int) -> Unit, modifier: Modifier) {
    val first = (index - 5).coerceIn(0, maxOf(0, months.size - 6))
    val window = months.subList(first, minOf(months.size, first + 6))
    Panel(modifier) {
        Text("Month to month", style = MaterialTheme.typography.titleMedium)
        Text(
            "Spent, by start date. Tap a month to open it.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        ColumnChart(
            window.map { Column(dateOf(it.month.startedAt).short(), it.spentMinor) },
            index - first, { onChoose(first + it) }, money::axis,
            window.joinToString(prefix = "Spent per month: ") { "${dateOf(it.month.startedAt).short()}, ${money.full(it.spentMinor)}" },
        )
    }
}
