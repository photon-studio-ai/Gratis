// Claude-style voice composer for Android (Kotlin + Jetpack Compose).
// NO API KEY NEEDED: uses the phone's built-in speech recognizer.
//
// Setup (your AI tool can do all of this):
//  1. Change the package line below to your app's package, or match the other files.
//  2. AndroidManifest.xml:
//       <uses-permission android:name="android.permission.RECORD_AUDIO"/>
//     and directly inside <manifest> (outside <application>):
//       <queries><intent><action android:name="android.speech.RecognitionService"/></intent></queries>
//  3. build.gradle (app): implementation("androidx.compose.material:material-icons-extended")
//
// Usage:  VoiceComposer(onSend = { message -> send it })
//
// What it does: tap mic -> keyboard hides, bars move, your words appear live
// above the bar -> tap stop -> "Transcribing…" -> final text lands in the box.

package com.gratis.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.pow

private val Pill = Color(0xFF1E1E1E)
private val PillBorder = Color(0xFF2E2E2B)
private val Btn = Color(0xFF2D2D2A)
private val Fg = Color(0xFFF4F3EE)
private val Bg = Color(0xFF141413)
private val Muted = Color(0xFF8B8A85)

private enum class Mode { Idle, Recording, Transcribing }

// ---------------------------------------------------------------------------
// Speech: ONE source for both the live words and the loudness (onRmsChanged).
// Nothing else touches the microphone, so nothing can steal it and freeze the bars.
// It keeps listening across the phone's automatic pauses until the user taps stop.
// ---------------------------------------------------------------------------
private class LiveSpeech(
    private val context: Context,
    private val onLevel: (Float) -> Unit,      // 0..1 loudness
    private val onText: (String) -> Unit,      // draft text so far
    private val onFinished: (String) -> Unit,  // final text after stop()
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var stopping = false
    private var committed = ""
    private var partial = ""

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start() {
        committed = ""; partial = ""; running = true; stopping = false
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
        }
        listen()
    }

    /** User tapped stop/send: ask for the final result, with a safety timeout. */
    fun stop() {
        if (!running || stopping) return
        stopping = true
        recognizer?.stopListening()
        handler.postDelayed({ finish() }, 1500)
    }

    fun cancel() {
        running = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        recognizer?.startListening(intent)
    }

    private fun listenAgainSoon() {
        handler.postDelayed({ if (running && !stopping) listen() }, 120)
    }

    private fun finish() {
        if (!running) return
        running = false
        handler.removeCallbacksAndMessages(null)
        val text = join(committed, partial)
        recognizer?.destroy()
        recognizer = null
        onFinished(text)
    }

    private fun join(a: String, b: String) =
        listOf(a, b).filter { it.isNotBlank() }.joinToString(" ")

    private fun Bundle?.firstResult(): String =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    private val listener = object : RecognitionListener {
        override fun onRmsChanged(rmsdB: Float) {
            // typical range is about -2 (silence) to 10 (loud speech)
            onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }

        override fun onPartialResults(partialResults: Bundle?) {
            partial = partialResults.firstResult()
            onText(join(committed, partial))
        }

        override fun onResults(results: Bundle?) {
            val t = results.firstResult()
            committed = join(committed, t.ifBlank { partial })
            partial = ""
            onText(committed)
            if (stopping) finish() else listenAgainSoon()
        }

        override fun onError(error: Int) {
            if (!running) return
            // keep whatever words we already had
            committed = join(committed, partial); partial = ""
            if (stopping) { finish(); return }
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> listenAgainSoon()
                else -> finish() // a real error: hand back what we have
            }
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}

