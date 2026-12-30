// ROUND 4 (owner, 2026-12-24): THE ADD-TO-CHAT SHEET - bounds at rest and fully open, the handle, the
// tiles' real callbacks, the blue Web search switch, existing projects, "Coming soon", and the close
// paths (X, outside tap, Back, drag down) which must add nothing.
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.ui.AddToChatMenu
import com.gratis.app.ui.ProjectChoice
import com.gratis.app.ui.SHEET_FILL_ARGB
import com.gratis.app.ui.SHEET_SCRIM_ALPHA
import com.gratis.app.ui.SHEET_SWITCH_OFF_ARGB
import com.gratis.app.ui.SHEET_SWITCH_ON_ARGB
import com.gratis.app.ui.SheetFillColorKey
import com.gratis.app.ui.SheetScrimAlphaKey
import com.gratis.app.ui.SheetSwitchTrackKey
import com.gratis.app.ui.sheetTopAt
import com.gratis.app.ui.sheetProgressAt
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
class AddToChatMenuTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Harness {
        val open = mutableStateOf(true)
        val webEnabled = mutableStateOf(false)
        var projectName = mutableStateOf("None")
        var dismissed = 0
        var fired = ""
        var selectedProject: String? = "SENTINEL"
        val projects = mutableStateOf(listOf(ProjectChoice("p1", "Alpha"), ProjectChoice("p2", "Beta")))
        val created = mutableListOf<String>()
    }

    private fun clearPrefs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_preferences", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun render(h: Harness) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    if (h.open.value) {
                        AddToChatMenu(
                            webSearchEnabled = h.webEnabled.value,
                            onWebSearchChange = { h.webEnabled.value = it },
                            projectName = h.projectName.value,
                            projects = h.projects.value,
                            onSelectProject = { chosen ->
                                h.selectedProject = chosen
                                h.projectName.value = if (chosen == null) "None"
                                else h.projects.value.firstOrNull { it.id == chosen }?.name ?: "None"
                            },
                            onDismiss = {
                                h.open.value = false
                                h.dismissed++
                            },
                            onCreateProject = { name ->
                                h.created.add(name)
                                val id = "p${h.projects.value.size + 1}"
                                h.projects.value = h.projects.value + ProjectChoice(id, name)
                                h.selectedProject = id
                                h.projectName.value = name
                            },
                            onTakePhoto = { h.fired = "camera" },
                            onPickImage = { h.fired = "photos" },
                            onPickFile = { h.fired = "files" },
                            onRecordVideo = { h.fired = "video" },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun reopen(h: Harness) {
        compose.runOnUiThread { h.open.value = true }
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

    /** One frame of the close, recorded with the clock held. */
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

    private fun assertTopStaysAt(what: String, frames: List<PageFrame>, top: Float) {
        for (f in frames) {
            assertNear("$what: top at ${f.ms} ms", top, f.top, 4f)
        }
    }

    /** ROUND 16 ITEM D: the sheet top glides from one page top to the other over ~200 ms, one way. */
    private fun assertTopGlides(what: String, frames: List<PageFrame>, from: Float, to: Float) {
        assertNear("$what: first top", from, frames.first().top, 6f)
        for (i in 1 until frames.size) {
            if (to >= from) {
                assertTrue("$what: top must not move back (${frames[i - 1].ms} -> ${frames[i].ms})", frames[i].top >= frames[i - 1].top - 0.5f)
            } else {
                assertTrue("$what: top must not move back (${frames[i - 1].ms} -> ${frames[i].ms})", frames[i].top <= frames[i - 1].top + 0.5f)
            }
        }
        assertNear("$what: top lands at $to", to, frames.last().top, 4f)
    }

    /** The dim must stay at 60 % on every page (and while the top moves between two resting tops). */
    private fun assertDimStaysAtRest(what: String, frames: List<PageFrame>) {
        for (f in frames) {
            assertNear("$what: dim at ${f.ms} ms", SHEET_SCRIM_ALPHA, f.alpha, 0.04f)
        }
    }

    @Test
    fun theRestingSheetSitsAt1263WithTheOwnersBounds() {
        clearPrefs()
        val h = Harness()
        render(h)

        val sheet = boundsPx("add_menu_sheet")
        assertNear("resting sheet top", 1263f, sheet.top, 4f)
        assertEquals(
            "sheet fill #181818",
            SHEET_FILL_ARGB,
            compose.onNodeWithTag("add_menu_sheet", useUnmergedTree = true).fetchSemanticsNode().config[SheetFillColorKey],
        )
        val scrimAlpha = compose.onNodeWithTag("add_menu_scrim", useUnmergedTree = true)
            .fetchSemanticsNode().config[SheetScrimAlphaKey]
        assertNear("resting scrim alpha", SHEET_SCRIM_ALPHA, scrimAlpha, 0.01f)

        // Handle 99 x 14 px, 15 px below the top, centred.
        val handle = boundsPx("add_menu_handle")
        assertNear("handle width", 99f, handle.width, 2f)
        assertNear("handle height", 14f, handle.height, 2f)
        assertNear("handle centre x", 540f, handle.center.x, 2f)
        assertNear("handle top", 1263f + 15f, handle.top, 3f)

        // Tiles at +209..+495, x 33-357 / 379-702 / 724-1047, 286 tall.
        val camera = boundsPx("add_menu_camera")
        val photos = boundsPx("add_menu_photos")
        val files = boundsPx("add_menu_files")
        assertNear("tiles top", 1263f + 209f, camera.top, 4f)
        assertNear("tile height", 286f, camera.height, 3f)
        assertNear("tile 1 left", 33f, camera.left, 3f)
        assertNear("tile 1 right", 357f, camera.right, 4f)
        assertNear("tile gap 1", 22f, photos.left - camera.right, 3f)
        assertNear("tile gap 2", 22f, files.left - photos.right, 3f)
        assertNear("tile 3 right", 1047f, files.right, 4f)
        compose.onNodeWithText("Camera", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Photos", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Files", useUnmergedTree = true).assertIsDisplayed()

        // Rows at +528 (154), +715 (174), +922 (154), +1082 (154).
        val record = boundsPx("add_menu_record_video")
        val project = boundsPx("add_menu_project_row")
        val web = boundsPx("add_menu_web_row")
        val connectors = boundsPx("add_menu_connectors_row")
        assertNear("record video top", 1263f + 528f, record.top, 4f)
        assertNear("record video height", 154f, record.height, 2f)
        assertNear("add to project top", 1263f + 715f, project.top, 4f)
        assertNear("add to project height", 174f, project.height, 2f)
        assertNear("web search top", 1263f + 922f, web.top, 4f)
        assertNear("web search height", 154f, web.height, 2f)
        assertNear("connectors top", 1263f + 1082f, connectors.top, 4f)
        assertNear("rows left", 33f, record.left, 3f)
        assertNear("rows right", 1047f, record.right, 4f)

        compose.onNodeWithText("Record video", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Add to project", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("add_menu_project_value", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Web search", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Connectors", useUnmergedTree = true).assertIsDisplayed()
        // Web search OFF at rest: the switch is grey, not blue.
        val off = compose.onNodeWithTag("add_menu_web_switch", useUnmergedTree = true)
            .fetchSemanticsNode().config[SheetSwitchTrackKey]
        assertEquals("web search off track", SHEET_SWITCH_OFF_ARGB, off)
    }

    @Test
    fun dragUpRevealsTheFullLayoutAt126() {
        clearPrefs()
        val h = Harness()
        render(h)
        compose.onNodeWithTag("add_menu_sheet", useUnmergedTree = true).performTouchInput {
            swipe(start = Offset(centerX, 700f), end = Offset(centerX, 20f), durationMillis = 300)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        val sheet = boundsPx("add_menu_sheet")
        assertNear("full open top", 126f, sheet.top, 4f)
        val camera = boundsPx("add_menu_camera")
        val record = boundsPx("add_menu_record_video")
        val project = boundsPx("add_menu_project_row")
        val web = boundsPx("add_menu_web_row")
        val connectors = boundsPx("add_menu_connectors_row")
        assertNear("tiles top at full", 126f + 209f, camera.top, 4f)
        assertNear("tiles bottom at full", 126f + 495f, camera.bottom, 4f)
        assertNear("record top at full", 126f + 528f, record.top, 4f)
        assertNear("record bottom at full", 126f + 682f, record.bottom, 4f)
        assertNear("project top at full", 126f + 715f, project.top, 4f)
        assertNear("project bottom at full", 126f + 889f, project.bottom, 4f)
        assertNear("web top at full", 126f + 922f, web.top, 4f)
        assertNear("web bottom at full", 126f + 1076f, web.bottom, 4f)
        assertNear("connectors top at full", 126f + 1082f, connectors.top, 4f)
        assertNear("connectors bottom at full", 126f + 1236f, connectors.bottom, 4f)
    }

    @Test
    fun theOpenSlideFollowsTheOwnersFiveFrames() {
        // ROUND 21 ITEM 4 (owner, 2026-12-30): ALL sheets use one ease-out table — 10, 40, 75, 87, 95,
        // 99, 100 % at 33 ms steps over 198 ms — of the 2400 -> 1263 travel (1137 px).
        assertNear("10 % top of the add sheet", 2286.3f, sheetTopAt(2400f, 1263f, 0.10f), 0.2f)
        assertNear("40 % top", 1945.2f, sheetTopAt(2400f, 1263f, 0.40f), 0.2f)
        assertNear("75 % top", 1547.25f, sheetTopAt(2400f, 1263f, 0.75f), 0.2f)
        assertNear("87 % top", 1410.81f, sheetTopAt(2400f, 1263f, 0.87f), 0.2f)
        assertNear("95 % top", 1319.85f, sheetTopAt(2400f, 1263f, 0.95f), 0.2f)
        assertNear("99 % top", 1274.37f, sheetTopAt(2400f, 1263f, 0.99f), 0.2f)
        assertNear("100 % top of the add sheet", 1263f, sheetTopAt(2400f, 1263f, 1f), 0.2f)

        val h = Harness()
        compose.mainClock.autoAdvance = false
        render(h)
        compose.waitForIdle()
        val first = boundsPx("add_menu_sheet").top
        assertNear("first frame is at 10 % of the travel", 2286.3f, first, 6f)
        assertNear(
            "scrim at the first frame",
            0.6f * 0.10f,
            compose.onNodeWithTag("add_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey],
            0.02f,
        )
        val tops = mutableListOf(first)
        val scrims = mutableListOf(
            compose.onNodeWithTag("add_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey]
        )
        // 18 frames (288 ms) covers the 198 ms open plus the one-frame warm-up before the clock starts.
        repeat(18) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            tops += boundsPx("add_menu_sheet").top
            scrims += compose.onNodeWithTag("add_menu_scrim", useUnmergedTree = true)
                .fetchSemanticsNode().config[SheetScrimAlphaKey]
        }
        println("ADD-OPEN tops=$tops scrims=$scrims")
        for (i in 1 until tops.size) {
            assertTrue("the sheet must only move up (frame $i: ${tops[i - 1]} -> ${tops[i]})", tops[i] <= tops[i - 1] + 0.5f)
            assertTrue("the scrim must only darken (frame $i)", scrims[i] >= scrims[i - 1] - 0.002f)
        }
        assertNear("the sheet settles at 1263", 1263f, tops.last(), 3f)
        assertNear("the scrim settles at 60 %", 0.6f, scrims.last(), 0.01f)
        for ((progress, nominalMs) in listOf(0.40f to 33, 0.75f to 66, 0.87f to 99, 0.95f to 132, 0.99f to 165, 1f to 198)) {
            val target = 2400f - 1137f * progress
            val idx = tops.indexOfFirst { it <= target + 2f }
            assertTrue("open stop $progress must be reached", idx >= 0)
            assertTrue("open stop $progress must be reached near $nominalMs ms (first at ${idx * 16} ms)", idx * 16 <= nominalMs + 55)
        }
    }

    @Test
    fun eachTileFiresItsRealPickerAndCancelAddsNothing() {
        clearPrefs()
        val h = Harness()
        render(h)

        compose.onNodeWithTag("add_menu_camera", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("camera", h.fired)
        assertEquals("the sheet closes before the picker opens", 1, h.dismissed)
        assertAbsent("add_menu_sheet")

        reopen(h)
        compose.onNodeWithTag("add_menu_photos", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("photos", h.fired)
        assertEquals(2, h.dismissed)

        reopen(h)
        compose.onNodeWithTag("add_menu_files", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("files", h.fired)
        assertEquals(3, h.dismissed)

        reopen(h)
        compose.onNodeWithTag("add_menu_record_video", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("video", h.fired)
        assertEquals(4, h.dismissed)
    }

    @Test
    fun webSearchIsABlueSwitchAndOnlyCallsBackOnOff() {
        clearPrefs()
        val h = Harness()
        render(h)
        assertTrue("off to start", !h.webEnabled.value)
        compose.onNodeWithTag("add_menu_web_switch", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertTrue("turning it on reports true", h.webEnabled.value)
        val on = compose.onNodeWithTag("add_menu_web_switch", useUnmergedTree = true)
            .fetchSemanticsNode().config[SheetSwitchTrackKey]
        assertEquals("web search ON is the blue track", SHEET_SWITCH_ON_ARGB, on)
        assertEquals("the sheet stays open", 0, h.dismissed)

        compose.onNodeWithTag("add_menu_web_switch", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertTrue("turning it off reports false", !h.webEnabled.value)
        val off = compose.onNodeWithTag("add_menu_web_switch", useUnmergedTree = true)
            .fetchSemanticsNode().config[SheetSwitchTrackKey]
        assertEquals("web search OFF is grey", SHEET_SWITCH_OFF_ARGB, off)
        assertEquals("nothing was added by the switch", "", h.fired)
    }

    @Test
    fun theProjectPageIsTheTallSheetAt132WithSearchNewProjectAndGroupedRows() {
        // ROUND 16 ITEM D (owner, 2026-12-28): sheet top y=132, handle, X, title "Add to project",
        // search field x32..1047 y340..460, grouped 157 px rows: blue "+ New project" + saved projects
        // with a box icon; picking one shows it on the "Add to project" row; search filters.
        clearPrefs()
        val h = Harness()
        render(h)
        compose.onNodeWithTag("add_menu_project_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        assertExists("add_menu_project_page")
        assertNear("project page top y=132", 132f, boundsPx("add_menu_sheet").top, 4f)
        assertExists("add_menu_project_handle")
        assertExists("add_menu_project_title")
        // the left control is the X (the same tag the page always had)
        assertExists("add_menu_back")
        assertNear("title centre y", 132f + 105f, boundsPx("add_menu_project_title").center.y, 3f)

        val search = boundsPx("add_project_search_box")
        assertNear("search left", 32f, search.left, 2f)
        assertNear("search right", 1047f, search.right, 2f)
        assertNear("search top", 340f, search.top, 2f)
        assertNear("search height", 120f, search.height, 2f)
        compose.onNodeWithText("Search projects", useUnmergedTree = true).assertIsDisplayed()

        // grouped rows 157 px, 6 px apart: "+ New project" then Alpha, Beta (the "None" row is gone).
        assertAbsent("add_menu_project_none")
        val add = boundsPx("add_menu_project_add")
        val alpha = boundsPx("add_menu_project_p1")
        val beta = boundsPx("add_menu_project_p2")
        assertNear("first row top", 493f, add.top, 4f)
        assertNear("row height", 157f, add.height, 2f)
        assertNear("row left", 33f, add.left, 2f)
        assertNear("row right", 1047f, add.right, 2f)
        assertNear("gap", 6f, alpha.top - add.bottom, 2f)
        assertNear("Alpha top", 493f + 157f + 6f, alpha.top, 4f)
        assertNear("Beta top", 493f + 2f * (157f + 6f), beta.top, 4f)
        compose.onNodeWithText("+ New project", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Alpha", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Beta", useUnmergedTree = true).assertIsDisplayed()

        // Search filters the saved projects.
        compose.onNodeWithTag("add_project_search", useUnmergedTree = true).performTextReplacement("alp")
        compose.waitForIdle()
        assertExists("add_menu_project_p1")
        assertAbsent("add_menu_project_p2")
        assertExists("add_menu_project_add")

        // "+ New project" asks a name and saves it.
        compose.onNodeWithTag("add_menu_project_add", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertExists("add_project_name_card")
        compose.onNodeWithTag("add_project_name_field", useUnmergedTree = true).performTextInput("Gamma")
        compose.waitForIdle()
        compose.onNodeWithTag("add_project_name_save", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertAbsent("add_project_name_card")
        assertEquals("the new project was saved", listOf("Gamma"), h.created)
        assertExists("add_menu_main_page")
        assertEquals("Gamma", h.projectName.value)

        // Pick Alpha: it shows on the "Add to project" row back on the main page.
        compose.onNodeWithTag("add_menu_project_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertExists("add_menu_project_page")
        compose.onNodeWithTag("add_menu_project_p1", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("the chosen project's id is reported", "p1", h.selectedProject)
        assertExists("add_menu_main_page")
        assertEquals("Alpha", h.projectName.value)
        compose.onNodeWithText("Alpha", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun connectorsShowsComingSoonAndKeepsTheSheetOpen() {
        clearPrefs()
        val h = Harness()
        render(h)
        compose.onNodeWithTag("add_menu_connectors_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertExists("add_menu_connectors_soon")
        compose.onNodeWithText("Coming soon", useUnmergedTree = true).assertIsDisplayed()
        assertEquals("no picker fired", "", h.fired)
        assertEquals("the sheet stays open", 0, h.dismissed)
    }

    @Test
    fun xOutsideTapAndBackCloseAndAddNothing() {
        clearPrefs()
        val h = Harness()
        render(h)

        // X
        compose.onNodeWithTag("add_menu_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("X closes", 1, h.dismissed)
        assertEquals("X adds nothing", "", h.fired)
        assertAbsent("add_menu_sheet")

        // Outside tap (above the resting sheet top 1263)
        reopen(h)
        compose.onNodeWithTag("add_menu_scrim", useUnmergedTree = true).performTouchInput {
            click(Offset(540f, 500f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("outside tap closes", 2, h.dismissed)
        assertEquals("outside tap adds nothing", "", h.fired)

        // Back
        reopen(h)
        pressBackOnDialog()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Back closes", 3, h.dismissed)
        assertEquals("Back adds nothing", "", h.fired)
    }

    @Test
    fun backOnTheProjectPageReturnsToTheMainPageFirst() {
        clearPrefs()
        val h = Harness()
        render(h)
        compose.onNodeWithTag("add_menu_project_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertExists("add_menu_project_page")

        pressBackOnDialog()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("Back on the project page must not dismiss", 0, h.dismissed)
        assertExists("add_menu_main_page")
    }

    @Test
    fun draggingDownClosesAndAddsNothing() {
        clearPrefs()
        val h = Harness()
        render(h)
        // Start in the empty gap between the handle/title and the tiles (local y 180 = global 1443).
        compose.onNodeWithTag("add_menu_sheet", useUnmergedTree = true).performTouchInput {
            swipe(start = Offset(centerX, 180f), end = Offset(centerX, 420f), durationMillis = 250)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("a downward drag closes", 1, h.dismissed)
        assertEquals("a drag adds nothing", "", h.fired)
        assertAbsent("add_menu_sheet")
    }

    // ---- ROUND 5 ITEM 7: ONE CLOSE PROGRESS, SEQUENTIAL PAGE SWAP ---------------------------------

    /**
     * ROUND 18 ITEM 1 (owner, 2026-12-28): X and Back close the add sheet: 27, 82, 97, 100 % of the way
     * down at 33 ms steps (132 ms); the dim is GONE by the second step (66 ms); the sheet only moves down
     * and nothing is left on the page after onDismiss fires. Closing must not fire a picker.
     */
    @Test
    fun theCloseFollowsTheOwnersCurveAndTheDimIsGoneByTheSecondStep() {
        clearPrefs()
        val h = Harness()
        render(h)
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        val restTop = boundsPx("add_menu_sheet").top
        val restAlpha = scrimAlpha("add_menu_scrim")
        assertNear("resting sheet top", 1263f, restTop, 4f)
        assertNear("resting scrim", SHEET_SCRIM_ALPHA, restAlpha, 0.01f)

        compose.onNodeWithTag("add_menu_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val frames = recordCloseFrames("add_menu_sheet", "add_menu_scrim") { h.dismissed }
        println("ADD-CLOSE frames=${frames.joinToString { "${it.ms}:${if (it.present) "%.1f/%.3f".format(it.top, it.alpha) else "gone"}#${it.dismissed}" }}")

        fun downAt(ms: Int): Float {
            val f = frames.first { it.ms == ms }
            return (f.top - restTop) / (2400f - restTop)
        }
        // The click's effect lands on the first 16 ms frame: the 33 ms steps show at 48, 80, 112, 144.
        val d48 = downAt(48)
        assertTrue("at ~48 ms (step 1) the sheet is about 27 % of the way down (was ${"%.3f".format(d48)})", d48 in 0.10f..0.45f)
        val d80 = downAt(80)
        assertTrue("at ~80 ms (step 2) the sheet is about 82 % down (was ${"%.3f".format(d80)})", d80 in 0.62f..0.96f)
        val d112 = downAt(112)
        assertTrue("at ~112 ms (step 3) the sheet is about 97 % down (was ${"%.3f".format(d112)})", d112 >= 0.88f)
        val d144 = downAt(144)
        assertTrue("by ~144 ms (step 4) the sheet is at the bottom (down ${"%.3f".format(d144)})", d144 >= 0.985f)

        // The dim is still visible at the first step and ZERO from the second step on.
        val a48 = frames.first { it.ms == 48 }.alpha
        assertTrue("at ~48 ms (step 1) the dim is still visible (was $a48)", a48 > 0.15f)
        for (f in frames.filter { it.present && it.ms in 96..159 }) {
            assertTrue("the dim must be gone by the second step (${f.ms} ms: alpha ${f.alpha})", f.alpha <= 0.01f)
        }
        // The sheet only moves down.
        val present = frames.filter { it.present && it.dismissed == 0 }
        for (i in 1 until present.size) {
            assertTrue(
                "the sheet must only move down (${present[i - 1].ms} -> ${present[i].ms}: ${present[i - 1].top} -> ${present[i].top})",
                present[i].top >= present[i - 1].top - 0.5f,
            )
        }
        val firstGone = frames.first { !it.present }
        assertEquals("onDismiss must fire on the frame the overlay disappears", 1, firstGone.dismissed)
        assertTrue("the overlay must be removed at about 132 ms (gone at ${firstGone.ms} ms)", firstGone.ms in 128..200)
        val lastPresent = frames.last { it.present }
        assertTrue("the last composed close frame must be at the screen bottom (top ${lastPresent.top})", lastPresent.top >= 2396f)
        for (f in frames.filter { it.ms >= firstGone.ms }) {
            assertTrue("no sheet may be drawn after the overlay was removed (${f.ms} ms)", !f.present)
            assertEquals("onDismiss must fire exactly once (${f.ms} ms)", 1, f.dismissed)
        }
        assertEquals("closing the sheet must not fire a picker", "", h.fired)
    }

    /**
     * The project chooser page: old page fades out over 70 ms, then the project page fades in; both are
     * never composed at once. The sheet top stays at 1263 (both pages rest there) and the dim stays at
     * 60 %. Back does the same in the other direction.
     */
    @Test
    fun theProjectPageSwapsSequentiallyAndReturnsTheSameWay() {
        clearPrefs()
        val h = Harness()
        render(h)
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        assertNear("main page top", 1263f, boundsPx("add_menu_sheet").top, 4f)

        compose.onNodeWithTag("add_menu_project_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val there = recordPageFrames(
            sheetTag = "add_menu_sheet",
            scrimTag = "add_menu_scrim",
            oldTag = "add_menu_main_page",
            newTag = "add_menu_project_page",
        )
        assertSequentialSwap("ADD-PROJECT", there)
        // ROUND 16 ITEM D: the project page is a TALL sheet (top 132), so the previous sheet glides up.
        assertTopGlides("ADD-PROJECT", there, 1263f, 132f)
        assertDimStaysAtRest("ADD-PROJECT", there)
        assertExists("add_menu_project_page")
        assertAbsent("add_menu_main_page")
        assertExists("add_menu_project_title")
        assertExists("add_menu_back")
        assertAbsent("add_menu_close")

        // Back: the same sequential swap in the other direction.
        compose.onNodeWithTag("add_menu_back", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val back = recordPageFrames(
            sheetTag = "add_menu_sheet",
            scrimTag = "add_menu_scrim",
            oldTag = "add_menu_project_page",
            newTag = "add_menu_main_page",
        )
        assertSequentialSwap("ADD-PROJECT-BACK", back)
        assertTopGlides("ADD-PROJECT-BACK", back, 132f, 1263f)
        assertDimStaysAtRest("ADD-PROJECT-BACK", back)
        assertExists("add_menu_main_page")
        assertAbsent("add_menu_project_page")
        assertExists("add_menu_close")
        assertAbsent("add_menu_back")
        assertEquals("page changes must not dismiss", 0, h.dismissed)
        assertEquals("page changes must not fire a picker", "", h.fired)
    }
}
