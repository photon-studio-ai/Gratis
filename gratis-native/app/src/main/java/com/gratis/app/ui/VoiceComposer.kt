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
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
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

/**
 * P1: THE CARET'S DRAWN RECT, for the P1 tests only.
 *
 * The caret is a `drawRect` inside a `Canvas`, so there is no node whose text or colour a Compose test can
 * read. This semantics key publishes the rect the bar is actually drawn at, in the field's VIEWPORT
 * coordinates (the text's own position minus the scroll), so a test can assert that the caret follows the
 * text, the cursor index and a finger scroll. It draws nothing and takes no space.
 */
internal val ComposerCaretRectKey = SemanticsPropertyKey<Rect>("ComposerCaretRect")

/**
 * ROUND 17 ITEM 1 (owner, 2026-12-28): how many times a tap in the box asked the keyboard to show.
 * A tap anywhere in the box except its buttons and cards focuses the field and shows the keyboard -
 * also when the field already has focus (the caret is drawn while the keyboard is closed). This
 * counter lets a JVM test prove the request without a real IME (the fake controller records the same
 * call). It draws nothing and takes no space.
 */
internal val ComposerKeyboardShowCountKey = SemanticsPropertyKey<Int>("ComposerKeyboardShowCount")

// ---- C1: the caret's solid-then-blink rule ---------------------------------------------------------
/** How long the caret stays SOLID after the last keystroke, Backspace, Enter, paste, tap, cursor move or selection change. */
internal const val COMPOSER_CARET_SOLID_MS = 500L
/** How long each half of the blink lasts once the solid phase has ended (500 ms off, then 500 ms on). */
internal const val COMPOSER_CARET_BLINK_MS = 500L

/**
 * C1: the caret's rule, as a pure function of the time since the last caret event.
 *
 * The caret is SOLID for 500 ms after the last keystroke / Backspace / Enter / paste / tap / cursor move /
 * selection change, then OFF 500 ms, ON 500 ms, OFF 500 ms ... for ever.
 *
 * So t = 0, 200 and 480 are on (still in the solid phase), t = 520 is off (first blink off), and t = 1020 is
 * on again (the first blink on). The caller resets the event time on every event, which is why typing at a
 * normal pace never reaches the solid phase's end and the caret never goes off while the owner types.
 */
