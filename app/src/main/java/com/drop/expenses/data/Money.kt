package com.drop.expenses.data

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

private val DECIMAL_COMMA = Regex("\\d+,\\d{1,2}")
private val AMOUNT = Regex("\\d{1,10}(\\.\\d{0,2})?|\\.\\d{1,2}")

/** "1,200.50" becomes 120050. Null unless it's a positive amount with at most two decimals. */
fun parseAmount(text: String): Long? {
    val trimmed = text.trim()
    val plain = if (DECIMAL_COMMA.matches(trimmed)) trimmed.replace(',', '.') else trimmed.replace(",", "")
    if (!AMOUNT.matches(plain)) return null
    return BigDecimal(plain).movePointRight(2).toLong().takeIf { it > 0 }
}

/** The form [parseAmount] reads, for filling in an edit box. */
fun plainAmount(minor: Long): String = BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString()

class MoneyFormat(val currency: String) {
    // Rupees read as 1,00,000 whatever language the phone is in.
    private val locale = if (currency == "INR") Locale.forLanguageTag("en-IN") else Locale.getDefault()

    fun full(minor: Long): String = NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance(this@MoneyFormat.currency)
        minimumFractionDigits = if (minor % 100 == 0L) 0 else 2
        maximumFractionDigits = 2
    }.format(BigDecimal.valueOf(minor, 2))

    /** Axis labels: 500, 2,000, 15K, 1.5M. */
    fun axis(minor: Long): String {
        val value = minor / 100.0
        val (scaled, unit) = when {
            value >= 1_000_000 -> value / 1_000_000 to "M"
            value >= 10_000 -> value / 1_000 to "K"
            else -> value to ""
        }
        return NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(scaled) + unit
    }
}
