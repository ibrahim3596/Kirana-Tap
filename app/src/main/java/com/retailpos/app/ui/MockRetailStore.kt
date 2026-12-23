package com.retailpos.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.domain.RetailUnits
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class DemoProduct(
    val id: String,
    val name: String,
    val brand: String,
    val barcode: String,
    val unit: String,
    val sellingPricePaise: Long,
    val unitCostPaise: Long,
    val stock: Double,
    val lowStockAt: Double,
    val image: String,
    val category: String,
    val sku: String = "",
    val mrpPaise: Long? = null,
    val archived: Boolean = false,
    val pendingSetup: Boolean = false,
    val isLoose: Boolean = false,
    val variant: String = ""
)

data class DemoCustomer(
    val id: String,
    val name: String,
    val phone: String,
    val balancePaise: Long,
    val lastActivity: String
)

data class DemoCartLine(val productId: String, val quantity: Double)

data class DemoBillLine(
    val productId: String,
    val name: String,
    val quantity: Double,
    val unit: String,
    val unitPricePaise: Long,
    val unitCostPaise: Long,
    val costKnown: Boolean = true
)

data class DemoBill(
    val id: String,
    val number: String,
    val dateLabel: String,
    val timeLabel: String,
    val method: String,
    val customerId: String?,
    val lines: List<DemoBillLine>,
    val totalPaise: Long,
    val profitPaise: Long,
    val discountPaise: Long = 0L
) {
    val itemCount: Double get() = lines.sumOf { it.quantity }
}

data class DemoExpense(
    val id: String,
    val title: String,
    val category: String,
    val amountPaise: Long,
    val timeLabel: String,
    val paymentMethod: String = "Cash"
)

data class DemoMovement(
    val id: String,
    val productName: String,
    val description: String,
    val quantity: Double,
    val timeLabel: String,
    val productId: String = ""
)

data class DemoBestSeller(
    val product: DemoProduct,
    val quantity: Double,
    val revenuePaise: Long,
    val profitPaise: Long
)

data class DemoReturn(
    val id: String,
    val billId: String,
    val billNumber: String,
    val productId: String,
    val productName: String,
    val quantity: Double,
    val unit: String,
    val refundPaise: Long,
    val reason: String,
    val refundMethod: String,
    val timeLabel: String
)

data class DemoCustomerEntry(
    val id: String,
    val customerId: String,
    val kind: String,
    val title: String,
    val amountPaise: Long,
    val timeLabel: String,
    val billNumber: String? = null
)

fun isValidRetailBarcode(value: String): Boolean = RetailUnits.isValidRetailBarcode(value)

fun hasValidUnitPrecision(unit: String, quantity: Double): Boolean =
    RetailUnits.hasValidPrecision(unit, quantity)

/**
 * In-memory UI prototype only. Nothing in this class is durable or a production financial record.
 * The later data stage will replace this provider with tested Room-backed repositories.
 */
class RetailMockStore : RetailStoreContract {
    override val isPrototypePreview: Boolean = true
    override val appLockEnabled: Boolean = false
    override val isAppLocked: Boolean = false
    override val pinLockCooldownRemainingMs: Long = 0L

    override var shopName by mutableStateOf("Your Shop")
    override var shopPhone by mutableStateOf("")
    override var receiptHeader by mutableStateOf("")
    override var receiptFooter by mutableStateOf("Thank you for shopping with us!")
    override var setupComplete by mutableStateOf(false)
    override var ownerPhone by mutableStateOf("")
    override var pinConfigured by mutableStateOf(false)
    override var tutorialSeen by mutableStateOf(false)
    override var selectedLanguage by mutableStateOf("English")
    override var joiningCode by mutableStateOf<String?>(null)
    override var joinedShopCode by mutableStateOf<String?>(null)
    override var trialDaysRemaining by mutableStateOf(15)
    override var searchQuery by mutableStateOf("")
    override var lastReceiptId by mutableStateOf<String?>(null)
    override var billDiscountPaise by mutableStateOf(0L)
    override var sellNotice by mutableStateOf<String?>(null)
    override var shopUpiVpa by mutableStateOf("")

    override fun refreshFromStore() {}

    override val products = mutableStateListOf(
        DemoProduct("p1", "Maggi 2-Minute Noodles", "Maggi", "8901058001234", "pc", 1400, 1050, 113.0, 12.0, "🍜", "Packaged"),
        DemoProduct("p2", "Peanut Butter", "Pintola", "8906090001234", "pc", 29900, 24200, 3.0, 8.0, "🥜", "Packaged"),
        DemoProduct("p3", "Basmati Rice", "India Gate", "8901057001234", "kg", 12000, 9800, 24.5, 5.0, "🍚", "Loose", isLoose = true),
        DemoProduct("p4", "Coconut", "Fresh", "", "kg", 48000, 39000, 12.0, 3.0, "🥥", "Loose", isLoose = true),
        DemoProduct("p5", "Dark Fantasy Bourbon", "Sunfeast", "8901725186302", "pc", 3000, 2250, 54.0, 10.0, "🍪", "Packaged"),
        DemoProduct("p6", "Uji Coconut Water", "Uji", "8906012345678", "pc", 6000, 4500, 15.0, 5.0, "🥤", "Packaged"),
        DemoProduct("p7", "Potato", "Fresh", "", "kg", 3000, 1900, 18.0, 4.0, "🥔", "Loose", isLoose = true),
        DemoProduct("p8", "Jimjam Pops", "Sunfeast", "8901725186326", "pc", 2000, 1450, 142.0, 15.0, "🍭", "Packaged"),
        DemoProduct("p9", "Moong Dal", "Local", "", "kg", 65000, 56000, 9.0, 3.0, "🫘", "Loose", isLoose = true)
    )

