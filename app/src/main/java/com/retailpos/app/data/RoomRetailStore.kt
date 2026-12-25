package com.retailpos.app.data

import android.content.SharedPreferences
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import com.retailpos.app.cloud.SyncOutboxWriter
import com.retailpos.app.database.ActiveCartLineEntity
import com.retailpos.app.database.ActiveCartMetaEntity
import com.retailpos.app.database.CustomerEntity
import com.retailpos.app.database.CustomerLedgerEntryEntity
import com.retailpos.app.database.ExpenseEntity
import com.retailpos.app.database.ProductBarcodeEntity
import com.retailpos.app.database.ProductEntity
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.ReturnEntity
import com.retailpos.app.database.SaleBillEntity
import com.retailpos.app.database.SaleBillLineEntity
import com.retailpos.app.database.SaleWithLines
import com.retailpos.app.database.ShopProfileEntity
import com.retailpos.app.database.StockMovementEntity
import com.retailpos.app.database.SyncStateEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import com.retailpos.app.domain.ReportPeriod
import com.retailpos.app.domain.RetailCosting
import com.retailpos.app.domain.RetailMoney
import com.retailpos.app.domain.RetailTime
import com.retailpos.app.domain.RetailUnits
import com.retailpos.app.domain.SaleLineSnapshot
import com.retailpos.app.security.PinHasher
import com.retailpos.app.ui.DemoBestSeller
import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoBillLine
import com.retailpos.app.ui.DemoCartLine
import com.retailpos.app.ui.DemoCustomer
import com.retailpos.app.ui.DemoCustomerEntry
import com.retailpos.app.ui.DemoExpense
import com.retailpos.app.ui.DemoMovement
import com.retailpos.app.ui.DemoProduct
import com.retailpos.app.ui.DemoReturn
import com.retailpos.app.ui.RetailStoreContract
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Production local-first Room-backed implementation of [RetailStoreContract].
 * Starts empty on a new shop, persists active cart state across process restarts (WL-028),
 * commits sales/stock/ledger/returns atomically, and enforces idempotent checkout tokens.
 */
