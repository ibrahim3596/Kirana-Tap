package com.retailpos.app.cloud

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import com.retailpos.app.database.CustomerEntity
import com.retailpos.app.database.CustomerLedgerEntryEntity
import com.retailpos.app.database.ExpenseEntity
import com.retailpos.app.database.ProductBarcodeEntity
import com.retailpos.app.database.ProductEntity
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.ReturnEntity
import com.retailpos.app.database.SaleBillEntity
import com.retailpos.app.database.SaleBillLineEntity
import com.retailpos.app.database.ShopProfileEntity
import com.retailpos.app.database.StockMovementEntity
import com.retailpos.app.database.SyncOutboxEntity
import com.retailpos.app.database.SyncStateEntity
import com.retailpos.app.domain.EntitlementState
import com.retailpos.app.domain.SubscriptionEvaluation
import com.retailpos.app.domain.SubscriptionPolicy
import com.retailpos.app.domain.SubscriptionSnapshot
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

data class CloudUiState(
    val isConfigured: Boolean = false,
    val session: SupabaseSession? = null,
    val linkedShop: CloudShopInfo? = null,
    val subscription: SubscriptionSnapshot? = null,
    val members: List<CloudMemberInfo> = emptyList(),
    val activeInvite: CloudInviteInfo? = null,
    val pendingOutboxCount: Int = 0,
    val lastSyncEpochMs: Long = 0L,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val localTrialStartedAtEpochMs: Long? = null,
) {
    fun entitlement(nowEpochMs: Long = System.currentTimeMillis()): SubscriptionEvaluation =
        SubscriptionPolicy.evaluate(subscription, nowEpochMs, localTrialStartedAtEpochMs)
}

