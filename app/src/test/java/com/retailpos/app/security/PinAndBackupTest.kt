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

    @Test
    fun encryptRequiresSixCharsWhileDecryptKeepsFourCharCompatibility() {
        val snapshot = sampleSnapshot()
        try {
            BackupCryptoCodec.encrypt(snapshot, "12345")
            fail("Expected IllegalArgumentException for 5-char passphrase")
        } catch (ex: IllegalArgumentException) {
            assertEquals("Use a backup passphrase of at least 6 characters.", ex.message)
        }

        // Build a valid RPOS2 archive encrypted with a legacy 4-char passphrase
        val legacyPass = "1234"
        val salt = ByteArray(16) { it.toByte() }
        val iv = ByteArray(12) { (it + 1).toByte() }
        val header = java.io.ByteArrayOutputStream().apply {
            java.io.DataOutputStream(this).use { out ->
                out.write("RPOS2".toByteArray(Charsets.US_ASCII))
                out.writeInt(BackupCryptoCodec.SUPPORTED_SCHEMA_VERSION)
                out.write(salt)
                out.write(iv)
            }
        }.toByteArray()
        val keySpec = javax.crypto.spec.PBEKeySpec(legacyPass.toCharArray(), salt, BackupCryptoCodec.PBKDF2_ITERATIONS_V2, 256)
        val key = javax.crypto.spec.SecretKeySpec(
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded,
            "AES",
        )
        val payload = kotlinx.serialization.json.Json { encodeDefaults = true }
            .encodeToString(BackupSnapshot.serializer(), snapshot)
            .encodeToByteArray()
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        val legacyBytes = header + cipher.doFinal(payload)

        val restored = BackupCryptoCodec.decrypt(legacyBytes, legacyPass)
        assertEquals(snapshot, restored)
    }

    @Test
    fun backupValidationRejectsOrphanReferencesAndInvalidNumbers() {
        val base = sampleSnapshot()
        val invalidCases = listOf(
            "orphan bill customer" to base.copy(
                bills = listOf(base.bills.first().copy(customerId = "missing-cust"))
            ),
            "orphan cart line product" to base.copy(
                cartLines = listOf(BackupCartLine("missing-prod", 1.0, 1L))
            ),
            "orphan bill line product" to base.copy(
                billLines = listOf(base.billLines.first().copy(productId = "missing-prod"))
            ),
            "orphan movement product" to base.copy(
                movements = listOf(base.movements.first().copy(productId = "missing-prod"))
            ),
            "negative selling price" to base.copy(
                products = listOf(base.products.first().copy(sellingPricePaise = -100L))
            ),
            "negative stock" to base.copy(
                products = listOf(base.products.first().copy(stock = -1.0))
            ),
            "negative cart quantity" to base.copy(
                cartLines = listOf(BackupCartLine("p1", -2.0, 1L))
            ),
        )
        for ((label, badSnapshot) in invalidCases) {
            val bytes = BackupCryptoCodec.encrypt(badSnapshot, "valid-pass-123")
            try {
                BackupCryptoCodec.decrypt(bytes, "valid-pass-123")
                fail("Expected BackupFormatException for $label")
            } catch (_: BackupFormatException) {
            }
        }

        // Also ensure non-finite JSON values (NaN) cannot bypass decrypt validation
        val specialJson = kotlinx.serialization.json.Json {
            encodeDefaults = true
            allowSpecialFloatingPointValues = true
        }
        val nanSnapshot = base.copy(products = listOf(base.products.first().copy(stock = Double.NaN)))
        val salt = ByteArray(16) { it.toByte() }
        val iv = ByteArray(12) { (it + 2).toByte() }
        val pass = "valid-pass-123"
        val header = java.io.ByteArrayOutputStream().apply {
            java.io.DataOutputStream(this).use { out ->
                out.write("RPOS2".toByteArray(Charsets.US_ASCII))
                out.writeInt(BackupCryptoCodec.SUPPORTED_SCHEMA_VERSION)
                out.write(salt)
                out.write(iv)
            }
        }.toByteArray()
        val keySpec = javax.crypto.spec.PBEKeySpec(pass.toCharArray(), salt, BackupCryptoCodec.PBKDF2_ITERATIONS_V2, 256)
        val key = javax.crypto.spec.SecretKeySpec(
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded,
            "AES",
        )
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        val nanBytes = header + cipher.doFinal(specialJson.encodeToString(BackupSnapshot.serializer(), nanSnapshot).encodeToByteArray())
        try {
            BackupCryptoCodec.decrypt(nanBytes, pass)
            fail("Expected BackupFormatException for non-finite stock")
        } catch (_: BackupFormatException) {
        }
    }

    @Test
    fun decryptToleratesUnknownJsonFieldsAndRoundTripsShopUpiVpa() {
        val base = sampleSnapshot().copy(
            shopProfile = sampleSnapshot().shopProfile.copy(shopUpiVpa = "kirana@okaxis"),
        )
        val pass = "valid-pass-123"
        val encoded = BackupCryptoCodec.encrypt(base, pass)
        val roundTripped = BackupCryptoCodec.decrypt(encoded, pass)
        assertEquals("kirana@okaxis", roundTripped.shopProfile.shopUpiVpa)

        // Inject an unknown future JSON field and confirm decrypt succeeds with ignoreUnknownKeys = true.
        val rawJson = kotlinx.serialization.json.Json { encodeDefaults = true }
            .encodeToString(BackupSnapshot.serializer(), base)
        val withExtraField = rawJson.replaceFirst("{", "{\"futureField\":\"hello\",")
        val salt = ByteArray(16) { (it + 3).toByte() }
        val iv = ByteArray(12) { (it + 5).toByte() }
        val header = java.io.ByteArrayOutputStream().apply {
            java.io.DataOutputStream(this).use { out ->
                out.write("RPOS2".toByteArray(Charsets.US_ASCII))
                out.writeInt(BackupCryptoCodec.SUPPORTED_SCHEMA_VERSION)
                out.write(salt)
                out.write(iv)
            }
        }.toByteArray()
        val keySpec = javax.crypto.spec.PBEKeySpec(pass.toCharArray(), salt, BackupCryptoCodec.PBKDF2_ITERATIONS_V2, 256)
        val key = javax.crypto.spec.SecretKeySpec(
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(keySpec).encoded,
            "AES",
        )
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        val bytes = header + cipher.doFinal(withExtraField.encodeToByteArray())
        val decoded = BackupCryptoCodec.decrypt(bytes, pass)
        assertEquals("kirana@okaxis", decoded.shopProfile.shopUpiVpa)
    }

    @Test
    fun biometricAuthenticatorsMatchSdkLevel() {
        val api29 = BiometricUnlockHelper.allowedAuthenticatorsForSdk(29)
        assertEquals(
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            api29,
        )
        val api30 = BiometricUnlockHelper.allowedAuthenticatorsForSdk(30)
        assertEquals(
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            api30,
        )
    }
}
