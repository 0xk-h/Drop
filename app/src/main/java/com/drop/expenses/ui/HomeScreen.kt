package com.drop.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun Header(currency: String, onCurrency: () -> Unit, onExport: (() -> Unit)?, onImport: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.WaterDrop, null, Modifier.size(22.dp), tint = Ink.accent)
        Spacer(Modifier.width(8.dp))
        Text("Drop", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(onCurrency) { Text(currency, color = Ink.muted) }
        Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "More", tint = Ink.muted) }
            DropdownMenu(menu, { menu = false }, containerColor = Ink.raised) {
                if (onExport != null) DropdownMenuItem({ Text("Export to a file") }, { menu = false; onExport() }, leadingIcon = { Icon(Icons.Rounded.FileUpload, null) })
                DropdownMenuItem({ Text("Import from a file") }, { menu = false; onImport() }, leadingIcon = { Icon(Icons.Rounded.FileDownload, null) })
            }
        }
    }
}

@Composable
fun Welcome(onImport: () -> Unit, onStart: (Long) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val amount = parseAmount(text)
    val start = { if (amount != null) onStart(amount) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EDGE, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("What's your salary this month?", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Your month runs from one salary to the next. Add the next one when it arrives and a new month begins.",
            color = Ink.muted, style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(8.dp))
        AmountField(text, { text = it }, "Salary", start)
        MainButton("Start month", amount != null, start)
        TextButton(onImport, Modifier.fillMaxWidth()) { Text("Import from a file instead") }
    }
}

@Composable
fun HomeScreen(months: List<MonthSummary>, money: MoneyFormat, onEntry: (Entry) -> Unit, onSalary: () -> Unit, onSeeAll: () -> Unit) {
    val current = months.last()
    val today = LocalDate.now()
    val week = (6L downTo 0L).map { today.minusDays(it) }
    // Across months, so a new salary doesn't wipe the week.
    val amounts = remember(months, today) {
        val byDay = months.flatMap { it.expenses }.groupBy { dateOf(it.at) }
        week.map { byDay[it].orEmpty().total() }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.padding(horizontal = EDGE).padding(top = 20.dp)) {
                Text("Balance left", style = MaterialTheme.typography.bodyMedium, color = Ink.muted)
                BigMoney(
                    money.full(current.leftMinor), MaterialTheme.typography.displayLarge,
                    color = if (current.leftMinor < 0) Ink.bad else Ink.text,
                )
                Spacer(Modifier.height(18.dp))
                Meter(current.spentMinor, current.availableMinor)
                Spacer(Modifier.height(10.dp))
                Row {
                    Text("${money.full(current.spentMinor)} spent", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Text("of ${money.full(current.availableMinor)}", style = MaterialTheme.typography.labelMedium, color = Ink.muted)
                }
                Spacer(Modifier.height(22.dp))
                Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Ink.card).padding(vertical = 6.dp)) {
                    MoneyLine("Salary, ${dateOf(current.month.startedAt).short()}", money.full(current.month.salaryMinor), onSalary)
                    if (current.carriedMinor != 0L) MoneyLine(
                        if (current.carriedMinor > 0) "Left over from last month" else "Overspent last month", money.full(current.carriedMinor),
                    )
                    if (current.receivedMinor > 0) MoneyLine("Received from people", money.full(current.receivedMinor))
                }
                Spacer(Modifier.height(12.dp))
                if (amounts.any { it > 0 }) WeekPanel(week, amounts, money)
                Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (current.entries.isNotEmpty()) TextButton(onSeeAll) { Text("See all") }
                }
            }
        }
        if (current.entries.isEmpty()) item {
            Text("Nothing yet this month. Tap + to add what you spend.", Modifier.padding(horizontal = EDGE, vertical = 12.dp), color = Ink.muted)
        }
        items(current.entries.take(8), key = { it.id }) { EntryRow(it, money, Modifier.padding(horizontal = EDGE), date = true) { onEntry(it) } }
    }
}

@Composable
private fun MoneyLine(label: String, value: String, onFix: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onFix != null) Modifier.clickable(onClickLabel = "Fix salary", onClick = onFix) else Modifier)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Ink.muted, style = MaterialTheme.typography.bodyMedium)
        if (onFix != null) Icon(Icons.Rounded.Edit, null, Modifier.padding(start = 6.dp).size(14.dp), tint = Ink.muted)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun WeekPanel(week: List<LocalDate>, amounts: List<Long>, money: MoneyFormat) {
    Panel(title = "Last 7 days") {
        var picked by remember { mutableStateOf<Int?>(null) }
        Row(verticalAlignment = Alignment.Bottom) {
            BigMoney(money.full(picked?.let(amounts::get) ?: amounts.sum()), MaterialTheme.typography.headlineMedium, Modifier.weight(1f, false))
            Text(
                picked?.let { dayName(week[it]) } ?: "spent", Modifier.padding(start = 8.dp, bottom = 5.dp),
                style = MaterialTheme.typography.bodySmall, color = Ink.muted,
            )
        }
        Spacer(Modifier.height(14.dp))
        ColumnChart(
            week.mapIndexed { i, d -> Column(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), amounts[i]) },
            picked, { picked = if (picked == it) null else it }, money::axis,
            week.indices.joinToString(prefix = "Spent each day: ") { "${dayName(week[it])} ${money.full(amounts[it])}" },
            height = 130.dp,
        )
    }
}
