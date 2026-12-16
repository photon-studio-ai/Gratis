package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ProviderClient
import com.gratis.app.data.ProviderMessage
import com.gratis.app.data.SecureKeyStore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProviderClientPayloadTest {
    private fun client(): ProviderClient {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ProviderClient(SecureKeyStore(context))
    }

    @Test
    fun geminiPayloadSeparatesSystemInstructionFromConversation() {
        val payload = JSONObject(client().geminiBody(listOf(
            ProviderMessage("system", "Follow project rules"),
            ProviderMessage("user", "Hello"),
            ProviderMessage("assistant", "Hi")
        )))
        assertEquals("Follow project rules", payload.getJSONObject("systemInstruction")
            .getJSONArray("parts").getJSONObject(0).getString("text"))
        val contents = payload.getJSONArray("contents")
        assertEquals(2, contents.length())
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        assertEquals("model", contents.getJSONObject(1).getString("role"))
    }

    @Test
    fun openAiCompatiblePayloadKeepsSystemMessageAndStreaming() {
        val payload = JSONObject(client().openAiBody("sample-model", listOf(
            ProviderMessage("system", "Follow project rules"),
            ProviderMessage("user", "Hello")
        )))
        assertTrue(payload.getBoolean("stream"))
        assertEquals("sample-model", payload.getString("model"))
        assertEquals("system", payload.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertEquals("Follow project rules", payload.getJSONArray("messages").getJSONObject(0).getString("content"))
    }
}
