// THE COMPOSER'S REAL LAYOUT BOUNDS, measured on the owner's own canvas.
//
// Everything here runs on the 1080 x 2400 px reference canvas: `w393dp-h873dp-440dpi` is 393 x 873 dp at
// 440 dpi, so Android renders 1 dp = 2.75 px - the factor every target in COMPOSER_TODO.md is converted
// with. A bound is asserted in dp (px / 2.75) with a half-dp tolerance, which is smaller than one of the
// owner's screen pixels, so a unit slip or a moved edge fails the build.
//
// What this file CANNOT show, stated instead of hidden: the keyboard-open state. Robolectric has no IME,
// so the composer is always in its resting (State A) form here. The open card's numbers are proven by the
// pure functions the layout calls (see ComposerHeightRuleTest) and by the owner's phone.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.OfflineResponder
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerGeometryUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The px-per-dp the owner's phone really uses. Kept local so the test states the fact it relies on. */
    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    // The chat screen with one finished exchange: the composer is then in its resting single row, which is
    // the state every closed-bar number in the owner's list is measured in.
    private fun openChatWithOneReply() {
        clearStore()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        val prompt = "Write a haiku about rain"
        repository.addMessage(chat.id, "user", prompt)
        repository.addMessage(chat.id, "assistant", OfflineResponder.script(prompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    private fun assertNear(expectedDp: Float, actualDp: Float, label: String) {
        org.junit.Assert.assertEquals(label, expectedDp, actualDp, 0.5f)
    }

    // A real pixel capture of one node, so an INK size (what the owner measures) is proven instead of a
    // layout box that only says where the icon was allowed to be.
    private fun capture(tag: String, name: String): Bitmap {
        val file = File(compose.activity.cacheDir, "composer-geometry-$name.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture $name was not written" }
    }

    /** Inclusive ink bounding box [left, top, right, bottom] inside a region, above a brightness floor. */
    private fun inkBox(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int, minBrightness: Int): IntArray {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in y0 until minOf(y1, bmp.height)) {
            for (x in x0 until minOf(x1, bmp.width)) {
                val pixel = bmp.getPixel(x, y)
                val sum = ((pixel shr 16) and 0xFF) + ((pixel shr 8) and 0xFF) + (pixel and 0xFF)
                if (sum / 3 >= minBrightness) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        return intArrayOf(left, top, right, bottom)
    }

    // ITEM 0. The outline change (item 5) must not have moved the card's OUTER edges.
    // Reference: 44 px side margin (16 dp) and 46 px of clearance under the card (item 3 says 48; the one
    // constant is 47 px, inside both). Measured from the app's own root node, so the display rounding
    // Robolectric applies (1080 px for 393 dp) cannot leak into the expectation.
    @Test
    fun item0TheCardOuterEdgesAreFortyFourPxSidesAnd47PxBelow() {
        openChatWithOneReply()

        val root = boundsDp("gratis_app_root")
        val card = boundsDp("composer_pill")

        assertNear(16f, card.left, "left margin dp (44 px at 2.75)")
        assertNear(16f, root.right - card.right, "right margin dp (44 px at 2.75)")
        assertNear(47f / pxPerDp, root.bottom - card.bottom, "bottom clearance dp (47 px at 2.75)")

        // The card's own width, in the owner's px: 1080 - 2 x 44 = 992 px.
        assertNear(992f, (card.right - card.left) * pxPerDp, "card width px")
    }

    // ITEM 8. The owner's numbers are ink sizes in SCREEN PX, so this measures ink in a real capture.
    // The plus is #ECECEC (236) and the placeholder text beside it is #A3A3A3 (163), so the 200 floor sees
    // the plus alone. The mic is #C8C8C8 (200) in a cell left of the white voice disc (which starts at
    // 865 px), so a 150 floor there sees the mic alone.
    @Test
    fun item8ThePlusAndTheMicInkAreTheOwnersPixelSizes() {
        openChatWithOneReply()
        val card = capture("composer_pill", "closed-bar")
        org.junit.Assert.assertTrue(
            "the captured closed bar is ${card.width} x ${card.height} px; expected about 992 x 155 px",
            card.width in 985..1000
        )

        val plus = inkBox(card, 20, 15, 140, card.height - 15, 200)
        org.junit.Assert.assertEquals("plus ink width px", 46f, (plus[2] - plus[0] + 1).toFloat(), 2f)
        org.junit.Assert.assertEquals("plus ink height px", 46f, (plus[3] - plus[1] + 1).toFloat(), 2f)

        val mic = inkBox(card, 725, 15, 845, card.height - 15, 150)
        org.junit.Assert.assertEquals("mic ink width px", 50f, (mic[2] - mic[0] + 1).toFloat(), 2f)
        org.junit.Assert.assertEquals("mic ink height px", 56f, (mic[3] - mic[1] + 1).toFloat(), 2f)
    }

    // ITEM 11. The pill's height and its two text paddings, measured on the real nodes. The pill is at
    // alpha 0 in the resting bar but it is always composed and laid out (it must be, or it could not fade
    // in without a new layout), so its geometry is readable here.
    @Test
    fun item11ThePillIs99PxTallWithA46PxAndA44PxTextPad() {
        openChatWithOneReply()

        val pill = boundsDp("model_picker")
        assertNear(99f / pxPerDp, pill.height, "pill height dp (99 px)")
        assertNear(36f, pill.height, "pill height dp")

        val name = boundsDp("model_pill_name")
        val effort = boundsDp("model_pill_effort")
        assertNear(46f / pxPerDp, name.left - pill.left, "text pad start dp (46 px)")
        assertNear(44f / pxPerDp, pill.right - effort.right, "text pad end dp (44 px)")
    }

    // ITEM 6. The closed bar's OUTER height, outline included, is the owner's 155 px.
    @Test
    fun item6TheClosedBarIs155PxTall() {
        openChatWithOneReply()
        val card = boundsDp("composer_pill")
        assertNear(155f / pxPerDp, card.height, "closed bar height dp (155 px)")
        assertNear(155f, card.height * pxPerDp, "closed bar height px")
    }

    // ITEM 7. The three circles are 99 px and sit 28 px from the card's OUTER bottom edge; in the closed
    // bar that also makes them 28 px from the outer top, i.e. centred. The pill is on the same row.
    @Test
    fun item7TheCirclesSit28PxFromBothOuterEdges() {
        openChatWithOneReply()
        val card = boundsDp("composer_pill")
        val plus = boundsDp("attach_file")
        val mic = boundsDp("mic_input")
        val disc = boundsDp("voice_mode")

        val circles = listOf("plus" to plus, "mic" to mic, "disc" to disc)
        for ((label, bounds) in circles) {
            assertNear(99f / pxPerDp, bounds.height, "$label height dp (99 px)")
            assertNear(28f / pxPerDp, card.bottom - bounds.bottom, "$label clearance below dp (28 px)")
            assertNear(28f / pxPerDp, bounds.top - card.top, "$label clearance above dp (28 px)")
        }

        // The pill sits on the same row as the circles.
        assertNear(plus.top, boundsDp("model_picker").top, "pill row top dp")
    }

    // ITEM 9. Where the words are in the CLOSED bar: x 212 for the first letter's ink, and a row centred
    // on the circles (77.5 px from the card's outer top). The open x 82 is that minus the measured 130 px
    // slide, so it is proven by the same two numbers.
    @Test
    fun item9ThePlaceholderSitsAtX212AndIsCentredOnTheCircles() {
        openChatWithOneReply()
        val card = boundsDp("composer_pill")
        val placeholder = boundsDp("composer_placeholder")

        // Layout origin 166.75 px inside the card (36.75 + 130), so the ink lands on x 212 of the screen.
        assertNear(
            166.75f / pxPerDp, placeholder.left - card.left,
            "placeholder origin inside the card dp (166.75 px)"
        )
        // The line box's centre is the circles' centre: 28 px + half of 99 px.
        assertNear(
            77.5f / pxPerDp, (placeholder.top + placeholder.bottom) / 2f - card.top,
            "placeholder centre dp (77.5 px from the outer top)"
        )

        // The two positions the owner measured, read off real ink: x 212 and the glyph top at 60 px.
        val bar = capture("composer_pill", "closed-bar-text")
        val ink = inkBox(bar, 150, 2, 600, bar.height - 2, 120)
        org.junit.Assert.assertEquals("placeholder ink left px", 212f, ink[0].toFloat(), 3f)
        org.junit.Assert.assertEquals("placeholder ink top px", 60f, ink[1].toFloat(), 3f)
    }

    // ITEM 10. The caret is drawn by hand, so it is measured in pixels: 5 x 66 px of #EDEDED with its left
    // edge just before the words. In the closed bar it is ALWAYS on, even though the field is not focused.
    @Test
    fun item10TheCaretIsFiveBySixtySixPxAndAlwaysVisibleWhenClosed() {
        openChatWithOneReply()
        val bar = capture("composer_pill", "closed-bar-caret")
        // The caret is #EDEDED (237) and the placeholder beside it is #A3A3A3 (163), so 210 sees only it.
        val caret = inkBox(bar, 180, 2, 250, bar.height - 2, 210)
        org.junit.Assert.assertEquals("caret width px", 5f, (caret[2] - caret[0] + 1).toFloat(), 2f)
        org.junit.Assert.assertEquals("caret height px", 66f, (caret[3] - caret[1] + 1).toFloat(), 2f)
        org.junit.Assert.assertEquals("caret left px", 210f, caret[0].toFloat(), 3f)
        org.junit.Assert.assertEquals("caret top px", 44.5f, caret[1].toFloat(), 3f)
    }

    // ITEM 2. A box that holds text never shrinks: with the keyboard down it keeps its FULL height (287 px
    // for one line) and there is no one-line "..." preview any more. Only an empty box morphs to the bar.
    @Test
    fun item2ABoxWithTextKeepsItsFullHeightWhenTheKeyboardIsDown() {
        openChatWithOneReply()
        val resting = boundsDp("composer_pill")
        assertNear(155f / pxPerDp, resting.height, "empty bar height dp (155 px)")

        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()

        val withText = boundsDp("composer_pill")
        assertNear(287f / pxPerDp, withText.height, "card height with text and no keyboard dp (287 px)")
        org.junit.Assert.assertTrue(
            "the one-line preview is still drawn; item 2 removed it",
            compose.onAllNodesWithTag("composer_preview").fetchSemanticsNodes().isEmpty()
        )
    }

    // ITEM 13. Enter makes a NEW LINE and does not send, and a 200-line paste is clamped to the six-line
    // card. Sending would clear the box and drop the card back to 155 px, so the height IS the proof.
    @Test
    fun item13EnterAddsALineAndTwoHundredPastedLinesClampAtSix() {
        openChatWithOneReply()

        compose.onNodeWithTag("chat_composer").performTextInput("first line")
        compose.waitForIdle()
        assertNear(287f / pxPerDp, boundsDp("composer_pill").height, "one line dp (287 px)")

        compose.onNodeWithTag("chat_composer").performTextInput("\nsecond line")
        compose.waitForIdle()
        assertNear(
            353f / pxPerDp, boundsDp("composer_pill").height,
            "two lines dp (287 + 66 px); a send would have cleared the box instead"
        )

        compose.onNodeWithTag("chat_composer").performTextInput("\n" + (1..200).joinToString("\n") { "line $it" })
        compose.waitForIdle()
        assertNear(
            617f / pxPerDp, boundsDp("composer_pill").height,
            "200 pasted lines clamp to the six-line card dp (287 + 5 x 66 px)"
        )
    }
}
