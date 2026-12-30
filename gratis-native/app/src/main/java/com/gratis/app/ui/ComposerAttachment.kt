// ROUND 4 (owner, 2026-12-24): ATTACHMENTS IN THE CHAT BOX.
//
// One attachment as the chat box holds it before sending: a photo, a video or a file. The row, the
// remove button, and the add/remove motion live here and in ComposerAttachmentStrip.kt; ChatScreen owns
// the list and VoiceComposer lays the box out around it. Every number is the owner's screen px
// (1080 x 2400, 1 dp = 2.75 px): a 214 px square tile, 40 px corners, 20 px from the box's left, 24 px
// from its top, 28 px between tiles, a 44 px remove circle centred 40 px in from the tile's top-right
// corner, and 270 px of extra box height.
package com.gratis.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.KeyframesSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsPropertyKey
import java.io.File

enum class ComposerAttachmentKind { IMAGE, VIDEO, FILE }

data class ComposerAttachment(
    val id: String,
    val kind: ComposerAttachmentKind,
    val name: String,
    val mimeType: String,
    val bytes: ByteArray? = null,
    val bitmap: ImageBitmap? = null,
    /** "TXT", "PDF", "Image", ... - the type line a file square shows under its name. */
    val typeLabel: String = "",
    val durationMs: Long? = null,
    /** "0:25" for a video, formatted once when its metadata is read. */
    val durationLabel: String? = null,
    /** UTF-8 text of a text file, so the sent message can carry the file's content. */
    val textContent: String? = null,
    /** True while a video's frame/duration are still being read: the tile shows a white spinning arc. */
    val videoLoading: Boolean = false,
    // ROUND 12 ITEM 1 (owner, 2026-12-27): a video is kept by REFERENCE, never as bytes. `uri` is the
    // picker's content URI (persisted when Android allows it) or the app's own FileProvider URI for a
    // recorded clip; the thumbnail, the duration and playback read straight from it.
    val uri: android.net.Uri? = null,
    // ROUND 12 ITEM 1: a picked photo's ORIGINAL, stream-copied into private staging (not into memory).
    // It is kept for the preview and moved into the chat folder at send; `bytes` holds the downscaled
    // JPEG (long side <= 2048, rotation applied) that a model that accepts images receives.
    val originalFile: File? = null,
) {
    // ByteArray in a data class uses identity equality; the list is always replaced wholesale, never
    // compared member-by-member, so the generated equals is never the thing that decides an animation.
    fun sameItem(other: ComposerAttachment): Boolean = id == other.id && kind == other.kind && name == other.name
}

/**
 * ROUND 11 ITEM 1: the remove ghost's current scales, published on its nodes so the timed tests can read
 * the exact 0..130 ms thumbnail shrink and 130..230 ms X shrink even though the X covers the last few
 * pixels of the collapsing thumbnail.
 */
internal val AttachmentGhostTileScaleKey = SemanticsPropertyKey<Float>("AttachmentGhostTileScale")
internal val AttachmentGhostXScaleKey = SemanticsPropertyKey<Float>("AttachmentGhostXScale")
/** ROUND 21 ITEM 3: the card and X fade together with the shrink (1 .. 0 over the same 130 ms). */
internal val AttachmentGhostTileAlphaKey = SemanticsPropertyKey<Float>("AttachmentGhostTileAlpha")
internal val AttachmentGhostXAlphaKey = SemanticsPropertyKey<Float>("AttachmentGhostXAlpha")

/** One remove event, handed to the strip so its ghost/shift animation runs once per tap. */
data class AttachmentRemovalEvent(
    val token: Long,
    val attachment: ComposerAttachment,
    val index: Int,
    val wasLast: Boolean,
)

/** ROUND 16 ITEM C (owner, 2026-12-28): the file card's entrance and its X fade, published for tests. */
internal val AttachmentEnterScaleKey = SemanticsPropertyKey<Float>("AttachmentEnterScale")
internal val AttachmentRemoveAlphaKey = SemanticsPropertyKey<Float>("AttachmentRemoveAlpha")
/**
 * ROUND 18 ITEM 2: returns true while the FILE card is pressed (its fill turns grey). A lambda, so a
 * test reads the LIVE press state (like SheetRowSweepKey), not a value cached at the last composition.
 */
