// Multi-attachment storage and repository tests: several attachments survive a restart, old
// single-image records stay readable, and every file is deleted with its message or chat.
// No screen geometry is asserted here.
package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatAttachmentStore
import com.gratis.app.data.ChatMessageAttachment
import com.gratis.app.data.ChatRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatMessageAttachmentTest {
    private fun context(): Context = ApplicationProvider.getApplicationContext()

    // Clears stored chats so each test starts from an empty history and gets predictable ids.
    private fun cleanRepository(): ChatRepository {
        val context = context()
        context.getSharedPreferences("gratis_native_chats", Context.MODE_PRIVATE).edit().clear().commit()
        var tick = 100L
        var id = 0
        return ChatRepository(context, now = { tick++ }, newId = { "id-${id++}" })
    }

    @Test
    fun saveAnyStoresImageVideoAndTextFiles() {
        val store = ChatAttachmentStore(context())
        val imageBytes = byteArrayOf(1, 2, 3, 4)
        val videoBytes = ByteArray(64) { it.toByte() }
        val textBytes = "hello attachments".toByteArray()

        val imagePath = store.saveAny("attachments-chat", "image-1", imageBytes, "image/jpeg", "photo.jpg")
        val videoPath = store.saveAny("attachments-chat", "video-1", videoBytes, "video/mp4", "clip.mp4")
        val textPath = store.saveAny("attachments-chat", "file-1", textBytes, "text/plain", "notes.txt")

        assertTrue(imagePath.startsWith("attachments-chat/"))
        assertTrue(imagePath.endsWith(".jpg"))
        assertTrue(videoPath.endsWith(".mp4"))
        assertTrue(textPath.endsWith(".txt"))
        assertArrayEquals(imageBytes, store.readAny(imagePath))
        assertArrayEquals(videoBytes, store.readAny(videoPath))
        assertArrayEquals(textBytes, store.readAny(textPath))
        // The old single-image reader still works on an image written by saveAny.
        assertArrayEquals(imageBytes, store.read(imagePath))
    }

    @Test
    fun saveAnyRejectsEmptyAndOversizeAttachments() {
        val store = ChatAttachmentStore(context())

        var emptyRejected = false
        try {
            store.saveAny("attachments-chat", "empty", ByteArray(0), "video/mp4", "clip.mp4")
        } catch (_: IllegalArgumentException) {
            emptyRejected = true
        }
        assertTrue(emptyRejected)

        var oversizeRejected = false
        try {
            store.saveAny("attachments-chat", "big", ByteArray(11), "video/mp4", "clip.mp4", maxBytes = 10)
        } catch (_: IllegalArgumentException) {
            oversizeRejected = true
        }
        assertTrue(oversizeRejected)

        // Exactly at the caller's limit is accepted, and a smaller read limit refuses it.
        val limitPath = store.saveAny(
            "attachments-chat", "limit", ByteArray(10), "video/mp4", "clip.mp4", maxBytes = 10
        )
        assertArrayEquals(ByteArray(10), store.readAny(limitPath, maxBytes = 10))
        assertNull(store.readAny(limitPath, maxBytes = 9))
    }

    @Test
    fun saveAnyRefusesTraversalAndFallsBackToBinForUnknownTypes() {
        val store = ChatAttachmentStore(context())

        var traversalRejected = false
        try {
            store.saveAny("..", "escape", byteArrayOf(1), "text/plain", "notes.txt")
        } catch (_: IllegalArgumentException) {
            traversalRejected = true
        }
        assertTrue(traversalRejected)

        val fallbackPath = store.saveAny(
            "attachments-chat", "unknown", byteArrayOf(9), "application/octet-stream", "mystery.xyz"
        )
        assertTrue(fallbackPath.endsWith(".bin"))
        assertArrayEquals(byteArrayOf(9), store.readAny(fallbackPath))
    }

    @Test
    fun readAnyReturnsNullForMissingAndBadPaths() {
        val store = ChatAttachmentStore(context())
        assertNull(store.readAny(null))
        assertNull(store.readAny(""))
        assertNull(store.readAny("attachments-chat/missing.txt"))
        assertNull(store.readAny("../outside.txt"))
        assertNull(store.readAny("attachments-chat/../../outside.txt"))
        assertNull(store.readAny("/absolute/path.txt"))
    }

    @Test
    fun persistsSeveralAttachmentsThroughAFreshRepository() {
        val context = context()
        val attachments = ChatAttachmentStore(context)
        val imagePath = attachments.saveAny("chat-multi", "image-1", byteArrayOf(1, 2, 3), "image/jpeg", "photo.jpg")
        val videoPath = attachments.saveAny("chat-multi", "video-1", ByteArray(32) { 7.toByte() }, "video/mp4", "clip.mp4")
        val filePath = attachments.saveAny("chat-multi", "file-1", "notes".toByteArray(), "text/plain", "notes.txt")
        val list = listOf(
            ChatMessageAttachment(imagePath, "image/jpeg", ChatMessageAttachment.KIND_IMAGE, "photo.jpg", 3L),
            ChatMessageAttachment(videoPath, "video/mp4", ChatMessageAttachment.KIND_VIDEO, "clip.mp4", 32L, 4500L),
            ChatMessageAttachment(filePath, "text/plain", ChatMessageAttachment.KIND_FILE, "notes.txt", 5L)
        )
        val repository = cleanRepository()
        val chat = repository.create()
        repository.addMessage(chat.id, "user", "Look at these", attachments = list)

        // A brand-new repository instance reads the same SharedPreferences: this is the app-restart path.
        val reopened = ChatRepository(context, now = { 5000L }, newId = { "unused" })
        val restoredChat = reopened.get(chat.id)!!
        val restored = restoredChat.messages.single()

        assertEquals("Look at these", restored.text)
        assertEquals("Look at these", restoredChat.title)
        assertEquals(list, restored.attachments)
        assertEquals(3, restored.attachments.size)
        assertEquals(imagePath, restored.attachments[0].path)
        assertEquals("image/jpeg", restored.attachments[0].mimeType)
        assertEquals(ChatMessageAttachment.KIND_IMAGE, restored.attachments[0].kind)
        assertEquals("photo.jpg", restored.attachments[0].name)
        assertEquals(3L, restored.attachments[0].sizeBytes)
        assertNull(restored.attachments[0].durationMs)
        assertEquals("clip.mp4", restored.attachments[1].name)
        assertEquals(4500L, restored.attachments[1].durationMs ?: 0L)
        assertEquals(ChatMessageAttachment.KIND_VIDEO, restored.attachments[1].kind)
        assertEquals("notes.txt", restored.attachments[2].name)
        assertEquals(ChatMessageAttachment.KIND_FILE, restored.attachments[2].kind)
        // The legacy single-image fields mirror the first image.
        assertEquals(imagePath, restored.attachmentPath)
        assertEquals("image/jpeg", restored.attachmentMimeType)
        assertEquals(listOf(imagePath, videoPath, filePath), reopened.attachmentPaths(restored))
        assertArrayEquals(byteArrayOf(1, 2, 3), attachments.readAny(restored.attachments[0].path))
        assertArrayEquals("notes".toByteArray(), attachments.readAny(restored.attachments[2].path))
    }

    @Test
    fun attachmentsWithoutAnImageLeaveLegacyImageFieldsNull() {
        val context = context()
        val attachments = ChatAttachmentStore(context)
        val videoPath = attachments.saveAny("chat-no-image", "video", ByteArray(8), "video/mp4", "clip.mp4")
        val filePath = attachments.saveAny("chat-no-image", "file", "data".toByteArray(), "text/plain", "notes.txt")
        val list = listOf(
            ChatMessageAttachment(videoPath, "video/mp4", ChatMessageAttachment.KIND_VIDEO, "clip.mp4", 8L, 1000L),
            ChatMessageAttachment(filePath, "text/plain", ChatMessageAttachment.KIND_FILE, "notes.txt", 4L)
        )
        val repository = cleanRepository()
        val chat = repository.create()
        val message = repository.addMessage(chat.id, "user", "Just a video and a file", attachments = list)

        assertNull(message.attachmentPath)
        assertNull(message.attachmentMimeType)
        assertEquals(list, message.attachments)

        val restored = ChatRepository(context).get(chat.id)!!.messages.single()
        assertNull(restored.attachmentPath)
        assertNull(restored.attachmentMimeType)
        assertEquals(list, restored.attachments)
    }

    @Test
    fun legacySingleImageRecordStillReadsBackWithEmptyAttachments() {
        val context = context()
        val attachments = ChatAttachmentStore(context)
        val path = attachments.save("chat-legacy", "legacy-image", byteArrayOf(4, 5, 6), "image/jpeg")
        val repository = cleanRepository()
        val chat = repository.create()
        repository.addMessage(chat.id, "user", "Old style", path, "image/jpeg")

        val restored = ChatRepository(context).get(chat.id)!!.messages.single()
        assertEquals(path, restored.attachmentPath)
        assertEquals("image/jpeg", restored.attachmentMimeType)
        assertEquals("Old style", restored.text)
        assertTrue(restored.attachments.isEmpty())

        // A record written by the older app has no "attachments" key at all; it must still load, and the
        // legacy path must NOT be synthesized into the list.
        val legacy = JSONArray().put(
            JSONObject()
                .put("id", "legacy-chat")
                .put("title", "Legacy")
                .put("updatedAt", 1L)
                .put("pinned", false)
                .put(
                    "messages",
                    JSONArray().put(
                        JSONObject()
                            .put("id", "legacy-message")
                            .put("role", "user")
                            .put("text", "Old record")
                            .put("createdAt", 2L)
                            .put("attachmentPath", path)
                            .put("attachmentMimeType", "image/jpeg")
                            .put("feedback", "")
                    )
                )
        )
        context.getSharedPreferences("gratis_native_chats", Context.MODE_PRIVATE)
            .edit().putString("chats.v1", legacy.toString()).commit()
        val loaded = ChatRepository(context).get("legacy-chat")!!
        val message = loaded.messages.single()
        assertEquals(path, message.attachmentPath)
        assertEquals("image/jpeg", message.attachmentMimeType)
        assertEquals("Old record", message.text)
        assertTrue(message.attachments.isEmpty())
    }

    @Test
    fun deletingAChatRemovesEveryAttachmentFile() {
        val context = context()
        val attachments = ChatAttachmentStore(context)
        val repository = cleanRepository()
        val chat = repository.create()
        val imagePath = attachments.saveAny("chat-delete", "image", byteArrayOf(1), "image/jpeg", "photo.jpg")
        val videoPath = attachments.saveAny("chat-delete", "video", byteArrayOf(2), "video/mp4", "clip.mp4")
        val filePath = attachments.saveAny("chat-delete", "file", byteArrayOf(3), "text/plain", "notes.txt")
        repository.addMessage(
            chat.id,
            "user",
            "Delete me",
            attachments = listOf(
                ChatMessageAttachment(imagePath, "image/jpeg", ChatMessageAttachment.KIND_IMAGE, "photo.jpg", 1L),
                ChatMessageAttachment(videoPath, "video/mp4", ChatMessageAttachment.KIND_VIDEO, "clip.mp4", 1L, 2000L),
                ChatMessageAttachment(filePath, "text/plain", ChatMessageAttachment.KIND_FILE, "notes.txt", 1L)
            )
        )

        repository.delete(chat.id)

        assertNull(repository.get(chat.id))
        assertNull(attachments.readAny(imagePath))
        assertNull(attachments.readAny(videoPath))
        assertNull(attachments.readAny(filePath))
    }

    @Test
    fun removingAMessageDeletesItsFilesAndKeepsTheOthers() {
        val context = context()
        val attachments = ChatAttachmentStore(context)
        val repository = cleanRepository()
        val chat = repository.create()
        val keptPath = attachments.saveAny("chat-remove", "kept", byteArrayOf(1), "image/jpeg", "kept.jpg")
        val removedImage = attachments.saveAny("chat-remove", "removed-image", byteArrayOf(2), "image/png", "gone.png")
        val removedFile = attachments.saveAny("chat-remove", "removed-file", byteArrayOf(3), "text/plain", "gone.txt")
        val kept = repository.addMessage(chat.id, "user", "Keep this", keptPath, "image/jpeg")
        val removed = repository.addMessage(
            chat.id,
            "user",
            "Remove this",
            attachments = listOf(
                ChatMessageAttachment(removedImage, "image/png", ChatMessageAttachment.KIND_IMAGE, "gone.png", 1L),
                ChatMessageAttachment(removedFile, "text/plain", ChatMessageAttachment.KIND_FILE, "gone.txt", 1L)
            )
        )

        repository.removeFromMessage(chat.id, removed.id)

        assertArrayEquals(byteArrayOf(1), attachments.readAny(keptPath))
        assertNull(attachments.readAny(removedImage))
        assertNull(attachments.readAny(removedFile))
        assertEquals(listOf(kept.id), repository.get(chat.id)!!.messages.map { it.id })
    }

    @Test
    fun removeMessagesAfterDeletesLaterAttachmentFiles() {
        val context = context()
        val attachments = ChatAttachmentStore(context)
        val repository = cleanRepository()
        val chat = repository.create()
        val keptPath = attachments.saveAny("chat-after", "kept", byteArrayOf(1), "image/jpeg", "kept.jpg")
        val laterPath = attachments.saveAny("chat-after", "later", byteArrayOf(2), "video/mp4", "later.mp4")
        val kept = repository.addMessage(
            chat.id,
            "user",
            "Keep this",
            attachments = listOf(
                ChatMessageAttachment(keptPath, "image/jpeg", ChatMessageAttachment.KIND_IMAGE, "kept.jpg", 1L)
            )
        )
        repository.addMessage(
            chat.id,
            "assistant",
            "Later reply",
            attachments = listOf(
                ChatMessageAttachment(laterPath, "video/mp4", ChatMessageAttachment.KIND_VIDEO, "later.mp4", 1L, 3000L)
            )
        )

        repository.removeMessagesAfter(chat.id, kept.id)

        assertArrayEquals(byteArrayOf(1), attachments.readAny(keptPath))
        assertNull(attachments.readAny(laterPath))
        assertEquals(listOf(kept.id), repository.get(chat.id)!!.messages.map { it.id })
    }
}
