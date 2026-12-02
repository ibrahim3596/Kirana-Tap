package com.retailpos.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * RetailPOS V3 visual language (Emerald & Saffron POS).
 *
 * Emerald communicates trusted shop accounting & stock health; deep saffron
 * highlights primary counter actions with WCAG AA >= 4.5:1 contrast.
 */
object RetailPalette {
    val Emerald = Color(0xFF059669)
    val EmeraldDeep = Color(0xFF047857)
    val Saffron = Color(0xFFEA580C)
    val SaffronDeep = Color(0xFFC2410C)
    val Ink = Color(0xFF0B2E26)
    val Muted = Color(0xFF475569)
    val Canvas = Color(0xFFF3FAF7)
    val Border = Color(0xFFCCE6DB)
}

object RetailSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val screenHorizontal = 18.dp
    val cardGap = 10.dp
    val chipGap = 6.dp
    val xl = 24.dp
    val xxl = 32.dp
    val actionHeight = 52.dp
    val fieldHeight = 56.dp
}

object RetailRadii {
    val small = 10.dp
    val field = 14.dp
    val card = 18.dp
    val modal = 24.dp
    val pill = 100.dp
}

object RetailElevation {
    val card = 2.dp
    val raised = 4.dp
    val modal = 8.dp
}

private val LightColors = lightColorScheme(
    primary = RetailPalette.EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = RetailPalette.SaffronDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6F4EE),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = RetailPalette.EmeraldDeep,
    onTertiary = Color.White,
    background = RetailPalette.Canvas,
    onBackground = RetailPalette.Ink,
    surface = Color.White,
    onSurface = RetailPalette.Ink,
    surfaceVariant = Color(0xFFEAF5F0),
    onSurfaceVariant = RetailPalette.Muted,
    outline = Color(0xFF94C5B3),
    outlineVariant = RetailPalette.Border,
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF042F22),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFFFB923C),
    onSecondary = Color(0xFF3B1804),
    secondaryContainer = Color(0xFF164E3B),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFF6EE7B7),
    onTertiary = Color(0xFF042F22),
    background = Color(0xFF0C1612),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF13221C),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF1C3128),
    onSurfaceVariant = Color(0xFFA7C4B8),
    outline = Color(0xFF476B5D),
    outlineVariant = Color(0xFF29453A),
    error = Color(0xFFFCA5A5),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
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
    extraSmall = RoundedCornerShape(RetailRadii.small),
    small = RoundedCornerShape(RetailRadii.field),
    medium = RoundedCornerShape(RetailRadii.card),
    large = RoundedCornerShape(RetailRadii.modal),
    extraLarge = RoundedCornerShape(30.dp)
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
