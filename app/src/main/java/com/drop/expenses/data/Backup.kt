package com.drop.expenses.data

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Currency
import java.util.Locale

/** Everything a file holds. The month ids in [entries] mean nothing until it's imported. */
data class Backup(val currency: String?, val months: List<Month>, val entries: List<Entry>, val corrections: List<Correction>)

/** Why a file can't be imported, in words for the person importing it. */
class BadFile(message: String) : Exception(message)

private const val SPENT = "Spent"
private const val RECEIVED = "Received"
private const val SALARY = "Salary"
private const val LEARNED = "Learned"
private val HEADER = listOf("Date", "Time", "Type", "Item", "Group", "Amount", "Currency")
private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)

// Writing

/** A spreadsheet of every salary, entry and remembered group, oldest first. */
fun writeCsv(backup: Backup, zone: ZoneId): String {
    fun row(at: Long, type: String, item: String, group: String, amountMinor: Long?): Pair<Long, List<String>> {
        val time = Instant.ofEpochMilli(at).atZone(zone)
        return at to listOf(
            time.toLocalDate().toString(), time.format(TIME), type, item, group,
            amountMinor?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "", if (amountMinor == null) "" else backup.currency.orEmpty(),
        )
    }
    val salaries = backup.months.map { row(it.startedAt, SALARY, SALARY, "", it.salaryMinor) }
    val entries = backup.entries.map {
        row(it.at, if (it.isIncome) RECEIVED else SPENT, it.title, it.category?.let(Category::of)?.label.orEmpty(), it.amountMinor)
    }
    val learned = backup.corrections.map { row(it.at, LEARNED, it.text, Category.of(it.category).label, null) }
    val rows = listOf(HEADER) + ((salaries + entries).sortedBy { it.first } + learned.sortedBy { it.first }).map { it.second }
    // The mark at the front makes Excel read names in any script correctly.
    return rows.joinToString("\r\n", "\uFEFF", "\r\n") { row -> row.joinToString(",") { quote(guard(it)) } }
}

private fun quote(text: String) = if (text.any { it in ",;\"\r\n" }) "\"" + text.replace("\"", "\"\"") + "\"" else text

/** Spreadsheets run anything starting like this as a formula, so it gets an apostrophe in front. */
private const val FORMULA = "=+-@'"
private fun guard(text: String) = if (text.isNotEmpty() && text[0] in FORMULA) "'$text" else text
private fun unguard(text: String) = if (text.length > 1 && text[0] == '\'' && text[1] in FORMULA) text.drop(1) else text

// Reading

/** Reads what [writeCsv] wrote, also after a spreadsheet app has saved it its own way. Fails rather than skip a row. */
fun readCsv(text: String, now: Long, zone: ZoneId): Backup {
    val rows = parseCsv(text.removePrefix("\uFEFF"))
    val header = rows.firstOrNull()?.second.orEmpty().map { it.trim().lowercase() }
    val places = HEADER.associateWith { header.indexOf(it.lowercase()) }
    val missing = listOf("Date", "Type", "Item", "Amount").filter { places.getValue(it) < 0 }
    if (missing.isNotEmpty()) throw BadFile("This doesn't look like a Drop export. It has no ${missing.joinToString()} column.")

    val body = rows.drop(1).filter { (_, cells) -> cells.any { it.isNotBlank() } }
    fun List<String>.cell(name: String) = getOrNull(places.getValue(name))?.trim().orEmpty()
    val readDate = dateReader(body.map { it.second.cell("Date") })

    val months = mutableListOf<Month>()
    val entries = mutableListOf<Entry>()
    val corrections = mutableListOf<Correction>()
    for ((line, cells) in body) {
        fun bad(why: String): Nothing = throw BadFile("Row $line $why. Nothing was imported.")
        val date = readDate(cells.cell("Date")) ?: bad("has a date that can't be read: \"${cells.cell("Date")}\"")
        val time = cells.cell("Time").let { if (it.isEmpty()) LocalTime.NOON else readTime(it) ?: bad("has a time that can't be read: \"$it\"") }
        if (date > dateAt(now, zone)) bad("is dated in the future")
        // No time given today shouldn't mean later today.
        val at = minOf(millisAt(date, time, zone), now)
        val item = unguard(cells.cell("Item"))
        val group = cells.cell("Group")
        val category = Category.entries.firstOrNull { it.label.equals(group, true) || it.name.equals(group, true) }
        fun amount() = parseAmount(cells.cell("Amount")) ?: bad("has an amount that can't be read: \"${cells.cell("Amount")}\"")
        when (cells.cell("Type").lowercase()) {
            SPENT.lowercase() -> entries += Entry(monthId = 0, title = item.ifEmpty { bad("has no item") }, amountMinor = amount(), isIncome = false, at = at, category = category?.name)
            RECEIVED.lowercase() -> entries += Entry(monthId = 0, title = item.ifEmpty { bad("has no name") }, amountMinor = amount(), isIncome = true, at = at)
            // A month can have no salary.
            SALARY.lowercase() -> months += Month(startedAt = at, salaryMinor = if (cells.cell("Amount").toDoubleOrNull() == 0.0) 0 else amount())
            LEARNED.lowercase() -> if (item.isNotEmpty() && category != null) corrections += Correction(item, category.name, at)
            else -> bad("has a type that isn't Spent, Received or Salary: \"${cells.cell("Type")}\"")
        }
    }
    val currency = body.map { it.second.cell("Currency").uppercase() }.firstOrNull { it.isNotEmpty() }
        ?.takeIf { code -> runCatching { Currency.getInstance(code) }.isSuccess }
    return Backup(currency, months, entries, corrections)
}

