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

    @Test
    fun parseHandlesInclTaxesTwoLineMrpAndRejectsUnitRate() {
        val singleLine = ProductOcrParser.parse(
            rawLines = listOf("Santoor Sandal Soap", "MRP (Incl. of all taxes) ₹140.00", "₹0.28/g")
        )
        assertEquals("Santoor", singleLine.brand)
        assertEquals(14_000L, singleLine.mrpPaise)
        assertEquals(0.95f, singleLine.fieldConfidence["mrp"] ?: 0f, 0.001f)

        val twoLine = ProductOcrParser.parse(
            rawLines = listOf("Aachi Sambar Powder", "MRP (Incl. of all taxes)", "Rs. 45/-")
        )
        assertEquals("Aachi", twoLine.brand)
        assertEquals(4_500L, twoLine.mrpPaise)
        assertEquals(0.95f, twoLine.fieldConfidence["mrp"] ?: 0f, 0.001f)

        val onlyUnitRate = ProductOcrParser.parse(
            rawLines = listOf("MTR Masala", "₹0.28/g", "Rs. 1.5 per ml")
        )
        assertEquals("MTR", onlyUnitRate.brand)
        assertEquals(null, onlyUnitRate.mrpPaise)
    }

    @Test
    fun parsePrioritizesNetWtOverNutritionTableLines() {
        val parsed = ProductOcrParser.parse(
            rawLines = listOf(
                "Bournvita Health Drink",
                "Energy 390 kcal",
                "Sugar 15g",
                "Protein 7g",
                "Net Wt 100g",
                "₹ 20/-"
            )
        )
        assertEquals("Bournvita", parsed.brand)
        assertEquals("100 g", parsed.packVariant)
        assertEquals(2_000L, parsed.mrpPaise)
        assertEquals(0.75f, parsed.fieldConfidence["mrp"] ?: 0f, 0.001f)
    }

    @Test
    fun parseRejectsFalsePositiveRsWordsNetWtAfterMrpAndMultiUnitRates() {
        val falsePositiveWords = ProductOcrParser.parse(
            rawLines = listOf("LOW SUGARS 10", "SPECIAL OFFERS 50")
        )
        assertEquals(null, falsePositiveWords.mrpPaise)

        val netWtAfterMrp = ProductOcrParser.parse(
            rawLines = listOf("Tata Dal", "MRP", "Net Wt 500 g")
        )
        assertEquals("500 g", netWtAfterMrp.packVariant)
        assertEquals(null, netWtAfterMrp.mrpPaise)

        val multiUnitRate = ProductOcrParser.parse(
            rawLines = listOf("Cooking Oil", "₹0.50/100g", "Rs. 12 per 100 ml")
        )
        assertEquals(null, multiUnitRate.mrpPaise)
    }

    @Test
    fun parseRecognizesRegionalAndStationeryBrands() {
        assertEquals("Vijaya", ProductOcrParser.parse(listOf("Vijaya Toned Milk 500 ml")).brand)
        assertEquals("Bambino", ProductOcrParser.parse(listOf("Bambino Roasted Vermicelli 400 g")).brand)
        assertEquals("Classmate", ProductOcrParser.parse(listOf("Classmate Long Notebook 172 Pages")).brand)
    }

    @Test
    fun parseSkipsIndianFmcgPromoBadgesForProductTitle() {
        val parsed = ProductOcrParser.parse(
            rawLines = listOf(
                "NEW!",
                "100% VEG",
                "SAVE ₹5",
                "NO MAIDA",
                "Value Pack",
                "Maggi Oats Noodles",
                "Net Wt 73g",
                "MRP ₹25"
            )
        )
        assertEquals("Maggi Oats Noodles", parsed.name)
        assertEquals("Maggi", parsed.brand)
        assertEquals("73 g", parsed.packVariant)
        assertEquals(2_500L, parsed.mrpPaise)
    }
}
