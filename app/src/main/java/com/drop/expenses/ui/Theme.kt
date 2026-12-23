package com.drop.expenses.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2370CD), onPrimary = Color.White,
    primaryContainer = Color(0xFFCCE3FD), onPrimaryContainer = Color(0xFF0E3D7E),
    secondaryContainer = Color(0xFFCCE3FD), onSecondaryContainer = Color(0xFF0E3D7E),
    background = Color(0xFFF9F9F9), onBackground = Color(0xFF191919),
    surface = Color(0xFFF9F9F9), onSurface = Color(0xFF191919), onSurfaceVariant = Color(0xFF666666),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFEFEFEF),
    outline = Color(0xFFC2C2C2), outlineVariant = Color(0xFFE7E7E7), error = Color(0xFFC42B2C),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF6AABF1), onPrimary = Color(0xFF0B1F3A),
    primaryContainer = Color(0xFF0F4A96), onPrimaryContainer = Color(0xFFCCE3FD),
    secondaryContainer = Color(0xFF0F4A96), onSecondaryContainer = Color(0xFFCCE3FD),
    background = Color(0xFF0B0B0B), onBackground = Color(0xFFEFEFEF),
    surface = Color(0xFF0B0B0B), onSurface = Color(0xFFEFEFEF), onSurfaceVariant = Color(0xFF9C9C9C),
    surfaceContainerLowest = Color(0xFF0B0B0B), surfaceContainerLow = Color(0xFF191919), surfaceContainer = Color(0xFF191919),
    surfaceContainerHigh = Color(0xFF222222), surfaceContainerHighest = Color(0xFF303030),
    outline = Color(0xFF474747), outlineVariant = Color(0xFF303030), error = Color(0xFFEB6263),
)

data class Extras(val bar: Color, val barMuted: Color, val moneyIn: Color)

val LocalExtras = staticCompositionLocalOf { Extras(Color.Blue, Color.LightGray, Color.Green) }

@Composable
fun DropTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val extras = if (dark) Extras(Color(0xFF338CED), Color(0xFF1757AC), Color(0xFF53C556))
    else Extras(Color(0xFF257DE0), Color(0xFF9DC8F7), Color(0xFF006C10))
    CompositionLocalProvider(LocalExtras provides extras) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
