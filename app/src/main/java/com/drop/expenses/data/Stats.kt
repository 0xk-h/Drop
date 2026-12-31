package com.drop.expenses.data

import com.drop.expenses.sort.normalize
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

fun dateAt(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

fun List<Entry>.total(): Long = sumOf { it.amountMinor }

data class GroupTotal(val category: Category, val entries: List<Entry>, /** Null when there's no earlier month. */ val beforeMinor: Long?) {
    val totalMinor = entries.total()
}

data class ItemTotal(val title: String, val category: Category, val count: Int, val totalMinor: Long)

/** Rent and bills land on fixed dates, so they'd drown out everyday habits. */
private val FIXED = setOf(Category.RENT, Category.BILLS)
fun Entry.isEveryday() = !isIncome && Category.of(category) !in FIXED

/**
 * One month in detail, next to the month before. While a month is running it's only compared
 * with the same number of days from the earlier one.
 */
class MonthStats(
    val summary: MonthSummary,
    previous: MonthSummary?,
    private val now: Long,
    private val zone: ZoneId,
    val versus: Versus = Versus("month before", partial = summary.month.endedAt == null, last = "last month"),
) {
    val running = summary.month.endedAt == null
    /** False for dates you picked yourself, which aren't saved as a month. */
    val isSalaryMonth = summary.month.id != 0L
    val firstDay: LocalDate = dateAt(summary.month.startedAt, zone)

    /** Spending on each day of the month. */
    val daily: List<Long> = dailyTotals(summary)
    val days get() = daily.size
    val previousDaily: List<Long>? = previous?.let(::dailyTotals)

    private val comparedDays = previousDaily?.let { if (running) minOf(days, it.size) else it.size } ?: 0
    val beforeMinor: Long? = previousDaily?.take(comparedDays)?.sum()
    val changeMinor: Long? = beforeMinor?.let { summary.spentMinor - it }

    val averageDayMinor = summary.spentMinor / days
    val quietDays = daily.count { it == 0L }
    val biggestDay: IndexedValue<Long>? = daily.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }
    val biggestExpense: Entry? = summary.expenses.maxByOrNull { it.amountMinor }

    /** Biggest first. */
    val groups: List<GroupTotal> = run {
        val before = previous?.let { p ->
            val start = dateAt(p.month.startedAt, zone)
            p.expenses.filter { ChronoUnit.DAYS.between(start, dateAt(it.at, zone)) < comparedDays }
                .groupBy { Category.of(it.category) }.mapValues { it.value.total() }
        }
        summary.expenses.groupBy { Category.of(it.category) }
            .map { (category, entries) -> GroupTotal(category, entries, before?.let { it[category] ?: 0 }) }
            .sortedByDescending { it.totalMinor }
    }
    /** What dropped to nothing still counts as a change. */
    private val changes: List<Pair<Category, Long>> = run {
        val gone = previous?.expenses.orEmpty().filter {
            ChronoUnit.DAYS.between(dateAt(previous!!.month.startedAt, zone), dateAt(it.at, zone)) < comparedDays
        }.groupBy { Category.of(it.category) }.filterKeys { c -> groups.none { it.category == c } }
        groups.mapNotNull { g -> g.beforeMinor?.let { g.category to g.totalMinor - it } } + gone.map { it.key to -it.value.total() }
    }

    val weekly: List<Long> get() = daily.chunked(7) { it.sum() }

    /** The most days in a row without spending. */
    val longestQuietRun: Int = daily.fold(0 to 0) { (best, run), amount ->
        val now = if (amount == 0L) run + 1 else 0
        maxOf(best, now) to now
    }.first

    fun date(day: Int): LocalDate = firstDay.plusDays(day.toLong())
    /** The same days, counting only one group. */
    fun dailyFor(group: Category): List<Long> = dailyTotals(summary, summary.expenses.filter { Category.of(it.category) == group })
    fun entriesOn(day: Int): List<Entry> = summary.entries.filter { dateAt(it.at, zone) == date(day) }

    private fun dailyTotals(of: MonthSummary, expenses: List<Entry> = of.expenses): List<Long> {
        val first = dateAt(of.month.startedAt, zone)
        val last = maxOf(first, dateAt(of.month.endedAt ?: now, zone))
        val totals = LongArray(ChronoUnit.DAYS.between(first, last).toInt() + 1)
        for (e in expenses) {
            val day = ChronoUnit.DAYS.between(first, dateAt(e.at, zone)).toInt()
            totals[day.coerceIn(totals.indices)] += e.amountMinor
        }
        return totals.toList()
    }

    /** The few things most worth knowing, in plain words. */
    fun insights(money: (Long) -> String): List<Insight> = buildList {
        val spent = summary.spentMinor
        if (spent == 0L) return@buildList
        val since = "than ${versus.than}"
        changes.maxByOrNull { it.second }?.takeIf { it.second * 20 >= spent }?.let { (c, change) ->
            add(Insight(Insight.Kind.UP, c, "${c.label} is ${money(change)} higher $since."))
        }
        changes.minByOrNull { it.second }?.takeIf { -it.second * 20 >= spent }?.let { (c, change) ->
            add(Insight(Insight.Kind.DOWN, c, "${c.label} is ${money(-change)} lower $since."))
        }
        biggestExpense?.let { e ->
            val share = e.amountMinor * 100 / spent
            if (share >= 25 && summary.expenses.size > 1) {
                add(Insight(Insight.Kind.INFO, Category.of(e.category), "${e.title} alone was $share% of your spending."))
            }
        }
        itemTotals(summary.expenses).filter { it.count >= 3 }.maxByOrNull { it.count }?.let {
            add(Insight(Insight.Kind.INFO, it.category, "You bought ${it.title} ${it.count} times, ${money(it.totalMinor)} in total."))
        }
        weekendInsight(money)?.let(::add)
    }

    private fun weekendInsight(money: (Long) -> String): Insight? {
        val averages = weekdayAverages(listOf(summary), now, zone)
        if (days < 14) return null
        val byDay = averages.toMap()
        val weekend = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).map { byDay.getValue(it) }.average().toLong()
        val week = byDay.filterKeys { it < DayOfWeek.SATURDAY }.values.average().toLong()
        val text = when {
            weekend * 4 > week * 5 -> "Weekends cost more: about ${money(round(weekend))} a day, against ${money(round(week))} on weekdays."
            week * 4 > weekend * 5 -> "Weekdays cost more: about ${money(round(week))} a day, against ${money(round(weekend))} at weekends."
            else -> return null
        }
        return Insight(Insight.Kind.INFO, null, text)
    }
}

