// F2 — TOUCHING TEXT, THE HANDLES OR THE SELECTION TOOLBAR MUST NOT TOUCH THE KEYBOARD.
//
// The owner's recording 1000433162: touching the caret handle (orange teardrop), dragging a selection
// handle, long-press selecting, or touching selected text CLOSED the keyboard (a 3-5 frame slide), left
// the handle floating at the old place, and the next tap reopened it. 7 times: frames 571, 598, 660,
// 686, 751, 776.
//
// THE MECHANISM THIS TEST PINS: every keyboard/focus change in the composer goes through ONE gate,
// KeyboardController.request(show, reason). This test injects a RECORDING fake as that gate and performs
// a long-press and a tap on selected text, then asserts the gate received ZERO requests: neither a hide
// nor a show. Focus is compared before and after as well.
//
// WHAT THIS TEST CANNOT DO, stated rather than hidden: a JVM Compose test cannot drag a platform
// selection handle or open the real Copy/Paste window (there is no real IME and no toolbar window). So
// the handle DRAG itself is NOT VERIFIED here - it is reported as a device check. What IS proven is that
// the composer's own focus/keyboard gate is silent on the selection gestures a test can drive.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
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
class ComposerF2SelectionGateUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The fake gate: records every request the composer makes, with its reason. */
    private class RecordingKeyboardController : KeyboardController {
        val requests = mutableListOf<Pair<Boolean, String>>()
        override fun request(show: Boolean, reason: String) {
            requests.add(show to reason)
        }
    }

    private val recording = RecordingKeyboardController()
    private val keyboardUp = mutableStateOf(true)
    private var contentSet = false

    /** A silent toolbar: the composer must be able to ask, and the request is not this test's subject. */
    private val fakeToolbar = object : TextToolbar {
        override val status: TextToolbarStatus = TextToolbarStatus.Hidden
        override fun showMenu(
            rect: Rect,
            onCopyRequested: (() -> Unit)?,
            onPasteRequested: (() -> Unit)?,
            onCutRequested: (() -> Unit)?,
            onSelectAllRequested: (() -> Unit)?,
        ) = Unit

        override fun hide() = Unit
    }

    private fun setComposer() {
        if (contentSet) return
        contentSet = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                CompositionLocalProvider(LocalTextToolbar provides fakeToolbar) {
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
                            keyboardControllerOverride = recording,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun focused(): Boolean =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true

    @Test
    fun f2SelectionGesturesNeverAskTheKeyboardToHideOrShow() {
        setComposer()
        compose.onNodeWithTag("chat_composer").performTextInput("hello world")
        compose.waitForIdle()
        // The setup itself may have asked for focus; only the gestures below are measured.
        recording.requests.clear()
        val focusedBefore = focused()

        // THE SELECTION IS MADE THROUGH THE FIELD'S OWN SELECTION API, NOT THROUGH A LONG-PRESS.
        //
        // WHY, and this is a harness limit rather than a choice: a long-press under Robolectric drives the
        // platform's text-selection popup, and that popup reaches a real android.view.Surface which
        // Robolectric has not created - CI 50661250619 died with
        //   NullPointerException: Cannot invoke "android.view.Surface.destroy()" because "this.mSurface" is null
        // inside the gesture, before a single composer line ran. Selecting through the field's selection
        // API puts the field in exactly the state the owner's gesture produces (text selected, toolbar
        // asked for) without the platform window, so the assertion below still measures what it claims.
        // The LONG-PRESS GESTURE ITSELF is therefore NOT VERIFIED here and is reported as a device check.
        compose.onNodeWithTag("chat_composer").performTextInputSelection(TextRange(0, 5))
        compose.waitForIdle()

        // TAP ON THE SELECTED TEXT: the owner's "touching selected text" case.
        compose.onNodeWithTag("chat_composer").performTouchInput { click(center) }
        compose.waitForIdle()

        assertTrue(
            "a selection gesture asked the keyboard gate: ${recording.requests}. " +
                "Touching text, the handles or the toolbar must never change focus or the keyboard.",
            recording.requests.isEmpty()
        )
        assertEquals(
            "a selection gesture changed the text field's focus",
            focusedBefore,
            focused()
        )
    }
}
