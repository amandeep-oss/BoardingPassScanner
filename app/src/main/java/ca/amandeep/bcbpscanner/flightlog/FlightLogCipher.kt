package ca.amandeep.bcbpscanner.flightlog

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Versioned file format: authenticated header, fresh 96-bit IV, ciphertext and 128-bit tag.
// The store serializes key creation and file access on the IO dispatcher.
internal class FlightLogCipher(private val alias: String = "flight-log-v1") {
    private val header = "BPS1".encodeToByteArray()
    private val keyStore by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    private fun existingKey() = keyStore.getKey(alias, null) as SecretKey?

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(spec)
            generateKey()
        }
    }

    fun encrypt(data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        cipher.updateAAD(header)
        val iv = cipher.iv
        check(iv.size == 12)
        return header + iv + cipher.doFinal(data)
    }

    fun decrypt(data: ByteArray): ByteArray {
        val offset = header.size + 12
        require(data.size >= offset + 16 && data.copyOf(header.size).contentEquals(header))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, checkNotNull(existingKey()), GCMParameterSpec(128, data, header.size, 12))
        cipher.updateAAD(header)
        return cipher.doFinal(data, offset, data.size - offset)
    }
}