class RoomRetailStore(
    private val database: RetailPosDatabase,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val pinLockoutPrefs: SharedPreferences? = null,
    private val elapsedMsProvider: () -> Long = {
        runCatching { android.os.SystemClock.elapsedRealtime() }.getOrDefault(0L)
    },
) : RetailStoreContract {
    override val isPrototypePreview: Boolean = false

    @Volatile
    private var profileEntity: ShopProfileEntity = ShopProfileEntity()

    private var _shopName by mutableStateOf("Your Shop")
    private var _shopPhone by mutableStateOf("")
    private var _receiptHeader by mutableStateOf("")
    private var _receiptFooter by mutableStateOf("Thank you for shopping with us!")
    private var _setupComplete by mutableStateOf(false)
    private var _ownerPhone by mutableStateOf("")
    private var _pinConfigured by mutableStateOf(false)
    private var _tutorialSeen by mutableStateOf(false)
    private var _selectedLanguage by mutableStateOf("English")
    private var _joiningCode by mutableStateOf<String?>(null)
    private var _joinedShopCode by mutableStateOf<String?>(null)
    private var _trialDaysRemaining by mutableStateOf(15)
    private var _searchQuery by mutableStateOf("")
    private var _lastReceiptId by mutableStateOf<String?>(null)
    private var _billDiscountPaise by mutableStateOf(0L)
    private var _sellNotice by mutableStateOf<String?>(null)
    private var _shopUpiVpa by mutableStateOf("")
    private val outboxWriter = SyncOutboxWriter(database)

    private var _appLockEnabled by mutableStateOf(false)
    private var _isAppLocked by mutableStateOf(false)
    private val secureRandom = SecureRandom()
    private var failedPinAttempts = pinLockoutPrefs?.getInt(PREF_PIN_FAILED_ATTEMPTS, 0) ?: 0
    private var cooldownUntilMs = pinLockoutPrefs?.getLong(PREF_PIN_COOLDOWN_UNTIL_MS, 0L) ?: 0L
    private var cooldownRemainingMs = pinLockoutPrefs?.getLong(PREF_PIN_COOLDOWN_REMAINING_MS, 0L) ?: 0L
    private var cooldownElapsedDeadlineMs = initCooldownElapsedDeadline()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dbDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val onDbThread = ThreadLocal<Boolean>()
    private val ioExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("RoomRetailStore", "Async DB error", throwable)
        isHydrating = false
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + ioExceptionHandler)
    private val profileWriteScope = CoroutineScope(SupervisorJob() + dbDispatcher + ioExceptionHandler)

    var isHydrating by mutableStateOf(false)
        private set

    private fun isMainThread(): Boolean =
        runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(false)

    private fun <T> runDb(block: () -> T): T {
        if (onDbThread.get() == true) {
            return block()
        }
        return runBlocking(dbDispatcher) {
            onDbThread.set(true)
            try {
                block()
            } finally {
                onDbThread.set(false)
            }
        }
    }

    private fun initCooldownElapsedDeadline(): Long {
        val savedElapsedDeadline = pinLockoutPrefs?.getLong(PREF_PIN_COOLDOWN_ELAPSED_MS, 0L) ?: 0L
        val remaining = PinLockoutPolicy.initialCooldownRemainingMs(
            elapsedNow = elapsedMsProvider(),
            wallNow = nowProvider(),
            savedElapsedDeadline = savedElapsedDeadline,
            savedWallUntil = cooldownUntilMs,
            savedRemaining = cooldownRemainingMs,
        )
        return if (remaining > 0L) elapsedMsProvider() + remaining else 0L
    }

    private fun persistPinLockoutState() {
        pinLockoutPrefs?.edit()
            ?.putInt(PREF_PIN_FAILED_ATTEMPTS, failedPinAttempts)
            ?.putLong(PREF_PIN_COOLDOWN_UNTIL_MS, cooldownUntilMs)
            ?.putLong(PREF_PIN_COOLDOWN_ELAPSED_MS, cooldownElapsedDeadlineMs)
            ?.putLong(PREF_PIN_COOLDOWN_REMAINING_MS, cooldownRemainingMs)
            ?.apply()
    }

    override var shopName: String
        get() = _shopName
        set(value) {
            _shopName = value
            persistProfile(enqueueOutbox = true) { it.copy(shopName = value) }
        }
    override var shopPhone: String
        get() = _shopPhone
        set(value) {
            _shopPhone = value
            persistProfile(enqueueOutbox = true) { it.copy(shopPhone = value) }
        }
    override var receiptHeader: String
        get() = _receiptHeader
        set(value) {
            _receiptHeader = value
            persistProfileAsync(enqueueOutbox = true) { it.copy(receiptHeader = value) }
        }
    override var receiptFooter: String
        get() = _receiptFooter
        set(value) {
            _receiptFooter = value
            persistProfileAsync(enqueueOutbox = true) { it.copy(receiptFooter = value) }
        }
    override var setupComplete: Boolean
        get() = _setupComplete
        set(value) {
            _setupComplete = value
            persistProfile { it.copy(setupComplete = value) }
        }
    override var ownerPhone: String
        get() = _ownerPhone
        set(value) {
            _ownerPhone = value
            persistProfile { it.copy(ownerPhone = value) }
        }
    override var pinConfigured: Boolean
        get() = _pinConfigured
        set(value) {
            _pinConfigured = value
            persistProfile { it.copy(pinConfigured = value) }
        }
    override var tutorialSeen: Boolean
        get() = _tutorialSeen
        set(value) {
            _tutorialSeen = value
            persistProfileAsync { it.copy(tutorialSeen = value) }
        }
    override var selectedLanguage: String
        get() = _selectedLanguage
        set(value) {
            _selectedLanguage = value
            persistProfileAsync { it.copy(selectedLanguage = value) }
        }
    override var joiningCode: String?
        get() = _joiningCode
        set(value) {
            _joiningCode = value
            persistProfile { it.copy(joiningCode = value) }
        }
    override var joinedShopCode: String?
        get() = _joinedShopCode
        set(value) {
            _joinedShopCode = value
            persistProfile { it.copy(joinedShopCode = value) }
        }
    override var trialDaysRemaining: Int
        get() = _trialDaysRemaining
        set(value) {
            _trialDaysRemaining = value
            persistProfile { it.copy(trialDaysRemaining = value) }
        }
    override var searchQuery: String
        get() = _searchQuery
        set(value) {
            _searchQuery = value
        }
    override var lastReceiptId: String?
        get() = _lastReceiptId
        set(value) {
            _lastReceiptId = value
            persistProfile { it.copy(lastReceiptId = value) }
        }
    override var billDiscountPaise: Long
        get() = _billDiscountPaise
        set(value) {
            setBillDiscountPaise(value)
        }
    override var sellNotice: String?
        get() = _sellNotice
        set(value) {
            if (_sellNotice == value) return
            _sellNotice = value
            runDb {
                database.runInTransaction {
                    val meta = database.cartDao().getCartMeta() ?: ActiveCartMetaEntity()
                    database.cartDao().upsertMeta(meta.copy(sellNotice = value))
                }
            }
        }
    override var shopUpiVpa: String
        get() = _shopUpiVpa
        set(value) {
            val clean = value.trim()
            _shopUpiVpa = clean
            profileWriteScope.launch {
                database.syncDao().putState(SyncStateEntity("shop_upi_vpa", clean))
            }
        }

    override fun refreshFromStore() {
        reloadFromDatabase()
    }

    private fun upsertAndQueueShopProfile(profile: ShopProfileEntity) {
        database.shopProfileDao().upsert(profile)
        outboxWriter.enqueueShop(profile, nowProvider())
    }

    private fun upsertAndQueueProduct(product: ProductEntity) {
        database.productDao().upsertProduct(product)
        outboxWriter.enqueueProduct(product, nowProvider())
    }

    private fun upsertAndQueueCustomer(customer: CustomerEntity) {
        database.customerDao().upsert(customer)
        outboxWriter.enqueueCustomer(customer, nowProvider())
    }

    private fun insertAndQueueSale(bill: SaleBillEntity, lines: List<SaleBillLineEntity>) {
        database.saleDao().insertBill(bill)
        database.saleDao().insertLines(lines)
        outboxWriter.enqueueSaleBill(bill)
        lines.forEach { outboxWriter.enqueueSaleBillLine(it, bill.createdAtEpochMs) }
    }

    private fun insertAndQueueReturn(ret: ReturnEntity, profitReversalPaise: Long = 0L) {
        database.returnDao().insert(ret)
        outboxWriter.enqueueReturn(ret)
        if (profitReversalPaise != 0L) {
            val outboxId = "rt_${ret.id}"
            val existing = database.syncDao().pending(limit = Int.MAX_VALUE)
                .firstOrNull { it.id == outboxId }
            if (existing != null) {
                val updatedJson = JsonObject(
                    Json.parseToJsonElement(existing.payloadJson).jsonObject +
                        ("profit_reversal_paise" to JsonPrimitive(profitReversalPaise))
                ).toString()
                database.syncDao().enqueue(existing.copy(payloadJson = updatedJson))
            }
        }
    }

    private fun insertAndQueueExpense(expense: ExpenseEntity) {
        database.expenseDao().insert(expense)
        outboxWriter.enqueueExpense(expense)
    }

    private fun insertAndQueueMovement(movement: StockMovementEntity, unitCostPaise: Long = 0L) {
        val productDao = database.productDao()
        productDao.insertMovement(movement)
        outboxWriter.enqueueStockMovement(movement, unitCostPaise)
    }

    private fun insertAndQueueLedgerEntry(entry: CustomerLedgerEntryEntity) {
        val customerDao = database.customerDao()
        customerDao.insertLedgerEntry(entry)
        outboxWriter.enqueueLedgerEntry(entry)
    }

    override val appLockEnabled: Boolean get() = _appLockEnabled
    override val isAppLocked: Boolean get() = _isAppLocked
    override val pinLockCooldownRemainingMs: Long
        get() = if (cooldownElapsedDeadlineMs > 0L) {
            (cooldownElapsedDeadlineMs - elapsedMsProvider()).coerceAtLeast(0L)
        } else {
            0L
        }

    override val products = mutableStateListOf<DemoProduct>()
    override val customers = mutableStateListOf<DemoCustomer>()
    override val cart = mutableStateListOf<DemoCartLine>()
    override val returns = mutableStateListOf<DemoReturn>()
    override val paidCreditBillIds = mutableStateListOf<String>()
    override val customerEntries = mutableStateListOf<DemoCustomerEntry>()
    override val bills = mutableStateListOf<DemoBill>()
    override val expenses = mutableStateListOf<DemoExpense>()
    override val movements = mutableStateListOf<DemoMovement>()

    private val billEpochById = HashMap<String, Long>()
    private val expenseEpochById = HashMap<String, Long>()
    private val entryEpochById = HashMap<String, Long>()

    init {
        if (isMainThread()) {
            isHydrating = true
            ioScope.launch {
                hydrateAsync(applyStartupLock = true)
            }
        } else {
            hydrateFromDatabase(applyStartupLock = true)
        }
    }

    fun reloadFromDatabase() {
        if (isMainThread()) {
            ioScope.launch {
                hydrateAsync(applyStartupLock = false)
            }
        } else {
            hydrateFromDatabase(applyStartupLock = false)
        }
    }

    suspend fun hydrateAsync(applyStartupLock: Boolean = false) {
        val now = nowProvider()
        val payload = withContext(dbDispatcher) {
            onDbThread.set(true)
            try {
                loadHydrationPayload(now)
            } finally {
                onDbThread.set(false)
            }
        }
        withContext(Dispatchers.Main) {
            applyHydrationPayload(payload, now, applyStartupLock)
            isHydrating = false
        }
    }

    private data class HydrationPayload(
        val loadedProfile: ShopProfileEntity,
        val shopUpiVpa: String,
        val products: List<DemoProduct>,
        val customers: List<DemoCustomer>,
        val ledgerEntries: List<CustomerLedgerEntryEntity>,
        val salesWithLines: List<SaleWithLines>,
        val returns: List<DemoReturn>,
        val expenses: List<ExpenseEntity>,
        val movements: List<DemoMovement>,
        val cartLines: List<DemoCartLine>,
        val billDiscountPaise: Long,
        val sellNotice: String?,
    )

    private fun loadHydrationPayload(now: Long): HydrationPayload =
        database.runInTransaction<HydrationPayload> {
            val loadedProfile = database.shopProfileDao().getProfile() ?: ShopProfileEntity().also {
                database.shopProfileDao().upsert(it)
            }
            val shopUpiVpa = database.syncDao().getState("shop_upi_vpa").orEmpty()
            val loadedProducts = database.productDao().getAllProducts().map { it.toModel() }
            val loadedCustomers = database.customerDao().getAllCustomers().map { it.toModel() }
            val loadedLedger = database.customerDao().getAllLedgerEntries()
            val loadedSales = database.saleDao().getAllSalesWithLines()
            val loadedReturns = database.returnDao().getAllReturns().map { it.toModel(now) }
            val loadedExpenses = database.expenseDao().getAllExpenses()
            val loadedMovements = database.productDao().getAllMovements().map { it.toModel(now) }

            val productById = loadedProducts.associateBy { it.id }
            val loadedCart = database.cartDao().getCartLines()
                .filter { it.productId in productById }
                .map { DemoCartLine(it.productId, it.quantity) }

            val meta = database.cartDao().getCartMeta() ?: ActiveCartMetaEntity()
            val subtotal = loadedCart.sumOf { line ->
                val product = productById[line.productId]
                if (product == null) 0L else RetailMoney.lineTotalPaise(product.sellingPricePaise, line.quantity)
            }
            val clampedDiscount = meta.billDiscountPaise.coerceIn(0L, subtotal)
            if (clampedDiscount != meta.billDiscountPaise) {
                database.cartDao().upsertMeta(meta.copy(billDiscountPaise = clampedDiscount))
            }

            HydrationPayload(
                loadedProfile = loadedProfile,
                shopUpiVpa = shopUpiVpa,
                products = loadedProducts,
                customers = loadedCustomers,
                ledgerEntries = loadedLedger,
                salesWithLines = loadedSales,
                returns = loadedReturns,
                expenses = loadedExpenses,
                movements = loadedMovements,
                cartLines = loadedCart,
                billDiscountPaise = clampedDiscount,
                sellNotice = meta.sellNotice,
            )
        }

    private fun hydrateFromDatabase(applyStartupLock: Boolean) {
        val now = nowProvider()
        val payload = runDb { loadHydrationPayload(now) }
        applyHydrationPayload(payload, now, applyStartupLock)
    }

    private fun applyHydrationPayload(payload: HydrationPayload, now: Long, applyStartupLock: Boolean) {

        Snapshot.withMutableSnapshot {
            profileEntity = payload.loadedProfile
            _shopName = payload.loadedProfile.shopName
            _shopPhone = payload.loadedProfile.shopPhone
            _receiptHeader = payload.loadedProfile.receiptHeader
            _receiptFooter = payload.loadedProfile.receiptFooter
            _setupComplete = payload.loadedProfile.setupComplete
            _ownerPhone = payload.loadedProfile.ownerPhone
            _pinConfigured = payload.loadedProfile.pinConfigured
            _tutorialSeen = payload.loadedProfile.tutorialSeen
            _selectedLanguage = payload.loadedProfile.selectedLanguage
            _joiningCode = payload.loadedProfile.joiningCode
            _joinedShopCode = payload.loadedProfile.joinedShopCode
            _trialDaysRemaining = payload.loadedProfile.trialDaysRemaining
            _lastReceiptId = payload.loadedProfile.lastReceiptId
            _appLockEnabled = payload.loadedProfile.appLockEnabled
            _shopUpiVpa = payload.shopUpiVpa
            if (applyStartupLock) {
                _isAppLocked = payload.loadedProfile.pinConfigured && payload.loadedProfile.appLockEnabled
            }

            products.clear()
            products.addAll(payload.products)

            customers.clear()
            customers.addAll(payload.customers)

            customerEntries.clear()
            entryEpochById.clear()
            payload.ledgerEntries.forEach { entry ->
                entryEpochById[entry.id] = entry.createdAtEpochMs
                customerEntries.add(entry.toModel(now))
            }

            bills.clear()
            paidCreditBillIds.clear()
            billEpochById.clear()
            payload.salesWithLines.forEach { sale ->
                billEpochById[sale.bill.id] = sale.bill.createdAtEpochMs
                if (sale.bill.isCreditPaid) paidCreditBillIds.add(sale.bill.id)
                bills.add(sale.toModel(now))
            }

            returns.clear()
            returns.addAll(payload.returns)

            expenses.clear()
            expenseEpochById.clear()
            payload.expenses.forEach { expense ->
                expenseEpochById[expense.id] = expense.createdAtEpochMs
                expenses.add(expense.toModel(now))
            }

            movements.clear()
            movements.addAll(payload.movements)

            cart.clear()
            cart.addAll(payload.cartLines)

            _billDiscountPaise = payload.billDiscountPaise
            _sellNotice = payload.sellNotice
        }
    }

    private fun persistProfile(
        enqueueOutbox: Boolean = false,
        transform: (ShopProfileEntity) -> ShopProfileEntity,
    ) {
        runDb {
            database.runInTransaction {
                val current = database.shopProfileDao().getProfile() ?: profileEntity
                val updated = transform(current)
                database.shopProfileDao().upsert(updated)
                if (enqueueOutbox) {
                    outboxWriter.enqueueShop(updated, nowProvider())
                }
                profileEntity = updated
            }
        }
    }

    private fun persistProfileAsync(
        enqueueOutbox: Boolean = false,
        transform: (ShopProfileEntity) -> ShopProfileEntity,
    ) {
        profileEntity = transform(profileEntity)
        profileWriteScope.launch {
            onDbThread.set(true)
            try {
                database.runInTransaction {
                    val current = database.shopProfileDao().getProfile() ?: profileEntity
                    val updated = transform(current)
                    database.shopProfileDao().upsert(updated)
                    if (enqueueOutbox) {
                        outboxWriter.enqueueShop(updated, nowProvider())
                    }
                    profileEntity = updated
                }
            } finally {
                onDbThread.set(false)
            }
        }
    }

    override fun product(id: String): DemoProduct? = products.firstOrNull { it.id == id }

    override fun archiveProduct(id: String): Boolean {
        var archivedOk = false
        var oldImage: String? = null
        runDb {
            database.runInTransaction {
                val existing = database.productDao().getById(id) ?: return@runInTransaction
                oldImage = existing.image
                upsertAndQueueProduct(existing.copy(archived = true))
                val aliasBarcodes = database.productDao().getAllBarcodes()
                    .filter { it.productId == id }
                    .map { it.barcode }
                val barcodesToDelete = (aliasBarcodes + existing.barcode)
                    .filter { it.isNotBlank() }
                    .distinct()
                barcodesToDelete.forEach { barcode ->
                    outboxWriter.enqueueProductBarcodeDelete(barcode, id)
                }
                database.productDao().deleteBarcodesForProduct(id)
                val cartLines = database.cartDao().getCartLines()
                if (cartLines.any { it.productId == id }) {
                    database.cartDao().deleteLine(id)
                    val remainingSubtotal = cartLines
                        .filter { it.productId != id }
                        .sumOf { line ->
                            val prod = database.productDao().getById(line.productId)
                            if (prod == null || prod.archived) 0L else RetailMoney.lineTotalPaise(prod.sellingPricePaise, line.quantity)
                        }
                    val meta = database.cartDao().getCartMeta() ?: ActiveCartMetaEntity()
                    val clampedDiscount = meta.billDiscountPaise.coerceIn(0L, remainingSubtotal)
                    database.cartDao().upsertMeta(
                        meta.copy(
                            billDiscountPaise = clampedDiscount,
                            pendingCheckoutToken = UUID.randomUUID().toString(),
                        )
                    )
                }
                archivedOk = true
            }
        }
        if (archivedOk) {
            val index = products.indexOfFirst { it.id == id }
            if (index >= 0) products[index] = products[index].copy(archived = true)
            if (cart.removeAll { it.productId == id }) {
                _billDiscountPaise = _billDiscountPaise.coerceIn(0L, cartSubtotalPaise())
            }
            val candidate = oldImage
            if (!candidate.isNullOrBlank() && products.none { !it.archived && it.image == candidate }) {
                ioScope.launch {
                    com.retailpos.app.camera.ProductThumbnailHelper.deleteIfProductIcon(candidate)
                }
            }
        }
        return archivedOk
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
        if (p.archived) return false
        val current = cart.firstOrNull { it.productId == productId }?.quantity ?: 0.0
        val allowUntrackedStock = p.pendingSetup || p.isLoose || p.unit in RetailUnits.looseUnits
        val nextQty = RetailUnits.addLooseQuantity(current, 1.0)
        if (!allowUntrackedStock && nextQty > p.stock) return false
        runDb {
            database.runInTransaction {
                val order = database.cartDao().getCartLines()
                    .firstOrNull { it.productId == productId }?.lineOrder
                    ?: (database.cartDao().maxLineOrder() + 1L)
                database.cartDao().upsertLine(ActiveCartLineEntity(productId, nextQty, order))
                rotateCheckoutToken(discount = _billDiscountPaise, notice = _sellNotice)
            }
        }
        val index = cart.indexOfFirst { it.productId == productId }
        if (index >= 0) cart[index] = cart[index].copy(quantity = nextQty)
        else cart.add(DemoCartLine(productId, nextQty))
        return true
    }

    override fun addScannedProductToCart(productId: String): Boolean {
        val scannedProduct = product(productId)
        val added = addToCart(productId)
        sellNotice = when {
            added -> null
            scannedProduct == null -> "This product is no longer available in the catalogue."
            else -> "Not enough stock to add ${scannedProduct.name}. Available: ${RetailUnits.formatQuantity(scannedProduct.stock)} ${scannedProduct.unit}."
        }
        return added
    }

    override fun setCartQuantity(productId: String, quantity: Double): Boolean {
        val p = product(productId) ?: return false
        if (p.archived) return false
        if (!RetailUnits.hasValidPrecision(p.unit, quantity) || quantity < 0.0) return false
        if (quantity == 0.0) {
            removeFromCart(productId)
            return true
        }
        val allowUntrackedStock = p.pendingSetup || p.isLoose || p.unit in RetailUnits.looseUnits
        if (!allowUntrackedStock && quantity > p.stock) return false
        val index = cart.indexOfFirst { it.productId == productId }
        if (index < 0) {
            cart.add(DemoCartLine(productId, quantity))
        } else {
            cart[index] = cart[index].copy(quantity = quantity)
        }
        val clamped = _billDiscountPaise.coerceAtMost(cartSubtotalPaise())
        _billDiscountPaise = clamped
        runDb {
            database.runInTransaction {
                val order = database.cartDao().getCartLines()
                    .firstOrNull { it.productId == productId }?.lineOrder
                    ?: (database.cartDao().maxLineOrder() + 1L)
                database.cartDao().upsertLine(ActiveCartLineEntity(productId, quantity, order))
                rotateCheckoutToken(discount = clamped, notice = _sellNotice)
            }
        }
        return true
    }

    override fun removeFromCart(productId: String) {
        cart.removeAll { it.productId == productId }
        val clamped = _billDiscountPaise.coerceAtMost(cartSubtotalPaise())
        _billDiscountPaise = clamped
        runDb {
            database.runInTransaction {
                database.cartDao().deleteLine(productId)
                rotateCheckoutToken(discount = clamped, notice = _sellNotice)
            }
        }
    }

    override fun clearCart() {
        cart.clear()
        _billDiscountPaise = 0L
        runDb {
            database.runInTransaction {
                database.cartDao().clearLines()
                val meta = database.cartDao().getCartMeta() ?: ActiveCartMetaEntity()
                database.cartDao().upsertMeta(meta.copy(billDiscountPaise = 0L, pendingCheckoutToken = null))
            }
        }
    }

    override fun cartSubtotalPaise(): Long = cart.sumOf { line ->
        val p = product(line.productId)
        if (p == null) 0L else RetailMoney.lineTotalPaise(p.sellingPricePaise, line.quantity)
    }

    override fun setBillDiscountPaise(value: Long): Boolean {
        if (value < 0L || value > cartSubtotalPaise()) return false
        _billDiscountPaise = value
        runDb {
            database.runInTransaction {
                rotateCheckoutToken(discount = value, notice = _sellNotice)
            }
        }
        return true
    }

    override fun cartTotalPaise(): Long = (cartSubtotalPaise() - _billDiscountPaise).coerceAtLeast(0L)

    override fun completeDemoSale(method: String, customerId: String?): DemoBill? {
        val token = runDb { database.cartDao().getCartMeta()?.pendingCheckoutToken } ?: UUID.randomUUID().toString()
        return completeSaleIdempotently(method, customerId, token)
    }

    private class SaleAbortException : RuntimeException()

    /**
     * Commits checkout atomically with an idempotency token. Retrying the same token returns
     * the already-committed bill without deducting inventory or adding customer Udhaar twice.
     */
    fun completeSaleIdempotently(
        method: String,
        customerId: String?,
        checkoutToken: String
    ): DemoBill? {
        val now = nowProvider()
        var committedSale: SaleWithLines? = null
        var aborted = false

        try {
            runDb {
                database.runInTransaction {
                    val existing = database.saleDao().findByCheckoutToken(checkoutToken)
                    if (existing != null) {
                        committedSale = existing
                        return@runInTransaction
                    }
                    val currentLines = database.cartDao().getCartLines()
                    if (currentLines.isEmpty()) {
                        throw SaleAbortException()
                    }
                    val udhaarCustomer = if (method == "Udhaar") {
                        if (customerId == null) throw SaleAbortException()
                        database.customerDao().getById(customerId) ?: throw SaleAbortException()
                    } else {
                        null
                    }

                    val lineSnapshots = mutableListOf<SaleLineSnapshot>()
                    currentLines.forEach { cartLine ->
                        val p = database.productDao().getById(cartLine.productId)
                        val allowUntrackedStock = p != null && (p.pendingSetup || p.isLoose || p.unit in RetailUnits.looseUnits)
                        if (p == null || p.archived || (!allowUntrackedStock && cartLine.quantity > p.stock)) {
                            throw SaleAbortException()
                        }
                        lineSnapshots.add(
                            SaleLineSnapshot(
                                productId = p.id,
                                name = p.name,
                                quantity = cartLine.quantity,
                                unit = p.unit,
                                unitPricePaise = p.sellingPricePaise,
                                unitCostPaise = p.unitCostPaise,
                                costKnown = !p.pendingSetup
                            )
                        )
                    }

                val meta = database.cartDao().getCartMeta() ?: ActiveCartMetaEntity()
                val computed = RetailCosting.computeBillTotals(lineSnapshots, meta.billDiscountPaise)
                val profile = runDb { database.shopProfileDao().getProfile() } ?: profileEntity
                val deviceShort = database.syncDao().getState(SyncOutboxWriter.STATE_DEVICE_ID)
                    ?.replace("-", "")
                    ?.take(4)
                    ?.uppercase()
                    ?.takeIf { it.isNotBlank() }
                val billNumber = if (deviceShort != null) {
                    "INV-$deviceShort-${profile.nextBillSeq}"
                } else {
                    "INV-${profile.nextBillSeq}"
                }
                val billId = "b_${UUID.randomUUID()}"
                val billSort = database.saleDao().maxSortOrder() + 1L

                val billEntity = SaleBillEntity(
                    id = billId,
                    clientCheckoutToken = checkoutToken,
                    number = billNumber,
                    method = method,
                    customerId = customerId,
                    totalPaise = computed.totalPaise,
                    profitPaise = computed.profitPaise,
                    discountPaise = computed.discountPaise,
                    isCreditPaid = false,
                    createdAtEpochMs = now,
                    sortOrder = billSort
                )
                val billLineEntities = lineSnapshots.mapIndexed { idx, snap ->
                    SaleBillLineEntity(
                        id = "${billId}_$idx",
                        billId = billId,
                        productId = snap.productId,
                        nameSnapshot = snap.name,
                        quantity = snap.quantity,
                        unitSnapshot = snap.unit,
                        unitPricePaiseSnapshot = snap.unitPricePaise,
                        unitCostPaiseSnapshot = snap.unitCostPaise,
                        costKnown = snap.costKnown,
                        lineIndex = idx
                    )
                }

                var movementSort = database.productDao().maxMovementSortOrder()
                lineSnapshots.forEach { snap ->
                    val prod = database.productDao().getById(snap.productId)!!
                    if (!prod.pendingSetup) {
                        val isLooseItem = prod.isLoose || prod.unit in RetailUnits.looseUnits
                        val deducted = RetailUnits.addLooseQuantity(prod.stock, -snap.quantity)
                        val newStock = if (isLooseItem) {
                            deducted
                        } else {
                            deducted.coerceAtLeast(0.0)
                        }
                        upsertAndQueueProduct(
                            prod.copy(stock = newStock)
                        )
                        movementSort += 1L
                        insertAndQueueMovement(
                            StockMovementEntity(
                                id = "m_${UUID.randomUUID()}",
                                productId = prod.id,
                                productName = prod.name,
                                description = "Sale",
                                quantityDelta = -snap.quantity,
                                createdAtEpochMs = now,
                                sortOrder = movementSort
                            ),
                            unitCostPaise = prod.unitCostPaise
                        )
                    }
                }

                if (udhaarCustomer != null && customerId != null) {
                    upsertAndQueueCustomer(
                        udhaarCustomer.copy(balancePaise = udhaarCustomer.balancePaise + computed.totalPaise, lastActivity = "Just now")
                    )
                    val ledgerSort = database.customerDao().maxLedgerSortOrder() + 1L
                    insertAndQueueLedgerEntry(
                        CustomerLedgerEntryEntity(
                            id = "ce_${UUID.randomUUID()}",
                            customerId = customerId,
                            kind = "Credit",
                            title = "Credit sale · $billNumber",
                            amountPaise = computed.totalPaise,
                            billNumber = billNumber,
                            createdAtEpochMs = now,
                            sortOrder = ledgerSort
                        )
                    )
                }

                insertAndQueueSale(billEntity, billLineEntities)
                database.cartDao().clearLines()
                database.cartDao().upsertMeta(ActiveCartMetaEntity(id = 1, billDiscountPaise = 0L, pendingCheckoutToken = null, sellNotice = null))
                upsertAndQueueShopProfile(profile.copy(nextBillSeq = profile.nextBillSeq + 1L, lastReceiptId = billId))

                committedSale = SaleWithLines(billEntity, billLineEntities)
            }
            }
        } catch (_: SaleAbortException) {
            aborted = true
        }

        if (aborted || committedSale == null) return null
        hydrateFromDatabase(applyStartupLock = false)
        return committedSale?.toModel(now)
    }

    override fun updateProductSellingPrice(productId: String, sellingPricePaise: Long): Boolean {
        if (sellingPricePaise <= 0L) return false
        var updated = false
        runDb {
            database.runInTransaction {
                val existing = database.productDao().getById(productId) ?: return@runInTransaction
                if (existing.archived) return@runInTransaction
                upsertAndQueueProduct(existing.copy(sellingPricePaise = sellingPricePaise))
                updated = true
            }
        }
        if (updated) {
            val idx = products.indexOfFirst { it.id == productId }
            if (idx >= 0) products[idx] = products[idx].copy(sellingPricePaise = sellingPricePaise)
        }
        return updated
    }

    override fun productByBarcode(barcode: String): DemoProduct? {
        val normalized = barcode.trim()
        if (normalized.isBlank()) return null
        products.firstOrNull { !it.archived && !it.pendingSetup && it.barcode == normalized }?.let { return it }
        val aliasMatch = runDb { database.productDao().findActiveByAliasBarcode(normalized) } ?: return null
        if (aliasMatch.pendingSetup || aliasMatch.archived) return null
        return product(aliasMatch.id) ?: aliasMatch.toModel()
    }

    override fun productBarcodes(productId: String): List<String> =
        runDb { database.productDao().getAllBarcodes().filter { it.productId == productId }.map { it.barcode } }

    override fun addProductBarcodeAlias(productId: String, barcode: String): Boolean {
        val normalized = barcode.trim()
        if (!RetailUnits.isValidRetailBarcode(normalized)) return false
        var added = false
        runDb {
            database.runInTransaction {
                val target = database.productDao().getById(productId) ?: return@runInTransaction
                if (target.archived) return@runInTransaction
                val conflicting = database.productDao().findActiveByAliasBarcode(normalized)
                if (conflicting != null && conflicting.id != productId) return@runInTransaction
                val existingPrimary = database.productDao().getAllProducts()
                    .any { !it.archived && it.id != productId && it.barcode == normalized }
                if (existingPrimary) return@runInTransaction
                database.productDao().upsertBarcode(ProductBarcodeEntity(normalized, productId))
                outboxWriter.enqueueProductBarcode(normalized, productId)
                added = true
            }
        }
        return added
    }

    override fun createPendingBarcodeProduct(name: String, barcode: String, sellingPricePaise: Long): DemoProduct? {
        val cleanName = name.trim()
        val normalized = barcode.trim()
        if (cleanName.isBlank() || !RetailUnits.isValidRetailBarcode(normalized) || sellingPricePaise <= 0L) return null
        var created: ProductEntity? = null
        runDb {
            database.runInTransaction {
                val all = database.productDao().getAllProducts()
                if (all.any { !it.archived && it.barcode == normalized }) return@runInTransaction
                if (database.productDao().findActiveByAliasBarcode(normalized) != null) return@runInTransaction
                val entity = ProductEntity(
                    id = "p_${UUID.randomUUID()}",
                    name = cleanName,
                    brand = "",
                    barcode = normalized,
                    unit = "pc",
                    sellingPricePaise = sellingPricePaise,
                    unitCostPaise = 0L,
                    stock = 0.0,
                    lowStockAt = 0.0,
                    image = "📦",
                    category = "Packaged",
                    pendingSetup = true,
                    isLoose = false,
                    sortOrder = database.productDao().maxSortOrder() + 1L
                )
                upsertAndQueueProduct(entity)
                database.productDao().upsertBarcode(ProductBarcodeEntity(normalized, entity.id))
                created = entity
            }
        }
        val model = created?.toModel() ?: return null
        products.add(0, model)
        return model
    }

    override fun pendingProducts(): List<DemoProduct> = products.filter { !it.archived && it.pendingSetup }

    override fun pendingProductByBarcode(barcode: String): DemoProduct? {
        val normalized = barcode.trim()
        if (normalized.isBlank()) return null
        return products.firstOrNull { !it.archived && it.pendingSetup && it.barcode == normalized }
    }

    override fun completePendingProduct(productId: String, purchasePricePerPiecePaise: Long, remainingStock: Double): Boolean {
        if (purchasePricePerPiecePaise < 0L || !RetailUnits.hasValidPrecision("pc", remainingStock) || remainingStock < 0.0) return false
        val now = nowProvider()
        var completed = false
        runDb {
            database.runInTransaction {
                val item = database.productDao().getById(productId) ?: return@runInTransaction
                if (!item.pendingSetup) return@runInTransaction
                upsertAndQueueProduct(
                    item.copy(
                        unitCostPaise = purchasePricePerPiecePaise,
                        stock = remainingStock,
                        lowStockAt = maxOf(1.0, item.lowStockAt),
                        pendingSetup = false
                    )
                )
                database.saleDao().getAllSalesWithLines().forEach { sale ->
                    var changed = false
                    val updatedLines = mutableListOf<SaleBillLineEntity>()
                    val updatedSnapshots = sale.lines.sortedBy { it.lineIndex }.map { line ->
                        val resolvedCostKnown = if (line.productId == productId && !line.costKnown) {
                            changed = true
                            val updatedLine = line.copy(
                                unitCostPaiseSnapshot = purchasePricePerPiecePaise,
                                costKnown = true,
                            )
                            database.saleDao().updateLine(updatedLine)
                            updatedLines += updatedLine
                            true
                        } else line.costKnown
                        val resolvedUnitCost = if (line.productId == productId && !line.costKnown) {
                            purchasePricePerPiecePaise
                        } else line.unitCostPaiseSnapshot
                        SaleLineSnapshot(
                            productId = line.productId,
                            name = line.nameSnapshot,
                            quantity = line.quantity,
                            unit = line.unitSnapshot,
                            unitPricePaise = line.unitPricePaiseSnapshot,
                            unitCostPaise = resolvedUnitCost,
                            costKnown = resolvedCostKnown
                        )
                    }
                    if (changed) {
                        val recomputed = RetailCosting.computeBillTotals(updatedSnapshots, sale.bill.discountPaise)
                        val updatedBill = sale.bill.copy(profitPaise = recomputed.profitPaise)
                        database.saleDao().updateBill(updatedBill)
                        outboxWriter.enqueueSaleBill(updatedBill, updatedAtMs = now)
                        updatedLines.forEach { line ->
                            outboxWriter.enqueueSaleBillLine(line, updatedBill.createdAtEpochMs, updatedAtMs = now)
                        }
                    }
                }
                insertAndQueueMovement(
                    StockMovementEntity(
                        id = "m_${UUID.randomUUID()}",
                        productId = item.id,
                        productName = item.name,
                        description = "Pending item stock completed",
                        quantityDelta = remainingStock,
                        createdAtEpochMs = now,
                        sortOrder = database.productDao().maxMovementSortOrder() + 1L
                    ),
                    unitCostPaise = purchasePricePerPiecePaise
                )
                completed = true
            }
        }
        if (completed) hydrateFromDatabase(applyStartupLock = false)
        return completed
    }

    override fun receiveStockBatch(productId: String, quantity: Double, totalPurchaseCostPaise: Long): Boolean {
        val now = nowProvider()
        var succeeded = false
        runDb {
            database.runInTransaction {
                val item = database.productDao().getById(productId) ?: return@runInTransaction
                if (item.pendingSetup || !RetailUnits.hasValidPrecision(item.unit, quantity) || quantity <= 0.0 || totalPurchaseCostPaise < 0L) {
                    return@runInTransaction
                }
                val newStock = RetailUnits.addLooseQuantity(item.stock, quantity)
                if (!newStock.isFinite()) return@runInTransaction
                val averageCost = RetailCosting.movingAverageUnitCostPaise(
                    currentStock = item.stock,
                    currentUnitCostPaise = item.unitCostPaise,
                    addedQuantity = quantity,
                    totalBatchCostPaise = totalPurchaseCostPaise
                ) ?: return@runInTransaction
                upsertAndQueueProduct(item.copy(stock = newStock, unitCostPaise = averageCost))
                insertAndQueueMovement(
                    StockMovementEntity(
                        id = "m_${UUID.randomUUID()}",
                        productId = item.id,
                        productName = item.name,
                        description = "Stock received",
                        quantityDelta = quantity,
                        createdAtEpochMs = now,
                        sortOrder = database.productDao().maxMovementSortOrder() + 1L
                    ),
                    unitCostPaise = averageCost
                )
                succeeded = true
            }
        }
        if (succeeded) hydrateFromDatabase(applyStartupLock = false)
        return succeeded
    }

    override fun findLooseProduct(name: String, unit: String): DemoProduct? {
        val cleanName = name.trim().lowercase(Locale.ROOT)
        if (cleanName.isBlank()) return null
        return products.firstOrNull {
            !it.archived && !it.pendingSetup && it.isLoose &&
                it.unit == unit && it.name.trim().lowercase(Locale.ROOT) == cleanName
        }
    }

    override fun addLooseProduct(
        name: String,
        unit: String,
        quantity: Double,
        totalPurchaseCostPaise: Long,
        sellingPricePaise: Long
    ): DemoProduct? {
        if (name.isBlank() || unit !in RetailUnits.looseUnits || !quantity.isFinite() || quantity < 0.0 || totalPurchaseCostPaise < 0L || sellingPricePaise <= 0L) {
            return null
        }
        val existing = findLooseProduct(name, unit)
        if (existing != null) {
            val now = nowProvider()
            var mergedOk = false
            runDb {
                database.runInTransaction {
                    val item = database.productDao().getById(existing.id) ?: return@runInTransaction
                    if (item.pendingSetup || (quantity > 0.0 && !RetailUnits.hasValidPrecision(item.unit, quantity))) {
                        return@runInTransaction
                    }
                    val newStock = RetailUnits.addLooseQuantity(item.stock, quantity)
                    if (!newStock.isFinite()) return@runInTransaction
                    val averageCost = if (quantity > 0.0 && totalPurchaseCostPaise > 0L) {
                        RetailCosting.movingAverageUnitCostPaise(
                            currentStock = item.stock,
                            currentUnitCostPaise = item.unitCostPaise,
                            addedQuantity = quantity,
                            totalBatchCostPaise = totalPurchaseCostPaise,
                        ) ?: return@runInTransaction
                    } else {
                        item.unitCostPaise
                    }
                    upsertAndQueueProduct(
                        item.copy(
                            stock = newStock,
                            unitCostPaise = averageCost,
                            sellingPricePaise = sellingPricePaise,
                        )
                    )
                    if (quantity > 0.0) {
                        insertAndQueueMovement(
                            StockMovementEntity(
                                id = "m_${UUID.randomUUID()}",
                                productId = item.id,
                                productName = item.name,
                                description = "Stock received",
                                quantityDelta = quantity,
                                createdAtEpochMs = now,
                                sortOrder = database.productDao().maxMovementSortOrder() + 1L,
                            ),
                            unitCostPaise = averageCost
                        )
                    }
                    mergedOk = true
                }
            }
            if (!mergedOk) return null
            hydrateFromDatabase(applyStartupLock = false)
            return product(existing.id)
        }
        val unitCost = if (quantity > 0.0 && totalPurchaseCostPaise > 0L) {
            RetailCosting.movingAverageUnitCostPaise(0.0, 0L, quantity, totalPurchaseCostPaise) ?: return null
        } else {
            0L
        }
        val now = nowProvider()
        val id = "p_${UUID.randomUUID()}"
        runDb {
            database.runInTransaction {
                val entity = ProductEntity(
                    id = id,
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
                    isLoose = true,
                    sortOrder = database.productDao().maxSortOrder() + 1L
                )
                upsertAndQueueProduct(entity)
                if (quantity > 0.0) {
                    insertAndQueueMovement(
                        StockMovementEntity(
                            id = "m_${UUID.randomUUID()}",
                            productId = id,
                            productName = entity.name,
                            description = "Opening stock received",
                            quantityDelta = quantity,
                            createdAtEpochMs = now,
                            sortOrder = database.productDao().maxMovementSortOrder() + 1L
                        ),
                        unitCostPaise = unitCost
                    )
                }
            }
        }
        hydrateFromDatabase(applyStartupLock = false)
        return product(id)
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
        val cleanBarcode = barcode.trim()
        if (
            name.isBlank() || sellingPricePaise <= 0L || unitCostPaise < 0L ||
            !RetailUnits.hasValidPrecision(resolvedUnit, stock) || stock < 0.0 ||
            !RetailUnits.hasValidPrecision(resolvedUnit, lowStockAt) || lowStockAt < 0.0 ||
            (mrpPaise != null && mrpPaise < 0L) ||
            (cleanBarcode.isNotEmpty() && !RetailUnits.isValidRetailBarcode(cleanBarcode))
        ) return null

        val targetId = id ?: "p_${UUID.randomUUID()}"
        val now = nowProvider()
        var aborted = false
        var replacedImage: String? = null
        runDb {
            database.runInTransaction {
                val all = database.productDao().getAllProducts()
                if (cleanBarcode.isNotEmpty()) {
                    val dupPrimary = all.any { it.barcode == cleanBarcode && it.id != targetId && !it.archived }
                    val dupAlias = database.productDao().findActiveByAliasBarcode(cleanBarcode)?.let { it.id != targetId } ?: false
                    if (dupPrimary || dupAlias) {
                        aborted = true
                        return@runInTransaction
                    }
                }
                val previous = id?.let { database.productDao().getById(it) }
                val cleanImage = image.trim().ifBlank { "📦" }
                if (previous != null && previous.image != cleanImage && previous.image.isNotBlank()) {
                    replacedImage = previous.image
                }
                val sortOrder = previous?.sortOrder ?: (database.productDao().maxSortOrder() + 1L)
                val saved = ProductEntity(
                    id = targetId,
                    name = name.trim(),
                    brand = brand.trim(),
                    barcode = cleanBarcode,
                    unit = resolvedUnit,
                    sellingPricePaise = sellingPricePaise,
                    unitCostPaise = unitCostPaise,
                    stock = stock,
                    lowStockAt = lowStockAt,
                    image = cleanImage,
                    category = category?.takeIf { it.isNotBlank() } ?: previous?.category?.takeIf { it.isNotBlank() } ?: "General",
                    sku = sku.trim(),
                    mrpPaise = mrpPaise,
                    archived = previous?.archived ?: false,
                    pendingSetup = false,
                    isLoose = resolvedUnit != "pc",
                    variant = variant.trim(),
                    sortOrder = sortOrder
                )
                upsertAndQueueProduct(saved)
                val existingAliases = database.productDao().getAllBarcodes()
                    .filter { it.productId == targetId }
                    .map { it.barcode }
                val oldPrimary = previous?.barcode.orEmpty()
                if (previous != null && oldPrimary.isNotBlank() && oldPrimary != cleanBarcode) {
                    outboxWriter.enqueueProductBarcodeDelete(oldPrimary, targetId)
                }
                val preservedAliases = existingAliases
                    .filter { it != oldPrimary || it == cleanBarcode }
                    .distinct()
                database.productDao().deleteBarcodesForProduct(targetId)
                if (preservedAliases.isNotEmpty() && !saved.archived) {
                    database.productDao().insertAllBarcodes(
                        preservedAliases.map { ProductBarcodeEntity(it, targetId) }
                    )
                }
                if (cleanBarcode.isNotEmpty() && !saved.archived) {
                    database.productDao().upsertBarcode(ProductBarcodeEntity(cleanBarcode, targetId))
                }
                if (previous != null) {
                    val delta = RetailUnits.adjustDelta(saved.stock, previous.stock)
                    if (abs(delta) > 1e-9) {
                        insertAndQueueMovement(
                            StockMovementEntity(
                                id = "m_${UUID.randomUUID()}",
                                productId = targetId,
                                productName = saved.name,
                                description = "Stock count updated",
                                quantityDelta = delta,
                                createdAtEpochMs = now,
                                sortOrder = database.productDao().maxMovementSortOrder() + 1L
                            ),
                            unitCostPaise = saved.unitCostPaise
                        )
                    }
                } else if (saved.stock > 0.0) {
                    insertAndQueueMovement(
                        StockMovementEntity(
                            id = "m_${UUID.randomUUID()}",
                            productId = targetId,
                            productName = saved.name,
                            description = "Opening stock",
                            quantityDelta = saved.stock,
                            createdAtEpochMs = now,
                            sortOrder = database.productDao().maxMovementSortOrder() + 1L
                        ),
                        unitCostPaise = saved.unitCostPaise
                    )
                }
            }
        }
        if (aborted) return null
        hydrateFromDatabase(applyStartupLock = false)
        val staleImage = replacedImage
        if (!staleImage.isNullOrBlank() && products.none { !it.archived && it.image == staleImage }) {
            ioScope.launch {
                com.retailpos.app.camera.ProductThumbnailHelper.deleteIfProductIcon(staleImage)
            }
        }
        return product(targetId)
    }

    override fun receiveStock(productId: String, quantity: Double, unitCostPaise: Long): Boolean =
        receiveStockBatch(productId, quantity, RetailMoney.lineTotalPaise(unitCostPaise, quantity))

    override fun adjustStock(productId: String, quantityDelta: Double, reason: String): Boolean {
        if (reason.isBlank()) return false
        val now = nowProvider()
        var ok = false
        runDb {
            database.runInTransaction {
                val p = database.productDao().getById(productId) ?: return@runInTransaction
                if (p.pendingSetup) return@runInTransaction
                if (!RetailUnits.hasValidPrecision(p.unit, quantityDelta) || quantityDelta == 0.0) return@runInTransaction
                val updated = RetailUnits.addLooseQuantity(p.stock, quantityDelta)
                if (!updated.isFinite() || updated < 0.0) return@runInTransaction
                upsertAndQueueProduct(p.copy(stock = updated))
                insertAndQueueMovement(
                    StockMovementEntity(
                        id = "m_${UUID.randomUUID()}",
                        productId = p.id,
                        productName = p.name,
                        description = reason,
                        quantityDelta = quantityDelta,
                        createdAtEpochMs = now,
                        sortOrder = database.productDao().maxMovementSortOrder() + 1L
                    ),
                    unitCostPaise = p.unitCostPaise
                )
                ok = true
            }
        }
        if (ok) hydrateFromDatabase(applyStartupLock = false)
        return ok
    }

    override fun customerByPhone(phone: String): DemoCustomer? {
        val normalized = RetailUnits.normalizePhone10Digits(phone) ?: return null
        return customers.firstOrNull { RetailUnits.normalizePhone10Digits(it.phone) == normalized }
    }

    override fun getOrCreateCustomerByPhone(phone: String, name: String): DemoCustomer? {
        val normalized = RetailUnits.normalizePhone10Digits(phone) ?: return null
        return customerByPhone(normalized) ?: saveCustomer(name, normalized)
    }

    override fun saveCustomer(name: String, phone: String): DemoCustomer? {
        val normalized = RetailUnits.normalizePhone10Digits(phone) ?: return null
        if (name.isBlank()) return null
        val id = "c_${UUID.randomUUID()}"
        var saved: CustomerEntity? = null
        runDb {
            database.runInTransaction {
                if (database.customerDao().findByPhone(normalized) != null) return@runInTransaction
                val entity = CustomerEntity(
                    id = id,
                    name = name.trim(),
                    phone = normalized,
                    balancePaise = 0L,
                    lastActivity = "Just now",
                    sortOrder = database.customerDao().maxSortOrder() + 1L
                )
                upsertAndQueueCustomer(entity)
                saved = entity
            }
        }
        val model = saved?.toModel() ?: return null
        customers.add(0, model)
        return model
    }

    override fun collectPayment(customerId: String, amountPaise: Long, paymentMethod: String): Boolean {
        if (paymentMethod !in listOf("Cash", "UPI")) return false
        val now = nowProvider()
        var ok = false
        runDb {
            database.runInTransaction {
                val cust = database.customerDao().getById(customerId) ?: return@runInTransaction
                if (amountPaise <= 0L || amountPaise > cust.balancePaise) return@runInTransaction
                val newBalance = cust.balancePaise - amountPaise
                upsertAndQueueCustomer(
                    cust.copy(balancePaise = newBalance, lastActivity = "Payment received just now")
                )
                insertAndQueueLedgerEntry(
                    CustomerLedgerEntryEntity(
                        id = "ce_${UUID.randomUUID()}",
                        customerId = customerId,
                        kind = "Collection",
                        title = "Payment received ($paymentMethod)",
                        amountPaise = -amountPaise,
                        billNumber = null,
                        createdAtEpochMs = now,
                        sortOrder = database.customerDao().maxLedgerSortOrder() + 1L
                    )
                )
                val unpaidBills = database.saleDao().getAllSalesWithLines()
                    .map { it.bill }
                    .filter { it.customerId == customerId && it.method == "Udhaar" && !it.isCreditPaid }
                    .sortedBy { it.createdAtEpochMs }
                if (newBalance == 0L) {
                    database.saleDao().markCustomerCreditBillsPaid(customerId)
                    unpaidBills.forEach { bill ->
                        outboxWriter.enqueueSaleBill(bill.copy(isCreditPaid = true))
                    }
                } else {
                    val returnsByBillId = database.returnDao().getAllReturns()
                        .filter { it.refundMethod == "Udhaar reduction" }
                        .groupBy { it.billId }
                        .mapValues { (_, list) -> list.sumOf { it.refundPaise } }
                    val billNetDues = unpaidBills.map { bill ->
                        bill to netBillDuePaise(bill.totalPaise, returnsByBillId[bill.id] ?: 0L)
                    }
                    val settledBills = selectFifoPaidBills(billNetDues, newBalance)
                    for (bill in settledBills) {
                        database.saleDao().markBillPaid(bill.id)
                        outboxWriter.enqueueSaleBill(bill.copy(isCreditPaid = true))
                    }
                }
                ok = true
            }
        }
        if (ok) hydrateFromDatabase(applyStartupLock = false)
        return ok
    }

    override fun customerAging(customerId: String): com.retailpos.app.domain.UdhaarAgingSummary {
        val cust = customer(customerId)
            ?: return com.retailpos.app.domain.UdhaarAgingPolicy.evaluate(0L, null, nowProvider())
        val oldestUnpaidBillEpoch = bills
            .filter { it.customerId == customerId && it.method == "Udhaar" && it.id !in paidCreditBillIds }
            .mapNotNull { billEpochById[it.id] }
            .minOrNull()
        val oldestPositiveEntryEpoch = customerEntries
            .filter { it.customerId == customerId && it.amountPaise > 0L }
            .mapNotNull { entryEpochById[it.id] }
            .minOrNull()
        return com.retailpos.app.domain.UdhaarAgingPolicy.evaluate(
            balancePaise = cust.balancePaise,
            oldestUnpaidEpochMs = oldestUnpaidBillEpoch ?: oldestPositiveEntryEpoch,
            nowEpochMs = nowProvider()
        )
    }

    override fun addExpense(title: String, category: String, amountPaise: Long, paymentMethod: String): Boolean {
        if (title.isBlank() || amountPaise <= 0L || paymentMethod !in listOf("Cash", "UPI", "Bank")) return false
        val now = nowProvider()
        runDb {
            database.runInTransaction {
                insertAndQueueExpense(
                    ExpenseEntity(
                        id = "e_${UUID.randomUUID()}",
                        title = title.trim(),
                        category = category,
                        amountPaise = amountPaise,
                        paymentMethod = paymentMethod,
                        createdAtEpochMs = now,
                        sortOrder = database.expenseDao().maxSortOrder() + 1L
                    )
                )
            }
        }
        hydrateFromDatabase(applyStartupLock = false)
        return true
    }

    override fun makeJoiningCode(): String {
        val code = (100000 + secureRandom.nextInt(900000)).toString()
        joiningCode = code
        return code
    }

    override fun joinShop(code: String): Boolean {
        // Offline Stage B build: shared-shop joining still requires verified sync backend (Phase 4).
        return false
    }

    override fun markCreditBillPaid(billId: String): Boolean {
        val now = nowProvider()
        var ok = false
        runDb {
            database.runInTransaction {
                val sale = database.saleDao().findById(billId)?.bill ?: return@runInTransaction
                if (sale.isCreditPaid || sale.method != "Udhaar" || sale.customerId == null) return@runInTransaction
                val cust = database.customerDao().getById(sale.customerId) ?: return@runInTransaction
                val returnedPaise = database.returnDao().getReturnsForBill(billId)
                    .filter { it.refundMethod == "Udhaar reduction" }
                    .sumOf { it.refundPaise }
                val netBillDue = netBillDuePaise(sale.totalPaise, returnedPaise)
                if (netBillDue == 0L) {
                    database.saleDao().markBillPaid(billId)
                    outboxWriter.enqueueSaleBill(sale.copy(isCreditPaid = true))
                    ok = true
                    return@runInTransaction
                }
                val amount = netBillDue.coerceAtMost(cust.balancePaise)
                if (amount <= 0L) return@runInTransaction
                val newBalance = cust.balancePaise - amount
                upsertAndQueueCustomer(cust.copy(balancePaise = newBalance, lastActivity = "Payment received just now"))
                insertAndQueueLedgerEntry(
                    CustomerLedgerEntryEntity(
                        id = "ce_${UUID.randomUUID()}",
                        customerId = sale.customerId,
                        kind = "Collection",
                        title = "Paid · ${sale.number}",
                        amountPaise = -amount,
                        billNumber = sale.number,
                        createdAtEpochMs = now,
                        sortOrder = database.customerDao().maxLedgerSortOrder() + 1L
                    )
                )
                database.saleDao().markBillPaid(billId)
                outboxWriter.enqueueSaleBill(sale.copy(isCreditPaid = true))
                if (newBalance == 0L) {
                    val remainingUnpaid = database.saleDao().getAllSalesWithLines()
                        .map { it.bill }
                        .filter { it.customerId == sale.customerId && it.method == "Udhaar" && !it.isCreditPaid && it.id != billId }
                    database.saleDao().markCustomerCreditBillsPaid(sale.customerId)
                    remainingUnpaid.forEach { other ->
                        outboxWriter.enqueueSaleBill(other.copy(isCreditPaid = true))
                    }
                }
                ok = true
            }
        }
        if (ok) hydrateFromDatabase(applyStartupLock = false)
        return ok
    }

    override fun collectionsReceivedPaise(period: String): Long {
        val p = ReportPeriod.fromLabel(period)
        val now = nowProvider()
        return customerEntries.filter { entry ->
            entry.kind == "Collection" &&
                (entryEpochById[entry.id]?.let { RetailTime.isInPeriod(it, p, nowEpochMs = now) } ?: false)
        }.sumOf { (-it.amountPaise).coerceAtLeast(0L) }
    }

    override fun returnedQuantity(billId: String, productId: String): Double =
        returns.filter { it.billId == billId && it.productId == productId }.sumOf { it.quantity }

    override fun previewReturnRefund(billId: String, productId: String, quantity: Double): Long {
        val sale = bill(billId) ?: return 0L
        val alreadyRefunded = returns.filter { it.billId == billId }.sumOf { it.refundPaise }
        return RetailCosting.previewReturnRefundPaise(
            lines = sale.lines.map { it.toSnapshot() },
            billDiscountPaise = sale.discountPaise,
            targetProductId = productId,
            returnQuantity = quantity,
            alreadyRefundedPaise = alreadyRefunded,
        )
    }

    override fun recordDemoReturn(
        billId: String,
        productId: String,
        quantity: Double,
        reason: String,
        refundMethod: String
    ): Boolean {
        if (quantity <= 0.0 || reason.isBlank()) return false
        val now = nowProvider()
        var ok = false
        runDb {
            database.runInTransaction {
                val saleWithLines = database.saleDao().findById(billId) ?: return@runInTransaction
                val sale = saleWithLines.bill
                val line = saleWithLines.lines.firstOrNull { it.productId == productId } ?: return@runInTransaction
                if (!RetailUnits.hasValidPrecision(line.unitSnapshot, quantity)) return@runInTransaction
                val isUnpaidCredit = sale.method == "Udhaar" && sale.customerId != null && !sale.isCreditPaid
                val allowed = if (isUnpaidCredit) listOf("Udhaar reduction") else listOf("Cash", "UPI")
                if (refundMethod !in allowed) return@runInTransaction
                val alreadyReturned = database.returnDao().returnedQuantity(billId, productId)
                val remaining = (line.quantity - alreadyReturned).coerceAtLeast(0.0)
                if (quantity > remaining + 1e-9) return@runInTransaction
                val alreadyRefunded = database.returnDao().getReturnsForBill(billId).sumOf { it.refundPaise }
                val refund = RetailCosting.previewReturnRefundPaise(
                    lines = saleWithLines.lines.map { it.toSnapshot() },
                    billDiscountPaise = sale.discountPaise,
                    targetProductId = productId,
                    returnQuantity = quantity,
                    alreadyRefundedPaise = alreadyRefunded,
                )
                val profitReversalPaise = RetailCosting.returnedKnownMarginPaise(line.toSnapshot(), quantity, refund)
                insertAndQueueReturn(
                    ReturnEntity(
                        id = "r_${UUID.randomUUID()}",
                        billId = billId,
                        billNumber = sale.number,
                        productId = productId,
                        productName = line.nameSnapshot,
                        quantity = quantity,
                        unit = line.unitSnapshot,
                        refundPaise = refund,
                        reason = reason.trim(),
                        refundMethod = refundMethod,
                        createdAtEpochMs = now,
                        sortOrder = database.returnDao().maxSortOrder() + 1L
                    ),
                    profitReversalPaise = profitReversalPaise
                )
                val product = database.productDao().getById(productId)
                if (product != null && !product.pendingSetup) {
                    upsertAndQueueProduct(
                        product.copy(stock = RetailUnits.addLooseQuantity(product.stock, quantity))
                    )
                    insertAndQueueMovement(
                        StockMovementEntity(
                            id = "m_${UUID.randomUUID()}",
                            productId = productId,
                            productName = line.nameSnapshot,
                            description = "Customer return",
                            quantityDelta = quantity,
                            createdAtEpochMs = now,
                            sortOrder = database.productDao().maxMovementSortOrder() + 1L
                        ),
                        unitCostPaise = product.unitCostPaise
                    )
                }
                if (sale.customerId != null && refundMethod == "Udhaar reduction") {
                    val cust = database.customerDao().getById(sale.customerId)
                    var updatedBal: Long? = null
                    if (cust != null) {
                        val appliedRefund = refund.coerceAtMost(cust.balancePaise.coerceAtLeast(0L))
                        updatedBal = (cust.balancePaise - appliedRefund).coerceAtLeast(0L)
                        upsertAndQueueCustomer(cust.copy(balancePaise = updatedBal, lastActivity = "Return recorded just now"))
                        if (appliedRefund > 0L) {
                            insertAndQueueLedgerEntry(
                                CustomerLedgerEntryEntity(
                                    id = "ce_${UUID.randomUUID()}",
                                    customerId = sale.customerId,
                                    kind = "Return",
                                    title = "Credit return · ${sale.number}",
                                    amountPaise = -appliedRefund,
                                    billNumber = sale.number,
                                    createdAtEpochMs = now,
                                    sortOrder = database.customerDao().maxLedgerSortOrder() + 1L
                                )
                            )
                        }
                    }
                    val billNetDueAfterReturn = netBillDuePaise(sale.totalPaise, alreadyRefunded + refund)
                    if (updatedBal == 0L) {
                        val unpaidBills = database.saleDao().getAllSalesWithLines()
                            .map { it.bill }
                            .filter { it.customerId == sale.customerId && it.method == "Udhaar" && !it.isCreditPaid }
                        database.saleDao().markCustomerCreditBillsPaid(sale.customerId)
                        unpaidBills.forEach { bill ->
                            outboxWriter.enqueueSaleBill(bill.copy(isCreditPaid = true))
                        }
                    } else if (billNetDueAfterReturn == 0L && !sale.isCreditPaid) {
                        database.saleDao().markBillPaid(sale.id)
                        outboxWriter.enqueueSaleBill(sale.copy(isCreditPaid = true))
                    }
                }
                ok = true
            }
        }
        if (ok) hydrateFromDatabase(applyStartupLock = false)
        return ok
    }

    override fun isBillInPeriod(bill: DemoBill, period: String): Boolean {
        val p = ReportPeriod.fromLabel(period)
        val epoch = billEpochById[bill.id] ?: return p == ReportPeriod.AllTime
        return RetailTime.isInPeriod(epoch, p, nowEpochMs = nowProvider())
    }

    override fun isExpenseInPeriod(expense: DemoExpense, period: String): Boolean {
        val p = ReportPeriod.fromLabel(period)
        val epoch = expenseEpochById[expense.id] ?: return p == ReportPeriod.AllTime
        return RetailTime.isInPeriod(epoch, p, nowEpochMs = nowProvider())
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
        return ((lines.count { it.costKnown }.toDouble() / lines.size.toDouble()) * 100.0).roundToInt()
    }

    override fun grossProfitPaise(periodBills: List<DemoBill>): Long {
        val billIds = periodBills.map { it.id }.toSet()
        val knownProfit = periodBills.sumOf { sale ->
            RetailCosting.computeBillTotals(sale.lines.map { it.toSnapshot() }, sale.discountPaise).profitPaise
        }
        val returnedMargin = returns.filter { it.billId in billIds }.sumOf { item ->
            val original = bill(item.billId)?.lines?.firstOrNull { it.productId == item.productId }?.toSnapshot()
            RetailCosting.returnedKnownMarginPaise(original, item.quantity, item.refundPaise)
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
    override fun lowStockProducts(): List<DemoProduct> =
        products.filter { !it.archived && !it.pendingSetup && it.stock <= it.lowStockAt }

    override fun bestSellerDetails(periodBills: List<DemoBill>): List<DemoBestSeller> {
        val periodBillIds = periodBills.map { it.id }.toSet()
        val allLines = periodBills.flatMap { sale -> sale.lines.map { sale to it } }
        return allLines.groupBy { it.second.productId }.mapNotNull { (productId, entries) ->
            val product = product(productId) ?: return@mapNotNull null
            val soldQuantity = entries.sumOf { it.second.quantity }
            val grossRevenue = entries.sumOf { RetailMoney.lineTotalPaise(it.second.unitPricePaise, it.second.quantity) }
            val allocatedDiscount = entries.sumOf { (sale, line) ->
                val saleGross = sale.lines.sumOf { RetailMoney.lineTotalPaise(it.unitPricePaise, it.quantity) }
                val lineGross = RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)
                RetailCosting.allocateProRataSharePaise(sale.discountPaise, lineGross, saleGross)
            }
            val knownProfit = entries.sumOf { (sale, line) ->
                if (!line.costKnown) 0L else {
                    val saleGross = sale.lines.sumOf { RetailMoney.lineTotalPaise(it.unitPricePaise, it.quantity) }
                    val lineGross = RetailMoney.lineTotalPaise(line.unitPricePaise, line.quantity)
                    val lineDiscount = RetailCosting.allocateProRataSharePaise(sale.discountPaise, lineGross, saleGross)
                    RetailMoney.lineMarginPaise(line.unitPricePaise, line.unitCostPaise, line.quantity) - lineDiscount
                }
            }
            val returned = returns.filter { it.productId == productId && it.billId in periodBillIds }
            val returnedQuantity = returned.sumOf { it.quantity }
            val returnedRevenue = returned.sumOf { it.refundPaise }
            val returnedProfit = returned.sumOf { item ->
                val original = bill(item.billId)?.lines?.firstOrNull { it.productId == productId }?.toSnapshot()
                RetailCosting.returnedKnownMarginPaise(original, item.quantity, item.refundPaise)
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
            _ownerPhone.ifBlank { _shopPhone }
        } else {
            RetailUnits.normalizePhone10Digits(phone) ?: return false
        }
        if (!PinHasher.isValidFourDigitPin(pin)) return false
        val hashed = PinHasher.hashPin(pin)
        persistProfile {
            it.copy(
                ownerPhone = cleanPhone,
                pinConfigured = true,
                pinSaltBase64 = hashed.saltBase64,
                pinHashBase64 = hashed.hashBase64
            )
        }
        _ownerPhone = cleanPhone
        _pinConfigured = true
        return true
    }

    override fun updateShopIdentity(name: String, phone: String) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        _shopName = cleanName
        _shopPhone = cleanPhone
        _setupComplete = true
        persistProfile(enqueueOutbox = true) {
            it.copy(shopName = cleanName, shopPhone = cleanPhone, setupComplete = true)
        }
    }

    override fun updateReceiptPreferences(header: String, footer: String) {
        val cleanHeader = header.trim()
        val cleanFooter = footer.trim()
        _receiptHeader = cleanHeader
        _receiptFooter = cleanFooter
        persistProfile(enqueueOutbox = true) {
            it.copy(receiptHeader = cleanHeader, receiptFooter = cleanFooter)
        }
    }

    private fun verifyPinWithLockout(pin: String): Boolean {
        if (pinLockCooldownRemainingMs > 0L) return false
        val profile = if (profileEntity.pinConfigured) {
            profileEntity
        } else {
            runDb { database.shopProfileDao().getProfile() } ?: profileEntity
        }
        if (!profile.pinConfigured) return false
        val valid = PinHasher.verifyPin(pin, profile.pinSaltBase64, profile.pinHashBase64)
        if (valid) {
            failedPinAttempts = 0
            cooldownUntilMs = 0L
            cooldownElapsedDeadlineMs = 0L
            cooldownRemainingMs = 0L
            persistPinLockoutState()
        } else {
            failedPinAttempts += 1
            val lockoutMs = PinLockoutPolicy.lockoutDurationMs(failedPinAttempts)
            if (lockoutMs > 0L) {
                cooldownRemainingMs = lockoutMs
                cooldownElapsedDeadlineMs = elapsedMsProvider() + lockoutMs
                cooldownUntilMs = nowProvider() + lockoutMs
            }
            persistPinLockoutState()
        }
        return valid
    }

    override fun setAppLockEnabled(enabled: Boolean, verificationPin: String): Boolean {
        if (!verifyPinWithLockout(verificationPin)) return false
        persistProfile { it.copy(appLockEnabled = enabled) }
        _appLockEnabled = enabled
        if (!enabled) _isAppLocked = false
        return true
    }

    override fun changeOwnerPin(currentPin: String, newPin: String): Boolean {
        if (!verifyPinWithLockout(currentPin)) return false
        if (!PinHasher.isValidFourDigitPin(newPin)) return false
        val hashed = PinHasher.hashPin(newPin)
        persistProfile {
            it.copy(pinSaltBase64 = hashed.saltBase64, pinHashBase64 = hashed.hashBase64, pinConfigured = true)
        }
        return true
    }

    override fun verifyAppLockPin(pin: String): Boolean {
        val valid = verifyPinWithLockout(pin)
        if (valid) {
            _isAppLocked = false
        }
        return valid
    }

    override fun lockApp() {
        if (pinConfigured && appLockEnabled) {
            _isAppLocked = true
        }
    }

    override fun unlockWithDeviceCredential() {
        failedPinAttempts = 0
        cooldownUntilMs = 0L
        cooldownElapsedDeadlineMs = 0L
        cooldownRemainingMs = 0L
        persistPinLockoutState()
        _isAppLocked = false
    }

    override fun resetPinWithDeviceCredential(newPin: String): Boolean {
        if (!PinHasher.isValidFourDigitPin(newPin)) return false
        val hashed = PinHasher.hashPin(newPin)
        persistProfile {
            it.copy(pinSaltBase64 = hashed.saltBase64, pinHashBase64 = hashed.hashBase64, pinConfigured = true)
        }
        failedPinAttempts = 0
        cooldownUntilMs = 0L
        cooldownElapsedDeadlineMs = 0L
        cooldownRemainingMs = 0L
        persistPinLockoutState()
        _isAppLocked = false
        return true
    }

    override fun createEncryptedBackupBytes(passphrase: String): ByteArray =
        RoomBackupManager.exportEncrypted(database, passphrase)

    private fun applyPostRestoreLockState() {
        if (!_appLockEnabled) {
            _isAppLocked = false
        } else if (profileEntity.pinConfigured) {
            _isAppLocked = true
        }
    }

    override fun restoreFromEncryptedBackupBytes(encryptedBytes: ByteArray, passphrase: String) {
        RoomBackupManager.restoreEncrypted(database, encryptedBytes, passphrase)
        hydrateFromDatabase(applyStartupLock = false)
        applyPostRestoreLockState()
    }

    override fun restoreVerifiedSnapshot(snapshot: com.retailpos.app.security.BackupSnapshot) {
        RoomBackupManager.restoreSnapshotAtomically(database, snapshot)
        hydrateFromDatabase(applyStartupLock = false)
        applyPostRestoreLockState()
    }

    override suspend fun restoreVerifiedSnapshotAsync(snapshot: com.retailpos.app.security.BackupSnapshot) {
        withContext(dbDispatcher) {
            RoomBackupManager.restoreSnapshotAtomically(database, snapshot)
        }
        hydrateAsync(applyStartupLock = false)
        applyPostRestoreLockState()
    }

    private fun rotateCheckoutToken(discount: Long, notice: String?) {
        runDb {
            val meta = database.cartDao().getCartMeta() ?: ActiveCartMetaEntity()
            database.cartDao().upsertMeta(
                meta.copy(
                    billDiscountPaise = discount,
                    pendingCheckoutToken = UUID.randomUUID().toString(),
                    sellNotice = notice
                )
            )
        }
    }

    private fun ProductEntity.toModel() = DemoProduct(
        id = id,
        name = name,
        brand = brand,
        barcode = barcode,
        unit = unit,
        sellingPricePaise = sellingPricePaise,
        unitCostPaise = unitCostPaise,
        stock = stock,
        lowStockAt = lowStockAt,
        image = image,
        category = category,
        sku = sku,
        mrpPaise = mrpPaise,
        archived = archived,
        pendingSetup = pendingSetup,
        isLoose = isLoose,
        variant = variant
    )

    private fun CustomerEntity.toModel() = DemoCustomer(
        id = id,
        name = name,
        phone = phone,
        balancePaise = balancePaise,
        lastActivity = lastActivity
    )

    private fun CustomerLedgerEntryEntity.toModel(now: Long) = DemoCustomerEntry(
        id = id,
        customerId = customerId,
        kind = kind,
        title = title,
        amountPaise = amountPaise,
        timeLabel = RetailTime.dateTimeLabel(createdAtEpochMs, nowEpochMs = now),
        billNumber = billNumber
    )

    private fun SaleWithLines.toModel(now: Long): DemoBill {
        val sortedLines = lines.sortedBy { it.lineIndex }
        return DemoBill(
            id = bill.id,
            number = bill.number,
            dateLabel = RetailTime.dateBucketLabel(bill.createdAtEpochMs, nowEpochMs = now),
            timeLabel = RetailTime.timeOfDayLabel(bill.createdAtEpochMs),
            method = bill.method,
            customerId = bill.customerId,
            lines = sortedLines.map { it.toModel() },
            totalPaise = bill.totalPaise,
            profitPaise = bill.profitPaise,
            discountPaise = bill.discountPaise
        )
    }

    private fun SaleBillLineEntity.toModel() = DemoBillLine(
        productId = productId,
        name = nameSnapshot,
        quantity = quantity,
        unit = unitSnapshot,
        unitPricePaise = unitPricePaiseSnapshot,
        unitCostPaise = unitCostPaiseSnapshot,
        costKnown = costKnown
    )

    private fun SaleBillLineEntity.toSnapshot() = SaleLineSnapshot(
        productId = productId,
        name = nameSnapshot,
        quantity = quantity,
        unit = unitSnapshot,
        unitPricePaise = unitPricePaiseSnapshot,
        unitCostPaise = unitCostPaiseSnapshot,
        costKnown = costKnown
    )

    private fun DemoBillLine.toSnapshot() = SaleLineSnapshot(
        productId = productId,
        name = name,
        quantity = quantity,
        unit = unit,
        unitPricePaise = unitPricePaise,
        unitCostPaise = unitCostPaise,
        costKnown = costKnown
    )

    private fun ReturnEntity.toModel(now: Long) = DemoReturn(
        id = id,
        billId = billId,
        billNumber = billNumber,
        productId = productId,
        productName = productName,
        quantity = quantity,
        unit = unit,
        refundPaise = refundPaise,
        reason = reason,
        refundMethod = refundMethod,
        timeLabel = RetailTime.dateTimeLabel(createdAtEpochMs, nowEpochMs = now)
    )

    private fun ExpenseEntity.toModel(now: Long) = DemoExpense(
        id = id,
        title = title,
        category = category,
        amountPaise = amountPaise,
        timeLabel = RetailTime.dateTimeLabel(createdAtEpochMs, nowEpochMs = now),
        paymentMethod = paymentMethod
    )

    private fun StockMovementEntity.toModel(now: Long) = DemoMovement(
        id = id,
        productName = productName,
        description = description,
        quantity = quantityDelta,
        timeLabel = RetailTime.dateTimeLabel(createdAtEpochMs, nowEpochMs = now),
        productId = productId
    )

    companion object {
        internal const val PREF_PIN_FAILED_ATTEMPTS = "pin_failed_attempts"
        internal const val PREF_PIN_COOLDOWN_UNTIL_MS = "pin_cooldown_until_ms"
        internal const val PREF_PIN_COOLDOWN_ELAPSED_MS = "pin_cooldown_elapsed_deadline_ms"
        internal const val PREF_PIN_COOLDOWN_REMAINING_MS = "pin_cooldown_remaining_ms"
    }
}

