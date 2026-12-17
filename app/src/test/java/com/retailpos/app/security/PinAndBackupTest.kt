package com.retailpos.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PinAndBackupTest {
    private fun sampleSnapshot(schemaVersion: Int = BackupCryptoCodec.SUPPORTED_SCHEMA_VERSION): BackupSnapshot =
        BackupSnapshot(
            schemaVersion = schemaVersion,
            exportedAtEpochMs = 1_764_650_000_000L,
            shopProfile = BackupShopProfile(
                shopName = "Shanti Kirana",
                shopPhone = "9876543210",
                receiptHeader = "Open 7 AM - 10 PM",
                receiptFooter = "Visit again!",
                setupComplete = true,
                ownerPhone = "9876543210",
                pinConfigured = true,
                pinSaltBase64 = "salt",
                pinHashBase64 = "hash",
                appLockEnabled = true,
                tutorialSeen = true,
                selectedLanguage = "English",
                nextBillSeq = 1005L,
                lastReceiptId = "b1"
            ),
            products = listOf(
                BackupProduct("p1", "Maggi", "Maggi", "8901058001234", "pc", 1400, 1050, 10.0, 2.0, "🍜", "Packaged", sortOrder = 1L)
            ),
            barcodes = listOf(BackupBarcodeAlias("8901058001234", "p1")),
            movements = listOf(BackupMovement("m1", "p1", "Maggi", "Opening stock", 10.0, 1_764_650_000_000L, 1L)),
            customers = listOf(BackupCustomer("c1", "Manoj", "9423401122", 1400L, "Just now", 1L)),
            ledgerEntries = listOf(BackupLedgerEntry("ce1", "c1", "Credit", "INV-1001", 1400L, "INV-1001", 1_764_650_000_000L, 1L)),
            bills = listOf(BackupBill("b1", "tok-1", "INV-1001", "Udhaar", "c1", 1400L, 350L, 0L, false, 1_764_650_000_000L, 1L)),
            billLines = listOf(BackupBillLine("bl1", "b1", "p1", "Maggi", 1.0, "pc", 1400L, 1050L, true, 0)),
            returns = emptyList(),
            expenses = listOf(BackupExpense("e1", "Power", "Utilities", 50000L, "Cash", 1_764_650_000_000L, 1L)),
            cartLines = listOf(BackupCartLine("p1", 1.0, 1L)),
            cartDiscountPaise = 100L
        )

    @Test
    fun pinHasherUsesSaltedPbkdf2AndRejectsWrongPins() {
        assertEquals(120_000, PinHasher.DEFAULT_ITERATIONS)
        assertEquals(120_000, BackupCryptoCodec.PBKDF2_ITERATIONS_V2)
        assertEquals(null, PinHasher.testIterationsOverride)
        assertEquals(null, BackupCryptoCodec.testIterationsOverride)
        val first = PinHasher.hashPin("1234")
        val second = PinHasher.hashPin("1234")
        assertFalse(first.saltBase64 == second.saltBase64)
        assertFalse(first.hashBase64 == second.hashBase64)
        assertTrue(PinHasher.verifyPin("1234", first.saltBase64, first.hashBase64))
        assertFalse(PinHasher.verifyPin("9999", first.saltBase64, first.hashBase64))
        assertFalse(PinHasher.verifyPin("123", first.saltBase64, first.hashBase64))
    }

    @Test
    fun encryptedBackupRoundTripsAndRejectsWrongPassphraseTamperingAndBadSchema() {
        val snapshot = sampleSnapshot()
        val encrypted = BackupCryptoCodec.encrypt(snapshot, "kirana-secret-42")
        val restored = BackupCryptoCodec.decrypt(encrypted, "kirana-secret-42")
        assertEquals(snapshot, restored)

        // Wrong passphrase must fail AEAD verification
        try {
            BackupCryptoCodec.decrypt(encrypted, "wrong-passphrase")
            fail("Expected BackupFormatException for wrong passphrase")
        } catch (_: BackupFormatException) {
        }

        // Single bit flip in ciphertext must fail AEAD verification
        val tampered = encrypted.copyOf().apply {
            this[lastIndex] = (this[lastIndex].toInt() xor 0x01).toByte()
        }
        try {
            BackupCryptoCodec.decrypt(tampered, "kirana-secret-42")
            fail("Expected BackupFormatException for corrupted ciphertext")
        } catch (_: BackupFormatException) {
        }

        // Tampered header schema version (AAD authenticated) must fail cleanly
        val badHeader = encrypted.copyOf().apply {
            this[8] = 99
        }
        try {
            BackupCryptoCodec.decrypt(badHeader, "kirana-secret-42")
            fail("Expected BackupFormatException for future schema version")
        } catch (_: BackupFormatException) {
        }
    }
}
