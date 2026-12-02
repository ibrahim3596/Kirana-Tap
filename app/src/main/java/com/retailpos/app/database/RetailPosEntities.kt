package com.retailpos.app.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "shop_profile")
data class ShopProfileEntity(
    @PrimaryKey val id: Int = 1,
    val shopName: String = "Your Shop",
    val shopPhone: String = "",
    val receiptHeader: String = "",
    val receiptFooter: String = "Thank you for shopping with us!",
    val setupComplete: Boolean = false,
    val ownerPhone: String = "",
    val pinConfigured: Boolean = false,
    val pinSaltBase64: String = "",
    val pinHashBase64: String = "",
    val appLockEnabled: Boolean = false,
    val tutorialSeen: Boolean = false,
    val selectedLanguage: String = "English",
    val joiningCode: String? = null,
    val joinedShopCode: String? = null,
    val trialDaysRemaining: Int = 15,
    val nextBillSeq: Long = 1001L,
    val lastReceiptId: String? = null
)

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["archived"]),
        Index(value = ["pendingSetup"]),
        Index(value = ["barcode"])
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val brand: String,
    val barcode: String,
    val unit: String,
    val sellingPricePaise: Long,
    val unitCostPaise: Long,
    val stock: Double,
    val lowStockAt: Double,
    val image: String,
    val category: String,
    val sku: String = "",
    val mrpPaise: Long? = null,
    val archived: Boolean = false,
    val pendingSetup: Boolean = false,
    val isLoose: Boolean = false,
    val variant: String = "",
    val sortOrder: Long = 0L
)

@Entity(
    tableName = "product_barcodes",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["productId"]), Index(value = ["barcode"], unique = true)]
)
data class ProductBarcodeEntity(
    @PrimaryKey val barcode: String,
    val productId: String
)

@Entity(
    tableName = "stock_movements",
    indices = [Index(value = ["productId"]), Index(value = ["createdAtEpochMs"])]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val productName: String,
    val description: String,
    val quantityDelta: Double,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Entity(
    tableName = "customers",
    indices = [Index(value = ["phone"], unique = true)]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val balancePaise: Long,
    val lastActivity: String,
    val sortOrder: Long
)

@Entity(
    tableName = "customer_ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["customerId"]), Index(value = ["createdAtEpochMs"])]
)
data class CustomerLedgerEntryEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val kind: String,
    val title: String,
    val amountPaise: Long,
    val billNumber: String?,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Entity(
    tableName = "sale_bills",
    indices = [
        Index(value = ["clientCheckoutToken"], unique = true),
        Index(value = ["customerId"]),
        Index(value = ["createdAtEpochMs"])
    ]
)
data class SaleBillEntity(
    @PrimaryKey val id: String,
    val clientCheckoutToken: String,
    val number: String,
    val method: String,
    val customerId: String?,
    val totalPaise: Long,
    val profitPaise: Long,
    val discountPaise: Long,
    val isCreditPaid: Boolean,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Entity(
    tableName = "sale_bill_lines",
    foreignKeys = [
        ForeignKey(
            entity = SaleBillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["billId"]), Index(value = ["productId"])]
)
data class SaleBillLineEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val productId: String,
    val nameSnapshot: String,
    val quantity: Double,
    val unitSnapshot: String,
    val unitPricePaiseSnapshot: Long,
    val unitCostPaiseSnapshot: Long,
    val costKnown: Boolean,
    val lineIndex: Int
)

data class SaleWithLines(
    @Embedded val bill: SaleBillEntity,
    @Relation(parentColumn = "id", entityColumn = "billId")
    val lines: List<SaleBillLineEntity>
)

@Entity(
    tableName = "returns",
    foreignKeys = [
        ForeignKey(
            entity = SaleBillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["billId"]), Index(value = ["productId"]), Index(value = ["createdAtEpochMs"])]
)
data class ReturnEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val billNumber: String,
    val productId: String,
    val productName: String,
    val quantity: Double,
    val unit: String,
    val refundPaise: Long,
    val reason: String,
    val refundMethod: String,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Entity(
    tableName = "expenses",
    indices = [Index(value = ["createdAtEpochMs"])]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val amountPaise: Long,
    val paymentMethod: String,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Entity(tableName = "active_cart_lines")
data class ActiveCartLineEntity(
    @PrimaryKey val productId: String,
    val quantity: Double,
    val lineOrder: Long
)

@Entity(tableName = "active_cart_meta")
data class ActiveCartMetaEntity(
    @PrimaryKey val id: Int = 1,
    val billDiscountPaise: Long = 0L,
    val pendingCheckoutToken: String? = null,
    val sellNotice: String? = null
)
