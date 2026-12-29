package com.picwords.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// The same blues AnkiDroid uses for its app bar and floating action button.
val AppBarBlue = Color(0xFF03A9F4)
val FabBlue = Color(0xFF0288D1)

// Answer buttons, in AnkiDroid's colours.
val AgainRed = Color(0xFFE53935)
val HardOrange = Color(0xFFFB8C00)
val GoodGreen = Color(0xFF43A047)
val EasyBlue = Color(0xFF1E88E5)

val TipAmber = Color(0xFFB26A00)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0288D1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB3E5FC),
    onPrimaryContainer = Color(0xFF0A3D5C),
    secondary = Color(0xFF00897B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB2DFDB),
    onSecondaryContainer = Color(0xFF00332E),
    tertiary = Color(0xFFEF6C00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE0B2),
    onTertiaryContainer = Color(0xFF4A2600),
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF1B1C1E),
    surface = Color.White,
    onSurface = Color(0xFF1B1C1E),
    surfaceVariant = Color(0xFFECEFF1),
    onSurfaceVariant = Color(0xFF43484D),
    outline = Color(0xFFB0BEC5),
    outlineVariant = Color(0xFFCFD8DC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color(0xFF00344A),
    primaryContainer = Color(0xFF02628F),
    onPrimaryContainer = Color(0xFFB3E5FC),
    secondary = Color(0xFF4DB6AC),
    onSecondary = Color(0xFF00302C),
    secondaryContainer = Color(0xFF00504A),
    onSecondaryContainer = Color(0xFFB2DFDB),
    tertiary = Color(0xFFFFB74D),
    onTertiary = Color(0xFF4A2600),
    tertiaryContainer = Color(0xFF6B3F00),
    onTertiaryContainer = Color(0xFFFFE0B2),
    background = Color(0xFF121417),
    onBackground = Color(0xFFE3E5E8),
    surface = Color(0xFF1B1E22),
    onSurface = Color(0xFFE3E5E8),
    surfaceVariant = Color(0xFF2A3036),
    onSurfaceVariant = Color(0xFFC3C8CE),
    outline = Color(0xFF6E7A84),
    outlineVariant = Color(0xFF3E4750),
)

@Composable
fun PicWordsTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
