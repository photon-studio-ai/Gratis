// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// Repository tests contain no screen geometry.
package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.ChatAttachmentStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatRepositoryTest {
    private fun repository() : ChatRepository {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_chats", Context.MODE_PRIVATE).edit().clear().commit()
        var tick = 100L
        var id = 0
        return ChatRepository(context, now = { tick++ }, newId = { "id-${id++}" })
    }

    @Test
    fun persistsMessagesAndSortsNewestFirst() {
        val store = repository()
        val first = store.create()
        val second = store.create()
        store.addMessage(first.id, "user", "First question")
        assertEquals(listOf(first.id, second.id), store.list().map { it.id })
        assertEquals("First question", store.get(first.id)?.title)
        assertEquals("First question", store.get(first.id)?.messages?.single()?.text)
    }

    @Test
    fun supportsRenamePinProjectAndDelete() {
        val store = repository()
        val chat = store.create()
        store.rename(chat.id, "A named chat")
        store.setPinned(chat.id, true)
        store.assignProject(chat.id, "project-1")
        val changed = store.get(chat.id)!!
        assertEquals("A named chat", changed.title)
        assertTrue(changed.pinned)
        assertEquals("project-1", changed.projectId)
        store.delete(chat.id)
        assertNull(store.get(chat.id))
    }

    @Test
    fun editRemovesSelectedMessageAndLaterReplies() {
        val store = repository()
        val chat = store.create()
        val first = store.addMessage(chat.id, "user", "first")
        store.addMessage(chat.id, "assistant", "reply")
        store.addMessage(chat.id, "user", "second")
        store.removeFromMessage(chat.id, first.id)
        assertTrue(store.get(chat.id)!!.messages.isEmpty())
        assertEquals("New chat", store.get(chat.id)!!.title)
    }

    @Test
    fun retryKeepsLastUserMessageAndRemovesLaterReplies() {
        val store = repository()
        val chat = store.create()
        val user = store.addMessage(chat.id, "user", "question")
        store.addMessage(chat.id, "assistant", "old answer")
        store.removeMessagesAfter(chat.id, user.id)
        assertEquals(listOf("question"), store.get(chat.id)!!.messages.map { it.text })
    }

    @Test
    fun createsUniqueChatAndMessageIdsAndExportsData() {
        val store = repository()
        val chat = store.create()
        val first = store.addMessage(chat.id, "user", "Hello")
        val second = store.addMessage(chat.id, "assistant", "Hi")
        assertNotEquals(first.id, second.id)
        assertTrue(store.exportJson().contains("Hello"))
        assertFalse(store.exportJson().contains("provider.gemini.key"))
    }

    @Test
    fun persistsImageAttachmentMetadataWithTheUserMessage() {
        val store = repository()
        val chat = store.create()
        val message = store.addMessage(
            chat.id,
            "user",
            "Describe this",
            attachmentPath = "chat-id/message-id.jpg",
            attachmentMimeType = "image/jpeg"
        )
        val restored = store.get(chat.id)!!.messages.single()
        assertEquals(message.id, restored.id)
        assertEquals("chat-id/message-id.jpg", restored.attachmentPath)
        assertEquals("image/jpeg", restored.attachmentMimeType)
    }

    @Test
    fun persistsAndClearsAssistantFeedback() {
        val store = repository()
        val chat = store.create()
        val answer = store.addMessage(chat.id, "assistant", "A useful answer")
        store.setMessageFeedback(chat.id, answer.id, "up")
        assertEquals("up", store.get(chat.id)!!.messages.single().feedback)
        store.setMessageFeedback(chat.id, answer.id, "down")
        assertEquals("down", store.get(chat.id)!!.messages.single().feedback)
        store.setMessageFeedback(chat.id, answer.id, "")
        assertEquals("", store.get(chat.id)!!.messages.single().feedback)
    }

    @Test
    fun removingMessagesAndDeletingChatsCleansPrivateImageFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val attachments = ChatAttachmentStore(context)
        val store = repository()
        val chat = store.create()
        val keptPath = attachments.save("chat-cleanup", "kept", byteArrayOf(1, 2), "image/jpeg")
        val removedPath = attachments.save("chat-cleanup", "removed", byteArrayOf(3, 4), "image/jpeg")
        val kept = store.addMessage(chat.id, "user", "Keep this", keptPath, "image/jpeg")
        store.addMessage(chat.id, "user", "Remove this", removedPath, "image/jpeg")

        store.removeMessagesAfter(chat.id, kept.id)
        assertTrue(attachments.read(keptPath)!!.contentEquals(byteArrayOf(1, 2)))
        assertNull(attachments.read(removedPath))

        val deletePath = attachments.save("chat-cleanup", "delete", byteArrayOf(5, 6), "image/jpeg")
        val secondChat = store.create()
        store.addMessage(secondChat.id, "user", "Delete this chat", deletePath, "image/jpeg")
        store.delete(secondChat.id)
        assertNull(attachments.read(deletePath))
    }

    @Test
    fun deleteAllRemovesEveryChat() {
        val store = repository()
        store.create()
        store.create()
        store.deleteAll()
        assertTrue(store.list().isEmpty())
    }
}
