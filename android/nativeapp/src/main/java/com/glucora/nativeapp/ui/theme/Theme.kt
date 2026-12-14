package com.glucora.nativeapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class AppTheme { SYSTEM, LIGHT, DARK, CONTRAST }

fun appThemeFrom(value: String): AppTheme = when (value) {
    "light" -> AppTheme.LIGHT
    "dark" -> AppTheme.DARK
    "contrast" -> AppTheme.CONTRAST
    else -> AppTheme.SYSTEM
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    error = Color(0xFFDC2626),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF052E16),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFE2E8F0),
    error = Color(0xFFF87171),
)

private val ContrastColors = darkColorScheme(
    primary = Color(0xFFFDE047),
    onPrimary = Color.Black,
    primaryContainer = Color.Black,
    onPrimaryContainer = Color(0xFFFDE047),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF0A0A0A),
    onSurface = Color.White,
    error = Color(0xFFFF6B6B),
)

@Composable
fun GlucoraTheme(themeValue: String, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val scheme = when (appThemeFrom(themeValue)) {
        AppTheme.SYSTEM -> if (systemDark) DarkColors else LightColors
        AppTheme.LIGHT -> LightColors
        AppTheme.DARK -> DarkColors
        AppTheme.CONTRAST -> ContrastColors
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
