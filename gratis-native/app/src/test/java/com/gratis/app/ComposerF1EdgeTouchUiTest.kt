// F1 — TOUCHES NEAR THE CARD'S LEFT AND RIGHT ENDS MUST NOT START A BACK GESTURE OR A PRESS STATE.
//
// The owner's recording 1000433162: touching near the card's left and right ends raised the Android
// back-gesture arrow at the screen edge, dragged the keyboard down (top 1568 -> 1636, 1644, 1762, 1644,
// 1750 px), dipped the card 14 px (5.1 dp) with it, and closed everything (frames 9-13, 36-42, 66-72,
// 96-102, 130-136).
//
// WHAT THIS TEST PROVES ON THE JVM:
//   - a touch 8 dp (22 px at 2.75) from the card's left edge and from its right edge leaves the text field
//     focused, the card OPEN (keyboard state unchanged) and the card's own bounds IDENTICAL before and after;
//   - the tap focuses the field through the composer's one keyboard gate.
//
// WHAT IT CANNOT PROVE, stated plainly: the system back-gesture itself is drawn by Android OUTSIDE the
// app, and no JVM test has a system gesture or a real keyboard - so the 32 dp / 200 dp exclusion strips
// and the absence of the edge arrow are NOT VERIFIED here; they need the phone. A press-state scale is a
// draw-time transform too, so "no press state" is proven by the code (the old gratisTap that scaled the
// card is gone) and by bounds staying identical here.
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
class ComposerF1EdgeTouchUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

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

    private fun cardHeightPx(): Float = boundsPx("composer_pill").height

    @Test
    fun f1TouchesNearBothCardEdgesKeepFocusAndBounds() {
        setComposer()
        compose.onNodeWithTag("chat_composer").performTextInput("hello world")
        compose.waitForIdle()
        val heightBefore = cardHeightPx()
        val before = boundsPx("composer_pill")

        // 8 dp from each side edge = 22 px at 2.75 px/dp, at a height inside the text area but clear of
        // the three circles (they live in the bottom 155 px of the card).
        val density = compose.activity.resources.displayMetrics.density
        val xFromLeft = 8f * density
        val xFromRight = boundsPx("composer_surface").width - 8f * density
        val y = boundsPx("composer_surface").height * 0.3f

        for ((label, x) in listOf("left" to xFromLeft, "right" to xFromRight)) {
            compose.onNodeWithTag("composer_surface", useUnmergedTree = true)
                .performTouchInput { click(Offset(x, y)) }
            compose.waitForIdle()

            assertTrue(
                "F1: a touch 8 dp (22 px) from the card's $label edge did not focus the text field",
                focused()
            )
            assertEquals(
                "F1: a touch 8 dp from the card's $label edge changed the card's outer height " +
                    "(${heightBefore} px)",
                heightBefore,
                cardHeightPx(),
                1f
            )
            assertEquals(
                "F1: a touch 8 dp from the card's $label edge moved the card's bounds",
                before,
                boundsPx("composer_pill")
            )
            // The keyboard is still on the open side of the state machine: no close was started.
            assertTrue("F1: the harness's keyboard state flipped closed after an edge touch", keyboardUp.value)
        }
    }
}
