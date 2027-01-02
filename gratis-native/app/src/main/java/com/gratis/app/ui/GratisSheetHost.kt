// The shared full-screen sheet overlay used by the new model sheet and the new add-to-chat sheet.
//
// WHY A DIALOG AND NOT A MATERIAL BOTTOM SHEET. The owner's two new sheets are full-screen modal overlays
// with their own motion: a scrim that dims the page AND the status bar, a sheet that starts 78 % of the way
// up on its first frame and eases to rest in 132 ms, drag-detents on the add sheet, and a 150 ms close that
// finishes before the overlay is removed. Material3's ModalBottomSheet owns the motion, the scrim, the drag
// and the insets, and it cannot be told any of those numbers. A plain Dialog with
// `usePlatformDefaultWidth = false` and `decorFitsSystemWindows = false` is a full-window composable, so
// the sheet, the scrim and the measurements are ours.
//
// THE COORDINATES. Every number the owner gave is a screen pixel on a 1080 x 2400 screen at 440 dpi, so
// 1 dp = 2.75 px. [composerDpFromPx] (VoiceComposer.kt) is the project's one px -> dp conversion and every
// px value here goes through [sheetDp]. Positions are absolute px from the sheet's top-left; the sheet
// itself is bottom-anchored and translated with a plain layout offset (not a graphicsLayer), so
// `boundsInRoot` in tests reports the real, clipped screen rectangle of every card.
//
// THE MOTION. The open table is the owner's: progress 0.78 at 0 ms, 0.88 at 33, 0.96 at 66, 0.98 at 99 and
// 1.0 at 132. The very first composed frame is already 78 % of the way up, which is why the Animatable is
// created at 78 % and the keyframes repeat that value at 0 ms. Close is ONE 150 ms fraction 1 -> 0: the
// sheet's top and the scrim's alpha are both read from that same value, so the dim can never lag or
// outlive the slide. A page change first fades the old page out over 70 ms, swaps to the new page and
// fades it in over 130 ms (only the page currently drawn is ever composed), while the sheet top glides
// monotonically to the target page's top over 200 ms. A drag follows the finger 1:1 (the drag detector
// hands us the over-slop distance too), a downward release of 60 px or more closes, anything else snaps
// to the nearer of the two detents.
package com.gratis.app.ui

import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.KeyframesSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.gestures.awaitDragOrCancellation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.gratis.app.ui.theme.InterTight
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---- THE OWNER'S NUMBERS, IN SCREEN PX (1080 x 2400 at 440 dpi) -----------------------------------

/** One dp is 2.75 px on the owner's screen; every px in the two new sheets goes through this. */
internal fun sheetDp(px: Float): Dp = composerDpFromPx(px).dp

/** The scrim is 60 % black at rest and fades with the sheet's slide. */
internal const val SHEET_SCRIM_ALPHA = 0.6f

/**
 * ROUND 18 ITEM 1 (owner, 2026-12-28): X and Back close: 27, 82, 97, 100 % of the way down at 33 ms
 * steps (0, 33, 66, 99, 132 ms). The dim is GONE by the second step (66 ms) - it fades faster than the
 * slide (sheetCloseDimFactor). The model pick's own 100 ms drop keeps its tween (see closeMotion).
 */
internal const val SHEET_CLOSE_MS = 132
internal val SHEET_CLOSE_MS_TABLE = longArrayOf(0L, 33L, 66L, 99L, 132L)
internal val SHEET_CLOSE_DOWN_P = floatArrayOf(0f, 0.27f, 0.82f, 0.97f, 1f)

/** Progress of the close slide at [ms]: 0 = still at the start top, 1 = the sheet is at the screen bottom. */
internal fun sheetCloseDownAt(ms: Long): Float {
    if (ms <= SHEET_CLOSE_MS_TABLE[0]) return SHEET_CLOSE_DOWN_P[0]
    val last = SHEET_CLOSE_MS_TABLE.lastIndex
    if (ms >= SHEET_CLOSE_MS_TABLE[last]) return SHEET_CLOSE_DOWN_P[last]
    for (i in 1..last) {
        val t1 = SHEET_CLOSE_MS_TABLE[i]
        if (ms <= t1) {
            val t0 = SHEET_CLOSE_MS_TABLE[i - 1]
            val f0 = SHEET_CLOSE_DOWN_P[i - 1]
            val f1 = SHEET_CLOSE_DOWN_P[i]
            return f0 + (f1 - f0) * (ms - t0).toFloat() / (t1 - t0).toFloat()
        }
    }
    return SHEET_CLOSE_DOWN_P[last]
}

/**
 * The dim during the close, as a factor of the alpha the close started from: 1 at 0 ms and 0 from the
 * second step on (the sheet is 82 % down at 66 ms, and the dim is already gone there).
 */
internal fun sheetCloseDimFactor(down: Float): Float = (1f - down.coerceIn(0f, 1f) / 0.82f).coerceIn(0f, 1f)

/** ROUND 18 ITEM 1: release rules. A release while moving up springs back to the top in ~130 ms. */
internal const val SHEET_SPRING_MS = 130
/** A downward flick faster than this (px/s) closes the sheet on release. */
internal const val SHEET_FLICK_DOWN_VY = 600f
/** An upward release faster than this (px/s) counts as "moving up". */
internal const val SHEET_MOVING_UP_VY = 200f

/** A page change (Effort, More models, Add to project) glides the sheet top for 200 ms. */
internal const val SHEET_PAGE_MS = 200

/** Drag release snaps to a detent over the same 200 ms. */
internal const val SHEET_SNAP_MS = 200

/** A downward drag of at least 60 px closes the sheet instead of snapping. */
internal const val SHEET_DOWN_CLOSE_PX = 60f

/**
 * ROUND 21 ITEM 4 (owner, 2026-12-30): ALL SHEETS open with one ease-out table, about 200 ms, at 33 ms
 * steps: 10, 40, 75, 87, 95, 99, 100 %. The old table started at 78 % on the first frame (it "lagged,
 * then jumped"); the sheet now starts at 10 % and eases out over 198 ms. The scrim is a pure function
 * of the sheet top, so the dim fades with the same table on every frame.
 */
internal const val SHEET_OPEN_DURATION_MS = 198
internal val SHEET_OPEN_MS = longArrayOf(0L, 33L, 66L, 99L, 132L, 165L, 198L)
internal val SHEET_OPEN_P = floatArrayOf(0.10f, 0.40f, 0.75f, 0.87f, 0.95f, 0.99f, 1f)

/**
 * A page change is a SEQUENTIAL swap: the old page is faded out (70 ms), the new page is composed only
 * after the old one is gone, and the new page fades in (130 ms) so the content is back at full alpha at
 * about 200 ms. The two pages are never in the composition together.
 */
internal const val SHEET_PAGE_FADE_OUT_MS = 70
internal const val SHEET_PAGE_FADE_IN_MS = 130

private const val SHEET_TOP_RADIUS_PX = 100f
private const val CARD_RADIUS_PX = 44f
private const val CLOSE_TARGET_PX = 132f
private const val CLOSE_ICON_PX = 44f
private const val TITLE_BOX_HEIGHT_PX = 66f
private const val TITLE_BOX_TOP_PX = 72f

