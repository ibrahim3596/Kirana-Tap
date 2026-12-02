package com.retailpos.app.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        ActiveCartMetaEntity::class,
        SyncOutboxEntity::class,
        SyncStateEntity::class,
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
    abstract fun syncDao(): SyncDao

    companion object {
        const val DATABASE_NAME = "retailpos_v3.db"
        const val CURRENT_SCHEMA_VERSION = 2

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_outbox` (
                        `id` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `operation` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `attempts` INTEGER NOT NULL,
                        `lastError` TEXT,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_state` (
                        `key` TEXT NOT NULL,
                        `value` TEXT NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent()
                )
            }
        }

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
                .addMigrations(MIGRATION_1_2)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .allowMainThreadQueries()
                .build()

        fun buildInMemory(context: Context): RetailPosDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, RetailPosDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
