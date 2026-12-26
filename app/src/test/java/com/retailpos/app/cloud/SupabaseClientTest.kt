package com.retailpos.app.cloud

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSupabaseTransport(
    private val responder: (method: String, url: String, headers: Map<String, String>, body: String?) -> HttpResponse,
) : SupabaseTransport {
    var lastMethod: String = ""
    var lastUrl: String = ""
    var lastHeaders: Map<String, String> = emptyMap()
    var lastBody: String? = null

    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): HttpResponse {
        lastMethod = method
        lastUrl = url
        lastHeaders = headers
        lastBody = body
        return responder(method, url, headers, body)
    }
}

class SupabaseClientTest {
    private val configured = SupabaseConfig(
        url = "https://demo-shop.supabase.co",
        anonKey = "anon-key-123",
    )

    @Test
    fun unconfiguredClientFailsGracefullyWithoutCallingNetwork() = runBlocking {
        var called = false
        val transport = FakeSupabaseTransport { _, _, _, _ ->
            called = true
            HttpResponse(200, "{}")
        }
        val client = SupabaseClient(SupabaseConfig("", ""), transport)
        val res = client.sendPhoneOtp("9876543210", OtpChannel.WHATSAPP)
        assertFalse(called)
        assertTrue(res is CloudResult.Error)
    }

    @Test
    fun sendPhoneOtpSupportsSmsAndWhatsappChannels() = runBlocking {
        val transport = FakeSupabaseTransport { _, _, _, _ -> HttpResponse(200, "{}") }
        val client = SupabaseClient(configured, transport)

        val whatsappRes = client.sendPhoneOtp("9876543210", OtpChannel.WHATSAPP)
        assertTrue(whatsappRes is CloudResult.Success)
        assertEquals("POST", transport.lastMethod)
        assertTrue(transport.lastUrl.endsWith("/auth/v1/otp"))
        assertTrue(transport.lastBody.orEmpty().contains("\"channel\":\"whatsapp\""))
        assertTrue(transport.lastBody.orEmpty().contains("+919876543210"))

        val smsRes = client.sendPhoneOtp("9876543210", OtpChannel.SMS)
        assertTrue(smsRes is CloudResult.Success)
        assertTrue(transport.lastBody.orEmpty().contains("\"channel\":\"sms\""))
    }

    @Test
    fun verifyPhoneOtpParsesSessionAndBuildGoogleUrlEncodesRedirect() = runBlocking {
        val transport = FakeSupabaseTransport { _, _, _, _ ->
            HttpResponse(
                200,
                """{"access_token":"jwt-1","refresh_token":"ref-1","expires_at":1799999999,"user":{"id":"u-1","phone":"+919876543210"}}""",
            )
        }
        val client = SupabaseClient(configured, transport)

        val res = client.verifyPhoneOtp("9876543210", "123456")
        assertTrue(res is CloudResult.Success)
        val session = (res as CloudResult.Success).value
        assertEquals("jwt-1", session.accessToken)
        assertEquals("u-1", session.userId)
        assertEquals("+919876543210", session.phone)

        val oauthUrl = client.buildGoogleOAuthUrl()
        assertNotNull(oauthUrl)
        assertTrue(oauthUrl!!.contains("provider=google"))
        assertTrue(oauthUrl.contains("retailpos%3A%2F%2Fauth%2Fcallback"))
    }