/** To whole rupees, dollars and so on. */
fun round(minor: Long): Long = Math.round(minor / 100.0) * 100

data class Insight(val kind: Kind, val category: Category?, val text: String) {
    enum class Kind { UP, DOWN, INFO }
}

/** Same-named expenses added together, biggest first. */
fun itemTotals(expenses: List<Entry>): List<ItemTotal> =
    expenses.groupBy { normalize(it.title).ifEmpty { it.title } }.values
        .map { same -> ItemTotal(same.first().title, Category.of(same.first().category), same.size, same.total()) }
        .sortedByDescending { it.totalMinor }

/** Biggest first, ignoring capitals and stray spaces. */
fun receivedByPerson(entries: List<Entry>): List<Pair<String, Long>> =
    entries.filter { it.isIncome }.groupBy { it.title.trim().lowercase() }.values
        .map { it.first().title to it.total() }.sortedByDescending { it.second }

/** Average everyday spending for each day of the week, Monday first. Rent and bills are left out. */
fun weekdayAverages(months: List<MonthSummary>, now: Long, zone: ZoneId): List<Pair<DayOfWeek, Long>> {
    val dates = months.flatMap { m ->
        val first = dateAt(m.month.startedAt, zone)
        val last = maxOf(first, dateAt(m.month.endedAt ?: now, zone))
        (0..ChronoUnit.DAYS.between(first, last)).map(first::plusDays)
    }.toSet()
    val occurrences = dates.groupingBy { it.dayOfWeek }.eachCount()
    val totals = months.flatMap { it.expenses }.filter { it.isEveryday() }.groupBy { dateAt(it.at, zone).dayOfWeek }
    return DayOfWeek.entries.map { it to totals[it].orEmpty().total() / (occurrences[it] ?: 1) }
}

