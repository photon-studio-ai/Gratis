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
// ADD (round 5, still here in item 1): a new tile flies from the + up to its slot; round 11 item 2
// replaces that with "appear directly in the slot".
package com.gratis.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

/**
 * The row itself: 264 px tall, sideways-scrolling, placed by VoiceComposer 21 px from the box's left and
 * 22 px from its top. [settledIds] are the attachments that were already present when the composer first
 * appeared (a restored draft, a test that starts with items): they do not replay the add fly. A second
 * new tile waits one 33 ms frame after the first (round 5 add; replaced by round 11 item 2).
 *
 * ROUND 11 ITEM 1: every tile is wrapped in `key(attachment.id)`, so Compose keeps the same node when
 * the list changes. The removed thumbnail and its X are NOT drawn here any more: VoiceComposer draws
 * [ComposerAttachmentRemovalGhost] outside the clipping card so the shrink can stay at its old screen
 * position while the composer's top edge descends.
 */
@Composable
internal fun ComposerAttachmentStrip(
    attachments: List<ComposerAttachment>,
    settledIds: Set<String>,
    boxHeightPx: Float,
    removal: AttachmentRemovalEvent?,
    onRemove: (ComposerAttachment) -> Unit,
    onPreview: (ComposerAttachment) -> Unit = {},
    modifier: Modifier = Modifier,
    testTag: String = "attachment_strip",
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

    // The strip fills the whole card so a thumbnail flying in from the + is never clipped at the row's
    // own edge; the scroll viewport is the whole card, so only the card's own edges clip, and the row
    // still scrolls sideways.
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
                    // its animation state when a neighbour is removed, so it can never be re-created and
                    // re-fly from below.
                    key(attachment.id) {
                        val newOrder = attachments.take(index).count { it.id !in settledIds }
                        val isNew = attachment.id !in settledIds
                        val delayMs = if (isNew) newOrder * AttachmentMotion.FRAME_MS else 0
                        val slotShift = if (removal != null && !removal.wasLast && index >= removal.index) {
                            AttachmentMotion.SLOT_PITCH_PX * (1f - shift.value)
                        } else {
                            0f
                        }
                        AttachmentTile(
                            attachment = attachment,
                            slotLeftPx = AttachmentMotion.TILE_LEFT_PX + AttachmentMotion.slotLeftPx(index),
                            animateEntrance = isNew,
                            delayMs = delayMs,
                            // ROUND 5 ITEM 5: the start is the + disc's centre: 77 px from the box's left,
                            // and 77.5 px above the box's bottom (the box grows upward, so the + is a
                            // function of the current box height: centre y = boxHeight - 77.5; the tile's
                            // layout centre is 22 + 132 = 154; so the offset is boxHeight - 231.5).
                            startOffsetX = AttachmentMotion.PLUS_CENTRE_X_PX -
                                (AttachmentMotion.TILE_LEFT_PX + AttachmentMotion.SLOT_PITCH_PX * index +
                                    AttachmentMotion.TILE_PX / 2f),
                            startOffsetY = boxHeightPx - (AttachmentMotion.TILE_TOP_PX + AttachmentMotion.TILE_PX / 2f) -
                                AttachmentMotion.PLUS_CENTRE_FROM_BOTTOM_PX,
                            shiftPx = slotShift,
                            onRemove = onRemove,
                            onPreview = onPreview,
                            dpOf = dpOf,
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
    val tileScale = remember(token) { Animatable(1f) }
    val xScale = remember(token) { Animatable(1f) }
    // The card's height on the frame the removal begins. The card's top sits at bottom - boxHeightPx,
    // so as the height shrinks the root Box's top moves DOWN by (heightAtStart - boxHeightNow);
    // translating the ghost the other way keeps it fixed on screen.
    val startHeightPx = remember(token) { boxHeightPx }
    LaunchedEffect(token) {
        launch { tileScale.animateTo(0f, AttachmentMotion.removeTileSpec()) }
        launch {
            delay(AttachmentMotion.REMOVE_X_DELAY_MS.toLong())
            xScale.animateTo(0f, AttachmentMotion.removeXSpec())
        }
    }
    val pinY = boxHeightPx - startHeightPx
    val slotLeft = AttachmentMotion.TILE_LEFT_PX + ev.index * AttachmentMotion.SLOT_PITCH_PX
    val xCentreX = slotLeft + AttachmentMotion.TILE_PX - AttachmentMotion.REMOVE_CENTRE_INSET_PX
    val xCentreY = AttachmentMotion.TILE_TOP_PX + AttachmentMotion.REMOVE_CENTRE_INSET_PX
    val pivotX = (AttachmentMotion.TILE_PX - AttachmentMotion.REMOVE_CENTRE_INSET_PX) / AttachmentMotion.TILE_PX
    val pivotY = AttachmentMotion.REMOVE_CENTRE_INSET_PX / AttachmentMotion.TILE_PX

    Box(modifier.graphicsLayer { translationY = pinY }) {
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
        val xs = xScale.value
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
    animateEntrance: Boolean,
    delayMs: Int,
    startOffsetX: Float,
    startOffsetY: Float,
    shiftPx: Float,
    onRemove: (ComposerAttachment) -> Unit,
    onPreview: (ComposerAttachment) -> Unit,
    dpOf: (Float) -> Dp,
) {
    // ROUND 5: the fly-in (scale 0.65 -> 0.90 -> 0.99 -> 1.00 at 33 ms steps), kept by round 11 item 1
    // for genuinely NEW attachments only. A settled tile is at rest already.
    val scale = remember(attachment.id) { Animatable(if (animateEntrance) 0.65f else 1f) }
    val xAlpha = remember(attachment.id) { Animatable(if (animateEntrance) 0f else 1f) }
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
    // ROUND 11 ITEM 1: keyed on the ID ONLY. It used to be keyed on delayMs too, so removing a
    // neighbour changed this tile's index/delay, restarted the effect and made the remaining tile "drop
    // out and rise from below" again. The entrance now runs at most ONCE per attachment, when it is
    // created.
    LaunchedEffect(attachment.id) {
        if (animateEntrance) {
            scale.snapTo(0.65f)
            xAlpha.snapTo(0f)
            scale.animateTo(1f, AttachmentMotion.enterScaleSpec(delayMs))
        }
    }
    LaunchedEffect(attachment.id) {
        if (animateEntrance) {
            xAlpha.animateTo(1f, AttachmentMotion.xFadeSpec(delayMs))
        }
    }
    val fly = ((scale.value - 0.65f) / 0.35f).coerceIn(0f, 1f)
    Box(
        Modifier
            .offset(x = dpOf(slotLeftPx), y = dpOf(AttachmentMotion.TILE_TOP_PX))
            .size(dpOf(AttachmentMotion.TILE_PX))
            .graphicsLayer {
                val s = scale.value
                scaleX = s
                scaleY = s
                translationX = startOffsetX * (1f - fly) + shiftPx
                translationY = startOffsetY * (1f - fly)
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
            // ROUND 5 ITEM 4: tapping the thumbnail (anywhere but the X, which is a child and consumes
            // its own tap) opens the preview; the shared press state gives the tap its visible response.
            .gratisTap(onClick = { previewTap() })
            .testTag("attachment_tile_${attachment.id}")
    ) {
        AttachmentThumbnail(attachment, dpOf)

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
        // it (132 px), which stays inside the tile at the top and goes 13 px past the left edge - the
        // tile is clipped by nothing but the card, so the whole target is reachable.
        val removeR = AttachmentMotion.REMOVE_CIRCLE_PX / 2f
        val circleLeftPx = AttachmentMotion.TILE_PX - AttachmentMotion.REMOVE_CENTRE_INSET_PX - removeR
        val circleTopPx = AttachmentMotion.REMOVE_CENTRE_INSET_PX - removeR
        Box(
            Modifier
                .offset(x = dpOf(circleLeftPx + removeR - 66f), y = dpOf(circleTopPx + removeR - 66f))
                .size(dpOf(132f))
                .graphicsLayer { alpha = xAlpha.value }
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
) {
    Box(
        Modifier
            .size(dpOf(AttachmentMotion.TILE_PX))
            .clip(RoundedCornerShape(dpOf(AttachmentMotion.TILE_RADIUS_PX)))
            .background(AttachmentTileFill),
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
                val bitmap = attachment.bitmap
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Attached video",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Canvas(Modifier.size(dpOf(64f))) {
                        val w = size.width
                        val h = size.height
                        val path = Path().apply {
                            moveTo(w * 0.18f, h * 0.10f)
                            lineTo(w * 0.86f, h * 0.50f)
                            lineTo(w * 0.18f, h * 0.90f)
                            close()
                        }
                        drawPath(path, AttachmentInk.copy(alpha = 0.55f))
                    }
                }
                if (attachment.videoLoading) {
                    VideoSpinner(
                        Modifier
                            .align(Alignment.Center)
                            .size(dpOf(72f))
                            .testTag("attachment_video_spinner_${attachment.id}"),
                    )
                }
                val label = attachment.durationLabel
                if (!attachment.videoLoading && !label.isNullOrBlank()) {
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
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.layout.Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        // ROUND 5 ITEM 2: the file tile is the same 264 px square with the file's name
                        // and type (the small document glyph was dropped - the owner asked for name and
                        // type; the square itself is the file).
                        Text(
                            attachment.name,
                            color = AttachmentInk,
                            fontFamily = InterTight,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("attachment_file_name_${attachment.id}"),
                        )
                        if (attachment.typeLabel.isNotBlank()) {
                            Text(
                                attachment.typeLabel,
                                color = AttachmentMuted,
                                fontFamily = InterTight,
                                fontSize = 11.sp,
                                letterSpacing = 1.2.sp,
                                maxLines = 1,
                                modifier = Modifier.testTag("attachment_file_type_${attachment.id}"),
                            )
                        }
                    }
                }
            }
        }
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
        val stroke = size.minDimension * 0.11f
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
