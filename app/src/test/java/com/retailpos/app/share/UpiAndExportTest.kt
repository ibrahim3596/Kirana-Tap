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
        assertFalse(UpiPaymentHelper.isValidVpa("shop@ok axis"))
        assertFalse(UpiPaymentHelper.isValidVpa("a@ok"))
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
    fun qrCodeMatrixEncodesLongUpiUriWithVersionInfoBlocks() {
        val longUri =
            "upi://pay?pa=sharmakiranageneralstore@okaxis&pn=Sharma%20Kirana%20and%20General%20Provision%20Store&am=1234.50&cu=INR&tr=INV-2026-10045&tn=Monthly%20groceries%20bill"
        assertTrue("Expected >120 byte URI, got ${longUri.toByteArray().size}", longUri.toByteArray().size > 120)
        val matrix = QrCodeMatrix.encode(longUri)
        val size = matrix.size
        assertTrue("Expected Version 7+ (>=45x45), got $size", size >= 45)
        assertEquals(size, matrix[0].size)
        // Verify both 3x6 Version Info blocks are symmetric and populated
        for (i in 0 until 18) {
            val bottomLeft = matrix[size - 11 + (i % 3)][i / 3]
            val topRight = matrix[i / 3][size - 11 + (i % 3)]
            assertEquals("Version info bit $i mismatch", bottomLeft, topRight)
        }
        // Verify Version 8 (123..152 bytes -> 49x49) or Version 7 (107..122 bytes -> 45x45) has non-zero version bits
        val hasBlackVersionBit = (0 until 18).any { i -> matrix[size - 11 + (i % 3)][i / 3] }
        assertTrue("Version info block must contain BCH bits", hasBlackVersionBit)
    }

    @Test
    fun csvExporterEscapesCommasQuotesAndFormatsTotals() {
        assertEquals("\"Salt, 1kg\"", ReportCsvExporter.escapeCsv("Salt, 1kg"))
        assertEquals("\"Tea \"\"Gold\"\"\"", ReportCsvExporter.escapeCsv("Tea \"Gold\""))
        assertEquals("' =SUM(A1:A2)", ReportCsvExporter.escapeCsv(" =SUM(A1:A2)"))
        assertEquals("'  +123", ReportCsvExporter.escapeCsv("  +123"))
        assertEquals("'\t@cmd", ReportCsvExporter.escapeCsv("\t@cmd"))
        assertTrue(ReportCsvKind.SALES.defaultFileName.startsWith("kiranatap_"))
        assertTrue(ReportCsvKind.STOCK.defaultFileName.startsWith("kiranatap_"))
        assertTrue(ReportCsvKind.UDHAAR.defaultFileName.startsWith("kiranatap_"))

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

    @Test
    fun escPosReceiptEncoder58mmAnd80mmRespectsLineWidthsAsciiAndCommands() {
        val customer = DemoCustomer("c1", "Ramesh Verma", "9876543210", 0L, "Today")
        val bill = DemoBill(
            id = "b1",
            number = "INV-2026-009",
            dateLabel = "17 Dec",
            timeLabel = "07:15 PM",
            method = "UPI",
            customerId = "c1",
            lines = listOf(
                DemoBillLine("p1", "Tata Salt Iodized Vacuum Evaporated 1kg Pack", 2.0, "pc", 2800L, 2400L),
                DemoBillLine("p2", "Loose Toor Dal Premium", 1.5, "kg", 5550L, 4800L),
            ),
            discountPaise = 125L,
            totalPaise = 13800L,
            profitPaise = 1800L,
        )

        val bytes58 = EscPosReceiptEncoder.encodeReceipt(
            shopName = "Sharma Kirana — Main Market",
            shopPhone = "9811122233",
            receiptHeader = "Thank you for visiting ₹",
            receiptFooter = "Visit again!",
            bill = bill,
            customer = customer,
            paperWidth = ThermalPaperWidth.MM58,
        )

        assertEscPosFrameAndLines(bytes58, maxCharsPerLine = 32)
        val ascii58 = extractPrintableAscii(bytes58)
        assertTrue(ascii58.contains("Rs.56"))
        assertTrue(ascii58.contains("Rs.83.25"))
        assertTrue(ascii58.contains("-Rs.1.25"))
        assertTrue(ascii58.contains("Rs.138"))
        assertFalse(ascii58.contains("₹"))

        val bytes80 = EscPosReceiptEncoder.encodeReceipt(
            shopName = "Sharma Kirana — Main Market",
            shopPhone = "9811122233",
            receiptHeader = "",
            receiptFooter = "Visit again!",
            bill = bill,
            customer = customer,
            paperWidth = ThermalPaperWidth.MM80,
        )
        assertEscPosFrameAndLines(bytes80, maxCharsPerLine = 48)

        val testBytes = EscPosReceiptEncoder.encodeTestPrint("Sharma Kirana", ThermalPaperWidth.MM58)
        assertEscPosFrameAndLines(testBytes, maxCharsPerLine = 32)
        assertTrue(extractPrintableAscii(testBytes).contains("THERMAL PRINTER TEST (58mm)"))
    }

    private fun assertEscPosFrameAndLines(payload: ByteArray, maxCharsPerLine: Int) {
        // Starts with ESC @ (0x1B, 0x40)
        assertTrue(payload.size > 10)
        assertEquals(0x1B.toByte(), payload[0])
        assertEquals(0x40.toByte(), payload[1])
        // Ends with partial cut GS V 66 0 (0x1D, 0x56, 0x42, 0x00)
        val n = payload.size
        assertEquals(0x1D.toByte(), payload[n - 4])
        assertEquals(0x56.toByte(), payload[n - 3])
        assertEquals(0x42.toByte(), payload[n - 2])
        assertEquals(0x00.toByte(), payload[n - 1])

        // No non-ASCII bytes anywhere
        for (b in payload) {
            val unsigned = b.toInt() and 0xFF
            assertTrue("Non-ASCII byte $unsigned found", unsigned <= 0x7E)
        }

        // Every printed text line fits within maxCharsPerLine
        val lines = extractPrintableAscii(payload).split('\n')
        for (line in lines) {
            assertTrue(
                "Line exceeded $maxCharsPerLine chars (${line.length}): '$line'",
                line.length <= maxCharsPerLine,
            )
        }
    }

    private fun extractPrintableAscii(payload: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < payload.size) {
            val b = payload[i].toInt() and 0xFF
            when {
                b == 0x1B -> {
                    // ESC @ (2 bytes) or ESC a n / ESC E n (3 bytes)
                    i += if (i + 1 < payload.size && (payload[i + 1].toInt() and 0xFF) == 0x40) 2 else 3
                }
                b == 0x1D -> {
                    // GS V 66 0 (4 bytes)
                    i += 4
                }
                b == 0x0A -> {
                    sb.append('\n')
                    i++
                }
                b in 0x20..0x7E -> {
                    sb.append(b.toChar())
                    i++
                }
                else -> i++
            }
        }
        return sb.toString()
    }

    @Test
    fun stockValuationCsvClampsNegativeLooseStockAndUsesBigDecimal() {
        val products = listOf(
            com.retailpos.app.ui.DemoProduct(
                id = "p-neg",
                name = "Loose Rice",
                brand = "Loose",
                barcode = "",
                unit = "kg",
                sellingPricePaise = 6500L,
                unitCostPaise = 5000L,
                stock = -1.5,
                lowStockAt = 2.0,
                image = "",
                category = "Loose",
                isLoose = true,
            ),
            com.retailpos.app.ui.DemoProduct(
                id = "p-pos",
                name = "Sugar",
                brand = "Loose",
                barcode = "",
                unit = "kg",
                sellingPricePaise = 4800L,
                unitCostPaise = 3333L,
                stock = 0.3,
                lowStockAt = 2.0,
                image = "",
                category = "Loose",
                isLoose = true,
            ),
        )
        val csvLines = ReportCsvExporter.stockValuationCsv(products).lines()
        assertEquals(3, csvLines.size)
        // Negative loose stock clamps to 0.00 cost value.
        assertTrue(csvLines[1].contains(",-1.50,50.00,65.00,0.00,"))
        // 0.3 * 3333 paise = 999.9 -> 1000 paise = 10.00 (no float drift)
        assertTrue(csvLines[2].contains(",0.30,33.33,48.00,10.00,"))
    }
}
