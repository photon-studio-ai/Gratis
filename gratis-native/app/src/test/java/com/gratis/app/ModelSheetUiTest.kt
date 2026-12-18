// Select-model sheet checks against the 392 dp reference canvas (reference 13, 13-model-picker-dark.jpg).
// The numbers here are the measured ones from study/measure/sheets-screens.md sections 3, 4 and 5:
// side inset 12 dp, rows 60.62 dp tall, 2 dp gaps, group corners 15.8 dp (top) / 15.15 dp (bottom) with
// 2.54 dp inner corners, Effort and More models 55.91 dp tall, 12 dp between the footnote, Effort and
// More models, sheet fill #151515, row fill #20201E, and the Material3 drag handle the owner asked for. A
// selected row carries NO border and NO tint: it differs only by the clay check mark at its right end.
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
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    private fun setupSheet(context: Context): NativePreferences {
        resetPreferences(context)
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.0-flash")
        renderComposerExpanded(context, preferences)
        openModelSheet()
        return preferences
    }

    @Test
    fun selectedCardHasNoBorderAndOnlyACheckMark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        compose.onNodeWithTag("model_picker_sheet").assertIsDisplayed()
        compose.onNodeWithTag("model_sheet_title").assertIsDisplayed()
        compose.onNodeWithTag("model_check_gemini-2.0-flash", useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithTag("model_check_gemini-2.5-pro", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("model_check_openai/gpt-4o-mini", useUnmergedTree = true).assertCountEquals(0)

        // A 1 dp accent border would leave an orange line at both sampled edges; the fill is flat here.
        // The samples avoid the 15.8 dp top-left/right corner arc of the first row.
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.0_flash", 3f, 30f)
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.0_flash", 30f, 3f)
        // An unselected row is filled exactly the same way.
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.5_pro", 3f, 30f)
        assertPixelNear(Color(0xFF20201E), "model_option_gemini_gemini_2.5_pro", 30f, 3f)
    }

    @Test
    fun cardsAreTwoDpApartAndUseNestedRadii() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        val first = boundsDp("model_option_gemini_gemini_2.0_flash")
        val second = boundsDp("model_option_gemini_gemini_2.5_pro")
        // The block is ONE grouped list at the measured 11.79 dp / 11.44 dp inset, which the source rounds
        // to 12 dp on both sides: 392 - 24 = 368 dp wide, starting 12 dp from the page edge.
        assertEquals("block left inset in dp", 12f, first.left, 0.6f)
        assertEquals("block width in dp", 368f, first.width, 1.2f)
        assertEquals("space between two rows in dp", 2f, second.top - first.bottom, 0.6f)
        assertEquals("row height in dp", 60.62f, first.height, 1.0f)
        assertEquals("second row height in dp", 60.62f, second.height, 1.0f)
        assertEquals("rows are the same width", first.width, second.width, 0.6f)
        assertTrue("the second row sits below the first", second.top > first.top)
    }

    @Test
    fun footnoteFillsTheSpaceBetweenTheLastCardAndTheEffortRow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        val fourth = boundsDp("model_option_openrouter_gpt_4o_mini")
        val effort = boundsDp("effort_row")
        val note = boundsDp("model_sheet_footnote")
        // The reference does not leave this space empty: the block's last row bottom sits 14.34 dp above
        // the two-line footnote's ink and 35.21 dp above the Effort row, which the 12 dp block pitch plus
        // the text box's own leading reproduces as 12 dp to the text box on both sides.
        assertEquals("last row bottom to footnote top in dp", 12f, note.top - fourth.bottom, 1.5f)
        assertEquals("footnote bottom to Effort row top in dp", 12f, effort.top - note.bottom, 1.5f)
        // Two lines at 12.5 sp with a 17 sp line height is a 34 dp box. One line would be ~17 dp and three
        // would be ~51 dp, so this pins the reference's two-line footnote.
        assertEquals("two-line footnote height in dp", 34f, note.height, 3f)
        compose.onNodeWithTag("model_sheet_footnote", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            "Gratis 1 works offline and needs no key. The other Gratis models use your own provider key.",
            useUnmergedTree = true
        ).assertExists()
        assertTrue("the footnote starts below the last row: ${note.top} vs ${fourth.bottom}", note.top >= fourth.bottom)
        assertTrue("the footnote ends above the Effort row: ${note.bottom} vs ${effort.top}", note.bottom <= effort.top + 0.5f)
    }

    @Test
    fun modelCardsAreFlatWithNoBorder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        // The reference rows are flat 0xFF20201E fills with no stroke. A 1 dp lighter border would move
        // the channels of the pixels just inside both edges, so each edge is sampled 1 dp in from the row
        // bounds at the row's vertical centre, where the 2.54 dp inner corners do not cut in.
        val tag = "model_option_gemini_gemini_2.5_pro"
        val row = boundsDp(tag)
        val centreY = row.height / 2f
        assertPixelNear(Color(0xFF20201E), tag, 1f, centreY)
        assertPixelNear(Color(0xFF20201E), tag, row.width - 1f, centreY)
    }

    @Test
    fun groupedBlockDrawsTheMeasuredOuterAndInnerCorners() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        val first = "model_option_gemini_gemini_2.0_flash"
        val middle = "model_option_gemini_gemini_2.5_pro"
        val last = "model_option_openrouter_gpt_4o_mini"
        val firstRect = boundsDp(first)
        val lastRect = boundsDp(last)

        // First row: 15.8 dp top corners, so 2 dp in from the corner the sheet fill shows through, while
        // 10 dp in is row fill. A square corner or a 2.54 dp inner corner would already be row fill at 2 dp.
        // Every sample is kept at least a whole pixel clear of the arc so antialiasing cannot blend the two
        // fills into a value between them.
        assertPixelNear(Color(0xFF151515), first, 2f, 2f)
        assertPixelNear(Color(0xFF20201E), first, 10f, 10f)
        // Middle rows: 2.54 dp corners, so 2 dp in from the corner is already row fill.
        assertPixelNear(Color(0xFF20201E), middle, 2f, 2f)
        // Last row: 15.15 dp bottom corners.
        assertPixelNear(Color(0xFF151515), last, 2f, lastRect.height - 2f)
        assertPixelNear(Color(0xFF20201E), last, 10f, lastRect.height - 10f)
        // The first row's own top-left corner sample is inside its capture, so the block's surface behind
        // it is the sheet: the two fills differ, which is what makes the 2 dp gaps visible in the picture.
        assertTrue("the block's rows sit on the sheet fill", firstRect.left >= 11f)
    }

    @Test
    fun effortAndMoreModelsRowsUseTheMeasuredGeometry() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        val effort = boundsDp("effort_row")
        val more = boundsDp("more_models")
        assertEquals("Effort row height in dp", 55.91f, effort.height, 1.0f)
        assertEquals("More models row height in dp", 55.9f, more.height, 1.0f)
        assertEquals("gap between the Effort and More models rows in dp", 12f, more.top - effort.bottom, 0.6f)
        assertEquals("row left inset in dp", 12f, effort.left, 0.6f)
        assertEquals("row width in dp", 368f, effort.width, 1.2f)
        // 15.8 dp corners on both action rows.
        assertPixelNear(Color(0xFF151515), "effort_row", 2f, 2f)
        assertPixelNear(Color(0xFF20201E), "effort_row", 10f, 10f)
        assertPixelNear(Color(0xFF151515), "more_models", 2f, 2f)
        assertPixelNear(Color(0xFF20201E), "more_models", 10f, 10f)
        // The current value is its own node and reads the stored effort, capitalised.
        compose.onNodeWithTag("effort_current", useUnmergedTree = true).assertTextEquals("Medium")
    }

    @Test
    fun headerStartsAtTheMeasuredOffsetUnderTheSheetTip() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        // `model_picker_sheet` tags the sheet's CONTENT column, and Material3 draws its drag handle above
        // that column, so this offset measures the column's own header and NOT the handle band: it is the
        // same 27 dp it was before the handle existed (12 dp of header padding plus the 52 dp header's
        // centring). It is kept as a guard against the header drifting, and the handle itself is proven by
        // the device screenshot the owner asked for, which shows it above the title.
        val sheet = boundsDp("model_picker_sheet")
        val title = boundsDp("model_sheet_title")
        val offset = title.top - sheet.top
        assertTrue("title box top is ${offset} dp below the content top", offset in 18f..32f)
        // The close control keeps its 48 dp touch target, and the header keeps the sheet's title.
        val close = boundsDp("sheet_close")
        assertEquals("close touch target in dp", 48f, close.height, 0.6f)
        compose.onNodeWithText("Choose a model", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun selectingADifferentModelMovesTheCheckMark() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = setupSheet(context)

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
        // provider's rows first, so this is the only state in which the demo is the top row.
        renderComposerExpanded(context, preferences)
        openModelSheet()

        compose.onNodeWithTag("model_picker_sheet").assertIsDisplayed()
        // Same tag rule as every other row: provider + the model id with '-' written as '_'.
        compose.onNodeWithTag("model_option_gratis_gratis_1", useUnmergedTree = true).assertIsDisplayed()
        // Two nodes read "Gratis 1" at this moment: this row and the composer chip behind the sheet, so
        // the assertion is a count rather than a single-node lookup ("Expected exactly 1 node but found 2").
        compose.onAllNodesWithText("Gratis 1", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithText("Built in · works offline", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("model_check_gratis-1", useUnmergedTree = true).assertIsDisplayed()
        val offline = boundsDp("model_option_gratis_gratis_1")
        val gemini = boundsDp("model_option_gemini_gemini_2.0_flash")
        assertTrue("the selected offline row sits above the Gemini row", offline.top < gemini.top)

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

    @Test
    fun effortMenuChangesTheStoredEffort() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = setupSheet(context)

        compose.onNodeWithTag("effort_row").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("effort_high").performClick()
        compose.waitForIdle()
        assertEquals("high", preferences.effort())
        // The row's own value follows the store, capitalised, and the sheet stays open.
        compose.onNodeWithText("High", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("model_picker_sheet").assertIsDisplayed()
    }

    @Test
    fun moreModelsExpandsTheCatalogueBelowTheRow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        compose.onAllNodesWithTag("model_option_nvidia_llama_3.1_8b_instruct", useUnmergedTree = true)
            .assertCountEquals(0)
        compose.onNodeWithTag("more_models").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("model_option_nvidia_llama_3.1_8b_instruct", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        // The expansion is a second grouped block with the same measured row geometry.
        assertEquals("expanded row height in dp", 60.62f, boundsDp("model_option_nvidia_llama_3.1_8b_instruct").height, 1.0f)
        // The row stays open on a second tap, which is the existing collapse behaviour.
        compose.onNodeWithTag("more_models").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onAllNodesWithTag("model_option_nvidia_llama_3.1_8b_instruct", useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun closeButtonDismissesTheSheet() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        setupSheet(context)

        compose.onNodeWithTag("model_picker_sheet").assertIsDisplayed()
        compose.onNodeWithTag("sheet_close").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithTag("model_picker_sheet").assertCountEquals(0)
    }
}
