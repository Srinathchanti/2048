package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = HighDensityPrimaryDark,
    secondary = HighDensitySecondaryDark,
    tertiary = HighDensityTertiaryDark,
    background = HighDensityBackgroundDark,
    surface = HighDensityCardDark,
    onPrimary = HighDensityBackgroundDark,
    onSecondary = HighDensityAccentTextDarkTheme,
    onTertiary = HighDensityAccentTextDarkTheme,
    onBackground = HighDensityTextDarkTheme,
    onSurface = HighDensityTextDarkTheme
)

private val LightColorScheme = lightColorScheme(
    primary = HighDensityPrimary,
    secondary = HighDensitySecondary,
    tertiary = HighDensityTertiary,
    background = HighDensityBackground,
    surface = HighDensityWhite,
    onPrimary = HighDensityWhite,
    onSecondary = HighDensityAccentText,
    onTertiary = HighDensityAccentText,
    onBackground = HighDensityTextDark,
    onSurface = HighDensityTextDark
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        DarkColorScheme
    } else {
        LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
