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
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.retailpos.app.R
import com.retailpos.app.ui.theme.LocalRetailSemanticColors
import com.retailpos.app.ui.theme.RetailElevation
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
    val semantic = LocalRetailSemanticColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = semantic.heroContainer,
            contentColor = semantic.onHeroContainer
        ),
        border = BorderStroke(1.dp, semantic.onHeroContainer.copy(alpha = 0.14f)),
        elevation = CardDefaults.cardElevation(defaultElevation = RetailElevation.card)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
    val paperColor = MaterialTheme.colorScheme.surface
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
    modifier: Modifier = Modifier,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(placeholder) },
        singleLine = true,
        trailingIcon = trailingIcon,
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
    val semantic = LocalRetailSemanticColors.current
    val lower = name.lowercase()
    val isLoose = unit in listOf("kg", "g", "L", "ml")
    val isCafe = listOf("tea", "chai", "coffee", "bru", "nescafe", "bournvita", "horlicks").any { lower.contains(it) } || emoji == "☕" || emoji == "🍵"
    val isDrink = listOf("milk", "cola", "pepsi", "coke", "frooti", "juice", "water", "soda", "drink", "thums", "sprite", "maaza", "lassi").any { lower.contains(it) } || emoji == "🥛" || emoji == "🥤"
    val isSnackOrGrocery = listOf("biscuit", "chips", "maggi", "noodle", "soap", "shampoo", "bread", "chocolate", "snack", "namkeen", "oil", "atta", "rice", "dal", "sugar", "salt", "spice", "masala").any { lower.contains(it) } || emoji in listOf("🍪", "🍜", "🧼", "🍞", "🍫", "🛍️")

    val (icon: ImageVector, bgColor: Color, fgColor: Color) = when {
        isPending -> Triple(
            Icons.Rounded.PendingActions,
            semantic.marigoldContainer,
            semantic.marigold
        )
        isLoose -> Triple(
            Icons.Rounded.Scale,
            semantic.marigoldContainer,
            semantic.marigold
        )
        isCafe -> Triple(
            Icons.Rounded.LocalCafe,
            semantic.cafeContainer,
            semantic.onCafeContainer
        )
        isDrink -> Triple(
            Icons.Rounded.LocalDrink,
            semantic.infoContainer,
            semantic.info
        )
        isSnackOrGrocery -> Triple(
            Icons.Rounded.ShoppingBag,
            semantic.snackContainer,
            semantic.onSnackContainer
        )
        else -> Triple(
            Icons.Rounded.Inventory2,
            semantic.successContainer,
            semantic.success
        )
    }

    val localBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = emoji) {
        value = if (emoji.startsWith("/")) {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(emoji)?.asImageBitmap() }.getOrNull()
            }
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape(RetailRadii.field))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        val loaded = localBitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clearAndSetSemantics {}
            )
        } else {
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
}

@Composable
fun StatusTag(text: String, tone: TagTone = TagTone.Neutral) {
    val semantic = LocalRetailSemanticColors.current
    val color = when (tone) {
        TagTone.Success -> semantic.success
        TagTone.Warning -> semantic.onMarigoldContainer
        TagTone.Danger -> semantic.udhaar
        TagTone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val containerColor = when (tone) {
        TagTone.Success -> semantic.successContainer
        TagTone.Warning -> semantic.marigoldContainer
        TagTone.Danger -> semantic.udhaarContainer
        TagTone.Neutral -> MaterialTheme.colorScheme.surfaceVariant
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
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = RetailSpacing.cardGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(RetailRadii.field))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp).clearAndSetSemantics {}
                    )
                }
            } else {
                ProductAvatar(emoji, size = 44, name = title)
            }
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
