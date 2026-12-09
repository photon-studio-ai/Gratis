package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.EncryptedValue
import com.gratis.app.data.SecureKeyStore
import com.gratis.app.data.SecretCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecureKeyStoreTest {
    @Test
    fun encryptsStoresRetrievesAndRemovesProviderKeys() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_private_keys", Context.MODE_PRIVATE).edit().clear().commit()
        val store = SecureKeyStore(context, TestCipher)
        store.put("gemini", "private-test-key")
        assertTrue(store.has("gemini"))
        assertEquals("private-test-key", store.get("gemini"))
        val stored = context.getSharedPreferences("gratis_native_private_keys", Context.MODE_PRIVATE)
            .getString("provider.gemini.key", null)
        assertNotNull(stored)
        assertFalse(stored!!.contains("private-test-key"))
        store.remove("gemini")
        assertFalse(store.has("gemini"))
        assertNull(store.get("gemini"))
    }

    private object TestCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): EncryptedValue =
            EncryptedValue(byteArrayOf(3, 4), plain.map { (it.toInt() xor 0x31).toByte() }.toByteArray())

        override fun decrypt(value: EncryptedValue): ByteArray =
            value.ciphertext.map { (it.toInt() xor 0x31).toByte() }.toByteArray()
    }
}
