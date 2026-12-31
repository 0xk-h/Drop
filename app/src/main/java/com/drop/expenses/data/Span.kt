package com.drop.expenses.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What a stretch of time is compared with, such as "month before". [last] is its everyday name. */
class Versus(val period: String, partial: Boolean, last: String? = null) {
    val label = when {
        !partial -> "the $period"
        last != null -> "this point $last"
        else -> "this point in the $period"
    }
    /** To follow "higher than". */
    val than = if (partial) "by $label" else label
}

/** Any run of days you pick, both ends included. It may run past today. */
data class Span(val from: LocalDate, val to: LocalDate) {
    val days = ChronoUnit.DAYS.between(from, to).toInt() + 1

    /** How many calendar months this is exactly, or null. */
    val wholeMonths: Int? =
        if (from.dayOfMonth == 1 && to.dayOfMonth == to.lengthOfMonth()) (ChronoUnit.MONTHS.between(from, to) + 1).toInt() else null

    /** The stretch of the same length just before or after. Whole months stay whole. */
    fun moved(steps: Long): Span {
        val months = wholeMonths ?: return Span(from.plusDays(steps * days), to.plusDays(steps * days))
        val start = from.plusMonths(steps * months)
        return Span(start, start.plusMonths(months.toLong()).minusDays(1))
    }

    fun versus(today: LocalDate): Versus {
        val partial = to > today
        val months = wholeMonths
        return when {
            months == 1 -> Versus("month before", partial, "last month")
            months == 12 && from.monthValue == 1 -> Versus("year before", partial, "last year")
            months != null -> Versus("$months months before", partial)
            days == 1 -> Versus("day before", partial)
            else -> Versus("$days days before", partial)
        }
    }

    /**
     * Everything in these days as if it were one month. The salary is whatever arrived in them,
     * and days before [firstDay], when tracking began, are left off so they don't count as no-spend days.
     */
    fun summary(months: List<MonthSummary>, firstDay: LocalDate, today: LocalDate, zone: ZoneId): MonthSummary {
        val start = maxOf(from, firstDay)
        fun Long.within() = dateAt(this, zone) in start..to
        return MonthSummary(
            Month(
                startedAt = start.atStartOfDay(zone).toInstant().toEpochMilli(),
                salaryMinor = months.filter { it.month.startedAt.within() }.sumOf { it.month.salaryMinor },
                endedAt = if (to >= today) null else to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1,
            ),
            carriedMinor = 0,
            entries = months.flatMap { it.entries }.filter { it.at.within() }.sortedByDescending { it.at },
        )
    }

    fun stats(months: List<MonthSummary>, now: Long, zone: ZoneId): MonthStats {
        val firstDay = dateAt(months.first().month.startedAt, zone)
        val today = dateAt(now, zone)
        // Comparing with days before tracking began would make everything look like a rise.
        val before = moved(-1).takeIf { it.from >= firstDay }?.summary(months, firstDay, today, zone)
        return MonthStats(summary(months, firstDay, today, zone), before, now, zone, versus(today))
    }
}
