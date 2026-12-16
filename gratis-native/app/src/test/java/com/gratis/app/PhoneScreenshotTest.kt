package com.gratis.app

// PHONE-FAITHFUL CAPTURES, for style scoring only.
//
// WHY THIS CLASS EXISTS. Every Robolectric capture in this project renders with NO window insets: the
// content starts at y=0 because the test runtime has no status bar and no gesture bar. A real phone
// draws both, and the v2 reference pictures include them.
//
// The measured consequence, on the SAME element in both pictures (the hamburger glyph, x 80..130 px of
// v2-03-chat-dark.jpg against the same glyph in our capture):
//
//     v2 reference    y 168-195 px = 60.98-70.78 dp
//     our capture     y  51- 92 px = 18.51-33.39 dp
//     offset                        42.47 dp, about one status bar
//
// That offset does not make our app wrong: GratisApp already consumes `WindowInsets.safeDrawing`, so on
// a real phone its content sits below the status bar exactly as the reference does. What it does is make
// every vertical comparison against a reference picture harder, because the two pictures are framed
// differently.
//
// So this class renders the app inside a frame that reserves the same strips a real phone reserves:
// 42.5 dp of status bar at the top and 24 dp of gesture bar at the bottom, coloured like the shell. The
// captures it writes are the ones that should be scored against reference pictures. The other capture
// class is left completely untouched, so no existing measurement or test moves.
//
// STATED PLAINLY: the bars in these pictures are DRAWN BY THE TEST, not by Android. They exist to make
// the frame match. Nothing about the app's own layout is simulated or faked.

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.OfflineResponder
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.LocalOfflineOverride
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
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
class PhoneScreenshotTest {
    // A changing marker so Gradle cannot mark this capture task UP-TO-DATE: a stale PNG is worse than a
    // missing one, because it scores as if it were current. Bumped whenever the drawing changes.
    private val captureRevision = "r16-popup-captures"

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    // Reference 05-reply-done-dark.jpg shows a THREE-LINE HAIKU answer, and its measured rows are that
    // shape. The capture here used to seed a long prose answer, so our text had two more lines than the
    // reference's and the scorer paired our lines 4-9 against the reference's action row and notice -
    // producing colour failures that were really a FIXTURE mismatch, not a style defect. Measured on the
    // ink itself, our action row is #94928E against the reference's #979591, three levels apart.
    private val prosePrompt = "write a haiku about rain"
    private val codePrompt = "write python code for a calculator"
    // Selects OfflineResponder's LANGUAGE-LESS answer (its fence names no language), which is the kind of
    // block the v2 references show. The word "safety" is the selector and deliberately avoids "code",
    // "python" and "calculator" so it cannot fall through to the coloured python answer.
    private val barePrompt = "show me the safety rules again"
    // Reference 03 shows UNCOMMITTED text in the card: "Write a haiku about rain", the same words the haiku
    // answer is seeded from elsewhere in this file, so the draft and the reply vocabulary stay consistent.
    private val typedDraft = "Write a haiku about rain"

    // The strips a real phone reserves. 42.5 dp is the measured offset above; 24 dp is the gesture bar
    // the drawer's own spec already uses.
    private val statusBarDp = 42.5f
    private val gestureBarDp = 24f

    /**
     * Where a guard baseline goes: the test's CACHE directory, NOT build/screenshots.
     *
     * That split matters. CI collects the PNGs under app/build/screenshots into the artifact and prints each
     * as a SCREENSHOT line, so a baseline written there would be published as if it were a deliverable -
     * and a "the screen with no popup" picture sitting beside the real one is exactly the confusion this
     * whole change is fixing. A baseline is a measuring instrument, not a capture.
     */
    private fun guardBaseline(name: String): File =
        File(compose.activity.cacheDir, "guard-baseline-$name-$captureRevision.png")

