// ROUND 4: THE ATTACHMENT ROW IN THE CHAT BOX, AND ITS ADD / REMOVE MOTION.
//
// Geometry is the owner's screen px (1080 x 2400): a 264 px square tile, 44 px corners, 21 px from the
// box's left edge, 22 px from its top, 33 px between tiles, a 66 px remove circle whose centre is 50 px in
// from the tile's top-right corner, and a sideways-scrolling row. Colours are limited to the sheet's own
// neutral family (#1F1F1F / #2A2A2A) with a light grey remove circle and a dark X.
//
// ROUND 11 ITEM 1 (owner, 2026-12-25): REMOVE MOTION. The owner's table lives in AttachmentMotion:
//   0..130 ms    the removed thumbnail shrinks to 0, pivot = centre of its X button;
//   130..230 ms  its X button shrinks to 0;
//   170..380 ms  thumbnails to the right slide LEFT into place, horizontal only;
//   last item:   the SAME shrink, while the composer height animates down over 300 ms; the shrinking
//                thumbnail and its X are pinned to their old screen position so nothing is carried
//                downward through the text or the buttons.
// The shrink/X ghost is drawn by ComposerAttachmentRemovalGhost OUTSIDE the composer's clipping card
// (VoiceComposer places it as a sibling of the card), and every tile is KEYED BY ATTACHMENT ID, so
// removing one attachment can never re-create (or re-fly) the ones that stay.
//
// ROUND 11 ITEM 2 (owner, 2026-12-25): THE ADD. A new tile appears directly in its own slot; it never
// flies in from below or crosses the greeting. It moves only with the composer card as the card grows
// upward (the 150 ms `addBoxSpec`). A video that is still loading shows its first frame (when ready), its
// duration chip (when known) and a thin ring spinner in the centre - never a grey tile with a play
// triangle.
package com.gratis.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.ui.theme.InterTight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val AttachmentTileFill = Color(0xFF2A2A2A)
private val AttachmentChipFill = Color(0xCC111111)
private val AttachmentInk = Color(0xFFF0F0EE)
private val AttachmentMuted = Color(0xFFA5A5A0)
// ROUND 9 ITEM 4a: a 66 px SOLID #EEEEEE disc with a dark 32 px / 4 px X. The old #EDEDED disc carried
// a dark ring and a ~36 px / 11 px X; the owner removed the ring and shrank the X.
private val AttachmentRemoveFill = Color(0xFFEEEEEE)
private val AttachmentRemoveInk = Color(0xFF1F1F1F)
private val AttachmentAccent = Color(0xFFDB6B4A)
/** ROUND 16 ITEM C: the file card's 2 px #555 outline and its thin badge outline. */
private val FileCardBorder = Color(0xFF555555)
private val FileBadgeBorder = Color(0xFF8A8A8A)
/** ROUND 18 ITEM 2: the grey the file card lights with while pressed. */
private val FileCardPressedFill = Color(0xFF3A3A3A)

/**
 * The row itself: 264 px tall, sideways-scrolling, placed by VoiceComposer 21 px from the box's left and
 * 22 px from its top.
 *
 * ROUND 11 ITEM 1: every tile is wrapped in `key(attachment.id)`, so Compose keeps the same node when
 * the list changes. The removed thumbnail and its X are NOT drawn here: VoiceComposer draws
 * [ComposerAttachmentRemovalGhost] outside the clipping card so the shrink can stay at its old screen
 * position while the composer's top edge descends.
 *
 * ROUND 11 ITEM 2: no tile has an entrance scale/offset any more. A new attachment is laid out at its
 * own slot immediately (full 264 px, at 21 + 297 * index) and only moves with the card as the card's top
 * grows upward. The right-hand slide (translationX) is the only motion a tile has.
 */
