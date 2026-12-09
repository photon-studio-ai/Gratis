package com.gratis.app

// HTTP contract tests have no screen geometry. Reference scale for UI tests:
// 1080 image px / 392 dp = 2.7551 px per dp.

import android.content.Context
import org.json.JSONObject
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.EncryptedValue
import com.gratis.app.data.ProviderCallback
import com.gratis.app.data.ProviderClient
import com.gratis.app.data.ProviderMessage
import com.gratis.app.data.SecureKeyStore
import com.gratis.app.data.SecretCipher
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProviderClientHttpTest {
    @Test
    fun openAiCompatibleStreamingUsesSavedKeyAndStreamsMockTokens() {
        val server = ServerSocket(0)
        val requestBody = AtomicReference("")
        val authorization = AtomicReference("")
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
                    authorization.set(
                        Regex("(?im)^Authorization:\\s*(.+)$").find(headers)?.groupValues?.get(1)?.trim().orEmpty()
                    )
                    val chunked = Regex("(?im)^Transfer-Encoding:\\s*.*chunked").containsMatchIn(headers)
                    val bodyText = if (chunked) {
                        val body = ByteArrayOutputStream()
                        while (true) {
                            val size = readAsciiLine(input).substringBefore(';').trim().toIntOrNull(16) ?: break
                            if (size == 0) {
                                readAsciiLine(input)
                                break
                            }
                            val chunk = ByteArray(size)
                            var offset = 0
                            while (offset < size) {
                                val count = input.read(chunk, offset, size - offset)
                                if (count < 0) break
                                offset += count
                            }
                            body.write(chunk, 0, offset)
                            readAsciiLine(input)
                        }
                        body.toString(StandardCharsets.UTF_8.name())
                    } else {
                        val contentLength = Regex("(?im)^Content-Length:\\s*(\\d+)")
                            .find(headers)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                        val body = ByteArray(contentLength)
                        var offset = 0
                        while (offset < contentLength) {
                            val count = input.read(body, offset, contentLength - offset)
                            if (count < 0) break
                            offset += count
                        }
                        String(body, 0, offset, StandardCharsets.UTF_8)
                    }
                    requestBody.set(bodyText)
                    val response = (
                        "data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\n" +
                        "data: [DONE]\n\n"
                    ).toByteArray(StandardCharsets.UTF_8)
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
            keys.put("openrouter", "test-key")
            val endpoint = "http://127.0.0.1:${server.localPort}/v1"
            val client = ProviderClient(
                keys = keys,
                io = io,
                callbacks = Executor { it.run() },
                endpointOverride = { endpoint }
            )
            val completed = CountDownLatch(1)
            val tokens = StringBuilder()
            val failure = AtomicReference("")
            client.stream(
                "openrouter",
                "openai/gpt-4o-mini",
                listOf(ProviderMessage("user", "Say hello")),
                object : ProviderCallback {
                    override fun onToken(text: String) { tokens.append(text) }
                    override fun onComplete() { completed.countDown() }
                    override fun onError(message: String) { failure.set(message); completed.countDown() }
                }
            )
            assertTrue("stream did not finish", completed.await(5, TimeUnit.SECONDS))
            serverThread.join(1000)
            assertEquals("", failure.get())
            assertEquals("", serverError.get())
            assertEquals("Hello", tokens.toString())
            assertEquals("Bearer test-key", authorization.get())
            val requestJson = JSONObject(requestBody.get())
            assertEquals("openai/gpt-4o-mini", requestJson.getString("model"))
            assertEquals("Say hello", requestJson.getJSONArray("messages").getJSONObject(0).getString("content"))
        } finally {
            io.shutdownNow()
            server.close()
            serverThread.join(1000)
        }
    }

    @Test
    fun providerKeyTestsUseTheRequiredEndpointsAndAuthorization() {
        assertProviderTest("gemini", "/v1beta/models", "x-goog-api-key", "unit-key")
        assertProviderTest("openrouter", "/auth/key", "Authorization", "Bearer unit-key")
        assertProviderTest("nvidia", "/models", "Authorization", "Bearer unit-key")
    }

    private fun assertProviderTest(provider: String, expectedPath: String, header: String, value: String) {
        val server = ServerSocket(0)
        val request = AtomicReference("")
        val thread = Thread {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.ISO_8859_1))
                val requestLine = reader.readLine().orEmpty()
                val headers = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    headers.append(line).append("\\n")
                }
                request.set(requestLine + "\\n" + headers)
                val body = "{}".toByteArray(StandardCharsets.UTF_8)
                val response = ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray(StandardCharsets.ISO_8859_1)
                socket.getOutputStream().apply { write(response); write(body); flush() }
            }
        }
        thread.start()
        val io = Executors.newSingleThreadExecutor()
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val keys = SecureKeyStore(context, TestCipher)
            keys.put(provider, "unit-key")
            val client = ProviderClient(
                keys = keys,
                io = io,
                callbacks = Executor { it.run() },
                endpointOverride = { "http://127.0.0.1:${server.localPort}" }
            )
            val done = CountDownLatch(1)
            val result = AtomicReference<com.gratis.app.data.ProviderTestResult?>()
            client.test(provider) { result.set(it); done.countDown() }
            assertTrue("provider test did not finish", done.await(5, TimeUnit.SECONDS))
            thread.join(1000)
            assertTrue("wrong request path: ${request.get()}", request.get().startsWith("GET $expectedPath HTTP/1.1"))
            assertTrue("missing auth header: ${request.get()}", request.get().contains("$header: $value", ignoreCase = true))
            assertTrue(result.get()?.ok == true)
            assertEquals("OK", result.get()?.message)
        } finally {
            io.shutdownNow()
            server.close()
            thread.join(1000)
        }
    }

    private fun readAsciiLine(input: InputStream): String {
        val line = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0 || value == 10) break
            if (value != 13) line.write(value)
        }
        return line.toString(StandardCharsets.US_ASCII.name())
    }

    private object TestCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): EncryptedValue =
            EncryptedValue(byteArrayOf(7), plain.map { (it.toInt() xor 0x5a).toByte() }.toByteArray())

        override fun decrypt(value: EncryptedValue): ByteArray =
            value.ciphertext.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }
}
