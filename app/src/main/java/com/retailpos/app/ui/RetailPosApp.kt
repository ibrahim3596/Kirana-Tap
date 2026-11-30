package com.retailpos.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

enum class MainTab(val label: String, val symbol: String) {
    Home("Home", "⌂"),
    Sell("Bill", "＋"),
    Products("Items", "▦"),
    Stock("Stock", "▤"),
    Customers("Udhaar", "♡"),
    Reports("Sales", "▥")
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
fun RetailPosApp() {
    val store = remember { RetailMockStore() }
    var selectedTab by remember { mutableStateOf(MainTab.Home) }
    var overlay by remember {
        mutableStateOf<RetailOverlay?>(
            when {
                !store.pinConfigured -> RetailOverlay.OwnerAuth
                !store.tutorialSeen -> RetailOverlay.Tutorial
                !store.setupComplete -> RetailOverlay.ShopChoice
                else -> null
            }
        )
    }
    var shopSetupFromSettings by remember { mutableStateOf(false) }
    var tutorialFromSettings by remember { mutableStateOf(false) }

    BackHandler(enabled = overlay != null || selectedTab != MainTab.Home) {
        when {
            overlay == null -> {
                selectedTab = MainTab.Home
                store.searchQuery = ""
            }
            overlay == RetailOverlay.OwnerAuth || overlay == RetailOverlay.Tutorial || overlay == RetailOverlay.ShopChoice -> Unit
            overlay == RetailOverlay.JoinShop -> overlay = RetailOverlay.ShopChoice
            overlay == RetailOverlay.ShopSetup && shopSetupFromSettings -> {
                overlay = RetailOverlay.Settings
                shopSetupFromSettings = false
            }
            overlay == RetailOverlay.ShopSetup && !store.setupComplete -> {
                overlay = RetailOverlay.ShopChoice
            }
            else -> overlay = null
        }
    }

    Scaffold(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
        bottomBar = {
            if (overlay == null) {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                                store.searchQuery = ""
                            },
                            icon = { Text(tab.symbol, modifier = Modifier.clearAndSetSemantics {}) },
                            label = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (overlay == null) padding else PaddingValues(0.dp))
        ) {
            val closeOverlay: () -> Unit = { overlay = null }
            when (val page = overlay) {
                RetailOverlay.OwnerAuth -> OwnerAuthPage(store) {
                    overlay = RetailOverlay.Tutorial
                }
                RetailOverlay.Tutorial -> TutorialPage(
                    store = store,
                    onSkip = {
                        store.tutorialSeen = true
                        overlay = if (tutorialFromSettings) RetailOverlay.Settings else RetailOverlay.ShopChoice
                        tutorialFromSettings = false
                    },
                    onDone = {
                        store.tutorialSeen = true
                        overlay = if (tutorialFromSettings) RetailOverlay.Settings else RetailOverlay.ShopChoice
                        tutorialFromSettings = false
                    }
                )
                RetailOverlay.ShopChoice -> ShopChoicePage(
                    onSetupShop = { overlay = RetailOverlay.ShopSetup },
                    onJoinShop = { overlay = RetailOverlay.JoinShop }
                )
                RetailOverlay.JoinShop -> JoinShopPage(
                    store = store,
                    onBack = { overlay = RetailOverlay.ShopChoice },
                    onJoined = { overlay = null; selectedTab = MainTab.Home }
                )
                null -> when (selectedTab) {
                    MainTab.Home -> HomeTab(
                        store = store,
                        onSell = { overlay = RetailOverlay.BarcodeScanner },
                        onSettings = { overlay = RetailOverlay.Settings },
                        onNavigate = { selectedTab = it },
                        onCustomer = { overlay = RetailOverlay.CustomerDetail(it) },
                        onReceipt = { overlay = RetailOverlay.Receipt(it) },
                        onStockBarcode = { overlay = RetailOverlay.BarcodeStockEntry },
                        onStockLoose = { overlay = RetailOverlay.LooseStockEntry },
                        onPending = { overlay = RetailOverlay.PendingItems },
                        onMySales = { selectedTab = MainTab.Reports },
                        onBestItems = { overlay = RetailOverlay.BestItems }
                    )
                    MainTab.Sell -> SellTab(
                        store = store,
                        onScanBarcode = { overlay = RetailOverlay.BarcodeScanner },
                        onPayment = { overlay = RetailOverlay.Payment }
                    )
                    MainTab.Products -> ProductsTab(
                        store = store,
                        onNewProduct = { overlay = RetailOverlay.ProductEditor(null) },
                        onCapture = { overlay = RetailOverlay.Capture() },
                        onProduct = { overlay = RetailOverlay.ProductDetail(it) },
                        onEditProduct = { overlay = RetailOverlay.ProductDetail(it) }
                    )
                    MainTab.Stock -> StockTab(
                        store = store,
                        onReceive = { overlay = RetailOverlay.StockReceive(it) },
                        onAdjust = { overlay = RetailOverlay.StockAdjust(it) },
                        onStockBarcode = { overlay = RetailOverlay.BarcodeStockEntry },
                        onStockLoose = { overlay = RetailOverlay.LooseStockEntry },
                        onEditProduct = { overlay = RetailOverlay.ProductEditor(it) }
                    )
                    MainTab.Customers -> CustomersTab(
                        store = store,
                        onCustomer = { overlay = RetailOverlay.CustomerDetail(it) },
                        onAddCustomer = { overlay = RetailOverlay.CustomerDetail("new") }
                    )
                    MainTab.Reports -> ReportsTab(
                        store = store,
                        onReceipt = { overlay = RetailOverlay.Receipt(it) },
                        onExpense = { overlay = RetailOverlay.Expense },
                        onCustomer = { overlay = RetailOverlay.CustomerDetail(it) },
                        onPaid = { store.markCreditBillPaid(it) },
                        onBestItems = { overlay = RetailOverlay.BestItems }
                    )
                }
                RetailOverlay.Settings -> SettingsPage(
                    store = store,
                    onBack = closeOverlay,
                    onShopProfile = { shopSetupFromSettings = true; overlay = RetailOverlay.ShopSetup },
                    onTutorial = { tutorialFromSettings = true; overlay = RetailOverlay.Tutorial }
                )
                RetailOverlay.ShopSetup -> ShopSetupPage(
                    store = store,
                    onBack = {
                        overlay = if (shopSetupFromSettings) RetailOverlay.Settings else RetailOverlay.ShopChoice
                        shopSetupFromSettings = false
                    },
                    onSaved = {
                        store.setupComplete = true
                        overlay = if (shopSetupFromSettings) RetailOverlay.Settings else null
                        shopSetupFromSettings = false
                    }
                )
                RetailOverlay.BarcodeStockEntry -> BarcodeStockEntryPage(
                    store = store,
                    initialBarcode = null,
                    onBack = closeOverlay,
                    onSaved = { overlay = null; selectedTab = MainTab.Stock },
                    onOpenPending = { overlay = RetailOverlay.PendingItems }
                )
                RetailOverlay.LooseStockEntry -> LooseStockEntryPage(
                    store = store,
                    onBack = closeOverlay,
                    onSaved = { overlay = null; selectedTab = MainTab.Stock }
                )
                RetailOverlay.PendingItems -> PendingItemsPage(store = store, onBack = closeOverlay)
                RetailOverlay.BestItems -> BestItemsPage(store = store, onBack = closeOverlay)
                is RetailOverlay.UnknownBarcodeSale -> UnknownBarcodeSalePage(
                    store = store,
                    barcode = page.barcode,
                    onBack = closeOverlay,
                    onAdded = { selectedTab = MainTab.Sell; overlay = null }
                )
                is RetailOverlay.Capture -> CaptureReviewPage(
                    store = store,
                    initialBarcode = page.initialBarcode,
                    onBack = closeOverlay,
                    onSaved = { productId ->
                        val savedProduct = store.product(productId)
                        store.searchQuery = ""
                        when {
                            savedProduct == null -> {
                                selectedTab = MainTab.Products
                                overlay = null
                            }
                            savedProduct.pendingSetup -> {
                                overlay = RetailOverlay.PendingItems
                            }
                            page.initialBarcode != null && savedProduct.stock >= 1.0 -> {
                                store.addScannedProductToCart(productId)
                                selectedTab = MainTab.Sell
                                overlay = null
                            }
                            else -> {
                                selectedTab = MainTab.Products
                                overlay = RetailOverlay.ProductDetail(productId)
                            }
                        }
                    },
                    onAddToBill = { productId ->
                        store.addScannedProductToCart(productId)
                        selectedTab = MainTab.Sell
                        overlay = null
                    }
                )
                RetailOverlay.BarcodeScanner -> BarcodeScannerPage(
                    store = store,
                    onBack = closeOverlay,
                    onKnownProduct = { productId ->
                        store.addScannedProductToCart(productId)
                        store.searchQuery = ""
                        selectedTab = MainTab.Sell
                        overlay = null
                    },
                    onUnknownBarcode = { barcode -> overlay = RetailOverlay.UnknownBarcodeSale(barcode) }
                )
                RetailOverlay.Payment -> PaymentPage(
                    store = store,
                    onBack = closeOverlay,
                    onComplete = { method, customerId ->
                        val sale = store.completeDemoSale(method, customerId)
                        if (sale != null) overlay = RetailOverlay.Receipt(sale.id)
                    }
                )
                RetailOverlay.Expense -> ExpensePage(
                    store = store,
                    onBack = closeOverlay,
                    onSaved = closeOverlay
                )
                is RetailOverlay.Return -> ReturnPage(
                    store = store,
                    initialBillId = page.billId,
                    onBack = closeOverlay,
                    onSaved = closeOverlay
                )
                is RetailOverlay.ProductDetail -> ProductDetailPage(
                    store = store,
                    productId = page.productId,
                    onBack = closeOverlay,
                    onEdit = { overlay = RetailOverlay.ProductEditor(page.productId) }
                )
                is RetailOverlay.ProductEditor -> ProductEditorPage(
                    store = store,
                    productId = page.productId,
                    onBack = closeOverlay,
                    onSaved = { saved ->
                        overlay = if (page.productId == null) null else RetailOverlay.ProductDetail(saved.id)
                        selectedTab = MainTab.Products
                    }
                )
                is RetailOverlay.CustomerDetail -> CustomerDetailPage(
                    store = store,
                    customerId = page.customerId,
                    onBack = closeOverlay,
                    onPaid = { billId -> store.markCreditBillPaid(billId) }
                )
                is RetailOverlay.StockReceive -> StockReceivePage(
                    store = store,
                    productId = page.productId,
                    onBack = closeOverlay,
                    onSaved = closeOverlay
                )
                is RetailOverlay.StockAdjust -> StockAdjustPage(
                    store = store,
                    productId = page.productId,
                    onBack = closeOverlay,
                    onSaved = closeOverlay
                )
                is RetailOverlay.Receipt -> ReceiptPage(
                    store = store,
                    billId = page.billId,
                    onBack = closeOverlay,
                    onReturn = { overlay = RetailOverlay.Return(page.billId) }
                )
            }
        }
    }
}
