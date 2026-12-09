// Select-model sheet checks against the 392 dp reference canvas:
// card 61.5 dp tall, 2 dp between cards, card fill 0xFF20201E, no border and no tint on the selected card,
// the check mark is the only selected-state signal.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class ModelSheetUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private var pixelCaptureSequence = 0

    private fun capturePixelBitmap(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "model-sheet-pixel-${pixelCaptureSequence++}.png")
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

    private fun renderComposerExpanded(context: Context, preferences: NativePreferences) {
        val draft = mutableStateOf("")
        val voice = VoiceController(context)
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
                            preferences = preferences,
                            voice = voice,
                            onVoiceText = {},
                            onVoiceError = {},
                            expanded = true
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun openModelSheet() {
        compose.onNodeWithTag("model_picker").performClick()
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    private fun assertPixelNear(expected: Color, tag: String, xDp: Float, yDp: Float) {
        val bitmap = capturePixelBitmap(tag)
        val density = compose.activity.resources.displayMetrics.density
        val x = (xDp * density).roundToInt().coerceIn(0, bitmap.width - 1)
        val y = (yDp * density).roundToInt().coerceIn(0, bitmap.height - 1)
        val actual = Color(bitmap.getPixel(x, y))
        fun channel(value: Float) = (value * 255f).roundToInt()
        assertTrue(
            "$tag red at ${xDp}x${yDp} dp: expected ${channel(expected.red)}, got ${channel(actual.red)}",
            abs(channel(expected.red) - channel(actual.red)) <= 6
        )
        assertTrue(
            "$tag green at ${xDp}x${yDp} dp: expected ${channel(expected.green)}, got ${channel(actual.green)}",
            abs(channel(expected.green) - channel(actual.green)) <= 6
        )
        assertTrue(
            "$tag blue at ${xDp}x${yDp} dp: expected ${channel(expected.blue)}, got ${channel(actual.blue)}",
            abs(channel(expected.blue) - channel(actual.blue)) <= 6
        )
    }

    @Test
    fun selectedCardHasNoBorderAndOnlyACheckMark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        renderComposerExpanded(context, preferences)
        openModelSheet()

        compose.onNodeWithTag("model_picker_sheet").assertIsDisplayed()
        compose.onNodeWithTag("model_sheet_title").assertIsDisplayed()
        compose.onNodeWithTag("model_check_gemini-2.0-flash", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithTag("model_check_gemini-2.5-pro", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("model_check_openai/gpt-4o-mini", useUnmergedTree = true).assertCountEquals(0)

        // A 1 dp accent border would leave an orange line at both sampled edges; the fill is flat here.
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.0_flash", 1f, 30f)
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.0_flash", 30f, 1f)
        // An unselected card is filled exactly the same way.
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.5_pro", 1f, 30f)
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.5_pro", 30f, 1f)
    }

    @Test
    fun cardsAreTwoDpApartAndUseNestedRadii() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        renderComposerExpanded(context, preferences)
        openModelSheet()

        val first = boundsDp("model_option_gemini_gemini_2.0_flash")
        val second = boundsDp("model_option_gemini_gemini_2.5_pro")
        assertEquals("space between the two cards in dp", 2f, second.top - first.bottom, 0.6f)
        assertEquals("first card height in dp", 61.5f, first.height, 1.5f)
        assertEquals("second card height in dp", 61.5f, second.height, 1.5f)
        assertEquals("cards are full width", first.width, second.width, 0.6f)
        assertTrue("the second card sits below the first", second.top > first.top)
    }

    @Test
    fun footnoteFillsTheSpaceBetweenTheLastCardAndTheEffortRow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        // Selecting Gemini first pins the card order the catalogue produces: gemini-2.0-flash,
        // gemini-2.5-pro, gratis-1, then this OpenRouter card as the 4th and last of the visible four.
        preferences.setModel("gemini", "gemini-2.0-flash")
        renderComposerExpanded(context, preferences)
        openModelSheet()

        val fourth = boundsDp("model_option_openrouter_gpt_4o_mini")
        val effort = boundsDp("effort_row")
        val note = boundsDp("model_sheet_footnote")
        // Reference 13 does not leave this space empty: the last card bottom to the Effort row top is
        // 161 px = 58.4 dp and it holds the two-line muted footnote. Before this change the space was
        // 55.54 dp of nothing (the Effort block carried `padding(top = 47.5.dp)` on top of an 8 dp
        // spacedBy), and for one round it was wrongly shrunk to 8 dp; both are replaced by the measured
        // 12 + footnote + 12 dp stack below.
        // The measured gap comes first, because it is the property the reference proves. The sheet is
        // scrollable, so existence and geometry are asserted rather than "on screen right now": what
        // matters is that the footnote occupies this band, not where the list happens to be scrolled.
        val gap = effort.top - fourth.bottom
        assertEquals("last card bottom to Effort row top in dp", 58.4f, gap, 2f)
        compose.onNodeWithTag("model_sheet_footnote", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "Gratis 1 works offline and needs no key. Other models need your own API key from " +
                "Google, OpenRouter or another provider.",
            useUnmergedTree = true
        ).assertExists()
        assertTrue("the footnote starts below the last card: ${note.top} vs ${fourth.bottom}", note.top >= fourth.bottom)
        assertTrue("the footnote ends above the Effort row: ${note.bottom} vs ${effort.top}", note.bottom <= effort.top + 0.5f)
    }

    @Test
    fun modelCardsAreFlatWithNoBorder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        renderComposerExpanded(context, preferences)
        openModelSheet()

        // The reference 13 cards are flat 0xFF20201E fills with no stroke. A 1 dp lighter border would
        // move the channels of the pixels just inside both edges, so each edge is sampled 1 dp in from
        // the card bounds at the card's vertical centre.
        val tag = "model_option_gemini_gemini_2.5_pro"
        val card = boundsDp(tag)
        val centreY = card.height / 2f
        assertPixelNear(Color(0xFF20201E), tag, 1f, centreY)
        assertPixelNear(Color(0xFF20201E), tag, card.width - 1f, centreY)
    }

    @Test
    fun selectingADifferentModelMovesTheCheckMark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        renderComposerExpanded(context, preferences)
        openModelSheet()

        compose.onNodeWithTag("model_option_gemini_gemini_2.5_pro", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("gemini-2.5-pro", preferences.selectedModel())
        assertEquals("gemini", preferences.selectedProvider())
        compose.onAllNodesWithTag("model_picker_sheet").assertCountEquals(0)

        openModelSheet()
        compose.onNodeWithTag("model_check_gemini-2.5-pro", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithTag("model_check_gemini-2.0-flash", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun offlineDemoCardIsAlwaysListedAndSelectingItSavesTheOfflineModel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val preferences = NativePreferences(context)
        // No setModel here: a fresh store starts on the offline demo, and the sheet puts the SELECTED
        // provider's cards first, so this is the only state in which the demo is the top card.
        renderComposerExpanded(context, preferences)
        openModelSheet()

        compose.onNodeWithTag("model_picker_sheet").assertIsDisplayed()
        // Same tag rule as every other card: provider + the model id with '-' written as '_'.
        compose.onNodeWithTag("model_option_gratis_gratis_1", useUnmergedTree = true).assertIsDisplayed()
        // Two nodes read "Gratis 1" at this moment: this card and the composer chip behind the sheet, so
        // the assertion is a count rather than a single-node lookup ("Expected exactly 1 node but found 2").
        compose.onAllNodesWithText("Gratis 1", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithText("Offline demo", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("model_check_gratis-1", useUnmergedTree = true).assertIsDisplayed()
        val offline = boundsDp("model_option_gratis_gratis_1")
        val gemini = boundsDp("model_option_gemini_gemini_2.0_flash")
        assertTrue("the selected offline card sits above the Gemini card", offline.top < gemini.top)

        // A keyed model must still be selectable from the same sheet.
        compose.onNodeWithTag("model_option_gemini_gemini_2.0_flash", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("gemini", preferences.selectedProvider())
        assertEquals("gemini-2.0-flash", preferences.selectedModel())
        compose.onAllNodesWithTag("model_picker_sheet").assertCountEquals(0)

        // With another provider selected the demo is no longer first, but it is still listed, still
        // unselected, and still selectable: that is the "always listed" part of the brief.
        openModelSheet()
        compose.onNodeWithTag("model_option_gratis_gratis_1", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithTag("model_check_gratis-1", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag("model_check_gemini-2.0-flash", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("model_option_gratis_gratis_1", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("gratis", preferences.selectedProvider())
        assertEquals("gratis-1", preferences.selectedModel())
    }
}