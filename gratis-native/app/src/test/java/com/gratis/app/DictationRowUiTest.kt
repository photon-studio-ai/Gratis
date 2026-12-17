// The recording row, rebuilt from the owner's own Claude mic clip (2026-12-17).
//
// The clip measures: X disc, a centred 32-bar waveform (2.9 dp bars, 5.8 dp pitch, dots for silence), a
// stop square, and a WHITE send disc with a DARK arrow. This test proves the row exists, that every one of
// the three controls really runs its action, that the send disc is the measured white, and it writes a
// picture so the row can be compared with the clip without a phone.
package com.gratis.app

import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.VoiceRecordingRow
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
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
class DictationRowUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun wave(): FloatArray = FloatArray(32) { i ->
        // A realistic shape: quiet at the ends, speech in the middle. This is FIXTURE DATA for a picture
        // test, never used by the app at runtime.
        val centred = 1f - kotlin.math.abs(i - 16) / 16f
        (0.15f + 0.85f * centred).coerceIn(0f, 1f)
    }

    private fun showRow(onCancel: () -> Unit = {}, onStop: () -> Unit = {}, onSend: () -> Unit = {}) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF151515)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .width(344.dp)
                            .height(52.dp)
                            .background(Color(0xFF20201E))
                            .testTag("dictation_row"),
                        contentAlignment = Alignment.Center
                    ) {
                        VoiceRecordingRow(
                            wave = wave(),
                            onCancel = onCancel,
                            onStop = onStop,
                            onSend = onSend,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun everyTakeControlRunsItsOwnAction() {
        var cancel = 0
        var stop = 0
        var send = 0
        showRow(onCancel = { cancel++ }, onStop = { stop++ }, onSend = { send++ })
        compose.onNodeWithTag("voice_cancel").assertIsDisplayed().performClick()
        assertEquals("X must cancel", 1, cancel)
        compose.onNodeWithTag("voice_stop").assertIsDisplayed().performClick()
        assertEquals("square must stop", 1, stop)
        compose.onNodeWithTag("voice_send").assertIsDisplayed().performClick()
        assertEquals("arrow must send", 1, send)
        assertEquals("X must not send", 0, send - 1)
        compose.onNodeWithTag("voice_waveform_live").assertIsDisplayed()
    }

    @Test
    fun sendDiscIsWhiteWithTheDarkArrowAndTheRowIsCaptured() {
        showRow()
        val file = File(compose.activity.cacheDir, "dictation-send.png")
        compose.onNodeWithTag("voice_send").captureRoboImage(file.absolutePath)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
        val fill = bitmap.getPixel(bitmap.width / 2, 4)
        val r = (fill shr 16) and 0xFF
        val g = (fill shr 8) and 0xFF
        val b = fill and 0xFF
        assertTrue("send disc must be the measured white #F5F5F3, got r=$r g=$g b=$b", r > 235 && g > 235 && b > 230)
        // The arrow ink must be DARK on that white, as in the clip.
        val centre = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        val cr = (centre shr 16) and 0xFF
        assertTrue("the up arrow must be dark on the white disc, got r=$cr", cr < 120)

        compose.onNodeWithTag("dictation_row")
            .captureRoboImage("build/screenshots/dictation-row-dark.png")
    }
}
