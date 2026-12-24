package com.retailpos.app.cloud

import com.retailpos.app.BuildConfig
import kotlinx.serialization.Serializable

enum class OtpChannel(val wireValue: String, val label: String) {
    SMS("sms", "SMS OTP"),
    WHATSAPP("whatsapp", "WhatsApp OTP"),
}

@Serializable
data class SupabaseConfig(
    val url: String,
    val anonKey: String,
) {
    val normalizedUrl: String get() = url.trim().trimEnd('/')
    val isConfigured: Boolean get() = normalizedUrl.startsWith("http") && anonKey.isNotBlank()

    companion object {
        fun fromBuildConfig(): SupabaseConfig = SupabaseConfig(
            url = BuildConfig.SUPABASE_URL,
            anonKey = BuildConfig.SUPABASE_ANON_KEY,
        )
    }
}

@Serializable
data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val phone: String = "",
    val email: String = "",
    val expiresAtEpochSec: Long = 0L,
) {
    val displayIdentity: String
        get() = when {
            phone.isNotBlank() -> phone
            email.isNotBlank() -> email
            else -> userId.take(8)
        }
}

@Serializable
data class CloudShopInfo(
    val id: String,
    val name: String,
    val phone: String = "",
    val receiptHeader: String = "",
    val receiptFooter: String = "",
)

@Serializable
data class CloudInviteInfo(
    val code: String,
    val shopId: String,
    val expiresAt: String,
)

@Serializable
data class CloudMemberInfo(
    val userId: String,
    val displayName: String,
    val phone: String = "",
    val joinedAt: String = "",
)

@Serializable
data class SubscriptionCheckoutResponse(
    val subscriptionId: String = "",
    val shortUrl: String = "",
    val planCode: String,
    val keyId: String = "",
    val orderId: String = "",
    val amountPaise: Long = 0L,
    val currency: String = "INR",
)

sealed class CloudResult<out T> {
    data class Success<T>(val value: T) : CloudResult<T>()
    data class Error(val message: String, val code: Int = 0) : CloudResult<Nothing>()
}
