package com.retailpos.app.ui

import androidx.compose.runtime.snapshots.SnapshotStateList

/**
 * Shared UI state contract implemented by both the in-memory [RetailMockStore] (for UI preview tests)
 * and [com.retailpos.app.data.RoomRetailStore] (for production Room persistence).
 */
interface RetailStoreContract {
    val isPrototypePreview: Boolean

    var shopName: String
    var shopPhone: String
    var receiptHeader: String
    var receiptFooter: String
    var setupComplete: Boolean
    var ownerPhone: String
    var pinConfigured: Boolean
    var tutorialSeen: Boolean
    var selectedLanguage: String
    var joiningCode: String?
    var joinedShopCode: String?
    var trialDaysRemaining: Int
    var searchQuery: String
    var lastReceiptId: String?
    var billDiscountPaise: Long
    var sellNotice: String?
    var shopUpiVpa: String

    val appLockEnabled: Boolean
    val isAppLocked: Boolean
    val pinLockCooldownRemainingMs: Long

    val products: SnapshotStateList<DemoProduct>
    val customers: SnapshotStateList<DemoCustomer>
    val cart: SnapshotStateList<DemoCartLine>
    val returns: SnapshotStateList<DemoReturn>
    val paidCreditBillIds: SnapshotStateList<String>
    val customerEntries: SnapshotStateList<DemoCustomerEntry>
    val bills: SnapshotStateList<DemoBill>
    val expenses: SnapshotStateList<DemoExpense>
    val movements: SnapshotStateList<DemoMovement>

    fun product(id: String): DemoProduct?
    fun archiveProduct(id: String): Boolean
    fun customer(id: String): DemoCustomer?
    fun bill(id: String): DemoBill?
    fun filteredProducts(query: String = searchQuery): List<DemoProduct>

    fun addToCart(productId: String): Boolean
    fun addScannedProductToCart(productId: String): Boolean
    fun setCartQuantity(productId: String, quantity: Double): Boolean
    fun removeFromCart(productId: String)
    fun clearCart()
    fun cartSubtotalPaise(): Long
    fun setBillDiscountPaise(value: Long): Boolean
    fun cartTotalPaise(): Long
    fun completeDemoSale(method: String, customerId: String? = null): DemoBill?

    fun updateProductSellingPrice(productId: String, sellingPricePaise: Long): Boolean
    fun productByBarcode(barcode: String): DemoProduct?
    fun productBarcodes(productId: String): List<String>
    fun addProductBarcodeAlias(productId: String, barcode: String): Boolean
    fun createPendingBarcodeProduct(name: String, barcode: String, sellingPricePaise: Long): DemoProduct?
    fun pendingProducts(): List<DemoProduct>
    fun pendingProductByBarcode(barcode: String): DemoProduct?
    fun completePendingProduct(productId: String, purchasePricePerPiecePaise: Long, remainingStock: Double): Boolean
    fun receiveStockBatch(productId: String, quantity: Double, totalPurchaseCostPaise: Long): Boolean
    fun findLooseProduct(name: String, unit: String): DemoProduct?
    fun addLooseProduct(
        name: String,
        unit: String,
        quantity: Double,
        totalPurchaseCostPaise: Long,
        sellingPricePaise: Long
    ): DemoProduct?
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
        mrpPaise: Long? = null,
        variant: String = "",
        category: String? = null
    ): DemoProduct?
    fun receiveStock(productId: String, quantity: Double, unitCostPaise: Long): Boolean
    fun adjustStock(productId: String, quantityDelta: Double, reason: String): Boolean

    fun customerByPhone(phone: String): DemoCustomer?
    fun getOrCreateCustomerByPhone(phone: String, name: String = "Customer"): DemoCustomer?
    fun saveCustomer(name: String, phone: String): DemoCustomer?
    fun collectPayment(customerId: String, amountPaise: Long, paymentMethod: String = "Cash"): Boolean
    fun customerAging(customerId: String): com.retailpos.app.domain.UdhaarAgingSummary
    fun addExpense(title: String, category: String, amountPaise: Long, paymentMethod: String = "Cash"): Boolean
    fun makeJoiningCode(): String
    fun joinShop(code: String): Boolean
    fun markCreditBillPaid(billId: String): Boolean
    fun collectionsReceivedPaise(period: String): Long

    fun returnedQuantity(billId: String, productId: String): Double
    fun previewReturnRefund(billId: String, productId: String, quantity: Double): Long
    fun recordDemoReturn(
        billId: String,
        productId: String,
        quantity: Double,
        reason: String,
        refundMethod: String
    ): Boolean

    fun isBillInPeriod(bill: DemoBill, period: String): Boolean
    fun billsForPeriod(period: String): List<DemoBill>
    fun isExpenseInPeriod(expense: DemoExpense, period: String): Boolean
    fun expensesForPeriod(period: String): List<DemoExpense>
    fun returnedRefundPaise(periodBills: List<DemoBill>): Long
    fun netSalesPaise(periodBills: List<DemoBill>): Long
    fun knownCostCoveragePercent(periodBills: List<DemoBill>): Int
    fun grossProfitPaise(periodBills: List<DemoBill>): Long
    fun paymentTotalPaise(periodBills: List<DemoBill>, method: String): Long
    fun todaySalesPaise(): Long
    fun todayProfitPaise(): Long
    fun totalReceivablePaise(): Long
    fun lowStockProducts(): List<DemoProduct>
    fun bestSellerDetails(periodBills: List<DemoBill> = bills): List<DemoBestSeller>
    fun bestSellers(): List<Pair<DemoProduct, Double>>

    fun configureOwnerPin(phone: String, pin: String): Boolean
    fun updateShopIdentity(name: String, phone: String)
    fun updateReceiptPreferences(header: String, footer: String)
    fun setAppLockEnabled(enabled: Boolean, verificationPin: String): Boolean
    fun changeOwnerPin(currentPin: String, newPin: String): Boolean
    fun verifyAppLockPin(pin: String): Boolean
    fun lockApp() {}
    fun unlockWithDeviceCredential()
    fun resetPinWithDeviceCredential(newPin: String): Boolean
    fun createEncryptedBackupBytes(passphrase: String): ByteArray
    fun restoreFromEncryptedBackupBytes(encryptedBytes: ByteArray, passphrase: String)
    fun restoreVerifiedSnapshot(snapshot: com.retailpos.app.security.BackupSnapshot)
    suspend fun restoreVerifiedSnapshotAsync(snapshot: com.retailpos.app.security.BackupSnapshot) {
        restoreVerifiedSnapshot(snapshot)
    }
    fun refreshFromStore()
}
