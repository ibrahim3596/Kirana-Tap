package com.retailpos.app.cloud

import com.retailpos.app.database.CustomerLedgerEntryEntity
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.StockMovementEntity
import com.retailpos.app.database.SyncOutboxEntity
import com.retailpos.app.database.SyncStateEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

class SyncOutboxWriter(
    private val db: RetailPosDatabase,
) {
    fun deviceId(): String {
        val syncDao = db.syncDao()
        return syncDao.getState(STATE_DEVICE_ID) ?: UUID.randomUUID().toString().also { id ->
            syncDao.putState(SyncStateEntity(STATE_DEVICE_ID, id))
        }
    }

    fun linkedShopId(): String? = db.syncDao().getState(STATE_LINKED_SHOP_ID)?.takeIf { it.isNotBlank() }

    fun setLinkedShopId(shopId: String?) {
        if (shopId.isNullOrBlank()) {
            db.syncDao().clearState(STATE_LINKED_SHOP_ID)
        } else {
            db.syncDao().putState(SyncStateEntity(STATE_LINKED_SHOP_ID, shopId))
        }
    }

    fun enqueueStockMovement(movement: StockMovementEntity) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", movement.id)
            put("product_id", movement.productId)
            put("delta", movement.quantityDelta)
            put("unit_cost_paise", 0L)
            put("reason", movement.description)
            put("created_at_ms", movement.createdAtEpochMs)
            put("device_id", deviceId())
        }.toString()

        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "sm_${movement.id}",
                entityType = "stock_movements",
                entityId = movement.id,
                operation = "INSERT",
                payloadJson = payload,
                createdAtEpochMs = movement.createdAtEpochMs,
            )
        )
    }

    fun enqueueLedgerEntry(entry: CustomerLedgerEntryEntity) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", entry.id)
            put("customer_id", entry.customerId)
            put("delta_paise", entry.amountPaise)
            put("kind", entry.kind)
            put("ref_id", entry.billNumber)
            put("note", entry.title)
            put("created_at_ms", entry.createdAtEpochMs)
            put("device_id", deviceId())
        }.toString()

        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "cl_${entry.id}",
                entityType = "customer_ledger_entries",
                entityId = entry.id,
                operation = "INSERT",
                payloadJson = payload,
                createdAtEpochMs = entry.createdAtEpochMs,
            )
        )
    }

    companion object {
        const val STATE_LINKED_SHOP_ID = "linked_shop_id"
        const val STATE_DEVICE_ID = "device_id"
    }
}
