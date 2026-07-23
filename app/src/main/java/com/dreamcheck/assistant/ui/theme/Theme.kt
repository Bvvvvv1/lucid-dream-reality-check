package com.dreamcheck.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val IndigoLight = lightColorScheme(
    primary = Color(0xFF5667D8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E5FF),
    onPrimaryContainer = Color(0xFF142062),
    secondary = Color(0xFF66558F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9DDFF),
    onSecondaryContainer = Color(0xFF231047),
    tertiary = Color(0xFF7A569D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF0DBFF),
    onTertiaryContainer = Color(0xFF301044),
    background = Color(0xFFF8F7FF),
    onBackground = Color(0xFF191B25),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF191B25),
    surfaceVariant = Color(0xFFE3E5F2),
    onSurfaceVariant = Color(0xFF454651),
    outline = Color(0xFF767681),
)

private val IndigoDark = darkColorScheme(
    primary = Color(0xFFBBC3FF),
    onPrimary = Color(0xFF22358F),
    primaryContainer = Color(0xFF3B4FAF),
    onPrimaryContainer = Color(0xFFE0E5FF),
    secondary = Color(0xFFD1BCF8),
    onSecondary = Color(0xFF37255F),
    secondaryContainer = Color(0xFF4E3B76),
    onSecondaryContainer = Color(0xFFE9DDFF),
    tertiary = Color(0xFFE1B6FF),
    onTertiary = Color(0xFF492766),
    tertiaryContainer = Color(0xFF613E83),
    onTertiaryContainer = Color(0xFFF0DBFF),
    background = Color(0xFF11131C),
    onBackground = Color(0xFFE3E1EC),
    surface = Color(0xFF11131C),
    onSurface = Color(0xFFE3E1EC),
    surfaceVariant = Color(0xFF454651),
    onSurfaceVariant = Color(0xFFC6C5D0),
    outline = Color(0xFF90909B),
)

@Composable
fun DreamCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) IndigoDark else IndigoLight,
        content = content,
    )
}
