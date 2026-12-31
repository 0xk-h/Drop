package com.drop.expenses.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drop.expenses.data.*
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class Section(val label: String) { OVERVIEW("Overview"), GROUPS("Groups"), HABITS("Habits"), TRENDS("Trends"), HISTORY("History") }

private val SIDE = Modifier.padding(horizontal = EDGE)

@Composable
fun AnalyticsScreen(
    months: List<MonthSummary>,
    money: MoneyFormat,
    section: Section,
    onSection: (Section) -> Unit,
    onEntry: (Entry) -> Unit,
) {
    // Null follows the running month, so starting a new one moves the screen along.
    var chosenId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openGroup by rememberSaveable { mutableStateOf<Category?>(null) }
    val index = months.indexOfFirst { it.month.id == chosenId }.takeIf { it >= 0 } ?: months.lastIndex
    val choose = { i: Int -> chosenId = months[i].month.id.takeIf { i != months.lastIndex } }
    val now = remember(months) { System.currentTimeMillis() }
    // Dates you picked yourself, instead of a salary month.
    var span by rememberSaveable(stateSaver = SpanSaver) { mutableStateOf<Span?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val period = remember(months, index, span) {
        val zone = ZoneId.systemDefault()
        val dates = span
        if (dates == null) Period(
            months[index].month.range(), MonthStats(months[index], months.getOrNull(index - 1), now, zone), index,
            back = { choose(index - 1) }.takeIf { index > 0 }, forward = { choose(index + 1) }.takeIf { index < months.lastIndex },
        ) else Period(
            dates.label(), dates.stats(months, now, zone), null,
            back = { span = dates.moved(-1) }.takeIf { dates.from > dateAt(months.first().month.startedAt, zone) },
            forward = { span = dates.moved(1) }.takeIf { dates.to < dateAt(now, zone) },
        )
    }
    val stats = period.stats

    if (picking) PeriodSheet(months, span, { span = it; if (it == null) chosenId = null }) { picking = false }

    openGroup?.let { group ->
        BackHandler { openGroup = null }
        GroupDetail(group, months, period, { picking = true }, money, onEntry, choose) { openGroup = null }
        return
    }

    Column {
        Text("Analytics", SIDE.padding(top = 14.dp, bottom = 12.dp), style = MaterialTheme.typography.headlineMedium)
        PillTabs(Section.entries.map { it to it.label }, section, onSection, SIDE)
        if (section != Section.TRENDS && section != Section.HISTORY) PeriodPager(period) { picking = true } else Spacer(Modifier.height(12.dp))
        when (section) {
            Section.OVERVIEW -> Overview(stats, money, onEntry)
            Section.GROUPS -> Groups(stats, money) { openGroup = it }
            Section.HABITS -> Habits(stats, money)
            Section.TRENDS -> Trends(months, now, money)
            Section.HISTORY -> History(months, period, { picking = true }, money, onEntry)
        }
    }
}

@Composable
private fun Page(content: LazyListScope.() -> Unit) = LazyColumn(
    state = rememberLazyListState(), contentPadding = PaddingValues(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

@Composable
private fun Nothing(text: String) = Text(text, SIDE.padding(vertical = 24.dp), color = Ink.muted)

// Overview

@Composable
private fun Overview(stats: MonthStats, money: MoneyFormat, onEntry: (Entry) -> Unit) {
    val summary = stats.summary
    Page {
        item { PacePanel(stats, money) }
        if (summary.spentMinor == 0L) {
            item { Nothing("Add an expense and this page fills in.") }
            return@Page
        }
        val insights = stats.insights(money::full)
        if (insights.isNotEmpty()) item {
            Panel(SIDE, "What stands out") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { insights.forEach { InsightRow(it) } }
            }
        }
        if (grainsFor(stats.days).isNotEmpty()) item { OverTimePanel(stats, money) }
        item { StatGrid(stats, money) }
        // Past two months it's a wall of squares, and the bars above say it better.
        if (stats.days <= 62) item { CalendarPanel(stats, money, onEntry) }
    }
}

@Composable
private fun PacePanel(stats: MonthStats, money: MoneyFormat) {
    var day by remember(stats.firstDay, stats.days) { mutableStateOf<Int?>(null) }
    val current = remember(stats) { stats.daily.runningReduce(Long::plus) }
    val before = remember(stats) { stats.previousDaily?.runningReduce(Long::plus) }
    val name = if (!stats.isSalaryMonth) "These dates" else if (stats.running) "This month" else "That month"
    Panel(SIDE) {
        val picked = day
        Text(
            when {
                picked == null -> if (stats.running) "Spent so far" else "Spent"
                picked < current.size -> "Spent by ${stats.date(picked).short()}, day ${picked + 1}"
                else -> "By day ${picked + 1}"
            },
            style = MaterialTheme.typography.bodyMedium, color = Ink.muted,
        )
        BigMoney(
            if (picked == null) money.full(stats.summary.spentMinor) else current.getOrNull(picked)?.let(money::full) ?: "Not there yet",
            MaterialTheme.typography.displayMedium,
        )
        Spacer(Modifier.height(4.dp))
        val lastMonth = picked?.let { before?.getOrNull(it) }
        val change = stats.changeMinor
        when {
            picked != null && lastMonth != null -> Text("${money.full(lastMonth)} by then in the ${stats.versus.period}", style = MaterialTheme.typography.bodySmall, color = Ink.muted)
            picked == null && change != null -> Change(change, money, " vs ${stats.versus.label}")
            else -> Text("${money.full(stats.averageDayMinor)} a day on average", style = MaterialTheme.typography.bodySmall, color = Ink.muted)
        }
        // One day alone is a dot, not a line.
        if ((stats.summary.spentMinor > 0 && stats.days > 1) || (before?.last() ?: 0) > 0) {
            Spacer(Modifier.height(18.dp))
            PaceChart(
                current, before, day, { day = it }, money::axis,
                "Spending added up day by day, reaching ${money.full(current.last())}." +
                    (before?.let { " The ${stats.versus.period} reached ${money.full(it.last())}." } ?: ""),
            )
            if (before != null) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                LegendKey(Ink.mark, name)
                LegendKey(Ink.before, stats.versus.period.replaceFirstChar(Char::uppercase))
            }
        }
    }
}

/** Spending as bars, one for each day, week or month. */
@Composable
private fun OverTimePanel(stats: MonthStats, money: MoneyFormat, group: Category? = null) {
    val grains = grainsFor(stats.days)
    var wanted by rememberSaveable { mutableStateOf<Grain?>(null) }
    // The biggest size that still leaves a few bars to compare.
    val grain = wanted?.takeIf { it in grains } ?: when { stats.days > 120 -> Grain.MONTH; stats.days > 31 -> Grain.WEEK; else -> Grain.DAY }
    val bars = remember(stats, grain, group) { buckets(group?.let(stats::dailyFor) ?: stats.daily, stats.firstDay, grain) }
    var picked by remember(bars) { mutableStateOf<Int?>(null) }
    fun name(b: Bucket) = when {
        b.from == b.to -> dayName(b.from)
        else -> Span(b.from, b.to).label()
    }
    Panel(SIDE, "Spending over time") {
        if (grains.size > 1) {
            PillTabs(grains.map { it to it.label }, grain, { wanted = it }, on = Ink.markQuiet, track = Ink.raised)
            Spacer(Modifier.height(16.dp))
        }
        val shown = picked?.let(bars::getOrNull)
        BigMoney(money.full(shown?.totalMinor ?: round(typical(bars, grain))), MaterialTheme.typography.headlineMedium)
        Quiet(shown?.let(::name) ?: if (grain == Grain.DAY) "a day on average" else "in an average full ${grain.label.lowercase()}")
        Spacer(Modifier.height(16.dp))
        ColumnChart(
            bars.map { Column(if (grain == Grain.MONTH) it.from.monthLabel(bars.size > 12) else it.from.short(), it.totalMinor) },
            picked, { picked = if (picked == it) null else it }, money::axis,
            bars.joinToString(prefix = "Spent per ${grain.label.lowercase()}: ") { "${name(it)} ${money.full(it.totalMinor)}" },
        )
    }
}

@Composable
private fun InsightRow(insight: Insight) {
    val (icon, tint) = when (insight.kind) {
        Insight.Kind.UP -> Icons.AutoMirrored.Rounded.TrendingUp to Ink.bad
        Insight.Kind.DOWN -> Icons.AutoMirrored.Rounded.TrendingDown to Ink.good
        Insight.Kind.INFO -> (insight.category?.icon ?: Icons.Rounded.CalendarMonth) to (insight.category?.color ?: Ink.accent)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(insight.text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StatGrid(stats: MonthStats, money: MoneyFormat) {
    val s = stats.summary
    val tiles = listOf(
        Triple("Daily average", money.full(round(stats.averageDayMinor)), "over ${count(stats.days, "day")}"),
        Triple("Biggest day", money.full(stats.biggestDay?.value ?: 0), stats.biggestDay?.let { stats.date(it.index).short() } ?: ""),
        Triple("Biggest expense", money.full(stats.biggestExpense?.amountMinor ?: 0), stats.biggestExpense?.title ?: ""),
        Triple("Average expense", money.full(round(s.spentMinor / s.expenses.size)), "across ${count(s.expenses.size, "expense")}"),
        Triple("No-spend days", "${stats.quietDays}", "of ${count(stats.days, "day")}"),
        if (!stats.isSalaryMonth && s.availableMinor == 0L) Triple("Came in", money.full(0), "in these dates") else Triple(
            if (!stats.isSalaryMonth) "Kept" else if (stats.running) "Still unspent" else "Saved", percent(s.leftMinor, s.availableMinor),
            if (s.leftMinor >= 0) "${money.full(s.leftMinor)} of ${money.full(s.availableMinor)}" else "Over by ${money.full(-s.leftMinor)}",
        ),
    )
    Column(SIDE, Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                pair.forEach { (label, value, detail) -> StatTile(label, value, detail, Modifier.weight(1f)) }
            }
        }
    }
}

private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

@Composable
private fun CalendarPanel(stats: MonthStats, money: MoneyFormat, onEntry: (Entry) -> Unit) {
    var day by rememberSaveable(stats.firstDay, stats.days) { mutableStateOf<Int?>(null) }
    Panel(SIDE, "Day by day", "Tap a day to see what you bought") {
        SpendCalendar(stats, day, { day = if (day == it) null else it }, money::full)
        day?.takeIf { it < stats.days }?.let { d ->
            val entries = stats.entriesOn(d)
            Spacer(Modifier.height(12.dp))
            Row {
                Text(dayName(stats.date(d)), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text("${money.full(stats.daily[d])} spent", style = MaterialTheme.typography.labelMedium, color = Ink.muted)
            }
            if (entries.isEmpty()) Text("Nothing spent.", Modifier.padding(top = 6.dp), color = Ink.muted, style = MaterialTheme.typography.bodySmall)
            entries.forEach { EntryRow(it, money) { onEntry(it) } }
        }
    }
}

// Groups

@Composable
private fun Groups(stats: MonthStats, money: MoneyFormat, onOpen: (Category) -> Unit) {
    val spent = stats.summary.spentMinor
    Page {
        if (stats.groups.isEmpty()) {
            item { Nothing("Nothing spent in these dates.") }
            return@Page
        }
        item {
            Panel(SIDE) {
                GroupsPie(stats, money, Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(10.dp))
                stats.groups.forEach { group ->
                    ListRow(
                        group.category.label,
                        "${percent(group.totalMinor, spent)} · ${count(group.entries.size, "expense")}",
                        money.full(group.totalMinor),
                        Modifier.clickable(onClickLabel = "Open ${group.category.label}") { onOpen(group.category) },
                        tile = { IconTile(group.category) },
                        under = group.beforeMinor?.let { before -> { Change(group.totalMinor - before, money) } },
                    )
                }
                if (stats.changeMinor != null) Text(
                    "Arrows compare with ${stats.versus.label}.",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Ink.muted,
                )
            }
        }
    }
}

@Composable
private fun GroupsPie(stats: MonthStats, money: MoneyFormat, modifier: Modifier) {
    val spent = stats.summary.spentMinor
    val slices = remember(stats) { slicesOf(stats.summary.expenses) }
    var picked by remember(stats) { mutableStateOf<Int?>(null) }
    val slice = picked?.let(slices::getOrNull)
    PieChart(
        slices, picked, { picked = it },
        slices.joinToString(prefix = "Spending by group: ") { "${it.label} ${percent(it.amountMinor, spent)}" }, modifier,
    ) {
        Text(slice?.label ?: "Spent", style = MaterialTheme.typography.bodySmall, color = Ink.muted, maxLines = 1)
        BigMoney(money.full(slice?.amountMinor ?: spent), MaterialTheme.typography.headlineMedium)
        Quiet(slice?.let { percent(it.amountMinor, spent) } ?: count(stats.summary.expenses.size, "expense"))
    }
}

/** In a fixed order, with the groups that share the neutral colour joined into one. */
private fun slicesOf(expenses: List<Entry>): List<Slice> {
    val totals = expenses.groupBy { Category.of(it.category) }.mapValues { it.value.total() }
    val rest = totals.filterKeys { it !in CHART_ORDER }
    return CHART_ORDER.mapNotNull { c -> totals[c]?.let { Slice(c.label, c.color, it) } } +
        listOfNotNull(Slice(rest.keys.singleOrNull()?.label ?: "The rest", Category.OTHER.color, rest.values.sum()).takeIf { rest.isNotEmpty() })
}

@Composable
private fun GroupDetail(
    group: Category,
    months: List<MonthSummary>,
    period: Period,
    onPick: () -> Unit,
    money: MoneyFormat,
    onEntry: (Entry) -> Unit,
    choose: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val stats = period.stats
    val index = period.monthIndex
    val entries = stats.summary.expenses.filter { Category.of(it.category) == group }
    val total = entries.total()
    val before = stats.groups.find { it.category == group }?.beforeMinor
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = EDGE, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Spacer(Modifier.width(4.dp))
            IconTile(group, 36)
            Spacer(Modifier.width(12.dp))
            Text(group.label, style = MaterialTheme.typography.headlineSmall)
        }
        PeriodPager(period, onPick)
        Page {
            item {
                Panel(SIDE) {
                    Text("Spent on ${group.label.lowercase()}", style = MaterialTheme.typography.bodyMedium, color = Ink.muted)
                    BigMoney(money.full(total), MaterialTheme.typography.displayMedium)
                    if (before != null) Change(total - before, money, " vs ${stats.versus.label}")
                    if (index != null && months.size > 1) {
                        val from = (index - 5).coerceIn(0, maxOf(0, months.size - 6))
                        val window = months.subList(from, minOf(months.size, from + 6))
                        val sums = window.map { m -> m.expenses.filter { Category.of(it.category) == group }.total() }
                        Spacer(Modifier.height(18.dp))
                        ColumnChart(
                            window.mapIndexed { i, m -> Column(dateOf(m.month.startedAt).short(), sums[i]) },
                            index - from, { choose(from + it) }, money::axis,
                            window.indices.joinToString(prefix = "Per month: ") { "${window[it].month.range()} ${money.full(sums[it])}" },
                            height = 150.dp,
                        )
                    }
                }
            }
            if (entries.isEmpty()) {
                item { Nothing("Nothing in this group in these dates.") }
                return@Page
            }
            item {
                Row(SIDE.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                    StatTile("Share of spending", percent(total, stats.summary.spentMinor), "of ${money.full(stats.summary.spentMinor)}", Modifier.weight(1f))
                    StatTile("Average", money.full(round(total / entries.size)), "across ${count(entries.size, "expense")}", Modifier.weight(1f))
                }
            }
            // Salary months already have their bars above.
            if (index == null && grainsFor(stats.days).isNotEmpty()) item { OverTimePanel(stats, money, group) }
            val items = itemTotals(entries)
            if (items.size < entries.size) item {
                Panel(SIDE, "Where it went") {
                    items.take(6).forEach { ListRow(it.title, count(it.count, "time"), money.full(it.totalMinor), under = { Quiet(percent(it.totalMinor, total)) }) }
                }
            }
            item {
                Panel(SIDE, "Every expense") { entries.forEach { EntryRow(it, money, date = true) { onEntry(it) } } }
            }
        }
    }
}

@Composable
private fun Quiet(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Ink.muted)

// Habits

@Composable
private fun Habits(stats: MonthStats, money: MoneyFormat) {
    val expenses = stats.summary.expenses
    val everyday = expenses.filter { it.isEveryday() }
    Page {
        if (expenses.isEmpty()) {
            item { Nothing("Nothing spent in these dates.") }
            return@Page
        }
        item { FixedPanel(everyday.total(), stats.summary.spentMinor, money) }
        if (stats.weekly.size > 1) item {
            PickPanel(
                "Week by week", "Counted from ${stats.firstDay.short()}",
                stats.weekly.mapIndexed { i, amount ->
                    val last = minOf(stats.days, i * 7 + 7) - 1
                    Bar(stats.date(i * 7).short(), amount, "spent ${stats.date(i * 7).short()} – ${stats.date(last).short()}")
                },
                money,
            )
        }
        item {
            PickPanel(
                "Time of day", "Going by when you added each expense",
                byDayPart(expenses, ZoneId.systemDefault()).map { (part, list) ->
                    Bar(part.label, list.total(), "${part.hours}, ${count(list.size, "expense")}")
                },
                money,
            )
        }
        if (everyday.isNotEmpty()) item {
            PickPanel(
                "Small buys and big ones", "What each price range adds up to, without rent and bills",
                sizeBands(everyday).map { band ->
                    val from = money.axis(band.fromMinor)
                    val to = band.toMinor?.let(money::axis)
                    Bar(
                        when { band.fromMinor == 0L -> "<$to"; to == null -> "$from+"; else -> "$from–$to" }, band.entries.total(),
                        count(band.entries.size, "expense") + when {
                            band.fromMinor == 0L -> " under $to"
                            to == null -> " of $from or more"
                            else -> " from $from to $to"
                        },
                    )
                },
                money,
            )
        }
        item {
            Row(SIDE.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                StatTile("Longest no-spend run", count(stats.longestQuietRun, "day"), "in a row", Modifier.weight(1f))
                StatTile("Expenses a day", "%.1f".format(expenses.size.toFloat() / stats.days), "on average", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FixedPanel(everyday: Long, spent: Long, money: MoneyFormat) {
    val fixed = spent - everyday
    Panel(SIDE, "Fixed and everyday", "Rent and bills, against everything else") {
        SplitBar(
            listOf(Ink.before to fixed, Ink.mark to everyday),
            "Rent and bills ${percent(fixed, spent)}, everyday ${percent(everyday, spent)}",
        )
        Spacer(Modifier.height(12.dp))
        listOf(Triple(Ink.before, "Rent and bills", fixed), Triple(Ink.mark, "Everyday", everyday)).forEach { (color, label, amount) ->
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(color, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Quiet(percent(amount, spent))
                Spacer(Modifier.width(12.dp))
                Text(money.full(amount), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

private data class Bar(val label: String, val amountMinor: Long, val detail: String)

/** Bars with the figures for one of them written above: the tallest, until you tap another. */
@Composable
private fun PickPanel(title: String, note: String, bars: List<Bar>, money: MoneyFormat) {
    var picked by remember(bars) { mutableStateOf<Int?>(null) }
    val shown = picked ?: bars.indices.maxBy { bars[it].amountMinor }
    Panel(SIDE, title, note) {
        BigMoney(money.full(bars[shown].amountMinor), MaterialTheme.typography.headlineMedium)
        Quiet(bars[shown].detail)
        Spacer(Modifier.height(16.dp))
        ColumnChart(
            bars.map { Column(it.label, it.amountMinor) }, shown, { picked = it }, money::axis,
            bars.joinToString { "${it.label} ${money.full(it.amountMinor)}" }, height = 150.dp,
        )
    }
}

// Trends

@Composable
private fun Trends(months: List<MonthSummary>, now: Long, money: MoneyFormat) {
    val expenses = remember(months) { months.flatMap { it.expenses } }
    val weekdays = remember(months) { weekdayAverages(months, now, ZoneId.systemDefault()) }
    Page {
        if (expenses.isEmpty()) {
            item { Nothing("Trends appear once you've added a few expenses.") }
            return@Page
        }
        item { MonthsPanel(months, money) }
        if (months.size > 1) item { GroupsOverTime(months, money) }
        val aWeekIn = now - months.first().month.startedAt >= 7 * 86_400_000L
        if (aWeekIn && weekdays.any { it.second > 0 }) item { WeekdayPanel(weekdays, money) }
        item {
            Panel(SIDE, "Top items", "Added up across every month") {
                itemTotals(expenses).take(8).forEach {
                    ListRow(it.title, "${it.category.label} · ${count(it.count, "time")}", money.full(it.totalMinor), tile = { IconTile(it.category) })
                }
            }
        }
        val people = receivedByPerson(months.flatMap { it.entries })
        if (people.isNotEmpty()) item {
            Panel(SIDE, "Received from people", "Added up across every month") {
                people.forEach { (name, total) ->
                    val times = months.sumOf { m -> m.entries.count { it.isIncome && it.title.trim().equals(name.trim(), true) } }
                    ListRow(name, count(times, "time"), money.full(total), amountColor = Ink.good, tile = { PersonTile(name) })
                }
            }
        }
    }
}

@Composable
private fun MonthsPanel(months: List<MonthSummary>, money: MoneyFormat) {
    val window = months.takeLast(8)
    val finished = window.filter { it.month.endedAt != null }
    var picked by remember(months.size) { mutableStateOf<Int?>(null) }
    val average = finished.map { it.spentMinor }.average().takeIf { finished.isNotEmpty() }?.toLong()
    Panel(SIDE, "Month by month") {
        if (window.size == 1) {
            Text("Your months get compared here once the next salary arrives.", color = Ink.muted, style = MaterialTheme.typography.bodyMedium)
            return@Panel
        }
        val shown = picked?.let(window::get)
        BigMoney(money.full(shown?.spentMinor ?: average ?: 0), MaterialTheme.typography.headlineMedium)
        Quiet(shown?.let { "spent ${it.month.range()}" } ?: "spent in a typical finished month")
        Spacer(Modifier.height(16.dp))
        ColumnChart(
            window.map { Column(dateOf(it.month.startedAt).short(), it.spentMinor) },
            picked, { picked = if (picked == it) null else it }, money::axis,
            window.joinToString(prefix = "Spent per month: ") { "${it.month.range()} ${money.full(it.spentMinor)}" },
            average = average?.takeIf { finished.size > 1 }?.let { it to "Average ${money.axis(it)}" },
        )
        Spacer(Modifier.height(12.dp))
        window.reversed().forEach { m ->
            ListRow(
                m.month.range(), "${money.full(m.month.salaryMinor + m.receivedMinor)} came in",
                "${money.full(m.spentMinor)} spent",
                under = {
                    val kept = m.month.salaryMinor + m.receivedMinor - m.spentMinor
                    Text(
                        if (kept >= 0) "${money.full(kept)} kept" else "${money.full(-kept)} over",
                        style = MaterialTheme.typography.bodySmall, color = if (kept >= 0) Ink.good else Ink.bad,
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupsOverTime(months: List<MonthSummary>, money: MoneyFormat) {
    val window = months.takeLast(8)
    val slices = remember(months) { window.map { slicesOf(it.expenses) } }
    var picked by remember(months.size) { mutableStateOf<Int?>(null) }
    // The joined neutral slice can go by different names in different months.
    val legend = remember(slices) {
        slices.flatten().groupBy { it.color }.map { (color, same) -> Slice(same.map { it.label }.distinct().singleOrNull() ?: "The rest", color, 0) }
            .sortedBy { key -> CHART_ORDER.indexOfFirst { it.color == key.color }.let { if (it < 0) CHART_ORDER.size else it } }
    }
    Panel(SIDE, "Groups over time", "Tap a month to see its groups") {
        ColumnChart(
            window.mapIndexed { i, m -> Column(dateOf(m.month.startedAt).short(), m.spentMinor, slices[i]) },
            picked, { picked = if (picked == it) null else it }, money::axis,
            window.indices.joinToString(". ") { i -> "${window[i].month.range()}: " + slices[i].joinToString { "${it.label} ${money.full(it.amountMinor)}" } },
            height = 220.dp,
        )
        Spacer(Modifier.height(14.dp))
        val shown = picked?.let(window::getOrNull)
        if (shown != null) {
            Text(shown.month.range(), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shown == null) legend.forEach { LegendKey(it.color, it.label) }
            else slices[window.indexOf(shown)].forEach { LegendKey(it.color, "${it.label} ${money.full(it.amountMinor)}") }
        }
    }
}

@Composable
private fun WeekdayPanel(weekdays: List<Pair<java.time.DayOfWeek, Long>>, money: MoneyFormat) {
    var picked by remember { mutableStateOf<Int?>(null) }
    val top = weekdays.indices.maxBy { weekdays[it].second }
    val shown = weekdays[picked ?: top]
    fun name(style: TextStyle, day: java.time.DayOfWeek) = day.getDisplayName(style, Locale.getDefault())
    Panel(SIDE, "By day of the week", "Average for each day, without rent and bills") {
        BigMoney(money.full(round(shown.second)), MaterialTheme.typography.headlineMedium)
        Quiet(if (picked == null) "on ${name(TextStyle.FULL, shown.first)}s, your priciest day" else "on a typical ${name(TextStyle.FULL, shown.first)}")
        Spacer(Modifier.height(16.dp))
        ColumnChart(
            weekdays.map { Column(name(TextStyle.SHORT, it.first), it.second) },
            picked ?: top, { picked = if (picked == it) null else it }, money::axis,
            weekdays.joinToString { "${name(TextStyle.FULL, it.first)} ${money.full(round(it.second))}" }, height = 150.dp,
        )
    }
}

// History

private const val ALL = "ALL"
private const val SPENT = "SPENT"
private const val RECEIVED = "RECEIVED"

@Composable
private fun History(months: List<MonthSummary>, period: Period, onPick: () -> Unit, money: MoneyFormat, onEntry: (Entry) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ALL) }
    val searching = query.isNotBlank()
    val pool = if (searching) remember(months) { months.flatMap { it.entries }.sortedByDescending { it.at } } else period.stats.summary.entries
    val groups = Category.entries.filter { c -> pool.any { !it.isIncome && Category.of(it.category) == c } }
    val active = if (filter in listOf(ALL, SPENT, RECEIVED) || groups.any { it.name == filter }) filter else ALL
    val results = pool.filter { e ->
        val matchesFilter = when (active) {
            ALL -> true
            SPENT -> !e.isIncome
            RECEIVED -> e.isIncome
            else -> !e.isIncome && Category.of(e.category).name == active
        }
        matchesFilter && (!searching || e.title.contains(query.trim(), ignoreCase = true))
    }

    Column {
        DropField(
            query, { query = it }, "Search every month", SIDE,
            leading = { Icon(Icons.Rounded.Search, null, tint = Ink.muted) },
            trailing = if (query.isEmpty()) null else { { IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Clear search") } } },
        )
        // A search covers every month, so there are no dates to pick.
        if (!searching) PeriodPager(period, onPick)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = EDGE, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("All", active == ALL) { filter = ALL }
            Chip("Spent", active == SPENT) { filter = SPENT }
            Chip("Received", active == RECEIVED) { filter = RECEIVED }
            groups.forEach { c -> Chip(c.label, active == c.name, c) { filter = c.name } }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                val spent = results.filter { !it.isIncome }.total()
                val received = results.filter { it.isIncome }.total()
                Text(
                    when {
                        results.isEmpty() -> if (searching) "No matches for \"${query.trim()}\"." else "Nothing here in these dates."
                        else -> listOfNotNull(
                            count(results.size, "item"), "${money.full(spent)} spent".takeIf { spent > 0 }, "${money.full(received)} received".takeIf { received > 0 },
                        ).joinToString(" · ")
                    },
                    SIDE.padding(vertical = 6.dp), overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = Ink.muted,
                )
            }
            results.groupBy { dateOf(it.at) }.forEach { (day, entries) ->
                item(key = "day-$day") {
                    Row(SIDE.padding(top = 14.dp, bottom = 2.dp)) {
                        Text(dayName(day), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Ink.muted)
                        val spent = entries.filter { !it.isIncome }.total()
                        if (spent > 0) Text(money.full(spent), style = MaterialTheme.typography.labelMedium, color = Ink.muted)
                    }
                }
                items(entries, key = { it.id }) { EntryRow(it, money, SIDE) { onEntry(it) } }
            }
        }
    }
}