/** Rows with the line each one starts on. Handles quotes, and semicolons where commas are for decimals. */
private fun parseCsv(text: String): List<Pair<Int, List<String>>> {
    val first = text.lineSequence().firstOrNull().orEmpty()
    val separator = listOf(',', ';', '\t').maxBy { c -> first.count { it == c } }
    val rows = mutableListOf<Pair<Int, List<String>>>()
    var cells = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var i = 0
    fun endRow() {
        cells += cell.toString()
        cell.clear()
        // Counted in rows, as a spreadsheet numbers them.
        rows += (rows.size + 1) to cells
        cells = mutableListOf()
    }
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            quoted && c == '"' -> quoted = false
            quoted -> cell.append(c)
            c == '"' && cell.isEmpty() -> quoted = true
            c == separator -> { cells += cell.toString(); cell.clear() }
            c == '\n' -> endRow()
            c != '\r' -> cell.append(c)
        }
        i++
    }
    if (quoted) throw BadFile("The file is cut short or damaged. Nothing was imported.")
    if (cell.isNotEmpty() || cells.isNotEmpty()) endRow()
    return rows
}

/** Spreadsheets rewrite dates in their own style, so this takes the first style that reads every one of them. */
private fun dateReader(dates: List<String>): (String) -> LocalDate? {
    val monthFirst = Locale.getDefault().country == "US"
    val slashed = listOf("d/M/uuuu", "M/d/uuuu").let { if (monthFirst) it.reversed() else it }
    val styles = (listOf("uuuu-M-d", "uuuu/M/d") + slashed + slashed.map { it.replace('/', '-') } + slashed.map { it.replace("uuuu", "uu") } + listOf("d-MMM-uuuu", "d-MMM-uu"))
        .map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH).withResolverStyle(java.time.format.ResolverStyle.STRICT) }
    fun read(text: String, style: DateTimeFormatter) = runCatching { LocalDate.parse(text, style) }.getOrNull()
    val best = styles.maxBy { style -> dates.count { read(it, style) != null } }
    return { read(it, best) }
}

private val TIMES = listOf("H:mm[:ss]", "h:mm[:ss] a").map {
    DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH)
}
private fun readTime(text: String) = TIMES.firstNotNullOfOrNull { runCatching { LocalTime.parse(text, it) }.getOrNull() }

// Merging

/** What importing would add to what's here already. */
data class ImportPlan(
    val months: List<Month>, val entries: List<Entry>, val corrections: List<Correction>,
    val alreadyHere: Int,
    /** Some entries are older than every salary, so a month without one was made for them. */
    val monthWithoutSalary: Boolean,
) {
    val isEmpty get() = months.isEmpty() && entries.isEmpty() && corrections.isEmpty()
}

/** Adds only what's missing, so importing the same file twice changes nothing. Files keep whole seconds. */
fun planImport(file: Backup, months: List<Month>, entries: List<Entry>, corrections: List<Correction>, zone: ZoneId): ImportPlan {
    val starts = months.map { it.startedAt / 1000 }.toMutableSet()
    val newMonths = file.months.sortedBy { it.startedAt }.filter { starts.add(it.startedAt / 1000) }

    fun key(e: Entry) = listOf(e.at / 1000, e.title.trim(), e.amountMinor, e.isIncome)
    // Two identical rows are two purchases, so each one here only accounts for one in the file.
    val here = entries.groupingBy(::key).eachCount().toMutableMap()
    val newEntries = file.entries.filter { e ->
        val left = here[key(e)] ?: 0
        if (left > 0) here[key(e)] = left - 1
        left == 0
    }
    val firstStart = (months + newMonths).minOfOrNull { it.startedAt }
    val firstEntry = newEntries.minOfOrNull { it.at }
    // Compared in seconds, since a month's own first entry can share its second.
    val early = firstEntry != null && (firstStart == null || firstEntry / 1000 < firstStart / 1000)
    val extra = if (early) listOf(Month(startedAt = millisAt(dateAt(firstEntry!!, zone), LocalTime.MIN, zone), salaryMinor = 0)) else emptyList()
    val known = corrections.map { it.text }.toSet()
    return ImportPlan(
        extra + newMonths, newEntries, file.corrections.filter { it.text !in known }.distinctBy { it.text },
        alreadyHere = file.entries.size - newEntries.size, monthWithoutSalary = early,
    )
}
