package com.retailpos.app.data

import androidx.room.InvalidationTracker
import com.retailpos.app.cloud.SyncOutboxWriter
import com.retailpos.app.database.ActiveCartLineEntity
import com.retailpos.app.database.ActiveCartMetaEntity
import com.retailpos.app.database.CartDao
import com.retailpos.app.database.CustomerDao
import com.retailpos.app.database.CustomerEntity
import com.retailpos.app.database.CustomerLedgerEntryEntity
import com.retailpos.app.database.ExpenseDao
import com.retailpos.app.database.ExpenseEntity
import com.retailpos.app.database.ProductBarcodeEntity
import com.retailpos.app.database.ProductDao
import com.retailpos.app.database.ProductEntity
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.ReturnDao
import com.retailpos.app.database.ReturnEntity
import com.retailpos.app.database.SaleBillEntity
import com.retailpos.app.database.SaleBillLineEntity
import com.retailpos.app.database.SaleDao
import com.retailpos.app.database.SaleWithLines
import com.retailpos.app.database.ShopProfileDao
import com.retailpos.app.database.ShopProfileEntity
import com.retailpos.app.database.StockMovementEntity
import com.retailpos.app.database.SyncDao
import com.retailpos.app.database.SyncOutboxEntity
import com.retailpos.app.database.SyncStateEntity
import com.retailpos.app.security.BackupShopProfile
import com.retailpos.app.security.BackupSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryRetailDb : RetailPosDatabase() {
    var profile: ShopProfileEntity? = null
    val productsMap = linkedMapOf<String, ProductEntity>()
    val barcodesMap = linkedMapOf<String, ProductBarcodeEntity>()
    val movementsMap = linkedMapOf<String, StockMovementEntity>()
    val customersMap = linkedMapOf<String, CustomerEntity>()
    val ledgerMap = linkedMapOf<String, CustomerLedgerEntryEntity>()
    val billsMap = linkedMapOf<String, SaleBillEntity>()
    val linesMap = linkedMapOf<String, SaleBillLineEntity>()
    val returnsMap = linkedMapOf<String, ReturnEntity>()
    val expensesMap = linkedMapOf<String, ExpenseEntity>()
    val cartLinesMap = linkedMapOf<String, ActiveCartLineEntity>()
    var cartMeta: ActiveCartMetaEntity? = null
    val outboxMap = linkedMapOf<String, SyncOutboxEntity>()
    val syncStateMap = linkedMapOf<String, String>()

    override fun runInTransaction(body: Runnable) {
        body.run()
    }

    override fun <V> runInTransaction(body: java.util.concurrent.Callable<V>): V = body.call()

    override fun shopProfileDao() = object : ShopProfileDao {
        override fun getProfile() = profile
        override fun upsert(profile: ShopProfileEntity) { this@InMemoryRetailDb.profile = profile }
        override fun clearAll() { profile = null }
    }

    override fun productDao() = object : ProductDao {
        override fun getAllProducts() = productsMap.values.sortedByDescending { it.sortOrder }
        override fun getById(id: String) = productsMap[id]
        override fun getAllBarcodes() = barcodesMap.values.toList()
        override fun findActiveByAliasBarcode(barcode: String) =
            barcodesMap[barcode]?.let { productsMap[it.productId] }?.takeIf { !it.archived }
        override fun maxSortOrder() = productsMap.values.maxOfOrNull { it.sortOrder } ?: 0L
        override fun upsertProduct(product: ProductEntity) { productsMap[product.id] = product }
        override fun insertAllProducts(products: List<ProductEntity>) { products.forEach { productsMap[it.id] = it } }
        override fun upsertBarcode(alias: ProductBarcodeEntity) { barcodesMap[alias.barcode] = alias }
        override fun insertAllBarcodes(aliases: List<ProductBarcodeEntity>) { aliases.forEach { barcodesMap[it.barcode] = it } }
        override fun deleteBarcodesForProduct(productId: String) {
            barcodesMap.entries.removeAll { it.value.productId == productId }
        }
        override fun getAllMovements() = movementsMap.values.sortedByDescending { it.sortOrder }
        override fun maxMovementSortOrder() = movementsMap.values.maxOfOrNull { it.sortOrder } ?: 0L
        override fun hasMovement(id: String) = movementsMap.containsKey(id)
        override fun insertMovement(movement: StockMovementEntity) { movementsMap[movement.id] = movement }
        override fun insertAllMovements(movements: List<StockMovementEntity>) { movements.forEach { movementsMap[it.id] = it } }
        override fun clearAllMovements() { movementsMap.clear() }
        override fun clearAllBarcodes() { barcodesMap.clear() }
        override fun clearAllProducts() { productsMap.clear() }
    }

    override fun customerDao() = object : CustomerDao {
        override fun getAllCustomers() = customersMap.values.sortedByDescending { it.sortOrder }
        override fun getById(id: String) = customersMap[id]
        override fun findByPhone(phone: String) = customersMap.values.firstOrNull { it.phone == phone }
        override fun maxSortOrder() = customersMap.values.maxOfOrNull { it.sortOrder } ?: 0L
        override fun upsert(customer: CustomerEntity) { customersMap[customer.id] = customer }
        override fun insertAll(customers: List<CustomerEntity>) { customers.forEach { customersMap[it.id] = it } }
        override fun getAllLedgerEntries() = ledgerMap.values.sortedByDescending { it.sortOrder }
        override fun maxLedgerSortOrder() = ledgerMap.values.maxOfOrNull { it.sortOrder } ?: 0L
        override fun hasLedgerEntry(id: String) = ledgerMap.containsKey(id)
        override fun insertLedgerEntry(entry: CustomerLedgerEntryEntity) { ledgerMap[entry.id] = entry }
        override fun insertAllLedgerEntries(entries: List<CustomerLedgerEntryEntity>) { entries.forEach { ledgerMap[it.id] = it } }
        override fun clearAllLedgerEntries() { ledgerMap.clear() }
        override fun clearAllCustomers() { customersMap.clear() }
    }

    override fun saleDao() = object : SaleDao {
        private fun withLines(bill: SaleBillEntity) =
            SaleWithLines(bill, linesMap.values.filter { it.billId == bill.id }.sortedBy { it.lineIndex })
        override fun getAllSalesWithLines() = billsMap.values.sortedByDescending { it.sortOrder }.map { withLines(it) }
        override fun findByCheckoutToken(token: String) =
            billsMap.values.firstOrNull { it.clientCheckoutToken == token }?.let { withLines(it) }
        override fun findById(id: String) = billsMap[id]?.let { withLines(it) }
        override fun maxSortOrder() = billsMap.values.maxOfOrNull { it.sortOrder } ?: 0L
        override fun insertBill(bill: SaleBillEntity) { billsMap[bill.id] = bill }
        override fun updateBill(bill: SaleBillEntity) { billsMap[bill.id] = bill }
        override fun insertAllBills(bills: List<SaleBillEntity>) { bills.forEach { billsMap[it.id] = it } }
        override fun insertLines(lines: List<SaleBillLineEntity>) { lines.forEach { linesMap[it.id] = it } }
        override fun updateLine(line: SaleBillLineEntity) { linesMap[line.id] = line }
        override fun markCustomerCreditBillsPaid(customerId: String) {
            billsMap.replaceAll { _, bill ->
                if (bill.customerId == customerId && bill.method == "Udhaar") bill.copy(isCreditPaid = true) else bill
            }
        }
        override fun markBillPaid(billId: String) {
            billsMap[billId]?.let { billsMap[billId] = it.copy(isCreditPaid = true) }
        }
        override fun clearAllLines() { linesMap.clear() }
        override fun clearAllBills() { billsMap.clear() }
    }

    override fun returnDao() = object : ReturnDao {
        override fun getAllReturns() = returnsMap.values.sortedByDescending { it.sortOrder }
        override fun getReturnsForBill(billId: String) = returnsMap.values.filter { it.billId == billId }
        override fun returnedQuantity(billId: String, productId: String) =
            returnsMap.values.filter { it.billId == billId && it.productId == productId }.sumOf { it.quantity }
        override fun maxSortOrder() = returnsMap.values.maxOfOrNull { it.sortOrder } ?: 0L
        override fun insert(entity: ReturnEntity) { returnsMap[entity.id] = entity }
        override fun insertAll(entities: List<ReturnEntity>) { entities.forEach { returnsMap[it.id] = it } }
        override fun clearAll() { returnsMap.clear() }
    }

    override fun expenseDao() = object : ExpenseDao {
        override fun getAllExpenses() = expensesMap.values.sortedByDescending { it.sortOrder }
        override fun maxSortOrder() = expensesMap.values.maxOfOrNull { it.sortOrder } ?: 0L
        override fun insert(expense: ExpenseEntity) { expensesMap[expense.id] = expense }
        override fun insertAll(expenses: List<ExpenseEntity>) { expenses.forEach { expensesMap[it.id] = it } }
        override fun clearAll() { expensesMap.clear() }
    }

    override fun cartDao() = object : CartDao {
        override fun getCartLines() = cartLinesMap.values.sortedBy { it.lineOrder }
        override fun getCartMeta() = cartMeta
        override fun maxLineOrder() = cartLinesMap.values.maxOfOrNull { it.lineOrder } ?: 0L
        override fun upsertLine(line: ActiveCartLineEntity) { cartLinesMap[line.productId] = line }
        override fun insertAllLines(lines: List<ActiveCartLineEntity>) { lines.forEach { cartLinesMap[it.productId] = it } }
        override fun deleteLine(productId: String) { cartLinesMap.remove(productId) }
        override fun clearLines() { cartLinesMap.clear() }
        override fun upsertMeta(meta: ActiveCartMetaEntity) { cartMeta = meta }
        override fun clearMeta() { cartMeta = null }
    }

    override fun syncDao() = object : SyncDao {
        override fun enqueue(item: SyncOutboxEntity) { outboxMap[item.id] = item }
        override fun pending(limit: Int, maxAttempts: Int) =
            outboxMap.values.filter { it.attempts < maxAttempts }.sortedBy { it.createdAtEpochMs }.take(limit)
        override fun pendingCount() = outboxMap.size
        override fun deadLetterCount(maxAttempts: Int) = outboxMap.values.count { it.attempts >= maxAttempts }
        override fun deleteByIds(ids: List<String>) { ids.forEach { outboxMap.remove(it) } }
        override fun markFailed(id: String, error: String) {
            outboxMap[id]?.let { outboxMap[id] = it.copy(attempts = it.attempts + 1, lastError = error) }
        }
        override fun markPermanentlyFailed(id: String, error: String, maxAttempts: Int) {
            outboxMap[id]?.let { outboxMap[id] = it.copy(attempts = maxAttempts, lastError = error) }
        }
        override fun putState(state: SyncStateEntity) { syncStateMap[state.key] = state.value }
        override fun getState(key: String) = syncStateMap[key]
        override fun clearState(key: String) { syncStateMap.remove(key) }
        override fun clearPullAndLwwCursors() {
            syncStateMap.keys.removeAll { it.startsWith("last_pull_") || it.startsWith("lww_") }
        }
        override fun clearOutbox() { outboxMap.clear() }
        override fun clearAllState() { syncStateMap.clear() }
    }

    override fun clearAllTables() = Unit
    override fun createInvalidationTracker(): InvalidationTracker = error("Not used")
}

class RoomDataAndAccountingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun pinLockoutUsesExponentialBackoffAndMonotonicClock() {
        assertEquals(0L, PinLockoutPolicy.lockoutDurationMs(4))
        assertEquals(30_000L, PinLockoutPolicy.lockoutDurationMs(5))
        assertEquals(30_000L, PinLockoutPolicy.lockoutDurationMs(6))
        assertEquals(120_000L, PinLockoutPolicy.lockoutDurationMs(7))
        assertEquals(120_000L, PinLockoutPolicy.lockoutDurationMs(8))
        assertEquals(600_000L, PinLockoutPolicy.lockoutDurationMs(9))
        assertEquals(600_000L, PinLockoutPolicy.lockoutDurationMs(10))
        assertEquals(1_800_000L, PinLockoutPolicy.lockoutDurationMs(11))
        assertEquals(1_800_000L, PinLockoutPolicy.lockoutDurationMs(20))

        // Advancing wall clock by 1 hour while monotonic clock only advances 5s keeps lockout active
        val remaining = PinLockoutPolicy.initialCooldownRemainingMs(
            elapsedNow = 105_000L,
            wallNow = 1_000_000L + 3_600_000L,
            savedElapsedDeadline = 130_000L,
            savedWallUntil = 1_030_000L,
            savedRemaining = 30_000L,
        )
        assertEquals(25_000L, remaining)
    }

    @Test
    fun fifoPaymentDoesNotMisattributeNewerBillReturnToOlderBill() {
        val billOld = SaleBillEntity("b1", "t1", "INV-1", "Udhaar", "c1", 1000L, 200L, 0L, false, 1000L, 1L)
        val billNew = SaleBillEntity("b2", "t2", "INV-2", "Udhaar", "c1", 1000L, 200L, 0L, false, 2000L, 2L)

        // Customer returned ₹600 on billNew, so billOld due=1000, billNew due=400, total balance=1400.
        // Customer pays ₹200 -> newBalance = 1200. Neither bill should be marked paid!
        val dues = listOf(
            billOld to netBillDuePaise(billOld.totalPaise, 0L),
            billNew to netBillDuePaise(billNew.totalPaise, 600L),
        )
        assertTrue(selectFifoPaidBills(dues, newBalancePaise = 1200L).isEmpty())

        // Customer pays ₹1000 -> newBalance = 400. Only billOld is marked paid.
        assertEquals(listOf("b1"), selectFifoPaidBills(dues, newBalancePaise = 400L).map { it.id })
    }

    @Test
    fun markCreditBillPaidCollectsNetDueAndZeroBalanceReturnEnqueuesOutbox() {
        val db = InMemoryRetailDb()
        db.syncStateMap[SyncOutboxWriter.STATE_LINKED_SHOP_ID] = "shop-1"
        val store = RoomRetailStore(db, nowProvider = { 10_000L })

        val prod = store.saveProduct(null, "Oil", "", "", "pc", 1000L, 700L, 10.0, 1.0, "")!!
        val cust = store.saveCustomer("Ravi", "9876543210")!!
        assertTrue(store.addToCart(prod.id))
        assertTrue(store.addToCart(prod.id))
        val bill = store.completeDemoSale("Udhaar", cust.id)!! // ₹20.00 (2000 paise)
        assertEquals(2000L, store.customer(cust.id)!!.balancePaise)

        // Partially return 1 pc (₹10.00) -> net bill due is 1000 paise
        assertTrue(store.recordDemoReturn(bill.id, prod.id, 1.0, "Broken", "Udhaar reduction"))
        assertEquals(1000L, store.customer(cust.id)!!.balancePaise)

        // markCreditBillPaid must collect only 1000 paise (not gross 2000)
        assertTrue(store.markCreditBillPaid(bill.id))
        assertEquals(0L, store.customer(cust.id)!!.balancePaise)
        val collectionEntry = db.ledgerMap.values.first { it.kind == "Collection" }
        assertEquals(-1000L, collectionEntry.amountPaise)

        // Now test zero-balance return enqueues SaleBillEntity(isCreditPaid = true)
        db.outboxMap.clear()
        assertTrue(store.addToCart(prod.id))
        val bill2 = store.completeDemoSale("Udhaar", cust.id)!!
        assertTrue(store.recordDemoReturn(bill2.id, prod.id, 1.0, "Wrong item", "Udhaar reduction"))
        val bill2Outbox = db.outboxMap["sb_${bill2.id}"]
        assertTrue(bill2Outbox != null)
        val isPaid = json.parseToJsonElement(bill2Outbox!!.payloadJson).jsonObject["is_credit_paid"]?.jsonPrimitive?.booleanOrNull
        assertEquals(true, isPaid)
    }

    @Test
    fun privilegedPinMethodsEnforceLockoutAndMonotonicResistance() {
        var wallMs = 1_000_000L
        var elapsedMs = 50_000L
        val db = InMemoryRetailDb()
        val store = RoomRetailStore(
            database = db,
            nowProvider = { wallMs },
            elapsedMsProvider = { elapsedMs },
        )
        assertTrue(store.configureOwnerPin("9876543210", "4321"))

        // 4 wrong attempts via setAppLockEnabled, 5th via changeOwnerPin -> triggers 30s lockout
        repeat(4) { assertFalse(store.setAppLockEnabled(true, "0000")) }
        assertFalse(store.changeOwnerPin("0000", "5678"))
        assertEquals(30_000L, store.pinLockCooldownRemainingMs)

        // Advance wall clock by 10 minutes without advancing monotonic clock -> still locked!
        wallMs += 600_000L
        assertFalse(store.verifyAppLockPin("4321"))
        assertFalse(store.setAppLockEnabled(true, "4321"))
        assertFalse(store.changeOwnerPin("4321", "5678"))

        // Advance monotonic clock past 30s -> succeeds
        elapsedMs += 31_000L
        assertTrue(store.setAppLockEnabled(true, "4321"))
        assertTrue(store.appLockEnabled)
    }

    @Test
    fun backupRestorePreservesUpiVpaAndDeviceId() {
        val db = InMemoryRetailDb()
        db.syncStateMap["shop_upi_vpa"] = "merchant@upi"
        db.syncStateMap[SyncOutboxWriter.STATE_DEVICE_ID] = "dev-uuid-123"
        db.syncStateMap[SyncOutboxWriter.STATE_LINKED_SHOP_ID] = "shop-uuid-456"
        db.syncStateMap["last_pull_products"] = "99999"

        val snapshot = BackupSnapshot(
            schemaVersion = 2,
            exportedAtEpochMs = 1_000L,
            shopProfile = BackupShopProfile(
                shopName = "Restored Shop",
                shopPhone = "9876543210",
                receiptHeader = "",
                receiptFooter = "Thanks",
                setupComplete = true,
                ownerPhone = "9876543210",
                pinConfigured = false,
                pinSaltBase64 = "",
                pinHashBase64 = "",
                appLockEnabled = false,
                tutorialSeen = true,
                selectedLanguage = "English",
            ),
            products = emptyList(),
            barcodes = emptyList(),
            movements = emptyList(),
            customers = emptyList(),
            ledgerEntries = emptyList(),
            bills = emptyList(),
            billLines = emptyList(),
            returns = emptyList(),
            expenses = emptyList(),
            cartLines = emptyList(),
        )

        RoomBackupManager.restoreSnapshotAtomically(db, snapshot)
        assertEquals("merchant@upi", db.syncStateMap["shop_upi_vpa"])
        assertEquals("dev-uuid-123", db.syncStateMap[SyncOutboxWriter.STATE_DEVICE_ID])
        assertEquals("shop-uuid-456", db.syncStateMap[SyncOutboxWriter.STATE_LINKED_SHOP_ID])
        assertEquals("99999", db.syncStateMap["last_pull_products"])

        // When the backup itself carries a shopUpiVpa, restore it instead of keeping the old value.
        val withBackupVpa = snapshot.copy(
            shopProfile = snapshot.shopProfile.copy(shopUpiVpa = "backup@upi"),
        )
        RoomBackupManager.restoreSnapshotAtomically(db, withBackupVpa)
        assertEquals("backup@upi", db.syncStateMap["shop_upi_vpa"])
        assertEquals("shop-uuid-456", db.syncStateMap[SyncOutboxWriter.STATE_LINKED_SHOP_ID])
    }

    @Test
    fun initialRemotePullDoesNotDoubleCountStockOrUdhaarWhileIncrementalMovesApply() {
        val db = InMemoryRetailDb()
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

        val initialPull = mapOf(
            "products" to json.parseToJsonElement(
                """[{"id":"p-1","name":"Tata Salt","stock":10.0,"selling_price_paise":2800,"unit_cost_paise":2000,"updated_at_ms":1000}]""",
            ) as kotlinx.serialization.json.JsonArray,
            "stock_movements" to json.parseToJsonElement(
                """[{"id":"m-1","product_id":"p-1","delta":10.0,"reason":"Opening","created_at_ms":900,"device_id":"other-dev"}]""",
            ) as kotlinx.serialization.json.JsonArray,
            "customers" to json.parseToJsonElement(
                """[{"id":"c-1","name":"Ramesh","phone":"9999999999","balance_paise":50000,"updated_at_ms":1000}]""",
            ) as kotlinx.serialization.json.JsonArray,
            "customer_ledger_entries" to json.parseToJsonElement(
                """[{"id":"l-1","customer_id":"c-1","delta_paise":50000,"kind":"credit","note":"Old bill","created_at_ms":900,"device_id":"other-dev"}]""",
            ) as kotlinx.serialization.json.JsonArray,
        )

        com.retailpos.app.cloud.applyRemoteDeltasToDb(db, "local-dev", initialPull)
        assertEquals(10.0, db.productDao().getById("p-1")!!.stock, 0.0001)
        assertTrue(db.productDao().hasMovement("m-1"))
        assertEquals(50000L, db.customerDao().getById("c-1")!!.balancePaise)
        assertTrue(db.customerDao().hasLedgerEntry("l-1"))

        val incrementalPull = mapOf(
            "stock_movements" to json.parseToJsonElement(
                """[{"id":"m-2","product_id":"p-1","delta":-2.0,"reason":"Sale","created_at_ms":2000,"device_id":"other-dev"}]""",
            ) as kotlinx.serialization.json.JsonArray,
            "customer_ledger_entries" to json.parseToJsonElement(
                """[{"id":"l-2","customer_id":"c-1","delta_paise":15000,"kind":"credit","note":"New bill","created_at_ms":2000,"device_id":"other-dev"}]""",
            ) as kotlinx.serialization.json.JsonArray,
        )

        com.retailpos.app.cloud.applyRemoteDeltasToDb(db, "local-dev", incrementalPull)
        assertEquals(8.0, db.productDao().getById("p-1")!!.stock, 0.0001)
        assertTrue(db.productDao().hasMovement("m-2"))
        assertEquals(65000L, db.customerDao().getById("c-1")!!.balancePaise)
        assertTrue(db.customerDao().hasLedgerEntry("l-2"))
    }

    @Test
    fun pendingProductBackfillEnqueuesUpdatedBillAndLineAndJoiningCodeIsSixDigits() {
        val db = InMemoryRetailDb()
        db.syncStateMap[SyncOutboxWriter.STATE_LINKED_SHOP_ID] = "shop-1"
        val store = RoomRetailStore(db, nowProvider = { 5_000L })

        val code = store.makeJoiningCode()
        assertEquals(6, code.length)
        assertTrue(code.all(Char::isDigit))
        assertTrue(code.toInt() in 100000..999999)

        val pending = store.createPendingBarcodeProduct("Mystery Pack", "8900000000012", 1000L)!!
        assertTrue(store.addToCart(pending.id))
        val bill = store.completeDemoSale("Cash", null)!!
        db.outboxMap.clear()

        assertTrue(store.completePendingProduct(pending.id, purchasePricePerPiecePaise = 600L, remainingStock = 5.0))
        assertTrue(db.outboxMap.containsKey("sb_${bill.id}"))
        assertTrue(db.outboxMap.containsKey("sbl_${bill.id}_0"))
    }

    @Test
    fun completeSaleIdempotentlyAllowsZeroStockLooseItemAndBlocksOverstockPackagedItem() {
        val db = InMemoryRetailDb()
        val store = RoomRetailStore(db, nowProvider = { 10_000L })

        val loose = store.addLooseProduct("Sona Masoori Rice", "kg", 0.0, 0L, 6500L)!!
        assertEquals(0.0, loose.stock, 0.0001)
        assertTrue(loose.isLoose)
        assertTrue(store.setCartQuantity(loose.id, 1.5))
        val looseBill = store.completeDemoSale("Cash", null)
        assertTrue("Loose item with 0 stock must still checkout", looseBill != null)
        assertEquals(-1.5, store.product(loose.id)!!.stock, 0.0001)

        val packaged = store.saveProduct(null, "Biscuit", "Parle", "", "pc", 1000L, 800L, 1.0, 1.0, "")!!
        assertTrue(store.setCartQuantity(packaged.id, 1.0))
        // Simulate stock dropping below cart quantity before checkout completes.
        val prodEntity = db.productDao().getById(packaged.id)!!
        db.productDao().upsertProduct(prodEntity.copy(stock = 0.0))
        val blockedBill = store.completeDemoSale("Cash", null)
        assertEquals("Packaged item exceeding stock must abort checkout", null, blockedBill)
    }

    @Test
    fun configureOwnerPinAllowsBlankPhoneAndRejectsMalformedPhone() {
        val db = InMemoryRetailDb()
        val store = RoomRetailStore(db, nowProvider = { 10_000L })

        // Malformed non-blank phone must still fail
        assertTrue(!store.configureOwnerPin("123", "1234"))
        assertTrue(!store.pinConfigured)

        // Blank phone (e.g. Google Sign-In user without phone) must succeed
        assertTrue(store.configureOwnerPin("", "1234"))
        assertTrue(store.pinConfigured)
        assertTrue(store.setAppLockEnabled(true, "1234"))
        assertTrue(store.appLockEnabled)
    }
}