    @Test
    fun inviteAndAppendOnlySyncUseExpectedEndpoints() = runBlocking {
        val transport = FakeSupabaseTransport { _, url, _, _ ->
            when {
                url.endsWith("/rpc/create_shop_invite") ->
                    HttpResponse(200, """{"code":"K9M4PQ","shop_id":"s-1","expires_at":"2026-12-03T20:00:00Z"}""")
                url.endsWith("/rpc/join_shop_by_code") ->
                    HttpResponse(200, """{"id":"s-1","name":"Sharma Kirana","phone":"9811122233"}""")
                url.contains("/rest/v1/stock_movements?shop_id=eq.s-1") ->
                    HttpResponse(200, """[{"id":"m-1","product_id":"p-1","delta":-2}]""")
                else -> HttpResponse(201, "")
            }
        }
        val client = SupabaseClient(configured, transport)
        val session = SupabaseSession("jwt-1", "ref-1", "u-1", "+919876543210")

        val invite = client.createShopInvite(session, "s-1")
        assertEquals("K9M4PQ", (invite as CloudResult.Success).value.code)

        val joined = client.joinShopByCode(session, "k9m4pq", "Brother")
        assertEquals("Sharma Kirana", (joined as CloudResult.Success).value.name)

        val rows = buildJsonArray {
            add(buildJsonObject {
                put("shop_id", "s-1")
                put("id", "m-2")
                put("product_id", "p-1")
                put("delta", -1.0)
            })
        }
        val push = client.upsertRows(session, "stock_movements", rows, "shop_id,id")
        assertTrue(push is CloudResult.Success)
        assertEquals("resolution=merge-duplicates,return=minimal", transport.lastHeaders["Prefer"])

        val pull = client.pullTableSince(session, "stock_movements", "s-1", "created_at_ms", 1000L)
        assertEquals(1, (pull as CloudResult.Success).value.size)
    }

    @Test
    fun concurrentTokenRefreshDeduplicatesRefreshRequests() = runBlocking {
        var refreshCalls = 0
        val transport = FakeSupabaseTransport { _, url, _, _ ->
            if (url.contains("grant_type=refresh_token")) {
                refreshCalls++
                HttpResponse(
                    200,
                    """{"access_token":"jwt-fresh","refresh_token":"ref-fresh","user":{"id":"u-1","phone":"+919876543210"}}"""
                )
            } else {
                HttpResponse(404, "{}")
            }
        }
        val client = SupabaseClient(configured, transport)
        var current = SupabaseSession("jwt-old", "ref-old", "u-1", "+919876543210")
        val mutex = Mutex()

        suspend fun singleFlightRefresh(seenToken: String): String? = mutex.withLock {
            if (current.accessToken != seenToken) return@withLock current.accessToken
            val res = client.refreshSession(current.refreshToken)
            if (res is CloudResult.Success) {
                current = res.value
                res.value.accessToken
            } else null
        }

        val results = (1..5).map { async { singleFlightRefresh("jwt-old") } }.awaitAll()
        assertEquals(1, refreshCalls)
        assertTrue(results.all { it == "jwt-fresh" })
    }

    @Test
    fun fetchShopSubscriptionAndCreateCheckoutParseSupabaseResponses() = runBlocking {
        val transport = FakeSupabaseTransport { method, url, _, _ ->
            when {
                method == "GET" && url.contains("/rest/v1/shop_subscriptions") -> HttpResponse(
                    200,
                    """[{"shop_id":"shop-1","plan_code":"monthly_199","status":"active","current_period_end":"2027-01-15T00:00:00Z","grace_until":"2027-01-22T00:00:00Z"}]"""
                )
                method == "POST" && url.contains("/functions/v1/create-razorpay-subscription") -> HttpResponse(
                    200,
                    """{"subscription_id":"sub_123","short_url":"https://rzp.io/i/sub_123","plan_code":"monthly_199"}"""
                )
                else -> HttpResponse(404, "{}")
            }
        }
        val client = SupabaseClient(configured, transport)
        val subRes = client.fetchShopSubscription("jwt-1", "shop-1")
        assertTrue(subRes is CloudResult.Success)
        val snap = (subRes as CloudResult.Success).value
        assertNotNull(snap)
        assertEquals("monthly_199", snap?.planCode)
        assertEquals("active", snap?.status)

        val checkoutRes = client.createSubscriptionCheckout("jwt-1", "shop-1", "monthly_199")
        assertTrue(checkoutRes is CloudResult.Success)
        val checkout = (checkoutRes as CloudResult.Success).value
        assertEquals("sub_123", checkout.subscriptionId)
        assertEquals("https://rzp.io/i/sub_123", checkout.shortUrl)
    }

