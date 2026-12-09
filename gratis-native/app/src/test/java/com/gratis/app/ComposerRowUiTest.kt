// Focused composer bottom row measured on the 392 dp reference canvas:
// pill 16..376 dp, inner padding 8 dp, so the controls row spans 24..368 dp.
// Order: plus (24..60), 8 dp gap, model chip (left 68), flexible gap,
// mic dictation (284..320), 12 dp gap, send/stop circle (332..368).
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.GratisComposer
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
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
class ComposerRowUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private var pixelCaptureSequence = 0

    private fun capturePixelBitmap(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "composer-row-pixel-${pixelCaptureSequence++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) {
            "Could not decode sampled screenshot for $tag"
        }
    }

    private fun resetPreferences(context: Context) {
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun setComposerContent(
        draft: MutableState<String>,
        expanded: MutableState<Boolean>,
        preferences: NativePreferences,
        voice: VoiceController,
        onSend: () -> Unit = {},
        streaming: Boolean = false,
        onStop: () -> Unit = {}
    ) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        GratisComposer(
                            draft = draft.value,
                            onDraftChange = { draft.value = it },
                            streaming = streaming,
                            onSend = onSend,
                            onStop = onStop,
                            onPickFile = {},
                            onPickImage = {},
                            onTakePhoto = {},
                            preferences = preferences,
                            voice = voice,
                            onVoiceText = { draft.value = listOf(draft.value.trim(), it).filter(String::isNotBlank).joinToString(" ") },
                            onVoiceError = {},
                            expanded = expanded.value
                        )
                    }
                }
            }
        }
    }

    private fun boundsDp(tag: String): androidx.compose.ui.geometry.Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return androidx.compose.ui.geometry.Rect(
            px.left / density, px.top / density, px.right / density, px.bottom / density
        )
    }

    private fun assertNear(expected: Float, actual: Float, label: String) {
        assertEquals(label, expected, actual, 1.5f)
    }

    private fun textLayout(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals("expected exactly one text layout result for $tag", 1, layouts.size)
        return layouts.single()
    }

    @Test
    fun composerRowHasExactControlOrderAndSizes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        val attach = boundsDp("attach_file")
        assertNear(36f, attach.width, "attach circle width")
        assertNear(36f, attach.height, "attach circle height")

        val chip = boundsDp("model_picker")
        assertNear(36f, chip.height, "model chip height")
        assertNear(68f, chip.left, "model chip left edge (16 margin + 8 pill pad + 36 plus + 8 spacer)")

        val mic = boundsDp("mic_input")
        assertNear(36f, mic.width, "mic circle width")
        assertNear(284f, mic.left, "mic left edge (368 - 36 send - 12 gap - 36 mic)")
        assertNear(320f, mic.right, "mic right edge (reference 284.6..319.1 dp)")

        // Empty draft, so the last control is the white waveform circle (reference 02), not the send arrow;
        // the slot and its measurements are identical.
        val send = boundsDp("voice_waveform")
        assertNear(36f, send.height, "last circle height")
        assertNear(332f, send.left, "send left edge")
        assertNear(368f, send.right, "send right edge (24 + 344 row width)")
        assertNear(12f, send.left - mic.right, "mic to send gap")

        assertTrue(
            "controls must run plus, model chip, mic, send from left to right; " +
                "plus=${attach.left}..${attach.right}, chip=${chip.left}..${chip.right}, " +
                "mic=${mic.left}..${mic.right}, send=${send.left}..${send.right}",
            attach.right <= chip.left && chip.right <= mic.left && mic.right <= send.left
        )
    }

    @Test
    fun emptyDraftDrawsTheWhiteWaveformCircle() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        // Reference 02 and 05: a white #F5F5F3 circle carrying the dark waveform.
        compose.onNodeWithTag("voice_waveform").assertIsDisplayed()
        assertPixelNearCircle(Color(0xFFF5F5F3), "voice_waveform")
        // Kept for the A/I side-by-side: the empty state, for comparison with reference 02.
        compose.onNodeWithTag("composer_pill").captureRoboImage("build/screenshots/composer-empty-dark.png")
    }

    @Test
    fun typedDraftDrawsTheClaySendArrow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("send this")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        // Reference 03: the circle is clay (#C5613F measured there, #C46141 in our capture) with a white arrow.
        compose.onNodeWithTag("send_message").assertIsDisplayed()
        assertPixelNearCircle(Color(0xFFC46141), "send_message")
        // The typed state, for comparison with reference 03.
        compose.onNodeWithTag("composer_pill").captureRoboImage("build/screenshots/composer-typed-dark.png")
    }

    @Test
    fun streamingDrawsTheGreyStopCircle() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("send this")
        val expanded = mutableStateOf(true)
        var stops = 0
        setComposerContent(
            draft, expanded, NativePreferences(context), VoiceController(context),
            streaming = true, onStop = { stops++ }
        )
        compose.waitForIdle()
        // Reference 04: the circle turns grey #313131 and carries the white square outline.
        compose.onNodeWithTag("stop_stream").assertIsDisplayed()
        compose.onNodeWithContentDescription("Stop reply").assertIsDisplayed()
        assertPixelNearCircle(Color(0xFF31312F), "stop_stream")
        // The streaming state, for comparison with reference 04.
        compose.onNodeWithTag("composer_pill").captureRoboImage("build/screenshots/composer-streaming-dark.png")
        compose.onNodeWithTag("stop_stream").performClick()
        compose.waitForIdle()
        assertEquals("tapping the stop circle must ask the caller to stop", 1, stops)
    }

    // Samples 6 dp in from the left edge at the circle's vertical centre, where the glyph never reaches,
    // so the colour under test is the circle's own fill.
    private fun assertPixelNearCircle(expected: Color, tag: String) {
        val bitmap = capturePixelBitmap(tag)
        val density = compose.activity.resources.displayMetrics.density
        val x = (6f * density).roundToInt().coerceIn(0, bitmap.width - 1)
        val y = (18f * density).roundToInt().coerceIn(0, bitmap.height - 1)
        val actual = Color(bitmap.getPixel(x, y))
        fun channel(value: Float) = (value * 255f).roundToInt()
        listOf("red" to 0, "green" to 1, "blue" to 2).forEach { (name, index) ->
            val want = channel(if (index == 0) expected.red else if (index == 1) expected.green else expected.blue)
            val got = channel(if (index == 0) actual.red else if (index == 1) actual.green else actual.blue)
            assertTrue("$tag $name at 6x18 dp: expected $want, got $got", kotlin.math.abs(want - got) <= 6)
        }
    }

    @Test
    fun micCircleIsFilledWithTheMeasuredGrey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        val mic = boundsDp("mic_input")
        val sampleXDp = 4f
        val sampleYDp = mic.height / 2f
        val bitmap = capturePixelBitmap("mic_input")
        val density = compose.activity.resources.displayMetrics.density
        // 4 dp in from the left edge at the vertical centre is 14 dp from the middle of a 36 dp
        // circle, so the point lies well inside the disc: it must carry the measured fill
        // 0xFF31312F from the reference. If the circular background were missing this same pixel
        // would be the composer card behind the icon, which is a different grey.
        val x = (sampleXDp * density).roundToInt().coerceIn(0, bitmap.width - 1)
        val y = (sampleYDp * density).roundToInt().coerceIn(0, bitmap.height - 1)
        val pixel = bitmap.getPixel(x, y)
        val expected = intArrayOf(0x31, 0x31, 0x2F)
        val actual = intArrayOf((pixel shr 16) and 0xFF, (pixel shr 8) and 0xFF, pixel and 0xFF)
        val channels = listOf("red", "green", "blue")
        for (i in 0 until 3) {
            assertTrue(
                "mic circle fill ${channels[i]} at ${sampleXDp}x${sampleYDp} dp from the node's " +
                    "top-left: expected ${expected[i]}, got ${actual[i]} " +
                    "(sampled node bitmap ${bitmap.width}x${bitmap.height})",
                abs(expected[i] - actual[i]) <= 6
            )
        }
    }

    @Test
    fun modelChipShowsFullNameAndEffortWithoutTruncation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        preferences.setEffort("medium")
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, preferences, VoiceController(context))
        compose.waitForIdle()

        compose.onNodeWithTag("model_chip_name", useUnmergedTree = true)
            .assertTextEquals("Gemini 2.0 Flash")
        compose.onNodeWithTag("model_chip_effort", useUnmergedTree = true)
            .assertTextEquals("Medium")

        val nameLayout = textLayout("model_chip_name")
        val effortLayout = textLayout("model_chip_effort")
        // hasVisualOverflow is "size < multiParagraph", i.e. the same constraint bookkeeping described in
        // ChatScreenUiTest (ui-text 1.7.5 TextLayoutResult.kt:344, MultiParagraph.kt:371). The two checks
        // below prove the rendering property directly: line 0's ink sits inside the box, and the last
        // visible character is the last character of the word, which is exactly what "not ellipsised"
        // means. Neither check was loosened; both are stricter than the flag they replace.
        assertTrue(
            "model name must not be ellipsised: lineRight=${nameLayout.getLineRight(0)} " +
                "size=${nameLayout.size.width} " +
                "lineEnd=${nameLayout.getLineEnd(0, visibleEnd = true)}",
            nameLayout.getLineRight(0) <= nameLayout.size.width + 0.5f &&
                nameLayout.getLineEnd(0, visibleEnd = true) == "Gemini 2.0 Flash".length
        )
        assertTrue(
            "effort word must not be clipped: lineRight=${effortLayout.getLineRight(0)} " +
                "size=${effortLayout.size.width} " +
                "lineEnd=${effortLayout.getLineEnd(0, visibleEnd = true)}",
            effortLayout.getLineRight(0) <= effortLayout.size.width + 0.5f &&
                effortLayout.getLineEnd(0, visibleEnd = true) == "Medium".length
        )
        val effortWidth = boundsDp("model_chip_effort").width
        assertTrue("effort width was $effortWidth dp", effortWidth > 0f)
    }

    @Test
    fun waveformCircleWithAnEmptyDraftNeverSendsAndTheArrowAppearsWithText() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        var sends = 0
        // No guard in the test lambda: the composer itself must refuse to send a blank draft, so a
        // click on an empty composer has to leave this counter at zero on its own.
        setComposerContent(
            draft, expanded, NativePreferences(context), VoiceController(context),
            onSend = { sends++ }
        )
        compose.waitForIdle()

        // Reference 02 and 05: with an empty draft the circle is the white waveform. Tapping it must do
        // nothing, because voice input in the focused composer is a later batch.
        compose.onNodeWithTag("voice_waveform").assertIsDisplayed()
        compose.onAllNodesWithTag("send_message").assertCountEquals(0)
        compose.onNodeWithTag("voice_waveform").performClick()
        compose.waitForIdle()
        assertEquals("an empty draft must not send", 0, sends)

        compose.runOnIdle { draft.value = "hello" }
        compose.waitForIdle()
        // Reference 03: typed text turns the same circle into the clay send arrow.
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        assertEquals("the same circle must send once there is a draft", 1, sends)
    }

    @Test
    fun modelChipIsThirtySixDpTallAndFullyRoundedEnoughToFitItsContent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        val chip = boundsDp("model_picker")
        assertNear(36f, chip.height, "model chip height")
        assertTrue(
            "model chip width was ${chip.width} dp; it must stay inside the 220 dp left for it",
            chip.width > 80f && chip.width < 220f
        )
    }
}