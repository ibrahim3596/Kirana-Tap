package com.retailpos.app.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class P0SyncAndIntegrityTest {

    @Test
    fun pushOrderRespectsForeignKeyTopologicalOrder() {
        val expected = listOf(
            "shops",
            "products",
            "product_barcodes",
            "customers",
            "sale_bills",
            "sale_bill_lines",
            "stock_movements",
            "customer_ledger_entries",
            "returns",
            "expenses",
        )
        assertEquals(expected, CloudSyncCoordinator.PUSH_ORDER)
    }

    @Test
    fun pullTablesUseServerSideTimestampCursors() {
        val pullMap = CloudSyncCoordinator.PULL_TABLES.toMap()
        assertEquals("updated_at_ms", pullMap["shops"])
        assertEquals("updated_at_ms", pullMap["products"])
        assertEquals("updated_at_ms", pullMap["product_barcodes"])
        assertEquals("updated_at_ms", pullMap["customers"])
        assertEquals("created_at_ms", pullMap["sale_bills"])
        assertEquals("created_at_ms", pullMap["sale_bill_lines"])
        assertEquals("created_at_ms", pullMap["stock_movements"])
        assertEquals("created_at_ms", pullMap["customer_ledger_entries"])
        assertEquals("created_at_ms", pullMap["returns"])
        assertEquals("created_at_ms", pullMap["expenses"])
        assertTrue(pullMap.size == 10)
    }
}
