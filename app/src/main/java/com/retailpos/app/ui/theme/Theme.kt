package com.retailpos.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retailpos.app.R

/**
 * KiranaTap visual language (Warm Kirana Daylight + Deep Emerald & Marigold Accents).
 *
 * Warm ivory paper surfaces and crisp stone borders keep dense kirana data legible in
 * bright daylight; Deep Emerald (#057A55) marks primary actions and profit, while
 * Warm Marigold (#D97706) highlights loose items and low-stock cues.
 */
object RetailPalette {
    val Emerald = Color(0xFF059669)
    val EmeraldDeep = Color(0xFF057A55)
    val Marigold = Color(0xFFD97706)
    val MarigoldContainer = Color(0xFFFFFBEB)
    val Warning = Color(0xFFD97706)
    val Danger = Color(0xFFC81E1E)
    val DangerContainer = Color(0xFFFEF2F2)
    val Ink = Color(0xFF14181F)
    val Muted = Color(0xFF57534E)
    val Canvas = Color(0xFFF7F6F2)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFF2EFE9)
    val Border = Color(0xFFE7E5DF)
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
    val card = 1.dp
    val raised = 3.dp
    val modal = 6.dp
}

private val LightColors = lightColorScheme(
    primary = RetailPalette.EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECFDF5),
    onPrimaryContainer = Color(0xFF065F46),
    secondary = Color(0xFF44403C),
    onSecondary = Color.White,
    secondaryContainer = RetailPalette.SurfaceMuted,
    onSecondaryContainer = RetailPalette.Ink,
    tertiary = RetailPalette.EmeraldDeep,
    onTertiary = Color.White,
    background = RetailPalette.Canvas,
    onBackground = RetailPalette.Ink,
    surface = RetailPalette.Surface,
    onSurface = RetailPalette.Ink,
    surfaceVariant = RetailPalette.SurfaceMuted,
    onSurfaceVariant = RetailPalette.Muted,
    outline = Color(0xFFD6D3CD),
    outlineVariant = RetailPalette.Border,
    error = RetailPalette.Danger,
    errorContainer = RetailPalette.DangerContainer,
    onErrorContainer = Color(0xFF991B1B)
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

val KiranaTapFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold)
)

private val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum"),
        displayMedium = displayMedium.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum"),
        displaySmall = displaySmall.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum"),
        headlineLarge = headlineLarge.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum"),
        headlineMedium = headlineMedium.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum"),
        headlineSmall = headlineSmall.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, fontFeatureSettings = "tnum"),
        titleLarge = titleLarge.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, fontFeatureSettings = "tnum"),
        titleMedium = titleMedium.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        titleSmall = titleSmall.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        bodyLarge = bodyLarge.copy(fontFamily = KiranaTapFontFamily, fontFeatureSettings = "tnum"),
        bodyMedium = bodyMedium.copy(fontFamily = KiranaTapFontFamily, fontFeatureSettings = "tnum"),
        bodySmall = bodySmall.copy(fontFamily = KiranaTapFontFamily, fontFeatureSettings = "tnum"),
        labelLarge = labelLarge.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        labelMedium = labelMedium.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
        labelSmall = labelSmall.copy(fontFamily = KiranaTapFontFamily, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(RetailRadii.small),
    small = RoundedCornerShape(RetailRadii.field),
    medium = RoundedCornerShape(RetailRadii.card),
    large = RoundedCornerShape(RetailRadii.modal),
    extraLarge = RoundedCornerShape(30.dp)
)

@Immutable
data class RetailSemanticColors(
    val marigold: Color,
    val marigoldContainer: Color,
    val onMarigoldContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val udhaar: Color,
    val udhaarContainer: Color,
    val onUdhaarContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val heroContainer: Color,
    val onHeroContainer: Color,
    val cafeContainer: Color,
    val onCafeContainer: Color,
    val snackContainer: Color,
    val onSnackContainer: Color
)

private val LightSemanticColors = RetailSemanticColors(
    marigold = RetailPalette.Marigold,
    marigoldContainer = RetailPalette.MarigoldContainer,
    onMarigoldContainer = Color(0xFF92400E),
    info = Color(0xFF0369A1),
    infoContainer = Color(0xFFEFF6FF),
    onInfoContainer = Color(0xFF0C4A6E),
    udhaar = RetailPalette.Danger,
    udhaarContainer = RetailPalette.DangerContainer,
    onUdhaarContainer = Color(0xFF991B1B),
    success = RetailPalette.EmeraldDeep,
    successContainer = Color(0xFFECFDF5),
    onSuccessContainer = Color(0xFF065F46),
    heroContainer = RetailPalette.EmeraldDeep,
    onHeroContainer = Color.White,
    cafeContainer = Color(0xFFF6EFE7),
    onCafeContainer = Color(0xFF92400E),
    snackContainer = RetailPalette.SurfaceMuted,
    onSnackContainer = Color(0xFF44403C)
)

private val DarkSemanticColors = RetailSemanticColors(
    marigold = Color(0xFFFFB547),
    marigoldContainer = Color(0xFF451A03),
    onMarigoldContainer = Color(0xFFFDE68A),
    info = Color(0xFF7DD3FC),
    infoContainer = Color(0xFF0C2D3E),
    onInfoContainer = Color(0xFFBAE6FD),
    udhaar = Color(0xFFFCA5A5),
    udhaarContainer = Color(0xFF450A0A),
    onUdhaarContainer = Color(0xFFFECACA),
    success = Color(0xFF6EE7B7),
    successContainer = Color(0xFF064E3B),
    onSuccessContainer = Color(0xFFD1FAE5),
    heroContainer = Color(0xFF064E3B),
    onHeroContainer = Color(0xFFF8FAFC),
    cafeContainer = Color(0xFF2E2218),
    onCafeContainer = Color(0xFFE0B089),
    snackContainer = Color(0xFF1F2937),
    onSnackContainer = Color(0xFFD1D5DB)
)

val LocalRetailSemanticColors = staticCompositionLocalOf { LightSemanticColors }

@Composable
fun RetailPosTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors
    CompositionLocalProvider(LocalRetailSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
