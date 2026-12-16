package com.gratis.app.data

// Provider verification endpoints (API paths, not visual measurements):
// Gemini /v1beta/models, OpenRouter /v1/auth/key, NVIDIA /models.
// Reference scale: 1080 px / 392 dp = 2.7551 px per dp; no UI geometry here.

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class ProviderToolCall(val id: String, val name: String, val arguments: String)
data class ProviderToolDefinition(val name: String, val description: String, val parameters: JSONObject)

data class ProviderMessage(
    val role: String,
    val content: String,
    val name: String? = null,
    val toolCallId: String? = null,
    val toolCalls: List<ProviderToolCall> = emptyList(),
    val imageBase64: String? = null,
    val imageMimeType: String? = null
)

interface ProviderCallback {
    fun onToken(text: String)
    fun onToolCall(call: ProviderToolCall) = Unit
    fun onComplete()
    fun onError(message: String)
}

data class ProviderTestResult(val ok: Boolean, val message: String)

// HTTPS clients for the supported providers. Keys are read only for the duration of a request.
// No request body, key, or response text is written to logs or persistent storage.
class ProviderClient(
    private val keys: SecureKeyStore,
    private val io: java.util.concurrent.ExecutorService = Executors.newCachedThreadPool(),
    private val callbacks: Executor = Executor { Handler(Looper.getMainLooper()).post(it) },
    private val endpointOverride: (String) -> String? = { null }
) {
    fun test(providerId: String, result: (ProviderTestResult) -> Unit) {
        if (providerId == ProviderCatalog.OFFLINE_PROVIDER) {
            // The demo model has no endpoint, so nothing is opened here at all.
            callbacks.execute { result(ProviderTestResult(true, OFFLINE_TEST_MESSAGE)) }
            return
        }
        io.execute {
            val outcome = try {
                val provider = ProviderCatalog.find(providerId)
                    ?: throw IllegalArgumentException("That provider is not supported.")
                val key = keys.get(providerId)
                    ?: throw IllegalStateException("No key is saved for ${provider.label}.")
                val baseEndpoint = endpointOverride(providerId) ?: provider.endpoint
                val url = when (providerId) {
                    "gemini" -> "$baseEndpoint/v1beta/models"
                    "openrouter" -> "$baseEndpoint/auth/key"
                    "nvidia" -> "$baseEndpoint/models"
                    else -> throw IllegalArgumentException("That provider is not supported.")
                }
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                    if (providerId == "gemini") setRequestProperty("x-goog-api-key", key)
                    else setRequestProperty("Authorization", "Bearer $key")
                }
                try {
                    when (val status = connection.responseCode) {
                        in 200..299 -> ProviderTestResult(true, "OK")
                        401, 403 -> ProviderTestResult(false, "HTTP $status: The provider rejected this API key.")
                        429 -> ProviderTestResult(false, "HTTP 429: The provider is rate-limiting requests. Try again later.")
                        in 500..599 -> ProviderTestResult(false, "HTTP $status: The provider is temporarily unavailable.")
                        else -> ProviderTestResult(false, "HTTP $status: The provider request failed.")
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: IllegalStateException) {
                ProviderTestResult(false, e.message ?: "No key is saved.")
            } catch (e: java.net.UnknownHostException) {
                ProviderTestResult(false, "No network connection. Connect to the internet and try again.")
            } catch (e: java.net.ConnectException) {
                ProviderTestResult(false, "No network connection. Connect to the internet and try again.")
            } catch (e: java.net.SocketTimeoutException) {
                ProviderTestResult(false, "The provider request timed out. Check your connection and try again.")
            } catch (e: Exception) {
                ProviderTestResult(false, e.message?.takeIf { it.isNotBlank() } ?: "The provider request failed.")
            }
            callbacks.execute { result(outcome) }
        }
    }

    fun stream(
        providerId: String,
        model: String,
        messages: List<ProviderMessage>,
        callback: ProviderCallback,
        tools: List<ProviderToolDefinition> = emptyList()
    ): StreamRequest {
        if (providerId == ProviderCatalog.OFFLINE_PROVIDER) {
            // Offline replies belong to the UI layer (OfflineStream), so no connection is opened here
            // and no token is emitted from this path. The returned request is already finished, and its
            // cancel() only stops a job that has nothing left to do.
            val cancelled = AtomicBoolean(true)
            val future = io.submit {}
            callbacks.execute { callback.onComplete() }
            return StreamRequest(cancelled, AtomicReference(null), future)
        }
        val cancelled = AtomicBoolean(false)
        val activeConnection = AtomicReference<HttpURLConnection?>(null)
        val openAiToolCalls = linkedMapOf<Int, MutableToolCall>()
        val geminiToolCalls = mutableListOf<ProviderToolCall>()
        val future: Future<*> = io.submit {
            try {
                val provider = ProviderCatalog.find(providerId)
                    ?: throw IllegalArgumentException("That provider is not supported.")
                val key = keys.get(providerId)
                    ?: throw IllegalStateException("No key is saved for ${provider.label}.")
                require(messages.isNotEmpty()) { "A message is required." }
                val gemini = providerId == "gemini"
                val baseEndpoint = endpointOverride(providerId) ?: provider.endpoint
                val endpoint = if (gemini) {
                    "$baseEndpoint/v1beta/models/${URLEncoder.encode(model, "UTF-8")}:streamGenerateContent?alt=sse"
                } else {
                    "$baseEndpoint/chat/completions"
                }
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = STREAM_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "text/event-stream")
                    if (gemini) setRequestProperty("x-goog-api-key", key)
                    else setRequestProperty("Authorization", "Bearer $key")
                }
                activeConnection.set(connection)
                val payload = if (gemini) geminiBody(messages, tools) else openAiBody(model, messages, tools)
                val payloadBytes = payload.toByteArray(StandardCharsets.UTF_8)
                connection.setFixedLengthStreamingMode(payloadBytes.size)
                connection.outputStream.use { it.write(payloadBytes) }
                val status = connection.responseCode
                if (status !in 200..299) {
                    throw IllegalStateException(httpMessage(status))
                }
                BufferedReader(InputStreamReader(connection.inputStream, StandardCharsets.UTF_8)).use { reader ->
                    while (!cancelled.get()) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        if (gemini) {
                            val (token, calls) = geminiContent(data)
                            if (token.isNotEmpty() && !cancelled.get()) {
                                callbacks.execute { if (!cancelled.get()) callback.onToken(token) }
                            }
                            geminiToolCalls.addAll(calls)
                        } else {
                            val delta = JSONObject(data).optJSONArray("choices")
                                ?.optJSONObject(0)?.optJSONObject("delta") ?: JSONObject()
                            val token = delta.optString("content", "")
                            if (token.isNotEmpty() && token != "null" && !cancelled.get()) {
                                callbacks.execute { if (!cancelled.get()) callback.onToken(token) }
                            }
                            val toolDeltas = delta.optJSONArray("tool_calls")
                            if (toolDeltas != null) {
                                for (i in 0 until toolDeltas.length()) {
                                    val item = toolDeltas.optJSONObject(i) ?: continue
                                    val index = item.optInt("index", i)
                                    val pending = openAiToolCalls.getOrPut(index) { MutableToolCall() }
                                    val id = item.optString("id", "")
                                    if (id.isNotBlank() && id != "null") pending.id = id
                                    val fn = item.optJSONObject("function")
                                    val name = fn?.optString("name", "").orEmpty()
                                    val args = fn?.optString("arguments", "").orEmpty()
                                    if (name.isNotBlank() && name != "null") pending.name.append(name)
                                    if (args.isNotBlank() && args != "null") pending.arguments.append(args)
                                }
                            }
                        }
                    }
                }
                if (!cancelled.get()) {
                    val completedCalls = if (gemini) geminiToolCalls else openAiToolCalls.values.mapNotNull { pending ->
                        val name = pending.name.toString()
                        if (name.isBlank()) null else ProviderToolCall(
                            id = pending.id.ifBlank { "tool-" + pending.name.hashCode() },
                            name = name,
                            arguments = pending.arguments.toString().ifBlank { "{}" }
                        )
                    }
                    callbacks.execute {
                        if (!cancelled.get()) {
                            completedCalls.forEach { callback.onToolCall(it) }
                            callback.onComplete()
                        }
                    }
                }
            } catch (e: Exception) {
                if (!cancelled.get()) {
                    val message = when (e) {
                        is IllegalStateException -> e.message ?: "The provider request failed."
                        else -> "The connection failed. Check the internet and try again."
                    }
                    callbacks.execute { if (!cancelled.get()) callback.onError(message) }
                }
            } finally {
                activeConnection.getAndSet(null)?.disconnect()
            }
        }
        return StreamRequest(cancelled, activeConnection, future)
    }

    internal fun geminiBody(
        messages: List<ProviderMessage>,
        tools: List<ProviderToolDefinition> = emptyList()
    ): String {
        val contents = JSONArray()
        val systemText = messages.filter { it.role == "system" }.joinToString("\n\n") { it.content }
        messages.filterNot { it.role == "system" }.forEach { message ->
            val parts = JSONArray()
            if (message.role == "tool") {
                parts.put(JSONObject().put("functionResponse", JSONObject()
                    .put("name", message.name.orEmpty())
                    .put("response", JSONObject().put("content", message.content))))
            } else {
                if (message.content.isNotBlank()) parts.put(JSONObject().put("text", message.content))
                if (!message.imageBase64.isNullOrBlank()) {
                    parts.put(JSONObject().put("inlineData", JSONObject()
                        .put("mimeType", message.imageMimeType ?: "image/jpeg")
                        .put("data", message.imageBase64)))
                }
                message.toolCalls.forEach { call ->
                    val args = runCatching { JSONObject(call.arguments) }.getOrElse { JSONObject() }
                    parts.put(JSONObject().put("functionCall", JSONObject()
                        .put("name", call.name).put("args", args)))
                }
            }
            val role = if (message.role == "assistant") "model" else "user"
            contents.put(JSONObject().put("role", role).put("parts", parts))
        }
        val request = JSONObject().put("contents", contents)
        if (systemText.isNotBlank()) {
            request.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
        }
        if (tools.isNotEmpty()) {
            val declarations = JSONArray()
            tools.forEach { tool ->
                declarations.put(JSONObject().put("name", tool.name)
                    .put("description", tool.description).put("parameters", tool.parameters))
            }
            request.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
        }
        return request.toString()
    }

    internal fun openAiBody(
        model: String,
        messages: List<ProviderMessage>,
        tools: List<ProviderToolDefinition> = emptyList()
    ): String {
        val list = JSONArray()
        messages.forEach { message ->
            val item = JSONObject().put("role", messageRole(message.role))
            if (message.role == "tool") {
                item.put("tool_call_id", message.toolCallId.orEmpty())
                    .put("name", message.name.orEmpty())
                    .put("content", message.content)
            } else {
                if (!message.imageBase64.isNullOrBlank()) {
                    val parts = JSONArray()
                    if (message.content.isNotBlank()) {
                        parts.put(JSONObject().put("type", "text").put("text", message.content))
                    }
                    parts.put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put(
                        "url", "data:${message.imageMimeType ?: "image/jpeg"};base64,${message.imageBase64}"
                    )))
                    item.put("content", parts)
                } else {
                    item.put("content", if (message.toolCalls.isNotEmpty() && message.content.isBlank()) JSONObject.NULL else message.content)
                }
                if (message.toolCalls.isNotEmpty()) {
                    val calls = JSONArray()
                    message.toolCalls.forEach { call ->
                        calls.put(JSONObject().put("id", call.id).put("type", "function")
                            .put("function", JSONObject().put("name", call.name).put("arguments", call.arguments)))
                    }
                    item.put("tool_calls", calls)
                }
            }
            list.put(item)
        }
        val request = JSONObject().put("model", model).put("messages", list).put("stream", true)
        if (tools.isNotEmpty()) {
            val definitions = JSONArray()
            tools.forEach { tool ->
                definitions.put(JSONObject().put("type", "function")
                    .put("function", JSONObject().put("name", tool.name)
                        .put("description", tool.description).put("parameters", tool.parameters)))
            }
            request.put("tools", definitions).put("tool_choice", "auto")
        }
        return request.toString()
    }

    private fun messageRole(role: String) = when (role) {
        "assistant" -> "assistant"
        "system" -> "system"
        "tool" -> "tool"
        else -> "user"
    }

    private fun geminiContent(json: String): Pair<String, List<ProviderToolCall>> {
        val candidates = JSONObject(json).optJSONArray("candidates") ?: return "" to emptyList()
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return "" to emptyList()
        val parts = content.optJSONArray("parts") ?: return "" to emptyList()
        val text = StringBuilder()
        val calls = mutableListOf<ProviderToolCall>()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val chunk = part.optString("text", "")
            if (chunk.isNotBlank() && chunk != "null") text.append(chunk)
            val function = part.optJSONObject("functionCall") ?: continue
            val name = function.optString("name", "")
            if (name.isNotBlank()) {
                calls += ProviderToolCall(
                    id = name,
                    name = name,
                    arguments = function.optJSONObject("args")?.toString() ?: "{}"
                )
            }
        }
        return text.toString() to calls
    }

    private fun geminiToken(json: String): String {
        val candidates = JSONObject(json).optJSONArray("candidates") ?: return ""
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        return buildString {
            for (i in 0 until parts.length()) append(parts.optJSONObject(i)?.optString("text", "").orEmpty())
        }
    }

    private fun openAiToken(json: String): String {
        val choices = JSONObject(json).optJSONArray("choices") ?: return ""
        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return ""
        return delta.optString("content", "")
    }

    private fun httpMessage(status: Int) = when (status) {
        401, 403 -> "The provider rejected this key."
        429 -> "The provider is rate-limiting requests."
        in 500..599 -> "The provider is having a server problem."
        else -> "The provider returned HTTP $status."
    }

    private data class MutableToolCall(
        var id: String = "",
        val name: StringBuilder = StringBuilder(),
        val arguments: StringBuilder = StringBuilder()
    )

    companion object {
        private const val TIMEOUT_MS = 15_000
        private const val STREAM_TIMEOUT_MS = 90_000
        private const val OFFLINE_TEST_MESSAGE = "Offline demo model. No key needed."
    }
}

class StreamRequest internal constructor(
    private val cancelled: AtomicBoolean,
    private val connection: AtomicReference<HttpURLConnection?>,
    private val future: Future<*>
) {
    fun cancel() {
        cancelled.set(true)
        connection.getAndSet(null)?.disconnect()
        future.cancel(true)
    }
}
