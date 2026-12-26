package com.retailpos.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HinglishVoiceEngineTest {

    private val sampleCatalog = listOf(
        VoiceSkuCandidate("sku-parle-5", "Parle G", sellingPricePaise = 500L, unit = "pkt", salesCount30d = 120),
        VoiceSkuCandidate("sku-parle-10", "Parle G", sellingPricePaise = 1000L, unit = "pkt", salesCount30d = 80),
        VoiceSkuCandidate("sku-toor-dal", "Toor Dal", sellingPricePaise = 16000L, unit = "kg", isLoose = true, salesCount30d = 95),
        VoiceSkuCandidate("sku-tel", "Fortune Tel", sellingPricePaise = 14500L, unit = "L", isLoose = false, salesCount30d = 60),
        VoiceSkuCandidate("sku-surf", "Surf Excel", sellingPricePaise = 1000L, unit = "pkt", salesCount30d = 110),
        VoiceSkuCandidate("sku-5star", "5 Star", sellingPricePaise = 1000L, unit = "pc", salesCount30d = 75),
        VoiceSkuCandidate("sku-7up", "7 Up", sellingPricePaise = 2000L, unit = "bottle", salesCount30d = 50),
        VoiceSkuCandidate("sku-2020", "20-20 Biscuit", sellingPricePaise = 1000L, unit = "pkt", salesCount30d = 45),
        VoiceSkuCandidate("sku-hs", "Head and Shoulders", sellingPricePaise = 200L, unit = "pkt", salesCount30d = 70),
        VoiceSkuCandidate("sku-atta", "Aashirvaad Atta", sellingPricePaise = 25000L, unit = "kg", isLoose = false, salesCount30d = 85),
        VoiceSkuCandidate("sku-pav", "Pav", sellingPricePaise = 2500L, unit = "pkt", salesCount30d = 40),
        VoiceSkuCandidate("sku-maggi", "Maggi", sellingPricePaise = 1400L, unit = "pkt", salesCount30d = 150),
        VoiceSkuCandidate("sku-sugar", "Cheeni", sellingPricePaise = 4400L, unit = "kg", isLoose = true, salesCount30d = 130),
        VoiceSkuCandidate("sku-salt", "Tata Salt", sellingPricePaise = 2800L, unit = "pkt", salesCount30d = 100),
    )

    // --- 1. Indic Transliteration & Schwa Deletion ---

    @Test
    fun transliteratesDevanagariTeluguAndTamilWithSchwaDeletion() {
        assertEquals("aata", IndicTransliterator.transliterate("आटा"))
        assertEquals("namak", IndicTransliterator.transliterate("नमक"))
        assertEquals("cheeni", IndicTransliterator.transliterate("चीनी"))
        assertEquals("parle ji", IndicTransliterator.transliterate("पार्ले जी"))
        assertEquals("ankal chips", IndicTransliterator.transliterate("अंकल चिप्स"))
        assertEquals("biyyam", IndicTransliterator.transliterate("బియ్యం"))
        assertEquals("paalu", IndicTransliterator.transliterate("పాలు"))
        assertEquals("paal", IndicTransliterator.transliterate("பால்"))
    }

    @Test
    fun phoneticFoldPreservesVoicingSoDalDoesNotCollideWithTel() {
        val dal = IndicTransliterator.kiranaPhoneticFold("dal")
        val tel = IndicTransliterator.kiranaPhoneticFold("tel")
        assertNotEquals(dal, tel)
        assertEquals(
            IndicTransliterator.kiranaPhoneticFold("पार्ले जी"),
            IndicTransliterator.kiranaPhoneticFold("parle ji"),
        )
        assertEquals("sakar", IndicTransliterator.kiranaPhoneticFold("shakkar"))
        assertEquals("ata", IndicTransliterator.kiranaPhoneticFold("आटा"))
    }

    // --- 2. All 20 Adversarial Kirana Utterances ---

    @Test
    fun case01_protectedBrand_5Star() {
        val intent = HinglishVoiceParser.parse("2 5 Star dena") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals("5 star", intent.items[0].query)
        assertEquals(2.0, intent.items[0].quantity, 0.001)
    }

    @Test
    fun case02_protectedBrand_7Up() {
        val intent = HinglishVoiceParser.parse("ek bottle 7 Up") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals("7 up", intent.items[0].query)
        assertEquals(1.0, intent.items[0].quantity, 0.001)
        assertEquals("bottle", intent.items[0].unit)
    }

    @Test
    fun case03_protectedBrand_2020() {
        val intent = HinglishVoiceParser.parse("3 packet 20-20") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals("20-20", intent.items[0].query)
        assertEquals(3.0, intent.items[0].quantity, 0.001)
        assertEquals("pkt", intent.items[0].unit)
    }

    @Test
    fun case04_protectedBrand_HeadAndShoulders() {
        val intent = HinglishVoiceParser.parse("4 Head and Shoulders aur 1 Tata Salt") as VoiceIntent.AddToBill
        assertEquals(2, intent.items.size)
        assertEquals("head and shoulders", intent.items[0].query)
        assertEquals(4.0, intent.items[0].quantity, 0.001)
        assertEquals("tata salt", intent.items[1].query)
    }

    @Test
    fun case05_contextSensitive_paavKiloToorDal() {
        val intent = HinglishVoiceParser.parse("paav kilo toor dal") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals(0.25, intent.items[0].quantity, 0.001)
        assertEquals("kg", intent.items[0].unit)
        assertEquals("toor dal", intent.items[0].query)
    }

    @Test
    fun case06_contextSensitive_doPacketPav() {
        val intent = HinglishVoiceParser.parse("do packet pav") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals(2.0, intent.items[0].quantity, 0.001)
        assertEquals("pkt", intent.items[0].unit)
        assertEquals("pav", intent.items[0].query)
    }

    @Test
    fun case07_dhaiSauGram() {
        val intent = HinglishVoiceParser.parse("dhai sau gram jeera") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals(250.0, intent.items[0].quantity, 0.001)
        assertEquals("g", intent.items[0].unit)
        assertEquals("jeera", intent.items[0].query)
    }

    @Test
    fun case08_pauneDoKilo() {
        val intent = HinglishVoiceParser.parse("paune do kilo cheeni") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals(1.75, intent.items[0].quantity, 0.001)
        assertEquals("kg", intent.items[0].unit)
        assertEquals("cheeni", intent.items[0].query)
    }

    @Test
    fun case09_spendLoose_20RupayeKaToorDal() {
        val intent = HinglishVoiceParser.parse("20 rupaye ka toor dal") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals(SlotPrecedence.SPEND_LOOSE, intent.items[0].precedence)
        assertEquals(20.0, intent.items[0].spendAmountInr ?: 0.0, 0.001)
        assertEquals("toor dal", intent.items[0].query)
    }

    @Test
    fun case10_trailingPackCount_5WalaParleG4Packet() {
        val intent = HinglishVoiceParser.parse("5 wala parle g 4 packet") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals(5.0, intent.items[0].targetMrpInr ?: 0.0, 0.001)
        assertEquals(4.0, intent.items[0].quantity, 0.001)
        assertEquals("pkt", intent.items[0].unit)
        assertEquals("parle g", intent.items[0].query)
    }

    @Test
    fun case11_cartAdjust_attaHatao() {
        val intent = HinglishVoiceParser.parse("atta hatao") as VoiceIntent.CartAdjust
        assertEquals(1, intent.actions.size)
        assertEquals(CartAdjustType.REMOVE, intent.actions[0].type)
        assertEquals("atta", intent.actions[0].query)
    }

    @Test
    fun case12_stockIn_20PetiMaggiAaya110RupayeMein() {
        val intent = HinglishVoiceParser.parse("20 peti maggi aaya 110 rupaye mein") as VoiceIntent.StockIn
        assertEquals(1, intent.items.size)
        assertEquals(20.0, intent.items[0].quantity, 0.001)
        assertEquals("box", intent.items[0].unit)
        assertEquals("maggi", intent.items[0].query)
        assertEquals(110.0, intent.items[0].unitCostInr ?: 0.0, 0.001)
    }

    @Test
    fun case13_udhaarDebit_rameshKo250UdhaarLikho() {
        val intent = HinglishVoiceParser.parse("Ramesh ko 250 udhaar likho") as VoiceIntent.UdhaarDebit
        assertEquals("ramesh", intent.customerHint)
        assertEquals(250.0, intent.amountInr, 0.001)
    }

    @Test
    fun case14_udhaarCredit_sharmaJiNe500JamaKiye() {
        val intent = HinglishVoiceParser.parse("Sharma ji ne 500 jama kiye") as VoiceIntent.UdhaarCredit
        assertEquals("sharma ji", intent.customerHint)
        assertEquals(500.0, intent.amountInr, 0.001)
    }

    @Test
    fun case15_priceCheck_surfExcelKitneKaHai() {
        val intent = HinglishVoiceParser.parse("surf excel kitne ka hai") as VoiceIntent.PriceStockCheck
        assertEquals(CheckType.PRICE, intent.checkType)
        assertEquals("surf excel", intent.query)
    }

    @Test
    fun case16_stockCheck_maggiKitnaBacha() {
        val intent = HinglishVoiceParser.parse("maggi kitna bacha") as VoiceIntent.PriceStockCheck
        assertEquals(CheckType.STOCK, intent.checkType)
        assertEquals("maggi", intent.query)
    }

    @Test
    fun case17_teluguConjunction_mariyuAndNumbers() {
        val intent = HinglishVoiceParser.parse("rendu kilo cheeni mariyu okati packet namak") as VoiceIntent.AddToBill
        assertEquals(2, intent.items.size)
        assertEquals(2.0, intent.items[0].quantity, 0.001)
        assertEquals("kg", intent.items[0].unit)
        assertEquals(1.0, intent.items[1].quantity, 0.001)
        assertEquals("pkt", intent.items[1].unit)
    }

    @Test
    fun case18_saadheTeenDarjan() {
        val intent = HinglishVoiceParser.parse("saadhe teen darjan anda") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertEquals(42.0, intent.items[0].quantity, 0.001)
        assertEquals("pc", intent.items[0].unit)
        assertEquals("anda", intent.items[0].query)
    }

    @Test
    fun case19_slotStateBoundary_twoItemsNoConjunction() {
        val intent = HinglishVoiceParser.parse("do kilo cheeni ek kilo toor dal") as VoiceIntent.AddToBill
        assertEquals(2, intent.items.size)
        assertEquals("cheeni", intent.items[0].query)
        assertEquals(2.0, intent.items[0].quantity, 0.001)
        assertEquals("toor dal", intent.items[1].query)
        assertEquals(1.0, intent.items[1].quantity, 0.001)
    }

    @Test
    fun case20_devanagariFullUtterance() {
        val intent = HinglishVoiceParser.parse("दो किलो चीनी और एक पैकेट पार्ले जी") as VoiceIntent.AddToBill
        assertEquals(2, intent.items.size)
        assertEquals(2.0, intent.items[0].quantity, 0.001)
        assertEquals("kg", intent.items[0].unit)
        assertEquals("parle ji", intent.items[1].query)
    }

    // --- 3. VoiceSkuMatcher Tests ---

    @Test
    fun skuMatcher_nBestRankDecayFallback() {
        val res = VoiceSkuMatcher.matchNBest(
            hypotheses = listOf("xyzzy unknown", "magi"),
            confidenceScores = floatArrayOf(0.0f, 0.0f), // forces rank-decay fallback
            catalog = sampleCatalog,
        )
        assertNotNull(res.best)
        assertEquals("sku-maggi", res.best?.candidate?.id)
    }

    @Test
    fun skuMatcher_packMrpDisambiguatesSameBrandVariants() {
        val res = VoiceSkuMatcher.match(
            query = "parle g",
            catalog = sampleCatalog,
            targetMrpInr = 5.0,
        )
        assertEquals(MatchAction.AUTO_ADD, res.action)
        assertEquals("sku-parle-5", res.best?.candidate?.id)
    }

    @Test
    fun skuMatcher_dalDoesNotMatchTel() {
        val res = VoiceSkuMatcher.match(
            query = "toor dal",
            catalog = sampleCatalog,
        )
        assertEquals("sku-toor-dal", res.best?.candidate?.id)
        assertNotEquals("sku-tel", res.best?.candidate?.id)
    }

    @Test
    fun skuMatcher_learnedAliasOverridesMatch() {
        val repo = VoiceAliasRepository(storageFile = null)
        repo.recordAlias("biskut", "sku-parle-5", AliasTargetType.PRODUCT)
        val res = VoiceSkuMatcher.match(
            query = "biskut",
            catalog = sampleCatalog,
            learnedAliases = repo.allAliases(),
        )
        assertNotNull(res.best)
        assertEquals("sku-parle-5", res.best?.candidate?.id)
        assertTrue((res.best?.score ?: 0f) >= 0.50f)
    }

    // --- 4. Regression Tests: "chanadal" / Hindi "चना दाल" / Pack-Size & Zero-Sales Catalog ---

    @Test
    fun regression_hindiChanaDalPreservesDaalToken() {
        val intent = HinglishVoiceParser.parse("चना दाल") as VoiceIntent.AddToBill
        assertEquals(1, intent.items.size)
        assertTrue(
            "Expected transliterated query to retain daal/dal, got: ${intent.items[0].query}",
            intent.items[0].query.contains("daal") || intent.items[0].query.contains("dal"),
        )
    }

    @Test
    fun regression_chanadalSpacelessMatchesPackSuffixedAndBrandedSkuWithZeroSales() {
        val zeroSalesCatalog = listOf(
            VoiceSkuCandidate("sku-chana", "Chana Dal 1kg", sellingPricePaise = 9500L, unit = "kg", salesCount30d = 0),
            VoiceSkuCandidate("sku-toor", "Toor Dal 1kg", sellingPricePaise = 16000L, unit = "kg", salesCount30d = 0),
            VoiceSkuCandidate("sku-moong", "Moong Dal 1kg", sellingPricePaise = 12000L, unit = "kg", salesCount30d = 0),
        )
        val res = VoiceSkuMatcher.match(query = "chanadal", catalog = zeroSalesCatalog)
        assertEquals(MatchAction.AUTO_ADD, res.action)
        assertEquals("sku-chana", res.best?.candidate?.id)

        val hindiIntent = HinglishVoiceParser.parse("1 kilo चना दाल") as VoiceIntent.AddToBill
        assertEquals(1, hindiIntent.items.size)
        assertEquals(1.0, hindiIntent.items[0].quantity, 0.001)
        assertEquals("kg", hindiIntent.items[0].unit)
        val hindiRes = VoiceSkuMatcher.match(query = hindiIntent.items[0].query, catalog = zeroSalesCatalog)
        assertEquals(MatchAction.AUTO_ADD, hindiRes.action)
        assertEquals("sku-chana", hindiRes.best?.candidate?.id)
    }

    @Test
    fun regression_chanadalMatchesBrandedPackAndBengalGramSynonym() {
        val brandedCatalog = listOf(
            VoiceSkuCandidate("sku-tata-chana", "Tata Sampann Chana Dal 500g", sellingPricePaise = 7200L, unit = "pkt", salesCount30d = 0),
            VoiceSkuCandidate("sku-bengal", "Bengal Gram Dal 1kg", sellingPricePaise = 9800L, unit = "kg", salesCount30d = 0),
            VoiceSkuCandidate("sku-salt", "Tata Salt 1kg", sellingPricePaise = 2800L, unit = "pkt", salesCount30d = 0),
        )
        val res = VoiceSkuMatcher.match(query = "chanadal", catalog = brandedCatalog)
        assertNotEquals(MatchAction.UNMATCHED, res.action)
        assertTrue(res.candidates.any { it.candidate.id == "sku-tata-chana" })
        assertTrue(res.candidates.any { it.candidate.id == "sku-bengal" })
    }
}
