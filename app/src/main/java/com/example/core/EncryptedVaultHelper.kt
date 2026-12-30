package com.example.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Local AES-256-GCM encryption backed by Android Keystore for RAVAN's vault,
 * plus passphrase-based encrypted export/restore (separate backup passphrase, NOT an app PIN).
 */
object EncryptedVaultHelper {
    private const val KEY_ALIAS = "ravan_local_vault_key_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_SIZE = 12
    private const val TAG_LENGTH_BITS = 128

    @Volatile
    private var testSecretKey: SecretKey? = null

    internal fun setKeyForUnitTests(key: SecretKey?) {
        testSecretKey = key
    }

    private fun getOrCreateKey(): SecretKey {
        testSecretKey?.let { return it }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    /**
     * Verifies that the AES-256-GCM Keystore vault key is readable and usable before unlocking.
     * Never regenerates or overwrites an existing key.
     */
    fun verifyVaultKeyAvailable(): Boolean {
        testSecretKey?.let { return true }
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, existing)
                true
            } else {
                // First run before any encrypted record exists: initialize key cleanly.
                getOrCreateKey()
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            "ENC1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            throw IllegalStateException("Vault encryption failed", e)
        }
    }

    /**
     * Strict decryption that reports an error when an encrypted payload is truncated,
     * corrupted, or cannot be decrypted with the current Keystore key.
     * Use this whenever callers modify, save back, or export data so unreadable
     * content is never silently replaced with placeholder text.
     */
    fun decryptStrict(payload: String): Result<String> {
        if (!payload.startsWith("ENC1:")) return Result.success(payload)
        return try {
            val raw = Base64.decode(payload.removePrefix("ENC1:"), Base64.NO_WRAP)
            if (raw.size <= IV_SIZE) {
                return Result.failure(IllegalStateException("Encrypted data is incomplete or corrupted."))
            }
            val iv = raw.copyOfRange(0, IV_SIZE)
            val cipherBytes = raw.copyOfRange(IV_SIZE, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            Result.success(String(cipher.doFinal(cipherBytes), Charsets.UTF_8))
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not decrypt saved data.", e))
        }
    }

    fun decrypt(payload: String): String =
        decryptStrict(payload).getOrDefault(UNAVAILABLE_PLACEHOLDER)

    const val UNAVAILABLE_PLACEHOLDER = "[Encrypted payload unavailable]"

    /**
     * Passphrase-protected AES-256-GCM backup encryption using PBKDF2WithHmacSHA256.
     */
    fun encryptBackup(plainJson: String, passphrase: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = deriveBackupKey(passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val pack = ByteArray(salt.size + iv.size + encrypted.size)
        System.arraycopy(salt, 0, pack, 0, salt.size)
        System.arraycopy(iv, 0, pack, salt.size, iv.size)
        System.arraycopy(encrypted, 0, pack, salt.size + iv.size, encrypted.size)
        return "RAVAN_BACKUP_V1:" + Base64.encodeToString(pack, Base64.NO_WRAP)
    }

    fun decryptBackup(bundle: String, passphrase: String): Result<String> = runCatching {
        require(passphrase.isNotBlank()) { "Backup passphrase is required." }
        require(bundle.startsWith("RAVAN_BACKUP_V1:")) { "Invalid backup format." }
        val raw = Base64.decode(bundle.removePrefix("RAVAN_BACKUP_V1:").trim(), Base64.NO_WRAP)
        require(raw.size > 16 + IV_SIZE) { "Corrupted backup bundle." }
        val salt = raw.copyOfRange(0, 16)
        val iv = raw.copyOfRange(16, 16 + IV_SIZE)
        val encrypted = raw.copyOfRange(16 + IV_SIZE, raw.size)
        val key = deriveBackupKey(passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    private fun deriveBackupKey(passphrase: String, salt: ByteArray): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val passChars = passphrase.toCharArray()
        val spec = PBEKeySpec(passChars, salt, 65536, 256)
        return try {
            SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
            passChars.fill('\u0000')
        }
    }
}
