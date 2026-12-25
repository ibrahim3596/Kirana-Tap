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
 * KiranaTap #2 Hybrid visual language (Sage Ivory & Deep Forest + Marigold/Terracotta).
 *
 * Maps 1-to-1 to `website/tailwind.config.js`. Sage Ivory (#E5E8CE) anchors app bars and
 * system bars, Soft App Canvas (#ECEEE0) forms the screen well behind Bright Ivory cards
 * (#F8F9F2), Deep Forest (#1F4E3D) is reserved for money cues (Collect / Paid / Active Pass),
 * Warm Marigold (#B45309 / #78350F on #F6EFE1) handles Trial / Grace / Warning states, and
 * Warm Terracotta Udhaar (#8C2D19 / #7A2414 on #F4E6DF) marks credit due and errors.
 */
// Surfaces & Neutrals
val SageIvory = Color(0xFFE5E8CE)            // canvas: Top bar, Bottom nav, Status/Nav bars
val SoftAppCanvas = Color(0xFFECEEE0)        // well: Screen background
val BrightIvoryCard = Color(0xFFF8F9F2)      // surface: Bill/Stock/Khata cards & modals
val BorderDivider = Color(0xFFCFD5BC)        // border: Hairline dividers & card borders
val MutedForestSage = Color(0xFF789575)      // outline: Secondary outlines & accents
val DeepCharcoal = Color(0xFF1C221B)         // ink: Primary ink, brand mark bg, dark buttons
val MutedInk = Color(0xFF495446)             // muted: Secondary text, captions, inactive nav

// Deep Forest — Money / Collect / Paid / Active Pass
val DeepForest = Color(0xFF1F4E3D)           // emerald.deep
val DeepForestHover = Color(0xFF173B2E)      // emerald.hover (pressed state)
val DeepForestBright = Color(0xFF2B6650)     // emerald.bright (accent step)
val SoftForestTint = Color(0xFFD6E6D9)       // emerald.tint (Paid / Active Pass / nav indicator)
val DeepForestInk = Color(0xFF163A2D)        // emerald.ink (on SoftForestTint)

// Warm Marigold — Warning / Trial / Grace (Wave 3 WCAG AA fix preserved)
val WarmMarigold = Color(0xFFB45309)         // marigold.DEFAULT
val WarmMarigoldSpark = Color(0xFFD97706)    // marigold.spark (launcher icon rays)
val MarigoldContainer = Color(0xFFF6EFE1)    // marigold.tint (Warning banner bg)
val OnMarigoldContainer = Color(0xFF78350F)  // marigold.ink (7.93:1 on #F6EFE1)

// Warm Terracotta Udhaar — Credit Due / Error
val WarmTerracottaUdhaar = Color(0xFF8C2D19) // udhaar.DEFAULT
val UdhaarContainer = Color(0xFFF4E6DF)      // udhaar.tint
val OnUdhaarContainer = Color(0xFF7A2414)    // udhaar.ink (8.24:1 on #F4E6DF)

object RetailPalette {
    val Emerald = DeepForestBright
    val EmeraldDeep = DeepForest
    val Marigold = WarmMarigold
    val MarigoldContainer = com.retailpos.app.ui.theme.MarigoldContainer
    val Warning = WarmMarigold
    val Danger = WarmTerracottaUdhaar
    val DangerContainer = UdhaarContainer
    val Ink = DeepCharcoal
    val Muted = MutedInk
    val Canvas = SoftAppCanvas
    val Surface = BrightIvoryCard
    val SurfaceMuted = SageIvory
    val Border = BorderDivider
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
    primary = DeepForest,                   // #1F4E3D — Collect / Paid / Active Pass
    onPrimary = BrightIvoryCard,            // #F8F9F2 — 8.95:1 on DeepForest
    primaryContainer = SoftForestTint,      // #D6E6D9 — Active nav indicator & paid pill
    onPrimaryContainer = DeepForestInk,     // #163A2D — 9.65:1 on SoftForestTint
    secondary = DeepCharcoal,               // #1C221B — Dark buttons & high-emphasis accents
    onSecondary = BrightIvoryCard,          // #F8F9F2 — 15.32:1 on DeepCharcoal
    secondaryContainer = SageIvory,         // #E5E8CE — Brand bar surface
    onSecondaryContainer = DeepCharcoal,    // #1C221B — 12.96:1 on SageIvory
    tertiary = DeepForest,
    onTertiary = BrightIvoryCard,
    background = SoftAppCanvas,             // #ECEEE0 — Screen body canvas
    onBackground = DeepCharcoal,            // #1C221B — 13.81:1 on SoftAppCanvas
    surface = BrightIvoryCard,              // #F8F9F2 — Cards, bottom sheets, modals
    onSurface = DeepCharcoal,               // #1C221B — 15.32:1 on BrightIvoryCard
    surfaceVariant = SageIvory,             // #E5E8CE — Top bar & Bottom nav container
    onSurfaceVariant = MutedInk,            // #495446 — 6.35:1 on #E5E8CE, 7.51:1 on #F8F9F2
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9F2),
    surfaceContainer = Color(0xFFECEEE0),
    surfaceContainerHigh = Color(0xFFE5E8CE),
    surfaceContainerHighest = Color(0xFFDCE0C4),
    outline = MutedForestSage,              // #789575 — Secondary borders & outlines
    outlineVariant = BorderDivider,         // #CFD5BC — Subtle dividers & card borders
    error = WarmTerracottaUdhaar,           // #8C2D19 — Udhaar / Error primary
    onError = Color.White,                  // #FFFFFF — >= 7.9:1 on WarmTerracottaUdhaar
    errorContainer = UdhaarContainer,       // #F4E6DF — Udhaar / Error container
    onErrorContainer = OnUdhaarContainer    // #7A2414 — 8.24:1 on UdhaarContainer
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CE6C2),
    onPrimary = Color(0xFF0C2218),
    primaryContainer = Color(0xFF1F4E3D),
    onPrimaryContainer = Color(0xFFD6E6D9),
    secondary = Color(0xFFB8C4B4),
    onSecondary = Color(0xFF141914),
    secondaryContainer = Color(0xFF242C23),
    onSecondaryContainer = Color(0xFFECEEE0),
    tertiary = Color(0xFF8CE6C2),
    onTertiary = Color(0xFF0C2218),
    background = Color(0xFF141914),
    onBackground = Color(0xFFECEEE0),
    surface = Color(0xFF1C221B),
    onSurface = Color(0xFFECEEE0),
    surfaceVariant = Color(0xFF242C23),
    onSurfaceVariant = Color(0xFFB8C4B4),
    surfaceContainerLowest = Color(0xFF0E120E),
    surfaceContainerLow = Color(0xFF141914),
    surfaceContainer = Color(0xFF1C221B),
    surfaceContainerHigh = Color(0xFF242C23),
    surfaceContainerHighest = Color(0xFF2D362B),
    outline = Color(0xFF4A5D48),
    outlineVariant = Color(0xFF2D362B),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF5C1E14),
    onErrorContainer = Color(0xFFF9DEDC)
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
    marigold = Color(0xFF8A5300),              // >= 4.5:1 contrast on white/ivory/sage surfaces
    marigoldContainer = MarigoldContainer,
    onMarigoldContainer = OnMarigoldContainer, // MUST be #78350F for >= 4.5:1 AA (Wave 3 fix)
    info = Color(0xFF0369A1),
    infoContainer = Color(0xFFEFF6FF),
    onInfoContainer = Color(0xFF0C4A6E),
    udhaar = WarmTerracottaUdhaar,
    udhaarContainer = UdhaarContainer,
    onUdhaarContainer = OnUdhaarContainer,
    success = DeepForest,
    successContainer = SoftForestTint,
    onSuccessContainer = DeepForestInk,
    heroContainer = DeepForest,
    onHeroContainer = BrightIvoryCard,
    cafeContainer = MarigoldContainer,
    onCafeContainer = OnMarigoldContainer,
    snackContainer = SageIvory,
    onSnackContainer = DeepCharcoal
)

private val DarkSemanticColors = RetailSemanticColors(
    marigold = Color(0xFFFFB547),
    marigoldContainer = Color(0xFF451A03),
    onMarigoldContainer = Color(0xFFFDE68A),
    info = Color(0xFF7DD3FC),
    infoContainer = Color(0xFF0C2D3E),
    onInfoContainer = Color(0xFFBAE6FD),
    udhaar = Color(0xFFF2B8B5),
    udhaarContainer = Color(0xFF5C1E14),
    onUdhaarContainer = Color(0xFFF9DEDC),
    success = Color(0xFF8CE6C2),
    successContainer = Color(0xFF1F4E3D),
    onSuccessContainer = Color(0xFFD6E6D9),
    heroContainer = Color(0xFF1F4E3D),
    onHeroContainer = Color(0xFFECEEE0),
    cafeContainer = Color(0xFF2E2218),
    onCafeContainer = Color(0xFFE0B089),
    snackContainer = Color(0xFF242C23),
    onSnackContainer = Color(0xFFECEEE0)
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
