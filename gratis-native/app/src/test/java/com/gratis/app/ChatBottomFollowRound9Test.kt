// ROUND 9 ITEM 3 (owner, 2026-12-25): STAY AT THE BOTTOM WHEN THE COMPOSER OR KEYBOARD GROWS.
//
// Old bug: the chat list followed only message-size changes. Adding a photo grew the composer, and opening
// the keyboard shrank the list viewport, but the scroll position did not move: the last reply slid under
// the composer and the scroll-down arrow appeared (sitting over the message).
//
// This renders the REAL ChatScreen on a long seeded conversation. It scrolls to the end, then:
//   1. adds a photo (composer grows 270 px) and steps frames: no arrow in ANY frame; at the end the list is
//      at the end and the last reply is above the composer;
//   2. opens the keyboard (832 px) and steps frames: same;
//   3. scrolls the reader UP; then removes and re-adds the photo: the scroll value must not move and the
//      arrow must stay, because a reader who scrolled up is never yanked.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.theme.GratisTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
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
class ChatBottomFollowRound9Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ime = mutableStateOf(0)
    private val imeTarget = mutableStateOf(0)
    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false
    private var chatId = ""

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun seedLongChat(): ChatRepository {
        clearStore()
        val repository = ChatRepository(ApplicationProvider.getApplicationContext())
        val chat = repository.create()
        chatId = chat.id
        repeat(4) { round ->
            repository.addMessage(chat.id, "user", "Question $round about the long chat and its bottom behaviour.")
            repository.addMessage(
                chat.id,
                "assistant",
                "Answer $round keeps the conversation taller than the phone window so the list can scroll. " +
                    "Every sentence here wraps onto another line inside the page. " +
                    "The last reply is the one that must stay above the composer when the box grows. " +
                    "When the keyboard opens the page gets shorter and this list has to follow it. " +
                    "A reader who has scrolled up must not be pulled back down to the end. " +
                    "This is the end of answer $round and the conversation continues below it."
            )
        }
        return repository
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        val repository = seedLongChat()
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = chatId,
                        repository = repository,
                        onChatCreated = {},
                        onChanged = {},
                        imeOverridePx = ime.value,
                        imeTargetOverridePx = imeTarget.value,
                        attachmentStateOverride = pending,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun solidImage(): ImageBitmap {
        val bmp = Bitmap.createBitmap(214, 214, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF33AA55.toInt())
        return bmp.asImageBitmap()
    }

    private fun imageAttachment(id: String) = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.IMAGE,
        name = "$id.png",
        mimeType = "image/png",
        bytes = ByteArray(64) { 1 },
        bitmap = solidImage(),
        typeLabel = "Image",
    )

    private fun count(tag: String): Int =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun composerTop(): Float = boundsPx("composer_pill").top

    /** The last assistant reply's layout box (includes the action row and the disclaimer). */
    private fun lastAssistantBottom(): Float {
        val nodes = compose.onAllNodesWithTag("message_assistant", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("the seeded chat must have assistant replies", nodes.isNotEmpty())
        return nodes.last().boundsInRoot.bottom
    }

    private fun scrollValue(): Float {
        val node = compose.onNodeWithTag("chat_list", useUnmergedTree = true).fetchSemanticsNode()
        return node.config[SemanticsProperties.VerticalScrollAxisRange].value()
    }

    private fun scrollMax(): Float {
        val node = compose.onNodeWithTag("chat_list", useUnmergedTree = true).fetchSemanticsNode()
        return node.config[SemanticsProperties.VerticalScrollAxisRange].maxValue()
    }

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    private fun assertAtBottom(where: String) {
        val value = scrollValue()
        val max = scrollMax()
        near("$where: scroll must be at the end", max, value, 2f)
        assertEquals("$where: no scroll-down arrow at the end", 0, count("scroll_to_bottom"))
        val lastBottom = lastAssistantBottom()
        val top = composerTop()
        assertTrue(
            "$where: the last reply must end above the composer (reply bottom $lastBottom, composer top $top)",
            lastBottom <= top + 2f
        )
    }

    private fun stepFrames(frames: Int, check: (Int) -> Unit = {}) {
        repeat(frames) { i ->
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            check(i)
        }
    }

    @Test
    fun theListFollowsTheComposerAndKeyboardAtTheBottomAndStaysPutWhenScrolledUp() {
        setScreen()

        // An existing long chat opens at the top (B6): the jump disc is there, as before.
        assertEquals("a long chat opens at the top with the jump disc", 1, count("scroll_to_bottom"))

        // The reader jumps to the end.
        compose.onNodeWithTag("chat_list").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 200000f) }
        compose.waitForIdle()
        assertAtBottom("before adding a photo")
        val bottomTopBefore = composerTop()

        compose.mainClock.autoAdvance = false

        // ---- 1. ADD A PHOTO: the composer grows (animation ~150 ms) -----------------------------
        compose.runOnUiThread { pending.value = listOf(imageAttachment("a")) }
        stepFrames(24) { i ->
            assertEquals("photo add frame $i: no arrow while following the end", 0, count("scroll_to_bottom"))
        }
        assertAtBottom("after the photo grew the composer")
        val bottomTopWithPhoto = composerTop()
        assertTrue(
            "the composer must really have grown upward (before $bottomTopBefore, after $bottomTopWithPhoto)",
            bottomTopBefore - bottomTopWithPhoto >= 200f
        )

        // ---- 2. OPEN THE KEYBOARD: 832 px --------------------------------------------------------
        compose.runOnUiThread {
            ime.value = 832
            imeTarget.value = 832
        }
        stepFrames(24) { i ->
            assertEquals("keyboard frame $i: no arrow while following the end", 0, count("scroll_to_bottom"))
        }
        assertAtBottom("after the keyboard opened")
        assertTrue(
            "the composer must have risen with the keyboard",
            bottomTopWithPhoto - composerTop() >= 800f
        )

        // ---- 3. THE READER SCROLLS UP: the list must not be moved by later height changes ---------
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithTag("chat_list").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -600f) }
        compose.waitForIdle()
        val scrolledUpValue = scrollValue()
        assertTrue("the reader must really be above the end (value $scrolledUpValue, max ${scrollMax()})", scrolledUpValue <= scrollMax() - 300f)
        assertEquals("the jump disc appears when the reader is away from the end", 1, count("scroll_to_bottom"))

        compose.mainClock.autoAdvance = false

        // Remove the photo while scrolled up: the composer shrinks, viewport grows. The list stays put.
        compose.runOnUiThread { pending.value = emptyList() }
        stepFrames(24) { i ->
            near("photo remove frame $i: list must not move", scrolledUpValue, scrollValue(), 2f)
            assertEquals("photo remove frame $i: arrow stays while scrolled up", 1, count("scroll_to_bottom"))
        }
        near("after removing the photo the reader is still where they were", scrolledUpValue, scrollValue(), 2f)
        assertEquals("arrow still there after the shrink", 1, count("scroll_to_bottom"))

        // Re-add the photo while scrolled up: the composer grows again. The list still stays put.
        compose.runOnUiThread { pending.value = listOf(imageAttachment("b")) }
        stepFrames(24) { i ->
            near("photo add frame $i: list must not move", scrolledUpValue, scrollValue(), 2f)
            assertEquals("photo add frame $i: arrow stays while scrolled up", 1, count("scroll_to_bottom"))
        }
        near("after growing the composer the reader is still where they were", scrolledUpValue, scrollValue(), 2f)
        assertEquals("arrow still there after the growth", 1, count("scroll_to_bottom"))
        assertTrue(
            "the last reply is still not at the bottom while scrolled up",
            scrollMax() - scrollValue() > 300f
        )

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }
}
