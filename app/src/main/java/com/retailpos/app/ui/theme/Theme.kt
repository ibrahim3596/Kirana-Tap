package com.retailpos.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val LightColors = lightColorScheme(
    primary = Color(0xFF2458A6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FA),
    onPrimaryContainer = Color(0xFF102F5A),
    secondary = Color(0xFF0E8177),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F1EC),
    onSecondaryContainer = Color(0xFF063D38),
    tertiary = Color(0xFF21835C),
    onTertiary = Color.White,
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF151D2B),
    surface = Color.White,
    onSurface = Color(0xFF151D2B),
    surfaceVariant = Color(0xFFE9EDF4),
    onSurfaceVariant = Color(0xFF5E6A7D),
    outline = Color(0xFFCBD3DF),
    outlineVariant = Color(0xFFE1E6EE),
    error = Color(0xFFB42318),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA8C7FF),
    onPrimary = Color(0xFF0E315E),
    primaryContainer = Color(0xFF204C82),
    onPrimaryContainer = Color(0xFFDCE8FA),
    secondary = Color(0xFF8DDBD0),
    onSecondary = Color(0xFF073D38),
    secondaryContainer = Color(0xFF14564F),
    onSecondaryContainer = Color(0xFFD8F1EC),
    tertiary = Color(0xFF83D8AD),
    onTertiary = Color(0xFF063D27),
    background = Color(0xFF101722),
    onBackground = Color(0xFFE9EEF6),
    surface = Color(0xFF182231),
    onSurface = Color(0xFFE9EEF6),
    surfaceVariant = Color(0xFF263346),
    onSurfaceVariant = Color(0xFFB4C0D1),
    outline = Color(0xFF526174),
    outlineVariant = Color(0xFF3B4A5D),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF601410),
    onErrorContainer = Color(0xFFFEE4E2)
)

private val AppTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold)
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun RetailPosTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