// ---- COLOURS (the owner's exact values) ------------------------------------------------------------
internal val SheetFill = Color(0xFF181818)
internal val SheetCard = Color(0xFF1F1F1F)
internal val SheetTitleInk = Color(0xFFF5F5F5)
internal val SheetBodyInk = Color(0xFFF1F1F1)
internal val SheetMutedInk = Color(0xFF9A9A9A)
internal val SheetBlue = Color(0xFF2977D5)
internal val SheetPlate = Color(0xFF333333)
internal val SheetGlyphInk = Color(0xFFF1F1F1)
internal val SheetSwitchOff = Color(0xFF373735)
internal val SheetSwitchThumb = Color(0xFFFFFFFF)
internal val SheetTagFill = Color(0xFF2E2E2E)
internal val SheetHandleFill = Color(0xFF3A3A3A)

// The same colours as ARGB longs, published on the nodes for the tests. A Dialog's window cannot be pixel
// captured on this project's Robolectric setup, so each coloured node carries the value it paints; the
// tests read the real node bounds/alpha from the layout tree and the paint from these readouts.
internal const val SHEET_FILL_ARGB = 0xFF181818L
internal const val SHEET_CARD_ARGB = 0xFF1F1F1FL
internal const val SHEET_BODY_ARGB = 0xFFF1F1F1L
internal const val SHEET_BLUE_ARGB = 0xFF2977D5L
internal const val SHEET_SWITCH_OFF_ARGB = 0xFF373735L
internal const val SHEET_SWITCH_ON_ARGB = 0xFF2977D5L

internal val SheetScrimAlphaKey = SemanticsPropertyKey<Float>("GratisSheetScrimAlpha")
internal val SheetFillColorKey = SemanticsPropertyKey<Long>("GratisSheetFillColor")
internal val SheetCardColorKey = SemanticsPropertyKey<Long>("GratisSheetCardColor")
internal val SheetInkColorKey = SemanticsPropertyKey<Long>("GratisSheetInkColor")
internal val SheetGlyphColorKey = SemanticsPropertyKey<Long>("GratisSheetGlyphColor")
internal val SheetSwitchTrackKey = SemanticsPropertyKey<Long>("GratisSheetSwitchTrack")
/** ROUND 16 ITEM A: the visible ink size (px) of the header's X / back arrow; 0 = the shared glyph box. */
internal val SheetHeaderInkKey = SemanticsPropertyKey<Float>("GratisSheetHeaderInkPx")
/** ROUND 16 "Also": the current 0..1 sweep of a sheet row's left-to-right press highlight. */
internal val SheetRowSweepKey = SemanticsPropertyKey<() -> Float>("GratisSheetRowSweep")
/** ROUND 22 ITEM C: a sheet row's content alpha (1 = normal, 0.82 = pressed). */
internal val SheetRowAlphaKey = SemanticsPropertyKey<Float>("GratisSheetRowAlpha")

/**
 * ROUND 22 ITEM C (owner, 2026-12-31): shared drag state for the rows inside a sheet.
 *
 * [dragging] is true from the moment the sheet starts to follow the finger until the release; a row
 * must NOT keep its pressed look (faded grey plate, shrunk content, stuck sweep) while the sheet is
 * being dragged. [dragHappened] is true for the rest of a gesture that became a drag, so a click that
 * belongs to a drag gesture is ignored; it resets on the next touch-down.
 */
internal class SheetRowDragState {
    var dragging by mutableStateOf(false)
    var dragHappened by mutableStateOf(false)
}

internal val LocalSheetRowDragState = compositionLocalOf<SheetRowDragState?> { null }

// ---- THE OPEN CURVE, AS A PURE MAP AND AS THE KEYFRAMES BUILT FROM IT ------------------------------

/** Progress of the open slide at [ms]: piecewise linear through the owner's five samples. */
internal fun sheetProgressAt(ms: Long): Float {
    if (ms <= SHEET_OPEN_MS[0]) return SHEET_OPEN_P[0]
    val last = SHEET_OPEN_MS.lastIndex
    if (ms >= SHEET_OPEN_MS[last]) return SHEET_OPEN_P[last]
    for (i in 1..last) {
        val t1 = SHEET_OPEN_MS[i]
        if (ms <= t1) {
            val t0 = SHEET_OPEN_MS[i - 1]
            val f0 = SHEET_OPEN_P[i - 1]
            val f1 = SHEET_OPEN_P[i]
            val t = (ms - t0).toFloat() / (t1 - t0).toFloat()
            return f0 + (f1 - f0) * t
        }
    }
    return SHEET_OPEN_P[last]
}

/** Absolute sheet top in px at [progress] of the way from [startPx] (closed, y = screen bottom) to [targetPx]. */
internal fun sheetTopAt(startPx: Float, targetPx: Float, progress: Float): Float =
    startPx + (targetPx - startPx) * progress.coerceIn(0f, 1f)

/**
 * THE CLOSE POSITION: at [fraction] 1 the sheet is at [fromTopPx] (the top it had when the close was
 * requested); at 0 its top is exactly [screenH], so the whole sheet is below the screen. The scrim's alpha
 * uses the same fraction (see [GratisSheetHost]), which is what keeps the dim and the slide in lockstep.
 */
internal fun sheetCloseTopAt(fromTopPx: Float, screenH: Float, fraction: Float): Float =
    screenH - (screenH - fromTopPx) * fraction.coerceIn(0f, 1f)

/**
 * The dim for a sheet whose top is [topPx] against the page's resting top [restTopPx]: 60 % at rest, 0 at
 * the screen bottom, and 60 % again whenever the sheet is higher than its rest (full-open add sheet).
 */
internal fun sheetScrimAlphaAt(topPx: Float, restTopPx: Float, screenH: Float): Float {
    val span = screenH - restTopPx
    if (span <= 0f) return 0f
    return SHEET_SCRIM_ALPHA * ((screenH - topPx) / span).coerceIn(0f, 1f)
}

/** The open spec. Its 0 ms keyframe is 78 %, not the closed position: that is the owner's first frame. */
internal fun sheetOpenSpec(startPx: Float, targetPx: Float): KeyframesSpec<Float> =
    sheetOpenSpecFor(startPx, targetPx, SHEET_OPEN_MS, SHEET_OPEN_P)

/**
 * ROUND 21 ITEM 4: the same all-sheets ease-out table expressed as a 1 -> 0 "slide" value for a sheet
 * that is positioned by a slide offset (the video preview). At 0 ms it is already 10 % up, so the first
 * animated frame matches the other sheets (10, 40, 75, 87, 95, 99, 100 % at 33 ms steps).
 */
internal fun sheetSlideSpec(): KeyframesSpec<Float> = keyframes {
    durationMillis = SHEET_OPEN_DURATION_MS
    for (i in 0 until SHEET_OPEN_MS.size) {
        (1f - SHEET_OPEN_P[i]) at SHEET_OPEN_MS[i].toInt()
    }
}

/** The same open spec for any (ms, progress) sample table — the model sheet uses its own curve. */
internal fun sheetOpenSpecFor(
    startPx: Float,
    targetPx: Float,
    ms: LongArray,
    p: FloatArray,
): KeyframesSpec<Float> = keyframes {
    durationMillis = ms.last().toInt()
    for (i in ms.indices) {
        sheetTopAt(startPx, targetPx, p[i]) at ms[i].toInt()
    }
}

/**
 * ROUND 16 ITEM B (owner, 2026-12-28): the MODEL sheet's page-change glide: the sheet top moves to the
 * new page's height in ~250 ms with the owner's samples 74, 87, 92, 95 ... 100 % at 33 ms steps.
 */
