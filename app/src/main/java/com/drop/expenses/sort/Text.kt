package com.drop.expenses.sort

import java.text.Normalizer

private val ACCENTS = Regex("\\p{Mn}+")
private val NOT_WORD = Regex("[^a-z0-9]+")
private val STOP_WORDS = setOf(
    "a", "an", "and", "at", "by", "for", "from", "in", "my", "new", "of", "on", "the", "to", "with",
)

/** Lower-cased, accent-free text with single spaces: "  Café-Latte " becomes "cafe latte". */
fun normalize(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(ACCENTS, "")
        .replace("'", "")
        .replace(NOT_WORD, " ")
        .trim()

/** The words that carry meaning; filler words and bare numbers are dropped. */
fun words(text: String): List<String> =
    normalize(text).split(' ').filter { w -> w.isNotEmpty() && w !in STOP_WORDS && !w.all(Char::isDigit) }
