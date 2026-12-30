// ROUND 5 ITEM 1 (owner, 2026-12-24): THE TEXT FIELD WITH ATTACHMENTS.
//
// The box is three rows: thumbnails, text field, buttons. The field is ALWAYS there and editable, with
// 0, 1 or 3 files; typing survives adding and removing files; after a pick the field takes focus. The
// owner's numbers: one line + attachment -> box 572 px tall (x 44..1036 outer; the owner's 45..1035 is
// the fill inside the 2 px outline), thumbnails 22..286 from the box top, text centre 363, button
// centres 495. All read from the real ChatScreen / VoiceComposer at 1080 x 2400 (1 dp = 2.75 px).
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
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
class ComposerAttachmentFieldUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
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
        val bitmap = android.graphics.Bitmap.createBitmap(264, 264, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return bitmap.asImageBitmap()
    }

    private fun file(id: String): ComposerAttachment = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = "$id.txt",
        mimeType = "text/plain",
        bytes = "hello".toByteArray(),
        typeLabel = "TXT",
        textContent = "hello",
    )

    private fun image(id: String, color: Int): ComposerAttachment = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.IMAGE,
        name = "$id.png",
        mimeType = "image/png",
        bytes = ByteArray(32) { 1 },
        bitmap = solid(color),
        typeLabel = "Image",
    )

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun fieldText(): String =
        compose.onNodeWithTag("chat_composer").fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 2f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    @Test
    fun theFieldExistsAndAcceptsTextWithZeroOneAndThreeFiles() {
        clearStore()
        setScreen()

        // 0 files: the field is there, empty, with the "Ask Gratis" hint.
        compose.onNodeWithTag("chat_composer").assertIsDisplayed()
        compose.onNodeWithText("Ask Gratis", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        assertEquals("typed text with 0 files", "hello", fieldText())

        // 1 file: the field is STILL there, STILL visible, and keeps the typed text.
        compose.runOnUiThread { pending.value = listOf(file("a")) }
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").assertIsDisplayed()
        assertEquals("the typed text must survive adding the first file", "hello", fieldText())
        val box1 = boundsPx("composer_pill")
        val field1 = boundsPx("chat_composer")
        assertNear("field top from box with 1 file", 330f, field1.top - box1.top, 3f)
        assertNear("field height (one line)", 66f, field1.height, 2f)
        assertNear("text centre from box top", 363f, field1.center.y - box1.top, 3f)

        // 3 files (one image + two files): the field is still there and still editable.
        compose.runOnUiThread {
            pending.value = pending.value + listOf(image("b", 0xFFFF00FF.toInt()), file("c"))
        }
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").assertIsDisplayed()
        assertEquals("the typed text must survive adding more files", "hello", fieldText())
        compose.onNodeWithTag("chat_composer").performTextInput(" world")
        compose.waitForIdle()
        assertEquals("the field must accept more text with 3 files", "hello world", fieldText())
        val box3 = boundsPx("composer_pill")
        val field3 = boundsPx("chat_composer")
        assertNear("field top from box with 3 files", 330f, field3.top - box3.top, 3f)
        assertNear("box height with 3 files is still 572", 572f, box3.height, 2f)
    }

    @Test
    fun textSurvivesAddingAndRemovingFiles() {
        clearStore()
        setScreen()
        compose.onNodeWithTag("chat_composer").performTextInput("keep this")
        compose.waitForIdle()
        assertEquals("keep this", fieldText())

        // add 2 files
        compose.runOnUiThread { pending.value = listOf(image("a", 0xFF00FFFF.toInt()), file("b")) }
        compose.waitForIdle()
        assertEquals("text after adding 2 files", "keep this", fieldText())

        // remove the first
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("text after removing one file", "keep this", fieldText())

        // remove the last: the box collapses to the two-row bar, the field is still there with the text
        compose.onNodeWithTag("attachment_remove_touch_b", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        // ROUND 21 ITEM 3: the box holds during the 130 ms card/X beat and finishes shrinking by 270 ms.
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("text after removing the last file", "keep this", fieldText())
        compose.onNodeWithTag("chat_composer").assertIsDisplayed()
        // A box that holds text keeps its open one-line height (287) when the keyboard is down: top 1881.
        assertNear("box top back to the one-line text box after the last removal", 1881f, boundsPx("composer_pill").top, 3f)
    }

    @Test
    fun theBoxIsThreeRowsWithTheOwnersBounds() {
        clearStore()
        // 1 file present at start: the box is already the three-row box.
        pending.value = listOf(image("a", 0xFFFF00FF.toInt()))
        setScreen()

        val box = boundsPx("composer_pill")
        assertNear("box left", 44f, box.left, 2f)
        assertNear("box right", 1036f, box.right, 2f)
        assertNear("box height (one line + attachment)", 572f, box.height, 2f)
        assertNear("box top at rest (2168 - 572)", 1596f, box.top, 2f)
        assertNear("box bottom (2168)", 2168f, box.bottom, 2f)

        // Row 1: the thumbnails 22..286 from the box top.
        val tile = boundsPx("attachment_tile_a")
        assertNear("thumbnail top from box top", 22f, tile.top - box.top, 2f)
        assertNear("thumbnail bottom from box top", 286f, tile.bottom - box.top, 2f)
        assertNear("thumbnail left from box left", 21f, tile.left - box.left, 2f)

        // Row 2: the text field, 66 px tall, centre 363 from the box top; editable and in its open x.
        val field = boundsPx("chat_composer")
        assertNear("text field top from box top", 330f, field.top - box.top, 3f)
        assertNear("text field height", 66f, field.height, 2f)
        assertNear("text centre from box top", 363f, field.center.y - box.top, 3f)
        // x 82 = the open field's first-letter line (box left 44 + 36.75 px inset ~ 81).
        assertNear("text field left from box left", 36.75f, field.left - box.left, 2f)

        // Row 3: the buttons, 99 px, centres 495 from the box top.
        val plus = boundsPx("attach_file")
        assertNear("button height", 99f, plus.height, 2f)
        assertNear("button centre from box top", 494.5f, plus.center.y - box.top, 2f)
        val send = boundsPx("send_message")
        assertNear("send centre from box top", 494.5f, send.center.y - box.top, 2f)
        assertNear("send width", 99f, send.width, 2f)

        // The field is genuinely on top of the buttons: it is editable with the file attached.
        compose.onNodeWithTag("chat_composer").performTextInput("typed")
        compose.waitForIdle()
        assertEquals("typed", fieldText())
        // A second line grows the box by 66 px and moves the text block, buttons stay at the bottom.
        compose.onNodeWithTag("chat_composer").performTextInput("\nsecond")
        compose.waitForIdle()
        val boxTwo = boundsPx("composer_pill")
        assertNear("two lines: box height grows by 66", 638f, boxTwo.height, 3f)
        assertNear("two lines: box top rises by 66", 1530f, boxTwo.top, 3f)
        val sendTwo = boundsPx("send_message")
        assertNear("buttons stay 494.5 from the box top? no - pinned to the bottom", 638f - 77.5f, sendTwo.center.y - boxTwo.top, 3f)
    }

    @Test
    fun theFocusRequestTokenFocusesTheField() {
        clearStore()
        val token = mutableStateOf(0)
        var contentSet = false
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF181818))
                        .padding(horizontal = composerDpFromPx(44f).dp)
                        .padding(bottom = composerDpFromPx(46f).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(
                        onSend = {},
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = {},
                        focusRequestToken = token.value,
                    )
                }
            }
        }
        compose.waitForIdle()
        // Token 0: the composer never asks for focus (the locked behaviour).
        compose.onNodeWithTag("chat_composer").assertIsNotFocused()
        // A new token: the field takes focus (the keyboard request is the composer's own show() call,
        // which a JVM test cannot see - see the NOT VERIFIED note).
        compose.runOnUiThread { token.value = 1 }
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").assertIsFocused()
    }
}