@Composable
internal fun ComposerAttachmentStrip(
    attachments: List<ComposerAttachment>,
    removal: AttachmentRemovalEvent?,
    onRemove: (ComposerAttachment) -> Unit,
    onPreview: (ComposerAttachment) -> Unit = {},
    modifier: Modifier = Modifier,
    testTag: String = "attachment_strip",
    // ROUND 16 ITEM C: the id of a FILE just returned by the picker: it scales up from its bottom-left
    // corner (~170 ms) and then its X fades in. Everything else is laid out exactly as before.
    enteringFileId: String? = null,
    // ROUND 17 ITEM 1: reports each CARD's own rectangle (root px), so a tap on a card is left to the
    // card (preview / X) while a tap on any other part of the box focuses the field and opens the
    // keyboard. null everywhere except the real composer.
    onTileBounds: ((String, Rect) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val pxPerDp = density.density
    val dpOf: (Float) -> Dp = { px -> (px / pxPerDp).dp }

    val slots = maxOf(attachments.size, if (removal != null) removal.index + 1 else 0)
    val contentWidthPx = if (slots <= 0) 0f else
        AttachmentMotion.TILE_LEFT_PX + slots * AttachmentMotion.TILE_PX +
            (slots - 1) * AttachmentMotion.TILE_GAP_PX + AttachmentMotion.TILE_LEFT_PX

    // ROUND 11 ITEM 1: the remaining thumbnails slide LEFT one slot 170..380 ms after a removal. Until
    // 170 ms they stay in their OLD slots (shift 0); `shift = 1` is the new slot. The Animatable is
    // REMEMBERED PER REMOVAL TOKEN, so the very first composition of a removal already has shift = 0:
    // there is never a frame where the survivors jump to their new slots and then snap back.
    val token = removal?.token ?: -1L
    val shift = remember(token) {
        Animatable(if (removal != null && !removal.wasLast) 0f else 1f)
    }
    LaunchedEffect(token) {
        val ev = removal ?: return@LaunchedEffect
        if (ev.wasLast) return@LaunchedEffect
        delay(AttachmentMotion.REMOVE_SHIFT_DELAY_MS.toLong())
        shift.animateTo(1f, AttachmentMotion.shiftSpec())
    }

    // The strip fills the whole card; the scroll viewport is the whole card, so the row still scrolls
    // sideways and only the card's own edges clip.
    val scroll = rememberScrollState()
    Box(
        modifier
            .fillMaxSize()
            .testTag(testTag)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .horizontalScroll(scroll)
        ) {
            Box(
                Modifier
                    .width(dpOf(contentWidthPx))
                    .fillMaxSize()
            ) {
                attachments.forEachIndexed { index, attachment ->
                    // ROUND 11 ITEM 1: KEYED BY ATTACHMENT ID. The remaining thumbnail keeps its node and
                    // its state when a neighbour is removed, so it can never be re-created and re-fly.
                    key(attachment.id) {
                        val slotShift = if (removal != null && !removal.wasLast && index >= removal.index) {
                            AttachmentMotion.SLOT_PITCH_PX * (1f - shift.value)
                        } else {
                            0f
                        }
                        AttachmentTile(
                            attachment = attachment,
                            slotLeftPx = AttachmentMotion.TILE_LEFT_PX + AttachmentMotion.slotLeftPx(index) +
                                if (attachment.kind == ComposerAttachmentKind.FILE) {
                                    AttachmentMotion.FILE_TILE_LEFT_PX - AttachmentMotion.TILE_LEFT_PX
                                } else 0f,
                            shiftPx = slotShift,
                            onRemove = onRemove,
                            onPreview = onPreview,
                            dpOf = dpOf,
                            entering = attachment.kind == ComposerAttachmentKind.FILE && attachment.id == enteringFileId,
                            onBounds = onTileBounds,
                        )
                    }
                }
            }
        }
    }
}

/**
 * ROUND 11 ITEM 1: THE REMOVED THUMBNAIL AND ITS X.
 *
 * Drawn by VoiceComposer as a sibling of the composer card (not inside the card, which clips its own
 * content), at the removed tile's old slot:
 *   0..130 ms    the thumbnail shrinks to 0 with its pivot at the centre of its X button (214, 50 in the
 *                264 px tile), so the X stays put while the picture collapses into it;
 *   130..230 ms  then the X button itself shrinks to 0 about its own centre.
 * The X stays full size while the thumbnail collapses, so the owner's two stages are two separate,
 * readable beats. For the LAST attachment the composer height animates down at the same time; this ghost
 * is pinned to its OLD position on screen (translationY = boxHeightNow - heightAtRemovalStart), so the
 * shrinking tile and X never travel downward through the text row or the buttons.
 */
