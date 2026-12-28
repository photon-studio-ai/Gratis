// ROUND 17 ITEM 1 (owner, 2026-12-28): TAPPING THE CHAT BOX OPENS THE KEYBOARD.
//
// THE CAUSE (logged here before the fix, as the owner asked):
//   1. Since "variant B" the composer card's touch handler was a LOGGER ONLY: it recorded the tap in
//      DebugLog and nothing else. The only thing that could focus the field was the BasicTextField's
//      own tap, which handles just its own 66 px-tall bounds - and while the box is closed those
//      bounds are translated 130 px to the right, leaving the left part of the box (the hidden model
//      pill's area, the left gap and the margins above/below the text) with no field to hit.
//   2. When the field ALREADY had focus (e.g. after Back hid the keyboard, the caret stays drawn in
//      the closed bar), tapping the field again changes no focus, so Compose/Android never asked the
//      IME to show again: the box showed a caret with the keyboard closed and a tap did nothing.
//
// THE FIX: a box-level tap (the shared Initial-pass pointer handler) that is NOT on a button or an
// attachment card calls the ONE KeyboardController with show=true (focus first, then keyboard.show) -
// also when the field already has focus. When the field is focused and the keyboard is already up it
// makes NO request, so the locked G1 rule (no IME restart/flicker on a tap in the text) still holds.
//
// WHAT IS PROVEN ON THE JVM: the field gains/keeps focus and the controller receives the show request
// (and the published count). A real IME cannot be shown under Robolectric; the phone check is stated
// in the report.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ComposerKeyboardShowCountKey
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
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
class KeyboardTapRound17Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun fileAttachment(id: String = "f") = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = "notes.md",
        mimeType = "text/markdown",
        bytes = "hello".toByteArray(),
        typeLabel = "MD",
        textContent = "hello",
    )

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun focused(): Boolean =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true

    private fun showCount(): Int =
        compose.onNodeWithTag("composer_surface", useUnmergedTree = true)
            .fetchSemanticsNode().config[ComposerKeyboardShowCountKey]

    // ---- VoiceComposer level: the composer alone, with a recording controller ---------------------

    private val keyboardUp = mutableStateOf(false)
    private var contentSet = false
    private var addClicks = 0
    private var modelClicks = 0
    private var previews = 0
    private val attached = mutableStateOf(emptyList<ComposerAttachment>())

    private fun setComposer(attachments: List<ComposerAttachment> = emptyList()) {
        attached.value = attachments
        if (contentSet) return
        contentSet = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF191919))
                        .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                        .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(
                        onSend = {},
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = { modelClicks++ },
                        keyboardVisibleOverride = keyboardUp.value,
                        attachments = attached.value,
                        attachmentLiftPx = if (attached.value.isNotEmpty()) 285f else 0f,
                        onAddClick = { addClicks++ },
                        onPreviewAttachment = { previews++ },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun tapSurface(x: Float, y: Float) {
        compose.onNodeWithTag("composer_surface", useUnmergedTree = true).performTouchInput {
            click(Offset(x, y))
        }
        compose.waitForIdle()
    }

    @Test
    fun farLeftMiddleAndRightOfTheClosedBoxFocusAndAskTheKeyboardToShow() {
        clearStore()
        keyboardUp.value = false
        setComposer()
        assertTrue("the field must start unfocused", !focused())
        val w = boundsPx("composer_surface").width
        // closed box: 155 px tall; the text row is at 44.5..110.5 (y=77 is its centre).
        // far left = the left padding left of the + circle (which starts at 27.5); left half = over the
        // hidden model pill; middle = over the text; right = the right padding right of the send disc.
        val points = listOf(
            "far left (left padding)" to Offset(10f, 77f),
            "left half (hidden pill area)" to Offset(150f, 77f),
            "middle" to Offset(w / 2f, 77f),
            "right (right padding)" to Offset(w - 10f, 77f),
        )
        for ((label, at) in points) {
            val before = showCount()
            tapSurface(at.x, at.y)
            assertTrue("a tap at the $label must focus the field", focused())
            assertEquals(
                "a tap at the $label must ask the keyboard to show exactly once",
                before + 1, showCount()
            )
        }
    }

    @Test
    fun theKeyboardIsAskedAgainWhenTheFieldIsAlreadyFocusedAndTheKeyboardIsDown() {
        // After Back hides the keyboard the field keeps focus (the caret is still drawn). A further tap
        // ANYWHERE in the box must still call show() - the owner's "even if already focused".
        clearStore()
        keyboardUp.value = false
        setComposer()
        val w = boundsPx("composer_surface").width
        tapSurface(10f, 77f)
        assertTrue("the first tap focuses the field", focused())
        assertEquals("the first tap asks for the keyboard", 1, showCount())
        // The keyboard is still down (the harness's keyboardUp stayed false) and the field is focused.
        assertTrue("the field is still focused before the second tap", focused())
        tapSurface(w - 10f, 77f)
        assertTrue("the second tap keeps the field focused", focused())
        assertEquals(
            "a tap on the already-focused field with the keyboard down must ask it to show again",
            2, showCount()
        )
    }

    @Test
    fun withAttachmentsATapInTheTextAreaFocusesAndShowsTheKeyboardButACardDoesNot() {
        clearStore()
        keyboardUp.value = false
        setComposer(listOf(fileAttachment("f")))
        val surface = boundsPx("composer_surface")
        val w = surface.width
        assertTrue("expected the tall attachment box (was ${surface.height})", surface.height > 500f)

        // The card band is 0..329.5 (the + strip band); the text row under it is at ~329.5..395.5.
        val y = 360f
        var expected = showCount()
        for ((label, x) in listOf("far left" to 10f, "middle" to w / 2f, "right" to w - 10f)) {
            expected += 1
            tapSurface(x, y)
            assertTrue("a tap at the $label of the text row with an attachment must focus the field", focused())
            assertEquals("the show count grows at the $label", expected, showCount())
        }

        // Tapping the attachment card itself opens its preview and must NOT open the keyboard.
        val focusedBefore = focused()
        val countBefore = showCount()
        val previewsBefore = previews
        tapSurface(150f, 100f)
        assertEquals("tapping the file card must open its preview", previewsBefore + 1, previews)
        assertEquals("tapping the file card must not change the show count", countBefore, showCount())
        assertEquals("tapping the file card must not change focus", focusedBefore, focused())
    }

    @Test
    fun tappingThePlusButtonOrTheOpenModelPillDoesNotAskForTheKeyboard() {
        clearStore()
        keyboardUp.value = false
        setComposer()
        val plus = boundsPx("attach_file")
        tapSurface(plus.center.x - boundsPx("composer_surface").left, plus.center.y - boundsPx("composer_surface").top)
        assertEquals("the + button must still fire its callback", 1, addClicks)
        assertEquals("tapping + must not ask for the keyboard", 0, showCount())
        assertTrue("tapping + must not focus the field", !focused())

        // Open the card (keyboard up) so the model pill becomes a real control; tap it.
        keyboardUp.value = true
        compose.waitForIdle()
        val before = showCount()
        val pill = boundsPx("model_picker")
        tapSurface(pill.center.x - boundsPx("composer_surface").left, pill.center.y - boundsPx("composer_surface").top)
        assertEquals("the model pill must still fire its callback", 1, modelClicks)
        assertEquals("tapping the model pill must not ask for the keyboard", before, showCount())
    }

    // ---- ChatScreen level: a new chat, an existing chat, and Back closing the keyboard -------------

    private val ime = mutableStateOf(0)
    private var screenSet = false
    private var repo: ChatRepository? = null

    private fun setChatScreen(chatId: String? = null, attachments: List<ComposerAttachment> = emptyList()) {
        if (screenSet) return
        screenSet = true
        val repository = ChatRepository(ApplicationProvider.getApplicationContext())
        repo = repository
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = chatId,
                        repository = repository,
                        onChatCreated = {},
                        onChanged = {},
                        imeOverridePx = ime.value,
                        imeTargetOverridePx = ime.value,
                        initialAttachments = attachments,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun tappingTheBoxOnANewChatFocusesAndShowsTheKeyboardAtLeftMiddleAndRight() {
        clearStore()
        ime.value = 0
        setChatScreen(chatId = null)
        val w = boundsPx("composer_surface").width
        for ((label, x) in listOf("far left" to 10f, "middle" to w / 2f, "right" to w - 10f)) {
            val before = showCount()
            tapSurface(x, 77f)
            assertTrue("new chat: a tap at the $label must focus the composer field", focused())
            assertEquals("new chat: a tap at the $label must ask the keyboard to show", before + 1, showCount())
        }
    }

    @Test
    fun tappingTheBoxInAnExistingChatFocusesAndShowsTheKeyboardAtLeftMiddleAndRight() {
        clearStore()
        ime.value = 0
        val repository = ChatRepository(ApplicationProvider.getApplicationContext())
        val chat = repository.create("My chat")
        repository.addMessage(chat.id, "user", "hello there")
        setChatScreen(chatId = chat.id)
        val w = boundsPx("composer_surface").width
        for ((label, x) in listOf("far left" to 10f, "middle" to w / 2f, "right" to w - 10f)) {
            val before = showCount()
            tapSurface(x, 77f)
            assertTrue("existing chat: a tap at the $label must focus the composer field", focused())
            assertEquals("existing chat: a tap at the $label must ask the keyboard to show", before + 1, showCount())
        }
    }

    @Test
    fun tappingTheBoxWithAnAttachmentOnANewChatFocusesAndShowsTheKeyboard() {
        clearStore()
        ime.value = 0
        setChatScreen(chatId = null, attachments = listOf(fileAttachment("att")))
        val surface = boundsPx("composer_surface")
        assertTrue("expected the tall box with the attachment", surface.height > 500f)
        val w = surface.width
        for ((label, x) in listOf("far left" to 10f, "middle" to w / 2f, "right" to w - 10f)) {
            val before = showCount()
            tapSurface(x, 360f)
            assertTrue("with an attachment: a tap at the $label must focus the composer field", focused())
            assertEquals("with an attachment: a tap at the $label must ask the keyboard to show", before + 1, showCount())
        }
    }

    @Test
    fun afterBackClosesTheKeyboardATapInTheBoxShowsItAgainWhileTheCaretStays() {
        clearStore()
        ime.value = 832 // keyboard up
        setChatScreen(chatId = null)
        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        assertTrue("typing focuses the field", focused())
        // The keyboard closes (what Back does: the IME inset goes to 0) - the field keeps its focus.
        compose.runOnUiThread { ime.value = 0 }
        compose.waitForIdle()
        assertTrue("after the keyboard closes the field must still be focused", focused())
        val before = showCount()
        val w = boundsPx("composer_surface").width
        tapSurface(10f, 77f)
        assertTrue("a tap in the box keeps the focus", focused())
        assertEquals("after Back: a tap anywhere in the box must ask the keyboard to show again", before + 1, showCount())
        assertTrue("the caret is still there while the keyboard is closed", boundsPx("composer_caret").width > 0f)
        // A tap in the middle and on the right does the same while the keyboard is still down.
        tapSurface(w / 2f, 77f)
        assertEquals("after Back: the middle tap asks again", before + 2, showCount())
        tapSurface(w - 10f, 77f)
        assertEquals("after Back: the right tap asks again", before + 3, showCount())
    }
}
