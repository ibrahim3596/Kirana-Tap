package com.retailpos.app.cloud

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retailpos.app.R
import com.retailpos.app.ui.InfoBanner
import com.retailpos.app.ui.PrimaryAction
import com.retailpos.app.ui.SectionTitle
import com.retailpos.app.ui.StatusTag
import com.retailpos.app.ui.SurfaceCard
import com.retailpos.app.ui.TagTone
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

internal class OAuthCallbackBuffer<T : Any> {
    private val _events = MutableSharedFlow<T>(replay = 1, extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun emit(event: T) {
        _events.tryEmit(event)
    }

    fun consume(event: T? = null) {
        if (event == null || _events.replayCache.lastOrNull() == event) {
            _events.resetReplayCache()
        }
    }
}

object OAuthCallbackBus {
    private val buffer = OAuthCallbackBuffer<Uri>()
    val uris = buffer.events

    fun emit(uri: Uri) = buffer.emit(uri)

    fun consume(uri: Uri? = null) = buffer.consume(uri)
}

sealed interface RazorpayCheckoutEvent {
    data class Success(
        val paymentId: String,
        val subscriptionId: String = "",
        val signature: String = "",
        val orderId: String = "",
    ) : RazorpayCheckoutEvent

    data class Error(
        val code: Int,
        val description: String,
        val title: String = "Payment not completed",
    ) : RazorpayCheckoutEvent
}

object RazorpayCheckoutBus {
    private val _events = MutableSharedFlow<RazorpayCheckoutEvent>(replay = 1, extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun emit(event: RazorpayCheckoutEvent) {
        _events.tryEmit(event)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun clearReplay() {
        _events.resetReplayCache()
    }
}

@Composable
fun CloudAccountSyncCard(
    shopName: String,
    shopPhone: String,
    receiptHeader: String,
    receiptFooter: String,
    isPrototypePreview: Boolean,
    embeddedInSheet: Boolean = false,
    onShopLinked: (() -> Unit)? = null,
    onSyncApplied: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val coordinator = remember(context) {
        CloudSyncCoordinator.getInstance(context)
    }
    val state by coordinator.state.collectAsState()

    var phone by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var otp by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var otpSent by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var channel by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(OtpChannel.SMS) }
    var joinCode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var memberName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var showJoinSection by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var localNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(coordinator) {
        OAuthCallbackBus.uris.collect { uri ->
            try {
                val res = coordinator.handleOAuthUri(uri)
                if (res is CloudResult.Success) {
                    val shopRes = coordinator.resolveExistingShopAndSync()
                    if (shopRes is CloudResult.Success && shopRes.value != null) {
                        onShopLinked?.invoke()
                        onSyncApplied?.invoke()
                    }
                }
            } finally {
                OAuthCallbackBus.consume(uri)
            }
        }
    }

    val containerContent: @Composable () -> Unit = {
        if (!embeddedInSheet) {
            SectionTitle("Multi-device sync & login")
        }
        if (!state.isConfigured) {
            val configMsg = if (com.retailpos.app.BuildConfig.DEBUG) {
                "Supabase keys are not set in local.properties yet. Add SUPABASE_URL and SUPABASE_ANON_KEY to enable live Phone/WhatsApp OTP, Google login, and family shop sync."
            } else {
                "Cloud sign-in is temporarily unavailable on this device. Your shop continues to work offline."
            }
            InfoBanner(configMsg)
        }

        val session = state.session
        if (session == null) {
            Text(
                "Sign in with Phone OTP (SMS or WhatsApp) or Google to sync this shop across family phones with equal access.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OtpChannel.entries.forEach { option ->
                    FilterChip(
                        selected = channel == option,
                        onClick = { channel = option },
                        label = { Text(option.label) },
                    )
                }
            }
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter(Char::isDigit).take(10) },
                label = { Text("10-digit mobile number") },
                placeholder = { Text("9876543210") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Send,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (otpSent) {
                OutlinedTextField(
                    value = otp,
                    onValueChange = { otp = it.filter(Char::isDigit).take(6) },
                    label = { Text("OTP code") },
                    placeholder = { Text("6-digit OTP") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryAction(
                    text = if (otpSent) "Verify OTP" else "Send ${channel.label}",
                    modifier = Modifier.weight(1f),
                    enabled = !state.isBusy && !isPrototypePreview,
                ) {
                    scope.launch {
                        if (!otpSent) {
                            val res = coordinator.sendPhoneOtp(phone, channel)
                            if (res is CloudResult.Success) otpSent = true
                        } else {
                            coordinator.verifyPhoneOtp(phone, otp)
                        }
                    }
                }
                if (otpSent) {
                    OutlinedButton(
                        onClick = { scope.launch { coordinator.sendPhoneOtp(phone, channel) } },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(0.6f),
                    ) { Text("Resend") }
                }
            }
            OutlinedButton(
                onClick = {
                    val oauthUrl = coordinator.googleOAuthUrl()
                    if (oauthUrl == null) {
                        localNotice = if (com.retailpos.app.BuildConfig.DEBUG) {
                            "Add SUPABASE_URL and SUPABASE_ANON_KEY in local.properties first."
                        } else {
                            "Google sign-in is temporarily unavailable. Please try again later."
                        }
                    } else {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl)))
                        } catch (_: ActivityNotFoundException) {
                            localNotice = "No browser app found to open Google sign-in."
                        }
                    }
                },
                enabled = !state.isBusy && !isPrototypePreview,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_google_logo),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text("Continue with Google")
                }
            }
        } else {
            val shop = state.linkedShop
            if (shop == null) {
                Text(
                    "Signed in as ${session.displayIdentity}",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                PrimaryAction(
                    text = "Link '$shopName' to cloud",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isBusy,
                ) {
                    scope.launch {
                        val res = coordinator.createCloudShop(shopName, shopPhone, receiptHeader, receiptFooter)
                        if (res is CloudResult.Success) onShopLinked?.invoke()
                    }
                }
                TextButton(
                    onClick = { showJoinSection = !showJoinSection },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (showJoinSection) "Hide family invite code"
                        else "Joining a family member's shop?"
                    )
                }
                if (showJoinSection) {
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase().filter(Char::isLetterOrDigit).take(12) },
                        label = { Text("Join family shop by invite code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = memberName,
                        onValueChange = { memberName = it },
                        label = { Text("Your name (for family member list)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val res = coordinator.joinByInviteCode(joinCode, memberName)
                                if (res is CloudResult.Success) onShopLinked?.invoke()
                            }
                        },
                        enabled = !state.isBusy && joinCode.length in 6..12,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Join shop") }
                }
            } else {
                SurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            shop.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        StatusTag("Family access", TagTone.Success)
                    }
                    Text(
                        session.displayIdentity,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        if (state.pendingOutboxCount == 0) "All synced" else "${state.pendingOutboxCount} changes waiting to sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.members.isNotEmpty()) {
                        Text(
                            "Family members (${state.members.size}): " + state.members.joinToString { it.displayName },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                SectionTitle("Family Invite")
                val invite = state.activeInvite
                if (invite == null) {
                    PrimaryAction(
                        text = "Create family invite code",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.isBusy,
                    ) {
                        scope.launch {
                            localNotice = null
                            coordinator.generateInviteCode()
                        }
                    }
                } else {
                    SurfaceCard {
                        Text(
                            invite.code,
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 4.sp,
                        )
                        Text(
                            "Valid for 24 hours · Full shop access",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(invite.code))
                                    localNotice = "Code copied"
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Copy")
                            }
                            PrimaryAction(
                                text = "Share",
                                modifier = Modifier.weight(1f),
                            ) {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Join ${shop.name} on KiranaTap using invite code: ${invite.code} (valid for 24 hours).",
                                    )
                                }
                                try {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share invite code"))
                                } catch (_: ActivityNotFoundException) {
                                    localNotice = "No app found to share invite code."
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                localNotice = null
                                coordinator.generateInviteCode()
                            }
                        },
                        enabled = !state.isBusy,
                    ) {
                        Text("Generate new code")
                    }
                }

                if (!embeddedInSheet) {
                    val eval = state.entitlement()
                    if (!eval.canUseCloudSync && eval.state == com.retailpos.app.domain.EntitlementState.Active) {
                        StatusTag("Solo Pro · Local only", TagTone.Neutral)
                        Text(
                            "Multi-phone cloud sync is included with Family Pro. Your shop data remains saved safely on this phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        var sheetSyncing by remember { mutableStateOf(false) }
                        Button(
                            onClick = {
                                if (sheetSyncing || state.isBusy) return@Button
                                sheetSyncing = true
                                scope.launch {
                                    try {
                                        val res = coordinator.syncNow()
                                        if (res is CloudResult.Success) onSyncApplied?.invoke()
                                    } finally {
                                        sheetSyncing = false
                                    }
                                }
                            },
                            enabled = !sheetSyncing && !state.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (sheetSyncing || state.isBusy) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                                Text("Syncing…")
                            } else {
                                Text("Sync now")
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { showSignOutConfirm = true }) {
                Text("Sign out")
            }
        }
        if (showSignOutConfirm) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showSignOutConfirm = false },
                title = { Text("Sign out of cloud account?") },
                text = {
                    val pendingMsg = if (state.pendingOutboxCount > 0) {
                        "You have ${state.pendingOutboxCount} pending changes not yet synced. Signing out clears the sync queue, though your local offline shop data stays on this phone."
                    } else {
                        "Your local offline shop data stays on this phone. You can sign back in anytime."
                    }
                    Text(pendingMsg)
                },
                dismissButton = {
                    TextButton(onClick = { showSignOutConfirm = false }) { Text("Cancel") }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showSignOutConfirm = false
                            scope.launch { coordinator.signOut() }
                        }
                    ) {
                        Text("Sign out", color = MaterialTheme.colorScheme.error)
                    }
                },
            )
        }

        val message = localNotice ?: state.statusMessage
        val err = state.errorMessage
        if (message != null) {
            Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        if (err != null) {
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }

    if (embeddedInSheet) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            containerContent()
        }
    } else {
        SurfaceCard {
            containerContent()
        }
    }
}