internal object PinLockoutPolicy {
    fun lockoutDurationMs(failedAttempts: Int): Long = when {
        failedAttempts >= 11 -> 30L * 60_000L
        failedAttempts >= 9 -> 10L * 60_000L
        failedAttempts >= 7 -> 2L * 60_000L
        failedAttempts >= 5 -> 30_000L
        else -> 0L
    }

    fun initialCooldownRemainingMs(
        elapsedNow: Long,
        wallNow: Long,
        savedElapsedDeadline: Long,
        savedWallUntil: Long,
        savedRemaining: Long,
    ): Long {
        if (savedElapsedDeadline > 0L && elapsedNow > 0L && savedElapsedDeadline > elapsedNow) {
            val remaining = savedElapsedDeadline - elapsedNow
            return if (savedRemaining > 0L) remaining.coerceAtMost(savedRemaining) else remaining
        }
        val wallRemaining = (savedWallUntil - wallNow).coerceAtLeast(0L)
        return if (savedRemaining > 0L) wallRemaining.coerceAtMost(savedRemaining) else wallRemaining
    }
}

internal fun netBillDuePaise(billTotalPaise: Long, returnedPaise: Long): Long =
    (billTotalPaise - returnedPaise.coerceAtLeast(0L)).coerceAtLeast(0L)

internal fun selectFifoPaidBills(
    billsWithNetDue: List<Pair<SaleBillEntity, Long>>,
    newBalancePaise: Long,
): List<SaleBillEntity> {
    val unpaidBillsTotal = billsWithNetDue.sumOf { it.second }
    var alreadyCoveredPaise = (unpaidBillsTotal - newBalancePaise.coerceAtLeast(0L)).coerceAtLeast(0L)
    val settled = mutableListOf<SaleBillEntity>()
    for ((bill, billNetDue) in billsWithNetDue) {
        if (alreadyCoveredPaise >= billNetDue) {
            settled += bill
            alreadyCoveredPaise -= billNetDue
        } else {
            break
        }
    }
    return settled
}