class CloudSyncCoordinator(
    private val context: Context,
    private val db: RetailPosDatabase,
    clientOverride: SupabaseClient? = null,
) {
    private val prefs = context.applicationContext.getSharedPreferences("retailpos_cloud_prefs", Context.MODE_PRIVATE)
    private val client: SupabaseClient = clientOverride ?: SupabaseClient(
        transport = HttpSupabaseTransport(onUnauthorizedRefresh = { refreshAccessToken() }),
        savePendingPkce = { verifier ->
            val encrypted = encryptToken(verifier)
            if (encrypted != null) {
                prefs.edit()
                    .putString(KEY_PKCE_VERIFIER, encrypted)
                    .putLong(KEY_PKCE_SAVED_AT_MS, System.currentTimeMillis())
                    .apply()
            } else {
                // Fail closed: never persist PKCE verifier in plaintext.
                prefs.edit()
                    .remove(KEY_PKCE_VERIFIER)
                    .remove(KEY_PKCE_SAVED_AT_MS)
                    .apply()
            }
        },
        consumePendingPkce = {
            val stored = prefs.getString(KEY_PKCE_VERIFIER, null)
            val savedAt = prefs.getLong(KEY_PKCE_SAVED_AT_MS, 0L)
            prefs.edit()
                .remove(KEY_PKCE_VERIFIER)
                .remove(KEY_PKCE_SAVED_AT_MS)
                .apply()
            val ageMs = System.currentTimeMillis() - savedAt
            if (!stored.isNullOrBlank() && ageMs in 0..PKCE_TTL_MS) decryptToken(stored) else null
        },
        savePendingOAuthState = { state ->
            if (state.isNullOrBlank()) {
                prefs.edit()
                    .remove(KEY_OAUTH_STATE)
                    .remove(KEY_OAUTH_STATE_SAVED_AT_MS)
                    .apply()
            } else {
                val encrypted = encryptToken(state)
                if (encrypted != null) {
                    prefs.edit()
                        .putString(KEY_OAUTH_STATE, encrypted)
                        .putLong(KEY_OAUTH_STATE_SAVED_AT_MS, System.currentTimeMillis())
                        .apply()
                } else {
                    prefs.edit()
                        .remove(KEY_OAUTH_STATE)
                        .remove(KEY_OAUTH_STATE_SAVED_AT_MS)
                        .apply()
                }
            }
        },
        consumePendingOAuthState = {
            val stored = prefs.getString(KEY_OAUTH_STATE, null)
            val savedAt = prefs.getLong(KEY_OAUTH_STATE_SAVED_AT_MS, 0L)
            prefs.edit()
                .remove(KEY_OAUTH_STATE)
                .remove(KEY_OAUTH_STATE_SAVED_AT_MS)
                .apply()
            val ageMs = System.currentTimeMillis() - savedAt
            if (!stored.isNullOrBlank() && ageMs in 0..PKCE_TTL_MS) decryptToken(stored) else null
        },
    )
    private val json = Json { ignoreUnknownKeys = true }
    private val outboxWriter = SyncOutboxWriter(db)

    private val refreshMutex = Mutex()
    private val syncMutex = Mutex()
    private val ioExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("CloudSync", "Unhandled coroutine error", throwable)
        _state.value = _state.value.copy(
            isBusy = false,
            errorMessage = throwable.message ?: "Cloud sync failed."
        )
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + ioExceptionHandler)
    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<CloudUiState> = _state.asStateFlow()

    init {
        ioScope.launch {
            val lastSync = db.syncDao().getState(STATE_LAST_SYNC_MS)?.toLongOrNull() ?: 0L
            val pending = db.syncDao().pendingCount()
            _state.value = _state.value.copy(
                pendingOutboxCount = pending,
                lastSyncEpochMs = lastSync,
            )
            val session = _state.value.session
            val shop = _state.value.linkedShop
            if (session != null && shop != null && client.isConfigured) {
                val freshSession = ensureValidSession() ?: session
                refreshSubscriptionInternal(freshSession, shop.id)
            }
        }
    }

    val deviceId: String get() = outboxWriter.deviceId()

    private fun resolveOrPersistLocalTrialStartMs(): Long {
        val stored = prefs.getString(KEY_LOCAL_TRIAL_START_MS, null)
            ?.let { decryptToken(it) }
            ?.toLongOrNull()
        if (stored != null && stored > 0L) return stored

        val now = System.currentTimeMillis()
        val firstInstall = runCatching {
            context.applicationContext.packageManager
                .getPackageInfo(context.applicationContext.packageName, 0)
                .firstInstallTime
        }.getOrDefault(now)
        val resolved = minOf(firstInstall.takeIf { it > 0L } ?: now, now)
        val encrypted = encryptToken(resolved.toString())
        if (encrypted != null) {
            prefs.edit().putString(KEY_LOCAL_TRIAL_START_MS, encrypted).apply()
        }
        return resolved
    }

    private fun loadInitialState(): CloudUiState {
        val session = prefs.getString(KEY_SESSION, null)?.let { raw ->
            val decrypted = decryptToken(raw) ?: return@let null
            runCatching { json.decodeFromString<SupabaseSession>(decrypted) }.getOrNull()
        }
        val shop = prefs.getString(KEY_SHOP, null)?.let { raw ->
            runCatching { json.decodeFromString<CloudShopInfo>(raw) }.getOrNull()
        }
        val sub = loadCachedSubscription()
        val localTrialStart = resolveOrPersistLocalTrialStartMs()
        return CloudUiState(
            isConfigured = client.isConfigured,
            session = session,
            linkedShop = shop,
            subscription = sub,
            localTrialStartedAtEpochMs = localTrialStart,
        )
    }

    private fun loadCachedSubscription(): SubscriptionSnapshot? {
        val stored = prefs.getString(KEY_SUBSCRIPTION, null) ?: return null
        val raw = decryptToken(stored) ?: return null
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            SubscriptionSnapshot(
                shopId = obj["shopId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                planCode = obj["planCode"]?.jsonPrimitive?.contentOrNull ?: "trial",
                status = obj["status"]?.jsonPrimitive?.contentOrNull ?: "trial",
                currentPeriodEndEpochMs = obj["currentPeriodEndEpochMs"]?.jsonPrimitive?.longOrNull,
                graceUntilEpochMs = obj["graceUntilEpochMs"]?.jsonPrimitive?.longOrNull,
                trialEndsAtEpochMs = obj["trialEndsAtEpochMs"]?.jsonPrimitive?.longOrNull,
                updatedAtEpochMs = obj["updatedAtEpochMs"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }.getOrNull()
    }

    private fun saveCachedSubscription(snapshot: SubscriptionSnapshot?) {
        if (snapshot == null) {
            prefs.edit().remove(KEY_SUBSCRIPTION).apply()
            _state.value = _state.value.copy(subscription = null)
        } else {
            val obj = kotlinx.serialization.json.buildJsonObject {
                put("shopId", kotlinx.serialization.json.JsonPrimitive(snapshot.shopId))
                put("planCode", kotlinx.serialization.json.JsonPrimitive(snapshot.planCode))
                put("status", kotlinx.serialization.json.JsonPrimitive(snapshot.status))
                snapshot.currentPeriodEndEpochMs?.let { put("currentPeriodEndEpochMs", kotlinx.serialization.json.JsonPrimitive(it)) }
                snapshot.graceUntilEpochMs?.let { put("graceUntilEpochMs", kotlinx.serialization.json.JsonPrimitive(it)) }
                snapshot.trialEndsAtEpochMs?.let { put("trialEndsAtEpochMs", kotlinx.serialization.json.JsonPrimitive(it)) }
                put("updatedAtEpochMs", kotlinx.serialization.json.JsonPrimitive(snapshot.updatedAtEpochMs))
            }
            val encrypted = encryptToken(obj.toString())
            if (encrypted != null) {
                prefs.edit().putString(KEY_SUBSCRIPTION, encrypted).apply()
            } else {
                // Fail closed: keep cached subscription in memory only when Keystore encryption fails.
                prefs.edit().remove(KEY_SUBSCRIPTION).apply()
            }
            _state.value = _state.value.copy(subscription = snapshot)
        }
    }

    private fun saveSession(session: SupabaseSession?) {
        if (session == null) {
            prefs.edit().remove(KEY_SESSION).apply()
            ioScope.launch { db.syncDao().clearState(SyncOutboxWriter.STATE_USER_ID) }
            _state.value = _state.value.copy(session = null)
        } else {
            val encoded = json.encodeToString(session)
            val encrypted = encryptToken(encoded)
            ioScope.launch {
                if (session.userId.isNotBlank()) {
                    db.syncDao().putState(SyncStateEntity(SyncOutboxWriter.STATE_USER_ID, session.userId))
                }
            }
            if (encrypted == null) {
                prefs.edit().remove(KEY_SESSION).apply()
                _state.value = _state.value.copy(
                    session = session,
                    errorMessage = "Secure token storage unavailable on this device; session kept in memory only."
                )
            } else {
                prefs.edit().putString(KEY_SESSION, encrypted).apply()
                _state.value = _state.value.copy(session = session)
            }
        }
    }

    private fun generateKeystoreKey(): SecretKey {
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    private fun getOrCreateKeystoreKey(forceRegenerate: Boolean = false): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (forceRegenerate) {
            runCatching { ks.deleteEntry(KEYSTORE_ALIAS) }
            return@runCatching generateKeystoreKey()
        }
        try {
            (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey) ?: generateKeystoreKey()
        } catch (e: Exception) {
            if (e is KeyStoreException || e is UnrecoverableKeyException || e is InvalidKeyException) {
                Log.w("CloudSync", "Keystore key corrupted; regenerating alias", e)
                runCatching { ks.deleteEntry(KEYSTORE_ALIAS) }
                generateKeystoreKey()
            } else {
                throw e
            }
        }
    }.onFailure { e ->
        Log.e("CloudSync", "Keystore key access failed", e)
    }.getOrNull()

    internal suspend fun refreshAccessToken(): String? {
        val before = _state.value.session ?: return null
        return refreshMutex.withLock {
            val latest = _state.value.session ?: return@withLock null
            if (latest.accessToken != before.accessToken && latest.accessToken.isNotBlank()) {
                return@withLock latest.accessToken
            }
            when (val res = client.refreshSession(latest.refreshToken)) {
                is CloudResult.Success -> {
                    val current = _state.value.session
                    if (current == null || current.userId != latest.userId) {
                        return@withLock null
                    }
                    saveSession(res.value)
                    res.value.accessToken
                }
                is CloudResult.Error -> null
            }
        }
    }

    private fun encryptToken(plaintext: String): String? {
        fun tryEncrypt(key: SecretKey): String {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ct, 0, combined, iv.size, ct.size)
            return ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }

        val initialKey = getOrCreateKeystoreKey(forceRegenerate = false) ?: return null
        return try {
            tryEncrypt(initialKey)
        } catch (e: Exception) {
            if (e is KeyStoreException || e is UnrecoverableKeyException || e is InvalidKeyException) {
                Log.w("CloudSync", "Cipher init failed; regenerating Keystore alias once", e)
                val regeneratedKey = getOrCreateKeystoreKey(forceRegenerate = true) ?: return null
                runCatching { tryEncrypt(regeneratedKey) }.getOrNull()
            } else {
                Log.e("CloudSync", "Token encryption failed", e)
                null
            }
        }
    }

    private fun decryptToken(stored: String): String? {
        if (!stored.startsWith(ENC_PREFIX)) return null
        val key = getOrCreateKeystoreKey() ?: return null
        return runCatching {
            val combined = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            if (combined.size <= 12) return@runCatching null
            val iv = combined.copyOfRange(0, 12)
            val ct = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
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
    ): CloudResult<CloudShopInfo> = withContext(Dispatchers.IO) {
        val session = ensureValidSession() ?: return@withContext CloudResult.Error("Sign in first to create a cloud shop.")
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)

        // Reuse an existing shop with the same name before creating a new one (prevents duplicates).
        val existingRes = client.fetchUserShops(session)
        if (existingRes is CloudResult.Success) {
            val existingMatch = findMatchingExistingShop(existingRes.value, shopName)
            if (existingMatch != null) {
                saveLinkedShop(existingMatch)
                hydrateLocalShopProfile(existingMatch)
                refreshSubscriptionInternal(session, existingMatch.id)
                refreshMembersInternal(session, existingMatch.id)
                syncNow()
                _state.value = _state.value.copy(
                    isBusy = false,
                    pendingOutboxCount = db.syncDao().pendingCount(),
                    statusMessage = "Reconnected to existing cloud shop '${existingMatch.name}'.",
                )
                return@withContext CloudResult.Success(existingMatch)
            }
        }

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
                SyncOutboxWriter(db).enqueueInitialSnapshotBackfill()
                refreshMembersInternal(session, res.value.id)
                _state.value = _state.value.copy(
                    isBusy = false,
                    pendingOutboxCount = db.syncDao().pendingCount(),
                    statusMessage = "Cloud shop '${res.value.name}' linked for multi-device sync.",
                )
            }
            is CloudResult.Error -> _state.value = _state.value.copy(isBusy = false, errorMessage = res.message)
        }
        res
    }

    suspend fun resolveExistingShopAndSync(): CloudResult<CloudShopInfo?> = withContext(Dispatchers.IO) {
        val session = ensureValidSession() ?: return@withContext CloudResult.Error("Sign in first.")
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        try {
            when (val shopsRes = client.fetchUserShops(session)) {
                is CloudResult.Error -> {
                    _state.value = _state.value.copy(errorMessage = shopsRes.message)
                    shopsRes
                }
                is CloudResult.Success -> {
                    val shop = shopsRes.value.firstOrNull()
                    if (shop == null) {
                        CloudResult.Success(null)
                    } else {
                        saveLinkedShop(shop)
                        hydrateLocalShopProfile(shop)
                        syncNow()
                        CloudResult.Success(shop)
                    }
                }
            }
        } finally {
            _state.value = _state.value.copy(isBusy = false)
        }
    }

    private suspend fun hydrateLocalShopProfile(shop: CloudShopInfo) = withContext(Dispatchers.IO) {
        val dao = db.shopProfileDao()
        val existing = dao.getProfile() ?: ShopProfileEntity()
        dao.upsert(
            existing.copy(
                shopName = shop.name.takeIf { it.isNotBlank() } ?: existing.shopName,
                shopPhone = shop.phone.ifBlank { existing.shopPhone },
                receiptHeader = shop.receiptHeader.ifBlank { existing.receiptHeader },
                receiptFooter = shop.receiptFooter.ifBlank { existing.receiptFooter },
            ),
        )
    }

    suspend fun generateInviteCode(): CloudResult<CloudInviteInfo> {
        val session = ensureValidSession() ?: return CloudResult.Error("Sign in first.")
        val shop = _state.value.linkedShop ?: return CloudResult.Error("Create or join a cloud shop first.")
        _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
        val res = client.createShopInvite(session, shop.id)
        _state.value = when (res) {
            is CloudResult.Success -> _state.value.copy(
                isBusy = false,
                activeInvite = res.value,
                statusMessage = null,
            )
            is CloudResult.Error -> _state.value.copy(isBusy = false, errorMessage = res.message)
        }
        return res
    }

    suspend fun joinByInviteCode(code: String, memberName: String): CloudResult<CloudShopInfo> =
        withContext(Dispatchers.IO) {
            val session = ensureValidSession() ?: return@withContext CloudResult.Error("Sign in first to join a family shop.")
            _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
            val res = client.joinShopByCode(session, code, memberName.ifBlank { session.displayIdentity })
            when (res) {
                is CloudResult.Success -> {
                    saveLinkedShop(res.value)
                    hydrateLocalShopProfile(res.value)
                    refreshMembersInternal(session, res.value.id)
                    _state.value = _state.value.copy(
                        isBusy = false,
                        statusMessage = "Joined '${res.value.name}' with equal family access.",
                    )
                }
                is CloudResult.Error -> _state.value = _state.value.copy(isBusy = false, errorMessage = res.message)
            }
            res
        }

    private suspend fun ensureValidSession(): SupabaseSession? {
        val current = _state.value.session ?: return null
        val nowSec = System.currentTimeMillis() / 1000L
        if (current.expiresAtEpochSec > 0L && current.expiresAtEpochSec <= nowSec + 60L) {
            refreshAccessToken()
        }
        return _state.value.session
    }

    private fun clearLocalCloudState() {
        saveSession(null)
        saveLinkedShop(null)
        saveCachedSubscription(null)
        prefs.edit()
            .remove(KEY_PKCE_VERIFIER)
            .remove(KEY_PKCE_SAVED_AT_MS)
            .remove(KEY_OAUTH_STATE)
            .remove(KEY_OAUTH_STATE_SAVED_AT_MS)
            .apply()
        db.syncDao().clearOutbox()
        db.syncDao().clearState(STATE_LAST_SYNC_MS)
        db.syncDao().clearPullAndLwwCursors()
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val session = _state.value.session
        if (session != null && client.isConfigured) {
            client.signOut(session)
        }
        clearLocalCloudState()
        _state.value = _state.value.copy(
            members = emptyList(),
            activeInvite = null,
            pendingOutboxCount = 0,
            lastSyncEpochMs = 0L,
            statusMessage = "Signed out of cloud account. Local shop data stays on this device.",
            errorMessage = null,
        )
    }

    suspend fun deleteCloudAccount(): CloudResult<Unit> = withContext(Dispatchers.IO) {
        performDeleteCloudAccount(
            state = _state,
            ensureValidSession = { ensureValidSession() },
            deleteRemote = { session -> client.deleteAccount(session) },
            clearLocalCloudState = { clearLocalCloudState() },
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
        ioScope.launch {
            db.syncDao().enqueue(item)
            _state.value = _state.value.copy(pendingOutboxCount = db.syncDao().pendingCount())
        }
    }

    suspend fun syncNow(): CloudResult<String> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val initialSession = ensureValidSession()
                ?: return@withContext CloudResult.Error("Sign in first to sync.")
            val shop = _state.value.linkedShop ?: return@withContext CloudResult.Error("Link or join a cloud shop first.")
            if (!client.isConfigured) {
                return@withContext CloudResult.Error("Supabase URL and anon key are not configured in local.properties yet.")
            }
            _state.value = _state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
            try {
                refreshSubscriptionInternal(initialSession, shop.id)
                val entitlement = SubscriptionPolicy.evaluate(
                    _state.value.subscription,
                    System.currentTimeMillis(),
                    _state.value.localTrialStartedAtEpochMs,
                )
                if (!entitlement.canUseCloudSync) {
                    val msg = if (entitlement.state == EntitlementState.Active) {
                        "Solo Pro uses local on-device storage. Upgrade to Family Pro to sync across phones."
                    } else {
                        "Cloud sync paused. Renew your subscription in Settings to resume sync (offline billing stays active)."
                    }
                    _state.value = _state.value.copy(
                        pendingOutboxCount = db.syncDao().pendingCount(),
                        errorMessage = msg,
                    )
                    return@withContext CloudResult.Error(msg)
                }

                var pushedCount = 0
                while (true) {
                    val pending = db.syncDao().pending(limit = 200, maxAttempts = MAX_OUTBOX_ATTEMPTS)
                    if (pending.isEmpty()) break
                    val grouped = pending.groupBy { it.entityType }
                    val orderedTables = PUSH_ORDER.filter { grouped.containsKey(it) } +
                        grouped.keys.filterNot { it in PUSH_ORDER }
                    for (table in orderedTables) {
                        val activeSession = _state.value.session
                            ?: return@withContext CloudResult.Error("Signed out during sync.")
                        val items = grouped[table].orEmpty()
                        if (items.isEmpty()) continue
                        val batch = partitionOutboxItems(items, json)
                        batch.malformedItems.forEach { bad ->
                            db.syncDao().markPermanentlyFailed(
                                id = bad.id,
                                error = "Malformed JSON payload",
                                maxAttempts = MAX_OUTBOX_ATTEMPTS,
                            )
                        }
                        if (batch.validItems.isEmpty()) continue
                        val conflictKey = when (table) {
                            "shops" -> "id"
                            "product_barcodes" -> "shop_id,barcode"
                            "sale_bill_lines" -> "shop_id,bill_id,line_index"
                            else -> "shop_id,id"
                        }
                        when (val pushRes = client.upsertRows(activeSession, table, batch.validRows, conflictKey)) {
                            is CloudResult.Success -> {
                                db.syncDao().deleteByIds(batch.validItems.map { it.id })
                                pushedCount += batch.validItems.size
                            }
                            is CloudResult.Error -> {
                                val isPermanent4xx = pushRes.code in 400..499
                                if (isPermanent4xx) {
                                    batch.validItems.forEach { db.syncDao().markFailed(it.id, pushRes.message) }
                                }
                                Log.w("CloudSyncCoordinator", "Push sync failed (${pushRes.code}): ${pushRes.message}")
                                val friendlyMsg = when {
                                    pushRes.code == 0 -> "Couldn't sync right now. Check your internet and try again."
                                    pushRes.code == 401 || pushRes.code == 403 -> "Session expired or access denied. Please sign in again."
                                    else -> "Couldn't sync a change right now (error ${pushRes.code}). Please try again."
                                }
                                _state.value = _state.value.copy(
                                    pendingOutboxCount = db.syncDao().pendingCount(),
                                    errorMessage = friendlyMsg,
                                )
                                return@withContext CloudResult.Error(friendlyMsg, pushRes.code)
                            }
                        }
                    }
                }

                val pulledByTable = mutableMapOf<String, JsonArray>()
                val pendingCursors = mutableListOf<Pair<String, Long>>()
                var maxServerCursorMs = db.syncDao().getState(STATE_LAST_SYNC_MS)?.toLongOrNull() ?: 0L
                for ((table, timeCol) in PULL_TABLES) {
                    val activeSession = _state.value.session
                        ?: return@withContext CloudResult.Error("Signed out during sync.")
                    val cursorKey = "last_pull_$table"
                    val sinceMs = db.syncDao().getState(cursorKey)?.toLongOrNull() ?: 0L
                    val pullRes = pullAllTablePages(pageSize = PULL_PAGE_SIZE) { offset, size ->
                        client.pullTableSince(
                            session = activeSession,
                            table = table,
                            shopId = shop.id,
                            timeColumn = timeCol,
                            sinceEpochMs = sinceMs,
                            offset = offset,
                            pageSize = size,
                        )
                    }
                    if (pullRes is CloudResult.Error) {
                        Log.w("CloudSyncCoordinator", "Pull sync failed on $table: ${pullRes.message}")
                        val friendlyMsg = "Couldn't sync right now. Check your internet and try again."
                        _state.value = _state.value.copy(errorMessage = friendlyMsg)
                        return@withContext CloudResult.Error(friendlyMsg, pullRes.code)
                    }
                    val rows = (pullRes as CloudResult.Success<JsonArray>).value
                    pulledByTable[table] = rows
                    val tableMaxMs = rows.mapNotNull { el ->
                        (el as? JsonObject)?.get(timeCol)?.jsonPrimitive?.longOrNull
                    }.maxOrNull()
                    if (tableMaxMs != null && tableMaxMs > sinceMs) {
                        pendingCursors += cursorKey to tableMaxMs
                        if (tableMaxMs > maxServerCursorMs) maxServerCursorMs = tableMaxMs
                    }
                }

                val deltaResult = applyRemoteDeltasDetailed(pulledByTable)
                pendingCursors.forEach { (cursorKey, tableMaxMs) ->
                    val safeCursorMs = when (cursorKey) {
                        "last_pull_stock_movements" -> {
                            val earliestOrphan = deltaResult.earliestSkippedStockMs
                            if (earliestOrphan != null) minOf(tableMaxMs, (earliestOrphan - 1L).coerceAtLeast(0L)) else tableMaxMs
                        }
                        "last_pull_customer_ledger_entries" -> {
                            val earliestOrphan = deltaResult.earliestSkippedLedgerMs
                            if (earliestOrphan != null) minOf(tableMaxMs, (earliestOrphan - 1L).coerceAtLeast(0L)) else tableMaxMs
                        }
                        else -> tableMaxMs
                    }
                    val existingCursor = db.syncDao().getState(cursorKey)?.toLongOrNull() ?: 0L
                    if (safeCursorMs > existingCursor) {
                        db.syncDao().putState(SyncStateEntity(cursorKey, safeCursorMs.toString()))
                    }
                }
                if (maxServerCursorMs > 0L) {
                    val hasOrphans = deltaResult.earliestSkippedStockMs != null || deltaResult.earliestSkippedLedgerMs != null
                    if (!hasOrphans) {
                        db.syncDao().putState(SyncStateEntity(STATE_LAST_SYNC_MS, maxServerCursorMs.toString()))
                    }
                }
                val finalSession = _state.value.session
                    ?: return@withContext CloudResult.Error("Signed out during sync.")
                refreshMembersInternal(finalSession, shop.id)

                val totalUpdates = pushedCount + deltaResult.appliedStock + deltaResult.appliedLedger
                val summary = if (totalUpdates == 0) {
                    "All synced up."
                } else {
                    "Synced · $totalUpdates updates applied."
                }
                _state.value = _state.value.copy(
                    pendingOutboxCount = db.syncDao().pendingCount(),
                    lastSyncEpochMs = maxServerCursorMs,
                    statusMessage = summary,
                )
                CloudResult.Success(summary)
            } catch (t: Throwable) {
                Log.w("CloudSyncCoordinator", "Cloud sync failed", t)
                val msg = "Couldn't sync right now. Check your internet and try again."
                _state.value = _state.value.copy(errorMessage = msg)
                CloudResult.Error(msg)
            } finally {
                _state.value = _state.value.copy(isBusy = false)
            }
        }
    }

    private fun applyRemoteDeltas(
        pulledByTable: Map<String, JsonArray>,
    ): Pair<Int, Int> = applyRemoteDeltasToDb(db, deviceId, pulledByTable)

    private fun applyRemoteDeltasDetailed(
        pulledByTable: Map<String, JsonArray>,
    ): RemoteDeltaApplyResult = applyRemoteDeltasToDbDetailed(db, deviceId, pulledByTable)

    suspend fun refreshSubscription(): CloudResult<SubscriptionSnapshot?> = withContext(Dispatchers.IO) {
        val session = ensureValidSession() ?: return@withContext CloudResult.Error("Sign in first.")
        val shop = _state.value.linkedShop ?: return@withContext CloudResult.Error("Link or join a cloud shop first.")
        val res = client.fetchShopSubscription(session.accessToken, shop.id)
        if (res is CloudResult.Success) {
            saveCachedSubscription(res.value)
        }
        res
    }

    suspend fun startSubscriptionCheckout(planCode: String): CloudResult<SubscriptionCheckoutResponse> =
        withContext(Dispatchers.IO) {
            val session = ensureValidSession() ?: return@withContext CloudResult.Error("Sign in first to manage your subscription.")
            val shop = _state.value.linkedShop ?: return@withContext CloudResult.Error("Link or join a cloud shop first.")
            client.createSubscriptionCheckout(session.accessToken, shop.id, planCode)
        }

    suspend fun verifyAndRefreshSubscription(
        subscriptionId: String = "",
        paymentId: String = "",
        signature: String = "",
        orderId: String = "",
    ): CloudResult<SubscriptionSnapshot?> = withContext(Dispatchers.IO) {
        val session = ensureValidSession() ?: return@withContext CloudResult.Error("Sign in first.")
        val shop = _state.value.linkedShop ?: return@withContext CloudResult.Error("Link or join a cloud shop first.")
        val previousSnapshot = _state.value.subscription
        val res = client.verifySubscriptionPayment(
            accessToken = session.accessToken,
            shopId = shop.id,
            subscriptionId = subscriptionId,
            paymentId = paymentId,
            signature = signature,
            orderId = orderId,
        )
        if (res is CloudResult.Success && res.value != null) {
            saveCachedSubscription(res.value)
            clearPendingRazorpayVerification()
            return@withContext res
        }
        val fallback = client.fetchShopSubscription(session.accessToken, shop.id)
        val verifiedFallback = resolveVerifySubscriptionFallback(
            previousSnapshot = previousSnapshot,
            verifyResult = res,
            fallbackResult = fallback,
        )
        if (verifiedFallback is CloudResult.Success && verifiedFallback.value != null) {
            saveCachedSubscription(verifiedFallback.value)
            clearPendingRazorpayVerification()
        } else if (res is CloudResult.Error && res.code == 400) {
            clearPendingRazorpayVerification()
        }
        verifiedFallback
    }

    suspend fun drainPendingRazorpayVerification(): CloudResult<SubscriptionSnapshot?>? {
        val rzpPrefs = context.applicationContext.getSharedPreferences("retailpos_pending_rzp", Context.MODE_PRIVATE)
        val paymentId = rzpPrefs.getString("payment_id", null).orEmpty()
        if (paymentId.isBlank()) return null
        val subscriptionId = rzpPrefs.getString("subscription_id", null).orEmpty()
        val orderId = rzpPrefs.getString("order_id", null).orEmpty()
        val signature = rzpPrefs.getString("signature", null).orEmpty()
        return verifyAndRefreshSubscription(
            subscriptionId = subscriptionId,
            paymentId = paymentId,
            signature = signature,
            orderId = orderId,
        )
    }

    private fun clearPendingRazorpayVerification() {
        context.applicationContext
            .getSharedPreferences("retailpos_pending_rzp", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    private suspend fun refreshSubscriptionInternal(session: SupabaseSession, shopId: String) {
        val res = client.fetchShopSubscription(session.accessToken, shopId)
        if (res is CloudResult.Success) {
            saveCachedSubscription(res.value)
        }
    }

    private suspend fun refreshMembersInternal(session: SupabaseSession, shopId: String) {
        val res = client.listShopMembers(session, shopId)
        if (res is CloudResult.Success) {
            _state.value = _state.value.copy(members = res.value)
        }
    }

    companion object {
        const val MAX_OUTBOX_ATTEMPTS = 5
        const val PULL_PAGE_SIZE = 500
        private const val KEY_SESSION = "supabase_session"
        private const val KEY_SHOP = "linked_shop"
        private const val KEY_SUBSCRIPTION = "shop_subscription"
        private const val KEY_LOCAL_TRIAL_START_MS = "local_trial_started_at_ms"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_PKCE_VERIFIER = "pkce_verifier"
        private const val KEY_PKCE_SAVED_AT_MS = "pkce_saved_at_ms"
        private const val KEY_OAUTH_STATE = "oauth_state"
        private const val KEY_OAUTH_STATE_SAVED_AT_MS = "oauth_state_saved_at_ms"
        private const val PKCE_TTL_MS = 10L * 60L * 1000L
        private const val STATE_LAST_SYNC_MS = "last_sync_epoch_ms"
        private const val KEYSTORE_ALIAS = "retailpos_cloud_token_key"
        private const val ENC_PREFIX = "v1_gcm:"

        @Volatile
        private var instance: CloudSyncCoordinator? = null

        fun getInstance(context: Context): CloudSyncCoordinator =
            instance ?: synchronized(this) {
                instance ?: CloudSyncCoordinator(
                    context = context.applicationContext,
                    db = RetailPosDatabase.getInstance(context.applicationContext),
                ).also { instance = it }
            }

        val PUSH_ORDER = listOf(
            "shops",
            "products",
            "product_barcodes",
            "customers",
            "sale_bills",
            "sale_bill_lines",
            "stock_movements",
            "customer_ledger_entries",
            "returns",
            "expenses",
        )

        val PULL_TABLES = listOf(
            "shops" to "updated_at_ms",
            "products" to "updated_at_ms",
            "product_barcodes" to "updated_at_ms",
            "customers" to "updated_at_ms",
            "sale_bills" to "updated_at_ms",
            "sale_bill_lines" to "updated_at_ms",
            "stock_movements" to "created_at_ms",
            "customer_ledger_entries" to "created_at_ms",
            "returns" to "created_at_ms",
            "expenses" to "created_at_ms",
        )
    }
}

internal fun resolveVerifySubscriptionFallback(
    previousSnapshot: SubscriptionSnapshot?,
    verifyResult: CloudResult<SubscriptionSnapshot?>,
    fallbackResult: CloudResult<SubscriptionSnapshot?>,
): CloudResult<SubscriptionSnapshot?> {
    if (fallbackResult is CloudResult.Success && fallbackResult.value != null) {
        val updated = fallbackResult.value
        val isActive = updated.status.equals("active", ignoreCase = true)
        val periodChanged = updated.currentPeriodEndEpochMs != previousSnapshot?.currentPeriodEndEpochMs
        val updatedAtChanged = updated.updatedAtEpochMs > (previousSnapshot?.updatedAtEpochMs ?: 0L)
        if (isActive && (periodChanged || updatedAtChanged)) {
            return fallbackResult
        }
    }
    return when (verifyResult) {
        is CloudResult.Error -> verifyResult
        else -> CloudResult.Error("Payment verification could not be confirmed yet. Please tap Refresh status.")
    }
}

internal suspend fun performDeleteCloudAccount(
    state: MutableStateFlow<CloudUiState>,
    ensureValidSession: suspend () -> SupabaseSession?,
    deleteRemote: suspend (SupabaseSession) -> CloudResult<Unit>,
    clearLocalCloudState: () -> Unit,
): CloudResult<Unit> {
    val session = ensureValidSession()
        ?: return CloudResult.Error("Sign in first to delete your cloud account.")
    state.value = state.value.copy(isBusy = true, statusMessage = null, errorMessage = null)
    return when (val res = deleteRemote(session)) {
        is CloudResult.Success -> {
            clearLocalCloudState()
            state.value = state.value.copy(
                isBusy = false,
                session = null,
                linkedShop = null,
                subscription = null,
                members = emptyList(),
                activeInvite = null,
                pendingOutboxCount = 0,
                lastSyncEpochMs = 0L,
                statusMessage = "Cloud account deleted. Your offline records remain on this phone.",
                errorMessage = null,
            )
            CloudResult.Success(Unit)
        }
        is CloudResult.Error -> {
            state.value = state.value.copy(
                isBusy = false,
                errorMessage = res.message,
            )
            res
        }
    }
}

internal fun findMatchingExistingShop(
    shops: List<CloudShopInfo>,
    shopName: String,
): CloudShopInfo? {
    val target = shopName.trim().lowercase()
    if (target.isEmpty()) return null
    return shops.firstOrNull { it.name.trim().lowercase() == target }
}

internal data class ParsedOutboxBatch(
    val validItems: List<SyncOutboxEntity>,
    val validRows: JsonArray,
    val malformedItems: List<SyncOutboxEntity>,
)

internal fun partitionOutboxItems(items: List<SyncOutboxEntity>, json: Json): ParsedOutboxBatch {
    val validItems = mutableListOf<SyncOutboxEntity>()
    val malformedItems = mutableListOf<SyncOutboxEntity>()
    val rows = buildJsonArray {
        items.forEach { item ->
            val obj = runCatching { json.parseToJsonElement(item.payloadJson).jsonObject }.getOrNull()
            if (obj != null) {
                validItems += item
                add(obj)
            } else {
                malformedItems += item
            }
        }
    }
    return ParsedOutboxBatch(validItems, rows, malformedItems)
}

internal fun shouldApplyRemoteLww(remoteUpdatedAtMs: Long, localUpdatedAtMs: Long): Boolean =
    remoteUpdatedAtMs >= localUpdatedAtMs

internal suspend fun pullAllTablePages(
    pageSize: Int = CloudSyncCoordinator.PULL_PAGE_SIZE,
    fetchPage: suspend (offset: Int, size: Int) -> CloudResult<JsonArray>,
): CloudResult<JsonArray> {
    val allRows = mutableListOf<JsonElement>()
    var offset = 0
    while (true) {
        val pageRes = fetchPage(offset, pageSize)
        if (pageRes is CloudResult.Error) return pageRes
        val page = (pageRes as CloudResult.Success<JsonArray>).value
        allRows.addAll(page)
        if (page.size < pageSize) break
        offset += pageSize
    }
    return CloudResult.Success(JsonArray(allRows))
}

internal data class RemoteDeltaApplyResult(
    val appliedStock: Int,
    val appliedLedger: Int,
    val earliestSkippedStockMs: Long? = null,
    val earliestSkippedLedgerMs: Long? = null,
)

internal fun applyRemoteDeltasToDb(
    db: RetailPosDatabase,
    localDevice: String,
    pulledByTable: Map<String, JsonArray>,
): Pair<Int, Int> {
    val result = applyRemoteDeltasToDbDetailed(db, localDevice, pulledByTable)
    return result.appliedStock to result.appliedLedger
}

internal fun applyRemoteDeltasToDbDetailed(
    db: RetailPosDatabase,
    localDevice: String,
    pulledByTable: Map<String, JsonArray>,
): RemoteDeltaApplyResult {
    var appliedStock = 0
    var appliedLedger = 0
    var earliestSkippedStockMs: Long? = null
    var earliestSkippedLedgerMs: Long? = null

    db.runInTransaction {
            val syncDao = db.syncDao()

            val shopRows = pulledByTable["shops"] ?: JsonArray(emptyList())
            val shopDao = db.shopProfileDao()
            shopRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val shopId = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val remoteUpdatedAt = obj["updated_at_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val lwwKey = "lww_shops_$shopId"
                val localUpdatedAt = syncDao.getState(lwwKey)?.toLongOrNull() ?: 0L
                if (shopId.isNotBlank() && !shouldApplyRemoteLww(remoteUpdatedAt, localUpdatedAt)) {
                    return@forEach
                }
                val existing = shopDao.getProfile() ?: ShopProfileEntity()
                val name = obj["name"]?.jsonPrimitive?.contentOrNull
                val phone = obj["phone"]?.jsonPrimitive?.contentOrNull
                val header = obj["receipt_header"]?.jsonPrimitive?.contentOrNull
                val footer = obj["receipt_footer"]?.jsonPrimitive?.contentOrNull
                shopDao.upsert(
                    existing.copy(
                        shopName = name ?: existing.shopName,
                        shopPhone = phone ?: existing.shopPhone,
                        receiptHeader = header ?: existing.receiptHeader,
                        receiptFooter = footer ?: existing.receiptFooter,
                    )
                )
                if (shopId.isNotBlank() && remoteUpdatedAt > 0L) {
                    syncDao.putState(SyncStateEntity(lwwKey, remoteUpdatedAt.toString()))
                }
            }

            val productDao = db.productDao()
            val productRows = pulledByTable["products"] ?: JsonArray(emptyList())
            val newlyInsertedProductIds = mutableSetOf<String>()
            var nextProdOrder = productDao.getAllProducts().maxOfOrNull { it.sortOrder } ?: 0L
            productRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val existing = productDao.getById(id)
                val remoteUpdatedAt = obj["updated_at_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val lwwKey = "lww_products_$id"
                val localUpdatedAt = syncDao.getState(lwwKey)?.toLongOrNull() ?: 0L
                if (existing != null && !shouldApplyRemoteLww(remoteUpdatedAt, localUpdatedAt)) {
                    return@forEach
                }
                if (existing == null) {
                    newlyInsertedProductIds.add(id)
                }
                val sortOrder = existing?.sortOrder ?: (++nextProdOrder)
                productDao.upsertProduct(
                    ProductEntity(
                        id = id,
                        name = name,
                        brand = obj["brand"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        barcode = obj["barcode"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        unit = obj["unit"]?.jsonPrimitive?.contentOrNull ?: "pc",
                        sellingPricePaise = obj["selling_price_paise"]?.jsonPrimitive?.longOrNull ?: 0L,
                        unitCostPaise = obj["unit_cost_paise"]?.jsonPrimitive?.longOrNull ?: 0L,
                        stock = existing?.stock ?: (obj["stock"]?.jsonPrimitive?.doubleOrNull ?: 0.0),
                        lowStockAt = obj["low_stock_at"]?.jsonPrimitive?.doubleOrNull ?: 5.0,
                        image = existing?.image.orEmpty(),
                        category = obj["category"]?.jsonPrimitive?.contentOrNull ?: "General",
                        sku = obj["sku"]?.jsonPrimitive?.contentOrNull ?: existing?.sku.orEmpty(),
                        mrpPaise = obj["mrp_paise"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L } ?: existing?.mrpPaise,
                        archived = obj["archived"]?.jsonPrimitive?.booleanOrNull ?: false,
                        pendingSetup = obj["pending_setup"]?.jsonPrimitive?.booleanOrNull ?: existing?.pendingSetup ?: false,
                        isLoose = obj["is_loose"]?.jsonPrimitive?.booleanOrNull ?: existing?.isLoose ?: false,
                        variant = obj["variant"]?.jsonPrimitive?.contentOrNull ?: existing?.variant.orEmpty(),
                        sortOrder = sortOrder,
                    )
                )
                if (remoteUpdatedAt > 0L) {
                    syncDao.putState(SyncStateEntity(lwwKey, remoteUpdatedAt.toString()))
                }
            }

            val barcodeRows = pulledByTable["product_barcodes"] ?: JsonArray(emptyList())
            barcodeRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val barcode = obj["barcode"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val productId = obj["product_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val remoteUpdatedAt = obj["updated_at_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val lwwKey = "lww_product_barcodes_$barcode"
                val localUpdatedAt = syncDao.getState(lwwKey)?.toLongOrNull() ?: 0L
                if (!shouldApplyRemoteLww(remoteUpdatedAt, localUpdatedAt)) {
                    return@forEach
                }
                val isTombstone = productId.isBlank() ||
                    obj["deleted"]?.jsonPrimitive?.booleanOrNull == true
                if (isTombstone) {
                    db.openHelper.writableDatabase.execSQL(
                        "DELETE FROM product_barcodes WHERE barcode = ?",
                        arrayOf(barcode),
                    )
                    if (remoteUpdatedAt > 0L) {
                        syncDao.putState(SyncStateEntity(lwwKey, remoteUpdatedAt.toString()))
                    }
                } else if (productDao.getById(productId) != null) {
                    productDao.upsertBarcode(ProductBarcodeEntity(barcode = barcode, productId = productId))
                    if (remoteUpdatedAt > 0L) {
                        syncDao.putState(SyncStateEntity(lwwKey, remoteUpdatedAt.toString()))
                    }
                }
            }

            val customerDao = db.customerDao()
            val customerRows = pulledByTable["customers"] ?: JsonArray(emptyList())
            val newlyInsertedCustomerIds = mutableSetOf<String>()
            var nextCustOrder = customerDao.getAllCustomers().maxOfOrNull { it.sortOrder } ?: 0L
            customerRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val existing = customerDao.getById(id)
                val remoteUpdatedAt = obj["updated_at_ms"]?.jsonPrimitive?.longOrNull ?: 0L
                val lwwKey = "lww_customers_$id"
                val localUpdatedAt = syncDao.getState(lwwKey)?.toLongOrNull() ?: 0L
                if (existing != null && !shouldApplyRemoteLww(remoteUpdatedAt, localUpdatedAt)) {
                    return@forEach
                }
                if (existing == null) {
                    newlyInsertedCustomerIds.add(id)
                }
                val sortOrder = existing?.sortOrder ?: (++nextCustOrder)
                customerDao.upsert(
                    CustomerEntity(
                        id = id,
                        name = name,
                        phone = obj["phone"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        balancePaise = existing?.balancePaise ?: (obj["balance_paise"]?.jsonPrimitive?.longOrNull ?: 0L),
                        lastActivity = obj["last_activity"]?.jsonPrimitive?.contentOrNull ?: "Synced",
                        sortOrder = sortOrder,
                    )
                )
                if (remoteUpdatedAt > 0L) {
                    syncDao.putState(SyncStateEntity(lwwKey, remoteUpdatedAt.toString()))
                }
            }

            val saleDao = db.saleDao()
            val billRows = pulledByTable["sale_bills"] ?: JsonArray(emptyList())
            var nextBillOrder = saleDao.getAllSalesWithLines().maxOfOrNull { it.bill.sortOrder } ?: 0L
            billRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val billNumber = obj["number"]?.jsonPrimitive?.contentOrNull
                    ?: obj["bill_number"]?.jsonPrimitive?.contentOrNull
                    ?: id
                val existing = saleDao.findById(id)
                val remoteUpdatedAt = obj["updated_at_ms"]?.jsonPrimitive?.longOrNull
                    ?: obj["created_at_ms"]?.jsonPrimitive?.longOrNull
                    ?: 0L
                val lwwKey = "lww_sale_bills_$id"
                val localUpdatedAt = syncDao.getState(lwwKey)?.toLongOrNull()
                    ?: existing?.bill?.createdAtEpochMs
                    ?: 0L
                if (existing != null && !shouldApplyRemoteLww(remoteUpdatedAt, localUpdatedAt)) {
                    return@forEach
                }
                val sortOrder = existing?.bill?.sortOrder ?: (++nextBillOrder)
                val billEntity = SaleBillEntity(
                    id = id,
                    clientCheckoutToken = obj["client_checkout_token"]?.jsonPrimitive?.contentOrNull ?: id,
                    number = billNumber,
                    method = obj["method"]?.jsonPrimitive?.contentOrNull
                        ?: obj["payment_mode"]?.jsonPrimitive?.contentOrNull
                        ?: "Cash",
                    customerId = obj["customer_id"]?.jsonPrimitive?.contentOrNull,
                    totalPaise = obj["total_paise"]?.jsonPrimitive?.longOrNull ?: 0L,
                    profitPaise = obj["profit_paise"]?.jsonPrimitive?.longOrNull ?: 0L,
                    discountPaise = obj["discount_paise"]?.jsonPrimitive?.longOrNull ?: 0L,
                    isCreditPaid = obj["is_credit_paid"]?.jsonPrimitive?.booleanOrNull ?: false,
                    createdAtEpochMs = obj["created_at_ms"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                    sortOrder = sortOrder,
                )
                if (existing != null) {
                    saleDao.updateBill(billEntity)
                } else {
                    saleDao.insertBill(billEntity)
                }
                if (remoteUpdatedAt > 0L) {
                    syncDao.putState(SyncStateEntity(lwwKey, remoteUpdatedAt.toString()))
                }
            }

            val lineRows = pulledByTable["sale_bill_lines"] ?: JsonArray(emptyList())
            val linesToInsert = lineRows.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val billId = obj["bill_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val productId = obj["product_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val lineIndex = obj["line_index"]?.jsonPrimitive?.intOrNull ?: 0
                val lineId = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${billId}_$lineIndex"
                SaleBillLineEntity(
                    id = lineId,
                    billId = billId,
                    productId = productId,
                    nameSnapshot = obj["name_snapshot"]?.jsonPrimitive?.contentOrNull
                        ?: obj["name"]?.jsonPrimitive?.contentOrNull
                        ?: obj["product_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    quantity = obj["quantity"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    unitSnapshot = obj["unit_snapshot"]?.jsonPrimitive?.contentOrNull
                        ?: obj["unit"]?.jsonPrimitive?.contentOrNull
                        ?: "pc",
                    unitPricePaiseSnapshot = obj["unit_price_paise_snapshot"]?.jsonPrimitive?.longOrNull
                        ?: obj["unit_price_paise"]?.jsonPrimitive?.longOrNull
                        ?: 0L,
                    unitCostPaiseSnapshot = obj["unit_cost_paise_snapshot"]?.jsonPrimitive?.longOrNull
                        ?: obj["unit_cost_paise"]?.jsonPrimitive?.longOrNull
                        ?: 0L,
                    costKnown = obj["cost_known"]?.jsonPrimitive?.booleanOrNull ?: true,
                    lineIndex = lineIndex,
                )
            }
            if (linesToInsert.isNotEmpty()) {
                saleDao.insertLines(linesToInsert)
            }

            val stockRows = pulledByTable["stock_movements"] ?: JsonArray(emptyList())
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
                    if (productId !in newlyInsertedProductIds) {
                        productDao.upsertProduct(existingProduct.copy(stock = existingProduct.stock + delta))
                    }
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
                } else {
                    earliestSkippedStockMs = earliestSkippedStockMs?.let { minOf(it, createdMs) } ?: createdMs
                }
            }

            val ledgerRows = pulledByTable["customer_ledger_entries"] ?: JsonArray(emptyList())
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
                    if (customerId !in newlyInsertedCustomerIds) {
                        customerDao.upsert(existingCustomer.copy(balancePaise = existingCustomer.balancePaise + deltaPaise))
                    }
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
                } else {
                    earliestSkippedLedgerMs = earliestSkippedLedgerMs?.let { minOf(it, createdMs) } ?: createdMs
                }
            }

            val returnDao = db.returnDao()
            val returnRows = pulledByTable["returns"] ?: JsonArray(emptyList())
            val existingReturns = returnDao.getAllReturns()
            val existingReturnIds = existingReturns.map { it.id }.toMutableSet()
            var nextReturnOrder = existingReturns.maxOfOrNull { it.sortOrder } ?: 0L
            returnRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                if (!existingReturnIds.add(id)) return@forEach
                val productId = obj["product_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                returnDao.insert(
                    ReturnEntity(
                        id = id,
                        billId = obj["bill_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        billNumber = obj["bill_number"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        productId = productId,
                        productName = obj["product_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        quantity = obj["quantity"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                        unit = obj["unit"]?.jsonPrimitive?.contentOrNull ?: "pc",
                        refundPaise = obj["refund_paise"]?.jsonPrimitive?.longOrNull ?: 0L,
                        reason = obj["reason"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        refundMethod = obj["refund_method"]?.jsonPrimitive?.contentOrNull ?: "Cash",
                        createdAtEpochMs = obj["created_at_ms"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                        sortOrder = ++nextReturnOrder,
                    )
                )
            }

            val expenseDao = db.expenseDao()
            val expenseRows = pulledByTable["expenses"] ?: JsonArray(emptyList())
            val existingExpenses = expenseDao.getAllExpenses()
            val existingExpenseIds = existingExpenses.map { it.id }.toMutableSet()
            var nextExpenseOrder = existingExpenses.maxOfOrNull { it.sortOrder } ?: 0L
            expenseRows.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                if (!existingExpenseIds.add(id)) return@forEach
                expenseDao.insert(
                    ExpenseEntity(
                        id = id,
                        title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        category = obj["category"]?.jsonPrimitive?.contentOrNull ?: "Other",
                        amountPaise = obj["amount_paise"]?.jsonPrimitive?.longOrNull ?: 0L,
                        paymentMethod = obj["note"]?.jsonPrimitive?.contentOrNull ?: "Cash",
                        createdAtEpochMs = obj["created_at_ms"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                        sortOrder = ++nextExpenseOrder,
                    )
                )
            }

    }
    return RemoteDeltaApplyResult(
        appliedStock = appliedStock,
        appliedLedger = appliedLedger,
        earliestSkippedStockMs = earliestSkippedStockMs,
        earliestSkippedLedgerMs = earliestSkippedLedgerMs,
    )
}
