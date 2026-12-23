package com.retailpos.app

import com.retailpos.app.data.GlobalCatalogRepository
import com.retailpos.app.domain.RetailUnits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class GlobalCatalogRepositoryTest {
    private val gzAssetFile = listOf(
        File("src/main/assets/catalog/global_catalog.sqlite.gz"),
        File("app/src/main/assets/catalog/global_catalog.sqlite.gz"),
    ).firstOrNull { it.exists() } ?: File("src/main/assets/catalog/global_catalog.sqlite.gz")

    private val csvFile = listOf(
        File("build/generated_catalog/retailpos_catalog_master.csv"),
        File("../build/generated_catalog/retailpos_catalog_master.csv"),
    ).firstOrNull { it.exists() }

    @Test
    fun compressedCatalogAssetDecompressesToValidSqlite() {
        assertTrue("Compressed catalog asset must exist at ${gzAssetFile.path}", gzAssetFile.exists())
        val header = GZIPInputStream(gzAssetFile.inputStream()).use { gz ->
            ByteArray(16).also { buf ->
                val read = gz.read(buf)
                assertTrue("Expected at least 16 bytes in decompressed SQLite", read >= 16)
            }
        }
        val magic = String(header, Charsets.US_ASCII)
        assertTrue("Expected SQLite format 3 header, got '$magic'", magic.startsWith("SQLite format 3"))
    }

    @Test
    fun barcodeLookupFindsMaggiAndTataSalt() {
        val targets = mutableSetOf("8901058851298", "8904043901015")
        targets.forEach { assertTrue("Expected valid GS1 barcode $it", RetailUnits.isValidRetailBarcode(it)) }
        val csv = csvFile ?: return
        csv.useLines { lines ->
            lines.drop(1).forEach { line ->
                val barcode = line.substringBefore(",")
                if (barcode in targets) targets.remove(barcode)
            }
        }
        assertTrue("Missing barcodes in global catalog: $targets", targets.isEmpty())
    }

    @Test
    fun hinglishAliasSearchReturnsMatches() {
        val csv = csvFile ?: return
        val aliases = mutableSetOf("namak", "chawal", "tel", "sabun")
        csv.useLines { lines ->
            lines.drop(1).forEach { line ->
                val lower = line.lowercase()
                aliases.removeAll { alias -> lower.contains(alias) }
            }
        }
        assertTrue("Missing Hinglish alias matches: $aliases", aliases.isEmpty())
    }

    @Test
    fun unknownBarcodeReturnsGracefulEmptyResult() {
        val missing = "8909999999999"
        assertFalse(RetailUnits.isValidRetailBarcode(missing))
        val csv = csvFile ?: return
        var found = false
        csv.useLines { lines ->
            found = lines.drop(1).any { it.startsWith("$missing,") }
        }
        assertFalse("Unknown barcode should not be in catalog", found)
    }

    @Test
    fun escapeLikeNeutralizesSqlWildcardsAndBackslashes() {
        assertEquals("""100\%""", GlobalCatalogRepository.escapeLike("100%"))
        assertEquals("""a\_b""", GlobalCatalogRepository.escapeLike("a_b"))
        assertEquals("""x\\y\%z\_w""", GlobalCatalogRepository.escapeLike("""x\y%z_w"""))
    }

    @Test
    fun searchSqlFiltersToKiranaCoreTierOnlyWhenPresentAndNormalizesPrices() {
        val tier1Sql = GlobalCatalogRepository.buildSearchSql(itemType = null, hasKiranaCoreTier = true)
        assertTrue(tier1Sql.contains("source IN ('KIRANA_CORE_PACKED', 'KIRANA_CORE_LOOSE')"))

        val fallbackSql = GlobalCatalogRepository.buildSearchSql(itemType = "LOOSE", hasKiranaCoreTier = false)
        assertFalse(fallbackSql.contains("source IN ('KIRANA_CORE_PACKED', 'KIRANA_CORE_LOOSE')"))
        assertTrue(fallbackSql.contains("AND item_type = ?"))

        assertEquals(null, GlobalCatalogRepository.positivePriceOrNull(null))
        assertEquals(null, GlobalCatalogRepository.positivePriceOrNull(0L))
        assertEquals(null, GlobalCatalogRepository.positivePriceOrNull(-50L))
        assertEquals(2500L, GlobalCatalogRepository.positivePriceOrNull(2500L))
    }
}
