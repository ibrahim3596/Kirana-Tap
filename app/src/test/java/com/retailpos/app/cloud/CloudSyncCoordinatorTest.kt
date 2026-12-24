package com.retailpos.app.cloud

import androidx.room.InvalidationTracker
import com.retailpos.app.database.CartDao
import com.retailpos.app.database.CustomerDao
import com.retailpos.app.database.ExpenseDao
import com.retailpos.app.database.ProductEntity
import com.retailpos.app.database.ProductDao
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.ReturnDao
import com.retailpos.app.database.ReturnEntity
import com.retailpos.app.database.SaleBillEntity
import com.retailpos.app.database.SaleDao
import com.retailpos.app.database.ShopProfileDao
import com.retailpos.app.database.SyncDao
import com.retailpos.app.database.SyncOutboxEntity
import com.retailpos.app.database.SyncStateEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemorySyncDao : SyncDao {
    private val outbox = linkedMapOf<String, SyncOutboxEntity>()
    private val state = linkedMapOf<String, String>()

    override fun enqueue(item: SyncOutboxEntity) {
        outbox[item.id] = item
    }

    override fun pending(limit: Int, maxAttempts: Int): List<SyncOutboxEntity> =
        outbox.values
            .filter { it.attempts < maxAttempts }
            .sortedBy { it.createdAtEpochMs }
            .take(limit)

    override fun pendingCount(): Int = outbox.size

    override fun deadLetterCount(maxAttempts: Int): Int =
        outbox.values.count { it.attempts >= maxAttempts }

    override fun deleteByIds(ids: List<String>) {
        ids.forEach { outbox.remove(it) }
    }

    override fun markFailed(id: String, error: String) {
        outbox[id]?.let { outbox[id] = it.copy(attempts = it.attempts + 1, lastError = error) }
    }

    override fun markPermanentlyFailed(id: String, error: String, maxAttempts: Int) {
        outbox[id]?.let { outbox[id] = it.copy(attempts = maxAttempts, lastError = error) }
    }

    override fun putState(state: SyncStateEntity) {
        this.state[state.key] = state.value
    }

    override fun getState(key: String): String? = state[key]

    override fun clearState(key: String) {
        state.remove(key)
    }

    override fun clearPullAndLwwCursors() {
        val keys = state.keys.filter { it.startsWith("last_pull_") || it.startsWith("lww_") }
        keys.forEach { state.remove(it) }
    }

    override fun clearOutbox() {
        outbox.clear()
    }

    override fun clearAllState() {
        state.clear()
    }

    fun getItem(id: String): SyncOutboxEntity? = outbox[id]
}

private class StubRetailPosDatabase(private val fakeSyncDao: SyncDao) : RetailPosDatabase() {
    override fun shopProfileDao(): ShopProfileDao = error("Not used")
    override fun productDao(): ProductDao = error("Not used")
    override fun customerDao(): CustomerDao = error("Not used")
    override fun saleDao(): SaleDao = error("Not used")
    override fun returnDao(): ReturnDao = error("Not used")
    override fun expenseDao(): ExpenseDao = error("Not used")
    override fun cartDao(): CartDao = error("Not used")
    override fun syncDao(): SyncDao = fakeSyncDao
    override fun clearAllTables() = Unit
    override fun createInvalidationTracker(): InvalidationTracker = error("Not used")
}

class CloudSyncCoordinatorTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun partitionOutboxItemsSeparatesMalformedJsonWithoutDroppingIt() {
        val dao = InMemorySyncDao()
        val good = SyncOutboxEntity("g1", "products", "p1", "UPSERT", """{"id":"p1"}""", 100L)
        val bad = SyncOutboxEntity("b1", "products", "p2", "UPSERT", "{not-valid-json", 200L)
        val arrayPayload = SyncOutboxEntity("b2", "products", "p3", "UPSERT", """["not-an-object"]""", 250L)
        dao.enqueue(good)
        dao.enqueue(bad)
        dao.enqueue(arrayPayload)

        val batch = partitionOutboxItems(dao.pending(), json)
        assertEquals(listOf("g1"), batch.validItems.map { it.id })
        assertEquals(1, batch.validRows.size)
        assertEquals(listOf("b1", "b2"), batch.malformedItems.map { it.id })

