// ROUND 5 ITEM 4 (owner, 2026-12-24): THE ATTACHMENT PREVIEW.
//
// Tapping a thumbnail (in the chat box or in a sent message) opens one of three previews; the X in the
// box still removes, only the rest of the tile previews. The box, the files and the typed text are never
// changed by a preview.
//
//   ROUND 7: IMAGE ONLY — full-screen pure-black edge-to-edge window. The whole image is contain-fit in
//          the clipped area x 0..1080, y 260..2240 (tall images centred y=1250; wide images full width at
//          y=1200); a solid black header band 0..260 sits above it. Name white at x=88 / centre y=165
//          (17.92 sp, ellipsis before x=760); the owner's exact 24x24 pencil/X vectors (stroke 2, round
//          caps/joins, no fill, no circle): 50 px at (832,165) and 46 px at (976,165), 130 px targets.
//          Pinch/double-tap zoom stays clipped inside the image area. Whole preview cross-fades 100 ms
//          in / 130 ms out; a 60 ms grey press circle precedes the open; the pencil shows "Coming soon".
//   VIDEO (ROUND 11 ITEM 4): an in-window sheet from y=126 to y=2400 that slides up and down in 200 ms;
//          opens PAUSED; the owner's exact px header (X 45 px at 105,231; title 17.6 sp at y=231; share
//          tray+arrow 50 px at 975,231), video area y 302..2114 contain-fit with black sides, 175 px play
//          circle at (540,1208), and the time pill / fullscreen / 39 px seek thumb drawn OVER the video;
//          Download is the 414 x 152 px button at x 333..747, y 2159..2311. It really plays
//          (android.widget.VideoView on the picked URI / recorded file, never on a copy of the bytes).
//          ROUND 15 ITEM 2: the white page is opaque, but there is NO full-screen black backdrop — the
//          chat stays visible above the moving sheet during both 200 ms slides and does not move.
//   FILE:  the same page as the video with the text content (or the name and type) and "Download".
// X or Back closes; video and file slide down, the image cross-fades out in 130 ms.
//
// Everything is our own drawing (play/pause, ring spinner, fullscreen corners, X, pencil, share) and no
// other product's name or mark is used. All px are the owner's 1080 x 2400 screen px (1 dp = 2.75 px).
package com.gratis.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitDragOrCancellation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.gratis.app.ui.PREVIEW_HEADER_LETTER_SPACING_SP
import com.gratis.app.ui.PREVIEW_HEADER_SIZE_SP
import com.gratis.app.ui.theme.InterTight
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/** One attachment to preview, from the box (`ComposerAttachment`) or from a sent message. */
data class PreviewAttachment(
    val id: String,
    val kind: ComposerAttachmentKind,
    val name: String,
    val mimeType: String = "application/octet-stream",
    val bytes: ByteArray? = null,
    val bitmap: ImageBitmap? = null,
    val durationMs: Long? = null,
    val durationLabel: String? = null,
    val typeLabel: String = "",
    val textContent: String? = null,
    // ROUND 12 ITEM 1 (owner, 2026-12-27): a video is played straight from its content URI - the picked
    // URI or the app's own recorded file - never from a copy of its bytes. `bytes` stays for old records
    // and for tests that state a fixture.
    val uri: Uri? = null,
)

/** The image fade's current alpha, published for the timed test (a Dialog is not pixel-capturable here). */
internal val PreviewAlphaKey = SemanticsPropertyKey<Float>("PreviewAlpha")

/** ROUND 6: the root fill (#000000) and name colour/size, published for the image-header tests. */
internal val PreviewFillArgbKey = SemanticsPropertyKey<Int>("PreviewFillArgb")
internal val PreviewNameArgbKey = SemanticsPropertyKey<Int>("PreviewNameArgb")
internal val PreviewNameSizeSpKey = SemanticsPropertyKey<Float>("PreviewNameSizeSp")

/** ROUND 8: the name's font weight (400 regular). Published so the weight is tested, not assumed. */
internal val PreviewNameWeightKey = SemanticsPropertyKey<Int>("PreviewNameWeight")

/** ROUND 7: the current zoom (1 = fitted) on the clipped image area, published for the gesture tests. */
internal val PreviewZoomKey = SemanticsPropertyKey<Float>("PreviewZoom")

/** ROUND 10 ITEM 3: the image-preview chrome (name, pencil, X, shadings, Coming soon) is hidden. */
internal val PreviewChromeHiddenKey = SemanticsPropertyKey<Boolean>("PreviewChromeHidden")

/** ROUND 10 ITEM 3: the 200 ms chrome fade's current alpha (1 shown .. 0 hidden). */
internal val PreviewChromeAlphaKey = SemanticsPropertyKey<Float>("PreviewChromeAlpha")

/** ROUND 11 ITEM 4: the video sheet's title / time / Download text size in sp, published for the tests. */
internal val PreviewTextSizeSpKey = SemanticsPropertyKey<Float>("PreviewTextSizeSp")

/**
 * ROUND 15 (kept from round 14): true on the video sheet once the video player has been created. The
 * header and the X are on screen first; the player is created only after the 200 ms open slide, so a
 * test can read this false on the first frames and true afterwards (the old diagnostic log is gone).
 */
internal val PreviewPlayerMountedKey = SemanticsPropertyKey<Boolean>("PreviewPlayerMounted")

/** ROUND 10 geometry, in the owner's 1080 x 2400 px: the image fits the FULL window. */
private const val IMAGE_PREVIEW_SCREEN_WIDTH_PX = 1080f
private const val IMAGE_PREVIEW_SCREEN_HEIGHT_PX = 2400f
private const val IMAGE_PREVIEW_HEADER_BOTTOM_PX = 260f

/** Where the whole image sits in the 1080 x 2400 window, after contain-fit (round 10). */
private data class FittedImage(
    val leftPx: Float,
    val topPx: Float,
    val widthPx: Float,
    val heightPx: Float,
)

/**
 * ROUND 10: contain-fit in the FULL window x 0..1080, y 0..2400, centred at (540, 1200).
 *
 * `scale = min(1080 / w, 2400 / h)`. A 1080 x 2400 screenshot becomes 1080 x 2400 at (0, 0) and fills the
 * whole window (behind the status bar and the navigation bar, under the header and the shadings); a wide
 * 3000 x 1000 image becomes 1080 x 360 at y 1020..1380; a 3:2 image becomes 1080 x 720 at y 840..1560.
 * Nothing is cropped or stretched; images smaller than the window keep the black backdrop around them.
 */
private fun fittedImage(bitmapWidth: Int, bitmapHeight: Int): FittedImage {
    val w = bitmapWidth.toFloat().coerceAtLeast(1f)
    val h = bitmapHeight.toFloat().coerceAtLeast(1f)
    val scale = min(IMAGE_PREVIEW_SCREEN_WIDTH_PX / w, IMAGE_PREVIEW_SCREEN_HEIGHT_PX / h)
    val shownW = (w * scale).coerceAtMost(IMAGE_PREVIEW_SCREEN_WIDTH_PX)
    val shownH = (h * scale).coerceAtMost(IMAGE_PREVIEW_SCREEN_HEIGHT_PX)
    return FittedImage(
        leftPx = (IMAGE_PREVIEW_SCREEN_WIDTH_PX - shownW) / 2f,
        topPx = (IMAGE_PREVIEW_SCREEN_HEIGHT_PX - shownH) / 2f,
        widthPx = shownW,
        heightPx = shownH,
    )
}

/**
 * ROUND 7 pan clamp: keep a zoomed image either fully inside the image area (when it is smaller than
 * the area) or covering the area (when it is larger), so zooming/panning never shows a blank hole inside
 * the area. The image's own centre may move only between these limits.
 */
private fun clampedImageCentre(
    centre: Float,
    scaledSize: Float,
    areaStart: Float,
    areaEnd: Float,
): Float {
    val areaSize = areaEnd - areaStart
    return if (scaledSize <= areaSize) {
        centre.coerceIn(areaStart + scaledSize / 2f, areaEnd - scaledSize / 2f)
    } else {
        centre.coerceIn(areaEnd - scaledSize / 2f, areaStart + scaledSize / 2f)
    }
}

/** Whether the video is playing, published on the play/pause button for the tests. */
internal val PreviewPlayingKey = SemanticsPropertyKey<Boolean>("PreviewPlaying")

/** ROUND 6: one grey press circle on an image thumbnail for ~60 ms before the preview opens. */
internal val ImagePreviewPressGrey = Color(0x99BDBDBD)
private const val IMAGE_PREVIEW_NAME_SIZE_SP = 16.128f

/** The image black backs the preview; the page is #181818 with 100 px top corners, like the sheets. */
private val PreviewPageFill = Color(0xFF181818)
private val PreviewInk = Color(0xFFF0F0EE)
private val PreviewMuted = Color(0xFFA5A5A0)
/** ROUND 18 ITEM 3: true while the file preview shows the raw CODE view (the </> toggle). */
internal val PreviewCodeModeKey = SemanticsPropertyKey<Boolean>("PreviewCodeMode")
/** ROUND 23 ITEM 1.2: the file preview text is inside a SelectionContainer (normal AND code view). */
internal val PreviewSelectableKey = SemanticsPropertyKey<Boolean>("PreviewSelectable")
/** ROUND 23 ITEM 1.2: the selection highlight colour in use (the owner asked for blue). */
internal val PreviewSelectionArgbKey = SemanticsPropertyKey<Int>("PreviewSelectionArgb")
/** ROUND 23 ITEM 1.4: true when the code toggle shows the "tT" text glyph (in code view). */
internal val PreviewCodeTextGlyphKey = SemanticsPropertyKey<Boolean>("PreviewCodeTextGlyph")
/** ROUND 23 ITEM 1.3: 0 = copy icon shown, 1 = the green check shown (180 ms progress). */
internal val PreviewCopyShownKey = SemanticsPropertyKey<Float>("PreviewCopyShown")
/** ROUND 23 ITEM 1.3: the grey press circle's alpha (1 while the finger is down). */
internal val PreviewCopyPressKey = SemanticsPropertyKey<Float>("PreviewCopyPress")
/** ROUND 23 ITEM 1.3: the GREEN check ink, and the grey of the press circle. */
internal val PreviewCheckGreen = Color(0xFF34C759)
private val PreviewPressCircle = Color(0xFF3A3A3A)
/** ROUND 23 ITEM 1.2: the platform blue selection, #4286F4; the wash is the same blue at 40 %. */
internal val PreviewSelectionBlue = Color(0xFF4286F4)
internal val PreviewSelectionBlueArgb = 0xFF4286F4.toInt()
private val PreviewSelectionColors = TextSelectionColors(
    handleColor = PreviewSelectionBlue,
    backgroundColor = PreviewSelectionBlue.copy(alpha = 0.4f),
)
private val PreviewOrange = Color(0xFFDB6B4A)
private val PreviewChip = Color(0xE6111111)
private val PreviewTrackRest = Color(0xFF3A3A38)
/** ROUND 23 ITEM 3.1: the dark outline around the seek track and thumb (black 60 %). */
private val PreviewSeekOutline = Color(0x99000000)

/** 1 dp = 2.75 px on the owner's screen. */
private fun previewDp(px: Float): androidx.compose.ui.unit.Dp = composerDpFromPx(px).dp

/**
 * ROUND 14 (owner, 2026-12-28): THE VIDEO PREVIEW THE OWNER IS LOOKING AT SURVIVES AN IN-PROCESS
 * ACTIVITY RECREATE. Only the X or Back clears it (through [ImagePreviewHostState.clearOnDismiss]); a
 * new activity's host restores it from here instead of silently dropping to the chat.
 */
internal object VideoPreviewKeepAlive {
    var item: PreviewAttachment? = null
}

/**
 * ROUND 8: WHERE THE IMAGE PREVIEW LIVES.
 *
 * The owner saw the chat's bottom tab bar under the preview at y≈2260-2340. A Compose Dialog is a second
 * window; on the phone its frame did not cover the bottom bar. The image preview is therefore drawn as an
 * in-window, top-level overlay in the SAME activity window as the chat: MainActivity renders
 * [ImagePreviewHostOverlay] after GratisApp (and the debug overlay) inside its full-window Box, so a
 * solid #000000 Box covers the tab bar, composer, header and the system-bar areas with no window frame
 * and no insets on the black. Video/file previews keep their round-5 Dialog and are untouched.
 *
 * ChatScreen finds the host through [LocalImagePreviewHost]; if a test renders ChatScreen alone, it uses
 * its own local host overlay so the same paths are exercised.
 */
internal class ImagePreviewHostState {
    private var backing by mutableStateOf<PreviewAttachment?>(null)
    /** The X or BACK request that is waiting for the sheet's 200 ms close slide to end. */
    var pendingCloseReason: String? = null

    /**
     * THE ONE HOST STATE OF THE PREVIEW (round 14, kept in round 15 after the diagnostic build parts were
     * removed).
     *
     * A VIDEO preview can be closed ONLY by the X or by Back: the sheet calls [requestClose] with "X" or
     * "BACK" just before its slide-down, and the overlay's onDismiss then runs [clearOnDismiss]. Any other
     * write of null while a video preview is open (a state reset, a screen rebuild, a stray
     * `imagePreviewHost.item = null`) is REFUSED — the preview stays open. Writes for IMAGE/FILE previews
     * are unchanged (their locked behaviour is untouched).
     */
    var item: PreviewAttachment?
        get() = backing
        set(value) {
            val current = backing
            if (value == null) {
                if (current != null && current.kind == ComposerAttachmentKind.VIDEO) return
                backing = null
                return
            }
            backing = value
            if (value.kind == ComposerAttachmentKind.VIDEO) VideoPreviewKeepAlive.item = value
        }

    /** The sheet asks to close because the owner tapped X or pressed Back. */
    fun requestClose(reason: String) {
        pendingCloseReason = reason
    }

