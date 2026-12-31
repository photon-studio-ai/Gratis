// ROUND 22 ITEM C (owner, 2026-12-31): ADD-TO-CHAT SHEET — rows keep their background, a drag that
// starts on a tile never leaves the tile pressed/faded and never clicks it.
//
// THE BUG: dragging the sheet from the Camera tile (or the Record video row) left the row in its
// pressed look (faded grey plate, shrunk content, stuck press highlight) and could fire its click.
//
// THE FIX: the sheet publishes a shared drag state; a row drops its press feedback while the sheet is
// dragged and for the rest of that gesture, and its click is ignored for a gesture that became a drag.
// A plain tap still presses, sweeps and clicks.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.ui.AddToChatMenu
import com.gratis.app.ui.ProjectChoice
import com.gratis.app.ui.SheetRowAlphaKey
import com.gratis.app.ui.SheetRowSweepKey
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
class SheetRowDragRound22Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Harness {
        val open = mutableStateOf(true)
        var fired = ""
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
                            webSearchEnabled = false,
                            onWebSearchChange = {},
                            projectName = "None",
                            projects = listOf(ProjectChoice("p1", "Alpha")),
                            onSelectProject = {},
                            onDismiss = { h.open.value = false },
                            onCreateProject = {},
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

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun alpha(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SheetRowAlphaKey]

    private fun sweep(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SheetRowSweepKey]()

    private fun dragDownAndCheck(tag: String, fired: String) {
        val h = Harness()
        clearPrefs()
        render(h)
        val restTop = bounds("add_menu_sheet").top
        assertEquals("the sheet rests at y=1263", 1263f, restTop, 4f)
        assertEquals("no press fade at rest", 1f, alpha(tag), 0.01f)
        assertEquals("no press sweep at rest", 0f, sweep(tag), 0.01f)

        // Press on the tile and drag the sheet down by 240 px, holding the finger.
        compose.onNodeWithTag(tag, useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(0f, 120f))
            moveBy(Offset(0f, 120f))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertTrue(
            "the sheet must follow the drag (top ${bounds("add_menu_sheet").top} vs rest $restTop)",
            bounds("add_menu_sheet").top > restTop + 150f,
        )
        assertEquals("dragging from a tile must not leave it faded (alpha)", 1f, alpha(tag), 0.01f)
        assertEquals("dragging from a tile must not leave its press sweep on", 0f, sweep(tag), 0.01f)

        // Release: a short drag springs back; the tile is normal and nothing was clicked.
        compose.onNodeWithTag(tag, useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals("a drag starting on a tile must not click it", "", h.fired)
        assertEquals("after spring-back the tile is not faded", 1f, alpha(tag), 0.01f)
        assertEquals("after spring-back no sweep is left on", 0f, sweep(tag), 0.01f)
        assertEquals("the sheet springs back to y=1263", 1263f, bounds("add_menu_sheet").top, 4f)
    }

    @Test
    fun draggingFromTheCameraTileDoesNotLeaveItPressedOrClickIt() {
        dragDownAndCheck("add_menu_camera", "camera")
    }

    @Test
    fun draggingFromTheRecordVideoRowDoesNotLeaveItPressedOrClickIt() {
        dragDownAndCheck("add_menu_record_video", "video")
    }

    @Test
    fun aPlainTapStillPressesAndClicksTheTile() {
        val h = Harness()
        clearPrefs()
        render(h)
        compose.onNodeWithTag("add_menu_camera", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("a tap still fires the tile's click", "camera", h.fired)
    }
}
