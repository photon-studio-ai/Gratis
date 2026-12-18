// The app's voice INPUT row and waveform, rebuilt from the owner's `voice_composer_free.dart`.
//
// The Flutter file cannot be compiled into this Kotlin app, so its drawing and behaviour are translated:
//  - ONE row, three modes: recording (X, waveform, stop, send), transcribing (X, "Transcribing...",
//    dimmed stop/send) and idle (the composer's own row);
//  - the waveform is drawn by its OWN animation clock: the newest sample enters at the RIGHT edge and
//    older bars scroll left, the bars attack/release smoothly, and when the microphone stops reporting
//    loudness they decay instead of freezing;
//  - the edges fade out, as the reference's ShaderMask does.
//
// This file owns the microphone's only visual surface; there is no second waveform or recording row
// anywhere else in the app.
package com.gratis.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.data.VoiceInputMode
import com.gratis.app.ui.theme.InterTight
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

private val RecordingDisc = Color(0xFF313131)
private val RecordingInk = Color(0xFFF5F5F3)
private val DimDisc = Color(0xFF3A3A38)
private val DimInk = Color(0xFF8A8A86)
private val TranscribingInk = Color(0xFFA8A7A2)

/**
 * The recording row, measured from the reference: X, the live waveform, the stop square and the send disc.
 * While transcribing, the middle becomes "Transcribing..." with a small arc and the right discs are dimmed.
 */
@Composable
fun VoiceInputRow(
    mode: VoiceInputMode,
    level: Float,
    onCancel: () -> Unit,
    onStop: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth().height(36.dp)) {
        DiscButton(onClick = onCancel, fill = RecordingDisc, tag = "voice_cancel") {
            Canvas(modifier = Modifier.size(14.dp)) {
                val edge = size.minDimension
                val inset = 1.4.dp.toPx()
                val stroke = 1.8.dp.toPx()
                drawLine(
                    color = RecordingInk,
                    start = Offset(inset, inset),
                    end = Offset(edge - inset, edge - inset),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = RecordingInk,
                    start = Offset(edge - inset, inset),
                    end = Offset(inset, edge - inset),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        if (mode == VoiceInputMode.TRANSCRIBING) {
            TranscribingLabel(modifier = Modifier.align(Alignment.Center))
        } else {
            MicWaveform(
                level = level,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(30.dp)
                    .testTag("voice_waveform_live")
            )
        }

        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val transcribing = mode == VoiceInputMode.TRANSCRIBING
            DiscButton(
                onClick = { if (!transcribing) onStop() },
                fill = if (transcribing) DimDisc else RecordingDisc,
                tag = "voice_stop"
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(if (transcribing) DimInk else RecordingInk)
                )
            }
            Spacer(Modifier.width(12.dp))
            // The send disc stops the take and sends in one action, as the reference's send does.
            DiscButton(
                onClick = { if (!transcribing) onSend() },
                fill = if (transcribing) DimDisc else Color(0xFFF5F5F3),
                tag = "voice_send"
            ) {
                Icon(
                    painterResource(com.gratis.app.R.drawable.ic_send),
                    contentDescription = "Send message",
                    tint = if (transcribing) DimInk else Color(0xFF20201E),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DiscButton(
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

/** "Transcribing..." with the reference's small rotating arc, skipped under reduce motion. */
@Composable
private fun TranscribingLabel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    val spin = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "transcribing")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "transcribing spin"
        ).value
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Transcribing...",
            color = TranscribingInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            modifier = Modifier.testTag("transcribing_label")
        )
        Spacer(Modifier.width(8.dp))
        Canvas(modifier = Modifier.size(16.dp)) {
            drawArc(
                color = TranscribingInk,
                startAngle = spin,
                sweepAngle = 260f,
                useCenter = false,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * The reference's waveform, translated to Compose.
 *
 * It has its OWN clock (`withFrameNanos`), so the bars move at screen rate even when the phone reports
 * loudness only a few times a second. A sample is pushed every 45 ms; the level attacks fast and releases
 * slowly; when nothing new arrives for 120 ms it decays so the row never freezes. The newest bar sits on
 * the RIGHT edge of its slot and history scrolls left, with the edges faded out.
 */
@Composable
fun MicWaveform(level: Float, modifier: Modifier = Modifier) {
    val state = remember { WaveState() }
    val currentLevel = rememberUpdatedState(level)
    LaunchedEffect(Unit) {
        var lastFrame = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (lastFrame == 0L) 0f else (now - lastFrame) / 1_000_000_000f
                lastFrame = now
                state.onFrame(now / 1_000_000_000.0, currentLevel.value, dt)
            }
        }
    }
    Canvas(modifier = modifier) {
        val brush = Brush.horizontalGradient(
            0f to Color.Transparent,
            0.06f to RecordingInk,
            0.94f to RecordingInk,
            1f to Color.Transparent
        )
        state.draw(this, brush)
    }
}

private class WaveState {
    private val barW = 3.dp
    private val gap = 2.dp
    private val pushInterval = 0.045
    private val decayAfter = 0.120
    private val minH = 3.dp
    private var levels = FloatArray(0)
    private var latest = 0.0
    private var smooth = 0.0
    private var peak = 0.06
    private var lastPush = 0.0
    private var lastSound = 0.0
    private var started = false

    fun onFrame(nowSec: Double, level: Float, dt: Float) {
        if (!started) {
            started = true
            lastPush = nowSec
            lastSound = nowSec
        }
        if (level > 0.01f) {
            latest = (level * 0.9f + latest * 0.1f).toDouble()
            lastSound = nowSec
        } else if (nowSec - lastSound > decayAfter) {
            latest *= exp(-dt / 0.12).toDouble()
        }
        // Attack fast, release slow.
        smooth = if (latest > smooth) {
            smooth + (latest - smooth) * 0.5
        } else {
            smooth + (latest - smooth) * 0.15
        }
        if (nowSec - lastPush >= pushInterval) {
            lastPush = nowSec
            peak = maxOf(smooth, peak * 0.995, 0.06)
            val normalised = (smooth / peak).coerceIn(0.0, 1.0)
            levels = levels.copyOf(levels.size + 1)
            levels[levels.size - 1] = normalised.toFloat()
        }
    }

    fun draw(scope: DrawScope, brush: Brush) {
        if (levels.isEmpty()) return
        val bar = barW.toPx()
        val pitch = bar + gap.toPx()
        val widest = (scope.size.width / pitch).toInt().coerceAtLeast(1)
        val maxH = scope.size.height - 8.dp.toPx()
        val centre = scope.size.height / 2f
        val count = minOf(levels.size, widest + 1)
        val startX = scope.size.width - bar
        val radius = CornerRadius(bar / 2f, bar / 2f)
        for (k in 0 until count) {
            val value = levels[levels.size - 1 - k].toDouble()
            val h = minH.toPx() + value.pow(0.85).toFloat() * (maxH - minH.toPx())
            val x = startX - k * pitch
            if (x < -bar) break
            scope.drawRoundRect(
                brush = brush,
                topLeft = Offset(x, centre - h / 2f),
                size = Size(bar, h),
                cornerRadius = radius
            )
        }
    }
}

@Composable
fun ReadAloudButton(text: String, onSpeak: () -> Unit) {
    if (text.isNotBlank()) {
        IconButton(onClick = onSpeak, modifier = Modifier.testTag("read_aloud")) {
            Icon(
                painterResource(com.gratis.app.R.drawable.ic_read),
                contentDescription = "Read aloud"
            )
        }
    }
}