    /**
     * The overlay's onDismiss: for a VIDEO only a pending X/BACK reason may clear the item. Returns true
     * when the item is gone (the caller may then run onDismiss); false when the close was refused.
     */
    fun clearOnDismiss(): Boolean {
        val current = backing ?: return true
        if (current.kind == ComposerAttachmentKind.VIDEO) {
            val reason = pendingCloseReason
            pendingCloseReason = null
            // ROUND 22 ITEM D2: a drag-close is now a real close path too ("DRAG").
            if (reason != "X" && reason != "BACK" && reason != "DRAG") return false
            backing = null
            VideoPreviewKeepAlive.item = null
            return true
        }
        backing = null
        return true
    }

    /** Called once when MainActivity's host is created (in-process activity recreate keeps the preview). */
    fun restoreFromKeepAlive() {
        if (backing == null) {
            VideoPreviewKeepAlive.item?.let { kept -> backing = kept }
        }
    }

    var onDismiss: () -> Unit = {}
    var onOpened: () -> Unit = {}
    var onCloseStart: () -> Unit = {}
    // ROUND 10 ITEM 3: true while the preview's chrome (and the Android status bar) is hidden by a tap.
    // MainActivity reads this during composition and hides/shows the status bar; it is false on open and
    // false again on close (the status bar is always restored).
    var chromeHidden by mutableStateOf(false)
}

internal val LocalImagePreviewHost = staticCompositionLocalOf<ImagePreviewHostState?> { null }

/**
 * ROUND 21 ITEM 6: a test-only override for the video player's "prepared" state. Robolectric has no
 * decoder, so the JVM tests that inspect the play/pause control state it true; null everywhere in the
 * app means the real player listener decides (spinner only while loading, play button only when ready).
 */
internal val LocalPreviewVideoPrepared = staticCompositionLocalOf<Boolean?> { null }

/**
 * ROUND 23 ITEM 3.3: a test-only override for the player's current position in ms. Null everywhere
 * in the app (the real VideoView decides); a test provides a lambda so the per-frame interpolation
 * can be driven on the JVM without a decoder.
 */
internal val LocalPreviewVideoPosition = staticCompositionLocalOf<(() -> Long)?> { null }

/** ROUND 23 ITEM 3.3: the displayed video position in ms (published on the seek strip for tests). */
internal val PreviewPositionMsKey = SemanticsPropertyKey<Long>("PreviewPositionMs")

@Composable
internal fun ImagePreviewHostOverlay(host: ImagePreviewHostState) {
    host.item?.let { item ->
        AttachmentPreviewOverlay(
            item = item,
            onDismiss = {
                if (host.clearOnDismiss()) {
                    host.chromeHidden = false
                    host.onDismiss()
                }
            },
            onOpened = { host.onOpened() },
            onCloseStart = { host.onCloseStart() },
            onChromeHiddenChange = { host.chromeHidden = it },
            onCloseReason = { reason -> host.requestClose(reason) },
        )
    }
}

@Composable
internal fun AttachmentPreviewOverlay(
    item: PreviewAttachment,
    onDismiss: () -> Unit,
    // ROUND 6: the image preview labels the frames of its open / close cross-fade so ChatScreen can hold
    // the page behind still, then settle it while the black is opaque. Video/file previews ignore these.
    onOpened: () -> Unit = {},
    onCloseStart: () -> Unit = {},
    // ROUND 10 ITEM 3: reports the image preview's chrome state so the host/activity can hide and
    // restore the Android status bar. Video/file previews ignore it.
    onChromeHiddenChange: (Boolean) -> Unit = {},
    // ROUND 14 (owner, 2026-12-28): the sheet reports WHY it is closing ("X" or "BACK") so the host can
    // refuse every other close. Optional so the existing tests that call this composable keep compiling.
    onCloseReason: (String) -> Unit = {},
) {
    if (item.kind == ComposerAttachmentKind.IMAGE) {
        // ROUND 8: inline in the activity window, edge to edge, no Dialog and no window animation.
        ImagePreview(item, onDismiss, onOpened, onCloseStart, onChromeHiddenChange)
    } else if (item.kind == ComposerAttachmentKind.VIDEO) {
        // ROUND 11 ITEM 4: the video sheet is now an in-window overlay too, so its footer is never
        // behind a separate Dialog window's frame. ROUND 15 ITEM 2: only the sheet itself is opaque; the
        // chat stays visible above the moving sheet (see VideoSheetPreview's root).
        VideoSheetPreview(item, onDismiss, onCloseReason, onOpened, onCloseStart)
    } else {
        // ROUND 16 ITEM C (owner, 2026-12-28): the FILE preview is a sheet that slides up to top y=132:
        // X left, file name centred on two lines, code/rendered toggle and copy at right, the markdown
        // rendered (or the code) scrolling with a bottom fade; the toggle only exists for text files.
        FileSheetPreview(item, onDismiss)
    }
}

// ---- IMAGE -----------------------------------------------------------------------------------------

@Composable
private fun ImagePreview(
    item: PreviewAttachment,
    onDismiss: () -> Unit,
    onOpened: () -> Unit,
    onCloseStart: () -> Unit,
    onChromeHiddenChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    // ROUND 6: ONE alpha for the WHOLE image preview (black, image, header, icons). It is linear so the
    // owner's 100 ms open / 130 ms close are the real visible durations, not an eased early finish.
    val fade = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var showComingSoon by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    // ROUND 10 ITEM 3: TAP TO HIDE/SHOW. The preview always opens with its chrome shown (`hidden` false).
    // One tap anywhere on the preview toggles this one state; the name/pencil/X/shadings/"Coming soon"
    // fade together with a linear 200 ms `controlsAlpha`, and MainActivity hides/shows the Android status
    // bar from the same state. The image itself is NOT in this fade and never moves.
    var hidden by remember(item.id) { mutableStateOf(false) }
    val controlsAlpha = remember(item.id) { Animatable(1f) }
    LaunchedEffect(item.id, hidden) {
        controlsAlpha.animateTo(if (hidden) 0f else 1f, tween(200, easing = LinearEasing))
    }
    val currentChromeAlpha = controlsAlpha.value
    val controlsVisible = !hidden || currentChromeAlpha > 0.001f
    val currentOnChromeHiddenChange by rememberUpdatedState(onChromeHiddenChange)
    fun toggleChrome() {
        val next = !hidden
        hidden = next
        if (next) showComingSoon = false
        currentOnChromeHiddenChange(next)
    }
    val bitmap = remember(item.id, item.bitmap, item.bytes) {
        item.bitmap ?: item.bytes?.let { bmp ->
            runCatching { BitmapFactory.decodeByteArray(bmp, 0, bmp.size)?.asImageBitmap() }.getOrNull()
        }
    }
    // ROUND 10: where the whole image fits the full window x 0..1080, y 0..2400, centred at (540, 1200).
    val fit = remember(bitmap) { bitmap?.let { fittedImage(it.width, it.height) } }
    fun close() {
        if (closing) return
        closing = true
        // ROUND 10 ITEM 3: closing while hidden (X, or the Back handler) must restore the Android status
        // bar. Report the chrome visible before the fade; MainActivity's SideEffect shows the bar. The
        // chrome does not flash back in during the 130 ms close fade.
        if (hidden) currentOnChromeHiddenChange(false)
        // The page behind must already be in its final place before this fade starts.
        onCloseStart()
        scope.launch {
            fade.animateTo(0f, tween(130, easing = LinearEasing))
            onDismiss()
        }
    }
    BackHandler { close() }
    LaunchedEffect(Unit) {
        fade.animateTo(1f, tween(100, easing = LinearEasing))
        if (!closing) onOpened()
    }
    // Read the animated alpha in composition as well as in the draw layer: the test (and the screen's
    // own state) reads it through semantics, and a state read only inside graphicsLayer would never
    // invalidate the semantics node.
    val currentAlpha = fade.value
    Box(
        Modifier
            .fillMaxSize()
            // ROUND 9 ITEM 1: THE ONE ALPHA MUST WRAP THE BLACK TOO. In Compose the modifiers apply from
            // the outside in, so the old order (.background then .graphicsLayer) painted the opaque black
            // OUTSIDE the fading layer: on open it appeared full strength on frame one; on close it stayed
            // while only the image/header faded, then vanished in one frame. The graphicsLayer now comes
            // FIRST and the black, image and header are all inside it, so they fade as one layer: 0 -> 1
            // linear over 100 ms on open, 1 -> 0 linear over 130 ms on close. The chat behind is visible
            // through the whole layer during both fades.
            .graphicsLayer { alpha = currentAlpha }
            .background(Color.Black)
            .semantics {
                this[PreviewAlphaKey] = currentAlpha
                this[PreviewFillArgbKey] = android.graphics.Color.BLACK
                this[PreviewChromeHiddenKey] = hidden
                this[PreviewChromeAlphaKey] = currentChromeAlpha
            }
            .testTag("preview_overlay")
            // ROUND 10 ITEM 3: THE ROOT HANDLES ONE TAP ANYWHERE, double-tap zoom and pinch/pan. The root
            // covers the whole window and is the topmost layer in the activity, so no tap ever reaches the
            // chat behind. Header buttons are children and consume their own clicks, so they do not toggle
            // the chrome. `hidden` is a key so the tap handler always reads the current state.
            .pointerInput(item.id, fit, hidden) {
                if (fit == null) return@pointerInput
                detectTransformGestures { _, panChange, zoomChange, _ ->
                    val next = (zoom * zoomChange).coerceIn(1f, 4f)
                    zoom = next
                    if (next <= 1f) {
                        pan = Offset.Zero
                    } else {
                        val fitCentreX = 540f
                        val fitCentreY = fit.topPx + fit.heightPx / 2f
                        val wantedX = fitCentreX + pan.x + panChange.x
                        val wantedY = fitCentreY + pan.y + panChange.y
                        val clampedX = clampedImageCentre(
                            wantedX,
                            fit.widthPx * next,
                            0f,
                            IMAGE_PREVIEW_SCREEN_WIDTH_PX,
                        )
                        val clampedY = clampedImageCentre(
                            wantedY,
                            fit.heightPx * next,
                            0f,
                            IMAGE_PREVIEW_SCREEN_HEIGHT_PX,
                        )
                        pan = Offset(clampedX - fitCentreX, clampedY - fitCentreY)
                    }
                }
            }
            .pointerInput(item.id, fit, hidden) {
                detectTapGestures(
                    onTap = { toggleChrome() },
                    onDoubleTap = {
                        if (fit != null) {
                            // Second double-tap returns to the fitted size.
                            zoom = if (zoom > 1.01f) 1f else 2f
                            pan = Offset.Zero
                        }
                    },
                )
            }
    ) {
        // ---- LAYER 2: THE IMAGE AREA IS THE FULL WINDOW x 0..1080, y 0..2400 ----------------------
        // ROUND 10 ITEM 1: the image fits the whole window and is drawn behind the status and navigation
        // bars; the header and the dark shadings are painted over it. The area is still clipped to the
        // window so a zoomed image can never paint outside the screen.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .semantics { this[PreviewZoomKey] = zoom }
                .testTag("preview_image_area")
        ) {
            if (bitmap != null && fit != null) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .offset(
                            x = previewDp(fit.leftPx),
                            y = previewDp(fit.topPx),
                        )
                        .size(previewDp(fit.widthPx), previewDp(fit.heightPx))
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        }
                        .testTag("preview_image"),
                )
            } else {
                Text(
                    item.name,
                    color = Color.White,
                    fontFamily = InterTight,
                    fontSize = IMAGE_PREVIEW_NAME_SIZE_SP.sp,
                    modifier = Modifier.align(Alignment.Center).testTag("preview_no_image"),
                )
            }
        }

        // ROUND 10 ITEM 3: the chrome layer holds BOTH shadings, the header and "Coming soon", so one
        // 200 ms alpha fades them all together. The layer is removed once fully hidden, so hidden buttons
        // are not even in the tree and cannot take a tap.
        if (controlsVisible) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = currentChromeAlpha }) {
        // ---- LAYER 2b: THE DARK SHADINGS, OVER THE IMAGE AND UNDER THE HEADER --------------------
        // ROUND 10 ITEM 2: top black 70 % from y 0 to 200, fading to 0 % at y 380; bottom 0 % at y 2120,
        // rising to black 58 % at y 2350 and holding 58 % to y 2400. The header below is painted after
        // this, so the white name, pencil and X sit above the shading.
        PreviewImageShading(
            Modifier
                .fillMaxSize()
                .testTag("preview_shading")
        )

        // ---- LAYER 3: THE HEADER, DRAWN OVER THE IMAGE (no opaque band) --------------------------
        // ROUND 10 ITEMS 1/2: the header has no solid black band of its own. It keeps the 0..260 box and
        // the owner's exact positions (name x=88 / centre y=165, pencil 50 px at 832,165, X 46 px at
        // 976,165); the dark top/bottom shadings are painted over the image and under this header.
        Box(
            Modifier
                .fillMaxWidth()
                .height(previewDp(IMAGE_PREVIEW_HEADER_BOTTOM_PX))
                .align(Alignment.TopCenter)
                .testTag("preview_header")
        ) {
            // Name: a 90 px tall box from y=120..210 centres the line at the owner's y=165. The wrapper
            // is capped at 672 px so 88 + 672 = 760 is the last possible pixel (ellipsis before the pencil).
            Box(
                Modifier
                    .offset(x = previewDp(88f), y = previewDp(120f))
                    .widthIn(max = previewDp(672f))
                    .height(previewDp(90f)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    item.name,
                    // ROUND 22 ITEM B3 (owner, 2026-12-31): weight 400 and pure white. The preview body
                    // family selects the bundled font's REAL wght 400 instance (no synthetic face).
                    color = Color.White,
                    fontFamily = PreviewBodyFont,
                    fontWeight = FontWeight(400),
                    fontSize = IMAGE_PREVIEW_NAME_SIZE_SP.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .semantics {
                            this[PreviewNameArgbKey] = Color.White.toArgb()
                            this[PreviewNameSizeSpKey] = IMAGE_PREVIEW_NAME_SIZE_SP
                            this[PreviewNameWeightKey] = FontWeight.Normal.weight
                        }
                        .testTag("preview_name"),
                )
            }
            // Pencil: exact 24 x 24 vector, 50 px box, stroke 2 (scaled), round caps/joins, outline only.
            ImageHeaderIconButton(
                tag = "preview_edit",
                glyphTag = "preview_edit_glyph",
                description = "Edit",
                centerX = 832f,
                centerY = 165f,
                glyphPx = 50f,
                // ROUND 22 ITEM B2: 2 px canvas padding keeps the whole 5 px stroke of the 50 px
                // visible pencil (no clipped antialias at the canvas edge).
                glyphPadPx = 2f,
                enabled = !hidden,
                onClick = { showComingSoon = true },
                // ROUND 23 PART 5: Lucide `pencil` vector drawable (normalised to the visible 50 px).
                iconRes = com.gratis.app.R.drawable.ic_preview_pencil,
            )
            // X: exact 24 x 24 vector, 46 px box, stroke 2 (scaled), round caps.
            ImageHeaderIconButton(
                tag = "preview_close",
                glyphTag = "preview_close_glyph",
                description = "Close",
                centerX = 976f,
                centerY = 165f,
                glyphPx = 46f,
                // ROUND 22 ITEM B2: 2 px canvas padding keeps the whole 5 px stroke of the 46 px
                // visible X (no clipped antialias at the canvas edge).
                glyphPadPx = 2f,
                enabled = !hidden,
                onClick = { close() },
                // ROUND 23 PART 5: Lucide `x` vector drawable (normalised to the visible 46 px).
                iconRes = com.gratis.app.R.drawable.ic_preview_x,
            )
        }
        if (showComingSoon) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = previewDp(280f))
                    .clip(RoundedCornerShape(50))
                    .background(PreviewChip)
                    .padding(horizontal = previewDp(30f), vertical = previewDp(16f))
                    .testTag("preview_coming_soon"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Coming soon", color = PreviewInk, fontFamily = InterTight, fontSize = 14.sp, maxLines = 1)
            }
        }
        }
        }
    }
}

