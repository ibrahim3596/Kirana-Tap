package com.retailpos.app.data

import com.retailpos.app.cloud.SyncOutboxWriter
import com.retailpos.app.database.ActiveCartLineEntity
import com.retailpos.app.database.ActiveCartMetaEntity
import com.retailpos.app.database.CustomerEntity
import com.retailpos.app.database.CustomerLedgerEntryEntity
import com.retailpos.app.database.ExpenseEntity
import com.retailpos.app.database.ProductBarcodeEntity
import com.retailpos.app.database.ProductEntity
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.database.ReturnEntity
import com.retailpos.app.database.SaleBillEntity
import com.retailpos.app.database.SaleBillLineEntity
import com.retailpos.app.database.ShopProfileEntity
import com.retailpos.app.database.StockMovementEntity
import com.retailpos.app.database.SyncStateEntity
import com.retailpos.app.security.BackupBarcodeAlias
import com.retailpos.app.security.BackupBill
import com.retailpos.app.security.BackupBillLine
import com.retailpos.app.security.BackupCartLine
import com.retailpos.app.security.BackupCryptoCodec
import com.retailpos.app.security.BackupCustomer
import com.retailpos.app.security.BackupExpense
import com.retailpos.app.security.BackupLedgerEntry
import com.retailpos.app.security.BackupMovement
import com.retailpos.app.security.BackupProduct
import com.retailpos.app.security.BackupReturn
import com.retailpos.app.security.BackupShopProfile
import com.retailpos.app.security.BackupSnapshot

/**
 * Exports consistent database snapshots to passphrase-encrypted `.rpos` archives and restores
 * verified archives atomically inside a single Room transaction so invalid/corrupt files never
 * damage existing shop records.
 */
object RoomBackupManager {
    fun exportSnapshot(database: RetailPosDatabase, nowEpochMs: Long = System.currentTimeMillis()): BackupSnapshot {
        var result: BackupSnapshot? = null
        database.runInTransaction {
            val profile = database.shopProfileDao().getProfile() ?: ShopProfileEntity()
            val products = database.productDao().getAllProducts()
            val barcodes = database.productDao().getAllBarcodes()
            val movements = database.productDao().getAllMovements()
            val customers = database.customerDao().getAllCustomers()
            val ledger = database.customerDao().getAllLedgerEntries()
            val sales = database.saleDao().getAllSalesWithLines()
            val returns = database.returnDao().getAllReturns()
            val expenses = database.expenseDao().getAllExpenses()
            val cartLines = database.cartDao().getCartLines()
            val cartMeta = database.cartDao().getCartMeta() ?: ActiveCartMetaEntity()

            result = BackupSnapshot(
                schemaVersion = RetailPosDatabase.CURRENT_SCHEMA_VERSION,
                exportedAtEpochMs = nowEpochMs,
                shopProfile = BackupShopProfile(
                    shopName = profile.shopName,
                    shopPhone = profile.shopPhone,
                    receiptHeader = profile.receiptHeader,
                    receiptFooter = profile.receiptFooter,
                    setupComplete = profile.setupComplete,
                    ownerPhone = profile.ownerPhone,
                    pinConfigured = profile.pinConfigured,
                    pinSaltBase64 = profile.pinSaltBase64,
                    pinHashBase64 = profile.pinHashBase64,
                    appLockEnabled = profile.appLockEnabled,
                    tutorialSeen = profile.tutorialSeen,
                    selectedLanguage = profile.selectedLanguage,
                    joiningCode = profile.joiningCode,
                    joinedShopCode = profile.joinedShopCode,
                    trialDaysRemaining = profile.trialDaysRemaining,
                    nextBillSeq = profile.nextBillSeq,
                    lastReceiptId = profile.lastReceiptId,
                    shopUpiVpa = database.syncDao().getState("shop_upi_vpa").orEmpty()
                ),
                products = products.map {
                    BackupProduct(
                        id = it.id,
                        name = it.name,
                        brand = it.brand,
                        barcode = it.barcode,
                        unit = it.unit,
                        sellingPricePaise = it.sellingPricePaise,
                        unitCostPaise = it.unitCostPaise,
                        stock = it.stock,
                        lowStockAt = it.lowStockAt,
                        image = it.image,
                        category = it.category,
                        sku = it.sku,
                        mrpPaise = it.mrpPaise,
                        archived = it.archived,
                        pendingSetup = it.pendingSetup,
                        isLoose = it.isLoose,
                        variant = it.variant,
                        sortOrder = it.sortOrder
                    )
                },
                barcodes = barcodes.map { BackupBarcodeAlias(it.barcode, it.productId) },
                movements = movements.map {
                    BackupMovement(it.id, it.productId, it.productName, it.description, it.quantityDelta, it.createdAtEpochMs, it.sortOrder)
                },
                customers = customers.map {
                    BackupCustomer(it.id, it.name, it.phone, it.balancePaise, it.lastActivity, it.sortOrder)
                },
                ledgerEntries = ledger.map {
                    BackupLedgerEntry(it.id, it.customerId, it.kind, it.title, it.amountPaise, it.billNumber, it.createdAtEpochMs, it.sortOrder)
                },
                bills = sales.map {
                    BackupBill(
                        id = it.bill.id,
                        clientCheckoutToken = it.bill.clientCheckoutToken,
                        number = it.bill.number,
                        method = it.bill.method,
                        customerId = it.bill.customerId,
                        totalPaise = it.bill.totalPaise,
                        profitPaise = it.bill.profitPaise,
                        discountPaise = it.bill.discountPaise,
                        isCreditPaid = it.bill.isCreditPaid,
                        createdAtEpochMs = it.bill.createdAtEpochMs,
                        sortOrder = it.bill.sortOrder
                    )
                },
                billLines = sales.flatMap { sale ->
                    sale.lines.map { line ->
                        BackupBillLine(
                            id = line.id,
                            billId = line.billId,
                            productId = line.productId,
                            nameSnapshot = line.nameSnapshot,
                            quantity = line.quantity,
                            unitSnapshot = line.unitSnapshot,
                            unitPricePaiseSnapshot = line.unitPricePaiseSnapshot,
                            unitCostPaiseSnapshot = line.unitCostPaiseSnapshot,
                            costKnown = line.costKnown,
                            lineIndex = line.lineIndex
                        )
                    }
                },
                returns = returns.map {
                    BackupReturn(
                        id = it.id,
                        billId = it.billId,
                        billNumber = it.billNumber,
                        productId = it.productId,
                        productName = it.productName,
                        quantity = it.quantity,
                        unit = it.unit,
                        refundPaise = it.refundPaise,
                        reason = it.reason,
                        refundMethod = it.refundMethod,
                        createdAtEpochMs = it.createdAtEpochMs,
                        sortOrder = it.sortOrder
                    )
                },
                expenses = expenses.map {
                    BackupExpense(it.id, it.title, it.category, it.amountPaise, it.paymentMethod, it.createdAtEpochMs, it.sortOrder)
                },
                cartLines = cartLines.map { BackupCartLine(it.productId, it.quantity, it.lineOrder) },
                cartDiscountPaise = cartMeta.billDiscountPaise
            )
        }
        return checkNotNull(result) { "Snapshot export transaction produced null result." }
    }

