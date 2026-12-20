package com.retailpos.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retailpos.app.R
import com.retailpos.app.ui.theme.RetailElevation
import com.retailpos.app.ui.theme.RetailPalette
import com.retailpos.app.ui.theme.RetailRadii
import com.retailpos.app.ui.theme.RetailSpacing

@Composable
fun KiranaTapBrandBadge(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Image(
        painter = painterResource(R.drawable.ic_kiranatap_mark),
        contentDescription = null,
        modifier = modifier.size(size).clearAndSetSemantics {}
    )
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    SectionTitle(title, action, actionTestTag = null, onAction = onAction)
}

@Composable
fun SectionTitle(
    title: String,
    action: String?,
    actionTestTag: String?,
    onAction: (() -> Unit)?
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = RetailSpacing.sm, bottom = RetailSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (action != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = if (actionTestTag == null) Modifier else Modifier.testTag(actionTestTag)
            ) { Text(action) }
        }
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    supporting: String? = null,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(RetailRadii.card),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = RetailElevation.card)
    ) {
        Column(modifier = Modifier.padding(RetailSpacing.md), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (supporting != null) Text(supporting, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(RetailRadii.card),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = RetailElevation.card)
    ) { Column(modifier = Modifier.padding(RetailSpacing.md)) { content() } }
}

@Composable
fun HeroCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val gradientColors = if (isDark) {
        listOf(Color(0xFF064E3B), Color(0xFF04382B))
    } else {
        listOf(Color(0xFF057A55), Color(0xFF046244))
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = RetailElevation.raised)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(horizontal = RetailSpacing.lg, vertical = RetailSpacing.md),
            content = content
        )
    }
}

@Composable
fun PaperReceiptCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val paperColor = if (isDark) MaterialTheme.colorScheme.surface else Color.White
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
            colors = CardDefaults.cardColors(containerColor = paperColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RetailSpacing.lg, vertical = RetailSpacing.md),
                content = content
            )
        }
        // Subtle serrated thermal-receipt bottom edge (seamless join with body)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
        ) {
            val toothWidth = 14.dp.toPx()
            val toothCount = (size.width / toothWidth).toInt().coerceAtLeast(8)
            val actualToothW = size.width / toothCount
            val path = Path().apply {
                moveTo(0f, -1f)
                for (i in 0 until toothCount) {
                    val xStart = i * actualToothW
                    lineTo(xStart + actualToothW / 2f, size.height)
                    lineTo(xStart + actualToothW, 0f)
                }
                lineTo(size.width, -1f)
                close()
            }
            drawPath(path = path, color = paperColor)
            val strokePath = Path().apply {
                moveTo(0f, 0f)
                for (i in 0 until toothCount) {
                    val xStart = i * actualToothW
                    lineTo(xStart + actualToothW / 2f, size.height)
                    lineTo(xStart + actualToothW, 0f)
                }
            }
            drawPath(
                path = strokePath,
                color = borderColor,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

@Composable
fun ReceiptDashedDivider(modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {
        drawLine(
            color = lineColor,
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        )
    }
}

@Composable
fun PrimaryAction(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = RetailSpacing.actionHeight),
        shape = RoundedCornerShape(RetailRadii.field),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp, pressedElevation = 0.dp)
    ) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SecondaryAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = RetailSpacing.actionHeight),
        shape = RoundedCornerShape(RetailRadii.field)
    ) { Text(text, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(placeholder) },
        singleLine = true,
        shape = RoundedCornerShape(RetailRadii.field),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

@Composable
fun ProductAvatar(
    emoji: String,
    modifier: Modifier = Modifier,
    size: Int = 48,
    name: String = "",
    unit: String = "",
    isPending: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lower = name.lowercase()
    val isLoose = unit in listOf("kg", "g", "L", "ml")
    val isCafe = listOf("tea", "chai", "coffee", "bru", "nescafe", "bournvita", "horlicks").any { lower.contains(it) } || emoji == "☕" || emoji == "🍵"
    val isDrink = listOf("milk", "cola", "pepsi", "coke", "frooti", "juice", "water", "soda", "drink", "thums", "sprite", "maaza", "lassi").any { lower.contains(it) } || emoji == "🥛" || emoji == "🥤"
    val isSnackOrGrocery = listOf("biscuit", "chips", "maggi", "noodle", "soap", "shampoo", "bread", "chocolate", "snack", "namkeen", "oil", "atta", "rice", "dal", "sugar", "salt", "spice", "masala").any { lower.contains(it) } || emoji in listOf("🍪", "🍜", "🧼", "🍞", "🍫", "🛍️")

    val (icon: ImageVector, bgColor: Color, fgColor: Color) = when {
        isPending -> Triple(
            Icons.Rounded.PendingActions,
            if (isDark) Color(0xFF451A03) else RetailPalette.MarigoldContainer,
            if (isDark) Color(0xFFFFB547) else RetailPalette.Marigold
        )
        isLoose -> Triple(
            Icons.Rounded.Scale,
            if (isDark) Color(0xFF451A03) else RetailPalette.MarigoldContainer,
            if (isDark) Color(0xFFFFB547) else RetailPalette.Marigold
        )
        isCafe -> Triple(
            Icons.Rounded.LocalCafe,
            if (isDark) Color(0xFF2E2218) else Color(0xFFF6EFE7),
            if (isDark) Color(0xFFE0B089) else Color(0xFF92400E)
        )
        isDrink -> Triple(
            Icons.Rounded.LocalDrink,
            if (isDark) Color(0xFF0C2D3E) else Color(0xFFEFF6FF),
            if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
        )
        isSnackOrGrocery -> Triple(
            Icons.Rounded.ShoppingBag,
            if (isDark) Color(0xFF1F2937) else RetailPalette.SurfaceMuted,
            if (isDark) Color(0xFFD1D5DB) else Color(0xFF44403C)
        )
        else -> Triple(
            Icons.Rounded.Inventory2,
            if (isDark) Color(0xFF064E3B).copy(alpha = 0.7f) else Color(0xFFECFDF5),
            if (isDark) Color(0xFF6EE7B7) else RetailPalette.EmeraldDeep
        )
    }

    Box(
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape(RetailRadii.field))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fgColor,
            modifier = Modifier
                .size((size * 0.50f).dp)
                .clearAndSetSemantics {}
        )
    }
}

