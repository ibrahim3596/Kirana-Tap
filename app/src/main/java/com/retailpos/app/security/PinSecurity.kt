package com.retailpos.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PinHashResult(
    val saltBase64: String,
    val hashBase64: String
)

object PinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val LEGACY_ITERATIONS = 10_000
    const val DEFAULT_ITERATIONS = 120_000
    private const val V2_PREFIX = "v2:"
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    @Volatile
    internal var testIterationsOverride: Int? = null

    fun isValidFourDigitPin(pin: String): Boolean =
        pin.length == 4 && pin.all { it in '0'..'9' }

    fun hashPin(pin: String, salt: ByteArray = generateSalt()): PinHashResult {
        require(isValidFourDigitPin(pin)) { "Owner PIN must be exactly 4 digits." }
        val hash = derive(pin, salt, testIterationsOverride ?: DEFAULT_ITERATIONS)
        return PinHashResult(
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            hashBase64 = V2_PREFIX + Base64.getEncoder().encodeToString(hash)
        )
    }

    fun verifyPin(candidatePin: String, saltBase64: String, hashBase64: String): Boolean {
        if (!isValidFourDigitPin(candidatePin) || saltBase64.isBlank() || hashBase64.isBlank()) return false
        return try {
            val isV2 = hashBase64.startsWith(V2_PREFIX)
            val rawHash = if (isV2) hashBase64.removePrefix(V2_PREFIX) else hashBase64
            val iterations = if (isV2) (testIterationsOverride ?: DEFAULT_ITERATIONS) else LEGACY_ITERATIONS
            val salt = Base64.getDecoder().decode(saltBase64)
            val expected = Base64.getDecoder().decode(rawHash)
            val actual = derive(candidatePin, salt, iterations)
            MessageDigest.isEqual(actual, expected)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
