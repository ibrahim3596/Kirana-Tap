package com.retailpos.app.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.retailpos.app.data.RetailStoreProvider
import kotlinx.coroutines.launch

enum class MainTab(val label: String, val icon: ImageVector) {
    Shop("My Shop", Icons.Rounded.Storefront),
    Bill("Make Bill", Icons.Rounded.QrCodeScanner),
    Sales("My Sales", Icons.Rounded.BarChart)
}

sealed interface RetailOverlay {
    data object OwnerAuth : RetailOverlay
    data object Tutorial : RetailOverlay
    data object Settings : RetailOverlay
    data object ShopSetup : RetailOverlay
    data object BarcodeStockEntry : RetailOverlay
    data object LooseStockEntry : RetailOverlay
    data object PendingItems : RetailOverlay
    data class UnknownBarcodeSale(val barcode: String) : RetailOverlay
    data object BarcodeScanner : RetailOverlay
    data class Capture(val initialBarcode: String? = null) : RetailOverlay
    data object Expense : RetailOverlay
    data class Return(val billId: String? = null) : RetailOverlay
    data class ProductDetail(val productId: String) : RetailOverlay
    data class ProductEditor(val productId: String?) : RetailOverlay
    data class CustomerDetail(val customerId: String) : RetailOverlay
    data class StockReceive(val productId: String?) : RetailOverlay
    data class StockAdjust(val productId: String?) : RetailOverlay
    data class Receipt(val billId: String) : RetailOverlay
}

private const val OVERLAY_SEP = "\u001F"

private val RetailOverlayStackSaver: Saver<List<RetailOverlay>, ArrayList<String>> = Saver(
    save = { stack ->
        ArrayList(stack.map { overlay ->
            when (overlay) {
                RetailOverlay.OwnerAuth -> "OwnerAuth"
                RetailOverlay.Tutorial -> "Tutorial"
                RetailOverlay.Settings -> "Settings"
                RetailOverlay.ShopSetup -> "ShopSetup"
                RetailOverlay.BarcodeStockEntry -> "BarcodeStockEntry"
                RetailOverlay.LooseStockEntry -> "LooseStockEntry"
                RetailOverlay.PendingItems -> "PendingItems"
                is RetailOverlay.UnknownBarcodeSale -> "UnknownBarcodeSale$OVERLAY_SEP${overlay.barcode}"
                RetailOverlay.BarcodeScanner -> "BarcodeScanner"
                is RetailOverlay.Capture -> "Capture$OVERLAY_SEP${overlay.initialBarcode.orEmpty()}"
                RetailOverlay.Expense -> "Expense"
                is RetailOverlay.Return -> "Return$OVERLAY_SEP${overlay.billId.orEmpty()}"
                is RetailOverlay.ProductDetail -> "ProductDetail$OVERLAY_SEP${overlay.productId}"
                is RetailOverlay.ProductEditor -> "ProductEditor$OVERLAY_SEP${overlay.productId.orEmpty()}"
                is RetailOverlay.CustomerDetail -> "CustomerDetail$OVERLAY_SEP${overlay.customerId}"
                is RetailOverlay.StockReceive -> "StockReceive$OVERLAY_SEP${overlay.productId.orEmpty()}"
                is RetailOverlay.StockAdjust -> "StockAdjust$OVERLAY_SEP${overlay.productId.orEmpty()}"
                is RetailOverlay.Receipt -> "Receipt$OVERLAY_SEP${overlay.billId}"
            }
        })
    },
    restore = { list ->
        list.mapNotNull { encoded ->
            val parts = encoded.split(OVERLAY_SEP, limit = 2)
            val arg = parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
            when (parts.firstOrNull()) {
                "OwnerAuth" -> RetailOverlay.OwnerAuth
                "Tutorial" -> RetailOverlay.Tutorial
                "Settings" -> RetailOverlay.Settings
                "ShopSetup" -> RetailOverlay.ShopSetup
                "BarcodeStockEntry" -> RetailOverlay.BarcodeStockEntry
                "LooseStockEntry" -> RetailOverlay.LooseStockEntry
                "PendingItems" -> RetailOverlay.PendingItems
                "UnknownBarcodeSale" -> arg?.let { RetailOverlay.UnknownBarcodeSale(it) }
                "BarcodeScanner" -> RetailOverlay.BarcodeScanner
                "Capture" -> RetailOverlay.Capture(arg)
                "Expense" -> RetailOverlay.Expense
                "Return" -> RetailOverlay.Return(arg)
                "ProductDetail" -> arg?.let { RetailOverlay.ProductDetail(it) }
                "ProductEditor" -> RetailOverlay.ProductEditor(arg)
                "CustomerDetail" -> arg?.let { RetailOverlay.CustomerDetail(it) }
                "StockReceive" -> RetailOverlay.StockReceive(arg)
                "StockAdjust" -> RetailOverlay.StockAdjust(arg)
                "Receipt" -> arg?.let { RetailOverlay.Receipt(it) }
                else -> null
            }
        }
    }
)

