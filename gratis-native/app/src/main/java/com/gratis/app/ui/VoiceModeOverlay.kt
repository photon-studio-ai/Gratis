package com.gratis.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gratis.app.data.VoicePhase
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.InterTight
import com.gratis.app.ui.theme.SourceSerif
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Gratis voice mode.
//
// One full-screen page shown over the chat when the owner taps the white voice disc. It is a reading
// surface, not a second chat: the orb answers his voice with the real amplitude the controller publishes,
// the status line says what the app is doing, and the one control ends the session. Nothing here invents a
// sample, a level or a word - every number drawn below comes from the wave array and the phase handed in.

private val VoicePage = Color(0xFF0B0B0B)
private val VoiceInk = Color(0xFFFFFFFF)
private val VoiceMuted = Color(0xFFA8A7A2)
private val VoiceGlow = Color(0xFFDB6B4A)

private const val OrbDiameterDp = 260f
private const val GlowRadiusDp = 130f
private const val BarCount = 32
private const val BarInnerDp = 84f
private const val MinBarDp = 4f
private const val MaxBarDp = 20f
private const val ArcRadiusDp = 122f

private val RingRadiiDp = floatArrayOf(54f, 76f, 116f)
private val DegreesToRadians = (PI / 180.0).toFloat()

// An unspecified centre and radius make the gradient resolve against the draw bounds, so the glow stays
// centred on the orb even if a small screen clamps the canvas narrower than 260 dp.
private val VoiceGlowBrush = Brush.radialGradient(
    colors = listOf(VoiceGlow.copy(alpha = 0.34f), VoiceGlow.copy(alpha = 0.12f), Color.Transparent),
    center = Offset.Unspecified,
    radius = Float.POSITIVE_INFINITY
)

/**
 * The full-screen voice page.
 *
 * It sits in a [Dialog] with a non-default width and with [DialogProperties.decorFitsSystemWindows] off so
 * the page can paint #0B0B0B behind the system bars while its content is padded back out of them. Back and
 * an outside tap both dismiss through [onClose].
 *
 * The orb is live: [wave] holds 32 real 0..1 samples from the microphone, its mean drives the clay glow and
 * each sample drives one radial bar. A silent input leaves the bars at their 4 dp resting length; the shapes
 * never randomise or scroll.
 *
 * Reduce motion is honoured for every animation here. The two infinite ones are only created while their
 * phase needs them, so a listening screen is not paying for a breathing glow it cannot show.
 */