    override val customers = mutableStateListOf(
        DemoCustomer("c1", "Manoj Kumar", "9423401122", 25300, "Today"),
        DemoCustomer("c2", "Manisha Shah", "9403512233", 11800, "Yesterday"),
        DemoCustomer("c3", "Prakash Rao", "9822771122", 0, "2 days ago"),
        DemoCustomer("c4", "Sheety Uncle", "9766503311", 6500, "18 Nov")
    )

    override val cart = mutableStateListOf<DemoCartLine>()

    override val returns = mutableStateListOf<DemoReturn>()
    override val paidCreditBillIds = mutableStateListOf<String>()
    override val customerEntries = mutableStateListOf(
        DemoCustomerEntry("ce1", "c1", "Credit", "Credit sale · INV-1046", 30000, "Today · 10:28 AM", "INV-1046"),
        DemoCustomerEntry("ce2", "c1", "Collection", "Payment received", -4700, "Yesterday"),
        DemoCustomerEntry("ce3", "c2", "Credit", "Previous balance", 11800, "Yesterday")
    )

    override val bills = mutableStateListOf(
        DemoBill(
            "b1", "INV-1048", "Today", "12:42 PM", "Cash", null,
            listOf(
                DemoBillLine("p1", "Maggi 2-Minute Noodles", 2.0, "pc", 1400, 1050),
                DemoBillLine("p5", "Dark Fantasy Bourbon", 1.0, "pc", 3000, 2250),
                DemoBillLine("p3", "Basmati Rice", 1.5, "kg", 12000, 9800)
            ), 23800, 6150
        ),
        DemoBill(
            "b2", "INV-1047", "Today", "11:56 AM", "UPI", null,
            listOf(DemoBillLine("p2", "Peanut Butter", 1.0, "pc", 29900, 24200)),
            29900, 5700
        ),
        DemoBill(
            "b3", "INV-1046", "Today", "10:28 AM", "Udhaar", "c1",
            listOf(
                DemoBillLine("p4", "Coconut", 0.5, "kg", 48000, 39000),
                DemoBillLine("p7", "Potato", 2.0, "kg", 3000, 1900)
            ), 30000, 7700
        ),
        DemoBill(
            "b4", "INV-1045", "Yesterday", "8:15 PM", "Cash", null,
            listOf(DemoBillLine("p8", "Jimjam Pops", 3.0, "pc", 2000, 1450)),
            6000, 1650
        )
    )

    override val expenses = mutableStateListOf(
        DemoExpense("e1", "Shop electricity", "Utilities", 125000, "Today · 9:10 AM"),
        DemoExpense("e2", "Tea and snacks", "Daily", 8500, "Yesterday")
    )

    override val movements = mutableStateListOf(
        DemoMovement("m1", "Maggi 2-Minute Noodles", "Stock received", 24.0, "Today · 9:05 AM", "p1"),
        DemoMovement("m2", "Peanut Butter", "Sale", -1.0, "Today · 12:56 PM", "p2"),
        DemoMovement("m3", "Basmati Rice", "Sale", -1.5, "Today · 12:42 PM", "p3")
    )

    override fun product(id: String): DemoProduct? = products.firstOrNull { it.id == id }

    override fun archiveProduct(id: String): Boolean {
        val index = products.indexOfFirst { it.id == id }
        if (index < 0) return false
        products[index] = products[index].copy(archived = true)
        return true
    }
    override fun customer(id: String): DemoCustomer? = customers.firstOrNull { it.id == id }
    override fun bill(id: String): DemoBill? = bills.firstOrNull { it.id == id }