// ---------------------------------------------------------------------------
// The composer
// ---------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceComposer(
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
    onStop: () -> Unit = {},
    modelLabel: String = "Gratis 1 Medium",
    onModelClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val currentOnSend by rememberUpdatedState(onSend)

    var mode by remember { mutableStateOf(Mode.Idle) }
    var text by remember { mutableStateOf("") }
    var live by remember { mutableStateOf("") }
    var sendAfter by remember { mutableStateOf(false) }
    val level = remember { mutableStateOf(0f) } // only read inside the waveform

    val speech = remember {
        LiveSpeech(
            context,
            onLevel = { level.value = it },
            onText = { live = it },
            onFinished = { out ->
                mode = Mode.Idle
                live = ""
                if (out.isNotBlank()) {
                    text = if (text.isBlank()) out else "$text $out"
                    if (sendAfter) { currentOnSend(text.trim()); text = "" }
                }
            },
        )
    }
    DisposableEffect(Unit) { onDispose { speech.cancel() } }

    fun beginRecording() {
        focus.clearFocus()        // stops the keyboard from popping up
        keyboard?.hide()
        live = ""; level.value = 0f; sendAfter = false
        mode = Mode.Recording
        speech.start()
    }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) beginRecording()
        else Toast.makeText(context, "Microphone permission was denied.", Toast.LENGTH_SHORT).show()
    }

    fun onMicTap() {
        if (!speech.isAvailable()) {
            Toast.makeText(context, "Speech recognition is not available on this phone.", Toast.LENGTH_LONG).show()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) beginRecording() else askPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    val idle = mode == Mode.Idle
    val rec = mode == Mode.Recording

    // ------------------------------------------------------------------
    // TWO STATES, ONE CARD.
    //
    // COLLAPSED (52 dp): a single row - dark plus, "Ask Gratis", the mic, the white disc. There is
    // NO model pill here; the owner asked for it to appear only once the field is open.
    //
    // EXPANDED (52 dp + the text row): the same card grown upward. The words get their own top row
    // and the controls drop to the bottom row, where the model pill fades and scales in right next to
    // the plus. The card grows UP from the bottom of the screen, so the controls row never moves; only
    // the text row slides, which is why the text field is NOT re-created between states. A new field
    // would lose the focus that opened the card and the keyboard would close under it.
    // ------------------------------------------------------------------
    val focusRequester = remember { FocusRequester() }
    var fieldFocused by remember { mutableStateOf(false) }
    var textLines by remember { mutableStateOf(1) }
    val expanded = idle && (fieldFocused || text.isNotBlank())
    val open by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "composer open",
    )
    val fieldHeight = if (expanded) (textLines.coerceIn(1, 3) * 24).dp else 24.dp
    val cardHeight by animateDpAsState(
        // Measured on the owner's two screenshots at 1080 x 2400 px: the resting bar is 55.5 dp and the
        // open card is 103.4 dp. 79 dp is everything that is NOT the text row (14 top + 20 gap + 36
        // controls + 9 bottom), so one line of words gives 103 dp.
        targetValue = if (expanded) 79.dp + fieldHeight else 56.dp,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "composer height",
    )
    // The text row slides from the resting row up to the top of the open card and widens from
    // "after the plus / before the mic" to the card's own 14 dp inset, over the same 200 ms.
    // THE KEYBOARD CLOSING IS THE BLUR. Android hides the keyboard without taking focus away, so a
    // Back press used to leave the card open on an empty field. Once the keyboard has actually been
    // seen, its disappearance drops the focus and the card folds back to the resting row.
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            imeWasVisible = true
        } else if (imeWasVisible) {
            imeWasVisible = false
            if (text.isBlank()) focus.clearFocus()
        }
    }

    val fieldStart = (52f + (12f - 52f) * open).dp
    val fieldEnd = (100f + (12f - 100f) * open).dp
    val fieldTop = (16f + (14f - 16f) * open).dp

    Surface(
        modifier = modifier.fillMaxWidth().testTag("composer_pill"),
        shape = RoundedCornerShape(26.dp),
        color = Pill,
        border = BorderStroke(1.dp, PillBorder),
    ) {
        if (idle) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    // The whole card is a tap target for focusing the field, and every clickable node
                    // must carry a tag (TappableControlsAuditTest), so this one has its own.
                    .testTag("composer_surface")
                    .gratisTap {
                        focusRequester.requestFocus()
                        keyboard?.show()
                    }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = fieldStart, end = fieldEnd, top = fieldTop)
                        .height(fieldHeight)
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = TextStyle(color = Fg, fontSize = 16.sp),
                        cursorBrush = SolidColor(Fg),
                        maxLines = 3,
                        onTextLayout = { result -> textLines = result.lineCount },
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focusRequester)
                            .onFocusChanged { fieldFocused = it.isFocused }
                            .testTag("chat_composer"),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                if (text.isEmpty()) {
                                    Text(
                                        "Ask Gratis", color = Muted, fontSize = 16.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleButton(Icons.Filled.Add, "Add", tag = "attach_file", onClick = {})

                    // THE MODEL PILL LIVES ONLY IN THE OPEN STATE, immediately right of the plus and
                    // the same height as the circles. It fades and scales in as the card opens and
                    // leaves the same way, so the row never jumps.
                    AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.9f),
                        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.9f),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(8.dp))
                            ModelChip(modelLabel, onModelClick)
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    MicCircleButton(onClick = ::onMicTap)
                    Spacer(Modifier.width(8.dp))

                    when {
                        streaming -> CircleButton(
                            Icons.Filled.Stop, "Stop reply", primary = true, tag = "stop_stream",
                            onClick = onStop,
                        )
                        text.isBlank() -> VoiceModeDisc(onClick = ::onMicTap)
                        else -> CircleButton(
                            Icons.Filled.ArrowUpward, "Send", primary = true, tag = "send_message",
                            onClick = { currentOnSend(text.trim()); text = "" },
                        )
                    }
                }
            }
        } else {
            // Recording / transcribing: the same single-row card, with the live words above it.
            Column(Modifier.padding(6.dp)) {
                if (rec && live.isNotEmpty()) {
                    Text(
                        live, color = Muted, fontSize = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(Icons.Filled.Close, "Cancel", tag = "voice_cancel", onClick = {
                        speech.cancel(); live = ""; mode = Mode.Idle
                    })

                    Spacer(Modifier.width(8.dp))

                    Box(
                        Modifier.weight(1f).heightIn(min = 40.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (rec) {
                            Waveform(level, Modifier.fillMaxWidth().height(40.dp))
                        } else {
                            Box(Modifier.fillMaxWidth().height(40.dp), Alignment.Center) {
                                Text("Transcribing…", color = Muted, fontSize = 15.sp)
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    if (rec) {
                        CircleButton(Icons.Filled.Stop, "Stop", tag = "stop_dictation", onClick = {
                            mode = Mode.Transcribing; speech.stop()
                        })
                        Spacer(Modifier.width(8.dp))
                    }

                    CircleButton(
                        Icons.Filled.ArrowUpward, "Send", primary = true,
                        tag = "send_message", enabled = rec,
                        onClick = { sendAfter = true; mode = Mode.Transcribing; speech.stop() },
                    )
                }
            }
        }
    }
}

/**
 * Claude's white VOICE-MODE disc: a 40 dp white circle with a small dark waveform. It sits at the right of
 * the bar at rest; once the user types, it becomes the send arrow. Tapping it starts the voice input.
 */
@Composable
private fun VoiceModeDisc(onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Fg)
            .testTag("voice_mode")
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val bar = 2.dp.toPx()
            val gap = 2.6.dp.toPx()
            val widths = floatArrayOf(0.35f, 0.7f, 1f, 0.55f, 0.3f)
            val total = widths.size * bar + (widths.size - 1) * gap
            var x = (size.width - total) / 2f
            val centre = size.height / 2f
            for (w in widths) {
                val h = size.height * w
                drawRoundRect(
                    color = Bg,
                    topLeft = Offset(x, centre - h / 2f),
                    size = Size(bar, h),
                    cornerRadius = CornerRadius(bar / 2f),
                )
                x += bar + gap
            }
        }
    }
}