internal const val MODEL_PAGE_GLIDE_MS = 250
internal val MODEL_PAGE_GLIDE_MS_SAMPLES = longArrayOf(0L, 33L, 66L, 99L, 132L, 165L, 198L, 250L)
internal val MODEL_PAGE_GLIDE_P = floatArrayOf(0.74f, 0.87f, 0.92f, 0.95f, 0.97f, 0.985f, 0.995f, 1f)

internal fun modelPageSpec(fromPx: Float, toPx: Float): KeyframesSpec<Float> = keyframes {
    durationMillis = MODEL_PAGE_GLIDE_MS
    for (i in MODEL_PAGE_GLIDE_MS_SAMPLES.indices) {
        (fromPx + (toPx - fromPx) * MODEL_PAGE_GLIDE_P[i]) at MODEL_PAGE_GLIDE_MS_SAMPLES[i].toInt()
    }
}

/** Progress of the model page glide at [ms], piecewise linear through the owner's samples. */
internal fun modelPageProgressAt(ms: Long): Float {
    if (ms <= 0L) return MODEL_PAGE_GLIDE_P[0]
    val last = MODEL_PAGE_GLIDE_MS_SAMPLES.lastIndex
    if (ms >= MODEL_PAGE_GLIDE_MS_SAMPLES[last]) return MODEL_PAGE_GLIDE_P[last]
    for (i in 1..last) {
        val t1 = MODEL_PAGE_GLIDE_MS_SAMPLES[i]
        if (ms <= t1) {
            val t0 = MODEL_PAGE_GLIDE_MS_SAMPLES[i - 1]
            val f0 = MODEL_PAGE_GLIDE_P[i - 1]
            val f1 = MODEL_PAGE_GLIDE_P[i]
            return f0 + (f1 - f0) * (ms - t0).toFloat() / (t1 - t0).toFloat()
        }
    }
    return MODEL_PAGE_GLIDE_P[last]
}

/** ROUND 21 ITEM 4: the model sheet uses the SAME all-sheets ease-out table (10..100 % at 33 ms). */
internal val MODEL_OPEN_MS = SHEET_OPEN_MS
internal val MODEL_OPEN_P = SHEET_OPEN_P

/** Progress of the model open slide at [ms], piecewise linear (the tests read this table). */
internal fun modelOpenProgressAt(ms: Long): Float {
    if (ms <= MODEL_OPEN_MS[0]) return MODEL_OPEN_P[0]
    val last = MODEL_OPEN_MS.lastIndex
    if (ms >= MODEL_OPEN_MS[last]) return MODEL_OPEN_P[last]
    for (i in 1..last) {
        val t1 = MODEL_OPEN_MS[i]
        if (ms <= t1) {
            val t0 = MODEL_OPEN_MS[i - 1]
            val f0 = MODEL_OPEN_P[i - 1]
            val f1 = MODEL_OPEN_P[i]
            return f0 + (f1 - f0) * (ms - t0).toFloat() / (t1 - t0).toFloat()
        }
    }
    return MODEL_OPEN_P[last]
}

/** ROUND 16 ITEM B: model page-change content fades: old out ~33 ms, new in by ~100 ms (67 ms). */
internal const val MODEL_PAGE_FADE_OUT_MS = 33
internal const val MODEL_PAGE_FADE_IN_MS = 67

// ---- THE CONTROLLER THE SHEET CONTENT USES TO CLOSE ------------------------------------------------

/**
 * How the sheet's content asks to close.
 *
 * [close] plays the 150 ms close and calls onDismiss once at the end (X, outside tap, Back, picker rows in
 * the add sheet, a picked model).
 * [dismissNow] calls onDismiss immediately and returns true exactly once, so a picker tile can do
 * `if (controller.dismissNow()) onTakePhoto()`: `onDismiss()` first (the lead removes the overlay), then
 * the picker callback, with no second onDismiss from the close machinery.
 */
internal class GratisSheetController(
    private val onClose: (Int) -> Unit,
    private val onDismissNow: () -> Boolean
) {
    fun close(durationMs: Int = SHEET_CLOSE_MS) = onClose(durationMs)
    fun dismissNow(): Boolean = onDismissNow()
}

