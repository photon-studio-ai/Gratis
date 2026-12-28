// ROUND 16 ITEM B (owner, 2026-12-28): THE PILL NAME ROLLS when the model changes (and the effort label
// rolls the same way): the old text slides UP and out, the new text comes from BELOW, ~150 ms.
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.PillRollProgressKey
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
class ModelPillRollRound16Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun existsText(text: String): Boolean =
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun progress(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[PillRollProgressKey]

    private fun render(label: androidx.compose.runtime.MutableState<String>) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF181818))
                        .padding(horizontal = composerDpFromPx(44f).dp)
                        .padding(bottom = composerDpFromPx(46f).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(onSend = {}, modelLabel = label.value)
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun thePillNameRollsOldOutUpAndNewInFromBelowIn150Ms() {
        val label = mutableStateOf("Gratis 1 Medium")
        render(label)
        assertTrue("the pill starts with the old name", existsText("Gratis 1"))
        assertTrue("at rest only the current text is composed", !existsText("Gratis 2 Fast"))
        assertEquals("roll at rest", 1f, progress("model_pill_name"), 0.001f)

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { label.value = "Gratis 2 Fast Medium" }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(48)
        compose.waitForIdle()
        // MID-ROLL: BOTH the old name (leaving upward) and the new name (arriving from below) are drawn,
        // and the progress is between 0 and 1.
        assertTrue("the old name must still be drawn mid-roll", existsText("Gratis 1"))
        assertTrue("the new name must be drawn mid-roll", existsText("Gratis 2 Fast"))
        val mid = progress("model_pill_name")
        assertTrue("roll progress must be between 0 and 1 at ~48 ms (was $mid)", mid > 0f && mid < 1f)
        assertEquals("only the NEW text carries the pill-name tag", 1, compose.onAllNodesWithTag("model_pill_name", useUnmergedTree = true).fetchSemanticsNodes().size)
        // The effort word did not change, so it does not roll.
        assertEquals("the effort label is at rest", 1f, progress("model_pill_effort"), 0.001f)

        // AFTER ~150 ms: the old text is gone, the new text is at rest (progress 1).
        compose.mainClock.advanceTimeBy(180)
        compose.waitForIdle()
        assertTrue("the old name must be gone after the roll", !existsText("Gratis 1"))
        assertTrue("the new name must remain", existsText("Gratis 2 Fast"))
        assertEquals("roll finished", 1f, progress("model_pill_name"), 0.001f)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun theEffortLabelRollsTheSameWayWhenTheEffortChanges() {
        val label = mutableStateOf("Gratis 1 Medium")
        render(label)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { label.value = "Gratis 1 High" }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(48)
        compose.waitForIdle()
        assertTrue("the old effort word must still be drawn mid-roll", existsText("Medium"))
        assertTrue("the new effort word must be drawn mid-roll", existsText("High"))
        val mid = progress("model_pill_effort")
        assertTrue("the effort roll must be running at ~48 ms (was $mid)", mid > 0f && mid < 1f)
        assertEquals("the unchanged name stays at rest", 1f, progress("model_pill_name"), 0.001f)
        compose.mainClock.advanceTimeBy(180)
        compose.waitForIdle()
        assertTrue("the old effort word must be gone after the roll", !existsText("Medium"))
        assertTrue("the new effort word remains", existsText("High"))
        assertEquals("effort roll finished", 1f, progress("model_pill_effort"), 0.001f)
        compose.mainClock.autoAdvance = true
    }
}
