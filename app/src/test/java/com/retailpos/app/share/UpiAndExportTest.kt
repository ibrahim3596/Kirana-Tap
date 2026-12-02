package com.retailpos.app.share

import com.retailpos.app.ui.DemoBill
import com.retailpos.app.ui.DemoBillLine
import com.retailpos.app.ui.DemoCustomer
import com.retailpos.app.ui.DemoProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiAndExportTest {
    @Test
    fun upiVpaValidationAndUriGeneration() {
        assertTrue(UpiPaymentHelper.isValidVpa("sharmakirana@okaxis"))
        assertTrue(UpiPaymentHelper.isValidVpa("9876543210@ybl"))
        assertFalse(UpiPaymentHelper.isValidVpa("invalid-vpa"))
        assertFalse(UpiPaymentHelper.isValidVpa("@okaxis"))
    }

    @Test
    fun qrCodeMatrixEncodesSquareFinderGrid() {
        val uri = "upi://pay?pa=shop@okaxis&pn=Kirana&am=145.50&cu=INR"
        val matrix = QrCodeMatrix.encode(uri)
        assertTrue(matrix.size >= 21)
        assertEquals(matrix.size, matrix[0].size)
        // Top-left finder corner is black
        assertTrue(matrix[0][0])
        assertTrue(matrix[6][6])
        assertFalse(matrix[1][1])
    }

    @Test
    fun csvExporterEscapesCommasQuotesAndFormatsTotals() {
        assertEquals("\"Salt, 1kg\"", ReportCsvExporter.escapeCsv("Salt, 1kg"))
        assertEquals("\"Tea \"\"Gold\"\"\"", ReportCsvExporter.escapeCsv("Tea \"Gold\""))

        val customer = DemoCustomer("c1", "Ramesh, Jr.", "9876543210", 5400L, "Today")
        val bill = DemoBill(
            id = "b1",
            number = "INV-1",
            dateLabel = "02 Dec",
            timeLabel = "09:00 PM",
            method = "UPI",
            customerId = "c1",
            lines = listOf(DemoBillLine("p1", "Tata Salt", 2.0, "pkt", 2800L, 2400L)),
            totalPaise = 5400L,
            profitPaise = 600L,
            discountPaise = 200L,
        )
        val salesCsv = ReportCsvExporter.salesRegisterCsv(listOf(bill)) { customer }
        assertTrue(salesCsv.contains("INV-1"))
        assertTrue(salesCsv.contains("\"Ramesh, Jr.\""))
        assertTrue(salesCsv.contains("54.00"))

        val stockCsv = ReportCsvExporter.stockValuationCsv(
            listOf(DemoProduct("p1", "Tata Salt", "Tata", "8901", "pkt", 2800L, 2400L, 10.0, 2.0, "🧂", "Staples"))
        )
        assertTrue(stockCsv.contains("Tata Salt"))
        assertTrue(stockCsv.contains("240.00"))

        val udhaarCsv = ReportCsvExporter.udhaarLedgerCsv(listOf(customer))
        assertTrue(udhaarCsv.contains("9876543210"))
        assertTrue(udhaarCsv.contains("54.00"))
    }
}