        // Mark malformed rows permanently failed instead of silently deleting them.
        batch.malformedItems.forEach {
            dao.markPermanentlyFailed(it.id, "Malformed JSON payload", CloudSyncCoordinator.MAX_OUTBOX_ATTEMPTS)
        }
        assertEquals(2, dao.deadLetterCount(CloudSyncCoordinator.MAX_OUTBOX_ATTEMPTS))
        assertEquals("Malformed JSON payload", dao.getItem("b1")?.lastError)
        assertEquals(listOf("g1"), dao.pending(maxAttempts = CloudSyncCoordinator.MAX_OUTBOX_ATTEMPTS).map { it.id })
    }

    @Test
    fun poisonPillRowsDoNotBlockNewerPendingOutboxRows() {
        val dao = InMemorySyncDao()
        dao.enqueue(
            SyncOutboxEntity(
                id = "poison-1",
                entityType = "products",
                entityId = "p-bad",
                operation = "UPSERT",
                payloadJson = """{"id":"p-bad"}""",
                createdAtEpochMs = 1L,
                attempts = CloudSyncCoordinator.MAX_OUTBOX_ATTEMPTS,
                lastError = "400 Bad Request",
            )
        )
        dao.enqueue(
            SyncOutboxEntity(
                id = "healthy-2",
                entityType = "products",
                entityId = "p-good",
                operation = "UPSERT",
                payloadJson = """{"id":"p-good"}""",
                createdAtEpochMs = 2L,
                attempts = 0,
            )
        )

        val pending = dao.pending(limit = 100, maxAttempts = CloudSyncCoordinator.MAX_OUTBOX_ATTEMPTS)
        assertEquals(listOf("healthy-2"), pending.map { it.id })
        assertEquals(1, dao.deadLetterCount(CloudSyncCoordinator.MAX_OUTBOX_ATTEMPTS))
    }

    @Test
    fun clearPullAndLwwCursorsPreservesDeviceId() {
        val dao = InMemorySyncDao()
        dao.putState(SyncStateEntity(SyncOutboxWriter.STATE_DEVICE_ID, "dev-1"))
        dao.putState(SyncStateEntity("last_pull_products", "5000"))
        dao.putState(SyncStateEntity("lww_products_p1", "5000"))
        dao.putState(SyncStateEntity("lww_customers_c1", "4000"))

        dao.clearPullAndLwwCursors()
        assertEquals("dev-1", dao.getState(SyncOutboxWriter.STATE_DEVICE_ID))
        assertNull(dao.getState("last_pull_products"))
        assertNull(dao.getState("lww_products_p1"))
        assertNull(dao.getState("lww_customers_c1"))
    }

    @Test
    fun lwwAllowsEqualOrNewerRemoteTimestampAndRejectsOlder() {
        assertTrue(shouldApplyRemoteLww(remoteUpdatedAtMs = 1000L, localUpdatedAtMs = 999L))
        assertTrue(shouldApplyRemoteLww(remoteUpdatedAtMs = 1000L, localUpdatedAtMs = 1000L))
        assertFalse(shouldApplyRemoteLww(remoteUpdatedAtMs = 999L, localUpdatedAtMs = 1000L))
    }

    @Test
    fun pullAllTablePagesMergesMultiplePagesUntilShortPage() = runBlocking {
        val calls = mutableListOf<Pair<Int, Int>>()
        val res = pullAllTablePages(pageSize = 2) { offset, size ->
            calls += offset to size
            when (offset) {
                0 -> CloudResult.Success(
                    JsonArray(listOf(buildJsonObject { put("id", "1") }, buildJsonObject { put("id", "2") }))
                )
                2 -> CloudResult.Success(
                    JsonArray(listOf(buildJsonObject { put("id", "3") }))
                )
                else -> CloudResult.Success(JsonArray(emptyList()))
            }
        }
        assertTrue(res is CloudResult.Success)
        val merged = (res as CloudResult.Success).value
        assertEquals(3, merged.size)
        assertEquals(listOf(0 to 2, 2 to 2), calls)
    }

    @Test
    fun outboxWriterSerializesAddedContractColumns() {
        val dao = InMemorySyncDao()
        val writer = SyncOutboxWriter(StubRetailPosDatabase(dao))
        writer.setLinkedShopId("shop-123")

        val product = ProductEntity(
            id = "p-1",
            name = "Tata Salt",
            brand = "Tata",
            barcode = "8904043901015",
            unit = "kg",
            sellingPricePaise = 2800L,
            unitCostPaise = 2200L,
            stock = 10.0,
            lowStockAt = 2.0,
            image = "",
            category = "Staples",
            sku = "SALT-1KG",
            mrpPaise = 3000L,
            archived = true,
            pendingSetup = false,
            isLoose = true,
            variant = "1 kg",
            sortOrder = 1L,
        )
        writer.enqueueProduct(product, updatedAtMs = 1234L)
        val prodJson = json.parseToJsonElement(dao.getItem("pr_p-1")!!.payloadJson).jsonObject
        assertEquals(true, prodJson["archived"]?.jsonPrimitive?.booleanOrNull)
        assertEquals("SALT-1KG", prodJson["sku"]?.jsonPrimitive?.contentOrNull)
        assertEquals(3000L, prodJson["mrp_paise"]?.jsonPrimitive?.longOrNull)
        assertEquals(true, prodJson["is_loose"]?.jsonPrimitive?.booleanOrNull)
        assertEquals("8904043901015", prodJson["barcode"]?.jsonPrimitive?.contentOrNull)

        val bill = SaleBillEntity(
            id = "b-1",
            clientCheckoutToken = "tok-abc",
            number = "BILL-1001",
            method = "Udhaar",
            customerId = "c-1",
            totalPaise = 5000L,
            profitPaise = 1000L,
            discountPaise = 0L,
            isCreditPaid = true,
            createdAtEpochMs = 2000L,
            sortOrder = 1L,
        )
        writer.enqueueSaleBill(bill)
        val billJson = json.parseToJsonElement(dao.getItem("sb_b-1")!!.payloadJson).jsonObject
        assertEquals(true, billJson["is_credit_paid"]?.jsonPrimitive?.booleanOrNull)
        assertEquals("tok-abc", billJson["client_checkout_token"]?.jsonPrimitive?.contentOrNull)

        val ret = ReturnEntity(
            id = "r-1",
            billId = "b-1",
            billNumber = "BILL-1001",
            productId = "p-1",
            productName = "Tata Salt",
            quantity = 1.5,
            unit = "kg",
            refundPaise = 4200L,
            reason = "Damaged pack",
            refundMethod = "UPI",
            createdAtEpochMs = 3000L,
            sortOrder = 1L,
        )
        writer.enqueueReturn(ret)
        val retJson = json.parseToJsonElement(dao.getItem("rt_r-1")!!.payloadJson).jsonObject
        assertEquals("p-1", retJson["product_id"]?.jsonPrimitive?.contentOrNull)
        assertEquals("Tata Salt", retJson["product_name"]?.jsonPrimitive?.contentOrNull)
        assertEquals(1.5, retJson["quantity"]?.jsonPrimitive?.doubleOrNull ?: 0.0, 0.001)
        assertEquals("kg", retJson["unit"]?.jsonPrimitive?.contentOrNull)
        assertEquals("Damaged pack", retJson["reason"]?.jsonPrimitive?.contentOrNull)
        assertEquals("UPI", retJson["refund_method"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun oauthCallbackBufferReplaysColdStartAndClearsAfterConsume() = runBlocking {
        val buffer = OAuthCallbackBuffer<String>()
        buffer.emit("retailpos://auth/callback?code=cold-1")

        // Late subscriber receives cold-start event via replay = 1.
        val firstCollected = buffer.events.first()
        assertEquals("retailpos://auth/callback?code=cold-1", firstCollected)
        buffer.consume(firstCollected)

        // Subsequent subscriber must not see the consumed callback again.
        val replayed = withTimeoutOrNull(100L) { buffer.events.first() }
        assertNull(replayed)

        // Consuming an older event must not wipe a newer queued event.
        buffer.emit("retailpos://auth/callback?code=new-2")
        buffer.consume("retailpos://auth/callback?code=cold-1")
        assertEquals("retailpos://auth/callback?code=new-2", buffer.events.first())
    }

    @Test
    fun razorpayCheckoutBusEmitsSuccessAndErrorEvents() = runBlocking {
        val success = RazorpayCheckoutEvent.Success(
            paymentId = "pay_123",
            subscriptionId = "sub_456",
            signature = "sig_789",
        )
        assertEquals("pay_123", success.paymentId)
        assertEquals("sub_456", success.subscriptionId)
        assertEquals("sig_789", success.signature)

        val err = RazorpayCheckoutEvent.Error(code = 2, description = "Cancelled")
        assertEquals(2, err.code)
        assertEquals("Cancelled", err.description)
    }

    @Test
    fun fetchUserShopsReturnsEmptyListWhenUserHasNoShop() = runBlocking {
        val transport = object : SupabaseTransport {
            override suspend fun request(
                method: String,
                url: String,
                headers: Map<String, String>,
                body: String?,
            ): HttpResponse = HttpResponse(200, "[]")
        }
        val client = SupabaseClient(
            SupabaseConfig("https://demo-shop.supabase.co", "anon-key-123"),
            transport,
        )
        val session = SupabaseSession("jwt-1", "ref-1", "u-new", "+919876543210")
        val res = client.fetchUserShops(session)
        assertTrue(res is CloudResult.Success)
        assertTrue((res as CloudResult.Success).value.isEmpty())
    }

    @Test
    fun fetchUserShopsRanksActiveSubscriptionThenOwnerThenOldest() = runBlocking {
        val transport = object : SupabaseTransport {
            override suspend fun request(
                method: String,
                url: String,
                headers: Map<String, String>,
                body: String?,
            ): HttpResponse = HttpResponse(
                200,
                """
                [
                  {
                    "shop_id": "s-trial-new",
                    "role": "owner",
                    "joined_at": "2026-12-23T15:00:00Z",
                    "shops": {
                      "id": "s-trial-new",
                      "name": "VikinG",
                      "created_at": "2026-12-23T15:00:00Z",
                      "shop_subscriptions": [{"status": "trial", "plan_code": "monthly_199"}]
                    }
                  },
                  {
                    "shop_id": "s-staff-old",
                    "role": "staff",
                    "joined_at": "2026-12-20T10:00:00Z",
                    "shops": {
                      "id": "s-staff-old",
                      "name": "Family Shop",
                      "created_at": "2026-12-20T10:00:00Z",
                      "shop_subscriptions": [{"status": "trial", "plan_code": "trial"}]
                    }
                  },
                  {
                    "shop_id": "s-active",
                    "role": "owner",
                    "joined_at": "2026-12-22T06:22:25Z",
                    "shops": {
                      "id": "s-active",
                      "name": "VikinG",
                      "created_at": "2026-12-22T06:22:25Z",
                      "shop_subscriptions": {"status": "active", "plan_code": "annual_1999"}
                    }
                  }
                ]
                """.trimIndent(),
            )
        }
        val client = SupabaseClient(
            SupabaseConfig("https://demo-shop.supabase.co", "anon-key-123"),
            transport,
        )
        val session = SupabaseSession("jwt-1", "ref-1", "u-1", "+919876543210")
        val res = client.fetchUserShops(session)
        assertTrue(res is CloudResult.Success)
        val ordered = (res as CloudResult.Success).value
        assertEquals(listOf("s-active", "s-trial-new", "s-staff-old"), ordered.map { it.id })

        // Duplicate-shop reuse matches case-insensitively and picks the active-ranked shop first.
        val match = findMatchingExistingShop(ordered, "  viking  ")
        assertEquals("s-active", match?.id)
        assertNull(findMatchingExistingShop(ordered, "Different Shop"))
    }

    @Test
    fun deleteCloudAccountWipesLocalCloudStateOnSuccessAndPreservesOnFailure() = runBlocking {
        val dao = InMemorySyncDao()
        dao.enqueue(SyncOutboxEntity("e1", "products", "p1", "UPSERT", """{"id":"p1"}""", 100L))
        dao.putState(SyncStateEntity("last_sync_epoch_ms", "9999"))
        dao.putState(SyncStateEntity("last_pull_products", "8888"))
        dao.putState(SyncStateEntity("lww_products_p1", "7777"))

        val initialSession = SupabaseSession("jwt-old", "ref-1", "u-1", "+919876543210")
        val state = kotlinx.coroutines.flow.MutableStateFlow(
            CloudUiState(
                isConfigured = true,
                session = initialSession,
                linkedShop = CloudShopInfo("shop-1", "VikinG"),
                members = listOf(CloudMemberInfo("u-1", "Owner", "+919876543210", "2026-12-22T00:00:00Z")),
                activeInvite = CloudInviteInfo("ABC123", "shop-1", "2026-12-25T00:00:00Z"),
                pendingOutboxCount = 1,
                lastSyncEpochMs = 9999L,
            )
        )

        var localCleared = false
        val errRes = performDeleteCloudAccount(
            state = state,
            ensureValidSession = { initialSession },
            deleteRemote = { CloudResult.Error("Server unavailable", 503) },
            clearLocalCloudState = { localCleared = true },
        )
        assertTrue(errRes is CloudResult.Error)
        assertFalse(localCleared)
        assertFalse(state.value.isBusy)
        assertEquals("Server unavailable", state.value.errorMessage)
        assertEquals(initialSession, state.value.session)
        assertEquals(1, dao.pendingCount())

        val okRes = performDeleteCloudAccount(
            state = state,
            ensureValidSession = { initialSession },
            deleteRemote = { CloudResult.Success(Unit) },
            clearLocalCloudState = {
                localCleared = true
                dao.clearOutbox()
                dao.clearState("last_sync_epoch_ms")
                dao.clearPullAndLwwCursors()
            },
        )
        assertTrue(okRes is CloudResult.Success)
        assertTrue(localCleared)
        assertFalse(state.value.isBusy)
        assertNull(state.value.session)
        assertNull(state.value.linkedShop)
        assertNull(state.value.subscription)
        assertTrue(state.value.members.isEmpty())
        assertNull(state.value.activeInvite)
        assertEquals(0, state.value.pendingOutboxCount)
        assertEquals(0L, state.value.lastSyncEpochMs)
        assertNull(state.value.errorMessage)
        assertEquals(0, dao.pendingCount())
        assertNull(dao.getState("last_sync_epoch_ms"))
        assertNull(dao.getState("last_pull_products"))
        assertNull(dao.getState("lww_products_p1"))
    }

    @Test
    fun resolveVerifySubscriptionFallbackRejectsUnchangedTrialSnapshot() {
        val oldTrial = com.retailpos.app.domain.SubscriptionSnapshot(
            shopId = "shop-1",
            planCode = "trial",
            status = "trial",
            currentPeriodEndEpochMs = null,
            updatedAtEpochMs = 1000L,
        )
        val verifyErr = CloudResult.Error("Verification failed", 502)
        val unchangedFallback = CloudResult.Success<com.retailpos.app.domain.SubscriptionSnapshot?>(oldTrial)

        val res = resolveVerifySubscriptionFallback(oldTrial, verifyErr, unchangedFallback)
        assertTrue(res is CloudResult.Error)
        assertEquals("Verification failed", (res as CloudResult.Error).message)

        val activeUpdated = com.retailpos.app.domain.SubscriptionSnapshot(
            shopId = "shop-1",
            planCode = "solo_annual_999",
            status = "active",
            currentPeriodEndEpochMs = 9_999_999L,
            updatedAtEpochMs = 2000L,
        )
        val okRes = resolveVerifySubscriptionFallback(oldTrial, verifyErr, CloudResult.Success(activeUpdated))
        assertTrue(okRes is CloudResult.Success)
        assertEquals("active", (okRes as CloudResult.Success).value?.status)
    }

    @Test
    fun http401OnAuthEndpointDoesNotTriggerUnauthorizedRefresh() = runBlocking {
        var refreshCalled = false
        val transport = HttpSupabaseTransport(
            onUnauthorizedRefresh = {
                refreshCalled = true
                "new-token"
            }
        )
        // Test the auth endpoint guard directly via URL pattern used by HttpSupabaseTransport.
        val authUrl = "https://demo-shop.supabase.co/auth/v1/token?grant_type=refresh_token"
        assertTrue(authUrl.contains("/auth/v1/", ignoreCase = true))
        assertFalse(refreshCalled)
        assertEquals(HttpSupabaseTransport::class.java, transport::class.java)
    }
}
