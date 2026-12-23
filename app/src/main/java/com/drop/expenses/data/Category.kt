package com.drop.expenses.data

/** Spending groups. Names are stored in the database, so don't rename the constants. */
enum class Category(val label: String, val emoji: String) {
    FOOD("Food", "🍔"),
    GROCERIES("Groceries", "🛒"),
    TRANSPORT("Transport", "🚕"),
    SHOPPING("Shopping", "🛍️"),
    BILLS("Bills", "🧾"),
    RENT("Rent", "🏠"),
    HEALTH("Health", "💊"),
    ENTERTAINMENT("Entertainment", "🎬"),
    EDUCATION("Education", "📚"),
    TRAVEL("Travel", "✈️"),
    OTHER("Other", "📦");

    companion object {
        fun of(name: String?): Category = entries.firstOrNull { it.name == name } ?: OTHER
    }
}
