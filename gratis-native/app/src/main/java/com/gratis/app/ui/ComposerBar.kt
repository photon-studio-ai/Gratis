// Chat composer geometry measured from study/screenshots/01-home-empty-dark.jpg and
// study/screenshots/02-keyboard-open-dark.jpg with PIL: state A 52 dp, state B 100 dp,
// 360 dp width, 26 dp / 24 dp corner radii, 36 dp controls, 24 sp placeholder.
//
// THE TWO STATES AND THE SMOOTH OPEN ANIMATION (owner, 2026-12-17).
// He sent a screen recording of the Claude composer opening and said the animation did not match.
// The two reference pictures and that recording say the same thing, measured:
//
//   RESTING (52 dp): ONE row. plus disc at x 24..60, placeholder at 72.96, mic disc at 284..320,
//                    white voice disc at 332..368. NO model chip.
//   FOCUSED (100 dp): the SAME bottom row (plus 24, chip 68, mic 284, disc 332) plus a text row
//                    ABOVE it (24 dp of text at y 16..40), placeholder ink centred at 27.9 dp.
//
// So the composer does not "swap layouts": the controls stay on the bottom row and the card grows
// UPWARD by 48 dp, while the text field slides from the middle of the single row to its own top row
// and the model chip grows out of the plus button. Everything is driven by one 180 ms progress value,
// so nothing pops. The chip is hidden while resting: the owner's screenshot showed it in the resting
// composer, which only happened because `fieldFocused` kept the card expanded after the keyboard had
// gone; expansion is now driven by the keyboard and the draft, never by a stale focus flag.
package com.gratis.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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

// The word the recogniser is still revising, from the owner's own recording: dark grey.
private val DictationInterimInk = Color(0xFF6E6D69)

/** Claude's live transcript is MUTED GREY while dictating; it only turns white in the finished composer. */
private val DictationLiveInk = Color(0xFFA8A7A2)

// The measured resting/focused geometry, in dp. Every number is from the two reference pictures:
// card 52 / 100 tall, controls 36, text line 24, 8 dp card padding, 12 dp plus->text gap (resting)
// and 8 dp plus->chip gap (focused), 12 dp mic->voice gap, chip starts at 68 from the screen edge.
private const val RestingHeightDp = 52f
private const val FocusedBaseDp = 76f       // 16 top + 40 gap + 36 row / 8 bottom for the first line
private const val LineDp = 24f
private const val CollapsedTextStartDp = 56f // 8 pad + 36 plus + 12 gap (expanded: 8 + 6)
private const val CollapsedTextEndDp = 100f  // keeps the field clear of the mic at 284..320
private const val ComposerOpenMs = 300

