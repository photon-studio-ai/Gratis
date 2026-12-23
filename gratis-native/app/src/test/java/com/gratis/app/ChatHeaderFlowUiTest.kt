// ITEM 4 (owner, 2026-12-23): THE TOP BAR IN A CHAT.
//
// "Remove the file button from the bar (move its copy action into the three-dot menu). New-chat and
// three dots form one joined pill, same size and place as search+ghost. On send: ghost dims to 40 % and
// cannot be tapped. When the reply starts: search+ghost fade out, then new-chat+dots fade and grow in,
// about 150 ms. Title appears later, fading in left to right. Title is a short topic, not the raw
// message: for now use 'Greeting' for hi/hello, otherwise the first 3 words."
//
// The header is composed DIRECTLY (the real `ChatHeader`) so the clock and the phase can be driven one
// frame at a time; the raw pixels of its own nodes are measured at the owner's 2.75 px per dp.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatMessageRecord
import com.gratis.app.ui.CHAT_HEADER_FADE_MS
import com.gratis.app.ui.CHAT_GHOST_SENDING_ALPHA
import com.gratis.app.ui.ChatHeader
import com.gratis.app.ui.ChatHeaderPhase
import com.gratis.app.ui.TitleFadeInLeftToRight
import com.gratis.app.ui.chatHeaderPhase
import com.gratis.app.ui.theme.GratisPalette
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

