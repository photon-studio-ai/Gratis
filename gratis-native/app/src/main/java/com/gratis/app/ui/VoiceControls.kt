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
import androidx.compose.runtime.Composable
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

@Composable
fun VoiceInputButton(
    voice: VoiceController,
    onText: (String) -> Unit,
    onError: (String) -> Unit,
    prominent: Boolean = false
) {
    VoiceCaptureButton(
        voice = voice,
        onText = onText,
        onError = onError,
        icon = com.gratis.app.R.drawable.ic_voice,
        fill = if (prominent) Color(0xFFF5F5F3) else Color(0xFF323232),
        ink = if (prominent) Color(0xFF20201E) else Color(0xFFF5F5F3),
        tag = "voice_input",
        description = "Start voice input"
    )
}

@Composable
fun MicInputButton(
    voice: VoiceController,
    onText: (String) -> Unit,
    onError: (String) -> Unit
) {
    VoiceCaptureButton(
        voice = voice,
        onText = onText,
        onError = onError,
        icon = com.gratis.app.R.drawable.ic_mic,
        fill = Color(0xFF31312F),
        ink = Color(0xFFF5F5F3),
        tag = "mic_input",
        description = "Dictate message",
        circularBackground = true
    )
}

/**
 * The 36 dp dictation disc in the resting composer.
 *
 * It no longer owns the listening flag: the recording state now lives in [VoiceController], because the
 * recording row (below) has to know about it too. Tapping this disc while recording cancels, exactly as
 * before, so no behaviour is lost by moving the flag.
 */
@Composable
private fun VoiceCaptureButton(
    voice: VoiceController,
    onText: (String) -> Unit,
    onError: (String) -> Unit,
    icon: Int,
    fill: Color,
    ink: Color,
    tag: String,
    description: String,
    circularBackground: Boolean = true,
) {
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
    Box(
        modifier = Modifier
            .size(36.dp)
            .then(if (circularBackground) Modifier.clip(CircleShape).background(fill) else Modifier)
            // Rule 51: every tap in Gratis animates, so this one uses the shared helper instead of the
            // plain clickable it had before.
            .gratisTap {
                when {
                    voice.recording -> voice.cancelListening()
                    // The permission check is made HERE, inside the tap, and not as a value read during
                    // composition: checkSelfPermission is an IPC to the system's package manager, and
                    // reading it on every recomposition put a binder call on the main thread for a value
                    // that only matters at the moment of a tap (rule 55). This is where it was before the
                    // recording row was added, and it stays there.
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED -> voice.startListening(onText) { onError(it) }
                    else -> permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(icon),
            contentDescription = if (voice.recording) "Cancel voice input" else description,
            tint = ink,
            modifier = Modifier.size(20.dp)
        )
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
 * offset. When nobody is speaking the recogniser reports a low level and the bars are short; when a
 * recogniser never reports at all the bars sit at their resting height rather than pretending to move.
 *
 * IT DRAWS NO CONTAINER OF ITS OWN, ON PURPOSE. Both pictures show these controls INSIDE the composer
 * pill, which keeps its own #20201E fill, its 0.7 dp #3C3C3A outline and its 8 dp padding. Drawing a
 * second pill here would double the outline and misplace every disc, so this is exactly the 36 dp
 * controls slot the composer already has in both of its states - the discs land at x 66..164 and
 * 783..881 on their own, which is where the reference measures them.
 */
@Composable
fun VoiceRecordingRow(
    voice: VoiceController,
    onCancel: () -> Unit,
    onStop: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    val wave = voice.wave
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        // Cancel disc. Measured 36 dp, and it lands 8 dp in from the pill's inner edge because the pill
        // already applies that padding.
        RecordingDiscButton(
            onClick = onCancel,
            fill = RecordingDisc,
            tag = "voice_cancel"
        ) {
            Icon(
                painterResource(com.gratis.app.R.drawable.ic_close),
                contentDescription = "Cancel dictation",
                tint = RecordingInk,
                // Measured glyph: 11.98 dp square.
                modifier = Modifier.size(12.dp)
            )
        }
        // The gap between the X disc and the first bar is MEASURED and it is not a guess: the reference
        // leaves 63 px = 22.87 dp there, while the gap on the other side is only 35 px = 12.70 dp. So the
        // group is laid out from a measured left inset and the remaining space falls on the right, which
        // lands the 32 bars on the reference's own x 228..747; centring the group instead put it about
        // 5 dp too far left. 23 dp is that measured inset on the app's own dp grid.
        Spacer(Modifier.width(23.dp))
        // The waveform takes the rest of the row; its bars start at its left edge.
        LiveWaveform(
            levels = wave,
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .testTag("voice_waveform_live")
        )
        RecordingDiscButton(
            onClick = onStop,
            fill = RecordingDisc,
            tag = "voice_stop"
        ) {
            // Measured glyph: a white ROUNDED square 11.98 dp across, not the outlined square the
            // streaming stop uses.
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(RecordingInk)
            )
        }
        Spacer(Modifier.width(12.dp))
        RecordingDiscButton(
            onClick = onSend,
            fill = com.gratis.app.ui.theme.GratisPalette.Accent,
            tag = "voice_send"
        ) {
            Icon(
                painterResource(com.gratis.app.R.drawable.ic_send),
                contentDescription = "Send message",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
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
 * height of each bar is the amplitude sample the controller recorded for that slot, mapped onto the
 * measured live band - a resting level about 5 dp, a loud one about 25 dp - so the drawing can only ever
 * show what the microphone actually measured.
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
    androidx.compose.foundation.Canvas(modifier = modifier) {
        if (levels.isEmpty()) return@Canvas
        val barWidth = 3.dp.toPx()
        val pitch = 5.99.dp.toPx()
        val count = levels.size
        // Bars start at the canvas's left edge, because the measured 23 dp inset before the first bar is
        // already applied by the row's spacer. Left-aligned, not centred: the reference's group starts at
        // a fixed inset from the cancel disc and ends where it ends.
        val startX = barWidth / 2f
        val minHeight = 5.dp.toPx()
        val maxHeight = 25.dp.toPx()
        val centre = size.height / 2f
        val radius = barWidth / 2f
        for (i in 0 until count) {
            val level = levels[i].coerceIn(0f, 1f)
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