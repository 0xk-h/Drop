package com.drop.expenses

import com.drop.expenses.data.*
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(text: String) = Instant.parse("${text}Z").toEpochMilli()
    private val now = at("2026-12-31T10:00:00")
    private fun entry(title: String, amount: Long, at: Long, category: Category? = Category.FOOD, income: Boolean = false) =
        Entry(monthId = 0, title = title, amountMinor = amount, isIncome = income, at = at, category = category?.name)

    private val backup = Backup(
        "INR",
        listOf(Month(startedAt = at("2026-11-01T04:00:00"), salaryMinor = 5_000_050), Month(startedAt = at("2026-12-01T04:00:00"), salaryMinor = 0)),
        listOf(
            entry("Tea, \"special\"; hot", 1_050, at("2026-11-01T04:00:00")), entry("=1+1", 100, at("2026-11-02T20:00:00")),
            entry("'quoted", 100, at("2026-11-03T04:00:00")), entry("two\nlines", 9_999_999_999, at("2026-11-04T04:00:00"), Category.RENT),
            entry("चाय ☕", 5, at("2026-12-02T04:00:00"), null), entry("Rahul", 20_000, at("2026-12-03T04:00:00"), null, income = true),
        ),
        listOf(Correction("swiggy", "GROCERIES", at("2026-12-04T04:00:00"))),
    )
    private fun read(text: String) = readCsv(text, now, zone)
    private fun plan(file: Backup, here: Backup = Backup(null, emptyList(), emptyList(), emptyList())) =
        planImport(file, here.months, here.entries, here.corrections, zone)
    private fun failure(text: String) = assertThrows(BadFile::class.java) { read(text) }.message!!

    @Test fun `what's exported comes back the same`() = assertEquals(backup, read(writeCsv(backup, zone)))

    @Test fun `formulas are defused in the file`() = assertTrue(writeCsv(backup, zone).contains(",'=1+1,"))

    @Test fun `importing twice adds nothing, and only the missing part is added`() {
        assertTrue(plan(backup, backup).isEmpty)
        assertEquals(backup.entries.size, plan(backup, backup).alreadyHere)
        // Saved times have milliseconds that the file doesn't.
        val precise = backup.copy(entries = backup.entries.map { it.copy(at = it.at + 7) }, months = backup.months.map { it.copy(startedAt = it.startedAt + 7) })
        assertTrue(plan(backup, precise).isEmpty)
        val partly = plan(backup, backup.copy(months = backup.months.take(1), entries = backup.entries.drop(2)))
        assertEquals(backup.months.drop(1), partly.months)
        assertEquals(backup.entries.take(2), partly.entries)
    }

    @Test fun `two identical purchases both count`() {
        val twice = backup.copy(entries = List(2) { backup.entries[0] })
        assertEquals(2, plan(twice).entries.size)
        assertEquals(1, plan(twice, backup).entries.size)
    }

    @Test fun `entries older than any salary get a month of their own`() {
        val early = plan(Backup(null, emptyList(), listOf(entry("x", 1, at("2026-10-05T04:00:00"))), emptyList()), backup)
        assertTrue(early.monthWithoutSalary)
        assertEquals(listOf(0L to at("2026-10-04T18:30:00")), early.months.map { it.salaryMinor to it.startedAt })
        assertFalse(plan(backup).monthWithoutSalary)
    }

    @Test fun `files saved again by a spreadsheet still work`() {
        val excel = read("Date;Time;Type;Item;Group;Amount;Currency\n05/11/2026;9:30:00 AM;spent;Tea;food;10,5;INR\n25/11/2026;14:05;Received;Anu;;1,200.00;INR\n;;;;;;\n")
        assertEquals(listOf(at("2026-11-05T04:00:00") to 1_050L, at("2026-11-25T08:35:00") to 120_000L), excel.entries.map { it.at to it.amountMinor })
        assertEquals("FOOD", excel.entries[0].category)
        val american = read("Date,Type,Item,Amount\n11/05/2026,Spent,Tea,1\n11/25/2026,Spent,Tea,1")
        assertEquals(at("2026-11-05T06:30:00"), american.entries[0].at)
    }

    @Test fun `bad files are refused with the row to look at`() {
        assertTrue(failure("hello").contains("doesn't look like"))
        assertTrue(failure("").contains("doesn't look like"))
        val head = "Date,Type,Item,Amount\n2026-11-01,Spent,Tea,10\n"
        assertTrue(failure(head + "2026-11-02,Spent,Tea,ten").startsWith("Row 3 has an amount"))
        assertTrue(failure(head + "2026-02-31,Spent,Tea,1").startsWith("Row 3 has a date"))
        assertTrue(failure(head + "2027-01-01,Spent,Tea,1").contains("future"))
        assertTrue(failure(head + "2026-11-02,Lent,Tea,1").contains("type"))
        assertTrue(failure(head + "2026-11-02,Spent,,1").contains("no item"))
        assertTrue(failure(head + "2026-11-02,Spent,\"Tea,1").contains("damaged"))
    }
}