/**
 * ROUND 10 ITEM 2: the two dark shadings drawn over the full-window image and under the header, in the
 * owner's screen pixels on the 1080x2400 canvas:
 *   top:    70 % black 0..200, then a linear fade to 0 % at 380, then 0 %;
 *   bottom: 0 % at 2120, a linear rise to 58 % at 2350, then 58 % to 2400.
 * Drawn with a solid rect for each constant part and a vertical gradient for each ramp, so the ramp is
 * linear in alpha; the black is the same #000000 as the preview backdrop.
 */
@Composable
private fun PreviewImageShading(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val top70 = Color.Black.copy(alpha = 0.70f)
        val clear = Color.Black.copy(alpha = 0f)
        val bottom58 = Color.Black.copy(alpha = 0.58f)
        drawRect(color = top70, topLeft = Offset(0f, 0f), size = Size(w, 200f))
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(top70, clear),
                startY = 200f,
                endY = 380f,
            ),
            topLeft = Offset(0f, 200f),
            size = Size(w, 180f),
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(clear, bottom58),
                startY = 2120f,
                endY = 2350f,
            ),
            topLeft = Offset(0f, 2120f),
            size = Size(w, 230f),
        )
        drawRect(color = bottom58, topLeft = Offset(0f, 2350f), size = Size(w, 50f))
    }
}

// ---- ROUND 11 ITEM 4: THE VIDEO SHEET -------------------------------------------------------------
//
// The owner's measurements on the 1080 x 2400 screen (px):
//   sheet top y=126; header ends y=302 (176 px tall);
//   X centre (105, 231), 45 px; title centre y=231, 1.1x the old 16 sp (17.6 sp);
//   share tray + up arrow, 50 px, centre (975, 231);
//   video area y 302..2114, contain-fit, black sides;
//   play/pause circle 175 px, centre (540, 1208) = the centre of the video area;
//   OVER the video: time pill text left x=78, centre y=1916, 1.3x the old 13 sp (16.9 sp);
//   fullscreen centre (980, 1916), 50 px; seek thumb 39 px, centre y=2048, track x 30..1041, thumb
//   starts at x=44 (ROUND 23: track 37..1043 at y 2044, 15 px tall, thumb 41 px at x=37, see 3.1/3.2);
//   footer y 2114..2400: Download button x 333..747, y 2159..2311 (NOT full width),
//   download arrow icon + "Download", 1.08x the old 16 sp (17.28 sp).
// Opens PAUSED (no autoplay); slides up and down in 200 ms; the sheet is fully opaque (no alpha scrim).
// Every glyph is our own drawing; the full-screen button keeps its four rounded corner brackets.
private const val VIDEO_SHEET_TOP_PX = 126f
private const val VIDEO_SCREEN_HEIGHT_PX = 2400f
private const val VIDEO_HEADER_BOTTOM_PX = 302f
private const val VIDEO_AREA_BOTTOM_PX = 2114f
private const val VIDEO_PAGE_TOP_RADIUS_PX = 100f
private const val VIDEO_X_CENTRE_X_PX = 105f
private const val VIDEO_X_GLYPH_PX = 45f
private const val VIDEO_TITLE_CENTRE_Y_PX = 231f
private const val VIDEO_TITLE_SIZE_SP = 17.6f
private const val VIDEO_SHARE_CENTRE_X_PX = 975f
private const val VIDEO_SHARE_GLYPH_PX = 50f
private const val VIDEO_PLAY_SIZE_PX = 175f
private const val VIDEO_PLAY_GLYPH_PX = 70f
private const val VIDEO_TIME_TEXT_LEFT_PX = 78f
private const val VIDEO_TIME_PILL_LEFT_PX = 54f
private const val VIDEO_TIME_PILL_HEIGHT_PX = 84f
private const val VIDEO_TIME_CENTRE_Y_PX = 1916f
private const val VIDEO_TIME_SIZE_SP = 16.9f
// ROUND 23 ITEM 3.4 (owner, 2026-01-02): fullscreen centre x=981 with a 108 px dark see-through disc.
private const val VIDEO_FULLSCREEN_CENTRE_X_PX = 981f
private const val VIDEO_FULLSCREEN_DISC_PX = 108f
private const val VIDEO_FULLSCREEN_CENTRE_Y_PX = 1916f
private const val VIDEO_FULLSCREEN_GLYPH_PX = 50f
// ROUND 23 ITEM 3.1 (owner, 2026-01-02): the track runs x 37..1043 at centre y 2044, 15 px tall, with
// a 2 px black-60 % outline; the played part is orange and the rest is see-through.
private const val VIDEO_SEEK_TRACK_LEFT_PX = 37f
private const val VIDEO_SEEK_TRACK_RIGHT_PX = 1043f
private const val VIDEO_SEEK_CENTRE_Y_PX = 2044f
private const val VIDEO_SEEK_TRACK_H_PX = 15f
private const val VIDEO_SEEK_OUTLINE_PX = 2f
private const val VIDEO_SEEK_THUMB_PX = 41f
private const val VIDEO_SEEK_THUMB_START_PX = 37f
// ROUND 23 ITEM 3.1: 140 px tall keeps the strip's bottom on the footer top (2044 + 70 = 2114).
private const val VIDEO_SEEK_TOUCH_HEIGHT_PX = 140f
private const val VIDEO_DOWNLOAD_LEFT_PX = 333f
private const val VIDEO_DOWNLOAD_TOP_PX = 2159f
private const val VIDEO_DOWNLOAD_WIDTH_PX = 414f
private const val VIDEO_DOWNLOAD_HEIGHT_PX = 152f
private const val VIDEO_DOWNLOAD_TEXT_SP = 17.28f
// ROUND 23 ITEM 3.5 (owner, 2026-01-02): the Download icon is 48 px with a 32 px gap to the text.
private const val VIDEO_DOWNLOAD_ICON_PX = 48f
private const val VIDEO_DOWNLOAD_ICON_GAP_PX = 32f
// ROUND 22 (owner, 2026-12-31)
private const val VIDEO_SCREEN_WIDTH_PX = 1080f
/** D1: the fixed 9:16 frame inside the video area (~30 px black margins on a 1080 px screen). */
private const val VIDEO_FRAME_ASPECT = 9f / 16f
/** D5: X (and a drag-close) slides the sheet down in ~150 ms. */
private const val VIDEO_CLOSE_MS = 150

/**
 * ROUND 11 ITEM 4: the video preview. A sheet from y=126 to y=2400 that slides up on open (200 ms) and
 * down on close (X or Back) in the activity's own window (no Dialog). ROUND 15 ITEM 2: only the sheet is
 * opaque (page #181818, video area black); the root is transparent so the chat stays visible above the
 * moving sheet. The player OPENS PAUSED: onPrepared never calls start() unless the owner already
 * tapped play.
 *
 * ROUND 22 (owner, 2026-12-31):
 *   D1  the video lives in ONE fixed 9:16 rectangle (~30 px black margins) from the first frame of the
 *       slide-up; while loading that rectangle is black with the spinner inside it (no edge-to-edge
 *       video first, no size jump).
 *   D2  a drag on the header OR the video moves the whole sheet as one layer; the video keeps playing;
 *       a short drag springs back, a long drag or a fast swipe down closes; taps still work.
 *   D3  the Download button stays at its screen place and fades out when a drag starts, fading back in
 *       on a spring-back.
 *   D4  the controls (play/pause, time, fullscreen, seek) fade out 3 s after playback starts; a tap on
 *       the video shows them again with a light dark overlay; while paused they stay visible.
 *   D5  X (and a drag-close) slides the sheet down in ~150 ms.
 */
