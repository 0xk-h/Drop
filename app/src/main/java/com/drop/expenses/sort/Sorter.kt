package com.drop.expenses.sort

import com.drop.expenses.data.Category

enum class Step { CORRECTION, RULE, UNSURE }

data class Sorted(val category: Category, val by: Step)

/**
 * Picks a group for an expense. Each step only answers when it's confident, and the first
 * answer wins: past corrections, then rules.
 *
 * [corrections] are the items you've sorted yourself, oldest first.
 */
class Sorter(
    corrections: List<Pair<String, Category>> = emptyList(),
) {
    private val exact = corrections.associate { (text, category) -> normalize(text) to category }

    fun sort(text: String): Sorted {
        val clean = normalize(text)
        exact[clean]?.let { return Sorted(it, Step.CORRECTION) }
        byRule(clean)?.let { return Sorted(it, Step.RULE) }
        return Sorted(Category.OTHER, Step.UNSURE)
    }

    /** The longest rule found as whole words. A tie between two groups is left as Other. */
    private fun byRule(clean: String): Category? {
        val padded = " $clean "
        val hits = StarterList.rules.filterKeys { " $it " in padded }
        val longest = hits.keys.maxOfOrNull { it.count { c -> c == ' ' } } ?: return null
        return hits.filterKeys { it.count { c -> c == ' ' } == longest }.values.toSet().singleOrNull()
    }

}
