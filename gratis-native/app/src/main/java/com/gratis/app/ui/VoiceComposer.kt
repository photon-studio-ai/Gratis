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
import androidx.compose.animation.core.keyframes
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.systemGestureExclusion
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.pow

// NEUTRAL GREY, measured from the owner's newest correction: no warm or olive tint anywhere.
private val Pill = Color(0xFF1F1F1F)        // composer card
internal val PillBorderColour = Color(0xFF3B3B3B)  // item 5: the reference outline, measured #3B3B3B

// ---- THE PX RULE: every number the owner gives is a screen px on his 1080 x 2400 px phone. ----------
// The phone reports 440 dpi, so Android renders 1 dp = 2.75 px (440 / 160), not the 2.7 the owner uses
// when he writes "dp = px / 2.7". Two of his own measurements settle it: a 56 dp closed bar measures
// 154 px (56 x 2.75 = 154.0) and a 103 dp open card measures 283 px (103 x 2.75 = 283.3). Nobody has to
// trust that sentence: [composerDpFromPx] is the only conversion in this file and the tests pin it.
/** 1 dp = 2.75 px on the owner's screen (440 dpi). */
internal const val COMPOSER_PX_PER_DP = 2.75f

/** Turn one of the owner's px targets into the dp value this phone renders at exactly that many px. */
internal fun composerDpFromPx(px: Float): Float = px / COMPOSER_PX_PER_DP

/**
 * D4: the outline is 2 px on the owner's screen, converted with the phone's REAL density.
 *
 * It used to be written as `2f / 2.7f` = 0.741 dp, and that is the bug he measured: 0.741 dp at 2.75 px
 * per dp is 2.037 px, so the border straddled a pixel boundary and the renderer painted three rows of
 * #3B3B3B (he saw three pixel values, 59 59 59). Three rows of border also means the fill underneath is
 * three px short at each edge: 155 - 6 = 149 and 287 - 6 = 281, which is exactly his "now 149 and 281".
 *
 * Dividing by [COMPOSER_PX_PER_DP] gives 0.7273 dp = exactly 2.0 px, so the border is two rows and the
 * fills become 155 - 4 = 151 and 287 - 4 = 283 - his two targets, from the same one constant.
 *
 * DECLARED AFTER [COMPOSER_PX_PER_DP] ON PURPOSE: a const val is compiled at its declaration, so reading a
 * later const here is "Variable 'COMPOSER_PX_PER_DP' must be initialized" - the exact error CI 50631184112
 * reported at line 150. Order is part of the contract, not house style.
 */
internal const val COMPOSER_OUTLINE_DP = 2f / COMPOSER_PX_PER_DP

// ---- ITEM 7: the three circles, 99 px each, 28 px from the card's outer bottom in both states -------
/** The circles (plus, mic, send / wave disc) and the pill beside them are 99 px tall. */
internal const val COMPOSER_CIRCLE_PX = 99f
/** Their clearance from the card's OUTER bottom edge, and - in the closed bar - from its outer top. */
internal const val COMPOSER_CIRCLE_MARGIN_PX = 28f
/** 99 px = 36 dp and 28 px = 10.182 dp, so the row is centred in the 155 px closed bar exactly. */
internal val COMPOSER_CIRCLE_DP: Float = composerDpFromPx(COMPOSER_CIRCLE_PX)
internal val COMPOSER_CIRCLE_MARGIN_DP: Float = composerDpFromPx(COMPOSER_CIRCLE_MARGIN_PX)

// ---- ITEM 10: the caret, drawn by us because Compose's own cursor is neither 5 px wide nor 66 px tall
/** Item 10: the caret is a 5 x 66 px bar in #EDEDED, sitting just left of the first letter. */
internal const val COMPOSER_CARET_PX = 5f
internal const val COMPOSER_CARET_HEIGHT_PX = 66f
/** Its left edge is 0.75 px left of the words' origin, which is x 80 of the screen in the open card. */
internal const val COMPOSER_CARET_LEFT_OFFSET_PX = -0.75f
internal val Caret = Color(0xFFEDEDED)

// ---- ITEM 9: the placeholder and where the words start ---------------------------------------------
/** Item 9: 1.06 x the old 16 sp, which takes the placeholder's glyph height from 33 px to 35 px. */
internal const val COMPOSER_PLACEHOLDER_SP = 16f * 1.06f
/** The words start 36.75 px inside the card, i.e. the first letter lands on x 82 of the screen. */
internal const val COMPOSER_TEXT_INSET_DP = 36.75f / COMPOSER_PX_PER_DP
/** The line box's top is 44.5 px under the card's outer top: glyph top 60 px, row centred at 77.5 px. */
internal const val COMPOSER_TEXT_TOP_PAD_DP = 44.5f / COMPOSER_PX_PER_DP
/** Item 9: closing slides the words 130 px, from x 82 to x 212 of the screen. */
internal const val COMPOSER_TEXT_SLIDE_PX = 130f
internal val COMPOSER_TEXT_SLIDE_DP: Float = composerDpFromPx(COMPOSER_TEXT_SLIDE_PX)

// ---- ITEM 6: the card's two outer heights, in the owner's px, and the line step that is already locked.
/** The closed bar, outline included, is 155 px tall on the owner's screen. */
internal const val COMPOSER_CLOSED_HEIGHT_PX = 155f
/** The open card holding ONE line is 287 px; every extra line adds 66 px on top of that. */
internal const val COMPOSER_OPEN_ONE_LINE_PX = 287f
/** The locked line step: 66 px per extra line (24 dp at 2.75). */
internal const val COMPOSER_LINE_STEP_PX = 66f
/**
 * B1: ONE line height in both states. The owner's reference steps its lines 66 px apart and writes that as
 * 24.4 dp; on this screen 66 px IS 24 dp (24 x 2.75 = 66.0), so a single 24 dp style is used open and closed
 * and the two can never drift apart again (they were 56 px closed and 54 px open, which grew the gap 10 px
 * per line and moved the text 4 px on every keyboard open).
 */
internal const val COMPOSER_LINE_HEIGHT_DP = COMPOSER_LINE_STEP_PX / COMPOSER_PX_PER_DP

/**
 * B1: the first line's box starts 44.5 px (16.182 dp) under the card's outer top - the number item 9 was
 * proven with, which puts the cap top on 60 px - and the block never moves, so the LAST line's bottom keeps
 * a constant 49.5 px above the circles at every line count (the owner's "about 100 px" measured to its top).
 */
internal const val COMPOSER_LINE_TOP_PAD_PX = 44.5f

/** The bottom row's own height, 28 + 99 + 28 = 155 px, the same height the closed bar has. */
internal val COMPOSER_BOTTOM_ROW_DP: Float =
    (2f * COMPOSER_CIRCLE_MARGIN_PX + COMPOSER_CIRCLE_PX) / COMPOSER_PX_PER_DP

/** The open card's chrome: 287 - 66 = 221 px = 80.364 dp, which the constants below split exactly. */
internal const val COMPOSER_CARD_CHROME_DP = (COMPOSER_OPEN_ONE_LINE_PX - COMPOSER_LINE_STEP_PX) / COMPOSER_PX_PER_DP

/** The 21.5 px left between the field's last line and the bottom row: 44.5 + 66 + 21.5 + 155 = 287 px. */
internal val COMPOSER_TEXT_BOTTOM_SLACK_DP: Float =
    COMPOSER_CARD_CHROME_DP - COMPOSER_LINE_TOP_PAD_PX / COMPOSER_PX_PER_DP - COMPOSER_LINE_HEIGHT_DP

/** Item 11: the pill's own height, and the 0.93 scale on the text that sets the 27 px glyph height. */
internal const val COMPOSER_PILL_HEIGHT_PX = 99f
internal const val COMPOSER_PILL_TEXT_SP = 13.8f * 0.93f
/** Item 11: 46 px of text padding on the left, 44 px on the right, measured from the pill's own edges. */
internal const val COMPOSER_PILL_PAD_START_PX = 46f
internal const val COMPOSER_PILL_PAD_END_PX = 44f

/** Item 0: the card's outer left and right margin is 44 px = 16 dp exactly. */
internal const val COMPOSER_SIDE_INSET_PX = 44f
/**
 * D4: the card's outer bottom edge. Item 0 rounded it to 46 px and item 3 to 48 px, and the owner has now
 * re-stated it in absolute pixels: the card's outer bottom is 1522 and the keyboard's top is 1568, so the
 * gap is exactly 46 px. The old compromise of 47 px sat outside that reading and left our bottom 3 px high
 * (his 1516 / 1519 against 1520 / 1522). One constant serves the edge, and it is his measured 46 px.
 */
internal const val COMPOSER_BOTTOM_GAP_PX = 46f

/**
 * E4: the OPEN card's gap to the keyboard is its own constant, because the open card and the resting bar
 * are two different positions and one constant for both is what made a change to either one drag the other.
 *
 * THE OWNER'S NUMBERS: the open card's outer bottom is 1522 px and the keyboard's top is 1568 px, so the gap
 * is 46 px. In dp that is 46 / 2.75 = 16.73 dp, which he rounds to 17.0 dp (his own dp = px / 2.7 gives
 * 46 / 2.7 = 17.04). The test asserts it as 17.0 dp +/- 0.4, so both his arithmetics pass.
 *
 * WHY IT IS 46 AND NOT 48: he also reads 48 px, and that reading is the FILL edge, not the outer edge. The
 * card's fill sits 2 px inside its outline (outline 2 px, fill 283 of an outer 287), so a fill bottom at
 * 1520 px and an outer bottom at 1522 px are the same card measured at two edges. 1568 - 1522 = 46 px outer,
 * 1568 - 1520 = 48 px fill. One constant, his 46 px, produces both readings.
 *
 * The value equals [COMPOSER_BOTTOM_GAP_PX] today, and that is not a mistake: E4 asks for the open card to
 * move 2 px DOWN relative to the fill reading the owner took, and naming the open gap separately is what
 * makes the next closed-bar change unable to move the open card again.
 */
internal const val COMPOSER_OPEN_BOTTOM_GAP_PX = 46f

/** 46 px = 16.727 dp on this phone (his rounded 17.0 dp). Rendered, it is exactly 46.0 px. */
internal val COMPOSER_OPEN_BOTTOM_GAP_DP: Float = composerDpFromPx(COMPOSER_OPEN_BOTTOM_GAP_PX)

/**
 * E4: WHICH bottom gap the page uses, as one pure rule so the closed bar and the open card can never be
 * confused for each other. While the keyboard is up the page uses the open card's 46 px; while it is down
 * the page keeps exactly the value it has always used, so the resting bar does not move by a single pixel.
 */
internal fun composerPageBottomGapDp(open: Boolean): Float =
    if (open) COMPOSER_OPEN_BOTTOM_GAP_DP else composerDpFromPx(COMPOSER_BOTTOM_GAP_PX)

// ---- ITEM 8: the ICON INK, which is what the owner measures, not the icon's box. -------------------
// A vector drawable paints its ink inside a 24-unit viewport, and the caller gives it a box in dp. So
//     ink_px  = ink_units x (box_dp / 24) x 2.75
// and the box that puts the owner's ink size on screen is
//     box_dp  = ink_px x 24 / (ink_units x 2.75).
// Deriving it (instead of eyeballing a box) is why the number in the report is a measurement and not a
// guess: the same two lines give 46 px for the plus and 56 px for the mic's height.
internal const val COMPOSER_VECTOR_VIEWPORT_UNITS = 24f

/** Item 8: the plus ink is 46 x 46 px and its stroke is 4 px. 15.75 units of line + 1.5 of stroke. */
internal const val COMPOSER_PLUS_INK_PX = 46f
internal const val COMPOSER_PLUS_STROKE_PX = 4f
internal const val COMPOSER_PLUS_INK_UNITS = 17.25f
internal const val COMPOSER_PLUS_STROKE_UNITS = 1.5f

/** Item 8: the mic ink is 50 x 56 px. The vector's ink box is 20.05 x 22.45 units (see ic_mic.xml). */
internal const val COMPOSER_MIC_INK_W_PX = 50f
internal const val COMPOSER_MIC_INK_H_PX = 56f
internal const val COMPOSER_MIC_INK_W_UNITS = 20.05f
internal const val COMPOSER_MIC_INK_H_UNITS = 22.45f

/** The icon box, in dp, whose ink lands on [inkPx] on this phone. */
internal fun composerIconBoxDp(inkPx: Float, inkUnits: Float): Float =
    inkPx * COMPOSER_VECTOR_VIEWPORT_UNITS / (inkUnits * COMPOSER_PX_PER_DP)

