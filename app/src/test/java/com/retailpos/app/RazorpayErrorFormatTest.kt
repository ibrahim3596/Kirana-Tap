package com.retailpos.app

import com.razorpay.Checkout
import org.junit.Assert.assertEquals
import org.junit.Test

class RazorpayErrorFormatTest {
    @Test
    fun paymentCanceledCodeReturnsFriendlyCancelCopy() {
        val (title, msg) = formatRazorpayErrorMessage(Checkout.PAYMENT_CANCELED, """{"error":{"description":"raw"}}""")
        assertEquals("Payment cancelled", title)
        assertEquals("Payment cancelled. No amount was charged.", msg)
    }

    @Test
    fun customerSourceReturnsFriendlyCancelCopy() {
        val (title, msg) = formatRazorpayErrorMessage(
            2,
            """{"error":{"code":"BAD_REQUEST_ERROR","source":"customer","description":"Payment cancelled by user"}}""",
        )
        assertEquals("Payment cancelled", title)
        assertEquals("Payment cancelled. No amount was charged.", msg)
    }

    @Test
    fun validDescriptionIsSurfacedWithoutRawJson() {
        val (title, msg) = formatRazorpayErrorMessage(
            2,
            """{"error":{"code":"GATEWAY_ERROR","source":"bank","description":"UPI PIN attempt limit exceeded"}}""",
        )
        assertEquals("Payment not completed", title)
        assertEquals("UPI PIN attempt limit exceeded", msg)
    }

    @Test
    fun undefinedBlankAndMalformedResponsesFallbackCleanly() {
        assertEquals(
            "Payment not completed" to "Payment could not be completed. Please try again.",
            formatRazorpayErrorMessage(2, """{"error":{"description":"undefined"}}"""),
        )
        assertEquals(
            "Payment not completed" to "Payment could not be completed. Please try again.",
            formatRazorpayErrorMessage(2, ""),
        )
        assertEquals(
            "Payment not completed" to "Payment could not be completed. Please try again.",
            formatRazorpayErrorMessage(2, "not-json{{"),
        )
    }
}
