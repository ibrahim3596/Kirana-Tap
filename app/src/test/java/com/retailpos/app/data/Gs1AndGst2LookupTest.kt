package com.retailpos.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Gs1AndGst2LookupTest {

    private val gs1Lookup = Gs1PrefixLookup(
        entries = mapOf(
            "8901030" to Gs1PrefixEntry(brand = "Hindustan Unilever (HUL)", category = null, confidence = 0.99, count = 292),
            "8901030865" to Gs1PrefixEntry(brand = "Dove", category = "Personal Care", confidence = 0.95, count = 8),
            "8901725" to Gs1PrefixEntry(brand = "ITC", category = null, confidence = 0.99, count = 290),
            "8901063" to Gs1PrefixEntry(brand = "Britannia", category = null, confidence = 0.99, count = 362),
            "890149110" to Gs1PrefixEntry(brand = "Lay's", category = "Snacks, Chips & Namkeen", confidence = 0.94, count = 18),
        ),
    )

    private val gst2Lookup = Gst2MetadataLookup(
        metadata = Gst2Metadata(
            hsnSlabs = mapOf(
                "0401" to 0,
                "0407" to 0,
                "1905" to 5,
                "1806" to 18,
                "2202" to 40,
                "3402" to 18,
                "07" to 0,
                "24" to 40,
            ),
            looseZeroPctKeywords = listOf("loose", "unbranded", "khula", "fresh milk", "eggs", "salt"),
            keywordSlabs = mapOf(
                "aerated" to 40,
                "energy drink" to 40,
                "pan masala" to 40,
                "detergent" to 18,
                "chocolate" to 18,
                "biscuit" to 5,
                "noodles" to 5,
                "ghee" to 5,
                "salt" to 0,
                "fresh milk" to 0,
            ),
            synonyms = mapOf(
                "aata" to "atta",
                "cheeni" to "sugar",
                "namak" to "salt",
                "kandi pappu" to "toor dal",
                "doodh" to "milk",
                "chawal" to "rice",
                "sabun" to "soap",
                "biyyam" to "rice",
            ),
        ),
    )

    @Test
    fun gs1LookupPrefersLongestMatchingPrefix() {
        val specific = gs1Lookup.lookup("8901030865123")
        assertNotNull(specific)
        assertEquals("8901030865", specific?.prefix)
        assertEquals("Dove", specific?.brand)
        assertEquals("Personal Care", specific?.category)
        assertEquals(0.95, specific?.confidence ?: 0.0, 0.001)

        val fallback = gs1Lookup.lookup("8901030999111")
        assertNotNull(fallback)
        assertEquals("8901030", fallback?.prefix)
        assertEquals("Hindustan Unilever (HUL)", fallback?.brand)
        assertNull(fallback?.category)
    }

    @Test
    fun gs1LookupKeepsConglomerateCategoryNull() {
        val itc = gs1Lookup.lookup("8901725123456")
        assertNotNull(itc)
        assertEquals("ITC", itc?.brand)
        assertNull(itc?.category)

        val britannia = gs1Lookup.lookup("8901063012345")
        assertNotNull(britannia)
        assertEquals("Britannia", britannia?.brand)
        assertNull(britannia?.category)
    }

    @Test
    fun gs1LookupRejectsNonIndianAndInvalidBarcodes() {
        assertNull(gs1Lookup.lookup("4006381333931"))
        assertNull(gs1Lookup.lookup("89012"))
        assertNull(gs1Lookup.lookup("890ABC1234567"))
        assertNull(gs1Lookup.lookup(""))
    }

    @Test
    fun gst2SlabInferenceCoversAllFourSlabs() {
        assertEquals(0, gst2Lookup.inferGstSlabPct("Loose Atta 1kg"))
        assertEquals(0, gst2Lookup.inferGstSlabPct("Fresh Milk", hsnCode = "0401"))
        assertEquals(0, gst2Lookup.inferGstSlabPct("Eggs", hsnCode = "0407"))
        assertEquals(0, gst2Lookup.inferGstSlabPct("Iodized Salt"))

        assertEquals(5, gst2Lookup.inferGstSlabPct("Parle-G Biscuit", hsnCode = "1905"))
        assertEquals(5, gst2Lookup.inferGstSlabPct("Maggi Noodles"))
        assertEquals(5, gst2Lookup.inferGstSlabPct("Amul Ghee"))

        assertEquals(18, gst2Lookup.inferGstSlabPct("Dairy Milk Chocolate", hsnCode = "1806"))
        assertEquals(18, gst2Lookup.inferGstSlabPct("Surf Excel Detergent", hsnCode = "3402"))

        assertEquals(40, gst2Lookup.inferGstSlabPct("Aerated Soft Drink", hsnCode = "2202"))
        assertEquals(40, gst2Lookup.inferGstSlabPct("Energy Drink 250ml"))
        assertEquals(40, gst2Lookup.inferGstSlabPct("Pan Masala", hsnCode = "2403"))
    }

    @Test
    fun gst2ExpandHinglishAndRegionalTokens() {
        assertEquals(listOf("atta"), gst2Lookup.expandHinglishTokens("aata"))
        assertEquals(listOf("sugar", "milk"), gst2Lookup.expandHinglishTokens("cheeni doodh"))
        assertEquals(listOf("toor dal", "rice"), gst2Lookup.expandHinglishTokens("kandi pappu biyyam"))
        assertEquals(listOf("salt"), gst2Lookup.expandHinglishTokens("Namak!"))
        assertTrue(gst2Lookup.expandHinglishTokens("   ").isEmpty())
        assertEquals(listOf("biscuit", "200g"), gst2Lookup.expandHinglishTokens("biscuit 200g"))
    }

    @Test
    fun parsePackWeightGramsHandlesUnitsAndMultipacks() {
        assertEquals(1000.0, GlobalCatalogRepository.parsePackWeightGrams("1 kg") ?: -1.0, 0.01)
        assertEquals(500.0, GlobalCatalogRepository.parsePackWeightGrams("500g") ?: -1.0, 0.01)
        assertEquals(250.0, GlobalCatalogRepository.parsePackWeightGrams("250 ml") ?: -1.0, 0.01)
        assertEquals(1500.0, GlobalCatalogRepository.parsePackWeightGrams("1.5 L") ?: -1.0, 0.01)
        assertEquals(280.0, GlobalCatalogRepository.parsePackWeightGrams("4x70g") ?: -1.0, 0.01)
        assertNull(GlobalCatalogRepository.parsePackWeightGrams("free size"))
    }
}
