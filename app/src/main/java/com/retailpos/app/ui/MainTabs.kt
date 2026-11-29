package com.retailpos.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToLong

@Composable
fun HomeTab(
    store: RetailMockStore,
    onSell: () -> Unit,
    onSettings: () -> Unit,
    onNavigate: (MainTab) -> Unit,
    onCustomer: (String) -> Unit,
    onReceipt: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenTitle(
                store.shopName,
                "Your shop at a glance",
                trailing = { TextButton(onClick = onSettings) { Text("Settings") } }
            )
        }
        item {
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TODAY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(moneyPaise(store.todaySalesPaise()), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                        Text("${store.bills.count { it.dateLabel == "Today" }} bills completed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    PrimaryAction("New sale", onClick = onSell)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Gross profit", moneyPaise(store.todayProfitPaise()), "Based on demo cost data", Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
                MetricCard("Customers owe", moneyPaise(store.totalReceivablePaise()), "${store.customers.count { it.balancePaise > 0 }} customers", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Low stock", store.lowStockProducts().size.toString(), "Need attention", Modifier.weight(1f), ColorToken.Warning)
                MetricCard("Products", store.products.size.toString(), "In your catalogue", Modifier.weight(1f))
            }
        }
        item {
            SectionTitle("Quick actions")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction("Add product", "＋", Modifier.weight(1f)) { onNavigate(MainTab.Products) }
                QuickAction("Receive stock", "↧", Modifier.weight(1f)) { onNavigate(MainTab.Stock) }
                QuickAction("Collect", "₹", Modifier.weight(1f)) { onNavigate(MainTab.Customers) }
            }
        }
        item {
            SectionTitle("Low stock", "View all") { onNavigate(MainTab.Stock) }
            if (store.lowStockProducts().isEmpty()) EmptyPanel("Stock looks good", "No products are below their low-stock level.")
        }
        items(store.lowStockProducts().take(4), key = { it.id }) { product ->
            SurfaceCard {
                ItemRow(product.image, product.name, "${quantityLabel(product.stock)} ${product.unit} left", moneyPaise(product.sellingPricePaise))
                StatusTag(if (product.stock <= 0) "Out of stock" else "Low stock", if (product.stock <= 0) TagTone.Danger else TagTone.Warning)
            }
        }
        item {
            SectionTitle("Recent bills", "See reports") { onNavigate(MainTab.Reports) }
            if (store.bills.isEmpty()) EmptyPanel("No bills yet", "Your completed sales will appear here.", "Start a sale", onSell)
        }
        items(store.bills.take(4), key = { it.id }) { bill ->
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
        item { InfoBanner("Prototype data only. Sales, balances and profit shown here are sample values and are not saved.") }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun SellTab(
    store: RetailMockStore,
    onScanBarcode: () -> Unit,
    onPayment: () -> Unit
) {
    var discountInput by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ScreenTitle("Sell", "Find products and make a bill")
            SearchField(store.searchQuery, { store.searchQuery = it }, "Search product, SKU or barcode")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("Scan barcode", Modifier.weight(1f), onScanBarcode)
                SecondaryAction("Clear bill", Modifier.weight(1f)) { store.clearCart(); discountInput = "" }
            }
        }
        item { SectionTitle("Products", "${store.filteredProducts().size} items") }
        items(store.filteredProducts(), key = { it.id }) { product ->
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProductAvatar(product.image, size = 48)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(product.name, fontWeight = FontWeight.SemiBold)
                        Text("${product.stock.toString().removeSuffix(".0")} ${product.unit} available", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(moneyPaise(product.sellingPricePaise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = { store.addToCart(product.id) }, enabled = product.stock > 0) { Text("Add") }
                }
                if (product.stock <= product.lowStockAt) {
                    StatusTag(if (product.stock <= 0) "Out of stock" else "Low stock", if (product.stock <= 0) TagTone.Danger else TagTone.Warning)
                }
            }
        }
        item {
            SectionTitle("Current bill", "${store.cart.size} lines")
            if (store.cart.isEmpty()) EmptyPanel("Your bill is empty", "Add products above to start billing.")
        }
        items(store.cart.toList(), key = { it.productId }) { line ->
            val product = store.product(line.productId)
            if (product != null) SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProductAvatar(product.image, size = 42)
                    Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(product.name, fontWeight = FontWeight.SemiBold)
                        Text("${moneyPaise(product.sellingPricePaise)} / ${product.unit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (product.unit == "pc") {
                        TextButton(onClick = { store.setCartQuantity(product.id, line.quantity - 1) }) { Text("−") }
                        Text(quantityLabel(line.quantity), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { store.setCartQuantity(product.id, line.quantity + 1) }) { Text("+") }
                    } else {
                        var looseQuantity by remember(line.quantity) { mutableStateOf(quantityLabel(line.quantity)) }
                        OutlinedTextField(
                            value = looseQuantity,
                            onValueChange = { value ->
                                looseQuantity = value
                                value.toDoubleOrNull()?.takeIf { it > 0 }?.let { store.setCartQuantity(product.id, it) }
                            },
                            modifier = Modifier.width(78.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    TextButton(onClick = { store.removeFromCart(product.id) }) { Text("×") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(moneyPaise((product.sellingPricePaise * line.quantity).toLong()), fontWeight = FontWeight.Bold)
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
                    Text("Bill discount (₹)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = discountInput,
                        onValueChange = { value ->
                            discountInput = value
                            val amount = if (value.isBlank()) 0L else value.toDoubleOrNull()?.takeIf { it >= 0.0 }?.let { (it * 100.0).roundToLong() }
                            if (amount != null) store.setBillDiscountPaise(amount)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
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
                        Text(moneyPaise(store.cartTotalPaise()), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    PrimaryAction("Collect payment · " + moneyPaise(store.cartTotalPaise()), Modifier.fillMaxWidth(), enabled = store.cartTotalPaise() > 0L, onClick = onPayment)
                    MutedText("Product selling prices come from Product details. A bill discount applies to this bill only.")
                }
            }
        }
        item { InfoBanner("Prototype mode: adding items and completing a demo sale only changes temporary in-memory sample data.") }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun ProductsTab(
    store: RetailMockStore,
    onNewProduct: () -> Unit,
    onCapture: () -> Unit,
    onEditProduct: (String) -> Unit
) {
    LazyColumn(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    onEditProduct(product.id)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Stock: ${quantityLabel(product.stock)} ${product.unit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onEditProduct(product.id) }) { Text("Edit product") }
                }
            }
        }
        item { InfoBanner("Change selling price from Product details. Saved prices apply to future bills; historical bills keep their original price.") }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun StockTab(
    store: RetailMockStore,
    onReceive: (String) -> Unit,
    onAdjust: (String) -> Unit
) {
    LazyColumn(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenTitle("Stock", "Know what is on your shelf")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Low stock", store.lowStockProducts().size.toString(), "Below threshold", Modifier.weight(1f), ColorToken.Warning)
                MetricCard("Out of stock", store.products.count { it.stock <= 0 }.toString(), "Unavailable", Modifier.weight(1f), MaterialTheme.colorScheme.error)
            }
            SearchField(store.searchQuery, { store.searchQuery = it }, "Search stock items")
        }
        item { SectionTitle("Stock on hand") }
        items(store.filteredProducts(), key = { it.id }) { product ->
            SurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProductAvatar(product.image)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(product.name, fontWeight = FontWeight.SemiBold)
                        Text("${quantityLabel(product.stock)} ${product.unit} · cost ${moneyPaise(product.unitCostPaise)} / ${product.unit}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(moneyPaise(product.sellingPricePaise), fontWeight = FontWeight.Bold)
                        if (product.stock <= 0) StatusTag("Out", TagTone.Danger)
                        else if (product.stock <= product.lowStockAt) StatusTag("Low", TagTone.Warning)
                        else StatusTag("In stock", TagTone.Success)
                    }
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
        item { InfoBanner("No batches or expiry tracking. Stock receiving is a direct shop-owner action and does not require a supplier.") }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
fun CustomersTab(
    store: RetailMockStore,
    onCustomer: (String) -> Unit,
    onAddCustomer: () -> Unit
) {
    LazyColumn(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
    store: RetailMockStore,
    onReceipt: (String) -> Unit,
    onExpense: () -> Unit
) {
    var reportRange by remember { mutableStateOf("Today") }
    val todayExpenses = store.expenses.filter { it.timeLabel.startsWith("Today") }.sumOf { it.amountPaise }
    val operatingResult = store.todayProfitPaise() - todayExpenses
    val todayBills = store.bills.filter { it.dateLabel == "Today" }
    val cashTotal = todayBills.filter { it.method == "Cash" }.sumOf { it.totalPaise }
    val upiTotal = todayBills.filter { it.method == "UPI" }.sumOf { it.totalPaise }
    val udhaarTotal = todayBills.filter { it.method == "Udhaar" }.sumOf { it.totalPaise }
    val todayItemsSold = todayBills.sumOf { it.itemCount }
    LazyColumn(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            ScreenTitle("Reports", "Understand how your shop is doing", trailing = { TextButton(onClick = onExpense) { Text("＋ Expense") } })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Today's sales", moneyPaise(store.todaySalesPaise()), "${store.bills.count { it.dateLabel == "Today" }} bills", Modifier.weight(1f))
                MetricCard("Gross profit", moneyPaise(store.todayProfitPaise()), "Demo cost coverage", Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Udhaar", moneyPaise(store.totalReceivablePaise()), "Customers owe", Modifier.weight(1f))
                MetricCard("Expenses", moneyPaise(store.expenses.sumOf { it.amountPaise }), "${store.expenses.size} entries", Modifier.weight(1f), ColorToken.Warning)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Items sold", quantityLabel(todayItemsSold), "Today", Modifier.weight(1f))
                MetricCard("Bills", todayBills.size.toString(), "Today", Modifier.weight(1f))
            }
            SurfaceCard {
                Text("Payment mix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ItemRow("₹", "Cash", "Collected today", moneyPaise(cashTotal))
                ItemRow("↗", "UPI", "Collected today", moneyPaise(upiTotal))
                ItemRow("📒", "Udhaar", "Added to customer balances", moneyPaise(udhaarTotal))
            }
        }
        item {
            SurfaceCard {
                Text("Sales trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Today", "Week", "Month").forEach { option ->
                        if (reportRange == option) Button(onClick = { reportRange = option }) { Text(option) }
                        else OutlinedButton(onClick = { reportRange = option }) { Text(option) }
                    }
                }
                val bars = when (reportRange) {
                    "Week" -> listOf("M" to 42000L, "T" to 58000L, "W" to 35000L, "T" to 72000L, "F" to 51000L, "S" to 88000L, "S" to store.todaySalesPaise())
                    "Month" -> listOf("W1" to 245000L, "W2" to 310000L, "W3" to 280000L, "W4" to 355000L, "Now" to store.todaySalesPaise())
                    else -> listOf("9 AM" to 12000L, "11 AM" to 28000L, "1 PM" to 19000L, "3 PM" to 0L, "Now" to store.todaySalesPaise())
                }
                val maxValue = (bars.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
                Row(modifier = Modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    bars.forEach { (label, value) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            val barHeight = (12f + value.toFloat() / maxValue.toFloat() * 76f).dp
                            Spacer(modifier = Modifier.width(26.dp).height(barHeight).clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)).background(if (value == maxValue) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)))
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                MutedText("Illustrative UI data. The data stage will supply reconciled sales records.")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Operating result", moneyPaise(operatingResult), "Gross profit less today’s recorded expenses", Modifier.weight(1f), if (operatingResult >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                MetricCard("Cost coverage", "Demo data", "Real reports will disclose unknown cost", Modifier.weight(1f))
            }
        }
        item {
            SectionTitle("Best-selling items")
            SurfaceCard {
                val best = store.bestSellerDetails().take(5)
                if (best.isEmpty()) EmptyPanel("No sales yet", "Best sellers will appear after your first sale.")
                best.forEachIndexed { index, item ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        ProductAvatar(item.product.image, size = 38)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.product.name, fontWeight = FontWeight.SemiBold)
                            Text("${quantityLabel(item.quantity)} sold · ${moneyPaise(item.revenuePaise)} revenue", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Profit ${moneyPaise(item.profitPaise)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }
        item { SectionTitle("Recent bills") }
        items(store.bills.take(8), key = { it.id }) { bill ->
            SurfaceCard {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bill.number, fontWeight = FontWeight.SemiBold)
                        Text("${bill.dateLabel} · ${bill.timeLabel} · ${bill.method}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Profit ${moneyPaise(bill.profitPaise)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(moneyPaise(bill.totalPaise), fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onReceipt(bill.id) }) { Text("View bill") }
                    }
                }
            }
        }
        item {
            SectionTitle("Expenses")
            if (store.expenses.isEmpty()) EmptyPanel("No expenses", "Record shop expenses to view operating performance.", "Add expense", onExpense)
        }
        items(store.expenses.take(5), key = { it.id }) { expense ->
            SurfaceCard {
                ItemRow("₹", expense.title, "${expense.category} · ${expense.timeLabel}", moneyPaise(expense.amountPaise))
            }
        }
        item { InfoBanner("Demo figures only. Real profit will use sale-time cost snapshots. Missing historical cost will be shown as unknown, never zero.") }
        item { Spacer(Modifier.height(14.dp)) }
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
