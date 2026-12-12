package com.example.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object NexKeystoreSecurity {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val VAULT_KEY_ALIAS = "nexcam_private_vault_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getOrCreateVaultKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(VAULT_KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            VAULT_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    fun encryptBytes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateVaultKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        return byteArrayOf(iv.size.toByte()) + iv + encrypted
    }

    fun decryptBytes(payload: ByteArray): ByteArray {
        if (payload.size < 2) return ByteArray(0)
        val ivLen = payload[0].toInt() and 0xFF
        if (payload.size <= 1 + ivLen) return ByteArray(0)
        val iv = payload.copyOfRange(1, 1 + ivLen)
        val cipherText = payload.copyOfRange(1 + ivLen, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateVaultKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    private const val PBKDF2_ITERATIONS = 120_000
    private const val PIN_PREFIX = "pbkdf2"
    private const val PIN_SEP = "#"

    /**
     * Creates a salted PBKDF2 record: `pbkdf2#iterations#saltHex#hashHex`.
     * The legacy unsalted-per-user SHA-256 format is still accepted by [verifyPin] so existing
     * vaults keep working, and is upgraded on the next successful unlock.
     */
    fun createPinRecord(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt, PBKDF2_ITERATIONS)
        return listOf(PIN_PREFIX, PBKDF2_ITERATIONS.toString(), salt.toHex(), hash.toHex()).joinToString(PIN_SEP)
    }

    fun verifyPin(pin: String, stored: String): Boolean {
        if (isLegacyPinRecord(stored)) {
            return constantTimeEquals(hashPin(pin), stored)
        }
        val parts = stored.split(PIN_SEP)
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = parts[2].hexToBytes() ?: return false
        val expected = parts[3]
        return constantTimeEquals(pbkdf2(pin, salt, iterations).toHex(), expected)
    }

    fun isLegacyPinRecord(stored: String): Boolean = !stored.startsWith(PIN_PREFIX + PIN_SEP)

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance(
            if (android.os.Build.VERSION.SDK_INT >= 26) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"
        ).generateSecret(spec).encoded
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0) return null
        return runCatching { ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() } }.getOrNull()
    }

    /** Legacy SHA-256 hash, retained only for verifying records created by older versions. */
    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("nexcam_vault_salt_v1:$pin").toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
