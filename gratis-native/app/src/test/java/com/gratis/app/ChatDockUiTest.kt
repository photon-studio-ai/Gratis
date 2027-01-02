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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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

// A file-scope counter: every capture gets a unique file name, so no two tests (or two calls) can ever
// read each other's bitmap.
private var dockShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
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
    // ==============================================================================================
    // ROUND 2 ITEM 3 (owner, 2026-12-23): THE FOUR ICONS ARE DRAWN BY US - two overlapping filled chat
    // bubbles; an open box with two short lines stacked above; a rounded square with < > inside; two
    // overlapping slightly tilted cards - AND the bar shows ONLY on the empty new chat, never in a chat
    // with messages. The gesture area is #181818 (the page colour; MainActivity hands the navigation
    // bar GratisPalette.navigationBarColour, checked in the pure test at the end).
    // ==============================================================================================
    private fun ink(bmp: Bitmap, x: Int, y: Int): Boolean = red(bmp, x, y) >= 90

    /** Runs of ink pixels in one row, as [first, last] pairs. */
    private fun rowRuns(bmp: Bitmap, y: Int): List<IntArray> {
        val runs = mutableListOf<IntArray>()
        var start = -1
        for (x in 0 until bmp.width) {
            val on = ink(bmp, x, y)
            if (on && start < 0) start = x
            if (!on && start >= 0) { runs.add(intArrayOf(start, x - 1)); start = -1 }
        }
        if (start >= 0) runs.add(intArrayOf(start, bmp.width - 1))
        return runs
    }

    private fun iconBounds(bmp: Bitmap): IntArray {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if (ink(bmp, x, y)) {
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > b) b = y
        }
        return intArrayOf(l, t, r, b)
    }

    private fun inkCount(bmp: Bitmap): Int {
        var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if (ink(bmp, x, y)) n++
        return n
    }

    @Test
    fun r2TheChatsIconIsTwoOverlappingFilledChatBubbles() {
        launch()
        val bmp = capture("dock_icon_chats")
        assertEquals("the icon box is the owner's 57 px", 57, bmp.width)
        assertEquals("the icon box is the owner's 57 px", 57, bmp.height)
        val b = iconBounds(bmp)
        val w = b[2] - b[0] + 1
        val h = b[3] - b[1] + 1
        assertTrue("the chats icon ink must be about 57 px, was $w x $h", w in 50..57 && h in 50..57)
        // FILLED, not an outline: two solid bubbles cover most of their ink box.
        val filled = inkCount(bmp).toFloat() / (w * h).toFloat()
        assertTrue("the two bubbles must be filled (coverage $filled)", filled >= 0.45f)
        // TWO bubbles: at least three rows cross a big bubble, a visible gap (the cut), and the small one.
        var rowsWithGap = 0
        for (y in b[1]..b[3]) {
            val runs = rowRuns(bmp, y)
            for (i in 1 until runs.size) {
                val gap = runs[i][0] - runs[i - 1][1] - 1
                if (gap >= 3) { rowsWithGap++; break }
            }
        }
        assertTrue("two overlapping bubbles with a gap between them: only $rowsWithGap rows show a gap", rowsWithGap >= 6)
    }

    @Test
    fun r2TheProjectsIconIsAnOpenBoxWithTwoShortLinesAbove() {
        launch()
        val bmp = capture("dock_icon_projects")
        assertEquals(57, bmp.width)
        val b = iconBounds(bmp)
        val w = b[2] - b[0] + 1
        val h = b[3] - b[1] + 1
        assertTrue("the projects icon ink must be about 57 px, was $w x $h", w in 46..57 && h in 46..57)

        // The two stacked lines: rows in the TOP third whose ink is ONE short run. Collect them by row
        // and split into clusters; the top line is the shorter one (about 26 px), the second longer (~40).
        val clusters = mutableListOf<MutableList<IntArray>>() // each cluster: [y, width]
        for (y in b[1]..(b[1] + h * 34 / 100)) {
            val runs = rowRuns(bmp, y)
            if (runs.size == 1) {
                val width = runs[0][1] - runs[0][0] + 1
                if (width in 15..48) {
                    val last = clusters.lastOrNull()
                    if (last != null && y - last.last()[0] <= 1) last.add(intArrayOf(y, width))
                    else clusters.add(mutableListOf(intArrayOf(y, width)))
                }
            }
        }
        assertTrue("the two short lines stacked above the box must be two separate bars, found ${clusters.size} clusters", clusters.size >= 2)
        val topWidth = clusters[0].maxOf { it[1] }
        val secondWidth = clusters[1].maxOf { it[1] }
        assertTrue("the top line is the shorter one: $topWidth px", topWidth in 20..32)
        assertTrue("the second line is the longer one: $secondWidth px", secondWidth in 34..46)
        assertTrue("there must be a gap between the two lines", clusters[1].first()[0] - clusters[0].last()[0] >= 2)

        // The box: rows in the LOWER half with TWO ink runs (the two walls) and the rim/bottom with one
        // wide run. Both must exist: a closed tapered tray, open at the top in the drawing sense.
        // ROUND 23 PART 5 (owner, 2026-01-02): "Projects: rounded bottom corners, about 7 px radius."
        // The rim line is still one wide run (48 px); the base line now curves in at both ends, so the
        // scan starts at 30 % of the ink (the rim sits there) and asks for a run of 32 px or more.
        var wallRows = 0
        var wideSingleRows = 0
        for (y in (b[1] + h * 30 / 100)..b[3]) {
            val runs = rowRuns(bmp, y)
            if (runs.size == 2 && runs[0][1] - runs[0][0] + 1 <= 8 && runs[1][1] - runs[1][0] + 1 <= 8) wallRows++
            if (runs.size == 1 && runs[0][1] - runs[0][0] + 1 >= 32) wideSingleRows++
        }
        assertTrue("the box must have two side walls ($wallRows rows with two thin runs)", wallRows >= 6)
        assertTrue("the box must have a wide rim or base line ($wideSingleRows rows)", wideSingleRows >= 2)
    }

    @Test
    fun r2TheCodeIconIsARoundedSquareWithChevronsInside() {
        launch()
        val bmp = capture("dock_icon_code")
        assertEquals(57, bmp.width)
        val b = iconBounds(bmp)
        val w = b[2] - b[0] + 1
        val h = b[3] - b[1] + 1
        assertTrue("the code icon ink must be about 57 px, was $w x $h", w in 46..57 && h in 46..57)

        // The square is an OUTLINE: its centre is empty, and the middle row holds four runs: left wall,
        // left chevron, right chevron, right wall.
        val midY = (b[1] + b[3]) / 2
        val midX = (b[0] + b[2]) / 2
        assertTrue("the square's centre must be empty (an outline, not a filled block)", !ink(bmp, midX, midY))
        val runs = rowRuns(bmp, midY)
        assertEquals("the middle row must cross the wall, the two chevrons and the wall: $runs", 4, runs.size)
        assertTrue("left wall is thin", runs[0][1] - runs[0][0] + 1 <= 8)
        assertTrue("right wall is thin", runs[3][1] - runs[3][0] + 1 <= 8)
        // Rounded corners: the top edge is narrower than the full ink width (the corners curve in).
        val topWidth = rowRuns(bmp, b[1]).sumOf { it[1] - it[0] + 1 }
        assertTrue(
            "the square's corners must be rounded: its top row is $topWidth px wide against the full " +
                "$w px",
            topWidth <= (w * 85) / 100
        )
    }

    @Test
    fun r2TheArtifactsIconIsTwoOverlappingSlightlyTiltedCards() {
        launch()
        val bmp = capture("dock_icon_artifacts")
        assertEquals(57, bmp.width)
        val b = iconBounds(bmp)
        val w = b[2] - b[0] + 1
        val h = b[3] - b[1] + 1
        assertTrue("the artifacts icon ink must be about 57 px, was $w x $h", w in 48..57 && h in 48..57)
        // Outlines, not filled: the ink covers only part of the box (two 4 px card outlines).
        val coverage = inkCount(bmp).toFloat() / (w * h).toFloat()
        assertTrue("the two cards must be outlines (coverage $coverage)", coverage in 0.12f..0.5f)

        // TILTED: the top-most ink belongs to the card on the RIGHT (its tilted top edge is up there),
        // and the bottom-most ink belongs to the card on the LEFT (the front card hangs down-left).
        fun rowCentre(y: Int): Float {
            val runs = rowRuns(bmp, y)
            var l = Int.MAX_VALUE
            var r = -1
            for (run in runs) { if (run[0] < l) l = run[0]; if (run[1] > r) r = run[1] }
            return (l + r) / 2f
        }
        val centreX = (b[0] + b[2]) / 2f
        val topCentre = rowCentre(b[1])
        val bottomCentre = rowCentre(b[3])
        assertTrue(
            "the top-most ink must be on the right of the icon (tilted back card), was x $topCentre " +
                "against the centre $centreX",
            topCentre > centreX + 1f
        )
        assertTrue(
            "the bottom-most ink must be on the left (tilted front card), was x $bottomCentre against " +
                "the centre $centreX",
            bottomCentre < centreX - 1f
        )
        // TWO cards overlap: at least one row crosses two separate outlines.
        var twoRunRows = 0
        for (y in b[1]..b[3]) if (rowRuns(bmp, y).size >= 2) twoRunRows++
        assertTrue("two overlapping cards must give rows with two separate ink runs ($twoRunRows rows)", twoRunRows >= 4)
    }

    @Test
    fun r2TheDockShowsOnlyOnAnEmptyNewChatNeverInAChatWithMessages() {
        launch()
        compose.onNodeWithTag("chat_bottom_dock").assertIsDisplayed()

        // Send the first message: a chat with messages at once - the bar is gone, before the reply even starts.
        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_bottom_dock", useUnmergedTree = true).assertDoesNotExist()

        // Wait for the reply to start (the header swaps then): still no bar in a chat with messages.
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (compose.onAllNodesWithTag("header_new_chat", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            ) break
            Thread.sleep(40)
        }
        compose.onNodeWithTag("chat_bottom_dock", useUnmergedTree = true).assertDoesNotExist()

        // A brand-new empty chat brings the bar back.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_new_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_bottom_dock").assertIsDisplayed()
    }

    @Test
    fun r2WithoutTheBarTheShortBoxRestsAt2310AndTheGestureColourIs181818() {
        // The page gap rule: with the bar (empty chat) 232 px from the bottom; without it (any chat with
        // messages) the old 46 px gap above the gesture bar, i.e. the reference's small box at 2157..2310.
        assertEquals("no bar: the gap is the plain 46 px", 46f, composerPageBottomGapPx(0, 44, dockShown = false), 0.001f)
        assertEquals(
            "no bar, keyboard down: small box bottom = 2400 - 46 - 44 = 2310 px (the reference's 2310)",
            2310f, 2400f - composerPageBottomGapPx(0, 44, dockShown = false) - 44f, 0.001f
        )
        assertEquals(
            "with the bar: the box still rests on 2168 px",
            2168f, 2400f - composerPageBottomGapPx(0, 44, dockShown = true) - 44f, 0.001f
        )
        assertEquals(
            "no bar, keyboard open at the owner's 832 px: the box keeps its open place 1477 px",
            1477f, 2400f - composerPageBottomGapPx(832, 45, dockShown = false) - 832f - 45f, 0.001f
        )
        // The gesture area's colour is the page colour #181818 (dark theme), not #0A0A0A.
        assertEquals(
            "the dark theme's gesture area is #181818 (PanelDark)",
            androidx.compose.ui.graphics.Color(0xFF181818),
            com.gratis.app.ui.theme.GratisPalette.navigationBarColour(true)
        )
        assertEquals(
            "the light theme keeps its page colour",
            com.gratis.app.ui.theme.GratisPalette.PageLight,
            com.gratis.app.ui.theme.GratisPalette.navigationBarColour(false)
        )

        // Layout: in this window there is no gesture bar, so after a message the small box rests at
        // 2400 - 46 = 2354 px (on the phone 2310 with its 44 px gesture bar).
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        val card = boundsDp("composer_pill")
        assertEquals(
            "without the bar the small box rests 46 px above the window bottom",
            2354f, card.bottom * pxPerDp, 2f
        )
        assertEquals("and it is the small 155 px box", 155f, card.height * pxPerDp, 2f)
    }

}
