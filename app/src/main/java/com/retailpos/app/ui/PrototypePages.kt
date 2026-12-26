package com.retailpos.app.ui

import android.Manifest
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.retailpos.app.ui.theme.LocalRetailSemanticColors
import androidx.compose.ui.res.painterResource
import com.retailpos.app.R
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.retailpos.app.camera.CaptureAccumulator
import com.retailpos.app.camera.LiveBarcodeScannerCard
import com.retailpos.app.camera.LiveProductCaptureCard
import com.retailpos.app.camera.ParsedProductSuggestion
import com.retailpos.app.camera.ProductOcrParser
import com.retailpos.app.data.CollectiveCatalogRepository
import com.retailpos.app.cloud.CloudAccountSyncCard
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retailpos.app.security.BackupCryptoCodec
import com.retailpos.app.security.BackupFormatException
import com.retailpos.app.ui.theme.RetailPalette
import com.retailpos.app.share.BillShareFormatter
import com.retailpos.app.share.BluetoothThermalPrinterHelper
import com.retailpos.app.share.EscPosReceiptEncoder
import com.retailpos.app.share.PairedPrinter
import com.retailpos.app.share.PickContactButton
import com.retailpos.app.share.PrinterConfig
import com.retailpos.app.share.ReceiptPrintHelper
import com.retailpos.app.share.ThermalPaperWidth
import com.retailpos.app.share.UpiPaymentHelper
import com.retailpos.app.share.UpiQrCodeView
import com.retailpos.app.share.WhatsAppShareHelper
import com.retailpos.app.ui.theme.RetailRadii
import com.retailpos.app.ui.theme.RetailSpacing
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WelcomeAuthPage(
    store: RetailStoreContract,
    onExistingShopRestored: () -> Unit,
    onSignedInNeedsShop: () -> Unit,
    onContinueOffline: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coordinator = remember(store.isPrototypePreview) {
        if (store.isPrototypePreview) null else com.retailpos.app.data.RetailStoreProvider.cloudCoordinator(context)
    }
    val cloudState = coordinator?.state?.collectAsState()?.value

    var channel by remember { mutableStateOf(com.retailpos.app.cloud.OtpChannel.SMS) }
    var phone by remember { mutableStateOf(store.ownerPhone.filter(Char::isDigit).takeLast(10)) }
    var otp by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }
    var checkingShop by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    suspend fun handlePostAuth() {
        val activeCoordinator = coordinator ?: return
        checkingShop = true
        localError = null
        when (val res = activeCoordinator.resolveExistingShopAndSync()) {
            is com.retailpos.app.cloud.CloudResult.Success -> {
                checkingShop = false
                if (res.value != null) {
                    store.refreshFromStore()
                    store.setupComplete = true
                    store.tutorialSeen = true
                    onExistingShopRestored()
                } else {
                    onSignedInNeedsShop()
                }
            }
            is com.retailpos.app.cloud.CloudResult.Error -> {
                checkingShop = false
                localError = res.message
            }
        }
    }

    LaunchedEffect(coordinator) {
        if (coordinator == null) return@LaunchedEffect
        com.retailpos.app.cloud.OAuthCallbackBus.uris.collect { uri ->
            val authRes = try {
                coordinator.handleOAuthUri(uri)
            } finally {
                com.retailpos.app.cloud.OAuthCallbackBus.consume(uri)
            }
            if (authRes is com.retailpos.app.cloud.CloudResult.Success) {
                handlePostAuth()
            }
        }
    }

    val isBusy = (cloudState?.isBusy == true) || checkingShop
    val cloudConfigured = cloudState?.isConfigured == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .testTag("overlay-scroll")
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        KiranaTapBrandBadge(size = 64.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            text = "KiranaTap",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Bill in seconds. Track every rupee.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))

        if (checkingShop) {
            SurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                    Text("Checking your shop...", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Button(
            onClick = {
                localError = null
                val url = coordinator?.googleOAuthUrl()
                if (url == null) {
                    localError = "Cloud login is unavailable in this build."
                } else {
                    try {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url))
                        )
                    } catch (_: android.content.ActivityNotFoundException) {
                        localError = "No browser app found to open Google sign-in."
                    }
                }
            },
            enabled = !isBusy && cloudConfigured && !store.isPrototypePreview,
            modifier = Modifier.fillMaxWidth().heightIn(min = RetailSpacing.fieldHeight),
            shape = RoundedCornerShape(RetailRadii.field),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_google_logo),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text("Continue with Google", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }

        if (!cloudConfigured && !store.isPrototypePreview) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (com.retailpos.app.BuildConfig.DEBUG) {
                    "Cloud sign-in is unavailable without Supabase keys; use Continue offline below."
                } else {
                    "Cloud sign-in is currently unavailable; use Continue offline below."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                "or sign in with mobile",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.material3.HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
        Spacer(Modifier.height(16.dp))

        SurfaceCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.retailpos.app.cloud.OtpChannel.entries.forEach { option ->
                    androidx.compose.material3.FilterChip(
                        selected = channel == option,
                        onClick = { channel = option },
                        label = { Text(option.label) },
                    )
                }
            }
            OutlinedTextField(
                value = phone,
                onValueChange = {
                    phone = it.filter(Char::isDigit).take(10)
                    localError = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Mobile number") },
                prefix = { Text("+91 ") },
                placeholder = { Text("9876543210") },
                singleLine = true,
                shape = RoundedCornerShape(RetailRadii.field),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            if (otpSent) {
                OutlinedTextField(
                    value = otp,
                    onValueChange = {
                        otp = it.filter(Char::isDigit).take(6)
                        localError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("OTP code") },
                    placeholder = { Text("6-digit OTP") },
                    singleLine = true,
                    shape = RoundedCornerShape(RetailRadii.field),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (coordinator == null) return@OutlinedButton
                        localError = null
                        scope.launch {
                            if (!otpSent) {
                                val res = coordinator.sendPhoneOtp(phone, channel)
                                if (res is com.retailpos.app.cloud.CloudResult.Success) otpSent = true
                            } else {
                                val res = coordinator.verifyPhoneOtp(phone, otp)
                                if (res is com.retailpos.app.cloud.CloudResult.Success) {
                                    handlePostAuth()
                                }
                            }
                        }
                    },
                    enabled = !isBusy && cloudConfigured && !store.isPrototypePreview,
                    modifier = Modifier.weight(1f).heightIn(min = RetailSpacing.actionHeight),
                    shape = RoundedCornerShape(RetailRadii.field),
                ) {
                    Text(if (otpSent) "Verify OTP" else "Send OTP", fontWeight = FontWeight.SemiBold)
                }
                if (otpSent) {
                    OutlinedButton(
                        onClick = {
                            if (coordinator == null) return@OutlinedButton
                            scope.launch { coordinator.sendPhoneOtp(phone, channel) }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.heightIn(min = RetailSpacing.actionHeight),
                        shape = RoundedCornerShape(RetailRadii.field),
                    ) {
                        Text("Resend")
                    }
                }
            }
        }

        val displayedError = localError ?: cloudState?.errorMessage
        if (!displayedError.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                displayedError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        } else if (!cloudState?.statusMessage.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                cloudState?.statusMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.weight(1f, fill = true))
        Spacer(Modifier.height(16.dp))
        TextButton(
            onClick = {
                localError = null
                onContinueOffline()
            },
            enabled = !checkingShop,
            modifier = Modifier.heightIn(min = RetailSpacing.actionHeight),
        ) {
            Text(
                "Continue offline",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun ShopQuickSetupPage(
    store: RetailStoreContract,
    onShopReady: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coordinator = remember(store.isPrototypePreview) {
        if (store.isPrototypePreview) null else com.retailpos.app.data.RetailStoreProvider.cloudCoordinator(context)
    }
    val cloudState = coordinator?.state?.collectAsState()?.value
    val isSignedIn = cloudState?.session != null

    val initialPhone = remember(store.shopPhone, cloudState?.session?.phone) {
        store.shopPhone.ifBlank {
            cloudState?.session?.phone?.filter(Char::isDigit)?.takeLast(10).orEmpty()
        }
    }
    var shopName by remember { mutableStateOf(if (store.shopName == "Your Shop") "" else store.shopName) }
    var shopPhone by remember { mutableStateOf(initialPhone) }
    var showInviteSection by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var memberName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .testTag("overlay-scroll")
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        KiranaTapBrandBadge(size = 48.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "Name your shop",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "You can change this anytime in Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SurfaceCard {
            FormField("Shop name", shopName, {
                shopName = it
                error = null
            }, "e.g. Sharma Kirana Store")
            FormField("Shop phone (optional)", shopPhone, {
                shopPhone = it.filter(Char::isDigit).take(10)
            }, "10-digit mobile number", phoneInput = true)

            if (error != null) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = {
                    val cleanName = shopName.trim()
                    if (cleanName.isBlank()) {
                        error = "Enter a shop name."
                        return@Button
                    }
                    val cleanPhone = shopPhone.filter(Char::isDigit).takeLast(10)
                    if (coordinator != null && isSignedIn) {
                        busy = true
                        error = null
                        scope.launch {
                            store.updateShopIdentity(cleanName, cleanPhone)
                            val res = coordinator.createCloudShop(
                                shopName = cleanName,
                                shopPhone = cleanPhone,
                                receiptHeader = store.receiptHeader,
                                receiptFooter = store.receiptFooter,
                            )
                            busy = false
                            if (res is com.retailpos.app.cloud.CloudResult.Error) {
                                error = res.message
                            } else {
                                store.setupComplete = true
                                store.tutorialSeen = true
                                onShopReady()
                            }
                        }
                    } else {
                        store.updateShopIdentity(cleanName, cleanPhone)
                        store.setupComplete = true
                        store.tutorialSeen = true
                        onShopReady()
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = RetailSpacing.fieldHeight),
                shape = RoundedCornerShape(RetailRadii.field),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    if (busy) "Opening shop…" else "Open my shop",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (isSignedIn && coordinator != null) {
            TextButton(
                onClick = { showInviteSection = !showInviteSection },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("Joining a family shop? Enter invite code")
            }
            if (showInviteSection) {
                SurfaceCard {
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = {
                            inviteCode = it.uppercase().filter(Char::isLetterOrDigit).take(12)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Family invite code") },
                        singleLine = true,
                        shape = RoundedCornerShape(RetailRadii.field),
                    )
                    FormField("Your name", memberName, { memberName = it }, "For family member list")
                    OutlinedButton(
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                when (val joinRes = coordinator.joinByInviteCode(inviteCode, memberName)) {
                                    is com.retailpos.app.cloud.CloudResult.Success -> {
                                        coordinator.syncNow()
                                        store.refreshFromStore()
                                        store.setupComplete = true
                                        store.tutorialSeen = true
                                        busy = false
                                        onShopReady()
                                    }
                                    is com.retailpos.app.cloud.CloudResult.Error -> {
                                        busy = false
                                        error = joinRes.message
                                    }
                                }
                            }
                        },
                        enabled = !busy && inviteCode.length in 6..12,
                        modifier = Modifier.fillMaxWidth().heightIn(min = RetailSpacing.actionHeight),
                        shape = RoundedCornerShape(RetailRadii.field),
                    ) {
                        Text("Join shop", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun TutorialPage(store: RetailStoreContract, onSkip: () -> Unit, onDone: () -> Unit) {
    var step by remember { mutableStateOf(0) }
    val steps = listOf(
        "Stock fast offline" to "Search the 47K+ offline kirana catalog, scan barcodes, or add loose items by weight and volume.",
        "Fast billing & Khata" to "Bill by piece, weight, or ₹ amount. Collect Cash, direct UPI, or customer Udhaar with instant WhatsApp receipts.",
        "Finish pending items" to "Items sold quickly before stock setup wait in Pending Items so you can add cost and remaining quantity later.",
        "Track profit & sync" to "My Sales shows bills, net profit after expenses, Udhaar reminders, and optional multi-device cloud sync."
    )
    OverlayFrame("Quick tour", "4-step walkthrough of KiranaTap", onBack = onSkip, showBack = true) {
        SurfaceCard {
            LinearProgressIndicator(
                progress = { (step + 1) / steps.size.toFloat() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Step ${step + 1} of ${steps.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(steps[step].first, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(steps[step].second, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step > 0) {
                SecondaryAction("Previous", Modifier.weight(1f)) { step -= 1 }
            }
            PrimaryAction(
                text = if (step == steps.lastIndex) "Start billing" else "Next",
                modifier = Modifier.weight(1f)
            ) {
                if (step == steps.lastIndex) onDone() else step += 1
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("This tutorial is a text walkthrough in the prototype preview.")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OverlayFrame(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    showBack: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                if (showBack) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                navigationIconContentColor = MaterialTheme.colorScheme.onSurface
            )
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            modifier = Modifier.weight(1f).imePadding().verticalScroll(rememberScrollState()).testTag("overlay-scroll").padding(horizontal = RetailSpacing.lg, vertical = RetailSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
internal fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    numeric: Boolean = false,
    secure: Boolean = false,
    phoneInput: Boolean = false,
    wholeNumber: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            shape = RoundedCornerShape(RetailRadii.field),
            visualTransformation = if (secure) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = when {
                    secure && (numeric || wholeNumber) -> KeyboardType.NumberPassword
                    secure -> KeyboardType.Password
                    phoneInput -> KeyboardType.Phone
                    wholeNumber -> KeyboardType.Number
                    numeric -> KeyboardType.Decimal
                    else -> KeyboardType.Text
                }
            )
        )
    }
}

private fun rupeesToPaise(value: String): Long? =
    com.retailpos.app.domain.RetailMoney.parseRupeesToPaise(value)

internal object SupportConfig {
    const val WHATSAPP_NUMBER = ""
    const val SUPPORT_EMAIL = "support@kiranatap.com"
    const val PRIVACY_POLICY_URL = "https://kiranatap.com/privacy"
    const val TERMS_OF_SERVICE_URL = "https://kiranatap.com/terms"
}

private fun formatExpiryDate(epochMs: Long?): String? {
    if (epochMs == null || epochMs <= 0L) return null
    return SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(epochMs))
}

private enum class SettingsSheet {
    Plan,
    ReceiptUpi,
    ThermalPrinter,
    CloudSync,
    BackupRestore,
    HelpPrivacy,
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    badge: String? = null,
    badgeTone: TagTone = TagTone.Neutral,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = RetailSpacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badge != null) {
            StatusTag(badge, badgeTone)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(RetailRadii.card),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(
    store: RetailStoreContract,
    onBack: () -> Unit,
    onShopProfile: () -> Unit,
    onTutorial: () -> Unit,
    onNotify: (String) -> Unit = {},
    initialOpenPlan: Boolean = false,
    onConsumedOpenPlan: () -> Unit = {},
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val semantic = LocalRetailSemanticColors.current
    val emeraldAccent = MaterialTheme.colorScheme.primary
    val marigoldAccent = semantic.marigold
    val slateAccent = MaterialTheme.colorScheme.onSurfaceVariant

    val coordinator = remember(store.isPrototypePreview) {
        if (store.isPrototypePreview) null else com.retailpos.app.data.RetailStoreProvider.cloudCoordinator(context)
    }
    val cloudState = coordinator?.state?.collectAsState()?.value
    val isSignedIn = cloudState?.session != null
    val isLinked = cloudState?.linkedShop != null
    val evaluation = cloudState?.entitlement()
        ?: com.retailpos.app.domain.SubscriptionPolicy.evaluate(null, System.currentTimeMillis())
    val activePlanLabel = when (cloudState?.subscription?.planCode) {
        com.retailpos.app.domain.SubscriptionPlan.SoloAnnual999.code -> "Solo · Annual"
        com.retailpos.app.domain.SubscriptionPlan.SoloMonthly99.code -> "Solo · 30d"
        com.retailpos.app.domain.SubscriptionPlan.Annual1999.code -> "Family · Annual"
        com.retailpos.app.domain.SubscriptionPlan.Monthly199.code -> "Family · 30d"
        else -> "Active"
    }
    val (planBadge, planTone) = when (evaluation.state) {
        com.retailpos.app.domain.EntitlementState.Trial -> "Trial · ${evaluation.daysRemaining}d left" to TagTone.Neutral
        com.retailpos.app.domain.EntitlementState.Active -> activePlanLabel to TagTone.Success
        com.retailpos.app.domain.EntitlementState.GracePeriod -> "Grace · ${evaluation.daysRemaining}d" to TagTone.Warning
        com.retailpos.app.domain.EntitlementState.SoftExpired -> "Free (15/day)" to TagTone.Danger
    }
    val effectiveTrialEndMs = remember(cloudState?.subscription?.trialEndsAtEpochMs, cloudState?.localTrialStartedAtEpochMs) {
        val localEnd = cloudState?.localTrialStartedAtEpochMs?.plus(com.retailpos.app.domain.SubscriptionPolicy.DEFAULT_TRIAL_MS)
        val serverEnd = cloudState?.subscription?.trialEndsAtEpochMs
        when {
            localEnd != null && serverEnd != null -> minOf(localEnd, serverEnd)
            serverEnd != null -> serverEnd
            else -> localEnd
        }
    }
    val planSubtitle = buildPlanSummarySubtitle(
        eval = evaluation,
        trialEndEpochMs = effectiveTrialEndMs,
        periodEndEpochMs = cloudState?.subscription?.currentPeriodEndEpochMs,
    )

    var isSyncing by remember { mutableStateOf(false) }
    var checkoutLoadingPlan by remember { mutableStateOf<String?>(null) }

    var activeSheet by remember { mutableStateOf<SettingsSheet?>(null) }
    LaunchedEffect(initialOpenPlan) {
        if (initialOpenPlan) {
            activeSheet = SettingsSheet.Plan
            onConsumedOpenPlan()
        }
    }
    var cloudBannerMessage by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeTitle by remember { mutableStateOf("Notice") }
    var showJoiningCode by remember { mutableStateOf(false) }
    var generatedCode by remember { mutableStateOf<String?>(null) }

    var showAppLockDialog by remember { mutableStateOf(false) }
    var showCreatePassphraseDialog by remember { mutableStateOf(false) }
    var pendingCreatePassphrase by remember { mutableStateOf<String?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupError by remember { mutableStateOf<String?>(null) }
    var printerConfig by remember { mutableStateOf(BluetoothThermalPrinterHelper.loadConfig(context)) }
    var showPrinterPicker by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deleteConfirmText by remember { mutableStateOf("") }
    var deleteAccountBusy by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var pairedPrinters by remember { mutableStateOf<List<PairedPrinter>>(emptyList()) }
    var printerBusy by remember { mutableStateOf(false) }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pairedPrinters = BluetoothThermalPrinterHelper.listPairedPrinters(context)
            showPrinterPicker = true
        } else {
            noticeTitle = "Bluetooth permission"
            notice = "Allow Nearby devices permission to list and connect to paired Bluetooth printers."
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val passphrase = pendingCreatePassphrase
        pendingCreatePassphrase = null
        if (uri == null || passphrase == null) {
            showCreatePassphraseDialog = false
            return@rememberLauncherForActivityResult
        }
        backupBusy = true
        backupError = null
        coroutineScope.launch {
            try {
                val encrypted = withContext(Dispatchers.Default) {
                    store.createEncryptedBackupBytes(passphrase)
                }
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: error("Could not open the chosen backup location.")
                    out.use { it.write(encrypted) }
                }
                backupBusy = false
                showCreatePassphraseDialog = false
                onNotify("Phone backup saved (${encrypted.size / 1024} KB). Keep your backup password safe.")
            } catch (ex: Exception) {
                android.util.Log.w("KiranaTap", "Encrypted backup export failed", ex)
                backupBusy = false
                showCreatePassphraseDialog = false
                noticeTitle = "Backup failed"
                notice = "Unable to save the encrypted backup file. Check storage space and try again."
            }
        }
    }

    val openRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            restoreUri = uri
            backupError = null
        }
    }

    val startPlanCheckout: (String) -> Unit = { planCode ->
        when {
            checkoutLoadingPlan != null -> Unit
            store.isPrototypePreview -> {
                noticeTitle = "Preview only"
                notice = "Subscription checkout is disabled in preview mode. Offline billing is always free."
            }
            coordinator == null || cloudState == null || !cloudState.isConfigured -> {
                noticeTitle = "Cloud not configured"
                notice = if (com.retailpos.app.BuildConfig.DEBUG) {
                    "Configure Supabase URL and anon key to enable payment checkout."
                } else {
                    "Online checkout is currently unavailable. Please try again later."
                }
            }
            cloudState.session == null || cloudState.linkedShop == null -> {
                cloudBannerMessage = "Sign in and link your shop to activate your plan."
                activeSheet = SettingsSheet.CloudSync
            }
            else -> {
                checkoutLoadingPlan = planCode
                coroutineScope.launch {
                    try {
                        when (val res = coordinator.startSubscriptionCheckout(planCode)) {
                            is com.retailpos.app.cloud.CloudResult.Success<*> -> {
                                val checkout = res.value as com.retailpos.app.cloud.SubscriptionCheckoutResponse
                                val planMeta = com.retailpos.app.domain.SubscriptionPlan.fromCode(checkout.planCode)
                                val activity = context as? android.app.Activity
                                if (activity != null && checkout.keyId.isNotBlank() && checkout.orderId.isNotBlank()) {
                                    val openedNative = runCatching {
                                        val rzp = com.razorpay.Checkout()
                                        rzp.setKeyID(checkout.keyId)
                                        val options = org.json.JSONObject().apply {
                                            put("order_id", checkout.orderId)
                                            put("amount", if (checkout.amountPaise > 0L) checkout.amountPaise else planMeta.pricePaise)
                                            put("currency", checkout.currency.ifBlank { "INR" })
                                            put("name", "KiranaTap")
                                            put("description", "${planMeta.label} (${planMeta.intervalLabel}) · Prepaid")
                                            put("theme.color", "#1F4E3D")
                                            val prefill = org.json.JSONObject().apply {
                                                if (cloudState.session.email.isNotBlank()) put("email", cloudState.session.email)
                                                if (cloudState.session.phone.isNotBlank()) put("contact", cloudState.session.phone)
                                            }
                                            if (prefill.length() > 0) put("prefill", prefill)
                                        }
                                        rzp.open(activity, options)
                                        true
                                    }.getOrDefault(false)
                                    if (openedNative) return@launch
                                }
                                if (activity != null && checkout.keyId.isNotBlank() && checkout.subscriptionId.isNotBlank()) {
                                    val openedNative = runCatching {
                                        val rzp = com.razorpay.Checkout()
                                        rzp.setKeyID(checkout.keyId)
                                        val options = org.json.JSONObject().apply {
                                            put("subscription_id", checkout.subscriptionId)
                                            put("name", "KiranaTap")
                                            put("description", "${planMeta.label} (${planMeta.intervalLabel})")
                                            put("theme.color", "#1F4E3D")
                                            val prefill = org.json.JSONObject().apply {
                                                if (cloudState.session.email.isNotBlank()) put("email", cloudState.session.email)
                                                if (cloudState.session.phone.isNotBlank()) put("contact", cloudState.session.phone)
                                            }
                                            if (prefill.length() > 0) put("prefill", prefill)
                                        }
                                        rzp.open(activity, options)
                                        true
                                    }.getOrDefault(false)
                                    if (openedNative) return@launch
                                }
                                if (checkout.shortUrl.isNotBlank()) {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse(checkout.shortUrl)
                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }.onFailure {
                                        noticeTitle = "Checkout link ready"
                                        notice = "Open this payment link to complete your pass: ${checkout.shortUrl}"
                                    }
                                } else {
                                    noticeTitle = "Subscription checkout"
                                    notice = "Unable to open checkout on this device."
                                }
                            }
                            is com.retailpos.app.cloud.CloudResult.Error -> {
                                noticeTitle = "Subscription checkout"
                                notice = res.message
                            }
                        }
                    } finally {
                        checkoutLoadingPlan = null
                    }
                }
            }
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(coordinator) {
        if (coordinator == null) return@LaunchedEffect
        com.retailpos.app.cloud.RazorpayCheckoutBus.events.collect { event ->
            when (event) {
                is com.retailpos.app.cloud.RazorpayCheckoutEvent.Success -> {
                    com.retailpos.app.cloud.RazorpayCheckoutBus.clearReplay()
                    val verifyRes = coordinator.verifyAndRefreshSubscription(
                        subscriptionId = event.subscriptionId,
                        paymentId = event.paymentId,
                        signature = event.signature,
                        orderId = event.orderId,
                    )
                    if (verifyRes is com.retailpos.app.cloud.CloudResult.Success) {
                        if (activeSheet == SettingsSheet.Plan) activeSheet = null
                        noticeTitle = "Pass activated!"
                        notice = "Your KiranaTap prepaid pass is now active with no auto-debit."
                    } else if (verifyRes is com.retailpos.app.cloud.CloudResult.Error) {
                        noticeTitle = "Verification pending"
                        notice = verifyRes.message
                    }
                }
                is com.retailpos.app.cloud.RazorpayCheckoutEvent.Error -> {
                    com.retailpos.app.cloud.RazorpayCheckoutBus.clearReplay()
                    if (event.title == "Payment cancelled") {
                        onNotify(event.description)
                    } else {
                        noticeTitle = event.title
                        notice = event.description
                    }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, coordinator, isSignedIn, isLinked) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && coordinator != null && isSignedIn && isLinked) {
                coroutineScope.launch {
                    val drained = coordinator.drainPendingRazorpayVerification()
                    if (drained is com.retailpos.app.cloud.CloudResult.Success) {
                        if (activeSheet == SettingsSheet.Plan) activeSheet = null
                        noticeTitle = "Pass activated!"
                        notice = "Your KiranaTap prepaid pass is now active with no auto-debit."
                    } else {
                        coordinator.refreshSubscription()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val cloudIdentity = cloudState?.session?.let { s ->
        s.email.ifBlank { s.phone }.ifBlank { s.displayIdentity }
    }
    val cloudStatusLine = when {
        isSignedIn && isLinked -> {
            val pending = cloudState?.pendingOutboxCount ?: 0
            val base = "Synced · $cloudIdentity"
            if (pending > 0) "$base · $pending changes waiting to sync" else base
        }
        isSignedIn -> "Signed in · Tap Cloud Sync to link shop"
        else -> "Offline mode · Sign in for family sync & backup"
    }

    OverlayFrame("Settings", "Shop account and preferences", onBack) {
        // Unified Shop & Cloud Hero Card
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KiranaTapBrandBadge(size = 40.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        store.shopName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        cloudStatusLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusTag(if (store.joinedShopCode == null) "Owner" else "Staff", TagTone.Success)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryAction("Edit shop", Modifier.weight(1f), onClick = onShopProfile)
                if (isSignedIn && isLinked && coordinator != null) {
                    if (!evaluation.canUseCloudSync && evaluation.state == com.retailpos.app.domain.EntitlementState.Active) {
                        OutlinedButton(
                            onClick = { activeSheet = SettingsSheet.Plan },
                            modifier = Modifier.weight(1f).heightIn(min = RetailSpacing.actionHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                        ) {
                            Text("Solo Pro · Local only", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (isSyncing) return@Button
                                isSyncing = true
                                coroutineScope.launch {
                                    try {
                                        when (val res = coordinator.syncNow()) {
                                            is com.retailpos.app.cloud.CloudResult.Success -> {
                                                store.refreshFromStore()
                                                onNotify(res.value)
                                            }
                                            is com.retailpos.app.cloud.CloudResult.Error -> {
                                                noticeTitle = "Cloud sync"
                                                notice = res.message
                                            }
                                        }
                                    } finally {
                                        isSyncing = false
                                    }
                                }
                            },
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f).heightIn(min = RetailSpacing.actionHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Syncing…", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            } else {
                                Text("Sync now", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                } else {
                    PrimaryAction(
                        text = if (isSignedIn && !isLinked) "Link & Sync Shop" else "Sign in to back up & sync",
                        modifier = Modifier.weight(1.4f),
                    ) {
                        cloudBannerMessage = null
                        activeSheet = SettingsSheet.CloudSync
                    }
                }
            }
        }

        // Group 1 — Billing & Plan
        evaluation.bannerText?.let { bannerText ->
            SubscriptionStatusBanner(
                text = bannerText,
                isUrgent = evaluation.state == com.retailpos.app.domain.EntitlementState.SoftExpired,
                ctaLabel = if (evaluation.state == com.retailpos.app.domain.EntitlementState.Trial) "Upgrade" else "Renew",
                onAction = { activeSheet = SettingsSheet.Plan },
            )
        }
        SectionTitle("Billing & Plan")
        SettingsGroupCard {
            SettingsMenuRow(
                icon = Icons.Rounded.WorkspacePremium,
                iconTint = marigoldAccent,
                title = "KiranaTap Plan",
                subtitle = planSubtitle,
                badge = planBadge,
                badgeTone = planTone,
                onClick = { activeSheet = SettingsSheet.Plan },
            )
            ListDivider()
            SettingsMenuRow(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                iconTint = emeraldAccent,
                title = "Receipt & UPI QR",
                subtitle = if (store.shopUpiVpa.isNotBlank()) store.shopUpiVpa else "Header, footer & shop UPI ID",
                badge = if (store.shopUpiVpa.isNotBlank()) "UPI ready" else "UPI optional",
                badgeTone = if (store.shopUpiVpa.isNotBlank()) TagTone.Success else TagTone.Neutral,
                onClick = { activeSheet = SettingsSheet.ReceiptUpi },
            )
            ListDivider()
            SettingsMenuRow(
                icon = Icons.Rounded.Print,
                iconTint = slateAccent,
                title = "Thermal Printer",
                subtitle = if (printerConfig.isConfigured) printerConfig.name else "No Bluetooth printer selected",
                badge = if (printerConfig.isConfigured) "${printerConfig.paperWidth.mm}mm" else "Not paired",
                badgeTone = if (printerConfig.isConfigured) TagTone.Success else TagTone.Neutral,
                onClick = { activeSheet = SettingsSheet.ThermalPrinter },
            )
        }

        // Group 2 — Family Sync & Security
        SectionTitle("Family Sync & Security")
        SettingsGroupCard {
            SettingsMenuRow(
                icon = if (isSignedIn && isLinked) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                iconTint = if (isSignedIn && isLinked) emeraldAccent else slateAccent,
                title = "Cloud Sync & Family",
                subtitle = if (isLinked) "Linked · ${cloudState?.linkedShop?.name.orEmpty()}" else "Phone OTP, Google & family invites",
                badge = if (isLinked) "Linked" else "Sign in",
                badgeTone = if (isLinked) TagTone.Success else TagTone.Neutral,
                onClick = {
                    cloudBannerMessage = null
                    activeSheet = SettingsSheet.CloudSync
                },
            )
            ListDivider()
            SettingsMenuRow(
                icon = Icons.Rounded.Lock,
                iconTint = emeraldAccent,
                title = "App Lock",
                subtitle = if (store.appLockEnabled) "PIN lock enabled" else "Optional owner PIN protection",
                badge = if (store.appLockEnabled) "On" else "Off",
                badgeTone = if (store.appLockEnabled) TagTone.Success else TagTone.Neutral,
                onClick = {
                    if (store.isPrototypePreview) {
                        onNotify("App lock is disabled in prototype preview.")
                    } else {
                        showAppLockDialog = true
                    }
                },
            )
            ListDivider()
            SettingsMenuRow(
                icon = Icons.Rounded.Security,
                iconTint = marigoldAccent,
                title = "Phone Backup",
                subtitle = "Save or restore a password-protected copy",
                onClick = { activeSheet = SettingsSheet.BackupRestore },
            )
            ListDivider()
            val gstPrefs = remember(context) {
                context.getSharedPreferences("retailpos_local_prefs", android.content.Context.MODE_PRIVATE)
            }
            var gstShopMode by remember { mutableStateOf(gstPrefs.getBoolean("gst_shop_mode", false)) }
            SettingsMenuRow(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                iconTint = slateAccent,
                title = "GST Shop Mode",
                subtitle = if (gstShopMode) "Showing GSTIN & GST slab hints on scans" else "Hidden for faster daily billing",
                badge = if (gstShopMode) "On" else "Off",
                badgeTone = if (gstShopMode) TagTone.Success else TagTone.Neutral,
                onClick = {
                    gstShopMode = !gstShopMode
                    gstPrefs.edit().putBoolean("gst_shop_mode", gstShopMode).apply()
                    onNotify(if (gstShopMode) "GST Shop Mode enabled" else "GST Shop Mode hidden")
                },
            )
        }

        // Group 3 — App & Support
        SectionTitle("App & Support")
        SettingsGroupCard {
            SettingsMenuRow(
                icon = Icons.Rounded.Explore,
                iconTint = emeraldAccent,
                title = "Quick tour",
                subtitle = "4-step walkthrough of billing, stock & Udhaar",
                onClick = onTutorial,
            )
            ListDivider()
            SettingsMenuRow(
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                iconTint = slateAccent,
                title = "Help & Privacy",
                subtitle = "Offline-first privacy & support",
                onClick = { activeSheet = SettingsSheet.HelpPrivacy },
            )
        }

        if (store.isPrototypePreview) {
            SurfaceCard {
                SectionTitle("Language (preview)")
                MutedText("Language selection is preview-only; translated interface strings will be connected in the localization stage.")
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap)) {
                    listOf("English", "हिन्दी", "తెలుగు").forEach { language ->
                        if (store.selectedLanguage == language) Button(onClick = { store.selectedLanguage = language }) { Text(language) }
                        else OutlinedButton(onClick = { store.selectedLanguage = language }) { Text(language) }
                    }
                }
            }
        }

        Text(
            "KiranaTap · Works without internet",
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        // Focused ModalBottomSheets
        when (activeSheet) {
            SettingsSheet.Plan -> {
                val isActive = evaluation.state == com.retailpos.app.domain.EntitlementState.Active
                val activePlan = evaluation.activeTier
                val defaultFamily = isLinked || (isActive && activePlan.isFamilyTier)
                var selectedTierIndex by remember(activeSheet, defaultFamily) {
                    mutableStateOf(if (defaultFamily) 1 else 0)
                }
                val isFamilySelected = selectedTierIndex == 1
                val annualCode = if (isFamilySelected) {
                    com.retailpos.app.domain.SubscriptionPlan.Annual1999.code
                } else {
                    com.retailpos.app.domain.SubscriptionPlan.SoloAnnual999.code
                }
                val monthlyCode = if (isFamilySelected) {
                    com.retailpos.app.domain.SubscriptionPlan.Monthly199.code
                } else {
                    com.retailpos.app.domain.SubscriptionPlan.SoloMonthly99.code
                }
                val isAnnualSameTierActive = isActive && activePlan.isFamilyTier == isFamilySelected &&
                    (activePlan.code == com.retailpos.app.domain.SubscriptionPlan.Annual1999.code ||
                        activePlan.code == com.retailpos.app.domain.SubscriptionPlan.SoloAnnual999.code)
                val isMonthlySameTierActive = isActive && activePlan.isFamilyTier == isFamilySelected &&
                    (activePlan.code == com.retailpos.app.domain.SubscriptionPlan.Monthly199.code ||
                        activePlan.code == com.retailpos.app.domain.SubscriptionPlan.SoloMonthly99.code)
                val expiryLabel = formatShortPlanDate(
                    cloudState?.subscription?.currentPeriodEndEpochMs ?: effectiveTrialEndMs
                )?.let { "Valid until $it" } ?: "${evaluation.daysRemaining}d remaining"
                val features = if (isFamilySelected) {
                    listOf(
                        "Everything in Solo Pro",
                        "Real-time cloud sync across family phones",
                        "Invite family members with equal access",
                        "Automatic multi-device backup",
                    )
                } else {
                    listOf(
                        "Unlimited daily bills & Smart Scan",
                        "Bluetooth thermal & PDF receipt printing",
                        "Profit analytics & CSV exports",
                        "Encrypted local phone backup",
                    )
                }
                var refreshingPlan by remember { mutableStateOf(false) }

                ModalBottomSheet(
                    onDismissRequest = { activeSheet = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = RetailSpacing.screenHorizontal)
                            .padding(bottom = 24.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Header + Trial Progress or Active Summary
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "KiranaTap Plan",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            StatusTag(planBadge, planTone)
                        }

                        if (evaluation.state == com.retailpos.app.domain.EntitlementState.Trial) {
                            val dayNum = evaluation.trialDayNumber ?: (15 - evaluation.daysRemaining + 1).coerceIn(1, 15)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Day $dayNum of 15",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        formatDayMonth(effectiveTrialEndMs)?.let { "Ends $it" } ?: "${evaluation.daysRemaining}d left",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (dayNum / 15f).coerceIn(0.05f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                            }
                        } else if (isActive) {
                            Text(
                                "${activePlan.label} · $expiryLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            evaluation.bannerText?.let { banner ->
                                InfoBanner(banner)
                            }
                        }

                        // Solo Pro vs Family Pro 2-segment toggle
                        SegmentedPillBar(
                            labels = listOf("Solo (1 phone)", "Family (Multi-device)"),
                            selectedIndex = selectedTierIndex,
                            onSelect = { selectedTierIndex = it },
                        )

                        // Concise 4-bullet feature checklist
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            features.forEach { feature ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = emeraldAccent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        feature,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        // Annual Prepaid Card (Hero)
                        val annualSaveLabel = if (isFamilySelected) "Best Value · Save ₹389" else "Best Value · Save ₹189"
                        val annualPriceLabel = if (isFamilySelected) "₹1,999/yr" else "₹999/yr"
                        val annualPerDay = if (isFamilySelected) "₹5.50/day" else "₹2.75/day"
                        val annualCta = if (isAnnualSameTierActive) {
                            "Extend +1 Year"
                        } else if (isFamilySelected) {
                            "Pay ₹1,999 for 1 Year"
                        } else {
                            "Pay ₹999 for 1 Year"
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(RetailRadii.card),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Stacked badge above title (safe at 1.3x font scale)
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            annualSaveLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            if (isFamilySelected) "Family Pro · 1 Year" else "Solo Pro · 1 Year",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            "$annualPerDay · One-time UPI",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        annualPriceLabel,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Button(
                                    onClick = { startPlanCheckout(annualCode) },
                                    enabled = checkoutLoadingPlan == null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = RetailSpacing.actionHeight),
                                    shape = RoundedCornerShape(RetailRadii.field),
                                ) {
                                    if (checkoutLoadingPlan == annualCode) {
                                        CircularProgressIndicator(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .semantics { contentDescription = "Opening payment checkout" },
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Opening checkout…", fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Text(annualCta, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        // 30-Day Prepaid Card (Secondary)
                        val monthlyPriceLabel = if (isFamilySelected) "₹199" else "₹99"
                        val monthlyCta = if (isMonthlySameTierActive) {
                            "Extend +30 Days"
                        } else if (isFamilySelected) {
                            "Pay ₹199 for 30 Days"
                        } else {
                            "Pay ₹99 for 30 Days"
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(RetailRadii.card),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "30-Day Pass",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            "One-time UPI · No auto-debit",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        monthlyPriceLabel,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { startPlanCheckout(monthlyCode) },
                                    enabled = checkoutLoadingPlan == null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = RetailSpacing.actionHeight),
                                    shape = RoundedCornerShape(RetailRadii.field),
                                ) {
                                    if (checkoutLoadingPlan == monthlyCode) {
                                        CircularProgressIndicator(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .semantics { contentDescription = "Opening payment checkout" },
                                            strokeWidth = 2.dp,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Opening checkout…", fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Text(monthlyCta, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        if (!isSignedIn || !isLinked) {
                            Text(
                                "Sign in with Phone or Google to activate & protect your pass.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // Trust footer + Refresh status
                        Text(
                            "No auto-debit · Final price, no hidden fees · Your shop data & Khata are always yours · ₹0 UPI commission",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (coordinator != null && isSignedIn && isLinked) {
                            TextButton(
                                onClick = {
                                    if (refreshingPlan) return@TextButton
                                    refreshingPlan = true
                                    coroutineScope.launch {
                                        try {
                                            coordinator.refreshSubscription()
                                            onNotify("Plan status refreshed.")
                                        } finally {
                                            refreshingPlan = false
                                        }
                                    }
                                },
                                enabled = !refreshingPlan,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) {
                                if (refreshingPlan) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .semantics { contentDescription = "Refreshing plan status" },
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("Refresh status")
                            }
                        }
                    }
                }
            }
            SettingsSheet.ReceiptUpi -> {
                var receiptHeaderDraft by remember(activeSheet, store.receiptHeader) { mutableStateOf(store.receiptHeader) }
                var receiptFooterDraft by remember(activeSheet, store.receiptFooter) { mutableStateOf(store.receiptFooter) }
                var shopUpiVpaDraft by remember(activeSheet, store.shopUpiVpa) { mutableStateOf(store.shopUpiVpa) }
                var upiError by remember(activeSheet) { mutableStateOf<String?>(null) }
                ModalBottomSheet(
                    onDismissRequest = { activeSheet = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = RetailSpacing.screenHorizontal)
                            .padding(bottom = 28.dp)
                            .imePadding()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Receipt & UPI QR", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            StatusTag(if (store.shopUpiVpa.isNotBlank()) "UPI ready" else "UPI optional", if (store.shopUpiVpa.isNotBlank()) TagTone.Success else TagTone.Neutral)
                        }
                        Text("Shop name: ${store.shopName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FormField("Receipt header (optional)", receiptHeaderDraft, { receiptHeaderDraft = it }, "Store contact or short note")
                        FormField("Receipt footer", receiptFooterDraft, { receiptFooterDraft = it }, "Thank you for shopping with us!")
                        FormField("Shop UPI ID (e.g. shop@okaxis, optional)", shopUpiVpaDraft, {
                            shopUpiVpaDraft = it
                            upiError = null
                        }, "e.g. sharmakirana@okaxis")
                        if (upiError != null) {
                            Text(upiError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        PrimaryAction("Save receipt preferences", Modifier.fillMaxWidth()) {
                            val trimmedVpa = shopUpiVpaDraft.trim()
                            if (trimmedVpa.isNotBlank() && !com.retailpos.app.share.UpiPaymentHelper.isValidVpa(trimmedVpa)) {
                                upiError = "Enter a valid UPI ID like name@okaxis"
                                return@PrimaryAction
                            }
                            store.updateReceiptPreferences(receiptHeaderDraft, receiptFooterDraft)
                            store.shopUpiVpa = trimmedVpa
                            activeSheet = null
                            if (store.isPrototypePreview) {
                                onNotify("Receipt preferences updated in preview data.")
                            } else {
                                onNotify("Receipt preferences saved.")
                            }
                        }
                    }
                }
            }
            SettingsSheet.ThermalPrinter -> {
                ModalBottomSheet(
                    onDismissRequest = { activeSheet = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = RetailSpacing.screenHorizontal)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Thermal Printer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            StatusTag(if (printerConfig.isConfigured) "${printerConfig.paperWidth.mm}mm" else "Not paired", if (printerConfig.isConfigured) TagTone.Success else TagTone.Neutral)
                        }
                        Text(
                            if (printerConfig.isConfigured) "${printerConfig.name} (${printerConfig.address})" else "No Bluetooth printer selected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThermalPaperWidth.entries.forEach { width ->
                                val selected = printerConfig.paperWidth == width
                                if (selected) {
                                    Button(
                                        onClick = {
                                            val updated = printerConfig.copy(paperWidth = width)
                                            printerConfig = updated
                                            BluetoothThermalPrinterHelper.saveConfig(context, updated)
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) { Text("${width.mm}mm") }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            val updated = printerConfig.copy(paperWidth = width)
                                            printerConfig = updated
                                            BluetoothThermalPrinterHelper.saveConfig(context, updated)
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) { Text("${width.mm}mm") }
                                }
                            }
                        }
                        SecondaryAction("Select paired printer", Modifier.fillMaxWidth()) {
                            if (!BluetoothThermalPrinterHelper.hasConnectPermission(context) &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            ) {
                                bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                pairedPrinters = BluetoothThermalPrinterHelper.listPairedPrinters(context)
                                showPrinterPicker = true
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                printerBusy = true
                                coroutineScope.launch {
                                    try {
                                        val payload = EscPosReceiptEncoder.encodeTestPrint(store.shopName, printerConfig.paperWidth)
                                        val result = BluetoothThermalPrinterHelper.printBytes(context, printerConfig.address, payload)
                                        noticeTitle = if (result.isSuccess) "Test print sent" else "Print failed"
                                        notice = result.fold(
                                            onSuccess = { "Test receipt sent to ${printerConfig.name}." },
                                            onFailure = { err ->
                                                android.util.Log.w("KiranaTap", "Thermal test print failed", err)
                                                "Unable to print right now. Check the Bluetooth printer connection and try again."
                                            },
                                        )
                                    } finally {
                                        printerBusy = false
                                    }
                                }
                            },
                            enabled = printerConfig.isConfigured && !printerBusy,
                            modifier = Modifier.fillMaxWidth().height(RetailSpacing.actionHeight),
                            shape = RoundedCornerShape(RetailRadii.field),
                        ) {
                            Text(if (printerBusy) "Printing..." else "Test print", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            SettingsSheet.CloudSync -> {
                ModalBottomSheet(
                    onDismissRequest = {
                        activeSheet = null
                        cloudBannerMessage = null
                    },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = RetailSpacing.screenHorizontal)
                            .padding(bottom = 28.dp)
                            .imePadding()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Cloud Sync & Family", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        cloudBannerMessage?.let { banner ->
                            InfoBanner(banner)
                        }
                        CloudAccountSyncCard(
                            shopName = store.shopName,
                            shopPhone = store.shopPhone,
                            receiptHeader = store.receiptHeader,
                            receiptFooter = store.receiptFooter,
                            isPrototypePreview = store.isPrototypePreview,
                            embeddedInSheet = true,
                            onSyncApplied = { store.refreshFromStore() },
                        )
                        if (store.isPrototypePreview) {
                            SecondaryAction("Generate sample joining code", Modifier.fillMaxWidth()) {
                                generatedCode = store.makeJoiningCode()
                                showJoiningCode = true
                            }
                            MutedText("Preview only: real invitations need server verification and shared-shop sync.")
                        }
                    }
                }
            }
            SettingsSheet.BackupRestore -> {
                ModalBottomSheet(
                    onDismissRequest = { activeSheet = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = RetailSpacing.screenHorizontal)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Phone Backup", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (store.isPrototypePreview) {
                                "Backup and restore will be implemented after the UI is frozen. No data is uploaded in this preview."
                            } else {
                                "Save or restore a password-protected copy of your shop data."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryAction("Create backup", Modifier.weight(1f)) {
                                activeSheet = null
                                if (store.isPrototypePreview) {
                                    noticeTitle = "Preview only"
                                    notice = "Demo only: no backup file has been created."
                                } else {
                                    backupError = null
                                    showCreatePassphraseDialog = true
                                }
                            }
                            SecondaryAction("Restore", Modifier.weight(1f)) {
                                activeSheet = null
                                if (store.isPrototypePreview) {
                                    noticeTitle = "Preview only"
                                    notice = "Demo only: no file was selected and no data was changed."
                                } else {
                                    openRestoreLauncher.launch(arrayOf("*/*"))
                                }
                            }
                        }
                    }
                }
            }
            SettingsSheet.HelpPrivacy -> {
                val appVersionName = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: com.retailpos.app.BuildConfig.VERSION_NAME
                }
                ModalBottomSheet(
                    onDismissRequest = { activeSheet = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = RetailSpacing.screenHorizontal)
                            .padding(bottom = 28.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Help & Privacy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                        SectionTitle("Quick Help")
                        SettingsGroupCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Offline Billing & Sync", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Bills, stock, and customer Udhaar work without internet and sync automatically when online.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Encrypted Backup & Restore", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Save a password-protected copy of your shop on this phone to restore anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Thermal Printing & UPI", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "UPI payments go straight to your bank at ₹0 fee. Pair 58mm or 80mm printers in Android Bluetooth settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        SectionTitle("Contact Support")
                        SettingsGroupCard {
                            if (SupportConfig.WHATSAPP_NUMBER.isNotBlank()) {
                                SettingsMenuRow(
                                    icon = Icons.AutoMirrored.Rounded.Chat,
                                    iconTint = emeraldAccent,
                                    title = "WhatsApp Support",
                                    subtitle = "Chat with our team",
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    Uri.parse("https://wa.me/${SupportConfig.WHATSAPP_NUMBER}")
                                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }.onFailure {
                                            onNotify("Unable to open WhatsApp on this device.")
                                        }
                                    },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            SettingsMenuRow(
                                icon = Icons.Rounded.Email,
                                iconTint = slateAccent,
                                title = "Email Support",
                                subtitle = SupportConfig.SUPPORT_EMAIL.ifBlank { "support@kiranatap.com" },
                                onClick = {
                                    val email = SupportConfig.SUPPORT_EMAIL.ifBlank { "support@kiranatap.com" }
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_SENDTO,
                                                Uri.parse("mailto:$email")
                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }.onFailure {
                                        onNotify("No email app found on this device.")
                                    }
                                },
                            )
                        }

                        SectionTitle("Legal & Data")
                        SettingsGroupCard {
                            SettingsMenuRow(
                                icon = Icons.Rounded.PrivacyTip,
                                iconTint = emeraldAccent,
                                title = "Privacy Policy",
                                subtitle = "How your shop data stays protected",
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                Uri.parse(SupportConfig.PRIVACY_POLICY_URL)
                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }.onFailure {
                                        onNotify("No browser app found to open the Privacy Policy.")
                                    }
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsMenuRow(
                                icon = Icons.Rounded.Description,
                                iconTint = slateAccent,
                                title = "Terms of Service",
                                subtitle = "Usage and subscription terms",
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                Uri.parse(SupportConfig.TERMS_OF_SERVICE_URL)
                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }.onFailure {
                                        onNotify("No browser app found to open Terms of Service.")
                                    }
                                },
                            )
                            if (cloudState?.session != null) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            deleteConfirmText = ""
                                            deleteAccountError = null
                                            showDeleteAccountDialog = true
                                        }
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            "Account & Data Deletion",
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        Text(
                                            "Permanently delete your cloud account and cloud shop data",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Account & Data Deletion", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "You are using KiranaTap offline only. Clear local data anytime in Android App Settings.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            "KiranaTap v$appVersionName",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            null -> Unit
        }
        if (showPrinterPicker) {
            AlertDialog(
                onDismissRequest = { showPrinterPicker = false },
                title = { Text("Select paired printer") },
                text = {
                    if (pairedPrinters.isEmpty()) {
                        Text("No paired Bluetooth printers found. Turn on Bluetooth and pair your thermal printer in Android Bluetooth settings first.")
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pairedPrinters.forEach { printer ->
                                OutlinedButton(
                                    onClick = {
                                        val updated = printerConfig.copy(name = printer.name, address = printer.address)
                                        printerConfig = updated
                                        BluetoothThermalPrinterHelper.saveConfig(context, updated)
                                        showPrinterPicker = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(printer.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            printer.address,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPrinterPicker = false }) { Text("Close") }
                },
            )
        }
        if (showDeleteAccountDialog) {
            val canConfirmDelete = !deleteAccountBusy &&
                deleteConfirmText.trim().equals("DELETE", ignoreCase = true)
            AlertDialog(
                onDismissRequest = { if (!deleteAccountBusy) showDeleteAccountDialog = false },
                title = { Text("Delete cloud account?") },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "This permanently deletes your cloud login and cloud sync data for any shop where you are the only remaining member. Shared family shops remain intact for other members.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "Your offline records on this phone remain untouched. You can clear local app data anytime in Android App Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = deleteConfirmText,
                            onValueChange = {
                                deleteConfirmText = it
                                if (deleteAccountError != null) deleteAccountError = null
                            },
                            label = { Text("Type DELETE to confirm") },
                            singleLine = true,
                            enabled = !deleteAccountBusy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!deleteAccountError.isNullOrBlank()) {
                            Text(
                                deleteAccountError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !deleteAccountBusy,
                        onClick = { showDeleteAccountDialog = false },
                    ) {
                        Text("Cancel")
                    }
                },
                confirmButton = {
                    Button(
                        enabled = canConfirmDelete,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        onClick = {
                            val activeCoordinator = coordinator ?: return@Button
                            deleteAccountBusy = true
                            deleteAccountError = null
                            coroutineScope.launch {
                                when (val res = activeCoordinator.deleteCloudAccount()) {
                                    is com.retailpos.app.cloud.CloudResult.Success -> {
                                        deleteAccountBusy = false
                                        showDeleteAccountDialog = false
                                        activeSheet = null
                                        onNotify("Cloud account deleted. Your offline records remain on this phone.")
                                    }
                                    is com.retailpos.app.cloud.CloudResult.Error -> {
                                        deleteAccountBusy = false
                                        deleteAccountError = res.message
                                    }
                                }
                            }
                        },
                    ) {
                        if (deleteAccountBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onError,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Deleting…")
                        } else {
                            Text("Delete permanently")
                        }
                    }
                },
            )
        }
        if (showAppLockDialog) {
            AppLockSettingsDialog(
                store = store,
                onDismiss = { showAppLockDialog = false },
                onMessage = { message -> onNotify(message) }
            )
        }
        if (showCreatePassphraseDialog) {
            BackupPassphraseDialog(
                isRestore = false,
                busy = backupBusy,
                errorText = backupError,
                onDismiss = {
                    showCreatePassphraseDialog = false
                    pendingCreatePassphrase = null
                    backupError = null
                },
                onConfirm = { passphrase ->
                    pendingCreatePassphrase = passphrase
                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(Date())
                    createBackupLauncher.launch("KiranaTap-backup-$stamp.rpos")
                }
            )
        }
        val activeRestoreUri = restoreUri
        if (activeRestoreUri != null) {
            BackupPassphraseDialog(
                isRestore = true,
                busy = backupBusy,
                errorText = backupError,
                onDismiss = {
                    restoreUri = null
                    backupError = null
                },
                onConfirm = { passphrase ->
                    backupBusy = true
                    backupError = null
                    coroutineScope.launch {
                        try {
                            val snapshot = withContext(Dispatchers.IO) {
                                val bytes = context.contentResolver.openInputStream(activeRestoreUri)?.use { stream ->
                                    val buffer = ByteArrayOutputStream()
                                    val chunk = ByteArray(8192)
                                    var total = 0
                                    while (true) {
                                        val read = stream.read(chunk)
                                        if (read <= 0) break
                                        total += read
                                        if (total > BackupCryptoCodec.MAX_BACKUP_BYTES) {
                                            throw BackupFormatException("Backup file exceeds maximum supported size.")
                                        }
                                        buffer.write(chunk, 0, read)
                                    }
                                    buffer.toByteArray()
                                } ?: throw BackupFormatException("Unable to read selected backup file.")
                                withContext(Dispatchers.Default) {
                                    BackupCryptoCodec.decrypt(bytes, passphrase)
                                }
                            }
                            store.restoreVerifiedSnapshotAsync(snapshot)
                            backupBusy = false
                            restoreUri = null
                            noticeTitle = "Backup restored"
                            notice = "Verified encrypted backup restored cleanly for ${store.shopName}."
                        } catch (ex: BackupFormatException) {
                            android.util.Log.w("KiranaTap", "Backup format error on restore", ex)
                            backupBusy = false
                            backupError = "Incorrect backup password or invalid backup file."
                        } catch (ex: Exception) {
                            android.util.Log.w("KiranaTap", "Backup restore failed", ex)
                            backupBusy = false
                            backupError = "Restore failed; existing shop data was kept unchanged."
                        }
                    }
                }
            )
        }
        if (showJoiningCode && generatedCode != null) AlertDialog(
            onDismissRequest = { showJoiningCode = false },
            title = { Text("Sample joining code · Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(generatedCode.orEmpty(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "This sample code is not verified and cannot grant shop access. Real joining requires invitation verification and shared data sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showJoiningCode = false }) { Text("Done") } }
        )
        if (notice != null) AlertDialog(
            onDismissRequest = { notice = null },
            title = { Text(noticeTitle) },
            text = { Text(notice.orEmpty()) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }
        )
    }
}

@Composable
fun ShopSetupPage(store: RetailStoreContract, onBack: () -> Unit, onSaved: () -> Unit) {
    var name by remember { mutableStateOf(store.shopName) }
    var phone by remember { mutableStateOf(store.shopPhone) }
    var error by remember { mutableStateOf<String?>(null) }
    OverlayFrame("Shop profile", "The name shown on your app and receipts", onBack) {
        SurfaceCard {
            Text("Your shop identity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FormField("Shop name", name, { name = it }, "e.g. Ramesh Kirana Store")
            FormField("Phone number (optional)", phone, { phone = it.filter(Char::isDigit).take(10) }, "Shop contact", phoneInput = true)
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Save shop profile", Modifier.fillMaxWidth()) {
                if (name.isBlank()) error = "Enter a shop name."
                else {
                    store.updateShopIdentity(name, phone)
                    onSaved()
                }
            }
        }
        InfoBanner(
            if (store.isPrototypePreview) {
                "This is a local UI preview. Shop profile changes are temporary until the data layer is implemented."
            } else {
                "Shop profile details are saved locally on this phone and appear on receipts."
            }
        )
    }
}

@Composable
fun ProductDetailPage(
    store: RetailStoreContract,
    productId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit
) {
    val product = store.product(productId)
    var showPriceEditor by remember(productId) { mutableStateOf(false) }
    var sellingPriceInput by remember(productId) {
        mutableStateOf(product?.sellingPricePaise?.let(::formatRupeesInput).orEmpty())
    }
    var priceError by remember { mutableStateOf<String?>(null) }
    OverlayFrame(product?.name ?: "Product details", "Product information and stock history", onBack) {
        if (product == null || product.archived) {
            EmptyPanel("Product not found", "This product is no longer in the active catalogue.")
        } else {
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProductAvatar(product.image, size = 64)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(product.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(product.brand.ifBlank { if (product.isLoose) "Loose item" else "Unbranded" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StatusTag(
                            when {
                                product.stock <= 0 -> "Out of stock"
                                product.stock <= product.lowStockAt -> "Low stock"
                                else -> "In stock"
                            },
                            when {
                                product.stock <= 0 -> TagTone.Danger
                                product.stock <= product.lowStockAt -> TagTone.Warning
                                else -> TagTone.Success
                            }
                        )
                    }
                }
                PrimaryAction("Edit product", Modifier.fillMaxWidth(), onClick = onEdit)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Selling price", moneyPaise(product.sellingPricePaise), "Per ${product.unit}", Modifier.weight(1f), MaterialTheme.colorScheme.primary)
                MetricCard("Purchase cost", if (product.unitCostPaise > 0L) moneyPaise(product.unitCostPaise) else "Unknown", "Per ${product.unit}", Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
            }
            SecondaryAction("Quick update price", Modifier.fillMaxWidth()) {
                sellingPriceInput = formatRupeesInput(product.sellingPricePaise)
                priceError = null
                showPriceEditor = true
            }
            if (showPriceEditor) {
                AlertDialog(
                    onDismissRequest = { showPriceEditor = false },
                    title = { Text("Update selling price") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(product.name, fontWeight = FontWeight.SemiBold)
                            FormField(
                                "New selling price (₹ / ${product.unit})",
                                sellingPriceInput,
                                { sellingPriceInput = it },
                                "0.00",
                                numeric = true
                            )
                            if (priceError != null) Text(priceError.orEmpty(), color = MaterialTheme.colorScheme.error)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val pricePaise = rupeesToPaise(sellingPriceInput)
                            if (pricePaise == null || pricePaise <= 0L) {
                                priceError = "Enter a selling price greater than zero."
                            } else if (!store.updateProductSellingPrice(product.id, pricePaise)) {
                                priceError = "The selling price could not be updated."
                            } else {
                                showPriceEditor = false
                            }
                        }) { Text("Save") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showPriceEditor = false }) { Text("Cancel") }
                    }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Stock on hand", "${quantityLabel(product.stock)} ${product.unit}", "Current quantity", Modifier.weight(1f))
                MetricCard("Low-stock alert", "${quantityLabel(product.lowStockAt)} ${product.unit}", "Alert threshold", Modifier.weight(1f), MaterialTheme.colorScheme.primary)
            }
            SurfaceCard {
                SectionTitle("Product identifiers")
                if (product.variant.isNotBlank()) ItemRow("", "Pack / variant", product.variant, "", icon = Icons.Rounded.LocalOffer)
                if (product.barcode.isNotBlank()) ItemRow("", "Barcode", product.barcode, "", icon = Icons.Rounded.QrCodeScanner)
                if (product.sku.isNotBlank()) ItemRow("", "Shop SKU", product.sku, "", icon = Icons.Rounded.Tag)
                product.mrpPaise?.let { mrp -> ItemRow("", "MRP", "Printed maximum retail price", moneyPaise(mrp), icon = Icons.Rounded.CurrencyRupee) }
                ItemRow(
                    "",
                    "Selling unit",
                    if (product.isLoose) "Loose item" else "Packaged item",
                    product.unit,
                    icon = if (product.isLoose) Icons.Rounded.Scale else Icons.Rounded.Inventory2
                )
            }
            SurfaceCard {
                SectionTitle("Movement history")
                var showAllMovements by remember(product.id) { mutableStateOf(false) }
                val movements = store.movements.filter { it.productId == product.id || (it.productId.isBlank() && it.productName == product.name) }
                val displayedMovements = if (showAllMovements) movements else movements.take(50)
                if (movements.isEmpty()) {
                    EmptyPanel("No stock activity yet", "Stock receipts, sales, adjustments and returns will appear here.")
                } else {
                    displayedMovements.forEach { movement ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(movement.description, fontWeight = FontWeight.SemiBold)
                                Text(movement.timeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                (if (movement.quantity > 0) "+" else "") + quantityLabel(movement.quantity) + " ${product.unit}",
                                fontWeight = FontWeight.Bold,
                                color = if (movement.quantity < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                            )
                        }
                        ListDivider()
                    }
                    if (!showAllMovements && movements.size > 50) {
                        TextButton(
                            onClick = { showAllMovements = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Show all (${movements.size})")
                        }
                    }
                }
            }
            if (store.isPrototypePreview) {
                InfoBanner("This is a UI preview backed by sample data. Production stock history will come from the inventory movement ledger.")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductEditorPage(
    store: RetailStoreContract,
    productId: String?,
    onBack: () -> Unit,
    onSaved: (DemoProduct) -> Unit,
    onArchived: () -> Unit = onBack
) {
    val original = remember(productId) { productId?.let { store.product(it) } }
    var name by remember(productId) { mutableStateOf(original?.name.orEmpty()) }
    var brand by remember(productId) { mutableStateOf(original?.brand.orEmpty()) }
    var variant by remember(productId) { mutableStateOf(original?.variant.orEmpty()) }
    var barcode by remember(productId) { mutableStateOf(original?.barcode.orEmpty()) }
    var sku by remember(productId) { mutableStateOf(original?.sku.orEmpty()) }
    var mrp by remember(productId) { mutableStateOf(original?.mrpPaise?.let(::formatRupeesInput).orEmpty()) }
    var unit by remember(productId) { mutableStateOf(original?.unit ?: "pc") }
    var selling by remember(productId) { mutableStateOf(original?.sellingPricePaise?.let(::formatRupeesInput).orEmpty()) }
    var cost by remember(productId) { mutableStateOf(original?.unitCostPaise?.takeIf { it > 0L }?.let(::formatRupeesInput).orEmpty()) }
    var stock by remember(productId) { mutableStateOf(original?.stock?.let { quantityLabel(it) } ?: "0") }
    var low by remember(productId) { mutableStateOf(original?.lowStockAt?.let { quantityLabel(it) } ?: "5") }
    var error by remember(productId) { mutableStateOf<String?>(null) }
    var showArchiveDialog by remember(productId) { mutableStateOf(false) }
    val context = LocalContext.current
    val globalCatalog = remember(context) { com.retailpos.app.data.GlobalCatalogRepository.getInstance(context) }

    LaunchedEffect(barcode) {
        if (original == null && isValidRetailBarcode(barcode)) {
            val hit = globalCatalog.findByBarcode(barcode) ?: globalCatalog.fetchFromOpenFoodFacts(barcode)
            if (hit != null) {
                if (name.isBlank()) name = hit.productName
                if (brand.isBlank()) brand = hit.brand
                if (variant.isBlank()) variant = hit.packSize
                if (mrp.isBlank() && hit.mrpPaise != null && hit.mrpPaise > 0L) {
                    mrp = formatRupeesInput(hit.mrpPaise)
                }
                if (selling.isBlank()) {
                    val p = hit.sellingPricePaise ?: hit.mrpPaise
                    if (p != null && p > 0L) selling = formatRupeesInput(p)
                }
            }
        }
    }

    var showMoreProductDetails by remember { mutableStateOf(false) }
    OverlayFrame(if (original == null) "Add product" else "Product details", "Selling price is managed here, not in checkout", onBack) {
        SurfaceCard {
            Text("Essential details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FormField("Product name", name, { name = it }, "e.g. Toor Dal")
            FormField("Selling price (₹ / ${unit})", selling, { selling = it }, "0.00", numeric = true)
            FormField("Current stock (${unit})", stock, { stock = it }, "0", numeric = true)
            Text("Selling unit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("pc", "kg", "g", "L", "ml").forEach { option ->
                    FilterChip(
                        selected = unit == option,
                        onClick = { unit = option },
                        label = { Text(option) }
                    )
                }
            }
            TextButton(
                onClick = { showMoreProductDetails = !showMoreProductDetails },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showMoreProductDetails) "Hide extra details" else "More details (brand, barcode, cost, alert)")
            }
            if (showMoreProductDetails) {
                FormField("Brand (optional)", brand, { brand = it }, "Brand or local")
                FormField("Pack / variant (optional)", variant, { variant = it }, "e.g. 200 g")
                FormField("Barcode (optional)", barcode, { barcode = it }, "Scan or type barcode")
                FormField("Product code (optional)", sku, { sku = it }, "Optional shop code")
                FormField("MRP (optional ₹)", mrp, { mrp = it }, "Leave blank if not applicable", numeric = true)
                FormField("Purchase cost (₹ / ${unit}, optional)", cost, { cost = it }, "Leave blank if unknown", numeric = true)
                FormField("Low-stock alert at (${unit})", low, { low = it }, "5", numeric = true)
            }
            if (original != null) SecondaryAction("Archive product", Modifier.fillMaxWidth()) { showArchiveDialog = true }
        }
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        PrimaryAction("Save product", Modifier.fillMaxWidth()) {
            val sellingPaise = rupeesToPaise(selling)
            val costPaise = if (cost.isBlank()) 0L else rupeesToPaise(cost)
            val mrpPaise = if (mrp.isBlank()) null else rupeesToPaise(mrp)
            val stockValue = stock.toDoubleOrNull()
            val lowValue = low.toDoubleOrNull()
            if (name.isBlank()) error = "Product name is required."
            else if (barcode.isNotBlank() && !isValidRetailBarcode(barcode)) {
                error = "Use an 8, 12, 13 or 14 digit retail barcode, or leave the field blank."
            } else if (unit == "pc" && ((stockValue != null && !hasValidUnitPrecision(unit, stockValue)) || (lowValue != null && !hasValidUnitPrecision(unit, lowValue)))) {
                error = "Piece stock and low-stock thresholds must be whole numbers."
            } else if (sellingPaise == null || sellingPaise <= 0L || costPaise == null || costPaise < 0L || (mrp.isNotBlank() && mrpPaise == null) || stockValue == null || lowValue == null || stockValue < 0 || lowValue < 0 || !stockValue.isFinite() || !lowValue.isFinite()) {
                error = "Selling price must be greater than zero; enter valid quantities (purchase cost is optional)."
            } else {
                val result = store.saveProduct(productId, name, brand, barcode, unit, sellingPaise, costPaise, stockValue, lowValue, original?.image ?: "📦", sku, mrpPaise, variant)
                if (result == null) error = "Product could not be saved. The barcode may already belong to another product."
                else onSaved(result)
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("Demo only: edits affect temporary sample data. Old bills keep their saved sale price and cost snapshot.")
        }
        if (showArchiveDialog && original != null) {
            AlertDialog(
                onDismissRequest = { showArchiveDialog = false },
                title = { Text("Archive product?") },
                text = { Text(original.name + " will be hidden from the active product list. Existing bills remain unchanged.") },
                confirmButton = {
                    TextButton(onClick = {
                        store.archiveProduct(original.id)
                        showArchiveDialog = false
                        onArchived()
                    }) { Text("Archive") }
                },
                dismissButton = { TextButton(onClick = { showArchiveDialog = false }) { Text("Cancel") } }
            )
        }
    }
}


@Composable
fun BarcodeStockEntryPage(
    store: RetailStoreContract,
    initialBarcode: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onOpenPending: () -> Unit,
    onScanMrpFromPack: (String) -> Unit = {}
) {
    var name by remember(initialBarcode) { mutableStateOf("") }
    var barcode by remember(initialBarcode) { mutableStateOf(initialBarcode.orEmpty()) }
    var totalCost by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var sellingPrice by remember { mutableStateOf("") }
    var autoFilledFromMatch by remember(initialBarcode) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val existing = store.productByBarcode(barcode)
    val pending = store.pendingProductByBarcode(barcode)

    val context = LocalContext.current
    val globalCatalog = remember(context) { com.retailpos.app.data.GlobalCatalogRepository.getInstance(context) }
    val collectiveCatalog = remember(context) { CollectiveCatalogRepository.getInstance(context) }
    var catalogHitSource by remember { mutableStateOf<String?>(null) }
    var catalogBrand by remember { mutableStateOf("") }
    var catalogPack by remember { mutableStateOf("") }
    var catalogUnit by remember { mutableStateOf("pc") }
    var catalogCategory by remember { mutableStateOf("") }
    var catalogMrpPaise by remember { mutableStateOf<Long?>(null) }
    var isLookingUp by remember { mutableStateOf(false) }

    fun emojiForCategory(category: String): String {
        val c = category.lowercase()
        return when {
            "dairy" in c || "milk" in c || "ghee" in c -> "🥛"
            "biscuit" in c || "cookie" in c || "bakery" in c -> "🍪"
            "snack" in c || "chip" in c || "namkeen" in c -> "🥨"
            "beverage" in c || "drink" in c || "juice" in c || "tea" in c || "coffee" in c -> "🥤"
            "chocolate" in c || "sweet" in c || "confection" in c -> "🍫"
            "spice" in c || "masala" in c -> "🌶️"
            "noodle" in c || "instant" in c || "pasta" in c -> "🍜"
            "staple" in c || "grain" in c || "rice" in c || "dal" in c || "oil" in c -> "🌾"
            "personal" in c || "soap" in c || "shampoo" in c || "hygiene" in c -> "🧴"
            "clean" in c || "detergent" in c || "home" in c -> "🧼"
            else -> "📦"
        }
    }

    LaunchedEffect(barcode) {
        val match = store.productByBarcode(barcode)
        val pendingMatch = store.pendingProductByBarcode(barcode)
        catalogHitSource = null
        catalogBrand = ""
        catalogPack = ""
        catalogUnit = "pc"
        catalogCategory = ""
        catalogMrpPaise = null
        isLookingUp = false
        when {
            match != null -> {
                name = match.name
                catalogBrand = match.brand
                catalogPack = match.variant
                catalogUnit = match.unit
                catalogMrpPaise = match.mrpPaise
                sellingPrice = formatRupeesInput(match.sellingPricePaise)
                autoFilledFromMatch = true
            }
            pendingMatch != null -> {
                name = pendingMatch.name
                catalogBrand = pendingMatch.brand
                catalogPack = pendingMatch.variant
                catalogUnit = pendingMatch.unit
                catalogMrpPaise = pendingMatch.mrpPaise
                sellingPrice = formatRupeesInput(pendingMatch.sellingPricePaise)
                autoFilledFromMatch = true
            }
            isValidRetailBarcode(barcode) -> {
                isLookingUp = true
                val globalMatch = globalCatalog.findByBarcode(barcode)
                val collectiveMatch = if (globalMatch == null || globalMatch.mrpPaise == null) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        collectiveCatalog.lookupByBarcode(barcode)
                    }
                } else null
                val onlineMatch = if (globalMatch == null && collectiveMatch == null) {
                    globalCatalog.fetchFromOpenFoodFacts(barcode)
                } else null
                isLookingUp = false
                when {
                    globalMatch != null -> {
                        val normalizedName = globalMatch.productName.lowercase().replace(" ", "")
                        val normalizedPack = globalMatch.packSize.lowercase().replace(" ", "")
                        name = if (normalizedPack.isNotBlank() && !normalizedName.contains(normalizedPack)) {
                            "${globalMatch.productName} · ${globalMatch.packSize}"
                        } else {
                            globalMatch.productName
                        }
                        catalogBrand = globalMatch.brand.trim().ifBlank { collectiveMatch?.brand.orEmpty() }
                        catalogPack = globalMatch.packSize.trim().ifBlank { collectiveMatch?.packVariant.orEmpty() }
                        catalogUnit = globalMatch.billingUnit.takeIf { it in listOf("pc", "kg", "g", "L", "ml") } ?: "pc"
                        catalogCategory = globalMatch.category
                        val resolvedMrp = globalMatch.mrpPaise ?: collectiveMatch?.mrpPaise
                        val pricePaise = globalMatch.sellingPricePaise ?: resolvedMrp
                        catalogMrpPaise = resolvedMrp
                        if (pricePaise != null && pricePaise > 0L) {
                            sellingPrice = formatRupeesInput(pricePaise)
                        }
                        catalogHitSource = globalMatch.source
                        autoFilledFromMatch = true
                    }
                    collectiveMatch != null -> {
                        val normalizedName = collectiveMatch.name.lowercase().replace(" ", "")
                        val normalizedPack = collectiveMatch.packVariant.lowercase().replace(" ", "")
                        name = if (normalizedPack.isNotBlank() && !normalizedName.contains(normalizedPack)) {
                            "${collectiveMatch.name} · ${collectiveMatch.packVariant}"
                        } else {
                            collectiveMatch.name
                        }
                        catalogBrand = collectiveMatch.brand
                        catalogPack = collectiveMatch.packVariant
                        catalogUnit = collectiveMatch.unit.takeIf { it in listOf("pc", "kg", "g", "L", "ml") } ?: "pc"
                        catalogCategory = collectiveMatch.category
                        catalogMrpPaise = collectiveMatch.mrpPaise
                        if (collectiveMatch.mrpPaise != null && collectiveMatch.mrpPaise > 0L) {
                            sellingPrice = formatRupeesInput(collectiveMatch.mrpPaise)
                        }
                        catalogHitSource = "COLLECTIVE_LOCAL"
                        autoFilledFromMatch = true
                    }
                    onlineMatch != null -> {
                        val normalizedName = onlineMatch.productName.lowercase().replace(" ", "")
                        val normalizedPack = onlineMatch.packSize.lowercase().replace(" ", "")
                        name = if (normalizedPack.isNotBlank() && !normalizedName.contains(normalizedPack)) {
                            "${onlineMatch.productName} · ${onlineMatch.packSize}"
                        } else {
                            onlineMatch.productName
                        }
                        catalogBrand = onlineMatch.brand.trim()
                        catalogPack = onlineMatch.packSize.trim()
                        catalogUnit = onlineMatch.billingUnit.takeIf { it in listOf("pc", "kg", "g", "L", "ml") } ?: "pc"
                        catalogCategory = onlineMatch.category
                        val pricePaise = onlineMatch.sellingPricePaise ?: onlineMatch.mrpPaise
                        catalogMrpPaise = onlineMatch.mrpPaise
                        if (pricePaise != null && pricePaise > 0L) {
                            sellingPrice = formatRupeesInput(pricePaise)
                        }
                        catalogHitSource = onlineMatch.source
                        autoFilledFromMatch = true
                    }
                    autoFilledFromMatch -> {
                        name = ""
                        sellingPrice = ""
                        autoFilledFromMatch = false
                    }
                }
            }
            autoFilledFromMatch -> {
                name = ""
                sellingPrice = ""
                autoFilledFromMatch = false
            }
        }
    }

    OverlayFrame("Stock Barcode Items", "Scan or enter a product barcode", onBack) {
        SurfaceCard {
            LiveBarcodeScannerCard(
                title = "Barcode scanner",
                subtitle = "Point camera at a product barcode or use manual entry below.",
                heightDp = 150
            ) { detected ->
                barcode = detected
                error = null
            }
            FormField("Barcode", barcode, { barcode = it }, "Scan or enter barcode")
            when {
                isLookingUp -> {
                    StatusTag("Looking up barcode…", TagTone.Neutral)
                    Spacer(Modifier.height(6.dp))
                }
                catalogHitSource == "OPEN_FOOD_FACTS_LIVE" -> {
                    StatusTag("Matched online (Open Food Facts)", TagTone.Success)
                    Spacer(Modifier.height(6.dp))
                }
                catalogHitSource == "COLLECTIVE_LOCAL" -> {
                    StatusTag("Matched in collective catalog (Offline)", TagTone.Success)
                    Spacer(Modifier.height(6.dp))
                }
                catalogHitSource != null -> {
                    StatusTag("Matched in KiranaTap Catalog (Offline)", TagTone.Success)
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (catalogHitSource != null) {
                val summaryParts = buildList {
                    if (catalogBrand.isNotBlank()) add(catalogBrand)
                    if (catalogPack.isNotBlank()) add(catalogPack)
                    if (catalogMrpPaise != null && catalogMrpPaise!! > 0L) {
                        add("MRP ${moneyPaise(catalogMrpPaise!!)}")
                    } else {
                        add("MRP not in catalog")
                    }
                }
                Text(
                    summaryParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
            }
            if (store.isPrototypePreview) {
                SecondaryAction("Simulate scan · Unknown item", Modifier.fillMaxWidth()) {
                    barcode = "8900000000005"
                }
            }
            FormField("Product name", name, { name = it }, "Name printed on the pack")
            if (existing != null) StatusTag("Existing product · stock will be added", TagTone.Success)
            if (pending != null) {
                StatusTag("Already in Pending Items", TagTone.Warning)
                Text("This barcode has already been sold before stock setup. Complete its cost and remaining quantity from Pending Items.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SurfaceCard {
            Text("Purchase details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FormField("Total amount paid to distributor (₹)", totalCost, { totalCost = it }, "Total for this entire purchase", numeric = true)
            FormField("Number of pieces purchased", quantity, { quantity = it }, "e.g. 24", numeric = true)
            FormField("Selling price per piece (₹)", sellingPrice, { sellingPrice = it }, "Per piece", numeric = true)
            if (isValidRetailBarcode(barcode) && (catalogMrpPaise == null || catalogMrpPaise!! <= 0L) && existing == null && pending == null) {
                SecondaryAction("Scan MRP from pack", Modifier.fillMaxWidth()) {
                    onScanMrpFromPack(barcode.trim())
                }
            }
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            if (pending != null) {
                SecondaryAction("Complete in Pending Items", Modifier.fillMaxWidth(), onOpenPending)
            }
            PrimaryAction("Add to shop stock", Modifier.fillMaxWidth(), enabled = pending == null) {
                val qty = quantity.toDoubleOrNull()
                val batchCost = rupeesToPaise(totalCost)
                val selling = rupeesToPaise(sellingPrice)
                val activeUnit = existing?.unit ?: catalogUnit
                when {
                    barcode.isBlank() -> error = "Scan or enter the barcode."
                    !isValidRetailBarcode(barcode) -> error = "Use an 8, 12, 13 or 14 digit retail barcode. QR/payment payloads are not product barcodes."
                    name.isBlank() -> error = "Enter the product name."
                    qty == null || !qty.isFinite() || qty <= 0.0 || !hasValidUnitPrecision(activeUnit, qty) || batchCost == null || selling == null || selling <= 0L ->
                        error = "Enter valid purchase total, quantity ($activeUnit) and selling price."
                    existing != null -> {
                        val received = store.receiveStockBatch(existing.id, qty, batchCost)
                        if (!received) {
                            error = "Stock could not be updated."
                        } else if (!store.updateProductSellingPrice(existing.id, selling)) {
                            error = "Stock was added, but the selling price could not be updated. Edit the product price directly."
                        } else {
                            onSaved()
                        }
                    }
                    else -> {
                        val resolvedEmoji = emojiForCategory(catalogCategory)
                        val resolvedMrp = catalogMrpPaise
                        val saved = store.saveProduct(
                            id = null,
                            name = name,
                            brand = catalogBrand,
                            barcode = barcode,
                            unit = catalogUnit,
                            sellingPricePaise = selling,
                            unitCostPaise = 0L,
                            stock = 0.0,
                            lowStockAt = maxOf(1.0, qty * 0.1),
                            image = resolvedEmoji,
                            mrpPaise = resolvedMrp,
                            variant = catalogPack,
                        )
                        if (saved == null) error = "A product with this barcode may already exist."
                        else {
                            collectiveCatalog.upsertFromScan(
                                ParsedProductSuggestion(
                                    name = name.trim(),
                                    brand = catalogBrand,
                                    packVariant = catalogPack,
                                    barcode = barcode.trim(),
                                    mrpPaise = resolvedMrp,
                                    unit = catalogUnit,
                                    category = catalogCategory,
                                    confidenceLabel = "Saved from Barcode Stock-In",
                                    isLowConfidence = false,
                                )
                            )
                            if (store.receiveStockBatch(saved.id, qty, batchCost)) onSaved()
                            else error = "The product was created but its opening stock could not be added."
                        }
                    }
                }
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("The app calculates purchase cost per piece from total purchase cost ÷ pieces purchased. Existing stock is updated using a weighted average cost.")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LooseStockEntryPage(store: RetailStoreContract, onBack: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val globalCatalog = remember(context) { com.retailpos.app.data.GlobalCatalogRepository.getInstance(context) }
    val sellingPriceFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("kg") }
    var totalCost by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var sellingPrice by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf<List<com.retailpos.app.data.GlobalCatalogEntry>>(emptyList()) }
    var starterStaples by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        val loaded = globalCatalog.getLooseStaples()
            .take(10)
            .map { it.productName to it.billingUnit.ifBlank { "kg" } }
        starterStaples = if (loaded.isNotEmpty()) {
            loaded
        } else {
            listOf(
                "Sona Masoori Rice" to "kg",
                "Toor Dal" to "kg",
                "Chana Dal" to "kg",
                "Wheat Atta" to "kg",
                "Sugar" to "kg",
                "Loose Sunflower Oil" to "L",
                "Besan" to "kg",
                "Poha" to "kg",
            )
        }
    }
    LaunchedEffect(name) {
        suggestions = if (name.trim().length >= 2) {
            globalCatalog.search(name, itemType = "LOOSE", limit = 6)
        } else {
            emptyList()
        }
    }
    val existingLoose = store.findLooseProduct(name, unit)
    OverlayFrame("Stock Loose Items", "Add goods sold by weight or volume", onBack) {
        SurfaceCard {
            Text("Quick starter staples", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap),
            ) {
                starterStaples.forEach { (stapleName, stapleUnit) ->
                    AssistChip(
                        onClick = {
                            name = stapleName
                            unit = if (stapleUnit in listOf("kg", "g", "L", "ml")) stapleUnit else "kg"
                            suggestions = emptyList()
                            error = null
                            runCatching { sellingPriceFocus.requestFocus() }
                        },
                        label = { Text("$stapleName ($stapleUnit)", maxLines = 1, softWrap = false) }
                    )
                }
            }
            FormField("Item name", name, { name = it }, "e.g. Sugar, Toor Dal, Rice, Chawal")
            if (suggestions.isNotEmpty() && existingLoose == null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    suggestions.forEach { s ->
                        OutlinedButton(
                            onClick = {
                                name = s.productName
                                unit = if (s.billingUnit in listOf("kg", "g", "L", "ml")) s.billingUnit else "kg"
                                val p = s.sellingPricePaise ?: s.mrpPaise
                                if (p != null && p > 0L) sellingPrice = formatRupeesInput(p)
                                suggestions = emptyList()
                                runCatching { sellingPriceFocus.requestFocus() }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${s.productName} (${s.billingUnit})", modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Text("Unit", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("kg", "g", "L", "ml").forEach { option ->
                    FilterChip(
                        selected = unit == option,
                        onClick = { unit = option },
                        label = { Text(option) }
                    )
                }
            }
            if (existingLoose != null) StatusTag("Existing loose item · stock will be added", TagTone.Success)
        }
        SurfaceCard {
            Text("Rate & stock details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = sellingPrice,
                onValueChange = { sellingPrice = it; error = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(sellingPriceFocus),
                singleLine = true,
                label = { Text("Selling rate per $unit (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            FormField("Total paid to distributor (₹, optional)", totalCost, { totalCost = it }, "Leave blank if unknown", numeric = true)
            FormField("Opening stock ($unit, optional)", quantity, { quantity = it }, "e.g. 25 (blank = 0)", numeric = true)
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Add loose item to stock", Modifier.fillMaxWidth()) {
                val price = rupeesToPaise(sellingPrice)
                val qty = if (quantity.isBlank()) 0.0 else quantity.toDoubleOrNull()
                val cost = if (totalCost.isBlank()) 0L else rupeesToPaise(totalCost)
                when {
                    name.isBlank() -> error = "Enter an item name."
                    unit !in listOf("kg", "g", "L", "ml") -> error = "Choose a valid unit (kg, g, L, or ml)."
                    price == null || price <= 0L -> error = "Enter a valid selling rate greater than ₹0."
                    qty == null || !qty.isFinite() || qty < 0.0 -> error = "Enter a valid opening stock or leave blank."
                    cost == null || cost < 0L -> error = "Enter a valid purchase cost or leave blank."
                    else -> {
                        val saved = store.addLooseProduct(name, unit, qty, cost, price)
                        if (saved == null) error = "Loose item could not be saved." else onSaved()
                    }
                }
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("Only name, unit, and selling rate are required. Opening stock and purchase cost are optional—loose items can always be billed immediately by weight or ₹ amount.")
        }
    }
}

@Composable
fun UnknownBarcodeSalePage(store: RetailStoreContract, barcode: String, onBack: () -> Unit, onAdded: (String) -> Unit) {
    val context = LocalContext.current
    val globalCatalog = remember(context) { com.retailpos.app.data.GlobalCatalogRepository.getInstance(context) }
    var name by remember(barcode) { mutableStateOf("") }
    var price by remember(barcode) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var lookupLoading by remember(barcode) { mutableStateOf(false) }
    var lookupSource by remember(barcode) { mutableStateOf<String?>(null) }
    LaunchedEffect(barcode) {
        if (isValidRetailBarcode(barcode)) {
            lookupLoading = true
            val match = globalCatalog.findByBarcode(barcode)
                ?: globalCatalog.fetchFromOpenFoodFacts(barcode)
            if (match != null) {
                name = listOf(match.productName, match.packSize)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                val p = match.sellingPricePaise ?: match.mrpPaise
                if (p != null && p > 0L) price = formatRupeesInput(p)
                lookupSource = match.source
            }
            lookupLoading = false
        }
    }
    OverlayFrame("Unknown barcode", "Sell it now and complete stock details later", onBack) {
        SurfaceCard {
            when {
                lookupLoading -> StatusTag("Looking up barcode…", TagTone.Neutral)
                lookupSource == "OPEN_FOOD_FACTS_LIVE" -> StatusTag("Online match (Open Food Facts)", TagTone.Success)
                lookupSource != null -> StatusTag("Catalog match", TagTone.Success)
                else -> StatusTag("Not yet in shop stock", TagTone.Warning)
            }
            Text("Barcode: $barcode", fontWeight = FontWeight.SemiBold)
            FormField("Product name", name, { name = it }, "Optional product name")
            FormField("Selling price per piece (₹)", price, { price = it }, "Enter selling price", numeric = true)
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Add to current bill", Modifier.fillMaxWidth()) {
                val amount = rupeesToPaise(price)
                if (!isValidRetailBarcode(barcode)) error = "This is not a supported retail barcode. QR/payment payloads cannot be sold as product barcodes."
                else if (name.isBlank() || amount == null || amount <= 0L) error = "Enter a product name and selling price."
                else {
                    val item = store.createPendingBarcodeProduct(name, barcode, amount)
                    if (item == null) error = "This barcode is already saved or the item details are invalid."
                    else if (!store.addToCart(item.id)) error = "This item could not be added to the bill."
                    else onAdded(item.id)
                }
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("The sale can be completed now. This item will appear in Pending Items so you can add purchase cost and the remaining stock later.")
        }
    }
}

@Composable
fun PendingItemCard(store: RetailStoreContract, product: DemoProduct, onSaved: () -> Unit) {
    var purchasePrice by remember(product.id) { mutableStateOf("") }
    var remainingStock by remember(product.id) { mutableStateOf("0") }
    var error by remember(product.id) { mutableStateOf<String?>(null) }
    SurfaceCard {
        Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Barcode: ${product.barcode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Sold at ${moneyPaise(product.sellingPricePaise)} per piece. Cost and stock are not complete yet.", style = MaterialTheme.typography.bodySmall)
        FormField("Purchase price per piece (₹)", purchasePrice, { purchasePrice = it }, numeric = true)
        FormField("Quantity currently left in your shop", remainingStock, { remainingStock = it }, numeric = true)
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        PrimaryAction("Save item to stock", Modifier.fillMaxWidth()) {
            val cost = rupeesToPaise(purchasePrice)
            val qty = remainingStock.toDoubleOrNull()
            if (cost == null || qty == null || !qty.isFinite() || qty < 0.0 || !hasValidUnitPrecision("pc", qty)) {
                error = "Enter a valid purchase price and a whole-number remaining piece count."
            } else if (store.completePendingProduct(product.id, cost, qty)) onSaved()
            else error = "This pending item could not be completed."
        }
    }
}

@Composable
fun PendingItemsPage(
    store: RetailStoreContract,
    onBack: () -> Unit,
    onNotify: (String) -> Unit = {}
) {
    OverlayFrame("Pending Items", "Complete products sold before stock setup", onBack) {
        if (store.pendingProducts().isEmpty()) {
            EmptyPanel("No pending items", "Every scanned product has its purchase cost and stock details.")
        } else {
            Text("${store.pendingProducts().size} items need more information.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            store.pendingProducts().forEach { product ->
                PendingItemCard(store, product) {
                    onNotify("${product.name} added to stock.")
                }
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("Once saved, future scans of the barcode will add the product directly to the bill.")
        }
    }
}

@Composable
fun BarcodeScannerPage(
    store: RetailStoreContract,
    onBack: () -> Unit,
    onKnownProduct: (String) -> Unit,
    onUnknownBarcode: (String) -> Unit
) {
    var barcode by remember { mutableStateOf(if (store.isPrototypePreview) "8901058001234" else "") }
    var error by remember { mutableStateOf<String?>(null) }
    val pendingMatch = store.pendingProductByBarcode(barcode)
    OverlayFrame("Scan barcode", "Point camera at a retail barcode or enter manually", onBack) {
        SurfaceCard {
            LiveBarcodeScannerCard(
                title = "Barcode camera",
                subtitle = "Place a product barcode inside the frame.",
                heightDp = 220
            ) { detected ->
                barcode = detected
                error = null
                val match = store.productByBarcode(detected)
                val pending = store.pendingProductByBarcode(detected)
                when {
                    match != null -> onKnownProduct(match.id)
                    pending != null -> onKnownProduct(pending.id)
                    else -> onUnknownBarcode(detected)
                }
            }
            FormField(if (store.isPrototypePreview) "Test barcode value" else "Enter barcode manually", barcode, { barcode = it }, "Enter barcode manually")
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Look up barcode", Modifier.fillMaxWidth()) {
                val match = store.productByBarcode(barcode)
                when {
                    barcode.isBlank() -> error = "Scan or enter a barcode first."
                    !isValidRetailBarcode(barcode) -> error = "Use an 8, 12, 13 or 14 digit retail barcode. QR/payment payloads are not product barcodes."
                    match != null -> onKnownProduct(match.id)
                    pendingMatch != null -> onKnownProduct(pendingMatch.id)
                    else -> onUnknownBarcode(barcode.trim())
                }
            }
        }
        if (store.isPrototypePreview) {
            SectionTitle("Try sample scans")
            store.filteredProducts().filter { it.barcode.isNotBlank() }.take(4).forEach { product ->
                SurfaceCard {
                    ItemRow(product.image, product.name, product.barcode, moneyPaise(product.sellingPricePaise)) {
                        barcode = product.barcode
                        error = null
                    }
                }
            }
            store.pendingProducts().take(3).forEach { pending ->
                SurfaceCard {
                    ItemRow("", pending.name, "Pending stock setup · ${pending.barcode}", moneyPaise(pending.sellingPricePaise), icon = Icons.Rounded.Inventory2) {
                        barcode = pending.barcode
                        error = null
                    }
                }
            }
            SecondaryAction("Simulate an unknown barcode", Modifier.fillMaxWidth()) {
                barcode = "8900000000005"
                onUnknownBarcode(barcode)
            }
        }
        if (store.isPrototypePreview) {
            if (pendingMatch != null) InfoBanner("This item is already in Pending Items. It can be billed at its saved price without creating a duplicate; complete its cost and remaining stock later.")
            else InfoBanner("A known barcode adds the existing product. An unknown barcode opens a quick-sale setup; arbitrary QR/payment payloads are not treated as products.")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureReviewPage(
    store: RetailStoreContract,
    initialBarcode: String?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onAddToBill: (String) -> Unit,
    onNotify: (String) -> Unit = {}
) {
    var scenario by remember(initialBarcode) { mutableStateOf(if (initialBarcode.isNullOrBlank()) "Unknown barcode" else "Scanned barcode") }
    var name by remember { mutableStateOf(if (store.isPrototypePreview) "Chocolate Cream Biscuits" else "") }
    var brand by remember { mutableStateOf(if (store.isPrototypePreview) "Sunfeast" else "") }
    var pack by remember { mutableStateOf(if (store.isPrototypePreview) "120 g" else "") }
    var barcode by remember(initialBarcode) { mutableStateOf(initialBarcode ?: if (store.isPrototypePreview) "8900000000005" else "") }
    var unit by remember { mutableStateOf("pc") }
    var openingStock by remember { mutableStateOf("0") }
    var selling by remember { mutableStateOf(if (store.isPrototypePreview) "30" else "") }
    var cost by remember { mutableStateOf(if (store.isPrototypePreview) "22" else "") }
    var confidence by remember { mutableStateOf(if (store.isPrototypePreview) "Medium confidence · review required" else "Point camera at front of pack or barcode") }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val collectiveCatalog = remember(context) { CollectiveCatalogRepository.getInstance(context) }
    val globalCatalog = remember(context) { com.retailpos.app.data.GlobalCatalogRepository.getInstance(context) }
    val gs1Lookup = remember(context) { com.retailpos.app.data.Gs1PrefixLookup.getInstance(context) }
    val gst2Lookup = remember(context) { com.retailpos.app.data.Gst2MetadataLookup.getInstance(context) }
    val accumulator = remember { CaptureAccumulator() }
    var mergedSuggestion by remember { mutableStateOf<ParsedProductSuggestion?>(null) }
    var verifiedCatalogHit by remember(barcode) { mutableStateOf(false) }
    var capturedIconPath by remember { mutableStateOf<String?>(null) }
    val savedIconPaths = remember { mutableSetOf<String>() }
    var capturedMrpPaise by remember { mutableStateOf<Long?>(null) }
    var capturedCategory by remember { mutableStateOf("") }
    var inferredGstSlabPct by remember { mutableStateOf<Int?>(null) }
    var scannedEInvoiceQr by remember { mutableStateOf<com.retailpos.app.camera.GstEInvoiceQrData?>(null) }
    var isScanning by remember { mutableStateOf(!store.isPrototypePreview) }
    var scanBarcodeOnly by remember { mutableStateOf(false) }
    var lockPulseSeq by remember { mutableIntStateOf(0) }
    var thumbnailSessionSeq by remember { mutableIntStateOf(0) }
    var recognitionRunning by remember { mutableStateOf(false) }
    var recognitionReady by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val userEditedFields = remember { mutableSetOf<String>() }
    var fieldSources by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var lastFuzzyQuery by remember { mutableStateOf("") }
    var fuzzyMatches by remember { mutableStateOf<List<com.retailpos.app.data.GlobalCatalogEntry>>(emptyList()) }
    var sessionSavedCount by remember { mutableIntStateOf(0) }
    var lastSavedBanner by remember { mutableStateOf<String?>(null) }
    var lastAlertedDuplicateBarcode by remember { mutableStateOf<String?>(null) }

    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            toneGenerator?.release()
            capturedIconPath?.let { path ->
                if (path !in savedIconPaths) {
                    com.retailpos.app.camera.ProductThumbnailHelper.deleteIfProductIcon(path)
                }
            }
        }
    }

    val existingBarcodeProduct = store.products.firstOrNull {
        barcode.isNotBlank() && it.barcode == barcode.trim() && !it.archived
    }

    val resetForNextPack: (Boolean) -> Unit = { resumeCamera ->
        capturedIconPath?.let { path ->
            if (path !in savedIconPaths) {
                com.retailpos.app.camera.ProductThumbnailHelper.deleteIfProductIcon(path)
            }
        }
        accumulator.reset()
        mergedSuggestion = null
        verifiedCatalogHit = false
        capturedIconPath = null
        capturedMrpPaise = null
        capturedCategory = ""
        inferredGstSlabPct = null
        scannedEInvoiceQr = null
        name = ""
        brand = ""
        pack = ""
        barcode = ""
        unit = "pc"
        selling = ""
        cost = ""
        openingStock = "0"
        userEditedFields.clear()
        fieldSources = emptyMap()
        fuzzyMatches = emptyList()
        lastFuzzyQuery = ""
        scanBarcodeOnly = false
        confidence = "Point camera at front of pack or barcode"
        recognitionReady = false
        recognitionRunning = false
        notice = null
        lastAlertedDuplicateBarcode = null
        thumbnailSessionSeq += 1
        isScanning = resumeCamera && !store.isPrototypePreview
    }

    LaunchedEffect(existingBarcodeProduct?.id) {
        val dup = existingBarcodeProduct ?: return@LaunchedEffect
        if (lastAlertedDuplicateBarcode != dup.barcode) {
            lastAlertedDuplicateBarcode = dup.barcode
            isScanning = false
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_SUP_ERROR, 140) }
        }
    }

    LaunchedEffect(barcode) {
        val clean = barcode.trim()
        if (isValidRetailBarcode(clean)) {
            delay(300L)
            // 1. Check local SQLite global catalog FIRST (0 network wait)
            val localGlobalHit = globalCatalog.findByBarcode(clean)
            if (barcode.trim() != clean) return@LaunchedEffect

            // 2. Check local collective catalog SECOND (0 network wait)
            val collectiveHit = if (localGlobalHit == null) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    collectiveCatalog.lookupByBarcode(clean)
                }
            } else {
                null
            }
            if (barcode.trim() != clean) return@LaunchedEffect

            // 3. Only when BOTH local catalogs miss, run Device-IP v3 waterfall (OFF -> OBF -> OPF + 30d 404 cache)
            val liveHit = if (localGlobalHit == null && collectiveHit == null) {
                globalCatalog.fetchFromOpenFoodFacts(clean)
            } else {
                null
            }
            if (barcode.trim() != clean) return@LaunchedEffect

            val globalHit = localGlobalHit ?: liveHit
            if (globalHit != null) {
                verifiedCatalogHit = true
                if ("name" !in userEditedFields && (name.isBlank() || name == "Possible product name" || mergedSuggestion != null)) {
                    name = globalHit.productName
                    fieldSources = fieldSources + ("name" to "Catalog")
                }
                if ("brand" !in userEditedFields && globalHit.brand.isNotBlank() && (brand.isBlank() || mergedSuggestion != null)) {
                    brand = globalHit.brand
                    fieldSources = fieldSources + ("brand" to "Catalog")
                }
                if ("packVariant" !in userEditedFields && globalHit.packSize.isNotBlank() && (pack.isBlank() || mergedSuggestion != null)) {
                    pack = globalHit.packSize
                    fieldSources = fieldSources + ("packVariant" to "Catalog")
                }
                if ("unit" !in userEditedFields && globalHit.billingUnit.isNotBlank()) {
                    unit = globalHit.billingUnit
                }
                val pricePaise = globalHit.sellingPricePaise ?: globalHit.mrpPaise
                if (globalHit.mrpPaise != null && globalHit.mrpPaise > 0L) {
                    capturedMrpPaise = globalHit.mrpPaise
                }
                if (globalHit.category.isNotBlank()) {
                    capturedCategory = globalHit.category
                }
                if ("mrp" !in userEditedFields && (selling.isBlank() || mergedSuggestion != null) && pricePaise != null && pricePaise > 0L) {
                    selling = formatRupeesInput(pricePaise)
                    fieldSources = fieldSources + ("mrp" to "Catalog")
                }
                val estCost = globalHit.estimatedPurchaseCostPaise
                if ("cost" !in userEditedFields && cost.isBlank() && estCost != null && estCost > 0L) {
                    cost = formatRupeesInput(estCost)
                    fieldSources = fieldSources + ("cost" to "Est.")
                }
                inferredGstSlabPct = gst2Lookup.inferGstSlabPct(
                    "${globalHit.productName} ${globalHit.category}",
                    globalHit.hsnCode.takeIf { it.isNotBlank() }
                )
                fieldSources = fieldSources + ("barcode" to "Catalog")
                confidence = when (globalHit.source) {
                    "OPEN_FOOD_FACTS_LIVE" -> "Matched online (Open Food Facts)"
                    "OPEN_BEAUTY_FACTS_LIVE" -> "Matched online (Open Beauty Facts)"
                    "OPEN_PRODUCTS_FACTS_LIVE" -> "Matched online (Open Products Facts)"
                    else -> "Matched in KiranaTap Catalog (Offline)"
                }
                fuzzyMatches = emptyList()
                lockPulseSeq += 1
                runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 160) }
                if (name.isNotBlank() && selling.isNotBlank()) {
                    isScanning = false
                }
            } else if (collectiveHit != null) {
                verifiedCatalogHit = true
                if ("name" !in userEditedFields && collectiveHit.name.isNotBlank() && (name.isBlank() || name == "Possible product name" || mergedSuggestion != null)) {
                    name = collectiveHit.name
                    fieldSources = fieldSources + ("name" to "Catalog")
                }
                if ("brand" !in userEditedFields && collectiveHit.brand.isNotBlank() && (brand.isBlank() || mergedSuggestion != null)) {
                    brand = collectiveHit.brand
                    fieldSources = fieldSources + ("brand" to "Catalog")
                }
                if ("packVariant" !in userEditedFields && collectiveHit.packVariant.isNotBlank() && (pack.isBlank() || mergedSuggestion != null)) {
                    pack = collectiveHit.packVariant
                    fieldSources = fieldSources + ("packVariant" to "Catalog")
                }
                if ("unit" !in userEditedFields && collectiveHit.unit.isNotBlank()) {
                    unit = collectiveHit.unit
                }
                if (collectiveHit.mrpPaise != null && collectiveHit.mrpPaise > 0L) {
                    capturedMrpPaise = collectiveHit.mrpPaise
                }
                if (collectiveHit.category.isNotBlank()) {
                    capturedCategory = collectiveHit.category
                }
                if ("mrp" !in userEditedFields && (selling.isBlank() || mergedSuggestion != null) && collectiveHit.mrpPaise != null && collectiveHit.mrpPaise > 0L) {
                    selling = formatRupeesInput(collectiveHit.mrpPaise)
                    fieldSources = fieldSources + ("mrp" to "Catalog")
                }
                inferredGstSlabPct = gst2Lookup.inferGstSlabPct("${collectiveHit.name} ${collectiveHit.category}")
                confidence = "Matched in collective catalog"
                fuzzyMatches = emptyList()
                lockPulseSeq += 1
                runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 160) }
                if (name.isNotBlank() && selling.isNotBlank()) {
                    isScanning = false
                }
            } else {
                // 4. Unseen 890 barcode fallback: GS1 prefix brand & category inference
                val gs1 = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    gs1Lookup.lookup(clean)
                }
                if (gs1 != null) {
                    if ("brand" !in userEditedFields && brand.isBlank()) {
                        brand = gs1.brand
                        fieldSources = fieldSources + ("brand" to "GS1")
                    }
                    val gs1Cat = gs1.category
                    if (!gs1Cat.isNullOrBlank() && capturedCategory.isBlank()) {
                        capturedCategory = gs1Cat
                    }
                    inferredGstSlabPct = gst2Lookup.inferGstSlabPct("${gs1.brand} ${gs1Cat.orEmpty()}")
                    confidence = "GS1 brand hint: ${gs1.brand} · verify details"
                }
            }
        }
    }

    // Debounced 47K offline OCR / triplet match (Brand/MRP/Net-Weight -> Top-3 quick-pick chips)
    val currentOcrNameConf = mergedSuggestion?.fieldConfidence?.get("name") ?: 0f
    LaunchedEffect(name, brand, pack, capturedMrpPaise, verifiedCatalogHit, currentOcrNameConf) {
        if (verifiedCatalogHit || existingBarcodeProduct != null || store.isPrototypePreview) {
            fuzzyMatches = emptyList()
            return@LaunchedEffect
        }
        val query = listOf(brand, name)
            .filter { it.isNotBlank() && it != "Possible product name" }
            .joinToString(" ")
            .trim()
        val hasTripletHint = (brand.isNotBlank() || name.isNotBlank()) && (capturedMrpPaise != null || pack.isNotBlank())
        if ((query.length < 3 && !hasTripletHint) || (!hasTripletHint && currentOcrNameConf < 0.75f)) {
            return@LaunchedEffect
        }
        val cacheKey = "$query|${capturedMrpPaise ?: ""}|$pack"
        if (cacheKey.equals(lastFuzzyQuery, ignoreCase = true)) return@LaunchedEffect
        delay(450L)
        lastFuzzyQuery = cacheKey
        val weightGrams = parseNetWeightGrams(pack)
        val matches = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (barcode.isBlank() && (capturedMrpPaise != null || weightGrams != null)) {
                val tripletHits = globalCatalog.matchByTriplet(
                    brandOrNameHint = query,
                    mrpPaise = capturedMrpPaise,
                    netWeightGrams = weightGrams,
                    limit = 3
                )
                if (tripletHits.isNotEmpty()) tripletHits else globalCatalog.search(query, limit = 3)
            } else {
                globalCatalog.search(query, limit = 3)
            }
        }
        fuzzyMatches = matches.take(3)
    }

    val coachingText = accumulator.coachingHint(
        hasVerifiedCatalogHit = verifiedCatalogHit,
        existingInShop = existingBarcodeProduct != null
    )

    OverlayFrame("Product capture", "Smart zero-tap barcode & pack scanner", onBack) {
        if (lastSavedBanner != null) {
            SurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        lastSavedBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusTag("$sessionSavedCount stocked", TagTone.Success)
                }
            }
        }
        SurfaceCard {
            LiveProductCaptureCard(
                title = "Smart Pack Camera",
                subtitle = "Point at a product pack or barcode.",
                accumulatedSuggestion = mergedSuggestion,
                isScanning = isScanning,
                scanBarcodeOnly = scanBarcodeOnly,
                lockPulseSeq = lockPulseSeq,
                coachingText = coachingText,
                thumbnailSessionSeq = thumbnailSessionSeq,
                onBarcodeLocked = { code ->
                    if (barcode.isBlank() || (!verifiedCatalogHit && barcode != code)) {
                        runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 90) }
                        barcode = code
                        fieldSources = fieldSources + ("barcode" to "OCR")
                    }
                },
                onResumeRequested = { isScanning = true },
                onThumbnailCaptured = { path ->
                    val previous = capturedIconPath
                    if (previous != null && previous != path && previous !in savedIconPaths) {
                        com.retailpos.app.camera.ProductThumbnailHelper.deleteIfProductIcon(previous)
                    }
                    capturedIconPath = path
                },
                onResult = { incoming ->
                    val reqSeq = thumbnailSessionSeq
                    val merged = accumulator.accumulate(incoming, userEditedFields)
                    mergedSuggestion = merged
                    merged.eInvoiceQr?.let { qr -> scannedEInvoiceQr = qr }
                    coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        val catalogHit = merged.barcode.takeIf { it.isNotBlank() }?.let { collectiveCatalog.lookupByBarcode(it) }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            if (reqSeq != thumbnailSessionSeq) return@withContext
                            if (merged.barcode.isNotBlank() && (barcode.isBlank() || !verifiedCatalogHit) && "barcode" !in userEditedFields) {
                                barcode = merged.barcode
                            }
                            if ("name" !in userEditedFields) {
                                val candidateName = catalogHit?.name?.takeIf { it.isNotBlank() }
                                    ?: merged.name.takeIf { it != "Possible product name" }
                                if (!candidateName.isNullOrBlank() && (!verifiedCatalogHit || name.isBlank())) {
                                    name = candidateName
                                    fieldSources = fieldSources + ("name" to if (catalogHit != null) "Catalog" else "OCR")
                                }
                            }
                            if ("brand" !in userEditedFields) {
                                val candidateBrand = catalogHit?.brand?.takeIf { it.isNotBlank() } ?: merged.brand
                                if (candidateBrand.isNotBlank() && (!verifiedCatalogHit || brand.isBlank())) {
                                    brand = candidateBrand
                                    fieldSources = fieldSources + ("brand" to if (catalogHit != null) "Catalog" else "OCR")
                                }
                            }
                            if ("packVariant" !in userEditedFields) {
                                val candidatePack = catalogHit?.packVariant?.takeIf { it.isNotBlank() } ?: merged.packVariant
                                if (candidatePack.isNotBlank() && (!verifiedCatalogHit || pack.isBlank())) {
                                    pack = candidatePack
                                    fieldSources = fieldSources + ("packVariant" to if (catalogHit != null) "Catalog" else "OCR")
                                }
                            }
                            val resolvedMrp = catalogHit?.mrpPaise ?: merged.mrpPaise
                            if (resolvedMrp != null && resolvedMrp > 0L) {
                                capturedMrpPaise = resolvedMrp
                                if ("mrp" !in userEditedFields && (!verifiedCatalogHit || selling.isBlank())) {
                                    selling = formatRupeesInput(resolvedMrp)
                                    fieldSources = fieldSources + ("mrp" to if (catalogHit != null) "Catalog" else "OCR")
                                }
                            }
                            val resolvedCat = catalogHit?.category?.takeIf { it.isNotBlank() } ?: merged.category
                            if (resolvedCat.isNotBlank()) capturedCategory = resolvedCat
                            if (!verifiedCatalogHit) {
                                confidence = if (catalogHit != null) {
                                    "${merged.confidenceLabel} · matched in collective catalog"
                                } else {
                                    merged.confidenceLabel
                                }
                            }
                            if (capturedIconPath == null && catalogHit?.iconPath != null) {
                                capturedIconPath = catalogHit.iconPath
                            }
                            if (accumulator.hasBarcodeAndCore) {
                                isScanning = false
                                lockPulseSeq += 1
                                runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 160) }
                            } else if (accumulator.hasFrontPackCore && barcode.isBlank()) {
                                scanBarcodeOnly = true
                            }
                            recognitionRunning = false
                            recognitionReady = true
                        }
                    }
                },
                onCaptureUnavailable = {
                    recognitionReady = false
                    recognitionRunning = false
                    isScanning = false
                    notice = "Camera unavailable — enter barcode or details below"
                }
            )
            if (recognitionRunning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                capturedIconPath?.let { path ->
                    ProductAvatar(emoji = path, size = 40, name = name)
                }
                Box(modifier = Modifier.weight(1f)) {
                    StatusTag(
                        confidence,
                        if (verifiedCatalogHit || accumulator.hasBarcodeAndCore || (store.isPrototypePreview && scenario == "Known")) TagTone.Success else TagTone.Warning
                    )
                }
                TextButton(onClick = { isScanning = !isScanning }) {
                    Text(if (isScanning) "Pause" else "Resume")
                }
                TextButton(onClick = { resetForNextPack(true) }) {
                    Text("Reset")
                }
            }
            val gstModeEnabled = remember(context) {
                context.getSharedPreferences("retailpos_local_prefs", android.content.Context.MODE_PRIVATE)
                    .getBoolean("gst_shop_mode", false)
            }
            if (gstModeEnabled) scannedEInvoiceQr?.let { qr ->
                SurfaceCard {
                    StatusTag("GST e-Invoice QR detected", TagTone.Success)
                    Text(
                        "Seller GSTIN: ${qr.sellerGstin.ifBlank { "—" }}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val metaParts = buildList {
                        if (qr.docNo.isNotBlank()) add("Doc: ${qr.docNo}")
                        qr.itemCount?.let { add("$it items") }
                        qr.totalInvoiceValue?.let { add("₹${"%.2f".format(it)}") }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            metaParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (fuzzyMatches.isNotEmpty() && !verifiedCatalogHit && existingBarcodeProduct == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fuzzyMatches.forEach { entry ->
                        val p = entry.sellingPricePaise ?: entry.mrpPaise
                        val label = buildString {
                            append("Match: ")
                            append(entry.productName)
                            if (entry.packSize.isNotBlank()) append(" · ${entry.packSize}")
                            if (p != null && p > 0L) append(" (${moneyPaise(p)})")
                        }
                        AssistChip(
                            onClick = {
                                name = entry.productName
                                if (entry.brand.isNotBlank()) brand = entry.brand
                                if (entry.packSize.isNotBlank()) pack = entry.packSize
                                if (entry.barcode.isNotBlank()) barcode = entry.barcode
                                if (entry.billingUnit.isNotBlank()) unit = entry.billingUnit
                                if (entry.category.isNotBlank()) capturedCategory = entry.category
                                if (entry.mrpPaise != null && entry.mrpPaise > 0L) capturedMrpPaise = entry.mrpPaise
                                if (p != null && p > 0L) selling = formatRupeesInput(p)
                                val estCost = entry.estimatedPurchaseCostPaise
                                if ("cost" !in userEditedFields && cost.isBlank() && estCost != null && estCost > 0L) {
                                    cost = formatRupeesInput(estCost)
                                    fieldSources = fieldSources + ("cost" to "Est.")
                                }
                                inferredGstSlabPct = gst2Lookup.inferGstSlabPct(
                                    "${entry.productName} ${entry.category}",
                                    entry.hsnCode.takeIf { it.isNotBlank() }
                                )
                                fieldSources = fieldSources + mapOf("name" to "Catalog", "brand" to "Catalog", "packVariant" to "Catalog", "mrp" to "Catalog")
                                verifiedCatalogHit = true
                                isScanning = false
                                fuzzyMatches = emptyList()
                                lockPulseSeq += 1
                            },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
            if (gstModeEnabled) inferredGstSlabPct?.let { slab ->
                StatusTag("GST est.: $slab%", TagTone.Success)
            }
            if (store.isPrototypePreview) {
                Text("Try a sample result", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Known", "Unknown barcode", "Low confidence").forEach { item ->
                        FilterChip(
                            selected = scenario == item,
                            onClick = { scenario = item; recognitionReady = false },
                            label = { Text(item) }
                        )
                    }
                }
                PrimaryAction("Run sample recognition", Modifier.fillMaxWidth(), enabled = !recognitionRunning) {
                    recognitionReady = false
                    recognitionRunning = true
                }
            }
            LaunchedEffect(scenario, recognitionRunning, store.isPrototypePreview) {
                if (store.isPrototypePreview && recognitionRunning) {
                    delay(650)
                    when (scenario) {
                        "Known" -> { name = "Maggi 2-Minute Noodles"; brand = "Maggi"; barcode = "8901058001234"; pack = "70 g"; confidence = "Exact local barcode match" }
                        "Scanned barcode" -> { name = "New product"; brand = ""; barcode = initialBarcode.orEmpty(); pack = ""; confidence = "Unknown local barcode · complete the product details" }
                        "Low confidence" -> { name = "Possible product name"; brand = "Brand unclear"; barcode = ""; pack = "Pack size unclear"; confidence = "Low confidence · manual correction needed" }
                        else -> { name = "Chocolate Cream Biscuits"; brand = "Sunfeast"; barcode = "8900000000005"; pack = "120 g"; confidence = "Unknown barcode · review required" }
                    }
                    recognitionReady = true
                    recognitionRunning = false
                }
            }
        }
        var showMoreCaptureDetails by remember { mutableStateOf(false) }
        SurfaceCard {
            Text("Review item", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (fieldSources.isNotEmpty()) {
                Text(
                    "Auto-filled · check selling price before saving",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(modifier = Modifier.onFocusChanged { if (it.isFocused) isScanning = false }) {
                FormField("Product name", name, { name = it; userEditedFields.add("name"); fieldSources = fieldSources + ("name" to "You") })
            }
            Box(modifier = Modifier.onFocusChanged { if (it.isFocused) isScanning = false }) {
                FormField("Selling price (₹)", selling, { selling = it; userEditedFields.add("mrp"); fieldSources = fieldSources + ("mrp" to "You") }, numeric = true)
            }
            Box(modifier = Modifier.onFocusChanged { if (it.isFocused) isScanning = false }) {
                FormField("Stock quantity (${unit}, optional)", openingStock, { openingStock = it }, "Blank = 0", numeric = true)
            }
            Text("Selling unit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("pc", "kg", "g", "L", "ml").forEach { option ->
                    FilterChip(
                        selected = unit == option,
                        onClick = { unit = option },
                        label = { Text(option) }
                    )
                }
            }
            TextButton(
                onClick = { showMoreCaptureDetails = !showMoreCaptureDetails },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showMoreCaptureDetails) "Hide extra details" else "More details (brand, pack, barcode, cost)")
            }
            if (showMoreCaptureDetails) {
                Box(modifier = Modifier.onFocusChanged { if (it.isFocused) isScanning = false }) {
                    FormField("Brand", brand, { brand = it; userEditedFields.add("brand"); fieldSources = fieldSources + ("brand" to "You") })
                }
                Box(modifier = Modifier.onFocusChanged { if (it.isFocused) isScanning = false }) {
                    FormField("Pack / variant", pack, { pack = it; userEditedFields.add("packVariant"); fieldSources = fieldSources + ("packVariant" to "You") })
                }
                Box(modifier = Modifier.onFocusChanged { if (it.isFocused) isScanning = false }) {
                    FormField("Barcode", barcode, {
                        barcode = it
                        verifiedCatalogHit = false
                        capturedMrpPaise = null
                        capturedCategory = ""
                        userEditedFields.add("barcode")
                        fieldSources = fieldSources + ("barcode" to "You")
                    }, "Optional")
                }
                Box(modifier = Modifier.onFocusChanged { if (it.isFocused) isScanning = false }) {
                    FormField("Purchase cost (₹, optional)", cost, { cost = it }, "Leave blank if unknown", numeric = true)
                }
            }
        }
        if (existingBarcodeProduct != null) {
            SurfaceCard {
                StatusTag(
                    "Already in shop · ${quantityLabel(existingBarcodeProduct.stock)} ${existingBarcodeProduct.unit} at ${moneyPaise(existingBarcodeProduct.sellingPricePaise)}",
                    TagTone.Warning
                )
                ItemRow(
                    existingBarcodeProduct.image,
                    existingBarcodeProduct.name,
                    existingBarcodeProduct.brand.ifBlank { "Existing product" },
                    moneyPaise(existingBarcodeProduct.sellingPricePaise)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryAction("View / Edit", Modifier.weight(1f)) {
                        onSaved(existingBarcodeProduct.id)
                    }
                    SecondaryAction("Scan next", Modifier.weight(1f)) {
                        resetForNextPack(true)
                    }
                }
            }
        } else {
            val saveCurrent: (Double) -> DemoProduct? = { minStock ->
                val stockValue = if (openingStock.isBlank()) 0.0 else openingStock.toDoubleOrNull()
                val sellingValue = rupeesToPaise(selling)
                val costValue = if (cost.isBlank()) 0L else rupeesToPaise(cost)
                when {
                    barcode.isNotBlank() && !isValidRetailBarcode(barcode) -> {
                        notice = "Use an 8, 12, 13 or 14 digit retail barcode, or leave the field blank."
                        null
                    }
                    unit == "pc" && stockValue != null && !hasValidUnitPrecision(unit, stockValue) -> {
                        notice = "Piece stock must be entered as a whole number."
                        null
                    }
                    stockValue == null || !stockValue.isFinite() || stockValue < minStock ||
                        sellingValue == null || sellingValue <= 0L || costValue == null || costValue < 0L -> {
                        notice = if (minStock >= 1.0) {
                            "Enter a valid selling price and at least one unit of opening stock to add to the bill."
                        } else {
                            "Enter a valid product name and selling price (stock and purchase cost are optional)."
                        }
                        null
                    }
                    else -> {
                        val saved = store.saveProduct(
                            id = null,
                            name = name,
                            brand = brand,
                            barcode = barcode,
                            unit = unit,
                            sellingPricePaise = sellingValue,
                            unitCostPaise = costValue,
                            stock = stockValue,
                            lowStockAt = 5.0,
                            image = capturedIconPath ?: "",
                            mrpPaise = capturedMrpPaise,
                            variant = pack,
                            category = capturedCategory.takeIf { it.isNotBlank() }
                        )
                        if (saved == null) {
                            notice = "Enter a valid product name and selling price."
                        } else {
                            notice = null
                            capturedIconPath?.let { savedIconPaths.add(it) }
                            val cleanCode = barcode.trim()
                            if (cleanCode.isNotBlank()) {
                                collectiveCatalog.upsertFromScan(
                                    suggestion = ParsedProductSuggestion(
                                        name = name.trim(),
                                        brand = brand.trim(),
                                        packVariant = pack.trim(),
                                        barcode = cleanCode,
                                        mrpPaise = capturedMrpPaise ?: sellingValue,
                                        unit = unit,
                                        category = capturedCategory.trim(),
                                        confidenceLabel = confidence,
                                        isLowConfidence = false,
                                        eInvoiceQr = scannedEInvoiceQr
                                    ),
                                    iconPath = capturedIconPath
                                )
                            }
                        }
                        saved
                    }
                }
            }
            if (notice != null) {
                Text(notice.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            PrimaryAction("Save & scan next", Modifier.fillMaxWidth()) {
                val saved = saveCurrent(0.0)
                if (saved != null) {
                    sessionSavedCount += 1
                    lastSavedBanner = "Last saved: ${saved.name} · ${moneyPaise(saved.sellingPricePaise)}"
                    onNotify("Saved ${saved.name}")
                    resetForNextPack(true)
                }
            }
            SecondaryAction("Save & add to bill", Modifier.fillMaxWidth()) {
                val saved = saveCurrent(1.0)
                if (saved != null) onAddToBill(saved.id)
            }
            TextButton(
                onClick = {
                    val saved = saveCurrent(0.0)
                    if (saved != null) onSaved(saved.id)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save & finish")
            }
        }
    }
}

private fun parseNetWeightGrams(packSize: String): Double? {
    val match = Regex("(\\d+(?:\\.\\d+)?)\\s*(kg|g|gm|gms|l|lt|ltr|ml)\\b", RegexOption.IGNORE_CASE)
        .find(packSize.trim()) ?: return null
    val value = match.groupValues[1].toDoubleOrNull() ?: return null
    return when (match.groupValues[2].lowercase()) {
        "kg", "l", "lt", "ltr" -> value * 1000.0
        else -> value
    }
}

@Composable
fun ReceiptPage(
    store: RetailStoreContract,
    billId: String,
    onBack: () -> Unit,
    onReturn: () -> Unit,
    onNotify: (String) -> Unit = {},
    onOpenPlans: () -> Unit = {},
) {
    val bill = store.bill(billId)
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val printerConfig = remember(context) { BluetoothThermalPrinterHelper.loadConfig(context) }
    val receiptCoordinator = remember(store.isPrototypePreview, context) {
        if (store.isPrototypePreview) null
        else com.retailpos.app.cloud.CloudSyncCoordinator.getInstance(context)
    }
    val receiptCloudState = receiptCoordinator?.state?.collectAsState()?.value
    val receiptEval = if (store.isPrototypePreview) null else receiptCloudState?.entitlement()
    val canSharePdfBill = receiptEval?.canSharePdfBill ?: true
    val canUseThermalPrinter = receiptEval?.canUseThermalPrinter ?: true
    var receiptUpgradePrompt by remember { mutableStateOf<ProLockPrompt?>(null) }
    var printerBusy by remember { mutableStateOf(false) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && bill != null) {
            val activeConfig = BluetoothThermalPrinterHelper.loadConfig(context)
            if (activeConfig.isConfigured) {
                val linkedCustomer = bill.customerId?.let { store.customer(it) }
                printerBusy = true
                coroutineScope.launch {
                    try {
                        val payload = EscPosReceiptEncoder.encodeReceipt(
                            shopName = store.shopName,
                            shopPhone = store.shopPhone,
                            receiptHeader = store.receiptHeader,
                            receiptFooter = store.receiptFooter,
                            bill = bill,
                            customer = linkedCustomer,
                            paperWidth = activeConfig.paperWidth,
                        )
                        val result = BluetoothThermalPrinterHelper.printBytes(context, activeConfig.address, payload)
                        onNotify(
                            result.fold(
                                onSuccess = { "Receipt sent to ${activeConfig.name}." },
                                onFailure = { err ->
                                    android.util.Log.w("KiranaTap", "Thermal receipt print failed", err)
                                    "Unable to print receipt. Check the Bluetooth printer connection and try again."
                                },
                            )
                        )
                    } finally {
                        printerBusy = false
                    }
                }
            }
        } else if (!granted) {
            onNotify("Bluetooth permission is required to print to your thermal printer.")
        }
    }
    val receiptSubtitle = when {
        store.isPrototypePreview -> "Sale details · demo record"
        bill != null -> "Sale details · ${bill.dateLabel}"
        else -> "Sale details"
    }
    OverlayFrame("Receipt", receiptSubtitle, onBack) {
        if (bill == null) {
            EmptyPanel("Receipt not found", "This receipt is no longer available.")
        } else {
            val linkedCustomer = bill.customerId?.let { store.customer(it) }
            PaperReceiptCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(store.shopName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    if (store.shopPhone.isNotBlank()) {
                        Text(store.shopPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (store.receiptHeader.isNotBlank()) {
                        Text(store.receiptHeader, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(10.dp))
                ReceiptDashedDivider()
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("RECEIPT · ${bill.number}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${bill.dateLabel} · ${bill.timeLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                ReceiptDashedDivider()
                Spacer(Modifier.height(6.dp))
                bill.lines.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(line.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${quantityLabel(line.quantity)} ${line.unit} × ${moneyPaise(line.unitPricePaise)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            moneyPaise(com.retailpos.app.domain.RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                ReceiptDashedDivider()
                Spacer(Modifier.height(8.dp))
                if (bill.discountPaise > 0L) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bill discount", style = MaterialTheme.typography.bodyMedium)
                        Text("−" + moneyPaise(bill.discountPaise), color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(moneyPaise(bill.totalPaise), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Payment: ${bill.method}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    StatusTag(
                        if (bill.method == "Udhaar" && bill.id !in store.paidCreditBillIds) "Credit due" else "Paid",
                        if (bill.method == "Udhaar" && bill.id !in store.paidCreditBillIds) TagTone.Danger else TagTone.Success
                    )
                }
                bill.customerId?.let { customerId ->
                    store.customer(customerId)?.let { customer ->
                        Spacer(Modifier.height(4.dp))
                        Text("Customer: ${customer.name} · ${customer.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (store.receiptFooter.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    ReceiptDashedDivider()
                    Spacer(Modifier.height(6.dp))
                    Text(store.receiptFooter, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryAction("Share on WhatsApp", Modifier.weight(1f)) {
                    val message = BillShareFormatter.formatDigitalBill(
                        shopName = store.shopName,
                        shopPhone = store.shopPhone,
                        receiptHeader = store.receiptHeader,
                        receiptFooter = store.receiptFooter,
                        bill = bill,
                        customer = linkedCustomer,
                    )
                    val phone = linkedCustomer?.phone
                    if (!WhatsAppShareHelper.shareText(context, message, phone)) {
                        onNotify("No sharing app is available on this device.")
                    }
                }
                SecondaryAction("Print", Modifier.weight(1f)) {
                    if (!canSharePdfBill) {
                        receiptUpgradePrompt = ProLockPrompt(
                            title = "System print paused",
                            message = "System printing requires an active Solo Pro or Family Pro pass. Plain-text WhatsApp sharing stays unlocked forever.",
                        )
                        return@SecondaryAction
                    }
                    val started = ReceiptPrintHelper.printReceipt(
                        context = context,
                        shopName = store.shopName,
                        shopPhone = store.shopPhone,
                        receiptHeader = store.receiptHeader,
                        receiptFooter = store.receiptFooter,
                        bill = bill,
                        customer = linkedCustomer,
                    )
                    if (!started) {
                        onNotify("Android print service is unavailable on this device.")
                    }
                }
            }
            SecondaryAction(
                if (printerBusy) "Printing..." else "Thermal print (${printerConfig.paperWidth.mm}mm)",
                Modifier.fillMaxWidth(),
            ) {
                if (printerBusy) return@SecondaryAction
                if (!canUseThermalPrinter) {
                    receiptUpgradePrompt = ProLockPrompt(
                        title = "Thermal printing paused",
                        message = "Bluetooth thermal printing requires an active Solo Pro or Family Pro pass. Renew anytime with a one-time UPI payment.",
                    )
                    return@SecondaryAction
                }
                val activeConfig = BluetoothThermalPrinterHelper.loadConfig(context)
                if (!activeConfig.isConfigured) {
                    onNotify("Pair and select a Bluetooth thermal printer in Settings first.")
                } else if (!BluetoothThermalPrinterHelper.hasConnectPermission(context) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ) {
                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    printerBusy = true
                    coroutineScope.launch {
                        try {
                            val payload = EscPosReceiptEncoder.encodeReceipt(
                                shopName = store.shopName,
                                shopPhone = store.shopPhone,
                                receiptHeader = store.receiptHeader,
                                receiptFooter = store.receiptFooter,
                                bill = bill,
                                customer = linkedCustomer,
                                paperWidth = activeConfig.paperWidth,
                            )
                            val result = BluetoothThermalPrinterHelper.printBytes(context, activeConfig.address, payload)
                            onNotify(
                                result.fold(
                                    onSuccess = { "Receipt sent to ${activeConfig.name}." },
                                    onFailure = { err ->
                                        android.util.Log.w("KiranaTap", "Thermal receipt print failed", err)
                                        "Unable to print receipt. Check the Bluetooth printer connection and try again."
                                    },
                                )
                            )
                        } finally {
                            printerBusy = false
                        }
                    }
                }
            }
            if (store.isPrototypePreview) {
                InfoBanner("This is a temporary demo receipt, not a saved financial record.")
            }
        }
        if (receiptUpgradePrompt != null) {
            ProUpgradeDialog(
                prompt = receiptUpgradePrompt!!,
                onDismiss = { receiptUpgradePrompt = null },
                onViewPlans = onOpenPlans,
            )
        }
        PrimaryAction("Done / New Sale", Modifier.fillMaxWidth()) {
            onBack()
        }
        if (bill != null) {
            TextButton(
                onClick = onReturn,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Start return")
            }
        }
    }
}

@Composable
fun CustomerDetailPage(store: RetailStoreContract, customerId: String, onBack: () -> Unit, onPaid: (String) -> Unit) {
    val isNew = customerId == "new"
    val customer = store.customer(customerId)
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf("") }
    var collectionMethod by remember { mutableStateOf("Cash") }
    var lastCollectionReceiptText by remember { mutableStateOf<String?>(null) }
    var reminderConfirmText by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    OverlayFrame(if (isNew) "Add customer" else customer?.name ?: "Customer account", "Udhaar ledger and collections", onBack) {
        if (isNew) {
            SurfaceCard {
                PickContactButton(
                    label = "Pick from phone contacts",
                    modifier = Modifier.fillMaxWidth(),
                    onPicked = { pickedName, pickedPhone ->
                        name = pickedName
                        phone = pickedPhone
                    },
                    onError = { msg -> notice = msg },
                )
                FormField("Customer name", name, { name = it }, "Full name")
                FormField("Phone number", phone, { phone = it.filter(Char::isDigit).take(10) }, "10-digit phone", phoneInput = true)
                PrimaryAction("Save customer", Modifier.fillMaxWidth()) {
                    val saved = store.saveCustomer(name, phone)
                    if (saved == null) notice = "Enter a name and valid 10-digit mobile number. A customer with this number may already exist; select them from the Udhaar list instead."
                    else onBack()
                }
            }
        } else if (customer != null) {
            val aging = store.customerAging(customer.id)
            SurfaceCard {
                Text(customer.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(customer.phone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Outstanding balance", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        moneyPaise(customer.balancePaise),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (customer.balancePaise > 0L) LocalRetailSemanticColors.current.udhaar else MaterialTheme.colorScheme.primary
                    )
                    if (customer.balancePaise > 0L && aging.label.isNotBlank()) {
                        val tagTone = when (aging.bucket) {
                            com.retailpos.app.domain.UdhaarAgingBucket.Critical30Plus -> TagTone.Danger
                            com.retailpos.app.domain.UdhaarAgingBucket.Overdue -> TagTone.Warning
                            else -> TagTone.Neutral
                        }
                        StatusTag(aging.label, tagTone)
                    }
                }
            }
            SurfaceCard {
                Text("Record a collection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap)
                ) {
                    listOf("Cash", "UPI").forEach { option ->
                        if (collectionMethod == option) Button(onClick = { collectionMethod = option }) { Text(option) }
                        else OutlinedButton(onClick = { collectionMethod = option }) { Text(option) }
                    }
                }
                if (customer.balancePaise > 0L) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap)
                    ) {
                        if (customer.balancePaise >= 10_000L) {
                            OutlinedButton(onClick = { payment = formatRupeesInput(10_000L) }) { Text("₹100") }
                        }
                        if (customer.balancePaise >= 50_000L) {
                            OutlinedButton(onClick = { payment = formatRupeesInput(50_000L) }) { Text("₹500") }
                        }
                        OutlinedButton(onClick = { payment = formatRupeesInput(customer.balancePaise / 2L) }) { Text("50%") }
                        OutlinedButton(onClick = { payment = formatRupeesInput(customer.balancePaise) }) { Text("Full") }
                    }
                }
                FormField("Amount received (₹)", payment, { payment = it }, "0.00", numeric = true)
                PrimaryAction(
                    if (store.isPrototypePreview) "Record demo payment" else "Record payment",
                    Modifier.fillMaxWidth(),
                    enabled = customer.balancePaise > 0
                ) {
                    val amount = rupeesToPaise(payment)
                    if (amount == null || amount <= 0 || !store.collectPayment(customer.id, amount, collectionMethod)) {
                        lastCollectionReceiptText = null
                        notice = "Enter an amount no greater than the outstanding balance."
                    } else {
                        val remaining = (customer.balancePaise - amount).coerceAtLeast(0L)
                        lastCollectionReceiptText = BillShareFormatter.formatUdhaarCollectionReceipt(
                            shopName = store.shopName,
                            customerName = customer.name,
                            paidPaise = amount,
                            paymentMethod = collectionMethod,
                            remainingBalancePaise = remaining,
                        )
                        payment = ""
                        notice = if (store.isPrototypePreview) {
                            "Demo collection recorded in temporary memory."
                        } else {
                            "Received ${moneyPaise(amount)} via $collectionMethod. Remaining balance: ${moneyPaise(remaining)}."
                        }
                    }
                }
            }
            SurfaceCard {
                Text("Account history", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                var showAllEntries by remember(customer.id) { mutableStateOf(false) }
                val entries = store.customerEntries.filter { it.customerId == customer.id }
                val displayedEntries = if (showAllEntries) entries else entries.take(50)
                if (entries.isEmpty()) Text("No account activity yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                displayedEntries.forEach { entry ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, fontWeight = FontWeight.SemiBold)
                            Text("${entry.kind} · ${entry.timeLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            (if (entry.amountPaise < 0) "−" else "+") + moneyPaise(kotlin.math.abs(entry.amountPaise)),
                            fontWeight = FontWeight.Bold,
                            color = if (entry.amountPaise < 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    ListDivider()
                }
                if (!showAllEntries && entries.size > 50) {
                    TextButton(
                        onClick = { showAllEntries = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Show all (${entries.size})")
                    }
                }
            }
            SurfaceCard {
                Text("Credit orders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val customerBills = store.bills.filter { it.customerId == customer.id && it.method == "Udhaar" }
                if (customerBills.isEmpty()) Text("No credit bills on this account yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                customerBills.forEach { bill ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = RetailSpacing.chipGap), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bill.number, fontWeight = FontWeight.SemiBold)
                            Text("${bill.dateLabel} · ${bill.timeLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(moneyPaise(bill.totalPaise), fontWeight = FontWeight.Bold)
                            StatusTag(if (bill.id in store.paidCreditBillIds) "Paid" else "Pending", if (bill.id in store.paidCreditBillIds) TagTone.Success else TagTone.Warning)
                            if (bill.id !in store.paidCreditBillIds) {
                                OutlinedButton(
                                    onClick = { onPaid(bill.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(RetailRadii.pill),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                ) {
                                    Text("Mark Paid", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
            SurfaceCard {
                Text("WhatsApp reminder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Prepare a reminder for ${customer.name} about ${moneyPaise(customer.balancePaise)} due.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (store.shopUpiVpa.isBlank()) {
                    Text(
                        "Add your Shop UPI ID in Settings to include a 1-tap UPI payment link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SecondaryAction("Send WhatsApp reminder", Modifier.fillMaxWidth()) {
                    reminderConfirmText = BillShareFormatter.formatUdhaarReminder(
                        shopName = store.shopName,
                        customer = customer,
                        shopUpiVpa = store.shopUpiVpa,
                        overdueDays = aging.overdueDays,
                    )
                }
            }
        } else {
            EmptyPanel("Customer not found", "Go back and choose another customer.")
        }
        if (reminderConfirmText != null && customer != null) {
            val reminder = reminderConfirmText.orEmpty()
            AlertDialog(
                onDismissRequest = { reminderConfirmText = null },
                title = { Text("Confirm WhatsApp reminder") },
                text = { Text(reminder) },
                confirmButton = {
                    TextButton(onClick = {
                        reminderConfirmText = null
                        if (!WhatsAppShareHelper.shareText(context, reminder, customer.phone)) {
                            notice = "No sharing app is available on this device."
                        }
                    }) { Text("Open WhatsApp") }
                },
                dismissButton = {
                    TextButton(onClick = { reminderConfirmText = null }) { Text("Cancel") }
                },
            )
        }
        if (notice != null) {
            val receiptText = lastCollectionReceiptText
            AlertDialog(
                onDismissRequest = {
                    notice = null
                    lastCollectionReceiptText = null
                },
                title = { Text("Customer update") },
                text = { Text(notice.orEmpty()) },
                confirmButton = {
                    TextButton(onClick = {
                        notice = null
                        lastCollectionReceiptText = null
                    }) { Text("OK") }
                },
                dismissButton = if (receiptText != null && customer != null) {
                    {
                        TextButton(onClick = {
                            notice = null
                            lastCollectionReceiptText = null
                            WhatsAppShareHelper.shareText(context, receiptText, customer.phone)
                        }) { Text("Share on WhatsApp") }
                    }
                } else null
            )
        }
    }
}

@Composable
private fun SearchableProductPicker(
    store: RetailStoreContract,
    selectedProduct: DemoProduct?,
    onSelect: (DemoProduct) -> Unit,
    onClear: () -> Unit,
    excludePending: Boolean = false,
) {
    var query by remember { mutableStateOf("") }
    if (selectedProduct != null) {
        SurfaceCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProductAvatar(selectedProduct.image, size = 40, name = selectedProduct.name, unit = selectedProduct.unit)
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedProduct.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "Current stock: ${quantityLabel(selectedProduct.stock)} ${selectedProduct.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onClear) { Text("Change") }
            }
        }
    } else {
        val activeProducts = store.filteredProducts(query).filter { !it.archived && (!excludePending || !it.pendingSetup) }
        SurfaceCard {
            Text("Select product", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            SearchField(query, { query = it }, "Search products")
            if (activeProducts.isEmpty()) {
                Text(
                    "No matching active products.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                activeProducts.take(25).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                            .heightIn(min = 48.dp)
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${quantityLabel(item.stock)} ${item.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("Select", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                    ListDivider()
                }
            }
        }
    }
}

@Composable
fun StockReceivePage(store: RetailStoreContract, productId: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    var selectedId by remember(productId) { mutableStateOf(productId.orEmpty()) }
    var quantity by remember { mutableStateOf("") }
    var totalCost by remember { mutableStateOf("") }
    var sellingPrice by remember(selectedId) {
        mutableStateOf(store.product(selectedId)?.sellingPricePaise?.let(::formatRupeesInput) ?: "")
    }
    var error by remember { mutableStateOf<String?>(null) }
    val product = selectedId.takeIf { it.isNotBlank() }?.let { store.product(it) }
    OverlayFrame("Receive stock", "Enter the total purchase cost for this batch", onBack) {
        SearchableProductPicker(
            store = store,
            selectedProduct = product,
            onSelect = { item ->
                selectedId = item.id
                sellingPrice = formatRupeesInput(item.sellingPricePaise)
                error = null
            },
            onClear = { selectedId = "" },
            excludePending = true,
        )
        if (product != null) SurfaceCard {
            FormField("Quantity purchased (${product.unit})", quantity, { quantity = it }, numeric = true)
            FormField("Total amount paid (₹)", totalCost, { totalCost = it }, "For this batch", numeric = true)
            FormField("Selling price per ${product.unit} (₹)", sellingPrice, { sellingPrice = it }, numeric = true)
        }
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        PrimaryAction("Add stock", Modifier.fillMaxWidth(), enabled = product != null) {
            val qty = quantity.toDoubleOrNull()
            val batchCost = rupeesToPaise(totalCost)
            val price = rupeesToPaise(sellingPrice)
            if (product == null || qty == null || !qty.isFinite() || qty <= 0.0 || batchCost == null || price == null || price <= 0L) {
                error = "Enter a valid quantity, total purchase cost and selling price."
            } else if (!hasValidUnitPrecision(product.unit, qty)) {
                error = "Piece-item quantities must be whole numbers."
            } else {
                val received = store.receiveStockBatch(product.id, qty, batchCost)
                if (!received) {
                    error = "Stock could not be received."
                } else if (!store.updateProductSellingPrice(product.id, price)) {
                    error = "Stock was added, but the selling price could not be updated. Edit the product price directly."
                } else {
                    onSaved()
                }
            }
        }
        InfoBanner("Average purchase cost per unit is recalculated from existing stock value plus this batch's total cost.")
    }
}

@Composable
fun StockAdjustPage(store: RetailStoreContract, productId: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    var selectedId by remember(productId) { mutableStateOf(productId.orEmpty()) }
    val product = selectedId.takeIf { it.isNotBlank() }?.let { store.product(it) }
    var mode by remember { mutableStateOf("Set count") } // "Set count", "Add", "Remove"
    var quantity by remember(selectedId, mode) {
        mutableStateOf(
            if (mode == "Set count" && product != null) quantityLabel(product.stock)
            else ""
        )
    }
    val reasonsForMode: (String) -> List<String> = { m ->
        when (m) {
            "Add" -> listOf("Found stock", "Return / Bonus", "Count fix")
            "Remove" -> listOf("Damaged / Expired", "Spilled / Loss", "Personal use", "Count fix")
            else -> listOf("Physical count", "Shrinkage / Loss", "Opening balance")
        }
    }
    var reason by remember(mode) { mutableStateOf(reasonsForMode(mode).first()) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedQty = quantity.toDoubleOrNull()?.takeIf { it.isFinite() }
    val delta: Double = if (product != null && parsedQty != null) {
        when (mode) {
            "Set count" -> com.retailpos.app.domain.RetailUnits.adjustDelta(parsedQty, product.stock)
            "Add" -> parsedQty
            else -> -parsedQty
        }
    } else 0.0
    val nextStock: Double? = if (product != null && parsedQty != null) {
        com.retailpos.app.domain.RetailUnits.addLooseQuantity(product.stock, delta)
    } else null

    val semantic = LocalRetailSemanticColors.current
    val removeColor = semantic.udhaar
    val addColor = MaterialTheme.colorScheme.primary

    OverlayFrame("Adjust stock", "Correct a count with a clear reason", onBack) {
        SearchableProductPicker(
            store = store,
            selectedProduct = product,
            onSelect = { item ->
                selectedId = item.id
                error = null
            },
            onClear = { selectedId = "" },
        )
        if (product != null) {
            val step = if (product.unit == "kg" || product.unit == "L") 0.5 else if (product.unit == "pc") 1.0 else 100.0
            val quickChips = when (product.unit) {
                "kg", "L" -> listOf(0.25, 0.5, 1.0, 2.0, 5.0)
                "pc" -> listOf(1.0, 5.0, 10.0, 20.0)
                else -> listOf(100.0, 250.0, 500.0, 1000.0)
            }
            SurfaceCard {
                SegmentedPillBar(
                    labels = listOf("Set count", "Add", "Remove"),
                    selectedIndex = when (mode) { "Set count" -> 0; "Add" -> 1; else -> 2 },
                    onSelect = { idx ->
                        mode = when (idx) { 0 -> "Set count"; 1 -> "Add"; else -> "Remove" }
                        error = null
                    },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            val current = parsedQty ?: 0.0
                            val updated = com.retailpos.app.domain.RetailUnits.addLooseQuantity(current, -step).coerceAtLeast(0.0)
                            quantity = quantityLabel(updated)
                            error = null
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) { Text("−") }
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it; error = null },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = {
                            Text(
                                when (mode) {
                                    "Set count" -> "Actual count (${product.unit})"
                                    "Add" -> "Add qty (${product.unit})"
                                    else -> "Remove qty (${product.unit})"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (product.unit == "pc") KeyboardType.Number else KeyboardType.Decimal
                        ),
                    )
                    OutlinedButton(
                        onClick = {
                            val current = parsedQty ?: 0.0
                            val updated = com.retailpos.app.domain.RetailUnits.addLooseQuantity(current, step)
                            quantity = quantityLabel(updated)
                            error = null
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) { Text("+") }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap),
                ) {
                    quickChips.forEach { chipVal ->
                        OutlinedButton(
                            onClick = { quantity = quantityLabel(chipVal); error = null },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(quantityLabel(chipVal), maxLines = 1, softWrap = false)
                        }
                    }
                }
                Text("Reason", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap),
                ) {
                    reasonsForMode(mode).forEach { option ->
                        val selected = reason == option
                        val activeBg = when {
                            !selected -> MaterialTheme.colorScheme.surface
                            mode == "Remove" -> removeColor
                            mode == "Add" -> addColor
                            else -> MaterialTheme.colorScheme.primary
                        }
                        val activeFg = when {
                            !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                            activeBg.luminance() > 0.5f -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onPrimary
                        }
                        Surface(
                            onClick = { reason = option },
                            shape = CircleShape,
                            color = activeBg,
                            border = BorderStroke(1.dp, if (selected) activeBg else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                option,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = activeFg,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
            if (nextStock != null) {
                val previewColor = when {
                    delta > 0.0 -> addColor
                    delta < 0.0 -> removeColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val sign = if (delta > 0.0) "+" else ""
                SurfaceCard {
                    Text(
                        "${quantityLabel(product.stock)} ${product.unit} → ${quantityLabel(nextStock)} ${product.unit} ($sign${quantityLabel(delta)} ${product.unit})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = previewColor,
                    )
                }
            }
        }
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        PrimaryAction(
            text = "Save adjustment",
            modifier = Modifier.fillMaxWidth().imePadding(),
            enabled = product != null && delta != 0.0,
        ) {
            when {
                product == null || delta == 0.0 || !delta.isFinite() -> error = "Enter a valid quantity."
                !hasValidUnitPrecision(product.unit, delta) -> error = "Piece-item quantities must be whole numbers."
                store.adjustStock(product.id, delta, reason) -> onSaved()
                else -> error = "Stock cannot become negative."
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpensePage(store: RetailStoreContract, onBack: () -> Unit, onSaved: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Utilities") }
    var amount by rememberSaveable { mutableStateOf("") }
    var paymentMethod by rememberSaveable { mutableStateOf("Cash") }
    var error by remember { mutableStateOf<String?>(null) }
    OverlayFrame("Add expense", "Record a shop operating cost", onBack) {
        SurfaceCard {
            FormField("Expense name", title, { title = it }, "e.g. Electricity bill")
            Text("Category", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Utilities", "Rent", "Daily", "Travel", "Other").forEach { option ->
                    FilterChip(
                        selected = category == option,
                        onClick = { category = option },
                        label = { Text(option) }
                    )
                }
            }
            FormField("Amount (₹)", amount, { amount = it }, "0.00", numeric = true)
            Text("Paid using", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Cash", "UPI", "Bank").forEach { option ->
                    FilterChip(
                        selected = paymentMethod == option,
                        onClick = { paymentMethod = option },
                        label = { Text(option) }
                    )
                }
            }
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Save expense", Modifier.fillMaxWidth()) {
                val value = rupeesToPaise(amount)
                if (value == null || value <= 0 || !store.addExpense(title, category, value, paymentMethod)) error = "Enter an expense name and a valid amount."
                else onSaved()
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("Expenses are separate from gross profit. Operating result will subtract recorded expenses from gross profit.")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReturnPage(store: RetailStoreContract, initialBillId: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    val firstBillId = initialBillId ?: store.bills.firstOrNull()?.id.orEmpty()
    var selectedBillId by rememberSaveable(initialBillId) { mutableStateOf(firstBillId) }
    var showBillPicker by rememberSaveable(initialBillId) { mutableStateOf(firstBillId.isBlank()) }
    var billQuery by rememberSaveable { mutableStateOf("") }
    val initialProductId = store.bill(firstBillId)?.lines?.firstOrNull()?.productId.orEmpty()
    var selectedProductId by rememberSaveable(initialBillId) { mutableStateOf(initialProductId) }
    val defaultReturnQty: (String, String) -> String = { billId, productId ->
        val line = store.bill(billId)?.lines?.firstOrNull { it.productId == productId }
        val rem = line?.let { (it.quantity - store.returnedQuantity(billId, it.productId)).coerceAtLeast(0.0) } ?: 0.0
        quantityLabel(if (rem <= 0.0) 0.0 else minOf(1.0, rem))
    }
    var quantity by rememberSaveable(selectedBillId, selectedProductId) { mutableStateOf(defaultReturnQty(selectedBillId, selectedProductId)) }
    var reason by rememberSaveable { mutableStateOf("Customer returned item") }
    var refundMethod by rememberSaveable(initialBillId) {
        mutableStateOf(
            store.bill(firstBillId)?.let { sale ->
                when {
                    sale.method == "Udhaar" && sale.customerId != null && sale.id !in store.paidCreditBillIds -> "Udhaar reduction"
                    sale.method == "UPI" -> "UPI"
                    else -> "Cash"
                }
            } ?: "Cash"
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    var successReturn by remember { mutableStateOf<DemoReturn?>(null) }
    var showAllBills by rememberSaveable { mutableStateOf(false) }
    val bill = store.bill(selectedBillId)
    val query = billQuery.trim()
    val matchingBills = store.bills.filter { item ->
        val customer = item.customerId?.let { store.customer(it) }
        query.isBlank() ||
            item.number.contains(query, ignoreCase = true) ||
            item.dateLabel.contains(query, ignoreCase = true) ||
            item.method.contains(query, ignoreCase = true) ||
            customer?.name?.contains(query, ignoreCase = true) == true ||
            customer?.phone?.contains(query) == true
    }
    val displayedBills = if (showAllBills) matchingBills else matchingBills.take(50)
    OverlayFrame("Process return", "Find the original bill and choose returned items", onBack) {
        SurfaceCard {
            Text("Original sale", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (bill != null && !showBillPicker) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bill.number, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${bill.dateLabel} · ${moneyPaise(bill.totalPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { showBillPicker = true }) {
                        Text("Change bill")
                    }
                }
            } else {
                SearchField(billQuery, { billQuery = it }, "Search receipt, date or customer")
                if (store.bills.isEmpty()) EmptyPanel("No bills to return", "A return must be linked to an original sale.")
                else if (matchingBills.isEmpty()) EmptyPanel("No matching original bills", "Search by receipt number, date or customer.")
                displayedBills.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth().selectable(selected = selectedBillId == item.id, role = Role.RadioButton, onClick = {
                        selectedBillId = item.id
                        selectedProductId = item.lines.firstOrNull()?.productId.orEmpty()
                        refundMethod = when {
                            item.method == "Udhaar" && item.customerId != null && item.id !in store.paidCreditBillIds -> "Udhaar reduction"
                            item.method == "UPI" -> "UPI"
                            else -> "Cash"
                        }
                        showBillPicker = false
                        error = null
                    }).heightIn(min = 48.dp).padding(vertical = RetailSpacing.chipGap), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedBillId == item.id, onClick = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.number, fontWeight = FontWeight.SemiBold)
                            Text("${item.dateLabel} · ${moneyPaise(item.totalPaise)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (!showAllBills && matchingBills.size > 50) {
                    TextButton(
                        onClick = { showAllBills = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Show all (${matchingBills.size})")
                    }
                }
            }
        }
        if (bill != null) SurfaceCard {
            Text("Return line", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            bill.lines.forEach { line ->
                Row(modifier = Modifier.fillMaxWidth().selectable(selected = selectedProductId == line.productId, role = Role.RadioButton, onClick = { selectedProductId = line.productId }).heightIn(min = 48.dp).padding(vertical = RetailSpacing.chipGap), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selectedProductId == line.productId, onClick = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(line.name, fontWeight = FontWeight.SemiBold)
                        val alreadyReturned = store.returnedQuantity(bill.id, line.productId)
                        val remaining = (line.quantity - alreadyReturned).coerceAtLeast(0.0)
                        Text("Sold ${quantityLabel(line.quantity)} · Returned ${quantityLabel(alreadyReturned)} · Remaining ${quantityLabel(remaining)} ${line.unit}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(moneyPaise(com.retailpos.app.domain.RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)), fontWeight = FontWeight.Bold)
                }
            }
            FormField("Return quantity", quantity, { quantity = it; error = null }, numeric = true)
            Text("Reason", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Customer returned item", "Damaged item", "Wrong item supplied").forEach { option ->
                    FilterChip(
                        selected = reason == option,
                        onClick = { reason = option },
                        label = { Text(option) }
                    )
                }
            }
            Text("Refund method", style = MaterialTheme.typography.labelLarge)
            val refundOptions = if (
                bill.method == "Udhaar" &&
                bill.customerId != null &&
                bill.id !in store.paidCreditBillIds
            ) {
                listOf("Udhaar reduction")
            } else {
                listOf("Cash", "UPI")
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                refundOptions.forEach { option ->
                    FilterChip(
                        selected = refundMethod == option,
                        onClick = { refundMethod = option },
                        label = { Text(option) }
                    )
                }
            }
            val line = bill.lines.firstOrNull { it.productId == selectedProductId }
            val alreadyReturned = line?.let { store.returnedQuantity(bill.id, it.productId) } ?: 0.0
            val remaining = ((line?.quantity ?: 0.0) - alreadyReturned).coerceAtLeast(0.0)
            val requested = quantity.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
            val refund = if (line == null) 0L else store.previewReturnRefund(bill.id, line.productId, requested.coerceAtLeast(0.0))
            Text("Remaining returnable: ${quantityLabel(remaining)} ${line?.unit.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Refund preview: ${moneyPaise(refund)}", fontWeight = FontWeight.Bold)
            if (remaining <= 0.0) {
                InfoBanner("All units for this line have already been returned.")
            }
        }
        val selectedLine = bill?.lines?.firstOrNull { it.productId == selectedProductId }
        val selectedRemaining = selectedLine?.let { (it.quantity - store.returnedQuantity(bill.id, it.productId)).coerceAtLeast(0.0) } ?: 0.0
        if (error != null) {
            Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        PrimaryAction("Record return", Modifier.fillMaxWidth(), enabled = bill != null && selectedRemaining > 0.0 && successReturn == null) {
            val qty = quantity.toDoubleOrNull()
            val lineUnit = selectedLine?.unit ?: "pc"
            if (bill == null || qty == null || !qty.isFinite() || qty <= 0.0 || reason.isBlank()) {
                error = "Select a valid bill, return quantity and reason."
            } else if (!hasValidUnitPrecision(lineUnit, qty)) {
                error = "Piece returns must be whole numbers."
            } else if (qty > store.returnedQuantity(bill.id, selectedProductId).let { returned ->
                    val sold = bill.lines.firstOrNull { it.productId == selectedProductId }?.quantity ?: 0.0
                    (sold - returned).coerceAtLeast(0.0)
                }) {
                error = "The requested quantity exceeds the remaining returnable quantity."
            } else if (!store.recordDemoReturn(bill.id, selectedProductId, qty, reason, refundMethod)) {
                error = "Return could not be recorded. Check the customer and refund method."
            } else {
                error = null
                successReturn = store.returns.firstOrNull()
            }
        }
        if (store.returns.isNotEmpty()) {
            SectionTitle("Recent returns")
            store.returns.take(5).forEach { item ->
                SurfaceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.productName, fontWeight = FontWeight.SemiBold)
                            Text("${item.billNumber} · ${quantityLabel(item.quantity)} ${item.unit} · ${item.refundMethod}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(item.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("−${moneyPaise(item.refundPaise)}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (store.isPrototypePreview) {
            InfoBanner("Prototype return records are temporary. Production returns will atomically reverse payment, stock and customer ledger entries.")
        }
        if (successReturn != null) {
            val item = successReturn!!
            AlertDialog(
                onDismissRequest = { successReturn = null; onSaved() },
                title = { Text("Return recorded") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.billNumber, fontWeight = FontWeight.SemiBold)
                        Text("${item.productName} · ${quantityLabel(item.quantity)} ${item.unit}")
                        Text("Refund: ${moneyPaise(item.refundPaise)} via ${item.refundMethod}")
                        Text("Reason: ${item.reason}", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { successReturn = null; onSaved() }) { Text("Done") }
                }
            )
        }
    }
}
