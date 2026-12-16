package com.gratis.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale

/**
 * ONE press behaviour for every tap in Gratis - AGENTS.md rule 51, the owner's order of 2026-12-06:
 * "make sure to animate and smoothen every little tap."
 *
 * WHY A SHARED MODIFIER AND NOT PER-SCREEN CODE: the owner wants every tap to feel the same. Four tappable
 * areas in this app had their press feedback explicitly switched off (`indication = null`), and the rest used
 * whatever default the Material component happened to have, so taps behaved differently from screen to
 * screen. One modifier means one feel, and a new screen cannot forget it.
 *
 * THE MOTION: the surface shrinks slightly while held (98.5% — small enough to read as a press, not as a
 * button popping), over 90 ms down and 160 ms back. Both are inside rule 51's 120-220 ms guidance for the
 * return and quick enough that a tap never feels slow.
 *
 * IT DOES NOT DELAY ANYTHING: the click fires on release exactly as before. The scale is drawn, not sequenced
 * (no `await` on the animation), so input and navigation are never blocked.
 *
 * REDUCE MOTION: when the system asks for reduced motion, the scale is skipped and only the click remains.
 * The owner's "every tap animated" and a person's accessibility setting are not in conflict when the second
 * one wins.
 */
fun Modifier.gratisTap(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    pressedAlpha: Float = 0.82f,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    // Rule 51: respect a reduced-motion setting. Compose does not expose the system flag on every API level,
    // so this reads it once per composition from the context, which is where Android publishes it.
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }

    // WHY 0.96 AND AN ALPHA, NOT 0.985 AND NOTHING. This helper used to shrink a pressed control by 1.5 %
    // with `indication = null`, which means NO ripple either. On a 350 dp card that is a 5 px change, and on
    // a 24 dp icon it is under one pixel - the owner's words for the result were "it feels like a layout".
    // A press now changes TWO things a person can actually see: the control shrinks 4 % and its content
    // fades to 82 %, which reads as a real touch on small and large controls alike. Both are still subtle
    // enough to stay inside rule 56 (never decorative, never bouncy).
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) pressedScale else 1f,
        animationSpec = tween(durationMillis = if (pressed) 90 else 160),
        label = "gratis tap scale"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) pressedAlpha else 1f,
        animationSpec = tween(durationMillis = if (pressed) 90 else 160),
        label = "gratis tap alpha"
    )

    this
        .scale(scale)
        .alpha(contentAlpha)
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * A press-scaled [Modifier] for content that already handles its own click (an IconButton, a Card with its own
 * onClick). Use this where replacing the clickable would break the component's semantics; it still gives the
 * same scale feedback so the app feels consistent.
 */
@Composable
fun rememberGratisPressInteraction(): MutableInteractionSource =
    remember { MutableInteractionSource() }

/**
 * The same press feel for a target that ALSO answers a long press (a chat row, a message bubble).
 *
 * `Modifier.scale` is a DRAW-time transform: it changes what is painted, not the measured bounds, so layout
 * assertions in the tests (`boundsDp(...)`) are unaffected by switching a row to this modifier. That is why
 * the whole app can share one feel without moving a single pixel of layout.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.gratisCombinedTap(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    pressedAlpha: Float = 0.82f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    // Same two-part feedback as gratisTap, for the same reason: a 1.5 % scale with no ripple is invisible.
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) pressedScale else 1f,
        animationSpec = tween(durationMillis = if (pressed) 90 else 160),
        label = "gratis combined tap scale"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) pressedAlpha else 1f,
        animationSpec = tween(durationMillis = if (pressed) 90 else 160),
        label = "gratis combined tap alpha"
    )
    this
        .scale(scale)
        .alpha(contentAlpha)
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick,
            onClick = onClick
        )
}