@Composable
private fun VideoSheetPreview(
    item: PreviewAttachment,
    onDismiss: () -> Unit,
    // "X", "BACK" or "DRAG", reported to the host BEFORE the slide-down starts. The host refuses every
    // other close, so the preview can only be closed by the X, Back or a drag-close.
    onCloseReason: (String) -> Unit = {},
    // ROUND 15 ITEM 2: ChatScreen holds the chat still while the sheet slides (open: released once the
    // sheet has landed; close: held from the moment the slide-down starts) so the chat does not move
    // behind the visible slide.
    onOpened: () -> Unit = {},
    onCloseStart: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(1f) } // 1 = fully below the screen, 0 = at y=126
    // ROUND 22 ITEM D2: the live drag distance in px. A pointer-input gesture runs in a RESTRICTED
    // suspension scope, so it may not call Animatable.snapTo; it writes this plain state instead and the
    // sheet offset is slide * height + dragPx. A release hands the distance to an Animatable animation.
    var dragPx by remember(item.id) { mutableStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    // ROUND 14 (owner's test of the cause): the header, the X and the rest of the sheet are composed and
    // on screen FIRST; the video player (VideoView) is created only after the open slide has finished.
    var mountPlayer by remember(item.id) { mutableStateOf(false) }

    // ---- the player (opens paused) ----
    var prepared by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(item.durationMs ?: 0L) }
    var player by remember { mutableStateOf<VideoView?>(null) }
    // ROUND 21 ITEM 6: while the video is loading the play button is NOT drawn. `preparedNow` lets a
    // JVM test state that the player is ready (Robolectric has no decoder).
    val forcedPrepared = LocalPreviewVideoPrepared.current
    val preparedNow = forcedPrepared ?: prepared
    val loading = !preparedNow && !failed
    val videoFile = remember(item.id) {
        item.bytes?.let { bytes ->
            runCatching {
                File(context.cacheDir, "preview_${item.id}.mp4").also { it.writeBytes(bytes) }
            }.getOrNull()
        }
    }
    // ROUND 12 ITEM 1: prefer the reference (no copy, no byte array). The bytes path remains only for old
    // records and for tests that state a fixture.
    val sourceUri: Uri? = item.uri ?: videoFile?.let { Uri.fromFile(it) }
    var sourceMissing by remember(item.id) { mutableStateOf(false) }

    // ---- ROUND 22 ITEM D4: controls visibility ----
    // Shown at open (paused). While playing they fade out 3 s after playback starts; a tap on the video
    // shows them again (restarting the 3 s timer) with a light dark overlay; while paused they stay.
    var controlsShown by remember(item.id) { mutableStateOf(true) }
    var controlsEpoch by remember(item.id) { mutableStateOf(0) }
    val controlsAlpha = remember(item.id) { Animatable(1f) }
    val controlsVisible = controlsShown || controlsAlpha.value > 0.001f
    LaunchedEffect(playing) {
        if (!playing) controlsShown = true
    }
    LaunchedEffect(playing, controlsShown, controlsEpoch) {
        if (playing && controlsShown) {
            controlsAlpha.animateTo(1f, tween(150, easing = LinearEasing))
            // ROUND 22 ITEM D4: 3 s after playback starts the controls fade out. Timed on the frame
            // clock so the device and the JVM test clock count the same 3 s.
            val startNanos = withFrameNanos { it }
            while (true) {
                val nowNanos = withFrameNanos { it }
                if (nowNanos - startNanos >= 3_000_000_000L) break
            }
            controlsShown = false
        }
        if (controlsShown) {
            controlsAlpha.animateTo(1f, tween(150, easing = LinearEasing))
        } else {
            controlsAlpha.animateTo(0f, tween(180, easing = LinearEasing))
        }
    }

    // ---- ROUND 22 ITEM D3: the Download button stays at its screen place and fades ----
    val downloadAlpha = remember(item.id) { Animatable(1f) }
    // ROUND 22 DRAG FIX (CI 52949333999): true from the moment a drag owns the sheet until its
    // spring-back has finished. While dragOwned the button keeps its resting screen place (y=2159)
    // exactly as the owner asked ("stays in place"); otherwise it travels with the sheet's open /
    // close slide, so it never floats over the chat before the sheet arrives.
    var dragOwned by remember(item.id) { mutableStateOf(false) }

    DisposableEffect(item.id) {
        onDispose {
            runCatching { player?.stopPlayback() }
            if (videoFile != null) runCatching { videoFile.delete() }
        }
    }
    // ROUND 23 ITEM 3.3 (owner, 2026-01-02): the seek bar used to step every 100 ms because the
    // displayed position was only written by a 100 ms poll. Now the player position is SAMPLED every
    // 100 ms and the DISPLAYED position is interpolated on EVERY display frame from the last sample
    // plus the time elapsed since it (playback speed), re-synced at each poll and clamped to the
    // duration. A seek increments seekEpoch so the interpolation restarts from the new position.
    val positionProbe = LocalPreviewVideoPosition.current
    var seekEpoch by remember(item.id) { mutableStateOf(0) }
    fun readPlayerPosition(): Long? {
        val probe = positionProbe
        val p = if (probe != null) probe() else runCatching { player?.currentPosition?.toLong() }.getOrNull()
        return p?.takeIf { it >= 0L }
    }
    LaunchedEffect(playing, seekEpoch, item.id) {
        if (!playing) return@LaunchedEffect
        val maxMs = if (durationMs > 0) durationMs else Long.MAX_VALUE
        var baseMs = positionMs.coerceIn(0L, maxMs)
        var baseNanos = withFrameNanos { it }
        var lastPollNanos = baseNanos
        while (true) {
            val now = withFrameNanos { it }
            if (now - lastPollNanos >= 100_000_000L) {
                lastPollNanos = now
                val p = readPlayerPosition()
                if (p != null) {
                    baseMs = p.coerceIn(0L, maxMs)
                    baseNanos = now
                }
            }
            val elapsedMs = ((now - baseNanos).coerceAtLeast(0L)) / 1_000_000L
            val shown = (baseMs + elapsedMs).coerceIn(0L, maxMs)
            if (shown != positionMs) positionMs = shown
        }
    }
    fun togglePlay() {
        if (preparedNow) {
            playing = !playing
            runCatching { if (playing) player?.start() else player?.pause() }
        } else {
            // Not ready yet: the button is not drawn while loading; this branch only keeps a stated
            // test state consistent.
            playing = !playing
        }
    }
    fun seekTo(ms: Long) {
        positionMs = ms.coerceIn(0L, if (durationMs > 0) durationMs else Long.MAX_VALUE)
        runCatching { player?.seekTo(positionMs.toInt()) }
        // ROUND 23 ITEM 3.3: restart the per-frame interpolation from the sought position.
        seekEpoch++
    }

    // Download: the system "save a copy" picker (no storage permission). ROUND 12 ITEM 1: a referenced
    // video is STREAMED from its URI to the chosen file; nothing is ever held in memory.
    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val ref = item.uri
                    if (ref != null) {
                        context.contentResolver.openInputStream(ref)?.use { input -> input.copyTo(out) }
                    } else {
                        out.write(item.bytes ?: ByteArray(0))
                    }
                }
            }
        }
    }
    fun download() {
        if (item.bytes == null && item.uri == null) return
        runCatching { downloadLauncher.launch(item.name.ifBlank { "attachment" }) }
    }
    fun share() {
        val ref = item.uri
        if (ref != null) {
            runCatching {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = item.mimeType.ifBlank { "*" + "/" + "*" }
                    putExtra(Intent.EXTRA_STREAM, ref)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, "Share"))
            }
            return
        }
        val bytes = item.bytes ?: return
        runCatching {
            val ext = item.name.substringAfterLast('.', "bin").take(8).ifBlank { "bin" }
            val file = File(context.cacheDir, "share_${item.id}.$ext")
            file.writeBytes(bytes)
            val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType.ifBlank { "*" + "/" + "*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Share"))
        }
    }

    val sheetTopPx = if (fullscreen) 0f else VIDEO_SHEET_TOP_PX
    val sheetHeightPx = VIDEO_SCREEN_HEIGHT_PX - sheetTopPx

    // close(reason) is called ONLY from the X click, Back and a drag-close. The reason is handed to the
    // host BEFORE the slide (the host refuses any other close), and onCloseStart() lets ChatScreen hold
    // the chat still while the sheet slides down. ROUND 22 ITEM D5: the slide down is ~150 ms.
    fun close(reason: String, fromPx: Float = 0f) {
        if (closing) return
        closing = true
        onCloseReason(reason)
        onCloseStart()
        scope.launch {
            if (fromPx > 0f) slide.snapTo((fromPx / sheetHeightPx).coerceIn(0f, 1f))
            launch { downloadAlpha.animateTo(0f, tween(120, easing = LinearEasing)) }
            slide.animateTo(1f, tween(VIDEO_CLOSE_MS, easing = FastOutSlowInEasing))
            onDismiss()
        }
    }
    // ROUND 13 (owner, 2026-12-27): THE PREVIEW STAYS OPEN UNTIL THE OWNER CLOSES IT.
    //
    // The ONLY close paths are the X click, Back and a drag-close: Back is consumed (never forwarded,
    // never falls through to finish the activity) while the sheet is still sliding in or already
    // closing; only a settled, on-screen sheet closes on Back.
    BackHandler {
        if (!closing && slide.value <= 0.02f) close("BACK")
    }
    LaunchedEffect(Unit) {
        try {
            // ROUND 21 ITEM 4: the video sheet opens with the SAME shared all-sheets ease-out table
            // (10..100 % at 33 ms steps over 198 ms), after one warm-up frame so the slide clock never
            // starts while the first frame is still being laid out.
            withFrameNanos { }
            // ROUND 21: release-build frame timing for the video sheet's open slide (no-op in debug/tests).
            if (FrameTiming.enabled(context)) {
                launch { FrameTiming.trace("sheet_open", 1500) }
            }
            slide.animateTo(0f, sheetSlideSpec())
        } catch (ce: kotlinx.coroutines.CancellationException) {
            // ROUND 22 ITEM D2: a drag that starts during the open slide cancels the open animation;
            // the sheet is then owned by the drag, so the open effect still finishes its bookkeeping.
            if (!isActive) throw ce
        } finally {
            // A cancelled open must land the sheet at its place instead of leaving it invisible.
            if (!closing && slide.value > 0.02f) slide.snapTo(0f)
        }
        // ROUND 14 (kept in round 15): the header and X have been on screen for the whole 200 ms open
        // slide. Only now is the video player created; the chat's hold is released at the same moment.
        withFrameNanos { }
        if (!closing) {
            onOpened()
            mountPlayer = true
        }
    }

    val videoTopLocalPx = if (fullscreen) 0f else VIDEO_HEADER_BOTTOM_PX - sheetTopPx
    val videoBottomLocalPx = VIDEO_AREA_BOTTOM_PX - sheetTopPx
    val videoHeightPx = videoBottomLocalPx - videoTopLocalPx
    // ROUND 22 ITEM D1: the ONE fixed 9:16 rectangle inside the video area (contain-fit, centred):
    // 1812 px tall -> 1019.25 px wide -> 30.375 px black margins on the 1080 px screen.
    val frameWidthPx = min(VIDEO_SCREEN_WIDTH_PX, videoHeightPx * VIDEO_FRAME_ASPECT)
    val frameHeightPx = frameWidthPx / VIDEO_FRAME_ASPECT
    val timeCentreLocalPx = VIDEO_TIME_CENTRE_Y_PX - sheetTopPx
    val fullscreenCentreLocalPx = VIDEO_FULLSCREEN_CENTRE_Y_PX - sheetTopPx

    // ROUND 22 ITEM D2: the drag detector lives on this root Box, which never moves; the sheet below
    // is translated by the slide offset + dragPx, so `position.y - down.y` is always the finger's real
    // travel (the header and the video area both report it to the same detector).
    Box(
        Modifier
            .fillMaxSize()
            // ROUND 15 ITEM 2: NO BLACK BACKDROP. The root is transparent, so the chat stays visible
            // above the moving sheet during the slides; black lives only inside the sheet.
            // ROUND 22 ITEM D2: the root carries the drag (works on the header AND the video) and
            // swallows taps so nothing behind the sheet reacts.
            .pointerInput(item.id, closing, fullscreen) {
                if (closing) return@pointerInput
                val tracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // ROUND 23 PART 2 (owner, 2026-01-02): "The sheet moves only for a new finger drag
                    // that starts at the text top, or on the header." The video sheet has no text; only
                    // a new finger drag that starts ON THE HEADER moves it. A drag on the video area
                    // never moves the sheet and a fling/momentum never starts one.
                    val sheetTopNow = sheetTopPx + slide.value * sheetHeightPx + dragPx
                    val headerBottomNow = sheetTopNow + (VIDEO_HEADER_BOTTOM_PX - sheetTopPx)
                    val onHeader = !fullscreen &&
                        down.position.y >= sheetTopNow && down.position.y < headerBottomNow
                    if (!onHeader) return@awaitEachGesture
                    tracker.resetTracking()
                    tracker.addPointerInputChange(down)
                    // ROUND 23 ITEM 1.2: yield to a child that consumed the slop (e.g. a selection drag).
                    var childOwnsSlop = false
                    val slop = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                        if (change.isConsumed) childOwnsSlop = true else change.consume()
                    }
                    if (slop == null) return@awaitEachGesture
                    if (childOwnsSlop) return@awaitEachGesture
                    val startPx = slide.value * sheetHeightPx
                    val startY = down.position.y
                    tracker.addPointerInputChange(slop)
                    // D3: the Download button fades out as soon as the drag starts.
                    dragOwned = true
                    scope.launch { downloadAlpha.animateTo(0f, tween(120, easing = LinearEasing)) }
                    dragPx = (startPx + (slop.position.y - startY)).coerceIn(0f, sheetHeightPx)
                    // ROUND 22 DRAG FIX (CI 52949333999): track the UP change too, so a finger that
                    // drags and then HOLDS still before lifting is a spring-back, not a flick. The
                    // per-move positions alone made every held drag look like a fast swipe.
                    var endedWithUp = false
                    while (true) {
                        val change = awaitDragOrCancellation(slop.id) ?: break
                        tracker.addPointerInputChange(change)
                        if (!change.pressed) {
                            endedWithUp = true
                            break
                        }
                        change.consume()
                        dragPx = (startPx + (change.position.y - startY)).coerceIn(0f, sheetHeightPx)
                    }
                    val velocity = if (endedWithUp) tracker.calculateVelocity() else Velocity.Zero
                    val endPx = dragPx
                    val closeByDrag = endedWithUp &&
                        (velocity.y >= SHEET_FLICK_DOWN_VY || endPx > sheetHeightPx / 2f)
                    if (closeByDrag) {
                        dragPx = 0f
                        close("DRAG", endPx)
                    } else {
                        scope.launch {
                            dragPx = 0f
                            if (endPx > 0f) slide.snapTo((endPx / sheetHeightPx).coerceIn(0f, 1f))
                            slide.animateTo(0f, tween(SHEET_SPRING_MS, easing = FastOutSlowInEasing))
                            downloadAlpha.animateTo(1f, tween(120, easing = LinearEasing))
                            dragOwned = false
                        }
                    }
                }
            }
            .testTag("preview_overlay")
    ) {
        // The moving sheet: header + video area + controls move as ONE layer (slide offset).
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(previewDp(sheetHeightPx))
                .offset { IntOffset(0, (slide.value * sheetHeightPx + dragPx).roundToInt()) }
                .clip(
                    if (fullscreen) RoundedCornerShape(0.dp)
                    else RoundedCornerShape(
                        topStart = previewDp(VIDEO_PAGE_TOP_RADIUS_PX),
                        topEnd = previewDp(VIDEO_PAGE_TOP_RADIUS_PX),
                    )
                )
                .background(PreviewPageFill)
                .semantics { this[PreviewPlayerMountedKey] = mountPlayer }
                .testTag("preview_video_page")
        ) {
            // ---- HEADER: sheet y 0..176 (screen 126..302) -------------------------------------
            if (!fullscreen) {
                VideoSheetHeader(
                    item = item,
                    sheetTopPx = sheetTopPx,
                    onClose = { close("X") },
                    onShare = { share() },
                )
            }

            // ---- VIDEO AREA: sheet y 176..1988 (screen 302..2114), black, fixed 9:16 frame ------
            Box(
                Modifier
                    .offset(y = previewDp(videoTopLocalPx))
                    .fillMaxWidth()
                    .height(previewDp(videoHeightPx))
                    .background(Color.Black)
                    // ROUND 22 ITEM D4: a tap on the video toggles the controls (and shows the light
                    // dark overlay). The play button and the seek bar are children and take their own
                    // taps/drags first.
                    .pointerInput(item.id, playing, controlsShown) {
                        detectTapGestures {
                            if (controlsShown) {
                                if (playing) controlsShown = false
                            } else {
                                controlsShown = true
                                controlsEpoch++
                            }
                        }
                    }
                    .testTag("preview_video_area"),
                contentAlignment = Alignment.Center,
            ) {
                // ROUND 22 ITEM D1: ONE fixed 9:16 rectangle from the first frame of the slide-up. The
                // player, the spinner, the error line, the light overlay and the play button all live
                // INSIDE it, so the video is never shown edge to edge first and never jumps in size.
                Box(
                    Modifier
                        .size(previewDp(frameWidthPx), previewDp(frameHeightPx))
                        .background(Color.Black)
                        .testTag("preview_video_frame"),
                    contentAlignment = Alignment.Center,
                ) {
                    // ROUND 14 (kept in round 15): the player (VideoView) is created only once
                    // `mountPlayer` turns true, one frame after the 200 ms open slide has finished.
                    if (mountPlayer) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setOnPreparedListener { mp ->
                                        prepared = true
                                        failed = false
                                        if (mp.duration > 0) durationMs = mp.duration.toLong()
                                        runCatching { this@apply.seekTo(0) }
                                        // ROUND 11 ITEM 4: OPEN PAUSED - do NOT start here. Only if
                                        // the owner already tapped play while preparing do we start.
                                        if (playing) runCatching { start() }
                                    }
                                    setOnCompletionListener {
                                        playing = false
                                        positionMs = if (durationMs > 0) durationMs else positionMs
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        failed = true
                                        prepared = true
                                        playing = false
                                        // A player error NEVER closes the preview: the sheet stays open
                                        // with its header and says "Can't play this video" (or "Video no
                                        // longer available" when the source is gone).
                                        true
                                    }
                                }
                            },
                            update = { vv ->
                                player = vv
                                // ROUND 12 ITEM 1: read the video FROM ITS REFERENCE (no copy).
                                val target = sourceUri
                                val key = target?.toString()
                                if (key != null && vv.tag != key) {
                                    vv.tag = key
                                    val readable = runCatching {
                                        val ref = target ?: return@runCatching false
                                        if (ref.scheme == "file") {
                                            File(ref.path ?: "").isFile
                                        } else {
                                            context.contentResolver.openAssetFileDescriptor(ref, "r")
                                                ?.use { true } ?: false
                                        }
                                    }.getOrDefault(false)
                                    if (!readable) {
                                        sourceMissing = true
                                        failed = true
                                        prepared = false
                                        playing = false
                                    } else {
                                        // ROUND 14 (kept): a setVideoURI that THROWS (e.g.
                                        // SecurityException) is reported, never left as a spinner.
                                        runCatching { vv.setVideoURI(target) }.onFailure { _ ->
                                            failed = true
                                            prepared = true
                                            playing = false
                                        }
                                    }
                                }
                            },
                        )
                    }
                    // ROUND 22 ITEM D1: while loading the fixed rectangle is BLACK with the spinner
                    // inside it (no edge-to-edge video first, no thumbnail jump).
                    if (loading) {
                        PreviewRingSpinner(Modifier.size(previewDp(96f)).testTag("preview_spinner"))
                    } else if (failed) {
                        // ROUND 13: a video that cannot load NEVER closes the preview.
                        Text(
                            if (sourceMissing) "Video no longer available" else "Can't play this video",
                            color = PreviewInk,
                            fontFamily = InterTight,
                            fontSize = 14.sp,
                            modifier = Modifier.testTag("preview_video_error"),
                        )
                    }
                    // ROUND 22 ITEM D4: the light dark overlay behind the shown controls while playing.
                    if (playing && controlsVisible) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = controlsAlpha.value }
                                .background(Color.Black.copy(alpha = 0.30f))
                                .testTag("preview_video_controls_scrim"),
                        )
                    }
                    // The centre play/pause circle: 175 px, centred on the video area (540, 1208 on the
                    // owner's screen in the open sheet). Paused at open. ROUND 21 ITEM 6: it exists only
                    // once the player is prepared. ROUND 22 ITEM D4: it is part of the controls, so it
                    // fades with them and is absent while hidden.
                    if (preparedNow && !failed && controlsVisible) Box(
                        modifier = Modifier
                            .size(previewDp(VIDEO_PLAY_SIZE_PX))
                            .graphicsLayer { alpha = controlsAlpha.value }
                            .clip(CircleShape)
                            .background(Color(0xB3000000))
                            .pointerInput(playing) { detectTapGestures { togglePlay() } }
                            .semantics { this[PreviewPlayingKey] = playing }
                            .testTag("preview_play"),
                        contentAlignment = Alignment.Center,
                    ) {
                        // ROUND 23 PART 5: Lucide `play` / `pause` vector drawables (filled), visible
                        // 70 px, normalised to the viewport.
                        Icon(
                            painter = painterResource(
                                if (playing) com.gratis.app.R.drawable.ic_preview_pause
                                else com.gratis.app.R.drawable.ic_preview_play
                            ),
                            contentDescription = null,
                            tint = PreviewInk,
                            modifier = Modifier.size(previewDp(VIDEO_PLAY_GLYPH_PX)),
                        )
                    }
                }
            }

            // ---- ROUND 22 ITEM D4: the rest of the controls (time, fullscreen, seek) fade together ----
            if (controlsVisible) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = controlsAlpha.value }) {
                    // ---- TIME PILL: text left x=78, centre y=1916 (OVER the video) ----------------
                    Box(
                        Modifier
                            .offset(
                                x = previewDp(VIDEO_TIME_PILL_LEFT_PX),
                                y = previewDp(timeCentreLocalPx - VIDEO_TIME_PILL_HEIGHT_PX / 2f),
                            )
                            .height(previewDp(VIDEO_TIME_PILL_HEIGHT_PX))
                            .clip(RoundedCornerShape(50))
                            .background(PreviewChip)
                            .padding(horizontal = previewDp(24f))
                            .testTag("preview_time"),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            "${formatClock(positionMs)} / ${formatTotal(durationMs, item.durationLabel)}",
                            color = PreviewInk,
                            fontFamily = InterTight,
                            fontWeight = FontWeight.Medium,
                            fontSize = VIDEO_TIME_SIZE_SP.sp,
                            maxLines = 1,
                            modifier = Modifier
                                .semantics { this[PreviewTextSizeSpKey] = VIDEO_TIME_SIZE_SP }
                                .testTag("preview_time_text"),
                        )
                    }

                    // ---- FULL SCREEN: centre (980, 1916), 50 px (OVER the video) ------------------
                    ImageHeaderIconButton(
                        tag = "preview_fullscreen",
                        glyphTag = "video_fullscreen_glyph",
                        description = if (fullscreen) "Exit full screen" else "Full screen",
                        centerX = VIDEO_FULLSCREEN_CENTRE_X_PX,
                        centerY = fullscreenCentreLocalPx,
                        glyphPx = VIDEO_FULLSCREEN_GLYPH_PX,
                        // ROUND 23 ITEM 3.4: the 108 px dark see-through circle behind the glyph.
                        discPx = VIDEO_FULLSCREEN_DISC_PX,
                        discColor = Color(0x80000000),
                        onClick = { fullscreen = !fullscreen },
                        // ROUND 23 PART 5: Lucide `maximize-2` (four rounded corners) vector drawable.
                        iconRes = com.gratis.app.R.drawable.ic_preview_fullscreen,
                    )

                    // ---- SEEK: track x 30..1041, centre y=2048; thumb 39 px, starts at x=44 --------
                    VideoSheetSeek(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        sheetTopPx = sheetTopPx,
                        onSeek = { seekTo(it) },
                    )
                }
            }
        }

        // ---- FOOTER Download: x 333..747, y 2159..2311 (NOT full width) ------------------------
        // ROUND 22 ITEM D3: the button stays at its screen place during a DRAG (it does not move with
        // the dragged sheet) and fades out when a drag starts; it fades back in when the sheet springs
        // back. ROUND 22 DRAG FIX (CI 52949333999): during the OPEN and CLOSE slide it travels with
        // the sheet (offset by the slide only, never by the drag) — otherwise it floated at its final
        // screen place over the chat before the sheet had arrived and the moving sheet was no longer
        // solid #181818 at (540, sheetTop + 50).
        val hasBytes = item.bytes != null || item.uri != null
        Box(
            Modifier
                .fillMaxSize()
                .offset {
                    // Travel with the open/close slide; stay put while a drag (or its spring-back) owns
                    // the sheet, so the button never jumps when the finger lifts.
                    IntOffset(0, (if (dragOwned) 0f else slide.value * sheetHeightPx).roundToInt())
                }
        ) {
            Box(
                Modifier
                    .offset(
                        x = previewDp(VIDEO_DOWNLOAD_LEFT_PX),
                        y = previewDp(VIDEO_DOWNLOAD_TOP_PX),
                    )
                    .size(
                        width = previewDp(VIDEO_DOWNLOAD_WIDTH_PX),
                        height = previewDp(VIDEO_DOWNLOAD_HEIGHT_PX),
                    )
                    .graphicsLayer { alpha = downloadAlpha.value }
                    .clip(RoundedCornerShape(50))
                    .background(if (hasBytes) Color(0xFF2A2A2A) else Color(0xFF222222))
                    .pointerInput(item.bytes, item.uri) {
                        if (hasBytes) {
                            detectTapGestures {
                                if (downloadAlpha.value > 0.5f) download()
                            }
                        }
                    }
                    .testTag("preview_download"),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // ROUND 23 PART 5: the Download icon is the Lucide-style arrow-down-to-line vector
                    // drawable (ink normalised: a 48 px box shows the 48 px icon), 5 px round stroke.
                    Icon(
                        painter = painterResource(com.gratis.app.R.drawable.ic_download_48),
                        contentDescription = null,
                        tint = if (hasBytes) PreviewInk else PreviewMuted,
                        modifier = Modifier
                            .size(previewDp(VIDEO_DOWNLOAD_ICON_PX))
                            .testTag("preview_download_icon"),
                    )
                    Spacer(Modifier.width(previewDp(VIDEO_DOWNLOAD_ICON_GAP_PX)))
                    Text(
                        "Download",
                        color = if (hasBytes) PreviewInk else PreviewMuted,
                        fontFamily = InterTight,
                        fontWeight = FontWeight.Normal,
                        fontSize = VIDEO_DOWNLOAD_TEXT_SP.sp,
                        maxLines = 1,
                        modifier = Modifier
                            .semantics { this[PreviewTextSizeSpKey] = VIDEO_DOWNLOAD_TEXT_SP }
                            .testTag("preview_download_text"),
                    )
                }
            }
        }
    }
}

