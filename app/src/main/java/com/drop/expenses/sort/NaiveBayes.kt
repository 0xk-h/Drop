package com.drop.expenses.sort

import com.drop.expenses.data.Category
import kotlin.math.exp
import kotlin.math.ln

/**
 * Multinomial Naive Bayes over whole words and 3-letter chunks. The chunks are what let
 * "zomatto" match "zomato".
 */
class NaiveBayes(starter: List<Pair<String, Category>>, corrections: List<Pair<String, Category>>) {
    private val counts = HashMap<Category, HashMap<String, Float>>()
    private val totals = HashMap<Category, Float>()
    private val vocabulary = HashSet<String>()

    init {
        starter.forEach { (text, category) -> learn(text, category, 1f) }
        corrections.forEach { (text, category) -> learn(text, category, CORRECTION_WEIGHT) }
    }

    private fun learn(text: String, category: Category, weight: Float) {
        val forCategory = counts.getOrPut(category) { HashMap() }
        for ((feature, value) in features(text)) {
            forCategory.merge(feature, value * weight, Float::plus)
            totals.merge(category, value * weight, Float::plus)
            vocabulary += feature
        }
    }

    /** Null when too little of the text has been seen before for a guess to mean anything. */
    fun guess(text: String): Guess? {
        val features = features(text)
        if (features.isEmpty()) return null
        val known = features.filter { it.first in vocabulary }
        if (known.sumOf { it.second.toDouble() } < features.sumOf { it.second.toDouble() } * MIN_KNOWN) return null

        // Groups with little data would otherwise win on unfamiliar features.
        val typicalTotal = totals.values.average().toFloat()
        val scores = counts.mapValues { (category, forCategory) ->
            val total = maxOf(totals.getValue(category), typicalTotal) + SMOOTHING * vocabulary.size
            known.sumOf { (feature, value) ->
                value * ln(((forCategory[feature] ?: 0f) + SMOOTHING) / total).toDouble()
            }
        }
        val best = scores.maxBy { it.value }
        val sum = scores.values.sumOf { exp(it - best.value) }
        return Guess(best.key, (1 / sum).toFloat())
    }

    private fun features(text: String): List<Pair<String, Float>> = words(text).flatMap { word ->
        val padded = "^$word$"
        listOf("w:$word" to 1f) + padded.windowed(3).map { it to CHUNK_WEIGHT }
    }

    private companion object {
        const val SMOOTHING = 0.1f
        const val CHUNK_WEIGHT = 0.4f
        const val CORRECTION_WEIGHT = 4f
        const val MIN_KNOWN = 0.45
    }
}
