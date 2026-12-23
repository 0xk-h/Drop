package com.drop.expenses.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** A month with its numbers worked out. */
data class MonthSummary(
    val month: Month,
    /** Left over from the month before; negative if that month was overspent. */
    val carriedMinor: Long,
    /** Newest first. */
    val entries: List<Entry>,
) {
    val expenses = entries.filter { !it.isIncome }
    val spentMinor = expenses.sumOf { it.amountMinor }
    val receivedMinor = entries.filter { it.isIncome }.sumOf { it.amountMinor }
    val leftMinor = carriedMinor + month.salaryMinor + receivedMinor - spentMinor

    /** Biggest first. */
    val byCategory: List<Pair<Category, List<Entry>>> =
        expenses.groupBy { Category.of(it.category) }.toList().sortedByDescending { (_, e) -> e.sumOf { it.amountMinor } }

    val byPerson: List<Pair<String, Long>> =
        entries.filter { it.isIncome }
            .groupBy { it.title.trim().lowercase() }.values
            .map { list -> list.first().title to list.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }
}

/** Oldest first. Leftovers are recalculated each time, so fixing an old expense fixes every later month. */
fun summarize(months: List<Month>, entries: List<Entry>): List<MonthSummary> {
    val byMonth = entries.groupBy { it.monthId }
    var carried = 0L
    return months.sortedBy { it.id }.map { month ->
        MonthSummary(month, carried, byMonth[month.id].orEmpty()).also { carried = it.leftMinor }
    }
}

data class Bucket(val from: LocalDate, val to: LocalDate, val amountMinor: Long)

/** Spending per day, or per week once a month has run too long for daily bars to be readable. */
fun spendingOverTime(summary: MonthSummary, now: Long, zone: ZoneId): List<Bucket> {
    fun day(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val first = day(summary.month.startedAt)
    val last = maxOf(first, day(summary.month.endedAt ?: now))
    val step = if (ChronoUnit.DAYS.between(first, last) >= 45) 7L else 1L
    val totals = summary.expenses.groupBy { ChronoUnit.DAYS.between(first, day(it.at)) / step }
        .mapValues { (_, e) -> e.sumOf { it.amountMinor } }
    return (0..ChronoUnit.DAYS.between(first, last) / step).map { i ->
        val from = first.plusDays(i * step)
        Bucket(from, minOf(last, from.plusDays(step - 1)), totals[i] ?: 0)
    }
}
