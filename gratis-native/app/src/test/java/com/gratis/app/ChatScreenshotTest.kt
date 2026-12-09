package com.gratis.app

// CI captures of OUR open chat screen, so the chat can be measured against references 04, 05 and 06
// instead of being compared by reading code. The fixture is the 1080 x 2400 px reference canvas:
// 393 x 873 dp at 440 dpi (2.75 density), so 1 dp = 2.7551 image px, the same factor used for every
// reference measurement in this round.
//
// The offline demo model "Gratis 1" needs no key and no network: its answer is fixed text in
// OfflineResponder, written into the same chat store the app uses. The live stream hands out one word
// every 30 ms on a real background thread that hops back to the main thread, and every word schedules
// the next one only after it has been delivered, so one idle pass can never run ahead of that timer.
// That is what makes both the mid-stream capture and a settled capture repeatable in CI.
import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.OfflineResponder
import com.gratis.app.ui.GratisApp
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
class ChatScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val haikuPrompt = "Write a haiku about rain"
    private val codePrompt = "write python code for a calculator"
    private val prosePrompt = "explain recursion in simple words"

    private fun shot(name: String) = "build/screenshots/$name"

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    // Writes a chat through the app's own repository, so the screen renders rows exactly as it does
    // after a live reply; only the 30 ms word timer is skipped.
    private fun seedChat(prompts: List<String>) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        prompts.forEach { prompt ->
            repository.addMessage(chat.id, "user", prompt)
            repository.addMessage(chat.id, "assistant", OfflineResponder.script(prompt))
        }
    }

    private fun openSeededChat() {
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
    }

    private fun stopIsVisible(): Boolean =
        compose.onAllNodesWithTag("stop_stream").fetchSemanticsNodes().isNotEmpty()

    private fun assertWritten(names: List<String>) {
        names.forEach { name ->
            val file = File(shot(name))
            assertTrue("the capture ${shot(name)} was not written", file.exists() && file.length() > 0L)
        }
    }

    // State A: a reply is finished. Two messages, the action row under the reply, and the composer
    // back in its resting single row. This is the state reference 05 shows.
    @Test
    fun chatFinishedDark() {
        clearStore()
        seedChat(listOf(haikuPrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        openSeededChat()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("chat-finished-dark.png"))
        assertWritten(listOf("chat-finished-dark.png"))
    }

    // State B: a reply is still arriving. The frame clock is held still for the two calls that send and
    // capture, so the capture cannot slide past the whole stream, and the second capture adds a few
    // words by stepping the real 30 ms timer once per round. This is the state reference 04 shows.
    @Test
    fun chatStreamingDark() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").performTextInput(prosePrompt)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("send_message").performClick()
        compose.mainClock.advanceTimeBy(250)
        compose.waitForIdle()
        val stoppedRightAfterSend = stopIsVisible()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("chat-streaming-dark.png"))
        compose.mainClock.autoAdvance = true
        repeat(6) {
            Thread.sleep(45)
            compose.waitForIdle()
        }
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("chat-streaming-text-dark.png"))
        assertWritten(listOf("chat-streaming-dark.png", "chat-streaming-text-dark.png"))
        assertTrue(
            "the stream had already finished when the first streaming capture was taken, " +
                "so that capture does not show a reply mid-arrival",
            stoppedRightAfterSend
        )
    }

    // State C: the list is not at its end. The long chat is scrolled to its bottom first and then back up,
    // which is the state reference 06 shows when a jump-to-the-end control belongs on screen.
    @Test
    fun chatScrolledDark() {
        clearStore()
        seedChat(listOf(haikuPrompt, codePrompt, prosePrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        openSeededChat()
        repeat(6) {
            compose.onNodeWithTag("home_root").performTouchInput { swipeUp() }
            compose.waitForIdle()
        }
        repeat(2) {
            compose.onNodeWithTag("home_root").performTouchInput { swipeDown() }
            compose.waitForIdle()
        }
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("chat-scrolled-dark.png"))
        assertWritten(listOf("chat-scrolled-dark.png"))
    }

    // Batch C, C2: the Chats list exactly as the app draws it, to be measured against reference 18
    // (back arrow, centred title, funnel, search field, rows on a 61 dp pitch, the tab bar).
    @Test
    fun chatsListDark() {
        clearStore()
        seedChat(listOf(haikuPrompt))
        seedChat(listOf(prosePrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("chats-list-dark.png"))
        assertWritten(listOf("chats-list-dark.png"))
    }

    // Batch C, C3: the list parked under the 52 dp header band. The list is stepped down in small equal
    // moves and EVERY step is captured, so at least one frame has message text under the band and the
    // 28 dp fade can be read off a single pixel column (the numbers are in the batch C-fix report).
    @Test
    fun chatUnderHeaderDark() {
        clearStore()
        seedChat(listOf(haikuPrompt, prosePrompt, codePrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        openSeededChat()
        repeat(8) { step ->
            compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("chat-under-header-$step-dark.png"))
            compose.onNodeWithTag("chat_list").performTouchInput {
                swipe(
                    start = androidx.compose.ui.geometry.Offset(centerX, centerY + 120f),
                    end = androidx.compose.ui.geometry.Offset(centerX, centerY - 120f),
                    durationMillis = 200
                )
            }
            compose.waitForIdle()
        }
        assertWritten(listOf("chat-under-header-0-dark.png", "chat-under-header-7-dark.png"))
    }

    // Batch D. The states that had NO capture, so they could not be measured against their reference
    // at all: the code block (reference 06), the long-press action row (07), the edit bar (08), the
    // plus sheet (10/11/14), the model picker (13) and the offline banner (32). A screen with no
    // capture is a screen nobody can check, so each one is photographed here in the same fixture the
    // other captures use, at 1080 x 2400 px.
    @Test
    fun codeBlockDark() {
        clearStore()
        seedChat(listOf(codePrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        openSeededChat()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("code-block-dark.png"))
        assertWritten(listOf("code-block-dark.png"))
    }

    @Test
    fun messageActionsDark() {
        clearStore()
        seedChat(listOf(prosePrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        openSeededChat()
        // WHY A SEMANTICS LONG PRESS AND NOT A REAL POINTER ONE, and this is a measured decision rather than
        // a shortcut. CI run 47864393275 proved that a real pointer long press here CRASHES under
        // Robolectric: the reply is wrapped in a SelectionContainer, the press reaches it, and Compose's
        // selection magnifier pops a window that has no Surface on the JVM - a NullPointerException inside
        // android.widget.Magnifier with no frame of our app in the stack. So a real-pointer press cannot be
        // asserted in this harness, however much we would like it.
        //
        // WHAT THAT CRASH DOES AND DOES NOT TELL US: it proves the real long press REACHES the selection
        // (that is what raises the magnifier), so the selection is genuinely wired. It does NOT prove the
        // action bar also opened on that same press - the crash happened before any assertion. So the
        // coexistence of band and bar claimed in reference 07 remains UNPROVEN on this device.
        compose.onNodeWithTag("message_assistant").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.OnLongClick
        )
        compose.waitForIdle()
        // PROVE THE BAR OPENED, not just that a picture was taken. Until 2026-12-07 this test only captured
        // a PNG and asserted the file existed, so a long press that opened NOTHING still passed and the
        // capture would have been scored as if the bar were in it.
        compose.onNodeWithTag("message_bar_copy").assertIsDisplayed()
        // AND PROVE THE SELECTION REGION EXISTS AT THE SAME TIME. Reference 07 is not "a bar" or "a
        // selection" - it is both at once: the brown band with its handles sits over the reply while the
        // floating bar hangs above it. So this asserts the two coexist rather than that either one alone
        // works. reply_selectable is the SelectionContainer around the reply's rendered content; if a later
        // change unwraps it, or wraps it around the whole bubble (which would swallow the bar's own
        // gestures), this fails.
        // useUnmergedTree = true is REQUIRED here, not stylistic: the bubble's combinedClickable merges its
        // descendants' semantics (Clickable reports shouldMergeDescendantSemantics = true), so in the merged
        // tree this tag is not a node of its own. Every other in-bubble tag in this suite is read the same
        // way for the same reason.
        compose.onNodeWithTag("reply_selectable", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("message-actions-dark.png"))
        assertWritten(listOf("message-actions-dark.png"))
    }

    @Test
    fun editMessageDark() {
        clearStore()
        seedChat(listOf(prosePrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        openSeededChat()
        compose.onNodeWithTag("message_user").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("message-user-actions-dark.png"))
        assertWritten(listOf("message-user-actions-dark.png"))
    }

    @Test
    fun plusSheetDark() {
        // The composer's own controls only exist while a composer is on screen. Rendering the composer
        // directly (the way AddToChatSheetUiTest and ModelSheetUiTest already do) is the honest way to
        // photograph its sheet: no assumption about which screen the app happens to be on.
        clearStore()
        renderComposerExpanded()
        // `composer_add_sheet` is the SHEET, not its trigger: the node only exists once the sheet is
        // open. The trigger is the composer's attach button, `attach_file`, which is how
        // AddToChatSheetUiTest opens it too.
        compose.onNodeWithTag("attach_file").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("plus-sheet-dark.png"))
        assertWritten(listOf("plus-sheet-dark.png"))
    }

    @Test
    fun modelPickerDark() {
        clearStore()
        renderComposerExpanded()
        compose.onNodeWithTag("model_picker").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("model-picker-dark.png"))
        assertWritten(listOf("model-picker-dark.png"))
    }

    @Test
    fun drawerAndProjectsDark() {
        clearStore()
        seedChat(listOf(prosePrompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        // The drawer is photographed while it is OPEN. Opening it is the menu button's job; the
        // previous version clicked a drawer row first, which CLOSED the drawer and left nothing to
        // capture, and the tab clicks after it then had no such nodes to find.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("drawer-dark.png"))
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("projects-empty-dark.png"))
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_artifacts").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("artifacts-empty-dark.png"))
        assertWritten(listOf("drawer-dark.png", "projects-empty-dark.png", "artifacts-empty-dark.png"))
    }

    // The composer, expanded, with nothing else around it: the state in which the plus sheet and the
    // model picker are reachable. Copied in shape from the two sheet test classes that already do this.
    private fun renderComposerExpanded() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val draft = mutableStateOf("")
        val voice = com.gratis.app.data.VoiceController(context)
        val preferences = com.gratis.app.data.NativePreferences(context)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize().testTag("gratis_app_root")
                ) {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    ) {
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
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun settingsDark() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_avatar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage(shot("settings-dark.png"))
        assertWritten(listOf("settings-dark.png"))
    }
}