    override fun filteredProducts(query: String): List<DemoProduct> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return products.filterNot { it.archived || it.pendingSetup }
        return products.filter { product ->
            !product.archived && !product.pendingSetup && (
                product.name.lowercase(Locale.ROOT).contains(q) ||
                product.brand.lowercase(Locale.ROOT).contains(q) ||
                product.sku.lowercase(Locale.ROOT).contains(q) ||
                product.barcode.contains(q)
            )
        }
    }

    override fun addToCart(productId: String): Boolean {
        val p = product(productId) ?: return false
        val current = cart.firstOrNull { it.productId == productId }?.quantity ?: 0.0
        if (!p.pendingSetup && current + 1.0 > p.stock) return false
        val index = cart.indexOfFirst { it.productId == productId }
        if (index >= 0) cart[index] = cart[index].copy(quantity = cart[index].quantity + 1.0)
        else cart.add(DemoCartLine(productId, 1.0))
        return true
    }

    override fun addScannedProductToCart(productId: String): Boolean {
        val scannedProduct = product(productId)
        val added = addToCart(productId)
        sellNotice = when {
            added -> null
            scannedProduct == null -> "This product is no longer available in the catalogue."
            else -> "Not enough stock to add ${scannedProduct.name}. Available: ${quantityLabel(scannedProduct.stock)} ${scannedProduct.unit}."
        }
        return added
    }

    override fun setCartQuantity(productId: String, quantity: Double): Boolean {
        val p = product(productId) ?: return false
        if (!hasValidUnitPrecision(p.unit, quantity) || quantity < 0.0) return false
        if (quantity == 0.0) {
            cart.removeAll { it.productId == productId }
            billDiscountPaise = billDiscountPaise.coerceAtMost(cartSubtotalPaise())
            return true
        }
        if (!p.pendingSetup && quantity > p.stock) return false
        val index = cart.indexOfFirst { it.productId == productId }
        if (index < 0) {
            cart.add(DemoCartLine(productId, quantity))
        } else {
            cart[index] = cart[index].copy(quantity = quantity)
        }
        billDiscountPaise = billDiscountPaise.coerceAtMost(cartSubtotalPaise())
        return true
    }

    override fun removeFromCart(productId: String) {
        cart.removeAll { it.productId == productId }
        billDiscountPaise = billDiscountPaise.coerceAtMost(cartSubtotalPaise())
    }

    override fun clearCart() {
        cart.clear()
        billDiscountPaise = 0L
    }

    override fun cartSubtotalPaise(): Long = cart.sumOf { line ->
        val p = product(line.productId)
        if (p == null) 0L else (p.sellingPricePaise * line.quantity).roundToLong()
    }

    override fun setBillDiscountPaise(value: Long): Boolean {
        if (value < 0L || value > cartSubtotalPaise()) return false
        billDiscountPaise = value
        return true
    }

    override fun cartTotalPaise(): Long = (cartSubtotalPaise() - billDiscountPaise).coerceAtLeast(0L)

    override fun completeDemoSale(method: String, customerId: String?): DemoBill? {
        if (cart.isEmpty()) return null
        if (method == "Udhaar" && customerId == null) return null
        val lines = cart.mapNotNull { line ->
            val p = product(line.productId) ?: return@mapNotNull null
            if (!p.pendingSetup && line.quantity > p.stock) return null
            DemoBillLine(
                p.id, p.name, line.quantity, p.unit, p.sellingPricePaise, p.unitCostPaise,
                costKnown = !p.pendingSetup
            )
        }
        if (lines.size != cart.size) return null
        lines.forEach { line ->
            val index = products.indexOfFirst { it.id == line.productId }
            if (index >= 0 && !products[index].pendingSetup) {
                products[index] = products[index].copy(stock = (products[index].stock - line.quantity).coerceAtLeast(0.0))
                movements.add(0, DemoMovement("m${System.nanoTime()}", line.name, "Sale", -line.quantity, "Just now", line.productId))
            }
        }
        val subtotal = lines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
        val discount = billDiscountPaise.coerceAtMost(subtotal)
        val total = (subtotal - discount).coerceAtLeast(0L)
        val knownLines = lines.filter { it.costKnown }
        val knownProfit = knownLines.sumOf { ((it.unitPricePaise - it.unitCostPaise) * it.quantity).roundToLong() }
        val knownSales = knownLines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
        val discountShare = if (subtotal <= 0L) 0L else
            (discount.toDouble() * knownSales.toDouble() / subtotal.toDouble()).roundToLong()
        val profit = knownProfit - discountShare
        val id = "b${System.nanoTime()}"
        val bill = DemoBill(
            id = id,
            number = "INV-${(bills.size + 1049)}",
            dateLabel = "Today",
            timeLabel = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()),
            method = method,
            customerId = customerId,
            lines = lines,
            totalPaise = total,
            profitPaise = profit,
            discountPaise = discount
        )
        bills.add(0, bill)
        if (method == "Udhaar" && customerId != null) {
            val index = customers.indexOfFirst { it.id == customerId }
            if (index >= 0) customers[index] = customers[index].copy(balancePaise = customers[index].balancePaise + total, lastActivity = "Just now")
            customerEntries.add(0, DemoCustomerEntry("ce${System.nanoTime()}", customerId, "Credit", "Credit sale · ${bill.number}", total, "Just now", bill.number))
        }
        clearCart()
        lastReceiptId = id
        return bill
    }

    override fun updateProductSellingPrice(productId: String, sellingPricePaise: Long): Boolean {
        val index = products.indexOfFirst { it.id == productId && !it.archived }
        if (index < 0 || sellingPricePaise <= 0L) return false
        products[index] = products[index].copy(sellingPricePaise = sellingPricePaise)
        return true
    }

    override fun productByBarcode(barcode: String): DemoProduct? {
        val normalized = barcode.trim()
        if (normalized.isBlank()) return null
        return products.firstOrNull { !it.archived && !it.pendingSetup && it.barcode == normalized }
    }

    override fun productBarcodes(productId: String): List<String> =
        product(productId)?.barcode?.takeIf { it.isNotBlank() }?.let(::listOf) ?: emptyList()

    override fun addProductBarcodeAlias(productId: String, barcode: String): Boolean = false

    override fun createPendingBarcodeProduct(name: String, barcode: String, sellingPricePaise: Long): DemoProduct? {
        if (name.isBlank() || !isValidRetailBarcode(barcode) || sellingPricePaise <= 0) return null
        if (products.any { !it.archived && it.barcode == barcode.trim() }) return null
        val item = DemoProduct(
            id = "p${System.nanoTime()}",
            name = name.trim(),
            brand = "",
            barcode = barcode.trim(),
            unit = "pc",
            sellingPricePaise = sellingPricePaise,
            unitCostPaise = 0L,
            stock = 0.0,
            lowStockAt = 0.0,
            image = "📦",
            category = "Packaged",
            pendingSetup = true,
            isLoose = false
        )
        products.add(0, item)
        return item
    }

    override fun pendingProducts(): List<DemoProduct> = products.filter { !it.archived && it.pendingSetup }

    override fun pendingProductByBarcode(barcode: String): DemoProduct? {
        val normalized = barcode.trim()
        if (normalized.isBlank()) return null
        return products.firstOrNull { !it.archived && it.pendingSetup && it.barcode == normalized }
    }

    override fun completePendingProduct(productId: String, purchasePricePerPiecePaise: Long, remainingStock: Double): Boolean {
        val index = products.indexOfFirst { it.id == productId && it.pendingSetup }
        if (index < 0 || purchasePricePerPiecePaise < 0L || !hasValidUnitPrecision("pc", remainingStock) || remainingStock < 0.0) return false
        val item = products[index]
        products[index] = item.copy(
            unitCostPaise = purchasePricePerPiecePaise,
            stock = remainingStock,
            lowStockAt = maxOf(1.0, item.lowStockAt),
            pendingSetup = false
        )
        bills.indices.forEach { billIndex ->
            val sale = bills[billIndex]
            val updatedLines = sale.lines.map { line ->
                if (line.productId == productId && !line.costKnown) {
                    line.copy(unitCostPaise = purchasePricePerPiecePaise, costKnown = true)
                } else line
            }
            if (updatedLines != sale.lines) {
                val knownLines = updatedLines.filter { it.costKnown }
                val knownMargin = knownLines.sumOf { ((it.unitPricePaise - it.unitCostPaise) * it.quantity).roundToLong() }
                val knownSales = knownLines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
                val allSales = updatedLines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
                val discountShare = if (allSales <= 0L) 0L else
                    (sale.discountPaise.toDouble() * knownSales.toDouble() / allSales.toDouble()).roundToLong()
                bills[billIndex] = sale.copy(
                    lines = updatedLines,
                    profitPaise = knownMargin - discountShare
                )
            }
        }
        movements.add(0, DemoMovement("m${System.nanoTime()}", item.name, "Pending item stock completed", remainingStock, "Just now", item.id))
        return true
    }

    override fun receiveStockBatch(productId: String, quantity: Double, totalPurchaseCostPaise: Long): Boolean {
        val index = products.indexOfFirst { it.id == productId && !it.pendingSetup }
        if (index < 0 || !hasValidUnitPrecision(products[index].unit, quantity) || quantity <= 0.0 || totalPurchaseCostPaise < 0L) return false
        val item = products[index]
        val newStock = item.stock + quantity
        if (!newStock.isFinite()) return false
        val oldStockCost = (item.unitCostPaise * item.stock).roundToLong()
        val averageCost = if (newStock <= 0.0) 0L else
            ((oldStockCost + totalPurchaseCostPaise).toDouble() / newStock).roundToLong()
        products[index] = item.copy(stock = newStock, unitCostPaise = averageCost)
        movements.add(0, DemoMovement("m${System.nanoTime()}", item.name, "Stock received", quantity, "Just now", item.id))
        return true
    }

    override fun findLooseProduct(name: String, unit: String): DemoProduct? {
        val cleanName = name.trim().lowercase(Locale.ROOT)
        if (cleanName.isBlank()) return null
        return products.firstOrNull {
            !it.archived && !it.pendingSetup && it.isLoose &&
                it.unit == unit && it.name.trim().lowercase(Locale.ROOT) == cleanName
        }
    }

    override fun addLooseProduct(name: String, unit: String, quantity: Double, totalPurchaseCostPaise: Long, sellingPricePaise: Long): DemoProduct? {
        if (name.isBlank() || unit !in listOf("kg", "g", "L", "ml") || !quantity.isFinite() || quantity <= 0.0 || totalPurchaseCostPaise < 0L || sellingPricePaise <= 0L) return null
        val existing = findLooseProduct(name, unit)
        if (existing != null) {
            if (!receiveStockBatch(existing.id, quantity, totalPurchaseCostPaise)) return null
            updateProductSellingPrice(existing.id, sellingPricePaise)
            return product(existing.id)
        }
        val unitCost = (totalPurchaseCostPaise.toDouble() / quantity).roundToLong()
        val item = DemoProduct(
            id = "p${System.nanoTime()}",
            name = name.trim(),
            brand = "Loose",
            barcode = "",
            unit = unit,
            sellingPricePaise = sellingPricePaise,
            unitCostPaise = unitCost,
            stock = quantity,
            lowStockAt = maxOf(1.0, quantity * 0.1),
            image = "⚖️",
            category = "Loose",
            isLoose = true
        )
        products.add(0, item)
        movements.add(0, DemoMovement("m${System.nanoTime()}", item.name, "Opening stock received", quantity, "Just now", item.id))
        return item
    }

    override fun saveProduct(
        id: String?,
        name: String,
        brand: String,
        barcode: String,
        unit: String,
        sellingPricePaise: Long,
        unitCostPaise: Long,
        stock: Double,
        lowStockAt: Double,
        image: String,
        sku: String,
        mrpPaise: Long?,
        variant: String,
        category: String?
    ): DemoProduct? {
        val resolvedUnit = unit.ifBlank { "pc" }
        if (
            name.isBlank() || sellingPricePaise <= 0 || unitCostPaise < 0 ||
            !hasValidUnitPrecision(resolvedUnit, stock) || stock < 0.0 ||
            !hasValidUnitPrecision(resolvedUnit, lowStockAt) || lowStockAt < 0.0
        ) return null
        if (mrpPaise != null && mrpPaise < 0) return null
        if (barcode.isNotBlank() && !isValidRetailBarcode(barcode)) return null
        if (barcode.isNotBlank() && products.any { it.barcode == barcode.trim() && it.id != id && !it.archived }) return null
        val existingIndex = id?.let { value -> products.indexOfFirst { it.id == value } } ?: -1
        val previous = existingIndex.takeIf { it >= 0 }?.let { products[it] }
        val saved = DemoProduct(
            id = id ?: "p${System.nanoTime()}",
            name = name.trim(),
            brand = brand.trim(),
            barcode = barcode.trim(),
            unit = resolvedUnit,
            sellingPricePaise = sellingPricePaise,
            unitCostPaise = unitCostPaise,
            stock = stock,
            lowStockAt = lowStockAt,
            image = image.ifBlank { "📦" },
            category = category?.takeIf { it.isNotBlank() } ?: previous?.category?.takeIf { it.isNotBlank() } ?: "General",
            sku = sku.trim(),
            mrpPaise = mrpPaise,
            isLoose = resolvedUnit != "pc",
            variant = variant.trim()
        )
        if (existingIndex >= 0) {
            products[existingIndex] = saved
            val delta = saved.stock - (previous?.stock ?: saved.stock)
            if (kotlin.math.abs(delta) > 1e-9) {
                movements.add(0, DemoMovement("m${System.nanoTime()}", saved.name, "Stock count updated", delta, "Just now", saved.id))
            }
        } else {
            products.add(0, saved)
            if (saved.stock > 0.0) {
                movements.add(0, DemoMovement("m${System.nanoTime()}", saved.name, "Opening stock", saved.stock, "Just now", saved.id))
            }
        }
        return saved
    }

    override fun receiveStock(productId: String, quantity: Double, unitCostPaise: Long): Boolean =
        receiveStockBatch(productId, quantity, (unitCostPaise * quantity).roundToLong())

    override fun adjustStock(productId: String, quantityDelta: Double, reason: String): Boolean {
        val index = products.indexOfFirst { it.id == productId }
        if (index < 0) return false
        val p = products[index]
        if (!hasValidUnitPrecision(p.unit, quantityDelta) || quantityDelta == 0.0) return false
        val updated = p.stock + quantityDelta
        if (!updated.isFinite() || updated < 0.0) return false
        products[index] = p.copy(stock = updated)
        movements.add(0, DemoMovement("m${System.nanoTime()}", p.name, reason, quantityDelta, "Just now", p.id))
        return true
    }

    override fun customerByPhone(phone: String): DemoCustomer? {
        val normalized = phone.filter(Char::isDigit).takeLast(10)
        return customers.firstOrNull { it.phone.filter(Char::isDigit).takeLast(10) == normalized }
    }

    override fun getOrCreateCustomerByPhone(phone: String, name: String): DemoCustomer? {
        val normalized = phone.filter(Char::isDigit).takeLast(10)
        if (normalized.length != 10) return null
        return customerByPhone(normalized) ?: saveCustomer(name, normalized)
    }

    override fun saveCustomer(name: String, phone: String): DemoCustomer? {
        val normalized = phone.filter(Char::isDigit).takeLast(10)
        if (name.isBlank() || normalized.length != 10 || customerByPhone(normalized) != null) return null
        val customer = DemoCustomer("c${System.nanoTime()}", name.trim(), normalized, 0L, "Just now")
        customers.add(0, customer)
        return customer
    }

        private fun markAllCreditOrdersPaid(customerId: String) {
        if (customer(customerId)?.balancePaise != 0L) return
        bills.filter { it.customerId == customerId && it.method == "Udhaar" }.forEach { sale ->
            if (sale.id !in paidCreditBillIds) paidCreditBillIds.add(sale.id)
        }
    }

    override fun collectPayment(customerId: String, amountPaise: Long, paymentMethod: String): Boolean {
        if (paymentMethod !in listOf("Cash", "UPI")) return false
        val index = customers.indexOfFirst { it.id == customerId }
        if (index < 0 || amountPaise <= 0 || amountPaise > customers[index].balancePaise) return false
        val newBalance = customers[index].balancePaise - amountPaise
        customers[index] = customers[index].copy(
            balancePaise = newBalance,
            lastActivity = "Payment received just now"
        )
        customerEntries.add(0, DemoCustomerEntry("ce${System.nanoTime()}", customerId, "Collection", "Payment received ($paymentMethod)", -amountPaise, "Today · just now"))
        if (newBalance == 0L) {
            markAllCreditOrdersPaid(customerId)
        } else {
            val unpaid = bills
                .filter { it.customerId == customerId && it.method == "Udhaar" && it.id !in paidCreditBillIds }
                .asReversed()
            var covered = (unpaid.sumOf { it.totalPaise } - newBalance).coerceAtLeast(0L)
            for (sale in unpaid) {
                if (covered >= sale.totalPaise) {
                    if (sale.id !in paidCreditBillIds) paidCreditBillIds.add(sale.id)
                    covered -= sale.totalPaise
                } else {
                    break
                }
            }
        }
        return true
    }

    override fun customerAging(customerId: String): com.retailpos.app.domain.UdhaarAgingSummary {
        val cust = customer(customerId)
            ?: return com.retailpos.app.domain.UdhaarAgingPolicy.evaluate(0L, null, System.currentTimeMillis())
        val now = System.currentTimeMillis()
        val millisPerDay = 86_400_000L
        val oldestLabel = bills
            .lastOrNull { it.customerId == customerId && it.method == "Udhaar" && it.id !in paidCreditBillIds }
            ?.dateLabel ?: cust.lastActivity
        val epochMs = when {
            oldestLabel.contains("Today", ignoreCase = true) -> now
            oldestLabel.contains("Yesterday", ignoreCase = true) -> now - millisPerDay
            else -> now
        }
        return com.retailpos.app.domain.UdhaarAgingPolicy.evaluate(
            balancePaise = cust.balancePaise,
            oldestUnpaidEpochMs = epochMs,
            nowEpochMs = now
        )
    }

    
    override fun addExpense(title: String, category: String, amountPaise: Long, paymentMethod: String): Boolean {
        if (title.isBlank() || amountPaise <= 0 || paymentMethod !in listOf("Cash", "UPI", "Bank")) return false
        expenses.add(0, DemoExpense("e${System.nanoTime()}", title.trim(), category, amountPaise, "Today · just now", paymentMethod))
        return true
    }

    override fun makeJoiningCode(): String {
        val code = (100000..999999).random().toString()
        joiningCode = code
        return code
    }

    override fun joinShop(code: String): Boolean {
        // UI-only prototype: never pretend that a format-valid code grants shop access.
        // A future repository implementation must verify the invitation with the sync service.
        if (code.length != 6 || code.any { !it.isDigit() }) return false
        return false
    }

    override fun markCreditBillPaid(billId: String): Boolean {
        if (billId in paidCreditBillIds) return false
        val sale = bill(billId) ?: return false
        if (sale.method != "Udhaar" || sale.customerId == null) return false
        val customerIndex = customers.indexOfFirst { it.id == sale.customerId }
        if (customerIndex < 0) return false
        val amount = sale.totalPaise.coerceAtMost(customers[customerIndex].balancePaise)
        if (amount <= 0L) return false
        customers[customerIndex] = customers[customerIndex].copy(
            balancePaise = customers[customerIndex].balancePaise - amount,
            lastActivity = "Payment received just now"
        )
        customerEntries.add(0, DemoCustomerEntry("ce${System.nanoTime()}", sale.customerId, "Collection", "Paid · ${sale.number}", -amount, "Today · just now", sale.number))
        paidCreditBillIds.add(billId)
        markAllCreditOrdersPaid(sale.customerId)
        return true
    }

    override fun collectionsReceivedPaise(period: String): Long {
        val entries = customerEntries.filter { it.kind == "Collection" }
        val selected = when (period) {
            "Today" -> entries.filter { it.timeLabel.startsWith("Today") || it.timeLabel == "Just now" }
            "Week" -> entries.filter {
                it.timeLabel.startsWith("Today") || it.timeLabel.startsWith("Yesterday") || it.timeLabel == "Just now"
            }
            else -> entries
        }
        return selected.sumOf { (-it.amountPaise).coerceAtLeast(0L) }
    }

    override fun returnedQuantity(billId: String, productId: String): Double =
        returns.filter { it.billId == billId && it.productId == productId }.sumOf { it.quantity }

    override fun previewReturnRefund(billId: String, productId: String, quantity: Double): Long {
        val sale = bill(billId) ?: return 0L
        val line = sale.lines.firstOrNull { it.productId == productId } ?: return 0L
        if (quantity <= 0.0) return 0L
        val subtotal = sale.lines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
        val gross = (line.unitPricePaise * quantity).roundToLong()
        val discountShare = if (subtotal <= 0L) 0L else
            (sale.discountPaise.toDouble() * gross.toDouble() / subtotal.toDouble()).roundToLong()
        return (gross - discountShare).coerceAtLeast(0L)
    }

    override fun recordDemoReturn(
        billId: String,
        productId: String,
        quantity: Double,
        reason: String,
        refundMethod: String
    ): Boolean {
        val sale = bill(billId) ?: return false
        val line = sale.lines.firstOrNull { it.productId == productId } ?: return false
        if (quantity <= 0.0 || reason.isBlank()) return false
        val isUnpaidCreditBill = sale.method == "Udhaar" &&
            sale.customerId != null &&
            billId !in paidCreditBillIds
        val allowedMethods = if (isUnpaidCreditBill) {
            listOf("Udhaar reduction")
        } else {
            listOf("Cash", "UPI")
        }
        if (refundMethod !in allowedMethods) return false
        val remaining = (line.quantity - returnedQuantity(billId, productId)).coerceAtLeast(0.0)
        if (quantity > remaining + 1e-9) return false
        val refund = previewReturnRefund(billId, productId, quantity)
        returns.add(0, DemoReturn(
            id = "r${System.nanoTime()}",
            billId = billId,
            billNumber = sale.number,
            productId = productId,
            productName = line.name,
            quantity = quantity,
            unit = line.unit,
            refundPaise = refund,
            reason = reason,
            refundMethod = refundMethod,
            timeLabel = "Just now"
        ))
        val productIndex = products.indexOfFirst { it.id == productId }
        if (productIndex >= 0 && !products[productIndex].pendingSetup) {
            products[productIndex] = products[productIndex].copy(stock = products[productIndex].stock + quantity)
            movements.add(0, DemoMovement("m${System.nanoTime()}", line.name, "Customer return", quantity, "Just now", productId))
        }
        if (sale.customerId != null && refundMethod == "Udhaar reduction") {
            val customerIndex = customers.indexOfFirst { it.id == sale.customerId }
            var updatedBalance: Long? = null
            if (customerIndex >= 0) {
                updatedBalance = (customers[customerIndex].balancePaise - refund).coerceAtLeast(0L)
                customers[customerIndex] = customers[customerIndex].copy(
                    balancePaise = updatedBalance,
                    lastActivity = "Return recorded just now"
                )
            }
            customerEntries.add(0, DemoCustomerEntry("ce${System.nanoTime()}", sale.customerId, "Return", "Credit return · ${sale.number}", -refund, "Just now", sale.number))
            if (updatedBalance == 0L) markAllCreditOrdersPaid(sale.customerId)
        }
        return true
    }

    override fun isBillInPeriod(bill: DemoBill, period: String): Boolean = when (period) {
        "Today" -> bill.dateLabel == "Today"
        "Week" -> bill.dateLabel == "Today" || bill.dateLabel == "Yesterday"
        else -> true
    }

    override fun isExpenseInPeriod(expense: DemoExpense, period: String): Boolean = when (period) {
        "Today" -> expense.timeLabel.startsWith("Today")
        "Week" -> expense.timeLabel.startsWith("Today") || expense.timeLabel.startsWith("Yesterday")
        else -> true
    }

    override fun billsForPeriod(period: String): List<DemoBill> = bills.filter { isBillInPeriod(it, period) }
    override fun expensesForPeriod(period: String): List<DemoExpense> = expenses.filter { isExpenseInPeriod(it, period) }

    override fun returnedRefundPaise(periodBills: List<DemoBill>): Long {
        val ids = periodBills.map { it.id }.toSet()
        return returns.filter { it.billId in ids }.sumOf { it.refundPaise }
    }

    override fun netSalesPaise(periodBills: List<DemoBill>): Long =
        (periodBills.sumOf { it.totalPaise } - returnedRefundPaise(periodBills)).coerceAtLeast(0L)

    override fun knownCostCoveragePercent(periodBills: List<DemoBill>): Int {
        val lines = periodBills.flatMap { it.lines }
        if (lines.isEmpty()) return 100
        return ((lines.count { it.costKnown }.toDouble() / lines.size.toDouble()) * 100.0).toInt()
    }

    override fun grossProfitPaise(periodBills: List<DemoBill>): Long {
        val billIds = periodBills.map { it.id }.toSet()
        val knownProfit = periodBills.sumOf { sale ->
            val knownLines = sale.lines.filter { it.costKnown }
            val knownMargin = knownLines.sumOf { ((it.unitPricePaise - it.unitCostPaise) * it.quantity).roundToLong() }
            val knownSalesValue = knownLines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
            val allSalesValue = sale.lines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
            val discountShare = if (allSalesValue <= 0L) 0L else
                (sale.discountPaise.toDouble() * knownSalesValue.toDouble() / allSalesValue.toDouble()).roundToLong()
            knownMargin - discountShare
        }
        val returnedMargin = returns.filter { it.billId in billIds }.sumOf { item ->
            val original = bill(item.billId)?.lines?.firstOrNull { it.productId == item.productId }
            if (original == null || !original.costKnown) 0L
            else item.refundPaise - (original.unitCostPaise * item.quantity).roundToLong()
        }
        return knownProfit - returnedMargin
    }

    override fun paymentTotalPaise(periodBills: List<DemoBill>, method: String): Long {
        val ids = periodBills.map { it.id }.toSet()
        val gross = periodBills.filter { it.method == method }.sumOf { it.totalPaise }
        val refunds = returns.filter { item ->
            item.billId in ids &&
                (if (item.refundMethod == "Udhaar reduction") "Udhaar" else item.refundMethod) == method
        }.sumOf { it.refundPaise }
        return (gross - refunds).coerceAtLeast(0L)
    }

    override fun todaySalesPaise(): Long = netSalesPaise(billsForPeriod("Today"))
    override fun todayProfitPaise(): Long = grossProfitPaise(billsForPeriod("Today"))
    override fun totalReceivablePaise(): Long = customers.sumOf { it.balancePaise }
    override fun lowStockProducts(): List<DemoProduct> = products.filter { !it.archived && !it.pendingSetup && it.stock <= it.lowStockAt }

    override fun bestSellerDetails(periodBills: List<DemoBill>): List<DemoBestSeller> {
        val periodBillIds = periodBills.map { it.id }.toSet()
        val allLines = periodBills.flatMap { sale -> sale.lines.map { sale to it } }
        return allLines.groupBy { it.second.productId }.mapNotNull { (productId, entries) ->
            val product = product(productId) ?: return@mapNotNull null
            val soldQuantity = entries.sumOf { it.second.quantity }
            val grossRevenue = entries.sumOf { (it.second.unitPricePaise * it.second.quantity).roundToLong() }
            val allocatedDiscount = entries.sumOf { (sale, line) ->
                val saleGross = sale.lines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
                val lineGross = (line.unitPricePaise * line.quantity).roundToLong()
                if (saleGross <= 0L) 0L else
                    (sale.discountPaise.toDouble() * lineGross.toDouble() / saleGross.toDouble()).roundToLong()
            }
            val knownProfit = entries.sumOf { (sale, line) ->
                if (!line.costKnown) 0L else {
                    val saleGross = sale.lines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
                    val lineGross = (line.unitPricePaise * line.quantity).roundToLong()
                    val lineDiscount = if (saleGross <= 0L) 0L else
                        (sale.discountPaise.toDouble() * lineGross.toDouble() / saleGross.toDouble()).roundToLong()
                    ((line.unitPricePaise - line.unitCostPaise) * line.quantity).roundToLong() - lineDiscount
                }
            }
            val returned = returns.filter { it.productId == productId && it.billId in periodBillIds }
            val returnedQuantity = returned.sumOf { it.quantity }
            val returnedRevenue = returned.sumOf { it.refundPaise }
            val returnedProfit = returned.sumOf { item ->
                val original = bill(item.billId)?.lines?.firstOrNull { it.productId == productId }
                if (original == null || !original.costKnown) 0L
                else item.refundPaise - (original.unitCostPaise * item.quantity).roundToLong()
            }
            val quantity = (soldQuantity - returnedQuantity).coerceAtLeast(0.0)
            if (quantity <= 0.0) return@mapNotNull null
            DemoBestSeller(
                product = product,
                quantity = quantity,
                revenuePaise = (grossRevenue - allocatedDiscount - returnedRevenue).coerceAtLeast(0L),
                profitPaise = knownProfit - returnedProfit
            )
        }.sortedByDescending { it.quantity }
    }
    override fun bestSellers(): List<Pair<DemoProduct, Double>> =
        bestSellerDetails().map { it.product to it.quantity }

    override fun configureOwnerPin(phone: String, pin: String): Boolean {
        val cleanPhone = if (phone.isBlank()) {
            ownerPhone.ifBlank { shopPhone }
        } else {
            com.retailpos.app.domain.RetailUnits.normalizePhone10Digits(phone) ?: return false
        }
        if (pin.length != 4) return false
        ownerPhone = cleanPhone
        pinConfigured = true
        return true
    }

    override fun updateShopIdentity(name: String, phone: String) {
        shopName = name.trim()
        shopPhone = phone.trim()
        setupComplete = true
    }

    override fun updateReceiptPreferences(header: String, footer: String) {
        receiptHeader = header.trim()
        receiptFooter = footer.trim()
    }

    override fun setAppLockEnabled(enabled: Boolean, verificationPin: String): Boolean = false
    override fun changeOwnerPin(currentPin: String, newPin: String): Boolean = false
    override fun verifyAppLockPin(pin: String): Boolean = true
    override fun unlockWithDeviceCredential() {}
    override fun resetPinWithDeviceCredential(newPin: String): Boolean = false
    override fun createEncryptedBackupBytes(passphrase: String): ByteArray = ByteArray(0)
    override fun restoreFromEncryptedBackupBytes(encryptedBytes: ByteArray, passphrase: String) {}
    override fun restoreVerifiedSnapshot(snapshot: com.retailpos.app.security.BackupSnapshot) {}
}

fun moneyPaise(value: Long): String = RetailMoney.formatPaise(value)

fun formatRupeesInput(paise: Long): String = RetailMoney.formatRupeesInput(paise)

fun quantityLabel(value: Double): String = RetailUnits.formatQuantity(value)