/**
 * ROUND 11 ITEM 4: the video sheet's header (sheet y 0..176; screen 126..302). X 45 px at (105,231),
 * title 17.6 sp centred at y=231, share 50 px at (975,231). All positions are relative to the sheet's
 * top-left, so y values are screen y minus the sheet's top (126 when not fullscreen).
 */
@Composable
private fun VideoSheetHeader(
    item: PreviewAttachment,
    sheetTopPx: Float,
    onClose: () -> Unit,
    onShare: () -> Unit,
) {
    val centreY = VIDEO_TITLE_CENTRE_Y_PX - sheetTopPx
    Box(
        Modifier
            .fillMaxWidth()
            .height(previewDp(VIDEO_HEADER_BOTTOM_PX - sheetTopPx))
            .testTag("preview_video_header")
    ) {
        // Title centred at x=540, its line centred at screen y=231.
        Box(
            Modifier
                .offset(x = previewDp(180f), y = previewDp(centreY - 45f))
                .width(previewDp(720f))
                .height(previewDp(90f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                item.name,
                color = PreviewInk,
                fontFamily = InterTight,
                fontWeight = FontWeight.Medium,
                fontSize = VIDEO_TITLE_SIZE_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .semantics { this[PreviewTextSizeSpKey] = VIDEO_TITLE_SIZE_SP }
                    .testTag("preview_name"),
            )
        }
        ImageHeaderIconButton(
            tag = "preview_close",
            glyphTag = "preview_close_glyph",
            description = "Close",
            centerX = VIDEO_X_CENTRE_X_PX,
            centerY = centreY,
            glyphPx = VIDEO_X_GLYPH_PX,
            onClick = onClose,
            // ROUND 23 PART 5: Lucide `x` vector drawable.
            iconRes = com.gratis.app.R.drawable.ic_preview_x,
        )
        ImageHeaderIconButton(
            tag = "preview_share",
            glyphTag = "preview_share_glyph",
            description = "Share",
            centerX = VIDEO_SHARE_CENTRE_X_PX,
            centerY = centreY,
            glyphPx = VIDEO_SHARE_GLYPH_PX,
            onClick = onShare,
            // ROUND 23 PART 5: Lucide `upload` (tray + up arrow) vector drawable.
            iconRes = com.gratis.app.R.drawable.ic_preview_share,
        )
    }
}

/**
 * ROUND 11 ITEM 4: the seek bar drawn OVER the video. ROUND 23 ITEM 3.1/3.2 (owner, 2026-01-02):
 * the track runs x 37..1043 at centre y 2044, 15 px tall, 2 px black-60 % outline, played part
 * orange and the rest see-through; the thumb is a 41 px orange circle with a 2 px dark outline, its
 * LEFT edge at the track's left end (37) at 0 % and its RIGHT edge at the track's right end (1043)
 * at 100 %.
 * Tap or drag anywhere in the 140 px tall touch strip (its bottom is the footer top, y=2114).
 */
@Composable
private fun VideoSheetSeek(
    positionMs: Long,
    durationMs: Long,
    sheetTopPx: Float,
    onSeek: (Long) -> Unit,
) {
    val total = if (durationMs > 0) durationMs else 1L
    val fraction = (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val trackSpan = VIDEO_SEEK_TRACK_RIGHT_PX - VIDEO_SEEK_TRACK_LEFT_PX
    // ROUND 11 ITEM 4: "thumb starts at x=44" is the thumb's LEFT edge at 0 % (the track starts at 30,
    // so the thumb begins 14 px inside it). Symmetric at the far end: the thumb's RIGHT edge is 14 px
    // inside the track's right end (1041 - 14 = 1027), so its left edge is 988 and its 39 px centre
    // travels 63.5 .. 1007.5.
    val thumbLeftStart = VIDEO_SEEK_THUMB_START_PX
    val thumbLeftEnd = VIDEO_SEEK_TRACK_RIGHT_PX -
        (VIDEO_SEEK_THUMB_START_PX - VIDEO_SEEK_TRACK_LEFT_PX) - VIDEO_SEEK_THUMB_PX
    val thumbLeft = thumbLeftStart + fraction * (thumbLeftEnd - thumbLeftStart)
    val thumbCentre = thumbLeft + VIDEO_SEEK_THUMB_PX / 2f
    val centreLocal = VIDEO_SEEK_CENTRE_Y_PX - sheetTopPx
    val touchTopLocal = centreLocal - VIDEO_SEEK_TOUCH_HEIGHT_PX / 2f
    fun toMs(x: Float): Long {
        val f = ((x - VIDEO_SEEK_TRACK_LEFT_PX) / trackSpan).coerceIn(0f, 1f)
        return (f * total).toLong()
    }
    Box(
        Modifier
            .offset(y = previewDp(touchTopLocal))
            .fillMaxWidth()
            .height(previewDp(VIDEO_SEEK_TOUCH_HEIGHT_PX))
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { offset -> onSeek(toMs(offset.x)) },
                    onDrag = { change, _ ->
                        change.consume()
                        onSeek(toMs(change.position.x))
                    },
                )
            }
            .pointerInput(durationMs) {
                detectTapGestures { offset -> onSeek(toMs(offset.x)) }
            }
            .semantics { this[PreviewPositionMsKey] = positionMs }
            .testTag("preview_seek")
    ) {
        Canvas(
            Modifier
                .offset(
                    x = previewDp(VIDEO_SEEK_TRACK_LEFT_PX),
                    y = previewDp(centreLocal - touchTopLocal - VIDEO_SEEK_TRACK_H_PX / 2f),
                )
                .width(previewDp(trackSpan))
                .height(previewDp(VIDEO_SEEK_TRACK_H_PX))
                .testTag("preview_seek_track")
        ) {
            val h = size.height
            val outline = VIDEO_SEEK_OUTLINE_PX
            // The played part: orange, inside the outline, from the track's left end to the thumb centre.
            // The rest of the track is see-through (no fill at all).
            val playedPx = (thumbCentre - VIDEO_SEEK_TRACK_LEFT_PX).coerceIn(0f, size.width)
            if (playedPx > outline) {
                drawRoundRect(
                    color = PreviewOrange,
                    topLeft = Offset(outline, outline),
                    size = Size((playedPx - outline).coerceAtLeast(0f), h - 2f * outline),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius((h - 2f * outline) / 2f),
                )
            }
            // The 2 px dark (black 60 %) outline around the WHOLE rounded track.
            drawRoundRect(
                color = PreviewSeekOutline,
                topLeft = Offset(outline / 2f, outline / 2f),
                size = Size(size.width - outline, h - outline),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius((h - outline) / 2f),
                style = Stroke(width = outline),
            )
        }
        Box(
            Modifier
                .offset(
                    x = previewDp(thumbLeft),
                    y = previewDp(centreLocal - touchTopLocal - VIDEO_SEEK_THUMB_PX / 2f),
                )
                .size(previewDp(VIDEO_SEEK_THUMB_PX))
                .clip(CircleShape)
                .background(PreviewOrange)
                // ROUND 23 ITEM 3.2: 41 px orange circle with a 2 px dark outline around it.
                .border(previewDp(VIDEO_SEEK_OUTLINE_PX), PreviewSeekOutline, CircleShape)
                .testTag("preview_seek_thumb")
        )
    }
}