    @Test
    fun googleOAuthCallbackExchangesPkceWithoutStateAndRejectsMismatchedStateOrUnsolicitedCallback() = runBlocking {
        var persistedVerifier: String? = null
        var persistedState: String? = null
        val transport = FakeSupabaseTransport { _, url, _, _ ->
            if (url.contains("/auth/v1/token?grant_type=pkce")) {
                HttpResponse(
                    200,
                    """{"access_token":"g-jwt","refresh_token":"g-ref","expires_at":1799999999,"user":{"id":"u-g1","email":"owner@example.com"}}"""
                )
            } else {
                HttpResponse(404, "{}")
            }
        }

        val startClient = SupabaseClient(
            config = configured,
            transport = transport,
            savePendingPkce = { persistedVerifier = it },
            consumePendingPkce = {
                val v = persistedVerifier
                persistedVerifier = null
                v
            },
            savePendingOAuthState = { persistedState = it },
            consumePendingOAuthState = {
                val s = persistedState
                persistedState = null
                s
            },
        )
        val callbackClient = SupabaseClient(
            config = configured,
            transport = transport,
            savePendingPkce = { persistedVerifier = it },
            consumePendingPkce = {
                val v = persistedVerifier
                persistedVerifier = null
                v
            },
            savePendingOAuthState = { persistedState = it },
            consumePendingOAuthState = {
                val s = persistedState
                persistedState = null
                s
            },
        )

        // 1. Real Supabase GoTrue PKCE redirect omits top-level `state`; must succeed via PKCE verifier.
        val oauthUrl = startClient.buildGoogleOAuthUrl()
        assertNotNull(oauthUrl)
        assertTrue(oauthUrl!!.contains("code_challenge="))
        assertTrue(oauthUrl.contains("code_challenge_method=s256"))
        assertNotNull(persistedVerifier)
        assertNotNull(persistedState)
        val pkceOnlyRes = callbackClient.handleOAuthCallbackUrl("retailpos://auth/callback?code=auth-123")
        assertTrue(pkceOnlyRes is CloudResult.Success)
        val pkceSession = (pkceOnlyRes as CloudResult.Success).value
        assertEquals("g-jwt", pkceSession.accessToken)
        assertEquals("owner@example.com", pkceSession.email)
        assertEquals(null, persistedVerifier)
        assertEquals(null, persistedState)

        // 2. Unsolicited callback with no pending PKCE verifier must be rejected.
        val unsolicitedRes = callbackClient.handleOAuthCallbackUrl("retailpos://auth/callback?code=stolen-123")
        assertTrue(unsolicitedRes is CloudResult.Error)

        // 3. Mismatched `state` parameter (when present) must be rejected and clear pending PKCE.
        startClient.buildGoogleOAuthUrl()
        val badStateRes = callbackClient.handleOAuthCallbackUrl("retailpos://auth/callback?code=auth-123&state=wrong-state")
        assertTrue(badStateRes is CloudResult.Error)
        assertEquals(null, persistedVerifier)
        assertEquals(null, persistedState)

        // 4. Matching `state` parameter (when present) succeeds.
        startClient.buildGoogleOAuthUrl()
        val generatedState = persistedState!!
        val okRes = callbackClient.handleOAuthCallbackUrl("retailpos://auth/callback?code=auth-123&state=$generatedState")
        assertTrue(okRes is CloudResult.Success)
        val session = (okRes as CloudResult.Success).value
        assertEquals("g-jwt", session.accessToken)
        assertEquals("g-ref", session.refreshToken)
        assertEquals("u-g1", session.userId)
        assertEquals("owner@example.com", session.email)
        assertEquals(null, persistedVerifier)
        assertEquals(null, persistedState)
    }

    @Test
    fun googleOAuthCallbackWithErrorDescriptionReturnsError() = runBlocking {
        var called = false
        val transport = FakeSupabaseTransport { _, _, _, _ ->
            called = true
            HttpResponse(200, "{}")
        }
        val client = SupabaseClient(configured, transport)
        val res = client.handleOAuthCallbackUrl(
            "retailpos://auth/callback?error=access_denied&error_description=User%20cancelled%20sign-in"
        )
        assertFalse(called)
        assertTrue(res is CloudResult.Error)
        assertEquals("User cancelled sign-in", (res as CloudResult.Error).message)
    }

