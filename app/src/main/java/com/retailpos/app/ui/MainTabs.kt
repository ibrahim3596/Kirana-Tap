package com.retailpos.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import com.retailpos.app.share.ReportCsvExporter
import com.retailpos.app.share.ReportCsvKind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.retailpos.app.ui.theme.RetailSpacing
import kotlin.math.roundToLong

@Composable
fun HomeTab(
    store: RetailStoreContract,
    onSell: () -> Unit,
    onSettings: () -> Unit,
    onNavigate: (MainTab) -> Unit,
    onCustomer: (String) -> Unit,
    onReceipt: (String) -> Unit,
    onStockBarcode: () -> Unit,
    onStockLoose: () -> Unit,
    onPending: () -> Unit,
    onMySales: () -> Unit,
    onBestItems: () -> Unit
) {
    val todayBills = store.billsForPeriod("Today")
    val todayCostCoverage = store.knownCostCoveragePercent(todayBills)

    LazyColumn(
        modifier = Modifier.padding(horizontal = RetailSpacing.screenHorizontal).imePadding().testTag("home-scroll"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenTitle(
                store.shopName,
                "Your shop dashboard",
                trailing = { TextButton(onClick = onSettings) { Text("Profile") } }
            )
        }
        item {
            InfoBanner(
                if (store.isPrototypePreview) {
                    "Local-only preview · Demo activity is held in memory and cleared when the app closes. No live sync connection is active."
                } else {
                    "Saved locally on this phone · Billing, stock and Udhaar persist offline across restarts. Multi-device sync is not connected yet."
                },
                modifier = Modifier.testTag("home-local-only-status")
            )
        }
        item {
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TODAY'S SALES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(moneyPaise(store.todaySalesPaise()), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                        Text("${todayBills.size} bills completed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Known gross profit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(moneyPaise(store.todayProfitPaise()), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                        Text("${todayCostCoverage}% cost coverage", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (todayCostCoverage < 100) {
                    InfoBanner("Purchase cost is missing for some sold items. Known profit is incomplete.")
                }
                PrimaryAction("Make Bill", Modifier.fillMaxWidth(), onClick = onSell)
            }
        }
        item {
            SectionTitle("Add stock")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryAction("Stock Barcode Items", Modifier.fillMaxWidth(), onClick = onStockBarcode)
                PrimaryAction("Stock Loose Items", Modifier.fillMaxWidth(), onClick = onStockLoose)
            }
        }
        item {
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pending Items", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Products sold before their purchase cost and remaining stock were recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusTag(store.pendingProducts().size.toString(), if (store.pendingProducts().isNotEmpty()) TagTone.Warning else TagTone.Success)
                }
                SecondaryAction("Review pending items", Modifier.fillMaxWidth(), onClick = onPending)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Customers owe", moneyPaise(store.totalReceivablePaise()), "${store.customers.count { it.balancePaise > 0 }} credit accounts", Modifier.weight(1f))
                MetricCard("Low stock", store.lowStockProducts().size.toString(), "Need attention", Modifier.weight(1f), ColorToken.Warning)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("My Sales", Modifier.weight(1f).testTag("home-my-sales"), onClick = onMySales)
                SecondaryAction("Best Items", Modifier.weight(1f), onClick = onBestItems)
            }
        }
        item {
            SectionTitle("Low stock", "View all") { onNavigate(MainTab.Stock) }
            if (store.lowStockProducts().isEmpty()) EmptyPanel("Stock looks good", "No products are below their low-stock level.")
        }
        items(store.lowStockProducts().take(4), key = { it.id }) { product ->
            SurfaceCard {
                ItemRow(product.image, product.name, "${quantityLabel(product.stock)} ${product.unit} left", moneyPaise(product.sellingPricePaise)) {
                    onNavigate(MainTab.Stock)
                }
                StatusTag(if (product.stock <= 0) "Out of stock" else "Low stock", if (product.stock <= 0) TagTone.Danger else TagTone.Warning)
            }
        }
        item {
            SectionTitle("Recent bills", "My Sales", onAction = onMySales, actionTestTag = "home-recent-bills-my-sales")
            if (store.bills.isEmpty()) EmptyPanel("No bills yet", "Your completed sales will appear here.", "Make a Bill", onSell)
        }
        items(store.bills.take(3), key = { it.id }) { bill ->
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bill.number, fontWeight = FontWeight.SemiBold)
                        Text("${bill.dateLabel} · ${bill.timeLabel} · ${bill.method}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(moneyPaise(bill.totalPaise), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onReceipt(bill.id) }) { Text("Details") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun SellTab(
    store: RetailStoreContract,
    onScanBarcode: () -> Unit,
    onPayment: () -> Unit
) {
    var discountInput by remember { mutableStateOf("") }
    var productMode by remember { mutableStateOf("All") }
    var cartError by remember { mutableStateOf<String?>(null) }
    var discountError by remember { mutableStateOf<String?>(null) }
    var quantityDialogError by remember { mutableStateOf<String?>(null) }
    var showRecoveryPreview by remember { mutableStateOf(false) }
    var quantityEditorProductId by remember { mutableStateOf<String?>(null) }
    var quantityEditorValue by remember { mutableStateOf("") }
    val syncDiscountInputAfterCartChange = {
        if (discountInput.isNotBlank()) {
            val enteredPaise = discountInput.trim().toDoubleOrNull()?.let { (it * 100.0).roundToLong() }
            if (store.billDiscountPaise == 0L) {
                discountInput = ""
            } else if (enteredPaise == null || enteredPaise != store.billDiscountPaise) {
                discountInput = formatRupeesInput(store.billDiscountPaise)
            }
        }
        discountError = null
    }
    val billProducts = store.filteredProducts().filter { product ->
        when (productMode) {
            "Barcode" -> !product.isLoose
            "Loose" -> product.isLoose
            else -> true
        }
    }
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = RetailSpacing.screenHorizontal).testTag("sell-scroll"),
            verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)
        ) {
        item {
            ScreenTitle("Make Bill", "Scan barcode items or select loose goods")
            SearchField(store.searchQuery, { store.searchQuery = it }, "Search product, SKU or barcode")
            if (store.sellNotice != null) {
                SurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            store.sellNotice.orEmpty(),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { store.sellNotice = null }) { Text("Dismiss") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("Scan barcode", Modifier.weight(1f), onScanBarcode)
                SecondaryAction("Clear bill", Modifier.weight(1f)) {
                    store.clearCart()
                    discountInput = ""
                    cartError = null
                    discountError = null
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap)) {
                listOf("All", "Barcode Items", "Loose Items").forEach { option ->
                    val key = when (option) { "Barcode Items" -> "Barcode"; "Loose Items" -> "Loose"; else -> "All" }
                    if (productMode == key) Button(onClick = { productMode = key }) { Text(option) }
                    else OutlinedButton(onClick = { productMode = key }) { Text(option) }
                }
            }
        }
        item { SectionTitle(if (productMode == "Loose") "Loose Items" else if (productMode == "Barcode") "Barcode Items" else "Products", "${billProducts.size} items") }
        if (billProducts.isEmpty()) {
            item { EmptyPanel("No matching items", "Choose another item type or search term.") }
        }
        items(billProducts, key = { it.id }) { product ->
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                    ProductAvatar(product.image, size = 48)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(product.name, fontWeight = FontWeight.SemiBold)
                        Text("${quantityLabel(product.stock)} ${product.unit} available", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(moneyPaise(product.sellingPricePaise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            if (!store.addToCart(product.id)) {
                                cartError = "Only ${quantityLabel(product.stock)} ${product.unit} of ${product.name} is available."
                            } else cartError = null
                        },
                        enabled = product.stock > 0,
                        modifier = Modifier.testTag("sell-add-${product.id}")
                    ) { Text("Add") }
                }
                if (product.stock <= product.lowStockAt) {
                    StatusTag(if (product.stock <= 0) "Out of stock" else "Low stock", if (product.stock <= 0) TagTone.Danger else TagTone.Warning)
                }
            }
        }
        item {
            SectionTitle("Current bill", "${store.cart.size} lines")
            if (store.cart.isEmpty()) EmptyPanel(
                "Your bill is empty",
                "Add products above to start billing.",
                "Preview interrupted bill recovery"
            ) { showRecoveryPreview = true }
            if (cartError != null) Text(cartError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        items(store.cart.toList(), key = { "cart_${it.productId}" }) { line ->
            val product = store.product(line.productId)
            if (product != null) SurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)
                ) {
                    ProductAvatar(product.image, size = 42)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(product.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${moneyPaise(product.sellingPricePaise)} / ${product.unit}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (product.pendingSetup) StatusTag("Pending stock setup", TagTone.Warning)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(quantityLabel(line.quantity) + " " + product.unit, fontWeight = FontWeight.Bold)
                        Text(
                            moneyPaise((product.sellingPricePaise * line.quantity).roundToLong()),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        quantityEditorProductId = product.id
                        quantityEditorValue = quantityLabel(line.quantity)
                        quantityDialogError = null
                    }) { Text("Change quantity") }
                    TextButton(onClick = {
                        store.removeFromCart(product.id)
                        syncDiscountInputAfterCartChange()
                    }) { Text("Remove") }
                }
            }
        }
        if (store.cart.isNotEmpty()) {
            item {
                SurfaceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal", style = MaterialTheme.typography.bodyMedium)
                        Text(moneyPaise(store.cartSubtotalPaise()), style = MaterialTheme.typography.bodyMedium)
                    }
                    OutlinedTextField(
                        value = discountInput,
                        onValueChange = { value ->
                            discountInput = value
                            if (value.isBlank()) {
                                store.setBillDiscountPaise(0L)
                                discountError = null
                            } else {
                                val amount = value.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let { (it * 100.0).roundToLong() }
                                when {
                                    amount == null -> discountError = "Enter a valid non-negative discount amount."
                                    !store.setBillDiscountPaise(amount) -> discountError = "Bill discount cannot exceed the current subtotal."
                                    else -> discountError = null
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Bill discount (₹)") },
                        placeholder = { Text("0.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    if (store.billDiscountPaise > 0L) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Discount")
                            Text("−" + moneyPaise(store.billDiscountPaise), color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            moneyPaise(store.cartTotalPaise()),
                            modifier = Modifier.testTag("sell-summary-total"),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(RetailSpacing.cardGap))
                    if (discountError != null) Text(discountError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    MutedText("Product selling prices come from Product details. A bill discount applies to this bill only.")
                }
            }
        }
        if (store.isPrototypePreview) {
            item { InfoBanner("Prototype mode: adding items and completing a demo sale only changes temporary in-memory sample data.") }
        }
        item { Spacer(Modifier.height(14.dp)) }
        }
        val editingProduct = quantityEditorProductId?.let { store.product(it) }
        if (editingProduct != null) {
            AlertDialog(
                onDismissRequest = {
                    quantityEditorProductId = null
                    quantityDialogError = null
                },
                title = { Text("Change quantity") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(editingProduct.name, fontWeight = FontWeight.SemiBold)
                        if (editingProduct.unit == "kg" || editingProduct.unit == "L") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("0.25", "0.5", "1", "2").forEach { preset ->
                                    OutlinedButton(
                                        onClick = { quantityEditorValue = preset },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                    ) {
                                        Text("$preset${editingProduct.unit}", maxLines = 1)
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = quantityEditorValue,
                            onValueChange = { quantityEditorValue = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Quantity (${editingProduct.unit})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        MutedText(
                            if (editingProduct.pendingSetup) "Stock setup is pending; inventory is not deducted for this item yet."
                            else "Available: ${quantityLabel(editingProduct.stock)} ${editingProduct.unit}"
                        )
                        if (quantityDialogError != null) Text(quantityDialogError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val quantity = quantityEditorValue.toDoubleOrNull()
                        when {
                            quantity == null || quantity <= 0.0 ->
                                quantityDialogError = "Enter a quantity greater than zero."
                            editingProduct.unit == "pc" && quantity % 1.0 != 0.0 ->
                                quantityDialogError = "Piece quantities must be whole numbers."
                            !editingProduct.pendingSetup && quantity > editingProduct.stock ->
                                quantityDialogError = "Requested quantity exceeds available stock."
                            !store.setCartQuantity(editingProduct.id, quantity) ->
                                quantityDialogError = "Quantity could not be updated."
                            else -> {
                                quantityDialogError = null
                                quantityEditorProductId = null
                                syncDiscountInputAfterCartChange()
                            }
                        }
                    }) { Text("Save quantity") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        quantityEditorProductId = null
                        quantityDialogError = null
                    }) { Text("Cancel") }
                }
            )
        }
        if (showRecoveryPreview) {
            AlertDialog(
                onDismissRequest = { showRecoveryPreview = false },
                title = { Text("Interrupted bill recovery") },
                text = { Text("In the production app, an unpaid bill interrupted by an app close will be restored after checking current stock and saved prices. This is a preview only; no cart is stored or recovered in this build.") },
                confirmButton = { TextButton(onClick = { showRecoveryPreview = false }) { Text("Got it") } }
            )
        }
        if (store.cart.isNotEmpty()) {
            SurfaceCard(modifier = Modifier.padding(horizontal = RetailSpacing.screenHorizontal, vertical = 6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Amount due", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(moneyPaise(store.cartTotalPaise()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                PrimaryAction(
                    "Continue to payment · " + moneyPaise(store.cartTotalPaise()),
                    Modifier.fillMaxWidth().testTag("sell-checkout"),
                    enabled = store.cartTotalPaise() > 0L && discountError == null,
                    onClick = onPayment
                )
            }
        }
    }
}

@Composable
fun ProductsTab(
    store: RetailStoreContract,
    onNewProduct: () -> Unit,
    onCapture: () -> Unit,
    onProduct: (String) -> Unit,
    onEditProduct: (String) -> Unit
) {
    val context = LocalContext.current
    val globalCatalog = remember(context) { com.retailpos.app.data.GlobalCatalogRepository.getInstance(context) }
    var globalMatches by remember { mutableStateOf<List<com.retailpos.app.data.GlobalCatalogEntry>>(emptyList()) }
    LaunchedEffect(store.searchQuery) {
        val q = store.searchQuery.trim()
        globalMatches = if (q.length >= 2) {
            globalCatalog.search(q, limit = 15)
        } else {
            emptyList()
        }
    }
    LazyColumn(modifier = Modifier.padding(horizontal = RetailSpacing.screenHorizontal).imePadding(), verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
        item {
            ScreenTitle("Products", "Your shop catalogue", trailing = { TextButton(onClick = onNewProduct) { Text("＋ Add") } })
            SearchField(store.searchQuery, { store.searchQuery = it }, "Search product or barcode")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("Intelligent capture", Modifier.weight(1f), onCapture)
                SecondaryAction("Add manually", Modifier.weight(1f), onNewProduct)
            }
        }
        item { SectionTitle("All products", "${store.filteredProducts().size} products") }
        items(store.filteredProducts(), key = { it.id }) { product ->
            SurfaceCard {
                ItemRow(product.image, product.name, "${product.brand.ifBlank { "Unbranded" }} · ${product.unit}", moneyPaise(product.sellingPricePaise)) {
                    onProduct(product.id)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Stock: ${quantityLabel(product.stock)} ${product.unit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onProduct(product.id) }) { Text("Details") }
                        TextButton(onClick = { onEditProduct(product.id) }) { Text("Edit") }
                    }
                }
            }
        }
        if (globalMatches.isNotEmpty()) {
            item { SectionTitle("Global Kirana Catalog", "${globalMatches.size} matches · tap + Add") }
            items(globalMatches, key = { "gc_${it.id}" }) { entry ->
                val pricePaise = entry.sellingPricePaise ?: entry.mrpPaise ?: 0L
                SurfaceCard {
                    ItemRow(
                        "",
                        listOf(entry.productName, entry.packSize).filter { it.isNotBlank() }.joinToString(" · "),
                        "${entry.brand.ifBlank { entry.category }} · ${entry.billingUnit}",
                        if (pricePaise > 0L) moneyPaise(pricePaise) else "Set price"
                    ) {
                        store.saveProduct(
                            id = null,
                            name = entry.productName,
                            brand = entry.brand,
                            variant = entry.packSize,
                            barcode = entry.barcode,
                            sku = "",
                            mrpPaise = entry.mrpPaise,
                            unit = entry.billingUnit,
                            sellingPricePaise = pricePaise.coerceAtLeast(100L),
                            unitCostPaise = entry.estimatedPurchaseCostPaise ?: (pricePaise * 85L / 100L),
                            stock = 0.0,
                            lowStockAt = 5.0,
                            image = ""
                        )
                    }
                }
            }
        }
        item { InfoBanner("Change selling price from Product details. Saved prices apply to future bills; historical bills keep their original price.") }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun StockTab(
    store: RetailStoreContract,
    onReceive: (String) -> Unit,
    onAdjust: (String) -> Unit,
    onStockBarcode: () -> Unit,
    onStockLoose: () -> Unit,
    onEditProduct: (String) -> Unit
) {
    var stockType by remember { mutableStateOf("All") }
    var stockFilter by remember { mutableStateOf("All") }
    val visibleStock = store.filteredProducts().filter { product ->
        val typeMatches = when (stockType) {
            "Barcode" -> !product.isLoose
            "Loose" -> product.isLoose
            else -> true
        }
        val statusMatches = when (stockFilter) {
            "Low" -> product.stock > 0 && product.stock <= product.lowStockAt
            "Out" -> product.stock <= 0
            else -> true
        }
        typeMatches && statusMatches
    }
    LazyColumn(modifier = Modifier.padding(horizontal = RetailSpacing.screenHorizontal).imePadding().testTag("stock-scroll"), verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
        item {
            ScreenTitle("Stock", "Barcode items and loose items")
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Low stock", store.lowStockProducts().size.toString(), "Below threshold", Modifier.weight(1f), ColorToken.Warning)
                MetricCard("Out of stock", store.products.count { !it.archived && !it.pendingSetup && it.stock <= 0 }.toString(), "Unavailable", Modifier.weight(1f), MaterialTheme.colorScheme.error)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryAction("Stock Barcode Items", Modifier.weight(1f), onClick = onStockBarcode)
                PrimaryAction("Stock Loose Items", Modifier.weight(1f), onClick = onStockLoose)
            }
            SearchField(store.searchQuery, { store.searchQuery = it }, "Search stock items")
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap)) {
                listOf("All", "Barcode", "Loose").forEach { option ->
                    if (stockType == option) Button(onClick = { stockType = option }) { Text(option) }
                    else OutlinedButton(onClick = { stockType = option }) { Text(option) }
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap)) {
                listOf("All", "Low", "Out").forEach { option ->
                    if (stockFilter == option) Button(onClick = { stockFilter = option }) { Text(option) }
                    else OutlinedButton(onClick = { stockFilter = option }) { Text(option) }
                }
            }
        }
        item { SectionTitle("Stock on hand", "${visibleStock.size} items") }
        if (visibleStock.isEmpty()) item { EmptyPanel("No matching stock", "Try another search or filter, or add a new item.") }
        items(visibleStock, key = { it.id }) { product ->
            SurfaceCard {
                ItemRow(product.image, product.name, "${quantityLabel(product.stock)} ${product.unit} · cost ${moneyPaise(product.unitCostPaise)} / ${product.unit}", moneyPaise(product.sellingPricePaise)) {
                    onEditProduct(product.id)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction("Receive", Modifier.weight(1f)) { onReceive(product.id) }
                    SecondaryAction("Adjust", Modifier.weight(1f)) { onAdjust(product.id) }
                }
            }
        }
        item { SectionTitle("Recent stock activity") }
        items(store.movements.take(8), key = { it.id }) { movement ->
            SurfaceCard {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(movement.productName, fontWeight = FontWeight.SemiBold)
                        Text("${movement.description} · ${movement.timeLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text((if (movement.quantity > 0) "+" else "") + quantityLabel(movement.quantity), fontWeight = FontWeight.Bold)
                }
            }
        }
        item { InfoBanner("Stock purchase entry records total batch cost and quantity, then calculates an average unit cost. Supplier invoices are not part of this flow.") }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun CustomersTab(
    store: RetailStoreContract,
    onCustomer: (String) -> Unit,
    onAddCustomer: () -> Unit
) {
    LazyColumn(modifier = Modifier.padding(horizontal = RetailSpacing.screenHorizontal).imePadding(), verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
        item {
            ScreenTitle("Customers", "Udhaar and collections", trailing = { TextButton(onClick = onAddCustomer) { Text("＋ Add") } })
            MetricCard("Total Udhaar", moneyPaise(store.totalReceivablePaise()), "Outstanding customer balance", Modifier.fillMaxWidth())
            SearchField(store.searchQuery, { store.searchQuery = it }, "Search by customer name or phone")
        }
        item { SectionTitle("Customer accounts", "${store.customers.size} customers") }
        items(store.customers.filter {
            val q = store.searchQuery.trim()
            q.isBlank() || it.name.contains(q, true) || it.phone.contains(q)
        }, key = { it.id }) { customer ->
            SurfaceCard {
                ItemRow("👤", customer.name, customer.phone, moneyPaise(customer.balancePaise)) { onCustomer(customer.id) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    StatusTag(if (customer.balancePaise > 0) "Payment pending" else "Settled", if (customer.balancePaise > 0) TagTone.Warning else TagTone.Success)
                    TextButton(onClick = { onCustomer(customer.id) }) { Text("Open account") }
                }
            }
        }
        item { InfoBanner("Balances are derived from customer credit sales, collections and returns. WhatsApp reminders require your review before sending.") }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun ReportsTab(
    store: RetailStoreContract,
    onReceipt: (String) -> Unit,
    onExpense: () -> Unit,
    onCustomer: (String) -> Unit,
    onPaid: (String) -> Unit,
    onBestItems: () -> Unit
) {
    var reportRange by remember { mutableStateOf("Today") }
    var reminderCustomer by remember { mutableStateOf<DemoCustomer?>(null) }
    val periodBills = store.billsForPeriod(reportRange)
    val periodExpenses = store.expensesForPeriod(reportRange)
    val periodSales = store.netSalesPaise(periodBills)
    val periodProfit = store.grossProfitPaise(periodBills)
    val costCoverage = store.knownCostCoveragePercent(periodBills)
    val periodExpenseTotal = periodExpenses.sumOf { it.amountPaise }
    val periodCollections = store.collectionsReceivedPaise(reportRange)
    val operatingResult = periodProfit - periodExpenseTotal
    val periodIds = periodBills.map { it.id }.toSet()
    val returnedUnits = store.returns.filter { it.billId in periodIds }.sumOf { it.quantity }
    val returnedValue = store.returnedRefundPaise(periodBills)
    val cashTotal = store.paymentTotalPaise(periodBills, "Cash")
    val upiTotal = store.paymentTotalPaise(periodBills, "UPI")
    val udhaarTotal = store.paymentTotalPaise(periodBills, "Udhaar")
    val netItemsSold = (periodBills.sumOf { it.itemCount } - returnedUnits).coerceAtLeast(0.0)
    LazyColumn(modifier = Modifier.padding(horizontal = RetailSpacing.screenHorizontal).imePadding().testTag("reports-scroll"), verticalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
        item {
            ScreenTitle("My Sales", "Track sales, credit and profit", trailing = { TextButton(onClick = onExpense) { Text("＋ Expense") } })
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(RetailSpacing.chipGap)) {
                listOf("Today", "Week", "All time").forEach { range ->
                    if (reportRange == range) Button(onClick = { reportRange = range }) { Text(range) }
                    else OutlinedButton(onClick = { reportRange = range }) { Text(range) }
                }
            }
            SecondaryAction("View Best Items", Modifier.fillMaxWidth(), onClick = onBestItems)
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("${reportRange} sales", moneyPaise(periodSales), "${periodBills.size} bills", Modifier.weight(1f))
                MetricCard("Known gross profit", moneyPaise(periodProfit), "${costCoverage}% of lines have cost", Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Udhaar", moneyPaise(store.totalReceivablePaise()), "Customers still owe", Modifier.weight(1f))
                MetricCard("Collected", moneyPaise(periodCollections), "Payments received · ${reportRange}", Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Expenses", moneyPaise(periodExpenseTotal), "${periodExpenses.size} entries", Modifier.weight(1f), ColorToken.Warning)
                MetricCard("Bills", periodBills.size.toString(), reportRange, Modifier.weight(1f))
            }
            SurfaceCard {
                Text("Payment mix · ${reportRange}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ItemRow("₹", "Cash", "Cash sales after refunds", moneyPaise(cashTotal))
                ItemRow("↗", "UPI", "UPI sales after refunds", moneyPaise(upiTotal))
                ItemRow("📒", "Udhaar", "Credit sales after adjustments", moneyPaise(udhaarTotal))
            }
        }
        item {
            SurfaceCard {
                Text("Sales by day", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val salesByDay = periodBills.groupBy { it.dateLabel }.map { (day, dayBills) ->
                    day to store.netSalesPaise(dayBills)
                }
                if (salesByDay.isEmpty()) {
                    Text("No sales in this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val maxSales = (salesByDay.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
                    Row(
                        modifier = Modifier.fillMaxWidth().height(142.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        salesByDay.forEach { (day, amount) ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(moneyPaise(amount), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxWidth(0.62f)
                                        .height((12f + amount.toFloat() / maxSales.toFloat() * 66f).dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.78f))
                                )
                                Text(day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                MutedText("Calculated from completed bills in the selected period.")
            }
        }
                item {
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Known operating result", moneyPaise(operatingResult), "Known gross profit less expenses", Modifier.weight(1f), if (operatingResult >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                MetricCard("Cost coverage", "${costCoverage}%", "Sale lines with purchase cost recorded", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap)) {
                MetricCard("Returns", moneyPaise(returnedValue), "${quantityLabel(returnedUnits)} units", Modifier.weight(1f), MaterialTheme.colorScheme.error)
                MetricCard("Net items", quantityLabel(netItemsSold), "After returns", Modifier.weight(1f))
            }
            if (costCoverage < 100) {
                InfoBanner("Purchase cost is missing for some sold items. Known gross profit excludes those lines and is not the shop's complete profit.")
            }
        }
        item {
            SectionTitle("Best-selling items")
            SurfaceCard {
                val best = store.bestSellerDetails(periodBills).take(5)
                if (best.isEmpty()) EmptyPanel("No sales yet", "Best sellers will appear after your first sale.")
                best.forEachIndexed { index, item ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(RetailSpacing.cardGap), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        ProductAvatar(item.product.image, size = 38)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.product.name, fontWeight = FontWeight.SemiBold)
                            Text("${quantityLabel(item.quantity)} sold · ${moneyPaise(item.revenuePaise)} revenue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Known profit ${moneyPaise(item.profitPaise)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }
        item { SectionTitle("Recent bills") }
        if (periodBills.isEmpty()) {
            item { EmptyPanel("No bills in this period", "Sales completed in this date range will appear here.") }
        }
        items(periodBills.take(12), key = { it.id }) { bill ->
            val customer = bill.customerId?.let { store.customer(it) }
            SurfaceCard {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bill.number, fontWeight = FontWeight.SemiBold)
                        Text("${bill.dateLabel} · ${bill.timeLabel} · ${bill.method}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Known profit ${moneyPaise(store.grossProfitPaise(listOf(bill)))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                        if (bill.method == "Udhaar" && customer != null) {
                            Text("${customer.name} · ${customer.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusTag(if (bill.id in store.paidCreditBillIds) "Paid" else "Credit pending", if (bill.id in store.paidCreditBillIds) TagTone.Success else TagTone.Warning)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(moneyPaise(bill.totalPaise), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onReceipt(bill.id) }) { Text("View bill") }
                    }
                }
                if (bill.method == "Udhaar" && customer != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryAction("Account", Modifier.weight(1f)) { onCustomer(customer.id) }
                        SecondaryAction("WhatsApp", Modifier.weight(1f)) { reminderCustomer = customer }
                    }
                    if (bill.id !in store.paidCreditBillIds) {
                        SecondaryAction("Paid", Modifier.fillMaxWidth()) { onPaid(bill.id) }
                    }
                }
            }
        }
        item {
            SectionTitle("Expenses")
            if (periodExpenses.isEmpty()) EmptyPanel("No expenses", "Record shop expenses to view operating performance.", "Add expense", onExpense)
        }
        items(periodExpenses.take(5), key = { it.id }) { expense ->
            SurfaceCard {
                ItemRow("₹", expense.title, "${expense.category} · ${expense.paymentMethod} · ${expense.timeLabel}", moneyPaise(expense.amountPaise))
            }
        }
        item { InfoBanner("Demo figures only. Real profit will use sale-time cost snapshots. Missing historical cost will be shown as unknown, never zero.") }
        item {
            val context = LocalContext.current
            var pendingCsv by remember { mutableStateOf<String?>(null) }
            var exportNotice by remember { mutableStateOf<String?>(null) }
            val saveCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                val content = pendingCsv
                if (uri != null && content != null) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        } ?: error("Could not open destination file")
                    }.onSuccess {
                        exportNotice = "CSV exported successfully."
                    }.onFailure { err ->
                        exportNotice = err.message ?: "Failed to save CSV."
                    }
                }
                pendingCsv = null
            }

            SurfaceCard {
                SectionTitle("Export CSV reports")
                Text(
                    "Save or share Sales Register, Stock Valuation, and Udhaar Ledger in CSV format for Tally or CA review.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction("Sales CSV", Modifier.weight(1f)) {
                        val csv = ReportCsvExporter.salesRegisterCsv(periodBills, store::customer)
                        pendingCsv = csv
                        saveCsvLauncher.launch(ReportCsvKind.SALES.defaultFileName)
                    }
                    SecondaryAction("Stock CSV", Modifier.weight(1f)) {
                        val csv = ReportCsvExporter.stockValuationCsv(store.products)
                        pendingCsv = csv
                        saveCsvLauncher.launch(ReportCsvKind.STOCK.defaultFileName)
                    }
                    SecondaryAction("Udhaar CSV", Modifier.weight(1f)) {
                        val csv = ReportCsvExporter.udhaarLedgerCsv(store.customers)
                        pendingCsv = csv
                        saveCsvLauncher.launch(ReportCsvKind.UDHAAR.defaultFileName)
                    }
                }
                SecondaryAction("Share sales summary CSV", Modifier.fillMaxWidth()) {
                    val csv = ReportCsvExporter.salesRegisterCsv(periodBills, store::customer)
                    if (!ReportCsvExporter.shareCsvText(context, "RetailPOS Sales Register", csv)) {
                        exportNotice = "No sharing app is available on this device."
                    }
                }
                if (exportNotice != null) {
                    Text(exportNotice.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
    reminderCustomer?.let { customer ->
        AlertDialog(
            onDismissRequest = { reminderCustomer = null },
            title = { Text("WhatsApp reminder preview") },
            text = { Text("Hi ${customer.name}, your current outstanding shop balance is ${moneyPaise(customer.balancePaise)}. Please let us know when you can settle it.\n\nNo WhatsApp message has been sent from this prototype.") },
            confirmButton = { TextButton(onClick = { reminderCustomer = null }) { Text("Close") } }
        )
    }
}

private object ColorToken {
    val Warning = androidx.compose.ui.graphics.Color(0xFFB54708)
}

@Composable
private fun QuickAction(label: String, symbol: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(symbol, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}
