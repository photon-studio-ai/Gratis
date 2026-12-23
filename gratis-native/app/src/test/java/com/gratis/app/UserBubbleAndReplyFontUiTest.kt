// ITEM 6 (owner, 2026-12-23): THE MESSAGES.
//
// "MESSAGES: my bubble is dark blue #1C2B40, fully rounded (one-word bubble is a 132px circle), right
// edge x=1035. Reply text uses the app's sans font, not serif."
//
// The REAL app is rendered at the owner's 1080 x 2400 px window (440 dpi, 1 dp = 2.75 px) with a seeded
// conversation: "Hi" (one word), a reply, "Hello there friend" (three words), a second reply. Every
// number is read from the layout tree (px) or from the captured bubble pixels.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import com.gratis.app.ui.theme.InterTight
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var bubbleShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class UserBubbleAndReplyFontUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun seedConversation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        repository.addMessage(chat.id, "user", "Hi")
        repository.addMessage(chat.id, "assistant", "Hello there, welcome to Gratis. **Bold** word inside the reply.")
        repository.addMessage(chat.id, "user", "Hello there friend")
        repository.addMessage(chat.id, "assistant", "Second reply, plain and simple.")
    }

    private fun launchAndOpen() {
        clearStore()
        seedConversation()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
    }

    private fun userBubble(index: Int): Rect {
        val px = compose.onAllNodesWithTag("message_user", useUnmergedTree = true)[index]
            .fetchSemanticsNode().boundsInRoot
        return Rect(px.left, px.top, px.right, px.bottom)
    }

    private fun captureUserBubble(index: Int): Bitmap {
        val file = File(compose.activity.cacheDir, "user-bubble-${index}-${bubbleShot++}.png")
        compose.onAllNodesWithTag("message_user", useUnmergedTree = true)[index].captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun r(bmp: Bitmap, x: Int, y: Int): Int = (bmp.getPixel(x, y) shr 16) and 0xFF
    private fun g(bmp: Bitmap, x: Int, y: Int): Int = (bmp.getPixel(x, y) shr 8) and 0xFF
    private fun b(bmp: Bitmap, x: Int, y: Int): Int = bmp.getPixel(x, y) and 0xFF

    private fun isBlueFill(bmp: Bitmap, x: Int, y: Int): Boolean =
        r(bmp, x, y) in 18..40 && g(bmp, x, y) in 33..53 && b(bmp, x, y) in 54..74

    private fun replyLayouts(fragment: String): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(fragment, substring = true, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results
    }

    @Test
    fun item6TheUserBubbleIsDarkBlueFullyRoundedAndEndsAt1035() {
        launchAndOpen()

        // ---- the one-word bubble "Hi": a 132 px CIRCLE --------------------------------------------
        val hi = userBubble(0)
        assertEquals("the one-word bubble must be 132 px wide", 132f, hi.width, 2.5f)
        assertEquals("the one-word bubble must be 132 px tall", 132f, hi.height, 2.5f)
        assertEquals("the bubble's right edge is the owner's x = 1035", 1035f, hi.right, 2.5f)

        val bmp = captureUserBubble(0)
        // Fill: dark blue #1C2B40 = (28, 43, 64). Sampled inside the circle, clear of the glyphs.
        val sx = bmp.width / 4
        val sy = bmp.height / 2
        assertTrue(
            "the bubble fill must be dark blue #1C2B40, sampled (${r(bmp, sx, sy)}, ${g(bmp, sx, sy)}, ${b(bmp, sx, sy)})",
            isBlueFill(bmp, sx, sy)
        )
        // Fully rounded: the corner radius is half the height. At 2 px inside the left edge a circle of
        // radius 66 px starts at 66 - sqrt(66^2 - 64^2) = 49.9 px. (An 11 dp radius would have started
        // at about 13.8 px and the old square corner at 0 px.)
        var firstFilled = -1
        for (y in 0 until bmp.height) if (isBlueFill(bmp, 2, y)) { firstFilled = y; break }
        assertTrue("the bubble column was never filled in the bubble's own colour", firstFilled >= 0)
        val rPx = bmp.height / 2f
        val arc = rPx - kotlin.math.sqrt(rPx * rPx - (rPx - 2f) * (rPx - 2f))
        assertTrue(
            "the one-word bubble must be a circle: at 2 px inside its left edge the fill starts at " +
                "$firstFilled px, a circle of radius $rPx px starts at about $arc px",
            kotlin.math.abs(firstFilled - arc) <= 3f
        )

        // ---- a multi-word bubble: same right edge, pill-shaped, fully rounded ---------------------
        val friend = userBubble(1)
        assertEquals("a second user bubble also ends at x = 1035", 1035f, friend.right, 2.5f)
        assertTrue(
            "the multi-word bubble must be wider than the one-word circle (${friend.width} px)",
            friend.width > 134f
        )
        assertEquals("the one-line bubble is 132 px tall", 132f, friend.height, 2.5f)
        val bmp2 = captureUserBubble(1)
        var firstFilled2 = -1
        for (y in 0 until bmp2.height) if (isBlueFill(bmp2, 2, y)) { firstFilled2 = y; break }
        val r2 = bmp2.height / 2f
        val arc2 = r2 - kotlin.math.sqrt(r2 * r2 - (r2 - 2f) * (r2 - 2f))
        assertTrue(
            "the multi-word bubble must be fully rounded too: fill starts at $firstFilled2 px at 2 px " +
                "inside the left edge, a pill of height ${bmp2.height} px starts at about $arc2 px",
            kotlin.math.abs(firstFilled2 - arc2) <= 3f
        )
    }

    @Test
    fun item6TheReplyTextIsTheAppsSansFontNotSerif() {
        launchAndOpen()
        // The paragraph layout of the first reply.
        val layouts = replyLayouts("Hello there, welcome to Gratis.")
        assertTrue("the reply paragraph must produce a text layout", layouts.isNotEmpty())
        val style = layouts.first().layoutInput.style
        assertEquals("the reply text must be the app's sans font (Inter Tight)", InterTight, style.fontFamily)
        assertEquals("reply font size is unchanged", 17.3f, style.fontSize.value, 0.01f)
        assertEquals("reply line height is unchanged", 25.8f, style.lineHeight.value, 0.01f)

        // A BOLD word inside the reply keeps the sans face: the inline span carries only the weight,
        // so it inherits Inter Tight instead of switching to a serif family.
        val spans = layouts.first().layoutInput.text.spanStyles
        val bold = spans.firstOrNull { it.item.fontWeight == FontWeight.Bold }
        assertTrue("the reply's **Bold** word must still be a bold span", bold != null)
        assertTrue(
            "the bold span must not set a serif family, it inherits Inter Tight (family ${bold!!.item.fontFamily})",
            bold.item.fontFamily == null || bold.item.fontFamily == InterTight
        )
        // And the old serif face is not used by any reply layout of this conversation.
        listOf("Hello there, welcome to Gratis.", "Second reply, plain and simple.").forEach { fragment ->
            val l = replyLayouts(fragment)
            assertTrue("reply '$fragment' layout missing", l.isNotEmpty())
            assertEquals("reply '$fragment' must be sans", InterTight, l.first().layoutInput.style.fontFamily)
        }
        // Sanity: the reply text nodes exist.
        assertTrue(
            "the reply message nodes are on screen",
            compose.onAllNodesWithTag("message_assistant", useUnmergedTree = true).fetchSemanticsNodes().size >= 2
        )
        assertTrue(
            "the reply text node exists",
            compose.onAllNodesWithText("Hello there", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }
}