    @Test
    fun createShopInviteParsesJsonObjectAndSingleElementArrayWithShopIdFallback() = runBlocking {
        var returnArray = false
        val transport = FakeSupabaseTransport { _, url, _, _ ->
            assertTrue(url.endsWith("/rpc/create_shop_invite"))
            if (returnArray) {
                HttpResponse(200, """[{"code":"AB12CD34EF","expires_at":"2026-12-23T12:00:00Z"}]""")
            } else {
                HttpResponse(200, """{"code":"99AABBCCDD","shop_id":"s-obj","expires_at":"2026-12-23T12:00:00Z"}""")
            }
        }
        val client = SupabaseClient(configured, transport)
        val session = SupabaseSession("jwt-1", "ref-1", "u-1", "+919876543210")

        val objRes = client.createShopInvite(session, "s-fallback")
        assertTrue(objRes is CloudResult.Success)
        val objInvite = (objRes as CloudResult.Success).value
        assertEquals("99AABBCCDD", objInvite.code)
        assertEquals("s-obj", objInvite.shopId)

        returnArray = true
        val arrRes = client.createShopInvite(session, "s-fallback")
        assertTrue(arrRes is CloudResult.Success)
        val arrInvite = (arrRes as CloudResult.Success).value
        assertEquals("AB12CD34EF", arrInvite.code)
        assertEquals("s-fallback", arrInvite.shopId)
        assertEquals("2026-12-23T12:00:00Z", arrInvite.expiresAt)
    }

    @Test
    fun pullTableSinceUsesGteFilterWithLimitAndOffset() = runBlocking {
        val transport = FakeSupabaseTransport { _, _, _, _ ->
            HttpResponse(200, """[{"id":"m-1","created_at_ms":1000}]""")
        }
        val client = SupabaseClient(configured, transport)
        val session = SupabaseSession("jwt-1", "ref-1", "u-1", "+919876543210")

        val res = client.pullTableSince(
            session = session,
            table = "stock_movements",
            shopId = "s-1",
            timeColumn = "created_at_ms",
            sinceEpochMs = 1000L,
            offset = 500,
            pageSize = 250,
        )
        assertTrue(res is CloudResult.Success)
        assertTrue(transport.lastUrl.contains("created_at_ms=gte.1000"))
        assertTrue(transport.lastUrl.contains("limit=250"))
        assertTrue(transport.lastUrl.contains("offset=500"))
    }

    @Test
    fun parseIsoEpochMsSupportsOffsetAndZFormats() {
        val client = SupabaseClient(configured, FakeSupabaseTransport { _, _, _, _ -> HttpResponse(200, "{}") })
        val fromZ = client.parseIsoEpochMs("2027-01-15T12:30:45Z")
        val fromOffset = client.parseIsoEpochMs("2027-01-15T12:30:45+00:00")
        val fromIst = client.parseIsoEpochMs("2027-01-15T18:00:45+05:30")
        assertNotNull(fromZ)
        assertEquals(fromZ, fromOffset)
        assertEquals(fromZ, fromIst)
        assertEquals(null, client.parseIsoEpochMs(""))
        assertEquals(null, client.parseIsoEpochMs("not-a-timestamp"))
    }