/**
 * The one overlay both new sheets are hosted in.
 *
 * @param sheetTag the testTag of the sheet surface (the rounded #181818 box).
 * @param scrimTag the testTag of the full-screen scrim.
 * @param sheetHeightPx the sheet's fixed height in px; it is bottom-anchored at `screenHeight - height`.
 * @param restTopPx the resting top for the initial open and the reference for the scrim fade.
 * @param targetTopPx where the sheet settles for the current page; a change glides for 200 ms.
 * @param snapRestTopPx the lower drag detent (larger y). For a single-detent page pass the page top.
 * @param snapFullTopPx the upper drag detent (smaller y). For a single-detent page pass the page top.
 * @param dragEnabled false disables the vertical drag detector.
 * @param pageKey a value that changes whenever the page changes, so a page that keeps the same top (the
 *   project chooser at 1263 while the sheet was dragged to 126) still glides back to its target.
 * @param onBack called by the system Back button; return true when the page handled it, false to close.
 * @param onDismiss called exactly once, after the close motion (or at once for a picker tile).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GratisSheetHost(
    sheetTag: String,
    scrimTag: String,
    sheetHeightPx: Float,
    restTopPx: Float,
    targetTopPx: Float,
    snapRestTopPx: Float,
    snapFullTopPx: Float,
    dragEnabled: Boolean,
    pageKey: Any,
    onBack: () -> Boolean,
    onDismiss: () -> Unit,
    // ROUND 16 ITEM B (model motion): the open slide samples; default = the shared round-4 curve.
    openMs: LongArray = SHEET_OPEN_MS,
    openP: FloatArray = SHEET_OPEN_P,
    // ROUND 16 ITEM B: the page-change glide spec; null = the shared 200 ms tween.
    pageSpec: ((Float, Float) -> KeyframesSpec<Float>)? = null,
    // ROUND 16 ITEM A: the model sheet's pages have different tops; its surface must always reach the
    // screen bottom, so the height follows the top (screenH - currentTop). The add sheet keeps the
    // fixed height (it is dragged between two detents).
    heightFollowsTop: Boolean = false,
    // ROUND 17 ITEM 3 (owner, 2026-12-28): draw the scrim + sheet IN THE CALLER'S OWN FULL-SCREEN BOX
    // (the activity window, edge to edge) instead of a separate Dialog window. The platform may keep a
    // Dialog window clear of the bottom system-bar area, which left the chat's bottom bar visible under
    // the file preview. inWindow = true is used by the FILE preview only; every other sheet keeps its
    // Dialog exactly as before.
    inWindow: Boolean = false,
    // ROUND 21 ITEM 4: measure the sheet CONTENT once at its FINAL height (screenH - restTop) from the
    // very first frame, top-aligned and clipped by the growing sheet box. The file preview's markdown is
    // therefore parsed and fully laid out BEFORE the slide starts, and it is never re-measured while the
    // sheet rises (no first-frame lag/jump). `requiredHeight` ignores the (still small) parent height.
    layoutAtFullHeight: Boolean = false,
    // ROUND 23 PART 2 (owner, 2026-01-02): the FILE preview's drag rules. When true, a new finger drag
    // moves the sheet ONLY if it starts on the header ([dragHeaderPx] from the sheet top) or on the
    // content while `contentAtTop()` is true. Scroll momentum never moves the sheet; a flick down
    // closes only from the header. The model/add sheets keep the old anywhere-drag (false).
    restrictDragToHeaderOrTop: Boolean = false,
    dragHeaderPx: Float = 0f,
    contentAtTop: () -> Boolean = { true },
    content: @Composable (GratisSheetController) -> Unit
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnBack by rememberUpdatedState(onBack)
    val frameContext = LocalContext.current
    // The full-screen overlay: a plain transparent Box (no Surface, no background, no default Dialog
    // frame) - the only pixels it paints are the scrim and the sheet below.
    val sheetBody: @Composable () -> Unit = {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val screenH = constraints.maxHeight.toFloat()
            val baseTop = screenH - sheetHeightPx
            fun effTop(top: Float): Float = top.coerceIn(baseTop, screenH)
            val restTop = effTop(restTopPx)
            val initialTarget = effTop(targetTopPx)
            val initialTop = sheetTopAt(screenH, initialTarget, openP[0])
            // The sheet's top for the open slide, the drag detents and the 200 ms page glides.
            val top = remember { Animatable(initialTop) }
            // The scrim's reference top: the resting top of the page whose height the dim is measured
            // against. It glides with the page top so the dim stays at 60 % between pages; without this
            // the return from the shorter Effort page to the tall model page made the dim dip to 81 %.
            val scrimRef = remember { Animatable(restTop) }
            // THE CLOSE FRACTION. 1 = still at closeStartTop, 0 = the sheet's top is exactly screenH
            // (fully below the screen). Used by the model pick's own 100 ms drop (tween).
            val closeFraction = remember { Animatable(1f) }
            // ROUND 18 ITEM 1: the owner's close curve (27, 82, 97, 100 % down at 33 ms steps) is driven
            // by this 0..1 progress; the dim reads it too, with its faster fade (gone by the 2nd step).
            val closeDown = remember { Animatable(0f) }
            var closeUsesCurve by remember { mutableStateOf(true) }
            var closeStartTop by remember { mutableStateOf(initialTop) }
            var closeStartAlpha by remember { mutableStateOf(0f) }
            var dragging by remember { mutableStateOf(false) }
            var dragTop by remember { mutableStateOf(initialTop) }
            var dragStartTop by remember { mutableStateOf(initialTop) }
            var dragDown by remember { mutableStateOf(0f) }
            // ROUND 22 ITEM C: the rows inside this sheet read this to drop their press feedback
            // while the sheet is dragged and to ignore a click that belongs to a drag gesture.
            val rowDragState = remember { SheetRowDragState() }
            var closing by remember { mutableStateOf(false) }
            var dismissed by remember { mutableStateOf(false) }
            var firstTarget by remember { mutableStateOf(true) }
            val scope = rememberCoroutineScope()
            val scrimInteraction = remember { MutableInteractionSource() }
            // ROUND 18 ITEM 1: the touch slop in px. The scrollable's drag detector eats it before the
            // first drag delta, so a pull-down that STARTS at the content's top adds it back on the
            // first delta, keeping the sheet 1:1 with the finger from the touch-down point. When the
            // gesture started by scrolling (the slop was already used to scroll), nothing is added.
            val touchSlopPx = LocalViewConfiguration.current.touchSlop
            var gestureSawScroll = false
            // ROUND 22 ITEM A1: true when a scrollable child of this sheet has taken the current
            // gesture (its nested scroll connection was called). The sheet's own drag detector then
            // yields, so one gesture can never move the sheet twice (parent absolute drag + nested
            // delta drag = ~2x).
            var nestedOwnsGesture = false
            // ROUND 23 PART 2: per-gesture drag permission, decided at touch-down.
            var gestureOnHeader = true
            var gestureStartedAtContentTop = true
            var gestureAllowedDrag = true

            // DURING THE CLOSE both values come from closeFraction: the sheet's top is
            // sheetCloseTopAt(closeStartTop, screenH, f) and the scrim is closeStartAlpha * f. At rest
            // closeStartAlpha is 0.6, so alpha = 0.6 * f and the owner's check
            //   scrimAlpha / 0.6 == (screenH - sheetTop) / (screenH - restTop)
            // holds exactly on every frame. Outside the close the dim follows the sheet's own top.
            val currentTop: Float
            val currentAlpha: Float
            if (closing) {
                if (closeUsesCurve) {
                    val d = closeDown.value.coerceIn(0f, 1f)
                    currentTop = closeStartTop + (screenH - closeStartTop) * d
                    currentAlpha = closeStartAlpha * sheetCloseDimFactor(d)
                } else {
                    val f = closeFraction.value.coerceIn(0f, 1f)
                    currentTop = sheetCloseTopAt(closeStartTop, screenH, f)
                    currentAlpha = closeStartAlpha * f
                }
            } else {
                currentTop = if (dragging) dragTop else top.value
                currentAlpha = sheetScrimAlphaAt(currentTop, scrimRef.value, screenH)
            }

            fun finishDismiss() {
                if (!dismissed) {
                    dismissed = true
                    // Keep `closing` true for any frame that is still composed after onDismiss: it pins
                    // the sheet at screenH and the scrim at 0 instead of snapping back to the old page.
                    closing = true
                    currentOnDismiss()
                }
            }

            fun closeMotion(startTop: Float, startAlpha: Float, durationMs: Int = SHEET_CLOSE_MS) {
                if (dismissed || closing) return
                closing = true
                closeStartTop = startTop
                closeStartAlpha = startAlpha
                // ROUND 18 ITEM 1: the default close (X, Back, outside tap, drag release) uses the
                // owner's 27/82/97/100 curve; the model pick's 100 ms drop keeps its own tween.
                closeUsesCurve = durationMs == SHEET_CLOSE_MS
                scope.launch {
                    if (closeUsesCurve) {
                        closeDown.snapTo(0f)
                        closeDown.animateTo(
                            targetValue = 1f,
                            animationSpec = keyframes {
                                durationMillis = SHEET_CLOSE_MS
                                for (i in SHEET_CLOSE_MS_TABLE.indices) {
                                    SHEET_CLOSE_DOWN_P[i] at SHEET_CLOSE_MS_TABLE[i].toInt()
                                }
                            },
                        )
                    } else {
                        closeFraction.snapTo(1f)
                        closeFraction.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                        )
                    }
                    // The one frame the animation ends is the frame onDismiss fires: there is no frame
                    // with a half-faded scrim after the slide, and no frame with a sheet after the
                    // overlay has been removed.
                    finishDismiss()
                }
            }

            fun requestClose(durationMs: Int = SHEET_CLOSE_MS) {
                if (dismissed || closing) return
                closeMotion(currentTop, currentAlpha, durationMs)
            }

            fun dismissNow(): Boolean {
                if (dismissed || closing) return false
                closeStartTop = currentTop
                closeStartAlpha = currentAlpha
                dismissed = true
                closing = true
                currentOnDismiss()
                return true
            }

            fun snapTargetFor(topPx: Float, restDetent: Float, fullDetent: Float): Float {
                val mid = (restDetent + fullDetent) / 2f
                return if (topPx < mid) fullDetent else restDetent
            }

            // ---- ROUND 18 ITEM 1: ONE DRAG SESSION, SHARED BY THE SHEET'S OWN DRAG DETECTOR AND THE
            // NESTED SCROLL CONNECTION (scrollable content: scroll to the top, keep pulling -> the
            // sheet moves; drag back up -> the sheet lifts first, then the content scrolls).
            val minTop = minOf(effTop(snapRestTopPx), effTop(snapFullTopPx))
            val restDetent = effTop(snapRestTopPx)
            val fullDetent = effTop(snapFullTopPx)

            fun beginDragIfNeeded() {
                if (!dragging && !closing && !dismissed) {
                    dragging = true
                    rowDragState.dragging = true
                    rowDragState.dragHappened = true
                    dragStartTop = top.value
                    dragTop = top.value
                    dragDown = 0f
                }
            }

            /** Move the dragged sheet so its top is [newTop] (clamped); returns the delta actually applied. */
            fun dragTo(newTop: Float): Float {
                beginDragIfNeeded()
                val before = dragTop
                val next = newTop.coerceIn(minTop, screenH)
                dragTop = next
                dragDown = next - dragStartTop
                return next - before
            }

            /**
             * Release (velocityY > 0 = finger moving down, px/s):
             *   moving up (velocityY <= -SHEET_MOVING_UP_VY) -> spring back to the top in ~130 ms;
             *   flick down (velocityY >= SHEET_FLICK_DOWN_VY) -> close;
             *   slow release and the sheet is past half of its travel (endTop > half) -> close;
             *   anything else -> spring back to the top in ~130 ms.
             */
            fun finishDrag(velocityY: Float) {
                if (!dragging) return
                val endTop = dragTop
                val endAlpha = sheetScrimAlphaAt(endTop, scrimRef.value, screenH)
                val halfTop = restDetent + (screenH - restDetent) / 2f
                val movingUp = velocityY <= -SHEET_MOVING_UP_VY
                val flickDown = velocityY >= SHEET_FLICK_DOWN_VY
                // ROUND 23 PART 2: in restricted mode (file preview) a flick down closes ONLY when the
                // drag started on the header; past 50 % of the sheet height still closes.
                val close = if (restrictDragToHeaderOrTop) {
                    !movingUp && ((flickDown && gestureOnHeader) || endTop > halfTop)
                } else {
                    !movingUp && (flickDown || endTop > halfTop)
                }
                gestureSawScroll = false
                nestedOwnsGesture = false
                gestureAllowedDrag = true
                rowDragState.dragging = false
                scope.launch {
                    top.snapTo(endTop)
                    dragging = false
                    if (close) {
                        closeMotion(endTop, endAlpha, SHEET_CLOSE_MS)
                    } else if (!closing && !dismissed) {
                        val snap = snapTargetFor(endTop, restDetent, fullDetent)
                        top.animateTo(
                            targetValue = snap,
                            animationSpec = tween(durationMillis = SHEET_SPRING_MS, easing = FastOutSlowInEasing)
                        )
                    }
                }
            }

            // ROUND 18 ITEM 1: the nested scroll connection for the scrollable content inside a sheet.
            // Created per composition so it reads the current page's detents; the drag state it touches
            // is remembered snapshot state (live across recompositions).
            val nestedConnection = object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (closing || dismissed) return Offset.Zero
                    nestedOwnsGesture = true
                    if (available.y < 0f) gestureSawScroll = true
                    // Dragging BACK UP while the sheet is pulled down lifts the sheet first.
                    if (available.y < 0f && dragging && dragTop > restDetent) {
                        val lift = minOf(-available.y, dragTop - restDetent)
                        dragTo(dragTop - lift)
                        return Offset(0f, -lift)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (closing || dismissed) return Offset.Zero
                    nestedOwnsGesture = true
                    // ROUND 23 PART 2: the content actually scrolled in this gesture (the scrollable
                    // consumed part of the drag): from now on this gesture may only scroll.
                    if (consumed.y != 0f) gestureSawScroll = true
                    // ROUND 23 PART 2: in restricted mode only a live FINGER DRAG that started with the
                    // content at its top AND HAS NOT SCROLLED YET may move the sheet. Scroll momentum
                    // (fling, SideEffect) stops at the top and never moves the sheet; a gesture that
                    // started scrolled, or that scrolled at any point before pulling back down, never
                    // moves it either, even if its drag reaches the top in the same gesture.
                    if (restrictDragToHeaderOrTop) {
                        val liveDrag = source == NestedScrollSource.Drag
                        if (!liveDrag || !gestureAllowedDrag || !gestureStartedAtContentTop || gestureSawScroll) {
                            return Offset.Zero
                        }
                    }
                    // The content is at its top (it could not consume) and the finger pulls DOWN: the
                    // WHOLE sheet follows the finger 1:1.
                    if (available.y > 0f) {
                        val starting = !dragging
                        val base = if (dragging) dragTop else top.value
                        // a pull-down that STARTS at the content's top lost the touch slop in the
                        // scrollable: add it back. After a scroll (sawScroll) nothing is added.
                        val slopBack = if (starting && !gestureSawScroll) touchSlopPx else 0f
                        val applied = dragTo(base + available.y + slopBack)
                        return Offset(0f, applied)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragging) {
                        finishDrag(available.y)
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = Velocity.Zero
            }

            // OPEN (first composition) and PAGE GLIDES (target/pageKey changes). The first frame is
            // already at 78 % of the travel; the keyframes repeat that value at 0 ms. A page change
            // glides the top and the scrim reference by the same 200 ms curve, so the dim stays at 60 %
            // and the top moves in ONE direction; a request that arrives mid-glide restarts from the
            // current top, so it cannot overshoot.
            LaunchedEffect(targetTopPx, pageKey) {
                val target = effTop(targetTopPx)
                if (firstTarget) {
                    firstTarget = false
                    // ROUND 21 ITEM 4: the sheet is composed, measured and drawn once at the first
                    // table position (10 %) BEFORE the slide clock starts. Without this wait a heavy
                    // first frame (the file preview's markdown layout) consumed the animation's first
                    // ~100 ms, so the first visible frame was already ~75 % up and then jumped.
                    withFrameNanos { }
                    // ROUND 21: release-build frame timing for this slide (no-op in debug/tests).
                    if (FrameTiming.enabled(frameContext)) {
                        launch { FrameTiming.trace("sheet_open", 1500) }
                    }
                    top.animateTo(target, sheetOpenSpecFor(screenH, target, openMs, openP))
                } else if (!closing && !dismissed) {
                    coroutineScope {
                        launch {
                            top.animateTo(
                                targetValue = target,
                                animationSpec = pageSpec?.invoke(top.value, target) ?: tween(
                                    durationMillis = SHEET_PAGE_MS,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        }
                        launch {
                            scrimRef.animateTo(
                                targetValue = restTop,
                                animationSpec = pageSpec?.invoke(scrimRef.value, restTop) ?: tween(
                                    durationMillis = SHEET_PAGE_MS,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        }
                    }
                }
            }

            BackHandler(enabled = !dismissed && !closing) {
                if (!currentOnBack()) requestClose()
            }

            val controller = GratisSheetController(
                onClose = { durationMs -> requestClose(durationMs) },
                onDismissNow = { dismissNow() }
            )

            // ROUND 22 DRAG FIX (CI 52949333999): THE DRAG DETECTOR SITS ON A STATIONARY WRAPPER.
            //
            // A pointerInput receives positions LOCAL to its own node. The sheet box moves down with
            // the finger while it is dragged, so a detector mounted on the sheet box saw a local delta
            // that shrank by the distance the sheet had already moved (and became 0 as soon as one
            // frame ran mid-gesture — the row press animation runs frames). The sheet then stopped
            // following the finger after its first move (the add-sheet drag moved 120 px of 240).
            // The wrapper fills the screen and never moves, so `position.y - down.position.y` is always
            // the finger's real travel from touch-down, touch slop included: 1:1 with the sheet.
            // Children still receive the event first in the Main pass: a scrollable body consumes the
            // slop and the wrapper yields to it (the nested scroll connection moves the sheet), and a
            // clickable row is cancelled when the wrapper consumes the drag.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(dragEnabled, closing, dismissed, pageKey, screenH, sheetHeightPx) {
                        if (!dragEnabled || closing || dismissed) return@pointerInput
                        val tracker = VelocityTracker()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            nestedOwnsGesture = false
                            // ROUND 22 ITEM C: a new gesture starts; a click is allowed again until
                            // this gesture becomes a drag.
                            if (!dragging) rowDragState.dragHappened = false
                            // ROUND 23 PART 2: decide AT TOUCH-DOWN whether this new gesture may move
                            // the sheet: on the header, or on the content while it is at its top.
                            // ROUND 23 PART 2 fix (CI 53311273791): a NEW gesture starts clean: the
                            // "saw a scroll" flag is per gesture, reset at touch-down (it used to be
                            // reset only in finishDrag, so a gesture that only scrolled left it set).
                            gestureSawScroll = false
                            if (restrictDragToHeaderOrTop) {
                                val sheetTopNow = top.value
                                gestureOnHeader = down.position.y >= sheetTopNow &&
                                    down.position.y < sheetTopNow + dragHeaderPx
                                gestureStartedAtContentTop = contentAtTop()
                                gestureAllowedDrag = gestureOnHeader || gestureStartedAtContentTop
                            } else {
                                gestureOnHeader = true
                                gestureStartedAtContentTop = true
                                gestureAllowedDrag = true
                            }
                            tracker.resetTracking()
                            tracker.addPointerInputChange(down)
                            // ROUND 23 ITEM 1.2: a child (a text-selection drag) that consumed the
                            // slop change first OWNS the gesture; the sheet must not move for it.
                            var childOwnsSlop = false
                            val slop = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                                if (change.isConsumed) childOwnsSlop = true else change.consume()
                            }
                            if (slop == null) return@awaitEachGesture
                            if (childOwnsSlop) return@awaitEachGesture
                            if (restrictDragToHeaderOrTop && !gestureAllowedDrag) return@awaitEachGesture
                            // ROUND 22 ITEM A1: a scrollable child already took this gesture (its
                            // nested scroll connection ran first); the sheet must not also drag.
                            if (nestedOwnsGesture) return@awaitEachGesture
                            tracker.addPointerInputChange(slop)
                            beginDragIfNeeded()
                            dragTo(dragStartTop + (slop.position.y - down.position.y))
                            // ROUND 22 DRAG FIX (CI 52949333999): track the UP change as well. A finger
                            // that drags and then HOLDS still before lifting is not a flick; without
                            // the up sample the tracker only saw the fast moves and closed the sheet on
                            // a short held drag (the file sheet "sprang back" to y=2400). The up sample
                            // resets the tracker when it arrives more than 40 ms after the last move.
                            var endedWithUp = false
                            while (true) {
                                val change = awaitDragOrCancellation(slop.id) ?: break
                                tracker.addPointerInputChange(change)
                                if (!change.pressed) {
                                    endedWithUp = true
                                    break
                                }
                                change.consume()
                                dragTo(dragStartTop + (change.position.y - down.position.y))
                            }
                            if (endedWithUp) {
                                finishDrag(tracker.calculateVelocity().y)
                            } else {
                                finishDrag(0f)
                            }
                        }
                    }
            ) {
                // Scrim first (behind), full-screen, tapping it closes. It is a sibling behind the sheet,
                // so a tap inside the sheet never reaches it.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = currentAlpha))
                        .semantics { this[SheetScrimAlphaKey] = currentAlpha }
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                            onClick = { requestClose() }
                        )
                        .testTag(scrimTag)
                )

                // The sheet: bottom-anchored, translated by a layout offset (round-trip visible to
                // boundsInRoot), clipped to its 100 px top corners and painted #181818.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(
                            if (heightFollowsTop) {
                                // 1 px minimum: a zero-size node has no bounds, so the last close frame
                                // must still report its top at the screen bottom (not 0).
                                Modifier.height(sheetDp((screenH - currentTop).coerceAtLeast(1f)))
                            } else {
                                Modifier
                                    .offset { IntOffset(0, (currentTop - baseTop).roundToInt()) }
                                    .height(sheetDp(sheetHeightPx))
                            }
                        )
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                topStart = sheetDp(SHEET_TOP_RADIUS_PX),
                                topEnd = sheetDp(SHEET_TOP_RADIUS_PX)
                            )
                        )
                        .background(SheetFill)
                        .semantics { this[SheetFillColorKey] = SHEET_FILL_ARGB }
                        // ROUND 18 ITEM 1: scrollable content hands its leftover drag to the sheet.
                        .nestedScroll(nestedConnection)
                        // ROUND 22 DRAG FIX: keep a pointer input on the sheet itself so a tap on a
                        // non-interactive part of the sheet (title, file name, footer) is captured by
                        // the sheet and never falls through to the scrim behind (which would close
                        // it). It neither consumes nor drags; the drag lives on the stationary wrapper.
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                            }
                        }
                        .testTag(sheetTag)
                ) {
                    // ROUND 18 ITEM 1: NO Android stretch effect on the content - overscroll is disabled
                    // for every scrollable inside a sheet (the sheet itself is what moves when pulled at
                    // the top).
                    CompositionLocalProvider(
                        LocalOverscrollConfiguration provides null,
                        LocalSheetRowDragState provides rowDragState,
                    ) {
                        if (layoutAtFullHeight) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .requiredHeight(sheetDp(screenH - restTop))
                            ) {
                                content(controller)
                            }
                        } else {
                            content(controller)
                        }
                    }
                }
            }
        }
    }
    if (inWindow) {
        sheetBody()
    } else {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnClickOutside = false,
                dismissOnBackPress = false
            )
        ) {
            // The dialog window is full-screen and transparent; OUR scrim is the only dimming, so the page
            // behind shows through at exactly 60 % black * slide progress, and the scrim covers the status
            // bar because the content is laid out full-window (decorFitsSystemWindows = false).
            // LocalView is a composition local, so it is read HERE, outside the SideEffect lambda (CI
            // 51516767222: "Composable invocations can only happen from a @Composable function" at the
            // SideEffect). The effect only touches the window.
            val dialogView = LocalView.current
            SideEffect {
                val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
                // ROUND 5 ITEM 7: THE PLATFORM DIALOG MUST ADD NOTHING ON TOP OF OUR OVERLAY. Its own
                // enter / exit window animation could keep drawing a stale window frame after our 150 ms
                // close (the "leftover sheet" and the stray bottom-bar line the owner saw), and its
                // FLAG_DIM_BEHIND dim would sit on top of our own scrim. Clear the dim flag, keep the
                // window transparent and full-screen, and zero the window animation. Every touch is
                // wrapped because Robolectric's shadow window does not implement all of these and a
                // test must still compose the sheet.
                runCatching { window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
                runCatching { window.setDimAmount(0f) }
                runCatching { window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT)) }
                runCatching {
                    window.addFlags(
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                    )
                }
                runCatching {
                    window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
                runCatching { window.setGravity(Gravity.TOP or Gravity.START) }
                runCatching { window.setWindowAnimations(0) }
                runCatching { window.attributes = window.attributes.apply { windowAnimations = 0 } }
            }
            sheetBody()
        }
    }
}

