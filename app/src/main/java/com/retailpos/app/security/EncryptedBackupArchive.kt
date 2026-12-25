package com.retailpos.app.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupShopProfile(
    val shopName: String,
    val shopPhone: String,
    val receiptHeader: String,
    val receiptFooter: String,
    val setupComplete: Boolean,
    val ownerPhone: String,
    val pinConfigured: Boolean,
    val pinSaltBase64: String,
    val pinHashBase64: String,
    val appLockEnabled: Boolean,
    val tutorialSeen: Boolean,
    val selectedLanguage: String,
    val joiningCode: String? = null,
    val joinedShopCode: String? = null,
    val trialDaysRemaining: Int = 15,
    val nextBillSeq: Long = 1001L,
    val lastReceiptId: String? = null,
    val shopUpiVpa: String = ""
)

@Serializable
data class BackupProduct(
    val id: String,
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

@Serializable
data class BackupBarcodeAlias(
    val barcode: String,
    val productId: String
)

@Serializable
data class BackupMovement(
    val id: String,
    val productId: String,
    val productName: String,
    val description: String,
    val quantityDelta: Double,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Serializable
data class BackupCustomer(
    val id: String,
    val name: String,
    val phone: String,
    val balancePaise: Long,
    val lastActivity: String,
    val sortOrder: Long
)

@Serializable
data class BackupLedgerEntry(
    val id: String,
    val customerId: String,
    val kind: String,
    val title: String,
    val amountPaise: Long,
    val billNumber: String? = null,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Serializable
data class BackupBill(
    val id: String,
    val clientCheckoutToken: String,
    val number: String,
    val method: String,
    val customerId: String? = null,
    val totalPaise: Long,
    val profitPaise: Long,
    val discountPaise: Long,
    val isCreditPaid: Boolean,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Serializable
data class BackupBillLine(
    val id: String,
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

@Serializable
data class BackupReturn(
    val id: String,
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

@Serializable
data class BackupExpense(
    val id: String,
    val title: String,
    val category: String,
    val amountPaise: Long,
    val paymentMethod: String,
    val createdAtEpochMs: Long,
    val sortOrder: Long
)

@Serializable
data class BackupCartLine(
    val productId: String,
    val quantity: Double,
    val lineOrder: Long
)

@Serializable
data class BackupSnapshot(
    val schemaVersion: Int,
    val exportedAtEpochMs: Long,
    val shopProfile: BackupShopProfile,
    val products: List<BackupProduct>,
    val barcodes: List<BackupBarcodeAlias>,
    val movements: List<BackupMovement>,
    val customers: List<BackupCustomer>,
    val ledgerEntries: List<BackupLedgerEntry>,
    val bills: List<BackupBill>,
    val billLines: List<BackupBillLine>,
    val returns: List<BackupReturn>,
    val expenses: List<BackupExpense>,
    val cartLines: List<BackupCartLine>,
    val cartDiscountPaise: Long = 0L
)

class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

object BackupCryptoCodec {
    private val magic = byteArrayOf('R'.code.toByte(), 'P'.code.toByte(), 'O'.code.toByte(), 'S'.code.toByte(), '1'.code.toByte())
    private val magicV2 = byteArrayOf('R'.code.toByte(), 'P'.code.toByte(), 'O'.code.toByte(), 'S'.code.toByte(), '2'.code.toByte())
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val PBKDF2_ITERATIONS_LEGACY = 15_000
    const val PBKDF2_ITERATIONS_V2 = 120_000

    @Volatile
    internal var testIterationsOverride: Int? = null
    private const val AES_KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    const val SUPPORTED_SCHEMA_VERSION = 2
    const val MAX_BACKUP_BYTES = 32 * 1024 * 1024
    const val MIN_ENCRYPT_PASSPHRASE_LENGTH = 6

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val random = SecureRandom()

    fun encrypt(snapshot: BackupSnapshot, passphrase: String): ByteArray {
        require(passphrase.length >= MIN_ENCRYPT_PASSPHRASE_LENGTH) {
            "Use a backup passphrase of at least 6 characters."
        }
        require(snapshot.schemaVersion in 1..SUPPORTED_SCHEMA_VERSION) {
            "Unsupported backup schema version ${snapshot.schemaVersion}."
        }
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt, testIterationsOverride ?: PBKDF2_ITERATIONS_V2)
        val payloadBytes = json.encodeToString(BackupSnapshot.serializer(), snapshot).encodeToByteArray()
        val header = buildHeader(magicV2, snapshot.schemaVersion, salt, iv)
        require(header.size + payloadBytes.size + (GCM_TAG_BITS / 8) <= MAX_BACKUP_BYTES) {
            "Backup file is too large to export safely."
        }

        val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(payloadBytes)

        return ByteArray(header.size + ciphertext.size).apply {
            System.arraycopy(header, 0, this, 0, header.size)
            System.arraycopy(ciphertext, 0, this, header.size, ciphertext.size)
        }
    }

    fun decrypt(encryptedBytes: ByteArray, passphrase: String): BackupSnapshot {
        if (passphrase.length < 4) throw BackupFormatException("Enter the backup passphrase (at least 4 characters).")
        if (encryptedBytes.size > MAX_BACKUP_BYTES) {
            throw BackupFormatException("Backup file is too large to restore safely.")
        }
        val minSize = magic.size + Int.SIZE_BYTES + SALT_BYTES + IV_BYTES + (GCM_TAG_BITS / 8)
        if (encryptedBytes.size < minSize) {
            throw BackupFormatException("This file is not a valid KiranaTap encrypted backup.")
        }
        val input = DataInputStream(ByteArrayInputStream(encryptedBytes))
        val fileMagic = ByteArray(magic.size).also { input.readFully(it) }
        val iterations = when {
            fileMagic.contentEquals(magicV2) -> testIterationsOverride ?: PBKDF2_ITERATIONS_V2
            fileMagic.contentEquals(magic) -> PBKDF2_ITERATIONS_LEGACY
            else -> throw BackupFormatException("Unrecognized backup file format.")
        }
        val schemaVersion = input.readInt()
        if (schemaVersion <= 0 || schemaVersion > SUPPORTED_SCHEMA_VERSION) {
            throw BackupFormatException("Unsupported backup version v$schemaVersion. Update KiranaTap before restoring.")
        }
        val salt = ByteArray(SALT_BYTES).also { input.readFully(it) }
        val iv = ByteArray(IV_BYTES).also { input.readFully(it) }
        val headerSize = magic.size + Int.SIZE_BYTES + SALT_BYTES + IV_BYTES
        val header = encryptedBytes.copyOfRange(0, headerSize)
        val ciphertext = encryptedBytes.copyOfRange(headerSize, encryptedBytes.size)

        val key = deriveAesKey(passphrase, salt, iterations)
        val plainBytes = try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)
            cipher.doFinal(ciphertext)
        } catch (ex: GeneralSecurityException) {
            throw BackupFormatException("Incorrect passphrase or corrupted backup file.", ex)
        }

        val snapshot = try {
            json.decodeFromString(BackupSnapshot.serializer(), plainBytes.decodeToString())
        } catch (ex: Exception) {
            throw BackupFormatException("Backup payload failed structural validation.", ex)
        }

        validateReferentialIntegrity(snapshot, schemaVersion)
        return snapshot
    }

    private fun validateReferentialIntegrity(snapshot: BackupSnapshot, headerVersion: Int) {
        if (snapshot.schemaVersion != headerVersion) {
            throw BackupFormatException("Backup version header mismatch.")
        }
        val productIds = snapshot.products.mapTo(HashSet()) { it.id }
        val customerIds = snapshot.customers.mapTo(HashSet()) { it.id }
        val billIds = snapshot.bills.mapTo(HashSet()) { it.id }
        if (snapshot.products.any {
                !it.stock.isFinite() || (!it.isLoose && it.stock < 0.0) ||
                    it.sellingPricePaise < 0L || it.unitCostPaise < 0L ||
                    (it.mrpPaise != null && it.mrpPaise < 0L)
            }
        ) {
            throw BackupFormatException("Backup contains invalid negative or non-finite product values.")
        }
        if (snapshot.bills.any { it.discountPaise < 0L }) {
            throw BackupFormatException("Backup bills contain negative discounts.")
        }
        if (snapshot.expenses.any { it.amountPaise < 0L }) {
            throw BackupFormatException("Backup expenses contain negative amounts.")
        }
        if (snapshot.cartDiscountPaise < 0L) {
            throw BackupFormatException("Backup cart discount cannot be negative.")
        }
        if (snapshot.barcodes.any { it.productId !in productIds }) {
            throw BackupFormatException("Backup barcode index references missing products.")
        }
        if (snapshot.movements.any { it.productId !in productIds }) {
            throw BackupFormatException("Backup stock movements reference missing products.")
        }
        if (snapshot.ledgerEntries.any { it.customerId !in customerIds }) {
            throw BackupFormatException("Backup customer ledger references missing customers.")
        }
        if (snapshot.bills.any { it.customerId != null && it.customerId !in customerIds }) {
            throw BackupFormatException("Backup bills reference missing customers.")
        }
        if (snapshot.billLines.any { it.billId !in billIds }) {
            throw BackupFormatException("Backup bill lines reference missing bills.")
        }
        if (snapshot.billLines.any { it.productId.isNotBlank() && it.productId !in productIds }) {
            throw BackupFormatException("Backup bill lines reference missing products.")
        }
        if (snapshot.billLines.any { !it.quantity.isFinite() || it.quantity < 0.0 }) {
            throw BackupFormatException("Backup bill lines contain invalid quantities.")
        }
        if (snapshot.returns.any { it.billId !in billIds }) {
            throw BackupFormatException("Backup returns reference missing bills.")
        }
        if (snapshot.returns.any { it.productId.isNotBlank() && it.productId !in productIds }) {
            throw BackupFormatException("Backup returns reference missing products.")
        }
        if (snapshot.returns.any { !it.quantity.isFinite() || it.quantity < 0.0 }) {
            throw BackupFormatException("Backup returns contain invalid quantities.")
        }
        if (snapshot.cartLines.any { it.productId !in productIds }) {
            throw BackupFormatException("Backup cart lines reference missing products.")
        }
        if (snapshot.cartLines.any { !it.quantity.isFinite() || it.quantity < 0.0 }) {
            throw BackupFormatException("Backup cart lines contain invalid quantities.")
        }
    }

    private fun buildHeader(fileMagic: ByteArray, schemaVersion: Int, salt: ByteArray, iv: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(fileMagic.size + Int.SIZE_BYTES + SALT_BYTES + IV_BYTES)
        DataOutputStream(out).use { stream ->
            stream.write(fileMagic)
            stream.writeInt(schemaVersion)
            stream.write(salt)
            stream.write(iv)
        }
        return out.toByteArray()
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, AES_KEY_BITS)
        var encoded: ByteArray? = null
        return try {
            encoded = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            encoded?.fill(0)
            spec.clearPassword()
        }
    }
}
