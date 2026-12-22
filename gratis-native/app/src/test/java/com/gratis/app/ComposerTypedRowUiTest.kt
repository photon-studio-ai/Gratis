// B1: the typed composer row carries THREE right-hand circles - a new dark waveform, the mic, the send.
//
// WHAT THIS MEASURES, AND ON WHAT. The LIVE composer is `ui/VoiceComposer.kt` (ChatScreen.kt:782); the
// older `ui/ComposerBar.kt` `GratisComposer` is superseded and only its old test still renders it, so its
// 284/332 dp numbers describe dead code and are deliberately NOT the reference here. The reference is the
// owner's 1080 x 2400 px canvas, which Android draws at 440 dpi, so 1 dp = 2.75 px:
//
//   page side inset 44 px (16 dp)  +  row padding 10 dp  =  row content 26..367 dp
//   the row's right end is therefore 367 dp = 1009 px, and from that anchored end:
//     send (36 dp)      331 ... 367 dp   =  909.5 ... 1008.5 px
//     gap 12 dp = 33 px
//     mic  (36 dp)      283 ... 319 dp   =  777.5 ...  876.5 px
//     gap 12 dp = 33 px
//     waveform (36 dp)  235 ... 271 dp   =  645.5 ...  744.5 px
//
// Every bound is asserted in dp (px / 2.75) with a 1.5 dp tolerance, so a moved edge or a unit slip fails
// even though the tolerance is about four of the owner's screen pixels.
//
// WHY `keyboardVisibleOverride`: a JVM test has no keyboard, so the composer is TOLD which side of it the
// measurement happens on - the same hoisted state ComposerGeometryUiTest uses - instead of guessing.
package com.gratis.app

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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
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
class ComposerTypedRowUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The px-per-dp the owner's phone really uses: 440 dpi / 160. Stated so the test states its fact. */
    private val pxPerDp = 2.75f

    /** The composer is measured on the keyboard-OPEN side, which is where the typed row is drawn. */
    private val keyboardUp = mutableStateOf(true)

    private var contentSet = false

    /** Every send the composer asks for, so a click that must not send can be proven not to have sent. */
    private var sends = 0

    /** Renders the composer the way ChatScreen does: page colour, page insets, at the bottom. */
    private fun setComposer() {
        if (contentSet) return
        contentSet = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF191919))
                        .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                        .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(
                        onSend = { sends++ },
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = {},
                        keyboardVisibleOverride = keyboardUp.value,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** Types into the real field, which is the only way to put text in the box: the draft is internal. */
    private fun type(text: String) {
        compose.onNodeWithTag("chat_composer").performTextInput(text)
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    private fun assertNear(expectedDp: Float, actualDp: Float, label: String) {
        assertEquals(label, expectedDp, actualDp, 1.5f)
    }

    /** The same bound as a screen px on the owner's canvas, for the failure message. */
    private fun px(valueDp: Float): String = "%.1f px".format(valueDp * pxPerDp)

    @Test
    fun typedRowHasWaveformMicAndSendAtTheOwnersPixelPositions() {
        setComposer()
        type("hello")

        // 1. all three circles exist, are drawn, and are the owner's 99 px = 36 dp.
        listOf("typed_waveform", "mic_input", "send_message").forEach { tag ->
            compose.onNodeWithTag(tag).assertIsDisplayed()
        }
        val wave = boundsDp("typed_waveform")
        val mic = boundsDp("mic_input")
        val send = boundsDp("send_message")
        listOf(
            "typed_waveform" to wave, "mic_input" to mic, "send_message" to send,
        ).forEach { (tag, b) ->
            assertNear(36f, b.width, "$tag width")
            assertNear(36f, b.height, "$tag height")
        }

        // 2. left to right, at 645.5 / 777.5 / 909.5 px, with 33 px = 12 dp between the edges.
        assertNear(234.7f, wave.left, "typed_waveform left edge (${px(wave.left)})")
        assertNear(270.7f, wave.right, "typed_waveform right edge (${px(wave.right)})")
        assertNear(282.7f, mic.left, "mic left edge (${px(mic.left)})")
        assertNear(318.7f, mic.right, "mic right edge (${px(mic.right)})")
        assertNear(330.7f, send.left, "send left edge (${px(send.left)})")
        assertNear(366.7f, send.right, "send right edge (${px(send.right)})")

        assertNear(12f, mic.left - wave.right, "gap waveform -> mic (33 px)")
        assertNear(12f, send.left - mic.right, "gap mic -> send (33 px)")

        assertTrue(
            "the three circles must run waveform, mic, send from left to right; " +
                "wave=${wave.left}..${wave.right}, mic=${mic.left}..${mic.right}, " +
                "send=${send.left}..${send.right}",
            wave.right <= mic.left && mic.right <= send.left
        )
    }

    @Test
    fun theNewCircleDoesNotPushTheModelPill() {
        setComposer()
        val pillEmpty = boundsDp("model_picker")
        type("hello")
        val pillTyped = boundsDp("model_picker")

        // 1. RELATIVE, and with the tightest tolerance in this file: the pill's left edge is the same
        // number with text as it is on an empty draft. The extra circle eats the `Spacer(Modifier.weight(1f))`
        // in front of the mic, never the pill, because the pill is laid out BEFORE that flexible gap.
        assertEquals(
            "pill left edge must not move when the new circle appears " +
                "(empty ${px(pillEmpty.left)}, typed ${px(pillTyped.left)})",
            pillEmpty.left, pillTyped.left, 0.5f,
        )
        assertNear(pillEmpty.right, pillTyped.right, "pill right edge must not move either")

        // 2. AND IT MUST NOT BE OVERLAPPED: the new circle sits to the right of the pill, not on top of it.
        val wave = boundsDp("typed_waveform")
        assertTrue(
            "the new circle must sit to the RIGHT of the pill, not over it; " +
                "pill right=${px(pillTyped.right)}, waveform left=${px(wave.left)}",
            pillTyped.right <= wave.left
        )

        // 3. THE ABSOLUTE PIN, derived from the source and pinned by no earlier test. Terms, in layout order:
        //      16 dp  the page's side inset, ChatScreen's `COMPOSER_SIDE_INSET_PX` = 44 px
        //    + 10 dp  the controls row's own start padding, `padding(start = 10.dp, ...)` in the row
        //    + 36 dp  the plus circle, `COMPOSER_CIRCLE_DP` = 99 px
        //    +  8 dp  the literal `Spacer(Modifier.width(8.dp))` inside the pill's Box, VoiceComposer.kt:1917
        //    = 70 dp  = 192.5 px
        // Nothing else sits between the row's start edge and the pill: the pill's Box carries no padding of
        // its own, and the 8 dp spacer is a literal, not a value a modifier computes. ComposerGeometryUiTest
        // pins the pill's HEIGHT (99 px) and its 46 px / 44 px text pads, but never its left edge - hence the
        // wider 1.5 dp tolerance here rather than the 0.5 dp of check 1.
        assertNear(70f, pillTyped.left, "pill left edge, 16 + 10 + 36 + 8 dp (${px(pillTyped.left)})")
    }

    @Test
    fun anEmptyDraftHasNoWaveformNodeAndKeepsTheWhiteDisc() {
        setComposer()

        // HIDDEN MEANS NO TOUCHES: on an empty draft the new circle is not an invisible overlay, it is not
        // a node at all, so there is nothing for a finger to land on.
        compose.onAllNodesWithTag("typed_waveform").assertCountEquals(0)
        compose.onAllNodesWithTag("send_message").assertCountEquals(0)

        // The empty row is exactly what it was: the mic, then the white voice disc at the far right.
        compose.onNodeWithTag("voice_mode").assertIsDisplayed()
        val mic = boundsDp("mic_input")
        val disc = boundsDp("voice_mode")
        assertNear(36f, disc.height, "voice disc height")
        assertNear(282.7f, mic.left, "empty mic left edge (${px(mic.left)})")
        assertNear(330.7f, disc.left, "empty disc left edge (${px(disc.left)})")
        assertNear(366.7f, disc.right, "empty disc right edge (${px(disc.right)})")
        assertNear(12f, disc.left - mic.right, "empty gap mic -> disc (33 px)")
    }

    @Test
    fun tappingTheNewCircleDoesNotSend() {
        setComposer()
        type("hello")
        compose.onNodeWithTag("typed_waveform").assertIsDisplayed()

        compose.onNodeWithTag("typed_waveform").performClick()
        compose.waitForIdle()

        // It carries the SAME action as the white voice disc (::onMicTap), which starts voice input and
        // never sends, so a tap must leave the send counter alone and must not clear the box either.
        assertEquals("tapping the waveform circle must not send", 0, sends)
        compose.onNodeWithTag("typed_waveform").assertIsDisplayed()
        compose.onNodeWithTag("send_message").assertIsDisplayed()
    }
}