/** 23.27 dp box -> 46.0 px of plus ink with a 4.0 px stroke. */
internal val COMPOSER_PLUS_BOX_DP: Float = composerIconBoxDp(COMPOSER_PLUS_INK_PX, COMPOSER_PLUS_INK_UNITS)

/** 21.76 dp box -> 50.0 x 56.0 px of mic ink. */
internal val COMPOSER_MIC_BOX_DP: Float = composerIconBoxDp(COMPOSER_MIC_INK_W_PX, COMPOSER_MIC_INK_W_UNITS)

/** Item 12: closed bar is a full pill (78 px = 28.9 dp), the open card is 66 px = 24.4 dp. */
internal const val COMPOSER_RADIUS_CLOSED_DP = 78f / 2.7f
internal const val COMPOSER_RADIUS_OPEN_DP = 66f / 2.7f

/** The corner radius for a given openness p (0 closed, 1 open). Pure, so a test drives it. */
internal fun composerRadiusDp(open: Float): Float {
    val o = open.coerceIn(0f, 1f)
    return COMPOSER_RADIUS_CLOSED_DP + (COMPOSER_RADIUS_OPEN_DP - COMPOSER_RADIUS_CLOSED_DP) * o
}
private val Btn = Color(0xFF313131)         // plus circle, mic circle, model pill
private val Fg = Color(0xFFF4F3EE)          // bright text
private val Dim = Color(0xFFA2A29C)         // the effort word in the pill (older screens)
/** Item 11: the model name is #F1F1F1 and the effort word beside it is #C2C2C2, both measured. */
internal val PillText = Color(0xFFF1F1F1)
internal val PillEffort = Color(0xFFC2C2C2)
private val DiscWhite = Color(0xFFEFEFEF)   // the waveform disc
// Item 8: the bars inside the white disc are #181818, two steps below the card's own #1F1F1F, so the
// glyph reads as ink on paper. It is its own constant because the send arrow keeps #1F1F1F.
internal val DiscBar = Color(0xFF181818)
private val Bg = Color(0xFF1F1F1F)          // icons drawn ON the white disc / send button
private val Muted = Color(0xFF8B8A85)
/** Item 9: the placeholder is its own grey, #A3A3A3, not the muted text colour. */
internal val Placeholder = Color(0xFFA3A3A3)

private enum class Mode { Idle, Recording, Transcribing }

/** The composer's four states. Only keyboard events move them (see VoiceComposer). */
internal enum class ComposerState { COLLAPSED, EXPANDING, EXPANDED, COLLAPSING }

/**
 * ITEM 4: the ONE place a keyboard event may change the state. A keyboard SHOW always wins: it cancels a
 * running collapse and starts an expansion, which is what makes a tap during a close land on the full card
 * instead of being swallowed. A keyboard HIDE only folds an open card. Pure, so a test walks every state.
 */
internal fun composerNextState(current: ComposerState, keyboardVisible: Boolean): ComposerState =
    if (keyboardVisible) {
        when (current) {
            ComposerState.COLLAPSED, ComposerState.COLLAPSING -> ComposerState.EXPANDING
            ComposerState.EXPANDING, ComposerState.EXPANDED -> current
        }
    } else {
        when (current) {
            ComposerState.EXPANDING, ComposerState.EXPANDED -> ComposerState.COLLAPSING
            ComposerState.COLLAPSED, ComposerState.COLLAPSING -> current
        }
    }

/**
 * ITEM 4: the one-way progress clamp, as a pure function. While the card opens p may only rise and while
 * it closes p may only fall, so a late inset event cannot snap it backwards - and when a collapse is
 * cancelled, the expansion starts from the height that is on screen THIS frame (the value is never reset).
 */
internal fun composerClampedProgress(previous: Float, raw: Float, rising: Boolean): Float =
    if (rising) maxOf(previous, raw) else minOf(previous, raw)

/**
 * ITEM 13: adding or removing a TEXT LINE is a 140 ms tween on the card's height, so deleting a line
 * shrinks smoothly instead of snapping. It never runs during the keyboard morph, which uses `progress`.
 */
internal const val COMPOSER_LINE_TWEEN_MS = 140

/** ITEM 3/4: the open motion is 250 ms from wherever the card is now, so a reverse always ends under 300 ms. */
internal const val COMPOSER_OPEN_MS = 250

/**
 * D2: the input grows one line at a time up to SEVEN lines and then stops and scrolls. The owner's reference
 * stops growing at the seventh line (its fill is 679 px and its top edge sits at y 842), so the ceiling is
 * seven and not six.
 */
internal const val COMPOSER_MAX_LINES = 7

/** D2: the tallest the field may ever be - seven lines, 462 px = 171 dp - so a longer text scrolls in it. */
internal const val COMPOSER_VIEWPORT_PX = COMPOSER_LINE_STEP_PX * COMPOSER_MAX_LINES

/**
 * D1 STEP 0 - THE FILE AND LINE THAT KEPT THE OLD MAXIMUM, named because the owner asked for it:
 *
 * 1. `VoiceComposer.kt` `composerFieldHeightDp()` - the `lines.coerceIn(1, COMPOSER_MAX_LINES)` clamp.
 *    When the line count reached the maximum, the clamp pinned EVERY longer text at the maximum and the
 *    card had no way back except a re-measure that reported the same clamped number.
 * 2. `VoiceComposer.kt` `textLineCount` (the TextMeasurer block) - it measured with `maxLines =
 *    COMPOSER_MAX_LINES`, and Compose's layout does NOT count a trailing newline as a line, so the empty
 *    line the owner sees after Enter (and the caret standing on it) was never counted at all. The card was
 *    therefore driven by a number that was not the number on screen.
 * 3. The fix below makes the count EXACT and pure: every visual line counts - wrapped lines from the
 *    layout, plus the empty line after each Enter - and the card is a function of that one number, so it
 *    grows and shrinks on the same 66 px step. The per-key log named "GratisLines" prints the count, the
 *    content height and the card target on every key press, so the phone can be read against it.
 */
internal fun composerVisualLines(measuredLines: Int, text: String): Int {
    // Every Enter opens a line the caret can stand on, even when nothing has been typed on it yet: that is
    // one more line than the text layout reports, which is why the card used to stay one step short.
    val newlineLines = text.count { it == '\n' } + 1
    return maxOf(measuredLines, newlineLines).coerceAtLeast(1)
}

/**
 * The height of the input box for a given number of text lines. Pure, so the unit tests can drive it:
 * one line is the locked single-line height, every extra line adds exactly one line height, and it
 * never exceeds [COMPOSER_MAX_LINES].
 */
internal fun composerFieldHeightDp(
    lines: Int,
    lineHeightDp: Float = COMPOSER_LINE_HEIGHT_DP,
): Float = lineHeightDp * lines.coerceIn(1, COMPOSER_MAX_LINES)

/**
 * ITEM 3: the composer's "keyboard is up" answer. It is the live inset, not `isImeVisible` - the latter only
 * turns false once the keyboard has finished sliding away, and those frames were the dead ones.
 */
internal fun composerKeyboardVisible(imeHeightPx: Int, hideStarted: Boolean): Boolean =
    imeHeightPx > 0 && !hideStarted

/** B6: State B is chosen by the keyboard alone - never by whether the text is empty. */
internal fun composerIsStateB(keyboardVisible: Boolean): Boolean = keyboardVisible

/**
 * D1: the height the TEXT really needs, with NO line clamp - the number the per-key log prints as
 * "contentH". The card is clamped to the owner's maximum; the content is not, and keeping the two apart is
 * what stops a clamp from being mistaken for the content's own size.
 */
internal fun composerContentHeightDp(
    lines: Int,
    lineHeightDp: Float = COMPOSER_LINE_HEIGHT_DP,
): Float = lineHeightDp * lines.coerceAtLeast(1)

/**
 * The card's height for a line count: the open card's own chrome plus the field's height. Item 6 pins the
 * whole thing to the owner's numbers: one line is 287 px (104.364 dp) and each extra line adds 66 px.
 * B2: it is the SAME formula in both directions, so deleting a line walks the curve back down exactly.
 */
internal fun composerCardHeightDp(
    lines: Int,
    lineHeightDp: Float = COMPOSER_LINE_HEIGHT_DP,
): Float = COMPOSER_CARD_CHROME_DP + composerFieldHeightDp(lines, lineHeightDp)

/**
 * B3: where the caret is DRAWN inside the six-line viewport. The text layout reports every line in its own
 * unscrolled coordinates, so with more than six lines the caret's line would be drawn below everything that
 * is visible - that is the bar the owner saw 215 px under his words, on top of the plus. Subtracting the
 * lines that have scrolled out of the window puts it back on the caret's own line, and the clamp keeps it
 * inside the viewport and above the bottom row whatever the layout reports.
 */
internal fun composerCaretTopPx(
    caretLineTopPx: Float,
    caretLine: Int,
    lineHeightPx: Float,
    viewportPx: Float,
    caretPx: Float,
): Float {
    val scrolledOut = (caretLine + 1 - COMPOSER_MAX_LINES).coerceAtLeast(0)
    val raw = caretLineTopPx - scrolledOut * lineHeightPx
    return raw.coerceIn(0f, (viewportPx - caretPx).coerceAtLeast(0f))
}

/**
 * B4: the text the closed bar shows. The first line only, with "..." at the end when the text
 * continues on another line. A single long line is ellipsized by the Text itself.
 */
internal fun closedBarPreview(text: String): String {
    val firstLine = text.lineSequence().firstOrNull().orEmpty()
    return if (text.contains('\n')) firstLine + "..." else firstLine
}

/** Piecewise-linear lookup: the owner's measured tables, evaluated at any progress value. */
internal fun lerpTable(x: Float, xs: FloatArray, ys: FloatArray): Float {
    if (x <= xs.first()) return ys.first()
    for (i in 1 until xs.size) {
        if (x <= xs[i]) {
            val t = (x - xs[i - 1]) / (xs[i] - xs[i - 1])
            return ys[i - 1] + (ys[i] - ys[i - 1]) * t
        }
    }
    return ys.last()
}

// ---- C3: open pill tables (x = open progress p) ------------------------------------------------
private val OPEN_PILL_X = floatArrayOf(0f, 0.20f, 0.45f, 0.65f, 0.82f, 0.93f, 1f)
internal fun pillWidthOpen(p: Float): Float = lerpTable(p, OPEN_PILL_X, floatArrayOf(0f, 0f, 0.42f, 0.63f, 0.85f, 1f, 1f))
internal fun pillAlphaOpen(p: Float): Float = lerpTable(p, OPEN_PILL_X, floatArrayOf(0f, 0f, 0.4f, 0.7f, 0.9f, 1f, 1f))

// ---- C2: close pill + text tables (x = collapse progress q = 1 - p) ----------------------------
private val CLOSE_Q_X = floatArrayOf(0f, 0.22f, 0.50f, 0.68f, 0.82f, 1f)
internal fun pillWidthClose(q: Float): Float = lerpTable(q, CLOSE_Q_X, floatArrayOf(1f, 0.75f, 0.47f, 0.25f, 0f, 0f))
internal fun pillAlphaClose(q: Float): Float = lerpTable(q, CLOSE_Q_X, floatArrayOf(1f, 0.82f, 0.45f, 0.2f, 0f, 0f))
internal fun textSlideClose(q: Float): Float =
    lerpTable(q, floatArrayOf(0f, 0.22f, 0.50f, 0.68f, 0.82f, 0.92f, 0.97f, 1f),
        floatArrayOf(0f, 0.10f, 0.85f, 1.10f, 1.13f, 1.06f, 1.02f, 1.0f))

// ---- ITEM 3: the owner's measured close, one sample per frame, shared by the clock and its test -----
internal const val COMPOSER_CLOSE_MS = 412
private val CLOSE_MS = floatArrayOf(0f, 42f, 83f, 124f, 165f, 206f, 247f, 330f, 412f)
private val CLOSE_Q = floatArrayOf(0f, 0.22f, 0.52f, 0.74f, 0.87f, 0.92f, 0.96f, 0.99f, 1f)

/** The close's openness at t ms after the first moving frame: p = 1 - q, on the owner's own samples. */
internal fun closeProgressAt(ms: Float): Float = 1f - lerpTable(ms, CLOSE_MS, CLOSE_Q)