internal val AttachmentFilePressedKey = SemanticsPropertyKey<() -> Boolean>("AttachmentFilePressed")

/**
 * The owner's motion tables for attachments, in one place so the composables and the timed tests read
 * the SAME numbers.
 *
 * ADD (E): each thumbnail starts near + at 65 % and flies up-right: 65, 90, 99, 100 % size at 33 ms
 * steps; a second thumbnail starts one frame later (33 ms). The box grows upward in the same frames
 * (about 150 ms). The X fades in after landing (100 -> 180 ms).
 * REMOVE, not last (F): the thumbnail is gone at once; its X shrinks to a dot and fades; the others
 * slide left 40, 62, 74, 90, 100 % at 33 ms steps (165 ms); box height unchanged.
 * REMOVE, last (F): the thumbnail shrinks to nothing toward its top-left in 100 ms; its X shrinks to a
 * dot over 200 ms; the box (and the greeting) shrinks 7, 27, 41, 63, 79, 90, 96, 99, 100 % at 33 ms
 * steps (297 ms).
 */
internal object AttachmentMotion {
    // ROUND 5 ITEM 1/2 (owner, 2026-12-24): the owner's three-row box. One line of text with an
    // attachment is 572 px = 287 (the open one-line box) + 285; the thumbnails occupy 22..286 from the
    // box top, the text row is 330..396 (centre 363) and the buttons are 445.5..544.5 (centre 495).
    const val EXTRA_HEIGHT_PX = 285f
    const val TILE_PX = 264f
    const val TILE_GAP_PX = 33f
    const val TILE_LEFT_PX = 21f
    const val TILE_TOP_PX = 22f
    const val TILE_RADIUS_PX = 44f
    const val REMOVE_CIRCLE_PX = 66f
    const val REMOVE_CENTRE_INSET_PX = 50f
    const val SLOT_PITCH_PX = TILE_PX + TILE_GAP_PX
    const val FRAME_MS = 33
    // ROUND 5 ITEM 2: the duration chip is 86 x 52 px, 22 px in from the tile's bottom-left corner.
    const val DURATION_CHIP_W_PX = 86f
    const val DURATION_CHIP_H_PX = 52f
    const val DURATION_CHIP_INSET_PX = 22f
    // ROUND 11 ITEM 2 (owner, 2026-12-25): THE ADD. New thumbnails no longer fly in from below/over the
    // greeting. A new tile is laid out DIRECTLY in its own slot and only moves with the composer card as
    // the card grows upward over 150 ms. `addBoxSpec` is the card's own growth; there is no per-tile
    // entrance scale or translation any more.
    const val ADD_BOX_MS = 150

    // ROUND 16 ITEM C (owner, 2026-12-28): a FILE card scales up from small at its bottom-left in
    // ~170 ms, then its X fades in (100 ms). Photo / video adding is unchanged.
    const val FILE_ENTER_MS = 170
    const val FILE_ENTER_FROM_SCALE = 0.28f
    const val FILE_X_FADE_MS = 100
    /** The file card's own geometry on the owner's screen px. */
    const val FILE_TILE_LEFT_PX = 22f // 22 px inside the box (x=67 with the box at 44)
    const val FILE_TILE_RADIUS_PX = 48f
    const val FILE_BORDER_PX = 2f
    // ROUND 17 ITEM 4: the name starts 22 px from the LEFT edge and its first line sits ~90 px down,
    // BELOW the badge and the X (X bottom is 83 px).
    const val FILE_BADGE_INSET_PX = 22f
    const val FILE_NAME_TOP_PX = 90f
    const val FILE_NAME_SIDE_PX = 22f
    // ROUND 18 ITEM 2 (owner, 2026-12-28): the type badge is a ROUNDED RECTANGLE 83 x 59 px, radius 22
    // (not a circle/oval), at 21 px left and 20 px top; the name is ~10 % smaller (13.5 sp) with a
    // 51 px line height; pressing the card lights it grey.
    const val FILE_BADGE_W_PX = 83f
    const val FILE_BADGE_H_PX = 59f
    const val FILE_BADGE_RADIUS_PX = 22f
    const val FILE_BADGE_LEFT_PX = 21f
    const val FILE_BADGE_TOP_PX = 20f
    const val FILE_BADGE_BORDER_PX = 1.5f
    const val FILE_NAME_SIZE_SP = 13.5f
    const val FILE_NAME_LINE_HEIGHT_PX = 51f

