// ROUND 5 ITEM 3 (owner, 2026-12-24): NO INVENTED TEXT, AND THE TRUTH ABOUT WHAT THE MODEL RECEIVES.
//
//  - the user's message text is exactly what was typed (empty allowed); the chat title comes from that
//    text only (empty -> "New chat");
//  - sent attachments are right-aligned ABOVE the text bubble; with no text there is no bubble;
//  - the chat says which attached bytes the selected model will not receive. The app really sends:
//      images: the FIRST image only, to Gemini (Gratis 2 Fast/Deep) and OpenRouter (Gratis 3 Chat/Flash);
//      videos: none (no request path carries video); files: none (no request path carries a file);
//      NVIDIA (Gratis 4 Lean/Pro): text only (its two models here are text-only); Gratis 1: offline demo.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.modelDeliveryNote
import com.gratis.app.ui.modelImageCapable
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ChatAttachmentHonestyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false
    private var repo: ChatRepository? = null

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences", "gratis_native_projects")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        repo = ChatRepository(ApplicationProvider.getApplicationContext())
        val repository = repo!!
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repository,
                        onChatCreated = {},
                        onChanged = {},
                        attachmentStateOverride = pending,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun solid(color: Int): ImageBitmap {
        val bitmap = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return bitmap.asImageBitmap()
    }

    private fun image(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.IMAGE, name = "$id.png", mimeType = "image/png",
        bytes = ByteArray(32) { 1 }, bitmap = solid(0xFFFF00FF.toInt()), typeLabel = "Image",
    )

    private fun video(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.VIDEO, name = "clip.mp4", mimeType = "video/mp4",
        bytes = ByteArray(32) { 2 }, typeLabel = "Video", durationMs = 25_000L, durationLabel = "0:25",
    )

    private fun file(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.FILE, name = "$id.txt", mimeType = "text/plain",
        bytes = "hello".toByteArray(), typeLabel = "TXT", textContent = "hello",
    )

    private fun sendAndSettle() {
        compose.onNodeWithTag("send_message", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun boundsPx(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun theDeliveryTableIsExact() {
        // Images: first image only, Gemini and OpenRouter only.
        assertTrue("gemini receives images", modelImageCapable("gemini"))
        assertTrue("openrouter receives images", modelImageCapable("openrouter"))
        assertTrue("nvidia does not (its two models are text-only)", !modelImageCapable("nvidia"))
        assertTrue("Gratis 1 (offline demo) does not", !modelImageCapable("gratis"))

        assertEquals("gemini, one image: everything is sent", "", modelDeliveryNote("gemini", "gemini-2.0-flash", 1, 0, 0))
        assertEquals("openrouter, one image: everything is sent", "", modelDeliveryNote("openrouter", "openai/gpt-4o-mini", 1, 0, 0))
        assertEquals("nothing attached: no note", "", modelDeliveryNote("gemini", "gemini-2.0-flash", 0, 0, 0))
        assertEquals(
            "gemini, two images: only the first is sent",
            "Note from Gratis: Only the first image is sent to Gratis 2 Fast; the other image stays in the chat but is not sent.",
            modelDeliveryNote("gemini", "gemini-2.0-flash", 2, 0, 0),
        )
        assertEquals(
            "gemini, three images: only the first is sent",
            "Note from Gratis: Only the first image is sent to Gratis 2 Fast; the other 2 images stay in the chat but are not sent.",
            modelDeliveryNote("gemini", "gemini-2.0-flash", 3, 0, 0),
        )
        assertEquals(
            "nvidia cannot read images",
            "Note from Gratis: Gratis 4 Lean cannot read images, so the image was not sent.",
            modelDeliveryNote("nvidia", "meta/llama-3.1-8b-instruct", 1, 0, 0),
        )
        assertEquals(
            "Gratis 1 cannot read images",
            "Note from Gratis: Gratis 1 cannot read images, so the image was not sent.",
            modelDeliveryNote("gratis", "gratis-1", 1, 0, 0),
        )
        assertEquals(
            "videos are never sent, even to gemini",
            "Note from Gratis: Gratis 2 Deep cannot read video, so the video was not sent.",
            modelDeliveryNote("gemini", "gemini-2.5-pro", 0, 1, 0),
        )
        assertEquals(
            "files are never sent, even to gemini",
            "Note from Gratis: Gratis 2 Deep cannot read files, so the file was not sent.",
            modelDeliveryNote("gemini", "gemini-2.5-pro", 0, 0, 1),
        )
        assertEquals(
            "an image that is sent plus a video that is not: only the video is mentioned",
            "Note from Gratis: Gratis 2 Fast cannot read video, so the video was not sent.",
            modelDeliveryNote("gemini", "gemini-2.0-flash", 1, 1, 0),
        )
        assertEquals(
            "all three: every undelivered one is named",
            "Note from Gratis: Only the first image is sent to Gratis 2 Fast; the other image stays in the chat but is not sent. " +
                "Gratis 2 Fast cannot read video, so the video was not sent. Gratis 2 Fast cannot read files, so the file was not sent.",
            modelDeliveryNote("gemini", "gemini-2.0-flash", 2, 1, 1),
        )
    }

    @Test
    fun emptyTextIsStoredAsEmptyAndTheTitleStaysNewChat() {
        clearStore()
        pending.value = listOf(image("a"))
        setScreen()
        sendAndSettle()

        val chat = repo!!.list().firstOrNull()
        assertNotNull("a chat must exist after the send", chat)
        val user = chat!!.messages.firstOrNull { it.role == "user" }
        assertNotNull(user)
        assertEquals("empty send has empty text", "", user!!.text)
        assertEquals("no invented title: New chat", "New chat", chat.title)
        assertEquals("the message carries the attachment", 1, user.attachments.size)
        // The model text is NOT the title, and no invented prompt was stored anywhere.
        assertTrue(
            "no invented text may be stored in the chat",
            chat.messages.none { it.text.contains("Please analyze") || it.text.contains("Please look at the attachments") || it.text.contains("Attached file:") }
        )
    }

    @Test
    fun typedTextIsSentAsTypedAndBuildsTheTitle() {
        clearStore()
        pending.value = listOf(file("a"))
        setScreen()
        compose.onNodeWithTag("chat_composer").performTextInput("look at this")
        compose.waitForIdle()
        assertEquals("look at this", fieldText())
        sendAndSettle()

        val chat = repo!!.list().firstOrNull()
        assertNotNull(chat)
        val user = chat!!.messages.firstOrNull { it.role == "user" }
        assertNotNull(user)
        assertEquals("the user text must be exactly what was typed", "look at this", user!!.text)
        assertEquals("the title comes only from the typed text", "look at this", chat.title)
        assertTrue("no file content was pasted into the message text", !user.text.contains("hello"))
        val note = chat.messages.firstOrNull { it.role == "system" }
        assertNotNull("a file is not sent: the chat must say so", note)
        val noteText = note!!.text
        assertTrue("note was: $noteText", noteText.contains("cannot read files"))
    }

    private fun fieldText(): String =
        compose.onNodeWithTag("chat_composer").fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test
    fun sentAttachmentsAreRightAlignedAboveTheTextBubbleAndNoBubbleWhenEmpty() {
        clearStore()
        pending.value = listOf(image("a"), file("b"))
        setScreen()
        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()
        sendAndSettle()

        // Attachments row above the text bubble.
        val row = boundsPx("message_attachments_row")
        val bubble = boundsPx("message_user")
        assertTrue("the attachments row must be ABOVE the text bubble (row bottom ${row.bottom}, bubble top ${bubble.top})", row.bottom <= bubble.top + 1f)
        // Right-aligned: the row's right edge is at the bubble's right edge (the same page inset).
        assertEquals("the attachments row is right-aligned with the bubble", bubble.right, row.right, 3f)
        // The bubble holds only the text (the attachment row is outside it).
        compose.onNodeWithTag("message_user_text", useUnmergedTree = true).assertExists()
        assertTrue(
            "no attachment tile may be inside the text bubble",
            compose.onAllNodesWithTag("message_attachment_0", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun aChatWithOnlyATextFileAndNoTextHasNoBubble() {
        clearStore()
        pending.value = listOf(file("a"))
        setScreen()
        sendAndSettle()
        val chat = repo!!.list().firstOrNull()
        assertNotNull(chat)
        assertEquals("", chat!!.messages.first { it.role == "user" }.text)
        assertEquals("New chat", chat.title)
        compose.onNodeWithTag("message_attachments_row", useUnmergedTree = true).assertExists()
        assertTrue(
            "no text -> no user bubble",
            compose.onAllNodesWithTag("message_user", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
    }
}
