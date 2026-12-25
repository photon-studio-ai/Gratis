// ROUND 4: THE ATTACHMENT ROW IN THE CHAT BOX, AND ITS ADD / REMOVE MOTION.
//
// Geometry is the owner's screen px (1080 x 2400): a 214 px square tile, 40 px corners, 20 px from the
// box's left edge, 24 px from the box's top, 28 px between tiles, 44 px remove circle centred 40 px in
// from the tile's top-right corner, and a sideways-scrolling row. Colours are limited to the sheet's
// own neutral family (#1F1F1F / #2A2A2A) with a light grey remove circle and a dark X.
//
// MOTION (tables in AttachmentMotion, read by the composables AND the timed tests):
//   ADD: a new tile starts at 65 % near the + and flies up-right to its slot: 65/90/99/100 % at 33 ms
//   steps; a second new tile starts one frame later; the box grows upward over ~150 ms; the X fades in
//   after landing.
//   REMOVE (not last): the tile is removed at once; its X shrinks to a dot and fades; the tiles after it
//   slide left 40/62/74/90/100 % at 33 ms steps (165 ms); the box height does not change.
//   REMOVE (last): the last tile shrinks to nothing toward its top-left in 100 ms; its X shrinks to a
//   dot over 200 ms; ChatScreen shrinks the box (and the greeting follows) 7..100 % at 33 ms steps.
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
 * The row itself: 214 px tall, sideways-scrolling, placed by VoiceComposer 20 px from the box's left and
 * 24 px from its top. [settledIds] are the attachments that were already present when the composer first
 * appeared (a restored draft, a test that starts with items): they do not replay the add fly. Everything
 * else flies in once, and a second new tile waits one 33 ms frame after the first.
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

    // Remove motion. One Animatable pair per kind; a new removal token restarts them.
    val shift = remember { Animatable(1f) }
    val ghost = remember { Animatable(1f) }
    val lastContent = remember { Animatable(1f) }
    val lastX = remember { Animatable(1f) }
    val token = removal?.token ?: -1L
    LaunchedEffect(token) {
        val ev = removal ?: return@LaunchedEffect
        // The two animations run CONCURRENTLY, not one after the other: the owner's last-item removal
        // has the tile shrinking over 100 ms and its X over 200 ms at the same time, and the middle-item
        // removal has the X fading over 200 ms while the others slide for 165 ms. (Running them in
        // sequence made the X wait for the slide and finish at ~365 ms - the timed tests caught it.)
        if (ev.wasLast) {
            lastContent.snapTo(0f)
            lastX.snapTo(0f)
            launch { lastContent.animateTo(1f, AttachmentMotion.lastContentSpec()) }
            launch { lastX.animateTo(1f, AttachmentMotion.lastXSpec()) }
        } else {
            shift.snapTo(0f)
            ghost.snapTo(0f)
            launch { shift.animateTo(1f, AttachmentMotion.shiftSpec()) }
            launch { ghost.animateTo(1f, AttachmentMotion.ghostSpec()) }
        }
    }

    // ROUND 5 ITEM 1: the strip fills the whole card (it is drawn first, under the text row and the
    // buttons) so a thumbnail flying in from the + is never clipped at the row's own edge: it starts at
    // the + disc, whose centre is 77.5 px above the card's bottom, and lands at 21 px from the box's
    // left and 22 px from its top. The scroll viewport is the whole card, so only the card's own edges
    // clip; the row still scrolls sideways.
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
                        index = index,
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

                // The removed X, shrinking to a dot and fading. For the last item the tile itself is the
                // ghost (it shrinks toward its top-left) and only the X is drawn here; for a middle item
                // the tile is already gone and the X it is leaving behind fades in its old slot.
                if (removal != null && !removal.wasLast) {
                    val ghostScale = (1f - 0.9f * ghost.value).coerceIn(0.1f, 1f)
                    Box(
                        Modifier
                            .offset(
                                x = dpOf(ghostCentreX(removal.index) - AttachmentMotion.REMOVE_CIRCLE_PX / 2f),
                                y = dpOf(ghostCentreY() - AttachmentMotion.REMOVE_CIRCLE_PX / 2f),
                            )
                            .size(dpOf(AttachmentMotion.REMOVE_CIRCLE_PX))
                            .graphicsLayer {
                                scaleX = ghostScale
                                scaleY = ghostScale
                                alpha = (1f - ghost.value).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                            }
                            .testTag("attachment_ghost_x")
                    ) {
                        RemoveCircle()
                    }
                }
                if (removal != null && removal.wasLast) {
                    val contentScale = (1f - lastContent.value).coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .offset(
                                x = dpOf(AttachmentMotion.TILE_LEFT_PX + removal.index * AttachmentMotion.SLOT_PITCH_PX),
                                y = dpOf(AttachmentMotion.TILE_TOP_PX),
                            )
                            .size(dpOf(AttachmentMotion.TILE_PX))
                            .graphicsLayer {
                                scaleX = contentScale
                                scaleY = contentScale
                                transformOrigin = TransformOrigin(0f, 0f)
                                alpha = if (lastContent.value >= 0.999f) 0f else 1f
                            }
                            .testTag("attachment_last_shrink")
                    ) {
                        AttachmentThumbnail(removal.attachment, dpOf)
                    }
                    val xScale = (1f - 0.9f * lastX.value).coerceIn(0.1f, 1f)
                    Box(
                        Modifier
                            .offset(
                                x = dpOf(ghostCentreX(removal.index) - AttachmentMotion.REMOVE_CIRCLE_PX / 2f),
                                y = dpOf(ghostCentreY() - AttachmentMotion.REMOVE_CIRCLE_PX / 2f),
                            )
                            .size(dpOf(AttachmentMotion.REMOVE_CIRCLE_PX))
                            .graphicsLayer {
                                scaleX = xScale
                                scaleY = xScale
                                alpha = (1f - lastX.value).coerceIn(0f, 1f)
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                            }
                            .testTag("attachment_last_x")
                    ) {
                        RemoveCircle()
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentTile(
    attachment: ComposerAttachment,
    index: Int,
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
    // The fly-in: scale 0.65 -> 0.90 -> 0.99 -> 1.00 at 33 ms steps. A settled tile is at rest already.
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
    LaunchedEffect(attachment.id, animateEntrance, delayMs) {
        if (animateEntrance) {
            scale.snapTo(0.65f)
            xAlpha.snapTo(0f)
            scale.animateTo(1f, AttachmentMotion.enterScaleSpec(delayMs))
        }
    }
    LaunchedEffect(attachment.id, animateEntrance, delayMs) {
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

/** The removed X's old slot centre: 50 px in from the tile's top and right edges. */
private fun ghostCentreX(index: Int): Float =
    AttachmentMotion.TILE_LEFT_PX + index * AttachmentMotion.SLOT_PITCH_PX +
        AttachmentMotion.TILE_PX - AttachmentMotion.REMOVE_CENTRE_INSET_PX

private fun ghostCentreY(): Float =
    AttachmentMotion.TILE_TOP_PX + AttachmentMotion.REMOVE_CENTRE_INSET_PX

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
