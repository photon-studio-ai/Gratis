// H1 — THE TEXT CURSOR MUST KEEP BLINKING WHEN THE KEYBOARD IS CLOSED.
//
// The owner's measurement (recording of the closed-with-text state): the caret stayed SOLID ON for 113
// frames, about 4.6 s, with the keyboard down. The reference app keeps blinking in exactly that state. With
// the keyboard up it blinks 12 frames on and 12 frames off at 24 fps, which is about 0.5 s each.
//
// THE CAUSE THIS FILE GUARDS: the blink effect was keyed on `expanded` - a flag that is only true while the
// keyboard is up - and its else-branch set `caretOn = true`. Closing the keyboard therefore CANCELLED the
// effect and pinned the caret on for ever.
//
// HOW IT IS MEASURED, and why this file can measure it at all: the blink now ticks on `withFrameNanos`, so
// it advances with the test's own clock. A `delay(500)` would NOT have been observable from a test - that is
// the whole reason the implementation uses the frame clock. The caret's phase is published through a
// semantics property (`CaretOnKey`), which draws nothing and takes no space, so asserting it proves the real
// drawing state rather than a parallel copy of it.
//
// NOT VERIFIED ANYWHERE ELSE: whether the caret is lit on the glass at a given millisecond is a device
// question. What is proven here is that the composer's caret state toggles on its own clock in the
// closed-with-text state, which is precisely the state that used to freeze.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.CaretOnKey
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertNotEquals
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
class ComposerH1CaretBlinkUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The keyboard's own state, driven by the test: true = up, false = closed with the card at the bottom. */
    private val keyboardUp = mutableStateOf(false)
    private var contentSet = false

    private fun setComposer(keyboardVisible: Boolean) {
        keyboardUp.value = keyboardVisible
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
                    // The recording fake is passed and DELIBERATELY IGNORED by the bare composer, which
                    // makes no keyboard request at all; it is here only because the parameter exists.
                    VoiceComposer(
                        onSend = {},
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = {},
                        keyboardVisibleOverride = keyboardUp.value,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** The caret's on/off phase as the composer last drew it. */
    private fun caretOn(): Boolean =
        compose.onNodeWithTag("composer_text_viewport", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(CaretOnKey) ?: false

    /**
     * Walks the clock in 500 ms half-periods and returns the phase at each step. One 500 ms step is exactly
     * one toggle: 12 frames on, 12 off at the owner's 24 fps.
     */
    private fun phasesAtHalfPeriods(steps: Int): List<Boolean> {
        val seen = mutableListOf<Boolean>()
        compose.mainClock.autoAdvance = false
        try {
            // A few frames first, so the effect's first tick has happened and `caretOn` has a real phase
            // rather than its initial value.
            repeat(3) { compose.mainClock.advanceTimeBy(FRAME_MS) }
            for (i in 0 until steps) {
                repeat(STEPS_PER_HALF_PERIOD) { compose.mainClock.advanceTimeBy(FRAME_MS) }
                seen.add(caretOn())
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        return seen
    }

    @Test
    fun h1TheCaretKeepsBlinkingWithTheKeyboardClosedAndTextInTheCard() {
        setComposer(keyboardVisible = false)
        compose.onNodeWithTag("chat_composer").performTextInput("line one\nline two\nline three")
        compose.waitForIdle()

        // PRECONDITION: the keyboard really is closed. Without this the test would pass in the wrong state,
        // which is how a rounded-corner regression passed in an earlier round.
        assertTrue(
            "H1 precondition: this test is about the CLOSED keyboard state, but the composer was built with " +
                "the keyboard reported as up",
            !keyboardUp.value,
        )

        val phases = phasesAtHalfPeriods(steps = 8)
        assertTrue(
            "H1: the caret never changed phase in ${phases.size} half-periods with the keyboard closed " +
                "($phases). That is the owner's defect: 113 frames of a frozen caret. The blink must not be " +
                "keyed on `expanded` or on the IME.",
            phases.contains(true) && phases.contains(false),
        )
        // And it must keep toggling, not flip once and stop.
        val toggles = phases.zipWithNext().count { (a, b) -> a != b }
        assertTrue(
            "H1: the caret toggled only $toggles time(s) over ${phases.size} half-periods ($phases); it must " +
                "keep blinking for ever, in both keyboard states",
            toggles >= 4,
        )
    }

    @Test
    fun h1TheCaretTogglesAtTheSameHalfSecondWithTheKeyboardOpen() {
        setComposer(keyboardVisible = true)
        compose.onNodeWithTag("chat_composer").performTextInput("line one\nline two")
        compose.waitForIdle()

        val phases = phasesAtHalfPeriods(steps = 6)
        val toggles = phases.zipWithNext().count { (a, b) -> a != b }
        assertTrue(
            "H1: with the keyboard OPEN the caret toggled only $toggles time(s) over ${phases.size} " +
                "half-periods ($phases); 500 ms on and 500 ms off means one toggle per half-period",
            toggles >= 3,
        )
    }

    @Test
    fun h1TheBlinkIsNotAFunctionOfTheKeyboardState() {
        // The regression this pins is precise: hiding the keyboard flipped the caret to solid ON and left it
        // there. So the state must keep moving AFTER the keyboard closes, which the two tests above cannot
        // prove alone - they each build the composer in one state. Here the keyboard goes from up to down
        // mid-test and the caret must still toggle afterwards.
        setComposer(keyboardVisible = true)
        compose.onNodeWithTag("chat_composer").performTextInput("line one\nline two")
        compose.waitForIdle()

        compose.runOnIdle { keyboardUp.value = false }
        compose.mainClock.autoAdvance = false
        val afterClose = mutableListOf<Boolean>()
        try {
            repeat(8) {
                repeat(STEPS_PER_HALF_PERIOD) { compose.mainClock.advanceTimeBy(FRAME_MS) }
                afterClose.add(caretOn())
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        val toggles = afterClose.zipWithNext().count { (a, b) -> a != b }
        assertTrue(
            "H1: after the keyboard closed, the caret toggled only $toggles time(s) ($afterClose). Closing " +
                "the keyboard must not freeze the caret - that is the 113-frame defect.",
            toggles >= 3,
        )
        assertNotEquals(
            "H1: the caret froze at a single value after the keyboard closed: $afterClose",
            1, afterClose.distinct().size,
        )
    }

    private companion object {
        /** One 24 fps frame, as a Long because advanceTimeBy takes Long - the mistake fixed in an earlier round. */
        const val FRAME_MS = 42L

        /** 12 frames of 41.7 ms is 500 ms, the measured half-period. 12 x 42 = 504, close enough that the
         *  toggle has certainly happened and not happened twice. */
        const val STEPS_PER_HALF_PERIOD = 12
    }
}
