# ROUND 11 CAUSE LOG (owner, 2026-12-25)

Written BEFORE each fix (items 2-4) and from the pre-fix code read on disk (item 1). Every cause below
was read from the code before it was changed.

## 1. REMOVE ANIMATION — the remaining thumbnail dropped out and rose from below

Cause (read in `ui/ComposerAttachmentStrip.kt`): the row rendered its tiles with
`attachments.forEachIndexed { index, attachment -> AttachmentTile(...) }` and NO `key(attachment.id)`.
Inside `AttachmentTile`, the entrance effect was keyed `LaunchedEffect(attachment.id, animateEntrance,
delayMs)` and `delayMs` is derived from the tile's INDEX (`newOrder = attachments.take(index).count { it
.id !in settledIds }`). When one of two attachments was removed, the survivor's index changed, so its
`delayMs` changed, the effect RESTARTED, `scale` snapped back to 0.65 and the tile flew in from the +
disc again — the owner's "drop out and rise from below". The round-5/9 remove table also did not match
the owner's new timings: a middle tile vanished instantly with only a fading X while the others began
shifting at 0 ms (old `SHIFT_MS = 165`); the last tile shrank toward its TOP-LEFT over 100 ms with its X
fading concurrently over 200 ms and the box shrinking over 297 ms. The last-tile ghost was anchored to
the CARD TOP, so as the composer's top edge descended the shrinking tile was carried downward across the
text row and the buttons; and the composer card is a Material3 `Surface`, whose `surface` modifier ends in
`.clip(shape)` (`scratch-ce/m3-src/commonMain/androidx/compose/material3/Surface.kt:462`), so pinning the
ghost inside the card would simply clip it.

Fix: tiles are keyed by attachment id and the entrance effect is keyed on the id only, so the survivor
is never re-created/re-flown; the remove table becomes the owner's: 0..130 ms tile shrinks to 0 about the
X centre (pivot = 214,50 in the 264 px tile), 130..230 ms the X shrinks to 0 over 100 ms, 170..380 ms
the right-hand tiles slide left one slot (210 ms, horizontal only), last item: same shrink while the
composer height animates down over 300 ms. The removed tile + X ghost is drawn by a new
`ComposerAttachmentRemovalGhost` as a SIBLING of the card in VoiceComposer (outside the clip) and is
pinned to its old screen position (`translationY = boxHeightNow - heightAtRemovalStart`), so it never
travels down through the text or buttons.

## 2. ADD ANIMATION AND LOADING — new thumbnails flew in from below; loading video was a grey tile with a play triangle

Cause (read in `ui/ComposerAttachmentStrip.kt` and `ui/ChatScreen.kt`): every new tile started at 65 %
size at the + disc (`startOffsetX/Y` computed from `boxHeightPx - 231.5`, `enterScaleSpec` 65/90/99/100 %
at 33 ms steps) and flew up-right to its slot, crossing the "Ask Gratis" area; a second new tile waited
33 ms. That is the fly the owner wants gone. For a video still loading, `AttachmentThumbnail` drew a
plain dark tile with a play triangle when `bitmap == null`, drew only a spinner while `videoLoading`, and
HID the duration chip while loading (`if (!attachment.videoLoading && ...)`). `ChatScreen` also read
duration + first frame in ONE IO step and published them together at the end, so no duration was
available while loading. Fix: remove the add fly (a new tile is laid out directly in its slot and only
moves with the composer card as the card grows upward); a loading video shows its first frame if ready,
its duration chip if known, and a thin ring spinner in the centre, with no play-triangle placeholder. The
loader publishes the duration first (fast metadata read) and the frame as soon as it is decoded.

## 3. SENT VIDEO — the message showed a grey "Video 0:20" card

Cause (read in `ui/ChatScreen.kt`, `MessageAttachmentsRow`): the bitmap was loaded only for images
(`if (!isImage) null else attachmentStore.readAny(...)`). For a video with no decoded bitmap the row
always fell into its text fallback: a play triangle, the word "Video", and the duration ("Video 0:20") on
a dark square. The first frame was never read for a sent video, so the card was the only thing it could
draw. Fix: load the video's first frame from the stored private file (MediaMetadataRetriever, off the
main thread; the JVM test seam `videoInfoOverride` supplies a frame because Robolectric has no decoder),
draw it in the same 264 x 264 / 44 px-corner tile as a sent image with a duration chip bottom-left, and
keep the existing tap → video preview.

## 4. VIDEO PREVIEW — the old bottom sheet did not match the owner's measurements

Cause (read in `ui/AttachmentPreview.kt`, `PagePreview` / `VideoBody`): the page was a Dialog whose top
was y=60 (not 126), header 150 px tall (not ending at y=302), X was a 99 px tappable circle at the far
left (owner: centre 105,231, 45 px glyph), title was 16.sp in a weight-1 Row (owner: centre y=231, 1.1x),
share was our three-dot glyph (owner: tray + up arrow, 50 px, centre 975,231); the play circle was 160 px
(owner: 175 px, centre 540,1208); the video area was `weight(1f)` between header and a bottom Column
(owner: y 302..2114, contain-fit, black sides); the time pill / fullscreen / seek bar sat in that bottom
Column instead of OVER the video (owner: time text left 78 / centre y 1916 / 1.3x, fullscreen centre
980,1916 / 50 px, seek thumb 39 px at centre y 2048 with track x 30..1041 and the thumb starting at
x=44); Download was a full-width pill (owner: x 333..747, y 2159..2311, arrow icon + "Download", 1.08x);
the player auto-started on prepared (`setOnPreparedListener { ... start(); playing = true }`); the sheet
slid in 200 ms but closed in 100 ms over a scrim alpha `0.45 * (1 - slide)` (the owner wants 200 ms both
ways and a fully opaque sheet, no see-through fade). Fix: a new in-window opaque video sheet with the
owner's exact px geometry, drawn in the activity window (like the round-10 image preview) so the footer
to y=2400 is never under a separate window's frame; opens paused; 200 ms up and 200 ms down; time,
fullscreen and seek are overlaid on the video; Download is the owner's 414 x 152 px button at
x 333..747, y 2159..2311.
