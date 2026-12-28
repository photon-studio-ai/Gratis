// ROUND 18 ITEM 2 (owner, 2026-12-28): THE FILE CARD.
//   - type badge: rounded rectangle 83 x 59 px, radius 22 (not a circle/oval), at 21 px left, 20 px top;
//   - name about 10 % smaller: 13.5 sp, line height 51 px (the size / X / name position stay as they are);
//   - border 2 px #555, clearly visible; pressing the card lights it grey;
//   - the sent-message file card is the SAME design without the X, and no longer shows "MARKDO".
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatMessageAttachment
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.AttachmentFilePressedKey
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ComposerAttachmentStrip
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var fileCardShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FileCardRound18Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun file(id: String, name: String = "notes.md", type: String = "MD") = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = name,
        mimeType = "text/markdown",
        bytes = "hello".toByteArray(),
        typeLabel = type,
        textContent = "hello",
    )

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "file-card-r18-${fileCardShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun rgb(bmp: Bitmap, x: Int, y: Int): Int = bmp.getPixel(x, y) and 0xFFFFFF

    private fun near(actual: Int, expected: Int, tol: Int = 14): Boolean {
        val ar = (actual shr 16) and 0xFF; val ag = (actual shr 8) and 0xFF; val ab = actual and 0xFF
        val er = (expected shr 16) and 0xFF; val eg = (expected shr 8) and 0xFF; val eb = expected and 0xFF
        return kotlin.math.abs(ar - er) <= tol && kotlin.math.abs(ag - eg) <= tol && kotlin.math.abs(ab - eb) <= tol
    }

    // ---- the composer's file card ----------------------------------------------------------------

    @Test
    fun theBadgeIsAn83By59RoundedRectangleAt21And20AndTheNameIs13AndAHalfSpWithA51PxLine() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().testTag("strip_host")) {
                    ComposerAttachmentStrip(
                        attachments = listOf(
                            file("f", "a-very-long-file-name-that-wraps-over-three-lines-and-more.md", "MD")
                        ),
                        removal = null,
                        onRemove = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        compose.waitForIdle()
        val tile = bounds("attachment_tile_f")
        val badge = bounds("attachment_file_type_f")
        val name = bounds("attachment_file_name_f")

        // Rounded rectangle 83 x 59 px (NOT a circle/oval: 83 != 59), 21 px left, 20 px top.
        assertEquals("badge width 83", 83f, badge.width, 2f)
        assertEquals("badge height 59", 59f, badge.height, 2f)
        assertEquals("badge left 21 px in", tile.left + 21f, badge.left, 2.5f)
        assertEquals("badge top 20 px in", tile.top + 20f, badge.top, 2.5f)
        assertEquals("badge is a rectangle, not an oval", false, badge.width == badge.height)
        // The badge bottom is above the name's first line (name position unchanged: y=90).
        assertEquals("name left 22 px in (unchanged)", tile.left + 22f, name.left, 2.5f)
        assertEquals("name top 90 px in (unchanged)", tile.top + 90f, name.top, 3f)

        // Name: 13.5 sp with a 51 px line height (measured from the text layout the Text really used).
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("attachment_file_name_f", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertEquals("name font size 13.5 sp", 13.5f, layout.layoutInput.style.fontSize.value, 0.1f)
        assertTrue("the long name wraps to more than one line", layout.lineCount >= 2)
        val lineStep = layout.getLineTop(1) - layout.getLineTop(0)
        assertEquals("name line height 51 px", 51f, lineStep, 3f)
    }

    @Test
    fun theBorderIs2PxOf555AndPressingTheCardLightsItGrey() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().testTag("strip_host")) {
                    ComposerAttachmentStrip(
                        attachments = listOf(file("f", "notes.md", "MD")),
                        removal = null,
                        onRemove = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        compose.waitForIdle()
        val tile = bounds("attachment_tile_f")
        val cx = tile.center.x
        val cy = tile.center.y

        // At rest: the 2 px #555 border is clearly visible on the left, right, top and bottom edges, and
        // the card has no fill (the page behind shows through the middle).
        val rest = capture()
        val borderLeft = rgb(rest, (tile.left + 1f).toInt(), (tile.top + 60f).toInt())
        val borderRight = rgb(rest, (tile.right - 2f).toInt(), (tile.top + 60f).toInt())
        val borderTop = rgb(rest, cx.toInt(), (tile.top + 1f).toInt())
        val borderBottom = rgb(rest, cx.toInt(), (tile.bottom - 2f).toInt())
        assertTrue("left border is #555 (was ${Integer.toHexString(borderLeft)})", near(borderLeft, 0x555555))
        assertTrue("right border is #555 (was ${Integer.toHexString(borderRight)})", near(borderRight, 0x555555))
        assertTrue("top border is #555 (was ${Integer.toHexString(borderTop)})", near(borderTop, 0x555555))
        assertTrue("bottom border is #555 (was ${Integer.toHexString(borderBottom)})", near(borderBottom, 0x555555))
        val restMiddle = rgb(rest, cx.toInt(), (tile.top + 130f).toInt())
        assertTrue("the card has no fill at rest (middle ${Integer.toHexString(restMiddle)})", !near(restMiddle, 0x3A3A3A, 6))

        // Press and hold: the card lights GREY (the press key is published and the pixels turn grey).
        // The clock is stepped frame by frame, the press state lands on a frame.
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.onNodeWithTag("attachment_tile_f", useUnmergedTree = true).performTouchInput { down(center) }
        compose.waitForIdle()
        repeat(8) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
        }
        val pressedFlag = compose.onNodeWithTag("attachment_tile_f", useUnmergedTree = true)
            .fetchSemanticsNode().config[AttachmentFilePressedKey]()
        assertTrue("the file card must report the pressed state", pressedFlag)
        val pressed = capture()
        val pressedMiddle = rgb(pressed, cx.toInt(), (tile.top + 130f).toInt())
        assertTrue("the pressed card lights grey #3A3A3A (was ${Integer.toHexString(pressedMiddle)})", near(pressedMiddle, 0x3A3A3A))
        assertTrue("the border stays #555 while pressed", near(rgb(pressed, (tile.left + 1f).toInt(), (tile.top + 60f).toInt()), 0x555555))

        // Release: the grey fill and the pressed flag go away.
        compose.onNodeWithTag("attachment_tile_f", useUnmergedTree = true).performTouchInput { cancel() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()
        val afterFlag = compose.onNodeWithTag("attachment_tile_f", useUnmergedTree = true)
            .fetchSemanticsNode().config[AttachmentFilePressedKey]()
        assertTrue("after release the file card is not pressed", !afterFlag)
        compose.mainClock.autoAdvance = true
        val after = capture()
        val afterMiddle = rgb(after, cx.toInt(), (tile.top + 130f).toInt())
        assertTrue("after release the grey fill is gone (middle ${Integer.toHexString(afterMiddle)})", !near(afterMiddle, 0x3A3A3A, 6))
    }

    // ---- the sent message's file card: same design without X, no "MARKDO" -------------------------

    @Test
    fun theSentFileCardIsTheSameDesignWithoutXAndShowsMDNotMARKDO() {
        clearStore()
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        val chat = repo.create("Files")
        repo.addMessage(
            chat.id, "user", "",
            attachments = listOf(
                ChatMessageAttachment(
                    "chat-file-1", "text/markdown", ChatMessageAttachment.KIND_FILE,
                    "a-very-long-file-name-that-wraps-over-lines.md", 5L
                )
            ),
        )
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = chat.id,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        val tile = bounds("message_attachment_0")
        assertEquals("sent file card is the same 264 x 264 card", 264f, tile.width, 2f)
        assertEquals("sent file card is the same 264 x 264 card", 264f, tile.height, 2f)

        // Badge: same 83 x 59 rounded rectangle at 21 / 20, reading the EXTENSION ("MD").
        val badge = bounds("message_attachment_badge_0")
        assertEquals("sent badge width 83", 83f, badge.width, 2f)
        assertEquals("sent badge height 59", 59f, badge.height, 2f)
        assertEquals("sent badge left 21 px in", tile.left + 21f, badge.left, 2.5f)
        assertEquals("sent badge top 20 px in", tile.top + 20f, badge.top, 2.5f)
        assertEquals(
            "the sent badge must read MD (the extension)",
            1, compose.onAllNodesWithText("MD", useUnmergedTree = true).fetchSemanticsNodes().size
        )
        // The old mime-derived "MARKDO" is gone.
        assertTrue(
            "the sent file card must NOT show MARKDO",
            compose.onAllNodesWithText("MARKDO", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
        // Name: 13.5 sp, left 22 px, y=90, without the extension ("notes"), at most 3 lines.
        val name = bounds("message_attachment_name_0")
        assertEquals("sent name left 22 px in", tile.left + 22f, name.left, 2.5f)
        assertEquals("sent name top 90 px in", tile.top + 90f, name.top, 3f)
        assertEquals("sent name width 220", 220f, name.width, 3f)
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("message_attachment_name_0", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals("sent name font size 13.5 sp", 13.5f, results.single().layoutInput.style.fontSize.value, 0.1f)
        assertEquals("sent name line step 51 px", 51f, results.single().getLineTop(1) - results.single().getLineTop(0), 3f)
        assertTrue(
            "the sent file card shows the name without the extension",
            compose.onAllNodesWithText("a-very-long-file-name-that-wraps-over-lines", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            "the sent file card must NOT show the .md extension in its name",
            compose.onAllNodesWithText("a-very-long-file-name-that-wraps-over-lines.md", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
        // NO X on the sent card.
        assertTrue(
            "the sent file card has no X",
            compose.onAllNodesWithTag("attachment_remove_touch_0", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
        // The 2 px #555 border is the same.
        val shot = capture()
        assertTrue(
            "sent card border is #555",
            near(rgb(shot, (tile.left + 1f).toInt(), (tile.top + 60f).toInt()), 0x555555)
        )
    }
}
