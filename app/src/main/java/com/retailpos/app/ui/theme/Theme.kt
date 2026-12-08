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
 * RetailPOS V3 visual language (Daylight Monochrome + Single Emerald Accent).
 *
 * Crisp slate surfaces and hairline borders keep dense kirana data legible in
 * bright daylight; Deep Emerald (#047857) marks primary actions and profit.
 */
object RetailPalette {
    val Emerald = Color(0xFF059669)
    val EmeraldDeep = Color(0xFF047857)
    val Warning = Color(0xFFB45309)
    val Danger = Color(0xFFDC2626)
    val Ink = Color(0xFF0F172A)
    val Muted = Color(0xFF475569)
    val Canvas = Color(0xFFF8FAFC)
    val Surface = Color(0xFFFFFFFF)
    val Border = Color(0xFFE2E8F0)
}

object RetailSpacing {
    val xxs = 4.dp
    val xs = 6.dp
    val sm = 10.dp
    val md = 14.dp
    val lg = 16.dp
    val screenHorizontal = 16.dp
    val cardGap = 8.dp
    val chipGap = 6.dp
    val xl = 20.dp
    val xxl = 28.dp
    val actionHeight = 48.dp
    val fieldHeight = 52.dp
}

object RetailRadii {
    val small = 8.dp
    val field = 12.dp
    val card = 16.dp
    val modal = 22.dp
    val pill = 100.dp
}

object RetailElevation {
    val card = 0.dp
    val raised = 2.dp
    val modal = 6.dp
}

private val LightColors = lightColorScheme(
    primary = RetailPalette.EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECFDF5),
    onPrimaryContainer = Color(0xFF065F46),
    secondary = Color(0xFF334155),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1F5F9),
    onSecondaryContainer = RetailPalette.Ink,
    tertiary = RetailPalette.EmeraldDeep,
    onTertiary = Color.White,
    background = RetailPalette.Canvas,
    onBackground = RetailPalette.Ink,
    surface = RetailPalette.Surface,
    onSurface = RetailPalette.Ink,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = RetailPalette.Muted,
    outline = Color(0xFFCBD5E1),
    outlineVariant = RetailPalette.Border,
    error = RetailPalette.Danger,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFF1F5F9),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF131A22),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1C2530),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF222D3B),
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