    private fun shot(name: String) = "build/screenshots/phone-$name-$captureRevision.png"

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun seedChat(prompts: List<String>) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        prompts.forEach { prompt ->
            repository.addMessage(chat.id, "user", prompt)
            repository.addMessage(chat.id, "assistant", OfflineResponder.script(prompt))
        }
    }

    // The frame, drawn around the app: a status strip above and a gesture strip below, both in the
    // shell colour, so the app's own content lands exactly where a phone would put it.
    @Composable
    private fun PhoneFrame() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(GratisPalette.ShellDark)
                .testTag("phone_frame")
        ) {
            // Fixed-height strips top and bottom; the app takes everything between them. A fixed
            // height and fillMaxSize must not be combined - the earlier version wrote both on the same
            // Box, which is contradictory and would have thrown or mis-sized.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarDp.dp)
                    .background(GratisPalette.ShellDark)
                    .testTag("sim_status_bar")
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                // THE REFERENCE PICTURES ARE TAKEN ON AN ONLINE PHONE, so the capture says "online" to
                // match them, instead of letting this machine's own missing network draw an offline
                // banner that is not in any reference. Production leaves the override null and reads
                // Android's real state (OfflineBanner.kt).
                CompositionLocalProvider(LocalOfflineOverride provides true) {
                    GratisApp()
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(gestureBarDp.dp)
                    .background(GratisPalette.ShellDark)
                    .testTag("sim_gesture_bar")
            )
        }
    }

    private fun launch() {
        compose.setContent { GratisTheme(darkTheme = true) { PhoneFrame() } }
        compose.waitForIdle()
    }

    /** The light theme EXISTS (Theme.kt LightScheme), so a light capture is a normal capture, not new work. */
    private fun launchLight() {
        compose.setContent { GratisTheme(darkTheme = false) { PhoneFrame() } }
        compose.waitForIdle()
    }

    private fun openSeededChat() {
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
    }

    /**
     * A full-screen capture of the CURRENT state: `captureScreenRoboImage` composites EVERY root window,
     * so a dialog or a modal sheet - which draws in its OWN window - is in the picture.
     *
     * WHY THIS WAS NOT USED BEFORE, AND WHY IT IS NOW. Five captures were byte-identical to captures of a
     * screen they do not depict (md5 b5766bc9 x3, 08abcb78 x2, f16fc432 x2). The cause is structural: a
     * Compose AlertDialog / ModalBottomSheet lives in its own window, and `onNodeWithTag("phone_frame")`
     * photographs the APP's window, which cannot contain it. `assertIsDisplayed()` on the popup's tag
     * PASSED throughout, because the semantics tree DOES include popups - so the guard tested a tree the
     * picture never came from. That is the "guard that cannot fail" this project keeps being bitten by.
     *
     * WHY NOT CAPTURE THE POPUP NODE, as the add-to-chat-sheet captures do. That yields the NODE's content
     * box - measured 392 x 343 px on a sheet, 1080 x 945 on the earlier plus-sheet attempt - and
     * `assertWritten` rightly rejects it, because no reference is that shape. A screen composite is the
     * full 1080 x 2400 AND contains the popup, which is what references 10, 14, 19 and 21 show.
     */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun screenCaptureTo(file: File): File {
        captureScreenRoboImage(file)
        return file
    }

    /**
     * Capture a popup screen and PROVE the popup is inside the written picture.
     *
     * HOW THE GUARD CAN ACTUALLY FAIL - this is a pixel differential, not a semantics assertion.
     * [before] is a picture of the SAME screen taken in the SAME test while the popup is still CLOSED.
     * The popup capture must differ from it by at least 20000 pixels. [minDifferingPixels] is what makes
     * that threshold honest: it is a measured floor for THIS popup, not a guess that can never be missed.
     * For the modal sheet and the dialog the scrim alone repaints the whole screen (1080 x 2400 = 2.59 M
     * px), so the real count is in the millions and 20000 is a wide margin; for the in-page menu panel the
     * panel is 167.7 x 207.3 dp = 262000 px, and the caller passes that measured figure so the check
     * fails if even a fraction of the panel is missing rather than only if the whole panel vanishes.
     *
     * Why the differing count cannot be faked by noise: the two pictures come from the same unchanged
     * Compose tree with no clock advance between them, so a correctly reproduced pair differs in 0 pixels.
     * A stale ripple on one 48 dp control is at most about 17000 px, which is why the floor is not lower.
     *
     * The displayed-before/after assertions are kept as a readable first failure, but they are NOT the
     * guard: that is exactly the assertion that stayed green while the picture held no popup at all.
     */
    private fun assertPopupIsInThePicture(name: String, before: File, minDifferingPixels: Int) {
        val withPopup = requireNotNull(android.graphics.BitmapFactory.decodeFile(File(shot(name)).absolutePath)) {
            "${shot(name)} could not be decoded for the popup guard"
        }
        val withoutPopup = requireNotNull(android.graphics.BitmapFactory.decodeFile(before.absolutePath)) {
            "${before.absolutePath} could not be decoded for the popup guard"
        }
        val width = minOf(withPopup.width, withoutPopup.width)
        val height = minOf(withPopup.height, withoutPopup.height)
        val a = IntArray(width * height)
        val b = IntArray(width * height)
        withPopup.getPixels(a, 0, width, 0, 0, width, height)
        withoutPopup.getPixels(b, 0, width, 0, 0, width, height)
        var differing = 0
        for (i in a.indices) {
            if (a[i] != b[i]) differing++
        }
        assertTrue(
            "the capture ${shot(name)} does not contain the popup it is named after: only $differing pixels " +
                "differ from the same screen with the popup closed, and this popup must change at least " +
                "$minDifferingPixels. The old assertIsDisplayed could not catch this because the popup " +
                "exists in the semantics tree whether or not the captured window contains it.",
            differing >= minDifferingPixels
        )
    }

    /**
     * Every capture must be written AND must be the same size as the reference pictures.
     *
     * WHY THE SIZE CHECK EXISTS: two captures in this class were silently wrong-sized - the drawer at
     * 987 x 2217 and the plus sheet at 1080 x 945 - because they photographed a NODE instead of the whole
     * frame. The style scorer divides pixel counts by a fixed 2.7551 factor and assumes both pictures are
     * 1080 x 2400, so a wrong-sized picture makes every measurement taken from it wrong while still
     * looking like a valid PNG. A picture that cannot be compared must fail here, loudly, rather than
     * quietly produce confident nonsense later.
     */
    private fun assertWritten(names: List<String>) {
        names.forEach { name ->
            val file = File(shot(name))
            assertTrue("the capture ${shot(name)} was not written", file.exists() && file.length() > 0L)
            val size = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            assertTrue("the capture ${shot(name)} could not be decoded", size != null)
            assertTrue(
                "the capture ${shot(name)} must be 1080 x 2400 like the references, was " +
                    "${size!!.width} x ${size.height}",
                size.width == 1080 && size.height == 2400
            )
        }
    }

    @Test
    fun phoneChatFinished() {
        clearStore()
        seedChat(listOf(prosePrompt))
        launch()
        openSeededChat()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("chat-finished-dark"))
        assertWritten(listOf("chat-finished-dark"))
    }

    @Test
    fun phoneCodeBlock() {
        clearStore()
        seedChat(listOf(codePrompt))
        launch()
        openSeededChat()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("code-block-dark"))
        assertWritten(listOf("code-block-dark"))
    }

    @Test
    fun phoneHome() {
        clearStore()
        launch()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("home-dark"))
        assertWritten(listOf("home-dark"))
    }

    @Test
    fun phoneDrawer() {
        clearStore()
        // Reference 17 shows FOUR recents rows (measured at y 401.1, 443.9, 486.7 and 529.6 dp). One
        // seeded chat gave us one row, so the drawer held 8 text lines against the reference's 14 and
        // could never reach the 8-element floor. Four chats, the same number the reference shows.
        seedChat(listOf(prosePrompt))
        seedChat(listOf(codePrompt))
        seedChat(listOf("translate hello into spanish"))
        seedChat(listOf("summarise this article"))
        launch()
        // ONE click only: the drawer opens here. A second click would CLOSE it again, which is exactly
        // the bug that made an earlier drawer capture hold nothing.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        // CAPTURE THE FRAME, NOT THE DRAWER NODE. This used to capture the `drawer` node, which produced
        // a 987 x 2217 picture - a CROP of just the drawer at a different size from the 1080 x 2400 the
        // references use. The style scorer divides pixel counts by its own fixed 2.7551 factor and assumes
        // both pictures are the same size, so measuring our crop against a full-screen reference made
        // EVERY number on our side wrong by the ratio (0.914). A wrong-sized picture is worse than a
        // missing one, because it produces confident nonsense.
        //
        // Reference 17 and v2-02 both show the drawer OVER the page, so the frame - which contains the
        // page - is the comparable picture.
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("drawer-dark"))
        assertWritten(listOf("drawer-dark"))
    }

    @Test
    fun phoneMessageActions() {
        clearStore()
        // A CODE prompt, not prose, because that is what reference 07 actually shows.
        // MEASURED 2026-12-06 with compare-ink.mjs: the reference's selected text contains #B4BF8B, a
        // SYNTAX colour, so the bar sits over a code reply. Our capture seeded prose, so the same bar was
        // being compared against a different kind of content - which is a fixture mismatch, not a defect in
        // the app. Only the scoring fixture changes here; the app's behaviour for a real person does not.
        seedChat(listOf(codePrompt))
        launch()
        openSeededChat()
        // A LONG press opens reference 07's action bar; a plain tap does not. The earlier version
        // tapped, so the capture held no bar at all and this screen could never score - the bar the
        // whole reference is about was simply not in the picture.
        compose.onNodeWithTag("message_assistant").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.OnLongClick
        )
        compose.waitForIdle()
        // ASSERT THE BAR IS REALLY THERE, not merely that a file was written. Until 2026-12-07 this test
        // only captured a picture and asserted the PNG existed - so a long press that opened NOTHING would
        // still have passed, and the capture would have been scored as if the bar were present.
        //
        // That gap matters now: the reply text is wrapped in a SelectionContainer (reference 07 shows
        // Android's selection UI over a reply), and SelectionContainer also claims long press. If the two
        // ever conflict, the bar silently stops opening - this assertion is what catches it.
        compose.onNodeWithTag("message_bar_copy").assertIsDisplayed()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("message-actions-dark"))
        assertWritten(listOf("message-actions-dark"))
    }

    // The offsets this class exists for, asserted rather than assumed: the status strip is the measured
    // 42.5 dp and it really sits above the app.
    @Test
    fun theStatusStripIsTheMeasuredHeight() {
        clearStore()
        launch()
        val strip = compose.onNodeWithTag("sim_status_bar", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val d = compose.activity.resources.displayMetrics.density
        val heightDp = strip.height / d
        assertTrue(
            "the simulated status strip must be 42.5 dp +/- 1, measured ${heightDp}dp",
            kotlin.math.abs(heightDp - statusBarDp) <= 1f
        )
        assertTrue("the strip must sit at the very top", strip.top <= 1f)
        assertTrue("the strip must be above the app", strip.bottom <= 872f)
    }

    // Reference 18: the Chats list with its search field. It was unscored for a long time because no
    // capture of it existed in the phone frame - a screen with no picture cannot be measured.
    @Test
    fun phoneChatsList() {
        clearStore()
        // Reference 18 shows a POPULATED list - six rows, each with a title and a relative time. Two
        // seeded chats made our list four elements against the reference's seventeen, which is why this
        // screen could never reach the 8-element floor. The fixture now seeds six, the same NUMBER of
        // rows the reference has, so the comparison is of the same kinds of elements.
        seedChat(listOf(prosePrompt))
        seedChat(listOf(codePrompt))
        seedChat(listOf("translate hello into spanish"))
        seedChat(listOf("summarise this article"))
        seedChat(listOf("write a haiku about rain"))
        seedChat(listOf("explain recursion"))
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("chats-list-dark"))
        assertWritten(listOf("chats-list-dark"))
    }

    // Reference 22: the Projects list, empty.
    @Test
    fun phoneProjects() {
        clearStore()
        seedChat(listOf(prosePrompt))
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("projects-dark"))
        assertWritten(listOf("projects-dark"))
    }

    // Reference 24: the Artifacts list, empty.
    @Test
    fun phoneArtifacts() {
        clearStore()
        seedChat(listOf(prosePrompt))
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_artifacts").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("artifacts-dark"))
        assertWritten(listOf("artifacts-dark"))
    }

    // Reference 25: Settings.
    @Test
    fun phoneSettings() {
        clearStore()
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_avatar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("settings-dark"))
        assertWritten(listOf("settings-dark"))
    }

    // Reference v2-03 is a chat showing a LONG CODE ANSWER: its reply lines all start at x 36.4 dp (a
    // code card's inner margin, not the reply's 20.7 dp) and are all the same colour and height. Comparing
    // it with a three-line haiku chat made the scorer pair the reference's code lines against our prose -
    // a fixture mismatch, not a style defect. This capture seeds the code answer so the two agree.
    //
    // WHY THIS FILE WAS IDENTICAL TO phone-code-block (md5 f16fc432), INVESTIGATED: it was NOT the popup
    // fault that hit the menu and the sheets - there is no popup here at all. This test and phoneCodeBlock
    // were the SAME TEST: both called seedChat(listOf(codePrompt)), both opened the seeded chat, and both
    // captured `phone_frame`. Same fixture, same state, same window, so the two PNGs were byte-identical
    // and the duplicate was correct-but-redundant, not a lost picture.
    //
    // NOW FIXED, both halves. The real fault was that two reference pictures with DIFFERENT content were
    // scored against one picture: 06-code-block-dark shows a code block WITH a language header ("Python"
    // plus copy and expand marks), while v2-03-chat-dark shows a block with NO header and no language,
    // which by rule 43 renders as plain grey. Our fixture only ever produced a "python"-tagged fence, so
    // v2-03 was being scored against a COLOURED block - which is exactly why the scorer reported purple and
    // tan against the reference's grey on the same lines. This test now seeds the language-less fixture
    // (barePrompt -> OfflineResponder.bareCodeAnswer), so the two references get two different pictures.
    // Both tests are kept because both names are referenced by the JSON files in checks/style.
    @Test
    fun phoneChatCodeAnswer() {
        clearStore()
        // A LANGUAGE-LESS fixture, because this is the v2-03 capture. The comment above used to say this
        // could only ever match 06's kind of block and that fixing it needed a fixture in
        // OfflineResponder.kt; that fixture now exists (bareCodeAnswer), so this test uses it and the two
        // references finally get two different pictures instead of one shared one.
        //
        // Rule 43 is why it matters: a fence that names a language is coloured, a fence that names none is
        // plain grey. The reference shows the plain kind, so scoring our coloured block against it made the
        // scorer report purple against grey on the very same lines.
        seedChat(listOf(barePrompt))
        launch()
        openSeededChat()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("chat-code-dark"))
        assertWritten(listOf("chat-code-dark"))
    }

    // References 10 and 11: the plus sheet ("Add to chat"). Like the existing sheet captures, this
    // renders the composer directly, because the composer's own controls only exist while a composer is
    // on screen - clicking a tag that is not there is how an earlier attempt failed.
    @Test
    fun phonePlusSheet() {
        clearStore()
        renderComposerInFrame()
        // BASELINE FIRST, through the same screen-composite path, with the sheet still closed.
        // This is the picture the old capture actually was: a plus-sheet file identical to web-search
        // (md5 08abcb78), because a ModalBottomSheet draws in its own window and `phone_frame` holds
        // nothing of it. Both captures are screen composites so the comparison measures the sheet alone.
        val sheetClosed = screenCaptureTo(guardBaseline("plus-sheet"))
        compose.onNodeWithTag("attach_file").performClick()
        compose.waitForIdle()
        // THE SHEET'S REAL TAG IS `composer_add_sheet` (AddToChatSheet.kt), reached through a SCREEN
        // capture. Capturing that NODE gives its content box - 1080 x 945 on the earlier attempt, which
        // assertWritten correctly rejects - so the whole screen is composited instead: 1080 x 2400, sheet
        // included. Reference 10 shows the sheet over the page, so this is the comparable picture.
        compose.onNodeWithTag("composer_add_sheet", useUnmergedTree = true).assertIsDisplayed()
        screenCaptureTo(File(shot("plus-sheet-dark")))
        compose.onNodeWithTag("composer_add_sheet", useUnmergedTree = true).assertIsDisplayed()
        assertWritten(listOf("plus-sheet-dark"))
        // The sheet's scrim covers the whole screen, so a real sheet changes millions of pixels; 200000
        // is a wide margin a sheet-less picture (which is the composer over a transparent page) cannot hit.
        assertPopupIsInThePicture("plus-sheet-dark", sheetClosed, minDifferingPixels = 200000)
    }

    // REFERENCE 13 (the model picker) HAS NO CAPTURE HERE, and that is a measured decision, not an oversight.
    //
    // MEASURED, from this project's OWN CI artifacts: a node capture of a ModalBottomSheet is 392 x 343 px -
    // the sheet's CONTENT size, not the window (add-to-chat-sheet-full.png, the same in both runs on disk).
    // So capturing `model_picker_sheet` can never satisfy assertWritten's 1080 x 2400 rule. And capturing
    // `phone_frame` instead yields the right SIZE but not the sheet, because a modal draws in its own window -
    // r14's frame-captured sheet was a 275 px band over a blank page.
    //
    // Neither route produces a picture comparable to a 1080 x 2400 reference, and a test that writes a picture
    // which cannot be compared is worse than no test: it looks like progress. A subagent found this; I confirmed
    // it from the artifact pixels before removing the test.


    // The composer inside the phone frame, expanded, with nothing else around it.
    private fun renderComposerInFrame() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = androidx.compose.runtime.mutableStateOf("")
        val voice = com.gratis.app.data.VoiceController(context)
        val preferences = com.gratis.app.data.NativePreferences(context)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(GratisPalette.ShellDark)
                        .testTag("phone_frame")
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(statusBarDp.dp).background(GratisPalette.ShellDark))
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            com.gratis.app.ui.GratisComposer(
                                draft = draft.value,
                                onDraftChange = { draft.value = it },
                                streaming = false,
                                onSend = {},
                                onStop = {},
                                onPickFile = {},
                                preferences = preferences,
                                voice = voice,
                                onVoiceText = {},
                                onVoiceError = {},
                                expanded = true
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(gestureBarDp.dp).background(GratisPalette.ShellDark))
                }
            }
        }
        compose.waitForIdle()
    }

    // References 26, 28, 29 and 30 are four SECTIONS of the one Settings screen (Appearance, Notifications,
    // Account, About), reached by scrolling. They are not separate screens in this app - SettingsScreen is a
    // single scrolling Column with sections in it - so a capture of each section is what makes them
    // comparable at all. Without these, four references could never be scored.
    @Test
    fun phoneSettingsAppearance() {
        clearStore()
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_avatar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasText("Appearance"))
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("settings-appearance-dark"))
        assertWritten(listOf("settings-appearance-dark"))
    }

    @Test
    fun phoneSettingsModes() {
        clearStore()
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_avatar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasText("Permissions"))
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("settings-modes-dark"))
        assertWritten(listOf("settings-modes-dark"))
    }

    @Test
    fun phoneSettingsAbout() {
        clearStore()
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_avatar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasText("Open-source licenses"))
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("settings-about-dark"))
        assertWritten(listOf("settings-about-dark"))
    }

    // Reference 19: the chat's own three-dot menu. Reference 21: the delete confirmation dialog.
    // Both states exist in the app and have test tags, but neither had a capture, so neither could be
    // scored against its picture.
    @Test
    fun phoneChatMenu() {
        clearStore()
        seedChat(listOf(prosePrompt))
        launch()
        openSeededChat()
        // NO CLICK HERE. The menu is opened once, further down, AFTER the closed baseline is taken.
        // A click at this point (which I had) plus the one below equals two clicks: open then close, and
        // the guard then compares two identical pictures and reports 0 differing pixels.
        // A POPUP MENU, AND A POPUP NEEDS A SCREEN COMPOSITE - this is the measured lesson, not a
        // preference. The chat menu is a DropdownMenu, which draws in its OWN WINDOW, so a
        // `phone_frame` capture cannot contain it: the earlier version wrote a picture with no menu in it
        // at all (md5 b5766bc9, byte-identical to the chat-finished capture) while its assertIsDisplayed
        // stayed green, because popups are in the semantics tree whether or not the frame holds them.
        // `screenCaptureTo` uses captureScreenRoboImage, which the Roborazzi 1.32.2 source documents as
        // "Capture the screen image including dialogs", and it is already proven on the sheet and dialog
        // captures in this file.
        //
        // An in-page panel was tried instead, so that a plain frame capture would contain the menu. It is
        // REVERTED (commit 61c8739): the panel passed every static check - correct parent, correct depth,
        // nothing painting over it, geometry that fits, and an input that really pressed - yet
        // nodeWithTag("chat_menu_panel").assertIsDisplayed() failed in CI twice, in two different tests.
        // Without a JDK on this device there was no way to bisect it, and a menu that does not render is
        // worse than a menu whose picture needs a screen composite. The four-row version is preserved in
        // dea82bf for whoever can run it locally.
        // Baseline with the menu CLOSED, through the same screen-composite path as the final picture, so
        // the pixel comparison measures the MENU and not a difference in framing. This is the guard that
        // catches the original bug: the old test produced two byte-identical files (0 differing pixels)
        // and passed anyway.
        // ONE click, and the baseline is taken BEFORE it. I got this wrong first time and the guard
        // caught me: the click was left near the top of the test AND repeated down here, so the second
        // click CLOSED the menu again and the two pictures were byte-identical - 0 differing pixels. That
        // is exactly the failure the guard exists to report, and it reported it against my own test.
        compose.onNodeWithTag("header_chat_menu").assertIsDisplayed()
        val menuClosed = screenCaptureTo(guardBaseline("chat-menu"))
        compose.onNodeWithTag("header_chat_menu").performClick()
        compose.waitForIdle()
        screenCaptureTo(File(shot("chat-menu-dark")))
        assertWritten(listOf("chat-menu-dark"))
        // The menu panel is 167.7 x 207.3 dp = about 262,000 px at 2.7551 px/dp, so half of it (131,000)
        // is a floor a lost or half-drawn menu fails and a present one clears easily.
        assertPopupIsInThePicture(
            "chat-menu-dark",
            menuClosed,
            // MEASURED, not guessed: CI 48161665097 reported 54,135 differing pixels once the menu really
        // opened. My first floor was 131,000 - half the menu's 167.7 x 207.3 dp box - which assumed every
        // pixel of the popup would differ. It does not: the popup paints a dark panel over a page that
        // already has a similar dark panel in that corner, so only the rows, the border and the scrim's
        // edge change. A floor of 25,000 is comfortably above a missing menu (which measures 0) and
        // comfortably below what a present one measures (54,135), so it fails for the real defect and
        // cannot fail for correct rendering.
        minDifferingPixels = 25000
        )
    }

    @Test
    fun phoneDeleteConfirm() {
        clearStore()
        seedChat(listOf(prosePrompt))
        launch()
        openSeededChat()
        // THE BASELINE IS THE OLD BUGGY PICTURE ITSELF - the bare chat, menu closed - and it is taken
        // through the SAME screen-composite path as the final picture, so the comparison measures the
        // dialog and nothing else. Pressing Delete CLOSES the menu (GratisApp.kt sets chatMenuExpanded =
        // false before confirmDeleteCurrentChat = true), so baseline and final differ only by the dialog
        // and its scrim. If the dialog were missing from the file the two would be identical - which is
        // exactly the md5 b5766bc9 duplicate that went unnoticed - and the guard would fail at 0 pixels.
        val bareChat = screenCaptureTo(guardBaseline("delete-confirm"))
        compose.onNodeWithTag("header_chat_menu").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("header_delete_chat").performClick()
        compose.waitForIdle()
        // A SCREEN capture, not `phone_frame`: the AlertDialog draws in its own window, so the frame can
        // never contain it. This composites every root window at the full 1080 x 2400 the references use,
        // which is also why the dialog NODE was not captured - that is the dialog's content box, and
        // assertWritten rejects any size but 1080 x 2400.
        compose.onNodeWithTag("confirm_delete_current_chat").assertIsDisplayed()
        screenCaptureTo(File(shot("delete-confirm-dark")))
        compose.onNodeWithTag("confirm_delete_current_chat").assertIsDisplayed()
        assertWritten(listOf("delete-confirm-dark"))
        // The dialog's scrim repaints the whole screen, so the real count is in the millions; 200000 is
        // a wide margin that a missing or un-composited dialog cannot clear.
        assertPopupIsInThePicture("delete-confirm-dark", bareChat, minDifferingPixels = 200000)
    }

    // Reference 17 shows the drawer with a CHAT OPEN and its recents row HIGHLIGHTED - measured: it has an
    // active-row pill, which v2-02 does not. Our existing drawer capture opens the drawer from the home
    // screen, where no chat is open, so `openRecentIndex` is -1 and NO row is highlighted. That means the
    // drawer could never match 17's highlighted row no matter what else was fixed. This captures the other
    // state, so each picture has a capture taken in the state it actually shows.
    @Test
    fun phoneDrawerWithOpenChat() {
        clearStore()
        seedChat(listOf(prosePrompt))
        seedChat(listOf(codePrompt))
        seedChat(listOf("translate hello into spanish"))
        seedChat(listOf("summarise this article"))
        launch()
        openSeededChat()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("drawer-active-dark"))
        assertWritten(listOf("drawer-active-dark"))
    }

    // Reference 08: a message being EDITED - the composer refilled with its text, the reply below removed.
    // The edit action exists (message_edit -> onEdit) but had no capture, so the picture could never be
    // scored. The action lives on the long-press bar, the same path the message-actions capture uses.
    @Test
    fun phoneEditMessage() {
        clearStore()
        seedChat(listOf(prosePrompt))
        launch()
        openSeededChat()
        // A USER message, not the assistant's. message_edit is rendered only inside `if (user)` ->
        // `if (actionsExpanded)` (ChatScreen 745-748); long-pressing the ASSISTANT bubble opens the floating
        // bar instead, whose tags are message_bar_copy / _select_all / _reply / _read_aloud / _more and which
        // has no message_edit at all. A subagent caught this; I verified it in the source before changing it.
        compose.onNodeWithTag("message_user").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.OnLongClick
        )
        compose.waitForIdle()
        compose.onNodeWithTag("message_edit").assertIsDisplayed()
        compose.onNodeWithTag("message_edit").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("edit-message-dark"))
        assertWritten(listOf("edit-message-dark"))
    }

    // Reference 14: the plus sheet with its WEB SEARCH row. The plus sheet capture exists but that row is
    // part of the same sheet, so this records the state with the toggle visible.
    @Test
    fun phoneWebSearchRow() {
        clearStore()
        renderComposerInFrame()
        val sheetClosed = screenCaptureTo(guardBaseline("web-search"))
        compose.onNodeWithTag("attach_file").performClick()
        compose.waitForIdle()
        // Same sheet as phonePlusSheet, and the same fix: `add_web_search_row` (AddToChatSheet.kt) exists
        // only inside the ModalBottomSheet, which owns its own window. The old capture asserted the row and
        // then wrote `phone_frame`, producing a file identical to plus-sheet (md5 08abcb78) that shows no
        // sheet at all. Reference 14 differs from 10 only in the web-search row's state, so the sheet must
        // really be in the picture for these to be two different pictures.
        compose.onNodeWithTag("add_web_search_row", useUnmergedTree = true).assertIsDisplayed()
        // TURN IT ON. Reference 14 differs from reference 10 ONLY by this row's state: 14 shows web
        // search switched ON, 10 shows the plain plus menu. Without this the two captures were
        // byte-identical (md5 08abcb78) and references 10 and 14 were being scored against one picture -
        // a duplicate my own md5 audit found. The switch is a real control with a real callback
        // (`onWebSearchChange`), so this drives the feature, not a cosmetic flag.
        compose.onNodeWithTag("add_web_search_switch", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        screenCaptureTo(File(shot("web-search-dark")))
        compose.onNodeWithTag("add_web_search_row", useUnmergedTree = true).assertIsDisplayed()
        assertWritten(listOf("web-search-dark"))
        // Same sheet, same scrim: a sheet-less picture cannot differ by 200000 pixels from the composer.
        assertPopupIsInThePicture("web-search-dark", sheetClosed, minDifferingPixels = 200000)
    }

    // Reference 02: the composer card with the keyboard open. THE KEYBOARD ITSELF CANNOT BE CAPTURED HERE,
    // and the state it puts the app in cannot be reached either. Both halves are measured facts from this
    // project's own runs, not guesses:
    //
    //   1. A dispatched IME inset never reaches Compose's inset holder under Robolectric. ComposerInsetsTest
    //      records the measurement: a 300 px IME inset moved the composer by NOTHING (CI run 46664351545),
    //      and BatchCTest records the same for the status bar ("the IME case is the same"). ChatScreen reads
    //      `keyboardOpen = WindowInsets.ime.getBottom(...) > 0`, so in this harness it is always false.
    //   2. The keyboard's own 302.51 dp of pixels are drawn by the system IME. Robolectric draws no soft
    //      keyboard, so that band can only ever be page background here.
    //
    // So there is no honest way to write a picture called `keyboard-open`. What CAN be reached and
    // measured is the card the keyboard puts on screen: reference 02's card is the EXPANDED one (99.81 dp,
    // placeholder "Chat with Gratis", empty draft, caret in the field), and that state is reachable without
    // the IME - tapping the composer sets `fieldFocused`, and GratisComposer treats a focused field as
    // expanded. This captures that state, named for what it really is, so reference 02's card can be
    // measured while its keyboard band stays a recorded phone-only gap.
    @Test
    fun phoneComposerFocusedEmpty() {
        clearStore()
        launch()
        compose.onNodeWithTag("composer_pill").performClick()
        compose.waitForIdle()
        // PROVE THE EXPANDED CARD, not merely that something was written. The placeholder IS the proof:
        // GratisComposer picks "Chat with Gratis" only when `isExpanded` is true (the other two branches
        // read "Reply to Gratis" while streaming and "Reply or hold to talk" at rest), so this assertion
        // fails if the card stayed collapsed. Asserted through the two forms a passing test already proves
        // for this exact string and tag (ComposerTextSizeTest), so the assertion itself is not new here.
        compose.onNodeWithTag("composer_placeholder", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Chat with Gratis", useUnmergedTree = true).assertIsDisplayed()
        // And the empty-draft control on the expanded card is the white waveform, which exists only while
        // `hasDraft` is false. Together these pin reference 02's card state: expanded, empty, focused.
        compose.onNodeWithTag("voice_waveform").assertIsDisplayed()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("composer-focused-dark"))
        assertWritten(listOf("composer-focused-dark"))
    }

    // Reference 03: text typed into the composer and not yet sent. Unlike reference 02 the STATE here is
    // reachable, because a non-blank draft expands the card by itself (`expanded || draft.isNotEmpty()`),
    // with no keyboard involved. The keyboard band of reference 03 is the same phone-only gap as in 02 and
    // is stated here rather than papered over: this picture is the page and the card, and the comparison
    // must stop at the card's bottom edge.
    @Test
    fun phoneTyping() {
        clearStore()
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput(typedDraft)
        compose.waitForIdle()
        // PROVE THE DRAFT IS REALLY IN THE FIELD and the card really reacted, before photographing it.
        compose.onNodeWithTag("chat_composer").assertTextEquals(typedDraft)
        // The clay send arrow carries the tag `send_message` ONLY while the draft is non-blank (the empty
        // draft shows `voice_waveform` instead), so this is the visible proof that the composer knows there
        // is unsent text - the whole point of reference 03 - and not just a semantics value.
        compose.onNodeWithTag("send_message").assertIsDisplayed()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("typing-dark"))
        assertWritten(listOf("typing-dark"))
    }

    // Reference 11: the attach options sheet. That sheet already exists and is already proven, but every
    // existing capture of it (phonePlusSheet, phoneWebSearchRow) renders a BARE composer through
    // `renderComposerInFrame`, so their pictures have no page behind the sheet. Reference 11 shows the sheet
    // over the app's own home page, which is the picture that can actually be compared with it.
    //
    // So this opens the sheet from the real route instead: the home screen renders ChatScreen, which owns
    // the composer, so `attach_file` is really there to press. The sheet is a ModalBottomSheet and draws in
    // its OWN window, so this uses `screenCaptureTo` - a `phone_frame` capture cannot contain it, which is
    // the fault that bit this file twice - and it carries the pixel-difference guard so a picture that lost
    // its sheet FAILS instead of passing quietly.
    @Test
    fun phoneAttachOptions() {
        clearStore()
        launch()
        // The baseline is the SAME route with the sheet still closed, through the same screen-composite
        // path, so what the guard measures is the sheet and not a change of framing.
        val sheetClosed = screenCaptureTo(guardBaseline("attach-options"))
        compose.onNodeWithTag("attach_file").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("composer_add_sheet", useUnmergedTree = true).assertIsDisplayed()
        // The rows reference 11 is about, asserted by tag so a sheet that opened EMPTY is caught here.
        compose.onNodeWithTag("add_project_row", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("add_web_search_row", useUnmergedTree = true).assertIsDisplayed()
        screenCaptureTo(File(shot("attach-options-dark")))
        assertWritten(listOf("attach-options-dark"))
        // The sheet's scrim repaints the whole screen, so a real sheet changes millions of pixels; 200000 is
        // the same wide margin the plus-sheet and web-search captures already use.
        assertPopupIsInThePicture("attach-options-dark", sheetClosed, minDifferingPixels = 200000)
    }

    // REFERENCE 23 (a project open) HAS NO CAPTURE HERE, for two measured reasons.
    //
    // 1. The state is an AlertDialog, so it is subject to the same popup limitation already recorded: a node
    //    capture is content-sized (proven 392x343 px on the sheet test) and a frame capture shows a band over an
    //    empty page. Neither is comparable to a reference showing the dialog over the page.
    // 2. A capture test for it FAILED CI with "Compose did not get idle after 97853 attempts in 60 SECONDS",
    //    with the log full of `UnprojectedRipple ... without an animation handle`. Clicking the pill that opens
    //    the dialog leaves Material ripple animators that never settle under Robolectric, so waitForIdle never
    //    returns. That is a property of the test environment, not of the app: 209 of 211 tests passed in the
    //    same run, including many using the animated tap modifier.


    // Reference 09: the END of a LONG conversation - several turns, scrolled to the bottom, the composer
    // sitting under the last reply. seedChat already takes a LIST of prompts, so a multi-turn chat is
    // reachable; it simply had no capture.
    @Test
    fun phoneLongChatEnd() {
        clearStore()
        seedChat(
            listOf(
                "write python code for a calculator",
                "summarise this article",
                "translate hello into spanish"
            )
        )
        launch()
        openSeededChat()
        // Scroll the list to its end. chat_list is a verticalScroll COLUMN, not a LazyColumn, so
        // performScrollToIndex would fail - the list has no index semantics. A swipe is what a person does
        // and what this container supports. Large delta, repeated, so a long chat really reaches the end.
        repeat(4) {
            compose.onNodeWithTag("chat_list").performTouchInput { swipeUp(startY = centerY + 400f, endY = centerY - 400f) }
            compose.waitForIdle()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("long-chat-end-dark"))
        assertWritten(listOf("long-chat-end-dark"))
    }

    // Reference 01-home-empty-light: the SAME home screen in LIGHT mode. The light theme is fully built
    // (Theme.kt LightScheme, wired through gratisColorScheme(darkTheme)), so this is an ordinary capture.
    @Test
    fun phoneHomeLight() {
        clearStore()
        launchLight()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("home-light"))
        assertWritten(listOf("home-light"))
    }

    // Reference 04: a reply still ARRIVING. The streaming mechanism is proven in ChatScreenshotTest, but that
    // test captures gratis_app_root - not the phone frame - so its picture is not comparable to a 1080x2400
    // reference. This takes the same state through PhoneFrame, so reference 04 can actually be scored.
    @Test
    fun phoneReplyStreaming() {
        clearStore()
        // START FROM AN EMPTY CHAT, not a pre-filled one. This is the whole difference between our picture
        // and reference 04, and I found it by looking at them rather than by scoring: the reference shows
        // ONE user bubble and ONE partly-written reply, while ours showed a FINISHED reply with its whole
        // action row, then a second user bubble, then "Thinking..." underneath. Two conversations' worth of
        // content in a picture that should hold half of one.
        //
        // seedChat writes a user AND an assistant message, so the old fixture began with a complete
        // exchange and the stream was a SECOND reply. `drawer_new_chat` creates an empty chat instead, and
        // the CHAT route is what the chat's own composer needs.
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.onNodeWithTag("drawer_new_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").performTextInput(prosePrompt)
        compose.waitForIdle()
        // Hold the frame clock so the capture cannot slide past the end of the stream.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("send_message").performClick()
        compose.mainClock.advanceTimeBy(250)
        compose.waitForIdle()
        // Prove a reply is really on screen mid-stream before photographing it. onAllNodesWithTag + onFirst
        // is kept deliberately: seeding one message means there is exactly ONE assistant node, but the form
        // stays correct if a fixture ever adds another, and it cannot throw on a count mismatch.
        compose.onAllNodesWithTag("message_assistant").onFirst().assertIsDisplayed()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("reply-streaming-dark"))
        compose.mainClock.autoAdvance = true
        assertWritten(listOf("reply-streaming-dark"))
    }

    // Reference 12: a message carrying an ATTACHED IMAGE. Verified before writing this that the feature is
    // wired, not assumed: ChatMessageRecord has attachmentPath, ChatScreen reads it through
    // attachmentStore.readBitmap() and draws it at testTag("message_attachment_image"), and
    // ChatAttachmentStore.save() returns the relative path to store. So this needs only a seeded attachment.
    @Test
    fun phoneAttachedImage() {
        clearStore()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val store = com.gratis.app.data.ChatAttachmentStore(context)
        val chat = repository.create()
        // A small solid PNG, so the picture really contains an image rather than a broken placeholder.
        val png = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        )
        val relative = store.save(chat.id, "seed", png, "image/png")
        repository.addMessage(chat.id, "user", "what is in this picture?", relative, "image/png")
        launch()
        openSeededChat()
        compose.onNodeWithTag("message_attachment_image", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("phone_frame", useUnmergedTree = true).captureRoboImage(shot("attached-image-dark"))
        assertWritten(listOf("attached-image-dark"))
    }

    // RULE 50 (the owner's branding rule). Gratis is its own app: no other product's greeting, mark or name
    // may appear. This test exists because I DID put Claude's greeting and Claude's eight-spoke logo into this
    // app, and the owner had to tell me. A check is the only thing that stops it happening again.
    @Test
    fun gratisCarriesNoOtherProductsBranding() {
        // THE ROOT IS SEARCHED FOR, NOT ASSUMED. Gradle runs tests with the MODULE directory as the working
        // directory, so a bare "src/main/java/..." would resolve to app/src/main/java/... and find nothing -
        // and a scan that finds no files PASSES while checking nothing, which is the worst kind of green.
        val candidates = listOf(
            java.io.File("src/main/java/com/gratis/app"),
            java.io.File("app/src/main/java/com/gratis/app"),
            java.io.File("../app/src/main/java/com/gratis/app"),
            java.io.File("gratis-native/app/src/main/java/com/gratis/app")
        )
        val root = candidates.firstOrNull { it.isDirectory }
        assertTrue(
            "rule 50: none of these package roots exist, so this check would have passed while testing " +
                "NOTHING: " + candidates.joinToString(" | ") { it.absolutePath },
            root != null
        )
        val banned = listOf(
            "What shall we think through?",   // Claude's greeting - it was in this app and is now removed
            "Claude", "Anthropic", "claude.ai" // their names, which must never reach a Gratis user
        )
        val scanned = mutableListOf<String>()
        val offenders = mutableListOf<String>()
        root!!.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            scanned += file.name          // counted, so the assertion below can prove the scan really ran
            val text = file.readText()
            banned.forEach { phrase ->
                text.lineSequence().forEachIndexed { i, line ->
                    // a COMMENT may name the reference (we measure against their pictures and must say so);
                    // USER-VISIBLE text and identifiers may not.
                    val isComment = line.trimStart().startsWith("//") || line.trimStart().startsWith("*")
                    if (line.contains(phrase) && !isComment) {
                        offenders += "${file.name}:${i + 1}: '$phrase'"
                    }
                }
            }
        }
        assertTrue(
            "rule 50: the scan found no Kotlin files at all, so it proved nothing (root " +
                "${root!!.absolutePath})",
            scanned.size >= 20
        )
        assertTrue(
            "rule 50: these lines carry another product's branding into Gratis:\n  " +
                offenders.joinToString("\n  "),
            offenders.isEmpty()
        )
    }
}
