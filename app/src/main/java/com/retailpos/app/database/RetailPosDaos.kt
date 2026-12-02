package com.retailpos.app.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

@Dao
interface ShopProfileDao {
    @Query("SELECT * FROM shop_profile WHERE id = 1")
    fun getProfile(): ShopProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(profile: ShopProfileEntity)

    @Query("DELETE FROM shop_profile")
    fun clearAll()
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY sortOrder DESC")
    fun getAllProducts(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id")
    fun getById(id: String): ProductEntity?

    @Query("SELECT * FROM product_barcodes")
    fun getAllBarcodes(): List<ProductBarcodeEntity>

    @Query("SELECT p.* FROM products p INNER JOIN product_barcodes pb ON p.id = pb.productId WHERE pb.barcode = :barcode AND p.archived = 0 LIMIT 1")
    fun findActiveByAliasBarcode(barcode: String): ProductEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM products")
    fun maxSortOrder(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllProducts(products: List<ProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertBarcode(alias: ProductBarcodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllBarcodes(aliases: List<ProductBarcodeEntity>)

    @Query("DELETE FROM product_barcodes WHERE productId = :productId")
    fun deleteBarcodesForProduct(productId: String)

    @Query("SELECT * FROM stock_movements ORDER BY sortOrder DESC")
    fun getAllMovements(): List<StockMovementEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM stock_movements")
    fun maxMovementSortOrder(): Long

    @Query("SELECT EXISTS(SELECT 1 FROM stock_movements WHERE id = :id)")
    fun hasMovement(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllMovements(movements: List<StockMovementEntity>)

    @Query("DELETE FROM stock_movements")
    fun clearAllMovements()

    @Query("DELETE FROM product_barcodes")
    fun clearAllBarcodes()

    @Query("DELETE FROM products")
    fun clearAllProducts()
}

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY sortOrder DESC")
    fun getAllCustomers(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id")
    fun getById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phone = :phone LIMIT 1")
    fun findByPhone(phone: String): CustomerEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM customers")
    fun maxSortOrder(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(customers: List<CustomerEntity>)

    @Query("SELECT * FROM customer_ledger_entries ORDER BY sortOrder DESC")
    fun getAllLedgerEntries(): List<CustomerLedgerEntryEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM customer_ledger_entries")
    fun maxLedgerSortOrder(): Long

    @Query("SELECT EXISTS(SELECT 1 FROM customer_ledger_entries WHERE id = :id)")
    fun hasLedgerEntry(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertLedgerEntry(entry: CustomerLedgerEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllLedgerEntries(entries: List<CustomerLedgerEntryEntity>)

    @Query("DELETE FROM customer_ledger_entries")
    fun clearAllLedgerEntries()

    @Query("DELETE FROM customers")
    fun clearAllCustomers()
}

@Dao
interface SaleDao {
    @Transaction
    @Query("SELECT * FROM sale_bills ORDER BY sortOrder DESC")
    fun getAllSalesWithLines(): List<SaleWithLines>

    @Transaction
    @Query("SELECT * FROM sale_bills WHERE clientCheckoutToken = :token LIMIT 1")
    fun findByCheckoutToken(token: String): SaleWithLines?

    @Transaction
    @Query("SELECT * FROM sale_bills WHERE id = :id LIMIT 1")
    fun findById(id: String): SaleWithLines?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM sale_bills")
    fun maxSortOrder(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertBill(bill: SaleBillEntity)

    @Update
    fun updateBill(bill: SaleBillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllBills(bills: List<SaleBillEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertLines(lines: List<SaleBillLineEntity>)

    @Update
    fun updateLine(line: SaleBillLineEntity)

    @Query("UPDATE sale_bills SET isCreditPaid = 1 WHERE customerId = :customerId AND method = 'Udhaar'")
    fun markCustomerCreditBillsPaid(customerId: String)

    @Query("UPDATE sale_bills SET isCreditPaid = 1 WHERE id = :billId")
    fun markBillPaid(billId: String)

    @Query("DELETE FROM sale_bill_lines")
    fun clearAllLines()

    @Query("DELETE FROM sale_bills")
    fun clearAllBills()
}

@Dao
interface ReturnDao {
    @Query("SELECT * FROM returns ORDER BY sortOrder DESC")
    fun getAllReturns(): List<ReturnEntity>

    @Query("SELECT COALESCE(SUM(quantity), 0.0) FROM returns WHERE billId = :billId AND productId = :productId")
    fun returnedQuantity(billId: String, productId: String): Double

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM returns")
    fun maxSortOrder(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(entity: ReturnEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(entities: List<ReturnEntity>)

    @Query("DELETE FROM returns")
    fun clearAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY sortOrder DESC")
    fun getAllExpenses(): List<ExpenseEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM expenses")
    fun maxSortOrder(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insert(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(expenses: List<ExpenseEntity>)

    @Query("DELETE FROM expenses")
    fun clearAll()
}

@Dao
interface CartDao {
    @Query("SELECT * FROM active_cart_lines ORDER BY lineOrder ASC")
    fun getCartLines(): List<ActiveCartLineEntity>

    @Query("SELECT * FROM active_cart_meta WHERE id = 1")
    fun getCartMeta(): ActiveCartMetaEntity?

    @Query("SELECT COALESCE(MAX(lineOrder), 0) FROM active_cart_lines")
    fun maxLineOrder(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertLine(line: ActiveCartLineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllLines(lines: List<ActiveCartLineEntity>)

    @Query("DELETE FROM active_cart_lines WHERE productId = :productId")
    fun deleteLine(productId: String)

    @Query("DELETE FROM active_cart_lines")
    fun clearLines()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertMeta(meta: ActiveCartMetaEntity)

    @Query("DELETE FROM active_cart_meta")
    fun clearMeta()
}