/**
 * ROUND 11 ITEM 4: the share glyph - an open tray with an up arrow, visible 50 x 50 px (5 px stroke,
 * round caps/joins), drawn by us. The centre lines sit 2.5 px in from the 50 px box edge so the visible
 * ink touches all four edges.
 */
private fun DrawScope.drawShareVector(tint: Color, glyphPx: Float) {
    val s = glyphPx / 50f
    val stroke = 5f * s
    val tray = Path().apply {
        moveTo(2.5f * s, 30f * s)
        lineTo(2.5f * s, 44f * s)
        quadraticBezierTo(2.5f * s, 47.5f * s, 6f * s, 47.5f * s)
        lineTo(44f * s, 47.5f * s)
        quadraticBezierTo(47.5f * s, 47.5f * s, 47.5f * s, 44f * s)
        lineTo(47.5f * s, 30f * s)
    }
    drawPath(tray, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawLine(tint, Offset(25f * s, 40f * s), Offset(25f * s, 2.5f * s), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(12.5f * s, 15f * s), Offset(25f * s, 2.5f * s), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(37.5f * s, 15f * s), Offset(25f * s, 2.5f * s), strokeWidth = stroke, cap = StrokeCap.Round)
}

/** ROUND 11 ITEM 4: the full-screen glyph - four rounded corner brackets, visible 50 x 50 px. */
private fun DrawScope.drawFullscreenVector(tint: Color, glyphPx: Float) {
    val s = glyphPx / 50f
    val stroke = 5f * s
    val a = 2.5f * s
    val b = 47.5f * s
    val arm = 14f * s
    drawLine(tint, Offset(a, a), Offset(a + arm, a), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(a, a), Offset(a, a + arm), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(b, a), Offset(b - arm, a), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(b, a), Offset(b, a + arm), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(a, b), Offset(a + arm, b), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(a, b), Offset(a, b - arm), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(b, b), Offset(b - arm, b), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(b, b), Offset(b, b - arm), strokeWidth = stroke, cap = StrokeCap.Round)
}

/**
 * ROUND 11 ITEM 4: the Download glyph. ROUND 23 ITEM 3.5 (owner, 2026-01-02): an arrow DOWN with a
 * FLAT LINE under it (not a tray), visible 48 x 48 px, 5 px stroke with round caps. The ink fills
 * the 48 px box edge to edge: the cap half-stroke sits at 0 and 48.
 */
private fun DrawScope.drawDownloadVector(tint: Color, glyphPx: Float) {
    val s = glyphPx / 48f
    val stroke = 5f * s
    // The arrow: stem + two head strokes meeting at the tip.
    drawLine(tint, Offset(24f * s, 2.5f * s), Offset(24f * s, 31.5f * s), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(12.5f * s, 21f * s), Offset(24f * s, 31.5f * s), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(tint, Offset(35.5f * s, 21f * s), Offset(24f * s, 31.5f * s), strokeWidth = stroke, cap = StrokeCap.Round)
    // ONE flat horizontal line under the arrow (no tray walls).
    drawLine(tint, Offset(2.5f * s, 45.5f * s), Offset(45.5f * s, 45.5f * s), strokeWidth = stroke, cap = StrokeCap.Round)
}

// ---- ROUND 16 ITEM C: THE FILE PREVIEW SHEET ------------------------------------------------------

/** ROUND 16 ITEM C: the file preview sheet's top (owner px). */
private const val FILE_SHEET_TOP_PX = 132f
private const val FILE_SHEET_H_PX = 2400f - FILE_SHEET_TOP_PX
// ROUND 21 ITEM 5 (owner, 2026-12-30): the header must fit 2 FULL title lines and the body starts
// below it. The title is 17.82 sp with lineHeight 20 sp = 55 px per line -> 2 lines need 110 px; the old
// 100 px title box (and 190 px header) clipped the second line in half. Title box is now 116 px (its
// centre stays at sheet y=128, screen 260) and the header is 210 px so the body starts 24 px below the
// title box (screen y=342).
private const val FILE_HEADER_H_PX = 210f
// ROUND 18 ITEM 3 (owner, 2026-12-28): the header row's centre is (105, 235) on the screen = 103 below
// the sheet top (132). The X, the </> code icon (centre 843) and the copy icon (centre 980) all sit on
// that one centre line; the file name is centred between the X and the code icon.
private const val FILE_HEADER_CENTRE_PX = 103f
private const val FILE_X_INK_PX = 45f
// ROUND 22 ITEM A2 (owner, 2026-12-31): the two-line title block is centred horizontally on x=474
// (was 490): the box is 164..784, 620 px wide.
private const val FILE_TITLE_LEFT_PX = 164f
private const val FILE_TITLE_RIGHT_PX = 784f
// ROUND 22 ITEM A2: 24 sp line height = 66 px per line (was 20 sp = 55 px). Two lines are 132 px tall
// and the block is vertically centred on the X icon's centre line (FILE_HEADER_CENTRE_PX), so its top
// is 103 - 66 = 37 below the sheet top (was 70): the first line sits ~28 px higher than before.
private const val FILE_TITLE_LINE_HEIGHT_SP = 24f
private const val FILE_TITLE_BLOCK_H_PX = 132f
private const val FILE_TITLE_BLOCK_TOP_PX = FILE_HEADER_CENTRE_PX - FILE_TITLE_BLOCK_H_PX / 2f
private const val FILE_CODE_CENTRE_X_PX = 843f
// ROUND 23 ITEM 1.5 (owner, 2026-01-02): the </> icon is 52 wide x 48 tall (was 53 x 38, "about 36").
private const val FILE_CODE_INK_W_PX = 52f
private const val FILE_CODE_INK_H_PX = 48f
private const val FILE_COPY_CENTRE_X_PX = 980f
// ROUND 22 ITEM A3 (owner, 2026-12-31): the copy icon is centred at (980, 236) = sheet y 104, 1 px
// below the other header icons' centre line (235).
private const val FILE_COPY_CENTRE_Y_PX = FILE_HEADER_CENTRE_PX + 1f
private const val FILE_COPY_INK_PX = 48f
// ROUND 23 ITEM 1.3: the GREEN check grows in the same 48 px box as the copy icon.
private const val FILE_CHECK_INK_PX = 44f
// ROUND 22 ITEM A3: two rounded squares, each 33 px visible, offset 14 px diagonally, 5 px stroke.
// The FRONT square is the UPPER-LEFT one (complete); the BACK square is the LOWER-RIGHT one and is
// hidden where the front covers it. Union = 33 + 14 = 47 px inside the 48 px canvas.
private const val FILE_COPY_SQUARE_PX = 33f
private const val FILE_COPY_OFFSET_PX = 14f
private const val FILE_COPY_STROKE_PX = 5f
private const val FILE_COPY_RADIUS_PX = 7f
private const val FILE_ICON_TOUCH_PX = 100f
private const val FILE_FADE_H_PX = 140f
// ROUND 18 ITEM 3 (owner, 2026-12-28): side padding 46 px (replaces round 17's 67 px).
private const val FILE_TEXT_PAD_PX = 46f

/**
 * ROUND 16 ITEM C (owner, 2026-12-28): the file preview.
 *   sheet: slides up to top y=132 from the shared GratisSheetHost (Dialog, dim, 132 ms open curve);
 *   header: X left (45 px ink at 105, 236), file name centred on two lines, "Code | Rendered" toggle and
 *           a copy button at the right — the toggle and the copy exist only for a TEXT file;
 *   body:   the text rendered as markdown (Rendered) or as monospace code (Code), scrolling with a
 *           bottom fade; a binary file shows its name, type and size; Download in the footer.
 */
@Composable
private fun FileSheetPreview(item: PreviewAttachment, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val text: String? = remember(item.id, item.textContent, item.mimeType, item.typeLabel, item.bytes) {
        item.textContent ?: run {
            val isText = item.mimeType.startsWith("text/") ||
                item.typeLabel.uppercase() in FILE_TEXT_TYPES
            if (!isText) null else item.bytes?.let { bytes ->
                runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
            }
        }
    }
    val isText = text != null
    // ROUND 21 ITEM 4: parse the markdown before the sheet is composed / its slide starts.
    val previewBlocks = remember(item.id, text) { parseMarkdownBlocks(text ?: "") }
    var rendered by remember(item.id) { mutableStateOf(true) }
    // ROUND 23 PART 2: the two scroll states live here so GratisSheetHost can ask whether the text
    // is at its top at touch-down (the sheet may move only for a new drag that starts at the top).
    val mdScroll = rememberScrollState()
    val codeScroll = rememberScrollState()
    // ROUND 23 ITEM 1.3: the copy button's grey circle press + green check state. `copied` drives the
    // 180 ms copy-to-check progress and is reset after 2 s, when the copy icon comes back.
    var copied by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }
    val copyProgress by animateFloatAsState(
        targetValue = if (copied) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "copy to check",
    )
    val copyInteraction = remember { MutableInteractionSource() }
    val copyPressed by copyInteraction.collectIsPressedAsState()
    val copyPressAlpha by animateFloatAsState(
        targetValue = if (copyPressed) 1f else 0f,
        animationSpec = tween(durationMillis = 90, easing = LinearEasing),
        label = "copy press circle",
    )
    // ROUND 23 ITEM 1.4: the code toggle shares the same grey circle press as the copy button.
    val codeInteraction = remember { MutableInteractionSource() }
    val codePressed by codeInteraction.collectIsPressedAsState()
    val codePressAlpha by animateFloatAsState(
        targetValue = if (codePressed) 1f else 0f,
        animationSpec = tween(durationMillis = 90, easing = LinearEasing),
        label = "code press circle",
    )
    GratisSheetHost(
        sheetTag = "preview_file_page",
        scrimTag = "preview_file_scrim",
        sheetHeightPx = FILE_SHEET_H_PX,
        restTopPx = FILE_SHEET_TOP_PX,
        targetTopPx = FILE_SHEET_TOP_PX,
        snapRestTopPx = FILE_SHEET_TOP_PX,
        snapFullTopPx = FILE_SHEET_TOP_PX,
        // ROUND 18 ITEM 1: the file preview is draggable like every other sheet (drag down at the top of
        // the markdown moves the whole sheet 1:1; X/Back close with the owner's curve).
        // ROUND 23 PART 2 (owner, 2026-01-02): a new finger drag moves the sheet ONLY from the header
        // or from the text at its top; scrolled text, momentum and flicks on the text never move it.
        dragEnabled = true,
        restrictDragToHeaderOrTop = true,
        dragHeaderPx = FILE_HEADER_H_PX,
        contentAtTop = { if (rendered) mdScroll.value == 0 else codeScroll.value == 0 },
        pageKey = item.id,
        onBack = { false },
        onDismiss = onDismiss,
        // ROUND 17 ITEM 3: in the activity window (not a Dialog) so the sheet covers to the bottom of
        // the screen and the chat's bottom bar can never show under it.
        inWindow = true,
        // ROUND 22 ITEM A1: ONE rigid layer. The sheet is the fixed FILE_SHEET_H_PX tall box translated
        // by ONE layout offset (no heightFollowsTop, no layoutAtFullHeight wrapper): the grey page, the
        // header and the markdown are the same pixels on every frame of the drag and the spring back.
    ) { controller ->
        Box(Modifier.fillMaxSize()) {
            // ---- header: X left, name centred on 2 lines, toggle + copy at right ----
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(sheetDp(FILE_HEADER_H_PX))
                    .testTag("preview_file_header")
            ) {
                // X, visible ink 45 px, centre (105, 236) = 104 below the sheet top.
                Box(
                    Modifier
                        .offset(x = sheetDp(105f - 65f), y = sheetDp(FILE_HEADER_CENTRE_PX - 65f))
                        .size(sheetDp(130f))
                        .clip(CircleShape)
                        .gratisTap(onClick = { controller.close() })
                        .semantics { contentDescription = "Close" }
                        .testTag("preview_close"),
                    contentAlignment = Alignment.Center,
                ) {
                    // ROUND 23 PART 5: the file preview's X is the Lucide `x` vector drawable
                    // (ic_preview_x, normalised: a 45 px box shows the 45 px icon), same centre (105, 236).
                    Icon(
                        painter = painterResource(com.gratis.app.R.drawable.ic_preview_x),
                        contentDescription = null,
                        tint = PreviewInk,
                        modifier = Modifier
                            .size(sheetDp(FILE_X_INK_PX))
                            .testTag("preview_close_glyph"),
                    )
                }
                // File name centred in the space between the X and the right controls, on two lines.
                // ROUND 22 ITEM A2 (owner, 2026-12-31): the two-line block is vertically centred on the
                // X icon (screen y=235, sheet y=103) and its line height is 24 sp (66 px), so the first
                // line is ~28 px higher than before (ink top ~186) and the block is 132 px tall.
                Box(
                    Modifier
                        .offset(x = sheetDp(FILE_TITLE_LEFT_PX), y = sheetDp(FILE_TITLE_BLOCK_TOP_PX))
                        .width(sheetDp(FILE_TITLE_RIGHT_PX - FILE_TITLE_LEFT_PX))
                        .height(sheetDp(FILE_TITLE_BLOCK_H_PX)),
                    contentAlignment = Alignment.Center,
                ) {
                    // ROUND 18 ITEM 3: the FULL file name WITH its extension, centred, on two lines,
                    // and NO "..." (clipped at the box edge instead of ellipsized).
                    Text(
                        item.name,
                        // ROUND 20 (owner, 2026-12-30): header file name 17.82 sp / weight 400.
                        // Copy bodyLarge so the tracking is explicit (the sheet is drawn in the activity
                        // window, where the app inherits the Scaffold's tracking). At 0.40 sp the probe
                        // "Gratis-handoff-context-s" renders 551.7 px (ink 546.3) - within 6 px of 548.
                        // ROUND 22 ITEM A2: weight 400 and line height 24 sp (66 px per line).
                        // ROUND 23 ITEM 1.1 (owner, 2026-01-02): the header name is part of the x0.90
                        // type scale (17.82 -> 16.038 sp, tracking 0.40 -> 0.36 sp) and the one preview
                        // ink #ECECEC; weight stays 400 and the line height stays 24 sp (66 px).
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = PreviewTextInk,
                            fontFamily = PreviewBodyFont,
                            fontWeight = FontWeight(400),
                            fontSize = PREVIEW_HEADER_SIZE_SP.sp,
                            lineHeight = FILE_TITLE_LINE_HEIGHT_SP.sp,
                            letterSpacing = PREVIEW_HEADER_LETTER_SPACING_SP.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("preview_name"),
                    )
                }
                if (isText) {
                    // ROUND 18 ITEM 3: the "Code Render" pill is replaced by ONE icon, centre (843, 235);
                    // it toggles Rendered <-> Code (PreviewCodeModeKey publishes the state for the tests).
                    // ROUND 23 ITEM 1.4 (owner, 2026-01-02): in the CODE view its icon becomes a "tT"
                    // (text) icon — never the blue </> — and it shares the copy button's grey circle press.
                    Box(
                        Modifier
                            .offset(
                                x = sheetDp(FILE_CODE_CENTRE_X_PX - FILE_ICON_TOUCH_PX / 2f),
                                y = sheetDp(FILE_HEADER_CENTRE_PX - FILE_ICON_TOUCH_PX / 2f),
                            )
                            .size(sheetDp(FILE_ICON_TOUCH_PX))
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = codeInteraction,
                                indication = null,
                            ) { rendered = !rendered }
                            .semantics {
                                contentDescription = if (rendered) "Code" else "Text"
                                this[PreviewCodeModeKey] = !rendered
                                this[PreviewCodeTextGlyphKey] = !rendered
                                this[PreviewCopyPressKey] = codePressAlpha
                            }
                            .testTag("preview_code_toggle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(PreviewPressCircle.copy(alpha = codePressAlpha), CircleShape)
                                .testTag("preview_code_press")
                        )
                        androidx.compose.foundation.Canvas(
                            Modifier
                                .size(width = sheetDp(FILE_CODE_INK_W_PX), height = sheetDp(FILE_CODE_INK_H_PX))
                                .testTag("preview_code_glyph")
                        ) {
                            val w = size.width
                            val h = size.height
                            val stroke = h * 0.115f
                            val pen = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            val ink = PreviewInk
                            if (rendered) {
                                // Rendered view: our </> glyph in the box: "<", "/", ">", round caps.
                                val pad = stroke / 2f
                                val p1 = Path().apply {
                                    moveTo(w * 0.26f, h * 0.12f)
                                    lineTo(pad + w * 0.02f, h * 0.5f)
                                    lineTo(w * 0.26f, h * 0.88f)
                                }
                                drawPath(p1, ink, style = pen)
                                drawLine(ink, Offset(w * 0.56f, h * 0.06f), Offset(w * 0.44f, h * 0.94f), strokeWidth = stroke, cap = StrokeCap.Round)
                                val p2 = Path().apply {
                                    moveTo(w * 0.74f, h * 0.12f)
                                    lineTo(w - pad - w * 0.02f, h * 0.5f)
                                    lineTo(w * 0.74f, h * 0.88f)
                                }
                                drawPath(p2, ink, style = pen)
                            } else {
                                // Code view: the "tT" text icon (big T + small t), same header ink.
                                // Big T: top bar and centred stem.
                                drawLine(ink, Offset(w * 0.30f, h * 0.16f), Offset(w * 0.62f, h * 0.16f), strokeWidth = stroke, cap = StrokeCap.Round)
                                drawLine(ink, Offset(w * 0.46f, h * 0.16f), Offset(w * 0.46f, h * 0.86f), strokeWidth = stroke, cap = StrokeCap.Round)
                                // Small t: curved stem with a right foot, and a crossbar.
                                val tStem = Path().apply {
                                    moveTo(w * 0.80f, h * 0.28f)
                                    lineTo(w * 0.80f, h * 0.66f)
                                    quadraticBezierTo(w * 0.80f, h * 0.80f, w * 0.93f, h * 0.80f)
                                }
                                drawPath(tStem, ink, style = pen)
                                drawLine(ink, Offset(w * 0.70f, h * 0.42f), Offset(w * 0.90f, h * 0.42f), strokeWidth = stroke, cap = StrokeCap.Round)
                            }
                        }
                    }
                    // Copy: ROUND 23 ITEM 1.3 (owner, 2026-01-02). The SAME copy glyph shape as round 22
                    // (two rounded squares, 33 px visible, 14 px offset, 5 px stroke, front upper-left at
                    // (980, 236)), now a real control: grey circle press while the finger is down; on tap
                    // the real file text goes to the clipboard and the copy glyph shrinks/fades out while
                    // a GREEN check grows/fades in (one 180 ms progress); it returns to the copy icon
                    // after 2 s.
                    Box(
                        Modifier
                            .offset(
                                x = sheetDp(FILE_COPY_CENTRE_X_PX - FILE_ICON_TOUCH_PX / 2f),
                                y = sheetDp(FILE_COPY_CENTRE_Y_PX - FILE_ICON_TOUCH_PX / 2f),
                            )
                            .size(sheetDp(FILE_ICON_TOUCH_PX))
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = copyInteraction,
                                indication = null,
                            ) {
                                clipboard.setText(AnnotatedString(text ?: ""))
                                copied = true
                            }
                            .semantics {
                                contentDescription = "Copy"
                                this[PreviewCopyShownKey] = copyProgress
                                this[PreviewCopyPressKey] = copyPressAlpha
                            }
                            .testTag("preview_copy"),
                        contentAlignment = Alignment.Center,
                    ) {
                        // The grey press circle: a circle, not a rectangle, so no square ripple ever shows.
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(PreviewPressCircle.copy(alpha = copyPressAlpha), CircleShape)
                                .testTag("preview_copy_press")
                        )
                        androidx.compose.foundation.Canvas(
                            Modifier
                                .size(sheetDp(FILE_COPY_INK_PX))
                                .graphicsLayer {
                                    alpha = 1f - copyProgress
                                    scaleX = 1f - 0.35f * copyProgress
                                    scaleY = 1f - 0.35f * copyProgress
                                }
                                .testTag("preview_copy_glyph")
                        ) {
                            val half = FILE_COPY_STROKE_PX / 2f
                            val pen = Stroke(width = FILE_COPY_STROKE_PX, join = StrokeJoin.Round)
                            // The union (33 + 14 = 47 px) is centred in the 48 px canvas: 0.5 px margin.
                            val origin = (FILE_COPY_INK_PX - FILE_COPY_SQUARE_PX - FILE_COPY_OFFSET_PX) / 2f
                            val innerSize = FILE_COPY_SQUARE_PX - FILE_COPY_STROKE_PX
                            val innerRadius = androidx.compose.ui.geometry.CornerRadius(
                                FILE_COPY_RADIUS_PX - half
                            )
                            // Back (lower-right) square, 33 px visible, centre line inset by half a stroke.
                            val backLeft = origin + FILE_COPY_OFFSET_PX + half
                            drawRoundRect(
                                color = PreviewInk,
                                topLeft = Offset(backLeft, backLeft),
                                size = Size(innerSize, innerSize),
                                cornerRadius = innerRadius,
                                style = pen,
                            )
                            // Front (upper-left) square: fill its 33 px outer shape with the sheet colour
                            // so the back square is hidden where the front covers it, then stroke it.
                            drawRoundRect(
                                color = PreviewPageFill,
                                topLeft = Offset(origin, origin),
                                size = Size(FILE_COPY_SQUARE_PX, FILE_COPY_SQUARE_PX),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(FILE_COPY_RADIUS_PX),
                            )
                            drawRoundRect(
                                color = PreviewInk,
                                topLeft = Offset(origin + half, origin + half),
                                size = Size(innerSize, innerSize),
                                cornerRadius = innerRadius,
                                style = pen,
                            )
                        }
                        // The GREEN check that grows in on the same 180 ms progress.
                        androidx.compose.foundation.Canvas(
                            Modifier
                                .size(sheetDp(FILE_CHECK_INK_PX))
                                .graphicsLayer {
                                    alpha = copyProgress
                                    scaleX = 0.55f + 0.45f * copyProgress
                                    scaleY = 0.55f + 0.45f * copyProgress
                                }
                                .testTag("preview_copy_check")
                        ) {
                            val w = size.width
                            val h = size.height
                            val stroke = h * 0.12f
                            val check = Path().apply {
                                moveTo(w * 0.10f, h * 0.55f)
                                lineTo(w * 0.38f, h * 0.82f)
                                lineTo(w * 0.90f, h * 0.18f)
                            }
                            drawPath(
                                check,
                                PreviewCheckGreen,
                                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                    }
                }
            }
            // ---- body: scrolls, fades at the bottom (starts BELOW the header) ----
            // ROUND 17 ITEM 2: ALL markdown text (body, bullets, small headings, numbers, tables, code)
            // uses the SAME light ink as the chat replies. The chat reply inherits LocalContentColor
            // from the app's Scaffold (onBackground = #FAF8F7 in dark, #121210 in light); this sheet
            // is NOT inside that Scaffold (it is its own overlay), so LocalContentColor fell back to
            // BLACK and every MarkdownContent Text with no explicit colour was black on the dark
            // sheet. The body now provides the same colour here.
            // ROUND 17 ITEM 3: the Download button and its footer are gone (the reference has none);
            // the text area runs all the way down and fades out at the bottom.
            CompositionLocalProvider(LocalContentColor provides PreviewTextInk) {
                Column(Modifier.fillMaxSize().padding(top = sheetDp(FILE_HEADER_H_PX))) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (isText) {
                        // ROUND 23 ITEM 1.2 (owner, 2026-01-02): the text must be selectable in the
                        // NORMAL and the CODE view: long press gives the blue highlight, drag handles,
                        // the magnifier and the Copy / Select all toolbar. SelectionContainer supplies
                        // all of that; the colour provider wraps it from the OUTSIDE so the wash and
                        // the handles both take the platform blue #4286F4. A selection drag consumes
                        // its changes, and GratisSheetHost yields on a consumed slop, so selecting or
                        // moving a handle never moves the sheet.
                        CompositionLocalProvider(LocalTextSelectionColors provides PreviewSelectionColors) {
                        if (rendered) {
                            SelectionContainer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .semantics {
                                        this[PreviewSelectableKey] = true
                                        this[PreviewSelectionArgbKey] = PreviewSelectionBlueArgb
                                    }
                                    .testTag("preview_file_selectable")
                            ) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(mdScroll)
                                    .padding(start = sheetDp(FILE_TEXT_PAD_PX), end = sheetDp(FILE_TEXT_PAD_PX), top = sheetDp(16f), bottom = sheetDp(FILE_FADE_H_PX))
                                    .testTag("preview_file_content_markdown")
                            ) {
                                // ROUND 18 ITEM 3: the preview's own markdown style (weight 400 body with a
                                // 66 px line height, big white headings with 110 px above, 18 px bullets at
                                // x=78 / text at x=103, inline code as monospace light blue on a rounded
                                // dark grey chip). The chat's MarkdownContent is untouched.
                                FilePreviewMarkdown(text ?: "", preParsed = previewBlocks)
                            }
                            }
                        } else {
                            SelectionContainer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .semantics {
                                        this[PreviewSelectableKey] = true
                                        this[PreviewSelectionArgbKey] = PreviewSelectionBlueArgb
                                    }
                                    .testTag("preview_code_selectable")
                            ) {
                            Text(
                                text ?: "",
                                // ROUND 17 ITEM 2: the code view uses the SAME light ink as the rest
                                // of the markdown (inherits LocalContentColor = PreviewTextInk).
                                color = Color.Unspecified,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(codeScroll)
                                    .padding(start = sheetDp(FILE_TEXT_PAD_PX), end = sheetDp(FILE_TEXT_PAD_PX), top = sheetDp(16f), bottom = sheetDp(FILE_FADE_H_PX))
                                    .testTag("preview_file_content"),
                            )
                            }
                        }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = sheetDp(FILE_TEXT_PAD_PX)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(sheetDp(14f)),
                        ) {
                            Text(
                                item.name,
                                color = PreviewInk,
                                fontFamily = InterTight,
                                fontWeight = FontWeight.Medium,
                                fontSize = 20.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("preview_file_name"),
                            )
                            if (item.typeLabel.isNotBlank()) {
                                Text(
                                    item.typeLabel,
                                    color = PreviewMuted,
                                    fontFamily = InterTight,
                                    fontSize = 14.sp,
                                    letterSpacing = 1.5.sp,
                                    modifier = Modifier.testTag("preview_file_type"),
                                )
                            }
                            item.bytes?.let { bytes ->
                                Text(
                                    formatSize(bytes.size.toLong()),
                                    color = PreviewMuted,
                                    fontFamily = InterTight,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    // the bottom fade (from y~2260 on the screen)
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(sheetDp(FILE_FADE_H_PX))
                            .background(
                                Brush.verticalGradient(listOf(Color(0x00181818), Color(0xFF181818)))
                            )
                            .testTag("preview_file_fade"),
                    )
                }
                }
            }
        }
    }
}

