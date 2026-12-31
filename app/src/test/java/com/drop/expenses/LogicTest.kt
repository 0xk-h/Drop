package com.drop.expenses

import com.drop.expenses.data.*
import com.drop.expenses.sort.*
import com.drop.expenses.ui.axisTop
import com.drop.expenses.ui.sliceAt
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    private fun day(n: Int) = Instant.parse("2026-01-01T10:00:00Z").plusSeconds(n * 86_400L).toEpochMilli()
    private fun spend(month: Long, amount: Long, at: Long = day(0), category: Category = Category.FOOD) =
        Entry(monthId = month, title = "x", amountMinor = amount, isIncome = false, at = at, category = category.name)
    private fun receive(month: Long, from: String, amount: Long) =
        Entry(monthId = month, title = from, amountMinor = amount, isIncome = true, at = day(0))

    @Test fun `amounts are read as typed`() {
        assertEquals(120_000L, parseAmount("1,200"))
        assertEquals(10_000_050L, parseAmount("1,00,000.50"))
        assertEquals(1_250L, parseAmount("12,5"))
        assertEquals(50L, parseAmount(".5"))
        assertEquals(500L, parseAmount("5."))
        listOf("", "0", "0.00", ".", "1.234", "1.2.3", "-5", "abc", "99999999999").forEach { assertNull(it, parseAmount(it)) }
    }

    @Test fun `edit box amounts survive a round trip`() {
        listOf(1L, 50L, 100L, 12_345L, 10_000_000L).forEach { assertEquals(it, parseAmount(plainAmount(it))) }
    }

    @Test fun `leftover and overspending carry into later months`() {
        val months = listOf(Month(1, day(0), 1000, day(30)), Month(2, day(30), 500, day(60)), Month(3, day(60), 100))
        val result = summarize(months, listOf(spend(1, 700), receive(1, "Rahul", 200), spend(2, 1500), spend(3, 50)))
        assertEquals(listOf(0L, 500L, -500L), result.map { it.carriedMinor })
        assertEquals(listOf(500L, -500L, -450L), result.map { it.leftMinor })
    }

    @Test fun `money from one person is added up whatever the capitals`() {
        val summary = summarize(listOf(Month(1, day(0), 0)), listOf(receive(1, "Rahul", 100), receive(1, "rahul ", 50), receive(1, "Anu", 200)))
        assertEquals(listOf("Anu" to 200L, "Rahul" to 150L), receivedByPerson(summary.single().entries))
    }

    @Test fun `axis tops are tidy and never below the data`() {
        for (n in listOf(0L, 1L, 100L, 101L, 999L, 1000L, 1001L, 45_000L, 123_456_789L)) assertTrue("$n", axisTop(n) >= n)
        assertEquals(60_000L, axisTop(45_000))
    }

    @Test fun `a correction beats the rules and the newest one wins`() {
        assertEquals(Sorted(Category.FOOD, Step.RULE), Sorter().sort("Swiggy"))
        val taught = Sorter(listOf("swiggy" to Category.OTHER, "swiggy" to Category.GROCERIES))
        assertEquals(Sorted(Category.GROCERIES, Step.CORRECTION), taught.sort(" SWIGGY! "))
    }

    @Test fun `text without words is left as other`() {
        listOf("", "123", "!!!", "😀").forEach { assertEquals(Category.OTHER, Sorter(meaning = TestModel.matcher).sort(it).category) }
    }

    private val lastMonth = Month(1, day(0), 0, day(30))
    private fun stats(entries: List<Entry>, now: Int, end: Int? = null): MonthStats {
        val months = summarize(listOf(lastMonth, Month(2, day(30), 0, end?.let(::day))), entries)
        return MonthStats(months[1], months[0], day(now), ZoneOffset.UTC)
    }

    @Test fun `a running month is compared with the same days of the last one`() {
        val entries = listOf(spend(1, 100, day(1)), spend(1, 900, day(20)), spend(2, 150, day(31)))
        val running = stats(entries, now = 34)
        assertEquals(5, running.days)
        assertEquals(50L, running.changeMinor)
        assertEquals(100L, running.groups.single().beforeMinor)
        assertEquals(-850L, stats(entries, now = 90, end = 34).changeMinor)
    }

    @Test fun `daily figures add up to the month`() {
        val s = stats(listOf(spend(2, 10, day(30)), spend(2, 20, day(33)), spend(2, 5, day(33))), now = 34)
        assertEquals(listOf(10L, 0L, 0L, 25L, 0L), s.daily)
        assertEquals(3, s.quietDays)
        assertEquals(3, s.biggestDay?.index)
        assertEquals(2, s.entriesOn(3).size)
    }

    @Test fun `insights point out rises, falls and repeats`() {
        val entries = listOf(
            spend(1, 5000, day(1), Category.TRAVEL), spend(1, 100, day(1)),
            spend(2, 700, day(31)), spend(2, 700, day(32)), spend(2, 700, day(33)),
        )
        val s = stats(entries, now = 34)
        val text = s.insights { "$it" }.map { it.text }
        assertTrue("$text", "Food is 2000 higher than by this point last month." in text)
        assertTrue("$text", "Travel is 5000 lower than by this point last month." in text)
        assertTrue("$text", "You bought x 3 times, 2100 in total." in text)
        assertTrue(stats(emptyList(), now = 34).insights { "$it" }.isEmpty())
    }

    @Test fun `weekday averages count quiet days and skip rent`() {
        // 1 January 2026 is a Thursday; two weeks hold two of each day, plus a third Thursday.
        val month = summarize(
            listOf(Month(1, day(0), 0, day(14))),
            listOf(spend(1, 300, day(0)), spend(1, 9000, day(0), Category.RENT), spend(1, 50, day(1))),
        )
        val byDay = weekdayAverages(month, day(14), ZoneOffset.UTC).toMap()
        assertEquals(100L, byDay[java.time.DayOfWeek.THURSDAY])
        assertEquals(25L, byDay[java.time.DayOfWeek.FRIDAY])
        assertEquals(0L, byDay[java.time.DayOfWeek.MONDAY])
    }

    @Test fun `same item is added up whatever the capitals`() {
        val items = itemTotals(listOf(spend(1, 10).copy(title = "Uber"), spend(1, 20).copy(title = "uber "), spend(1, 25).copy(title = "ola")))
        assertEquals(listOf("Uber" to 30L, "ola" to 25L), items.map { it.title to it.totalMinor })
    }

    @Test fun `tapping the pie finds the right slice`() {
        val amounts = listOf(25L, 0L, 50L, 25L)
        assertEquals(listOf(0, 2, 2, 3, 3), listOf(0f, 0.25f, 0.7f, 0.76f, 1f).map { sliceAt(amounts, it) })
        assertNull(sliceAt(listOf(0L), 0.5f))
    }

    @Test fun `weeks and no-spend runs follow the days`() {
        val s = stats(listOf(spend(2, 10, day(30)), spend(2, 20, day(34)), spend(2, 5, day(38))), now = 39)
        assertEquals(listOf(30L, 5L), s.weekly)
        assertEquals(3, s.longestQuietRun)
    }

    @Test fun `every expense falls in one part of the day`() {
        val midnight = Instant.parse("2026-01-01T00:00:00Z")
        val entries = (0..23).map { spend(1, 1, midnight.plusSeconds(it * 3600L).toEpochMilli()) }
        assertEquals(listOf(7, 5, 5, 7), byDayPart(entries, ZoneOffset.UTC).map { it.second.size })
    }

    @Test fun `every expense falls in one price band`() {
        val entries = listOf(50L, 100L, 25_000L, 30_000L, 50_000L, 100_000L, 9_000_000_000L).map { spend(1, it) }
        val bands = sizeBands(entries)
        assertEquals(entries.size, bands.sumOf { it.entries.size })
        assertEquals(listOf(0L, 20_000L, 50_000L, 100_000L, 200_000L), bands.map { it.fromMinor })
        assertEquals(1, sizeBands(listOf(spend(1, 1))).sumOf { it.entries.size })
        assertEquals(1, sizeBands(listOf(spend(1, 999_999_999_999L))).sumOf { it.entries.size })
        assertTrue(sizeBands(emptyList()).isEmpty())
    }

    private fun date(text: String) = java.time.LocalDate.parse(text)

    @Test fun `whole months move by months and other ranges by days`() {
        val march = Span(date("2026-03-01"), date("2026-03-31"))
        assertEquals(Span(date("2026-02-01"), date("2026-02-28")), march.moved(-1))
        assertEquals(march, march.moved(-1).moved(1))
        val year = Span(date("2026-01-01"), date("2026-12-31"))
        assertEquals(Span(date("2025-01-01"), date("2025-12-31")), year.moved(-1))
        assertEquals(Span(date("2026-03-03"), date("2026-03-09")), Span(date("2026-03-10"), date("2026-03-16")).moved(-1))
        assertEquals("this point last month", march.versus(date("2026-03-10")).label)
        assertEquals("the month before", march.versus(date("2026-03-31")).label)
        assertEquals("the year before", year.versus(date("2027-01-01")).label)
        assertEquals("the 7 days before", Span(date("2026-03-10"), date("2026-03-16")).versus(date("2026-03-16")).label)
    }

    @Test fun `a range reaches across salary months and includes both ends`() {
        val months = summarize(
            listOf(Month(1, day(0), 1000, day(30)), Month(2, day(30), 500)),
            listOf(spend(1, 1, day(9)), spend(1, 10, day(10)), spend(1, 20, day(29)), spend(2, 40, day(31)), spend(2, 80, day(32))),
        )
        val first = date("2026-01-01")
        val s = Span(first.plusDays(10), first.plusDays(31)).stats(months, day(40), ZoneOffset.UTC)
        assertEquals(70L, s.summary.spentMinor)
        assertEquals(500L, s.summary.availableMinor)
        assertEquals(22, s.days)
        assertEquals(listOf(10L, 40L), listOf(s.daily.first(), s.daily.last()))
        assertNull("nothing was tracked that far back", s.changeMinor)
        assertEquals(1L, Span(first.plusDays(10), first.plusDays(19)).stats(months, day(40), ZoneOffset.UTC).beforeMinor)
    }

    @Test fun `days before tracking began and days to come are not counted`() {
        val months = summarize(listOf(Month(1, day(10), 0)), listOf(spend(1, 100, day(12))))
        val s = Span(date("2026-01-01"), date("2026-12-31")).stats(months, day(19), ZoneOffset.UTC)
        assertEquals(10, s.days)
        assertEquals(10L, s.averageDayMinor)
        assertTrue(s.running)
    }

    @Test fun `bars for days, weeks and months hold every rupee once`() {
        val daily = List(100) { it + 1L }
        val from = date("2026-01-30")
        for (grain in Grain.entries) assertEquals(daily.sum(), buckets(daily, from, grain).sumOf { it.totalMinor })
        val months = buckets(daily, from, Grain.MONTH)
        assertEquals(listOf("2026-01-30", "2026-02-01", "2026-03-01", "2026-04-01", "2026-05-01"), months.map { "${it.from}" })
        assertEquals(listOf(3L, 462L), months.take(2).map { it.totalMinor })
        assertEquals(15, buckets(daily, from, Grain.WEEK).size)
        // Only February, March and April are whole.
        assertEquals(months.subList(1, 4).sumOf { it.totalMinor } / 3, typical(months, Grain.MONTH))
        assertEquals(3L, typical(buckets(listOf(1, 2), from, Grain.WEEK), Grain.WEEK))
        for (days in 2..3000) assertTrue("$days", grainsFor(days).isNotEmpty())
    }

    @Test fun `a dated entry goes to the salary month it falls in`() {
        val months = listOf(Month(1, day(0), 0, day(10)), Month(2, day(10), 0))
        val early = java.time.LocalTime.of(1, 0)
        fun put(n: Long) = months.place(date("2026-01-01").plusDays(n), early, ZoneOffset.UTC).let { it.first.id to it.second }
        assertEquals(1L, put(9).first)
        assertEquals(day(9) - 9 * 3_600_000L, put(9).second)
        assertEquals("salary day is the new month's, from the moment it began", 2L to day(10), put(10))
        assertEquals(2L, put(12).first)
        assertEquals("nothing goes before the first month", 1L to day(0), put(-5))
        for (n in -5L..12L) assertEquals(put(n).first, months.monthAt(put(n).second)?.id)
        assertNull(months.monthAt(day(-1)))
    }
}