private var headerFlowShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ChatHeaderFlowUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pxPerDp = 2.75f
    private var menuClicks = 0
    private var newChats = 0
    private var copies = 0
    private var deletes = 0

    private fun setHeader(phase: androidx.compose.runtime.MutableState<ChatHeaderPhase>, title: String = "Greeting") {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(GratisPalette.ShellDark)
                ) {
                    ChatHeader(
                        title = title,
                        phase = phase.value,
                        onOpenMenu = { menuClicks++ },
                        onNewChat = { newChats++ },
                        onCopyConversation = { copies++ },
                        onDeleteChat = { deletes++ },
                    )
                }
            }
        }
    }

    private fun capture(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "header-flow-$tag-${headerFlowShot++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun captureRoot(): Bitmap {
        val file = File(compose.activity.cacheDir, "header-flow-root-${headerFlowShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "root capture was not written" }
    }

    private fun luma(bmp: Bitmap, x: Int, y: Int): Int {
        val p = bmp.getPixel(x, y)
        return (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3
    }

    private fun maxLuma(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int): Int {
        var m = 0
        for (y in y0 until minOf(y1, bmp.height)) for (x in x0 until minOf(x1, bmp.width)) {
            val v = luma(bmp, x, y)
            if (v > m) m = v
        }
        return m
    }

    private fun brightCount(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int, threshold: Int = 120): Int {
        var n = 0
        for (y in y0 until minOf(y1, bmp.height)) for (x in x0 until minOf(x1, bmp.width)) {
            if (luma(bmp, x, y) >= threshold) n++
        }
        return n
    }

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun textLayouts(tag: String): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results
    }

    private fun msg(role: String, text: String) = ChatMessageRecord("id-$role-$text", role, text, 0L)

    // ---- the phase rule that decides the bar ---------------------------------------------------------
    @Test
    fun item4TheHeaderPhaseFollowsTheChatsOwnMessages() {
        assertEquals("no messages: empty bar", ChatHeaderPhase.EMPTY, chatHeaderPhase(emptyList()))
        assertEquals(
            "the user's message is stored but the reply has not started (blank assistant placeholder): SENDING",
            ChatHeaderPhase.SENDING,
            chatHeaderPhase(listOf(msg("user", "Hi"), msg("assistant", "")))
        )
        assertEquals(
            "the reply's first words landed: MESSAGE",
            ChatHeaderPhase.MESSAGE,
            chatHeaderPhase(listOf(msg("user", "Hi"), msg("assistant", "Hello")))
        )
        assertEquals(
            "an existing conversation (user message only, e.g. a failed reply): MESSAGE",
            ChatHeaderPhase.MESSAGE,
            chatHeaderPhase(listOf(msg("user", "Hi")))
        )
    }

    // ---- empty chat: search + ghost, no title, no other buttons --------------------------------------
    @Test
    fun item4TheEmptyChatShowsSearchAndGhostAndNothingElse() {
        menuClicks = 0
        setHeader(mutableStateOf(ChatHeaderPhase.EMPTY))
        compose.waitForIdle()
        compose.onNodeWithTag("chat_top_circle", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("chat_top_pill").assertIsDisplayed()
        compose.onNodeWithTag("chat_top_search").assertIsDisplayed()
        compose.onNodeWithTag("chat_top_ghost").assertIsDisplayed()
        listOf("header_new_chat", "header_chat_menu", "header_copy_chat", "screen_title")
            .forEach { tag ->
                assertEquals("$tag must not exist on the empty chat", 0,
                    compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size)
            }
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        assertEquals("the left circle still opens the drawer", 1, menuClicks)
    }

    // ---- on send: ghost dims to 40 % and cannot be tapped -------------------------------------------
    @Test
    fun item4OnSendTheGhostDimsTo40PercentAndCannotBeTapped() {
        val phase = mutableStateOf(ChatHeaderPhase.EMPTY)
        setHeader(phase)
        compose.waitForIdle()
        val full = maxLuma(capture("chat_top_ghost"), 0, 500, 0, 500)
        assertTrue("the ghost ink on the empty chat is the bright white, was $full", full >= 200)

        compose.runOnUiThread { phase.value = ChatHeaderPhase.SENDING }
        compose.waitForIdle()
        val dim = maxLuma(capture("chat_top_ghost"), 0, 500, 0, 500)
        // 40 % of the white ink over the #2E2E2E pill: 0.4 x 244 + 0.6 x 46 = 125. The old 100 % read ~244.
        assertTrue(
            "on send the ghost must dim to 40 %: brightest luma $dim (100 % was $full, 40 % is about 125)",
            dim in 100..150
        )
        assertEquals(
            "the constant is the owner's 40 %", 0.4f, CHAT_GHOST_SENDING_ALPHA, 0.0001f
        )
        // "cannot be tapped": no click action on the ghost node.
        val ghostNode = compose.onNodeWithTag("chat_top_ghost", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue(
            "the ghost must have no click action at all - so it cannot be tapped while sending",
            ghostNode.config.getOrNull(SemanticsActions.OnClick) == null
        )
        // The bar itself is unchanged while sending: still search + ghost, no title, no new-chat/dots.
        compose.onNodeWithTag("chat_top_search").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithTag("header_new_chat", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithTag("screen_title", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    // ---- reply starts: search+ghost fade out, then new-chat+dots fade and grow in, ~150 ms ---------------
    @Test
    fun item4WhenTheReplyStartsThePillSwapsInAbout150msAndTheTitleAppearsLater() {
        val phase = mutableStateOf(ChatHeaderPhase.SENDING)
        compose.mainClock.autoAdvance = false
        setHeader(phase, "Greeting")
        compose.mainClock.advanceTimeBy(80)
        // Sending: search+ghost are fully there.
        val pillBefore = capture("chat_top_pill")
        val beforeMax = maxLuma(pillBefore, 0, 250, 0, 119)
        assertTrue(
            "before the reply starts the search+ghost pill must be fully visible, brightest $beforeMax",
            beforeMax >= 200
        )

        compose.runOnUiThread { phase.value = ChatHeaderPhase.MESSAGE }
        // FIRST let the recomposition run with the frozen clock (waitForIdle spends no clock time, the
        // same pattern as ComposerMotionFramesUiTest): without it the header had not seen the new phase
        // at all when the clock was advanced, which is why the earlier reading was still the old pill.
        compose.waitForIdle()
        // ONE frame to start the AnimatedContent transition on the animation clock.
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        // ~115 ms in: the outgoing search+ghost is more than half-way out and the incoming pill is still
        // held by its 150 ms delay, so nothing in the pill is at full strength.
        compose.mainClock.advanceTimeBy(100)
        val mid = capture("chat_top_pill")
        val midMax = maxLuma(mid, 0, 250, 0, 119)
        val stateDiag = "phase=${phase.value} newChatNodes=" +
            compose.onAllNodesWithTag("header_new_chat", useUnmergedTree = true).fetchSemanticsNodes().size +
            " searchNodes=" + compose.onAllNodesWithTag("chat_top_search", useUnmergedTree = true).fetchSemanticsNodes().size +
            " ghostNodes=" + compose.onAllNodesWithTag("chat_top_ghost", useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(
            "at ~115 ms nothing may be fully visible (outgoing fading out, incoming not yet in): " +
                "brightest $midMax ($stateDiag)",
            midMax in 35..180
        )
        // The title: still invisible (its 300 ms delay has not passed).
        val earlyTitle = capture("screen_title")
        val earlyMax = maxLuma(earlyTitle, 0, earlyTitle.width, 0, earlyTitle.height)
        assertTrue(
            "at ~115 ms the title must not have appeared yet (it waits 300 ms): brightest $earlyMax",
            earlyMax < 60
        )
        // ~235 ms in: the incoming new-chat+dots is part-way through its fade+grow.
        compose.mainClock.advanceTimeBy(120)
        val rising = capture("chat_top_pill")
        val risingMax = maxLuma(rising, 0, 250, 0, 119)
        assertTrue(
            "at ~235 ms the new-chat/dots pill must be partly visible (mid fade+grow), not at full " +
                "strength yet: brightest $risingMax",
            risingMax in 50..225
        )
        // ~835 ms in: the swap is complete and the title is whole.
        compose.mainClock.advanceTimeBy(600)
        val settled = capture("chat_top_pill")
        val settledMax = maxLuma(settled, 0, 250, 0, 119)
        assertTrue(
            "at ~835 ms the new-chat/dots pill must be fully visible, brightest $settledMax",
            settledMax >= 200
        )
        val wholeTitle = capture("screen_title")
        val wholeMax = maxLuma(wholeTitle, 0, wholeTitle.width, 0, wholeTitle.height)
        assertTrue(
            "at ~835 ms the title must be fully readable (300 ms delay + 200 ms fade), brightest $wholeMax",
            wholeMax >= 180
        )
        assertEquals("the fade is the owner's ~150 ms", 150, CHAT_HEADER_FADE_MS)
        assertEquals("one fade-out then a delayed fade+grow: 2 x 150 ms", 300, 2 * CHAT_HEADER_FADE_MS)
        assertEquals(
            "at the end the pill is the new-chat + dots one",
            1, compose.onAllNodesWithTag("header_new_chat", useUnmergedTree = true).fetchSemanticsNodes().size
        )
        assertEquals(
            "the search half is gone",
            0, compose.onAllNodesWithTag("chat_top_search", useUnmergedTree = true).fetchSemanticsNodes().size
        )
        assertEquals(
            "the ghost half is gone",
            0, compose.onAllNodesWithTag("chat_top_ghost", useUnmergedTree = true).fetchSemanticsNodes().size
        )
        compose.mainClock.autoAdvance = true
    }

    // ---- "Title appears later, fading in left to right" - the pure drawing at fixed progress ------------
    @Test
    fun item4TheTitleFadesInFromLeftToRight() {
        val progress = mutableStateOf(0f)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxWidth().height(52.dp).background(GratisPalette.ShellDark)) {
                    Box(Modifier.fillMaxWidth().height(52.dp)) {
                        TitleFadeInLeftToRight(text = "Greeting", progress = progress.value)
                    }
                }
            }
        }
        compose.waitForIdle()
        val w0 = capture("screen_title")
        assertEquals(
            "at progress 0 the title paints no ink at all",
            0, brightCount(w0, 0, w0.width, 0, w0.height)
        )
        compose.runOnUiThread { progress.value = 0.5f }
        compose.waitForIdle()
        val half = capture("screen_title")
        // Half-way through the reveal the ink is at 50 % alpha (composite luma ~127 on the dark band),
        // so the ink threshold here is 80 instead of the default 120.
        val leftInk = brightCount(half, 0, half.width / 3, 0, half.height, threshold = 80)
        val rightInk = brightCount(half, half.width * 2 / 3, half.width, 0, half.height, threshold = 80)
        val wholeInk = brightCount(half, 0, half.width, 0, half.height, threshold = 80)
        val rootHalf = captureRoot()
        val rootLeftInk = brightCount(rootHalf, 0, rootHalf.width / 3, 0, 80)
        assertTrue(
            "at progress 0.5 the LEFT of the title must be in (ink $leftInk; whole node ink $wholeInk; " +
                "max luma ${maxLuma(half, 0, half.width, 0, half.height)}; node ${half.width}x${half.height}; " +
                "root ${rootHalf.width}x${rootHalf.height} ink in the left third rows 0..80 = $rootLeftInk; " +
                "progress=${progress.value})",
            leftInk >= 15
        )
        assertEquals("at progress 0.5 the RIGHT of the title must not be in yet", 0, rightInk)
        compose.runOnUiThread { progress.value = 1f }
        compose.waitForIdle()
        val whole = capture("screen_title")
        val rightWhole = brightCount(whole, whole.width * 2 / 3, whole.width, 0, whole.height)
        assertTrue("at progress 1 the whole title is in, including the right part (ink $rightWhole)", rightWhole >= 15)
    }

    // ---- one joined pill, same size and place as search+ghost; the file button is gone; menu carries copy ----
    @Test
    fun item4NewChatAndDotsFormOneJoinedPillInThePlaceOfSearchAndGhost() {
        val phase = mutableStateOf(ChatHeaderPhase.EMPTY)
        setHeader(phase, "Greeting")
        compose.waitForIdle()
        val pillEmpty = boundsPx("chat_top_pill")
        val search = boundsPx("chat_top_search")
        val ghost = boundsPx("chat_top_ghost")
        assertEquals("search half width px (122)", 122f, search.width, 2f)
        assertEquals("ghost half width px (122)", 122f, ghost.width, 2f)
        assertEquals("the 6 px gap between the halves", 6f, ghost.left - search.right, 1.5f)
        assertEquals("pill width px (122 + 6 + 122)", 250f, pillEmpty.width, 2f)
        assertEquals("pill height px (119)", 119f, pillEmpty.height, 2f)
        assertEquals("the pill ends 16 dp = 44 px from the right edge", 393f * pxPerDp - 44f, pillEmpty.right, 2f)

        compose.runOnUiThread { phase.value = ChatHeaderPhase.MESSAGE }
        compose.waitForIdle()
        val pillMsg = boundsPx("chat_top_pill")
        val newHalf = boundsPx("chat_top_new_chat")
        val menuHalf = boundsPx("chat_top_menu")
        assertEquals("the new-chat+dots pill must be in the SAME place as search+ghost (left)", pillEmpty.left, pillMsg.left, 0.6f)
        assertEquals("the new-chat+dots pill must be in the SAME place as search+ghost (right)", pillEmpty.right, pillMsg.right, 0.6f)
        assertEquals("the new-chat+dots pill must be the SAME height", pillEmpty.height, pillMsg.height, 0.6f)
        assertEquals("new-chat half width px (122)", 122f, newHalf.width, 2f)
        assertEquals("three-dots half width px (122)", 122f, menuHalf.width, 2f)
        assertEquals("the 6 px gap between the new-chat and dots halves", 6f, menuHalf.left - newHalf.right, 1.5f)

        // The file button is NOT in the bar; it lives in the three-dot menu.
        assertEquals("the file button must be gone from the bar",
            0, compose.onAllNodesWithTag("header_copy_chat", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithTag("header_new_chat").performClick()
        compose.waitForIdle()
        assertEquals("the new-chat half starts a new chat", 1, newChats)
        compose.onNodeWithTag("header_chat_menu").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("header_copy_chat").assertExists()
        compose.onNodeWithTag("header_copy_chat").performClick()
        compose.waitForIdle()
        assertEquals("Copy conversation copies the whole conversation from the menu", 1, copies)
        compose.onNodeWithTag("header_chat_menu").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("header_delete_chat").assertExists()
        compose.onNodeWithTag("header_delete_chat").performClick()
        compose.waitForIdle()
        assertEquals("Delete chat is still in the menu", 1, deletes)

        // The title: short topic, left aligned at 72 dp, the interface sans at 16 sp / 21 sp.
        assertEquals("the title starts at 72 dp", 72f * pxPerDp, boundsPx("screen_title").left, 2f)
        val layouts = textLayouts("screen_title")
        assertTrue("the title must produce a text layout", layouts.isNotEmpty())
        assertEquals("the title is the interface sans", InterTight, layouts.first().layoutInput.style.fontFamily)
        assertEquals("title size sp", 16f, layouts.first().layoutInput.style.fontSize.value, 0.01f)
        assertEquals("title line height sp", 21f, layouts.first().layoutInput.style.lineHeight.value, 0.01f)
    }
}
