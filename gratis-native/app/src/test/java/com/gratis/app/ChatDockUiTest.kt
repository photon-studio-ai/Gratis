// E — THE BOTTOM BAR (owner's order, 2026-12-23).
//
// Owner's numbers on the 1080x2400 screen: keyboard closed, the box outline from y=2014 to 2168 (was
// 2155 to 2309); below it four icons about 57 px, centres x=216, 432, 648, 864, y=2279: Chats, Projects,
// Code, Artifacts; Chats selected: pill x 125-307, y 2218-2339, fill #292929, icon #EEEEEE; others
// #808080; each opens what the same side-menu row opens; hidden while the keyboard is open, moving
// smoothly with it; the gesture area is #181818 while the bar shows; box size and the open position are
// unchanged.
//
// A JVM test has no keyboard, so the harness IS the keyboard-closed phone (the owner's screen is
// 393x873 dp at 440 dpi = 1080x2400 px, and the window's top is the screen's top with no status bar in
// Robolectric): the box bottom here is 2400 - 232 = 2168 px, the owner's y. The keyboard-open behaviour
// is asserted on the pure rule the app calls (`composerPageBottomGapPx`, `composerDockLiftPx`).
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.COMPOSER_RESTING_LIFT_PX
import com.gratis.app.ui.DockSpec
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.composerDockLiftPx
import com.gratis.app.ui.composerPageBottomGapPx
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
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
// A file-scope counter: every capture gets a unique file name, so no two tests (or two calls) can ever
// read each other's bitmap.
private var dockShot = 0

class ChatDockUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun launch() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    private fun capture(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "dock-${tag}-${dockShot++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun red(bmp: Bitmap, x: Int, y: Int): Int = (bmp.getPixel(x, y) shr 16) and 0xFF

    @Test
    fun eTheRestingBoxSitsAtTheOwnersPixelsAboveTheDock() {
        launch()
        val card = boundsDp("composer_pill")
        // The outline's bottom edge is 2168 px; the outer height is still 155 px, so its top edge is
        // 2013 px (rows 2014..2168 are the 155 painted rows the owner read off his recording).
        assertEquals("closed box bottom px = owner's 2168", 2168f, card.bottom * pxPerDp, 1.5f)
        assertEquals("closed box top px = owner's 2014", 2013.5f, card.top * pxPerDp, 1.5f)
        assertEquals("the box size did not change (155 px)", 155f, card.height * pxPerDp, 2f)

        val dock = boundsDp("chat_bottom_dock")
        assertEquals("the dock's top is the resting box's bottom", card.bottom, dock.top, 0.5f)
        assertEquals("dock height px (2400 - 2168)", 232f, dock.height * pxPerDp, 1f)
        assertEquals("the dock reaches the screen's bottom edge", 2400f, dock.bottom * pxPerDp, 1f)
        assertEquals("the resting lift is the owner's 232 px", 232f, COMPOSER_RESTING_LIFT_PX, 0.001f)
    }

    @Test
    fun eTheFourIconsSitAtTheOwnersCentresAndAreAboutFiftySevenPixels() {
        launch()
        val expected = listOf("chats" to 216f, "projects" to 432f, "code" to 648f, "artifacts" to 864f)
        for ((key, cx) in expected) {
            val icon = boundsDp("dock_icon_$key")
            assertEquals("$key icon centre x px", cx, (icon.left + icon.right) / 2f * pxPerDp, 2f)
            assertEquals("$key icon centre y px = owner's 2279", 2279f, (icon.top + icon.bottom) / 2f * pxPerDp, 2f)
            assertEquals("$key icon box", DockSpec.IconBoxDp * pxPerDp, icon.width * pxPerDp, 1f)
        }
        // "About 57 px" is the ICON's ink, measured on the real bitmap: bright pixels over the dock's
        // page (#181818) or the pill (#292929), both far below the icon inks (#EEEEEE / #808080).
        val bmp = capture("dock_icon_chats")
        var l = Int.MAX_VALUE
        var t = Int.MAX_VALUE
        var r = -1
        var b = -1
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                if (red(bmp, x, y) >= 90) {
                    if (x < l) l = x
                    if (y < t) t = y
                    if (x > r) r = x
                    if (y > b) b = y
                }
            }
        }
        val w = r - l + 1
        val h = b - t + 1
        assertTrue("the chats icon ink must be about 57 px, was $w x $h", w in 50..62 && h in 50..62)
    }

    @Test
    fun eChatsIsSelectedWithItsPillAtTheOwnersPixelsAndColours() {
        launch()
        val pill = boundsDp("dock_pill_chats")
        assertEquals("pill left px = owner's 125", 125f, pill.left * pxPerDp, 1.5f)
        assertEquals("pill right px = owner's 307", 307f, pill.right * pxPerDp, 1.5f)
        assertEquals("pill top px = owner's 2218", 2218f, pill.top * pxPerDp, 1.5f)
        assertEquals("pill bottom px = owner's 2339", 2339f, pill.bottom * pxPerDp, 1.5f)
        assertEquals("pill width px", 182f, pill.width * pxPerDp, 1.5f)
        assertEquals("pill height px", 121f, pill.height * pxPerDp, 1.5f)
        // The pill's fill is #292929 (41): sample the pill's own bitmap at its left side, clear of the icon.
        val pillBmp = capture("dock_pill_chats")
        val fill = red(pillBmp, 8, pillBmp.height / 2)
        assertTrue("the pill fill must be #292929, sampled $fill", fill in 38..44)
        // Chats' icon is #EEEEEE (238), the others #808080 (128).
        val selectedInk = maxRed(capture("dock_icon_chats"))
        val otherInk = maxRed(capture("dock_icon_projects"))
        assertTrue("the selected Chats icon must be #EEEEEE, brightest $selectedInk", selectedInk >= 220)
        assertTrue("the other icons must be #808080, brightest $otherInk", otherInk in 110..145)
        // Only Chats has the pill.
        listOf("projects", "code", "artifacts").forEach {
            compose.onNodeWithTag("dock_pill_$it", useUnmergedTree = true).assertDoesNotExist()
        }
    }

    private fun maxRed(bmp: Bitmap): Int {
        var m = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val v = red(bmp, x, y)
            if (v > m) m = v
        }
        return m
    }

    @Test
    fun eTheGestureAreaIsThePages181818WhileTheBarShows() {
        launch()
        // The dock's own bitmap covers y 2168..2400, the whole bottom strip including the gesture area.
        val dockBmp = capture("chat_bottom_dock")
        assertEquals("dock capture height px", 232, dockBmp.height)
        val bottomStrip = red(dockBmp, 10, dockBmp.height - 6)
        assertTrue("the gesture area must be #181818 while the bar shows, sampled $bottomStrip", bottomStrip in 22..27)
    }

    // ---- each icon opens what the same side-menu row opens ---------------------------------------
    @Test
    fun eDockChatsOpensTheChatsList() {
        launch()
        compose.onNodeWithTag("dock_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chats_list_screen").assertIsDisplayed()
        // The dock belongs to the chat screen only; on the list screen it is gone.
        compose.onNodeWithTag("chat_bottom_dock", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun eDockProjectsOpensProjects() {
        launch()
        compose.onNodeWithTag("dock_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("projects_screen").assertIsDisplayed()
    }

    @Test
    fun eDockCodeOpensCode() {
        launch()
        compose.onNodeWithTag("dock_code").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("workspace_screen").assertIsDisplayed()
    }

    @Test
    fun eDockArtifactsOpensArtifacts() {
        launch()
        compose.onNodeWithTag("dock_artifacts").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("artifacts_screen").assertIsDisplayed()
    }

    // ---- hidden while the keyboard is open, moving smoothly with it ------------------------------
    @Test
    fun eTheDockSlidesDownWithTheKeyboardAndTheBoxNeverJumps() {
        // Closed: the dock is at rest (no lift) and the box rests on 2168 px.
        assertEquals("no keyboard: no dock lift", 0f, composerDockLiftPx(0, 45), 0.001f)
        assertEquals(
            "closed card bottom px with the owner's 45 px gesture bar",
            2168f, 2400f - composerPageBottomGapPx(0, 45) - 45f, 0.001f
        )
        // Open at the owner's 832 px keyboard: the dock is lifted 787 px, so its top is 2168 + 787 =
        // 2955 px - past the 2400 px screen, i.e. wholly off-screen, hidden.
        assertEquals("the dock slides by keyboard minus gesture bar", 787f, composerDockLiftPx(832, 45), 0.001f)
        val dockTopAtOpen = 2168f + composerDockLiftPx(832, 45)
        assertTrue("the dock's top at open keyboard ($dockTopAtOpen px) must be past the screen", dockTopAtOpen > 2400f)
        assertTrue("the dock's whole 232 px height must be off-screen", dockTopAtOpen - 232f > 2400f - 1f)
        // The open card's position is unchanged: 2400 - 46 - 832 - 45 = 1477 px (measured in the recording).
        assertEquals(
            "the keyboard-open box position must not change",
            1477f, 2400f - composerPageBottomGapPx(832, 45) - 832f - 45f, 0.001f
        )
        // Smoothly: the box bottom follows min(2168, 2309 - ime) for every keyboard height, and the gap
        // itself changes continuously, so the first keyboard frame cannot jump the box.
        var prevGap = -1f
        for (ime in 0..832) {
            val gap = composerPageBottomGapPx(ime, 45)
            if (prevGap >= 0f) {
                assertTrue(
                    "the page gap must be continuous at ime=$ime px: $prevGap -> $gap",
                    kotlin.math.abs(gap - prevGap) <= 1.001f
                )
            }
            prevGap = gap
            val cardBottom = 2400f - gap - ime - 45f
            assertEquals(
                "card bottom at ime=$ime px",
                minOf(2168f, 2309f - ime), cardBottom, 0.001f
            )
        }
    }
}
