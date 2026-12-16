// Chat composer geometry measured from study/screenshots/01-home-empty-dark.jpg and
// study/screenshots/02-keyboard-open-dark.jpg with PIL: state A 52 dp, state B 100 dp,
// 360 dp width, 26 dp / 24 dp corner radii, 36 dp controls, 24 sp placeholder.
package com.gratis.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.ProviderCatalog
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.InterTight
import com.gratis.app.ui.theme.ComposerText
import com.gratis.app.ui.theme.InterfaceLetterSpacingEm

private val ComposerFill = Color(0xFF20201E)
private val ComposerBorder = Color(0xFF3C3C3A)
private val PlusFill = Color(0xFF323232)
private val ChipFill = Color(0xFF2F2F2D)
private val VoiceFill = Color(0xFFF5F5F3)
private val PlaceholderInk = Color(0xFF969590)
private val MutedInk = Color(0xFFAAA9A4)

@Composable
internal fun GratisComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    streaming: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onPickFile: () -> Unit,
    onPickImage: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
    preferences: NativePreferences,
    voice: VoiceController,
    onVoiceText: (String) -> Unit,
    onVoiceError: (String) -> Unit,
    expanded: Boolean,
    projectName: String = "None",
    projects: List<ProjectChoice> = emptyList(),
    onSelectProject: (String?) -> Unit = {},
    // The owner's new-chat recording shows what happens when a new chat is created: the composer takes
    // focus and the keyboard comes up, so the user can start typing at once. A one-shot flag, cleared by
    // onAutoFocusDone so returning to the chat later does not steal focus again.
    autoFocus: Boolean = false,
    onAutoFocusDone: () -> Unit = {}
) {
    var addMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var webSearchEnabled by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    var fieldValue by remember { mutableStateOf(TextFieldValue(draft, selection = TextRange(draft.length))) }
    var measuredLineCount by remember { mutableStateOf(1) }
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    // ONE voice action for the composer's single right-hand disc: it starts dictation (after the
    // microphone-permission check). See VoiceControls.kt for why the old separate MIC disc is gone.
    val startVoice = rememberVoiceStartAction(voice, onVoiceText, onVoiceError)
    // One-shot autofocus for a brand-new chat: focus the field and raise the keyboard, exactly as the
    // owner's new-chat recording shows. Keyed on the flag so it runs once and never on re-entry.
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focusRequester.requestFocus()
            keyboard?.show()
            onAutoFocusDone()
        }
    }
    // C1. ONE source for the keyboard, taken once here and nowhere else: the larger of the IME inset
    // and the navigation bar inset (Insets.kt). The Scaffold above no longer carries the IME inset
    // (GratisApp.kt) and the old extra 16 dp that used to stack on top of it is gone, so one keyboard
    // event moves the composer exactly once, with the keyboard's own animation, and the composer still
    // clears the gesture bar when the keyboard is closed.
    val insetsDensity = LocalDensity.current
    val bottomInset = with(insetsDensity) {
        composerBottomInsetPx(
            WindowInsets.ime.getBottom(this),
            WindowInsets.navigationBars.getBottom(this)
        ).toDp()
    }
    // B5. Reference 04 is a reply arriving and its composer is ONE resting row with the grey stop disc,
    // so a live stream keeps the composer collapsed even while the field still holds focus: an expanded
    // card measured 99.81 dp against the reference's 51.90 dp.
    val isExpanded = (expanded || draft.isNotEmpty() || fieldFocused) && !streaming
    val shape = RoundedCornerShape(if (isExpanded) 24.dp else 26.dp)

    LaunchedEffect(draft) {
        if (fieldValue.text != draft) {
            fieldValue = TextFieldValue(draft, selection = TextRange(draft.length))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomInset)
            .testTag("composer_bottom_inset")
    ) {
        // THE RECORDING CONTROLS (references 15 and 16), NOW BUILT ON PURPOSE.
        //
        // History, so nobody undoes it again: I had invented a "Listening..." pill above this composer and
        // the owner told me to stop adding things by myself, so it was deleted and this comment said the
        // reference's panel stays unbuilt until he asks. He has now asked. The controls are built in
        // ui/VoiceControls.kt from the two pictures' own measurements, and they are driven by
        // VoiceController.recording - a real flag set by SpeechRecognizer's callbacks - not by a local
        // guess in a button. There is no invented text anywhere in them: only the measured cancel disc, the
        // real-amplitude waveform, the stop disc and the send disc.
        //
        // WHERE THEY GO, AND WHY IT IS NOT A PANEL OF THEIR OWN: in both pictures the controls sit INSIDE
        // the composer pill, which keeps its own fill #20201E, its 0.7 dp #3C3C3A outline and its 8 dp
        // padding. Reference 15 is the collapsed pill, so the controls ARE its single row; reference 16 is
        // the expanded pill, so its text row stays and the controls take the bottom row. That is why there
        // is one VoiceRecordingRow below, dropped into the two places a row already exists, and no second
        // container.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(175))
                .clip(shape)
                .background(ComposerFill)
                .border(0.7.dp, ComposerBorder, shape)
                // Rule 51: this used indication = null, so tapping the composer to start typing showed
                // nothing at all. gratisTap gives the same press scale as every other tap and still runs
                // the focus request on release, so typing starts exactly when it did before.
                //
                // The guard is real, not defensive noise: while the collapsed composer is RECORDING
                // (reference 15) the text field is not in the composition, so there is no node for the
                // focus requester to act on and requesting focus would be meaningless. The press
                // animation still plays - the tap simply has nothing to focus until dictation ends.
                .gratisTap {
                    if (isExpanded || !voice.recording) {
                        focusRequester.requestFocus()
                        keyboard?.show()
                    }
                }
                .padding(
                    start = 8.dp,
                    end = 8.dp,
                    top = if (isExpanded) 16.dp else 8.dp,
                    bottom = 8.dp
                )
                .testTag("composer_pill"),
            verticalArrangement = Arrangement.spacedBy(if (isExpanded) 16.dp else 0.dp)
        ) {
            // Reference 15: collapsed and recording, so the controls replace the whole row.
            if (voice.recording && !isExpanded) {
                VoiceRecordingRow(
                    voice = voice,
                    // Cancel simply ends the dictation. The pill's own tap handler is what restores the
                    // keyboard and focus, and it is guarded above so it cannot request focus while the
                    // text field is absent from the composition.
                    onCancel = { voice.cancelListening() },
                    onStop = { voice.stopListening() },
                    onSend = onSend
                )
            } else {
                // One persistent BasicTextField stays in the same composition position in both states.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isExpanded) 6.dp else 0.dp)
                        .requiredHeight(if (isExpanded) (measuredLineCount * 24f).dp else 36.dp)
                        .testTag("composer_text_row"),
                    verticalAlignment = if (isExpanded) Alignment.Top else Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    if (!isExpanded) {
                        AddFilesButton(
                            expanded = addMenu,
                            setExpanded = { addMenu = it },
                            onPickFile = onPickFile,
                            onPickImage = onPickImage,
                            onTakePhoto = onTakePhoto
                        )
                        // B5 follow-up: reference 05 and 04 both start the placeholder at 72.96 dp, and this
                        // gap was 8 dp, which started it at 68.96 dp. It is 12 dp now.
                        Spacer(Modifier.width(12.dp))
                    }
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = {
                            fieldValue = it
                            onDraftChange(it.text)
                        },
                        onTextLayout = { result: TextLayoutResult ->
                            measuredLineCount = result.lineCount.coerceIn(1, 6)
                        },
                        singleLine = !isExpanded,
                        maxLines = if (isExpanded) 6 else 1,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .focusRequester(focusRequester)
                            .onFocusChanged {
                                fieldFocused = it.isFocused
                                if (it.isFocused) keyboard?.show()
                            }
                            .testTag("chat_composer"),
                        textStyle = ComposerText.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.onSurface),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (draft.isEmpty()) {
                                    // B5. Reference 05 (a finished reply) reads "Reply or hold to talk" in a chat;
                                    // reference 02/03 keep "Chat with Gratis" for the focused card; reference 04
                                    // reads "Reply to Gratis" while the answer is still arriving.
                                    Text(
                                        text = when {
                                            streaming -> "Reply to Gratis"
                                            isExpanded -> "Chat with Gratis"
                                            else -> "Reply or hold to talk"
                                        },
                                        color = PlaceholderInk,
                                        style = ComposerText,
                                        modifier = Modifier.testTag("composer_placeholder"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    if (!isExpanded) {
                        // ONE DISC ON THE RIGHT. The owner's newer Claude recording shows a single white
                        // waveform disc at the right of the resting composer; the previous layout carried
                        // a separate dark MIC disc beside the waveform ("there are two voice buttons").
                        // This is the same disc as the expanded state uses: waveform when empty, clay send
                        // arrow when there is text, grey stop while a reply streams. Its touch target is
                        // still 36 dp at x 332..368 dp, the measured slot.
                        val restingDraft = draft.isNotBlank()
                        ComposerActionDisc(
                            streaming = streaming,
                            hasDraft = restingDraft,
                            onClick = {
                                when {
                                    streaming -> onStop()
                                    restingDraft -> onSend()
                                    else -> startVoice()
                                }
                            },
                            modifier = Modifier.testTag(
                                when {
                                    streaming -> "stop_stream"
                                    restingDraft -> "send_message"
                                    else -> "voice_waveform"
                                }
                            )
                        )
                    }
                }
            }

            // Reference 16: expanded pill. The text row above stays, and the controls replace the
            // bottom row - the same slot, the same 36 dp discs, the same measured offsets.
            if (isExpanded) {
                if (voice.recording) {
                    VoiceRecordingRow(
                        voice = voice,
                        onCancel = {
                            voice.cancelListening()
                            focusRequester.requestFocus()
                        },
                        onStop = { voice.stopListening() },
                        onSend = onSend
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .testTag("composer_controls_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        AddFilesButton(
                            expanded = addMenu,
                            setExpanded = { addMenu = it },
                            onPickFile = onPickFile,
                            onPickImage = onPickImage,
                            onTakePhoto = onTakePhoto
                        )
                        Spacer(Modifier.width(8.dp))
                        // The chip is NOT weighted on purpose. With a second `Spacer(Modifier.weight(1f))`
                        // in this row, a `weight(1f, fill = false)` chip would be capped at its share —
                        // (344 - 124) / 2 = 110 dp — while its content needs 176.8 dp (measured: 14 + 95.9
                        // for "Gemini 2.0 Flash" + 6 + 46.9 for "Medium" + 14 at 13 sp), so the model name
                        // would be ellipsised on a full-width screen. Wrapping the chip and letting the
                        // weighted Spacer absorb the slack gives the same flush-right row (mic 284..320,
                        // 12 dp gap, send 332..368, all measured from reference 02) and keeps the effort word
                        // uncut.
                        ModelChip(preferences, onOpen = { modelMenu = true })
                        Spacer(Modifier.weight(1f))
                        // NO SEPARATE MIC DISC ANY MORE: the single right-hand disc is the voice control
                        // when the draft is empty, and it morphs into the clay send arrow as soon as there
                        // is text. The owner's newer Claude recording shows exactly this one disc.
                        // Three states, each measured: an empty draft shows the white waveform circle
                        // (reference 02 focused, 05 after a reply), typed text shows the clay arrow
                        // (reference 03, #C5613F measured), and a reply still arriving shows the grey stop
                        // circle with a white square outline (reference 04, #313131 measured). The slot is
                        // always the same 36 dp at x 332..368, so only the fill and the glyph change.
                        val hasDraft = draft.isNotBlank()
                        // THE DISC MORPHS, IT NO LONGER SNAPS. The owner pointed at exactly this: "The
                        // right one animates to the send button when I write something in the keyboard."
                        // Before this it was a hard `when` swap - the glyph and the fill both jumped in one
                        // frame, which is why the composer felt static next to the reference.
                        //
                        // Now the FILL crossfades white -> clay -> grey and the GLYPH scales and fades
                        // through the change, both inside the app's one motion language (rules 51/56).
                        // The test tag stays on the outer disc and changes with the state immediately, so
                        // the tests still match exactly one node: the animation happens strictly inside it,
                        // which is why AnimatedContent here cannot make onNodeWithTag see two nodes.
                        ComposerActionDisc(
                            streaming = streaming,
                            hasDraft = hasDraft,
                            onClick = {
                                when {
                                    streaming -> onStop()
                                    hasDraft -> onSend()
                                    // An empty draft must never SEND. The tap starts dictation instead,
                                    // which is what the waveform glyph means.
                                    else -> startVoice()
                                }
                            },
                            modifier = Modifier.testTag(
                                when {
                                    streaming -> "stop_stream"
                                    hasDraft -> "send_message"
                                    else -> "voice_waveform"
                                }
                            )
                        )
                    }
                }
            }
        }
    }

    if (addMenu) {
        AddToChatSheet(
            webSearchEnabled = webSearchEnabled,
            onWebSearchChange = { webSearchEnabled = it },
            projectName = projectName,
            projects = projects,
            onSelectProject = { chosen -> onSelectProject(chosen) },
            onDismiss = { addMenu = false },
            onTakePhoto = { addMenu = false; onTakePhoto() },
            onPickImage = { addMenu = false; onPickImage() },
            onPickFile = { addMenu = false; onPickFile() }
        )
    }
    if (modelMenu) {
        ModelPickerSheet(
            preferences = preferences,
            onDismiss = { modelMenu = false }
        )
    }
}

