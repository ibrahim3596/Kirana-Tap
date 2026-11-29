package com.retailpos.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    val archived: Boolean = false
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
    val unitCostPaise: Long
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
    val timeLabel: String
)

data class DemoMovement(
    val id: String,
    val productName: String,
    val description: String,
    val quantity: Double,
    val timeLabel: String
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

/**
 * In-memory UI prototype only. Nothing in this class is durable or a production financial record.
 * The later data stage will replace this provider with tested Room-backed repositories.
 */
class RetailMockStore {
    var shopName by mutableStateOf("Your Shop")
    var shopPhone by mutableStateOf("")
    var receiptHeader by mutableStateOf("")
    var receiptFooter by mutableStateOf("Thank you for shopping with us!")
    var setupComplete by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var lastReceiptId by mutableStateOf<String?>(null)
    var billDiscountPaise by mutableStateOf(0L)

    val products = mutableStateListOf(
        DemoProduct("p1", "Maggi 2-Minute Noodles", "Maggi", "8901058001234", "pc", 1400, 1050, 113.0, 12.0, "🍜", "Packaged"),
        DemoProduct("p2", "Peanut Butter", "Pintola", "8906090001234", "pc", 29900, 24200, 3.0, 8.0, "🥜", "Packaged"),
        DemoProduct("p3", "Basmati Rice", "India Gate", "8901057001234", "kg", 12000, 9800, 24.5, 5.0, "🍚", "Loose"),
        DemoProduct("p4", "Coconut", "Fresh", "", "kg", 48000, 39000, 12.0, 3.0, "🥥", "Loose"),
        DemoProduct("p5", "Dark Fantasy Bourbon", "Sunfeast", "8901725186302", "pc", 3000, 2250, 54.0, 10.0, "🍪", "Packaged"),
        DemoProduct("p6", "Uji Coconut Water", "Uji", "8906012345678", "pc", 6000, 4500, 15.0, 5.0, "🥤", "Packaged"),
        DemoProduct("p7", "Potato", "Fresh", "", "kg", 3000, 1900, 18.0, 4.0, "🥔", "Loose"),
        DemoProduct("p8", "Jimjam Pops", "Sunfeast", "8901725186326", "pc", 2000, 1450, 142.0, 15.0, "🍭", "Packaged"),
        DemoProduct("p9", "Moong Dal", "Local", "", "kg", 65000, 56000, 9.0, 3.0, "🫘", "Loose")
    )

    val customers = mutableStateListOf(
        DemoCustomer("c1", "Manoj Kumar", "9423401122", 25300, "Today"),
        DemoCustomer("c2", "Manisha Shah", "9403512233", 11800, "Yesterday"),
        DemoCustomer("c3", "Prakash Rao", "9822771122", 0, "2 days ago"),
        DemoCustomer("c4", "Sheety Uncle", "9766503311", 6500, "18 Nov")
    )

    val cart = mutableStateListOf<DemoCartLine>()

    val returns = mutableStateListOf<DemoReturn>()

    val bills = mutableStateListOf(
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

    val expenses = mutableStateListOf(
        DemoExpense("e1", "Shop electricity", "Utilities", 125000, "Today · 9:10 AM"),
        DemoExpense("e2", "Tea and snacks", "Daily", 8500, "Yesterday")
    )

    val movements = mutableStateListOf(
        DemoMovement("m1", "Maggi 2-Minute Noodles", "Stock received", 24.0, "Today · 9:05 AM"),
        DemoMovement("m2", "Peanut Butter", "Sale", -1.0, "Today · 12:56 PM"),
        DemoMovement("m3", "Basmati Rice", "Sale", -1.5, "Today · 12:42 PM")
    )

    fun product(id: String): DemoProduct? = products.firstOrNull { it.id == id }

    fun archiveProduct(id: String): Boolean {
        val index = products.indexOfFirst { it.id == id }
        if (index < 0) return false
        products[index] = products[index].copy(archived = true)
        return true
    }
    fun customer(id: String): DemoCustomer? = customers.firstOrNull { it.id == id }
    fun bill(id: String): DemoBill? = bills.firstOrNull { it.id == id }

    fun filteredProducts(query: String = searchQuery): List<DemoProduct> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return products.filterNot { it.archived }
        return products.filter { !it.archived &&
            it.name.lowercase(Locale.ROOT).contains(q) ||
                it.brand.lowercase(Locale.ROOT).contains(q) ||
                it.sku.lowercase(Locale.ROOT).contains(q) ||
                it.barcode.contains(q)
        }
    }

    fun addToCart(productId: String): Boolean {
        val p = product(productId) ?: return false
        val current = cart.firstOrNull { it.productId == productId }?.quantity ?: 0.0
        if (current + 1.0 > p.stock) return false
        val index = cart.indexOfFirst { it.productId == productId }
        if (index >= 0) cart[index] = cart[index].copy(quantity = cart[index].quantity + 1.0)
        else cart.add(DemoCartLine(productId, 1.0))
        return true
    }

    fun setCartQuantity(productId: String, quantity: Double): Boolean {
        val p = product(productId) ?: return false
        if (quantity <= 0.0) {
            cart.removeAll { it.productId == productId }
            billDiscountPaise = billDiscountPaise.coerceAtMost(cartSubtotalPaise())
            return true
        }
        if (quantity > p.stock) return false
        val index = cart.indexOfFirst { it.productId == productId }
        if (index < 0) return false
        cart[index] = cart[index].copy(quantity = quantity)
        billDiscountPaise = billDiscountPaise.coerceAtMost(cartSubtotalPaise())
        return true
    }

    fun removeFromCart(productId: String) {
        cart.removeAll { it.productId == productId }
        billDiscountPaise = billDiscountPaise.coerceAtMost(cartSubtotalPaise())
    }

    fun clearCart() {
        cart.clear()
        billDiscountPaise = 0L
    }

    fun cartSubtotalPaise(): Long = cart.sumOf { line ->
        val p = product(line.productId)
        if (p == null) 0L else (p.sellingPricePaise * line.quantity).roundToLong()
    }

    fun setBillDiscountPaise(value: Long): Boolean {
        if (value < 0L || value > cartSubtotalPaise()) return false
        billDiscountPaise = value
        return true
    }

    fun cartTotalPaise(): Long = (cartSubtotalPaise() - billDiscountPaise).coerceAtLeast(0L)

    fun completeDemoSale(method: String, customerId: String? = null): DemoBill? {
        if (cart.isEmpty()) return null
        if (method == "Udhaar" && customerId == null) return null
        val lines = cart.mapNotNull { line ->
            val p = product(line.productId) ?: return@mapNotNull null
            if (line.quantity > p.stock) return null
            DemoBillLine(p.id, p.name, line.quantity, p.unit, p.sellingPricePaise, p.unitCostPaise)
        }
        if (lines.size != cart.size) return null
        lines.forEach { line ->
            val index = products.indexOfFirst { it.id == line.productId }
            if (index >= 0) {
                products[index] = products[index].copy(stock = (products[index].stock - line.quantity).coerceAtLeast(0.0))
                movements.add(0, DemoMovement("m${System.nanoTime()}", line.name, "Sale", -line.quantity, "Just now"))
            }
        }
        val subtotal = lines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() }
        val discount = billDiscountPaise.coerceAtMost(subtotal)
        val total = (subtotal - discount).coerceAtLeast(0L)
        val profit = (lines.sumOf { ((it.unitPricePaise - it.unitCostPaise) * it.quantity).roundToLong() } - discount).coerceAtLeast(0L)
        val id = "b${System.nanoTime()}"
        val bill = DemoBill(
            id = id,
            number = "DEMO-${(bills.size + 1049)}",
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
        }
        clearCart()
        lastReceiptId = id
        return bill
    }

    fun saveProduct(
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
        sku: String = "",
        mrpPaise: Long? = null
    ): DemoProduct? {
        if (name.isBlank() || sellingPricePaise < 0 || unitCostPaise < 0 || stock < 0 || lowStockAt < 0) return null
        if (mrpPaise != null && mrpPaise < 0) return null
        if (barcode.isNotBlank() && products.any { it.barcode == barcode.trim() && it.id != id && !it.archived }) return null
        val existingIndex = id?.let { value -> products.indexOfFirst { it.id == value } } ?: -1
        val saved = DemoProduct(
            id = id ?: "p${System.nanoTime()}",
            name = name.trim(),
            brand = brand.trim(),
            barcode = barcode.trim(),
            unit = unit.ifBlank { "pc" },
            sellingPricePaise = sellingPricePaise,
            unitCostPaise = unitCostPaise,
            stock = stock,
            lowStockAt = lowStockAt,
            image = image.ifBlank { "📦" },
            category = if (unit == "pc") "Packaged" else "Loose",
            sku = sku.trim(),
            mrpPaise = mrpPaise
        )
        if (existingIndex >= 0) products[existingIndex] = saved else products.add(0, saved)
        return saved
    }

    fun receiveStock(productId: String, quantity: Double, unitCostPaise: Long): Boolean {
        val index = products.indexOfFirst { it.id == productId }
        if (index < 0 || quantity <= 0.0 || unitCostPaise < 0) return false
        val p = products[index]
        val newStock = p.stock + quantity
        val newCost = if (newStock <= 0.0) unitCostPaise else
            ((p.unitCostPaise * p.stock + unitCostPaise * quantity) / newStock).roundToLong()
        products[index] = p.copy(stock = newStock, unitCostPaise = newCost)
        movements.add(0, DemoMovement("m${System.nanoTime()}", p.name, "Stock received", quantity, "Just now"))
        return true
    }

    fun adjustStock(productId: String, quantityDelta: Double, reason: String): Boolean {
        val index = products.indexOfFirst { it.id == productId }
        if (index < 0) return false
        val p = products[index]
        val updated = p.stock + quantityDelta
        if (updated < 0.0) return false
        products[index] = p.copy(stock = updated)
        movements.add(0, DemoMovement("m${System.nanoTime()}", p.name, reason, quantityDelta, "Just now"))
        return true
    }

    fun saveCustomer(name: String, phone: String): DemoCustomer? {
        if (name.isBlank() || phone.isBlank()) return null
        val customer = DemoCustomer("c${System.nanoTime()}", name.trim(), phone.trim(), 0L, "Just now")
        customers.add(0, customer)
        return customer
    }

    fun collectPayment(customerId: String, amountPaise: Long): Boolean {
        val index = customers.indexOfFirst { it.id == customerId }
        if (index < 0 || amountPaise <= 0 || amountPaise > customers[index].balancePaise) return false
        customers[index] = customers[index].copy(
            balancePaise = customers[index].balancePaise - amountPaise,
            lastActivity = "Payment received just now"
        )
        return true
    }

    fun addExpense(title: String, category: String, amountPaise: Long): Boolean {
        if (title.isBlank() || amountPaise <= 0) return false
        expenses.add(0, DemoExpense("e${System.nanoTime()}", title.trim(), category, amountPaise, "Today · just now"))
        return true
    }

    fun returnedQuantity(billId: String, productId: String): Double =
        returns.filter { it.billId == billId && it.productId == productId }.sumOf { it.quantity }

    fun recordDemoReturn(
        billId: String,
        productId: String,
        quantity: Double,
        reason: String,
        refundMethod: String
    ): Boolean {
        val bill = bill(billId) ?: return false
        val originalLine = bill.lines.firstOrNull { it.productId == productId } ?: return false
        if (quantity <= 0.0 || reason.isBlank()) return false
        if (refundMethod !in listOf("Cash", "UPI", "Udhaar reduction")) return false
        val alreadyReturned = returnedQuantity(billId, productId)
        val remaining = (originalLine.quantity - alreadyReturned).coerceAtLeast(0.0)
        if (quantity > remaining + 1e-9) return false
        if (refundMethod == "Udhaar reduction" && bill.customerId == null) return false
        val refund = (originalLine.unitPricePaise * quantity).roundToLong()
        returns.add(
            0,
            DemoReturn(
                id = "r${System.nanoTime()}",
                billId = billId,
                billNumber = bill.number,
                productId = productId,
                productName = originalLine.name,
                quantity = quantity,
                unit = originalLine.unit,
                refundPaise = refund,
                reason = reason,
                refundMethod = refundMethod,
                timeLabel = "Just now"
            )
        )
        val index = products.indexOfFirst { it.id == productId }
        if (index >= 0) {
            products[index] = products[index].copy(stock = products[index].stock + quantity)
            movements.add(0, DemoMovement("m${System.nanoTime()}", originalLine.name, "Customer return", quantity, "Just now"))
        }
        if (bill.customerId != null) {
            val customerIndex = customers.indexOfFirst { it.id == bill.customerId }
            if (customerIndex >= 0) {
                customers[customerIndex] = customers[customerIndex].copy(
                    balancePaise = (customers[customerIndex].balancePaise - refund).coerceAtLeast(0L),
                    lastActivity = "Return recorded just now"
                )
            }
        }
        return true
    }

        fun todaySalesPaise(): Long = bills.filter { it.dateLabel == "Today" }.sumOf { it.totalPaise }
    fun todayProfitPaise(): Long = bills.filter { it.dateLabel == "Today" }.sumOf { it.profitPaise }
    fun totalReceivablePaise(): Long = customers.sumOf { it.balancePaise }
    fun lowStockProducts(): List<DemoProduct> = products.filter { it.stock <= it.lowStockAt }
    fun bestSellerDetails(): List<DemoBestSeller> =
        bills.flatMap { it.lines }.groupBy { it.productId }.mapNotNull { (id, lines) ->
            val product = product(id) ?: return@mapNotNull null
            DemoBestSeller(
                product = product,
                quantity = lines.sumOf { it.quantity },
                revenuePaise = lines.sumOf { (it.unitPricePaise * it.quantity).roundToLong() },
                profitPaise = lines.sumOf { ((it.unitPricePaise - it.unitCostPaise) * it.quantity).roundToLong() }
            )
        }.sortedByDescending { it.quantity }

    fun bestSellers(): List<Pair<DemoProduct, Double>> =
        bestSellerDetails().map { it.product to it.quantity }
}

fun moneyPaise(value: Long): String =
    "₹" + String.format(Locale("en", "IN"), "%,.2f", value / 100.0).removeSuffix(".00")

fun quantityLabel(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.getDefault(), "%.2f", value)