    @Test
    fun createCheckoutParsesKeyIdAndVerifySubscriptionParsesActiveSnapshot() = runBlocking {
        val transport = FakeSupabaseTransport { method, url, _, body ->
            when {
                method == "POST" && url.endsWith("/functions/v1/create-razorpay-subscription") -> HttpResponse(
                    200,
                    """{"subscription_id":"sub_native_1","short_url":"","plan_code":"annual_1999","key_id":"rzp_test_abc123"}"""
                )
                method == "POST" && url.endsWith("/functions/v1/verify-razorpay-subscription") -> {
                    assertTrue(body.orEmpty().contains("sub_native_1"))
                    assertTrue(body.orEmpty().contains("pay_999"))
                    assertTrue(body.orEmpty().contains("sig_xyz"))
                    HttpResponse(
                        200,
                        """{"ok":true,"subscription":{"shop_id":"shop-1","plan_code":"annual_1999","status":"active","current_period_end":"2027-12-23T00:00:00+00:00","grace_until":"2027-12-30T00:00:00+00:00","updated_at":"2026-12-23T00:00:00+00:00"}}"""
                    )
                }
                else -> HttpResponse(404, "{}")
            }
        }
        val client = SupabaseClient(configured, transport)

        val checkoutRes = client.createSubscriptionCheckout("jwt-1", "shop-1", "annual_1999")
        assertTrue(checkoutRes is CloudResult.Success)
        val checkout = (checkoutRes as CloudResult.Success).value
        assertEquals("sub_native_1", checkout.subscriptionId)
        assertEquals("rzp_test_abc123", checkout.keyId)
        assertEquals("annual_1999", checkout.planCode)

        val verifyRes = client.verifySubscriptionPayment(
            accessToken = "jwt-1",
            shopId = "shop-1",
            subscriptionId = "sub_native_1",
            paymentId = "pay_999",
            signature = "sig_xyz",
        )
        assertTrue(verifyRes is CloudResult.Success)
        val snap = (verifyRes as CloudResult.Success).value
        assertNotNull(snap)
        assertEquals("active", snap?.status)
        assertEquals("annual_1999", snap?.planCode)
        assertNotNull(snap?.currentPeriodEndEpochMs)
        assertNotNull(snap?.graceUntilEpochMs)
    }

    @Test
    fun fetchUserShopsParsesNestedShopsAndOrdersOwnerFirst() = runBlocking {
        val transport = FakeSupabaseTransport { method, url, _, _ ->
            assertEquals("GET", method)
            assertTrue(url.contains("/rest/v1/shop_members?user_id=eq.u-1"))
            assertTrue(url.contains("select=shop_id,role,joined_at,shops(id,name,phone,receipt_header,receipt_footer,created_at,shop_subscriptions(status,plan_code))"))
            assertTrue(url.contains("order=joined_at.asc"))
            HttpResponse(
                200,
                """[
                    {"shop_id":"s-staff","role":"staff","shops":{"id":"s-staff","name":"Brother Shop","phone":"9111122222","receipt_header":"H1","receipt_footer":"F1"}},
                    {"shop_id":"s-owner","role":"owner","shops":{"id":"s-owner","name":"My Kirana","phone":"9876543210","receipt_header":"Welcome","receipt_footer":"Thanks"}}
                ]"""
            )
        }
        val client = SupabaseClient(configured, transport)
        val session = SupabaseSession("jwt-1", "ref-1", "u-1", "+919876543210")

        val res = client.fetchUserShops(session)
        assertTrue(res is CloudResult.Success)
        val shops = (res as CloudResult.Success).value
        assertEquals(2, shops.size)
        assertEquals("s-owner", shops[0].id)
        assertEquals("My Kirana", shops[0].name)
        assertEquals("Welcome", shops[0].receiptHeader)
        assertEquals("s-staff", shops[1].id)
    }

    @Test
    fun pullTableSinceUsesIdForShopsAndShopIdForOtherTables() = runBlocking {
        val seenUrls = mutableListOf<String>()
        val transport = FakeSupabaseTransport { method, url, _, _ ->
            assertEquals("GET", method)
            seenUrls += url
            HttpResponse(200, "[]")
        }
        val client = SupabaseClient(configured, transport)
        val session = SupabaseSession("jwt-1", "ref-1", "u-1", "+919876543210")

        val shopsRes = client.pullTableSince(
            session = session,
            table = "shops",
            shopId = "shop-123",
            timeColumn = "updated_at_ms",
            sinceEpochMs = 0L,
        )
        assertTrue(shopsRes is CloudResult.Success)

        val productsRes = client.pullTableSince(
            session = session,
            table = "products",
            shopId = "shop-123",
            timeColumn = "updated_at_ms",
            sinceEpochMs = 0L,
        )
        assertTrue(productsRes is CloudResult.Success)

        assertEquals(2, seenUrls.size)
        assertTrue(seenUrls[0].contains("/rest/v1/shops?id=eq.shop-123&updated_at_ms=gte.0"))
        assertTrue(seenUrls[0].contains("order=updated_at_ms.asc,id.asc"))
        assertTrue(seenUrls[1].contains("/rest/v1/products?shop_id=eq.shop-123&updated_at_ms=gte.0"))
        assertTrue(seenUrls[1].contains("order=updated_at_ms.asc,id.asc"))
    }

