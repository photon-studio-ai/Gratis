// Voice mode is the WHITE disc's feature: a full-screen page where the owner talks to the AI and the AI
// answers out loud. These tests prove the page exists, names each honest phase, and that both ways out
// really close it. The microphone and the speaker cannot run in a JVM, so the loop itself is proven on the
// phone; the page and its controls are proven here.
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gratis.app.data.VoicePhase
import com.gratis.app.ui.VoiceModeOverlay
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h871dp")
class VoiceModeOverlayUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun wave(value: Float) = FloatArray(32) { value }

    private fun open(
        phase: VoicePhase = VoicePhase.LISTENING,
        heard: String = "",
        reply: String = "",
        error: String = "",
        onClose: () -> Unit = {}
    ) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                VoiceModeOverlay(
                    phase = phase,
                    wave = wave(0.4f),
                    heard = heard,
                    reply = reply,
                    error = error,
                    onClose = onClose
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun listeningPageShowsTheLiveStateAndBothWaysOutClose() {
        var closes = 0
        open(phase = VoicePhase.LISTENING, onClose = { closes++ })
        compose.onNodeWithTag("voice_mode_overlay").assertIsDisplayed()
        compose.onNodeWithText("Listening…").assertIsDisplayed()
        compose.onNodeWithTag("voice_mode_close").assertIsDisplayed().performClick()
        assertEquals("the End disc must close voice mode", 1, closes)
        compose.onNodeWithContentDescription("Close voice mode").performClick()
        assertEquals("the top X must close voice mode", 2, closes)
    }

    @Test
    fun thinkingAndSpeakingNameTheirOwnState() {
        open(phase = VoicePhase.THINKING, heard = "write a haiku")
        compose.onNodeWithText("Thinking…").assertIsDisplayed()
        compose.onNodeWithText("write a haiku").assertIsDisplayed()
    }

    @Test
    fun speakingPageShowsTheAnswerAndUnavailableExplainsItself() {
        open(phase = VoicePhase.SPEAKING, heard = "hello", reply = "Rain taps the roof tiles.")
        compose.onNodeWithText("Speaking…").assertIsDisplayed()
        compose.onNodeWithText("Rain taps the roof tiles.").assertIsDisplayed()
    }

    @Test
    fun unavailablePageShowsThePlainReason() {
        open(phase = VoicePhase.UNAVAILABLE, error = "Speech recognition is not available on this device.")
        compose.onNodeWithText("Microphone unavailable").assertIsDisplayed()
        compose.onNodeWithText("Speech recognition is not available on this device.").assertIsDisplayed()
    }
}