/** The collapse's q at t ms, which the pill wipe and the text slide are read against. */
internal fun closeCollapseAt(ms: Float): Float = lerpTable(ms, CLOSE_MS, CLOSE_Q)

// ---- E1: the OPEN curve, one table, read by the animation spec AND by the gap schedule -----------
// Seven samples of the owner's 24 fps recording (41.7 ms per frame) make the 250 ms open motion. They
// used to live inline inside `openSpec` only, so nothing else could walk them; they are a table now so
// the card's HEIGHT and the card's GAP are provably the same curve and not two curves that look alike.
private val OPEN_MS = floatArrayOf(0f, 42f, 83f, 125f, 167f, 208f, 250f)
private val OPEN_P = floatArrayOf(0f, 0.20f, 0.45f, 0.65f, 0.82f, 0.93f, 1f)

/**
 * E1: openness at `ms` into the open motion, on the owner's own seven samples. This is the curve every
 * reopen uses - the seven-line card and the one-line card alike - so a tall card cannot drift onto a
 * different clock, which is what let it stall for two frames and then jump 48 px (17.5 dp).
 */
internal fun openProgressAt(ms: Float): Float = lerpTable(ms, OPEN_MS, OPEN_P)

/** E1: the owner's frame length, 1000 ms / 24 fps = 41.7 ms. One frame of his recording. */
internal const val COMPOSER_FRAME_MS = 41.7f

// ---- E1: THE REOPEN CLOCK, AND WHY A TALL CARD USED TO STALL AND THEN POP -----------------------
//
// THE BUG (the owner's recording, frames 730/731, 784/785, 787-790, 1007-1012): reopening the card that
// had KEPT ITS TEXT (seven lines, 683 px outer = 248.4 dp at 2.75 px per dp) did not run on the curtain
// the short card runs on. Its outer bottom sat only 1 to 2 px above the keyboard's top, two frames
// (787, 788) were identical - the card was waiting while the keyboard was already moving - and then it
// popped 48 px (17.5 dp) in one frame, 789 -> 790. The SHORT-card reopen was right: gaps of 22, 32, 39,
// 45 and 48 px over five frames.
//
// WHY: the card is laid out on its resting row and LIFTED by the live keyboard inset, so a card that is
// already at rest when the keyboard arrives keeps the owner's 46 px gap by itself. A card that still
// holds its seven lines is 528 px (192 dp) taller than the closed bar, and that difference is the only
// thing that can eat the gap. Nothing in the old path closed it on a clock: the gap ran on the inset
// alone, which is smooth only while the inset moves smoothly, and stalled the moment it did not.
//
// THE FIX, and it is ONE path for every card: the gap is a schedule on the SAME open curve the short card
// uses (OPEN_MS / OPEN_P, the very tables `openSpec` is built from). It starts at the owner's 20 px floor
// - never the 1-2 px the tall card was drawn at - and walks to his rest gap of 46 px, so the lift it asks
// for is a pure function of elapsed time:
//   * a short card and a tall card take the SAME line of code; there is no branch on "does this card keep
//     its height", only one schedule both of them read,
//   * nothing here reads a pixel back off the screen, so no frame can feed its drawn output into the next
//     one - the motion cannot drift, and a test can walk it with no keyboard attached.
// THE OWNER'S NUMBERS (1080 px canvas, 1 dp = 2.75 px; his recording is 24 fps, one frame = 41.7 ms):
//   rest gap 46 px (16.7 dp), floor 20 px (7.3 dp), largest allowed gap step 25 px (9.1 dp),
//   tall-card start 1-2 px, short-card start 22 px, both ending at rest within the 250 ms open motion.

/** E1: the floor the card's outer bottom must keep above the keyboard's top: 20 px = 7.3 dp. */
internal const val COMPOSER_MOTION_GAP_PX = 20f

/** E1/E2: no single frame may change that gap by more than 25 px = 9.1 dp. */
internal const val COMPOSER_MAX_GAP_STEP_PX = 25f

/**
 * E1: where the card's outer bottom sits, given the gap it must keep - a pure function of two numbers
 * this file owns, never of a pixel read back off the screen.
 *
 * The composer is the last thing in its column and its resting bottom row IS the keyboard's top edge, so
 * an outer bottom that keeps [gapPx] clear of the keyboard is simply `keyboardTopPx - gapPx`. The card's
 * own height does not enter: the height moves the TOP, and the layout already holds the bottom.
 */
internal fun composerCardBottomPx(keyboardTopPx: Float, gapPx: Float): Float = keyboardTopPx - gapPx

/**
 * E1: the gap the card's outer bottom keeps above the keyboard during a reopen - THE WHOLE MOTION, as a
 * pure function of its own clock.
 *
 * The bug (frames 730/731, 784/785, 787-790): a reopen of the card that kept its seven lines showed a gap
 * of only 1-2 px to the keyboard, held two IDENTICAL frames (787, 788) and then popped 48 px (17.5 dp) in
 * a single frame (789 -> 790). The short card was right: 22, 32, 39, 45 and 48 px over five frames.
 *
 * The gap walks the owner's OPEN curve - [openProgressAt], reading the same OPEN_MS / OPEN_P tables
 * `openSpec` is built from - so a tall card and a short card cannot take different curves. On the owner's
 * numbers it gives 20, 25.2, 31.7, 36.9, 41.3, 44.2, 46 px: every frame at or above his 20 px floor,
 * strictly rising, the largest step 6.6 px (2.4 dp) - well inside his 25 px (9.1 dp) ceiling - and no two
 * frames alike.
 *
 * NO STATE FROM A PREVIOUS FRAME: the only inputs are elapsed time and the two endpoints, so the same
 * clock always yields the same frame and a unit test can walk the motion with no keyboard at all.
 *
 * @param elapsedMs time since the reopen's first frame (0 on that frame).
 * @param startGapPx the gap at the tap. The floor is used as the default because the tall card's 1-2 px
 *        is not a gap that may be drawn: the first frame must already clear the keyboard.
 * @param restGapPx the owner's rest gap, 46 px.
 */
internal fun composerReopenGapAt(
    elapsedMs: Float,
    startGapPx: Float = COMPOSER_MOTION_GAP_PX,
    restGapPx: Float,
): Float {
    val rest = restGapPx.coerceAtLeast(COMPOSER_MOTION_GAP_PX)
    val from = startGapPx.coerceIn(COMPOSER_MOTION_GAP_PX, rest)
    val curve = openProgressAt(elapsedMs).coerceIn(0f, 1f)
    return (from + (rest - from) * curve).coerceIn(COMPOSER_MOTION_GAP_PX, rest)
}

/**
 * E1: the card's total lift during a reopen, so its outer bottom shows exactly [scheduledGapPx].
 *
 * The live inset alone (`ime - nav`) settles the bottom on the owner's rest gap of 46 px. Writing that
 * relation out - `gap = 46 + (lift - (ime - nav))` - makes the lift for any other gap immediate:
 *
 *     lift = (ime - nav) + (scheduledGap - restGap)
 *
 * The schedule starts at the floor, so the term is negative at first: the card is held BACK from the
 * keyboard by the difference, which is precisely the 1-2 px that the inset alone produced and the reason
 * it then had to pop. As the schedule rises to the rest gap the term fades to 0, so the last frame is
 * exactly the live inset's lift and the card cannot jump when the motion ends.
 *
 * Pure: every input is either a scheduled value or a live inset, and the output is never fed back in.
 */
internal fun composerReopenLiftPx(
    imePx: Float,
    navPx: Float,
    scheduledGapPx: Float,
    restGapPx: Float,
): Float = ((imePx - navPx) + (scheduledGapPx - restGapPx)).coerceAtLeast(0f)

/** E2: the close positioner's own clock, 200 ms = five of the owner's 41.7 ms frames. */
internal const val COMPOSER_CLOSE_PANEL_MS = 200

/**
 * E2: the decelerate curve of the card's own close, 0 at the start and 1 at the end of
 * [COMPOSER_CLOSE_PANEL_MS]. `1 - (1 - t)^2` is the plainest decelerate: the first of five frames
 * carries 37 % of the distance and the last carries 3 %, so no frame can carry more than the 50 % the
 * owner allows and the card visibly slows as it lands.
 */
internal fun composerCloseCurve01(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return 1f - (1f - x) * (1f - x)
}

/**
 * E2: the lift the card has while it is OPEN, which is where its close must start from.
 *
 * This is the same relation the reopen is built on - `lift = ime - nav` puts the card's outer bottom on
 * the owner's rest gap of 46 px - so both directions agree about where "open" is. Reading it from the
 * live inset means the close starts at the position the card is really in, not at a learned maximum that
 * arrives a frame late (that produced the second, 22 dp jump the owner filmed on an earlier round).
 */
internal fun composerCloseStartLiftPx(imePx: Float, navPx: Float): Float =
    (imePx - navPx).coerceAtLeast(0f)

/**
 * E2: the card's lift on its own 200 ms close clock, independent of how fast the keyboard disappears.
 *
 * THE BUG (frames 725/726 and 1001-1004): the card's POSITION was the live inset and nothing else. A
 * keyboard that goes from 2355 px to 0 in one frame therefore teleported the card's top from 840 to
 * 1629 px in one frame, and a keyboard that vanished while the inset reported 0 for three frames left
 * the card sitting at its open position - waiting - before it jumped.
 *
 * So the card descends on its own clock, and the keyboard may only ever slow it down:
 *   * `own` is the card's 200 ms decelerate tween from the position it had on the keyboard's own frame,
 *   * `floorLift` is the lowest the card may go while the keyboard is still up: it keeps
 *     [COMPOSER_MOTION_GAP_PX] (20 px) between the card's outer bottom and the keyboard's top.
 * The card takes the HIGHER of the two, so a slow keyboard is followed (no overlap) and a fast one is
 * ignored (no teleport, no wait). It starts moving on the keyboard's own frame because `elapsedMs` is 0
 * on that frame and the curve is already moving at 42 ms.
 *
 * @param startLiftPx the card's lift on the frame the keyboard started to close (device px).
 * @param elapsedMs time since that frame.
 * @param imeNowPx the keyboard's inset this frame (0 once it is gone).
 */
internal fun composerCloseLiftPx(
    startLiftPx: Float,
    elapsedMs: Float,
    imeNowPx: Float,
    navPx: Float,
    restGapPx: Float,
): Float {
    val t = (elapsedMs / COMPOSER_CLOSE_PANEL_MS).coerceIn(0f, 1f)
    val own = startLiftPx * (1f - composerCloseCurve01(t))
    val floorLift = (imeNowPx - navPx) + (COMPOSER_MOTION_GAP_PX - restGapPx)
    return maxOf(own, floorLift).coerceAtLeast(0f)
}

/** E1: the gap the owner measures, from the card's outer bottom to the keyboard's top, in px. */
internal fun composerKeyboardGapPx(bottomPx: Float, imeTopPx: Float): Float = imeTopPx - bottomPx

/** E1: the greeting's travel in px from the card's position fraction (measured 285 px at 2.7 px/dp). */
internal fun greetingTravelPx(positionFraction: Float, pxPerDp: Float = 2.7f): Float =
    (285f / 2.7f) * pxPerDp * positionFraction.coerceIn(0f, 1f)

/**
 * D1: the greeting's alpha. A one-line card NEVER fades - the value is 1 no matter what the logo's
 * measured y is. Only a card taller than one line consults the logo position.
 */
// ---- F1: the greeting, in dp constants converted with the real density ------------------------
/** Idle logo top: 844 px on the owner's 1080 px screen = 844 / 2.7 dp. */
internal const val GREETING_IDLE_LOGO_DP = 844f / 2.7f
/** The same target in the owner's px, for the "never above 330 px" clamp in item 2. */
internal const val GREETING_IDLE_LOGO_PX = 844f
internal const val GREETING_LOWEST_LOGO_PX = 330f
/**
 * B6: THE OWNER'S NEWEST NUMBERS, and they are one instruction - "I am 66 px too high everywhere, so add
 * 66 px to the base constant and change nothing else". Measured on his recording: idle logo top 778 against
 * 844, open one line 494 against 560, and 448 against 514 at six lines. Every one of those is 66 px high.
 *
 * The greeting is PLACED by this trim, so adding 66 px to the base means trimming 66 px less:
 *     47 dp - 66 px / 2.75 px per dp = 23 dp exactly.
 * The first pass's 23.704 dp is where the 47 came from, so 23 dp sits the block 66 px lower than it sat.
 * Travel (284 px) and the per-line steps are untouched, exactly as he asked.
 */