@Composable
private fun ComposerCircle(
    onClick: () -> Unit,
    fill: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(fill)
            .gratisTap(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * The composer's right-hand disc, with the three states the reference shows.
 *
 * EMPTY draft: a white disc carrying the five-bar WAVEFORM glyph (reference 02/05).
 * TYPED draft: a CLAY disc carrying the up ARROW (reference 03).
 * REPLY STREAMING: a grey disc carrying the white stop square (reference 04).
 *
 * IT ANIMATES BETWEEN THEM. The fill colour crossfades and the glyph scales up as it arrives while the old
 * one scales down and fades, so typing a character reads as the button transforming rather than flickering.
 * The owner asked for exactly this. Both numbers live in the spec objects below, and the duration sits in
 * the 120-220 ms band rule 56 sets.
 *
 * WHY THE GLYPHS ARE SIZED TO THEIR INK: ic_voice and ic_send were both redrawn so their ink fills the view
 * box, which means the box size IS the ink size. Those ink sizes are measured from the reference pictures,
 * so the caller passes the measured number and nothing has to remember a factor.
 */
@Composable
private fun ComposerActionDisc(
    streaming: Boolean,
    hasDraft: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fill by animateColorAsState(
        targetValue = when {
            streaming -> Color(0xFF31312F)
            hasDraft -> GratisPalette.Accent
            else -> Color(0xFFF5F5F3)
        },
        animationSpec = tween(ComposerMorphMs),
        label = "composer disc fill"
    )
    val state = when {
        streaming -> ComposerDiscState.STOPPING
        hasDraft -> ComposerDiscState.SENDING
        else -> ComposerDiscState.RESTING
    }
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(fill)
            .gratisTap(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                (
                    fadeIn(animationSpec = tween(ComposerMorphMs)) +
                        scaleIn(initialScale = ComposerMorphStartScale, animationSpec = tween(ComposerMorphMs))
                    ).togetherWith(
                    fadeOut(animationSpec = tween(ComposerMorphOutMs)) +
                        scaleOut(targetScale = ComposerMorphStartScale, animationSpec = tween(ComposerMorphOutMs))
                )
            },
            // Centred so the old and new glyphs stay on the disc's centre during the crossfade instead of
            // snapping to the top-left of a temporarily larger box.
            contentAlignment = Alignment.Center,
            label = "composer glyph morph"
        ) { shown ->
            when (shown) {
                ComposerDiscState.STOPPING -> Icon(
                    painterResource(com.gratis.app.R.drawable.ic_stop_outline),
                    contentDescription = "Stop reply",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                ComposerDiscState.SENDING -> Icon(
                    painterResource(com.gratis.app.R.drawable.ic_send),
                    contentDescription = "Send message",
                    tint = Color.White,
                    // 11.98 dp is the measured arrow ink height in reference 03.
                    modifier = Modifier.size(ComposerSendInkDp)
                )
                ComposerDiscState.RESTING -> Icon(
                    painterResource(com.gratis.app.R.drawable.ic_voice),
                    contentDescription = "Voice input",
                    tint = Color(0xFF20201E),
                    // 18.15 dp is the measured waveform ink in the owner's own recording.
                    modifier = Modifier.size(ComposerVoiceInkDp)
                )
            }
        }
    }
}

private enum class ComposerDiscState { RESTING, SENDING, STOPPING }

// Measured from the owner's Claude recording and reference 03 (1080x2400 px at 2.7551 px per dp).
private val ComposerVoiceInkDp = 18.15.dp
private val ComposerSendInkDp = 11.98.dp
private const val ComposerMorphMs = 180
private const val ComposerMorphOutMs = 90
private const val ComposerMorphStartScale = 0.55f

@Composable
private fun AddFilesButton(
    expanded: Boolean,
    setExpanded: (Boolean) -> Unit,
    onPickFile: () -> Unit,
    onPickImage: () -> Unit,
    onTakePhoto: () -> Unit
) {
    ComposerCircle(
        onClick = { setExpanded(true) },
        fill = PlusFill,
        modifier = Modifier.testTag("attach_file")
    ) {
        Icon(
            painterResource(com.gratis.app.R.drawable.ic_plus),
            contentDescription = "Add attachment",
            tint = Color(0xFFF5F5F3),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun ModelChip(preferences: NativePreferences, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val option = ProviderCatalog.modelOption(preferences.selectedProvider(), preferences.selectedModel())
    val displayName = option?.displayName ?: preferences.selectedModel()
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(ChipFill)
            .gratisTap(onClick = onOpen)
            .padding(horizontal = 14.dp)
            .testTag("model_picker"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            displayName,
            color = Color(0xFFF5F5F3),
            fontFamily = InterTight,
            fontSize = 13.sp,
            // Tracking is the measured interface token, +0.02 em, not 0. In 02-keyboard-open-dark.jpg the
            // chip label "Haiku 5.5 Medium" measures 288 px wide and 26 px of cap ink, which at the
            // reference 2.755 px per dp is 104.54 dp by 9.44 dp. Measured against this project's own
            // fonts-source/inter_tight.woff2 that string is 7.7378 em of advance, and 8.0578 em with the
            // token, so 13 sp renders 104.75 dp with tracking and 100.59 dp without: the reference shows
            // the token, and removing it (the previous letterSpacing = 0.sp) shrank this label by 4.2 %.
            // The size itself stays 13 sp because 26 px of cap ink is 9.44 dp and 9.44 / 0.7275 em of cap
            // height is 12.97 sp.
            letterSpacing = (13f * InterfaceLetterSpacingEm).sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            // wrapContentWidth(unbounded = true) is the fix for the false overflow flag, and the reason is
            // in the framework rather than in this file. TextLayoutResult.didOverflowWidth is literally
            // "size.width < multiParagraph.width" (ui-text 1.7.5, TextLayoutResult.kt:344), and
            // MultiParagraph.width is not an ink measurement at all: MultiParagraph.layout() assigns it
            // from its own constraint, "this.width = constraints.maxWidth.toFloat()"
            // (MultiParagraph.kt:371). Foundation's TextDelegate gives the paragraph either the bounded row
            // width or Constraints.Infinity, chosen by "widthMatters && constraints.hasBoundedWidth"
            // (TextDelegate.kt:161-166). Measured inside the row, the paragraph was therefore laid out
            // against the row's width while the box handed back was this label's own smaller advance, so
            // the flag read true although every glyph was drawn (lineCount = 1, lineEnd = 16). Measured
            // unbounded, the paragraph is laid out at its own intrinsic width, so the box and the
            // paragraph carry the same number on every pass and the flag cannot flip. No weight is used on
            // purpose: a weight would hand the label a share of the row instead of its own advance. Worst
            // case in ProviderCatalog is "Llama 3.1 8B Instruct" at 8.8584 em, 115.2 dp at 13 sp, so the
            // chip is 14 + 115 + 6 + 47 + 14 = 196 dp inside the 220 dp the controls row leaves for it.
            modifier = Modifier.wrapContentWidth(unbounded = true).testTag("model_chip_name")
        )
        Spacer(Modifier.width(6.dp))
        Text(
            preferences.effort().replaceFirstChar { it.uppercase() },
            color = MutedInk,
            fontFamily = InterTight,
            fontSize = 13.sp,
            // Same measured token: "Medium" is 3.4888 em, so 13 sp plus 0.02 em renders the 46.91 dp the
            // reference chip shows for the effort word.
            letterSpacing = (13f * InterfaceLetterSpacingEm).sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag("model_chip_effort")
        )
    }
}