private val FILE_TEXT_TYPES = setOf(
    "TXT", "MD", "JSON", "CSV", "LOG", "KT", "JAVA", "JS", "TS", "HTML", "CSS", "XML",
    "YAML", "YML", "INI", "SQL", "SH", "PY", "TOML", "PROPERTIES", "KTS", "JSX", "TSX", "HTM", "GRADLE",
)

@Composable
private fun FileToggleSegment(
    label: String,
    selected: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color(0xFF3A3A3A) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) PreviewInk else PreviewMuted,
            fontFamily = InterTight,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

// ---- SMALL SHARED PIECES ---------------------------------------------------------------------------

@Composable
private fun PreviewIconButton(
    tag: String,
    description: String,
    onClick: () -> Unit,
    // ROUND 6: the image header uses its own 130 px touch target, 50 px pencil / 46 px X and white ink;
    // the locked video/file pages keep these defaults (99 px target, 41 px glyph, PreviewInk).
    modifier: Modifier = Modifier,
    sizePx: Float = 99f,
    glyphPx: Float = 41f,
    tint: Color = PreviewInk,
    glyphTag: String? = null,
    glyph: @Composable (Color, Float) -> Unit,
) {
    val density = LocalDensity.current
    Box(
        modifier
            .size(previewDp(sizePx))
            .clip(CircleShape)
            .gratisTap(onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        val glyphContent: @Composable () -> Unit = {
            glyph(tint, with(density) { previewDp(glyphPx).toPx() })
        }
        if (glyphTag != null) {
            Box(Modifier.testTag(glyphTag)) { glyphContent() }
        } else {
            glyphContent()
        }
    }
}

/**
 * ROUND 7: the image-header icon button. 130 px touch target, NO circle and NO background; the glyph is
 * a white Canvas only. `centerX/centerY` are the owner's screen px; the 130 px box is centred on them.
 */
@Composable
private fun ImageHeaderIconButton(
    tag: String,
    glyphTag: String,
    description: String,
    centerX: Float,
    centerY: Float,
    glyphPx: Float,
    onClick: () -> Unit,
    // ROUND 10 ITEM 3: hidden buttons take no taps (the chrome fade disables them as soon as it starts).
    enabled: Boolean = true,
    // ROUND 22 ITEM B2 (owner, 2026-12-31): extra canvas padding (px) on every side. The glyph's 5 px
    // stroke touches all four edges of its visible box, so the 50/46 px canvas clipped half of the
    // antialiased edge and the visible ink measured slightly under 50/46. With 2 px of padding the
    // full visible ink is 50 x 50 (pencil) / 46 x 46 (X) with its 5 px stroke intact, and the glyph
    // node (the padded canvas) stays centred on the same point. 0 = the old edge-to-edge canvas.
    glyphPadPx: Float = 0f,
    // ROUND 23 ITEM 3.4: an optional dark see-through disc behind the glyph (the fullscreen button's
    // 108 px circle). 0 = no disc (the header X / share keep their no-disc look).
    discPx: Float = 0f,
    discColor: Color = Color(0x80000000),
    // ROUND 23 PART 5 (owner, 2026-01-02): a Lucide vector drawable in place of the hand-drawn glyph.
    // Its ink is normalised to the viewport, so a box of glyphPx shows a glyphPx visible icon.
    iconRes: Int? = null,
    drawGlyph: DrawScope.(Color, Float) -> Unit = { _, _ -> },
) {
    Box(
        Modifier
            .offset(x = previewDp(centerX - 65f), y = previewDp(centerY - 65f))
            .size(previewDp(130f))
            .gratisTap(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        if (discPx > 0f) {
            Box(
                Modifier
                    .size(previewDp(discPx))
                    .background(discColor, CircleShape)
                    .testTag(tag + "_disc")
            )
        }
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(previewDp(glyphPx)).testTag(glyphTag),
            )
        } else {
            Canvas(Modifier.size(previewDp(glyphPx + glyphPadPx * 2f)).testTag(glyphTag)) {
                if (glyphPadPx > 0f) {
                    translate(left = glyphPadPx, top = glyphPadPx) { drawGlyph(Color.White, glyphPx) }
                } else {
                    drawGlyph(Color.White, glyphPx)
                }
            }
        }
    }
}

