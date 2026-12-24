package com.retailpos.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.retailpos.app.domain.EntitlementState
import com.retailpos.app.domain.SubscriptionEvaluation
import com.retailpos.app.domain.SubscriptionPlan
import com.retailpos.app.ui.theme.LocalRetailSemanticColors
import com.retailpos.app.ui.theme.RetailRadii
import com.retailpos.app.ui.theme.RetailSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ProLockPrompt(
    val title: String,
    val message: String,
    val actionLabel: String = "View Plans",
)

@Composable
fun ProUpgradeDialog(
    prompt: ProLockPrompt,
    onDismiss: () -> Unit,
    onViewPlans: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(prompt.title, fontWeight = FontWeight.Bold) },
        text = { Text(prompt.message, style = MaterialTheme.typography.bodyMedium) },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not now")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onViewPlans()
                },
                modifier = Modifier.heightIn(min = RetailSpacing.actionHeight),
                shape = RoundedCornerShape(RetailRadii.field),
            ) {
                Text(prompt.actionLabel, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
fun SubscriptionStatusBanner(
    text: String,
    isUrgent: Boolean,
    ctaLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalRetailSemanticColors.current
    val containerColor = if (isUrgent) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        semantic.marigold.copy(alpha = 0.14f)
    }
    val contentColor = if (isUrgent) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (isUrgent) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
    } else {
        semantic.marigold.copy(alpha = 0.40f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(RetailRadii.card),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = if (isUrgent) MaterialTheme.colorScheme.error else semantic.marigold,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAction) {
                Text(
                    text = ctaLabel,
                    fontWeight = FontWeight.Bold,
                    color = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

fun formatShortPlanDate(epochMs: Long?): String? {
    if (epochMs == null || epochMs <= 0L) return null
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("en-IN"))
    return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(formatter)
}

fun formatDayMonth(epochMs: Long?): String? {
    if (epochMs == null || epochMs <= 0L) return null
    val formatter = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("en-IN"))
    return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(formatter)
}

fun buildPlanSummarySubtitle(
    eval: SubscriptionEvaluation,
    trialEndEpochMs: Long?,
    periodEndEpochMs: Long?,
): String = when (eval.state) {
    EntitlementState.Trial -> {
        val day = eval.trialDayNumber ?: (15 - eval.daysRemaining + 1).coerceIn(1, 15)
        val ends = formatDayMonth(trialEndEpochMs)?.let { " · Ends $it" }.orEmpty()
        "Day $day of 15$ends"
    }
    EntitlementState.Active -> {
        val valid = formatShortPlanDate(periodEndEpochMs)?.let { " · Valid until $it" }
            ?: " · ${eval.daysRemaining}d left"
        "${eval.activeTier.label}$valid"
    }
    EntitlementState.GracePeriod -> "Grace period · ${eval.daysRemaining}d left"
    EntitlementState.SoftExpired -> "Free limit (15/day) · Renew for Pro"
}
