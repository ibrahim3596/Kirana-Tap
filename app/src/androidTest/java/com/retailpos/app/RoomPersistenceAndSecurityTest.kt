package com.retailpos.app

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.retailpos.app.data.RetailStoreMode
import com.retailpos.app.data.RetailStoreProvider
import com.retailpos.app.data.RoomRetailStore
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.security.BackupFormatException
import java.util.UUID
import java.util.regex.Pattern
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomPersistenceAndSecurityTest {
    companion object {
        private fun keepDeviceUnlockedAndAwake() {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            listOf(
                "settings put global anr_show_background 0",
                "settings put system screen_off_timeout 2147483647",
                "settings put global stay_on_while_plugged_in 7",
                "svc power stayon true",
                "locksettings set-disabled true",
                "input keyevent KEYCODE_WAKEUP",
                "wm dismiss-keyguard"
            ).forEach { cmd ->
                runCatching {
                    automation.executeShellCommand(cmd).use { descriptor ->
                        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                    }
                }
            }
        }

        @JvmStatic
        @BeforeClass
        fun configureDeviceForRoomTests() {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            keepDeviceUnlockedAndAwake()
            listOf(
                "am force-stop com.google.android.apps.wellbeing",
                "am force-stop com.google.android.as"
            ).forEach { cmd ->
                runCatching {
                    automation.executeShellCommand(cmd).use { descriptor ->
                        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
                    }
                }
            }
        }
    }

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RetailPosDatabase::class.java
    )

    private lateinit var appContext: Context
    private val tempDbNames = mutableListOf<String>()

    @Before
    fun setup() {
        appContext = InstrumentationRegistry.getInstrumentation().targetContext
        RetailStoreProvider.testOverrideMode = RetailStoreMode.PersistentRoom
        RetailPosDatabase.getInstance(appContext).clearAllTables()
        keepDeviceUnlockedAndAwake()
        dismissAnrDialogs()
    }

    @After
    fun tearDown() {
        RetailStoreProvider.testOverrideMode = null
        tempDbNames.forEach { dbName -> appContext.deleteDatabase(dbName) }
        tempDbNames.clear()
    }

    private fun openIsolatedDatabase(): Pair<String, RetailPosDatabase> {
        val dbName = "retailpos-test-${UUID.randomUUID()}.db"
        tempDbNames.add(dbName)
        return dbName to RetailPosDatabase.buildPersistent(appContext, dbName)
    }

    private fun dismissAnrDialogs() {
        try {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            if (device.findObject(By.textContains("isn't responding")) == null) return
            val isSystemUi = device.findObject(By.textContains("System UI")) != null
            val wait = device.findObject(By.text(Pattern.compile("wait", Pattern.CASE_INSENSITIVE)))
            val close = device.findObject(By.text(Pattern.compile("close app", Pattern.CASE_INSENSITIVE)))
            val target = if (isSystemUi && close != null) close else (wait ?: close)
            target?.click()
            if (isSystemUi) keepDeviceUnlockedAndAwake()
        } catch (_: Throwable) {
        }
    }

    @Test
    fun exportedSchemaVersion1CreatesValidRoomDatabase() {
        val dbName = "migration-schema-v1-${UUID.randomUUID()}.db"
        tempDbNames.add(dbName)
        migrationHelper.createDatabase(dbName, 1).close()
    }

    @Test
    fun freshRoomStoreStartsEmptyAndPersistsCartAcrossRestartWithIdempotentCheckout() {
        val (_, db) = openIsolatedDatabase()
        try {
            val store1 = RoomRetailStore(db)
            assertFalse(store1.setupComplete)
            assertFalse(store1.pinConfigured)
            assertTrue(store1.products.isEmpty())
            assertTrue(store1.bills.isEmpty())
            assertTrue(store1.customers.isEmpty())
            assertEquals(0L, store1.todaySalesPaise())

            assertTrue(store1.configureOwnerPin("9876543210", "1234"))
            store1.updateShopIdentity("Lakshmi Kirana", "9876543210")
            store1.tutorialSeen = true

            val soap = store1.saveProduct(
                id = null,
                name = "Lux Soap",
                brand = "Lux",
                barcode = "8901030701115",
                unit = "pc",
                sellingPricePaise = 4000L,
                unitCostPaise = 3200L,
                stock = 10.0,
                lowStockAt = 2.0,
                image = "🧼",
                sku = "LUX-1",
                mrpPaise = 4200L,
                variant = "100 g"
            )
            assertNotNull(soap)
            assertTrue(store1.addProductBarcodeAlias(soap!!.id, "8901030709999"))
            assertEquals(soap.id, store1.productByBarcode("8901030709999")?.id)

            assertTrue(store1.addToCart(soap.id))
            assertTrue(store1.setCartQuantity(soap.id, 3.0))
            assertTrue(store1.setBillDiscountPaise(500L))

            // Simulate process death by constructing a fresh RoomRetailStore against the same SQLite DB
            val restartedStore = RoomRetailStore(db)
            assertEquals("Lakshmi Kirana", restartedStore.shopName)
            assertTrue(restartedStore.setupComplete)
            assertEquals(1, restartedStore.cart.size)
            assertEquals(3.0, restartedStore.cart[0].quantity, 1e-6)
            assertEquals(500L, restartedStore.billDiscountPaise)
            assertEquals(11500L, restartedStore.cartTotalPaise())

            // Idempotent double-submit with identical checkout token creates exactly 1 bill & deducts stock once
            val firstBill = restartedStore.completeSaleIdempotently("Cash", null, "tok-retry-1")
            val retriedBill = restartedStore.completeSaleIdempotently("Cash", null, "tok-retry-1")
            assertNotNull(firstBill)
            assertEquals(firstBill!!.id, retriedBill!!.id)
            assertEquals("INV-1001", firstBill.number)
            assertEquals(1, restartedStore.bills.size)
            assertEquals(7.0, restartedStore.product(soap.id)!!.stock, 1e-6)
            assertTrue(restartedStore.cart.isEmpty())
            assertEquals(1900L, firstBill.profitPaise) // 3 * (4000 - 3200) - 500 discount
        } finally {
            db.close()
        }
    }

    @Test
    fun roomStoreReconcilesPendingBackfillMovingAverageUdhaarReturnsAndEncryptedBackupRollback() {
        val (_, sourceDb) = openIsolatedDatabase()
        val (_, targetDb) = openIsolatedDatabase()
        try {
            val fixedNow = 1_764_650_000_000L
            val store = RoomRetailStore(sourceDb, nowProvider = { fixedNow })
            assertTrue(store.configureOwnerPin("9876543210", "4321"))
            store.updateShopIdentity("Ramesh General", "9876543210")
            store.tutorialSeen = true

            // App Lock opt-in and lockout checks
            assertFalse(store.appLockEnabled)
            assertFalse(store.setAppLockEnabled(true, "0000"))
            assertTrue(store.setAppLockEnabled(true, "4321"))
            val lockedRestart = RoomRetailStore(sourceDb, nowProvider = { fixedNow })
            assertTrue(lockedRestart.isAppLocked)
            assertFalse(lockedRestart.verifyAppLockPin("1111"))
            assertTrue(lockedRestart.verifyAppLockPin("4321"))
            assertFalse(lockedRestart.isAppLocked)

            // Unknown barcode quick sale -> Pending item backfill recalculates profit snapshot
            val pending = lockedRestart.createPendingBarcodeProduct("Chips 20g", "8900000000011", 1000L)
            assertNotNull(pending)
            assertTrue(lockedRestart.addToCart(pending!!.id))
            val customer = lockedRestart.saveCustomer("Manoj Kumar", "9423401122")
            assertNotNull(customer)
            val creditBill = lockedRestart.completeDemoSale("Udhaar", customer!!.id)
            assertNotNull(creditBill)
            assertEquals(0, lockedRestart.knownCostCoveragePercent(listOf(creditBill!!)))
            assertEquals(1000L, lockedRestart.totalReceivablePaise())

            assertTrue(lockedRestart.completePendingProduct(pending.id, purchasePricePerPiecePaise = 700L, remainingStock = 5.0))
            assertTrue(lockedRestart.receiveStockBatch(pending.id, quantity = 5.0, totalPurchaseCostPaise = 4500L))

            val afterRestart = RoomRetailStore(sourceDb, nowProvider = { fixedNow })
            val backfilledBill = afterRestart.bill(creditBill.id)!!
            assertEquals(100, afterRestart.knownCostCoveragePercent(listOf(backfilledBill)))
            assertEquals(300L, backfilledBill.profitPaise)
            assertEquals(10.0, afterRestart.product(pending.id)!!.stock, 1e-6)
            assertEquals(800L, afterRestart.product(pending.id)!!.unitCostPaise) // (5*700 + 4500) / 10 = 800

            // Partial collection then credit return settles remaining Udhaar
            assertTrue(afterRestart.collectPayment(customer.id, 400L))
            assertEquals(600L, afterRestart.totalReceivablePaise())
            assertTrue(afterRestart.recordDemoReturn(backfilledBill.id, pending.id, 1.0, "Damaged pack", "Udhaar reduction"))
            assertEquals(0L, afterRestart.totalReceivablePaise())
            assertTrue(backfilledBill.id in afterRestart.paidCreditBillIds)
            assertEquals(11.0, afterRestart.product(pending.id)!!.stock, 1e-6)

            // Export encrypted .rpos backup
            val backupBytes = afterRestart.createEncryptedBackupBytes("shop-backup-99")
            assertTrue(backupBytes.isNotEmpty())

            // Corrupt backup & wrong passphrase must fail cleanly without altering targetDb
            val targetStore = RoomRetailStore(targetDb, nowProvider = { fixedNow })
            targetStore.updateShopIdentity("Existing Shop Must Survive", "9111122222")
            try {
                targetStore.restoreFromEncryptedBackupBytes(backupBytes, "wrong-passphrase")
                fail("Expected BackupFormatException for wrong passphrase")
            } catch (_: BackupFormatException) {
            }
            assertEquals("Existing Shop Must Survive", targetStore.shopName)

            val corrupted = backupBytes.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 0xFF).toByte() }
            try {
                targetStore.restoreFromEncryptedBackupBytes(corrupted, "shop-backup-99")
                fail("Expected BackupFormatException for corrupted bytes")
            } catch (_: BackupFormatException) {
            }
            assertEquals("Existing Shop Must Survive", targetStore.shopName)

            // Valid passphrase restores full state cleanly
            targetStore.restoreFromEncryptedBackupBytes(backupBytes, "shop-backup-99")
            val verifiedTarget = RoomRetailStore(targetDb, nowProvider = { fixedNow })
            assertEquals("Ramesh General", verifiedTarget.shopName)
            assertEquals(1, verifiedTarget.products.size)
            assertEquals(1, verifiedTarget.bills.size)
            assertEquals(1, verifiedTarget.returns.size)
            assertEquals(0L, verifiedTarget.totalReceivablePaise())
            assertEquals(11.0, verifiedTarget.product(pending.id)!!.stock, 1e-6)
        } finally {
            sourceDb.close()
            targetDb.close()
        }
    }

    @Test
    fun realMainActivityPersistsOnboardingCartAndReceiptAcrossActivityRestart() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeRule.waitForIdle()
            dismissAnrDialogs()
            composeRule.onNodeWithText("Welcome to RetailPOS").assertIsDisplayed()
            composeRule.onNodeWithText("Mobile number").performScrollTo().performTextInput("9876543210")
            composeRule.onNodeWithText("Create a 4-digit PIN").performScrollTo().performTextInput("1234")
            composeRule.onNodeWithText("Continue").performScrollTo().performClick()
            composeRule.onNodeWithText("Skip tutorial").performScrollTo().performClick()
            composeRule.onNodeWithText("Set up a shop").performScrollTo().performClick()
            composeRule.onNodeWithText("Shop name").performScrollTo().performTextReplacement("Room Kirana")
            composeRule.onNodeWithText("Save shop profile").performScrollTo().performClick()

            composeRule.onNodeWithText("Saved locally on this phone", substring = true).assertIsDisplayed()
            composeRule.onNodeWithTag("home-scroll").performScrollToNode(hasText("Stock Loose Items"))
            composeRule.onNodeWithText("Stock Loose Items").performClick()
            composeRule.onNodeWithText("Item name").performScrollTo().performTextInput("Sugar")
            composeRule.onNodeWithText("Total amount paid to distributor (₹)").performScrollTo().performTextInput("100")
            composeRule.onNodeWithText("Quantity purchased (kg)").performScrollTo().performTextInput("5")
            composeRule.onNodeWithText("Selling price per kg (₹)").performScrollTo().performTextInput("30")
            composeRule.onNodeWithText("Add loose item to stock").performScrollTo().performClick()

            composeRule.onNodeWithText("Bill").performClick()
            composeRule.onNodeWithTag("sell-scroll").performScrollToNode(hasText("Add"))
            composeRule.onAllNodesWithText("Add")[0].performClick()
            composeRule.onNodeWithText("Continue to payment ·", substring = true).assertIsDisplayed()
        }

        // Launch a brand-new MainActivity and verify saved shop, stock, and active cart survive (WL-028)
        keepDeviceUnlockedAndAwake()
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            dismissAnrDialogs()
            composeRule.onNodeWithText("Room Kirana").assertIsDisplayed()
            composeRule.onNodeWithText("Bill").performClick()
            composeRule.onNodeWithTag("sell-scroll").performScrollToNode(hasText("Sugar"))
            composeRule.onNodeWithText("Continue to payment ·", substring = true).performClick()
            composeRule.onNodeWithText("Complete demo sale").performScrollTo().performClick()
            composeRule.onNodeWithText("RECEIPT · INV-1001").assertIsDisplayed()
            composeRule.onNodeWithText("Saved locally in your offline shop ledger", substring = true).performScrollTo().assertIsDisplayed()
        }
    }
}
