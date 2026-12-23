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
}
