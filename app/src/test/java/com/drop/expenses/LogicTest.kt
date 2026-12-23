package com.drop.expenses

import com.drop.expenses.data.*
import com.drop.expenses.sort.*
import com.drop.expenses.ui.axisTop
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
        assertEquals(listOf("Anu" to 200L, "Rahul" to 150L), summary.single().byPerson)
    }

    @Test fun `every expense lands in exactly one bar`() {
        val entries = listOf(spend(1, 10, day(0)), spend(1, 20, day(3)), spend(1, 5, day(3)))
        val short = summarize(listOf(Month(1, day(0), 0)), entries).single()
        assertEquals(listOf(10L, 0L, 0L, 25L, 0L), spendingOverTime(short, day(4), ZoneOffset.UTC).map { it.amountMinor })
        val long = summarize(listOf(Month(1, day(0), 0, day(80))), entries + spend(1, 7, day(80))).single()
        val weeks = spendingOverTime(long, day(200), ZoneOffset.UTC)
        assertEquals(12, weeks.size)
        assertEquals(42L, weeks.sumOf { it.amountMinor })
    }

    @Test fun `axis tops are tidy and never below the data`() {
        for (n in listOf(0L, 1L, 100L, 101L, 999L, 1000L, 1001L, 45_000L, 123_456_789L)) assertTrue("$n", axisTop(n) >= n)
        assertEquals(50_000L, axisTop(45_000))
    }

    @Test fun `a correction beats the rules and the newest one wins`() {
        assertEquals(Sorted(Category.FOOD, Step.RULE), Sorter().sort("Swiggy"))
        val taught = Sorter(listOf("swiggy" to Category.OTHER, "swiggy" to Category.GROCERIES))
        assertEquals(Sorted(Category.GROCERIES, Step.CORRECTION), taught.sort(" SWIGGY! "))
    }

    @Test fun `text without words is left as other`() {
        listOf("", "123", "!!!", "😀").forEach { assertEquals(Category.OTHER, Sorter(meaning = TestModel.matcher).sort(it).category) }
    }
}
