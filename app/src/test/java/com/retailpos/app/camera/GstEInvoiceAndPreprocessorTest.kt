package com.retailpos.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class GstEInvoiceAndPreprocessorTest {

    @Test
    fun gstinLuhnMod36ValidatesKnownVectorsAndRejectsCorruptedCodes() {
        assertTrue(GstEInvoiceQrParser.isValidGstin("27AAPFU0939F1ZV"))
        assertTrue(GstEInvoiceQrParser.isValidGstin("29ABCDE1234F1ZW"))
        assertTrue(GstEInvoiceQrParser.isValidGstin("36aabcu9603r1zo")) // case-insensitive

        // Wrong check digit
        assertFalse(GstEInvoiceQrParser.isValidGstin("27AAPFU0939F1ZX"))
        // Wrong length
        assertFalse(GstEInvoiceQrParser.isValidGstin("27AAPFU0939F1Z"))
        // Missing 'Z' in 14th position
        assertFalse(GstEInvoiceQrParser.isValidGstin("27AAPFU0939F1AV"))
        // Illegal characters
        assertFalse(GstEInvoiceQrParser.isValidGstin("27AAPFU0939F1\$V"))
    }

    @Test
    fun parseGstEInvoiceQrDecodesNestedNicIrpJwsPayload() {
        val header = base64Url("""{"alg":"RS256","typ":"JWT"}""")
        val innerData = """{"SellerGstin":"27AAPFU0939F1ZV","BuyerGstin":"36AABCU9603R1ZO","DocNo":"INV/2026/001","DocTyp":"INV","DocDt":"25/12/2026","TotInvVal":14520.50,"ItemCnt":8,"MainHsnCode":"1905","Irn":"a1b2c3d4e5f67890","IrnDt":"2026-12-25 10:15:00"}"""
        val escapedInner = innerData.replace("\"", "\\\"")
        val payload = base64Url("""{"data":"$escapedInner","iss":"NIC"}""")
        val jws = "$header.$payload.fakesignature"

        val parsed = GstEInvoiceQrParser.parseGstEInvoiceQr(jws)
        assertNotNull(parsed)
        assertEquals("27AAPFU0939F1ZV", parsed!!.sellerGstin)
        assertEquals("36AABCU9603R1ZO", parsed.buyerGstin)
        assertEquals("INV/2026/001", parsed.docNo)
        assertEquals("INV", parsed.docType)
        assertEquals("25/12/2026", parsed.docDate)
        assertEquals(14520.50, parsed.totalInvoiceValue ?: 0.0, 0.001)
        assertEquals(8, parsed.itemCount)
        assertEquals("1905", parsed.mainHsnCode)
        assertEquals("a1b2c3d4e5f67890", parsed.irn)
        assertEquals("2026-12-25 10:15:00", parsed.irnDate)

        val routed = GstEInvoiceQrParser.classifyScannedCode(jws)
        assertTrue(routed is ScannedCodeRoute.GstEInvoice)
    }

    @Test
    fun parseGstEInvoiceQrRejectsNonGstJwtAndMalformedStrings() {
        val header = base64Url("""{"alg":"HS256"}""")
        val payload = base64Url("""{"sub":"user-123","role":"cashier"}""")
        assertNull(GstEInvoiceQrParser.parseGstEInvoiceQr("$header.$payload.sig"))
        assertNull(GstEInvoiceQrParser.parseGstEInvoiceQr("not-a-jwt"))
    }

    @Test
    fun smartRouterClassifiesUpiScaleGs1StandardAndUnknownCodes() {
        val upi = "upi://pay?pa=kirana@upi&pn=Sri%20Balaji&am=125.00"
        val upiRoute = GstEInvoiceQrParser.classifyScannedCode(upi)
        assertTrue(upiRoute is ScannedCodeRoute.UpiPayment)
        assertEquals(upi, (upiRoute as ScannedCodeRoute.UpiPayment).uri)

        val scaleRoute = GstEInvoiceQrParser.classifyScannedCode("2100123005000")
        assertTrue(scaleRoute is ScannedCodeRoute.WeighingScaleEan)
        val scale = scaleRoute as ScannedCodeRoute.WeighingScaleEan
        assertEquals("00123", scale.itemCode)
        assertEquals(500L, scale.embeddedValue)

        val gs1Link = "https://id.gs1.org/01/08901262010016/10/BATCH9/17/270630?3922=3400"
        val gs1LinkRoute = GstEInvoiceQrParser.classifyScannedCode(gs1Link)
        assertTrue(gs1LinkRoute is ScannedCodeRoute.Gs1Structured)
        val gs1 = gs1LinkRoute as ScannedCodeRoute.Gs1Structured
        assertEquals("08901262010016", gs1.gtin)
        assertEquals("BATCH9", gs1.batch)
        assertEquals("270630", gs1.expiryRaw)
        assertEquals(3400L, gs1.pricePaise)

        val gs1Paren = "(01)08901719100024(17)261231(10)PG42"
        val gs1ParenRoute = GstEInvoiceQrParser.classifyScannedCode(gs1Paren)
        assertTrue(gs1ParenRoute is ScannedCodeRoute.Gs1Structured)
        assertEquals("PG42", (gs1ParenRoute as ScannedCodeRoute.Gs1Structured).batch)

        val stdRoute = GstEInvoiceQrParser.classifyScannedCode("8901262010016")
        assertTrue(stdRoute is ScannedCodeRoute.StandardBarcode)
        assertEquals("8901262010016", (stdRoute as ScannedCodeRoute.StandardBarcode).barcode)

        val unknownRoute = GstEInvoiceQrParser.classifyScannedCode("RANDOM-TEXT-123")
        assertTrue(unknownRoute is ScannedCodeRoute.Unknown)
    }

    @Test
    fun glareAwareSharpnessDiscountsSaturatedPixelsAndDetectsEdges() {
        val w = 40
        val h = 40
        val sharpPlane = ByteArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) 30.toByte() else 200.toByte()
        }
        val flatPlane = ByteArray(w * h) { 120.toByte() }
        val glarePlane = ByteArray(w * h) { 255.toByte() }

        val sharpMetrics = CameraFramePreprocessor.computeGlareAwareSharpness(sharpPlane, w, h)
        val flatMetrics = CameraFramePreprocessor.computeGlareAwareSharpness(flatPlane, w, h)
        val glareMetrics = CameraFramePreprocessor.computeGlareAwareSharpness(glarePlane, w, h)

        assertTrue(sharpMetrics.sharpnessScore > flatMetrics.sharpnessScore + 100f)
        assertEquals(0f, flatMetrics.sharpnessScore, 0.01f)
        assertTrue(glareMetrics.hasGlare)
        assertEquals(1f, glareMetrics.glareRatio, 0.01f)
        assertEquals(0f, glareMetrics.sharpnessScore, 0.01f)
    }

    @Test
    fun invertLumaRoiInvertsPixelValuesInsideCropRect() {
        val w = 4
        val h = 4
        val plane = ByteArray(w * h) { i -> (i * 10).toByte() }
        val argb = CameraFramePreprocessor.invertLumaRoiToGrayscaleArgb(
            yPlane = plane,
            width = w,
            height = h,
            cropRect = CropRect(left = 1, top = 1, right = 3, bottom = 3),
        )
        assertEquals(4, argb.size)
        // (x=1, y=1) -> idx=5 -> luma=50 -> inv=205
        val firstChannel = argb[0] and 0xFF
        assertEquals(205, firstChannel)
        // (x=2, y=2) -> idx=10 -> luma=100 -> inv=155
        val lastChannel = argb[3] and 0xFF
        assertEquals(155, lastChannel)
    }

    @Test
    fun preprocessDotMatrixExpiryStripConnectsBrokenDots() {
        val w = 32
        val h = 16
        val strip = IntArray(w * h) { 230 }
        // Place two dark CIJ dots separated by a 1-pixel gap horizontally
        strip[8 * w + 10] = 20
        strip[8 * w + 12] = 20

        val out = CameraFramePreprocessor.preprocessDotMatrixExpiryStrip(strip, w, h)
        assertEquals(w * h, out.size)
        // 3x3 closing should connect the broken gap at x=11 as ink (0)
        assertEquals(0, out[8 * w + 10])
        assertEquals(0, out[8 * w + 11])
        assertEquals(0, out[8 * w + 12])
        // Far background should remain white (255)
        assertEquals(255, out[1 * w + 1])
    }

    @Test
    fun lmpcUspCrossVerificationExcludesFreeBonusWeight() {
        val bonusLines = listOf(
            "Surf Excel Easy Wash",
            "Net Wt 100g + 20g FREE",
            "MRP ₹20.00",
            "USP ₹0.20/g",
        )
        val bonusCheck = ProductOcrParser.parseUspCrossCheck(bonusLines, mrpPaise = 2_000L)
        assertNotNull(bonusCheck)
        assertTrue(bonusCheck!!.bonusWeightExcluded)
        assertEquals(100.0, bonusCheck.baseQty, 0.001)
        assertTrue(bonusCheck.isVerified)

        val parsed = ProductOcrParser.parse(bonusLines)
        assertTrue((parsed.fieldConfidence["mrp"] ?: 0f) >= 0.98f)
        assertTrue((parsed.fieldConfidence["packVariant"] ?: 0f) >= 0.97f)
    }

    @Test
    fun classifyPackSideDistinguishesFrontHeadlineFromBackLmpcPanel() {
        val frontLines = listOf(
            OcrLineBox("Parle-G", heightPx = 110),
            OcrLineBox("Gold Biscuits", heightPx = 38),
            OcrLineBox("Original", heightPx = 32),
        )
        val frontScore = ProductOcrParser.classifyPackSide(hasBarcode = false, lines = frontLines)
        assertEquals(PackSide.FRONT, frontScore.side)
        assertTrue(frontScore.delta > 0)

        val backLines = listOf(
            OcrLineBox("MRP ₹10.00", heightPx = 22),
            OcrLineBox("Net Wt 100 g", heightPx = 20),
            OcrLineBox("Mfd 10/2026", heightPx = 20),
            OcrLineBox("Best Before 6 months", heightPx = 20),
            OcrLineBox("FSSAI Lic No 10012022000189", heightPx = 20),
            OcrLineBox("Customer Care: 1800-123-4567", heightPx = 20),
            OcrLineBox("Ingredients: Wheat flour", heightPx = 18),
            OcrLineBox("Marketed by Parle Products", heightPx = 18),
        )
        val backScore = ProductOcrParser.classifyPackSide(hasBarcode = true, lines = backLines)
        assertEquals(PackSide.BACK, backScore.side)
        assertTrue(backScore.backScore >= 14)
    }

    @Test
    fun fuseWeightedTokensUsesSharpnessAndConfidenceFallback() {
        val fused = ProductOcrParser.fuseWeightedTokens(
            listOf(
                WeightedFrameTokens(text = "Amul Go1d Milk", sharpness = 10f, confidence = 0f),
                WeightedFrameTokens(text = "Amul Gold Milk", sharpness = 90f, confidence = 0f),
                WeightedFrameTokens(text = "AmuI Gold M1lk", sharpness = 20f, confidence = 0.8f),
            )
        )
        assertEquals("Amul Gold Milk", fused)
    }

    private fun base64Url(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
}
