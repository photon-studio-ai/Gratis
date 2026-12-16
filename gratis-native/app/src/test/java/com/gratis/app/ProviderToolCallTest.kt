// Tool-call contract tests use a local HTTP socket only; no live provider is contacted.
// Reference scale for any UI assertion remains 1080 px / 392 dp = 2.7551 px per dp.
package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.EncryptedValue
import com.gratis.app.data.ProviderCallback
import com.gratis.app.data.ProviderClient
import com.gratis.app.data.ProviderMessage
import com.gratis.app.data.ProviderToolCall
import com.gratis.app.data.SecureKeyStore
import com.gratis.app.data.SecretCipher
import com.gratis.app.data.WorkspaceToolCatalog
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProviderToolCallTest {
    @Test
    fun openAiToolCallIsDecodedAndDefinitionsAreSent() {
        val server = ServerSocket(0)
        val requestBody = AtomicReference("")
        val serverError = AtomicReference("")
        val serverThread = Thread {
            try {
                server.accept().use { socket ->
                    val input = socket.getInputStream()
                    val headerBytes = ByteArrayOutputStream()
                    while (true) {
                        val value = input.read()
                        if (value < 0) break
                        headerBytes.write(value)
                        val bytes = headerBytes.toByteArray()
                        val n = bytes.size
                        if (n >= 4 && bytes[n - 4] == 13.toByte() && bytes[n - 3] == 10.toByte() &&
                            bytes[n - 2] == 13.toByte() && bytes[n - 1] == 10.toByte()
                        ) break
                    }
                    val headers = String(headerBytes.toByteArray(), StandardCharsets.ISO_8859_1)
                    val contentLength = Regex("(?im)^Content-Length:\\s*(\\d+)")
                        .find(headers)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val body = ByteArray(contentLength)
                    var offset = 0
                    while (offset < contentLength) {
                        val count = input.read(body, offset, contentLength - offset)
                        if (count < 0) break
                        offset += count
                    }
                    requestBody.set(String(body, 0, offset, StandardCharsets.UTF_8))
                    val event = """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"read_file","arguments":"{\"path\":\"notes.txt\"}"}}]}}]}

data: [DONE]

"""
                    val response = event.toByteArray(StandardCharsets.UTF_8)
                    val responseHeaders = (
                        "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: text/event-stream\r\n" +
                        "Content-Length: ${response.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(StandardCharsets.UTF_8)
                    socket.getOutputStream().apply {
                        write(responseHeaders)
                        write(response)
                        flush()
                    }
                }
            } catch (e: Exception) {
                serverError.set(e.message ?: "Mock server failed.")
            }
        }
        serverThread.start()

        val io = Executors.newSingleThreadExecutor()
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val keys = SecureKeyStore(context, TestCipher)
            keys.put("openrouter", "tool-test-key")
            val client = ProviderClient(
                keys = keys,
                io = io,
                callbacks = Executor { it.run() },
                endpointOverride = { "http://127.0.0.1:${server.localPort}/v1" }
            )
            val done = CountDownLatch(1)
            val calls = mutableListOf<ProviderToolCall>()
            val failure = AtomicReference("")
            client.stream(
                providerId = "openrouter",
                model = "openai/gpt-4o-mini",
                messages = listOf(ProviderMessage("user", "Read notes.txt")),
                callback = object : ProviderCallback {
                    override fun onToken(text: String) = Unit
                    override fun onToolCall(call: ProviderToolCall) { calls += call }
                    override fun onComplete() { done.countDown() }
                    override fun onError(message: String) { failure.set(message); done.countDown() }
                },
                tools = WorkspaceToolCatalog.definitions
            )
            assertTrue("tool-call stream did not finish", done.await(5, TimeUnit.SECONDS))
            serverThread.join(1000)
            assertEquals("", failure.get())
            assertEquals("", serverError.get())
            assertEquals(1, calls.size)
            assertEquals("call_1", calls.single().id)
            assertEquals("read_file", calls.single().name)
            assertEquals("notes.txt", JSONObject(calls.single().arguments).getString("path"))

            val body = JSONObject(requestBody.get())
            assertEquals("auto", body.getString("tool_choice"))
            assertEquals("read_file", body.getJSONArray("tools").getJSONObject(0)
                .getJSONObject("function").getString("name"))
        } finally {
            io.shutdownNow()
            server.close()
            serverThread.join(1000)
        }
    }

    @Test
    fun toolHistoryUsesOpenAiAndGeminiFunctionResponseShapes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val client = ProviderClient(SecureKeyStore(context, TestCipher))
        val call = ProviderToolCall("call_1", "read_file", """{"path":"notes.txt"}""")
        val history = listOf(
            ProviderMessage("assistant", "", toolCalls = listOf(call)),
            ProviderMessage("tool", "Workspace action completed.\nhello", name = "read_file", toolCallId = "call_1")
        )

        val openAi = JSONObject(client.openAiBody("test-model", history, WorkspaceToolCatalog.definitions))
        val messages = openAi.getJSONArray("messages")
        assertEquals("call_1", messages.getJSONObject(0).getJSONArray("tool_calls")
            .getJSONObject(0).getString("id"))
        assertEquals("tool", messages.getJSONObject(1).getString("role"))
        assertEquals("call_1", messages.getJSONObject(1).getString("tool_call_id"))
        assertEquals("hello", messages.getJSONObject(1).getString("content").substringAfterLast("\n"))

        val gemini = JSONObject(client.geminiBody(history, WorkspaceToolCatalog.definitions))
        val contents = gemini.getJSONArray("contents")
        assertEquals("read_file", contents.getJSONObject(0).getJSONArray("parts")
            .getJSONObject(0).getJSONObject("functionCall").getString("name"))
        assertEquals("read_file", contents.getJSONObject(1).getJSONArray("parts")
            .getJSONObject(0).getJSONObject("functionResponse").getString("name"))
        assertEquals("read_file", gemini.getJSONArray("tools").getJSONObject(0)
            .getJSONArray("functionDeclarations").getJSONObject(0).getString("name"))
    }

    @Test
    fun toolArgumentsAreRestrictedToTheWorkspaceAllowList() {
        val call = WorkspaceToolCatalog.toCall(
            ProviderToolCall("id", "edit_file", """{"path":"src/Main.kt","find":"old","replacement":"new","replace_all":true}""")
        )
        assertEquals("edit", call.action)
        assertEquals("src/Main.kt", call.path)
        assertEquals("old", call.find)
        assertEquals("new", call.replacement)
        assertTrue(call.replaceAll)
        assertEquals("Read notes.txt", WorkspaceToolCatalog.approvalDescription(
            ProviderToolCall("id", "read_file", """{"path":"notes.txt"}""")
        ))
    }

    @Test
    fun imageMessagesUseProviderSpecificMultimodalPayloads() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val client = ProviderClient(SecureKeyStore(context, TestCipher))
        val image = ProviderMessage(
            role = "user",
            content = "What is in this picture?",
            imageBase64 = "AQID",
            imageMimeType = "image/jpeg"
        )

        val openAi = JSONObject(client.openAiBody("test-model", listOf(image)))
        val content = openAi.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("text", content.getJSONObject(0).getString("type"))
        assertEquals("What is in this picture?", content.getJSONObject(0).getString("text"))
        assertEquals("data:image/jpeg;base64,AQID", content.getJSONObject(1)
            .getJSONObject("image_url").getString("url"))

        val gemini = JSONObject(client.geminiBody(listOf(image)))
        val parts = gemini.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("What is in this picture?", parts.getJSONObject(0).getString("text"))
        assertEquals("image/jpeg", parts.getJSONObject(1).getJSONObject("inlineData").getString("mimeType"))
        assertEquals("AQID", parts.getJSONObject(1).getJSONObject("inlineData").getString("data"))
    }

    private object TestCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): EncryptedValue =
            EncryptedValue(byteArrayOf(3), plain.map { (it.toInt() xor 0x5a).toByte() }.toByteArray())

        override fun decrypt(value: EncryptedValue): ByteArray =
            value.ciphertext.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }
}
