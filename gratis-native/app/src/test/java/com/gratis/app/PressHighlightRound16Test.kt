// ROUND 16 "Also" (owner, 2026-12-28): rows in ALL sheets get the same left-to-right press highlight.
// Pressing a row in the model sheet and in the Add to chat sheet runs ONE highlight band from the row's
// left edge to its right edge (~240 ms), then it fades away in ~120 ms.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.NativePreferences
import com.gratis.app.ui.AddToChatMenu
import com.gratis.app.ui.ModelMenuSheet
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
class PressHighlightRound16Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun sweep(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[SheetRowSweepKey]()

    private fun clearPrefs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_preferences", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun pressingAModelRowSweepsTheHighlightLeftToRight() {
        clearPrefs()
        val preferences = NativePreferences(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ModelMenuSheet(preferences = preferences, onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        val row = "model_menu_row_gratis_1"
        assertEquals("no highlight at rest", 0f, sweep(row), 0.001f)

        compose.onNodeWithTag(row, useUnmergedTree = true).performTouchInput { down(center) }
        compose.waitForIdle()
        // Watch the sweep frame by frame (16 ms steps) until the 240 ms sweep has finished.
        val samples = mutableListOf(0f)
        repeat(28) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            samples.add(sweep(row))
        }
        println("PRESS model sweep samples=$samples")
        assertTrue("the highlight must start sweeping (samples $samples)", samples.any { it > 0.05f })
        val mid = samples.first { it > 0.05f && it < 0.95f }
        assertTrue("a mid-sweep value exists ($mid)", mid > 0.05f && mid < 0.95f)
        for (i in 1 until samples.size) {
            assertTrue("the sweep only grows while held (${samples[i - 1]} -> ${samples[i]})", samples[i] >= samples[i - 1] - 0.01f)
        }
        assertEquals("the highlight has swept the whole row", 1f, samples.last(), 0.01f)
        compose.onNodeWithTag(row, useUnmergedTree = true).performTouchInput { cancel() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        assertEquals("the highlight fades away after release", 0f, sweep(row), 0.01f)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun pressingAnAddToChatRowSweepsTheSameHighlight() {
        clearPrefs()
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    AddToChatMenu(
                        webSearchEnabled = false,
                        onWebSearchChange = {},
                        projectName = "None",
                        projects = emptyList(),
                        onSelectProject = {},
                        onDismiss = {},
                        onTakePhoto = {},
                        onPickImage = {},
                        onPickFile = {},
                        onRecordVideo = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        val tile = "add_menu_camera"
        assertEquals("no highlight at rest", 0f, sweep(tile), 0.001f)
        compose.onNodeWithTag(tile, useUnmergedTree = true).performTouchInput { down(center) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        val at80 = sweep(tile)
        assertTrue("the tile's highlight is sweeping at ~80 ms (was $at80)", at80 > 0.05f && at80 < 0.999f)
        compose.mainClock.advanceTimeBy(240)
        compose.waitForIdle()
        assertEquals("the tile's highlight has swept the whole row", 1f, sweep(tile), 0.01f)
        compose.onNodeWithTag(tile, useUnmergedTree = true).performTouchInput { cancel() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        assertEquals("the tile's highlight fades away after release", 0f, sweep(tile), 0.01f)
        compose.mainClock.autoAdvance = true
    }
}
