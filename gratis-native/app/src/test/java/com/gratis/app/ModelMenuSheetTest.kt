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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.NativePreferences
import com.gratis.app.ui.ModelMenuSheet
import com.gratis.app.ui.SHEET_FILL_ARGB
import com.gratis.app.ui.SHEET_SCRIM_ALPHA
import com.gratis.app.ui.SheetFillColorKey
import com.gratis.app.ui.SheetScrimAlphaKey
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
        println("$what frames=${frames.joinToString { "${it.ms}:${if (it.old) "OLD" else ""}${if (it.now) "NEW" else ""}" }}")
        for (f in frames) {
            assertTrue("$what: both pages are composed at ${f.ms} ms", !(f.old && f.now))
            assertTrue("$what: neither page is composed at ${f.ms} ms", f.old || f.now)
        }
        val at40 = frames.first { it.ms == 48 }
        assertTrue("$what: the OLD page must be drawn at ~40 ms", at40.old)
        assertTrue("$what: the NEW page must be absent at ~40 ms", !at40.now)
        val swap = frames.first { it.now }
        assertTrue("$what: the swap frame (${swap.ms} ms) must not draw the old page", !swap.old)
        val after = frames.firstOrNull { it.ms >= swap.ms + 90 }
        assertTrue("$what: need a frame about 90 ms after the swap", after != null)
        val afterFrame = after!!
        assertTrue("$what: the NEW page must be present 90 ms after the swap (${afterFrame.ms} ms)", afterFrame.now)
        assertTrue("$what: the OLD page must stay absent after the swap (${afterFrame.ms} ms)", !afterFrame.old)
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
        assertNear("sheet top", 961f, sheet.top)
        assertNear("sheet left", 0f, sheet.left)
        assertNear("sheet right", 1080f, sheet.right)
        assertNear("sheet bottom", 2400f, sheet.bottom)
        assertEquals("sheet fill #181818", SHEET_FILL_ARGB, compose.onNodeWithTag("model_menu_sheet", useUnmergedTree = true).fetchSemanticsNode().config[SheetFillColorKey])

        // Title centred at y = 961 + 105; X centred at x = 105, same y.
        val title = boundsPx("model_menu_title")
        assertNear("title centre y", 961f + 105f, title.center.y)
        assertNear("title centre x", 540f, title.center.x)
        val close = boundsPx("model_menu_close")
        assertNear("X centre x", 105f, close.center.x)
        assertNear("X centre y", 961f + 105f, close.center.y)

        // Four model cards from y 1182: 162 tall, 6 apart, x 33..1047.
        val row1 = boundsPx("model_menu_row_gratis_1")
        val row2 = boundsPx("model_menu_row_gemini_2.0_flash")
        val row4 = boundsPx("model_menu_row_openai_gpt_4o_mini")
        assertNear("row 1 top", 1182f, row1.top)
        assertNear("row 1 height", 162f, row1.height, 2f)
        assertNear("row 1 left", 33f, row1.left, 2f)
        assertNear("row 1 right", 1047f, row1.right, 2f)
        assertNear("gap 1-2", 6f, row2.top - row1.bottom, 2f)
        assertNear("row 2 top", 1350f, row2.top)
        assertNear("row 4 bottom", 1848f, row4.bottom)
        assertEquals("only the selected model has a tick", 1, compose.onAllNodesWithTag("model_menu_tick_gratis_1", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertAbsent("model_menu_tick_gemini_2.0_flash")

        // 33 px under the last card: Effort (154) then 33 px and More models (154).
        val effort = boundsPx("model_menu_effort_row")
        assertNear("effort row top", 1881f, effort.top)
        assertNear("effort row height", 154f, effort.height, 2f)
        compose.onNodeWithTag("model_menu_effort_row_value", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Medium", useUnmergedTree = true).assertIsDisplayed()
        val more = boundsPx("model_menu_more_row")
        assertNear("more row top", 2068f, more.top)
        assertNear("more row height", 154f, more.height, 2f)

        // The sheet really paints its fill and the scrim is 60 % black at rest.
        val scrimAlpha = compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true)
            .fetchSemanticsNode().config[SheetScrimAlphaKey]
        assertNear("resting scrim alpha", SHEET_SCRIM_ALPHA, scrimAlpha, 0.01f)
    }

    @Test
    fun theOpenSlideFollowsTheOwnersFiveFrames() {
        // The owner's table, tested exactly (the keyframe spec is built from these arrays): 78, 88, 96,
        // 98, 100 % at 0 / 33 / 66 / 99 / 132 ms of the 2400 -> 961 travel.
        assertEquals("progress at 0 ms", 0.78f, sheetProgressAt(0), 0.001f)
        assertEquals("progress at 33 ms", 0.88f, sheetProgressAt(33), 0.001f)
        assertEquals("progress at 66 ms", 0.96f, sheetProgressAt(66), 0.001f)
        assertEquals("progress at 99 ms", 0.98f, sheetProgressAt(99), 0.001f)
        assertEquals("progress at 132 ms", 1.00f, sheetProgressAt(132), 0.001f)
        assertNear("78 % top", 1277.6f, sheetTopAt(2400f, 961f, 0.78f), 0.2f)
        assertNear("100 % top", 961f, sheetTopAt(2400f, 961f, 1f), 0.2f)

        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        compose.mainClock.autoAdvance = false
        render(preferences)
        compose.waitForIdle()

        // The very first drawn frame is already 78 % of the way up (not the closed position).
        val first = boundsPx("model_menu_sheet").top
        assertNear("first frame is at 78 % of the travel", 1277.6f, first, 6f)
        assertNear(
            "scrim at the first frame",
            0.6f * 0.78f,
            compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey],
            0.02f,
        )

        val tops = mutableListOf(first)
        val scrims = mutableListOf(
            compose.onNodeWithTag("model_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey]
        )
        repeat(14) {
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
        assertNear("the sheet settles at 961", 961f, tops.last(), 3f)
        assertNear("the scrim settles at 60 %", 0.6f, scrims.last(), 0.01f)
        // Each stop is crossed near its 33 ms step (16 ms clock and one-frame quantisation allow 3 frames).
        for ((progress, nominalMs) in listOf(0.88f to 33, 0.96f to 66, 0.98f to 99, 1f to 132)) {
            val target = 2400f - 1439f * progress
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
    fun theEffortPageGlidesTo1228AndMovesTheTickWithoutClosing() {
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
        compose.mainClock.advanceTimeBy(120)
        compose.waitForIdle()
        val atEnd = boundsPx("model_menu_sheet").top
        println("MODEL-EFFORT tops start=$atStart mid=$midway end=$atEnd")
        assertNear("sheet top before the glide", 961f, atStart, 4f)
        assertTrue("the sheet must be moving at 100 ms (top $midway)", midway > 970f && midway < 1220f)
        assertNear("effort page top", 1228f, atEnd, 4f)

        // Five 154 px rows, 6 px apart, from 1228 + 221 = 1449.
        val low = boundsPx("model_menu_effort_low")
        val medium = boundsPx("model_menu_effort_medium")
        val high = boundsPx("model_menu_effort_high")
        val extra = boundsPx("model_menu_effort_extra")
        val max = boundsPx("model_menu_effort_max")
        assertNear("low top", 1449f, low.top)
        assertNear("row height", 154f, low.height, 2f)
        assertNear("gap low-medium", 6f, medium.top - low.bottom, 2f)
        assertNear("medium top", 1609f, medium.top)
        assertNear("high top", 1769f, high.top)
        assertNear("extra top", 1929f, extra.top)
        assertNear("max top", 2089f, max.top)
        assertNear("max bottom", 2243f, max.bottom)
        compose.onNodeWithText("Recommended", useUnmergedTree = true).assertIsDisplayed()

        // The default effort is Medium: its tick is the only one.
        assertExists("model_menu_effort_tick_medium")
        assertAbsent("model_menu_effort_tick_high")

        // Pick High: the tick moves, the sheet stays, the stored value changes.
        compose.onNodeWithTag("model_menu_effort_high", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        // autoAdvance is off: let the tick move show on the next frame.
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        assertEquals("high", preferences.effort())
        assertEquals("the effort page must stay open", 1228f, boundsPx("model_menu_sheet").top, 4f)
        assertExists("model_menu_effort_tick_high")
        assertAbsent("model_menu_effort_tick_medium")
        assertEquals("still open: no dismiss", 0, dismissed)
        assertEquals("selection reported", 1, changed)

        // Back returns to the model page (top 961); it does not close the sheet.
        compose.onNodeWithTag("model_menu_back", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(260)
        compose.waitForIdle()
        assertNear("sheet top back on the main page", 961f, boundsPx("model_menu_sheet").top, 4f)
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
    fun moreModelsShowsAllSevenAndPicksOne() {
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
        assertNear("more page top", 961f, boundsPx("model_menu_sheet").top, 4f)
        val first = boundsPx("model_menu_row_gratis_1")
        val last = boundsPx("model_menu_row_nvidia_llama_3.1_nemotron")
        assertNear("first row top", 1182f, first.top)
        assertNear("last row top", 2190f, last.top)
        assertNear("last row bottom", 2352f, last.bottom)
        assertExists("model_menu_row_meta_llama_3.1_8b_instruct")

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
        assertNear("on the effort page", 1228f, boundsPx("model_menu_sheet").top, 4f)

        pressBackOnDialog()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Back on a subpage must not dismiss", 0, dismissed)
        assertNear("Back returned to the model page", 961f, boundsPx("model_menu_sheet").top, 4f)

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
     * The owner's close: the sheet slides fully off screen in 150 ms and the dim fades in the SAME frames.
     * One Animatable fraction (1 -> 0) drives both: sheetTop = screenH - (screenH - restTop) * f and
     * scrimAlpha = 0.6 * f. The dim is still > 0 while the sheet is partly visible, the overlay is
     * removed on the frame the fraction reaches 0, and there is no frame after it with a sheet or a dim.
     */
    @Test
    fun theCloseFadesTheDimAndSlidesTheSheetFromOneProgress() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        var dismissed = 0
        render(preferences, onDismiss = { dismissed++ })
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        val restTop = boundsPx("model_menu_sheet").top
        val restAlpha = scrimAlpha("model_menu_scrim")
        assertNear("resting sheet top", 961f, restTop, 3f)
        assertNear("resting scrim", SHEET_SCRIM_ALPHA, restAlpha, 0.01f)

        compose.onNodeWithTag("model_menu_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val frames = recordCloseFrames("model_menu_sheet", "model_menu_scrim") { dismissed }
        println("MODEL-CLOSE frames=${frames.joinToString { "${it.ms}:${if (it.present) "%.1f/%.3f".format(it.top, it.alpha) else "gone"}#${it.dismissed}" }}")

        // ~80 ms: the sheet has moved down, is still partly on screen, and the dim is > 0 but lighter.
        val at80 = frames.first { it.ms == 80 }
        assertTrue("at ~80 ms the sheet must still be composed", at80.present)
        assertTrue("at ~80 ms the sheet must still be partly visible (top ${at80.top})", at80.top < 2396f)
        assertTrue("at ~80 ms the sheet top must have moved down from $restTop (was ${at80.top})", at80.top > restTop + 20f)
        assertTrue("at ~80 ms the scrim must still be > 0 (was ${at80.alpha})", at80.alpha > 0.05f)
        assertTrue("at ~80 ms the scrim must be lighter than at rest (was ${at80.alpha})", at80.alpha < restAlpha - 0.05f)

        // THE OWNER'S RATIO: the dim and the slide were read from the same progress value.
        val dimProgress = at80.alpha / SHEET_SCRIM_ALPHA
        val slideProgress = (2400f - at80.top) / (2400f - restTop)
        assertEquals(
            "the dim and the sheet must move together at ~80 ms (dim progress $dimProgress, slide progress $slideProgress)",
            slideProgress,
            dimProgress,
            0.03f,
        )

        // Every moving frame: the sheet only goes down and the dim only gets lighter, in the same frames.
        val present = frames.filter { it.present }
        val moving = present.filter { it.top > restTop + 0.5f }
        assertTrue("the close must produce moving frames (got ${moving.size})", moving.size >= 5)
        for (i in 1 until moving.size) {
            assertTrue(
                "the sheet must only move down (${moving[i - 1].ms} -> ${moving[i].ms}: ${moving[i - 1].top} -> ${moving[i].top})",
                moving[i].top > moving[i - 1].top,
            )
            assertTrue(
                "the scrim must strictly decrease in the same frames (${moving[i - 1].ms} -> ${moving[i].ms}: ${moving[i - 1].alpha} -> ${moving[i].alpha})",
                moving[i].alpha < moving[i - 1].alpha,
            )
            assertEquals(
                "dim/slide ratio at ${moving[i].ms} ms",
                (2400f - moving[i].top) / (2400f - restTop),
                moving[i].alpha / SHEET_SCRIM_ALPHA,
                0.03f,
            )
        }

        // The overlay is removed on the exact frame the animation ends, with no leftover sheet.
        val firstGone = frames.first { !it.present }
        assertEquals("onDismiss must fire on the frame the overlay disappears", 1, firstGone.dismissed)
        assertTrue("the overlay must be removed at about 150 ms (gone at ${firstGone.ms} ms)", firstGone.ms in 144..224)
        val lastPresent = present.last()
        assertTrue("the last composed close frame must be at/below the screen bottom (top ${lastPresent.top})", lastPresent.top >= 2398f)
        assertTrue("the scrim must be ~0 on the last composed close frame (alpha ${lastPresent.alpha})", lastPresent.alpha <= 0.02f)
        for (f in frames.filter { it.ms >= firstGone.ms }) {
            assertTrue("no sheet may be drawn after the overlay was removed (${f.ms} ms)", !f.present)
            assertEquals("onDismiss must fire exactly once (${f.ms} ms)", 1, f.dismissed)
        }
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
        assertNear("main page top before the change", 961f, from, 3f)

        compose.onNodeWithTag("model_menu_effort_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val frames = recordPageFrames(
            sheetTag = "model_menu_sheet",
            scrimTag = "model_menu_scrim",
            oldTag = "model_menu_main_page",
            newTag = "model_menu_effort_page",
        )
        val swap = assertSequentialSwap("MODEL-EFFORT", frames)
        assertTopMovesOneWay("MODEL-EFFORT", frames, 961f, 1228f)
        assertDimStaysAtRest("MODEL-EFFORT", frames)
        assertTrue(
            "the sheet must already be gliding by the swap frame (${swap.ms} ms: top ${swap.top})",
            swap.top > 961f + 5f,
        )
        assertNear("the effort page settles at 1228", 1228f, boundsPx("model_menu_sheet").top, 3f)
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
        assertNear("on the effort page", 1228f, boundsPx("model_menu_sheet").top, 4f)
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
        assertTopMovesOneWay("MODEL-BACK", frames, 1228f, 961f)
        assertDimStaysAtRest("MODEL-BACK", frames)
        assertNear("back on the main page top", 961f, boundsPx("model_menu_sheet").top, 3f)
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
        assertTopMovesOneWay("MODEL-MORE", there, 961f, 961f)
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
        assertTopMovesOneWay("MODEL-MORE-BACK", back, 961f, 961f)
        assertDimStaysAtRest("MODEL-MORE-BACK", back)
        assertExists("model_menu_main_page")
        assertAbsent("model_menu_more_page")
        assertEquals("going back must not dismiss", 0, dismissed)
    }
}