@Composable
internal fun VoiceModeOverlay(
    phase: com.gratis.app.data.VoicePhase,
    wave: FloatArray,
    heard: String,
    reply: String,
    error: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    // Read once: Android's animator scale is the system's reduce-motion switch, and it does not change
    // while one overlay is open in practice.
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }

    // Entrance: a 200 ms fade of the whole page, because a hard cut from the composer reads as a glitch.
    val entrance = remember { Animatable(0f) }
    // Entrance: the orb settles in from 0.92 with a spring, so it feels placed rather than switched on.
    val orbEntrance = remember { Animatable(0.92f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) entrance.snapTo(1f) else entrance.animateTo(1f, tween(200, easing = LinearEasing))
    }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) orbEntrance.snapTo(1f)
        else orbEntrance.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f))
    }

    // Speaking: a 900 ms breath on the glow only, so the page shows the app is talking without moving the
    // text he is reading. Skipped entirely under reduce motion.
    val breath = if (phase == VoicePhase.SPEAKING && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "voice speaking breath")
        transition.animateFloat(
            initialValue = 0.93f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "voice glow breathing"
        )
    } else {
        null
    }

    // Thinking: one thin arc turning once every 800 ms, the cheapest honest sign of waiting. It stays
    // still when the system asks for reduced motion.
    val arcSpin = if (phase == VoicePhase.THINKING && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "voice thinking arc")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "voice arc rotation"
        )
    } else {
        null
    }

    // Copy the published samples once per new array, so the draw pass only reads them.
    val samples = remember(wave) {
        val copy = FloatArray(BarCount)
        for (i in 0 until BarCount) {
            copy[i] = if (i < wave.size) wave[i].coerceIn(0f, 1f) else 0f
        }
        copy
    }
    // The glow radius follows the mean of the real samples; an empty wave means a resting orb.
    val level = remember(samples) {
        var total = 0f
        for (i in samples.indices) total += samples[i]
        (total / BarCount).coerceIn(0f, 1f)
    }

    val density = LocalDensity.current
    val ringStroke = remember(density) { Stroke(width = with(density) { 1.dp.toPx() }) }
    val arcStroke = remember(density) {
        Stroke(width = with(density) { 1.8.dp.toPx() }, cap = StrokeCap.Round)
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(entrance.value)
                .background(VoicePage)
                .systemBarsPadding()
                .testTag("voice_mode_overlay")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 30.dp, end = 30.dp, top = 58.dp, bottom = 124.dp)
            ) {
                val viewport = maxHeight
                // Scrollable only when the phone is short or turned sideways; when it fits, the column
                // still fills the viewport and centres under the orb.
                Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewport),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Canvas(modifier = Modifier.size(OrbDiameterDp.dp).scale(orbEntrance.value)) {
                            val centre = Offset(size.width / 2f, size.height / 2f)
                            val unit = size.minDimension / OrbDiameterDp
                            val glowScale = (0.58f + 0.42f * level) * (breath?.value ?: 1f)
                            withTransform({
                                scale(scaleX = glowScale, scaleY = glowScale, pivot = centre)
                            }) {
                                drawCircle(
                                    brush = VoiceGlowBrush,
                                    radius = GlowRadiusDp * unit,
                                    center = centre
                                )
                            }
                            for (i in RingRadiiDp.indices) {
                                drawCircle(
                                    color = VoiceInk.copy(alpha = 0.12f),
                                    radius = RingRadiiDp[i] * unit,
                                    center = centre,
                                    style = ringStroke
                                )
                            }
                            for (i in 0 until BarCount) {
                                val angle = (i * 360f / BarCount - 90f) * DegreesToRadians
                                val dirX = cos(angle)
                                val dirY = sin(angle)
                                val inner = BarInnerDp * unit
                                val outer = inner + (MinBarDp + (MaxBarDp - MinBarDp) * samples[i]) * unit
                                drawLine(
                                    color = VoiceInk.copy(alpha = 0.9f),
                                    start = Offset(centre.x + dirX * inner, centre.y + dirY * inner),
                                    end = Offset(centre.x + dirX * outer, centre.y + dirY * outer),
                                    strokeWidth = 3f * unit,
                                    cap = StrokeCap.Round
                                )
                            }
                            if (phase == VoicePhase.THINKING) {
                                val radius = ArcRadiusDp * unit
                                drawArc(
                                    color = GratisPalette.Accent,
                                    startAngle = -90f + (arcSpin?.value ?: 0f),
                                    sweepAngle = 78f,
                                    useCenter = false,
                                    topLeft = Offset(centre.x - radius, centre.y - radius),
                                    size = Size(radius * 2f, radius * 2f),
                                    style = arcStroke
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = when (phase) {
                                VoicePhase.LISTENING -> "Listening…"
                                VoicePhase.THINKING -> "Thinking…"
                                VoicePhase.SPEAKING -> "Speaking…"
                                VoicePhase.UNAVAILABLE -> "Microphone unavailable"
                            },
                            color = VoiceMuted,
                            fontSize = 15.sp,
                            fontFamily = InterTight,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("voice_mode_status")
                        )

                        if (heard.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = heard,
                                color = VoiceInk,
                                fontSize = 20.sp,
                                lineHeight = 27.sp,
                                fontFamily = InterTight,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (reply.isNotBlank()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = reply,
                                color = VoiceMuted,
                                fontSize = 16.5f.sp,
                                lineHeight = 23.sp,
                                fontFamily = SourceSerif,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (error.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = error,
                                color = GratisPalette.Accent,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontFamily = InterTight,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Top left: one 48 dp target, drawn as a real X so it needs no icon font.
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 10.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = "Close voice mode" }
                    .testTag("voice_mode_dismiss"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val edge = size.minDimension
                    val inset = 1.5.dp.toPx()
                    val stroke = 1.8.dp.toPx()
                    drawLine(
                        color = VoiceInk,
                        start = Offset(inset, inset),
                        end = Offset(edge - inset, edge - inset),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = VoiceInk,
                        start = Offset(edge - inset, inset),
                        end = Offset(inset, edge - inset),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Bottom: the one way out. A 64 dp clay disc with the word End beneath it, as the brief asks.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(GratisPalette.Accent)
                        .clickable(onClick = onClose)
                        .semantics { contentDescription = "End voice mode" }
                        .testTag("voice_mode_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(14.dp)) {
                        drawRect(color = VoiceInk)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "End",
                    color = VoiceMuted,
                    fontSize = 13.sp,
                    fontFamily = InterTight
                )
            }
        }
    }
}
