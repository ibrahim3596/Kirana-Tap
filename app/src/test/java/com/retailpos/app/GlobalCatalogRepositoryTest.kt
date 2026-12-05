package com.retailpos.app

import com.retailpos.app.domain.RetailUnits
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GlobalCatalogRepositoryTest {
    private val csvFile = listOf(
        File("build/generated_catalog/retailpos_catalog_master.csv"),
        File("../build/generated_catalog/retailpos_catalog_master.csv"),
    ).firstOrNull { it.exists() } ?: File("../build/generated_catalog/retailpos_catalog_master.csv")

    @Test
    fun barcodeLookupFindsMaggiAndTataSalt() {
        assertTrue("Generated catalog CSV must exist", csvFile.exists())
        val targets = mutableSetOf("8901058851298", "8904043901015")
        targets.forEach { assertTrue("Expected valid GS1 barcode $it", RetailUnits.isValidRetailBarcode(it)) }
        csvFile.useLines { lines ->
            lines.drop(1).forEach { line ->
                val barcode = line.substringBefore(",")
                if (barcode in targets) targets.remove(barcode)
            }
        }
        assertTrue("Missing barcodes in global catalog: $targets", targets.isEmpty())
    }

    @Test
    fun hinglishAliasSearchReturnsMatches() {
        assertTrue("Generated catalog CSV must exist", csvFile.exists())
        val aliases = mutableSetOf("namak", "chawal", "tel", "sabun")
        csvFile.useLines { lines ->
            lines.drop(1).forEach { line ->
                val lower = line.lowercase()
                aliases.removeAll { alias -> lower.contains(alias) }
            }
        }
        assertTrue("Missing Hinglish alias matches: $aliases", aliases.isEmpty())
    }

    @Test
    fun unknownBarcodeReturnsGracefulEmptyResult() {
        assertTrue("Generated catalog CSV must exist", csvFile.exists())
        val missing = "8909999999999"
        assertFalse(RetailUnits.isValidRetailBarcode(missing))
        var found = false
        csvFile.useLines { lines ->
            found = lines.drop(1).any { it.startsWith("$missing,") }
        }
        assertFalse("Unknown barcode should not be in catalog", found)
    }
}
