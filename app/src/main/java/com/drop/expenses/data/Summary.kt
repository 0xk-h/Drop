package com.drop.expenses.data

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
    /** Everything there was to spend this month. */
    val availableMinor = carriedMinor + month.salaryMinor + receivedMinor
    val leftMinor = availableMinor - spentMinor
}

/** Oldest first. Leftovers are recalculated each time, so fixing an old expense fixes every later month. */
fun summarize(months: List<Month>, entries: List<Entry>): List<MonthSummary> {
    val byMonth = entries.groupBy { it.monthId }
    var carried = 0L
    return months.sortedWith(compareBy({ it.startedAt }, { it.id })).map { month ->
        MonthSummary(month, carried, byMonth[month.id].orEmpty()).also { carried = it.leftMinor }
    }
}
