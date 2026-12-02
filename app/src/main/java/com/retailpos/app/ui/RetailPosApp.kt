package com.retailpos.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import com.retailpos.app.data.RetailStoreProvider

enum class MainTab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Rounded.Home),
    Sell("Bill", Icons.Rounded.QrCodeScanner),
    Products("Items", Icons.Rounded.Inventory2),
    Stock("Stock", Icons.Rounded.Layers),
    Customers("Udhaar", Icons.Rounded.AccountBalanceWallet),
    Reports("Sales", Icons.Rounded.BarChart)
}

sealed interface RetailOverlay {
    data object OwnerAuth : RetailOverlay
    data object Tutorial : RetailOverlay
    data object ShopChoice : RetailOverlay
    data object JoinShop : RetailOverlay
    data object Settings : RetailOverlay
    data object ShopSetup : RetailOverlay
    data object BarcodeStockEntry : RetailOverlay
    data object LooseStockEntry : RetailOverlay
    data object PendingItems : RetailOverlay
    data class UnknownBarcodeSale(val barcode: String) : RetailOverlay
    data object BestItems : RetailOverlay
    data object BarcodeScanner : RetailOverlay
    data class Capture(val initialBarcode: String? = null) : RetailOverlay
    data object Payment : RetailOverlay
    data object Expense : RetailOverlay
    data class Return(val billId: String? = null) : RetailOverlay
    data class ProductDetail(val productId: String) : RetailOverlay
    data class ProductEditor(val productId: String?) : RetailOverlay
    data class CustomerDetail(val customerId: String) : RetailOverlay
    data class StockReceive(val productId: String?) : RetailOverlay
    data class StockAdjust(val productId: String?) : RetailOverlay
    data class Receipt(val billId: String) : RetailOverlay
}