@Composable
internal fun ComposerAttachmentRemovalGhost(
    removal: AttachmentRemovalEvent?,
    boxHeightPx: Float,
    modifier: Modifier = Modifier,
) {
    val ev = removal ?: return
    val density = LocalDensity.current
    val pxPerDp = density.density
    val dpOf: (Float) -> Dp = { px -> (px / pxPerDp).dp }

    // ROUND 11 ITEM 1: all three are REMEMBERED PER REMOVAL TOKEN, so the first composition of a new
    // removal starts at full size, at scale 1, with the height the card had when the removal began. The
    // old `snapTo` inside the effect could leave one frame at the previous removal's state.
    val token = ev.token
    val isFile = ev.attachment.kind == ComposerAttachmentKind.FILE
    val tileScale = remember(token) { Animatable(1f) }
    val xScale = remember(token) { Animatable(1f) }
    // The card's height on the frame the removal begins. The card's top sits at bottom - boxHeightPx,
    // so as the height shrinks the root Box's top moves DOWN by (heightAtStart - boxHeightNow);
    // translating the ghost the other way keeps it fixed on screen.
    val startHeightPx = remember(token) { boxHeightPx }
    LaunchedEffect(token) {
        launch { tileScale.animateTo(0f, AttachmentMotion.removeTileSpec()) }
        // ROUND 20 ITEM 2 (owner, 2026-12-30): a FILE card's X must shrink and vanish TOGETHER with
        // its card. Photo/video keep the locked two beats (tile 0..130 ms, then X 130..230 ms); a file
        // has no second stage, so its X follows the tile's ONE scale value below and is gone at 130 ms.
        if (!isFile) {
            launch {
                delay(AttachmentMotion.REMOVE_X_DELAY_MS.toLong())
                xScale.animateTo(0f, AttachmentMotion.removeXSpec())
            }
        }
    }
    val pinY = boxHeightPx - startHeightPx
    val slotLeft = AttachmentMotion.TILE_LEFT_PX + ev.index * AttachmentMotion.SLOT_PITCH_PX
    val xCentreX = slotLeft + AttachmentMotion.TILE_PX - AttachmentMotion.REMOVE_CENTRE_INSET_PX
    val xCentreY = AttachmentMotion.TILE_TOP_PX + AttachmentMotion.REMOVE_CENTRE_INSET_PX
    val pivotX = (AttachmentMotion.TILE_PX - AttachmentMotion.REMOVE_CENTRE_INSET_PX) / AttachmentMotion.TILE_PX
    val pivotY = AttachmentMotion.REMOVE_CENTRE_INSET_PX / AttachmentMotion.TILE_PX

    // ROUND 20 ITEM 2: for a FILE card, clip the whole ghost to the box it is leaving. The ghost is a
    // sibling of the composer Surface, and when the last card is removed the pinned ghost is above the
    // card's shrinking top edge for a moment; without this clip its X (and card) would float outside
    // the box. Photo/video keep the locked unclipped motion.
    Box(
        modifier
            .then(if (isFile) Modifier.clipToBounds() else Modifier)
            .graphicsLayer { translationY = pinY }
    ) {
        val ts = tileScale.value
        Box(
            Modifier
                .offset(x = dpOf(slotLeft), y = dpOf(AttachmentMotion.TILE_TOP_PX))
                .size(dpOf(AttachmentMotion.TILE_PX))
                .graphicsLayer {
                    scaleX = ts
                    scaleY = ts
                    // Pivot = the centre of the X button, 50 px in from the tile's top and right edges.
                    transformOrigin = TransformOrigin(pivotX, pivotY)
                    alpha = if (ts <= 0.001f) 0f else 1f
                }
                .semantics { this[AttachmentGhostTileScaleKey] = ts }
                .testTag("attachment_ghost_tile")
        ) {
            AttachmentThumbnail(ev.attachment, dpOf)
        }
        // A file's X uses the SAME scale as its card, so they reach 0 on the same frame.
        val xs = if (isFile) ts else xScale.value
        Box(
            Modifier
                .offset(
                    x = dpOf(xCentreX - AttachmentMotion.REMOVE_CIRCLE_PX / 2f),
                    y = dpOf(xCentreY - AttachmentMotion.REMOVE_CIRCLE_PX / 2f),
                )
                .size(dpOf(AttachmentMotion.REMOVE_CIRCLE_PX))
                .graphicsLayer {
                    scaleX = xs
                    scaleY = xs
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                    alpha = if (xs <= 0.001f) 0f else 1f
                }
                .semantics { this[AttachmentGhostXScaleKey] = xs }
                .testTag("attachment_ghost_x")
        ) {
            RemoveCircle()
        }
    }
}

