// ROUND 4 (owner, 2026-12-24): THE MODEL SHEET - bounds, pages, motion and close paths.
//
// Renders the REAL ModelMenuSheet over a blank box (it is a full-screen Dialog, so its own root is the
// 1080 x 2400 screen). All numbers are the owner's screen px. The sheet-fill colour and the scrim alpha
// are read from the semantics the host publishes (a Dialog window is not pixel-capturable on this
// Robolectric setup, so the host publishes what it paints; bounds are the real layout tree).
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.NativePreferences
import com.gratis.app.ui.MODEL_SELECTED_BLUE_ARGB
import com.gratis.app.ui.ModelBadgeTextKey
import com.gratis.app.ui.ModelMenuSheet
import com.gratis.app.ui.ModelTextColorKey
import com.gratis.app.ui.ModelTextSizeSpKey
import com.gratis.app.ui.modelOpenProgressAt
import com.gratis.app.ui.modelPageProgressAt
import com.gratis.app.ui.SHEET_BODY_ARGB
import com.gratis.app.ui.SHEET_FILL_ARGB
import com.gratis.app.ui.SHEET_SCRIM_ALPHA
import com.gratis.app.ui.SheetFillColorKey
import com.gratis.app.ui.SheetHeaderInkKey
import com.gratis.app.ui.SheetScrimAlphaKey
import com.gratis.app.ui.sheetCloseDimFactor
import com.gratis.app.ui.sheetCloseDownAt
import com.gratis.app.ui.sheetProgressAt
import com.gratis.app.ui.sheetTopAt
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
class ModelMenuSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun clearPrefs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_preferences", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun render(
        preferences: NativePreferences,
        onDismiss: () -> Unit = {},
        onSelectionChanged: () -> Unit = {},
    ) {
        // The real ChatScreen removes the sheet when onDismiss fires; the harness does the same so a
        // dismissed sheet really is absent from the tree.
        val open = mutableStateOf(true)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    if (open.value) {
                        ModelMenuSheet(
                            preferences = preferences,
                            onDismiss = {
                                open.value = false
                                onDismiss()
                            },
                            onSelectionChanged = onSelectionChanged,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun boundsPx(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /**
     * System Back for a Compose Dialog: the dialog window has its own OnBackPressedDispatcher, so the
     * activity's dispatcher never reaches a BackHandler inside a Dialog. Robolectric exposes the shown
     * Dialog; press Back on ITS dispatcher (this is what the system back key does to the dialog window).
     */
    private fun pressBackOnDialog() {
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        assertTrue("expected a shown Dialog", dialog != null)
        val owner = dialog as? androidx.activity.OnBackPressedDispatcherOwner
        compose.runOnUiThread {
            if (owner != null) owner.onBackPressedDispatcher.onBackPressed() else dialog.onBackPressed()
        }
        compose.waitForIdle()
    }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 3f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    private fun assertExists(tag: String) {
        assertTrue(
            "expected a node tagged $tag",
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
    }

    private fun assertAbsent(tag: String) {
        assertTrue(
            "expected no node tagged $tag",
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
    }

    private fun scrimAlpha(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey]

    private fun hasTag(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** One frame of the close, recorded with the clock held: what the owner would see in that frame. */
    private class CloseFrame(
        val ms: Int,
        val present: Boolean,
        val top: Float,
        val alpha: Float,
        val dismissed: Int,
    )

    /** One frame of a page change: which of the two pages is in the tree, the sheet top and the dim. */
    private class PageFrame(
        val ms: Int,
        val old: Boolean,
        val now: Boolean,
        val top: Float,
        val alpha: Float,
    )

    /** Records the 150 ms close frame by frame (16 ms steps) from the frame just after the X tap. */
    private fun recordCloseFrames(sheetTag: String, scrimTag: String, dismissed: () -> Int): List<CloseFrame> {
        val frames = mutableListOf<CloseFrame>()
        var ms = 0
        while (ms <= 336) {
            if (ms > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val present = hasTag(sheetTag)
            frames += CloseFrame(
                ms = ms,
                present = present,
                top = if (present) boundsPx(sheetTag).top else Float.NaN,
                alpha = if (present) scrimAlpha(scrimTag) else Float.NaN,
                dismissed = dismissed(),
            )
            ms += 16
        }
        return frames
    }

    /** Records a page change frame by frame (16 ms steps) from the frame just after the tap. */
    private fun recordPageFrames(
        sheetTag: String,
        scrimTag: String,
        oldTag: String,
        newTag: String,
        maxMs: Int = 336,
    ): List<PageFrame> {
        val frames = mutableListOf<PageFrame>()
        var ms = 0
        while (ms <= maxMs) {
            if (ms > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val old = hasTag(oldTag)
            val now = hasTag(newTag)
            frames += PageFrame(
                ms = ms,
                old = old,
                now = now,
                top = if (old || now) boundsPx(sheetTag).top else Float.NaN,
                alpha = scrimAlpha(scrimTag),
            )
            ms += 16
        }
        return frames
    }

    /** The dim must stay at 60 % on every page (and while the top glides between two resting tops). */
    private fun assertDimStaysAtRest(what: String, frames: List<PageFrame>) {
        for (f in frames) {
            assertNear("$what: dim at ${f.ms} ms", SHEET_SCRIM_ALPHA, f.alpha, 0.04f)
        }
    }

    /**
     * The sequential-swap rule, checked on every recorded frame: the two pages are never in the tree at
     * the same time, the old page is still the only one drawn at ~40 ms, the swap frame has only the new
     * page, and 90 ms after the swap the new page is present and the old page is still absent.
     */
    private fun assertSequentialSwap(what: String, frames: List<PageFrame>): PageFrame {
        // ROUND 16 ITEM B (model pages): the OLD page fades out in ~33 ms, the NEW page is in by ~100 ms.
        // The two pages are never in the tree at the same time.
        println("$what frames=${frames.joinToString { "${it.ms}:${if (it.old) "OLD" else ""}${if (it.now) "NEW" else ""}" }}")
        for (f in frames) {
            assertTrue("$what: both pages are composed at ${f.ms} ms", !(f.old && f.now))
            assertTrue("$what: neither page is composed at ${f.ms} ms", f.old || f.now)
        }
        val at16 = frames.first { it.ms == 16 }
        assertTrue("$what: the OLD page must still be drawn at ~16 ms", at16.old)
        assertTrue("$what: the NEW page must be absent at ~16 ms", !at16.now)
        // The fade-out is 33 ms; with a 16 ms frame clock and one recomposition frame for the swap the
        // new page is first composed by ~96 ms (the owner's "new fades in by ~100 ms").
        val swap = frames.first { it.now }
        assertTrue("$what: the NEW page must be in by ~112 ms (was ${swap.ms} ms)", swap.ms <= 112)
        assertTrue("$what: the swap frame (${swap.ms} ms) must not draw the old page", !swap.old)
        val after = frames.first { it.ms == 128 }
        assertTrue("$what: the NEW page must be present at ~128 ms", after.now)
        assertTrue("$what: the OLD page must stay absent after the swap", !after.old)
        return swap
    }

    private fun assertTopMovesOneWay(what: String, frames: List<PageFrame>, from: Float, to: Float) {
        val tops = frames.map { it.top }
        for (i in 1 until tops.size) {
            if (to >= from) {
                assertTrue("$what: top must never move back (${frames[i - 1].ms} -> ${frames[i].ms}: ${tops[i - 1]} -> ${tops[i]})", tops[i] >= tops[i - 1] - 0.5f)
            } else {
                assertTrue("$what: top must never move back (${frames[i - 1].ms} -> ${frames[i].ms}: ${tops[i - 1]} -> ${tops[i]})", tops[i] <= tops[i - 1] + 0.5f)
            }
        }
        assertNear("$what: first top", from, tops.first(), 4f)
        for (t in tops) {
            assertTrue("$what: top must stay between $from and $to (measured $t)", t >= minOf(from, to) - 2.5f && t <= maxOf(from, to) + 2.5f)
        }
        val at240 = frames.first { it.ms == 240 }
        assertNear("$what: top lands at $to within ~240 ms", to, at240.top, 4f)
    }

    @Test
    fun theMainPageSitsAtTheOwnersBounds() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        render(preferences)

        val sheet = boundsPx("model_menu_sheet")
        assertNear("sheet top", 964f, sheet.top)
        assertNear("sheet left", 0f, sheet.left)
        assertNear("sheet right", 1080f, sheet.right)
        assertNear("sheet bottom", 2400f, sheet.bottom)
        assertEquals("sheet fill #181818", SHEET_FILL_ARGB, compose.onNodeWithTag("model_menu_sheet", useUnmergedTree = true).fetchSemanticsNode().config[SheetFillColorKey])

        // Title centred at y = 961 + 105; X centred at x = 105, same y.
        val title = boundsPx("model_menu_title")
        assertNear("title centre y", 964f + 104f, title.center.y)
        assertNear("title centre x", 540f, title.center.x)
        val close = boundsPx("model_menu_close")
        assertNear("X centre x", 105f, close.center.x)
        assertNear("X centre y", 964f + 104f, close.center.y)
        // ROUND 16 ITEM A: the X's visible ink is 45 px.
        assertEquals(
            "X visible ink px",
            45f,
            compose.onNodeWithTag("model_menu_close", useUnmergedTree = true).fetchSemanticsNode().config[SheetHeaderInkKey]
        )

        // Four model cards from y 1182: 162 tall, 6 apart, x 33..1047.
        val row1 = boundsPx("model_menu_row_gratis_1")
        val row2 = boundsPx("model_menu_row_gemini_2.0_flash")
        val row4 = boundsPx("model_menu_row_openai_gpt_4o_mini")
        assertNear("row 1 top", 1172f, row1.top)
        assertNear("row 1 height", 167f, row1.height, 2f)
        assertNear("row 1 left", 33f, row1.left, 2f)
        assertNear("row 1 right", 1047f, row1.right, 2f)
        assertNear("gap 1-2", 6f, row2.top - row1.bottom, 2f)
        assertNear("row 2 top", 1345f, row2.top)
        assertNear("row 4 bottom", 1858f, row4.bottom)
        assertEquals("only the selected model has a tick", 1, compose.onAllNodesWithTag("model_menu_tick_gratis_1", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertAbsent("model_menu_tick_gemini_2.0_flash")

        // 33 px under the last card: Effort (154) then 33 px and More models (154).
        val effort = boundsPx("model_menu_effort_row")
        assertNear("effort row top", 2015f, effort.top)
        assertNear("effort row height", 154f, effort.height, 2f)
        compose.onNodeWithTag("model_menu_effort_row_value", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Medium", useUnmergedTree = true).assertIsDisplayed()
        val more = boundsPx("model_menu_more_row")
        assertNear("more row top", 2201f, more.top)
        assertNear("more row height", 154f, more.height, 2f)

        // The sheet really paints its fill and the scrim is 60 % black at rest.
        val scrimAlpha = compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true)
            .fetchSemanticsNode().config[SheetScrimAlphaKey]
        assertNear("resting scrim alpha", SHEET_SCRIM_ALPHA, scrimAlpha, 0.01f)
    }

    @Test
    fun theOpenSlideFollowsTheModelCurve() {
        // ROUND 21 ITEM 4 (owner, 2026-12-30): ALL sheets now share one ease-out table: 10, 40, 75, 87,
        // 95, 99, 100 % at 33 ms steps over 198 ms of the 2400 -> 964 travel.
        assertEquals("progress at 0 ms", 0.10f, modelOpenProgressAt(0), 0.001f)
        assertEquals("progress at 33 ms", 0.40f, modelOpenProgressAt(33), 0.001f)
        assertEquals("progress at 66 ms", 0.75f, modelOpenProgressAt(66), 0.001f)
        assertEquals("progress at 99 ms", 0.87f, modelOpenProgressAt(99), 0.001f)
        assertEquals("progress at 132 ms", 0.95f, modelOpenProgressAt(132), 0.001f)
        assertEquals("progress at 165 ms", 0.99f, modelOpenProgressAt(165), 0.001f)
        assertEquals("progress at 198 ms", 1.00f, modelOpenProgressAt(198), 0.001f)
        assertNear("10 % top", 2256.4f, sheetTopAt(2400f, 964f, 0.10f), 0.5f)
        assertNear("100 % top", 964f, sheetTopAt(2400f, 964f, 1f), 0.2f)

        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        compose.mainClock.autoAdvance = false
        render(preferences)
        compose.waitForIdle()

        // The very first drawn frame is already 10 % of the way up (not the closed position).
        val first = boundsPx("model_menu_sheet").top
        assertNear("first frame is at 10 % of the travel", 2256.4f, first, 6f)
        assertNear(
            "scrim at the first frame",
            0.6f * 0.10f,
            compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey],
            0.02f,
        )

        val tops = mutableListOf(first)
        val scrims = mutableListOf(
            compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey]
        )
        // 18 frames (288 ms) covers the 198 ms open plus the one-frame warm-up before the clock starts.
        repeat(18) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            tops += boundsPx("model_menu_sheet").top
            scrims += compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true)
                .fetchSemanticsNode().config[SheetScrimAlphaKey]
        }
        println("MODEL-OPEN tops=$tops scrims=$scrims")
        for (i in 1 until tops.size) {
            assertTrue("the sheet must only move up (frame $i: ${tops[i - 1]} -> ${tops[i]})", tops[i] <= tops[i - 1] + 0.5f)
            assertTrue("the scrim must only darken (frame $i)", scrims[i] >= scrims[i - 1] - 0.002f)
        }
        assertNear("the sheet settles at 964", 964f, tops.last(), 3f)
        assertNear("the scrim settles at 60 %", 0.6f, scrims.last(), 0.01f)
        // The dim and the slide are read from the same progress on every frame.
        for (i in tops.indices) {
            val progress = (2400f - tops[i]) / 1436f
            assertNear("scrim/slide ratio at frame $i", 0.6f * progress, scrims[i], 0.03f)
        }
        // Each stop is crossed near its 33 ms step (16 ms clock and one-frame quantisation allow 3 frames).
        for ((progress, nominalMs) in listOf(0.40f to 33, 0.75f to 66, 0.87f to 99, 0.95f to 132, 0.99f to 165, 1f to 198)) {
            val target = 2400f - 1436f * progress
            val idx = tops.indexOfFirst { it <= target + 2f }
            assertTrue("open stop $progress must be reached", idx >= 0)
            assertTrue("open stop $progress must be reached near $nominalMs ms (first at ${idx * 16} ms)", idx * 16 <= nominalMs + 55)
        }
    }

    @Test
    fun pickingAModelSavesItClosesAndReportsOnce() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        var changed = 0
        render(preferences, onDismiss = { dismissed++ }, onSelectionChanged = { changed++ })

        compose.onNodeWithTag("model_menu_row_gemini_2.0_flash", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        assertEquals("gemini", preferences.selectedProvider())
        assertEquals("gemini-2.0-flash", preferences.selectedModel())
        assertEquals("onSelectionChanged once", 1, changed)
        assertEquals("onDismiss once", 1, dismissed)
        assertAbsent("model_menu_sheet")
    }

    @Test
    fun theEffortPageGlidesTo1229AndMovesTheTickWithoutClosing() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        var changed = 0
        render(preferences, onDismiss = { dismissed++ }, onSelectionChanged = { changed++ })

        // The first page is open and settled; now hold the clock to see the 200 ms glide.
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.onNodeWithTag("model_menu_effort_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val atStart = boundsPx("model_menu_sheet").top
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        val midway = boundsPx("model_menu_sheet").top
        compose.mainClock.advanceTimeBy(180)
        compose.waitForIdle()
        val atEnd = boundsPx("model_menu_sheet").top
        println("MODEL-EFFORT tops start=$atStart mid=$midway end=$atEnd")
        assertNear("sheet top before the glide", 964f, atStart, 4f)
        assertTrue("the sheet must be moving at 100 ms (top $midway)", midway > 970f && midway < 1220f)
        assertNear("effort page top", 1229f, atEnd, 4f)

        // Five 154 px rows, 6 px apart, from 1228 + 221 = 1449.
        val low = boundsPx("model_menu_effort_low")
        val medium = boundsPx("model_menu_effort_medium")
        val high = boundsPx("model_menu_effort_high")
        val extra = boundsPx("model_menu_effort_extra")
        val max = boundsPx("model_menu_effort_max")
        assertNear("low top", 1438f, low.top)
        assertNear("row height", 154f, low.height, 2f)
        assertNear("gap low-medium", 6f, medium.top - low.bottom, 2f)
        assertNear("medium top", 1598f, medium.top)
        assertNear("high top", 1758f, high.top)
        assertNear("extra top", 1918f, extra.top)
        assertNear("max top", 2078f, max.top)
        assertNear("max bottom", 2232f, max.bottom)
        compose.onNodeWithText("Recommended", useUnmergedTree = true).assertIsDisplayed()

        // The default effort is Medium: its tick is the only one.
        assertExists("model_menu_effort_tick_medium")
        assertAbsent("model_menu_effort_tick_high")

        // Pick High: the tick moves, the sheet stays, the stored value changes.
        compose.onNodeWithTag("model_menu_effort_high", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        // ROUND 16 ITEM B: the effort label in the pill rolls ~200 ms after the pick, so the selection
        // callback (which changes the label) arrives at ~200 ms, not instantly.
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        assertEquals("nothing is reported before ~200 ms", 0, changed)
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        assertEquals("high", preferences.effort())
        assertEquals("the effort page must stay open", 1229f, boundsPx("model_menu_sheet").top, 4f)
        assertExists("model_menu_effort_tick_high")
        assertAbsent("model_menu_effort_tick_medium")
        assertEquals("still open: no dismiss", 0, dismissed)
        assertEquals("selection reported", 1, changed)

        // Back returns to the model page (top 961); it does not close the sheet.
        compose.onNodeWithTag("model_menu_back", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(320)
        compose.waitForIdle()
        assertNear("sheet top back on the main page", 964f, boundsPx("model_menu_sheet").top, 4f)
        assertExists("model_menu_main_page")
        assertEquals("back must not dismiss", 0, dismissed)

        // All five effort levels exist in NativePreferences and save/restore.
        compose.mainClock.autoAdvance = true
        for (level in listOf("low", "medium", "high", "extra", "max")) {
            preferences.setEffort(level)
            assertEquals(level, NativePreferences(ApplicationProvider.getApplicationContext()).effort())
        }
    }

    @Test
    fun moreModelsShowsOnlyTheRemainingThreeAndPicksOne() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        var changed = 0
        render(preferences, onDismiss = { dismissed++ }, onSelectionChanged = { changed++ })
        compose.onNodeWithTag("model_menu_more_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        assertExists("model_menu_more_page")
        assertNear("more page top", 222f, boundsPx("model_menu_sheet").top, 4f)
        // ROUND 16 ITEM A: ONLY the models that are not on the first page (3 Flash, 4 Lean, 4 Pro).
        val first = boundsPx("model_menu_row_google_gemini_2.0_flash_001")
        val middle = boundsPx("model_menu_row_meta_llama_3.1_8b_instruct")
        val last = boundsPx("model_menu_row_nvidia_llama_3.1_nemotron")
        assertNear("first row top", 430f, first.top)
        assertNear("first row height", 167f, first.height, 2f)
        assertNear("gap 1-2", 6f, middle.top - first.bottom, 2f)
        assertNear("last row top", 776f, last.top)
        assertNear("last row bottom", 943f, last.bottom)
        assertAbsent("model_menu_row_gratis_1")
        assertAbsent("model_menu_row_gemini_2.0_flash")
        assertAbsent("model_menu_row_openai_gpt_4o_mini")

        compose.onNodeWithTag("model_menu_row_nvidia_llama_3.1_nemotron", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("nvidia", preferences.selectedProvider())
        assertEquals("nvidia/llama-3.1-nemotron", preferences.selectedModel())
        assertEquals(1, changed)
        assertEquals(1, dismissed)
        assertAbsent("model_menu_sheet")
    }

    @Test
    fun theXClosesTheSheetInAbout150Ms() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.onNodeWithTag("model_menu_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        assertEquals("not dismissed before the close has finished", 0, dismissed)
        compose.mainClock.advanceTimeBy(120)
        compose.waitForIdle()
        assertEquals("dismissed after ~150 ms", 1, dismissed)
        assertAbsent("model_menu_sheet")
    }

    @Test
    fun tappingOutsideAndBackCloseTheSheet() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })

        compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true).performTouchInput {
            click(Offset(540f, 300f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("outside tap closes", 1, dismissed)
        assertAbsent("model_menu_sheet")
    }

    @Test
    fun systemBackOnTheMainPageClosesAndOnASubpageReturns() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.onNodeWithTag("model_menu_effort_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertNear("on the effort page", 1229f, boundsPx("model_menu_sheet").top, 4f)

        pressBackOnDialog()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Back on a subpage must not dismiss", 0, dismissed)
        assertNear("Back returned to the model page", 964f, boundsPx("model_menu_sheet").top, 4f)

        pressBackOnDialog()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Back on the main page closes", 1, dismissed)
        assertAbsent("model_menu_sheet")
    }

    @Test
    fun draggingDownClosesTheSheet() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.onNodeWithTag("model_menu_sheet", useUnmergedTree = true).performTouchInput {
            swipe(
                start = Offset(centerX, 160f),
                end = Offset(centerX, 380f),
                durationMillis = 250,
            )
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("a downward drag closes", 1, dismissed)
        assertAbsent("model_menu_sheet")
    }

    // ---- ROUND 5 ITEM 7: ONE CLOSE PROGRESS, SEQUENTIAL PAGE SWAP ---------------------------------

    /**
     * ROUND 18 ITEM 1 (owner, 2026-12-28): X AND BACK CLOSE. The sheet goes 27, 82, 97, 100 % of the way
     * down at 33 ms steps (132 ms), and the DIM IS GONE BY THE SECOND STEP (66 ms). The sheet only moves
     * down, the overlay is removed on the frame the animation ends, and nothing is drawn after it.
     */
    @Test
    fun theCloseFollowsTheOwnersCurveAndTheDimIsGoneByTheSecondStep() {
        // The owner's table, tested exactly: 27, 82, 97, 100 % down at 33, 66, 99, 132 ms.
        assertNear("close 0 ms", 0f, sheetCloseDownAt(0), 0.001f)
        assertNear("close 33 ms", 0.27f, sheetCloseDownAt(33), 0.001f)
        assertNear("close 66 ms", 0.82f, sheetCloseDownAt(66), 0.001f)
        assertNear("close 99 ms", 0.97f, sheetCloseDownAt(99), 0.001f)
        assertNear("close 132 ms", 1f, sheetCloseDownAt(132), 0.001f)
        assertNear("dim at 0 ms", 1f, sheetCloseDimFactor(0f), 0.001f)
        assertNear("dim at the first step (33 ms) still there", 1f - 0.27f / 0.82f, sheetCloseDimFactor(0.27f), 0.01f)
        assertNear("dim GONE at the second step (66 ms)", 0f, sheetCloseDimFactor(0.82f), 0.001f)
        assertNear("dim gone after the second step", 0f, sheetCloseDimFactor(1f), 0.001f)

        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        val restTop = boundsPx("model_menu_sheet").top
        val restAlpha = scrimAlpha("model_menu_scrim")
        assertNear("resting sheet top", 964f, restTop, 3f)
        assertNear("resting scrim", SHEET_SCRIM_ALPHA, restAlpha, 0.01f)

        compose.onNodeWithTag("model_menu_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val frames = recordCloseFrames("model_menu_sheet", "model_menu_scrim") { dismissed }
        println("MODEL-CLOSE frames=${frames.joinToString { "${it.ms}:${if (it.present) "%.1f/%.3f".format(it.top, it.alpha) else "gone"}#${it.dismissed}" }}")

        fun downAt(ms: Int): Float {
            val f = frames.first { it.ms == ms }
            return (f.top - restTop) / (2400f - restTop)
        }

        // The click's effect lands on the first 16 ms frame, so the animation's 33 ms steps show at the
        // recorded frames 48 (step 1), 80 (step 2), 112 (step 3) and 144 (step 4).
        val d48 = downAt(48)
        assertTrue("at ~48 ms (step 1) the sheet is about 27 % of the way down (was ${"%.3f".format(d48)})", d48 in 0.16f..0.42f)
        val d80 = downAt(80)
        assertTrue("at ~80 ms (step 2) the sheet is about 82 % of the way down (was ${"%.3f".format(d80)})", d80 in 0.66f..0.94f)
        val d112 = downAt(112)
        assertTrue("at ~112 ms (step 3) the sheet is about 97 % of the way down (was ${"%.3f".format(d112)})", d112 >= 0.90f)
        val d144 = downAt(144)
        assertTrue("by ~144 ms (step 4) the sheet is at the bottom (down ${"%.3f".format(d144)})", d144 >= 0.99f)

        // THE DIM IS GONE BY THE SECOND STEP: still visible at the first step, zero from the second.
        val a48 = frames.first { it.ms == 48 }.alpha
        assertTrue("at ~48 ms (step 1) the dim is still visible (was $a48)", a48 > 0.15f)
        for (f in frames.filter { it.present && it.ms in 96..159 }) {
            assertTrue("the dim must be gone by the second step (${f.ms} ms: alpha ${f.alpha})", f.alpha <= 0.01f)
        }
        // The sheet only moves down, and never past the screen bottom.
        val present = frames.filter { it.present && it.dismissed == 0 }
        for (i in 1 until present.size) {
            assertTrue(
                "the sheet must only move down (${present[i - 1].ms} -> ${present[i].ms}: ${present[i - 1].top} -> ${present[i].top})",
                present[i].top >= present[i - 1].top - 0.5f,
            )
        }
        // The overlay is removed on the frame the animation ends (132 ms), and nothing is drawn after.
        val firstGone = frames.first { !it.present }
        assertEquals("onDismiss must fire on the frame the overlay disappears", 1, firstGone.dismissed)
        assertTrue("the overlay must be removed at about 132 ms (gone at ${firstGone.ms} ms)", firstGone.ms in 128..200)
        val lastPresent = frames.last { it.present }
        assertTrue("the last composed close frame must be at the screen bottom (top ${lastPresent.top})", lastPresent.top >= 2396f)
        for (f in frames.filter { it.ms >= firstGone.ms }) {
            assertTrue("no sheet may be drawn after the overlay was removed (${f.ms} ms)", !f.present)
            assertEquals("onDismiss must fire exactly once (${f.ms} ms)", 1, f.dismissed)
        }
    }

    // ---- ROUND 18 ITEM 1: THE DRAG (1:1, release rules, scroll then drag) ---------------------------

    /**
     * Dragging down ANYWHERE on the sheet moves the WHOLE sheet with the finger, 1:1 (touch slop
     * included), and the dim fades with its position. Releasing (slow release above half) springs
     * back to the top in ~130 ms, not a close.
     */
    @Test
    fun draggingDownMovesTheWholeSheetOneToOneWithTheFingerAndTheDimFadesWithIt() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.waitForIdle()
        val restAlpha = scrimAlpha("model_menu_scrim")
        assertNear("resting top", 964f, boundsPx("model_menu_sheet").top, 3f)

        // A SLOW drag down on the HEADER (not a scrollable part): 4 x 50 px, 250 ms each (200 px/s).
        // One continuous gesture: the pointer stays down at the end of the block.
        compose.onNodeWithTag("model_menu_sheet", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, 80f))
            repeat(4) { moveBy(Offset(0f, 50f), delayMillis = 250) }
        }
        compose.waitForIdle()
        assertNear("after 200 px down the sheet top is 964 + 200", 1164f, boundsPx("model_menu_sheet").top, 4f)
        val alpha200 = scrimAlpha("model_menu_scrim")
        assertTrue("the dim must fade with the sheet's position (was $alpha200)", alpha200 < restAlpha - 0.01f)
        assertNear(
            "the dim is read from the sheet's own position",
            SHEET_SCRIM_ALPHA * (2400f - 1164f) / (2400f - 964f),
            alpha200,
            0.01f,
        )
        assertEquals("a drag must not dismiss", 0, dismissed)

        // Release: a slow release above half -> spring back to the top in ~130 ms.
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.onNodeWithTag("model_menu_sheet", useUnmergedTree = true).performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(48)
        compose.waitForIdle()
        val midTop = boundsPx("model_menu_sheet").top
        assertTrue("the spring back is in progress at ~64 ms (top $midTop)", midTop > 964f + 5f && midTop < 1164f - 5f)
        compose.mainClock.advanceTimeBy(140)
        compose.waitForIdle()
        assertNear("the sheet springs back to the top", 964f, boundsPx("model_menu_sheet").top, 4f)
        assertNear("the dim is back at 60 %", SHEET_SCRIM_ALPHA, scrimAlpha("model_menu_scrim"), 0.01f)
        assertEquals("a spring back must not dismiss", 0, dismissed)
        compose.mainClock.autoAdvance = true
    }

    /** A slow release below half of the travel CLOSES the sheet. */
    @Test
    fun aSlowReleaseBelowHalfClosesTheSheet() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.waitForIdle()
        // 800 px down in 40 slow moves of 20 px / 50 ms (400 px/s): slow (not a flick), and 800 px is
        // past half of the 1436 px travel (718 px) -> close.
        compose.onNodeWithTag("model_menu_sheet", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, 100f))
            repeat(40) { moveBy(Offset(0f, 20f), delayMillis = 50) }
            up()
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("a slow release below half closes the sheet", 1, dismissed)
        assertAbsent("model_menu_sheet")
    }

    /**
     * ONE CONTINUOUS GESTURE on the scrollable list: drag up to scroll the list to its end, then drag
     * down. The list scrolls back to its top FIRST, and only when it is at the top does the sheet start
     * moving with the finger - in the same gesture (the sheet ends 195 px down = the leftovers of the
     * last two moves after the list reached its top).
     */
    @Test
    fun scrollThenPullMovesTheSheetOnlyAfterTheListIsBackAtItsTop() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.waitForIdle()
        val restTop = boundsPx("model_menu_sheet").top
        assertNear("resting top", 964f, restTop, 3f)

        compose.onNodeWithTag("model_menu_main_page", useUnmergedTree = true).performTouchInput {
            down(Offset(540f, 800f))
            // scroll the list to its end: content 1341 px in a 1246 px viewport = 95 px of scroll
            repeat(10) { moveBy(Offset(0f, -50f), delayMillis = 100) }
            // drag down 40 px: that only scrolls the list back up (95 -> 55); the sheet does not move
            moveBy(Offset(0f, 40f), delayMillis = 200)
            // drag down 150 px: 55 px scrolls the list to its top, the remaining 95 px move the sheet 1:1
            moveBy(Offset(0f, 150f), delayMillis = 300)
            // drag down 100 px more: the sheet moves 1:1 again -> 195 px in total
            moveBy(Offset(0f, 100f), delayMillis = 300)
        }
        compose.waitForIdle()
        assertNear(
            "after the list is back at its top the sheet follows the finger 1:1 (195 px)",
            restTop + 195f, boundsPx("model_menu_sheet").top, 14f
        )
        assertEquals("pulling the sheet must not close it", 0, dismissed)

        // Releasing slowly above half springs the sheet back to the top, not a close.
        compose.onNodeWithTag("model_menu_main_page", useUnmergedTree = true).performTouchInput { cancel() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(160)
        compose.waitForIdle()
        assertNear("the sheet springs back to the top", restTop, boundsPx("model_menu_sheet").top, 4f)
        assertEquals("no close from that gesture", 0, dismissed)
    }

    /**
     * Dragging back UP while the sheet is pulled down lifts the sheet FIRST and only then scrolls the
     * list - the reverse of the pull-down rule, in ONE gesture. Pull down 100 px (the sheet follows 1:1
     * from the touch-down point), then drag up 150 px: the first 100 px lift the sheet back to its top
     * and only the remaining 50 px scroll the list. (If the list scrolled first, the sheet would stay
     * lifted and the list would take all 95 px of its scroll range.)
     */
    @Test
    fun draggingBackUpLiftsTheSheetFirstThenScrollsTheList() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.waitForIdle()
        val restTop = boundsPx("model_menu_sheet").top
        val effortBefore = boundsPx("model_menu_effort_row").top

        compose.onNodeWithTag("model_menu_main_page", useUnmergedTree = true).performTouchInput {
            down(Offset(540f, 500f))
            // pull the sheet down 100 px from the list's top (1:1 with the finger)
            moveBy(Offset(0f, 100f), delayMillis = 300)
            // drag back up 150 px: 100 px lift the sheet to its top, the remaining 50 px scroll the list
            moveBy(Offset(0f, -150f), delayMillis = 300)
            up()
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        assertNear("the sheet is back at its top (the up drag lifted it first)", restTop, boundsPx("model_menu_sheet").top, 4f)
        val effortAfter = boundsPx("model_menu_effort_row").top
        val scrolled = effortBefore - effortAfter
        assertTrue(
            "only the leftover ~50 px of the up drag may scroll the list (effort row moved $scrolled px)",
            scrolled in 30f..70f
        )
        assertEquals("no close from that gesture", 0, dismissed)
    }

    /**
     * The owner's page change: the OLD page fades out over 70 ms, then the NEW page fades in; both are
     * never composed at once. The sheet top glides 961 -> 1228 over 200 ms in one direction only and
     * never overshoots. The dim stays at 60 % while the top moves between two resting heights.
     */
    @Test
    fun theEffortPageSwapsSequentiallyAndGlidesTheTopOneWay() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        val from = boundsPx("model_menu_sheet").top
        assertNear("main page top before the change", 964f, from, 3f)

        compose.onNodeWithTag("model_menu_effort_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val frames = recordPageFrames(
            sheetTag = "model_menu_sheet",
            scrimTag = "model_menu_scrim",
            oldTag = "model_menu_main_page",
            newTag = "model_menu_effort_page",
        )
        val swap = assertSequentialSwap("MODEL-EFFORT", frames)
        assertTopMovesOneWay("MODEL-EFFORT", frames, 964f, 1229f)
        assertDimStaysAtRest("MODEL-EFFORT", frames)
        assertTrue(
            "the sheet must already be gliding by the swap frame (${swap.ms} ms: top ${swap.top})",
            swap.top > 964f + 5f,
        )
        assertNear("the effort page settles at 1229", 1229f, boundsPx("model_menu_sheet").top, 3f)
        assertExists("model_menu_effort_page")
        assertAbsent("model_menu_main_page")
        assertEquals("a page change must not dismiss", 0, dismissed)
        compose.onNodeWithText("Recommended", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun backFromTheEffortPageSwapsSequentiallyAndGlidesBack() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.onNodeWithTag("model_menu_effort_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(320)
        compose.waitForIdle()
        assertNear("on the effort page", 1229f, boundsPx("model_menu_sheet").top, 4f)
        assertExists("model_menu_effort_page")

        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.onNodeWithTag("model_menu_back", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val frames = recordPageFrames(
            sheetTag = "model_menu_sheet",
            scrimTag = "model_menu_scrim",
            oldTag = "model_menu_effort_page",
            newTag = "model_menu_main_page",
        )
        assertSequentialSwap("MODEL-BACK", frames)
        assertTopMovesOneWay("MODEL-BACK", frames, 1229f, 964f)
        assertDimStaysAtRest("MODEL-BACK", frames)
        assertNear("back on the main page top", 964f, boundsPx("model_menu_sheet").top, 3f)
        assertExists("model_menu_main_page")
        assertAbsent("model_menu_effort_page")
        assertEquals("going back must not dismiss", 0, dismissed)
    }

    @Test
    fun moreModelsSwapsSequentiallyAndKeepsTheTopAt961() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        compose.onNodeWithTag("model_menu_more_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val there = recordPageFrames(
            sheetTag = "model_menu_sheet",
            scrimTag = "model_menu_scrim",
            oldTag = "model_menu_main_page",
            newTag = "model_menu_more_page",
        )
        assertSequentialSwap("MODEL-MORE", there)
        assertTopMovesOneWay("MODEL-MORE", there, 964f, 222f)
        assertDimStaysAtRest("MODEL-MORE", there)
        assertExists("model_menu_more_page")
        assertAbsent("model_menu_main_page")

        // ... and back: the same sequential swap, with the top still at 961.
        compose.onNodeWithTag("model_menu_back", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val back = recordPageFrames(
            sheetTag = "model_menu_sheet",
            scrimTag = "model_menu_scrim",
            oldTag = "model_menu_more_page",
            newTag = "model_menu_main_page",
        )
        assertSequentialSwap("MODEL-MORE-BACK", back)
        assertTopMovesOneWay("MODEL-MORE-BACK", back, 222f, 964f)
        assertDimStaysAtRest("MODEL-MORE-BACK", back)
        assertExists("model_menu_main_page")
        assertAbsent("model_menu_more_page")
        assertEquals("going back must not dismiss", 0, dismissed)
    }
    // ---- ROUND 16 ITEM A: THE MODEL SHEET LAYOUT ---------------------------------------------------

    @Test
    fun theModelRowsCarryTheOwnersBadgesDescriptionsSizesAndSelectedColour() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        render(preferences)

        // Badge beside the name + description under it, per the owner's table.
        val table = listOf(
            "gratis_1" to ("Offline" to "Built in"),
            "gemini_2.0_flash" to ("Google key" to "Quick replies"),
            "gemini_2.5_pro" to ("Google key" to "Deeper reasoning"),
            "openai_gpt_4o_mini" to ("OpenRouter key" to "General chat"),
        )
        for ((id, pair) in table) {
            val badge = compose.onNodeWithTag("model_menu_badge_$id", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals("badge text of $id", pair.first, badge.config[ModelBadgeTextKey])
            assertTrue(
                "badge '$pair' must be rendered as text",
                compose.onAllNodesWithText(pair.first, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            )
            val nameCfg = compose.onNodeWithTag("model_menu_name_$id", useUnmergedTree = true).fetchSemanticsNode().config
            assertEquals("name size of $id", 17f, nameCfg[ModelTextSizeSpKey])
            val descCfg = compose.onNodeWithTag("model_menu_desc_$id", useUnmergedTree = true).fetchSemanticsNode().config
            assertEquals("description size of $id", 14f, descCfg[ModelTextSizeSpKey])
            assertTrue(
                "description text of $id ('${pair.second}') must be rendered",
                compose.onAllNodesWithText(pair.second, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            )
        }
        // The default selection is Gratis 1: its name and description are the light blue #6CA9EE.
        assertEquals(
            "selected name is the owner's light blue",
            MODEL_SELECTED_BLUE_ARGB,
            compose.onNodeWithTag("model_menu_name_gratis_1", useUnmergedTree = true).fetchSemanticsNode().config[ModelTextColorKey]
        )
        assertEquals(
            "selected description is the owner's light blue",
            MODEL_SELECTED_BLUE_ARGB,
            compose.onNodeWithTag("model_menu_desc_gratis_1", useUnmergedTree = true).fetchSemanticsNode().config[ModelTextColorKey]
        )
        // An unselected row keeps the normal body ink and grey description.
        assertEquals(
            "unselected name is body ink",
            SHEET_BODY_ARGB,
            compose.onNodeWithTag("model_menu_name_gemini_2.0_flash", useUnmergedTree = true).fetchSemanticsNode().config[ModelTextColorKey]
        )
        // The 50 x 46 px tick.
        val tick = boundsPx("model_menu_tick_gratis_1")
        assertNear("tick width", 50f, tick.width, 2f)
        assertNear("tick height", 46f, tick.height, 2f)
        // Text x = 67: the row starts at 33 and the text node's left is 67.
        val nameBox = boundsPx("model_menu_name_gratis_1")
        assertNear("name text left x", 67f, nameBox.left, 2f)
        // The content fades out at the bottom from y~2260.
        assertExists("model_menu_bottom_fade")
        assertNear("bottom fade top", 2260f, boundsPx("model_menu_bottom_fade").top, 2f)
    }

    @Test
    fun theFootnoteOpensTheShortKeyExplanation() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        render(preferences)
        assertExists("model_menu_footnote")
        assertExists("model_learn_more")
        compose.onNodeWithTag("model_menu_footnote", useUnmergedTree = true).assertIsDisplayed()
        assertAbsent("model_key_note")
        compose.onNodeWithTag("model_learn_more", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertExists("model_key_note")
        compose.onNodeWithText("Your own key", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("model_key_note_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertAbsent("model_key_note")
        assertExists("model_menu_main_page")
    }

    @Test
    fun theFootnotesFootnoteAndGapsMatchTheOwnersNumbers() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        render(preferences)
        // Footnote box: y 1885..1976.
        val footnote = boundsPx("model_menu_footnote_box")
        assertNear("footnote box top", 1885f, footnote.top, 2f)
        assertNear("footnote box bottom", 1976f, footnote.bottom, 2f)
        // The Effort and More rows end at 2169 and 2355.
        val effort = boundsPx("model_menu_effort_row")
        assertNear("effort row bottom", 2169f, effort.bottom, 2f)
        val more = boundsPx("model_menu_more_row")
        assertNear("more row bottom", 2355f, more.bottom, 2f)
    }

    @Test
    fun theMoreModelsPageShowsItsOwnBadges() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        render(preferences)
        compose.onNodeWithTag("model_menu_more_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        val table = listOf(
            "google_gemini_2.0_flash_001" to "OpenRouter key",
            "meta_llama_3.1_8b_instruct" to "NVIDIA key",
            "nvidia_llama_3.1_nemotron" to "NVIDIA key",
        )
        for ((id, badgeText) in table) {
            val badge = compose.onNodeWithTag("model_menu_badge_$id", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals("badge of $id", badgeText, badge.config[ModelBadgeTextKey])
        }
        // More page top y=222.
        assertNear("more page top", 222f, boundsPx("model_menu_sheet").top, 2f)
    }

    // ---- ROUND 16 ITEM B: THE MODEL MOTION ---------------------------------------------------------

    @Test
    fun thePageChangeGlideFollowsTheModelCurve() {
        // 250 ms, 74, 87, 92, 95 ... 100 % at 33 ms steps.
        assertEquals("page glide at 0 ms", 0.74f, modelPageProgressAt(0), 0.001f)
        assertEquals("page glide at 33 ms", 0.87f, modelPageProgressAt(33), 0.001f)
        assertEquals("page glide at 66 ms", 0.92f, modelPageProgressAt(66), 0.001f)
        assertEquals("page glide at 99 ms", 0.95f, modelPageProgressAt(99), 0.001f)
        assertEquals("page glide at 250 ms", 1.00f, modelPageProgressAt(250), 0.001f)
    }

    @Test
    fun pickingAModelTurnsTheRowBlueSlidesTheTickDropsTheSheetAndReportsAt200Ms() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        var changed = 0
        render(preferences, onDismiss = { dismissed++ }, onSelectionChanged = { changed++ })
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(260) // let the open slide finish
        compose.waitForIdle()
        assertNear("settled top", 964f, boundsPx("model_menu_sheet").top, 2f)

        // Tick geometry: row 1 (Gratis 1, selected) at 1172 + (167-46)/2 = 1232.5; row 2 at +173 = 1405.5.
        val oldTickTop = 1232.5f
        val newTickTop = 1405.5f
        assertNear("tick starts on the selected row", oldTickTop, boundsPx("model_menu_tick_gratis_1").top, 2f)

        compose.onNodeWithTag("model_menu_row_gemini_2.0_flash", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        // The click's state change lands on the next frame (16 ms), exactly as on the phone.
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()

        // AT ONCE: the picked row turns the light blue, before the tick has moved.
        assertEquals(
            "the picked row turns blue at once",
            MODEL_SELECTED_BLUE_ARGB,
            compose.onNodeWithTag("model_menu_name_gemini_2.0_flash", useUnmergedTree = true)
                .fetchSemanticsNode().config[ModelTextColorKey],
        )
        assertNear("the tick is still at the old row at ~16 ms", oldTickTop, boundsPx("model_menu_tick_gemini_2.0_flash").top, 20f)
        assertNear("the sheet is still at rest", 964f, boundsPx("model_menu_sheet").top, 2f)

        // MID-SLIDE (~64 ms): the tick is between the two rows; the sheet is still up (the drop waits
        // for the 130 ms tick slide).
        compose.mainClock.advanceTimeBy(48)
        compose.waitForIdle()
        val midTick = boundsPx("model_menu_tick_gemini_2.0_flash").top
        assertTrue("the tick must be sliding between the rows (top $midTick)", midTick > oldTickTop + 20f && midTick < newTickTop - 20f)
        assertNear("the sheet has not dropped yet at 64 ms", 964f, boundsPx("model_menu_sheet").top, 2f)
        assertEquals("nothing reported yet", 0, changed)
        assertEquals("not dismissed yet", 0, dismissed)

        // ~164 ms: the tick has landed on the new row and the sheet is DROPPING (~100 ms). During the
        // drop the whole page travels down with the sheet, so measure the tick relative to the sheet top.
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        val sheetTop164 = boundsPx("model_menu_sheet").top
        val tickRel164 = boundsPx("model_menu_tick_gemini_2.0_flash").top - sheetTop164
        assertNear("the tick sits on the new row relative to the dropping sheet", newTickTop - 964f, tickRel164, 4f)
        assertTrue("the sheet must be dropping by ~164 ms (top $sheetTop164)", sheetTop164 > 975f)
        assertEquals("the drop is ~100 ms: still composed at ~164 ms", 0, dismissed)
        assertEquals("selection not reported before 200 ms", 0, changed)

        // ~224 ms: the selection callback has fired (so the pill rolls); the drop ends at ~230 ms.
        compose.mainClock.advanceTimeBy(60)
        compose.waitForIdle()
        assertEquals("onSelectionChanged fires ~200 ms after the pick", 1, changed)
        compose.mainClock.advanceTimeBy(40)
        compose.waitForIdle()
        assertEquals("the sheet is dismissed after the 100 ms drop (~230 ms)", 1, dismissed)
        assertEquals("the model is saved at once", "gemini-2.0-flash", preferences.selectedModel())
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun theXStillClosesInAbout150MsWhileAPickDropsIn100Ms() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(260)
        compose.waitForIdle()
        compose.onNodeWithTag("model_menu_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        assertEquals("X: not dismissed before ~150 ms", 0, dismissed)
        compose.mainClock.advanceTimeBy(120)
        compose.waitForIdle()
        assertEquals("X: dismissed after ~150 ms", 1, dismissed)
        compose.mainClock.autoAdvance = true
    }

}