// ---- THE SEQUENTIAL PAGE SWAP ------------------------------------------------------------------------

/**
 * A page change as the owner asked it: the OLD page fades out over 70 ms, then (and only then) it is
 * replaced by the NEW page, which fades in over 130 ms. [visible] is the only page in the composition,
 * so there is never a frame that draws both pages. A request that arrives during a fade restarts from
 * the current alpha and still swaps through 0, so it can never draw both either.
 *
 * The sheet's own top glide (200 ms) is the host's job and runs alongside this fade; the two do not
 * share a value, which is what lets the old content leave before the new page arrives at the new height.
 */
@Composable
internal fun SheetPageSwitcher(
    target: Any,
    modifier: Modifier = Modifier,
    fadeOutMs: Int = SHEET_PAGE_FADE_OUT_MS,
    fadeInMs: Int = SHEET_PAGE_FADE_IN_MS,
    content: @Composable (Any) -> Unit,
) {
    var visible by remember { mutableStateOf(target) }
    val pageAlpha = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target == visible) {
            // A request that goes back to the page already on screen: just finish fading it back in.
            if (pageAlpha.value < 1f) {
                pageAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = fadeInMs,
                        easing = FastOutSlowInEasing
                    )
                )
            }
        } else {
            pageAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = fadeOutMs,
                    easing = FastOutSlowInEasing
                )
            )
            // Swap only after the old page is fully transparent; the recomposition that follows removes
            // the old page and composes the new one at alpha 0.
            visible = target
            pageAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = fadeInMs,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }
    Box(modifier = modifier.graphicsLayer { this.alpha = pageAlpha.value }) {
        content(visible)
    }
}

