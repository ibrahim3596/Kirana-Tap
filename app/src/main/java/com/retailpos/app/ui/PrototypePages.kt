package com.retailpos.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp

@Composable
private fun OverlayFrame(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹ Back") }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    numeric: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
            singleLine = true,
            shape = RoundedCornerShape(13.dp),
            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text)
        )
    }
}

private fun rupeesToPaise(value: String): Long? =
    value.trim().replace(",", "").toDoubleOrNull()?.takeIf { it >= 0.0 }?.let { (it * 100.0).toLong() }

@Composable
fun SettingsPage(store: RetailMockStore, onBack: () -> Unit, onShopProfile: () -> Unit) {
    var notice by remember { mutableStateOf<String?>(null) }
    var receiptHeader by remember { mutableStateOf(store.receiptHeader) }
    var receiptFooter by remember { mutableStateOf(store.receiptFooter) }
    OverlayFrame("Settings", "Owner and shop preferences", onBack) {
        SurfaceCard {
            Text(store.shopName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Single-owner shop profile", color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryAction("Edit shop profile", Modifier.fillMaxWidth(), onClick = onShopProfile)
        }
        SurfaceCard {
            SectionTitle("Receipt")
            Text("Shop name: ${store.shopName}")
            FormField("Receipt header (optional)", receiptHeader, { receiptHeader = it }, "Store contact or short note")
            FormField("Receipt footer", receiptFooter, { receiptFooter = it }, "Thank you for shopping with us!")
            PrimaryAction("Save receipt preferences", Modifier.fillMaxWidth()) {
                store.receiptHeader = receiptHeader.trim()
                store.receiptFooter = receiptFooter.trim()
                notice = "Receipt preferences updated in temporary preview data."
            }
        }
        SurfaceCard {
            SectionTitle("App lock")
            Text("Owner-only access", fontWeight = FontWeight.SemiBold)
            Text("A secure local owner lock will be connected during the data/security stage.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SecondaryAction("Configure app lock (preview)", Modifier.fillMaxWidth()) { notice = "Owner app lock is a planned production feature. No PIN has been saved in this UI prototype." }
        }
        SurfaceCard {
            SectionTitle("Backup and restore")
            Text("Encrypted local backup", fontWeight = FontWeight.SemiBold)
            Text("Backup and restore will be implemented after the UI is frozen. No data is uploaded in this preview.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("Create backup", Modifier.weight(1f)) { notice = "Demo only: no backup file has been created." }
                SecondaryAction("Restore", Modifier.weight(1f)) { notice = "Demo only: no file was selected and no data was changed." }
            }
        }
        SurfaceCard {
            SectionTitle("Help and privacy")
            Text("The first release is designed for one shop owner and local data on this device.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("Help", Modifier.weight(1f)) { notice = "Help preview: product setup, billing, stock, customer balances and returns." }
                SecondaryAction("Privacy", Modifier.weight(1f)) { notice = "Privacy preview: no staff accounts or automatic cloud sync are included in the first release." }
            }
        }
        SurfaceCard {
            SectionTitle("About")
            Text("RetailPOS · V3 UI prototype")
            Text("This build uses temporary in-memory sample data.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (notice != null) AlertDialog(
            onDismissRequest = { notice = null },
            title = { Text("Preview only") },
            text = { Text(notice.orEmpty()) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }
        )
    }
}

@Composable
fun ShopSetupPage(store: RetailMockStore, onBack: () -> Unit) {
    var name by remember { mutableStateOf(store.shopName) }
    var phone by remember { mutableStateOf(store.shopPhone) }
    var error by remember { mutableStateOf<String?>(null) }
    OverlayFrame("Shop profile", "The name shown on your app and receipts", onBack) {
        SurfaceCard {
            Text("Your shop identity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FormField("Shop name", name, { name = it }, "e.g. Ramesh Kirana Store")
            FormField("Phone number (optional)", phone, { phone = it }, "Shop contact")
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Save shop profile", Modifier.fillMaxWidth()) {
                if (name.isBlank()) error = "Enter a shop name."
                else {
                    store.shopName = name.trim()
                    store.shopPhone = phone.trim()
                    store.setupComplete = true
                    onBack()
                }
            }
        }
        InfoBanner("This is a local UI preview. Shop profile changes are temporary until the data layer is implemented.")
    }
}

@Composable
fun ProductEditorPage(
    store: RetailMockStore,
    productId: String?,
    onBack: () -> Unit,
    onSaved: (DemoProduct) -> Unit
) {
    val original = remember(productId) { productId?.let { store.product(it) } }
    var name by remember { mutableStateOf(original?.name.orEmpty()) }
    var brand by remember { mutableStateOf(original?.brand.orEmpty()) }
    var barcode by remember { mutableStateOf(original?.barcode.orEmpty()) }
    var sku by remember { mutableStateOf(original?.sku.orEmpty()) }
    var mrp by remember { mutableStateOf(original?.mrpPaise?.let { "%.2f".format(it / 100.0) }.orEmpty()) }
    var unit by remember { mutableStateOf(original?.unit ?: "pc") }
    var selling by remember { mutableStateOf(original?.sellingPricePaise?.let { "%.2f".format(it / 100.0) }.orEmpty()) }
    var cost by remember { mutableStateOf(original?.unitCostPaise?.let { "%.2f".format(it / 100.0) }.orEmpty()) }
    var stock by remember { mutableStateOf(original?.stock?.let { quantityLabel(it) } ?: "0") }
    var low by remember { mutableStateOf(original?.lowStockAt?.let { quantityLabel(it) } ?: "5") }
    var error by remember { mutableStateOf<String?>(null) }
    var showArchiveDialog by remember { mutableStateOf(false) }

    OverlayFrame(if (original == null) "Add product" else "Product details", "Selling price is managed here, not in checkout", onBack) {
        SurfaceCard {
            Text("Product information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FormField("Product name", name, { name = it }, "e.g. Toor Dal")
            FormField("Brand (optional)", brand, { brand = it }, "Brand or local")
            FormField("SKU (optional)", sku, { sku = it }, "Your shop product code")
            FormField("Barcode (optional)", barcode, { barcode = it }, "Scan or type barcode")
            Text("Selling unit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("pc", "kg", "g", "L", "ml").forEach { option ->
                    if (unit == option) Button(onClick = { unit = option }) { Text(option) }
                    else OutlinedButton(onClick = { unit = option }) { Text(option) }
                }
            }
        }
        SurfaceCard {
            Text("Prices and stock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FormField("Selling price (₹ / ${unit})", selling, { selling = it }, "0.00", numeric = true)
            FormField("MRP (optional ₹)", mrp, { mrp = it }, "Leave blank if not applicable", numeric = true)
            FormField("Purchase / unit cost (₹ / ${unit})", cost, { cost = it }, "0.00", numeric = true)
            FormField("Current stock (${unit})", stock, { stock = it }, "0", numeric = true)
            FormField("Low-stock alert at (${unit})", low, { low = it }, "5", numeric = true)
            if (original != null) SecondaryAction("Archive product", Modifier.fillMaxWidth()) { showArchiveDialog = true }
        }
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        PrimaryAction("Save product", Modifier.fillMaxWidth()) {
            val sellingPaise = rupeesToPaise(selling)
            val costPaise = rupeesToPaise(cost)
            val mrpPaise = if (mrp.isBlank()) null else rupeesToPaise(mrp)
            val stockValue = stock.toDoubleOrNull()
            val lowValue = low.toDoubleOrNull()
            if (name.isBlank()) error = "Product name is required."
            else if (sellingPaise == null || costPaise == null || (mrp.isNotBlank() && mrpPaise == null) || stockValue == null || lowValue == null || stockValue < 0 || lowValue < 0) {
                error = "Enter valid non-negative prices and quantities."
            } else {
                val result = store.saveProduct(productId, name, brand, barcode, unit, sellingPaise, costPaise, stockValue, lowValue, original?.image ?: "📦", sku, mrpPaise)
                if (result == null) error = "Product could not be saved. The barcode may already belong to another product."
                else onSaved(result)
            }
        }
        InfoBanner("Demo only: edits affect temporary sample data. Old bills keep their saved sale price and cost snapshot.")
        if (showArchiveDialog && original != null) {
            AlertDialog(
                onDismissRequest = { showArchiveDialog = false },
                title = { Text("Archive product?") },
                text = { Text(original.name + " will be hidden from the active product list. Existing bills remain unchanged.") },
                confirmButton = {
                    TextButton(onClick = {
                        store.archiveProduct(original.id)
                        showArchiveDialog = false
                        onBack()
                    }) { Text("Archive") }
                },
                dismissButton = { TextButton(onClick = { showArchiveDialog = false }) { Text("Cancel") } }
            )
        }
    }
}


@Composable
fun BarcodeScannerPage(
    store: RetailMockStore,
    onBack: () -> Unit,
    onKnownProduct: (String) -> Unit,
    onUnknownBarcode: (String) -> Unit
) {
    var barcode by remember { mutableStateOf("8901058001234") }
    var error by remember { mutableStateOf<String?>(null) }
    OverlayFrame("Scan barcode", "Scanner preview · simulated in this UI stage", onBack) {
        SurfaceCard {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(220.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("▥", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Barcode camera preview", fontWeight = FontWeight.Bold)
                    Text("Place a product barcode inside the frame.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            FormField("Test barcode value", barcode, { barcode = it }, "Enter or simulate barcode")
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Resolve barcode", Modifier.fillMaxWidth()) {
                val match = store.products.firstOrNull { it.barcode.isNotBlank() && it.barcode == barcode.trim() }
                if (match != null) onKnownProduct(match.id)
                else if (barcode.isBlank()) error = "Scan or enter a barcode first."
                else onUnknownBarcode(barcode.trim())
            }
        }
        SectionTitle("Try sample scans")
        store.products.filter { it.barcode.isNotBlank() }.take(4).forEach { product ->
            SurfaceCard {
                ItemRow(product.image, product.name, product.barcode, moneyPaise(product.sellingPricePaise)) {
                    barcode = product.barcode
                    error = null
                }
            }
        }
        SecondaryAction("Simulate an unknown barcode", Modifier.fillMaxWidth()) {
            barcode = "8900000000000"
            onUnknownBarcode(barcode)
        }
        InfoBanner("A known barcode adds the existing product. An unknown barcode opens reviewable product capture; arbitrary QR/payment payloads are not treated as products.")
    }
}

@Composable
fun CaptureReviewPage(
    store: RetailMockStore,
    initialBarcode: String?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onAddToBill: (String) -> Unit
) {
    var scenario by remember(initialBarcode) { mutableStateOf(if (initialBarcode.isNullOrBlank()) "Unknown barcode" else "Scanned barcode") }
    var name by remember { mutableStateOf("Chocolate Cream Biscuits") }
    var brand by remember { mutableStateOf("Sunfeast") }
    var pack by remember { mutableStateOf("120 g") }
    var barcode by remember(initialBarcode) { mutableStateOf(initialBarcode ?: "8900000000000") }
    var unit by remember { mutableStateOf("pc") }
    var openingStock by remember { mutableStateOf("0") }
    var selling by remember { mutableStateOf("30") }
    var cost by remember { mutableStateOf("22") }
    var confidence by remember { mutableStateOf("Medium confidence · review required") }
    var notice by remember { mutableStateOf<String?>(null) }

    OverlayFrame("Product capture", "Camera and recognition are simulated in this UI stage", onBack) {
        SurfaceCard {
            Text("Capture a product pack", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(150.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("▧", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Camera preview placeholder", fontWeight = FontWeight.SemiBold)
                    Text("A real camera feed will be connected after UI sign-off.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Try a sample result", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Known", "Unknown barcode", "Low confidence").forEach { item ->
                    if (scenario == item) Button(onClick = { scenario = item }) { Text(item) }
                    else OutlinedButton(onClick = { scenario = item }) { Text(item) }
                }
            }
            LaunchedEffect(scenario, initialBarcode) {
                when (scenario) {
                    "Known" -> { name = "Maggi 2-Minute Noodles"; brand = "Maggi"; barcode = "8901058001234"; pack = "70 g"; confidence = "Exact local barcode match" }
                    "Scanned barcode" -> { name = "New product"; brand = ""; barcode = initialBarcode.orEmpty(); pack = ""; confidence = "Unknown local barcode · complete the product details" }
                    "Low confidence" -> { name = "Possible product name"; brand = "Brand unclear"; barcode = ""; pack = "Pack size unclear"; confidence = "Low confidence · manual correction needed" }
                    else -> { name = "Chocolate Cream Biscuits"; brand = "Sunfeast"; barcode = "8900000000000"; pack = "120 g"; confidence = "Unknown barcode · review required" }
                }
            }
            StatusTag(confidence, if (scenario == "Known") TagTone.Success else TagTone.Warning)
        }
        SurfaceCard {
            Text("Review suggested details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FormField("Product name", name, { name = it })
            FormField("Brand", brand, { brand = it })
            FormField("Pack / variant", pack, { pack = it })
            FormField("Barcode", barcode, { barcode = it }, "Optional")
            Text("Selling unit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("pc", "kg", "g", "L", "ml").forEach { option ->
                    if (unit == option) Button(onClick = { unit = option }) { Text(option) }
                    else OutlinedButton(onClick = { unit = option }) { Text(option) }
                }
            }
            FormField("Opening stock (${unit})", openingStock, { openingStock = it }, "Enter counted quantity", numeric = true)
            FormField("Selling price (₹)", selling, { selling = it }, numeric = true)
            FormField("Purchase cost (₹)", cost, { cost = it }, numeric = true)
            InfoBanner("Recognition never sets selling price, purchase cost or stock automatically. Check every field before saving.")
        }
        PrimaryAction("Save product", Modifier.fillMaxWidth()) {
            val existing = store.products.firstOrNull { barcode.isNotBlank() && it.barcode == barcode }
            if (existing != null) {
                notice = "This barcode already matches ${existing.name}. Open the existing product instead of creating a duplicate."
            } else {
                val stockValue = openingStock.toDoubleOrNull()
                val sellingValue = rupeesToPaise(selling)
                val costValue = rupeesToPaise(cost)
                val result = if (stockValue != null && stockValue >= 0 && sellingValue != null && costValue != null) {
                    store.saveProduct(null, name, brand, barcode, unit, sellingValue, costValue, stockValue, 5.0, "📦")
                } else null
                if (result == null) notice = "Enter valid stock, selling price and purchase cost."
                else onSaved(result.id)
            }
        }
        SecondaryAction("Save and add to current bill (demo)", Modifier.fillMaxWidth()) {
            val stockValue = openingStock.toDoubleOrNull()
            val sellingValue = rupeesToPaise(selling)
            val costValue = rupeesToPaise(cost)
            val saved = if (stockValue != null && stockValue >= 1 && sellingValue != null && costValue != null) {
                store.saveProduct(null, name, brand, barcode, unit, sellingValue, costValue, stockValue, 5.0, "📦")
            } else null
            if (saved == null) notice = "Enter valid prices and at least one unit of opening stock to add this product to the bill."
            else onAddToBill(saved.id)
        }
        if (notice != null) AlertDialog(
            onDismissRequest = { notice = null },
            title = { Text("Review needed") },
            text = { Text(notice.orEmpty()) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }
        )
    }
}

@Composable
fun PaymentPage(
    store: RetailMockStore,
    onBack: () -> Unit,
    onComplete: (String, String?) -> Unit
) {
    var method by remember { mutableStateOf("Cash") }
    var customerId by remember { mutableStateOf<String?>(null) }
    var cashReceived by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    val total = store.cartTotalPaise()
    val receivedPaise = rupeesToPaise(cashReceived) ?: total

    OverlayFrame("Collect payment", "Choose how the customer is paying", onBack) {
        SurfaceCard {
            Text("Bill total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(moneyPaise(total), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("${store.cart.size} different product lines", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SurfaceCard {
            Text("Payment method", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            listOf("Cash", "UPI", "Udhaar").forEach { choice ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { method = choice }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = method == choice, onClick = { method = choice })
                    Column {
                        Text(choice, fontWeight = FontWeight.SemiBold)
                        Text(
                            when (choice) {
                                "Cash" -> "Record cash collected and change"
                                "UPI" -> "Preview the handoff; no payment is sent"
                                else -> "Add this bill to a customer's balance"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (method == "Cash") {
            SurfaceCard {
                FormField("Cash received (₹)", cashReceived, { cashReceived = it }, "Amount received", numeric = true)
                Text("Change due: ${moneyPaise((receivedPaise - total).coerceAtLeast(0L))}", fontWeight = FontWeight.Bold)
                if (receivedPaise < total) Text("Amount received is less than the bill total.", color = MaterialTheme.colorScheme.error)
            }
        }
        if (method == "Udhaar") {
            SurfaceCard {
                Text("Choose customer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                store.customers.forEach { customer ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { customerId = customer.id }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = customerId == customer.id, onClick = { customerId = customer.id })
                        Column {
                            Text(customer.name, fontWeight = FontWeight.SemiBold)
                            Text("Current due ${moneyPaise(customer.balancePaise)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (method == "UPI") InfoBanner("Prototype only: this preview does not open a UPI app, send a payment request or confirm money received.")
        InfoBanner("Demo checkout only. No real payment or permanent sale record will be created.")
        PrimaryAction("Complete demo sale", Modifier.fillMaxWidth(), enabled = total > 0L && (method != "Udhaar" || customerId != null) && (method != "Cash" || receivedPaise >= total)) {
            onComplete(method, customerId)
        }
        if (notice != null) Text(notice.orEmpty(), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun ReceiptPage(store: RetailMockStore, billId: String, onBack: () -> Unit, onReturn: () -> Unit) {
    val bill = store.bill(billId)
    var notice by remember { mutableStateOf<String?>(null) }
    OverlayFrame("Receipt", "Sale details · demo record", onBack) {
        if (bill == null) {
            EmptyPanel("Receipt not found", "This sample receipt is no longer available.")
        } else {
            SurfaceCard {
                Text(store.shopName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (store.shopPhone.isNotBlank()) Text(store.shopPhone, style = MaterialTheme.typography.bodySmall)
                if (store.receiptHeader.isNotBlank()) Text(store.receiptHeader, style = MaterialTheme.typography.bodySmall)
                Text("RECEIPT · ${bill.number}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${bill.dateLabel} · ${bill.timeLabel}")
                Spacer(Modifier.height(8.dp))
                bill.lines.forEach { line ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(line.name, fontWeight = FontWeight.SemiBold)
                            Text("${quantityLabel(line.quantity)} ${line.unit} × ${moneyPaise(line.unitPricePaise)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(moneyPaise((line.unitPricePaise * line.quantity).toLong()), fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (bill.discountPaise > 0L) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bill discount")
                        Text("−" + moneyPaise(bill.discountPaise), color = MaterialTheme.colorScheme.tertiary)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(moneyPaise(bill.totalPaise), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Text("Payment: ${bill.method}")
                Text("Gross profit (sample): ${moneyPaise(bill.profitPaise)}", color = MaterialTheme.colorScheme.tertiary)
                if (store.receiptFooter.isNotBlank()) Text(store.receiptFooter, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PrimaryAction("Share receipt (preview)", Modifier.fillMaxWidth()) { notice = "Receipt sharing is not connected in the UI prototype. No message was sent." }
            SecondaryAction("Start return", Modifier.fillMaxWidth(), onReturn)
            InfoBanner("This is a temporary demo receipt, not a saved financial record.")
        }
        if (notice != null) AlertDialog(
            onDismissRequest = { notice = null },
            title = { Text("Preview only") },
            text = { Text(notice.orEmpty()) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }
        )
    }
}

@Composable
fun CustomerDetailPage(store: RetailMockStore, customerId: String, onBack: () -> Unit) {
    val isNew = customerId == "new"
    val customer = store.customer(customerId)
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var payment by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }

    OverlayFrame(if (isNew) "Add customer" else customer?.name ?: "Customer account", "Udhaar ledger and collections", onBack) {
        if (isNew) {
            SurfaceCard {
                FormField("Customer name", name, { name = it }, "Full name")
                FormField("Phone number", phone, { phone = it }, "10-digit phone")
                PrimaryAction("Save customer", Modifier.fillMaxWidth()) {
                    val saved = store.saveCustomer(name, phone)
                    if (saved == null) notice = "Enter the customer's name and phone number."
                    else onBack()
                }
            }
        } else if (customer != null) {
            SurfaceCard {
                Text(customer.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(customer.phone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Outstanding balance", style = MaterialTheme.typography.labelLarge)
                Text(moneyPaise(customer.balancePaise), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            SurfaceCard {
                Text("Record a collection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FormField("Amount received (₹)", payment, { payment = it }, "0.00", numeric = true)
                PrimaryAction("Record demo payment", Modifier.fillMaxWidth(), enabled = customer.balancePaise > 0) {
                    val amount = rupeesToPaise(payment)
                    if (amount == null || amount <= 0 || !store.collectPayment(customer.id, amount)) notice = "Enter an amount no greater than the outstanding balance."
                    else { payment = ""; notice = "Demo collection recorded in temporary memory." }
                }
            }
            SurfaceCard {
                Text("Recent credit bills", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val customerBills = store.bills.filter { it.customerId == customer.id }
                if (customerBills.isEmpty()) Text("No credit bills in this sample account.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                customerBills.forEach { bill ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bill.number, fontWeight = FontWeight.SemiBold)
                            Text("${bill.dateLabel} · ${bill.timeLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(moneyPaise(bill.totalPaise), fontWeight = FontWeight.Bold)
                    }
                }
            }
            SurfaceCard {
                Text("WhatsApp reminder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Prepare a reminder for ${customer.name} about ${moneyPaise(customer.balancePaise)} due.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                SecondaryAction("Preview reminder", Modifier.fillMaxWidth()) {
                    notice = "Hi ${customer.name}, your pending shop balance is ${moneyPaise(customer.balancePaise)}. Please let us know when you can settle it.\n\nPreview only — no WhatsApp message was sent."
                }
            }
        } else {
            EmptyPanel("Customer not found", "Go back and choose another customer.")
        }
        if (notice != null) AlertDialog(
            onDismissRequest = { notice = null },
            title = { Text("Customer update") },
            text = { Text(notice.orEmpty()) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }
        )
    }
}

@Composable
fun StockReceivePage(store: RetailMockStore, productId: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    val initial = remember(productId) { productId?.let { store.product(it) } ?: store.products.firstOrNull() }
    var selectedId by remember { mutableStateOf(initial?.id.orEmpty()) }
    var quantity by remember { mutableStateOf("1") }
    var cost by remember { mutableStateOf(initial?.unitCostPaise?.let { "%.2f".format(it / 100.0) } ?: "0") }
    var error by remember { mutableStateOf<String?>(null) }
    val product = store.product(selectedId)
    OverlayFrame("Receive stock", "Direct stock entry · no supplier required", onBack) {
        SurfaceCard {
            Text("Select product", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            store.products.forEach { item ->
                Row(modifier = Modifier.fillMaxWidth().clickable { selectedId = item.id; cost = "%.2f".format(item.unitCostPaise / 100.0) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selectedId == item.id, onClick = { selectedId = item.id; cost = "%.2f".format(item.unitCostPaise / 100.0) })
                    Text(item.name)
                }
            }
        }
        if (product != null) SurfaceCard {
            ProductAvatar(product.image)
            Text(product.name, fontWeight = FontWeight.Bold)
            Text("Current stock: ${quantityLabel(product.stock)} ${product.unit}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            FormField("Quantity received (${product.unit})", quantity, { quantity = it }, numeric = true)
            FormField("Cost per ${product.unit} (₹)", cost, { cost = it }, numeric = true)
        }
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        PrimaryAction("Add stock (demo)", Modifier.fillMaxWidth()) {
            val qty = quantity.toDoubleOrNull()
            val costValue = rupeesToPaise(cost)
            if (product == null || qty == null || qty <= 0 || costValue == null) error = "Enter a valid product, quantity and cost."
            else if (store.receiveStock(product.id, qty, costValue)) onSaved()
            else error = "Stock could not be received."
        }
    }
}

@Composable
fun StockAdjustPage(store: RetailMockStore, productId: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    val product = remember(productId) { productId?.let { store.product(it) } ?: store.products.firstOrNull() }
    var quantity by remember { mutableStateOf("1") }
    var direction by remember { mutableStateOf("Decrease") }
    var reason by remember { mutableStateOf("Physical count correction") }
    var error by remember { mutableStateOf<String?>(null) }
    OverlayFrame("Adjust stock", "Correct a count with a reason", onBack) {
        SurfaceCard {
            if (product != null) {
                ProductAvatar(product.image)
                Text(product.name, fontWeight = FontWeight.Bold)
                Text("Current stock: ${quantityLabel(product.stock)} ${product.unit}")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (direction == "Increase") Button(onClick = { direction = "Increase" }) { Text("Increase") }
                else OutlinedButton(onClick = { direction = "Increase" }) { Text("Increase") }
                if (direction == "Decrease") Button(onClick = { direction = "Decrease" }) { Text("Decrease") }
                else OutlinedButton(onClick = { direction = "Decrease" }) { Text("Decrease") }
            }
            FormField("Quantity (${product?.unit ?: "unit"})", quantity, { quantity = it }, numeric = true)
            Text("Reason", style = MaterialTheme.typography.labelLarge)
            listOf("Physical count correction", "Damaged / lost", "Found stock").forEach { option ->
                Row(modifier = Modifier.fillMaxWidth().clickable { reason = option }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = reason == option, onClick = { reason = option })
                    Text(option)
                }
            }
        }
        if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
        PrimaryAction("Save adjustment (demo)", Modifier.fillMaxWidth()) {
            val qty = quantity.toDoubleOrNull()
            val delta = if (direction == "Increase") qty else qty?.let { -it }
            if (product == null || delta == null || delta == 0.0) error = "Enter a valid quantity."
            else if (store.adjustStock(product.id, delta, reason)) onSaved()
            else error = "Stock cannot become negative."
        }
    }
}

@Composable
fun ExpensePage(store: RetailMockStore, onBack: () -> Unit, onSaved: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Utilities") }
    var amount by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    OverlayFrame("Add expense", "Record a shop operating cost", onBack) {
        SurfaceCard {
            FormField("Expense name", title, { title = it }, "e.g. Electricity bill")
            Text("Category", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Utilities", "Rent", "Daily", "Travel", "Other").forEach { option ->
                    if (category == option) Button(onClick = { category = option }) { Text(option) }
                    else OutlinedButton(onClick = { category = option }) { Text(option) }
                }
            }
            FormField("Amount (₹)", amount, { amount = it }, "0.00", numeric = true)
            if (error != null) Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            PrimaryAction("Save expense (demo)", Modifier.fillMaxWidth()) {
                val value = rupeesToPaise(amount)
                if (value == null || value <= 0 || !store.addExpense(title, category, value)) error = "Enter an expense name and a valid amount."
                else onSaved()
            }
        }
        InfoBanner("Expenses are separate from gross profit. Operating result will subtract recorded expenses from gross profit.")
    }
}

@Composable
fun ReturnPage(store: RetailMockStore, initialBillId: String?, onBack: () -> Unit, onSaved: () -> Unit) {
    var selectedBillId by remember(initialBillId) { mutableStateOf(initialBillId ?: store.bills.firstOrNull()?.id.orEmpty()) }
    var selectedProductId by remember { mutableStateOf(store.bills.firstOrNull()?.lines?.firstOrNull()?.productId.orEmpty()) }
    var quantity by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("Customer returned item") }
    var refundMethod by remember { mutableStateOf("Cash") }
    var notice by remember { mutableStateOf<String?>(null) }
    var successReturn by remember { mutableStateOf<DemoReturn?>(null) }
    val bill = store.bill(selectedBillId)
    OverlayFrame("Process return", "Find the original bill and choose returned items", onBack) {
        SurfaceCard {
            Text("Original sale", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            store.bills.forEach { item ->
                Row(modifier = Modifier.fillMaxWidth().clickable {
                    selectedBillId = item.id
                    selectedProductId = item.lines.firstOrNull()?.productId.orEmpty()
                    refundMethod = if (item.method == "Udhaar") "Udhaar reduction" else item.method
                }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selectedBillId == item.id, onClick = {
                        selectedBillId = item.id
                        selectedProductId = item.lines.firstOrNull()?.productId.orEmpty()
                        refundMethod = if (item.method == "Udhaar") "Udhaar reduction" else item.method
                    })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.number, fontWeight = FontWeight.SemiBold)
                        Text("${item.dateLabel} · ${moneyPaise(item.totalPaise)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (bill != null) SurfaceCard {
            Text("Return line", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            bill.lines.forEach { line ->
                Row(modifier = Modifier.fillMaxWidth().clickable { selectedProductId = line.productId }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selectedProductId == line.productId, onClick = { selectedProductId = line.productId })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(line.name, fontWeight = FontWeight.SemiBold)
                        val alreadyReturned = store.returnedQuantity(bill.id, line.productId)
                        val remaining = (line.quantity - alreadyReturned).coerceAtLeast(0.0)
                        Text("Sold ${quantityLabel(line.quantity)} · Returned ${quantityLabel(alreadyReturned)} · Remaining ${quantityLabel(remaining)} ${line.unit}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(moneyPaise((line.unitPricePaise * line.quantity).toLong()), fontWeight = FontWeight.Bold)
                }
            }
            FormField("Return quantity", quantity, { quantity = it }, numeric = true)
            Text("Reason", style = MaterialTheme.typography.labelLarge)
            listOf("Customer returned item", "Damaged item", "Wrong item supplied").forEach { option ->
                Row(modifier = Modifier.fillMaxWidth().clickable { reason = option }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = reason == option, onClick = { reason = option })
                    Text(option)
                }
            }
            Text("Refund method", style = MaterialTheme.typography.labelLarge)
            listOf("Cash", "UPI", "Udhaar reduction").forEach { option ->
                val enabled = option != "Udhaar reduction" || bill.customerId != null
                Row(modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { refundMethod = option }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = refundMethod == option, onClick = { refundMethod = option }, enabled = enabled)
                    Text(option, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val line = bill.lines.firstOrNull { it.productId == selectedProductId }
            val alreadyReturned = line?.let { store.returnedQuantity(bill.id, it.productId) } ?: 0.0
            val remaining = ((line?.quantity ?: 0.0) - alreadyReturned).coerceAtLeast(0.0)
            val requested = quantity.toDoubleOrNull() ?: 0.0
            val refund = ((line?.unitPricePaise ?: 0L) * requested.coerceAtLeast(0.0)).toLong()
            Text("Remaining returnable: ${quantityLabel(remaining)} ${line?.unit.orEmpty()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Refund preview: ${moneyPaise(refund)}", fontWeight = FontWeight.Bold)
        }
        PrimaryAction("Record demo return", Modifier.fillMaxWidth()) {
            val qty = quantity.toDoubleOrNull()
            if (bill == null || qty == null || qty <= 0.0 || reason.isBlank()) {
                notice = "Select a valid bill, return quantity and reason."
            } else if (qty > store.returnedQuantity(bill.id, selectedProductId).let { returned ->
                    val sold = bill.lines.firstOrNull { it.productId == selectedProductId }?.quantity ?: 0.0
                    (sold - returned).coerceAtLeast(0.0)
                }) {
                notice = "The requested quantity exceeds the remaining returnable quantity."
            } else if (!store.recordDemoReturn(bill.id, selectedProductId, qty, reason, refundMethod)) {
                notice = "Return could not be recorded. Check the customer and refund method."
            } else successReturn = store.returns.firstOrNull()
        }
        if (store.returns.isNotEmpty()) {
            SectionTitle("Recent returns")
            store.returns.take(5).forEach { item ->
                SurfaceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.productName, fontWeight = FontWeight.SemiBold)
                            Text("${item.billNumber} · ${quantityLabel(item.quantity)} ${item.unit} · ${item.refundMethod}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("−${moneyPaise(item.refundPaise)}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        InfoBanner("Prototype return records are temporary. Production returns will atomically reverse payment, stock and customer ledger entries.")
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
        if (notice != null) AlertDialog(
            onDismissRequest = { notice = null },
            title = { Text("Return not recorded") },
            text = { Text(notice.orEmpty()) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } }
        )
    }
}
