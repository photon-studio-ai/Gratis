// Chat composer bounds use the measured 392 dp reference canvas:
// state A 360 x 52 dp; state B 360 x 100 dp; controls 36 dp;
// 24 dp state-B corner radius; 24 sp placeholder; 175 ms expansion/fade.
package com.gratis.app

import android.content.Context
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
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.GratisComposer
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ChatScreenUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private var pixelCaptureSequence = 0

    private fun capturePixelBitmap(tag: String): android.graphics.Bitmap {
        val file = File(compose.activity.cacheDir, "chat-pixel-${pixelCaptureSequence++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "Could not decode sampled screenshot for $tag" }
    }

    private fun launch() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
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
        onPickFile: () -> Unit = {},
        onPickImage: () -> Unit = {},
        onTakePhoto: () -> Unit = {},
        onSend: () -> Unit = {},
        onMicDictate: () -> Unit = {},
        onOpenVoiceMode: () -> Unit = {}
    ) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        GratisComposer(
                            draft = draft.value,
                            onDraftChange = { draft.value = it },
                            streaming = false,
                            onSend = onSend,
                            onStop = {},
                            onPickFile = onPickFile,
                            onPickImage = onPickImage,
                            onTakePhoto = onTakePhoto,
                            preferences = preferences,
                            voice = voice,
                            onVoiceText = { draft.value = listOf(draft.value.trim(), it).filter(String::isNotBlank).joinToString(" ") },
                            onVoiceError = {},
                            onMicDictate = onMicDictate,
                            onOpenVoiceMode = onOpenVoiceMode,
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

    // Same 1.5 dp tolerance as [assertNear], but the message always names the element, the expected
    // dp and the measured dp, so a failure can be read without opening the test.
    private fun assertDp(element: String, expected: Float, actual: Float, where: String = "") {
        assertEquals("$element | expected ${expected}dp, actual ${actual}dp ${if (where.isBlank()) "" else "($where)"}", expected, actual, 1.5f)
    }

    // TextLayoutResult reports the line advance in pixels; this turns it into dp for the dp maths.
    private fun densityValue(): Float = compose.activity.resources.displayMetrics.density

    private fun assertPixelNear(expected: Color, tag: String, xDp: Float, yDp: Float) {
        val bitmap = capturePixelBitmap(tag)
        val density = compose.activity.resources.displayMetrics.density
        val x = (xDp * density).roundToInt().coerceIn(0, bitmap.width - 1)
        val y = (yDp * density).roundToInt().coerceIn(0, bitmap.height - 1)
        val actual = Color(bitmap.getPixel(x, y))
        fun channel(value: Float) = (value * 255f).roundToInt()
        assertTrue("$tag red: expected ${channel(expected.red)}, got ${channel(actual.red)}",
            abs(channel(expected.red) - channel(actual.red)) <= 6)
        assertTrue("$tag green: expected ${channel(expected.green)}, got ${channel(actual.green)}",
            abs(channel(expected.green) - channel(actual.green)) <= 6)
        assertTrue("$tag blue: expected ${channel(expected.blue)}, got ${channel(actual.blue)}",
            abs(channel(expected.blue) - channel(actual.blue)) <= 6)
    }


    @Test
    fun composerExposesWorkingFilePickerEntry() {
        launch()
        compose.onNodeWithTag("attach_file").assertIsDisplayed()
    }

    @Test
    fun composerStateAHasOneRowNoModelChipAndMeasuredBounds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(false)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        val pill = boundsDp("composer_pill")
        assertNear(16f, pill.left, "state A left margin")
        assertNear(376f, pill.right, "state A right edge")
        assertNear(360f, pill.width, "state A width")
        assertNear(52f, pill.height, "state A height")
        // THE RESTING FIELD IS BETWEEN THE PLUS AND THE MIC: 16 card margin + 8 pad + 36 plus + 12 gap
        // = 72 dp, and it ends 100 dp short of the card's right edge so the mic (284..320) and the voice
        // disc (332..368) are never covered.
        assertNear(72f, boundsDp("composer_text_row").left, "state A text left")
        assertNear(204f, boundsDp("composer_text_row").width, "state A text width")
        assertNear(8f, boundsDp("composer_text_row").top - pill.top, "state A row top inset")
        assertNear(36f, boundsDp("composer_text_row").height, "state A one-row height")
        assertNear(24f, boundsDp("attach_file").left, "state A plus left")
        // BOTH RIGHT-HAND DISCS EXIST AGAIN: the grey mic at 284..320 (dictate) and the white waveform
        // disc at 332..368 (listen-and-send / send arrow). The owner's screenshot shows both; the build
        // that deleted the mic is why the composer looked incomplete.
        assertNear(284f, boundsDp("mic_input").left, "state A mic left")
        assertNear(36f, boundsDp("mic_input").height, "state A mic diameter")
        assertNear(332f, boundsDp("voice_waveform").left, "state A waveform left")
        assertNear(36f, boundsDp("attach_file").height, "state A plus diameter")
        assertNear(36f, boundsDp("voice_waveform").height, "state A waveform diameter")
        compose.onNodeWithTag("composer_placeholder", useUnmergedTree = true).assertIsDisplayed()
        // ONE placeholder in both states now: "Chat with Gratis" is 7.1984 em at 18 sp = 129.6 dp,
        // which is what the owner's newest screenshot shows with the keyboard up as well as down.
        val placeholderWidth = boundsDp("composer_placeholder").width
        assertTrue("placeholder width was $placeholderWidth dp", placeholderWidth in 127f..133f)
        compose.onAllNodesWithTag("model_picker").assertCountEquals(0)
    }

    @Test
    fun composerStateBHasTwoRowsAndMeasuredBounds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        // A fresh store now starts on the offline demo "Gratis 1"; this test measures the chip with a
        // two-word keyed model name, so the Gemini pair is pinned explicitly.
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        setComposerContent(draft, expanded, preferences, VoiceController(context))
        compose.waitForIdle()

        val pill = boundsDp("composer_pill")
        assertDp("composer_pill.left", 16f, pill.left, "state B: 16 dp side margin")
        assertDp("composer_pill.right", 376f, pill.right, "state B: 392 - 16")
        assertDp("composer_pill.width", 360f, pill.width, "state B: 360 dp card, chat-spec")
        assertDp("composer_pill.height", 100f, pill.height, "state B: 16 + 24 + 16 + 36 + 8 = 100, chat-spec")
        // boundsDp() reports the box of the semantics node the tag is attached to: the tag sits INSIDE
        // this row's own 6 dp inner padding (nothing clickable outside it takes the bounds — unlike
        // "composer_pill", whose clickable node is outside its padding and therefore reports the full
        // 360 x 100), so the measured box is the row's content box, 24 + 6 .. 368 - 6 = 30 .. 362, 332 dp
        // wide. 30 dp is the measured text position of study/measure/03-typing-dark.md ("14 css from the
        // card's left edge", card left 16), and state A, whose inner padding is 0, reports 24 / 344.
        assertDp("composer_text_row.left", 30f, boundsDp("composer_text_row").left, "state B: 16 + 8 pill pad + 6 inner pad")
        assertDp("composer_text_row.width", 332f, boundsDp("composer_text_row").width, "state B: 344 - 2 x 6 inner pad")
        assertDp("composer_text_row.top - pill.top", 16f, boundsDp("composer_text_row").top - pill.top, "state B top pad")
        assertDp("composer_text_row.height", 24f, boundsDp("composer_text_row").height, "one 24 dp line box")
        assertDp("composer_controls_row.top - pill.top", 56f, boundsDp("composer_controls_row").top - pill.top, "16 + 24 + 16")
        assertDp("composer_controls_row.height", 36f, boundsDp("composer_controls_row").height, "chat-spec bottom row")
        assertDp("attach_file.left", 24f, boundsDp("attach_file").left, "16 + 8 pill pad")
        assertDp("model_picker.left", 68f, boundsDp("model_picker").left, "24 + 36 plus + 8 gap, chat-spec 67.9")
        assertDp("model_picker.height", 36f, boundsDp("model_picker").height, "chat-spec chip height")
        // TWO DISCS AT THE RIGHT END, both measured: the grey mic at 284..320 (dictate) and the white
        // waveform disc at 332..368 (listen-and-send when empty, clay send arrow once there is text).
        // The draft is empty here, so the right slot holds the white waveform circle.
        assertDp("voice_waveform.left", 332f, boundsDp("voice_waveform").left, "368 - 36, chat-spec 332..368")
        assertDp("voice_waveform.height", 36f, boundsDp("voice_waveform").height, "chat-spec round button")
        assertDp("mic_input.left", 284f, boundsDp("mic_input").left, "reference 02 mic disc 284..320")
        assertDp("mic_input.height", 36f, boundsDp("mic_input").height, "reference 02 mic diameter")
        compose.onNodeWithText("Chat with Gratis").assertIsDisplayed()
        compose.onNodeWithTag("model_picker").assertIsDisplayed()
        compose.onNodeWithText("Gemini 2.0 Flash").assertIsDisplayed()
        compose.onNodeWithText("Medium").assertIsDisplayed()
    }

    @Test
    fun composerStateBExpandsUpwardForMultilineDraft() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        compose.runOnIdle { draft.value = "one\ntwo\nthree" }
        compose.waitForIdle()
        assertNear(72f, boundsDp("composer_text_row").height, "three-line text area")
        assertNear(148f, boundsDp("composer_pill").height, "three-line composer height")
        assertNear(36f, boundsDp("composer_controls_row").height, "three-line controls remain 36 dp")
    }

    @Test
    fun composerExpandsToStateBAfterTheAnimatedSizeTransition() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(false)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        assertNear(52f, boundsDp("composer_pill").height, "resting height")
        // The host expands the card when the keyboard opens; a JVM test cannot raise the IME, so the
        // same flag the host would flip is flipped here. The transition itself is what this proves.
        compose.runOnIdle { expanded.value = true }
        compose.waitUntil(1_000) { boundsDp("composer_pill").height >= 99f }
        assertNear(100f, boundsDp("composer_pill").height, "180 ms transition end")
    }

    @Test
    fun composerSampledPixelsMatchReferenceColoursWithinSixChannels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(false)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        assertPixelNear(Color(0xFF20201E), "composer_pill", 180f, 47f)
        assertPixelNear(Color(0xFF3C3C3A), "composer_pill", 180f, 0f)
        assertPixelNear(Color(0xFF323232), "attach_file", 6f, 18f)
        assertPixelNear(Color(0xFFF5F5F3), "voice_waveform", 6f, 18f)

        compose.runOnIdle { expanded.value = true }
        compose.waitForIdle()
        assertPixelNear(Color(0xFF2F2F2D), "model_picker", 6f, 18f)
        compose.runOnIdle { draft.value = "send" }
        compose.waitForIdle()
        assertPixelNear(Color(0xFFC46141), "send_message", 6f, 18f)
    }

    @Test
    fun sendButtonRespondsToRealClick() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("message")
        val expanded = mutableStateOf(true)
        var sends = 0
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context), onSend = { sends++ })
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        assertEquals(1, sends)
    }

    @Test
    fun micDictatesAndWhiteDiscOpensVoiceModeAsTwoDifferentActions() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(false)
        var dictates = 0
        var voiceModes = 0
        setComposerContent(
            draft, expanded, NativePreferences(context), VoiceController(context),
            onMicDictate = { dictates++ },
            onOpenVoiceMode = { voiceModes++ }
        )
        compose.waitForIdle()
        compose.onNodeWithTag("mic_input").performClick()
        assertEquals("the grey mic must start dictation", 1, dictates)
        assertEquals("dictation must not open voice mode", 0, voiceModes)
        compose.onNodeWithTag("voice_waveform").performClick()
        assertEquals("the white disc must open voice mode", 1, voiceModes)
        assertEquals("voice mode must not also dictate", 1, dictates)
    }

    @Test
    fun microphoneButtonRespondsToRealClick() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        // The single right-hand disc carries the voice control when the draft is empty.
        compose.onNodeWithTag("voice_waveform").performClick()
        compose.waitForIdle()
    }

    @Test
    fun waveformButtonRespondsToRealClick() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        // The white waveform disc is the collapsed-state control; the focused row ends with the same
        // disc, which today is already the voice control because the draft is empty. Clicking it here
        // therefore has to happen in state A.
        val expanded = mutableStateOf(false)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        compose.onNodeWithTag("voice_waveform").assertIsDisplayed().performClick()
        compose.waitForIdle()
    }

    @Test
    fun addToChatTilesInvokeCameraPhotosAndFilesActions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(false)
        var picked = ""
        setComposerContent(
            draft, expanded, NativePreferences(context), VoiceController(context),
            onPickFile = { picked = "files" },
            onPickImage = { picked = "photos" },
            onTakePhoto = { picked = "camera" }
        )
        compose.waitForIdle()
        compose.onNodeWithTag("attach_file").performClick()
        compose.onNodeWithTag("add_camera_entry").performClick()
        assertEquals("camera", picked)
        compose.onNodeWithTag("attach_file").performClick()
        compose.onNodeWithTag("add_photos_entry").performClick()
        assertEquals("photos", picked)
        compose.onNodeWithTag("attach_file").performClick()
        compose.onNodeWithTag("add_files_entry").performClick()
        assertEquals("files", picked)
    }

    @Test
    fun addToChatSheetCloseWorksAndUnbuiltRowsAreHidden() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(false)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        compose.onNodeWithTag("attach_file").performClick()
        compose.onNodeWithTag("add_sheet_title").assertIsDisplayed()
        // Rows that are not really built stay hidden: this app has no video capture path and no
        // connector system, so no node for them may exist. "Add to project" IS really built now
        // (it assigns the chat through ChatRepository.assignProject), so it must be present.
        compose.onAllNodesWithText("Record video").assertCountEquals(0)
        compose.onAllNodesWithText("Connectors").assertCountEquals(0)
        compose.onNodeWithTag("add_project_row").assertIsDisplayed()
        compose.onNodeWithTag("add_web_search_row").assertIsDisplayed()
        compose.onNodeWithTag("add_web_search_switch").assertIsDisplayed()
        compose.onNodeWithTag("sheet_close").performClick()
        compose.onAllNodesWithTag("composer_add_sheet").assertCountEquals(0)
    }

    @Test
    fun modelSheetEffortAndMoreModelsRowsRespondToClicks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        // A fresh store now starts on the offline demo "Gratis 1", and the check mark is drawn only on
        // the selected card (reference 13, and ModelSheetUiTest asserts exactly that). This test is about
        // the effort row and the More models row under a Gemini selection, so the pair is pinned here.
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        setComposerContent(draft, expanded, preferences, VoiceController(context))
        compose.waitForIdle()
        compose.onNodeWithTag("model_picker").performClick()
        compose.onNodeWithTag("model_sheet_title").assertIsDisplayed()
        compose.onNodeWithTag("model_check_gemini-2.0-flash", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithTag("model_check_gemini-2.5-pro").assertCountEquals(0)
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.0_flash", 1f, 30f)
        assertPixelNear(Color(0xFF20201E), "effort_row", 6f, 28f)
        compose.onNodeWithTag("effort_row").performScrollTo().performClick()
        compose.onNodeWithTag("effort_low").performClick()
        compose.onNodeWithText("Low").assertIsDisplayed()
        compose.onNodeWithTag("more_models").performScrollTo().performClick()
        compose.onNodeWithTag("model_option_nvidia_llama_3.1_8b_instruct").assertIsDisplayed()
        compose.onNodeWithTag("sheet_close").performClick()
        compose.onAllNodesWithTag("model_picker_sheet").assertCountEquals(0)
    }

    @Test
    fun configuredModelCardSelectsTheModelOnRealClick() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        context.getSharedPreferences("gratis_native_private_keys", Context.MODE_PRIVATE)
            .edit().putString("provider.gemini.key", "test-key-present").commit()
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, preferences, VoiceController(context))
        compose.waitForIdle()
        compose.onNodeWithTag("model_picker").performClick()
        compose.onNodeWithTag("model_option_gemini_gemini_2.5_pro").performClick()
        assertEquals("gemini-2.5-pro", preferences.selectedModel())
        compose.onAllNodesWithTag("model_picker_sheet").assertCountEquals(0)
    }


    @Test
    fun moreModelCardSelectsItsProviderOnRealClick() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, preferences, VoiceController(context))
        compose.waitForIdle()
        compose.onNodeWithTag("model_picker").performClick()
        compose.onNodeWithTag("more_models").performClick()
        compose.onNodeWithTag("model_option_nvidia_llama_3.1_8b_instruct").performScrollTo().performClick()
        assertEquals("nvidia", preferences.selectedProvider())
        assertEquals("meta/llama-3.1-8b-instruct", preferences.selectedModel())
        compose.onAllNodesWithTag("model_picker_sheet").assertCountEquals(0)
    }

    @Test
    fun modelChipIsAbsentUntilComposerIsFocusedAndThenOpensSheet() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        launch()
        compose.onAllNodesWithTag("model_picker").assertCountEquals(0)
        compose.onNodeWithTag("composer_pill").performClick()
        compose.onNodeWithTag("model_picker").assertIsDisplayed().performClick()
        compose.onAllNodesWithTag("focused_model_chip").assertCountEquals(0)
        compose.onNodeWithTag("model_picker_sheet").assertIsDisplayed()
        compose.onNodeWithTag("model_option_gemini_gemini_2.0_flash").assertIsDisplayed()
        compose.onNodeWithTag("effort_row").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("more_models").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun composerAddMenuShowsCameraPhotosAndFiles() {
        launch()
        compose.onNodeWithTag("attach_file").performClick()
        compose.onNodeWithText("Camera").assertIsDisplayed()
        assertPixelNear(Color(0xFF20201E), "add_camera_entry", 6f, 80f)
        compose.onNodeWithText("Photos").assertIsDisplayed()
        compose.onNodeWithText("Files").assertIsDisplayed()
    }

    @Test
    fun editingUserMessageReturnsItsTextToComposer() {
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput("check this code")
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("message_user").performClick()
        compose.onNodeWithContentDescription("Edit message").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").assertTextEquals("check this code")
    }

    @Test
    fun failedSendCanRetryWithoutDuplicatingTheUserMessage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        // Only a keyed provider can fail now, because the offline demo always answers. Gemini is selected
        // with no key saved, so ProviderClient refuses before it opens any connection.
        NativePreferences(context).setModel("gemini", "gemini-2.0-flash")
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput("Hello Gratis")
        compose.onNodeWithTag("send_message").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("retry_failed_send").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithTag("message_user").assertCountEquals(1)
        compose.onAllNodesWithTag("message_assistant").assertCountEquals(0)
        compose.onNodeWithTag("retry_failed_send").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("retry_failed_send").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithTag("message_user").assertCountEquals(1)
        compose.onAllNodesWithTag("message_assistant").assertCountEquals(0)
    }

    @Test
    fun slashHelpIsHandledLocallyWithoutAnApiKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput("/help")
        compose.onNodeWithTag("send_message").performClick()
        compose.onNodeWithText("Available commands:", substring = true).assertIsDisplayed()
    }

    @Test
    fun longPressingAUserMessageOpensItsContextActions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        // Same reason as failedSendCanRetryWithoutDuplicatingTheUserMessage: this test needs a settled
        // failed send, which the always-answering offline demo cannot produce.
        NativePreferences(context).setModel("gemini", "gemini-2.0-flash")
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput("Hold this message")
        compose.onNodeWithTag("send_message").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("retry_failed_send").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("message_user").performSemanticsAction(SemanticsActions.OnLongClick)
        // v2 / reference 07: the long press opens the measured floating BAR, not a dropdown menu, so the
        // labels are the reference's own four: Copy, Select all, Reply, Read aloud. "Edit" is no longer
        // one of them; the bar is shared by both roles and the user message's own row keeps Edit.
        compose.onNodeWithTag("message_action_bar").assertIsDisplayed()
        compose.onNodeWithText("Copy").assertIsDisplayed()
        compose.onNodeWithText("Select all").assertIsDisplayed()
        compose.onNodeWithText("Reply").assertIsDisplayed()
        compose.onNodeWithText("Read aloud").assertIsDisplayed()
    }

    @Test
    fun tappingAnywhereOnComposerFocusesAndAcceptsText() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        launch()
        compose.onNodeWithTag("composer_pill").performClick()
        compose.onNodeWithTag("chat_composer").assertIsFocused().performTextInput("hello")
        compose.onNodeWithTag("chat_composer").assertTextEquals("hello")
    }

    @Test
    fun theCircleNeverSendsAnEmptyDraftAndSendsOnceThereIsText() {
        var sends = 0
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context), onSend = { sends++ })
        compose.waitForIdle()
        // Reference 02 and 05: the empty state is the white waveform, and tapping it must not send.
        compose.onNodeWithTag("voice_waveform").assertIsDisplayed().performClick()
        assertEquals("an empty draft must not send", 0, sends)
        compose.runOnIdle { draft.value = "hello" }
        compose.waitForIdle()
        // Reference 03: text turns it into the clay arrow, which does send.
        compose.onNodeWithTag("send_message").assertIsDisplayed().performClick()
        assertEquals(1, sends)
    }

    @Test
    fun webSearchSwitchRespondsToRealClick() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(false)
        setComposerContent(draft, expanded, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()
        compose.onNodeWithTag("attach_file").performClick()
        compose.onNodeWithTag("add_web_search_switch").assertIsOff().performClick()
        compose.onNodeWithTag("add_web_search_switch").assertIsOn()
    }

    @Test
    fun modelChipKeepsEffortVisibleAndModelNameDoesNotOverflow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        preferences.setEffort("medium")
        val draft = mutableStateOf("")
        val expanded = mutableStateOf(true)
        setComposerContent(draft, expanded, preferences, VoiceController(context))
        compose.waitForIdle()
        compose.onNodeWithTag("model_chip_name", useUnmergedTree = true).assertTextEquals("Gemini 2.0 Flash")
        compose.onNodeWithTag("model_chip_effort", useUnmergedTree = true).assertTextEquals("Medium")
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("model_chip_name", useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.size)
        val chipBounds = boundsDp("model_picker")
        val nameBounds = boundsDp("model_chip_name")
        val effortBounds = boundsDp("model_chip_effort")
        val layout = layouts.single()
        // The same 16 characters asserted on "model_chip_name" two lines above, kept once here so the
        // diagnostic and the visible-end check below cannot drift away from the text under test.
        val displayName = "Gemini 2.0 Flash"
        // One diagnostic for every assertion in this test: a failure must say what the chip, the layout
        // and the string actually were, not just that a boolean was false (the CI run that reported
        // "chip=224.0, name=140.0" could not be read without this and the app bug hid behind it).
        val diag = "name=[$displayName], chip=${chipBounds.width}dp, name=${nameBounds.width}dp, " +
            "effort=${effortBounds.width}dp, hasVisualOverflow=${layout.hasVisualOverflow}, " +
            "didOverflowWidth=${layout.didOverflowWidth}, didOverflowHeight=${layout.didOverflowHeight}, " +
            "lineCount=${layout.lineCount}, lineRightPx=${layout.getLineRight(0)}, " +
            "lineRightDp=${layout.getLineRight(0) / densityValue()}dp, " +
            "lineEnd=${layout.getLineEnd(0, visibleEnd = true)}, displayName.length=${displayName.length}, " +
            "size=${layout.size}, constraints=${layout.layoutInput.constraints}"
        assertEquals("lineCount | $diag", 1, layout.lineCount)
        assertEquals(
            "last visible char must be the last char of the name | $diag",
            displayName.length,
            layout.getLineEnd(0, visibleEnd = true)
        )
        // This used to be assertFalse(layout.didOverflowWidth). Why it changed, measured and not guessed:
        // TextLayoutResult.didOverflowWidth is literally "size.width < multiParagraph.width" (ui-text
        // 1.7.5, TextLayoutResult.kt:344), and MultiParagraph.width is assigned straight from the
        // paragraph's own constraint, "this.width = constraints.maxWidth.toFloat()"
        // (MultiParagraph.kt:371). The flag is therefore bookkeeping about the constraint the paragraph was
        // measured with; it is not a statement that a glyph was clipped or an ellipsis was drawn, and no
        // app-side style change can make it mean that. The check below proves the property the flag stood
        // in for, directly: the right edge of line 0 must sit inside the box the layout returned. With
        // lineCount == 1 and lineEnd == displayName.length above, and the effort word asserted two lines
        // up plus in the chip-width sum below, this still proves one line, the whole name visible, no
        // ellipsis and the effort word visible.
        assertTrue(
            "line 0 must fit inside the returned box: lineRight=${layout.getLineRight(0)} " +
                "size=${layout.size.width} | $diag",
            layout.getLineRight(0) <= layout.size.width + 0.5f
        )
        assertFalse("didOverflowHeight | $diag", layout.didOverflowHeight)
        // A wrap-content chip is exactly 14 dp pad + the name line + 6 dp gap + the effort word + 14 dp
        // pad. Two of those terms are text advances, so they come from the layout (getLineRight(0)) and
        // from the effort's measured box, not from the chip's own width (2 dp covers the ceil rounding of
        // the two integer text boxes). Any other chip width means the app pinned a floor somewhere.
        assertEquals(
            "chip width must equal 14 + nameLine + 6 + effort + 14 | $diag",
            // getLineRight(0) is the line advance in PIXELS; the other three terms are dp, so the
            // advance is divided by the density instead of being assumed equal to dp.
            14f + layout.getLineRight(0) / densityValue() + 6f + effortBounds.width + 14f,
            chipBounds.width,
            2f
        )
    }
}
