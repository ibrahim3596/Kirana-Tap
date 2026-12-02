package com.retailpos.app.share

import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoBillLine
import com.retailpos.app.ui.DemoCustomer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareAndContactsTest {
    @Test
    fun normalizeIndianPhoneHandlesCountryCodeAndFormatting() {
        assertEquals("9876543210", BillShareFormatter.normalizeIndianPhone("+91 98765-43210"))
        assertEquals("9876543210", BillShareFormatter.normalizeIndianPhone("09876543210"))
        assertEquals("6123456789", BillShareFormatter.normalizeIndianPhone("6123456789"))
        assertNull(BillShareFormatter.normalizeIndianPhone("1234567890"))
        assertNull(BillShareFormatter.normalizeIndianPhone("98765"))
    }

    @Test
    fun formatDigitalBillIncludesShopItemsDiscountAndCustomer() {
        val bill = DemoBill(
            id = "b1",
            number = "INV-101",
            dateLabel = "02 Dec",
            timeLabel = "08:00 PM",
            method = "Udhaar",
            lines = listOf(
                DemoBillLine("p1", "Tata Salt 1kg", 2.0, "pkt", 2800L, 2400L),
            ),
            discountPaise = 200L,
            totalPaise = 5400L,
            profitPaise = 600L,
            customerId = "c1",
        )
        val customer = DemoCustomer(
            id = "c1",
            name = "Ramesh Verma",
            phone = "9876543210",
            balancePaise = 5400L,
            lastActivity = "Today",
        )

        val formatted = BillShareFormatter.formatDigitalBill(
            shopName = "Sharma Kirana",
            shopPhone = "9811122233",
            receiptHeader = "GSTIN: 07ABCDE1234F1Z5",
            receiptFooter = "Thank you, visit again!",
            bill = bill,
            customer = customer,
        )

        assertTrue(formatted.contains("*Sharma Kirana*"))
        assertTrue(formatted.contains("INV-101"))
        assertTrue(formatted.contains("Tata Salt 1kg"))
        assertTrue(formatted.contains("Discount:"))
        assertTrue(formatted.contains("Ramesh Verma (9876543210)"))
        assertTrue(formatted.contains("Thank you, visit again!"))
    }

    @Test
    fun formatUdhaarReminderIncludesCustomerAndBalance() {
        val customer = DemoCustomer(
            id = "c1",
            name = "Ayesha Rao",
            phone = "9123456780",
            balancePaise = 125000L,
            lastActivity = "Yesterday",
        )
        val msg = BillShareFormatter.formatUdhaarReminder("Sharma Kirana", customer)
        assertTrue(msg.contains("Ayesha Rao"))
        assertTrue(msg.contains("Sharma Kirana"))
        assertTrue(msg.contains("1,250"))
    }
}