@Composable
fun RetailPosApp(storeOverride: RetailStoreContract? = null) {
    val context = LocalContext.current
    val store = remember(storeOverride) { storeOverride ?: RetailStoreProvider.provide(context) }
    if (!store.isPrototypePreview && store.isAppLocked) {
        AppLockGate(store = store)
        return
    }
    var selectedTab by remember { mutableStateOf(MainTab.Home) }
    var overlayStack by remember {
        mutableStateOf<List<RetailOverlay>>(
            when {
                !store.pinConfigured -> listOf(RetailOverlay.OwnerAuth)
                !store.tutorialSeen -> listOf(RetailOverlay.Tutorial)
                !store.setupComplete -> listOf(RetailOverlay.ShopChoice)
                else -> emptyList()
            }
        )
    }
    val currentOverlay = overlayStack.lastOrNull()
    val pushOverlay: (RetailOverlay) -> Unit = { next -> overlayStack = overlayStack + next }
    val popOverlay: () -> Unit = { if (overlayStack.isNotEmpty()) overlayStack = overlayStack.dropLast(1) }
    val replaceOverlay: (RetailOverlay) -> Unit = { next ->
        overlayStack = if (overlayStack.isEmpty()) listOf(next) else overlayStack.dropLast(1) + next
    }
    val clearOverlays: () -> Unit = { overlayStack = emptyList() }
    val blockSystemBack = overlayStack.size == 1 && (
        currentOverlay == RetailOverlay.OwnerAuth ||
        currentOverlay == RetailOverlay.ShopChoice ||
        (currentOverlay == RetailOverlay.Tutorial && !store.tutorialSeen)
    )

    BackHandler(enabled = !blockSystemBack && (overlayStack.isNotEmpty() || selectedTab != MainTab.Home)) {
        if (overlayStack.isNotEmpty()) {
            popOverlay()
        } else if (selectedTab != MainTab.Home) {
            selectedTab = MainTab.Home
            store.searchQuery = ""
        }
    }

    Scaffold(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentOverlay == null) {
                val config = LocalConfiguration.current
                val navLabelFontSize = if (config.screenWidthDp < 360 || config.fontScale > 1.15f) 10.sp else 12.sp
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                                store.searchQuery = ""
                            },
                            icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.clearAndSetSemantics {}) },
                            label = { Text(tab.label, maxLines = 1, softWrap = false, fontSize = navLabelFontSize) }
                        )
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
                RetailOverlay.OwnerAuth -> OwnerAuthPage(store) {
                    replaceOverlay(RetailOverlay.Tutorial)
                }
                RetailOverlay.Tutorial -> TutorialPage(
                    store = store,
                    onSkip = {
                        store.tutorialSeen = true
                        if (overlayStack.size > 1) popOverlay() else replaceOverlay(RetailOverlay.ShopChoice)
                    },
                    onDone = {
                        store.tutorialSeen = true
                        if (overlayStack.size > 1) popOverlay() else replaceOverlay(RetailOverlay.ShopChoice)
                    }
                )
                RetailOverlay.ShopChoice -> ShopChoicePage(
                    onSetupShop = { pushOverlay(RetailOverlay.ShopSetup) },
                    onJoinShop = { pushOverlay(RetailOverlay.JoinShop) }
                )
                RetailOverlay.JoinShop -> JoinShopPage(
                    store = store,
                    onBack = popOverlay,
                    onJoined = { clearOverlays(); selectedTab = MainTab.Home }
                )
                null -> when (selectedTab) {
                    MainTab.Home -> HomeTab(
                        store = store,
                        onSell = { pushOverlay(RetailOverlay.BarcodeScanner) },
                        onSettings = { pushOverlay(RetailOverlay.Settings) },
                        onNavigate = { selectedTab = it },
                        onCustomer = { pushOverlay(RetailOverlay.CustomerDetail(it)) },
                        onReceipt = { pushOverlay(RetailOverlay.Receipt(it)) },
                        onStockBarcode = { pushOverlay(RetailOverlay.BarcodeStockEntry) },
                        onStockLoose = { pushOverlay(RetailOverlay.LooseStockEntry) },
                        onPending = { pushOverlay(RetailOverlay.PendingItems) },
                        onMySales = { selectedTab = MainTab.Reports },
                        onBestItems = { pushOverlay(RetailOverlay.BestItems) }
                    )
                    MainTab.Sell -> SellTab(
                        store = store,
                        onScanBarcode = { pushOverlay(RetailOverlay.BarcodeScanner) },
                        onPayment = { pushOverlay(RetailOverlay.Payment) }
                    )
                    MainTab.Products -> ProductsTab(
                        store = store,
                        onNewProduct = { pushOverlay(RetailOverlay.ProductEditor(null)) },
                        onCapture = { pushOverlay(RetailOverlay.Capture()) },
                        onProduct = { pushOverlay(RetailOverlay.ProductDetail(it)) },
                        onEditProduct = { pushOverlay(RetailOverlay.ProductDetail(it)) }
                    )
                    MainTab.Stock -> StockTab(
                        store = store,
                        onReceive = { pushOverlay(RetailOverlay.StockReceive(it)) },
                        onAdjust = { pushOverlay(RetailOverlay.StockAdjust(it)) },
                        onStockBarcode = { pushOverlay(RetailOverlay.BarcodeStockEntry) },
                        onStockLoose = { pushOverlay(RetailOverlay.LooseStockEntry) },
                        onEditProduct = { pushOverlay(RetailOverlay.ProductDetail(it)) }
                    )
                    MainTab.Customers -> CustomersTab(
                        store = store,
                        onCustomer = { pushOverlay(RetailOverlay.CustomerDetail(it)) },
                        onAddCustomer = { pushOverlay(RetailOverlay.CustomerDetail("new")) }
                    )
                    MainTab.Reports -> ReportsTab(
                        store = store,
                        onReceipt = { pushOverlay(RetailOverlay.Receipt(it)) },
                        onExpense = { pushOverlay(RetailOverlay.Expense) },
                        onCustomer = { pushOverlay(RetailOverlay.CustomerDetail(it)) },
                        onPaid = { store.markCreditBillPaid(it) },
                        onBestItems = { pushOverlay(RetailOverlay.BestItems) }
                    )
                }
                RetailOverlay.Settings -> SettingsPage(
                    store = store,
                    onBack = popOverlay,
                    onShopProfile = { pushOverlay(RetailOverlay.ShopSetup) },
                    onTutorial = { pushOverlay(RetailOverlay.Tutorial) }
                )
                RetailOverlay.ShopSetup -> ShopSetupPage(
                    store = store,
                    onBack = popOverlay,
                    onSaved = {
                        store.setupComplete = true
                        val cameFromSettings = overlayStack.size > 1 && overlayStack[overlayStack.lastIndex - 1] == RetailOverlay.Settings
                        if (cameFromSettings) popOverlay() else clearOverlays()
                    }
                )
                RetailOverlay.BarcodeStockEntry -> BarcodeStockEntryPage(
                    store = store,
                    initialBarcode = null,
                    onBack = popOverlay,
                    onSaved = { clearOverlays(); selectedTab = MainTab.Stock },
                    onOpenPending = { pushOverlay(RetailOverlay.PendingItems) }
                )
                RetailOverlay.LooseStockEntry -> LooseStockEntryPage(
                    store = store,
                    onBack = popOverlay,
                    onSaved = { clearOverlays(); selectedTab = MainTab.Stock }
                )
                RetailOverlay.PendingItems -> PendingItemsPage(store = store, onBack = popOverlay)
                RetailOverlay.BestItems -> BestItemsPage(store = store, onBack = popOverlay)
                is RetailOverlay.UnknownBarcodeSale -> UnknownBarcodeSalePage(
                    store = store,
                    barcode = page.barcode,
                    onBack = popOverlay,
                    onAdded = { selectedTab = MainTab.Sell; clearOverlays() }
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
                                selectedTab = MainTab.Products
                                clearOverlays()
                            }
                            savedProduct.pendingSetup -> {
                                replaceOverlay(RetailOverlay.PendingItems)
                            }
                            page.initialBarcode != null && savedProduct.stock >= 1.0 -> {
                                store.addScannedProductToCart(productId)
                                selectedTab = MainTab.Sell
                                clearOverlays()
                            }
                            else -> {
                                selectedTab = MainTab.Products
                                replaceOverlay(RetailOverlay.ProductDetail(productId))
                            }
                        }
                    },
                    onAddToBill = { productId ->
                        store.addScannedProductToCart(productId)
                        selectedTab = MainTab.Sell
                        clearOverlays()
                    }
                )
                RetailOverlay.BarcodeScanner -> BarcodeScannerPage(
                    store = store,
                    onBack = popOverlay,
                    onKnownProduct = { productId ->
                        store.addScannedProductToCart(productId)
                        store.searchQuery = ""
                        selectedTab = MainTab.Sell
                        clearOverlays()
                    },
                    onUnknownBarcode = { barcode -> pushOverlay(RetailOverlay.UnknownBarcodeSale(barcode)) }
                )
                RetailOverlay.Payment -> PaymentPage(
                    store = store,
                    onBack = popOverlay,
                    onComplete = { method, customerId ->
                        val sale = store.completeDemoSale(method, customerId)
                        if (sale != null) replaceOverlay(RetailOverlay.Receipt(sale.id))
                    }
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
                        selectedTab = MainTab.Products
                    },
                    onSaved = { saved ->
                        val cameFromDetail = overlayStack.size > 1 && overlayStack[overlayStack.lastIndex - 1] is RetailOverlay.ProductDetail
                        when {
                            page.productId == null -> clearOverlays()
                            cameFromDetail -> popOverlay()
                            else -> replaceOverlay(RetailOverlay.ProductDetail(saved.id))
                        }
                        selectedTab = MainTab.Products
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
                    onReturn = { pushOverlay(RetailOverlay.Return(page.billId)) }
                )
            }
        }
    }
}
