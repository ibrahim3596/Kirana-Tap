package com.retailpos.app.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductOcrParserTest {
    @Test
    fun parseExtractsBrandCategoryExpiryBatchAndMrp() {
        val suggestion = ProductOcrParser.parse(
            rawLines = listOf(
                "Amul Gold Full Cream Milk",
                "500 ml",
                "MRP Rs. 34.00",
                "EXP: 12/2026",
                "BATCH NO: AM9921"
            ),
            detectedBarcode = "8901262010016"
        )

        assertEquals("Amul", suggestion.brand)
        assertEquals("Dairy & Milk", suggestion.category)
        assertEquals("500 ml", suggestion.packVariant)
        assertEquals(3400L, suggestion.mrpPaise)
        assertEquals("12/2026", suggestion.expiryDate)
        assertEquals("AM9921", suggestion.batchNumber)
        assertEquals("8901262010016", suggestion.barcode)
        assertFalse(suggestion.isLowConfidence)
        assertTrue((suggestion.fieldConfidence["brand"] ?: 0f) >= 0.9f)
    }

    @Test
    fun mergeCombinesFrontAndBackFramesWithoutLosingHighConfidenceFields() {
        val front = ProductOcrParser.parse(
            rawLines = listOf("Britannia Good Day", "100 g"),
            detectedBarcode = null
        )
        val back = ProductOcrParser.parse(
            rawLines = listOf("MRP ₹20", "EXP 08/2027"),
            detectedBarcode = "8901063010017"
        )

        val merged = ProductOcrParser.merge(front, back)
        assertEquals("Britannia", merged.brand)
        assertEquals("100 g", merged.packVariant)
        assertEquals(2000L, merged.mrpPaise)
        assertEquals("08/2027", merged.expiryDate)
        assertEquals("8901063010017", merged.barcode)
    }
}
