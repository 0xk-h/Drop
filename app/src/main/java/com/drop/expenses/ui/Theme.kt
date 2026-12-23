package com.drop.expenses.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.drop.expenses.R
import com.drop.expenses.data.Category

/** The app is dark whatever the phone is set to. */
object Ink {
    val page = Color(0xFF0B1018)
    val card = Color(0xFF141B26)
    val raised = Color(0xFF1E2836)
    val line = Color(0xFF283446)
    val text = Color(0xFFEAF0F8)
    val muted = Color(0xFF93A1B5)
    val accent = Color(0xFF5FB0FF)
    val onAccent = Color(0xFF06182B)
    val good = Color(0xFF5FD08A)
    val bad = Color(0xFFF28B82)

    /** Chart marks. */
    val mark = Color(0xFF338CED)
    val markQuiet = Color(0xFF2B4565)
    val before = Color(0xFF7787A0)
    val heat = listOf(Color(0xFF1757AC), Color(0xFF2370CD), Color(0xFF338CED), Color(0xFF6AABF1), Color(0xFF9DC8F7))
}

/** Groups in the order their colours were checked for colour-blind readers. Charts keep this order. */
val CHART_ORDER = listOf(
    Category.TRANSPORT, Category.FOOD, Category.GROCERIES, Category.BILLS,
    Category.SHOPPING, Category.HEALTH, Category.RENT, Category.ENTERTAINMENT,
)

val Category.color: Color
    get() = when (this) {
        Category.TRANSPORT -> Color(0xFF338CED)
        Category.FOOD -> Color(0xFFE76624)
        Category.GROCERIES -> Color(0xFF00A888)
        Category.BILLS -> Color(0xFFD28E05)
        Category.SHOPPING -> Color(0xFFE24D8B)
        Category.HEALTH -> Color(0xFF0AAC23)
        Category.RENT -> Color(0xFF9887EF)
        Category.ENTERTAINMENT -> Color(0xFFEB6263)
        // Eight hues is the most people can tell apart, so the rest share a neutral.
        Category.EDUCATION, Category.TRAVEL, Category.OTHER -> Color(0xFF8C9BB0)
    }

val Category.icon: ImageVector
    get() = when (this) {
        Category.FOOD -> Icons.Rounded.Restaurant
        Category.GROCERIES -> Icons.Rounded.ShoppingBasket
        Category.TRANSPORT -> Icons.Rounded.DirectionsCar
        Category.SHOPPING -> Icons.Rounded.ShoppingBag
        Category.BILLS -> Icons.Rounded.Bolt
        Category.RENT -> Icons.Rounded.House
        Category.HEALTH -> Icons.Rounded.Favorite
        Category.ENTERTAINMENT -> Icons.Rounded.Movie
        Category.EDUCATION -> Icons.Rounded.School
        Category.TRAVEL -> Icons.Rounded.Flight
        Category.OTHER -> Icons.Rounded.Category
    }

@OptIn(ExperimentalTextApi::class)
private val Figtree = FontFamily(
    listOf(400, 500, 600, 700).map {
        Font(R.font.figtree, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

private fun type(size: Int, line: Int, weight: Int, spacing: Double = 0.0) =
    TextStyle(fontFamily = Figtree, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = spacing.em)

private val Type = Typography(
    displayLarge = type(52, 58, 600, -0.03), displayMedium = type(40, 46, 600, -0.025), displaySmall = type(34, 40, 600, -0.02),
    headlineLarge = type(32, 38, 600, -0.02), headlineMedium = type(28, 34, 600, -0.02), headlineSmall = type(22, 28, 600, -0.01),
    titleLarge = type(20, 26, 600, -0.01), titleMedium = type(17, 23, 600), titleSmall = type(15, 20, 600),
    bodyLarge = type(16, 22, 400), bodyMedium = type(15, 21, 400), bodySmall = type(13, 18, 400),
    labelLarge = type(15, 20, 600), labelMedium = type(13, 18, 500), labelSmall = type(12, 16, 500),
)

@Composable
fun DropTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Ink.accent, onPrimary = Ink.onAccent, primaryContainer = Ink.accent, onPrimaryContainer = Ink.onAccent,
        secondaryContainer = Ink.raised, onSecondaryContainer = Ink.text,
        background = Ink.page, onBackground = Ink.text, surface = Ink.page, onSurface = Ink.text, onSurfaceVariant = Ink.muted,
        surfaceContainerLowest = Ink.page, surfaceContainerLow = Ink.card, surfaceContainer = Ink.card,
        surfaceContainerHigh = Ink.card, surfaceContainerHighest = Ink.raised,
        inverseSurface = Ink.raised, inverseOnSurface = Ink.text, inversePrimary = Ink.accent,
        outline = Ink.line, outlineVariant = Ink.line, error = Ink.bad, onError = Ink.onAccent,
    ),
    typography = Type,
    content = content,
)
