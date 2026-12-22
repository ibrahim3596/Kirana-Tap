package com.retailpos.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import com.retailpos.app.cloud.OAuthCallbackBus
import com.retailpos.app.cloud.RazorpayCheckoutBus
import com.retailpos.app.cloud.RazorpayCheckoutEvent
import com.retailpos.app.ui.RetailPosApp
import com.retailpos.app.ui.theme.RetailPosTheme

class MainActivity : FragmentActivity(), PaymentResultWithDataListener {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            emitIfOAuthCallback(intent)
        }
        setContent {
            RetailPosTheme {
                RetailPosApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        emitIfOAuthCallback(intent)
    }

    override fun onPaymentSuccess(razorpayPaymentId: String?, paymentData: PaymentData?) {
        val subscriptionId = paymentData?.data?.optString("razorpay_subscription_id").orEmpty()
        RazorpayCheckoutBus.emit(
            RazorpayCheckoutEvent.Success(
                paymentId = razorpayPaymentId.orEmpty(),
                subscriptionId = subscriptionId,
                signature = paymentData?.signature.orEmpty(),
            )
        )
    }

    override fun onPaymentError(code: Int, response: String?, paymentData: PaymentData?) {
        RazorpayCheckoutBus.emit(
            RazorpayCheckoutEvent.Error(
                code = code,
                description = response?.takeIf { it.isNotBlank() } ?: "Payment cancelled or failed.",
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
}
