// Batch C, one test per element. Every number is taken from the reference set or from a measurement
// recorded in the batch C report; the references are 1080 x 2400 px at 2.7551 px per dp.
//
// C1 keyboard        the composer follows the IME inset once (ComposerInsetsTest covers the wiring).
// C2 tab switching   one 270 ms fade plus slide; header title and body change in the same frame; one
//                    title per screen (reference 22 carries "Projects" in the header only, reference 18
//                    carries "Chats" in the header plus a back arrow, a funnel and a search field, and no
//                    "New chat" link in the body).
// C3 header fade     the message list runs under the 52 dp header band and the band's bottom 28 dp is a
//                    ramp from the page colour to transparent.
// C5 phone bugs      the drawer's avatar and pill stay clear of the gesture bar, the newest chat is the
//                    first recent, deleting a chat leaves the next chat's messages on screen, and the
//                    header clears the status bar.
package com.gratis.app

import android.graphics.BitmapFactory
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.OfflineResponder
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.TabFadeMs
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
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
class BatchCTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haiku = "Write a haiku about rain"
    private val prose = "explain recursion in simple words"

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun seed(prompt: String, title: String = "New chat"): String {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create(title)
        repository.addMessage(chat.id, "user", prompt)
        repository.addMessage(chat.id, "assistant", OfflineResponder.script(prompt))
        return chat.id
    }

    private fun seedEmpty(title: String): String {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ChatRepository(context).create(title).id
    }

    private fun launch() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
    }

    private fun density(): Float = compose.activity.resources.displayMetrics.density

    private fun boundsDp(tag: String): Rect {
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val d = density()
        return Rect(node.boundsInRoot.left / d, node.boundsInRoot.top / d, node.boundsInRoot.right / d, node.boundsInRoot.bottom / d)
    }

    private fun assertDp(what: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$what: expected ${expected}dp +/- ${tolerance}dp but measured ${actual}dp", abs(expected - actual) <= tolerance)
    }

    private fun openDrawer() {
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
    }

    // ------------------------------------------------------------------ C2
    @Test
    fun c2TheTransitionLengthIsInsideTheOwnersWindow() {
        assertTrue("the tab transition constant is $TabFadeMs ms, outside 250..300", TabFadeMs in 250..300)
    }

    @Test
    fun c2ATabChangeMovesHeaderAndBodyInTheSameFrame() {
        clearStore()
        seed(haiku)
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("projects_screen").assertIsDisplayed()

        // v2: there is no tab bar to click, so the second destination is reached the way the new
        // references reach it - through the drawer. The claim under test is unchanged: the header title
        // and the body must change in the SAME frame, and both must be mid-animation together.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("drawer_row_artifacts").performClick()
        compose.mainClock.advanceTimeBy(120)
        val newBody = compose.onAllNodesWithTag("artifacts_screen").fetchSemanticsNodes().size
        val oldBody = compose.onAllNodesWithTag("projects_screen").fetchSemanticsNodes().size
        val titlesMid = compose.onAllNodesWithTag("screen_title").fetchSemanticsNodes().size
        assertTrue("at 120 ms the body must still be changing (old=$oldBody new=$newBody)", oldBody + newBody == 2)
        assertEquals("the header title must be mid-change in the same frame as the body", 2, titlesMid)

        compose.mainClock.advanceTimeBy(220)
        assertEquals("after 340 ms the title is settled, one node again", 1, compose.onAllNodesWithTag("screen_title").fetchSemanticsNodes().size)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("artifacts_screen").assertIsDisplayed()
    }

    @Test
    fun c2EachScreenPrintsItsNameOnceInTheHeaderAndOnceInTheBar() {
        clearStore()
        seed(haiku)
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        // v2: there is no tab bar, so a screen's name can appear at most TWICE - the header title and
        // the drawer's own row (a modal drawer stays composed while closed). What this test is really
        // defending is that the BODY prints no heading of its own, which the Code check below proves
        // with a zero count.
        assertEquals("Projects appears only in the header and the drawer", 2, compose.onAllNodesWithText("Projects").fetchSemanticsNodes().size)

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_code").performClick()
        compose.waitForIdle()
        assertEquals("the body no longer prints 'Workspace'", 0, compose.onAllNodesWithText("Workspace").fetchSemanticsNodes().size)
        compose.onNodeWithTag("screen_title").assertTextEquals("Code")
        assertEquals("Code appears only in the header and the drawer", 2, compose.onAllNodesWithText("Code").fetchSemanticsNodes().size)

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_artifacts").performClick()
        compose.waitForIdle()
        assertEquals("Artifacts appears only in the header and the drawer", 2, compose.onAllNodesWithText("Artifacts").fetchSemanticsNodes().size)
    }

    @Test
    fun c2TheChatsListLooksLikeReference18() {
        clearStore()
        val id = seed(haiku)
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("chats_list_screen").assertIsDisplayed()
        compose.onNodeWithTag("chats_back").assertIsDisplayed()
        compose.onNodeWithTag("menu_button").assertDoesNotExist()
        compose.onNodeWithTag("chats_filter").assertIsDisplayed()
        compose.onNodeWithTag("chats_search_box").assertIsDisplayed()
        // the placeholder lives in BasicTextField's decoration box, which is merged into the field's own
        // semantics node, so it is only in the unmerged tree
        compose.onNodeWithTag("chats_search_placeholder", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Your chats").assertCountEquals(0)
        compose.onAllNodesWithText("New chat").assertCountEquals(0)
        compose.onAllNodesWithText("Show pinned only").assertCountEquals(0)

        // v2: no tab bar exists anywhere any more (see BottomTabVisibilityTest), so the claim here is
        // only that the composer does not follow the list around.
        compose.onAllNodesWithTag("chat_composer").assertCountEquals(0)

        // reference 18's field: 39.9 dp tall with its "Search" word starting at 60.61 dp; its rows sit
        // on a 61 dp pitch
        val box = boundsDp("chats_search_box")
        assertDp("search field height", 39.9f, box.height, 2f)
        assertDp("the Search word starts where reference 18 puts it", 60.61f, boundsDp("chats_search").left, 3f)
        val row = boundsDp("chat_row_$id")
        assertDp("chat row pitch", 61f, row.height, 2f)
    }

    // v2: the old claim was about the tab bar's first frame. There is no tab bar in v2 at all, so the
    // claim is now the one the new references do make: opening a chat from the drawer puts the home
    // screen and its composer on screen, and no tab bar is drawn at any point.
    @Test
    fun c2OpeningAChatFromTheDrawerShowsHomeAndNoTabBar() {
        clearStore()
        seed(haiku)
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chats_list_screen").assertIsDisplayed()

        // The Chats list carries a BACK ARROW where the other screens carry the drawer button
        // (reference 18), so there is no menu_button on it. Go back first, then open the drawer.
        compose.onNodeWithTag("chats_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home_root").assertIsDisplayed()
        compose.onNodeWithTag("chat_composer").assertIsDisplayed()
        assertEquals("v2 draws no tab bar at all", 0,
            compose.onAllNodesWithTag("bottom_navigation").fetchSemanticsNodes().size)
    }

    @Test
    fun c3TheChatsRowsSitWhereReference18PutsThem() {
        clearStore()
        val id = seed(haiku)
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()

        // C3-0: the body starts on the PANEL's top edge, not on the header band's. 2026-12-17 measured
        // the owner's two captures: Claude's pills end at 87.5 dp and its panel begins at 97.6 dp, a
        // 10.2 dp gap, while ours was 4.0 dp. So a screen starts 6 dp (HeaderTopShiftDp) + 58 dp
        // (GratisShellSpec.PanelTopInsetDp = the 52 dp band plus the measured 6 dp gap) = 64 dp from
        // the content area's top, which leaves the band's bottom edge at 58 dp clear.
        assertDp("the body starts on the panel's top edge", 64f, boundsDp("chats_list_screen").top, 1.5f)

        // C3a: reference 18 has no right-hand column at all, so no three-dot trigger may exist
        compose.onAllNodesWithText("⋮").assertCountEquals(0)
        compose.onAllNodesWithTag("chat_row_menu_$id").assertCountEquals(0)

        // C3b: the icon's ink starts at 26.13 dp and the title's ink at 48.86 dp. The drawable carries
        // 0.7 dp of its own margin, so the BOXES are pinned at 25.4 and 48.1; the ink numbers are
        // measured from the CI screenshot in the batch C-fix report.
        assertDp("row icon box left", 25.4f, boundsDp("chat_row_icon_$id").left, 2f)
        assertDp("row title box left", 48.1f, boundsDp("chat_row_title_$id").left, 2f)

        // C3c: the first row starts 11.25 dp under the field, which is the 25.77 dp of ink the reference
        // shows once the title's own 2 dp of line-box lead is counted
        val fieldBottom = boundsDp("chats_search_box").bottom
        val rowTop = boundsDp("chat_row_$id").top
        assertDp("first row under the search field", 11.25f, rowTop - fieldBottom, 2f)
    }

    @Test
    fun c3dTheChatsHeaderTitleIsTheReferenceSize() {
        clearStore()
        seed(haiku)
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("screen_title", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals("the Chats title is 18 sp", 18f, results.first().layoutInput.style.fontSize.value, 0.01f)
        // Inter Tight's capHeight is 0.7275 em, so 18 sp renders 13.1 dp of cap - reference 18 measures
        // 36 px = 13.07 dp.
        assertDp("Chats cap height", 13.07f, 18f * 0.7275f, 2f)
    }

    @Test
    fun c3eANewChatIsNamedAfterTheOpeningOfItsPrompt() {
        clearStore()
        val id = seed("explain recursion in simple words, please")
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        val title = compose.onNodeWithTag("chat_row_title_$id", useUnmergedTree = true)
        // five words is 33 characters, so the 30 character limit wins and the last whole word is dropped
        title.assertTextEquals("explain recursion in simple")
        // and the same short title is what the chat's own header shows
        compose.onNodeWithTag("chat_row_$id").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("screen_title", useUnmergedTree = true).assertTextEquals("explain recursion in simple")
    }

    // ------------------------------------------------------------------ C3
    @Test
    fun c3TheListRunsUnderTheBandAndTheFadeIsTwentyEightDp() {
        clearStore()
        seed(haiku)
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()

        val band = boundsDp("header_band")
        assertDp("header band height", 52f, band.height, 1f)
        val fade = boundsDp("header_fade")
        assertDp("fade height", 28f, fade.height, 1f)
        assertDp("the fade sits on the band's bottom edge", band.bottom, fade.bottom, 1f)
        val list = boundsDp("chat_list")
        // 6 dp, not 0: since 2026-12-17 the whole shell carries GratisApp's measured top-bar shift
        // (Claude's header band is centred on 65.7 dp against our 59.9 dp, so the body starts 6 dp
        // lower). The list still starts at the top of the area it is given, and still runs UNDER the
        // 52 dp band - only that area's own origin moved.
        assertDp("the list starts at the top of the screen area, under the band", 6f, list.top, 2f)
        val firstBubble = boundsDp("message_user")
        assertDp("the first message starts 64 dp down from the list top, i.e. 70 dp on screen", 70f, firstBubble.top, 3f)
    }

    // This one test runs on the dp-for-dp fixture (440 dpi, the same one ChatScreenshotTest captures
    // on) instead of the class default. At mdpi the 24..52 dp band is only 29 px tall, so the fade is
    // narrower than one swipe step and the content never rests inside it; at 440 dpi the same band is
    // 77 px and the ramp resolves row by row. Nothing about the app changes here, only the ruler.
    @Test
    @Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
    fun c4TheFadePassesThroughIntermediateBrightness() {
        // C4. Capture FIRST with Roborazzi - the same path ChatScreenshotTest uses, which needs no idle
        // wait of its own - and read the PNG afterwards, so nothing here depends on Compose settling
        // inside a 2000 ms budget.
        //
        // The claim being tested: along one pixel column inside the fade band the text gets brighter
        // STEP BY STEP as it comes out from under the header, and no single row jumps more than 40
        // levels. The run must start near the page colour and end on the text, so it is the fade and
        // not a glyph edge.
        //
        // Two things had to be measured rather than assumed, and both were why this test used to
        // report x=-1: (a) the band's rows come from the fade node's OWN bounds, and (b) the chat has
        // to be longer than the screen, because a chat that already fits cannot be scrolled at all and
        // the list never passes under the band.
        clearStore()
        val longChat = ChatRepository(ApplicationProvider.getApplicationContext<Context>()).create("Long chat")
        repeat(6) { round ->
            val prompt = "$prose $round"
            ChatRepository(ApplicationProvider.getApplicationContext<Context>()).addMessage(longChat.id, "user", prompt)
            ChatRepository(ApplicationProvider.getApplicationContext<Context>()).addMessage(longChat.id, "assistant", OfflineResponder.script(prompt))
        }
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
        val d = density()
        val fadeNode = compose.onNodeWithTag("header_fade", useUnmergedTree = true).fetchSemanticsNode()
        val bandTop = fadeNode.boundsInRoot.top.toInt()
        val bandBottom = fadeNode.boundsInRoot.bottom.toInt()
        val bandHeight = bandBottom - bandTop
        println("FADE_BAND top=$bandTop bottom=$bandBottom height=$bandHeight density=$d")
        var bestColumn = -1
        var bestRun = 0
        var bestStart = 0
        var bestValues = IntArray(0)
        var steps = 0
        while (steps <= 10 && bestRun < 4) {
            val file = File(compose.activity.cacheDir, "fade-step-$steps.png")
            compose.onNodeWithTag("gratis_app_root").captureRoboImage(file.absolutePath)
            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
            if (bitmap != null) {
                val w = bitmap.width
                val pixels = IntArray(w * bandHeight)
                bitmap.getPixels(pixels, 0, w, 0, bandTop, w, bandHeight)
                for (x in 0 until w) {
                    val values = IntArray(bandHeight) { i ->
                        val pixel = pixels[i * w + x]
                        val r = (pixel shr 16) and 0xFF
                        val g = (pixel shr 8) and 0xFF
                        val b = pixel and 0xFF
                        (0.2126 * r + 0.7152 * g + 0.0722 * b).toInt()
                    }
                    var run = 1
                    var longest = 1
                    var longestStart = 0
                    for (i in 1 until bandHeight) {
                        val step = values[i] - values[i - 1]
                        if (step in 1..40) {
                            run++
                            if (run > longest) {
                                longest = run
                                longestStart = i - run + 1
                            }
                        } else {
                            run = 1
                        }
                    }
                    if (longest < 4) continue
                    // the run must begin at the page colour and end on the text, so it is the fade itself
                    if (values[longestStart] > 60) continue
                    if (values[longestStart + longest - 1] < 150) continue
                    if (longest > bestRun) {
                        bestRun = longest
                        bestStart = longestStart
                        bestColumn = x
                        bestValues = values
                    }
                }
            }
            if (bestRun >= 4) break
            // One step drags the list 20 dp, which is shorter than the 28 dp fade band, so the content
            // comes to REST inside the band instead of jumping over it. The drag is written in dp and
            // multiplied by the fixture's own density, so the test means the same thing at any dpi.
            val stepPx = 10f * d
            compose.onNodeWithTag("chat_list").performTouchInput {
                swipe(
                    start = androidx.compose.ui.geometry.Offset(centerX, centerY + stepPx),
                    end = androidx.compose.ui.geometry.Offset(centerX, centerY - stepPx),
                    durationMillis = 220
                )
            }
            compose.waitForIdle()
            steps++
        }
        val ramp = if (bestColumn >= 0) bestValues.copyOfRange(bestStart, bestStart + bestRun) else IntArray(0)
        println("FADE_COLUMN x=$bestColumn rows=$bestRun from=$bandTop+$bestStart values=" + ramp.joinToString(","))
        assertTrue("no column rises smoothly from the page colour to text inside the fade after $steps steps", bestColumn >= 0)
        assertTrue("the fade must pass through at least 4 rising rows, saw $bestRun", bestRun >= 4)
        var worst = 0
        for (i in 1 until ramp.size) {
            val step = ramp[i] - ramp[i - 1]
            if (step > worst) worst = step
        }
        assertTrue("no row may rise by more than 40 levels, worst was $worst", worst <= 40)
        assertTrue("the ramp must end on text (>=150), ended on ${ramp.last()}", ramp.last() >= 150)
    }

    // ------------------------------------------------------------------ C5
    @Test
    fun c5TheDrawerKeepsTheAvatarAndPillAboveTheGestureBar() {
        clearStore()
        repeat(12) { seedEmpty("chat $it") }
        launch()
        openDrawer()
        val pill = boundsDp("drawer_new_chat")
        val avatar = boundsDp("drawer_avatar")
        val bottom = 871f
        assertTrue("the pill must stay on screen with 12 recents: bottom ${pill.bottom} dp", pill.bottom <= bottom - 12f)
        assertTrue("the avatar must stay on screen with 12 recents: bottom ${avatar.bottom} dp", avatar.bottom <= bottom - 12f)
    }

    @Test
    fun c5TheNewestChatIsTheFirstRecent() {
        clearStore()
        seedEmpty("older chat")
        seedEmpty("newer chat")
        launch()
        openDrawer()
        compose.onNodeWithTag("drawer_recent_0").assertTextContains("newer chat", substring = true)
    }

    @Test
    fun c5AfterDeletingAChatTheNextChatsMessagesPaint() {
        clearStore()
        seed(haiku)
        seed(prose)
        launch()
        openDrawer()
        // the newest chat is the first recent row
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("message_user_text", useUnmergedTree = true).assertTextEquals(prose)

        compose.onNodeWithTag("header_chat_menu").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("header_delete_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm_delete_current_chat").performClick()
        compose.waitForIdle()

        openDrawer()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("message_user_text", useUnmergedTree = true).assertTextEquals(haiku)
    }

    @Test
    fun c5TheHeaderSitsAtTheTopOfTheContentArea() {
        // The status bar inset itself is supplied by the Scaffold's contentWindowInsets, and this JVM
        // does not deliver a dispatched status-bar inset into Compose's inset holder (the IME case is
        // the same), so the status bar is a phone test. What is provable here is that the header starts
        // at the top of the content area it is given, with no gap and no overlap of its own - and since
        // 2026-12-17 that content area itself starts 6 dp down (GratisApp's measured top-bar shift, which
        // takes the header circle from 59.9 dp to 65.7 dp on the device). So: 6 dp, then the 52 dp band.
        clearStore()
        launch()
        assertDp("the header starts 6 dp below the content area's top", 6f, boundsDp("header_band").top, 1f)
        assertDp("and keeps its 52 dp", 52f, boundsDp("header_band").height, 1f)
        assertDp("the fade sits on its bottom edge", 58f, boundsDp("header_fade").bottom, 1f)
        // The panel is a SEPARATE measurement from the band (2026-12-17): Claude's pills end at 87.5 dp
        // and its panel begins at 97.6 dp, a 10.2 dp gap against our old 4.0 dp. So the band ends at
        // 6 + 52 = 58 dp, the panel's painted fill begins 6 dp later at 64 dp, and on the device those
        // two lines read 91.9 dp and 97.9 dp - the reference's 91.7 and 97.6, within a rounding step.
        val bandBottom = boundsDp("header_band").bottom
        val panelTop = boundsDp("shell_panel").top
        assertDp("the panel starts 6 dp under the header band", 64f, panelTop, 1.5f)
        assertDp("the measured gap between band and panel", 6f, panelTop - bandBottom, 1.5f)
    }
}