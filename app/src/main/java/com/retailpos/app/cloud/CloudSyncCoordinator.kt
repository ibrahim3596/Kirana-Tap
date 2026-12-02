package com.retailpos.app.cloud

import android.content.Context
import android.net.Uri
import com.retailpos.app.database.CustomerLedgerEntryEntity
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.StockMovementEntity
import com.retailpos.app.database.SyncOutboxEntity
import com.retailpos.app.database.SyncStateEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

data class CloudUiState(
    val isConfigured: Boolean = false,
    val session: SupabaseSession? = null,
    val linkedShop: CloudShopInfo? = null,
    val members: List<CloudMemberInfo> = emptyList(),
    val activeInvite: CloudInviteInfo? = null,
    val pendingOutboxCount: Int = 0,
    val lastSyncEpochMs: Long = 0L,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class CloudSyncCoordinator(
    context: Context,
    private val db: RetailPosDatabase,
    private val client: SupabaseClient = SupabaseClient(),
) {
    private val prefs = context.applicationContext.getSharedPreferences("retailpos_cloud_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val outboxWriter = SyncOutboxWriter(db)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<CloudUiState> = _state.asStateFlow()

    val deviceId: String get() = outboxWriter.deviceId()

    private fun loadInitialState(): CloudUiState {
        val session = prefs.getString(KEY_SESSION, null)?.let { raw ->
            runCatching { json.decodeFromString<SupabaseSession>(raw) }.getOrNull()
        }
        val shop = prefs.getString(KEY_SHOP, null)?.let { raw ->
            runCatching { json.decodeFromString<CloudShopInfo>(raw) }.getOrNull()
        }
        val lastSync = db.syncDao().getState(STATE_LAST_SYNC_MS)?.toLongOrNull() ?: 0L
        val pending = db.syncDao().pendingCount()
        return CloudUiState(
            isConfigured = client.isConfigured,
            session = session,
            linkedShop = shop,
            pendingOutboxCount = pending,
            lastSyncEpochMs = lastSync,
        )
    }

    private fun saveSession(session: SupabaseSession?) {
        if (session == null) {
            prefs.edit().remove(KEY_SESSION).apply()
        } else {
            prefs.edit().putString(KEY_SESSION, json.encodeToString(session)).apply()
        }
        _state.value = _state.value.copy(session = session)
    }

    private fun saveLinkedShop(shop: CloudShopInfo?) {
        if (shop == null) {
            prefs.edit().remove(KEY_SHOP).apply()
            outboxWriter.setLinkedShopId(null)
        } else {
            prefs.edit().putString(KEY_SHOP, json.encodeToString(shop)).apply()
            outboxWriter.setLinkedShopId(shop.id)
        }
        _state.value = _state.value.copy(linkedShop = shop)
    }

    fun clearMessages() {
        _state.value = _state.value.copy(statusMessage = null, errorMessage = null)
    }

    suspend fun sendPhoneOtp(phoneTenDigits: String, channel: OtpChannel): CloudResult<Unit> {
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        val res = client.sendPhoneOtp(phoneTenDigits, channel)
        _state.value = when (res) {
            is CloudResult.Success -> _state.value.copy(
                isBusy = false,
                statusMessage = "${channel.label} sent to +91 $phoneTenDigits.",
            )
            is CloudResult.Error -> _state.value.copy(isBusy = false, errorMessage = res.message)
        }
        return res
    }

    suspend fun verifyPhoneOtp(phoneTenDigits: String, otpCode: String): CloudResult<SupabaseSession> {
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        val res = client.verifyPhoneOtp(phoneTenDigits, otpCode)
        when (res) {
            is CloudResult.Success -> {
                saveSession(res.value)
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusMessage = "Signed in as ${res.value.displayIdentity}.",
                )
            }
            is CloudResult.Error -> {
                _state.value = _state.value.copy(isBusy = false, errorMessage = res.message)
            }
        }
        return res
    }

    fun googleOAuthUrl(): String? = client.buildGoogleOAuthUrl()

    suspend fun handleOAuthUri(uri: Uri): CloudResult<SupabaseSession> {
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        val res = client.handleOAuthCallbackUri(uri)
        when (res) {
            is CloudResult.Success -> {
                saveSession(res.value)
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusMessage = "Google sign-in complete (${res.value.displayIdentity}).",
                )
            }
            is CloudResult.Error -> {
                _state.value = _state.value.copy(isBusy = false, errorMessage = res.message)
            }
        }
        return res
    }

    suspend fun createCloudShop(
        shopName: String,
        shopPhone: String,
        receiptHeader: String,
        receiptFooter: String,
    ): CloudResult<CloudShopInfo> {
        val session = _state.value.session ?: return CloudResult.Error("Sign in first to create a cloud shop.")
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        val res = client.createShopAndJoin(
            session = session,
            shopName = shopName,
            shopPhone = shopPhone,
            receiptHeader = receiptHeader,
            receiptFooter = receiptFooter,
            displayName = session.displayIdentity,
        )
        when (res) {
            is CloudResult.Success -> {
                saveLinkedShop(res.value)
                refreshMembersInternal(session, res.value.id)
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusMessage = "Cloud shop '${res.value.name}' linked for multi-device sync.",
                )
            }
            is CloudResult.Error -> _state.value = _state.value.copy(isBusy = false, errorMessage = res.message)
        }
        return res
    }

    suspend fun generateInviteCode(): CloudResult<CloudInviteInfo> {
        val session = _state.value.session ?: return CloudResult.Error("Sign in first.")
        val shop = _state.value.linkedShop ?: return CloudResult.Error("Create or join a cloud shop first.")
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        val res = client.createShopInvite(session, shop.id)
        _state.value = when (res) {
            is CloudResult.Success -> _state.value.copy(
                isBusy = false,
                activeInvite = res.value,
                statusMessage = "Family invite code ${res.value.code} ready (24h expiry).",
            )
            is CloudResult.Error -> _state.value.copy(isBusy = false, errorMessage = res.message)
        }
        return res
    }

    suspend fun joinByInviteCode(code: String, memberName: String): CloudResult<CloudShopInfo> {
        val session = _state.value.session ?: return CloudResult.Error("Sign in first to join a family shop.")
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        val res = client.joinShopByCode(session, code, memberName.ifBlank { session.displayIdentity })
        when (res) {
            is CloudResult.Success -> {
                saveLinkedShop(res.value)
                refreshMembersInternal(session, res.value.id)
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusMessage = "Joined '${res.value.name}' with equal family access.",
                )
            }
            is CloudResult.Error -> _state.value = _state.value.copy(isBusy = false, errorMessage = res.message)
        }
        return res
    }

    suspend fun signOut() {
        val session = _state.value.session
        if (session != null && client.isConfigured) {
            client.signOut(session)
        }
        saveSession(null)
        saveLinkedShop(null)
        _state.value = _state.value.copy(
            members = emptyList(),
            activeInvite = null,
            statusMessage = "Signed out of cloud account. Local shop data stays on this device.",
            errorMessage = null,
        )
    }

    fun enqueueOutboxEvent(
        entityType: String,
        entityId: String,
        operation: String,
        payloadJson: String,
    ) {
        val item = SyncOutboxEntity(
            id = UUID.randomUUID().toString(),
            entityType = entityType,
            entityId = entityId,
            operation = operation,
            payloadJson = payloadJson,
            createdAtEpochMs = System.currentTimeMillis(),
        )
        db.syncDao().enqueue(item)
        _state.value = _state.value.copy(pendingOutboxCount = db.syncDao().pendingCount())
    }

    suspend fun syncNow(): CloudResult<String> {
        val session = _state.value.session ?: return CloudResult.Error("Sign in first to sync.")
        val shop = _state.value.linkedShop ?: return CloudResult.Error("Link or join a cloud shop first.")
        if (!client.isConfigured) {
            return CloudResult.Error("Supabase URL and anon key are not configured in local.properties yet.")
        }
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)

        val pending = db.syncDao().pending(limit = 200)
        var pushedCount = 0
        if (pending.isNotEmpty()) {
            val grouped = pending.groupBy { it.entityType }
            for ((table, items) in grouped) {
                val rows: JsonArray = buildJsonArray {
                    items.forEach { item ->
                        runCatching { json.parseToJsonElement(item.payloadJson).jsonObject }
                            .getOrNull()
                            ?.let { add(it) }
                    }
                }
                val conflictKey = when (table) {
                    "product_barcodes" -> "shop_id,barcode"
                    "sale_bill_lines" -> "shop_id,bill_id,line_index"
                    else -> "shop_id,id"
                }
                when (val pushRes = client.upsertRows(session, table, rows, conflictKey)) {
                    is CloudResult.Success -> {
                        db.syncDao().deleteByIds(items.map { it.id })
                        pushedCount += items.size
                    }
                    is CloudResult.Error -> {
                        items.forEach { db.syncDao().markFailed(it.id, pushRes.message) }
                        _state.value = _state.value.copy(
                            isBusy = false,
                            pendingOutboxCount = db.syncDao().pendingCount(),
                            errorMessage = pushRes.message,
                        )
                        return pushRes
                    }
                }
            }
        }

        val lastSync = db.syncDao().getState(STATE_LAST_SYNC_MS)?.toLongOrNull() ?: 0L
        val stockPull = client.pullTableSince(session, "stock_movements", shop.id, "created_at_ms", lastSync)
        val ledgerPull = client.pullTableSince(session, "customer_ledger_entries", shop.id, "created_at_ms", lastSync)
        if (stockPull is CloudResult.Error) {
            _state.value = _state.value.copy(isBusy = false, errorMessage = stockPull.message)
            return stockPull
        }
        if (ledgerPull is CloudResult.Error) {
            _state.value = _state.value.copy(isBusy = false, errorMessage = ledgerPull.message)
            return ledgerPull
        }

        val nowMs = System.currentTimeMillis()
        val pulledStock = (stockPull as CloudResult.Success<JsonArray>).value
        val pulledLedger = (ledgerPull as CloudResult.Success<JsonArray>).value
        val appliedCounts = applyRemoteDeltas(pulledStock, pulledLedger)
        db.syncDao().putState(SyncStateEntity(STATE_LAST_SYNC_MS, nowMs.toString()))
        refreshMembersInternal(session, shop.id)

        val summary = "Synced: pushed $pushedCount changes, applied ${appliedCounts.first} stock & ${appliedCounts.second} ledger deltas."
        _state.value = _state.value.copy(
            isBusy = false,
            pendingOutboxCount = db.syncDao().pendingCount(),
            lastSyncEpochMs = nowMs,
            statusMessage = summary,
        )
        return CloudResult.Success(summary)
    }

    private fun applyRemoteDeltas(
        stockRows: JsonArray,
        ledgerRows: JsonArray,
    ): Pair<Int, Int> {
        var appliedStock = 0
        var appliedLedger = 0
        val localDevice = deviceId

        db.runInTransaction {
            val productDao = db.productDao()
            var nextMovOrder = productDao.maxMovementSortOrder()
            stockRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val remoteDevice = obj["device_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (remoteDevice == localDevice || productDao.hasMovement(id)) return@forEach
                val productId = obj["product_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val delta = obj["delta"]?.jsonPrimitive?.doubleOrNull ?: return@forEach
                val reason = obj["reason"]?.jsonPrimitive?.contentOrNull ?: "Remote sync"
                val createdMs = obj["created_at_ms"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
                val existingProduct = productDao.getById(productId)
                if (existingProduct != null) {
                    productDao.upsertProduct(existingProduct.copy(stock = existingProduct.stock + delta))
                    nextMovOrder += 1L
                    productDao.insertMovement(
                        StockMovementEntity(
                            id = id,
                            productId = productId,
                            productName = existingProduct.name,
                            description = reason,
                            quantityDelta = delta,
                            createdAtEpochMs = createdMs,
                            sortOrder = nextMovOrder,
                        )
                    )
                    appliedStock += 1
                }
            }

            val customerDao = db.customerDao()
            var nextLedgerOrder = customerDao.maxLedgerSortOrder()
            ledgerRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val remoteDevice = obj["device_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (remoteDevice == localDevice || customerDao.hasLedgerEntry(id)) return@forEach
                val customerId = obj["customer_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val deltaPaise = obj["delta_paise"]?.jsonPrimitive?.longOrNull ?: return@forEach
                val kind = obj["kind"]?.jsonPrimitive?.contentOrNull ?: "credit"
                val note = obj["note"]?.jsonPrimitive?.contentOrNull ?: "Remote sync"
                val refId = obj["ref_id"]?.jsonPrimitive?.contentOrNull
                val createdMs = obj["created_at_ms"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
                val existingCustomer = customerDao.getById(customerId)
                if (existingCustomer != null) {
                    customerDao.upsert(existingCustomer.copy(balancePaise = existingCustomer.balancePaise + deltaPaise))
                    nextLedgerOrder += 1L
                    customerDao.insertLedgerEntry(
                        CustomerLedgerEntryEntity(
                            id = id,
                            customerId = customerId,
                            kind = kind,
                            title = note,
                            amountPaise = deltaPaise,
                            billNumber = refId,
                            createdAtEpochMs = createdMs,
                            sortOrder = nextLedgerOrder,
                        )
                    )
                    appliedLedger += 1
                }
            }
        }
        return appliedStock to appliedLedger
    }

    private suspend fun refreshMembersInternal(session: SupabaseSession, shopId: String) {
        val res = client.listShopMembers(session, shopId)
        if (res is CloudResult.Success) {
            _state.value = _state.value.copy(members = res.value)
        }
    }

    companion object {
        private const val KEY_SESSION = "supabase_session"
        private const val KEY_SHOP = "linked_shop"
        private const val KEY_DEVICE_ID = "device_id"
        private const val STATE_LAST_SYNC_MS = "last_sync_epoch_ms"
    }
}