@Composable
fun StatusTag(text: String, tone: TagTone = TagTone.Neutral) {
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val color = when (tone) {
        TagTone.Success -> MaterialTheme.colorScheme.tertiary
        TagTone.Warning -> if (isDarkSurface) Color(0xFFFFB547) else RetailPalette.Marigold
        TagTone.Danger -> if (isDarkSurface) MaterialTheme.colorScheme.error else RetailPalette.Danger
        TagTone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val containerColor = when (tone) {
        TagTone.Warning -> if (isDarkSurface) color.copy(alpha = 0.14f) else RetailPalette.MarigoldContainer
        TagTone.Danger -> if (isDarkSurface) color.copy(alpha = 0.14f) else RetailPalette.DangerContainer
        else -> color.copy(alpha = 0.10f)
    }
    Box(
        modifier = Modifier.background(containerColor, CircleShape).padding(horizontal = RetailSpacing.sm, vertical = RetailSpacing.xs)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.SemiBold)
    }
}

enum class TagTone { Success, Warning, Danger, Neutral }

@Composable
fun EmptyPanel(title: String, message: String, action: String? = null, onAction: (() -> Unit)? = null) {
    SurfaceCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Inbox,
                contentDescription = null,
                modifier = Modifier.size(34.dp).clearAndSetSemantics {},
                tint = MaterialTheme.colorScheme.primary
            )
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun InfoBanner(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(RetailRadii.field)).padding(RetailSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            modifier = Modifier.size(18.dp).clearAndSetSemantics {},
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
fun ListDivider() {
    Spacer(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)))
}

@Composable
fun ItemRow(
    emoji: String,
    title: String,
    subtitle: String,
    trailing: String,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = RetailSpacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProductAvatar(emoji, size = 44, name = title)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(trailing, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
    }
    if (onClick != null) androidx.compose.material3.Surface(onClick = onClick, color = Color.Transparent, content = content)
    else content()
}
