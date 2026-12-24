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
        val projects = listOf(ProjectChoice("p1", "Alpha"), ProjectChoice("p2", "Beta"))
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
                            projects = h.projects,
                            onSelectProject = { chosen ->
                                h.selectedProject = chosen
                                h.projectName.value = if (chosen == null) "None"
                                else h.projects.firstOrNull { it.id == chosen }?.name ?: "None"
                            },
                            onDismiss = {
                                h.open.value = false
                                h.dismissed++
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
        // The owner's table, tested exactly: 78, 88, 96, 98, 100 % at 0/33/66/99/132 ms of the
        // 2400 -> 1263 travel (1137 px).
        assertNear("78 % top of the add sheet", 1513.1f, sheetTopAt(2400f, 1263f, 0.78f), 0.2f)
        assertNear("100 % top of the add sheet", 1263f, sheetTopAt(2400f, 1263f, 1f), 0.2f)

        val h = Harness()
        compose.mainClock.autoAdvance = false
        render(h)
        compose.waitForIdle()
        val first = boundsPx("add_menu_sheet").top
        assertNear("first frame is at 78 % of the travel", 1513.1f, first, 6f)
        assertNear(
            "scrim at the first frame",
            0.6f * 0.78f,
            compose.onNodeWithTag("add_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey],
            0.02f,
        )
        val tops = mutableListOf(first)
        val scrims = mutableListOf(
            compose.onNodeWithTag("add_menu_scrim", useUnmergedTree = true).fetchSemanticsNode().config[SheetScrimAlphaKey]
        )
        repeat(14) {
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
        for ((progress, nominalMs) in listOf(0.88f to 33, 0.96f to 66, 0.98f to 99, 1f to 132)) {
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
    fun theProjectChooserListsExistingProjectsAndReturns() {
        clearPrefs()
        val h = Harness()
        render(h)
        compose.onNodeWithTag("add_menu_project_row", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        assertExists("add_menu_project_page")
        assertNear("project page top", 1263f, boundsPx("add_menu_sheet").top, 4f)
        val none = boundsPx("add_menu_project_none")
        val alpha = boundsPx("add_menu_project_p1")
        val beta = boundsPx("add_menu_project_p2")
        assertNear("None row top", 1263f + 221f, none.top, 4f)
        assertNear("row height", 154f, none.height, 2f)
        assertNear("gap", 6f, alpha.top - none.bottom, 2f)
        assertNear("Alpha top", 1263f + 221f + 160f, alpha.top, 4f)
        assertNear("Beta top", 1263f + 221f + 320f, beta.top, 4f)
        compose.onNodeWithText("Alpha", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Beta", useUnmergedTree = true).assertIsDisplayed()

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
}
