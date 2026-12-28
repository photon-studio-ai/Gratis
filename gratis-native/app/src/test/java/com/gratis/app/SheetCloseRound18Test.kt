// ROUND 18 ITEM 1 (owner, 2026-12-28): SHEET CLOSING - X and Back.
// When the sheet closes with X (or Back) the chat behind is already in its final position and the
// keyboard stays closed: closing the file preview does not move the composer and does not focus the
// field. The close motion itself (27, 82, 97, 100 % down at 33 ms steps, dim gone by the second step) is
// covered in ModelMenuSheetTest / AddToChatMenuTest against the same shared host.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.theme.GratisTheme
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
class SheetCloseRound18Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun fileAttachment() = ComposerAttachment(
        id = "f",
        kind = ComposerAttachmentKind.FILE,
        name = "notes.md",
        mimeType = "text/markdown",
        bytes = "hello from notes".toByteArray(),
        typeLabel = "MD",
        textContent = "# Title\n\nhello from notes",
    )

    private fun boundsPx(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun exists(tag: String) =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun composerFocused(): Boolean =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true

    @Test
    fun closingTheFilePreviewLeavesTheChatInItsFinalPlaceAndTheKeyboardClosed() {
        clearStore()
        val ime = mutableStateOf(0)
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                        imeOverridePx = ime.value,
                        imeTargetOverridePx = ime.value,
                        initialAttachments = listOf(fileAttachment()),
                    )
                }
            }
        }
        compose.waitForIdle()
        assertTrue("the file card must be in the composer", exists("attachment_tile_f"))
        assertTrue("the field must not be focused before the preview opens", !composerFocused())
        val composerTopBefore = boundsPx("composer_pill").top

        // Tap the file card: the file preview sheet opens (focus is cleared, the keyboard stays down).
        compose.onNodeWithTag("attachment_tile_f", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        assertTrue("the file preview must be open", exists("preview_file_page"))
        val composerTopOpen = boundsPx("composer_pill").top
        assertEquals("opening the preview must not move the chat behind", composerTopBefore, composerTopOpen, 1f)

        // Close with X: the chat behind must already be in its final position and must not move on any
        // frame of the close, and the keyboard must stay closed (the field stays unfocused).
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        for (frame in 0 until 10) {
            if (frame > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            if (exists("composer_pill")) {
                assertEquals(
                    "the chat behind must stay in its final position at frame $frame of the close",
                    composerTopBefore,
                    boundsPx("composer_pill").top,
                    1f,
                )
            }
            assertTrue("the field must stay unfocused during the close (frame $frame)", !composerFocused())
        }
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        assertTrue("the preview must be gone after the close", !exists("preview_file_page"))
        assertTrue("the keyboard must stay closed after the close (field not focused)", !composerFocused())
        assertEquals("the chat is in its final position after the close", composerTopBefore, boundsPx("composer_pill").top, 1f)
        compose.mainClock.autoAdvance = true
    }
}
