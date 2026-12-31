package com.drop.expenses.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

fun millisAt(date: LocalDate, time: LocalTime, zone: ZoneId): Long = date.atTime(time).atZone(zone).toInstant().toEpochMilli()

/** The salary month a moment belongs to: the last one started by then. Null before the first. */
fun List<Month>.monthAt(at: Long): Month? = filter { it.startedAt <= at }.maxByOrNull { it.startedAt }

/**
 * Where something dated [date] belongs, and its exact time. The day a salary arrives counts as
 * the new month, and nothing can go before the first month.
 */
fun List<Month>.place(date: LocalDate, time: LocalTime, zone: ZoneId): Pair<Month, Long> {
    val month = filter { dateAt(it.startedAt, zone) <= date }.maxByOrNull { it.startedAt } ?: minBy { it.startedAt }
    return month to maxOf(millisAt(date, time, zone), month.startedAt)
}