    @Test
    fun deleteAccountSendsAuthenticatedPostAndMapsResponses() = runBlocking {
        var shouldSucceed = true
        val transport = FakeSupabaseTransport { method, url, headers, body ->
            assertEquals("POST", method)
            assertEquals("https://demo-shop.supabase.co/functions/v1/delete-account", url)
            assertEquals("Bearer jwt-del-1", headers["Authorization"])
            assertEquals("anon-key-123", headers["apikey"])
            assertEquals("application/json", headers["Content-Type"])
            assertEquals("{}", body)
            if (shouldSucceed) {
                HttpResponse(200, """{"deleted":true,"deleted_shop_ids":["shop-1"]}""")
            } else {
                HttpResponse(500, """{"error":"Failed to delete cloud account"}""")
            }
        }
        val client = SupabaseClient(configured, transport)
        val session = SupabaseSession("jwt-del-1", "ref-1", "u-1", "+919876543210")

        val okRes = client.deleteAccount(session)
        assertTrue(okRes is CloudResult.Success)

        shouldSucceed = false
        val errRes = client.deleteAccount(session)
        assertTrue(errRes is CloudResult.Error)
        assertEquals("Failed to delete cloud account", (errRes as CloudResult.Error).message)
        assertEquals(500, errRes.code)
    }

    @Test
    fun createOrderCheckoutAndVerifyOrderPaymentUsePrepaidOrderFields() = runBlocking {
        val transport = FakeSupabaseTransport { method, url, _, body ->
            when {
                method == "POST" && url.endsWith("/functions/v1/create-razorpay-subscription") -> HttpResponse(
                    200,
                    """{"order_id":"order_abc123","amount_paise":99900,"currency":"INR","plan_code":"solo_annual_999","key_id":"rzp_live_123","subscription_id":"","short_url":""}"""
                )
                method == "POST" && url.endsWith("/functions/v1/verify-razorpay-subscription") -> {
                    assertTrue(body.orEmpty().contains("\"order_id\":\"order_abc123\""))
                    assertTrue(body.orEmpty().contains("\"payment_id\":\"pay_solo_1\""))
                    assertTrue(body.orEmpty().contains("\"signature\":\"sig_solo_1\""))
                    HttpResponse(
                        200,
                        """{"ok":true,"subscription":{"shop_id":"shop-1","plan_code":"solo_annual_999","status":"active","current_period_end":"2027-12-24T00:00:00+00:00","grace_until":"2027-12-31T00:00:00+00:00"}}"""
                    )
                }
                else -> HttpResponse(404, "{}")
            }
        }
        val client = SupabaseClient(configured, transport)

        val checkoutRes = client.createSubscriptionCheckout("jwt-1", "shop-1", "solo_annual_999")
        assertTrue(checkoutRes is CloudResult.Success)
        val checkout = (checkoutRes as CloudResult.Success).value
        assertEquals("order_abc123", checkout.orderId)
        assertEquals(99900L, checkout.amountPaise)
        assertEquals("INR", checkout.currency)
        assertEquals("solo_annual_999", checkout.planCode)
        assertEquals("rzp_live_123", checkout.keyId)

        val verifyRes = client.verifySubscriptionPayment(
            accessToken = "jwt-1",
            shopId = "shop-1",
            paymentId = "pay_solo_1",
            signature = "sig_solo_1",
            orderId = "order_abc123",
        )
        assertTrue(verifyRes is CloudResult.Success)
        val snap = (verifyRes as CloudResult.Success).value
        assertEquals("solo_annual_999", snap?.planCode)
        assertEquals("active", snap?.status)
    }
}