/** The model + effort chip, styled from the reference composer: 28 dp tall, rounded 14 dp. */
@Composable
private fun ModelChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            // Claude's chip is OUTLINED, not filled: a 1 dp border on the bar's own fill.
            .background(Btn)
            .clickable(onClick = onClick)
            .testTag("model_picker")
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MicCircleButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            // The reference draws the mic in the same dark circle as the plus, beside the white disc.
            .background(Btn)
            .testTag("mic_input")
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = androidx.compose.ui.res.painterResource(com.gratis.app.R.drawable.ic_mic),
            contentDescription = "Dictate",
            tint = Fg,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun CircleButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    ghost: Boolean = false,
    primary: Boolean = false,
    tag: String = "",
) {
    Box(
        Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(if (primary) Fg else if (ghost) Color.Transparent else Btn)
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (primary) Bg else Fg, modifier = Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------------------
// The waveform: newest bar on the right, history scrolls left, fills the width.
// It runs on its own frame clock and redraws only itself (no recomposition per
// frame). The phone reports loudness only now and then, so between reports the
// level fades out smoothly instead of freezing.
// ---------------------------------------------------------------------------
private class VoiceWaveState {
    val bars = ArrayList<Float>()
    var prevLevel = -1f
    var latest = 0f
    var smooth = 0f
    var peak = 0f
    var lastUpdateNs = 0L
    var lastPushNs = -1L
    var nowNs = 0L
}

private const val PUSH_NS = 45_000_000L
private const val MAX_BARS = 600

@Composable
private fun Waveform(level: State<Float>, modifier: Modifier = Modifier) {
    val w = remember { VoiceWaveState() }
    var frame by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now ->
                w.nowNs = now
                if (w.lastPushNs < 0) { w.lastPushNs = now; w.lastUpdateNs = now }

                val l = level.value
                if (l != w.prevLevel) { w.prevLevel = l; w.latest = l; w.lastUpdateNs = now }
                if (now - w.lastUpdateNs > 120_000_000L) w.latest *= 0.85f // fade, don't freeze

                w.smooth = if (w.latest > w.smooth) w.smooth * 0.4f + w.latest * 0.6f
                           else w.smooth * 0.75f + w.latest * 0.25f
                w.peak = maxOf(w.peak, w.smooth)

                while (now - w.lastPushNs >= PUSH_NS) {
                    w.bars.add(w.peak); w.peak = w.smooth; w.lastPushNs += PUSH_NS
                }
                if (w.bars.size > MAX_BARS) w.bars.subList(0, w.bars.size - MAX_BARS).clear()
                frame = now // the only thing that triggers a redraw
            }
        }
    }

    Canvas(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect( // soft fade at the left/right edges
                    brush = Brush.horizontalGradient(
                        0f to Color.Transparent, 0.06f to Color.Black,
                        0.98f to Color.Black, 1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
    ) {
        if (frame < 0L) return@Canvas // reading `frame` here makes this canvas redraw every frame
        val barW = 3.dp.toPx(); val gap = 2.dp.toPx(); val minH = 3.dp.toPx()
        val pitch = barW + gap
        val frac = ((w.nowNs - w.lastPushNs).toFloat() / PUSH_NS).coerceIn(0f, 1f)
        val newestX = size.width - barW + (1f - frac) * pitch
        val maxH = size.height - 8.dp.toPx()

        for (k in 0 until w.bars.size) {
            val x = newestX - k * pitch
            if (x < -pitch) break
            val v = w.bars[w.bars.size - 1 - k]
            val h = minH + v.pow(0.85f) * (maxH - minH)
            drawRoundRect(
                color = Fg,
                topLeft = Offset(x, (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f),
            )
        }
    }
}
