package com.retailpos.app.cloud

import com.retailpos.app.database.CustomerEntity
import com.retailpos.app.database.CustomerLedgerEntryEntity
import com.retailpos.app.database.ExpenseEntity
import com.retailpos.app.database.ProductEntity
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.ReturnEntity
import com.retailpos.app.database.SaleBillEntity
import com.retailpos.app.database.SaleBillLineEntity
import com.retailpos.app.database.ShopProfileEntity
import com.retailpos.app.database.StockMovementEntity
import com.retailpos.app.database.SyncOutboxEntity
import com.retailpos.app.database.SyncStateEntity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class SyncOutboxWriter(
    private val db: RetailPosDatabase,
) {
    fun deviceId(): String = synchronized(DEVICE_ID_LOCK) {
        val syncDao = db.syncDao()
        syncDao.getState(STATE_DEVICE_ID) ?: UUID.randomUUID().toString().also { id ->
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

    fun enqueueShop(
        profile: ShopProfileEntity,
        updatedAtMs: Long = System.currentTimeMillis(),
        createdBy: String? = db.syncDao().getState(STATE_USER_ID)?.takeIf { it.isNotBlank() },
    ) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("id", shopId)
            put("name", profile.shopName)
            put("phone", profile.shopPhone)
            put("receipt_header", profile.receiptHeader)
            put("receipt_footer", profile.receiptFooter)
            if (!createdBy.isNullOrBlank()) {
                put("created_by", createdBy)
            }
            put("updated_at_ms", updatedAtMs)
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "sh_$shopId",
                entityType = "shops",
                entityId = shopId,
                operation = "UPSERT",
                payloadJson = payload,
                createdAtEpochMs = updatedAtMs,
            )
        )
    }

    fun enqueueProduct(product: ProductEntity, updatedAtMs: Long = System.currentTimeMillis()) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", product.id)
            put("name", product.name)
            put("brand", product.brand)
            put("variant", product.variant)
            put("category", product.category)
            put("selling_price_paise", product.sellingPricePaise)
            put("unit_cost_paise", product.unitCostPaise)
            put("cost_known", !product.pendingSetup)
            put("unit", product.unit)
            put("stock", product.stock)
            put("low_stock_at", product.lowStockAt)
            put("pending_setup", product.pendingSetup)
            put("sold_without_stock", product.stock < 0.0)
            put("archived", product.archived)
            put("sku", product.sku)
            put("mrp_paise", product.mrpPaise ?: 0L)
            put("is_loose", product.isLoose)
            put("barcode", product.barcode)
            put("updated_at_ms", updatedAtMs)
            put("device_id", deviceId())
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "pr_${product.id}",
                entityType = "products",
                entityId = product.id,
                operation = "UPSERT",
                payloadJson = payload,
                createdAtEpochMs = updatedAtMs,
            )
        )
        db.syncDao().putState(SyncStateEntity("lww_products_${product.id}", updatedAtMs.toString()))
        if (!product.archived && product.barcode.isNotBlank()) {
            enqueueProductBarcode(product.barcode, product.id, updatedAtMs)
        }
    }

    fun enqueueProductBarcode(
        barcode: String,
        productId: String,
        updatedAtMs: Long = System.currentTimeMillis(),
    ) {
        val shopId = linkedShopId() ?: return
        if (barcode.isBlank()) return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("barcode", barcode)
            put("product_id", productId)
            put("updated_at_ms", updatedAtMs)
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "pb_$barcode",
                entityType = "product_barcodes",
                entityId = barcode,
                operation = "UPSERT",
                payloadJson = payload,
                createdAtEpochMs = updatedAtMs,
            )
        )
    }

    fun enqueueProductBarcodeDelete(
        barcode: String,
        productId: String,
        updatedAtMs: Long = System.currentTimeMillis(),
    ) {
        val shopId = linkedShopId() ?: return
        if (barcode.isBlank()) return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("barcode", barcode)
            put("product_id", "")
            put("updated_at_ms", updatedAtMs)
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "pb_$barcode",
                entityType = "product_barcodes",
                entityId = barcode,
                operation = "DELETE",
                payloadJson = payload,
                createdAtEpochMs = updatedAtMs,
            )
        )
    }

    fun enqueueCustomer(customer: CustomerEntity, updatedAtMs: Long = System.currentTimeMillis()) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", customer.id)
            put("name", customer.name)
            put("phone", customer.phone)
            put("balance_paise", customer.balancePaise)
            put("last_activity", customer.lastActivity)
            put("updated_at_ms", updatedAtMs)
            put("device_id", deviceId())
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "cu_${customer.id}",
                entityType = "customers",
                entityId = customer.id,
                operation = "UPSERT",
                payloadJson = payload,
                createdAtEpochMs = updatedAtMs,
            )
        )
        db.syncDao().putState(SyncStateEntity("lww_customers_${customer.id}", updatedAtMs.toString()))
    }

    fun enqueueSaleBill(
        bill: SaleBillEntity,
        dateLabel: String = formatDateLabel(bill.createdAtEpochMs),
        timeLabel: String = formatTimeLabel(bill.createdAtEpochMs),
        updatedAtMs: Long = System.currentTimeMillis(),
    ) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", bill.id)
            put("number", bill.number)
            put("date_label", dateLabel)
            put("time_label", timeLabel)
            put("method", bill.method)
            put("customer_id", bill.customerId)
            put("discount_paise", bill.discountPaise)
            put("total_paise", bill.totalPaise)
            put("profit_paise", bill.profitPaise)
            put("is_credit_paid", bill.isCreditPaid)
            put("client_checkout_token", bill.clientCheckoutToken)
            put("created_at_ms", bill.createdAtEpochMs)
            put("updated_at_ms", updatedAtMs)
            put("device_id", deviceId())
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "sb_${bill.id}",
                entityType = "sale_bills",
                entityId = bill.id,
                operation = "INSERT",
                payloadJson = payload,
                createdAtEpochMs = updatedAtMs,
            )
        )
        db.syncDao().putState(SyncStateEntity("lww_sale_bills_${bill.id}", updatedAtMs.toString()))
    }

    fun enqueueSaleBillLine(
        line: SaleBillLineEntity,
        createdAtEpochMs: Long = System.currentTimeMillis(),
        updatedAtMs: Long = System.currentTimeMillis(),
    ) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("bill_id", line.billId)
            put("line_index", line.lineIndex)
            put("product_id", line.productId)
            put("name", line.nameSnapshot)
            put("quantity", line.quantity)
            put("unit", line.unitSnapshot)
            put("unit_price_paise", line.unitPricePaiseSnapshot)
            put("unit_cost_paise", line.unitCostPaiseSnapshot)
            put("cost_known", line.costKnown)
            put("created_at_ms", createdAtEpochMs)
            put("updated_at_ms", updatedAtMs)
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "sbl_${line.billId}_${line.lineIndex}",
                entityType = "sale_bill_lines",
                entityId = line.id,
                operation = "INSERT",
                payloadJson = payload,
                createdAtEpochMs = updatedAtMs,
            )
        )
    }

    fun enqueueReturn(
        ret: ReturnEntity,
        dateLabel: String = formatDateLabel(ret.createdAtEpochMs),
        timeLabel: String = formatTimeLabel(ret.createdAtEpochMs),
    ) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", ret.id)
            put("bill_id", ret.billId)
            put("bill_number", ret.billNumber)
            put("product_id", ret.productId)
            put("product_name", ret.productName)
            put("quantity", ret.quantity)
            put("unit", ret.unit)
            put("reason", ret.reason)
            put("refund_method", ret.refundMethod)
            put("date_label", dateLabel)
            put("time_label", timeLabel)
            put("refund_paise", ret.refundPaise)
            put("profit_reversal_paise", 0L)
            put("created_at_ms", ret.createdAtEpochMs)
            put("device_id", deviceId())
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "rt_${ret.id}",
                entityType = "returns",
                entityId = ret.id,
                operation = "INSERT",
                payloadJson = payload,
                createdAtEpochMs = ret.createdAtEpochMs,
            )
        )
    }

    fun enqueueExpense(
        expense: ExpenseEntity,
        dateLabel: String = formatDateLabel(expense.createdAtEpochMs),
    ) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", expense.id)
            put("title", expense.title)
            put("category", expense.category)
            put("amount_paise", expense.amountPaise)
            put("date_label", dateLabel)
            put("note", expense.paymentMethod)
            put("created_at_ms", expense.createdAtEpochMs)
            put("device_id", deviceId())
        }.toString()
        db.syncDao().enqueue(
            SyncOutboxEntity(
                id = "ex_${expense.id}",
                entityType = "expenses",
                entityId = expense.id,
                operation = "INSERT",
                payloadJson = payload,
                createdAtEpochMs = expense.createdAtEpochMs,
            )
        )
    }

    fun enqueueStockMovement(movement: StockMovementEntity, unitCostPaise: Long = 0L) {
        val shopId = linkedShopId() ?: return
        val payload = buildJsonObject {
            put("shop_id", shopId)
            put("id", movement.id)
            put("product_id", movement.productId)
            put("delta", movement.quantityDelta)
            put("unit_cost_paise", unitCostPaise)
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

    /**
     * Enqueues all existing local rows for an initial snapshot backfill when an offline shop
     * first links to Supabase.
     */
    fun enqueueInitialSnapshotBackfill() {
        if (linkedShopId() == null) return
        val now = System.currentTimeMillis()
        db.shopProfileDao().getProfile()?.let { enqueueShop(it, now) }
        val products = db.productDao().getAllProducts()
        val costByProductId = products.associate { it.id to it.unitCostPaise }
        products.forEach { enqueueProduct(it, now) }
        db.productDao().getAllBarcodes().forEach { enqueueProductBarcode(it.barcode, it.productId, now) }
        db.customerDao().getAllCustomers().forEach { enqueueCustomer(it, now) }
        db.saleDao().getAllSalesWithLines().forEach { swl ->
            enqueueSaleBill(swl.bill, updatedAtMs = swl.bill.createdAtEpochMs)
            swl.lines.forEach { enqueueSaleBillLine(it, swl.bill.createdAtEpochMs, updatedAtMs = swl.bill.createdAtEpochMs) }
        }
        db.productDao().getAllMovements().forEach { movement ->
            enqueueStockMovement(movement, costByProductId[movement.productId] ?: 0L)
        }
        db.customerDao().getAllLedgerEntries().forEach { enqueueLedgerEntry(it) }
        db.returnDao().getAllReturns().forEach { enqueueReturn(it) }
        db.expenseDao().getAllExpenses().forEach { enqueueExpense(it) }
    }

    private fun formatDateLabel(epochMs: Long): String =
        SimpleDateFormat("dd MMM", Locale.US).format(Date(epochMs))

    private fun formatTimeLabel(epochMs: Long): String =
        SimpleDateFormat("hh:mm a", Locale.US).format(Date(epochMs))

    companion object {
        private val DEVICE_ID_LOCK = Any()
        const val STATE_LINKED_SHOP_ID = "linked_shop_id"
        const val STATE_DEVICE_ID = "device_id"
        const val STATE_USER_ID = "signed_in_user_id"
    }
}