// ---- SHARED HEADER AND TICK -------------------------------------------------------------------------

/**
 * The header every page of both sheets shares: a centred title whose centre sits 105 px below the sheet
 * top, and a 48 dp target at x = 105 px (centre 105, 105) drawing either the X or the back arrow.
 * The title and the left control are emitted into the caller's Box (both are absolutely placed).
 */
@Composable
internal fun SheetHeader(
    title: String,
    titleTag: String,
    back: Boolean,
    leftTag: String,
    onLeftClick: () -> Unit,
    // ROUND 16 ITEM A: the model sheet puts the title / X centre 104 px below the sheet top (1068 at
    // top 964) and draws a 45 px visible X; the add-to-chat sheet keeps the shared 105 px / 44 box.
    centreOffsetPx: Float = CLOSE_CENTRE_Y_PX,
    inkPx: Float = 0f,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(TITLE_BOX_HEIGHT_PX))
            .offset(y = sheetDp(centreOffsetPx - TITLE_BOX_HEIGHT_PX / 2f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = SheetTitleInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            maxLines = 1,
            modifier = Modifier.testTag(titleTag)
        )
    }
    Box(
        modifier = Modifier
            .offset(x = sheetDp(CLOSE_CENTRE_X_PX - CLOSE_TARGET_PX / 2f), y = sheetDp(centreOffsetPx - CLOSE_TARGET_PX / 2f))
            .size(sheetDp(CLOSE_TARGET_PX))
            .clip(CircleShape)
            .gratisTap(onClick = onLeftClick)
            .semantics {
                role = Role.Button
                contentDescription = if (back) "Back" else "Close"
                this[SheetHeaderInkKey] = inkPx
            }
            .testTag(leftTag),
        contentAlignment = Alignment.Center
    ) {
        if (inkPx > 0f) {
            // The owner's visible-ink size: the X is inkPx x inkPx (45 px on the model sheet) and the
            // back arrow is inkPx wide, drawn by us (rounded caps, ~12 % stroke).
            Canvas(Modifier.size(sheetDp(inkPx))) {
                val s = size.minDimension
                val stroke = s * 0.11f
                val a = stroke / 2f
                val b = s - stroke / 2f
                if (back) {
                    drawLine(SheetTitleInk, Offset(b, s / 2f), Offset(a, s / 2f), strokeWidth = stroke, cap = StrokeCap.Round)
                    val head = s * 0.36f
                    drawLine(SheetTitleInk, Offset(a + head, s * 0.14f), Offset(a, s / 2f), strokeWidth = stroke, cap = StrokeCap.Round)
                    drawLine(SheetTitleInk, Offset(a + head, s * 0.86f), Offset(a, s / 2f), strokeWidth = stroke, cap = StrokeCap.Round)
                } else {
                    drawLine(SheetTitleInk, Offset(a, a), Offset(b, b), strokeWidth = stroke, cap = StrokeCap.Round)
                    drawLine(SheetTitleInk, Offset(b, a), Offset(a, b), strokeWidth = stroke, cap = StrokeCap.Round)
                }
            }
        } else {
            SheetGlyphIcon(
                glyph = if (back) SheetGlyph.Back else SheetGlyph.Close,
                tint = SheetTitleInk,
                glyphSize = sheetDp(CLOSE_ICON_PX)
            )
        }
    }
}

