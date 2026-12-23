package com.drop.expenses.sort

import com.drop.expenses.data.Category

enum class Step { CORRECTION, RULE, NAIVE_BAYES, MINI_LM, UNSURE }

/** A model's best answer and how sure it is. */
data class Guess(val category: Category, val confidence: Float)

data class Sorted(val category: Category, val by: Step)

/**
 * Picks a group for an expense. Each step only answers when it's confident, and the first
 * answer wins: past corrections, then rules, then Naive Bayes, then MiniLM.
 *
 * [corrections] are the items you've sorted yourself, oldest first.
 */
class Sorter(
    private val corrections: List<Pair<String, Category>> = emptyList(),
    private val meaning: MeaningMatcher? = null,
    private val bayesCutoff: Float = BAYES_CUTOFF,
    private val meaningCutoff: Float = MEANING_CUTOFF,
) {
    private val exact = corrections.associate { (text, category) -> normalize(text) to category }
    private val bayes = NaiveBayes(StarterList.training, corrections)

    fun sort(text: String): Sorted {
        val clean = normalize(text)
        exact[clean]?.let { return Sorted(it, Step.CORRECTION) }
        byRule(clean)?.let { return Sorted(it, Step.RULE) }
        bayes.guess(text)?.takeIf { it.confidence >= bayesCutoff }?.let { return Sorted(it.category, Step.NAIVE_BAYES) }
        meaning?.guess(text, corrections)?.takeIf { it.confidence >= meaningCutoff }
            ?.let { return Sorted(it.category, Step.MINI_LM) }
        return Sorted(Category.OTHER, Step.UNSURE)
    }

    /** The longest rule found as whole words. A tie between two groups is left to the models. */
    private fun byRule(clean: String): Category? {
        val padded = " $clean "
        val hits = StarterList.rules.filterKeys { " $it " in padded }
        val longest = hits.keys.maxOfOrNull { it.count { c -> c == ' ' } } ?: return null
        return hits.filterKeys { it.count { c -> c == ' ' } == longest }.values.toSet().singleOrNull()
    }

    companion object {
        const val BAYES_CUTOFF = 0.9f
        const val MEANING_CUTOFF = 0.4f
    }
}
