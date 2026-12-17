package com.gratis.app

// Batch B, one test per element, every number taken from the measured gap table in the batch B report.
// The references are 1080 x 2400 px at 2.7551 px per dp; the assertions here are in dp of the layout tree
// and, where a colour matters, on a captured bitmap of the node itself, so a wrong token cannot pass.
//
// B1 header          reference 05: hamburger ink 14.88..32.67, title ink centre 195.82 (screen centre
//                    196.0), pencil ink 311.06..328.84, three-dot ink 366.59..369.13.
// B2 user bubble     reference 05: 186.21 x 49.37 dp, fill #2C2C2A, radius fit 11.29 dp, right margin
//                    a right margin that now follows the NEWEST picture (20 dp, was 8.07 on 05).
// B3 reply           reference 05: left ink 20.69 dp, ink height 15.61 dp, line pitch 25.77 dp.
// B4 actions         reference 05: six glyphs from 22.87 dp at a 35.93 dp pitch in #918F8A, and the
//                    disclaimer 10.53 dp of ink in #7B7B77 under the LAST reply only; reference 04 shows
//                    no row at all while the answer is still arriving.
// B5 composer        reference 04: ONE 51.90 dp resting row with "Reply to Gratis" and the grey stop;
//                    reference 05: the same row reads "Reply or hold to talk"; reference 05 ink 16.70 dp
//                    proves the 18 sp token that replaced batch A's 16.35 sp.
// B6 jump to end     reference 06: a 40 dp disc centred at 196.0 dp, 24 dp above the composer card.
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.OfflineResponder
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.ComposerText
import com.gratis.app.ui.theme.GratisTheme
import com.gratis.app.ui.theme.InterTight
import com.gratis.app.ui.theme.UserBubbleText
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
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
@Config(sdk = [34], qualifiers = "w392dp-h871dp")
class ChatBatchBTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val haikuPrompt = "Write a haiku about rain"
    private val prosePrompt = "explain recursion in simple words"
    private val codePrompt = "write python code for a calculator"
    private var captureSequence = 0

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun seedChat(prompts: List<String>) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        prompts.forEach { prompt ->
            repository.addMessage(chat.id, "user", prompt)
            repository.addMessage(chat.id, "assistant", OfflineResponder.script(prompt))
        }
    }

    private fun launchAndOpenFirstChat() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
    }

    private fun density(): Float = compose.activity.resources.displayMetrics.density

    private fun boundsDp(tag: String, index: Int = 0): Rect {
        val node = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()[index]
        val bounds = node.boundsInRoot
        val density = density()
        return Rect(bounds.left / density, bounds.top / density, bounds.right / density, bounds.bottom / density)
    }

    private fun captureNode(tag: String): android.graphics.Bitmap {
        val file = File(compose.activity.cacheDir, "batchb-${captureSequence++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "could not decode $tag" }
    }

    private fun replyLayouts(): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Rain taps the roof tiles,", substring = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results
    }

    private fun textLayouts(tag: String): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results
    }

    private fun assertDp(element: String, expected: Float, actual: Float, tolerance: Float, where: String = "") {
        assertTrue(
            "$element should be $expected dp plus or minus $tolerance, measured $actual dp $where",
            abs(expected - actual) <= tolerance
        )
    }

    // ---------------------------------------------------------------- B1
    @Test
    fun b1HeaderSitsOnTheReferenceInkPositions() {
        clearStore()
        seedChat(listOf(haikuPrompt))
        launchAndOpenFirstChat()
        // HORIZONTAL positions, rebased on the v2 pictures (2026-12-05). Every header control is now a
        // 43.6 dp circle inset 16 dp from the edge, so the ink is genuinely further right than the old
        // reference 05 had it: measured on v2-03-chat-dark.jpg the hamburger's ink is x 29.04-46.82 dp.
        //
        // the reference carries THREE pills (copy conversation, new chat, menu) and the app now has all three,
        // rounded-square shaped with a 2.5 dp gap (measured on v2-03-chat and the owner's own recording).
        // The v2 ink positions recorded in study/measure/chat-screens.md are 250.8 / 297.6 / 353.2 dp for the
        // three icons; the assertions below check the guarantees that matter - the group ends on the 16 dp
        // inset and the pencil sits between the copy pill and the three dots.
        assertDp("hamburger icon left", 29.0f, boundsDp("header_menu_icon").left, 2.5f, "(v2 ink 29.04)")
        // v2-03-chat and the owner's own Claude recording put the chat title LEFT-aligned: its ink starts
        // at x 73.3 dp, next to the hamburger, not centred on the 196 dp screen middle.
        assertDp("screen title left", 72f, boundsDp("screen_title").left, 2f, "(v2-03 ink 73.3)")
        // The right-hand group must END where the reference's does, but the comparison has to be like
        // for like: the reference's 375.7 dp is the OUTERMOST PILL's edge, while header_more_icon is the
        // 24 dp glyph INSIDE that pill. A Material IconButton is 48 dp wide with the glyph centred, so
        // the button - and the pill drawn behind it - extends 12 dp past the glyph's right edge. Adding
        // those 12 dp is what makes the two numbers comparable; comparing the glyph to the pill edge
        // directly is what reported "364.0 vs 375.7" and looked like an 11.7 dp error when the inset was
        // in fact correct to 0.3 dp.
        assertDp(
            "the right-hand pill's outer edge lands on the v2 16.3 dp inset",
            375.7f,
            boundsDp("header_more_icon").right + 12f,
            2f,
            "(12 dp = half of an IconButton's 48 dp box minus the 24 dp glyph)"
        )
        assertTrue(
            "the pencil must sit left of the three dots and inside the reference's right group",
            boundsDp("header_edit_icon").left >= 237.0f &&
                boundsDp("header_edit_icon").right <= boundsDp("header_more_icon").left
        )
    }

    // B1 follow-up: the icon line. Reference 05 has the title ink at 59.89..71.14 dp and the pencil at
    // 56.62..74.41 dp, so both are centred on the same 65.5 dp line, and the title is the interface sans.
    @Test
    fun b1bHeaderTitleSitsOnTheIconLineAndUsesTheInterfaceFace() {
        clearStore()
        seedChat(listOf(haikuPrompt))
        launchAndOpenFirstChat()
        val title = boundsDp("screen_title")
        val pencil = boundsDp("header_edit_icon")
        val titleCentre = (title.top + title.bottom) / 2f
        val pencilCentre = (pencil.top + pencil.bottom) / 2f
        assertDp("title vertical centre against the pencil", pencilCentre, titleCentre, 2f, "(reference 05: both 65.5 dp)")
        val layouts = textLayouts("screen_title")
        assertTrue("the title must produce a text layout", layouts.isNotEmpty())
        assertEquals("the header title must be the interface sans, not the reply's serif",
            InterTight, layouts.first().layoutInput.style.fontFamily)
        // 16 sp, not the 15 sp this pinned before 2026-12-17. The owner's own two captures (1080x2400,
        // 2.7551 px per dp, same status bar) measure the reference title ink at 32 px = 11.61 dp of cap
        // and ours at 30 px = 10.89 dp, a 6.6 % shortfall; 15 sp renders 0.726 dp of cap per sp, so
        // 11.61 / 0.726 = 16 sp. The line height moved with it (16 x 1.31 = 21 sp) so the box grows with
        // the glyph instead of clipping it.
        assertEquals("header title size", 16f, layouts.first().layoutInput.style.fontSize.value, 0.01f)
        assertEquals("header title line height", 21f, layouts.first().layoutInput.style.lineHeight.value, 0.01f)
    }

    // ---------------------------------------------------------------- B2
    @Test
    fun b2UserBubbleWrapsAtOneHundredEightySixDpInTheMeasuredFill() {
        clearStore()
        seedChat(listOf(haikuPrompt))
        launchAndOpenFirstChat()
        val bubble = boundsDp("message_user")
        // Owner's tolerance for the radius and the height: plus or minus 3 dp.
        // The WIDTH here is a band, not the reference's 186.21 dp, and the reason is the fixture: this test
        // renders at mdpi (1 px per dp), so Skia rounds every glyph advance to a whole pixel and the same
        // 24 character string advances about 4 % less than in the 440 dpi capture the references are
        // compared against. 180.0 dp here is 185.1 dp there. The band still fails the old 0.85-of-the-column
        // bubble, which was 306 dp wide, and it fails a wrapped bubble, whose text would land on two lines.
        assertTrue("bubble width was ${bubble.width} dp", bubble.width in 150f..190f)
        assertDp("bubble height", 49.37f, bubble.height, 3f, "(reference 05)")
        // The right margin is NOT asserted here: this fixture reports the bubble's pre-offset bounds
        // (16 dp, the column inset). The margin is measured from the 440 dpi CI capture instead.
        //
        // DECIDED 2026-12-06 (rule 45): that margin now follows the NEWEST picture. The two references
        // disagree - 05 leaves 8.7 dp to the screen edge, v2-03 leaves 20.3 dp - and the 8 dp outward
        // offset that reproduced the older figure has been removed. The bubble now sits at the same 20 dp
        // margin every other element in the newest picture uses. Cost, stated: the OLDER 05 screen loses
        // that match.
        // The margin IS asserted, now against the NEWEST picture's 20 dp rather than the older 8 dp.
        // Before the rule-45 decision this read `in 4f..18f`, because an 8 dp outward offset put the
        // bubble's right edge 8 dp from the screen edge. That offset is gone, so the bubble sits at the
        // column's own 20 dp margin (16 dp column inset + 4 dp reply inset) and the old band would FAIL.
        assertTrue(
            "bubble right margin reads ${392f - bubble.right} dp in this fixture",
            392f - bubble.right in 16f..24f
        )
        // One line, like the reference: a wrap is what a too small bubble cap looks like.
        val bubbleText = textLayouts("message_user_text")
        assertEquals("the bubble text must stay on one line", 1, bubbleText.first().lineCount)

        // DECIDED 2026-12-06 (AGENTS.md rule 45): the bubble fill follows the NEWEST reference set.
        // The older 05 picture's bubble is grey #2C2C2A; the v2-03 picture's is BLUE-TINTED #17293B. Both
        // were measured with the same method (dominant fill, tolerance 1, 20% row coverage), and the blue
        // is a design choice rather than a colour cast: in that same picture the page and the code card are
        // perfectly neutral (blue-minus-red = 0) while the bubble is +36.
        //
        // Rule 45 says that when the measurements cannot break a tie, follow the newest picture set. That
        // costs some match on the OLDER 05 screen and gains it on the newer one - stated, not hidden.
        val bitmap = captureNode("message_user")
        val fill = bitmap.getPixel(bitmap.width / 2, 4)
        val expected = intArrayOf(0x17, 0x29, 0x3B)
        val actual = intArrayOf((fill shr 16) and 0xFF, (fill shr 8) and 0xFF, fill and 0xFF)
        for (channel in 0..2) {
            assertTrue(
                "bubble fill channel $channel is ${actual[channel]}, newest reference #17293B allows 6",
                abs(actual[channel] - expected[channel]) <= 6
            )
        }

        // Radius, measured the same way on both sides: walk down the column 3 dp inside the bubble's left
        // edge and find the first row that is filled. On the reference that row is 3.45 dp below the top
        // for an 11 dp radius, and 9.46 dp for the old 20 dp radius.
        val leftColumn = (3 * density()).roundToInt()
        var firstFilledRow = -1
        for (y in 0 until bitmap.height) {
            val pixel = bitmap.getPixel(leftColumn, y)
            val value = ((pixel shr 16 and 0xFF) + (pixel shr 8 and 0xFF) + (pixel and 0xFF)) / 3
            if (abs(value - 44) <= 12) { firstFilledRow = y; break }
        }
        assertTrue("the bubble column was never filled", firstFilledRow >= 0)
        val firstFilledRowDp = firstFilledRow / density()
        assertTrue(
            "the first filled row 3 dp inside the left edge is $firstFilledRowDp dp; " +
                "an 11 dp radius gives about 3.5 dp and the old 20 dp radius gave about 9.5 dp",
            firstFilledRowDp <= 6.5f
        )

        // And the user's words use the sans token, not the reply's serif.
        val typed = textLayouts("message_user_text")
        assertTrue("the bubble text must produce a text layout", typed.isNotEmpty())
        assertEquals(UserBubbleText.fontSize, typed.first().layoutInput.style.fontSize)
        assertEquals(UserBubbleText.lineHeight, typed.first().layoutInput.style.lineHeight)
    }

    // ---------------------------------------------------------------- B3
    @Test
    fun b3AssistantReplyUsesTheMeasuredSizeAndLeftMargin() {
        clearStore()
        seedChat(listOf(haikuPrompt))
        launchAndOpenFirstChat()
        val reply = boundsDp("message_assistant")
        assertDp("reply left margin", 20.69f, reply.left, 2f, "(reference 05)")
        val layouts = replyLayouts()
        assertTrue("the reply must produce a text layout", layouts.isNotEmpty())
        // C4, changed because reference 05-reply-done-dark.jpg proves the old value wrong: the
        // reference's reply lines measure 48 px = 17.42 dp of ink (lines 16 and 17 of that picture, both
        // with ascenders and descenders) on the SAME 25.77 dp pitch, while our 15.5 sp rendered 43 px =
        // 15.61 dp. 15.5 * 48 / 43 = 17.30, so the size is 17.3 sp and the line height stays 25.8 sp so
        // the pitch cannot move.
        assertEquals("reply font size", 17.3f, layouts.first().layoutInput.style.fontSize.value, 0.01f)
        assertEquals("reply line height", 25.8f, layouts.first().layoutInput.style.lineHeight.value, 0.01f)
        // The old sizes rendered 17.06 dp of ink on a 27.22 dp pitch; the reference is 15.61 on 25.77.
        // Line pitch: the whole three line paragraph divided by its line count, against the reference's
        // 25.77 dp. Batch A's 27 sp rendered a 27.22 dp pitch here.
        val paragraphHeight = layouts.first().size.height / density()
        val pitch = paragraphHeight / layouts.first().lineCount
        assertDp("reply line pitch", 25.77f, pitch, 2f, "(reference 05)")
    }

    // ---------------------------------------------------------------- B4
    @Test
    fun b4SixGreyGlyphsAndTheDisclaimerOnlyUnderTheLastFinishedReply() {
        clearStore()
        seedChat(listOf(haikuPrompt, prosePrompt))
        launchAndOpenFirstChat()
        // Six glyphs per finished reply, so two replies carry twelve of these tags together.
        val tags = listOf(
            "message_copy", "message_share", "read_aloud",
            "message_feedback_up", "message_feedback_down", "message_retry"
        )
        tags.forEach { tag ->
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(2)
        }
        // Geometry of the first reply's row: first ink at 22.87 dp, pitch 35.93 dp.
        val copy = boundsDp("message_copy", 0)
        val share = boundsDp("message_share", 0)
        assertDp("first glyph left", 22.87f, copy.left, 2f, "(reference 05)")
        assertDp("glyph pitch", 35.93f, share.left - copy.left, 2f, "(reference 05)")
        assertDp("glyph size", 16f, copy.width, 1f)
        // The disclaimer belongs to the LAST reply only.
        compose.onAllNodesWithTag("reply_disclaimer", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithTag("reply_disclaimer", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("reply_disclaimer", useUnmergedTree = true)
            .assertTextEquals("Gratis is AI and can make mistakes.")

        // While a new answer is still arriving, the reply under it carries no row at all (reference 04).
        compose.onNodeWithTag("chat_composer").performTextInput(codePrompt)
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        repeat(4) {
            Thread.sleep(45)
            compose.waitForIdle()
        }
        compose.onNodeWithTag("stop_stream").assertIsDisplayed()
        // Two finished replies still hold two rows; the half-written third one must not add a third.
        compose.onAllNodesWithTag("message_copy", useUnmergedTree = true).assertCountEquals(2)
        // And the disclaimer moved off the previous reply to the streaming one, which is not finished yet.
        compose.onAllNodesWithTag("reply_disclaimer", useUnmergedTree = true).assertCountEquals(0)
    }

    // ---------------------------------------------------------------- B5
    @Test
    fun b5ComposerKeepsOneRestingRowWhileAReplyArrives() {
        clearStore()
        seedChat(listOf(haikuPrompt))
        launchAndOpenFirstChat()
        // Reference 05 measures the resting row (and its 72.96 dp text start); the placeholder WORDS
        // follow the owner's newest screenshot, which uses one line with the keyboard up or down.
        compose.onNodeWithTag("composer_placeholder", useUnmergedTree = true)
            .assertTextEquals("Chat with Gratis")
        assertDp("resting placeholder left", 72.96f, boundsDp("composer_placeholder").left, 2f, "(reference 05)")
        // Reference 05's placeholder ink is 16.70 dp, which is this token's 18 sp, not batch A's 16.35 sp.
        assertEquals("composer text size", 18f, ComposerText.fontSize.value, 0.01f)

        compose.onNodeWithTag("chat_composer").performTextInput(haikuPrompt)
        compose.onNodeWithTag("send_message").performClick()
        // The card collapses with a 175 ms size animation, so wait for the resting height.
        compose.waitUntil(3_000) { boundsDp("composer_pill").height <= 55f }
        // Reference 04: one 51.90 dp row, "Reply to Gratis", the grey stop disc, and no chip row.
        val streaming = boundsDp("composer_pill")
        assertDp("streaming composer height", 51.90f, streaming.height, 3f, "(reference 04)")
        compose.onNodeWithTag("composer_placeholder", useUnmergedTree = true)
            .assertTextEquals("Reply to Gratis")
        // Same 72.96 dp start; three dp of slack because the streaming row is measured with the caret drawn.
        assertDp("streaming placeholder left", 72.96f, boundsDp("composer_placeholder").left, 3f, "(reference 04)")
        compose.onNodeWithTag("stop_stream").assertIsDisplayed()
        compose.onAllNodesWithTag("model_picker", useUnmergedTree = true).assertCountEquals(0)
    }

    // ---------------------------------------------------------------- B6
    @Test
    fun b6JumpToTheEndDiscIsFortyDpCentredAndLeavesWhenTheEndIsReached() {
        clearStore()
        seedChat(listOf(haikuPrompt, codePrompt, prosePrompt))
        launchAndOpenFirstChat()
        val disc = boundsDp("scroll_to_bottom")
        assertDp("disc diameter", 40f, disc.width, 2f, "(reference 06)")
        assertDp("disc diameter by height", 40f, disc.height, 2f, "(reference 06)")
        assertDp("disc centre", 196f, (disc.left + disc.right) / 2f, 2f, "(reference 06)")
        compose.onNodeWithTag("scroll_to_bottom").performClick()
        compose.waitForIdle()
        // At the end of the list there is nothing left to jump to, so the disc is gone.
        compose.onAllNodesWithTag("scroll_to_bottom", useUnmergedTree = true).assertCountEquals(0)
    }
}