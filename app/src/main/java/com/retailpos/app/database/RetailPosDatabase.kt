package com.retailpos.app.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ShopProfileEntity::class,
        ProductEntity::class,
        ProductBarcodeEntity::class,
        StockMovementEntity::class,
        CustomerEntity::class,
        CustomerLedgerEntryEntity::class,
        SaleBillEntity::class,
        SaleBillLineEntity::class,
        ReturnEntity::class,
        ExpenseEntity::class,
        ActiveCartLineEntity::class,
        ActiveCartMetaEntity::class
    ],
    version = RetailPosDatabase.CURRENT_SCHEMA_VERSION,
    exportSchema = true
)
abstract class RetailPosDatabase : RoomDatabase() {
    abstract fun shopProfileDao(): ShopProfileDao
    abstract fun productDao(): ProductDao
    abstract fun customerDao(): CustomerDao
    abstract fun saleDao(): SaleDao
    abstract fun returnDao(): ReturnDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun cartDao(): CartDao

    companion object {
        const val DATABASE_NAME = "retailpos_v3.db"
        const val CURRENT_SCHEMA_VERSION = 1

        @Volatile
        private var instance: RetailPosDatabase? = null

        fun getInstance(context: Context): RetailPosDatabase =
            instance ?: synchronized(this) {
                instance ?: buildPersistent(context.applicationContext).also { instance = it }
            }

        /**
         * Persistent WAL-mode Room database. Synchronous store mutations execute inside
         * short atomic Room transactions to preserve UI-140 state guarantees across process restarts.
         */
        fun buildPersistent(context: Context, dbName: String = DATABASE_NAME): RetailPosDatabase =
            Room.databaseBuilder(context.applicationContext, RetailPosDatabase::class.java, dbName)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .allowMainThreadQueries()
                .build()

        fun buildInMemory(context: Context): RetailPosDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, RetailPosDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
