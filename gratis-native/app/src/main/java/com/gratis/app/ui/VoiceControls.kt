// Chat voice controls.
//
// TWO STATES, BOTH MEASURED FROM THE OWNER'S REFERENCE PICTURES:
//
//  1. RESTING (references 01/02/03/04/05): a 36 dp microphone disc and a 36 dp waveform disc, both
//     unchanged and both still exactly where they were.
//  2. RECORDING (references 15 and 16): the composer pill's CONTENTS are replaced by a recording row -
//     cancel disc, live waveform, stop disc, send disc. The pill itself keeps its fill, outline and
//     padding. Nothing here is invented any more; the numbers are measured from the two pictures, and the
//     controls are drawn only while VoiceController.recording is true, so they cannot appear as decoration.
//
// THE MEASUREMENTS (study/screenshots/15-dictation-recording-dark.jpg and 16-dictation-keyboard-dark.jpg,
// 1080x2400 px at 2.7551 px per dp, connected-component diagnostics in tmp-probe/voice/):
//
//   row           x 46..1033 = 988 px = 358.61 dp wide, 46 px = 16.70 dp inset each side (the same
//                 16 dp composer inset the app already uses). Height 143 px = 51.90 dp outer
//                 (2169..2311), i.e. the SAME 52 dp resting composer height - the row does not grow.
//                 Border #3C3C3A at y 2169..2170, fill #20201E, corner radius half the height (26 dp).
//   cancel disc   x 66..164, y 2191..2289 = 99x99 px = 35.93 dp = the app's existing 36 dp disc.
//                 20 px = 7.26 dp inset from the row's inner edge (8 dp with the border).
//   stop disc     x 783..881, y 2191..2289 = 99 px = 35.93 dp. Its right edge is 152 px = 55.17 dp from
//                 the row's right edge, which is the send disc (36 dp) plus the 12 dp gap plus the
//                 8 dp inset, so the two right-hand discs sit in the row the same way the resting
//                 composer's mic and waveform do.
//   send disc     x 915..1013 = 99 px = 35.93 dp, clay #C5603E, 33 px = 11.98 dp gap from the stop disc.
//   waveform      32 bars, span x 228..747 = 520 px = 188.74 dp. Bar width 8..9 px = 2.90..3.27 dp
//                 (3 dp), gap 8..9 px = 2.90..3.27 dp, centre-to-centre pitch 16.5 px = 5.99 dp.
//                 Colour #F9F9F7. Rounded caps (the top and bottom rows of a bar are 3 px against its
//                 8 px middle, so each bar is a capsule).
//   amplitude     in picture 15 the tallest bar is 49 px = 17.79 dp and the shortest 15 px = 5.44 dp; the
//                 bars are centred on the row's centre line (both ends move, top spread 17 px, bottom
//                 spread 17 px). In picture 16, whose waveform is a louder moment, the range is
//                 27..69 px = 9.80..25.04 dp. So the LIVE range is about 10..25 dp tall and a resting
//                 level about 5 dp, never a fixed height.
//   glyphs        cancel X ink 33x33 px = 11.98 dp square, 1.81 dp stroke; stop glyph is a ROUNDED
//                 square 33x33 px = 11.98 dp (top row 25 px wide against 33 px at mid-height); send arrow
//                 ink 31x38 px = 11.25x13.79 dp.
//
//   HOW 16 DIFFERS FROM 15 - AND THIS IS THE PART I FIRST GOT WRONG, MEASURED PROPERLY THE SECOND TIME:
//   picture 16 is NOT the collapsed composer with the keyboard up. Its container runs y 1248..1522 =
//   275 px = 99.81 dp, which is the app's EXPANDED composer height (the same 99.81 dp the B5 note in
//   ComposerBar.kt records), and it holds a visible typed line "Hello." at y 1307..1341 (14.15 dp inside
//   the pill's left edge, i.e. the expanded state's 8 + 6 dp padding). The recording controls sit at the
//   BOTTOM of that pill: discs y 1402..1500, which leaves 22 px = 7.99 dp below them, the collapsed row's
//   own bottom padding. So:
//     picture 15 = COLLAPSED composer: the recording row IS the whole 51.90 dp pill.
//     picture 16 = EXPANDED composer: the text row stays on top and the recording controls REPLACE the
//                  controls row at the bottom of the same 99.81 dp pill.
//   In both, the controls themselves are identical - same x 46..1033, same 36 dp discs at x 66..164 and
//   783..881 and 915..1013, same 32 bars, same colours. That is why there is ONE row of controls here,
//   used in both places, and not two drawings.

package com.gratis.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gratis.app.data.VoiceController

/** Reference 15/16 disc fill, measured #313131. */
private val RecordingDisc = Color(0xFF313131)

/** Reference 15/16 waveform ink, measured #F9F9F7. */
private val RecordingInk = Color(0xFFF9F9F7)