/** ROUND 8: stroke width on screen for both header icons, in the owner's screen px. */
private const val IMAGE_ICON_STROKE_PX = 5f

/**
 * The owner's exact pencil vector on a 24 x 24 viewBox:
 * `M4 20 L5 15.5 L16 4.5 Q17.5 3 19 4.5 L19.5 5 Q21 6.5 19.5 8 L8.5 19 Z`
 * Stroke 2 in the 24-unit drawing, round caps and joins, no fill.
 *
 * ROUND 9 ITEM 4c: a short diagonal band line is drawn across the body near the top (eraser end), from
 * the left edge at (15.5, 5.0) to the right edge at (19.0, 8.5), in the same white 5 px stroke. Both ends
 * sit ON the existing outline, so the band's round caps merge with the outline's own 2.5 px half-stroke and
 * the visible box stays exactly 50 x 50 px at the same centre (832, 165); the eraser cap is above the band.
 *
 * ROUND 8: the VISIBLE drawing must be 50 x 50 px, not the icon box. The real path extents (including the
 * two quadratic tops) are x 4..20.25 and y 3.75..20 — both 16.25 units. With a 5 px on-screen stroke the
 * visible box adds 2.5 px on every side, so we scale the path to 45 units of ink and offset it to the
 * stroke half-width. The stroke itself stays 5 px (not scaled with the path). The glyph Canvas is 50 px
 * and the ink fills it edge to edge, centred on (832, 165).
 */
private fun DrawScope.drawPencilVector(tint: Color, glyphPx: Float) {
    val ink = glyphPx - IMAGE_ICON_STROKE_PX
    val s = ink / 16.25f
    val dx = IMAGE_ICON_STROKE_PX / 2f - 4f * s
    val dy = IMAGE_ICON_STROKE_PX / 2f - 3.75f * s
    fun px(x: Float) = dx + x * s
    fun py(y: Float) = dy + y * s
    val path = Path().apply {
        moveTo(px(4f), py(20f))
        lineTo(px(5f), py(15.5f))
        lineTo(px(16f), py(4.5f))
        quadraticBezierTo(px(17.5f), py(3f), px(19f), py(4.5f))
        lineTo(px(19.5f), py(5f))
        quadraticBezierTo(px(21f), py(6.5f), px(19.5f), py(8f))
        lineTo(px(8.5f), py(19f))
        close()
    }
    drawPath(
        path = path,
        color = tint,
        style = Stroke(width = IMAGE_ICON_STROKE_PX, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    // ROUND 9 ITEM 4c: the short eraser band, perpendicular to the pencil's 45-degree body. Its endpoints
    // lie on the two outline edges (left edge y = 20.5 - x, right edge y = 27.5 - x), so the existing
    // 5 px outline hides the caps' outward half and the visible icon size/position do not change.
    drawLine(
        tint,
        Offset(px(15.5f), py(5.0f)),
        Offset(px(19.0f), py(8.5f)),
        strokeWidth = IMAGE_ICON_STROKE_PX,
        cap = StrokeCap.Round,
    )
}

/**
 * The owner's exact X vector on a 24 x 24 viewBox: `M4 4 L20 20 M20 4 L4 20`, stroke 2, round caps,
 * no fill.
 *
 * ROUND 8: visible drawing 46 x 46 px with a 5 px on-screen stroke. The path is 16 units in both axes
 * (4..20); with 2.5 px of stroke on each side we scale it to 41 units of ink and offset to the stroke
 * half-width, so the white strokes touch all four edges of the 46 px glyph Canvas. The ink centre is
 * (23, 23) of that Canvas, i.e. screen (976, 165).
 */
private fun DrawScope.drawXVector(tint: Color, glyphPx: Float) {
    val ink = glyphPx - IMAGE_ICON_STROKE_PX
    val s = ink / 16f
    val dx = IMAGE_ICON_STROKE_PX / 2f - 4f * s
    val dy = IMAGE_ICON_STROKE_PX / 2f - 4f * s
    drawLine(
        tint,
        Offset(dx + 4f * s, dy + 4f * s),
        Offset(dx + 20f * s, dy + 20f * s),
        strokeWidth = IMAGE_ICON_STROKE_PX,
        cap = StrokeCap.Round,
    )
    drawLine(
        tint,
        Offset(dx + 20f * s, dy + 4f * s),
        Offset(dx + 4f * s, dy + 20f * s),
        strokeWidth = IMAGE_ICON_STROKE_PX,
        cap = StrokeCap.Round,
    )
}

@Composable
private fun PreviewXGlyph(tint: Color, glyphPx: Float) {
    Canvas(Modifier.size(previewDp(glyphPx))) {
        val w = size.width
        val stroke = w * 0.11f
        val inset = w * 0.14f
        drawLine(tint, Offset(inset, inset), Offset(w - inset, w - inset), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w - inset, inset), Offset(inset, w - inset), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** A white ring spinner: a thick arc with round ends; it does not fill the middle. */
@Composable
private fun PreviewRingSpinner(modifier: Modifier = Modifier) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            angle.snapTo(0f)
            angle.animateTo(360f, tween(900, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    Canvas(modifier) {
        val stroke = size.minDimension * 0.11f
        drawArc(
            color = Color.White,
            startAngle = angle.value,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** The orange seek bar: played part orange, the rest dark; tap or drag to seek. */
@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val total = if (durationMs > 0) durationMs else 1L
    val fraction = (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(previewDp(44f))
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { offset -> onSeek((offset.x / size.width * total.toFloat()).toLong()) },
                    onDrag = { change, _ ->
                        change.consume()
                        onSeek((change.position.x / size.width * total.toFloat()).toLong())
                    },
                )
            }
            .pointerInput(durationMs) {
                detectTapGestures { offset -> onSeek((offset.x / size.width * total.toFloat()).toLong()) }
            }
            .testTag("preview_seek"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxWidth().height(previewDp(8f))) {
            val h = size.height
            drawRoundRect(
                color = PreviewTrackRest,
                topLeft = Offset(0f, 0f),
                size = Size(size.width, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
            )
            if (fraction > 0f) {
                drawRoundRect(
                    color = PreviewOrange,
                    topLeft = Offset(0f, 0f),
                    size = Size((size.width * fraction).coerceAtLeast(h), h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
                )
            }
            drawCircle(
                color = PreviewOrange,
                radius = previewDp(16f).toPx(),
                center = Offset((size.width * fraction).coerceIn(0f, size.width), size.height / 2f),
            )
        }
    }
}

/**
 * "00:25" style total: from the millis when the player has reported a duration, otherwise from the
 * owner's "0:25" label, normalised to the same mm:ss clock so the pill always reads "00:00 / 00:25".
 */
internal fun formatTotal(durationMs: Long, label: String?): String {
    if (durationMs > 0) return formatClock(durationMs)
    val clean = label?.trim().orEmpty()
    if (clean.isEmpty()) return "00:00"
    val parts = clean.split(":")
    return if (parts.size == 2 && parts[0].toLongOrNull() != null && parts[1].toLongOrNull() != null) {
        "%02d:%02d".format(parts[0].toLong(), parts[1].toLong())
    } else clean
}

/** "00:00" style clock for the video time pill. */
internal fun formatClock(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
