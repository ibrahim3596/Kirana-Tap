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
 * RetailPOS V3 visual language.
 *
 * Warm orange is reserved for primary counter actions; teal is the supporting action
 * colour and green communicates successful/positive shop states.
 */
object RetailPalette {
    val Orange = Color(0xFFE87524)
    val OrangeDeep = Color(0xFFB94F12)
    val Teal = Color(0xFF176B62)
    val Green = Color(0xFF287A4C)
    val Ink = Color(0xFF202833)
    val Muted = Color(0xFF68717D)
    val Canvas = Color(0xFFF6F5F1)
    val Border = Color(0xFFE4E1DA)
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
    val card = 1.dp
    val raised = 3.dp
    val modal = 8.dp
}

private val LightColors = lightColorScheme(
    primary = RetailPalette.OrangeDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE6D6),
    onPrimaryContainer = Color(0xFF5B280B),
    secondary = RetailPalette.Teal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDEFEA),
    onSecondaryContainer = Color(0xFF103D38),
    tertiary = RetailPalette.Green,
    onTertiary = Color.White,
    background = RetailPalette.Canvas,
    onBackground = RetailPalette.Ink,
    surface = Color.White,
    onSurface = RetailPalette.Ink,
    surfaceVariant = Color(0xFFF0EEE8),
    onSurfaceVariant = RetailPalette.Muted,
    outline = Color(0xFFCBC7BE),
    outlineVariant = RetailPalette.Border,
    error = Color(0xFFB42318),
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF7A271A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB27A),
    onPrimary = Color(0xFF512006),
    primaryContainer = Color(0xFF783A12),
    onPrimaryContainer = Color(0xFFFFE6D6),
    secondary = Color(0xFF8CD5C9),
    onSecondary = Color(0xFF073D37),
    secondaryContainer = Color(0xFF15564E),
    onSecondaryContainer = Color(0xFFDDEFEA),
    tertiary = Color(0xFF88D5A5),
    onTertiary = Color(0xFF063D23),
    background = Color(0xFF141A20),
    onBackground = Color(0xFFF1F2F3),
    surface = Color(0xFF1C252D),
    onSurface = Color(0xFFF1F2F3),
    surfaceVariant = Color(0xFF2A333B),
    onSurfaceVariant = Color(0xFFB7C0C8),
    outline = Color(0xFF59636C),
    outlineVariant = Color(0xFF3B454E),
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