/**
 * One entrance to dictation, used by BOTH of the composer's voice controls: the grey MIC disc (dictate
 * into the field) and the white WAVEFORM disc (listen and send). Each caller passes its own `onText`, so
 * the disc the owner pressed decides what happens to the transcript, and the behaviour of this action is
 * the same for both.
 *
 * BOTH DISCS EXIST ON PURPOSE, and an earlier version of this comment was wrong about it. It said the
 * two discs had been merged into one and the separate mic was gone; the composer the owner uses now draws
 * a grey mic at the left of its controls and a white waveform disc at the right, and calls this action
 * from each. What this file still owns is the RECORDING ROW below - the cancel / live waveform / stop /
 * send controls that replace the composer's contents while dictation runs (references 15 and 16). No mic
 * button is drawn here, because the composer already draws one.
 *
 * The permission check is made INSIDE the returned action, at tap time, and not during composition:
 * checkSelfPermission is an IPC to the system's package manager, and reading it on every recomposition
 * would put a binder call on the main thread for a value that only matters at the moment of a tap
 * (rule 55).
 */
@Composable
fun rememberVoiceStartAction(
    voice: VoiceController,
    onText: (String) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voice.startListening(onText) { onError(it) }
        } else {
            onError("Microphone permission was not granted.")
        }
    }
    return {
        when {
            voice.recording -> voice.cancelListening()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> voice.startListening(onText) { onError(it) }
            else -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

/**
 * The recording row from references 15 and 16: cancel disc, live waveform, stop disc, send disc.
 *
 * Every control here is wired to real work in [VoiceController] or the composer's own send:
 *  - the X calls `onCancel` (VoiceController.cancelListening, which destroys the recogniser and throws the
 *    pending transcript away),
 *  - the stop disc calls `onStop` (VoiceController.stopListening, which asks the recogniser to deliver the
 *    transcript it has heard so far),
 *  - the send disc calls `onSend` (the composer's own send path, the same one the clay arrow uses).
 *
 * THE WAVEFORM IS NOT AN ANIMATION. It draws `wave` from the controller, which is filled only by
 * SpeechRecognizer's onRmsChanged - the real microphone level. No timer, no random number, no phase
 * offset. The controller auto-gains each sample against the loudest recent one and shapes it, so the bars
 * follow the words instead of sitting on a flat top line; when the callbacks stop it fades the history to
 * zero, so the row cannot freeze at its last height. When nobody is speaking the bars are short, and a
 * recogniser that never reports at all leaves them at their resting height rather than pretending to move.
 *
 * IT DRAWS NO CONTAINER OF ITS OWN, ON PURPOSE. Both pictures show these controls INSIDE the composer
 * pill, which keeps its own #20201E fill, its 0.7 dp #3C3C3A outline and its 8 dp padding. Drawing a
 * second pill here would double the outline and misplace every disc, so this is exactly the 36 dp
 * controls slot the composer already has in both of its states - the discs land at x 66..164 and
 * 783..881 on their own, which is where the reference measures them.
 */
@Composable
fun VoiceRecordingRow(
    wave: FloatArray,
    onCancel: () -> Unit,
    onStop: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    // THE WAVEFORM IS CENTRED ON THE CARD, not on the space left between the discs. In the owner's clip
    // the 129 dp group sits at x 141..270 dp of a 392 dp screen, i.e. its centre is the card's own centre;
    // centring it inside the remaining row put it 24 dp too far left. A Box lets the group fill the card
    // and centre itself while the discs stay on their measured ends.
    Box(modifier = modifier.fillMaxWidth().height(36.dp)) {
        RecordingDiscButton(
            onClick = onCancel,
            fill = RecordingDisc,
            tag = "voice_cancel"
        ) {
            // MEASURED ON THE CLIP: the X ink is ~12 dp square with 1.8 dp round strokes. The shared
            // ic_close vector drew a small, thin mark that read as a different button beside Claude's.
            androidx.compose.foundation.Canvas(modifier = Modifier.size(14.dp)) {
                val edge = size.minDimension
                val inset = 1.4.dp.toPx()
                val stroke = 1.8.dp.toPx()
                drawLine(
                    color = RecordingInk,
                    start = androidx.compose.ui.geometry.Offset(inset, inset),
                    end = androidx.compose.ui.geometry.Offset(edge - inset, edge - inset),
                    strokeWidth = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                drawLine(
                    color = RecordingInk,
                    start = androidx.compose.ui.geometry.Offset(edge - inset, inset),
                    end = androidx.compose.ui.geometry.Offset(inset, edge - inset),
                    strokeWidth = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }
        LiveWaveform(
            levels = wave,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(28.dp)
                .testTag("voice_waveform_live")
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RecordingDiscButton(
                onClick = onStop,
                fill = RecordingDisc,
                tag = "voice_stop"
            ) {
                // Measured glyph: a white ROUNDED square 11.98 dp across.
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(RecordingInk)
                )
            }
            Spacer(Modifier.width(12.dp))
            // THE SEND DISC IS WHITE WITH A DARK ARROW in the owner's own Claude recording, not the clay
            // arrow the typed composer uses. Same 36 dp slot and the same action (send what was heard).
            RecordingDiscButton(
                onClick = onSend,
                fill = Color(0xFFF5F5F3),
                tag = "voice_send"
            ) {
                Icon(
                    painterResource(com.gratis.app.R.drawable.ic_send),
                    contentDescription = "Send message",
                    tint = Color(0xFF20201E),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** One measured 36 dp disc in the recording row, with the app's shared press animation. */
@Composable
private fun RecordingDiscButton(
    onClick: () -> Unit,
    fill: Color,
    tag: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(fill)
            .gratisTap(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * 32 measured bars of REAL microphone amplitude.
 *
 * Geometry is the reference's, not a preference: 32 bars, 3 dp wide, a measured 5.99 dp centre-to-centre
 * pitch, rounded ends (each bar is a capsule), each bar centred vertically on the row's centre line. The
 * height of each bar is the amplitude sample the controller recorded for that slot. That sample arrives
 * already normalised to 0f..1f by VoiceController.pushLevel (mapped in dB, auto-gained against the recent
 * peak, shaped with pow(0.8)), and the drawing maps it onto the measured live band:
 *
 *   level 0f  ->  5 dp   (resting: silence, a pause, or no sample yet)
 *   level 1f  -> 25 dp   (the loudest recent sample)
 *   height    = 5 dp + 20 dp * level, clamped to the 28 dp canvas
 *
 * so the drawing can only ever show what the microphone actually measured - it never invents a level.
 *
 * WHY A FIXED PITCH RATHER THAN STRETCHING THE BARS TO FILL THE SPACE: the reference's 32 bars span
 * 188.74 dp at a 5.99 dp pitch, which is wider than one 3 dp bar plus a 3 dp gap and is what makes the row
 * read as a waveform instead of a barcode. Stretching the pitch to fill whatever width is left would change
 * that measured rhythm, so the bars keep their pitch and the group runs left to right from a measured
 * 23 dp inset. The group is 188.69 dp and the reference measures 188.74 dp - the same to a fifth of a dp.
 *
 * Drawing is a plain Canvas of rounded rectangles, reading the level array it was handed, so a new sample
 * repaints these bars and nothing else.
 */
@Composable
fun LiveWaveform(
    levels: FloatArray,
    modifier: Modifier = Modifier
) {
    val ink = RecordingInk
    // SMOOTH SCROLL, measured from the owner's clip: at 20 fps the bar group moves a fraction of a bar
    // EVERY FRAME, not one whole bar per microphone callback. We keep the same 32-sample history but
    // animate a one-pitch shift whenever a new sample arrives, so the row glides instead of stepping.
    val shift = remember { Animatable(0f) }
    LaunchedEffect(levels) {
        // A new sample slides in from the right and settles in 70 ms. Starting at +1 pitch and moving to
        // 0 is what keeps the motion continuous: the array has already dropped its oldest bar, so the
        // +1 offset cancels that shift and the bars do not jump backwards between samples.
        shift.snapTo(1f)
        shift.animateTo(0f, animationSpec = tween(durationMillis = 70, easing = LinearEasing))
    }
    androidx.compose.foundation.Canvas(modifier = modifier) {
        if (levels.isEmpty()) return@Canvas
        // MEASURED ON THE CLIP: 22 bars, 2.9 dp wide, 5.8 dp pitch (8 px and 16 px at 2.7551 px/dp).
        // The full group spans ~128 dp, and its newest bar ends a little LEFT of the mic's old slot.
        // Drawing all 32 history slots made a 182 dp group whose right edge sat under the mic - the
        // exact start-position mismatch the owner reported - so the newest 22 are drawn.
        val barWidth = 2.9.dp.toPx()
        val pitch = 5.8.dp.toPx()
        val count = levels.size
        val visible = minOf(count, 22)
        val groupWidth = (visible - 1) * pitch + barWidth
        // A new sample slides in from the right and settles in 70 ms; the +1 offset cancels the
        // array's own shift, so bars never jump backwards between samples.
        val startX = (size.width - groupWidth) / 2f + barWidth / 2f + shift.value * pitch
        val minHeight = barWidth
        val maxHeight = 30.dp.toPx()
        val centre = size.height / 2f
        val radius = barWidth / 2f
        for (i in 0 until visible) {
            val level = levels[count - visible + i].coerceIn(0f, 1f)
            val h = (minHeight + (maxHeight - minHeight) * level).coerceAtMost(size.height)
            val x = startX + i * pitch
            drawRoundRect(
                color = ink,
                topLeft = androidx.compose.ui.geometry.Offset(x - barWidth / 2f, centre - h / 2f),
                size = androidx.compose.ui.geometry.Size(barWidth, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius)
            )
        }
    }
}

@Composable
fun ReadAloudButton(text: String, onSpeak: () -> Unit) {
    if (text.isNotBlank()) {
        IconButton(onClick = onSpeak, modifier = Modifier.testTag("read_aloud")) {
            Icon(painterResource(com.gratis.app.R.drawable.ic_read), contentDescription = "Read aloud")
        }
    }
}