@Composable
private fun AttachmentTile(
    attachment: ComposerAttachment,
    slotLeftPx: Float,
    shiftPx: Float,
    onRemove: (ComposerAttachment) -> Unit,
    onPreview: (ComposerAttachment) -> Unit,
    dpOf: (Float) -> Dp,
    entering: Boolean = false,
    onBounds: ((String, Rect) -> Unit)? = null,
) {
    // ROUND 16 ITEM C: the file card scales up from small at its bottom-left (~170 ms), then its X
    // fades in. Remembered per id, so every later recomposition keeps the final state.
    val enterScale = remember(attachment.id) { Animatable(if (entering) AttachmentMotion.FILE_ENTER_FROM_SCALE else 1f) }
    val xAlpha = remember(attachment.id) { Animatable(if (entering) 0f else 1f) }
    LaunchedEffect(attachment.id, entering) {
        if (entering && attachment.kind == ComposerAttachmentKind.FILE) {
            enterScale.snapTo(AttachmentMotion.FILE_ENTER_FROM_SCALE)
            xAlpha.snapTo(0f)
            enterScale.animateTo(1f, tween(AttachmentMotion.FILE_ENTER_MS, easing = FastOutSlowInEasing))
            xAlpha.animateTo(1f, tween(AttachmentMotion.FILE_X_FADE_MS, easing = FastOutSlowInEasing))
        }
    }
    // ROUND 18 ITEM 2: pressing the FILE card lights it grey (one press state, no scale/alpha).
    // A tiny NON-CONSUMING pointer observer (Initial pass) tracks the press: down -> grey, all pointers
    // up / cancel -> back to normal. It runs next to the clickable, so the tap still opens the preview.
    val filePressedState = remember(attachment.id) { mutableStateOf(false) }
    val pressedNow = filePressedState.value
    // ROUND 6: an IMAGE thumbnail shows a short grey press circle for ~60 ms, then the preview
    // cross-fades in. Video and file previews keep the locked round-5 immediate open.
    var pressCircle by remember(attachment.id) { mutableStateOf(false) }
    val tapScope = rememberCoroutineScope()
    fun previewTap() {
        if (pressCircle) return
        if (attachment.kind == ComposerAttachmentKind.IMAGE) {
            pressCircle = true
            tapScope.launch {
                delay(60)
                pressCircle = false
                onPreview(attachment)
            }
        } else {
            onPreview(attachment)
        }
    }
    Box(
        Modifier
            .offset(x = dpOf(slotLeftPx), y = dpOf(AttachmentMotion.TILE_TOP_PX))
            .size(dpOf(AttachmentMotion.TILE_PX))
            // ROUND 11 ITEM 2: no scale and no start offset. The only tile motion is the horizontal
            // removal slide; the row itself moves only with the composer card.
            // ROUND 16 ITEM C: a new FILE card scales up from its bottom-left corner (~170 ms).
            .graphicsLayer {
                translationX = shiftPx
                scaleX = enterScale.value
                scaleY = enterScale.value
                transformOrigin = TransformOrigin(0f, 1f)
            }
            .then(
                if (onBounds != null) Modifier.onGloballyPositioned { onBounds(attachment.id, it.boundsInRoot()) }
                else Modifier
            )
            .semantics {
                this[AttachmentEnterScaleKey] = enterScale.value
                this[AttachmentFilePressedKey] = { filePressedState.value }
            }
            // ROUND 5 ITEM 4: tapping the thumbnail (anywhere but the X, which is a child and consumes
            // its own tap) opens the preview; the shared press state gives the tap its visible response.
            // ROUND 18 ITEM 2: the FILE card's press response is the grey fill (filePressed), so it uses
            // a plain clickable with no scale/alpha of its own.
            .then(
                if (attachment.kind == ComposerAttachmentKind.FILE) {
                    Modifier
                        .pointerInput(attachment.id) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                filePressedState.value = true
                                try {
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Final)
                                    } while (event.changes.any { it.pressed })
                                } finally {
                                    filePressedState.value = false
                                }
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { previewTap() },
                        )
                } else {
                    Modifier.gratisTap(onClick = { previewTap() })
                }
            )
            .testTag("attachment_tile_${attachment.id}")
    ) {
        AttachmentThumbnail(attachment, dpOf, filePressed = pressedNow)

        if (pressCircle) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(dpOf(96f))
                        .background(ImagePreviewPressGrey, CircleShape)
                        .testTag("preview_press_circle"),
                )
            }
        }

        // ROUND 5 ITEM 2: the remove circle is a 66 px light-grey (#EDEDED) disc with a dark X, its
        // centre 50 px in from the tile's top and right edges; its touch area is the 48 dp target around
        // it (132 px), which stays inside the tile at the top and goes 13 px past the left edge.
        val removeR = AttachmentMotion.REMOVE_CIRCLE_PX / 2f
        val circleLeftPx = AttachmentMotion.TILE_PX - AttachmentMotion.REMOVE_CENTRE_INSET_PX - removeR
        val circleTopPx = AttachmentMotion.REMOVE_CENTRE_INSET_PX - removeR
        Box(
            Modifier
                .offset(x = dpOf(circleLeftPx + removeR - 66f), y = dpOf(circleTopPx + removeR - 66f))
                .size(dpOf(132f))
                // ROUND 16 ITEM C: the file card's X fades in after the card has landed (~170 ms).
                .graphicsLayer { alpha = xAlpha.value }
                .semantics { this[AttachmentRemoveAlphaKey] = xAlpha.value }
                .clickable { onRemove(attachment) }
                .testTag("attachment_remove_touch_${attachment.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(dpOf(AttachmentMotion.REMOVE_CIRCLE_PX))
                    .testTag("attachment_remove_${attachment.id}")
            ) {
                RemoveCircle()
            }
        }
    }
}

