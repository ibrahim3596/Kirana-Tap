package com.retailpos.app

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.fragment.app.FragmentActivity
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import com.retailpos.app.cloud.OAuthCallbackBus
import com.retailpos.app.cloud.RazorpayCheckoutBus
import com.retailpos.app.cloud.RazorpayCheckoutEvent
import com.retailpos.app.cloud.TrialReminderWorker
import com.retailpos.app.ui.RetailPosApp
import com.retailpos.app.ui.theme.RetailPosTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object PlanNavigationBus {
    private val _openPlanRequests = MutableStateFlow(false)
    val openPlanRequests: StateFlow<Boolean> = _openPlanRequests.asStateFlow()

    fun requestOpen() {
        _openPlanRequests.value = true
    }

    fun consume() {
        _openPlanRequests.value = false
    }
}

internal fun formatRazorpayErrorMessage(
    code: Int,
    rawResponse: String?,
): Pair<String, String> {
    if (!rawResponse.isNullOrBlank()) {
        runCatching {
            if (BuildConfig.DEBUG) {
                Log.w("KiranaTap", "Razorpay payment error (code=$code): $rawResponse")
            } else {
                Log.w("KiranaTap", "Razorpay payment error (code=$code)")
            }
        }
    }
    if (code == Checkout.PAYMENT_CANCELED) {
        return "Payment cancelled" to "Payment cancelled. No amount was charged."
    }
    val parsedError = if (!rawResponse.isNullOrBlank()) {
        runCatching {
            Json.parseToJsonElement(rawResponse).jsonObject["error"]?.jsonObject
        }.getOrNull()
    } else {
        null
    }
    val source = parsedError?.get("source")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (source.equals("customer", ignoreCase = true)) {
        return "Payment cancelled" to "Payment cancelled. No amount was charged."
    }
    val description = parsedError?.get("description")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (description.isNotBlank() && !description.equals("undefined", ignoreCase = true)) {
        return "Payment not completed" to description
    }
    return "Payment not completed" to "Payment could not be completed. Please try again."
}

class MainActivity : FragmentActivity(), PaymentResultWithDataListener {
    private val sageIvoryArgb = AndroidColor.parseColor("#E5E8CE")
    private val darkSageBgArgb = AndroidColor.parseColor("#141914")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        applySystemBarStyle(initialDark)
        if (savedInstanceState == null) {
            emitIfOAuthCallback(intent)
            emitIfOpenPlan(intent)
        }
        setContent {
            val darkTheme = isSystemInDarkTheme()
            DisposableEffect(darkTheme) {
                applySystemBarStyle(darkTheme)
                onDispose {}
            }
            RetailPosTheme(darkTheme = darkTheme) {
                RetailPosApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        emitIfOAuthCallback(intent)
        emitIfOpenPlan(intent)
    }

    private fun applySystemBarStyle(darkTheme: Boolean) {
        val barStyle = if (darkTheme) {
            SystemBarStyle.dark(scrim = darkSageBgArgb)
        } else {
            SystemBarStyle.light(
                scrim = sageIvoryArgb,
                darkScrim = darkSageBgArgb,
            )
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle,
        )
    }

    override fun onPaymentSuccess(razorpayPaymentId: String?, paymentData: PaymentData?) {
        val paymentId = razorpayPaymentId.orEmpty()
        val subscriptionId = paymentData?.data?.optString("razorpay_subscription_id").orEmpty()
        val orderId = paymentData?.orderId?.takeIf { it.isNotBlank() }
            ?: paymentData?.data?.optString("razorpay_order_id").orEmpty()
        val signature = paymentData?.signature.orEmpty()
        if (paymentId.isNotBlank()) {
            getSharedPreferences("retailpos_pending_rzp", MODE_PRIVATE).edit()
                .putString("payment_id", paymentId)
                .putString("subscription_id", subscriptionId)
                .putString("order_id", orderId)
                .putString("signature", signature)
                .commit()
        }
        RazorpayCheckoutBus.emit(
            RazorpayCheckoutEvent.Success(
                paymentId = paymentId,
                subscriptionId = subscriptionId,
                signature = signature,
                orderId = orderId,
            )
        )
    }

    override fun onPaymentError(code: Int, response: String?, paymentData: PaymentData?) {
        val (title, message) = formatRazorpayErrorMessage(code, response)
        RazorpayCheckoutBus.emit(
            RazorpayCheckoutEvent.Error(
                code = code,
                description = message,
                title = title,
            )
        )
    }

    private fun emitIfOAuthCallback(intent: Intent?) {
        val uri = intent?.data ?: return
        val isOAuthCallback =
            uri.scheme == "retailpos" &&
                uri.host == "auth" &&
                uri.path?.startsWith("/callback") == true
        if (isOAuthCallback) {
            OAuthCallbackBus.emit(uri)
            intent.data = null
        }
    }

    private fun emitIfOpenPlan(intent: Intent?) {
        if (intent?.getBooleanExtra(TrialReminderWorker.EXTRA_OPEN_PLAN, false) == true) {
            intent.removeExtra(TrialReminderWorker.EXTRA_OPEN_PLAN)
            PlanNavigationBus.requestOpen()
        }
    }
}