internal fun caretBlinkOn(msSinceLastEvent: Long): Boolean {
    if (msSinceLastEvent < COMPOSER_CARET_SOLID_MS) return true
    val phase = (msSinceLastEvent - COMPOSER_CARET_SOLID_MS) / COMPOSER_CARET_BLINK_MS
    return phase % 2L == 1L
}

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
 * From the screen's bottom edge up to the CLOSED box's outer bottom edge: 2400 - 2168 = 232 px
 * (84.36 dp at the phone's 2.75 px/dp). The dock fills the 232 px below the resting box; its own height
 * is this same constant, so the box's bottom edge IS the dock's top edge.
 */
internal const val COMPOSER_RESTING_LIFT_PX = 232f

/**
 * E4: WHICH bottom gap the page uses, as one pure rule so the closed bar and the open card can never be
 * confused for each other. While the keyboard is up the page uses the open card's 46 px; while it is down
 * the page uses the resting lift (item E, 2026-12-23: the box now rests on y 2168 above the bottom dock,
 * 232 px above the screen bottom). This boolean form is the full-screen, no-gesture-bar value the E4
 * layout test measures; the app reads the live inset-aware form below.
 */
internal fun composerPageBottomGapDp(open: Boolean): Float =
    if (open) COMPOSER_OPEN_BOTTOM_GAP_DP else composerDpFromPx(COMPOSER_RESTING_LIFT_PX)

/**
 * E: THE PAGE'S BOTTOM GAP AS A LIVE FUNCTION OF THE KEYBOARD AND THE GESTURE BAR, in px.
 *
 * The composer sits above the page's bottom edge and pads itself by the gesture bar (`navBarOnlyDp`), so
 *   card bottom = screenBottom - gap - ime - nav      (ime = 0 while the keyboard is down).
 * Closed the card must rest on 2168 px = 2400 - 232: gap = 232 - nav (187 px with the owner's 45 px
 * gesture bar). Open the card keeps its locked place: gap = 46 px and the box rides the keyboard.
 * In between the gap shrinks with the keyboard, so the card does NOT move until the keyboard's top
 * passes it (232 - nav - ime), and only then rises with the keyboard. The rule is continuous for every
 * ime, so the first keyboard frame cannot jump the box.
 */
internal fun composerPageBottomGapPx(imePx: Int, navPx: Int, dockShown: Boolean = true): Float {
    // ITEM 3 (owner, 2026-12-23): THE BAR IS ONLY ON THE EMPTY NEW CHAT. The 232 px resting lift exists
    // to make room for that bar; a chat WITH messages has no bar, and the owner's reference then rests
    // the small box at 2157..2310 px (the old 46 px gap above the gesture bar). So when no bar is shown
    // the gap is the plain 46 px the open card always used, and the box's bottom is 2400 - 46 - nav =
    // 2310 px on the phone (nav 44), matching the reference's 2310. With the bar shown the rule is the
    // unchanged E rule: 232 - nav closed, continuous as the keyboard rises.
    if (!dockShown) return COMPOSER_OPEN_BOTTOM_GAP_PX
    val resting = COMPOSER_RESTING_LIFT_PX - navPx
    return if (imePx <= 0) resting else maxOf(COMPOSER_OPEN_BOTTOM_GAP_PX, resting - imePx)
}

/** The live rule above, in dp for the page's padding. */
internal fun composerPageBottomGapDpFor(imePx: Int, navPx: Int, dockShown: Boolean = true): Float =
    composerDpFromPx(composerPageBottomGapPx(imePx, navPx, dockShown))

/**
 * ROUND 3 (owner, 2026-12-23): HOW FAR THE BOX'S BOTTOM EDGE HAS TRAVELLED UP FROM ITS REST PLACE,
 * in px, from the live keyboard inset alone - exactly the lift the box's own layout produces:
 *   bottom(ime) = screenH - gap(ime) - ime - nav,  bottom(0) = screenH - gap(0) - nav
 * so the lift is gap(ime) + ime - gap(0). Continuous with the gap rule above: 0 until the keyboard's
 * top passes the box, then 1 px per px. Pure, so the greeting and the tests can read the same number.
 */
internal fun composerBoxLiftPx(imePx: Float, navPx: Float, dockShown: Boolean = true): Float {
    if (imePx <= 0f) return 0f
    // No bar: the page gap is the constant 46 px, so the box rises 1:1 with the keyboard.
    if (!dockShown) return imePx
    val restGap = COMPOSER_RESTING_LIFT_PX - navPx
    val gap = maxOf(COMPOSER_OPEN_BOTTOM_GAP_PX, restGap - imePx)
    return (gap + imePx - restGap).coerceAtLeast(0f)
}

/** The open card's height for a line count, in px: 287 px for one line, 66 px per extra line. */
internal fun composerOpenCardHeightPx(lines: Int): Float =
    COMPOSER_OPEN_ONE_LINE_PX + COMPOSER_LINE_STEP_PX * (lines.coerceIn(1, COMPOSER_MAX_LINES) - 1)

/**
 * ROUND 5 (owner, 2026-12-24): THE BOX'S HEIGHT IN PX FROM ONE VALUE.
 *
 * Without attachments: base = 155 + (open - 155) * visualOpen (the locked two-row bar).
 * With attachments: the owner's three-row layout is ALWAYS the base `open + 285 px` (572 px for one
 * line): thumbnails 22..286, text row 330..396 (centre 363), buttons 445.5..544.5 (centre 495).
 * [attachmentLiftPx] is 0..285, animated by ChatScreen: 0 = no attachment block, 285 = the full block.
 *   height = base + (open + 285 - base) * (attachmentLiftPx / 285)
 * so the whole box (including the text field's own row) is ONE value; with 0 it is exactly the old height.
 */
internal fun composerLayoutHeightPx(
    openPx: Float,
    visualOpen: Float,
    attachmentLiftPx: Float,
    closedPx: Float = COMPOSER_CLOSED_HEIGHT_PX,
): Float {
    val base = closedPx + (openPx - closedPx) * visualOpen.coerceIn(0f, 1f)
    val t = (attachmentLiftPx.coerceAtLeast(0f) / AttachmentMotion.EXTRA_HEIGHT_PX).coerceIn(0f, 1f)
    val full = openPx + AttachmentMotion.EXTRA_HEIGHT_PX
    return base + (full - base) * t
}

/**
 * ROUND 3: THE BOX'S PROGRESS FROM CLOSED TO OPEN - its TOP EDGE's travel, 0..1, the ONE number the
 * greeting is computed from.
 *
 *   box top = screenH - gap(ime) - ime - nav - height(morph)
 *   closed (rest):  bottom(0) - closedHeight
 *   open (full keyboard): bottom(fullIme) - openHeight
 * so progress = (lift(ime) + heightGrowth * morph) / (lift(fullIme) + heightGrowth) with
 * heightGrowth = openHeight - closedHeight, which is the card's own open growth (132 px for one line,
 * -1 for the grid) and 0 when the box holds text (such a box keeps its full height while the keyboard
 * hides). [fullImePx] is the keyboard's FULL height: WindowInsets.imeAnimationTarget while it opens
 * (known from the first animated frame), and the largest height seen while it closes.
 * ROUND 5 adds the attachment gain: the three-row box is taller by (open + 285 - base) * t (285 * t when
 * the box holds text), so the greeting follows the box when attachments make it taller too; with 0 this
 * is the round-3 formula exactly.
 *
 * The greeting reads this in its draw phase (after the box's layout in the same frame), so the box's
 * top and the greeting's top are the same progress in the same frame: 0 -> 980 px, 1 -> 590 px.
 */
internal fun composerBoxTopProgress(
    imePx: Float,
    navPx: Float,
    fullImePx: Float,
    morph: Float,
    lines: Int,
    hasText: Boolean,
    dockShown: Boolean = true,
    // ROUND 4/5: the attachment block's height (0..285 px) is part of the box's top travel, so the
    // greeting that reads this progress follows the box when attachments make it taller too. 0 - the
    // default, and the only value in every pre-round-4 test - leaves the locked 980 / 590 keyboard
    // series exactly as it was.
    attachmentLiftPx: Float = 0f,
): Float {
    val restHeightPx = COMPOSER_CLOSED_HEIGHT_PX
    val openHeightPx = composerOpenCardHeightPx(lines)
    val heightGrowth = if (hasText) 0f else (openHeightPx - restHeightPx)
    val full = composerBoxLiftPx(fullImePx, navPx, dockShown) + heightGrowth
    if (full <= 0.01f) return 0f
    // The box's top moves by the attachment height it actually gains over its attachment-free height:
    //   with no text: base = 155 + (open - 155) * morph, so the gain is (open + 285 - base) * t;
    //   with text:   base = open (a box with text keeps its full height), so the gain is 285 * t.
    val m = morph.coerceIn(0f, 1f)
    val baseHeightPx = if (hasText) openHeightPx else restHeightPx + (openHeightPx - restHeightPx) * m
    val t = (attachmentLiftPx.coerceAtLeast(0f) / AttachmentMotion.EXTRA_HEIGHT_PX).coerceIn(0f, 1f)
    val attachGainPx = (openHeightPx + AttachmentMotion.EXTRA_HEIGHT_PX - baseHeightPx) * t
    val now = composerBoxLiftPx(imePx, navPx, dockShown) + heightGrowth * m + attachGainPx
    // No upper clamp: attachments can put the box above its attachment-free open place and the greeting's
    // own 330 px floor is what keeps it on screen. The keyboard-only range is still 0..1.
    return (now / full).coerceAtLeast(0f)
}

/**
 * E: THE DOCK'S SLIDE. The dock moves down with the keyboard by exactly the lift the box gets
 * (keyboard minus gesture bar, never negative), so it leaves the screen smoothly as the keyboard rises
 * and is wholly off-screen while it is open (787 px down at the owner's 832 px keyboard = dock top 2955
 * px, past the 2400 px screen bottom).
 */
internal fun composerDockLiftPx(imePx: Int, navPx: Int): Float =
    (imePx - navPx).coerceAtLeast(0).toFloat()

// ---- ITEM 8: the ICON INK, which is what the owner measures, not the icon's box. -------------------
// A vector drawable paints its ink inside a 24-unit viewport, and the caller gives it a box in dp. So
//     ink_px  = ink_units x (box_dp / 24) x 2.75
// and the box that puts the owner's ink size on screen is
//     box_dp  = ink_px x 24 / (ink_units x 2.75).
// Deriving it (instead of eyeballing a box) is why the number in the report is a measurement and not a
// guess: the same two lines give 46 px for the plus and 56 px for the mic's height.
internal const val COMPOSER_VECTOR_VIEWPORT_UNITS = 24f

/**
 * ROUND 23 PART 5 (owner, 2026-01-02): both composer icons are now the Lucide vector drawables
 * (ic_plus_thin / ic_mic: 24 unit grid, stroke 2, round caps and joins). Lucide's plus ink is 16
 * units (14 of line + 2 stroke); the box is still chosen so the VISIBLE ink stays the owner's 46 px
 * (the stroke is Lucide's 2/16 of the ink = 5.75 px, one stroke width everywhere). Lucide's mic ink
 * is 16 x 22 units, so a 50 px wide mic is 68.75 px tall (was 50 x 56 with the old hand-drawn mic).
 */
internal const val COMPOSER_PLUS_INK_PX = 46f
internal const val COMPOSER_PLUS_STROKE_PX = 5.75f
internal const val COMPOSER_PLUS_INK_UNITS = 16f
internal const val COMPOSER_PLUS_STROKE_UNITS = 2f

/** Item 8 / ROUND 23 PART 5: the Lucide mic keeps the 50 px width; its ink box is 16 x 22 units. */
internal const val COMPOSER_MIC_INK_W_PX = 50f
internal const val COMPOSER_MIC_INK_H_PX = 68.75f
internal const val COMPOSER_MIC_INK_W_UNITS = 16f
internal const val COMPOSER_MIC_INK_H_UNITS = 22f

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
/** ROUND 16 ITEM B: the pill roll's current progress (0 = old text leaving, 1 = new text in place). */
internal val PillRollProgressKey = SemanticsPropertyKey<Float>("PillRollProgress")
/** ROUND 21 ITEM 3: the model pill's live drawn alpha, so the removal test can prove it is invisible
 *  before the shrinking text row can reach it. */
internal val ComposerPillAlphaKey = SemanticsPropertyKey<Float>("ComposerPillAlpha")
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
 * S1: THE CLEARANCE THE CURSOR'S LINE KEEPS FROM THE BOX'S EDGES.
 *
 * The owner asked for the whole cursor line (66 px = 24 dp) to be visible with about 12 dp of padding at the
 * top and at the bottom edge above the bottom row of buttons. The card's own layout already puts the field's
 * bottom 49.5 px above the circles, so this 12 dp is the extra room the SCROLL must leave when it can: it is
 * the band [clear, viewport - clear] the cursor's line is kept inside. It is only reachable while the scroll
 * has room - the first line of the text cannot be moved down and the last line of the text sits on the box's
 * bottom edge when the scroll is at its maximum, which is what "scrolled to the end" means.
 */
internal val COMPOSER_CURSOR_CLEARANCE_DP = 12f

/**
 * S1: THE LEAST AMOUNT THE TEXT MUST SCROLL SO THE CURSOR'S LINE IS SEEN.
 *
 * STEP 0 (COMPOSER_DONE.md) names the cause: P1 took the field's internal cursor-follow away (the field is no
 * longer height-clamped, so its own `TextFieldScrollerPosition.maximum` is 0) and nothing else brings the
 * cursor into view while typing, so the box stayed on lines 1-7 for 7.4 s while the owner typed on line 8+.
 *
 * This is the replacement rule, as a pure function so a test can drive it:
 *   - nothing to scroll (content fits the box) -> 0, so five lines never scroll;
 *   - the cursor's line below the band -> scroll DOWN just enough for its bottom to reach the band's bottom;
 *   - the cursor's line above the band -> scroll UP just enough for its top to reach the band's top;
 *   - the result is always inside [0, contentHeight - viewportHeight], so it can never bounce and never jumps
 *     to the top.
 * The scroll is the least amount that satisfies the cursor's line: scrolling by that number and no more is
 * what keeps a small deletion from moving the text at all.
 */
internal fun composerCursorScrollPx(
    lineTopPx: Float,
    lineBottomPx: Float,
    contentHeightPx: Float,
    viewportHeightPx: Float,
    clearancePx: Float,
): Float {
    if (viewportHeightPx <= 0f) return 0f
    val maxScroll = (contentHeightPx - viewportHeightPx).coerceAtLeast(0f)
    if (maxScroll <= 0f) return 0f
    // A band taller than the box is impossible; a box shorter than the line's own height keeps no clearance.
    val clear = clearancePx.coerceIn(0f, (viewportHeightPx / 2f).coerceAtLeast(0f))
    val bandTop = clear
    val bandBottom = (viewportHeightPx - clear).coerceAtLeast(bandTop)
    var target = 0f
    // First: the bottom of the line must be inside the band, which only ever scrolls DOWN.
    if (lineBottomPx - bandBottom > target) target = lineBottomPx - bandBottom
    // Then: the top of the line must be inside the band, which only ever scrolls UP from where we are.
    if (target > lineTopPx - bandTop) target = lineTopPx - bandTop
    return target.coerceIn(0f, maxScroll)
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

/**
 * ROUND 21 ITEM 3 (owner, 2026-12-30): "Ask Gratis overlaps the model pill" during the last-attachment
 * collapse. Cause: while the box shrank, the text row moved down into the pill's row and the pill was
 * still fading on its own attachVisual curve. FIX: when the last attachment is collapsing (no
 * attachments left, attachVisual 1 -> 0), the pill must be fully gone BEFORE the text enters its band:
 * as soon as the lift starts falling the pill fades out over the first 25 % of that fall (t 1.0 -> 0.75),
 * which is before the text bottom reaches the pill row (t < 0.625). While attachments remain (middle
 * removal) the pill stays unchanged.
 */
internal fun pillRemovalFade(attachVisual: Float, attachmentsEmpty: Boolean): Float {
    if (!attachmentsEmpty) return 1f
    val t = attachVisual.coerceIn(0f, 1f)
    if (t >= 1f) return 1f
    return ((t - 0.75f) / 0.25f).coerceIn(0f, 1f)
}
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
    // ROUND 12 ITEM 2 (owner, 2026-12-27): called on EVERY change that leaves text in the field, so a
    // file error can clear the moment the user types (the Boolean onHasText only fires on the first
    // character). Default no-op, so every existing call and test is unchanged.
    onTextChanged: () -> Unit = {},
    // THE ONE HOISTED STATE, and the only reason it exists: a device test has no keyboard, and the
    // environment may even report one that is not there, so the geometry tests must SAY which side of the
    // keyboard they are measuring. Null - the default everywhere in the app - means the live keyboard
    // decides, exactly as before. It is not a control and it draws nothing.
    keyboardVisibleOverride: Boolean? = null,
    // ROUND 3 (owner, 2026-12-23): THE SAME KIND OF SEAM FOR THE KEYBOARD'S INSET. Null everywhere in
    // the app means the live WindowInsets.ime; a test may state the inset, and then the box's bottom
    // travel is that exact inset (the same 1:1 travel imePadding gives), so a JVM test can drive a
    // keyboard animation frame by frame. It changes nothing when null.
    imeOverridePx: Int? = null,
    // ROUND 17 ITEM 1 (owner, 2026-12-28): THE ONE FOCUS + KEYBOARD GATE IS BACK.
    //
    // A tap anywhere in the box (except its buttons and cards) focuses the field AND asks the keyboard
    // to show, even if the field already has focus (the caret shows while the keyboard is closed). The
    // tap and the after-picker focus request both go through ONE KeyboardController: production is
    // PlatformKeyboardController (focusRequester.requestFocus() then keyboard.show()); a test may inject
    // a recording fake through this seam. When the field is focused and the keyboard is already up, a
    // tap makes NO request at all, so the owner's G1 rule (no IME restart / flicker on a tap in the
    // text) still holds - and the two locked tests that inject a recorder while the keyboard is up
    // still record zero requests.
    keyboardControllerOverride: KeyboardController? = null,
    // ROUND 4 (owner, 2026-12-24): ATTACHMENTS IN THE CHAT BOX. The list lives in ChatScreen; the box
    // grows upward by attachmentLiftPx (0..270 px, animated by ChatScreen), the row sits 20 px in from
    // the box's left and 24 px below its top, and the strip's own add/remove motion is in
    // ComposerAttachmentStrip.kt. Everything defaults to "no attachments", so every existing call and
    // every locked geometry (closed 155 px, open 287 px, 66 px per line) is unchanged.
    attachments: List<ComposerAttachment> = emptyList(),
    // ROUND 16 ITEM C: the id of a FILE just returned by the picker (its card scales up then its X fades in).
    enteringFileId: String? = null,
    attachmentLiftPx: Float = 0f,
    attachmentRemoval: AttachmentRemovalEvent? = null,
    onAddClick: () -> Unit = {},
    onRemoveAttachment: (ComposerAttachment) -> Unit = {},
    // ROUND 5 ITEM 4: tapping a thumbnail (not its X) opens the preview.
    onPreviewAttachment: (ComposerAttachment) -> Unit = {},
    // ROUND 5 ITEM 1: after the picker returns the field takes focus and the keyboard opens. The token
    // is incremented by ChatScreen after a pick; 0 (the default, and every existing test) makes NO
    // focus or keyboard request, so the locked "this composer requests no keyboard" tests still hold.
    focusRequestToken: Int = 0,
) {
    val context = LocalContext.current
    // VARIANT B: `LocalSoftwareKeyboardController`, `LocalFocusManager`, `FocusRequester`,
    // `PlatformKeyboardController` and the one-gate `keyboardController` ARE ALL GONE. This composer never
    // asks for focus, never clears it, never shows or hides the keyboard. The field does all of it itself.
    // ROUND 5 ITEM 1: ONE exception, and only for an explicit pick: `focusRequestToken` > 0 (a new value)
    // focuses the field and asks the keyboard to show. Token 0 never calls either, so the locked tests
    // that assert "no keyboard request" stay true.
    val focusRequester = remember { FocusRequester() }
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    // ROUND 17 ITEM 1: the ONE keyboard/focus gate is back for the box tap and the picker return.
    // A test can inject a recording fake; production uses the platform focus requester + IME show.
    val focusManager = LocalFocusManager.current
    val keyboardController: KeyboardController = keyboardControllerOverride ?: PlatformKeyboardController(
        softwareKeyboard, focusManager, focusRequester
    )
    // ROUND 17 ITEM 1: whether the field currently has focus is tracked again (the old variant-B
    // logging-only observer could not know it): a tap must focus an unfocused field, and must still
    // re-show the keyboard on a field that already has focus (the caret shows, the keyboard is closed).
    var fieldFocused by remember { mutableStateOf(false) }
    // How many taps asked the keyboard to show (published for the JVM tests).
    var keyboardShowRequests by remember { mutableStateOf(0) }
    LaunchedEffect(focusRequestToken) {
        if (focusRequestToken > 0) {
            runCatching {
                keyboardController.request(show = true, reason = "picker returned: focus and show keyboard")
            }
            keyboardShowRequests = keyboardShowRequests + 1
        }
    }
    val currentOnSend by rememberUpdatedState(onSend)
    // The has-text callback can change identity between recompositions; the effect below must always call
    // the newest one, or the greeting would be told about the first lambda for ever.
    val currentOnHasText by rememberUpdatedState(onHasText)
    val currentOnTextChanged by rememberUpdatedState(onTextChanged)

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
        if (text.isNotEmpty()) currentOnTextChanged()
    }
    // ROUND 9 ITEM 2 (owner, 2026-12-25): CLEAR THE FIELD IN THE SAME FRAME AS "Sending...".
    // `fieldValue` is what BasicTextField draws; the old send only cleared `text`, so the placeholder
    // switched to "Sending..." at once while the old fieldValue ("Hi") was still drawn over it until
    // LaunchedEffect(text) ran a frame later. Clearing both here, in the same click/voice event that
    // calls onSend (which flips the chat into its sending state), leaves no frame with both.
    fun clearFieldText() {
        fieldValue = TextFieldValue("")
        text = ""
    }
    // The layout of the last text pass, so the caret can be placed on the cursor's own line.
    // P1: NOT used by the caret any more - it is written during the field's MEASURE pass and the caret's draw
    // read it one frame late (the owner's frames 1014-1068). The caret is derived from a layout measured in
    // composition below; this state is kept because removing it is outside P1's scope.
    var textLayout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    // P1: THE FIELD'S OWN VERTICAL SCROLL, OURS. The field's internal `TextFieldScrollerPosition` is not
    // exposed by the TextFieldValue API, so the caret could not know where the text really sat: its formula
    // assumed "the cursor is on the bottom line". With `Modifier.verticalScroll(textScroll)` on the field the
    // offset is a value we read, the caret can be drawn inside the scrolled content, and a finger scroll moves
    // the text AND the caret together.
    val textScroll = rememberScrollState()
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
                    val merged = if (text.isBlank()) out else "$text $out"
                    if (sendAfter) {
                        // Voice auto-send: clear fieldValue + text BEFORE the send flips the composer
                        // to "Sending...", exactly like the send arrow (round 9 item 2).
                        val outgoing = merged.trim()
                        clearFieldText()
                        currentOnSend(outgoing)
                    } else {
                        text = merged
                    }
                }
            },
        )
    }
    DisposableEffect(Unit) { onDispose { speech.cancel() } }

    fun beginRecording() {
        // VARIANT B: `keyboardController.request(show = false, reason = "dictation: microphone started")`
        // is DELETED. Starting dictation no longer touches the keyboard at all.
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
    // B1: THE KEYBOARD'S LIVE INSET IS THE VISIBILITY FLAG. isImeVisible only turns true once the
    // keyboard has FINISHED sliding in, which is why the card sat in its collapsed State A for 13
    // frames on top of the rising keyboard. The current animated inset is > 0 from the first moving
    // frame, so the machine enters Expanding on frame 1 - the same trigger the open uses.
    //
    // VARIANT B: `fieldFocused` and `focusTap` are GONE. They were the two inputs the deleted focus
    // machine read; the only focus observer left is the logging-only onFocusChanged on the field.
    val density = LocalDensity.current
    val imeHeightPx = imeOverridePx ?: WindowInsets.ime.getBottom(density)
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
    // VARIANT B (the step-6 decision, written down): THE CLOSE CLOCK IS GONE.
    //
    // `LaunchedEffect(insetShrinking)` armed a 200 ms cockpit clock on the keyboard's first shrinking
    // frame (a withFrameNanos loop) and that clock fed `composerCloseLiftPx` -> `cardLiftPx` ->
    // translationY. It touched no focus and no keyboard, BUT its ONLY consumer was the hand-written card
    // travel this variant deletes, so it went with it. The one thing it also did is kept, as one line in
    // the composition body: `closeElapsedMs = -1f` means "not closing", so the `when` that picks the lift
    // still falls through to the live inset (`liftPx`) - the inset `imePadding()` itself observes.
    var closeElapsedMs by remember { mutableStateOf(-1f) }
    // WHERE THE CLOSE STARTS FROM. VARIANT B keeps the value for the log/position fraction but nothing
    // animates with it: `translationY` is gone, `imePadding()` moves the card.
    var closeStartLiftPx by remember { mutableStateOf(0f) }
    // ITEM 3: THE CARD STARTS FOLDING ON THE FIRST FRAME THE KEYBOARD MOVES DOWN. Waiting for
    // `isImeVisible` to go false cost 3-4 dead frames (it only flips after the IME has finished sliding),
    // which is why the shrink looked late and the whole close took 13-14 frames. The live inset decides.
    val keyboardVisible = keyboardVisibleOverride ?: composerKeyboardVisible(imeHeightPx, hideStarted)
    // ROUND 17 ITEM 1: THE TAP-TO-KEYBOARD RULE. A tap anywhere in the box except its buttons and
    // cards focuses the field AND asks the keyboard to show, even if the field already has focus.
    // When the field is focused and the keyboard is already visible (the owner's G1 rule) it makes NO
    // request at all, so the IME is never restarted / flickered by a tap on the text.
    val imeVisible = WindowInsets.isImeVisible
    // A live copy for the pointer handler: pointerInput(Unit) is created once and captures plain
    // values, so a stale `keyboardVisible` would make the decision wrong after the keyboard opened.
    // `keyboardVisible` is the live IME inset (> 0 and not closing) or the test's override; that is
    // the SAME flag the card's state machine uses. (WindowInsets.isImeVisible was tried too, but the
    // JVM test environment reports it true with no keyboard at all - CI run 52288255365 - and it only
    // flips after the IME has fully finished, so it is not used for the decision.)
    val keyboardUpNow = rememberUpdatedState(keyboardVisible)
    fun requestKeyboardForTap() {
        // THE RULE, in one line: while the keyboard is already UP a tap in the box makes NO focus and
        // NO keyboard request (the owner's G1 rule - asking again restarts the IME and flickers). When
        // the keyboard is DOWN a tap in the box ALWAYS asks for focus + show - also when the field
        // already has focus (the caret shows while the keyboard is closed) and also when it does not
        // (the left part of the closed box, where the field's own bounds never reach).
        if (!keyboardUpNow.value) {
            runCatching {
                keyboardController.request(show = true, reason = "box tap: focus and show keyboard")
            }
            keyboardShowRequests = keyboardShowRequests + 1
        }
    }
    // FOUR STATES, DISCRETE EVENTS ONLY. The card used to derive "expanded" from the live keyboard
    // height, so a late inset event during the close flipped it back to expanded for two frames - the
    // double toggle the owner filmed. Now only a keyboard-show start and a keyboard-hide start move it,
    // and every other event is ignored until the animation ends.
    val composerState = remember { mutableStateOf(ComposerState.COLLAPSED) }
    LaunchedEffect(keyboardVisible) {
        val now = composerState.value
        val next = composerNextState(now, keyboardVisible)
        // VARIANT B: the `keyboardController.request(show = false, reason = "keyboard left: card is
        // closing")` that used to stand here (guarded by `fieldFocused`) is GONE. This effect is now a
        // pure state transition and a log line; it makes no keyboard and no focus call at all.
        if (next == ComposerState.EXPANDING && now == ComposerState.COLLAPSING) {
            // ITEM 4: a tap arrived while the card was closing. Say so, because a cancel that does not
            // reverse the running clock is exactly the dead tap the owner filmed.
            android.util.Log.d("GratisMotionState", "REVERSE collapse cancelled, expanding from the live height")
        }
        if (next != now) composerState.value = next
    }
    // VARIANT B: `LocalTextToolbar`, the `textToolbar.hide()` call and the whole toolbar-dismissal
    // comment block are GONE. So are `keyboardGoing` and `closingNow`, which existed only to decide
    // when to call hide(). The platform selection toolbar is now entirely the platform's business.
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
    // ROUND 5 ITEM 1: how much of the attachment block is present (0..1) and whether the box is in its
    // three-row form. Declared BEFORE inBCard so the field's own state can read it.
    val attachVisual = (attachmentLiftPx / AttachmentMotion.EXTRA_HEIGHT_PX).coerceIn(0f, 1f)
    val attachPresent = attachments.isNotEmpty() || attachmentRemoval != null || attachVisual > 0.001f
    // ROUND 5 ITEM 1: with attachments the field is always in its full three-row form (all its lines
    // and its caret sit in the field), so `inBCard` is true for an attachment box too.
    val inBCard = idle && (state != ComposerState.COLLAPSED || keepsFullHeight || attachPresent)
    // ITEM 10: the caret's blink.
    var caretOn by remember { mutableStateOf(true) }
    // C1: every keystroke, Backspace, Enter, paste, tap, cursor move or selection change makes the caret
    // SOLID for 500 ms, then it blinks 500 ms off / 500 ms on. `fieldValue.text` and `fieldValue.selection`
    // cover the text and cursor events; `caretTapTick` covers a tap that lands where the caret already is
    // (the selection does not change, so the key alone would not restart the blink).
    var caretTapTick by remember { mutableStateOf(0) }
    val lastCaretEventAtMs = remember { longArrayOf(0L) }
    // P1: seven slots - on/off, x, y, cursor index, scroll, text length, last event time.
    val caretLogKey = remember { longArrayOf(-1L, -1L, -1L, -1L, -1L, -1L, -1L) }
    LaunchedEffect(fieldValue.text, fieldValue.selection, caretTapTick) {
        lastCaretEventAtMs[0] = SystemClock.uptimeMillis()
        caretOn = true
        delay(COMPOSER_CARET_SOLID_MS)
        while (true) {
            caretOn = false
            delay(COMPOSER_CARET_BLINK_MS)
            caretOn = true
            delay(COMPOSER_CARET_BLINK_MS)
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
    // VARIANT B: none of the above can happen any more, because the card is no longer positioned by
    // us at all - `Modifier.imePadding()` lifts it with the platform's own animated inset, and the
    // scheduled gap, the close clock and the reopen schedule are all deleted (see REMOVALS.md).
    // `liftPx` survives only because the greeting's position fraction is still read from it.
    val liftPx = (imeHeightPx - navHeightPx).toFloat().coerceAtLeast(0f)
    // E1: one fraction for the greeting. It is the card's POSITION, not its height - the height has
    // its own (much longer) close clock, which is why the greeting used to lag 8 frames behind.
    var maxLiftPx by remember { mutableStateOf(1f) }
    if (liftPx > maxLiftPx) maxLiftPx = liftPx
    val positionFraction = (liftPx / maxLiftPx).coerceIn(0f, 1f)
    // VARIANT B: `LaunchedEffect(focusTap) { hide, delay(30), show }` AND THE WHOLE `openComposer()`
    // FUNCTION ARE GONE, together with every caller of it (the card body's detectTapGestures handler and
    // the Initial-pass opener on the text row). Nothing in this file requests focus, clears focus, raises
    // or lowers the keyboard except the platform itself. A tap on the card now reaches the field and
    // nowhere else.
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
    // ITEM 5 (owner, 2026-12-23): SENDING IS THE SMALL BOX. While a reply is streaming the box is the
    // 155 px closed bar whatever the keyboard is doing: the props (pill, mic, mic-disc, send) are gone
    // and the box shows only plus, "Sending..." and the dark stop circle. `open` below is 0 so the
    // layout lambda measures the REST height, and the model pill's wipe reads 0.
    val sending = streaming
    val visualOpen = if (sending) 0f else if (keepsFullHeight) 1f else progress.value
    // ROUND 4: how much of the attachment block is present, 0..1. The box's extra height and the pill's
    // visibility read it; the greeting reads the same lift in ChatScreen, so box and greeting cannot drift.
    val attachmentAction = !sending && (attachments.isNotEmpty() || attachVisual > 0.001f)
    // ROUND 5 ITEM 1: the three-row box exists from the moment an attachment is present (or animating in
    // or out); the text field is in its open position and shows all its lines from then on - even with
    // empty text and the keyboard down - so the field can never be painted under the buttons.
    val fieldOpen = if (attachPresent) maxOf(visualOpen, attachVisual, 0.001f) else visualOpen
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
    // P1: THE CARET'S LAYOUT, MEASURED IN COMPOSITION FROM THE CURRENT TEXT AND WIDTH.
    //
    // WHY NOT THE FIELD'S `onTextLayout`: that callback runs inside the field's MEASURE pass, and the caret's
    // draw read the state it writes one frame late - the owner's frames 1014-1068, where 7 short lines "Hi"
    // were on screen while the caret still sat at x 276 px, the end of the long line that had just been
    // deleted. A layout measured here is recomputed whenever the TEXT or the WIDTH changes, i.e. before the
    // draw that follows the same recomposition, so there is no frame in which the caret can use an old one.
    //
    // `maxLines` is unbounded here on purpose: the caret must be placeable on ANY line of the text, not only
    // on the seven that fit the viewport.
    val caretLayout = remember(text, fieldWidthPx, lineHeightDp) {
        textMeasurer.measure(
            text = AnnotatedString(text),
            style = composerTextStyle,
            maxLines = Int.MAX_VALUE,
            constraints = Constraints(maxWidth = fieldWidthPx.coerceAtLeast(1)),
        )
    }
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
    // S1: KEEP THE CURSOR'S LINE IN VIEW WHILE TYPING, DELETING, PASTING, UNDOING OR MOVING THE CURSOR.
    //
    // STEP 0 (COMPOSER_DONE.md) proves why the box froze: the legacy field's cursor-follow is its INTERNAL
    // scroller, and P1 removed the height clamp that drove it (`maxLines = Int.MAX_VALUE`, so
    // `TextFieldScrollerPosition.maximum` is 0), and the field asks for a bring-into-view only when it GAINS
    // FOCUS (CoreTextField.kt:337-346) - never while typing. Nothing was left to scroll our own
    // `textScroll`, so the words stayed at offset 0 while the caret went below the box (owner's frames
    // 378-556).
    //
    // The rule below runs ONLY when the text, the cursor, the width, the line count or the open state
    // changes. A finger scroll changes none of those keys, so a manual scroll keeps winning until the next
    // keystroke or cursor move - exactly as the owner asked. `dispatchRawDelta` applies the whole move
    // synchronously: no animation, no spring, no bounce, and the offset is clamped to the scroll range, so a
    // shorter text can never be scrolled.
    //
    // WHY `textScroll.maxValue` IS ALSO A KEY: the scroll range is published by the scrolling container's
    // MEASURE pass (`ScrollingLayoutNode.measure`, Scroll.kt:424-427 `scrollerState.maxValue = side`), and an
    // effect can be dispatched before that pass of the frame that carries the new text. On the keystroke that
    // adds the 8th line the range is still 0 (the 7-line box is exactly full), so that first attempt would be
    // clamped to nothing and the box would lag one keystroke behind. Reading the range here makes the effect
    // run again the moment the measure pass publishes it, so the line is on screen in the same frame or the
    // next one. The range changes ONLY when the text or the box changes, never while a finger scrolls.
    val cursorIndex = fieldValue.selection.end.coerceIn(0, text.length)
    LaunchedEffect(
        text,
        cursorIndex,
        fieldWidthPx,
        cardLines,
        inBCard,
        lineHeightDp,
        textScroll.maxValue,
    ) {
        if (fieldWidthPx <= 0) return@LaunchedEffect
        val cursorLine = caretLayout.getLineForOffset(cursorIndex)
        val viewportPx = with(density) {
            composerFieldHeightDp(if (inBCard) cardLines else 1, lineHeightDp).dp.toPx()
        }
        val targetPx = composerCursorScrollPx(
            lineTopPx = caretLayout.getLineTop(cursorLine).toFloat(),
            lineBottomPx = caretLayout.getLineBottom(cursorLine).toFloat(),
            contentHeightPx = caretLayout.size.height.toFloat(),
            viewportHeightPx = viewportPx,
            clearancePx = with(density) { COMPOSER_CURSOR_CLEARANCE_DP.dp.toPx() },
        )
        textScroll.dispatchRawDelta(targetPx - textScroll.value)
        if (DebugLog.SHOW_DEBUG_LOG) {
            DebugLog.add(
                "SCROLL",
                "index=$cursorIndex lineTop=${caretLayout.getLineTop(cursorLine)} " +
                    "lineBottom=${caretLayout.getLineBottom(cursorLine)} " +
                    "scroll=${textScroll.value} visible=${viewportPx.toInt()} " +
                    "target=${targetPx.toInt()} content=${caretLayout.size.height}",
            )
        }
    }
    // B2: ONE springy-free tween walks the SAME curve in both directions (140 ms), so a line added and a
    // line deleted travel the identical 66 px step and the card can never stay at the six-line height.
    val openHeightDp by animateDpAsState(
        targetValue = composerCardHeightDp(cardLines, lineHeightDp).dp,
        animationSpec = tween(durationMillis = COMPOSER_LINE_TWEEN_MS, easing = FastOutSlowInEasing),
        label = "composer text lines",
    )
    // VARIANT B (the step-6 decision, written down in full): THE CARD'S TRAVEL IS `Modifier.imePadding()`.
    //
    // Everything that used to be here is DELETED, not tuned: `restGapPx`, `reopenElapsedMs`,
    // `scheduledGapPx = composerReopenGapAt(...)`, the whole `when` that picked between
    // `composerReopenLiftPx`, `composerCloseLiftPx` and the live `liftPx`, and the `translationY =
    // -cardLiftPx` on the root's graphicsLayer that consumed its result. That was ~200 lines of our own
    // keyboard/inset animation; the owner's order for this variant is "use only imePadding()", so the
    // platform's inset is now the only thing that lifts the card and none of our clocks can fight it.
    // The pure functions themselves stay in the file (unit tests read them); nothing here calls them.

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

    // VARIANT B: THE `imeVisible` EFFECT IS GONE, comment and all. In main this comment described a
    // `LaunchedEffect(imeVisible) { if (!imeVisible) focus.clearFocus(force = true) }` that had already
    // been removed; the last line of it said the flag survived "except a log line". That log line is the
    // effect below, and it is the ONLY thing in this file that reads the IME visibility: it writes the
    // flip down and touches nothing, which is the whole keyboard instrumentation of this variant.
    LaunchedEffect(imeVisible) {
        DebugLog.add(if (imeVisible) "KEYBOARD show" else "KEYBOARD hide", "isImeVisible=$imeVisible")
    }

    // VARIANT B: `gestureStripPx` / `gestureStripTallPx` are gone with the two systemGestureExclusion
    // modifiers that were their only readers. Nothing in this file excludes a system gesture any more.
    // VARIANT B: `Modifier.imePadding()` IS THE ONLY KEYBOARD TRAVEL IN THIS FILE, and it is on this
    // wrapper - OUTSIDE the Surface - on purpose: inside the Surface's own modifier chain the padding
    // would sit under the card's fill and the dark rectangle would grow to cover the keyboard's edge.
    // Here the platform moves the whole finished card up by the IME inset and nothing of ours moves it.
    val imeTravelModifier = if (imeOverridePx != null) {
        Modifier.padding(bottom = with(density) { imeOverridePx.toDp() })
    } else {
        Modifier.imePadding()
    }
    // ROUND 17 ITEM 1: the tap exclusion map. Every button and every attachment card records its own
    // bounds here; a tap that lands on one is left to that control (no focus, no keyboard request).
    // A tap anywhere else in the box focuses the field and asks the keyboard to show.
    // Plain remembered holders, not snapshot state: they are written in the layout pass and read in
    // the pointer handler, never read by a composable, so they must not invalidate anything.
    val blockRects = remember { mutableMapOf<String, Rect>() }
    val cardRootHolder = remember { arrayOf(Rect.Zero) }
    val pillEnabledHolder = remember { booleanArrayOf(false) }
    fun markBlock(key: String, rect: Rect) {
        if (blockRects[key] != rect) blockRects[key] = rect
    }
    // ROUND 11 ITEM 1: the composer card's CURRENT height, read by the removal ghost (it is pinned to
    // its old screen position while the height shrinks). The ghost is drawn as a sibling of the Surface,
    // outside the card's clip(shape). Round 11 item 2 removed the add fly, so the strip no longer needs
    // this value.
    val composerBoxHeightNowPx = with(density) {
        composerLayoutHeightPx(openHeightDp.toPx(), visualOpen.coerceIn(0f, 1.05f), attachmentLiftPx)
    }
    Box(modifier = modifier.fillMaxWidth().then(imeTravelModifier)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned {
                    onCardTop(it.boundsInRoot().top)
                    onProgress(progress.value)
                    onPosition(positionFraction)
                    cardTopPx = it.boundsInRoot().top
                }
                // VARIANT B: the two systemGestureExclusion strips and the graphicsLayer lift are GONE.
                // `imePadding()` on the root is the only keyboard machinery this file has left, and it is
                // the platform's, not ours (see REMOVALS.md).
                //
                // THE NAVIGATION-BAR PADDING IS KEPT, and it is not keyboard machinery: it is the static
                // gesture-bar height that keeps the resting card off the bottom edge when no keyboard is up.
                // `imePadding()` contributes NOTHING while the IME is down, so without this line the card
                // would sit under the gesture bar - a layout regression that would make variant B's flicker
                // test meaningless, because "the card moved" would have a second, unrelated cause.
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
                        .onGloballyPositioned { cardRootHolder[0] = it.boundsInRoot() }
                        .semantics { this[ComposerKeyboardShowCountKey] = keyboardShowRequests }
                        .testTag("composer_surface")
                        // The ONLY thing the motion relayouts is this one box's height. Reading the animation
                        // inside the layout lambda keeps it out of composition.
                        .layout { measurable, constraints ->
                            val open = visualOpen.coerceIn(0f, 1.05f)
                            // ROUND 5 ITEM 1: ONE height value. Without attachments it is exactly the old
                            // 155 / 287 px card. With attachments it is the owner's three-row box: 572 px
                            // for one line (open one line + 285), the whole height animated from the current
                            // height by the same `attachmentLiftPx` that moves the text row, the greeting and
                            // the thumbnails. The bottom edge stays put; the top grows upward.
                            val openPx = openHeightDp.toPx()
                            val heightPx = composerLayoutHeightPx(openPx, open, attachmentLiftPx).roundToInt()
                            val placeable = measurable.measure(
                                constraints.copy(minHeight = heightPx, maxHeight = heightPx)
                            )
                            layout(placeable.width, heightPx) { placeable.place(0, 0) }
                        }
                        // ROUND 17 ITEM 1: THE BOX TAP. In the Initial pass (before any child consumes
                        // the press) a down that is NOT on a button or an attachment card focuses the
                        // field and asks the keyboard to show. It never consumes the event, so the text
                        // field still places its caret and the buttons still click. (Variant B had left
                        // only a logger here, which is why tapping the left part of the closed box - where
                        // the field does not reach - did nothing.)
                        .pointerInput(Unit) {
                            // `density` HERE IS THE LocalDensity OBJECT, not a number: inside
                            // pointerInput it did not shadow the composable's local `val density`, so
                            // `1f / density` was Float divided by a Density and failed to compile (CI
                            // 50744131467, variant B only). `.density` is the float it needs.
                            val dpPerPx = 1f / density.density
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                DebugLog.add(
                                    "TAP",
                                    "${(down.position.x * dpPerPx).toInt()},${(down.position.y * dpPerPx).toInt()}dp"
                                )
                                val rootPos = Offset(
                                    cardRootHolder[0].left + down.position.x,
                                    cardRootHolder[0].top + down.position.y,
                                )
                                val onControl = blockRects.any { (key, rect) ->
                                    (key != "pill" || pillEnabledHolder[0]) && rect.contains(rootPos)
                                }
                                if (!onControl) requestKeyboardForTap()
                                caretTapTick++
                            }
                        }
                ) {
                    // ROUND 4: the attachment row sits above the text, 20 px from the box's left edge and
                    // 24 px below its top. It is drawn first so the text and controls keep their own places;
                    // the 270 px block that holds it is the box's own extra height (see the layout above).
                    if (attachments.isNotEmpty() || attachmentRemoval != null || attachmentLiftPx > 0.5f) {
                        // ROUND 12 ITEM 3: THE THUMBNAIL ROW IS HARD-CLIPPED TO THE BAND ABOVE THE TEXT
                        // ROW. The row's bottom is the text row's top inset plus the live attachment
                        // lift, so it grows UPWARD with the card. Before this, a new tile at cardTop + 22
                        // painted over the text row, the "+" and "Ask Gratis" while the card was still
                        // short. Now no tile, spinner or X can ever be drawn outside the row, at any
                        // frame of the composer height animation.
                        val stripBandHeightPx = with(density) { COMPOSER_TEXT_TOP_PAD_DP.dp.toPx() } +
                            attachmentLiftPx.coerceAtLeast(0f)
                        // ROUND 17 ITEM 1: each CARD is a control: tapping a card opens its preview
                        // (or its X removes it) and must not also open the keyboard. The blank space
                        // around the cards is still box, so a tap there opens the keyboard.
                        // Current tile ids drive which recorded rectangles still count.
                        val tileKeys = attachments.map { "tile_${it.id}" }.toSet()
                        DisposableEffect(attachments.map { it.id }) {
                            blockRects.keys.retainAll { !it.startsWith("tile_") || it in tileKeys }
                            onDispose { }
                        }
                        ComposerAttachmentStrip(
                            attachments = attachments,
                            removal = attachmentRemoval,
                            onRemove = onRemoveAttachment,
                            onPreview = onPreviewAttachment,
                            enteringFileId = enteringFileId,
                            onTileBounds = { id, rect -> markBlock("tile_$id", rect) },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .height(with(density) { stripBandHeightPx.toDp() })
                                .clipToBounds(),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            // ITEM 9: 36.75 px inside the card puts the first letter on x 82, and 44.5 px of
                            // top pad puts the glyph top on 60 px while centring the row at 77.5 px.
                            .padding(
                                start = COMPOSER_TEXT_INSET_DP.dp,
                                end = 12.dp,
                                // ROUND 4: the text and controls keep their exact places on screen while the
                                // box grows upward for attachments - the text row moves down inside the card by
                                // the same lift the card's top edge moves up by.
                                top = COMPOSER_TEXT_TOP_PAD_DP.dp + with(density) { attachmentLiftPx.toDp() },
                            )
                            // A1: the field is exactly as tall as the lines it holds. B2: ONE formula for both
                            // directions, so deleting lines shrinks with the same 66 px step that growth uses.
                            .height(composerFieldHeightDp(if (inBCard) cardLines else 1, lineHeightDp).dp)
                            // The text row slides from "after the plus" to the card's own 12 dp inset. A
                            // translation, not a width change: changing the field's width every frame would
                            // re-layout the text on every frame, which is the second half of the old stutter.
                            .graphicsLayer {
                                // ITEM 2: a box that keeps its height does not slide its words back either.
                                // ROUND 5: a box with attachments is always in its open position (x 82), so
                                // the field is where the open box puts it the moment an attachment exists.
                                val open = fieldOpen.coerceIn(0f, 1f)
                                // ITEM 9: closing slides the words 130 px to the right, from x 82 to x 212 - the
                                // owner's two measured positions, so the travel is their difference and nothing
                                // else. It is a translation, never a width change.
                                translationX = (1f - open) * COMPOSER_TEXT_SLIDE_DP.dp.toPx()
                            }
                            .testTag("composer_text_row")
                            // VARIANT B: the Initial-pass opener on this row (`if (!expanded) openComposer()`)
                            // is GONE with the rest of our focus machinery. Presses reach the field directly.
                    ) {
                        // B3: THE VIEWPORT. Six lines tall at most (396 px) and clipped, so the text inside
                        // scrolls in its own window and a seventh line can never be drawn over the circles.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .testTag("composer_text_viewport"),
                        ) {
                            // VARIANT B: the field's creation and destruction are logged here and proved on
                            // the phone. This effect touches no focus and no keyboard.
                            DisposableEffect(Unit) {
                                DebugLog.add("TEXTFIELD created")
                                onDispose { DebugLog.add("TEXTFIELD disposed") }
                            }
                            BasicTextField(
                            // ROUND 9 ITEM 2: while `text` is empty the field draws EMPTY, so even a
                            // stale fieldValue can never paint the old words over "Sending...". Normal
                            // typing writes both states together, so this changes nothing while editing.
                            value = if (text.isEmpty()) TextFieldValue("") else fieldValue,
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
                            //
                            // P1: THE FIELD IS NO LONGER HEIGHT-CLAMPED HERE. `maxLines` only fed the field's
                            // own `heightInLines`, and that clamp was what made the TEXT scroll inside the
                            // field with an offset the composer could not read. The composer still owns the
                            // card's height (7 lines max, `cardLines`); the field now lays the whole text out
                            // and OUR `Modifier.verticalScroll(textScroll)` scrolls it, so the caret can be
                            // drawn in the same coordinate space as the words.
                            maxLines = Int.MAX_VALUE,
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
                                // The size/tag/focus modifiers stay OUTSIDE the scroll on purpose: the
                                // "chat_composer" node keeps the VIEWPORT's bounds (the field's 44.5 px top and
                                // its width), which the soak tests measure.
                                .onSizeChanged { if (it.width != fieldWidthPx) fieldWidthPx = it.width }
                                // ROUND 17 ITEM 1: the focus state is RECORDED AGAIN, and the observer must
                                // sit ABOVE the focusRequester in the chain (the documented order:
                                // onFocusChanged ... focusRequester) or it never receives the events - the
                                // old "logging only" observer placed after focusRequester never fired, which
                                // is why fieldFocused stayed false and every tap was treated as unfocused.
                                .onFocusChanged {
                                    fieldFocused = it.isFocused
                                    DebugLog.add(if (it.isFocused) "FOCUS gained" else "FOCUS lost")
                                }
                                // ROUND 5 ITEM 1: the seam above focuses this field after a pick. The
                                // token 0 default never calls it, so no existing behaviour changes.
                                .focusRequester(focusRequester)
                                .testTag("chat_composer")
                                // P1: OUR OWN VERTICAL SCROLL. Inside it, the text and the caret Canvas share
                                // one coordinate space, so a finger scroll moves the words AND the caret.
                                // S1 CORRECTION: THE FIELD DOES NOT SCROLL THIS STATE FOR US. In Compose
                                // 1.7.4's legacy CoreTextField the cursor is kept visible by its own internal
                                // scroller - disabled here, because `maxLines` no longer clamps the field
                                // (CoreTextField.kt:703-712, TextFieldScroll.kt:277-296) - and a bring-into-view
                                // request is made only when the field GAINS FOCUS (CoreTextField.kt:337-346),
                                // never while typing. That is the frozen box in the owner's frames 378-556, so
                                // the composer now scrolls this state itself in the S1 effect above.
                                .verticalScroll(textScroll),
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
                                // P1: THE BOX KEEPS THE VIEWPORT'S HEIGHT AS ITS FLOOR. Inside the scroll it
                                // is measured with an UNBOUNDED height, so `fillMaxSize` would have made it as
                                // tall as the text only - and the placeholder's 77.5 px centre (item 9) moved
                                // up by half of the 3 px difference between one line box and the text's own
                                // line height. `heightIn(min = the field's height)` restores the floor while
                                // still letting a longer text make the box (and the scroll content) taller.
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(
                                            min = composerFieldHeightDp(
                                                if (inBCard) cardLines else 1,
                                                lineHeightDp,
                                            ).dp,
                                        ),
                                    contentAlignment = Alignment.TopStart,
                                ) {
                                    // ROUND 5 ITEM 1: the field is ALWAYS there and editable, so the
                                    // "Ask Gratis" hint is shown whenever the field is empty - with
                                    // attachments too (it is the only hint that the row is a text field).
                                    if (text.isEmpty()) {
                                        // ITEM 5: the placeholder reads "Sending..." while the reply streams
                                        // and "Ask Gratis" otherwise (the owner's Sending state).
                                        // D3: the placeholder KEEPS item 9's 77.5 px vertical centre. The row
                                        // around it is top-aligned now, so the centring it used to inherit is
                                        // stated here, on its own box, instead of moving every typed line.
                                        //
                                        // P1: THE PLACEHOLDER'S BOX KEEPS THE FIELD'S HEIGHT. Inside the scroll
                                        // this Box is measured with an unbounded height, and a `fillMaxSize`
                                        // box would then be as tall as the placeholder's own line (63 px) instead
                                        // of the field's one 66 px line box - the centre moved from 77.5 to
                                        // 76 px, which `item9TheWordsSitAtX212ClosedAndX82Open` caught.
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = composerFieldHeightDp(1, lineHeightDp).dp),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                        Text(
                                            // Item 9 owns this line's vertical centre (77.5 px), so the
                                            // placeholder keeps its own single-line style. B1 is about the
                                            // TYPED lines, which carry the one 66 px box.
                                            if (sending) "Sending..." else "Ask Gratis", color = Placeholder,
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
                                    // In the closed bar it sits at the words' origin and is always on.
                                    //
                                    // P1: THE POSITION IS RECOMPUTED FROM THE CURRENT LAYOUT, EVERY TIME THE
                                    // TEXT, THE CURSOR, THE WIDTH OR THE SCROLL CHANGES. `caretLayout` is
                                    // measured in composition from the CURRENT text and the CURRENT field width
                                    // (line ~1338), NOT from the field's measure-phase `onTextLayout` state, so
                                    // there is no frame that can draw the caret with an old layout - the old
                                    // code's x 276 px after the owner deleted his long line. The Canvas lives
                                    // INSIDE `Modifier.verticalScroll(textScroll)`, so its coordinates are the
                                    // TEXT's coordinates: the bar is drawn at the cursor line's own top and the
                                    // scroll moves it together with the words. When the cursor's line leaves the
                                    // viewport the bar is simply drawn outside the viewport and clipped away, and
                                    // it comes back with the line.
                                    // The index is coerced against the text the layout was measured from
                                    // (`text`), never against `fieldValue` - the two can differ for one frame
                                    // while an external change is synced, and getCursorRect requires the offset
                                    // to be inside the layout it is asked about.
                                    val caretIndex = fieldValue.selection.end.coerceIn(0, text.length)
                                    val caretCursor = caretLayout.getCursorRect(caretIndex)
                                    val caretLine = caretLayout.getLineForOffset(caretIndex)
                                    val caretLineTopPx = caretLayout.getLineTop(caretLine).toFloat()
                                    val caretBarWPx = with(density) { composerDpFromPx(COMPOSER_CARET_PX).dp.toPx() }
                                    val caretBarHPx = with(density) { composerDpFromPx(COMPOSER_CARET_HEIGHT_PX).dp.toPx() }
                                    val caretShiftPx =
                                        with(density) { composerDpFromPx(COMPOSER_CARET_LEFT_OFFSET_PX).dp.toPx() }
                                    val caretLeftPx = (if (inBCard) caretCursor.left else 0f) + caretShiftPx
                                    val caretTopPx = if (inBCard) caretLineTopPx else 0f
                                    val caretViewportHeightPx = with(density) {
                                        composerFieldHeightDp(if (inBCard) cardLines else 1, lineHeightDp).dp.toPx()
                                    }
                                    if (!sending) Canvas(
                                        Modifier
                                            // `matchParentSize` and not `fillMaxSize`: this Box is measured
                                            // with an UNBOUNDED height inside the scroll, and a
                                            // `fillMaxSize` Canvas would take the unbounded minimum - zero -
                                            // and draw nothing. `matchParentSize` gives the Canvas the Box's
                                            // own height (the whole text's height), which is what the caret's
                                            // content coordinates are in.
                                            .matchParentSize()
                                            .testTag("composer_caret")
                                            // P1: the drawn caret's rect, in the VIEWPORT's coordinates (the
                                            // content position minus the scroll), published for the P1 tests.
                                            // Semantics only: it draws nothing and takes no space.
                                            .semantics {
                                                this[ComposerCaretRectKey] = Rect(
                                                    caretLeftPx,
                                                    caretTopPx - textScroll.value,
                                                    caretLeftPx + caretBarWPx,
                                                    caretTopPx + caretBarHPx - textScroll.value,
                                                )
                                            }
                                    ) {
                                        if (DebugLog.SHOW_DEBUG_LOG) {
                                            val scrollPx = textScroll.value
                                            val caretVisible = !inBCard ||
                                                (caretTopPx + caretBarHPx > scrollPx &&
                                                    caretTopPx < scrollPx + caretViewportHeightPx)
                                            val on = caretOn || !inBCard
                                            val now = SystemClock.uptimeMillis()
                                            val key = longArrayOf(
                                                if (on) 1L else 0L, caretLeftPx.toLong(), caretTopPx.toLong(),
                                                caretIndex.toLong(), scrollPx.toLong(),
                                                fieldValue.text.length.toLong(), lastCaretEventAtMs[0],
                                            )
                                            if (!key.contentEquals(caretLogKey)) {
                                                key.copyInto(caretLogKey)
                                                DebugLog.add(
                                                    "CARET",
                                                    "index=$caretIndex x=${caretLeftPx.toInt()} " +
                                                        "y=${caretTopPx.toInt()} scroll=${scrollPx.toInt()} " +
                                                        "on=$on visible=$caretVisible " +
                                                        "lastEdit=${lastCaretEventAtMs[0]} " +
                                                        "age=${now - lastCaretEventAtMs[0]}ms"
                                                )
                                            }
                                        }
                                        drawRect(
                                            color = if (caretOn || !inBCard) Caret else Color.Transparent,
                                            topLeft = Offset(caretLeftPx, caretTopPx),
                                            size = Size(caretBarWPx, caretBarHPx),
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
                            onClick = onAddClick,
                            modifier = Modifier.onGloballyPositioned { markBlock("plus", it.boundsInRoot()) },
                        )

                        // THE MODEL PILL IS ALWAYS COMPOSED. In the resting row it is at alpha 0 and accepts
                        // no taps, so it cannot appear or be pressed there; opening the card fades it in from
                        // 90 % scale without creating a node.
                        // LEFT-TO-RIGHT WIPE, not a fade or a scale: one clip rectangle grows across a
                        // pill that is already full size and already laid out, so the words are cut off in
                        // a straight vertical line and the capsule's own rounded end appears only when the
                        // reveal finishes. It starts at 20 % of the card's motion and is drawn, never
                        // re-laid out, so no frame pays for a new layout.
                        // ITEM 5: no model pill in the sending box - "only plus and a dark circle ... (stop)".
                        if (!sending) Box(
                            Modifier.onGloballyPositioned { markBlock("pill", it.boundsInRoot()) }
                                .testTag("model_pill")
                                .semantics {
                                    // ROUND 21 ITEM 3: the pill's live drawn alpha for the removal test.
                                    val pv = maxOf(visualOpen.coerceIn(0f, 1f), attachVisual)
                                    val base = if (state == ComposerState.COLLAPSING && !keepsFullHeight && attachVisual <= 0f) {
                                        pillAlphaClose(1f - pv)
                                    } else {
                                        pillAlphaOpen(pv)
                                    }
                                    this[ComposerPillAlphaKey] = base * pillRemovalFade(
                                        attachVisual,
                                        attachments.isEmpty() && visualOpen <= 0.001f,
                                    )
                                }
                                .graphicsLayer {
                                // ROUND 4: the pill is shown while the box is open OR while it is carrying
                                // attachments (a tall closed box). When the last attachment shrinks away with
                                // no text, attachVisual falls 1 -> 0 and this same value fades the pill out.
                                val pv = maxOf(visualOpen.coerceIn(0f, 1f), attachVisual)
                                val basePillAlpha = if (state == ComposerState.COLLAPSING && !keepsFullHeight && attachVisual <= 0f) {
                                    pillAlphaClose(1f - pv)
                                } else {
                                    pillAlphaOpen(pv)
                                }
                                alpha = basePillAlpha * pillRemovalFade(
                                    attachVisual,
                                    attachments.isEmpty() && visualOpen <= 0.001f,
                                )
                            }.drawWithContent {
                                val pv = maxOf(visualOpen.coerceIn(0f, 1f), attachVisual)
                                // C3 on the way in: width grows from the LEFT edge on the measured
                                // 0/.42/.63/.85/1 curve. C2 on the way out: q = 1 - p drives
                                // width 100/75/47/25/0 % and alpha 1/.82/.45/.2/0.
                                // ITEM 2: a card that keeps its height keeps its pill, so no wipe runs.
                                val collapsing = state == ComposerState.COLLAPSING && !keepsFullHeight && attachVisual <= 0f
                                val width = if (collapsing) pillWidthClose(1f - pv) else pillWidthOpen(pv)
                                val baseAlpha = if (collapsing) pillAlphaClose(1f - pv) else pillAlphaOpen(pv)
                                val alpha = baseAlpha * pillRemovalFade(
                                    attachVisual,
                                    attachments.isEmpty() && visualOpen <= 0.001f,
                                )
                                if (width > 0f && alpha > 0f) {
                                    clipRect(right = size.width * width) { this@drawWithContent.drawContent() }
                                }
                                // The measured alpha is applied by the caller's graphicsLayer; keeping the
                                // numbers in one place stops the two from disagreeing mid-morph.
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(8.dp))
                                // ROUND 17 ITEM 1: the pill is a control only while it is really visible
                                // (open or carrying attachments). In the resting bar it is invisible and
                                // takes no taps, so a tap there is a box tap and opens the keyboard.
                                val pillEnabled = expanded || attachVisual > 0.5f
                                pillEnabledHolder[0] = pillEnabled
                                ModelChip(modelLabel, onModelClick, enabled = pillEnabled)
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        // B1: while the box holds text the row's right-hand trio is [waveform] [mic] [send].
                        // THE NEW CIRCLE IS COMPOSED ONLY WHEN THE SEND ARROW IS: it sits in the very same
                        // `text.isNotBlank()` condition the `when` below tests, so the two appear and
                        // disappear on the same state and the same frame - no separate fade is invented for
                        // it, because the live arrow has none and a second motion language on one row would
                        // show. It also means the node does not exist at all on an empty draft, so there is
                        // nothing invisible for a finger to hit.
                        //
                        // It is added BEFORE the mic, so the mic and the send disc keep their right-anchored
                        // positions exactly and only the flexible gap ahead of them shrinks; the model pill
                        // is before that gap and cannot be pushed by the new circle.
                        // ITEM 5: while sending, NO typed waveform, NO mic and NO white button - the row
                        // is plus ... dark stop circle only.
                        // ROUND 5 ITEM 2: the right-hand buttons are voice (the dark circle with the
                        // five bars), mic and send - all 99 px. With an attachment and no text the send
                        // disc is shown (send shows even with no text); the dark voice circle fades in
                        // and out with the attachment block (attachVisual), so when the last attachment
                        // is removed with no text it fades away while the white disc cross-fades the
                        // send arrow to the voice glyph.
                        if (!sending && (text.isNotBlank() || attachmentAction)) {
                            val circleAlpha = if (text.isNotBlank()) 1f else attachVisual
                            DisposableEffect(Unit) { onDispose { blockRects.remove("typed") } }
                            TypedWaveformCircle(
                                onClick = ::onMicTap,
                                enabled = circleAlpha > 0.05f,
                                modifier = Modifier
                                    .graphicsLayer {
                                        alpha = circleAlpha
                                        val sc = 0.9f + 0.1f * circleAlpha
                                        scaleX = sc
                                        scaleY = sc
                                    }
                                    .onGloballyPositioned { markBlock("typed", it.boundsInRoot()) },
                            )
                            // The same 12 dp = 33 px clearance the mic and the send disc already keep.
                            Spacer(Modifier.width(12.dp))
                        }

                        if (!sending) {
                            MicCircleButton(
                                onClick = ::onMicTap,
                                modifier = Modifier.onGloballyPositioned { markBlock("mic", it.boundsInRoot()) },
                            )
                            // Measured: 33 px between the mic circle and the voice circle at 2.755 px per dp.
                            Spacer(Modifier.width(12.dp))
                        }

                        when {
                            // ITEM 5: a DARK circle with a small outlined square (drawn by us, 33 px ink,
                            // 4 px stroke), not the old white disc with a filled square.
                            sending -> CircleButton(
                                icon = null, description = "Stop reply", tag = "stop_stream",
                                outlineStop = true,
                                onClick = onStop,
                                modifier = Modifier.onGloballyPositioned { markBlock("disc", it.boundsInRoot()) },
                            )
                            // ROUND 4: a box carrying attachments shows the SEND ARROW even with no text.
                            // While the LAST attachment shrinks away with no text, the same arrow cross-fades
                            // to the voice button (sendAmount = attachVisual); with text the arrow stays.
                            text.isBlank() && attachmentAction -> AttachmentActionDisc(
                                sendAmount = if (attachments.isNotEmpty()) 1f else attachVisual,
                                onClick = {
                                    if (attachments.isNotEmpty() || attachVisual >= 0.5f) currentOnSend("") else onMicTap()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { discTopY = it.boundsInRoot().top }
                                    .onGloballyPositioned { markBlock("disc", it.boundsInRoot()) },
                            )
                            text.isBlank() -> VoiceModeDisc(
                                onClick = ::onMicTap,
                                modifier = Modifier
                                    .onGloballyPositioned { discTopY = it.boundsInRoot().top }
                                    .onGloballyPositioned { markBlock("disc", it.boundsInRoot()) }
                            )
                            else -> CircleButton(
                                // ITEM 2: our own send arrow - thinner, rounded ends, longer stem - drawn
                                // in the white circle in the disc's ink, replacing the stock icon.
                                icon = null, description = "Send", primary = true, tag = "send_message",
                                sendArrow = true,
                                modifier = Modifier.onGloballyPositioned { markBlock("disc", it.boundsInRoot()) },
                                onClick = {
                                    val outgoing = text.trim()
                                    // Clear first, in the same event as the send: no frame can draw the
                                    // typed words on top of the "Sending..." placeholder.
                                    clearFieldText()
                                    currentOnSend(outgoing)
                                },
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
        // ROUND 11 ITEM 1: the removed thumbnail + its X, drawn OUTSIDE the clipping card so the shrink
        // stays at its old screen position while the card's top edge descends (last attachment).
        ComposerAttachmentRemovalGhost(
            removal = attachmentRemoval,
            boxHeightPx = composerBoxHeightNowPx,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/**
 * ITEM 2: THE FIVE-BAR VOICE ICON, one drawing for both discs. The fractions are the owner's reference
 * measurements: dot (6 px), short (20 px), tall (49.5 px), short (20 px), dot (6 px) inside the 24 dp
 * (66 px) box, bars 1.45 dp (4 px) wide with 2.55 dp (7 px) gaps, round ends.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVoiceBars(color: Color) {
    val bar = 1.45.dp.toPx()
    val gap = 2.55.dp.toPx()
    val widths = floatArrayOf(0.09f, 0.31f, 0.75f, 0.31f, 0.09f)
    val total = widths.size * bar + (widths.size - 1) * gap
    var x = (size.width - total) / 2f
    val centre = size.height / 2f
    for (w in widths) {
        val h = size.height * w
        drawRoundRect(
            color = color,
            topLeft = Offset(x, centre - h / 2f),
            size = Size(bar, h),
            cornerRadius = CornerRadius(bar / 2f),
        )
        x += bar + gap
    }
}

/**
 * ROUND 4: the white action disc of a box that carries attachments and no text. It is the SAME 99 px
 * white circle as the voice/send disc; its glyph cross-fades from the send arrow to the five-bar voice
 * icon as [sendAmount] falls 1 -> 0 while the last attachment shrinks away. Only one node is clickable
 * and it carries "send_message" while the arrow dominates and "voice_mode" once the voice icon does.
 */
@Composable
private fun AttachmentActionDisc(sendAmount: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val amount = sendAmount.coerceIn(0f, 1f)
    Box(
        modifier
            .size(COMPOSER_CIRCLE_DP.dp)
            .clip(CircleShape)
            .background(DiscWhite)
            .testTag(if (amount >= 0.5f) "send_message" else "voice_mode")
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            // The voice bars and the send arrow are drawn in the same dark ink; each is alpha-weighted
            // by the one amount, so the two glyphs cross-fade instead of one snapping off and the other on.
            val arrowAlpha = amount
            val voiceAlpha = 1f - amount
            if (voiceAlpha > 0f) {
                drawVoiceBars(DiscBar.copy(alpha = voiceAlpha))
            }
            if (arrowAlpha > 0f) {
                val tint = DiscBar.copy(alpha = arrowAlpha)
                val cx = size.width / 2f
                val tipY = composerDpFromPx(11.5f).dp.toPx()
                val bottomY = composerDpFromPx(55.5f).dp.toPx()
                val armY = composerDpFromPx(29.5f).dp.toPx()
                val armHalf = composerDpFromPx(16f).dp.toPx()
                val stroke = composerDpFromPx(4f).dp.toPx()
                drawLine(tint, Offset(cx, bottomY), Offset(cx, tipY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(cx - armHalf, armY), Offset(cx, tipY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(cx + armHalf, armY), Offset(cx, tipY), strokeWidth = stroke, cap = StrokeCap.Round)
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
            // ITEM 2: the typed waveform circle calls THIS SAME function in white, so the two icons are
            // one shape (dot, short, tall, short, dot).
            drawVoiceBars(DiscBar)
        }
    }
}

// ---- B1: the three bars of the typed-state waveform circle, in the owner's screen px -------------------
/** B1: the two outer bars of the dark typed circle: 6 px tall, the same as the white disc's outer bars. */
private const val TYPED_BAR_SHORT_PX = 6f
/** B1: the middle-height bar, 20 px, which only the typed circle draws. */
private const val TYPED_BAR_MID_PX = 20f
/** B1: the centre bar, 49 px - the tall stroke of a plain waveform. */
private const val TYPED_BAR_TALL_PX = 49f

/**
 * B1: the DARK voice circle that joins the row while the box has text. Same 99 px circle as the plus, the
 * mic and the send disc, in #303030 - one step off the neighbouring `Btn` #313131, so it reads as its own
 * key rather than a copy of the mic - and it draws a plain three-bar mini waveform.
 *
 * IT CALLS THE SAME ACTION AS THE WHITE DISC: `::onMicTap`, because both are the way into voice input in
 * the box.
 *
 * WHEN IT EXISTS, AND WHY THERE IS NO FADE OF ITS OWN: the caller composes it inside the same
 * `text.isNotBlank()` condition that draws the send arrow, so it is present exactly when the arrow is and
 * it arrives on the same frame. The live composer's arrow has no fade - the row is a plain `when` swap -
 * so "the same fade as the send arrow" is nothing to add here: a private tween would be a second motion
 * language on one row. The superseded `ComposerBar.kt` is the only place a fade ever existed on this
 * glyph. An empty box therefore has no `typed_waveform` node at all, not an invisible clickable one.
 */
@Composable
private fun TypedWaveformCircle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier
            // THE SAME 99 px CIRCLE as the plus, the mic and the disc: 36 dp.
            .size(COMPOSER_CIRCLE_DP.dp)
            .clip(CircleShape)
            .background(Color(0xFF303030))
            .testTag("typed_waveform")
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            // ITEM 2 (owner, 2026-12-23): FIVE centred rounded bars - dot, short, tall, short, dot - the
            // SAME icon shape as inside the white voice disc, in white. The old code drew only the middle
            // three (6 / 20 / 49 px), which is why "the right two are missing". Both discs now call one
            // drawing function, so they cannot disagree again. Measured on the owner's reference: the
            // five bars are 4 px wide with 7 px gaps at heights 6 / 20 / 50 / 20 / 6 px (x 670..719).
            drawVoiceBars(Fg)
        }
    }
}

/**
 * The model + effort pill. It is exactly as tall as the circles beside it, is a full capsule, and its
 * text is TWO-TONE: the model name in bright off-white and the effort word in a dimmer grey.
 *
 * ROUND 16 ITEM B (owner, 2026-12-28): TAPPING THE PILL shows the shared left-to-right press highlight
 * (sheetRowTap) while the keyboard goes and the sheet rises. When the name or the effort word changes
 * (after a model / effort pick, ~200 ms later) each part ROLLS: the old text slides up and out, the new
 * text comes from below, ~150 ms (RollingPillText). The effort word rolls the same way.
 */
@Composable
private fun ModelChip(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val cut = label.lastIndexOf(' ')
    val name = if (cut > 0) label.substring(0, cut) else label
    val effort = if (cut > 0) label.substring(cut + 1) else ""
    Row(
        modifier
            // ITEM 11: 99 px of height - the same 36 dp as the circles beside it, from the owner's number.
            .height(composerDpFromPx(COMPOSER_PILL_HEIGHT_PX).dp)
            .clip(RoundedCornerShape(50))
            .background(Btn)
            // A HIDDEN PILL MUST NOT TOUCH. While the composer is collapsed this row is at alpha 0 but
            // still laid out over the left half of the bar; a disabled tap is not enough, so no click
            // is attached at all until the pill is really visible.
            .sheetRowTap(enabled = enabled, onClick = onClick)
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
        RollingPillText(name, PillText, "model_pill_name")
        if (effort.isNotEmpty()) {
            Spacer(Modifier.width(5.dp))
            RollingPillText(effort, PillEffort, "model_pill_effort")
        }
    }
}

/**
 * ROUND 16 ITEM B: one rolling text in the pill. When [text] changes the old text slides UP and out
 * while the new text comes from BELOW, ~150 ms. At rest only one text is composed and it carries [tag].
 */
@Composable
private fun RollingPillText(text: String, color: Color, tag: String) {
    var current by remember { mutableStateOf(text) }
    var previous by remember { mutableStateOf(text) }
    val roll = remember { Animatable(1f) }
    LaunchedEffect(text) {
        if (text != current) {
            previous = current
            current = text
            roll.snapTo(0f)
            roll.animateTo(1f, tween(150, easing = FastOutSlowInEasing))
        }
    }
    val p = roll.value
    Box(Modifier.clipToBounds()) {
        if (p < 1f) {
            Text(
                previous,
                color = color.copy(alpha = 1f - p),
                fontSize = COMPOSER_PILL_TEXT_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    translationY = -p * size.height
                },
            )
        }
        Text(
            current,
            color = if (p < 1f) color.copy(alpha = p) else color,
            fontSize = COMPOSER_PILL_TEXT_SP.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .graphicsLayer {
                    translationY = if (p < 1f) (1f - p) * size.height else 0f
                }
                .semantics { this[PillRollProgressKey] = p }
                .testTag(tag),
        )
    }
}

@Composable
private fun MicCircleButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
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
    // ITEM 2 (owner, 2026-12-23): OUR OWN SEND ARROW - thinner, rounded ends, a longer stem - drawn
    // instead of the stock icon: 4 px stroke, tip to bottom 48 px, arms 36 px wide, round caps.
    sendArrow: Boolean = false,
    // ITEM 5 (owner, 2026-12-23): the STOP square, drawn as a 33 px outlined square in a 4 px round-corner
    // stroke inside the dark circle, instead of the stock filled square.
    outlineStop: Boolean = false,
    // ROUND 17 ITEM 1: lets the composer record this button's bounds for the box-tap exclusion.
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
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
        if (sendArrow) {
            // Our own arrow in a 24 dp (66 px) box centred in the 99 px disc. The owner's reference
            // (typed row, 1080x2400): stem from y 10.5 to 57.5 px, arms from (±17.5, 28.5) to the tip,
            // stroke 4 px, round caps - a long thin stem with rounded ends.
            Canvas(Modifier.size(24.dp)) {
                // Ink = path extent + the round caps: tip 11.5 to bottom 55.5 = 44 px + 4 px stroke =
                // 48 px tall; arms at +-16 px = 32 px + 4 px stroke = 36 px wide (the owner's reference:
                // 48 x 36 px of ink, arms 18 px below the tip, stem stroke 4 px).
                val cx = size.width / 2f
                val tipY = composerDpFromPx(11.5f).dp.toPx()
                val bottomY = composerDpFromPx(55.5f).dp.toPx()
                val armY = composerDpFromPx(29.5f).dp.toPx()
                val armHalf = composerDpFromPx(16f).dp.toPx()
                val stroke = composerDpFromPx(4f).dp.toPx()
                drawLine(tint, Offset(cx, bottomY), Offset(cx, tipY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(cx - armHalf, armY), Offset(cx, tipY), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(tint, Offset(cx + armHalf, armY), Offset(cx, tipY), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        } else if (outlineStop) {
            // The owner's reference: a 33 px square of 4 px white stroke (path square 29 px, so the ink
            // spans 33), corners rounded by 4 px, centred in the dark 99 px circle.
            Canvas(Modifier.size(24.dp)) {
                val half = composerDpFromPx(14.5f).dp.toPx()
                val stroke = composerDpFromPx(4f).dp.toPx()
                val radius = CornerRadius(composerDpFromPx(4f).dp.toPx())
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width / 2f - half, size.height / 2f - half),
                    size = Size(half * 2f, half * 2f),
                    cornerRadius = radius,
                    style = Stroke(width = stroke),
                )
            }
        } else if (painter != null) {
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
