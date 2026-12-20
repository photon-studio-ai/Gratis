// F3 — THE CARD'S OUTER HEIGHT MUST NEVER WOBBLE.
//
// The owner's recording 1000433162: a tall-card reopen showed an outer height of 580..646 px instead of
// 679 for about 7 frames (624-628: 580, 670, 678, 667, 678; 755-761: 593, 595, 616, 611, 637, 643, 646) and
// then popped to 679. 679 px is the seven-line card's fill; the OUTER height at seven lines is 683 px
// (248.4 dp at 1 dp = 2.75 px), which is what this file asserts.
//
// THE RULE: outer height = 287 + 66 x (lines - 1) px, maximum 683, in EVERY frame - including when the
// keyboard is opening, closing, or the field is being re-measured. This test walks the keyboard's side of
// the state machine frame by frame with a controlled clock and asserts the height every frame.
//
// WHAT IT CANNOT PROVE: a JVM test has no IME, so it cannot reproduce the exact width transient that made
// the count dip on the phone. What it does prove is that the counted line count - the thing the height is a
// function of - never falls while the text is unchanged, which is the defect's root; and that the height is
// exactly the owner's formula at every line count. The 7-frame wobble itself stays a device check.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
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
class ComposerF3HeightUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f
    private val keyboardUp = mutableStateOf(true)
    private var contentSet = false

    /** One 24 fps frame of the owner's recording, as a Long for advanceTimeBy. */
    private val frameMs = 42L

    private fun setComposer(up: Boolean) {
        if (!contentSet) {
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
                        )
                    }
                }
            }
        }
        keyboardUp.value = up
        compose.waitForIdle()
    }

    private fun cardPx(): Rect =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun heightPx(): Float = cardPx().height

    /** The owner's formula, in HIS px: 287 at one line, +66 per extra line, capped at 683. */
    private fun expectedPx(lines: Int): Float = 287f + 66f * (minOf(lines, 7).coerceAtLeast(1) - 1)

    @Test
    fun f3SevenLinesKeepSixHundredEightyThreePxThroughAnOpenAndClose() {
        setComposer(up = true)
        compose.onNodeWithTag("chat_composer").performTextClearance()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer")
            .performTextInput((1..7).joinToString("\n") { "line $it" })
        compose.waitForIdle()
        assertEquals(
            "F3: seven lines must be the owner's 683 px outer card (248.4 dp)",
            683f, heightPx(), 2f
        )

        // Every frame of a close, then every frame of the reopen: the height may not move at all.
        compose.mainClock.autoAdvance = false
        val frames = mutableListOf<Float>()
        keyboardUp.value = false
        repeat(12) {
            compose.mainClock.advanceTimeBy(frameMs)
            frames.add(heightPx())
        }
        keyboardUp.value = true
        repeat(12) {
            compose.mainClock.advanceTimeBy(frameMs)
            frames.add(heightPx())
        }
        compose.mainClock.autoAdvance = true

        frames.forEachIndexed { i, h ->
            assertEquals(
                "F3 frame ${i + 1}: the seven-line card's outer height is $h px " +
                    "(${h / pxPerDp} dp); it must stay at 683 px (248.4 dp) in every frame",
                683f, h, 2f
            )
        }
    }

    @Test
    fun f3TheHeightIsTheOwnersFormulaAtEveryLineCount() {
        setComposer(up = true)
        for (lines in 1..7) {
            compose.onNodeWithTag("chat_composer").performTextClearance()
            compose.waitForIdle()
            if (lines > 1) {
                compose.onNodeWithTag("chat_composer")
                    .performTextInput((1..lines).joinToString("\n") { "line $it" })
            } else {
                compose.onNodeWithTag("chat_composer").performTextInput("one")
            }
            compose.waitForIdle()
            assertEquals(
                "F3: $lines lines must be ${expectedPx(lines)} px " +
                    "(${expectedPx(lines) / pxPerDp} dp) - 287 + 66 per extra line",
                expectedPx(lines), heightPx(), 3f
            )
        }
    }
}
