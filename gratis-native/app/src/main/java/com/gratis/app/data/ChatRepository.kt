// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// This data-only file contains no screen geometry.
package com.gratis.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ChatMessageRecord(
    val id: String,
    val role: String,
    val text: String,
    val createdAt: Long,
    val attachmentPath: String? = null,
    val attachmentMimeType: String? = null,
    val feedback: String = "",
    // New multi-attachment list, LAST so every existing constructor call keeps compiling. Old records
    // load with an empty list and keep their attachmentPath/attachmentMimeType exactly as stored; the
    // first image of a new multi-attachment message is mirrored into those two legacy fields.
    val attachments: List<ChatMessageAttachment> = emptyList()
)

data class ChatRecord(
    val id: String,
    val title: String,
    val messages: List<ChatMessageRecord>,
    val updatedAt: Long,
    val pinned: Boolean = false,
    val projectId: String? = null
)

// Local chat history. The repository stores only chat data, never provider credentials.
class ChatRepository(
    context: Context,
    private val now: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    private val attachmentStore = ChatAttachmentStore(context)
    private val preferences = context.applicationContext.getSharedPreferences(
        "gratis_native_chats", Context.MODE_PRIVATE
    )

    // C5. Newest first, and when two chats share an updatedAt (two creations inside the same
    // millisecond, which a fast phone does produce) the one stored later wins, so a brand new chat is
    // always the first row instead of falling behind the chat it was created after.
    @Synchronized
    fun list(): List<ChatRecord> = readAll()
        .withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<ChatRecord>> { it.value.updatedAt }
                .thenByDescending { it.index }
        )
        .map { it.value }

    @Synchronized
    fun get(chatId: String): ChatRecord? = readAll().firstOrNull { it.id == chatId }

    @Synchronized
    fun create(title: String = "New chat"): ChatRecord {
        val chats = readAll().toMutableList()
        val chat = ChatRecord(newId(), title.take(MAX_TITLE), emptyList(), now())
        chats.add(chat)
        writeAll(chats)
        return chat
    }

    @Synchronized
    fun addMessage(
        chatId: String,
        role: String,
        text: String,
        attachmentPath: String? = null,
        attachmentMimeType: String? = null,
        attachments: List<ChatMessageAttachment> = emptyList()
    ): ChatMessageRecord {
        require(role == "user" || role == "assistant" || role == "system") { "Unknown message role" }
        val chats = readAll().toMutableList()
        val index = chats.indexOfFirst { it.id == chatId }
        require(index >= 0) { "Chat not found" }
        val chat = chats[index]
        // The single-image fields stay meaningful for old callers and ProviderClient. When a caller sends
        // several attachments and left them null, the FIRST image fills them; with no image they stay
        // null. Values the caller passed are never overwritten.
        val firstImage = attachments.firstOrNull { it.kind == ChatMessageAttachment.KIND_IMAGE }
        val message = ChatMessageRecord(
            id = newId(),
            role = role,
            text = text,
            createdAt = now(),
            attachmentPath = attachmentPath ?: firstImage?.path,
            attachmentMimeType = attachmentMimeType ?: firstImage?.mimeType,
            attachments = attachments
        )
        // C3e. Reference 18's list shows short titles ("Greeting", "Python calculator program"), so a new
        // chat is named after the OPENING of its first prompt: five words at most, thirty characters at
        // most, and no punctuation hanging off the end.
        val title = if (role == "user" && chat.title == "New chat") {
            shortTitle(text).ifBlank { chat.title }
        } else chat.title
        chats[index] = chat.copy(
            title = title,
            messages = chat.messages + message,
            updatedAt = now()
        )
        writeAll(chats)
        return message
    }

    @Synchronized
    fun setMessageFeedback(chatId: String, messageId: String, feedback: String) {
        require(feedback == "" || feedback == "up" || feedback == "down") { "Unknown feedback value." }
        val chats = readAll().toMutableList()
        val chatIndex = chats.indexOfFirst { it.id == chatId }
        require(chatIndex >= 0) { "Chat not found" }
        val chat = chats[chatIndex]
        val messageIndex = chat.messages.indexOfFirst { it.id == messageId }
        require(messageIndex >= 0) { "Message not found" }
        val updated = chat.messages.toMutableList()
        updated[messageIndex] = updated[messageIndex].copy(feedback = feedback)
        chats[chatIndex] = chat.copy(messages = updated, updatedAt = now())
        writeAll(chats)
    }

    // Streaming writes land here while the user may be restarting the conversation from an earlier
    // point (edit or retry), which deletes the very message being written into. A write to a message
    // that no longer exists is not a programming error: it is a stream that outlived its target, so
    // this changes nothing and returns false instead of throwing.
    @Synchronized
    fun updateMessageText(chatId: String, messageId: String, text: String): Boolean {
        val chats = readAll().toMutableList()
        val chatIndex = chats.indexOfFirst { it.id == chatId }
        if (chatIndex < 0) return false
        val chat = chats[chatIndex]
        val messageIndex = chat.messages.indexOfFirst { it.id == messageId }
        if (messageIndex < 0) return false
        val updated = chat.messages.toMutableList()
        updated[messageIndex] = updated[messageIndex].copy(text = text)
        chats[chatIndex] = chat.copy(messages = updated, updatedAt = now())
        writeAll(chats)
        return true
    }

    // C3e. "...at most thirty characters, no trailing punctuation", and the whole word is dropped
    // rather than cut in half when the limit lands inside it.
    //
    // ROUND 2 ITEM 4 (owner, 2026-12-23): the chat title is a SHORT TOPIC, not the opening of the raw
    // message: "Greeting" for hi / hello, otherwise the first THREE words. The owner's own recording of
    // his reference shows a message "Hi" titled "Greeting"; the old rule kept five words and named it
    // "Hi". The same function names the chat in the list and in the chat header, so both agree.
    private fun shortTitle(text: String): String {
        val flat = text.replace(Regex("\\s+"), " ").trim()
        if (flat.isEmpty()) return ""
        val firstWord = flat.substringBefore(' ')
            .trimEnd('.', ',', ';', ':', '!', '?', '…', '-', '—', '"', '\'')
        if (firstWord.equals("hi", ignoreCase = true) || firstWord.equals("hello", ignoreCase = true)) {
            return TOPIC_GREETING_TITLE
        }
        var short = flat.split(' ').take(TOPIC_TITLE_WORDS).joinToString(" ")
        if (short.length > SHORT_TITLE_CHARS) {
            short = short.take(SHORT_TITLE_CHARS)
            val cut = short.lastIndexOf(' ')
            if (cut > 0) short = short.take(cut)
        }
        return short.trimEnd(' ', '.', ',', ';', ':', '!', '?', '…', '-', '—', '"', '\'')
    }

    @Synchronized
    fun rename(chatId: String, title: String) {
        val clean = title.trim()
        require(clean.isNotEmpty()) { "Chat title cannot be empty" }
        update(chatId) { it.copy(title = clean.take(MAX_TITLE), updatedAt = now()) }
    }

    @Synchronized
    fun setPinned(chatId: String, pinned: Boolean) {
        update(chatId) { it.copy(pinned = pinned) }
    }

    @Synchronized
    fun assignProject(chatId: String, projectId: String?) {
        update(chatId) { it.copy(projectId = projectId?.takeIf(String::isNotBlank)) }
    }

    @Synchronized
    fun removeFromMessage(chatId: String, messageId: String) {
        val chats = readAll().toMutableList()
        val chatIndex = chats.indexOfFirst { it.id == chatId }
        require(chatIndex >= 0) { "Chat not found" }
        val chat = chats[chatIndex]
        val messageIndex = chat.messages.indexOfFirst { it.id == messageId }
        require(messageIndex >= 0) { "Message not found" }
        val keptMessages = chat.messages.take(messageIndex)
        deleteAttachments(chat.messages.drop(messageIndex))
        val firstPrompt = keptMessages.firstOrNull { it.role == "user" }?.text
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(MAX_TITLE)
            ?.ifBlank { "New chat" } ?: "New chat"
        chats[chatIndex] = chat.copy(
            title = firstPrompt,
            messages = keptMessages,
            updatedAt = now()
        )
        writeAll(chats)
    }

    @Synchronized
    fun removeMessagesAfter(chatId: String, messageId: String) {
        val chats = readAll().toMutableList()
        val chatIndex = chats.indexOfFirst { it.id == chatId }
        require(chatIndex >= 0) { "Chat not found" }
        val chat = chats[chatIndex]
        val messageIndex = chat.messages.indexOfFirst { it.id == messageId }
        require(messageIndex >= 0) { "Message not found" }
        deleteAttachments(chat.messages.drop(messageIndex + 1))
        chats[chatIndex] = chat.copy(messages = chat.messages.take(messageIndex + 1), updatedAt = now())
        writeAll(chats)
    }

    @Synchronized
    fun delete(chatId: String) {
        val chats = readAll()
        val target = chats.firstOrNull { it.id == chatId } ?: return
        deleteAttachments(target.messages)
        writeAll(chats.filterNot { it.id == chatId })
    }

    @Synchronized
    fun deleteAll() {
        readAll().forEach { deleteAttachments(it.messages) }
        check(preferences.edit().remove(STORAGE_KEY).commit()) { "Could not delete chats" }
    }

    @Synchronized
    fun exportJson(): String {
        val array = JSONArray()
        list().forEach { array.put(chatToJson(it)) }
        return JSONObject().put("version", 1).put("chats", array).toString(2)
    }

    // Every private file that belongs to one message: the legacy single attachment (if any) plus each
    // attachment in the list, without duplicates. Cleanup uses exactly this so no stored file leaks.
    fun attachmentPaths(message: ChatMessageRecord): List<String> =
        (listOfNotNull(message.attachmentPath) + message.attachments.map { it.path }).distinct()

    private fun deleteAttachments(messages: List<ChatMessageRecord>) {
        messages.flatMap { attachmentPaths(it) }.distinct().forEach { path ->
            runCatching { attachmentStore.delete(path) }
        }
    }

    private fun update(chatId: String, transform: (ChatRecord) -> ChatRecord) {
        val chats = readAll().toMutableList()
        val index = chats.indexOfFirst { it.id == chatId }
        require(index >= 0) { "Chat not found" }
        chats[index] = transform(chats[index])
        writeAll(chats)
    }

    private fun readAll(): List<ChatRecord> {
        val raw = preferences.getString(STORAGE_KEY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val messagesJson = item.optJSONArray("messages") ?: JSONArray()
                    val messages = buildList {
                        for (j in 0 until messagesJson.length()) {
                            val message = messagesJson.optJSONObject(j) ?: continue
                            add(ChatMessageRecord(
                                id = message.optString("id"),
                                role = message.optString("role"),
                                text = message.optString("text"),
                                createdAt = message.optLong("createdAt"),
                                attachmentPath = message.optString("attachmentPath").takeIf(String::isNotBlank),
                                attachmentMimeType = message.optString("attachmentMimeType").takeIf(String::isNotBlank),
                                feedback = message.optString("feedback"),
                                // Old records have no "attachments" key: optJSONArray returns null and
                                // the message loads exactly as before with an empty list. A record with
                                // only attachmentPath is NOT synthesized into the list.
                                attachments = ChatMessageAttachment.listFromJson(
                                    message.optJSONArray("attachments")
                                )
                            ))
                        }
                    }
                    add(ChatRecord(
                        id = item.optString("id"),
                        title = item.optString("title", "New chat"),
                        messages = messages,
                        updatedAt = item.optLong("updatedAt"),
                        pinned = item.optBoolean("pinned"),
                        projectId = item.optString("projectId").takeIf(String::isNotBlank)
                    ))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeAll(chats: List<ChatRecord>) {
        val array = JSONArray()
        chats.forEach { array.put(chatToJson(it)) }
        check(preferences.edit().putString(STORAGE_KEY, array.toString()).commit()) {
            "Could not save chat history"
        }
    }

    private fun chatToJson(chat: ChatRecord) = JSONObject()
        .put("id", chat.id)
        .put("title", chat.title)
        .put("updatedAt", chat.updatedAt)
        .put("pinned", chat.pinned)
        .put("projectId", chat.projectId)
        .put("messages", JSONArray().apply {
            chat.messages.forEach { message ->
                put(JSONObject()
                    .put("id", message.id)
                    .put("role", message.role)
                    .put("text", message.text)
                    .put("createdAt", message.createdAt)
                    .put("attachmentPath", message.attachmentPath)
                    .put("attachmentMimeType", message.attachmentMimeType)
                    .put("feedback", message.feedback)
                    .put("attachments", ChatMessageAttachment.listToJson(message.attachments)))
            }
        })

    companion object {
        private const val STORAGE_KEY = "chats.v1"
        private const val MAX_TITLE = 80
        // ROUND 2 ITEM 4: first THREE words, and "Greeting" for hi / hello. The 30-character cap stays
        // so a run of long words cannot overflow the header or the list row.
        private const val TOPIC_TITLE_WORDS = 3
        internal const val TOPIC_GREETING_TITLE = "Greeting"
        private const val SHORT_TITLE_CHARS = 30
    }
}