/** The take card's own entry, measured at 150 ms in the owner's mic clip. */
private const val RecordingOpenMs = 150
private const val ComposerCloseMs = 240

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
    // THE TWO VOICE CONTROLS ARE TWO FEATURES (owner, 2026-12-17), never two buttons for one job:
    //  - the grey MIC dictates into the field, with live partial words and continuous listening;
    //  - the white WAVEFORM disc opens VOICE MODE: talk to the AI, it answers out loud, then listens again.
    onMicDictate: () -> Unit = {},
    onDictationStop: () -> Unit = {},
    onDictationCancel: () -> Unit = {},
    onOpenVoiceMode: () -> Unit = {},
    // The live transcript while dictating: committed words (white) and the interim words the recogniser
    // is still revising (grey), exactly the two-tone line Claude's own recording shows.
    dictationCommitted: String = "",
    dictationInterim: String = "",
    // Claude's post-stop state: the card stays up with the words and "Transcribing..." while the final
    // text is delivered, then closes. Without it the card vanished the instant stop was pressed.
    transcribing: Boolean = false,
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
    // How many lines the live transcript currently wraps to. The take card GROWS with it, exactly as the
    // owner's clip does (100 dp at one line, 150 dp at three), instead of forcing one line.
    var dictationLines by remember { mutableStateOf(1) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    // Both voice controls need the microphone permission; one helper asks at tap time and only then runs
    // the action (checkSelfPermission is an IPC, so it never runs during composition).
    val startDictation = rememberMicAction(onMicDictate, onVoiceError)
    val startVoiceMode = rememberMicAction(onOpenVoiceMode, onVoiceError)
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
    // so a live stream keeps the composer collapsed even while the field still holds focus.
    // THE FOCUS FLAG ALONE DOES NOT KEEP THE CARD OPEN ANY MORE. It used to, and that is exactly the
    // state the owner photographed: keyboard dismissed, composer still expanded with the model chip.
    // Focus still expands the card (a hardware keyboard or a JVM test has no IME), but as soon as the
    // host reports the keyboard closed on an empty draft, focus is dropped below, so the card folds back
    // to its resting 52 dp row instead of sitting half-open.
    val isExpanded = (expanded || draft.isNotEmpty() || fieldFocused) && !streaming
    // The take UI stays up while the microphone runs OR while the final text is being delivered.
    val dictating = voice.recording || transcribing
    // The corner radius used to JUMP between 26 and 24 dp in one frame; it now moves with the card.
    val corner by animateDpAsState(
        targetValue = if (isExpanded) 24.dp else 26.dp,
        animationSpec = tween(ComposerOpenMs),
        label = "composer corner"
    )
    val shape = RoundedCornerShape(corner)

    // ONE progress value drives the whole opening motion, so the field, the chip and the card cannot
    // disagree mid-animation. 0 = resting, 1 = focused.
    //
    // TIMED FROM THE OWNER'S OWN CLAUDE RECORDING, not chosen: sampling his 5.8 s clip at 10 fps shows
    // the card going 55 -> 77 -> 94 -> 102 dp over THREE frames (0.30 s) with a decelerating step, then
    // holding. The earlier 180 ms spring was "too fast" in his words, and it was: it settled in ~0.25 s
    // and arrived at a constant rate. A 300 ms FastOutSlowIn tween reproduces the measured 22/17/8 dp
    // steps, so the card leaves quickly and settles softly, in step with the keyboard.
    // THE TAKE CARD OPENS FASTER THAN THE KEYBOARD CARD. Measured on the owner's mic clip at 20 fps:
    // tapping the mic takes the card 55 -> 86 -> 98 -> 102 dp in THREE frames = 150 ms, while the
    // keyboard's own expansion in his other recording is 300 ms. Two different gestures, two different
    // speeds; using the keyboard's 300 ms here made the take feel sluggish against the clip.
    val morphMs = if (dictating) RecordingOpenMs else if (isExpanded) ComposerOpenMs else ComposerCloseMs
    val progress by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = tween(durationMillis = morphMs, easing = FastOutSlowInEasing),
        label = "composer open progress"
    )
    val activeLines = if (dictating) dictationLines else measuredLineCount
    val targetHeight = if (isExpanded) (FocusedBaseDp + activeLines * LineDp).dp else RestingHeightDp.dp
    val cardHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = tween(durationMillis = morphMs, easing = FastOutSlowInEasing),
        label = "composer card height"
    )
    // The text field's own box: it slides from the single resting row up to the focused top row and
    // narrows from 56..100 to 14..14 inside the card, exactly where the two pictures measure it.
    val fieldTop = (8f + 8f * progress).dp
    val fieldStart = (CollapsedTextStartDp + (14f - CollapsedTextStartDp) * progress).dp
    val fieldEnd = (CollapsedTextEndDp + (14f - CollapsedTextEndDp) * progress).dp
    val fieldHeight = (36f + ((activeLines * LineDp) - 36f) * progress).dp

    // HOW MANY LINES THE LIVE TRANSCRIPT NEEDS, measured against the width it will really have (the card
    // is 344 dp inside its padding and the recording field is 316 dp wide). This cannot be taken from the
    // Text's own layout: the Text sits in a box whose height we are about to grow, so its constrained
    // lineCount would always say 1 and the card would never grow. Measuring the same string separately
    // breaks that cycle, and is what makes the card reach the clip's 150 dp at three lines.
    val transcriptText = androidx.compose.ui.text.buildAnnotatedString {
        append(dictationCommitted)
        if (dictationInterim.isNotBlank()) {
            withStyle(androidx.compose.ui.text.SpanStyle(color = DictationInterimInk)) {
                append(dictationInterim)
            }
        }
        withStyle(
            androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.onSurface)
        ) { append("|") }
    }
    val transcriptMeasurer = rememberTextMeasurer()
    val transcriptWidthPx = with(insetsDensity) { 316.dp.roundToPx() }
    val measuredTranscriptLines = remember(transcriptText, transcriptWidthPx) {
        transcriptMeasurer.measure(
            text = transcriptText,
            style = ComposerText,
            constraints = Constraints(maxWidth = transcriptWidthPx)
        ).lineCount.coerceIn(1, 6)
    }
    LaunchedEffect(measuredTranscriptLines) { dictationLines = measuredTranscriptLines }

    // THE WORDS FADE IN, THEY DO NOT SNAP. The owner: "the text doesn't fade in enough smoothly like
    // Claude." Every partial/final change starts the line at 55 % opacity and settles to full in 170 ms,
    // which is the same band as the rest of the app's motion and short enough not to lag the voice.
    val transcriptAlpha = androidx.compose.animation.core.Animatable(1f)
    LaunchedEffect(transcriptText) {
        transcriptAlpha.snapTo(0.55f)
        transcriptAlpha.animateTo(1f, androidx.compose.animation.core.tween(170))
    }

    LaunchedEffect(draft) {
        if (fieldValue.text != draft) {
            fieldValue = TextFieldValue(draft, selection = TextRange(draft.length))
        }
    }
    // The keyboard has closed on an empty draft: give the focus back, so the card can rest. Keyed on
    // `expanded` and the draft, NOT on focus - otherwise this would immediately re-run and undo the tap
    // that just focused the field (which is what a JVM test does, since it can never raise an IME).
    LaunchedEffect(expanded, draft) {
        if (!expanded && draft.isEmpty() && fieldFocused) {
            focusManager.clearFocus()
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
        // guess in a button.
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
                .height(cardHeight)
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
                    // NEVER request focus while dictating: the text field is not in the composition
                    // then, and asking a FocusRequester with no attached node throws.
                    if (!dictating) {
                        focusRequester.requestFocus()
                        keyboard?.show()
                    }
                }
                .testTag("composer_pill")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // THE TEXT FIELD IS NOT RE-CREATED BETWEEN STATES. A new BasicTextField would lose focus,
                // and losing focus is what closes the keyboard that opened the card. It slides instead.
                // While dictating it is READ-ONLY but still visible in the expanded card (reference 16),
                // because the owner watches his words appear; the collapsed recording row (reference 15)
                // has no text row at all.
                val showField = !dictating
                if (showField) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = fieldStart, end = fieldEnd, top = fieldTop)
                            .height(fieldHeight)
                            .testTag("composer_text_row")
                    ) {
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
                            readOnly = voice.recording,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            modifier = Modifier
                                .fillMaxSize()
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
                                    contentAlignment = if (isExpanded) Alignment.TopStart else Alignment.CenterStart
                                ) {
                                    if (draft.isEmpty()) {
                                        // One placeholder in both states, which is what the owner's newest
                                        // screenshot shows. "Reply or hold to talk" promised a hold gesture
                                        // that no control performed; while a reply streams the words change.
                                        Text(
                                            text = if (streaming) "Reply to Gratis" else "Chat with Gratis",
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
                    }
                }

                if (dictating) {
                    // THE LIVE TRANSCRIPT, two tones, from the owner's own Claude clip: committed words
                    // are near-white, the word still being revised is dark grey, and a caret follows.
                    // It sits exactly where the composer's text sits, so the card does not move when the
                    // take starts - only its controls change.
                    if (isExpanded) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = fieldStart, end = fieldEnd, top = fieldTop)
                                .height(fieldHeight)
                                .testTag("dictation_transcript")
                        ) {
                            // THE LIVE TRANSCRIPT WRAPS AND THE CARD GROWS. Measured in the clip: 100 dp
                            // at one line, 150.6 dp at three, with a caret after the grey in-progress
                            // word. The bar character is appended inside the same annotated string, so
                            // it follows the last line wherever it wraps to.
                            Text(
                                text = transcriptText,
                                style = ComposerText,
                                modifier = Modifier.alpha(transcriptAlpha.value),
                                color = DictationLiveInk,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { result ->
                                    dictationLines = result.lineCount.coerceIn(1, 6)
                                }
                            )
                        }
                    }
                    // References 15 and 16: the recording controls sit in the SAME slot as the normal
                    // controls row. The host owns the draft: cancel restores the words from before the
                    // dictation, stop keeps everything heard.
                    if (transcribing) {
                        TranscribingRow(
                            onCancel = onDictationCancel,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                        )
                    } else {
                        VoiceRecordingRow(
                            wave = voice.wave,
                            onCancel = onDictationCancel,
                            onStop = onDictationStop,
                            // Sending straight from the recording row stops the microphone first; otherwise the
                            // recogniser would keep appending words to a draft that has already been sent.
                            onSend = {
                                voice.cancelDictation()
                                onSend()
                            },
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                        )
                    }
                } else {
                    // THE BOTTOM ROW. It is the SAME row in both states; only the chip appears beside
                    // the plus, which is why the mic and the white disc never move while the card opens.
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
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
                        // THE CHIP GROWS OUT OF THE PLUS as the keyboard comes up, instead of popping in.
                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandHorizontally(
                                expandFrom = Alignment.Start,
                                animationSpec = tween(ComposerOpenMs, easing = FastOutSlowInEasing)
                            ) + fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)),
                            exit = shrinkHorizontally(
                                shrinkTowards = Alignment.Start,
                                animationSpec = tween(ComposerCloseMs, easing = FastOutSlowInEasing)
                            ) + fadeOut(animationSpec = tween(120))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(8.dp))
                                ModelChip(preferences, onOpen = { modelMenu = true })
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        // THE GREY MIC DICTATES. It is not a second send button: it starts continuous
                        // dictation with live partial words, which is the feature the owner said was still
                        // broken.
                        ComposerMic(
                            onClick = startDictation,
                            modifier = Modifier.testTag("mic_input")
                        )
                        Spacer(Modifier.width(12.dp))
                        // THE WHITE DISC OPENS VOICE MODE (talk to the AI, it answers out loud, then it
                        // listens again). Once there is text it becomes the clay send arrow; while a reply
                        // streams it is the grey stop. Its slot never moves.
                        val hasDraft = draft.isNotBlank()
                        ComposerActionDisc(
                            streaming = streaming,
                            hasDraft = hasDraft,
                            onClick = {
                                when {
                                    streaming -> onStop()
                                    hasDraft -> onSend()
                                    else -> startVoiceMode()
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

/**
 * Ask for the microphone only at the moment of a tap, then run the action. The permission check is an
 * IPC, so doing it during composition would put a binder call on the main thread for a value that only
 * matters when the button is pressed.
 */
@Composable
private fun rememberMicAction(action: () -> Unit, onDenied: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) action() else onDenied("Microphone permission was not granted.") }
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else {
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

/**
 * The post-stop row measured from the owner's Claude clip: X on the left, "Transcribing..." with a small
 * rotating arc in the middle, and the stop and send discs GREYED because neither can act until the text is
 * delivered. It exists for about half a second and is what makes stopping feel like Claude rather than a
 * card that vanishes.
 */
@Composable
private fun TranscribingRow(onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    Box(modifier = modifier.fillMaxWidth().height(36.dp)) {
        // X: the same drawn cross the recording row uses.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(0xFF313131))
                .gratisTap(onClick = onCancel)
                .testTag("transcribing_cancel"),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.size(14.dp)) {
                val edge = size.minDimension
                val inset = 1.4.dp.toPx()
                val stroke = 1.8.dp.toPx()
                drawLine(
                    color = Color(0xFFF5F5F3),
                    start = androidx.compose.ui.geometry.Offset(inset, inset),
                    end = androidx.compose.ui.geometry.Offset(edge - inset, edge - inset),
                    strokeWidth = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFF5F5F3),
                    start = androidx.compose.ui.geometry.Offset(edge - inset, inset),
                    end = androidx.compose.ui.geometry.Offset(inset, edge - inset),
                    strokeWidth = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Transcribing...",
                color = Color(0xFFA8A7A2),
                fontFamily = InterTight,
                fontSize = 15.sp,
                modifier = Modifier.testTag("transcribing_label")
            )
            Spacer(Modifier.width(8.dp))
            val spin = if (reduceMotion) {
                0f
            } else {
                val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "transcribing")
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        animation = tween(durationMillis = 800, easing = androidx.compose.animation.core.LinearEasing),
                        repeatMode = androidx.compose.animation.core.RepeatMode.Restart
                    ),
                    label = "transcribing spin"
                ).value
            }
            androidx.compose.foundation.Canvas(modifier = Modifier.size(16.dp)) {
                drawArc(
                    color = Color(0xFFA8A7A2),
                    startAngle = spin,
                    sweepAngle = 260f,
                    useCenter = false,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.8.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                )
            }
        }
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3A3A38)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(Color(0xFF8A8A86))
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3A3A38)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(com.gratis.app.R.drawable.ic_send),
                    contentDescription = null,
                    tint = Color(0xFF8A8A86),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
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
 * The microphone disc, measured from reference 02: a 36 dp #313131 circle at x 284..320 holding the
 * mic glyph at 14.16 x 16.33 dp. It dictates into the text field; the white disc beside it sends.
 */
@Composable
private fun ComposerMic(onClick: () -> Unit, modifier: Modifier = Modifier) {
    ComposerCircle(
        onClick = onClick,
        fill = Color(0xFF313131),
        modifier = modifier
    ) {
        Icon(
            painterResource(com.gratis.app.R.drawable.ic_mic),
            contentDescription = "Dictate",
            tint = Color(0xFFF0F0EE),
            modifier = Modifier.size(17.dp)
        )
    }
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
 */
@Composable
private fun ComposerActionDisc(
    streaming: Boolean,
    hasDraft: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // THE DISC STAYS WHITE. The owner's newest Claude clip (2026-12-17, 22.0 s) shows the send button
    // in the typed state as a WHITE disc with a DARK up arrow - not the clay one older references had.
    // Only the GLYPH changes between waveform, arrow and stop square; the fill goes grey only while a
    // reply streams, so the button never changes identity, just meaning.
    val fill by animateColorAsState(
        targetValue = when {
            streaming -> Color(0xFF31312F)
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
                    tint = Color(0xFF20201E),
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

// Measured from the owner's Claude recording and reference 03 (1080x2400 px at 2.7551 px per dp):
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