    fun exportEncrypted(database: RetailPosDatabase, passphrase: String): ByteArray {
        val snapshot = exportSnapshot(database)
        return BackupCryptoCodec.encrypt(snapshot, passphrase)
    }

    fun restoreEncrypted(database: RetailPosDatabase, encryptedBytes: ByteArray, passphrase: String) {
        // Decrypt and validate all integrity/version checks strictly before starting any DB mutation.
        val snapshot = BackupCryptoCodec.decrypt(encryptedBytes, passphrase)
        restoreSnapshotAtomically(database, snapshot)
    }

    fun restoreSnapshotAtomically(database: RetailPosDatabase, snapshot: BackupSnapshot) {
        database.runInTransaction {
            val preservedUpiVpa = database.syncDao().getState("shop_upi_vpa")
            val preservedDeviceId = database.syncDao().getState(SyncOutboxWriter.STATE_DEVICE_ID)
            val preservedLinkedShopId = database.syncDao().getState(SyncOutboxWriter.STATE_LINKED_SHOP_ID)
            val preservedUserId = database.syncDao().getState(SyncOutboxWriter.STATE_USER_ID)

            database.cartDao().clearLines()
            database.cartDao().clearMeta()
            database.returnDao().clearAll()
            database.saleDao().clearAllLines()
            database.saleDao().clearAllBills()
            database.customerDao().clearAllLedgerEntries()
            database.customerDao().clearAllCustomers()
            database.expenseDao().clearAll()
            database.productDao().clearAllMovements()
            database.productDao().clearAllBarcodes()
            database.productDao().clearAllProducts()
            database.shopProfileDao().clearAll()
            database.syncDao().clearOutbox()
            database.syncDao().clearAllState()

            val restoredUpiVpa = snapshot.shopProfile.shopUpiVpa.takeIf { it.isNotBlank() } ?: preservedUpiVpa
            if (!restoredUpiVpa.isNullOrBlank()) {
                database.syncDao().putState(SyncStateEntity("shop_upi_vpa", restoredUpiVpa))
            }
            if (!preservedDeviceId.isNullOrBlank()) {
                database.syncDao().putState(SyncStateEntity(SyncOutboxWriter.STATE_DEVICE_ID, preservedDeviceId))
            }
            if (!preservedLinkedShopId.isNullOrBlank()) {
                database.syncDao().putState(SyncStateEntity(SyncOutboxWriter.STATE_LINKED_SHOP_ID, preservedLinkedShopId))
            }
            if (!preservedUserId.isNullOrBlank()) {
                database.syncDao().putState(SyncStateEntity(SyncOutboxWriter.STATE_USER_ID, preservedUserId))
            }

            val p = snapshot.shopProfile
            database.shopProfileDao().upsert(
                ShopProfileEntity(
                    id = 1,
                    shopName = p.shopName,
                    shopPhone = p.shopPhone,
                    receiptHeader = p.receiptHeader,
                    receiptFooter = p.receiptFooter,
                    setupComplete = p.setupComplete,
                    ownerPhone = p.ownerPhone,
                    pinConfigured = p.pinConfigured,
                    pinSaltBase64 = p.pinSaltBase64,
                    pinHashBase64 = p.pinHashBase64,
                    appLockEnabled = p.appLockEnabled,
                    tutorialSeen = p.tutorialSeen,
                    selectedLanguage = p.selectedLanguage,
                    joiningCode = p.joiningCode,
                    joinedShopCode = p.joinedShopCode,
                    trialDaysRemaining = p.trialDaysRemaining,
                    nextBillSeq = p.nextBillSeq,
                    lastReceiptId = p.lastReceiptId
                )
            )
            database.productDao().insertAllProducts(
                snapshot.products.map {
                    ProductEntity(
                        id = it.id,
                        name = it.name,
                        brand = it.brand,
                        barcode = it.barcode,
                        unit = it.unit,
                        sellingPricePaise = it.sellingPricePaise,
                        unitCostPaise = it.unitCostPaise,
                        stock = it.stock,
                        lowStockAt = it.lowStockAt,
                        image = it.image,
                        category = it.category,
                        sku = it.sku,
                        mrpPaise = it.mrpPaise,
                        archived = it.archived,
                        pendingSetup = it.pendingSetup,
                        isLoose = it.isLoose,
                        variant = it.variant,
                        sortOrder = it.sortOrder
                    )
                }
            )
            database.productDao().insertAllBarcodes(
                snapshot.barcodes.map { ProductBarcodeEntity(it.barcode, it.productId) }
            )
            database.productDao().insertAllMovements(
                snapshot.movements.map {
                    StockMovementEntity(it.id, it.productId, it.productName, it.description, it.quantityDelta, it.createdAtEpochMs, it.sortOrder)
                }
            )
            database.customerDao().insertAll(
                snapshot.customers.map {
                    CustomerEntity(it.id, it.name, it.phone, it.balancePaise, it.lastActivity, it.sortOrder)
                }
            )
            database.customerDao().insertAllLedgerEntries(
                snapshot.ledgerEntries.map {
                    CustomerLedgerEntryEntity(it.id, it.customerId, it.kind, it.title, it.amountPaise, it.billNumber, it.createdAtEpochMs, it.sortOrder)
                }
            )
            database.saleDao().insertAllBills(
                snapshot.bills.map {
                    SaleBillEntity(
                        id = it.id,
                        clientCheckoutToken = it.clientCheckoutToken,
                        number = it.number,
                        method = it.method,
                        customerId = it.customerId,
                        totalPaise = it.totalPaise,
                        profitPaise = it.profitPaise,
                        discountPaise = it.discountPaise,
                        isCreditPaid = it.isCreditPaid,
                        createdAtEpochMs = it.createdAtEpochMs,
                        sortOrder = it.sortOrder
                    )
                }
            )
            database.saleDao().insertLines(
                snapshot.billLines.map {
                    SaleBillLineEntity(
                        id = it.id,
                        billId = it.billId,
                        productId = it.productId,
                        nameSnapshot = it.nameSnapshot,
                        quantity = it.quantity,
                        unitSnapshot = it.unitSnapshot,
                        unitPricePaiseSnapshot = it.unitPricePaiseSnapshot,
                        unitCostPaiseSnapshot = it.unitCostPaiseSnapshot,
                        costKnown = it.costKnown,
                        lineIndex = it.lineIndex
                    )
                }
            )
            database.returnDao().insertAll(
                snapshot.returns.map {
                    ReturnEntity(
                        id = it.id,
                        billId = it.billId,
                        billNumber = it.billNumber,
                        productId = it.productId,
                        productName = it.productName,
                        quantity = it.quantity,
                        unit = it.unit,
                        refundPaise = it.refundPaise,
                        reason = it.reason,
                        refundMethod = it.refundMethod,
                        createdAtEpochMs = it.createdAtEpochMs,
                        sortOrder = it.sortOrder
                    )
                }
            )
            database.expenseDao().insertAll(
                snapshot.expenses.map {
                    ExpenseEntity(it.id, it.title, it.category, it.amountPaise, it.paymentMethod, it.createdAtEpochMs, it.sortOrder)
                }
            )
            database.cartDao().insertAllLines(
                snapshot.cartLines.map { ActiveCartLineEntity(it.productId, it.quantity, it.lineOrder) }
            )
            database.cartDao().upsertMeta(
                ActiveCartMetaEntity(
                    id = 1,
                    billDiscountPaise = snapshot.cartDiscountPaise,
                    pendingCheckoutToken = null,
                    sellNotice = null
                )
            )
        }
    }
}
