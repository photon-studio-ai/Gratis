package com.gratis.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Encrypted provider credentials. Plain keys never enter logs or ordinary preferences.
class SecureKeyStore(
    context: Context,
    private val cipher: SecretCipher = AndroidKeyStoreCipher()
) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "gratis_native_private_keys", Context.MODE_PRIVATE
    )

    fun put(provider: String, value: String) {
        require(provider in SUPPORTED_PROVIDERS) { "Unknown provider" }
        require(value.isNotBlank()) { "Key cannot be empty" }
        val encrypted = cipher.encrypt(value.toByteArray(StandardCharsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted.iv, Base64.NO_WRAP) + "." +
            Base64.encodeToString(encrypted.ciphertext, Base64.NO_WRAP)
        check(preferences.edit().putString(storageName(provider), encoded).commit()) {
            "Could not save the encrypted key"
        }
    }

    fun get(provider: String): String? {
        require(provider in SUPPORTED_PROVIDERS) { "Unknown provider" }
        val encoded = preferences.getString(storageName(provider), null) ?: return null
        val parts = encoded.split('.', limit = 2)
        check(parts.size == 2) { "Stored key data is damaged" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        return String(cipher.decrypt(EncryptedValue(iv, ciphertext)), StandardCharsets.UTF_8)
    }

    fun has(provider: String): Boolean {
        require(provider in SUPPORTED_PROVIDERS) { "Unknown provider" }
        return preferences.contains(storageName(provider))
    }

    fun remove(provider: String) {
        require(provider in SUPPORTED_PROVIDERS) { "Unknown provider" }
        check(preferences.edit().remove(storageName(provider)).commit()) {
            "Could not remove the saved key"
        }
    }

    private fun storageName(provider: String) = "provider.$provider.key"

    companion object {
        // The offline demo provider sits here too: it never stores a key, but the chat screen asks
        // has("gratis") on every send, and that check must answer false instead of throwing.
        val SUPPORTED_PROVIDERS = setOf(ProviderCatalog.OFFLINE_PROVIDER, "gemini", "openrouter", "nvidia")
    }
}

data class EncryptedValue(val iv: ByteArray, val ciphertext: ByteArray)

interface SecretCipher {
    fun encrypt(plain: ByteArray): EncryptedValue
    fun decrypt(value: EncryptedValue): ByteArray
}

// AES-256/GCM with a non-exportable key held by AndroidKeyStore.
class AndroidKeyStoreCipher(
    private val alias: String = "GratisNativeProviderKeys"
) : SecretCipher {
    override fun encrypt(plain: ByteArray): EncryptedValue {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return EncryptedValue(cipher.iv, cipher.doFinal(plain))
    }

    override fun decrypt(value: EncryptedValue): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, value.iv))
        return cipher.doFinal(value.ciphertext)
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}
