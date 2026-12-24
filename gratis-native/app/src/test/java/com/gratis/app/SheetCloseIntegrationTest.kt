// ROUND 5 ITEM 7 (owner, 2026-12-24): THE BOTTOM BAR AFTER A SHEET CLOSES.
//
// The owner saw a leftover sheet over the page and a half-drawn bottom bar / stray line after closing the
// add sheet. This is the end-to-end check on the REAL ChatScreen (the same pattern as
// GreetingFollowsBoxUiTest): open the add sheet with the composer's + (attach_file), close it with the X,
// and then assert that the overlay left NOTHING behind - no sheet, no scrim - and that the empty chat is
// exactly what it was: the bottom dock is back, the composer card rests at its 2013 px top, and the dock
// starts where the card ends (2168 px).
//
// A Robolectric test cannot prove the absence of a stale *window* frame (that is the platform Dialog
// window animation the host now clears); it can prove that our own overlay, the dock and the composer are
// all back in the right place in the semantics/layout tree, which is what the user's "returns cleanly"
// means here.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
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
class SheetCloseIntegrationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun boundsPx(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun hasTag(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun assertExists(tag: String) {
        assertTrue(
            "expected a node tagged $tag",
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
    }

    private fun assertAbsent(tag: String) {
        assertTrue(
            "expected no node tagged $tag, found ${compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size}",
            compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
    }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 3f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    @Test
    fun closingTheAddSheetLeavesNothingBehindAndTheDockReturns() {
        clearStore()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repository,
                        onChatCreated = {},
                        onChanged = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        // Let any first-frame layout settle before reading the baseline.
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // ---- BEFORE: the empty chat has its dock and the composer rests at 2013 px -------------------
        assertExists("chat_bottom_dock")
        assertExists("composer_pill")
        assertExists("attach_file")
        val restTop = boundsPx("composer_pill").top
        assertNear("the composer card rests at the owner's 2013 px", 2013f, restTop, 4f)
        assertNear("the dock starts where the resting card ends (2168 px)", 2168f, boundsPx("chat_bottom_dock").top, 4f)
        assertNear("the resting dock is 232 px tall", 232f, boundsPx("chat_bottom_dock").height, 3f)

        // ---- OPEN: tap the composer's + (attach_file) -> the add sheet is shown ----------------------
        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(320)
        compose.waitForIdle()
        assertExists("add_menu_sheet")
        assertExists("add_menu_scrim")
        assertExists("add_menu_close")
        // Opening a sheet does not move the page behind it.
        assertNear("the composer card stays at its rest top behind the sheet", 2013f, boundsPx("composer_pill").top, 4f)

        // ---- CLOSE: tap the X, wait past the 150 ms close, and check the page is exactly back --------
        compose.onNodeWithTag("add_menu_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()

        // The overlay left nothing behind.
        assertAbsent("add_menu_sheet")
        assertAbsent("add_menu_scrim")
        assertAbsent("add_menu_close")
        // The dock and the composer are back exactly where they were.
        assertTrue("the bottom dock must be back after the sheet closes", hasTag("chat_bottom_dock"))
        compose.onNodeWithTag("chat_bottom_dock", useUnmergedTree = true).assertIsDisplayed()
        assertNear("the composer card is back at its rest top", 2013f, boundsPx("composer_pill").top, 4f)
        assertNear("the dock top is back at 2168", 2168f, boundsPx("chat_bottom_dock").top, 4f)
        assertNear("the dock keeps its 232 px height", 232f, boundsPx("chat_bottom_dock").height, 3f)
        // The dock and the composer are still one connected surface: the card's bottom IS the dock's top.
        assertNear(
            "the card bottom and the dock top must still meet",
            boundsPx("chat_bottom_dock").top,
            boundsPx("composer_pill").bottom,
            2f,
        )
    }
}
