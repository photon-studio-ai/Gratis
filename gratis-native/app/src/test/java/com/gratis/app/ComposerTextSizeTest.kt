// Task 2, item 1 — the ONE composer text token.
//
// The placeholder ("Chat with Gratis") and the typed lines must all use ui/theme/Type.kt's
// ComposerText, and the resting placeholder must measure 127..133 dp in its box.
//
// BATCH B CHANGED THIS TEST, and the reference picture is the reason: reference 05 measures the resting
// placeholder's ink at 16.70 dp, while the batch A token of 16.35 sp renders 15.24 dp. That is a ratio of
// 1.096, so the token is 18 sp now and the expected width below moved with it. Proof:
// study/screenshots/05-reply-done-dark.jpg, with 01-home-empty-dark.jpg and 06-code-block-dark.jpg
// agreeing. The string also changed from "Type or hold to talk" to "Reply or hold to talk" (reference 05).
//
// The expected widths below are not guesses: they come from the advance sums measured against this
// project's own fonts-source/inter_tight.woff2 through the Skia text stack —
// "Reply or hold to talk" = 8.8546 em and "Chat with Gratis" = 7.1984 em at 0.02 em tracking — so at
// 18 sp the two strings render 159.4 dp and 129.6 dp.
package com.gratis.app

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.GratisComposer
import com.gratis.app.ui.theme.ComposerText
import com.gratis.app.ui.theme.GratisTheme
import com.gratis.app.ui.theme.InterTight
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
class ComposerTextSizeTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    // Advance sums measured from fonts-source/inter_tight.woff2, in em, at 0.02 em tracking.
    // "Chat with Gratis" = 7.1984 em at the 0.02 em tracking, the ONE placeholder both composer
    // states show now (the owner's newest screenshot uses the same words with the keyboard up or down).
    private val placeholderEm = 7.1984f

    private fun launch(state: MutableState<Boolean>) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        GratisComposer(
                            draft = draft.value,
                            onDraftChange = { draft.value = it },
                            streaming = false,
                            onSend = {},
                            onStop = {},
                            onPickFile = {},
                            preferences = NativePreferences(context),
                            voice = VoiceController(context),
                            onVoiceText = { draft.value = it },
                            onVoiceError = {},
                            expanded = state.value
                        )
                    }
                }
            }
        }
    }

    private fun widthDp(tag: String): Float {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return (px.right - px.left) / density
    }

    private fun textLayouts(tag: String): List<TextLayoutResult> {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results
    }

    @Test
    fun theTokenSizeAndLineHeightAreTheMeasuredNumbers() {
        // 129.6 dp at the measured 7.1984 em: inside the 127..133 dp window for the placeholder.
        assertEquals(18f, ComposerText.fontSize.value, 0.001f)
        assertEquals(ComposerText.fontSize.value * 1.35f, ComposerText.lineHeight.value, 0.001f)
        val predicted = ComposerText.fontSize.value * placeholderEm
        assertTrue("predicted placeholder width was $predicted dp", predicted in 127f..133f)
    }

    @Test
    fun restingPlaceholderUsesTheSameWordsAndMeasuredWidthAsTheFocusedOne() {
        val expanded = mutableStateOf(false)
        launch(expanded)
        compose.waitForIdle()
        compose.onNodeWithTag("composer_placeholder", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Chat with Gratis", useUnmergedTree = true).assertIsDisplayed()
        val width = widthDp("composer_placeholder")
        assertTrue("placeholder width was $width dp", width in 127f..133f)
    }

    @Test
    fun focusedPlaceholderUsesTheSameTokenAndTheMeasuredWidth() {
        val expanded = mutableStateOf(true)
        launch(expanded)
        compose.waitForIdle()
        compose.onNodeWithText("Chat with Gratis", useUnmergedTree = true).assertIsDisplayed()
        val width = widthDp("composer_placeholder")
        // "Chat with Gratis" = 7.1984 em at the same 0.02 em tracking.
        assertEquals("focused placeholder width", ComposerText.fontSize.value * 7.1984f, width, 2.5f)
    }

    @Test
    fun placeholderAndTypedTextShareOneToken() {
        val expanded = mutableStateOf(false)
        launch(expanded)
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").performTextInput("typed line")
        compose.waitForIdle()
        val typed = textLayouts("chat_composer")
        assertEquals("one layout result for the typed line", 1, typed.size)
        assertEquals(ComposerText.fontSize, typed.single().layoutInput.style.fontSize)
        assertEquals(ComposerText.lineHeight, typed.single().layoutInput.style.lineHeight)
        assertEquals(InterTight, typed.single().layoutInput.style.fontFamily)
        assertEquals(ComposerText.letterSpacing, typed.single().layoutInput.style.letterSpacing)
    }
}