@Composable
fun RetailPosApp(storeOverride: RetailStoreContract? = null) {
    val context = LocalContext.current
    val store = remember(storeOverride) { storeOverride ?: RetailStoreProvider.provide(context) }
    if ((store as? com.retailpos.app.data.RoomRetailStore)?.isHydrating == true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.CircularProgressIndicator()
        }
        return
    }
    val cloudCoordinator = remember(store.isPrototypePreview) {
        if (store.isPrototypePreview) null
        else RetailStoreProvider.cloudCoordinator(context)
    }
    val cloudState = cloudCoordinator?.state?.collectAsState()?.value
    val cloudSession = cloudState?.session
    var openPlanOnSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var showLaunchPlanModal by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.Shop) }
    var overlayStack by rememberSaveable(stateSaver = RetailOverlayStackSaver) {
        mutableStateOf<List<RetailOverlay>>(
            when {
                !store.setupComplete -> {
                    if (cloudSession != null) listOf(RetailOverlay.ShopSetup)
                    else listOf(RetailOverlay.OwnerAuth)
                }
                else -> emptyList()
            }
        )
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val showSnackbar: (String) -> Unit = { message ->
        snackbarScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
        }
    }
    val showSnackbarWithAction: (String, String, () -> Unit) -> Unit = { message, actionLabel, onAction ->
        snackbarScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) onAction()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, store.appLockEnabled, store.isPrototypePreview) {
        val observer = LifecycleEventObserver { _, event ->
            val isConfigChange = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_STOP && !store.isPrototypePreview && store.appLockEnabled && !isConfigChange) {
                store.lockApp()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!store.isPrototypePreview && store.isAppLocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            AppLockGate(store = store)
        }
        return
    }

    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { /* optional permission; reminders fail gracefully if denied */ }

    val currentOverlay = overlayStack.lastOrNull()
    val pushOverlay: (RetailOverlay) -> Unit = { next ->
        if (overlayStack.lastOrNull() != next) overlayStack = overlayStack + next
    }
    val popOverlay: () -> Unit = { if (overlayStack.isNotEmpty()) overlayStack = overlayStack.dropLast(1) }
    val replaceOverlay: (RetailOverlay) -> Unit = { next ->
        overlayStack = if (overlayStack.isEmpty()) listOf(next) else overlayStack.dropLast(1) + next
    }
    val clearOverlays: () -> Unit = { overlayStack = emptyList() }
    val openPlans: () -> Unit = {
        openPlanOnSettingsOpen = true
        if (currentOverlay != RetailOverlay.Settings) {
            pushOverlay(RetailOverlay.Settings)
        }
    }

    val pendingPlanOpen by com.retailpos.app.PlanNavigationBus.openPlanRequests.collectAsState()
    LaunchedEffect(pendingPlanOpen, store.isPrototypePreview) {
        if (pendingPlanOpen && !store.isPrototypePreview) {
            com.retailpos.app.PlanNavigationBus.consume()
            openPlans()
        }
    }

    LaunchedEffect(store.isPrototypePreview) {
        if (!store.isPrototypePreview) {
            com.retailpos.app.cloud.TrialReminderWorker.scheduleDaily(context)
            val activity = context as? android.app.Activity
            val shouldOpenPlan = activity?.intent?.getBooleanExtra(
                com.retailpos.app.cloud.TrialReminderWorker.EXTRA_OPEN_PLAN,
                false,
            ) == true
            if (shouldOpenPlan) {
                activity?.intent?.removeExtra(com.retailpos.app.cloud.TrialReminderWorker.EXTRA_OPEN_PLAN)
                openPlans()
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                val perm = android.Manifest.permission.POST_NOTIFICATIONS
                val prefs = context.getSharedPreferences(com.retailpos.app.cloud.TrialReminderWorker.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                val alreadyAsked = prefs.getBoolean("asked_post_notifications", false)
                val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, perm) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!granted && !alreadyAsked && store.setupComplete) {
                    prefs.edit().putBoolean("asked_post_notifications", true).apply()
                    notificationPermissionLauncher.launch(perm)
                }
            }
        }
    }

    val currentEvaluation = remember(cloudState?.subscription, cloudState?.localTrialStartedAtEpochMs, store.isPrototypePreview) {
        if (store.isPrototypePreview) null
        else cloudState?.entitlement(System.currentTimeMillis())
    }
    LaunchedEffect(currentEvaluation?.state, currentEvaluation?.daysRemaining, store.setupComplete, store.isPrototypePreview) {
        val eval = currentEvaluation ?: return@LaunchedEffect
        if (!store.isPrototypePreview && store.setupComplete && currentOverlay == null &&
            com.retailpos.app.cloud.TrialReminderWorker.shouldShowDailyLaunchModal(context, eval)
        ) {
            com.retailpos.app.cloud.TrialReminderWorker.markDailyLaunchModalShown(context)
            showLaunchPlanModal = true
        }
    }
    val blockSystemBack = overlayStack.size == 1 && (
        currentOverlay == RetailOverlay.OwnerAuth ||
        currentOverlay == RetailOverlay.ShopSetup
    )

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    BackHandler(enabled = !blockSystemBack && (overlayStack.isNotEmpty() || selectedTab != MainTab.Shop)) {
        if (overlayStack.isNotEmpty()) {
            popOverlay()
        } else if (selectedTab != MainTab.Shop) {
            selectedTab = MainTab.Shop
            store.searchQuery = ""
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (currentOverlay == null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            if (tab == MainTab.Bill) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .heightIn(min = 48.dp)
                                        .selectable(
                                            selected = selected,
                                            role = Role.Tab,
                                            onClick = {
                                                selectedTab = tab
                                                store.searchQuery = ""
                                            }
                                        ),
                                    shape = RoundedCornerShape(100.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    shadowElevation = if (selected) 4.dp else 2.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            tab.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(19.dp).clearAndSetSemantics {}
                                        )
                                        Text(
                                            tab.label,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            } else {
                                val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                val pillBg = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .selectable(
                                            selected = selected,
                                            role = Role.Tab,
                                            onClick = {
                                                selectedTab = tab
                                                store.searchQuery = ""
                                            }
                                        )
                                        .padding(vertical = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(pillBg, RoundedCornerShape(100.dp))
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            tab.icon,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(21.dp).clearAndSetSemantics {}
                                        )
                                    }
                                    Text(
                                        tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = tint
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val page = currentOverlay) {
                RetailOverlay.OwnerAuth -> WelcomeAuthPage(
                    store = store,
                    onExistingShopRestored = {
                        clearOverlays()
                        selectedTab = MainTab.Shop
                    },
                    onSignedInNeedsShop = { replaceOverlay(RetailOverlay.ShopSetup) },
                    onContinueOffline = { replaceOverlay(RetailOverlay.ShopSetup) },
                )
                RetailOverlay.Tutorial -> TutorialPage(
                    store = store,
                    onSkip = {
                        store.tutorialSeen = true
                        popOverlay()
                    },
                    onDone = {
                        store.tutorialSeen = true
                        popOverlay()
                    }
                )
                null -> Crossfade(
                    targetState = selectedTab,
                    animationSpec = tween(durationMillis = if (reduceMotion) 0 else 160),
                    label = "main-tab-crossfade"
                ) { activeTab ->
                    when (activeTab) {
                        MainTab.Shop -> MyShopTab(
                            store = store,
                            onSettings = { pushOverlay(RetailOverlay.Settings) },
                            onProduct = { pushOverlay(RetailOverlay.ProductDetail(it)) },
                            onNewProduct = { pushOverlay(RetailOverlay.ProductEditor(null)) },
                            onCapture = { pushOverlay(RetailOverlay.Capture()) },
                            onStockBarcode = { pushOverlay(RetailOverlay.BarcodeStockEntry) },
                            onStockLoose = { pushOverlay(RetailOverlay.LooseStockEntry) },
                            onReceive = { pushOverlay(RetailOverlay.StockReceive(it)) },
                            onAdjust = { pushOverlay(RetailOverlay.StockAdjust(it)) },
                            onNotify = showSnackbar,
                            onOpenPlans = openPlans,
                        )
                        MainTab.Bill -> MakeBillTab(
                            store = store,
                            onScanBarcode = { pushOverlay(RetailOverlay.BarcodeScanner) },
                            onUnknownBarcode = { pushOverlay(RetailOverlay.UnknownBarcodeSale(it)) },
                            onReceipt = { pushOverlay(RetailOverlay.Receipt(it)) },
                            onStockLoose = { pushOverlay(RetailOverlay.LooseStockEntry) },
                            onNotify = showSnackbar,
                            onNotifyWithAction = showSnackbarWithAction,
                            onOpenPlans = openPlans,
                        )
                        MainTab.Sales -> MySalesTab(
                            store = store,
                            onSettings = { pushOverlay(RetailOverlay.Settings) },
                            onReceipt = { pushOverlay(RetailOverlay.Receipt(it)) },
                            onExpense = { pushOverlay(RetailOverlay.Expense) },
                            onReturn = { pushOverlay(RetailOverlay.Return(null)) },
                            onCustomer = { pushOverlay(RetailOverlay.CustomerDetail(it)) },
                            onAddCustomer = { pushOverlay(RetailOverlay.CustomerDetail("new")) },
                            onPaid = { store.markCreditBillPaid(it) },
                            onNotify = showSnackbar,
                            onOpenPlans = openPlans,
                        )
                    }
                }
                RetailOverlay.Settings -> SettingsPage(
                    store = store,
                    onBack = popOverlay,
                    onShopProfile = { pushOverlay(RetailOverlay.ShopSetup) },
                    onTutorial = { pushOverlay(RetailOverlay.Tutorial) },
                    onNotify = showSnackbar,
                    initialOpenPlan = openPlanOnSettingsOpen,
                    onConsumedOpenPlan = { openPlanOnSettingsOpen = false },
                )
                RetailOverlay.ShopSetup -> if (!store.setupComplete) {
                    ShopQuickSetupPage(
                        store = store,
                        onShopReady = {
                            clearOverlays()
                            selectedTab = MainTab.Shop
                        },
                    )
                } else {
                    ShopSetupPage(
                        store = store,
                        onBack = popOverlay,
                        onSaved = {
                            store.setupComplete = true
                            val cameFromSettings = overlayStack.size > 1 && overlayStack[overlayStack.lastIndex - 1] == RetailOverlay.Settings
                            if (cameFromSettings) popOverlay() else clearOverlays()
                        }
                    )
                }
                RetailOverlay.BarcodeStockEntry -> BarcodeStockEntryPage(
                    store = store,
                    initialBarcode = null,
                    onBack = popOverlay,
                    onSaved = { clearOverlays(); selectedTab = MainTab.Shop },
                    onOpenPending = { pushOverlay(RetailOverlay.PendingItems) },
                    onScanMrpFromPack = { barcode -> pushOverlay(RetailOverlay.Capture(barcode)) }
                )
                RetailOverlay.LooseStockEntry -> LooseStockEntryPage(
                    store = store,
                    onBack = popOverlay,
                    onSaved = { clearOverlays(); selectedTab = MainTab.Shop }
                )
                RetailOverlay.PendingItems -> PendingItemsPage(
                    store = store,
                    onBack = popOverlay,
                    onNotify = showSnackbar
                )
                is RetailOverlay.UnknownBarcodeSale -> UnknownBarcodeSalePage(
                    store = store,
                    barcode = page.barcode,
                    onBack = popOverlay,
                    onAdded = { selectedTab = MainTab.Bill; clearOverlays() }
                )
                is RetailOverlay.Capture -> CaptureReviewPage(
                    store = store,
                    initialBarcode = page.initialBarcode,
                    onBack = popOverlay,
                    onSaved = { productId ->
                        val savedProduct = store.product(productId)
                        store.searchQuery = ""
                        when {
                            savedProduct == null -> {
                                selectedTab = MainTab.Shop
                                clearOverlays()
                            }
                            savedProduct.pendingSetup -> {
                                replaceOverlay(RetailOverlay.PendingItems)
                            }
                            page.initialBarcode != null && savedProduct.stock >= 1.0 -> {
                                store.addScannedProductToCart(productId)
                                selectedTab = MainTab.Bill
                                clearOverlays()
                            }
                            else -> {
                                selectedTab = MainTab.Shop
                                replaceOverlay(RetailOverlay.ProductDetail(productId))
                            }
                        }
                    },
                    onAddToBill = { productId ->
                        store.addScannedProductToCart(productId)
                        selectedTab = MainTab.Bill
                        clearOverlays()
                    },
                    onNotify = showSnackbar
                )
                RetailOverlay.BarcodeScanner -> BarcodeScannerPage(
                    store = store,
                    onBack = popOverlay,
                    onKnownProduct = { productId ->
                        store.addScannedProductToCart(productId)
                        store.searchQuery = ""
                        selectedTab = MainTab.Bill
                        clearOverlays()
                    },
                    onUnknownBarcode = { barcode -> pushOverlay(RetailOverlay.UnknownBarcodeSale(barcode)) }
                )
                RetailOverlay.Expense -> ExpensePage(
                    store = store,
                    onBack = popOverlay,
                    onSaved = popOverlay
                )
                is RetailOverlay.Return -> ReturnPage(
                    store = store,
                    initialBillId = page.billId,
                    onBack = popOverlay,
                    onSaved = clearOverlays
                )
                is RetailOverlay.ProductDetail -> ProductDetailPage(
                    store = store,
                    productId = page.productId,
                    onBack = popOverlay,
                    onEdit = { pushOverlay(RetailOverlay.ProductEditor(page.productId)) }
                )
                is RetailOverlay.ProductEditor -> ProductEditorPage(
                    store = store,
                    productId = page.productId,
                    onBack = popOverlay,
                    onArchived = {
                        clearOverlays()
                        selectedTab = MainTab.Shop
                    },
                    onSaved = { saved ->
                        val cameFromDetail = overlayStack.size > 1 && overlayStack[overlayStack.lastIndex - 1] is RetailOverlay.ProductDetail
                        when {
                            page.productId == null -> clearOverlays()
                            cameFromDetail -> popOverlay()
                            else -> replaceOverlay(RetailOverlay.ProductDetail(saved.id))
                        }
                        selectedTab = MainTab.Shop
                    }
                )
                is RetailOverlay.CustomerDetail -> CustomerDetailPage(
                    store = store,
                    customerId = page.customerId,
                    onBack = popOverlay,
                    onPaid = { billId -> store.markCreditBillPaid(billId) }
                )
                is RetailOverlay.StockReceive -> StockReceivePage(
                    store = store,
                    productId = page.productId,
                    onBack = popOverlay,
                    onSaved = popOverlay
                )
                is RetailOverlay.StockAdjust -> StockAdjustPage(
                    store = store,
                    productId = page.productId,
                    onBack = popOverlay,
                    onSaved = popOverlay
                )
                is RetailOverlay.Receipt -> ReceiptPage(
                    store = store,
                    billId = page.billId,
                    onBack = popOverlay,
                    onReturn = { pushOverlay(RetailOverlay.Return(page.billId)) },
                    onNotify = showSnackbar,
                    onOpenPlans = openPlans,
                )
            }
            if (showLaunchPlanModal && currentEvaluation != null) {
                val (modalTitle, modalBody) = when (currentEvaluation.state) {
                    com.retailpos.app.domain.EntitlementState.Trial ->
                        "Trial ends in ${currentEvaluation.daysRemaining}d" to
                            "Choose a one-time prepaid UPI pass (Solo Pro ₹99/30d or Family Pro ₹199/30d) to keep exports and cloud sync active. No auto-debit."
                    com.retailpos.app.domain.EntitlementState.GracePeriod ->
                        "Grace period · ${currentEvaluation.daysRemaining}d left" to
                            "Exports and cloud sync are paused. Unlimited offline billing stays active during grace. Renew anytime with a one-time UPI pass."
                    else ->
                        "Free plan (15 bills/day)" to
                            "Your shop data, Khata, and free phone backup stay completely safe. Renew Solo or Family Pro anytime for unlimited billing, Smart Scan, and CSV/PDF report exports."
                }
                ProUpgradeDialog(
                    prompt = ProLockPrompt(title = modalTitle, message = modalBody, actionLabel = "View Plans"),
                    onDismiss = { showLaunchPlanModal = false },
                    onViewPlans = {
                        showLaunchPlanModal = false
                        openPlans()
                    },
                )
            }
        }
    }
}