/**
 * ROUND 16 ("Also" — rows in all sheets get the same left-to-right press highlight): the shared row
 * tap for every row in the model sheet and the add-to-chat sheet. It keeps the old press feel (4 %
 * scale + 82 % alpha) and adds ONE highlight that sweeps the whole row from its LEFT edge to its RIGHT
 * edge in ~240 ms while the finger is down, then fades out in ~120 ms. Drawn over the row's own content,
 * clipped by the row's own rounded clip (the modifier is applied after .clip/.background).
 */
@Composable
internal fun Modifier.sheetRowTap(
    enabled: Boolean = true,
    // ROUND 16 ITEM B: a positive token plays ONE sweep on the row without a press (the picked model
    // row "highlight sweeps the row"). A new token replays it.
    sweep: Int = 0,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // ROUND 22 ITEM C: a drag that started on this row must not leave it pressed/faded. The sheet's
    // shared drag state drops the press look while the sheet is dragged and for the rest of that
    // gesture, and the click that belongs to the drag gesture is ignored.
    val rowDrag = LocalSheetRowDragState.current
    val draggingNow = rowDrag?.dragging == true
    val dragHappened = rowDrag?.dragHappened == true
    val pressedVisual = pressed && enabled && !draggingNow && !dragHappened
    val sweepProgress = remember { Animatable(0f) }
    LaunchedEffect(pressedVisual, sweep) {
        if (pressedVisual) {
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(1f, tween(240, easing = LinearEasing))
        } else if (sweep > 0) {
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(1f, tween(170, easing = LinearEasing))
            sweepProgress.animateTo(0f, tween(120, easing = LinearEasing))
        } else {
            sweepProgress.animateTo(0f, tween(120, easing = LinearEasing))
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (pressedVisual) 0.96f else 1f,
        animationSpec = tween(durationMillis = if (pressedVisual) 90 else 160),
        label = "sheet row press scale",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (pressedVisual) 0.82f else 1f,
        animationSpec = tween(durationMillis = if (pressedVisual) 90 else 160),
        label = "sheet row press alpha",
    )
    return this
        // ROUND 23 ITEM 4.2 (owner, 2026-01-02): NO `.scale(scale)`/`.alpha(contentAlpha)` graphics-layer
        // modifiers on the row node any more. On the device the row's own `.background(SheetCard)` card
        // (an earlier modifier, outside those layers) stopped being drawn the moment the press
        // animation reached scale 1 / alpha 1 during a drag or press — the "Record video row loses its
        // grey background" defect. The press look is now drawn INSIDE this draw pass, as a saved layer
        // around drawContent() ONLY: the card is never part of the scaled/faded content, so it always
        // stays at full size and opacity — at rest, during a press and during a drag.
        .drawWithContent {
            val pressing = scale != 1f || contentAlpha != 1f
            if (pressing) {
                val paint = Paint()
                paint.alpha = contentAlpha
                drawContext.canvas.saveLayer(
                    Rect(0f, 0f, size.width, size.height),
                    paint,
                )
                scale(scale, scale, pivot = center) { this@drawWithContent.drawContent() }
                drawContext.canvas.restore()
            } else {
                drawContent()
            }
            // The highlight band travels from the row's LEFT edge (p=0) to its RIGHT edge (p=1); the band
            // is 60 % of the width wide, so it enters from the left and leaves at the right. The value is
            // read in the draw pass, so the sweep never recomposes the row.
            val p = sweepProgress.value
            if (p > 0f) {
                val w = size.width
                val bandStart = (p * 1.6f - 0.6f) * w
                val bandEnd = bandStart + 0.6f * w
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                        startX = bandStart,
                        endX = bandEnd,
                    ),
                    size = size,
                )
            }
        }
        .semantics {
            this[SheetRowSweepKey] = { sweepProgress.value }
            this[SheetRowAlphaKey] = contentAlpha
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = {
                // ROUND 22 ITEM C: a gesture that became a sheet drag is never a click.
                if (!dragHappened) onClick()
            },
        )
}