enum class Grain(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month") }

data class Bucket(val from: LocalDate, val to: LocalDate, val totalMinor: Long)

/** The sizes of bar that suit this many days: enough bars to compare, but not too many to read. */
fun grainsFor(days: Int): List<Grain> = buildList {
    if (days in 2..62) add(Grain.DAY)
    if (days in 8..370) add(Grain.WEEK)
    if (days > 45) add(Grain.MONTH)
}

/** Weeks are counted from [firstDay]; months are calendar months, so the first and last can be part ones. */
fun buckets(daily: List<Long>, firstDay: LocalDate, grain: Grain): List<Bucket> =
    daily.withIndex().groupBy { (i, _) ->
        when (grain) {
            Grain.DAY -> i
            Grain.WEEK -> i / 7
            Grain.MONTH -> firstDay.plusDays(i.toLong()).let { it.year * 12 + it.monthValue }
        }
    }.values.map { days ->
        Bucket(firstDay.plusDays(days.first().index.toLong()), firstDay.plusDays(days.last().index.toLong()), days.sumOf { it.value })
    }

/** The average bar, leaving out part weeks and part months unless that's all there is. */
fun typical(bars: List<Bucket>, grain: Grain): Long = bars.filter {
    val span = Span(it.from, it.to)
    when (grain) { Grain.DAY -> true; Grain.WEEK -> span.days == 7; Grain.MONTH -> span.wholeMonths == 1 }
}.ifEmpty { bars }.let { full -> full.sumOf { it.totalMinor } / full.size }

enum class DayPart(val label: String, val hours: String) {
    MORNING("Morning", "5 am to noon"),
    AFTERNOON("Afternoon", "noon to 5 pm"),
    EVENING("Evening", "5 pm to 10 pm"),
    NIGHT("Night", "10 pm to 5 am");

    companion object {
        fun of(hour: Int) = when (hour) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..21 -> EVENING
            else -> NIGHT
        }
    }
}

fun byDayPart(expenses: List<Entry>, zone: ZoneId): List<Pair<DayPart, List<Entry>>> {
    val parts = expenses.groupBy { DayPart.of(Instant.ofEpochMilli(it.at).atZone(zone).hour) }
    return DayPart.entries.map { it to parts[it].orEmpty() }
}

/** Expenses from [fromMinor] up to, but not including, [toMinor]. The last band has no top. */
data class SizeBand(val fromMinor: Long, val toMinor: Long?, val entries: List<Entry>)

/** 1, 2, 5, 10, 20, 50 and so on, in whole rupees or dollars. */
private val TIDY = generateSequence(100L) { it * 10 }.take(9).flatMap { listOf(it, it * 2, it * 5) }.toList()

/** Five bands around the typical expense, so they fit any currency. */
fun sizeBands(expenses: List<Entry>): List<SizeBand> {
    if (expenses.isEmpty()) return emptyList()
    val typical = expenses.map { it.amountMinor }.sorted()[expenses.size / 2]
    val middle = TIDY.indexOfFirst { it >= typical }.let { if (it < 0) TIDY.lastIndex else it }.coerceIn(1, TIDY.size - 3)
    val edges = listOf(0L) + TIDY.subList(middle - 1, middle + 3)
    return edges.mapIndexed { i, from ->
        val to = edges.getOrNull(i + 1)
        SizeBand(from, to, expenses.filter { it.amountMinor >= from && (to == null || it.amountMinor < to) })
    }
}
