// G1 — A TAP ON THE CARD WHILE THE KEYBOARD IS OPEN MUST NOT TOUCH THE KEYBOARD AT ALL.
//
// The owner's recording 1000433530: after typing, EVERY tap in the middle of the text hid the keyboard for
// 2 to 4 frames (80-170 ms) and showed it again - 11 times, at frames 208, 227, 245, 261, 279, 346, 368,
// 434, 449, 466, 479. The hide was INSTANT (the card fell to the bottom in one frame), which is an input
// restart, not a close. There was no flicker at all while typing (frames 0-207).
//
// THE RULE THIS FILE PINS: a tap anywhere on the card - on the text, beside it, below it, or on the left
// and right padding - causes ZERO hide, ZERO show, and no focus change, while the field is focused and the
// keyboard is up. It also must not move the caret of a tap that lands on the text.
//
// HOW IT IS MEASURED: the composer's ONE keyboard/focus gate (KeyboardController) is replaced by a
// recording fake, so every request it would make is counted and its reason is printed in a failure.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.KeyboardController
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

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerG1TapNoKeyboardRestartUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** Records every keyboard/focus request the composer makes, with its reason. */
    private class RecordingController : KeyboardController {
        val requests = mutableListOf<Pair<Boolean, String>>()
        override fun request(show: Boolean, reason: String) {
            requests.add(show to reason)
        }
        fun hides(): List<String> = requests.filter { !it.first }.map { it.second }
        fun shows(): List<String> = requests.filter { it.first }.map { it.second }
    }

    private val pxPerDp = 2.75f
    private val recorder = RecordingController()
    private val keyboardUp = mutableStateOf(true)
    private var contentSet = false

    private fun setComposer() {
        if (contentSet) return
        contentSet = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .testTag("gratis_root_probe")
                        .background(Color(0xFF191919))
                        .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                        .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(
                        onSend = {},
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = {},
                        keyboardVisibleOverride = keyboardUp.value,
                        keyboardControllerOverride = recorder,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun focused(): Boolean =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true

    private fun selectionEnd(): Int =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.TextSelectionRange)?.end ?: -1

    private fun tapAtInCard(xDp: Float, yDp: Float) {
        val density = compose.activity.resources.displayMetrics.density
        val cardTop = boundsPx("composer_pill").top
        compose.onNodeWithTag("composer_surface", useUnmergedTree = true).performTouchInput {
            // The surface node's own coordinates are card-relative; y is measured from the card's top.
            click(Offset(xDp * density, (cardTop - boundsPx("composer_surface").top) + yDp * density))
        }
        compose.waitForIdle()
    }

    @Test
    fun g1EveryTapOnTheCardMakesNoKeyboardRequest() {
        setComposer()
        compose.onNodeWithTag("chat_composer").performTextInput("line one\nline two\nline three\nline four")
        compose.waitForIdle()
        // Make sure the field really is focused and the composer sees the keyboard as up: otherwise the
        // taps below would be testing the wrong state and would pass for the wrong reason.
        assertTrue("G1: the field must be focused before the taps are measured", focused())

        val card = boundsPx("composer_pill")
        val cardWidthDp = card.width / pxPerDp
        val taps = listOf(
            "a middle text line" to (cardWidthDp / 2f to 60f),
            "below the text" to (cardWidthDp / 2f to 150f),
            "beside the text" to (cardWidthDp - 20f to 20f),
            "the left padding (8 dp)" to (8f to 60f),
            "the right padding (8 dp)" to (cardWidthDp - 8f to 60f),
        )
        for ((label, point) in taps) {
            recorder.requests.clear()
            val heightBefore = card.height
            tapAtInCard(point.first, point.second)
            assertEquals(
                "G1: a tap on $label hid the keyboard: ${recorder.hides()}",
                emptyList<String>(), recorder.hides()
            )
            assertEquals(
                "G1: a tap on $label asked for the keyboard to show: ${recorder.shows()}; " +
                    "the field is already focused and the keyboard is already up",
                emptyList<String>(), recorder.shows()
            )
            assertEquals(
                "G1: a tap on $label changed the card's height (a focus loss drops it and brings it back)",
                heightBefore, boundsPx("composer_pill").height, 1f
            )
            assertTrue("G1: a tap on $label removed the field's focus", focused())
        }
    }

    @Test
    fun g1TapBelowTheTextPutsTheCaretAtTheEnd() {
        setComposer()
        val text = "line one\nline two\nline three\nline four"
        compose.onNodeWithTag("chat_composer").performTextInput(text)
        compose.waitForIdle()
        val card = boundsPx("composer_pill")
        tapAtInCard((card.width / pxPerDp) / 2f, 150f)
        assertEquals("G1: a tap below the text must put the caret at the end", text.length, selectionEnd())
    }
}