/** The centred X / back control centre: x = 105 px and 105 px below the sheet top. */
internal const val CLOSE_CENTRE_X_PX = 105f
internal const val CLOSE_CENTRE_Y_PX = 105f

/** The blue tick at the right of a selected row. Independent of any clickable merge: it is a sibling. */
@Composable
internal fun SheetTick(tag: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(sheetDp(40f))
            .semantics { this[SheetGlyphColorKey] = SHEET_BLUE_ARGB }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        SheetGlyphIcon(glyph = SheetGlyph.Check, tint = SheetBlue, glyphSize = sheetDp(40f))
    }
}

// ---- OUR OWN DRAWN ICONS (simple Canvas strokes; no copied brand marks) -----------------------------

internal enum class SheetGlyph { Close, Back, Chevron, Check, Camera, Photos, Files, Video, Project, Web, Connectors }

/**
 * One of the sheet's eleven glyphs, drawn on a 24 x 24 grid and scaled to [glyphSize].
 * Strokes are round-capped and round-joined so the icons read like the rest of the app; the geometry is
 * our own (an X is two lines, a globe is a circle with a meridian ellipse and three chords, and so on).
 */
@Composable
internal fun SheetGlyphIcon(
    glyph: SheetGlyph,
    tint: Color,
    glyphSize: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(glyphSize)) {
        val s = size.minDimension / 24f
        val stroke = 2.0f * s
        val pen = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(
                color = tint,
                start = Offset(x1 * s, y1 * s),
                end = Offset(x2 * s, y2 * s),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }

        when (glyph) {
            SheetGlyph.Close -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }
            SheetGlyph.Back -> {
                line(20f, 12f, 5f, 12f)
                line(11f, 6f, 5f, 12f)
                line(5f, 12f, 11f, 18f)
            }
            SheetGlyph.Chevron -> {
                line(9f, 5f, 16f, 12f)
                line(16f, 12f, 9f, 19f)
            }
            SheetGlyph.Check -> {
                line(4.5f, 12.5f, 10f, 18f)
                line(10f, 18f, 19.5f, 6.5f)
            }
            SheetGlyph.Camera -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(2.5f * s, 7f * s),
                    size = Size(19f * s, 12f * s),
                    cornerRadius = CornerRadius(2.6f * s),
                    style = pen
                )
                val bump = Path().apply {
                    moveTo(8.5f * s, 7f * s)
                    lineTo(9.9f * s, 4.5f * s)
                    lineTo(14.1f * s, 4.5f * s)
                    lineTo(15.5f * s, 7f * s)
                }
                drawPath(bump, tint, style = pen)
                drawCircle(
                    color = tint,
                    radius = 3.2f * s,
                    center = Offset(12f * s, 13f * s),
                    style = pen
                )
            }
            SheetGlyph.Photos -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(2.5f * s, 4f * s),
                    size = Size(19f * s, 16f * s),
                    cornerRadius = CornerRadius(2.6f * s),
                    style = pen
                )
                drawCircle(
                    color = tint,
                    radius = 1.5f * s,
                    center = Offset(8.2f * s, 9f * s),
                    style = pen
                )
                val hills = Path().apply {
                    moveTo(5.5f * s, 17.2f * s)
                    lineTo(10f * s, 12.4f * s)
                    lineTo(13.2f * s, 15.2f * s)
                    lineTo(16.2f * s, 11.8f * s)
                    lineTo(19.5f * s, 16.2f * s)
                }
                drawPath(hills, tint, style = pen)
            }
            SheetGlyph.Files -> {
                val folder = Path().apply {
                    moveTo(2.8f * s, 7.2f * s)
                    lineTo(9.2f * s, 7.2f * s)
                    lineTo(11.2f * s, 4.8f * s)
                    lineTo(20.2f * s, 4.8f * s)
                    lineTo(20.2f * s, 19.2f * s)
                    lineTo(2.8f * s, 19.2f * s)
                    close()
                }
                drawPath(folder, tint, style = pen)
            }
            SheetGlyph.Video -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(2.5f * s, 7f * s),
                    size = Size(12.5f * s, 10f * s),
                    cornerRadius = CornerRadius(2.5f * s),
                    style = pen
                )
                val lens = Path().apply {
                    moveTo(15.5f * s, 11.2f * s)
                    lineTo(21f * s, 8.2f * s)
                    lineTo(21f * s, 15.8f * s)
                    lineTo(15.5f * s, 12.8f * s)
                    close()
                }
                drawPath(lens, tint, style = pen)
            }
            SheetGlyph.Project -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(2.5f * s, 4f * s),
                    size = Size(19f * s, 4.5f * s),
                    cornerRadius = CornerRadius(1.8f * s),
                    style = pen
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(4.2f * s, 8.5f * s),
                    size = Size(15.6f * s, 11.3f * s),
                    cornerRadius = CornerRadius(1.8f * s),
                    style = pen
                )
                line(9.5f, 12.8f, 14.5f, 12.8f)
            }
            SheetGlyph.Web -> {
                drawCircle(
                    color = tint,
                    radius = 8.4f * s,
                    center = Offset(12f * s, 12f * s),
                    style = pen
                )
                drawOval(
                    color = tint,
                    topLeft = Offset(8f * s, 3.6f * s),
                    size = Size(8f * s, 16.8f * s),
                    style = pen
                )
                line(3.6f, 12f, 20.4f, 12f)
                line(4.6f, 8f, 19.4f, 8f)
                line(4.6f, 16f, 19.4f, 16f)
            }
            SheetGlyph.Connectors -> {
                line(9f, 3f, 9f, 7f)
                line(15f, 3f, 15f, 7f)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(5.5f * s, 7f * s),
                    size = Size(13f * s, 8.5f * s),
                    cornerRadius = CornerRadius(3f * s),
                    style = pen
                )
                line(12f, 15.5f, 12f, 21f)
            }
        }
    }
}
