package com.retailpos.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductOcrParserTest {
    @Test
    fun parsesIndianKiranaPackWithMrpWeightBrandAndBarcode() {
        val suggestion = ProductOcrParser.parse(
            rawLines = listOf(
                "Mfg Date 11/2026",
                "Parle-G Gold Biscuits",
                "Parle",
                "Net Wt 250 g",
                "MRP ₹30.00"
            ),
            detectedBarcode = "8901719110023"
        )
        assertEquals("Parle-G Gold Biscuits", suggestion.name)
        assertEquals("Parle", suggestion.brand)
        assertEquals("250 g", suggestion.packVariant)
        assertEquals("8901719110023", suggestion.barcode)
        assertEquals(3000L, suggestion.mrpPaise)
        assertFalse(suggestion.isLowConfidence)
    }

    @Test
    fun parsesPackWithoutBarcodeFromOcrText() {
        val suggestion = ProductOcrParser.parse(
            rawLines = listOf(
                "Tata Salt Vacuum Evaporated",
                "Tata",
                "1 kg",
                "Rs. 28"
            ),
            detectedBarcode = null
        )
        assertEquals("Tata Salt Vacuum Evaporated", suggestion.name)
        assertEquals("Tata", suggestion.brand)
        assertEquals("1 kg", suggestion.packVariant)
        assertEquals(2800L, suggestion.mrpPaise)
        assertFalse(suggestion.isLowConfidence)
    }

    @Test
    fun marksUnreadableTextAsLowConfidence() {
        val suggestion = ProductOcrParser.parse(
            rawLines = listOf("Best Before 6 months", "X"),
            detectedBarcode = null
        )
        assertEquals("Possible product name", suggestion.name)
        assertTrue(suggestion.isLowConfidence)
    }
}
