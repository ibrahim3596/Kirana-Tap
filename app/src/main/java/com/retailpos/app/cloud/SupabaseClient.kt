package com.retailpos.app.cloud

import android.net.Uri
import com.retailpos.app.domain.SubscriptionSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

class SupabaseClient(
    private val config: SupabaseConfig = SupabaseConfig.fromBuildConfig(),
    private val transport: SupabaseTransport = HttpSupabaseTransport(),
    private val savePendingPkce: ((String) -> Unit)? = null,
    private val consumePendingPkce: (() -> String?)? = null,
    private val savePendingOAuthState: ((String?) -> Unit)? = null,
    private val consumePendingOAuthState: (() -> String?)? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val isConfigured: Boolean get() = config.isConfigured

    private fun baseHeaders(accessToken: String? = null): MutableMap<String, String> = mutableMapOf(
        "apikey" to config.anonKey,
        "Content-Type" to "application/json",
    ).apply {
        if (!accessToken.isNullOrBlank()) {
            put("Authorization", "Bearer $accessToken")
        }
    }

    private fun requireConfigured(): CloudResult.Error? =
        if (!config.isConfigured) {
            CloudResult.Error("Supabase URL and anon key are not configured in local.properties yet.")
        } else {
            null
        }

    // --- 1. Auth: Phone OTP (SMS or WhatsApp) & Google OAuth ---

    suspend fun sendPhoneOtp(
        phoneTenDigits: String,
        channel: OtpChannel = OtpChannel.SMS,
    ): CloudResult<Unit> {
        requireConfigured()?.let { return it }
        val clean = phoneTenDigits.filter(Char::isDigit).takeLast(10)
        if (clean.length != 10) return CloudResult.Error("Enter a valid 10-digit mobile number.")

        val payload = buildJsonObject {
            put("phone", "+91$clean")
            put("channel", channel.wireValue)
            put("create_user", true)
        }.toString()

        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/auth/v1/otp",
            headers = baseHeaders(),
            body = payload,
        )
        return if (res.isSuccessful) {
            CloudResult.Success(Unit)
        } else {
            CloudResult.Error(extractError(res.body, "Could not send ${channel.label}"), res.statusCode)
        }
    }

    suspend fun verifyPhoneOtp(
        phoneTenDigits: String,
        otpCode: String,
    ): CloudResult<SupabaseSession> {
        requireConfigured()?.let { return it }
        val clean = phoneTenDigits.filter(Char::isDigit).takeLast(10)
        val token = otpCode.filter(Char::isDigit)
        if (clean.length != 10 || token.length < 4) {
            return CloudResult.Error("Enter your 10-digit mobile number and OTP.")
        }

        val payload = buildJsonObject {
            put("phone", "+91$clean")
            put("token", token)
            put("type", "sms")
        }.toString()

        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/auth/v1/verify",
            headers = baseHeaders(),
            body = payload,
        )
        return parseSessionResponse(res, "OTP verification failed")
    }

    @Volatile private var pendingPkceVerifier: String? = null
    @Volatile private var pendingOAuthState: String? = null

    fun buildGoogleOAuthUrl(redirectTo: String = REDIRECT_URI): String? {
        if (!config.isConfigured) return null
        val rng = java.security.SecureRandom()
        val verifierBytes = ByteArray(32).also { rng.nextBytes(it) }
        val urlEncoder = java.util.Base64.getUrlEncoder().withoutPadding()
        val verifier = urlEncoder.encodeToString(verifierBytes)
        val challengeBytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = urlEncoder.encodeToString(challengeBytes)
        val stateBytes = ByteArray(16).also { rng.nextBytes(it) }
        val oauthState = stateBytes.joinToString("") { "%02x".format(it) }
        pendingPkceVerifier = verifier
        pendingOAuthState = oauthState
        savePendingPkce?.invoke(verifier)
        savePendingOAuthState?.invoke(oauthState)
        val encodedRedirect = URLEncoder.encode(redirectTo, "UTF-8")
        return "${config.normalizedUrl}/auth/v1/authorize?provider=google&redirect_to=$encodedRedirect&code_challenge=$challenge&code_challenge_method=s256&state=$oauthState"
    }

    suspend fun handleOAuthCallbackUri(uri: Uri): CloudResult<SupabaseSession> =
        handleOAuthCallbackUrl(uri.toString())

    internal suspend fun handleOAuthCallbackUrl(rawUrl: String): CloudResult<SupabaseSession> {
        requireConfigured()?.let { return it }
        val parsed = runCatching { URI(rawUrl) }.getOrNull()
        val fragmentParams = parseQueryParams(parsed?.rawFragment.orEmpty())
        val queryParams = parseQueryParams(parsed?.rawQuery.orEmpty())
        val merged = queryParams + fragmentParams

        val expectedState = consumePendingOAuthState?.invoke() ?: pendingOAuthState
        pendingOAuthState = null

        val callbackError = merged["error_description"] ?: merged["error"]
        if (!callbackError.isNullOrBlank()) {
            consumePendingPkce?.invoke()
            pendingPkceVerifier = null
            return CloudResult.Error(callbackError)
        }

        // Supabase GoTrue mints and validates its own signed JWT state with Google,
        // then redirects to `redirect_to?code=<uuid>` without echoing a top-level `state`.
        // Enforce exact match whenever a `state` param is present; otherwise rely on the
        // mandatory local PKCE `code_verifier` binding for CSRF / code-injection protection.
        val returnedState = merged["state"].orEmpty()
        if (returnedState.isNotBlank() && (expectedState.isNullOrBlank() || returnedState != expectedState)) {
            consumePendingPkce?.invoke()
            pendingPkceVerifier = null
            return CloudResult.Error("OAuth state validation failed. Please try signing in again.")
        }

        val verifier = consumePendingPkce?.invoke() ?: pendingPkceVerifier
        pendingPkceVerifier = null

        val authCode = merged["code"].orEmpty()
        if (authCode.isBlank()) {
            return CloudResult.Error("Google sign-in did not return an authorization code.")
        }
        if (verifier.isNullOrBlank()) {
            return CloudResult.Error("Sign-in session expired. Please try signing in again.")
        }

        val body = buildJsonObject {
            put("auth_code", authCode)
            put("code_verifier", verifier)
        }.toString()
        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/auth/v1/token?grant_type=pkce",
            headers = baseHeaders(),
            body = body,
        )
        return parseSessionResponse(res, "Google sign-in failed")
    }

    suspend fun fetchUserSession(
        accessToken: String,
        refreshToken: String,
    ): CloudResult<SupabaseSession> {
        requireConfigured()?.let { return it }
        val res = transport.request(
            method = "GET",
            url = "${config.normalizedUrl}/auth/v1/user",
            headers = baseHeaders(accessToken),
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Could not load user profile"), res.statusCode)
        }
        val obj = runCatching { json.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
            ?: return CloudResult.Error("Invalid user payload")
        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (id.isBlank()) return CloudResult.Error("Missing user ID in Supabase response")
        return CloudResult.Success(
            SupabaseSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                userId = id,
                phone = (obj["phone"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                email = (obj["email"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            )
        )
    }

    suspend fun refreshSession(refreshToken: String): CloudResult<SupabaseSession> {
        requireConfigured()?.let { return it }
        if (refreshToken.isBlank()) return CloudResult.Error("Missing refresh token.")
        val payload = buildJsonObject {
            put("refresh_token", refreshToken)
        }.toString()
        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/auth/v1/token?grant_type=refresh_token",
            headers = baseHeaders(),
            body = payload,
        )
        if (!res.isSuccessful) {
            return CloudResult.Error("Session refresh failed (${res.statusCode})", res.statusCode)
        }
        val obj = runCatching { json.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
            ?: return CloudResult.Error("Invalid refresh response.")
        val accessToken = (obj["access_token"] as? JsonPrimitive)?.contentOrNull
            ?: return CloudResult.Error("Missing access token in refresh response.")
        val newRefresh = (obj["refresh_token"] as? JsonPrimitive)?.contentOrNull ?: refreshToken
        val userObj = obj["user"] as? JsonObject
        val userId = (userObj?.get("id") as? JsonPrimitive)?.contentOrNull ?: return CloudResult.Error("Missing user id.")
        val phone = (userObj["phone"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val email = (userObj["email"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val expiresAt = (obj["expires_at"] as? JsonPrimitive)?.longOrNull
            ?: (obj["expires_in"] as? JsonPrimitive)?.longOrNull?.let { (System.currentTimeMillis() / 1000L) + it }
            ?: 0L
        return CloudResult.Success(
            SupabaseSession(
                accessToken = accessToken,
                refreshToken = newRefresh,
                userId = userId,
                phone = phone,
                email = email,
                expiresAtEpochSec = expiresAt,
            )
        )
    }

    suspend fun signOut(session: SupabaseSession): CloudResult<Unit> {
        requireConfigured()?.let { return it }
        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/auth/v1/logout",
            headers = baseHeaders(session.accessToken),
            body = "{}",
        )
        return if (res.isSuccessful || res.statusCode == 401) {
            CloudResult.Success(Unit)
        } else {
            CloudResult.Error(extractError(res.body, "Sign out failed"), res.statusCode)
        }
    }

    suspend fun deleteAccount(session: SupabaseSession): CloudResult<Unit> {
        requireConfigured()?.let { return it }
        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/functions/v1/delete-account",
            headers = baseHeaders(session.accessToken),
            body = "{}",
        )
        return if (res.isSuccessful) {
            CloudResult.Success(Unit)
        } else {
            CloudResult.Error(
                extractError(res.body, "Could not delete cloud account. Please try again."),
                res.statusCode,
            )
        }
    }

    // --- 2. Family Shop & Invite Codes (Equal Access) ---

    suspend fun createShopAndJoin(
        session: SupabaseSession,
        shopName: String,
        shopPhone: String = "",
        receiptHeader: String = "",
        receiptFooter: String = "",
        displayName: String = "Owner",
    ): CloudResult<CloudShopInfo> {
        requireConfigured()?.let { return it }
        val body = buildJsonObject {
            put("p_name", shopName)
            put("p_phone", shopPhone)
            put("p_header", receiptHeader)
            put("p_footer", receiptFooter)
            put("p_display_name", displayName)
        }.toString()

        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/rest/v1/rpc/create_shop_and_join",
            headers = baseHeaders(session.accessToken),
            body = body,
        )
        return parseShopResponse(res, "Could not create cloud shop")
    }

    suspend fun createShopInvite(
        session: SupabaseSession,
        shopId: String,
        ttlHours: Int = 24,
    ): CloudResult<CloudInviteInfo> {
        requireConfigured()?.let { return it }
        val body = buildJsonObject {
            put("p_shop_id", shopId)
            put("p_ttl_hours", ttlHours)
        }.toString()

        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/rest/v1/rpc/create_shop_invite",
            headers = baseHeaders(session.accessToken),
            body = body,
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Could not generate invite code"), res.statusCode)
        }
        val element = runCatching { json.parseToJsonElement(res.body) }.getOrNull()
        val obj = when (element) {
            is JsonObject -> element
            is JsonArray -> element.firstOrNull() as? JsonObject
            else -> null
        } ?: return CloudResult.Error("Invalid invite response")
        return CloudResult.Success(
            CloudInviteInfo(
                code = obj["code"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                shopId = obj["shop_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: shopId,
                expiresAt = obj["expires_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        )
    }

    suspend fun joinShopByCode(
        session: SupabaseSession,
        code: String,
        displayName: String = "Family member",
        phone: String = session.phone,
    ): CloudResult<CloudShopInfo> {
        requireConfigured()?.let { return it }
        val body = buildJsonObject {
            put("p_code", code.trim().uppercase())
            put("p_display_name", displayName)
            put("p_phone", phone)
        }.toString()

        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/rest/v1/rpc/join_shop_by_code",
            headers = baseHeaders(session.accessToken),
            body = body,
        )
        return parseShopResponse(res, "Invalid or expired invite code")
    }

    suspend fun listShopMembers(
        session: SupabaseSession,
        shopId: String,
    ): CloudResult<List<CloudMemberInfo>> {
        requireConfigured()?.let { return it }
        val encodedShopId = URLEncoder.encode(shopId, "UTF-8")
        val res = transport.request(
            method = "GET",
            url = "${config.normalizedUrl}/rest/v1/shop_members?shop_id=eq.$encodedShopId&select=user_id,display_name,phone,joined_at",
            headers = baseHeaders(session.accessToken),
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Could not fetch shop members"), res.statusCode)
        }
        val arr = runCatching { json.parseToJsonElement(res.body).jsonArray }.getOrNull()
            ?: return CloudResult.Error("Invalid members list")
        val members = arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            CloudMemberInfo(
                userId = obj["user_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                displayName = obj["display_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                phone = obj["phone"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                joinedAt = obj["joined_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
        return CloudResult.Success(members)
    }

    suspend fun fetchUserShops(
        session: SupabaseSession,
    ): CloudResult<List<CloudShopInfo>> {
        requireConfigured()?.let { return it }
        val encodedUid = URLEncoder.encode(session.userId, "UTF-8")
        val res = transport.request(
            method = "GET",
            url = "${config.normalizedUrl}/rest/v1/shop_members?user_id=eq.$encodedUid&select=shop_id,role,joined_at,shops(id,name,phone,receipt_header,receipt_footer,created_at,shop_subscriptions(status,plan_code))&order=joined_at.asc",
            headers = baseHeaders(session.accessToken),
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Could not fetch your shops"), res.statusCode)
        }
        val arr = runCatching { json.parseToJsonElement(res.body).jsonArray }.getOrNull()
            ?: return CloudResult.Error("Invalid user shops response")
        data class RankedShop(
            val hasActivePlan: Boolean,
            val isOwner: Boolean,
            val sortTime: String,
            val info: CloudShopInfo,
        )
        val ranked = arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val role = obj["role"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val joinedAt = obj["joined_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val shopObj = obj["shops"] as? JsonObject ?: return@mapNotNull null
            val id = shopObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (id.isBlank()) return@mapNotNull null
            val createdAt = shopObj["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val subElement = shopObj["shop_subscriptions"]
            val hasActive = when (subElement) {
                is JsonObject -> subElement["status"]?.jsonPrimitive?.contentOrNull.equals("active", ignoreCase = true)
                is JsonArray -> subElement.any { item ->
                    (item as? JsonObject)?.get("status")?.jsonPrimitive?.contentOrNull.equals("active", ignoreCase = true)
                }
                else -> false
            }
            val info = CloudShopInfo(
                id = id,
                name = shopObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                phone = shopObj["phone"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                receiptHeader = shopObj["receipt_header"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                receiptFooter = shopObj["receipt_footer"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
            RankedShop(
                hasActivePlan = hasActive,
                isOwner = role.equals("owner", ignoreCase = true),
                sortTime = createdAt.ifBlank { joinedAt },
                info = info,
            )
        }
        val ordered = ranked
            .sortedWith(
                compareByDescending<RankedShop> { it.hasActivePlan }
                    .thenByDescending { it.isOwner }
                    .thenBy { it.sortTime.ifBlank { "\uFFFF" } }
            )
            .map { it.info }
        return CloudResult.Success(ordered)
    }

    // --- 3. Append-Only & Idempotent PostgREST Upsert / Pull ---

    suspend fun upsertRows(
        session: SupabaseSession,
        table: String,
        rows: JsonArray,
        onConflict: String,
    ): CloudResult<Unit> {
        requireConfigured()?.let { return it }
        if (rows.isEmpty()) return CloudResult.Success(Unit)
        val headers = baseHeaders(session.accessToken).apply {
            put("Prefer", "resolution=merge-duplicates,return=minimal")
        }
        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/rest/v1/$table?on_conflict=$onConflict",
            headers = headers,
            body = rows.toString(),
        )
        return if (res.isSuccessful) {
            CloudResult.Success(Unit)
        } else {
            CloudResult.Error(extractError(res.body, "Failed syncing $table"), res.statusCode)
        }
    }

    suspend fun pullTableSince(
        session: SupabaseSession,
        table: String,
        shopId: String,
        timeColumn: String,
        sinceEpochMs: Long,
        offset: Int = 0,
        pageSize: Int = 500,
    ): CloudResult<JsonArray> {
        requireConfigured()?.let { return it }
        val safeOffset = offset.coerceAtLeast(0)
        val safePageSize = pageSize.coerceIn(1, 1000)
        val filterColumn = if (table == "shops") "id" else "shop_id"
        val orderClause = when (table) {
            "product_barcodes" -> "$timeColumn.asc,barcode.asc"
            "sale_bill_lines" -> "$timeColumn.asc,bill_id.asc,line_index.asc"
            else -> "$timeColumn.asc,id.asc"
        }
        val encodedShopId = URLEncoder.encode(shopId, "UTF-8")
        val res = transport.request(
            method = "GET",
            url = "${config.normalizedUrl}/rest/v1/$table?$filterColumn=eq.$encodedShopId&$timeColumn=gte.$sinceEpochMs&order=$orderClause&limit=$safePageSize&offset=$safeOffset",
            headers = baseHeaders(session.accessToken),
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Failed pulling $table"), res.statusCode)
        }
        val arr = runCatching { json.parseToJsonElement(res.body).jsonArray }.getOrNull()
            ?: return CloudResult.Error("Invalid $table payload")
        return CloudResult.Success(arr)
    }

    suspend fun fetchShopSubscription(
        accessToken: String,
        shopId: String,
    ): CloudResult<SubscriptionSnapshot?> {
        requireConfigured()?.let { return it }
        if (accessToken.isBlank() || shopId.isBlank()) {
            return CloudResult.Error("Sign in and link a shop first.")
        }
        val encodedShop = URLEncoder.encode(shopId, "UTF-8")
        val res = transport.request(
            method = "GET",
            url = "${config.normalizedUrl}/rest/v1/shop_subscriptions?shop_id=eq.$encodedShop&select=*",
            headers = baseHeaders(accessToken),
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Could not load subscription"), res.statusCode)
        }
        val arr = runCatching { json.parseToJsonElement(res.body) as? JsonArray }.getOrNull()
            ?: return CloudResult.Error("Invalid subscription payload")
        val obj = (arr.firstOrNull() as? JsonObject) ?: return CloudResult.Success(null)
        return CloudResult.Success(parseSubscriptionSnapshot(obj, shopId))
    }

    suspend fun createSubscriptionCheckout(
        accessToken: String,
        shopId: String,
        planCode: String,
    ): CloudResult<SubscriptionCheckoutResponse> {
        requireConfigured()?.let { return it }
        if (accessToken.isBlank() || shopId.isBlank()) {
            return CloudResult.Error("Sign in and link a shop first.")
        }
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("plan_code", planCode)
        }.toString()
        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/functions/v1/create-razorpay-subscription",
            headers = baseHeaders(accessToken),
            body = payload,
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Could not start subscription checkout"), res.statusCode)
        }
        val obj = runCatching { json.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
            ?: return CloudResult.Error("Invalid checkout response")
        val orderId = (obj["order_id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val amountPaise = (obj["amount_paise"] as? JsonPrimitive)?.longOrNull ?: 0L
        val currency = (obj["currency"] as? JsonPrimitive)?.contentOrNull ?: "INR"
        val subId = (obj["subscription_id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val shortUrl = (obj["short_url"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val resolvedPlan = (obj["plan_code"] as? JsonPrimitive)?.contentOrNull ?: planCode
        val keyId = (obj["key_id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val hasOrder = orderId.isNotBlank() && keyId.isNotBlank()
        val hasSub = subId.isNotBlank() && (shortUrl.isNotBlank() || keyId.isNotBlank())
        if (!hasOrder && !hasSub) {
            return CloudResult.Error("Incomplete Razorpay checkout payload returned")
        }
        return CloudResult.Success(
            SubscriptionCheckoutResponse(
                subscriptionId = subId,
                shortUrl = shortUrl,
                planCode = resolvedPlan,
                keyId = keyId,
                orderId = orderId,
                amountPaise = amountPaise,
                currency = currency,
            )
        )
    }

    suspend fun verifySubscriptionPayment(
        accessToken: String,
        shopId: String,
        subscriptionId: String = "",
        paymentId: String = "",
        signature: String = "",
        orderId: String = "",
    ): CloudResult<SubscriptionSnapshot?> {
        requireConfigured()?.let { return it }
        if (accessToken.isBlank() || shopId.isBlank()) {
            return CloudResult.Error("Sign in and link a shop first.")
        }
        val payload = buildJsonObject {
            put("shop_id", shopId)
            if (orderId.isNotBlank()) put("order_id", orderId)
            if (subscriptionId.isNotBlank()) put("subscription_id", subscriptionId)
            if (paymentId.isNotBlank()) put("payment_id", paymentId)
            if (signature.isNotBlank()) put("signature", signature)
        }.toString()
        val res = transport.request(
            method = "POST",
            url = "${config.normalizedUrl}/functions/v1/verify-razorpay-subscription",
            headers = baseHeaders(accessToken),
            body = payload,
        )
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, "Could not verify subscription"), res.statusCode)
        }
        val obj = runCatching { json.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
            ?: return CloudResult.Error("Invalid subscription verification payload")
        val subObj = (obj["subscription"] as? JsonObject) ?: obj
        return CloudResult.Success(parseSubscriptionSnapshot(subObj, shopId))
    }

    private fun parseSubscriptionSnapshot(obj: JsonObject, fallbackShopId: String): SubscriptionSnapshot =
        SubscriptionSnapshot(
            shopId = (obj["shop_id"] as? JsonPrimitive)?.contentOrNull ?: fallbackShopId,
            planCode = (obj["plan_code"] as? JsonPrimitive)?.contentOrNull ?: "trial",
            status = (obj["status"] as? JsonPrimitive)?.contentOrNull ?: "trial",
            currentPeriodEndEpochMs = parseIsoEpochMs((obj["current_period_end"] as? JsonPrimitive)?.contentOrNull),
            graceUntilEpochMs = parseIsoEpochMs((obj["grace_until"] as? JsonPrimitive)?.contentOrNull),
            trialEndsAtEpochMs = parseIsoEpochMs((obj["trial_ends_at"] as? JsonPrimitive)?.contentOrNull),
            updatedAtEpochMs = parseIsoEpochMs((obj["updated_at"] as? JsonPrimitive)?.contentOrNull) ?: 0L,
        )

    internal fun parseIsoEpochMs(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return runCatching { java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
            .recoverCatching { java.time.Instant.parse(raw).toEpochMilli() }
            .getOrNull()
    }

    private fun parseSessionResponse(res: HttpResponse, fallbackErr: String): CloudResult<SupabaseSession> {
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, fallbackErr), res.statusCode)
        }
        val obj = runCatching { json.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
            ?: return CloudResult.Error("Invalid auth response")
        val accessToken = (obj["access_token"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val refreshToken = (obj["refresh_token"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val userObj = obj["user"] as? JsonObject
        val userId = (userObj?.get("id") as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (accessToken.isBlank() || userId.isBlank()) {
            return CloudResult.Error("Incomplete session returned by Supabase")
        }
        val expiresAt = (obj["expires_at"] as? JsonPrimitive)?.longOrNull
            ?: (obj["expires_in"] as? JsonPrimitive)?.longOrNull?.let { (System.currentTimeMillis() / 1000L) + it }
            ?: 0L
        return CloudResult.Success(
            SupabaseSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                userId = userId,
                phone = (userObj?.get("phone") as? JsonPrimitive)?.contentOrNull.orEmpty(),
                email = (userObj?.get("email") as? JsonPrimitive)?.contentOrNull.orEmpty(),
                expiresAtEpochSec = expiresAt,
            )
        )
    }

    private fun parseShopResponse(res: HttpResponse, fallbackErr: String): CloudResult<CloudShopInfo> {
        if (!res.isSuccessful) {
            return CloudResult.Error(extractError(res.body, fallbackErr), res.statusCode)
        }
        val obj = runCatching { json.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
            ?: return CloudResult.Error("Invalid shop response")
        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (id.isBlank()) return CloudResult.Error("Shop ID missing in response")
        return CloudResult.Success(
            CloudShopInfo(
                id = id,
                name = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                phone = (obj["phone"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                receiptHeader = (obj["receipt_header"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                receiptFooter = (obj["receipt_footer"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            )
        )
    }

    private fun extractError(body: String, fallback: String): String {
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return fallback
        val msg = (obj["msg"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["message"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["error_description"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["error"] as? JsonPrimitive)?.contentOrNull
        return msg?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun parseQueryParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrNull() ?: return@mapNotNull null
            val value = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull() ?: return@mapNotNull null
            key to value
        }.toMap()
    }

    companion object {
        const val REDIRECT_URI = "retailpos://auth/callback"
    }
}