    // ROUND 21 ITEM 3 (owner, 2026-12-30): REMOVE. The owner's table, shared by the composables and the
    // timed tests so both read the SAME numbers:
    //   0..130 ms    the removed CARD and its X shrink AND FADE together to 0 in one beat;
    //   130..270 ms  box height, text and buttons animate in ONE smooth motion to the new size;
    //   170..380 ms  remaining thumbnails slide LEFT one slot (horizontal only, unchanged).
    // The old two-beat X (130..230 ms after the card was already gone) is what left the X floating alone
    // above the box; now the X shares the card's own 130 ms clock and alpha.
    const val REMOVE_TILE_MS = 130
    const val REMOVE_X_DELAY_MS = 0
    const val REMOVE_X_MS = 130
    const val REMOVE_SHIFT_DELAY_MS = 170
    const val REMOVE_SHIFT_MS = 210
    const val REMOVE_BOX_START_MS = 130
    const val REMOVE_LAST_BOX_MS = 140
    // The removal EVENT (slot layout + survivor shift) must outlive the 380 ms shift; the ghost has
    // already faded to scale 0 at 130 ms, so it draws nothing during the remaining time.
    const val REMOVE_EVENT_CLEAR_MS = 400

    /** 0 -> 1 while the box grows; 0 at 0 ms, 100 % by 132 ms, held to 150 ms (about 150 ms). */
    fun addBoxSpec(): KeyframesSpec<Float> = keyframes {
        durationMillis = ADD_BOX_MS
        0f at 0
        (EXTRA_HEIGHT_PX * 0.70f) at 33
        (EXTRA_HEIGHT_PX * 0.92f) at 66
        (EXTRA_HEIGHT_PX * 0.99f) at 99
        EXTRA_HEIGHT_PX at 132
        EXTRA_HEIGHT_PX at ADD_BOX_MS
    }

    /** 0 % at 0 ms, then 70, 92, 99, 100 % at 33 ms steps (about 150 ms). */
    fun addBoxFractionAt(ms: Int): Float {
        if (ms <= 0) return 0f
        val frames = intArrayOf(33, 66, 99, 132, 165, 198, 231, 264, 297)
        val fractions = floatArrayOf(0.70f, 0.92f, 0.99f, 1f, 1f, 1f, 1f, 1f, 1f)
        for (i in frames.indices) if (ms <= frames[i]) return fractions[i]
        return 1f
    }

    /** ROUND 11 ITEM 1: the removed thumbnail's scale, 1 -> 0 over 130 ms about its X button centre. */
    fun removeTileSpec(): TweenSpec<Float> =
        tween(durationMillis = REMOVE_TILE_MS, easing = FastOutSlowInEasing)

    /** ROUND 21 ITEM 3: its X button shares the card's 130 ms shrink/fade clock. */
    fun removeXSpec(): TweenSpec<Float> =
        tween(durationMillis = REMOVE_X_MS, easing = FastOutSlowInEasing)

    /** ROUND 11 ITEM 1: 0 -> 1 over 210 ms starting 170 ms after the removal (one slot, horizontal). */
    fun shiftSpec(): TweenSpec<Float> =
        tween(durationMillis = REMOVE_SHIFT_MS, easing = FastOutSlowInEasing)

    /** ROUND 21 ITEM 3: after the 130 ms card/X beat, the box shrinks in 140 ms (done at 270 ms). */
    fun lastBoxSpec(): TweenSpec<Float> =
        tween(durationMillis = REMOVE_LAST_BOX_MS, easing = FastOutSlowInEasing)

    /** "0:25" from a duration in milliseconds; 25 s -> 0:25, 65 s -> 1:05. */
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%d:%02d".format(minutes, seconds)
    }

    /** The index-only slot x of a tile, in px from the strip's left edge. */
    fun slotLeftPx(index: Int): Float = index * SLOT_PITCH_PX
}