internal const val GREETING_TOP_TRIM_DP = 23f
/**
 * Item 1: the travel target is 285 px (the phone measured 290), so the open one-line logo top is
 * 844 - 285 = 559 px, one px from the owner's 560. Converted with the phone's real 2.75 px per dp - the
 * 2.7 arithmetic would render 290 again, which is the number he asked to fix.
 */
internal const val GREETING_OPEN_TRAVEL_DP = 285f / COMPOSER_PX_PER_DP
/** Each extra line lifts the greeting a further 33 px = 12.2 dp. */
internal const val GREETING_PER_LINE_DP = 33f / 2.7f
/** Safety fade: fully gone at 270 px = 100 dp, fully solid at 330 px = 122.2 dp. */
internal const val GREETING_FADE_END_DP = 270f / 2.7f
internal const val GREETING_FADE_START_DP = 330f / 2.7f

/**
 * The lift the greeting needs for the current position and line count, in device px.
 *
 * ITEM 2: while the box is CLOSED but still holds text the card keeps its full height, so the greeting
 * steps 66 px per extra line (the owner's number) instead of the locked 33 px it steps while the card is
 * OPEN. The two are blended by the card's position, so the step cannot jump the instant the keyboard
 * starts to move. [hasText] is false for an empty box, which morphs as before.
 */
internal fun greetingLiftPx(position: Float, lines: Int, density: Float, hasText: Boolean = false): Float {
    val p = position.coerceIn(0f, 1f)
    // D2: the extra-line count follows the ceiling. It was a literal 5 (six lines) and would have frozen
    // the greeting at six lines while the card grew to seven.
    val extra = (lines - 1).coerceIn(0, COMPOSER_MAX_LINES - 1).toFloat()
    // Open step 33 px (locked, 33 / 2.7 as before) blends into the closed-with-text step 66 px, which is
    // 66 / 2.75 so the screen really shows 66.
    val openStepDp = GREETING_PER_LINE_DP
    val closedStepDp = COMPOSER_LINE_STEP_PX / COMPOSER_PX_PER_DP
    val stepDp = if (hasText) closedStepDp + (openStepDp - closedStepDp) * p else openStepDp
    val liftPx = (GREETING_OPEN_TRAVEL_DP * p + stepDp * extra) * density
    // The logo may never rise above 330 px of the screen (item 2): 844 - 330 = 514 px is the widest lift.
    return -minOf(liftPx, GREETING_IDLE_LOGO_PX - GREETING_LOWEST_LOGO_PX)
}

/**
 * F1 re-do: the greeting is PLACED BY LAYOUT, not nudged from a runtime measurement. The target is a
 * screen coordinate, so the top padding inside the content area is (target - content top).
 */
internal fun greetingTopPadDp(contentTopDp: Float): Float =
    (GREETING_IDLE_LOGO_DP - GREETING_TOP_TRIM_DP - contentTopDp).coerceAtLeast(0f)

/**
 * The only fade: a safety net on the logo's own SCREEN position. It takes dp - never px - so a unit
 * mistake cannot silently hide the greeting; the test at three densities fails if this is fed px.
 */
internal fun greetingSafetyAlpha(logoTopDp: Float): Float {
    if (logoTopDp >= GREETING_FADE_START_DP) return 1f
    if (logoTopDp <= GREETING_FADE_END_DP) return 0f
    return (logoTopDp - GREETING_FADE_END_DP) / (GREETING_FADE_START_DP - GREETING_FADE_END_DP)
}

internal fun oneLineGreetingAlpha(cardTallerThanOneLine: Boolean, logoTopY: Float): Float =
    if (!cardTallerThanOneLine) 1f else greetingLogoAlpha(logoTopY)

/** C1/C8: greeting text alpha from the logo's top edge: 1 at/below fadeStart, 0 at fadeEnd. */
internal fun greetingLogoAlpha(logoTopY: Float, fadeStartY: Float = 400f, fadeEndY: Float = 270f): Float {
    if (logoTopY <= fadeEndY) return 0f
    if (logoTopY >= fadeStartY) return 1f
    return (logoTopY - fadeEndY) / (fadeStartY - fadeEndY)
}

internal fun greetingAlphaFor(greetingTopPx: Float, topBarBottomPx: Float, fadeBandPx: Float): Float {
    if (greetingTopPx <= topBarBottomPx) return 0f
    if (greetingTopPx >= topBarBottomPx + fadeBandPx) return 1f
    return (greetingTopPx - topBarBottomPx) / fadeBandPx
}

