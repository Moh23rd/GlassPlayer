package dev.moh23rd.glassplayer.backup

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The passphrase protection for Segment 18 backups: the backup JSON is
 * encrypted with AES-256-GCM under a key derived from the passphrase with
 * PBKDF2-HMAC-SHA256 and a fresh random salt. Plain Kotlin and the standard
 * Java/Android crypto classes; no network code and nothing stored on the
 * phone.
 */
const val BACKUP_KDF_ITERATIONS = 120_000
const val BACKUP_MIN_KDF_ITERATIONS = 10_000
const val BACKUP_MAX_KDF_ITERATIONS = 1_000_000
const val BACKUP_SALT_BYTES = 16
const val BACKUP_IV_BYTES = 12
const val BACKUP_CIPHER_NAME = "AES-256-GCM"
const val BACKUP_KDF_NAME = "PBKDF2WithHmacSHA256"
private const val BACKUP_KEY_BITS = 256
private const val BACKUP_GCM_TAG_BITS = 128
private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

/** One encrypted payload as it is stored in a protected backup file (Base64 text). */
data class EncryptedPayload(
    val saltBase64: String,
    val ivBase64: String,
    val dataBase64: String,
    val iterations: Int = BACKUP_KDF_ITERATIONS,
)

/** Returns a clean copy of [payload] when its sizes, Base64 text and iteration count are usable; else null. */
fun sanitizeEncryptedPayload(payload: EncryptedPayload): EncryptedPayload? {
    if (payload.iterations !in BACKUP_MIN_KDF_ITERATIONS..BACKUP_MAX_KDF_ITERATIONS) return null
    val salt = decodeBase64(payload.saltBase64) ?: return null
    val iv = decodeBase64(payload.ivBase64) ?: return null
    val data = decodeBase64(payload.dataBase64) ?: return null
    if (salt.size != BACKUP_SALT_BYTES || iv.size != BACKUP_IV_BYTES) return null
    if (data.size <= BACKUP_GCM_TAG_BITS / 8) return null
    val encoder = Base64.getEncoder()
    return EncryptedPayload(
        saltBase64 = encoder.encodeToString(salt),
        ivBase64 = encoder.encodeToString(iv),
        dataBase64 = encoder.encodeToString(data),
        iterations = payload.iterations,
    )
}

/**
 * Encrypts [plainText] with [passphrase]. A fresh random salt and IV are used
 * every time, so the same backup never encrypts to the same bytes twice.
 */
fun encryptBackupPayload(
    plainText: String,
    passphrase: String,
    random: SecureRandom = SecureRandom(),
    iterations: Int = BACKUP_KDF_ITERATIONS,
): EncryptedPayload {
    require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
    require(iterations in BACKUP_MIN_KDF_ITERATIONS..BACKUP_MAX_KDF_ITERATIONS) { "Bad iteration count" }
    val salt = ByteArray(BACKUP_SALT_BYTES).also(random::nextBytes)
    val iv = ByteArray(BACKUP_IV_BYTES).also(random::nextBytes)
    val key = deriveKey(passphrase, salt, iterations)
    val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(BACKUP_GCM_TAG_BITS, iv))
    val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
    val encoder = Base64.getEncoder()
    return EncryptedPayload(
        saltBase64 = encoder.encodeToString(salt),
        ivBase64 = encoder.encodeToString(iv),
        dataBase64 = encoder.encodeToString(encrypted),
        iterations = iterations,
    )
}

/**
 * Decrypts [payload] with [passphrase]. A wrong passphrase and damaged data
 * both fail the GCM check and throw [GeneralSecurityException]; an unusable
 * envelope throws [IllegalArgumentException].
 */
fun decryptBackupPayload(payload: EncryptedPayload, passphrase: String): String {
    val clean = sanitizeEncryptedPayload(payload) ?: throw IllegalArgumentException("Invalid encrypted backup")
    if (passphrase.isEmpty()) throw GeneralSecurityException("Passphrase is empty")
    val salt = Base64.getDecoder().decode(clean.saltBase64)
    val iv = Base64.getDecoder().decode(clean.ivBase64)
    val data = Base64.getDecoder().decode(clean.dataBase64)
    val key = deriveKey(passphrase, salt, clean.iterations)
    val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(BACKUP_GCM_TAG_BITS, iv))
    val plain = cipher.doFinal(data)
    return String(plain, Charsets.UTF_8)
}

private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, BACKUP_KEY_BITS)
    try {
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    } finally {
        spec.clearPassword()
    }
}

private fun decodeBase64(text: String): ByteArray? = try {
    Base64.getDecoder().decode(text)
} catch (e: IllegalArgumentException) {
    null
}