/**
 * ROUND 9 ITEM 4a: the owner's 66 px SOLID #EEEEEE circle with NO grey ring and a dark X whose VISIBLE
 * ink is 32 x 32 px with a 4 px stroke (it was ~36 px with an 11 px stroke and a ring).
 *
 * Geometry in the 66 px canvas: a round stroke of 4 px adds 2 px past each endpoint, so for 32 px of
 * visible ink the centre line runs from 19 to 47 (17..49). Both diagonals share that box, centred at
 * (33, 33), so the X is exactly 32 x 32 px with a 4 px stroke. Drawn by hand, no icon font.
 */
@Composable
private fun RemoveCircle() {
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2f
        drawCircle(color = AttachmentRemoveFill, radius = r)
        val c = size.minDimension
        val visibleInk = 32f
        val stroke = 4f
        val inset = (c - visibleInk) / 2f + stroke / 2f
        drawLine(
            color = AttachmentRemoveInk,
            start = Offset(inset, inset),
            end = Offset(c - inset, c - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = AttachmentRemoveInk,
            start = Offset(c - inset, inset),
            end = Offset(inset, c - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** The square itself: photo, video frame with duration chip (and spinner while loading), or file card. */
@Composable
private fun AttachmentThumbnail(
    attachment: ComposerAttachment,
    dpOf: (Float) -> Dp,
    filePressed: Boolean = false,
) {
    val isFile = attachment.kind == ComposerAttachmentKind.FILE
    val shape = RoundedCornerShape(dpOf(if (isFile) AttachmentMotion.FILE_TILE_RADIUS_PX else AttachmentMotion.TILE_RADIUS_PX))
    Box(
        Modifier
            .size(dpOf(AttachmentMotion.TILE_PX))
            .clip(shape)
            // ROUND 16 ITEM C: the FILE card has NO fill; it is a 2 px #555 outline on the card behind.
            .background(if (isFile) Color.Transparent else AttachmentTileFill)
            .then(
                if (isFile) Modifier.border(dpOf(AttachmentMotion.FILE_BORDER_PX), FileCardBorder, shape) else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (attachment.kind) {
            ComposerAttachmentKind.IMAGE -> {
                val bitmap = attachment.bitmap
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Attached image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Canvas(Modifier.size(dpOf(58f))) { drawOwnImageGlyph(AttachmentMuted) }
                }
            }
            ComposerAttachmentKind.VIDEO -> {
                // ROUND 11 ITEM 2: the first frame as soon as it is ready (even while the rest of the
                // video is still loading); NO grey tile with a play triangle any more.
                val bitmap = attachment.bitmap
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Attached video",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // ROUND 12 ITEM 1: a video whose first frame cannot be decoded is still attached; our own
                // muted play glyph marks it as a video instead of leaving an empty dark square.
                if (bitmap == null && !attachment.videoLoading) {
                    Canvas(
                        Modifier
                            .size(dpOf(64f))
                            .testTag("attachment_video_glyph_${attachment.id}")
                    ) { drawOwnPlayGlyph(AttachmentMuted) }
                }
                if (attachment.videoLoading) {
                    // A thin white ring spinner in the centre, on top of the frame when there is one.
                    VideoSpinner(
                        Modifier
                            .align(Alignment.Center)
                            .size(dpOf(72f))
                            .testTag("attachment_video_spinner_${attachment.id}"),
                    )
                }
                val label = attachment.durationLabel
                // ROUND 11 ITEM 2: the duration chip is shown whenever it is known, INCLUDING while the
                // video is still loading.
                if (!label.isNullOrBlank()) {
                    // ROUND 5 ITEM 2: the duration chip is 86 x 52 px, dark, 22 px in from the tile's
                    // bottom-left corner; the text is centred in it.
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .offset(
                                x = dpOf(AttachmentMotion.DURATION_CHIP_INSET_PX),
                                y = dpOf(-AttachmentMotion.DURATION_CHIP_INSET_PX),
                            )
                            .size(
                                width = dpOf(AttachmentMotion.DURATION_CHIP_W_PX),
                                height = dpOf(AttachmentMotion.DURATION_CHIP_H_PX),
                            )
                            .clip(RoundedCornerShape(dpOf(16f)))
                            .background(AttachmentChipFill)
                            .testTag("attachment_duration_${attachment.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = AttachmentInk,
                            fontFamily = InterTight,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            ComposerAttachmentKind.FILE -> {
                // ROUND 16 ITEM C / ROUND 17 ITEM 4 / ROUND 18 ITEM 2: the shared file card face - 264 x
                // 264, 48 px corners, 2 px #555 outline, no fill (grey while pressed); the type badge is a
                // ROUNDED RECTANGLE 83 x 59 px, radius 22, at 21 px left / 20 px top; the name is LEFT
                // aligned at 22 px left, 22 px right, first line at y=90 (below the badge and the X),
                    // 13.5 sp with a 51 px line height, 3 lines and "...".
                val type = attachment.typeLabel.ifBlank {
                    attachment.name.substringAfterLast('.', "").uppercase().take(5)
                }
                FileCardFace(
                    name = attachment.name,
                    type = type,
                    badgeTag = "attachment_file_type_${attachment.id}",
                    nameTag = "attachment_file_name_${attachment.id}",
                    pressed = filePressed,
                )
            }
        }
    }
}

/**
 * ROUND 18 ITEM 2 (owner, 2026-12-28): THE FILE CARD FACE, shared by the composer's file card and the
 * sent-message file card (which has no X). 264 x 264, 48 px corners, 2 px #555 border, NO fill (a grey
 * fill while pressed); the type badge is a rounded rectangle 83 x 59 px, radius 22, at 21 px left and
 * 20 px top; the name is LEFT aligned, 22 px from the left edge, 220 px wide, first line at y=90 (below
 * the badge and the X), 13.5 sp with a 51 px line height, max 3 lines with "..." and WITHOUT the
 * extension.
 */
@Composable
internal fun FileCardFace(
    name: String,
    type: String,
    badgeTag: String,
    nameTag: String,
    pressed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val dpOf: (Float) -> Dp = { px -> composerDpFromPx(px).dp }
    val shape = RoundedCornerShape(dpOf(AttachmentMotion.FILE_TILE_RADIUS_PX))
    val badgeShape = RoundedCornerShape(dpOf(AttachmentMotion.FILE_BADGE_RADIUS_PX))
    Box(
        modifier
            .size(dpOf(AttachmentMotion.TILE_PX))
            .clip(shape)
            .background(if (pressed) FileCardPressedFill else Color.Transparent)
            .border(dpOf(AttachmentMotion.FILE_BORDER_PX), FileCardBorder, shape)
    ) {
        if (type.isNotBlank()) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(
                        x = dpOf(AttachmentMotion.FILE_BADGE_LEFT_PX),
                        y = dpOf(AttachmentMotion.FILE_BADGE_TOP_PX),
                    )
                    .size(
                        width = dpOf(AttachmentMotion.FILE_BADGE_W_PX),
                        height = dpOf(AttachmentMotion.FILE_BADGE_H_PX),
                    )
                    .clip(badgeShape)
                    .border(dpOf(AttachmentMotion.FILE_BADGE_BORDER_PX), FileBadgeBorder, badgeShape)
                    .testTag(badgeTag),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    type,
                    color = AttachmentInk,
                    fontFamily = InterTight,
                    fontSize = 11.sp,
                    letterSpacing = 1.0.sp,
                    maxLines = 1,
                )
            }
        }
        Text(
            name.substringBeforeLast('.'),
            color = Color.White,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = AttachmentMotion.FILE_NAME_SIZE_SP.sp,
            lineHeight = composerDpFromPx(AttachmentMotion.FILE_NAME_LINE_HEIGHT_PX).sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(
                    x = dpOf(AttachmentMotion.FILE_NAME_SIDE_PX),
                    y = dpOf(AttachmentMotion.FILE_NAME_TOP_PX),
                )
                .width(dpOf(AttachmentMotion.TILE_PX - AttachmentMotion.FILE_NAME_SIDE_PX * 2f))
                .testTag(nameTag),
        )
    }
}

@Composable
private fun VideoSpinner(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "attachment video spinner")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "attachment spinner angle",
    )
    Canvas(modifier) {
        // ROUND 11 ITEM 2: a THIN ring (5 px on the owner's 72 px spinner; it was ~8 px).
        val stroke = size.minDimension * 0.07f
        drawArc(
            color = Color.White,
            startAngle = angle,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** Our own filled play triangle: a video tile with no first frame yet (or none decodable). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOwnPlayGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.22f, h * 0.10f)
        lineTo(w * 0.86f, h * 0.50f)
        lineTo(w * 0.22f, h * 0.90f)
        close()
    }
    drawPath(path, color.copy(alpha = 0.85f))
}

/** Our own small picture glyph for an image whose bitmap could not be decoded. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOwnImageGlyph(color: Color) {
    val w = size.width
    val h = size.height
    drawRoundRect(
        color = color,
        topLeft = Offset(w * 0.08f, h * 0.16f),
        size = Size(w * 0.84f, h * 0.68f),
        cornerRadius = CornerRadius(w * 0.10f),
        style = Stroke(width = w * 0.07f),
    )
    drawCircle(color = color, radius = w * 0.08f, center = Offset(w * 0.36f, h * 0.40f))
    val path = Path().apply {
        moveTo(w * 0.18f, h * 0.74f)
        lineTo(w * 0.40f, h * 0.52f)
        lineTo(w * 0.56f, h * 0.68f)
        lineTo(w * 0.68f, h * 0.58f)
        lineTo(w * 0.84f, h * 0.74f)
    }
    drawPath(path, color, style = Stroke(width = w * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Our own document glyph: a sheet with a folded corner and three writing lines. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOwnFileGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = w * 0.075f
    val path = Path().apply {
        moveTo(w * 0.22f, h * 0.08f)
        lineTo(w * 0.60f, h * 0.08f)
        lineTo(w * 0.80f, h * 0.28f)
        lineTo(w * 0.80f, h * 0.92f)
        lineTo(w * 0.22f, h * 0.92f)
        close()
    }
    drawPath(path, color, style = Stroke(width = stroke, join = StrokeJoin.Round))
    drawLine(color, Offset(w * 0.60f, h * 0.08f), Offset(w * 0.60f, h * 0.28f), strokeWidth = stroke)
    drawLine(color, Offset(w * 0.60f, h * 0.28f), Offset(w * 0.80f, h * 0.28f), strokeWidth = stroke)
    for (i in 0 until 3) {
        val y = h * (0.48f + i * 0.14f)
        drawLine(color, Offset(w * 0.34f, y), Offset(w * 0.68f, y), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