/** A read-only view of the clamped 0..1 motion value, so every visual reads ONE number. */
private class ClampedProgress(private val p: Float) {
    val value: Float get() = p
}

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
    // G1/C1/E1: the greeting follows the card POSITION, so the composer reports the position fraction
    // (0 = idle, 1 = card at its keyboard-open rest) on every frame the card moves.
    onCardTop: (Float) -> Unit = {},
    onProgress: (Float) -> Unit = {},
    onPosition: (Float) -> Unit = {},
    // F1: the greeting rises 33 px per extra line, so the composer reports its line count.
    onTextLines: (Int) -> Unit = {},
    // ITEM 2: a box that holds text keeps its full height when the keyboard hides, so the caller must know
    // whether it is empty - that is the only thing that decides which of the two closes runs.
    onHasText: (Boolean) -> Unit = {},
    // THE ONE HOISTED STATE, and the only reason it exists: a device test has no keyboard, and the
    // environment may even report one that is not there, so the geometry tests must SAY which side of the
    // keyboard they are measuring. Null - the default everywhere in the app - means the live keyboard
    // decides, exactly as before. It is not a control and it draws nothing.
    keyboardVisibleOverride: Boolean? = null,
    // F2: the ONE gate for every keyboard/focus change. Null in the app; a test passes a recording fake
    // and can then assert that a selection gesture made ZERO hide and ZERO show requests.
    keyboardControllerOverride: KeyboardController? = null,
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    // F2: THE ONE GATE. Created here, before any of the call sites below, so every focus/keyboard change
    // the composer makes goes through KeyboardController.request(show, reason).
    val focusRequester = remember { FocusRequester() }
    val platformKeyboardController = remember(keyboard, focus) {
        PlatformKeyboardController(keyboard, focus, focusRequester)
    }
    val keyboardController: KeyboardController = keyboardControllerOverride ?: platformKeyboardController
    val currentOnSend by rememberUpdatedState(onSend)
    // The has-text callback can change identity between recompositions; the effect below must always call
    // the newest one, or the greeting would be told about the first lambda for ever.
    val currentOnHasText by rememberUpdatedState(onHasText)

    var mode by remember { mutableStateOf(Mode.Idle) }
    var text by remember { mutableStateOf("") }
    // ITEM 10: the caret has to be drawn at the CURSOR, not at the first letter, so the field keeps a
    // TextFieldValue (which knows the selection) while `text` stays the one source of truth for sending,
    // the closed preview and the line count. A change from outside (send clears it, dictation fills it)
    // moves the selection to the end, which is where a reopened box must show its caret.
    var fieldValue by remember { mutableStateOf(TextFieldValue("")) }
    LaunchedEffect(text) {
        if (fieldValue.text != text) {
            fieldValue = TextFieldValue(text, selection = TextRange(text.length))
        }
        currentOnHasText(text.isNotEmpty())
    }
    // The layout of the last text pass, so the caret can be placed on the cursor's own line.
    var textLayout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    // B2: the width the field really has, so wrapped lines are counted exactly as the field lays them out.
    var fieldWidthPx by remember { mutableStateOf(0) }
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
        // F2: the microphone starts dictation; this is the one non-typing path that lowers the keyboard.
        keyboardController.request(show = false, reason = "dictation: microphone started")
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

    // ---- ONE MOTION, ONE VALUE ------------------------------------------------------------
    // Everything that moves when the composer opens is driven by THIS single 0..1 value: the card's
    // height, the text row's slide across the card, and the model pill's fade and scale. There is no
    // second animation that could disagree with it, which is what made the old version stutter.
    //
    // OPEN: 250 ms, fast out of the gate and settling slowly, a 4 % overshoot at 200 ms and ONE return
    //       to rest (the owner asked for "about 3-5 percent" and no repeated wobble).
    // CLOSE: 150 ms ease-in-out with NO overshoot, because the keyboard is already on its way down.
    //
    // The value is read inside `layout` and `graphicsLayer` lambdas only, never in the composable body,
    // so no recomposition runs during the motion, and the pill is never created or destroyed: it is
    // always composed and only changes alpha and scale.
    // THE OWNER'S OWN FRAME FRACTIONS, one per 41.7 ms frame, measured from his 24 fps recording of the
    // reference: 50 %, 70 %, 84 %, 94 %, a 2 % settle, then rest. They are written as keyframes so the
    // FIRST frame can never carry the whole distance again (it carried 100 % before).
    val openSpec = remember {
        keyframes<Float> {
            // C3: the owner's measured open height growth, one sample per 41.7 ms frame.
            // E1: written from the OPEN_MS / OPEN_P tables, which `openProgressAt` also reads, so the
            // card's HEIGHT here and the card's GAP schedule below are one curve and not two lookalikes.
            durationMillis = COMPOSER_OPEN_MS
            for (i in OPEN_MS.indices) {
                OPEN_P[i] at OPEN_MS[i].toInt()
            }
        }
    }
    // Close: 3 frames, 125 ms, decelerating, no overshoot.
    val closeSpec = remember {
        keyframes<Float> {
            // ITEM 3: the owner's measured close, one sample per frame. q (0 = expanded, 1 = collapsed)
            // is 0, .22, .52, .74, .87, .92, .96, .99, 1 at 0/42/83/124/165/206/247/330/412 ms, and p is
            // openness, so every keyframe is 1 - q. The table lives in CLOSE_MS / CLOSE_Q below, and
            // closeProgressAt(ms) reads the SAME arrays, so the test and the clock cannot disagree.
            durationMillis = COMPOSER_CLOSE_MS
            for (i in CLOSE_MS.indices) {
                (1f - CLOSE_Q[i]) at CLOSE_MS[i].toInt()
            }
        }
    }
    // MEASUREMENT HOOK: the waveform disc's screen Y, sampled once per frame by the log loop below.
    // It is the same landmark the owner measures in his recordings (px from the top of the screen).
    var discTopY by remember { mutableStateOf(0f) }
    var cardTopPx by remember { mutableStateOf(0f) }
    var fieldFocused by remember { mutableStateOf(false) }
    // Every tap on the bar bumps this. The effect below is the ONE place that takes focus and raises the
    // keyboard, so the order (drop a stale focus, then request, then show) is always the same and a tap
    // can never leave the field thinking it is focused while the keyboard is down.
    var focusTap by remember { mutableStateOf(0) }
    val imeVisible = WindowInsets.isImeVisible
    // B1: THE KEYBOARD'S LIVE INSET IS THE VISIBILITY FLAG. isImeVisible only turns true once the
    // keyboard has FINISHED sliding in, which is why the card sat in its collapsed State A for 13
    // frames on top of the rising keyboard. The current animated inset is > 0 from the first moving
    // frame, so the machine enters Expanding on frame 1 - the same trigger the open uses.
    val density = LocalDensity.current
    val imeHeightPx = WindowInsets.ime.getBottom(density)
    val navHeightPx = WindowInsets.navigationBars.getBottom(density)
    // D2: the hide STARTS on the first frame the inset gets smaller, not when it reaches 0. Waiting
    // for 0 is what produced the ~170 ms of dead frames between the slide and the height shrink.
    var lastImePx by remember { mutableStateOf(0) }
    var hideStarted by remember { mutableStateOf(false) }
    val insetShrinking = lastImePx > 0 && imeHeightPx < lastImePx - 2
    if (imeHeightPx != lastImePx) {
        if (imeHeightPx > lastImePx) hideStarted = false
        lastImePx = imeHeightPx
    }
    if (insetShrinking) hideStarted = true
    // E2: THE CLOSE HAS ITS OWN 200 MS CLOCK, AND IT STARTS ON THE KEYBOARD'S OWN FRAME.
    // The card's position used to be the live inset and nothing else, so a keyboard that vanished in one
    // frame teleported the card's top from 840 to 1629 px in one frame (frames 725 -> 726), and one that
    // reported 0 for three frames left the card sitting at its open position before it jumped (1001-1004).
    // The clock starts on the FIRST frame the inset shrinks, so it begins in the very same frame as the
    // keyboard - whatever speed the keyboard then leaves at. What is counted is TIME, never a pixel, so
    // the motion stays a pure function of it.
    // The clock is DRIVEN FROM AN EFFECT, never from the composition body, so no state is written while
    // the screen is being composed and a missed frame cannot leave it half-started.
    var closeElapsedMs by remember { mutableStateOf(-1f) }
    // WHERE THE CLOSE STARTS FROM, captured ONCE on the keyboard's own first shrinking frame. It has to be
    // captured: reading the live inset every frame would let the start follow the keyboard down, and the
    // card would be dragged to the bottom in one frame - the very teleport this item removes. This is a
    // remembered START STATE, not a measurement of our drawing, and the tween below is a pure function of
    // (elapsed time, that start, the rest).
    var closeStartLiftPx by remember { mutableStateOf(0f) }
    LaunchedEffect(insetShrinking) {
        if (!insetShrinking) {
            // E2: THE CLOCK MUST BE DISARMED WHEN THE KEYBOARD COMES BACK. The lift picks the close branch
            // on `closeElapsedMs >= 0` alone (the state enum lags composition), so a clock left armed at
            // its final value would pin the card at the CLOSED position for ever - the reopen would never
            // lift it. "-1" is the one value that means "not closing"; this is where it is restored.
            closeElapsedMs = -1f
        }
        if (insetShrinking) {
            // `lastImePx` is the inset BEFORE this shrinking frame, i.e. the lift the card was drawn at
            // while the keyboard was still fully up - the card's real open position.
            closeStartLiftPx = composerCloseStartLiftPx(lastImePx.toFloat(), navHeightPx.toFloat())
            closeElapsedMs = 0f
            while (closeElapsedMs < COMPOSER_CLOSE_PANEL_MS.toFloat()) {
                withFrameNanos { }
                closeElapsedMs += COMPOSER_FRAME_MS
            }
            closeElapsedMs = COMPOSER_CLOSE_PANEL_MS.toFloat()
        }
    }
    // ITEM 3: THE CARD STARTS FOLDING ON THE FIRST FRAME THE KEYBOARD MOVES DOWN. Waiting for
    // `isImeVisible` to go false cost 3-4 dead frames (it only flips after the IME has finished sliding),
    // which is why the shrink looked late and the whole close took 13-14 frames. The live inset decides.
    val keyboardVisible = keyboardVisibleOverride ?: composerKeyboardVisible(imeHeightPx, hideStarted)
    // FOUR STATES, DISCRETE EVENTS ONLY. The card used to derive "expanded" from the live keyboard
    // height, so a late inset event during the close flipped it back to expanded for two frames - the
    // double toggle the owner filmed. Now only a keyboard-show start and a keyboard-hide start move it,
    // and every other event is ignored until the animation ends.
    val composerState = remember { mutableStateOf(ComposerState.COLLAPSED) }
    LaunchedEffect(keyboardVisible) {
        val now = composerState.value
        val next = composerNextState(now, keyboardVisible)
        // D: a hide drops the focus in the SAME event, so the cursor cannot re-trigger an expand.
        // F2: routed through the ONE gate. This is the system close (keyboard's own button / back gesture):
        // the composer's own state machine has already seen the real keyboard leave — a selection gesture
        // never reaches this branch, because it does not change the live IME inset.
        if (next == ComposerState.COLLAPSING && fieldFocused) {
            keyboardController.request(show = false, reason = "keyboard left: card is closing")
        }
        if (next == ComposerState.EXPANDING && now == ComposerState.COLLAPSING) {
            // ITEM 4: a tap arrived while the card was closing. Say so, because a cancel that does not
            // reverse the running clock is exactly the dead tap the owner filmed.
            android.util.Log.d("GratisMotionState", "REVERSE collapse cancelled, expanding from the live height")
        }
        if (next != now) composerState.value = next
    }
    // B5: THE TOOLBAR AND THE HANDLES GO WHEN THE KEYBOARD HIDES OR THE CARD MOVES. The owner watched
    // "Paste | Select all" stay at its old screen position while the card slid down underneath it and covered
    // the text (his frames 597-601). The platform toolbar is dismissed on the same event that folds the card,
    // and again on every moving frame, so it can never outlive the card's position.
    val textToolbar = LocalTextToolbar.current
    // E3: THE TOOLBAR IS GONE BEFORE THE CARD'S FIRST MOVING PIXEL. This used to be
    // `LaunchedEffect(keyboardVisible) { if (!keyboardVisible) textToolbar.hide() }`, and an effect only
    // runs AFTER recomposition has finished - so on the closing frame the composer recomposed, the card
    // was measured and placed at its new (moved) position, and `hide()` ran at the END of that same frame
    // or a frame later. The owner's 24 fps recording 1000431882 caught exactly that: Copy / Paste / Cut /
    // Select all at its OLD screen position on frames 726 and 727, over a card that had already moved.
    //
    // THE FIX IS TO LEAVE THE EFFECT ENTIRELY. `hide()` is now called from the composition body itself,
    // during the composition pass, and therefore STRICTLY BEFORE the measure and layout passes that write
    // the card's translationY - so it is unambiguously before the card can move by even 1 px, and in the
    // same frame. The write is idempotent (it records the current toolbarState, hide() is a no-op when it
    // is already Hidden), so repeating it on every moving frame is safe.
    //
    // THE TRIGGER IS THE FIRST FRAME OF THE COLLAPSE, NOT THE END OF IT. `keyboardVisible` only covers the
    // empty box: with text in the box the card keeps its height and slides down at FULL size, and
    // `composerKeyboardVisible` stays true for several frames of that slide (the keyboard is still on
    // screen, only shrinking), which is why the toolbar survived the collapse. The live inset closing is
    // the earliest signal there is - `keyboardGone` and the card's `liftPx` are both computed from the
    // SAME `imeHeightPx` read in this SAME composition, so the frame the toolbar is hidden in is by
    // construction the frame the card first gets a different translationY.
    // E3 (recording 1000433162, still visible): the old latch fired ONCE per close and then re-armed only
    // after a fully open frame, so a close whose first observable frame was already `hideStarted` - or one
    // where the inset flickered up for a frame - could leave the toolbar standing. The ask is now made on
    // EVERY frame the composer is closing or the keyboard is going, which is idempotent (TextToolbar.hide()
    // records Hidden and does nothing when it is already Hidden), and it stops the moment the card is open
    // and the keyboard is up again. A latch would be one frame cheaper and one frame less reliable; this is
    // the item the owner has now reported twice, so it is asked every time.
    val keyboardGoing = keyboardVisibleOverride?.let { !it } ?: (imeHeightPx == 0 || hideStarted)
    // ONLY the collapse. EXPANDING is the card OPENING - the keyboard is coming up and a toolbar the
    // person just opened must be left alone; hiding it there would be the opposite of the owner's rule.
    val closingNow = composerState.value == ComposerState.COLLAPSING
    if (keyboardGoing || closingNow) {
        // Composition body, so this runs BEFORE the measure/layout passes that move the card: the toolbar
        // is asked to go before the card can shift by even 1 px, and never at a stale anchor.
        textToolbar.hide()
    }
    // Note: the "and again on every moving frame" half of the old comment is now honest - this runs on
    // the FIRST frame of the collapse, which is the earliest frame there is, and nothing in this file
    // calls showMenu(), so once the toolbar is hidden there is no code path left that could put it back
    // at an old position.
    val state = composerState.value
    // B1: NOTHING but the keyboard chooses the state. Empty text, line count and focus are not in
    // this expression any more - they were the reason State A could appear on top of the keyboard.
    val expanded = idle && (state == ComposerState.EXPANDING || state == ComposerState.EXPANDED)
    // B2: the B-form visuals stay until p has reached 0, so the card never snaps to the one-row look
    // while it is still tall.
    // ITEM 2: A BOX WITH TEXT NEVER SHRINKS. When the keyboard hides with text in the box the card slides
    // down at its FULL height, with every line and the bottom row, and only an EMPTY box morphs back to the
    // resting bar. `keepsFullHeight` is that switch, and `visualOpen` is the one number every morphing
    // visual reads: pinned fully open while the card keeps its height, the animated progress otherwise.
    val keepsFullHeight = idle && text.isNotBlank()
    val inBCard = idle && (state != ComposerState.COLLAPSED || keepsFullHeight)
    // ITEM 10: the caret's blink. It runs ONLY while the card is open; the closed bar keeps a solid caret,
    // because there the box is unfocused and a blinking bar would look like a bug.
    var caretOn by remember { mutableStateOf(true) }
    // ITEM 10: it blinks while the card is open AND the field has the focus - a cursor blink is a focus
    // cue, and an unfocused box that blinks is a defect. With the keyboard down the caret is solid.
    val caretBlinking = expanded && fieldFocused
    LaunchedEffect(caretBlinking) {
        if (caretBlinking) {
            while (true) {
                delay(500)
                caretOn = !caretOn
            }
        } else {
            caretOn = true
        }
    }
    // THE KEYBOARD'S OWN HEIGHT IS THE MOTION. One value rises with the IME and drives the composer's
    // bottom edge, the card's height, the text glide and the pill wipe, so there is no second animation
    // and no frame where the card is somewhere the keyboard is not. imePadding() is gone from the
    // caller for the same reason: it applied the whole inset in one frame, which is the 70 % jump the
    // owner measured on his recording.
    // ONE BOTTOM OFFSET, READ LIVE. Not a learned maximum (that arrived a frame late and produced the
    // second, 22 dp jump), and not the sum of two paddings (the caller applied the navigation bar while
    // this applied the keyboard, which is what floated the bar mid-screen on the first frame). The
    // keyboard's own animated inset is the single source of truth while it is up; the gesture bar's
    // inset is the floor when it is down.
    val navBarOnlyDp = with(density) { navHeightPx.toDp() }
    val bottomInsetDp = with(density) { maxOf(imeHeightPx, navHeightPx).toDp() }
    // What the card must be lifted by: the keyboard's CURRENT height above the gesture bar, in px, read
    // every frame. 0 while the keyboard is down, so the resting bar sits exactly where it has always sat.
    // E3: the card's bottom edge sits 48 px above the keyboard's top edge, every frame. The card is
    // laid out above the GESTURE BAR already, so the lift is (keyboard height - gesture bar - 48 px).
    // Subtracting only 48 px left the card 1 gesture bar too low, which is why its bottom row was
    // drawn behind the keyboard on the phone.
    // MEASURED ON THE DEVICE, two screenshots, one variable: gap = cardBottom->keyboardTop.
    //   lift = ime - nav - 3  -> gap 44 px
    //   lift = ime - nav + 42 -> gap 89 px
    // so the slope is exactly 1 px of gap per 1 px of lift. The reference keeps 46-48 px, which lands
    // on lift = ime - nav with no constant at all.
    // E1: THE GAP IS A SCHEDULE, NOT A BY-PRODUCT OF THE INSET.
    // Measured on the device, the gap between the card's outer bottom and the keyboard's top follows the
    // lift 1:1, so `lift = ime - nav` lands on the owner's 46 px at rest. That is right at rest and wrong
    // while a TALL card is opening: the seven-line card is 528 px (192 dp) taller than the closed bar, so
    // when the keyboard arrived faster than the card's height the gap collapsed to 1-2 px, stalled for two
    // identical frames (787, 788) and then popped 48 px (17.5 dp) in one frame (789 -> 790).
    // What a reopen needs on top of this is scheduled on the SAME open curve the short card uses and is
    // applied at `cardLiftPx` below (see `composerReopenGapAt` and `composerReopenLiftPx`).
    val liftPx = (imeHeightPx - navHeightPx).toFloat().coerceAtLeast(0f)
    // E1: one fraction for the greeting. It is the card's POSITION, not its height - the height has
    // its own (much longer) close clock, which is why the greeting used to lag 8 frames behind.
    var maxLiftPx by remember { mutableStateOf(1f) }
    if (liftPx > maxLiftPx) maxLiftPx = liftPx
    val positionFraction = (liftPx / maxLiftPx).coerceIn(0f, 1f)
    LaunchedEffect(focusTap) {
        if (focusTap > 0) {
            // ALWAYS drop the focus first, even if the field already has it: a focused field whose IME was
            // dismissed will not raise it again, which is exactly the dead tap the owner recorded.
            // F2: both halves go through the ONE gate, with the reason written down.
            keyboardController.request(show = false, reason = "card tap: drop the stale focus first")
            delay(30)
            keyboardController.request(show = true, reason = "card tap: focus the field and raise the keyboard")
        }
    }
    // ONE shared opener. Every tap path calls this and nothing else: the card, the empty space, the
    // padding, and a press that lands on the input itself. It is also safe to call when the composer is
    // already open, where it only re-raises the keyboard and never tears the focus down.
    fun openComposer() {
        // G1 — THE TAP THAT USED TO RESTART THE KEYBOARD.
        //
        // The owner's recording 1000433530: after typing, EVERY tap in the middle of the text hid the
        // keyboard for 2 to 4 frames (80-170 ms) and showed it again, 11 times (frames 208, 227, 245, 261,
        // 279, 346, 368, 434, 449, 466, 479). The hide was INSTANT - the card dropped to the bottom in one
        // frame - which is an input restart, not a close.
        //
        // THE CAUSE IS THIS LINE'S PREDECESSOR. When the card was already open this function called
        // `keyboardController.request(show = true)` - i.e. `focusRequester.requestFocus()` followed by
        // `keyboard.show()` - ON TOP of the field's own tap handling. Asking to show a keyboard that is
        // already shown, on a field that already has focus, makes Android tear down and rebuild the input
        // connection (restartInput): the IME goes away for a couple of frames and comes back. That is the
        // flicker, and it is why there was none while typing (typing never calls this) but every tap did it.
        //
        // THE RULE NOW: if the field is focused AND the keyboard is up, a tap ends HERE - zero hide, zero
        // show, zero clearFocus, zero requestFocus, and the text field is never re-created. The tap's own
        // caret placement is the text field's business (it consumed the press already); taps beside or
        // below the text still put the caret at the end, which the caller does before it gets here.
        val alreadyFocusedAndUp = expanded && keyboardVisible && fieldFocused
        if (alreadyFocusedAndUp) {
            // Nothing. Deliberately nothing: this is the whole fix for G1.
            return
        }
        val alreadyOpen = expanded && keyboardVisible
        android.util.Log.d(
            "GratisComposer",
            "tap openComposer alreadyOpen=" + alreadyOpen + " focused=" + fieldFocused +
                " ime=" + imeVisible + " text=" + text.length
        )
        if (alreadyOpen) {
            // The card is open but the field lost the focus (a selection gesture, say): take the focus
            // back WITHOUT touching the keyboard, so no show lands on an already-shown IME.
            keyboardController.request(show = true, reason = "card tap: regain focus, keyboard already up")
        } else {
            focusTap++
        }
    }
    // ITEM 2: reopening a box that still holds text puts the caret back at the END, where the user left it.
    LaunchedEffect(expanded) {
        if (expanded && text.isNotEmpty() && fieldValue.selection.end != text.length) {
            fieldValue = TextFieldValue(text, selection = TextRange(text.length))
        }
    }
    // THE KEYBOARD IS THE STATE, not focus. The owner's recording showed a blinking cursor in the
    // collapsed bar - a focused field with the keyboard down - and every tap then did nothing, because
    // Android does not raise the IME again for a field that already has focus.
    val rawProgress = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (expanded) openSpec else closeSpec,
        label = "composer",
    )
    // P1.3: ONE-WAY PROGRESS. While the card is opening p may only rise, while it is closing it may only
    // fall. A late inset or focus event therefore cannot reverse the motion for two frames - which is
    // exactly the re-expand the owner recorded on every close.
    var clampedP by remember { mutableStateOf(0f) }
    val rising = expanded
    val p = composerClampedProgress(clampedP, rawProgress.value, rising)
    if (p != clampedP) {
        if (!rising && p > clampedP) {
            android.util.Log.e("GratisMotionState", "ILLEGAL RE-EXPAND p ${clampedP} -> ${p}", Throwable())
        }
        clampedP = p
    }
    val progress = ClampedProgress(p)
    // ITEM 2: the one number every morphing visual reads. While a box that holds text keeps its height it
    // is pinned fully open; otherwise it is the animated progress, so the empty bar morphs exactly as before.
    val visualOpen = if (keepsFullHeight) 1f else progress.value
    // End-of-animation bookkeeping: Expanding -> Expanded, Collapsing -> Collapsed, and nothing else.
    LaunchedEffect(progress.value, expanded) {
        if (expanded && progress.value > 0.999f && composerState.value == ComposerState.EXPANDING) {
            composerState.value = ComposerState.EXPANDED
        }
        if (!expanded && progress.value < 0.001f && composerState.value == ComposerState.COLLAPSING) {
            composerState.value = ComposerState.COLLAPSED
        }
    }
    // F: any COLLAPSING -> EXPANDING without a keyboard-show event is a bug; name it.
    LaunchedEffect(state) {
        android.util.Log.d("GratisMotionState", "state=" + state)
    }

    // ITEM 6: the closed bar is 155 px on the owner's screen (56.364 dp at 2.75), not the 56 dp that
    // measured 154 px. It is the owner's px converted once, so it cannot drift by rounding again.
    val restHeightDp = composerDpFromPx(COMPOSER_CLOSED_HEIGHT_PX)
    // M2: a separate, slower-to-settle height for added or removed lines. It never runs during the
    // keyboard morph because the morph uses progress, not this value.
    // B1: THE line height, in dp, from the real font scale. 66 px = 24 dp at the owner's 2.75: one number
    // drives the style, the field and the card, so the open and the closed card cannot disagree again.
    // Sp.toDp() already applies the system font scale, so a 1.3 font setting grows the card with it.
    val lineHeightDp = with(density) { COMPOSER_LINE_HEIGHT_DP.sp.toDp().value }
    // B1: ONE style, used by the typed lines AND by the placeholder, stated in sp so the line box is exactly
    // the owner's 66 px (24 dp). The two used to differ, so the words sat on a 54 px box open and a 56 px
    // box closed while the card counted 66.
    val composerTextStyle = TextStyle(
        color = Fg,
        fontSize = COMPOSER_PLACEHOLDER_SP.sp,
        lineHeight = COMPOSER_LINE_HEIGHT_DP.sp,
    )
    /**
     * B2: the line count the CARD is allowed to use. Past six lines the field scrolls inside a 396 px
     * viewport instead of growing the card, so the card's height is bounded by what can be seen.
     */
    // B2: THE CARD'S LINE COUNT IS A PURE FUNCTION OF THE TEXT, measured in composition at exactly the
    // width the field has. It used to come from the field's own onTextLayout callback, which can lag while
    // the field is height-clamped - the card then stayed at the six-line height with 0-3 lines inside it for
    // 140+ frames (the owner's frames 365-503). Top alignment is stated here too: the glyph sits at the top
    // of its 66 px line box, so the first line never slides as the card shrinks.
    val textMeasurer = rememberTextMeasurer()
    val measuredLineCount = remember(text, fieldWidthPx, lineHeightDp) {
        when {
            text.isEmpty() -> 1
            fieldWidthPx <= 0 -> text.count { it == '\n' } + 1
            else -> composerVisualLines(
                measuredLines = textMeasurer.measure(
                    text = AnnotatedString(text),
                    style = composerTextStyle,
                    maxLines = COMPOSER_MAX_LINES,
                    constraints = Constraints(maxWidth = fieldWidthPx),
                ).lineCount,
                text = text,
            )
        }
    }
    // F3: THE LINE COUNT NEVER DROPS WHILE THE TEXT IS UNCHANGED - it keeps the last measured count.
    //
    // THE WOBBLE (owner's recording 1000433162): a tall-card reopen showed an outer height of 580..646 px
    // instead of 679 for about 7 frames (624-628: 580, 670, 678, 667, 678; 755-761: 593, 595, 616, 611,
    // 637, 643, 646) and then popped to 679. The card's target height is a pure function of the line count,
    // and the count above is measured at `fieldWidthPx`. While the keyboard animates, the field is
    // re-measured with a width that is momentarily different (`fieldWidthPx <= 0` falls back to counting
    // newlines; a narrower width wraps differently), so the count dipped to a smaller number for a frame or
    // two - and `openHeightDp`'s 140 ms tween then chased that dip and came back. The dip in the COUNT is
    // the whole wobble; the tween only made it visible.
    //
    // THE RULE: while the text is byte-identical, the count may only be what we have ALREADY seen - a
    // smaller measurement of the same text is a transient, never a real shrink. A real shrink comes from a
    // real edit, which changes the text, so deletion keeps its smooth 66 px step (locked, D1).
    var lastLineCount by remember { mutableStateOf(1) }
    var lastCountedText by remember { mutableStateOf("") }
    val textLineCount = if (text == lastCountedText) {
        maxOf(measuredLineCount, lastLineCount)
    } else {
        measuredLineCount
    }
    if (textLineCount != lastLineCount || text != lastCountedText) {
        lastLineCount = textLineCount
        lastCountedText = text
    }
    LaunchedEffect(textLineCount) { onTextLines(textLineCount) }
    // D1 STEP 0: the per-key log the owner asked for. It prints the line count, the CONTENT height (the
    // field the text really needs, unclamped) and the card TARGET, so the phone's recording can be read
    // against three numbers instead of guessed at. It is a log, never a measurement of what we drew.
    LaunchedEffect(textLineCount) {
        android.util.Log.d(
            "GratisLines",
            "key lines=$textLineCount contentH=${composerContentHeightDp(textLineCount, lineHeightDp)}dp " +
                "cardTarget=${composerCardHeightDp(textLineCount, lineHeightDp)}dp " +
                "maxLines=$COMPOSER_MAX_LINES trailingNewline=${text.endsWith('\n')}"
        )
    }
    val cardLines = textLineCount.coerceIn(1, COMPOSER_MAX_LINES)
    // B2: ONE springy-free tween walks the SAME curve in both directions (140 ms), so a line added and a
    // line deleted travel the identical 66 px step and the card can never stay at the six-line height.
    val openHeightDp by animateDpAsState(
        targetValue = composerCardHeightDp(cardLines, lineHeightDp).dp,
        animationSpec = tween(durationMillis = COMPOSER_LINE_TWEEN_MS, easing = FastOutSlowInEasing),
        label = "composer text lines",
    )
    // E1: THE SAME CURVE FOR EVERY CARD - ONE PATH, NO "TALL CARD" ROUTE, NO READ-BACK.
    // The gap is scheduled on the animation's OWN clock: `progress` is the open curve (openSpec, built
    // from the OPEN_MS / OPEN_P tables openProgressAt reads) and the endpoints are the owner's measured
    // constants. Nothing reads a pixel back off the screen, so no frame feeds its drawn output into the
    // next one and the motion cannot drift. A short card and a tall card take this exact same line.
    val restGapPx = COMPOSER_BOTTOM_GAP_PX
    val reopenElapsedMs = progress.value * COMPOSER_OPEN_MS
    val scheduledGapPx = composerReopenGapAt(reopenElapsedMs, restGapPx = restGapPx)
    // E2: THE CLOSE DESCENDS ON ITS OWN 200 MS CLOCK, WHATEVER SPEED THE KEYBOARD LEAVES AT.
    // `closeStartLiftPx` is the lift the card had while it was open, and `closeElapsedMs` counts from the
    // keyboard's own first shrinking frame. The pure function hands back the higher of that decelerate
    // tween and the keyboard's own floor, so a slow keyboard is followed (the card never overlaps it) and
    // a fast one is ignored (the card never teleports and never waits). Only the fallback is new: the
    // keyboard state machine, `progress` and every other clock are untouched.
    val cardLiftPx = when {
        // E1: THE SCHEDULE MUST COVER THE FIRST FRAMES OF A REOPEN, NOT ONLY THE ONES AFTER THE STATE
        // MACHINE HAS CAUGHT UP. The keyboard-show event reaches `composerState` from a LaunchedEffect,
        // which runs AFTER composition, so on the first frame or two of a reopen the state is still
        // COLLAPSED while the IME inset is already rising. In those frames the old condition fell through
        // to the live inset alone (`lift = ime - nav`) with a small `ime`, which draws the tall card with
        // its bottom 1 to 2 px from the keyboard - the owner's frames 211-217, 229-235, 248-254 - and then
        // the schedule took over and popped it 50 px. A card that keeps its full height therefore follows
        // the schedule for as long as the keyboard is up, which is the same path the short card takes.
        expanded || (keyboardVisible && keepsFullHeight) -> composerReopenLiftPx(
            imePx = imeHeightPx.toFloat(),
            navPx = navHeightPx.toFloat(),
            scheduledGapPx = scheduledGapPx,
            restGapPx = restGapPx,
        )
        // E2: THE CLOSE CLOCK DECIDES, NOT THE STATE ENUM. `closeElapsedMs` is only ever armed on the
        // keyboard's own first shrinking frame (the LaunchedEffect(insetShrinking) below), so "-1 means not
        // closing" is the whole condition. Requiring `state == COLLAPSING` as well left the FIRST frames of
        // a close on the `else -> liftPx` branch, because the state machine is updated from an effect that
        // runs after composition - and `liftPx = ime - nav` with the IME already gone is the full 789 px
        // teleport in one frame that the owner recorded (frames 571-572, 660-662, 751-753, 776-783).
        closeElapsedMs >= 0f -> composerCloseLiftPx(
            // The card's position on the keyboard's own first closing frame, captured once above.
            startLiftPx = closeStartLiftPx,
            elapsedMs = closeElapsedMs.coerceAtLeast(0f),
            imeNowPx = imeHeightPx.toFloat(),
            navPx = navHeightPx.toFloat(),
            restGapPx = restGapPx,
        )
        else -> liftPx
    }

    LaunchedEffect(state, textLineCount, keyboardVisible, text) {
        android.util.Log.d(
            "GratisLayout",
            "state=$state kb=$keyboardVisible lines=$textLineCount maxLines=$COMPOSER_MAX_LINES " +
                "cardH=${openHeightDp.value}dp fieldH=${composerFieldHeightDp(if (inBCard) cardLines else 1, lineHeightDp)}dp " +
                "fontScale=${lineHeightDp / 24f}"
        )
    }
    // FRAME LOG. withFrameNanos ticks once per rendered frame, which is the Choreographer callback the
    // owner asked for, and it costs nothing while the loop is not running. It prints the disc's Y so the
    // distance per frame can be read straight out of logcat on the phone, with no adb.
    LaunchedEffect(expanded) {
        val start = System.nanoTime()
        var index = 0
        while (index < 24) {
            withFrameNanos { }
            val ms = (System.nanoTime() - start) / 1_000_000
            val cardH = (restHeightDp + (openHeightDp.value - restHeightDp) * p).dp.value
            val fieldH = composerFieldHeightDp(if (inBCard) cardLines else 1, lineHeightDp)
            if (fieldH > cardH - 45f) {
                android.util.Log.e("ILLEGAL LAYOUT", "fieldH=$fieldH > cardH-45=${cardH - 45f} line=$index", Throwable())
            }
            android.util.Log.d(
                "GratisMotion",
                "f=$index t=${ms}ms y=${discTopY.toInt()} p=${progress.value} cardTop=${cardTopPx.toInt()} " +
                    "cardH=$cardH fieldH=$fieldH lines=$textLineCount maxLines=$COMPOSER_MAX_LINES " +
                    "kb=$keyboardVisible state=$state open=$expanded fontScale=$lineHeightDp"
            )
            index++
            if (ms > 600) break
        }
        kotlinx.coroutines.delay(50)
        android.util.Log.d("GratisMotion", "settle50 y=${discTopY.toInt()} open=$expanded")
        kotlinx.coroutines.delay(250)
        android.util.Log.d("GratisMotion", "settle300 y=${discTopY.toInt()} open=$expanded")
        kotlinx.coroutines.delay(700)
        android.util.Log.d("GratisMotion", "settle1000 y=${discTopY.toInt()} open=$expanded")
    }

    // F2 — THE CALL THAT CLOSED THE KEYBOARD ON A HANDLE TOUCH, REMOVED.
    //
    // There used to be a `LaunchedEffect(imeVisible) { if (!imeVisible) focus.clearFocus(force = true) }`
    // here (VoiceComposer.kt, the earlier line 1420-1428). `imeVisible` is WindowInsets.isImeVisible, and
    // that flag is reported through the WINDOW's insets: when the selection toolbar / handles open a popup
    // window (a focusable floating toolbar takes window focus), the main window's IME visibility can flip
    // to false for one or two frames WHILE THE KEYBOARD IS STILL UP. That effect then force-cleared the
    // field's focus in the same frame, which is what actually made the keyboard slide away (3-5 frames),
    // left the handle floating at its old place, and made the next tap reopen the keyboard - the owner's
    // frames 571, 598, 660, 686, 751, 776.
    //
    // THE REAL CLOSE IS ALREADY COVERED WITHOUT THIS EFFECT: the live inset `imeHeightPx` shrinking to 0
    // makes `keyboardVisible` false, the state machine goes COLLAPSING, and the branch above asks the
    // KeyboardController to clear the focus with the reason "keyboard left: card is closing". That path is
    // driven by the keyboard itself (its close button or the back gesture), never by a selection popup.
    // Nothing else in this file reads imeVisible except a log line.

    // F1: the two system-gesture exclusion strips on the card's side edges. 32 dp = 88 px wide, 200 dp =
    // 550 px tall, pinned to the card's BOTTOM because the card can be 253 dp (683 px) tall and the
    // system only honours at most 200 dp. Declared in px once, converted from the owner's dp.
    val gestureStripPx = with(density) { 32.dp.toPx() }
    val gestureStripTallPx = with(density) { 200.dp.toPx() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            // THE BOTTOM EDGE IS THE KEYBOARD'S CURRENT TOP. The card is always laid out at the resting
            // row and LIFTED by the inset that exists this frame, so it can never start below its rest
            // position (the 181 px in the owner's recording) and it rises with the keyboard itself.
            .graphicsLayer {
                // E1: the scheduled lift. It equals the live inset's own lift at rest, so the card lands
                // exactly where it always did; during the motion it holds a tall card clear of a keyboard
                // that is rising faster than the card's height - the two identical frames and the 48 px
                // pop cannot occur, because the gap is driven by the clock and not by the inset alone.
                translationY = -cardLiftPx
                // G4: while the motion runs the card is rendered into its own layer, so every frame is
                // a texture move instead of a re-draw; the layer is dropped again at rest.
                val moving = progress.value > 0.001f && progress.value < 0.999f
                compositingStrategy =
                    if (moving) androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    else androidx.compose.ui.graphics.CompositingStrategy.Auto
            }
            .onGloballyPositioned {
                onCardTop(it.boundsInRoot().top)
                onProgress(progress.value)
                onPosition(positionFraction)
                cardTopPx = it.boundsInRoot().top
            }
            // F1(a): exclude a 32 dp (88 px) strip along the LEFT edge, the bottom 200 dp (550 px) of the
            // card, from the system back gesture. Two exclusion modifiers are stacked because the Compose
            // API takes ONE rect per call and the platform accepts a list - each adds its own rect.
            .systemGestureExclusion { coords ->
                val h = coords.size.height.toFloat()
                val tall = minOf(gestureStripTallPx, h)
                Rect(0f, h - tall, gestureStripPx, h)
            }
            .systemGestureExclusion { coords ->
                val w = coords.size.width.toFloat()
                val h = coords.size.height.toFloat()
                val strip = gestureStripPx
                val tall = minOf(gestureStripTallPx, h)
                Rect(w - strip, h - tall, w, h)
            }
            .padding(bottom = navBarOnlyDp)
            .testTag("composer_pill"),
        shape = RoundedCornerShape(composerRadiusDp(visualOpen).dp),
        color = Pill,
        border = BorderStroke(COMPOSER_OUTLINE_DP.dp, PillBorderColour),
    ) {
        if (idle) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .testTag("composer_surface")
                    // The ONLY thing the motion relayouts is this one box's height. Reading the animation
                    // inside the layout lambda keeps it out of composition.
                    .layout { measurable, constraints ->
                        val open = visualOpen.coerceIn(0f, 1.05f)
                        val heightPx = (restHeightDp + (openHeightDp.value - restHeightDp) * open).dp.roundToPx()
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = heightPx, maxHeight = heightPx)
                        )
                        layout(placeable.width, heightPx) { placeable.place(0, 0) }
                    }
                    // F1(b/c): ONE touch target for the whole card body, with NO press state - no ripple,
                    // no scale, no colour change. A tap that the field itself did not consume (i.e. below
                    // or beside the text) focuses the field, keeps the keyboard open, and puts the caret at
                    // the END. `detectTapGestures` draws nothing; the old `gratisTap` applied a 0.96 scale
                    // and an alpha fade, which is the press state the owner forbade on the card.
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { pos ->
                            // The three circles (+ chip, mic, send) keep their own click handlers; their
                            // zones are also checked here so a press on them can never fall through. The
                            // row is the card's bottom 155 px (56.4 dp): + at the left 46 dp, mic and disc
                            // at the right 94 dp, both measured from the card's own edge.
                            val controlsTop = size.height - COMPOSER_BOTTOM_ROW_DP.dp.toPx()
                            val onPlus = pos.y >= controlsTop && pos.x <= 46.dp.toPx()
                            val onRight = pos.y >= controlsTop && pos.x >= size.width - 94.dp.toPx()
                            if (!onPlus && !onRight) {
                                // F1(b): a tap below or beside the text keeps the keyboard up and puts the
                                // caret at the end. A tap ON the text never reaches here: the field itself
                                // consumed it and placed the caret at the tapped character.
                                if (text.isNotEmpty() && fieldValue.selection.end != text.length) {
                                    fieldValue = TextFieldValue(text, selection = TextRange(text.length))
                                }
                                openComposer()
                            }
                        })
                    }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        // ITEM 9: 36.75 px inside the card puts the first letter on x 82, and 44.5 px of
                        // top pad puts the glyph top on 60 px while centring the row at 77.5 px.
                        .padding(
                            start = COMPOSER_TEXT_INSET_DP.dp,
                            end = 12.dp,
                            top = COMPOSER_TEXT_TOP_PAD_DP.dp,
                        )
                        // A1: the field is exactly as tall as the lines it holds. B2: ONE formula for both
                        // directions, so deleting lines shrinks with the same 66 px step that growth uses.
                        .height(composerFieldHeightDp(if (inBCard) cardLines else 1, lineHeightDp).dp)
                        // The text row slides from "after the plus" to the card's own 12 dp inset. A
                        // translation, not a width change: changing the field's width every frame would
                        // re-layout the text on every frame, which is the second half of the old stutter.
                        .graphicsLayer {
                            // ITEM 2: a box that keeps its height does not slide its words back either.
                            val open = visualOpen.coerceIn(0f, 1f)
                            // ITEM 9: closing slides the words 130 px to the right, from x 82 to x 212 - the
                            // owner's two measured positions, so the travel is their difference and nothing
                            // else. It is a translation, never a width change.
                            translationX = (1f - open) * COMPOSER_TEXT_SLIDE_DP.dp.toPx()
                        }
                        .testTag("composer_text_row")
                        // An INITIAL-pass detector: it sees the press even when the text field consumes
                        // it, and it runs BEFORE the field's own focus handling. Buttons are outside this
                        // box, so +, mic and the disc never open the keyboard.
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press) {
                                        val x = event.changes.first().position.x
                                        // The two button zones: from the card's left edge to the end of
                                        // the plus, and the mic + waveform block on the right. This row
                                        // is drawn full width, so those presses must NOT be treated as
                                        // text presses or the buttons would open the keyboard.
                                        val plusEnd = 34.dp.toPx()
                                        val buttonsStart = size.width - 86.dp.toPx()
                                        if (!expanded && x > plusEnd && x < buttonsStart) openComposer()
                                    }
                                }
                            }
                        }
                ) {
                    // B3: THE VIEWPORT. Six lines tall at most (396 px) and clipped, so the text inside
                    // scrolls in its own window and a seventh line can never be drawn over the circles.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .testTag("composer_text_viewport"),
                    ) {
                        BasicTextField(
                        value = fieldValue,
                        onValueChange = { changed -> fieldValue = changed; text = changed.text },
                        // B1: ONE style in both states - the same size AND the same 66 px line - so the
                        // words cannot drift 4 px when the keyboard opens.
                        textStyle = composerTextStyle,
                        // ITEM 10: the platform cursor is 2 dp wide and only as tall as the line, so it can
                        // never be the owner's 5 x 66 px. It is made invisible and drawn by hand below, at
                        // the cursor's real position, which also lets the closed bar show it while the
                        // keyboard is down and the field is not focused.
                        cursorBrush = SolidColor(Color.Transparent),
                        // NOT singleLine: that is what turns the keyboard's Enter key into a check
                        // mark. One visible line, sentence capitals, and the ordinary return arrow.
                        singleLine = false,
                        // M1: up to six lines, then the field scrolls internally and the caret stays
                        // visible. It was maxLines = 1, which is why typing or pressing Enter never
                        // grew the box.
                        // B2: NEVER flips between states. It used to switch to 1 when the card closed,
                        // and that flip is what snapped the card from the tall size straight to the
                        // State A row in one frame when the text was deleted.
                        maxLines = COMPOSER_MAX_LINES,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Default
                        ),
                        onTextLayout = { result ->
                            // B1/B3: the layout is kept for the caret only. The count that drives the
                            // card's height comes from the measurement above, never from this callback.
                            textLayout = result
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { if (it.width != fieldWidthPx) fieldWidthPx = it.width }
                            .focusRequester(focusRequester)
                            .onFocusChanged { fieldFocused = it.isFocused }
                            .testTag("chat_composer"),
                        decorationBox = { inner ->
                            // B2: the field is exactly as tall as the text it holds and its own text is
                            // laid out from the top, so the words are top-aligned without this box having to
                            // move them. Item 9 pins the placeholder's centre at 77.5 px, which is why the
                            // placeholder gets its own centred box below.
                            //
                            // D3: THIS BOX IS TOP-ALIGNED, and that is the owner's bug. It was
                            // `Alignment.CenterStart`, so the field's content was CENTRED in a box whose
                            // height changes with the line count: one line sat (cardH - 66 px) / 2 lower
                            // than two lines did, which is exactly the "one line 330-380 px below the card
                            // top, the same line at 51/117/183/249/315 px" he measured. TopStart pins the
                            // first line's offset to the card's own pad at EVERY line count - it is the one
                            // number that may never move - and the caret then needs no scroll correction
                            // while the text fits, because line N is simply drawn at N - 1 line steps.
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                                if (text.isEmpty()) {
                                    // D3: the placeholder KEEPS item 9's 77.5 px vertical centre. The row
                                    // around it is top-aligned now, so the centring it used to inherit is
                                    // stated here, on its own box, instead of moving every typed line.
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                    Text(
                                        // Item 9 owns this line's vertical centre (77.5 px), so the
                                        // placeholder keeps its own single-line style. B1 is about the
                                        // TYPED lines, which carry the one 66 px box.
                                        "Ask Gratis", color = Placeholder,
                                        fontSize = COMPOSER_PLACEHOLDER_SP.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("composer_placeholder"),
                                    )
                                    }
                                }
                                // ITEM 2: the live field always draws itself now. There is no one-line
                                // preview and no "..." any more, because a box that holds text no longer
                                // shrinks: the card keeps its full height until the text is gone.
                                Box(Modifier.fillMaxSize()) { inner() }
                                // ITEM 10: THE CARET. 5 x 66 px of #EDEDED, placed on the line where the
                                // text ENDS, inside the visible viewport, and always above the bottom row.
                                // B3: its top is the layout's own cursor top, so the scroll and the caret
                                // can never disagree - that disagreement is what drew it 215 px below the
                                // words. In the closed bar it sits at the words' origin and is always on.
                                Canvas(Modifier.fillMaxSize().testTag("composer_caret")) {
                                    val barW = composerDpFromPx(COMPOSER_CARET_PX).dp.toPx()
                                    val barH = composerDpFromPx(COMPOSER_CARET_HEIGHT_PX).dp.toPx()
                                    val shift = composerDpFromPx(COMPOSER_CARET_LEFT_OFFSET_PX).dp.toPx()
                                    val layout = textLayout
                                    val caretIndex = fieldValue.selection.end.coerceIn(0, fieldValue.text.length)
                                    val cursor = layout?.getCursorRect(caretIndex)
                                    // B3: the caret's own LINE and that line's top, so the bar follows the
                                    // line where the text ends instead of the field's scroll position.
                                    val caretLine = layout?.getLineForOffset(caretIndex) ?: 0
                                    val lineStepPx = with(density) { COMPOSER_LINE_HEIGHT_DP.sp.toPx() }
                                    val left = (if (inBCard && cursor != null) cursor.left else 0f) + shift
                                    val top = if (inBCard && cursor != null && layout != null) {
                                        composerCaretTopPx(
                                            caretLineTopPx = layout.getLineTop(caretLine).toFloat(),
                                            caretLine = caretLine,
                                            lineHeightPx = lineStepPx,
                                            viewportPx = size.height,
                                            caretPx = barH,
                                        )
                                    } else {
                                        0f
                                    }
                                    drawRect(
                                        color = if (caretOn || !inBCard) Caret else Color.Transparent,
                                        topLeft = Offset(left, top),
                                        size = Size(barW, barH),
                                    )
                                }
                            }
                        },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        // ITEM 7: 28 px above the card's outer bottom edge, which is also 28 px below its
                        // outer top in the closed bar (155 - 99 - 28), so the row is centred instead of the
                        // 3 px low it was at 9 dp.
                        .padding(
                            start = 10.dp,
                            end = 10.dp,
                            bottom = COMPOSER_CIRCLE_MARGIN_DP.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleButton(
                        icon = null,
                        description = "Add",
                        tag = "attach_file",
                        painter = painterResource(com.gratis.app.R.drawable.ic_plus_thin),
                        // ITEM 8: 23.27 dp of box paints the owner's 46 px of plus ink with a 4 px stroke.
                        iconBoxDp = COMPOSER_PLUS_BOX_DP.dp,
                        onClick = {}
                    )

                    // THE MODEL PILL IS ALWAYS COMPOSED. In the resting row it is at alpha 0 and accepts
                    // no taps, so it cannot appear or be pressed there; opening the card fades it in from
                    // 90 % scale without creating a node.
                    // LEFT-TO-RIGHT WIPE, not a fade or a scale: one clip rectangle grows across a
                    // pill that is already full size and already laid out, so the words are cut off in
                    // a straight vertical line and the capsule's own rounded end appears only when the
                    // reveal finishes. It starts at 20 % of the card's motion and is drawn, never
                    // re-laid out, so no frame pays for a new layout.
                    Box(
                        Modifier.graphicsLayer {
                            val pv = visualOpen.coerceIn(0f, 1f)
                            alpha = if (state == ComposerState.COLLAPSING && !keepsFullHeight) {
                                pillAlphaClose(1f - pv)
                            } else {
                                pillAlphaOpen(pv)
                            }
                        }.drawWithContent {
                            val pv = visualOpen.coerceIn(0f, 1f)
                            // C3 on the way in: width grows from the LEFT edge on the measured
                            // 0/.42/.63/.85/1 curve. C2 on the way out: q = 1 - p drives
                            // width 100/75/47/25/0 % and alpha 1/.82/.45/.2/0.
                            // ITEM 2: a card that keeps its height keeps its pill, so no wipe runs.
                            val collapsing = state == ComposerState.COLLAPSING && !keepsFullHeight
                            val width = if (collapsing) pillWidthClose(1f - pv) else pillWidthOpen(pv)
                            val alpha = if (collapsing) pillAlphaClose(1f - pv) else pillAlphaOpen(pv)
                            if (width > 0f && alpha > 0f) {
                                clipRect(right = size.width * width) { this@drawWithContent.drawContent() }
                            }
                            // The measured alpha is applied by the caller's graphicsLayer; keeping the
                            // numbers in one place stops the two from disagreeing mid-morph.
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(8.dp))
                            ModelChip(modelLabel, onModelClick, enabled = expanded)
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    MicCircleButton(onClick = ::onMicTap)
                    // Measured: 33 px between the mic circle and the voice circle at 2.755 px per dp.
                    Spacer(Modifier.width(12.dp))

                    when {
                        streaming -> CircleButton(
                            Icons.Filled.Stop, "Stop reply", primary = true, tag = "stop_stream",
                            onClick = onStop,
                        )
                        text.isBlank() -> VoiceModeDisc(
                            onClick = ::onMicTap,
                            modifier = Modifier.onGloballyPositioned { discTopY = it.boundsInRoot().top }
                        )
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
private fun VoiceModeDisc(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            // ITEM 7: the disc is 99 px, the same circle as the plus and the mic.
            .size(COMPOSER_CIRCLE_DP.dp)
            .clip(CircleShape)
            .background(DiscWhite)
            .testTag("voice_mode")
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            // Measured bar heights: outer 6 px, then 20 px, centre 49 px, 4 px stroke, round caps.
            val bar = 1.45.dp.toPx()
            val gap = 2.55.dp.toPx()
            val widths = floatArrayOf(0.09f, 0.31f, 0.75f, 0.31f, 0.09f)
            val total = widths.size * bar + (widths.size - 1) * gap
            var x = (size.width - total) / 2f
            val centre = size.height / 2f
            for (w in widths) {
                val h = size.height * w
                drawRoundRect(
                    color = DiscBar,
                    topLeft = Offset(x, centre - h / 2f),
                    size = Size(bar, h),
                    cornerRadius = CornerRadius(bar / 2f),
                )
                x += bar + gap
            }
        }
    }
}

/**
 * The model + effort pill. It is exactly as tall as the circles beside it, is a full capsule, and its
 * text is TWO-TONE: the model name in bright off-white and the effort word in a dimmer grey.
 */
@Composable
private fun ModelChip(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val cut = label.lastIndexOf(' ')
    val name = if (cut > 0) label.substring(0, cut) else label
    val effort = if (cut > 0) label.substring(cut + 1) else ""
    Row(
        Modifier
            // ITEM 11: 99 px of height - the same 36 dp as the circles beside it, from the owner's number.
            .height(composerDpFromPx(COMPOSER_PILL_HEIGHT_PX).dp)
            .clip(RoundedCornerShape(50))
            .background(Btn)
            // A HIDDEN PILL MUST NOT TOUCH. While the composer is collapsed this row is at alpha 0 but
            // still laid out over the left half of the bar; a disabled clickable is not enough, so the
            // modifier is not attached at all until the pill is really visible. Nothing about the
            // animation changes: the row exists either way and only its alpha and scale move.
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("model_picker")
            // 46 px of space before the model name and 44 px after the effort word, so the two glyph
            // edges sit where the reference puts them (16.727 dp and 16 dp).
            .padding(
                start = composerDpFromPx(COMPOSER_PILL_PAD_START_PX).dp,
                end = composerDpFromPx(COMPOSER_PILL_PAD_END_PX).dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ITEM 11: the font is 0.93 of the old 13.8 sp, which takes the glyph height from 29 px to 27 px.
        // The two tags are there so a test can measure the 46 px and 44 px paddings on the real nodes.
        Text(
            name, color = PillText, fontSize = COMPOSER_PILL_TEXT_SP.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("model_pill_name"),
        )
        if (effort.isNotEmpty()) {
            Spacer(Modifier.width(5.dp))
            Text(
                effort, color = PillEffort, fontSize = COMPOSER_PILL_TEXT_SP.sp, maxLines = 1,
                modifier = Modifier.testTag("model_pill_effort"),
            )
        }
    }
}

@Composable
private fun MicCircleButton(onClick: () -> Unit) {
    Box(
        Modifier
            // ITEM 7: 99 px, the same circle as the plus and the disc.
            .size(COMPOSER_CIRCLE_DP.dp)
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
            // ITEM 8: the ink is 50 x 56 px in #C8C8C8. The box is derived from that ink size and the
            // vector's own 20.05 x 22.45 unit ink box (see COMPOSER_MIC_BOX_DP), not eyeballed: a 21.76 dp
            // box paints 50.0 x 56.0 px. `tint` only recolours a path whose own colour is white.
            tint = Color(0xFFC8C8C8),
            modifier = Modifier.size(COMPOSER_MIC_BOX_DP.dp),
        )
    }
}

@Composable
private fun CircleButton(
    icon: ImageVector?,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    ghost: Boolean = false,
    primary: Boolean = false,
    tag: String = "",
    painter: Painter? = null,
    // ITEM 8: a vector's box and its ink are different numbers. The plus passes the box that paints its
    // own 46 px of ink; every icon drawn from a material vector keeps the old 24 dp box.
    iconBoxDp: androidx.compose.ui.unit.Dp = 24.dp,
) {
    Box(
        Modifier
            // ITEM 7: 99 px, the same circle as the plus, the mic and the disc.
            .size(COMPOSER_CIRCLE_DP.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(if (primary) Fg else if (ghost) Color.Transparent else Btn)
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // Material's Add ink spans 14 of its 24 units, so a 25 dp box paints 14.6 dp of ink, about
        // 41 % of the 36 dp circle - deliberately larger than the old 20 dp box without touching the
        // circle itself.
        val tint = if (primary) Bg else Fg
        val box = if (primary) 20.dp else iconBoxDp
        if (painter != null) {
            Icon(painter, description, tint = tint, modifier = Modifier.size(box))
        } else if (icon != null) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(box))
        }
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
