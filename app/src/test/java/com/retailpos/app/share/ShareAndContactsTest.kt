package com.retailpos.app.share

import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoBillLine
import com.retailpos.app.ui.DemoCustomer
import com.retailpos.app.ui.DemoProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue(!msg.contains("upi://pay"))
    }

    @Test
    fun formatUdhaarReminderIncludesUpiLinkAndOverdueDaysWhenValidVpa() {
        val customer = DemoCustomer("c1", "Ayesha Rao", "9123456780", 125050L, "10 days ago")
        val msg = BillShareFormatter.formatUdhaarReminder(
            shopName = "Sharma Kirana",
            customer = customer,
            shopUpiVpa = "sharmakirana@okaxis",
            overdueDays = 10,
        )
        assertTrue(msg.contains("(overdue 10 days)"))
        assertTrue(msg.contains("Pay via UPI ID: sharmakirana@okaxis"))
        assertTrue(msg.contains("upi://pay?"))
        assertTrue(msg.contains("am=1250.50"))
    }

    @Test
    fun formatUdhaarCollectionReceiptFormatsMethodAndRemainingBalance() {
        val receipt = BillShareFormatter.formatUdhaarCollectionReceipt(
            shopName = "Sharma Kirana",
            customerName = "Ayesha Rao",
            paidPaise = 50000L,
            paymentMethod = "UPI",
            remainingBalancePaise = 75050L,
        )
        assertTrue(receipt.contains("Ayesha Rao"))
        assertTrue(receipt.contains("UPI"))
        assertTrue(receipt.contains("Sharma Kirana"))
        assertTrue(receipt.contains("500"))
        assertTrue(receipt.contains("750.50"))
    }

    @Test
    fun formatDistributorReorderListSortsOutOfStockFirstAndComputesSuggestedQuantities() {
        val products = listOf(
            DemoProduct(
                id = "p1",
                name = "Maggi 2-Minute Noodles",
                brand = "Nestle",
                barcode = "8901058000290",
                unit = "pc",
                sellingPricePaise = 1400L,
                unitCostPaise = 1200L,
                stock = 2.0,
                lowStockAt = 6.0,
                image = "",
                category = "Snacks",
                variant = "70 g",
            ),
            DemoProduct(
                id = "p2",
                name = "Aashirvaad Atta",
                brand = "ITC",
                barcode = "8901725123456",
                unit = "kg",
                sellingPricePaise = 4200L,
                unitCostPaise = 3600L,
                stock = 0.0,
                lowStockAt = 2.0,
                image = "",
                category = "Staples",
            ),
            DemoProduct(
                id = "p3",
                name = "Parle-G",
                brand = "Parle",
                barcode = "8901719100017",
                unit = "pc",
                sellingPricePaise = 1000L,
                unitCostPaise = 850L,
                stock = 1.0,
                lowStockAt = 2.0,
                image = "",
                category = "Biscuits",
            ),
        )

        val text = BillShareFormatter.formatDistributorReorderList(
            shopName = "Sharma Kirana",
            shopPhone = "9876543210",
            lowStockProducts = products,
        )

        assertTrue(text.contains("*Order Request — Sharma Kirana*"))
        assertTrue(text.contains("Phone: 9876543210"))
        assertTrue(text.contains("1. Aashirvaad Atta — Order 4 kg (Stock: 0 kg)"))
        assertTrue(text.contains("2. Parle-G — Order 4 pc (Stock: 1 pc)"))
        assertTrue(text.contains("3. Maggi 2-Minute Noodles (70 g) — Order 10 pc (Stock: 2 pc)"))
        assertTrue(text.endsWith("Please confirm availability and rates. Thank you!"))

        val withoutPhone = BillShareFormatter.formatDistributorReorderList(
            shopName = "Sharma Kirana",
            shopPhone = "",
            lowStockProducts = listOf(products[1]),
        )
        assertFalse(withoutPhone.contains("Phone:"))
    }
}
