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

## OUTCOMES (written after the fixes, 2026-12-27)

Every item was committed on its own commit; the causes above were logged before items 2-4 were fixed and
from the pre-fix code read on disk for item 1.

| item | commit | CI run | result |
|---|---|---|---|
| 1 REMOVE ANIMATION | `2e8dc5b` | `51877655496` (push) | SUCCESS 432 total / 431 pass / 0 fail / 1 old skip |
| 2 ADD + VIDEO LOADING | `cbab478` | `51879761823` (workflow_dispatch on branch `round11-item2`) | SUCCESS 433 / 432 / 0 / 1 |
| 3 SENT VIDEO | `369d614` | `51879756819` (push) | SUCCESS 434 / 433 / 0 / 1 |
| 4 VIDEO PREVIEW | `7c92839` | `52068963220` (push) | SUCCESS 438 / 437 / 0 / 1; golden 0/280,800 |
| docs | this commit | — (markdown is paths-ignored) | — |

### What changed after the first CI tries (and why)

- **Item 1, run `51875380538`** failed to compile the new test (`samples.indices` on an `Int`); fixed and
  the item-1 commit amended. **Run `51876038210`** then failed 3 of the new remove tests: the old approach
  snapped state inside the effect (one frame at the previous state) and the tile's visible colour is
  covered by the X before its scale reaches 0. The fix was to remember the shift/ghost state PER REMOVAL
  TOKEN and to publish the two ghost scales (`AttachmentGhostTileScaleKey` / `AttachmentGhostXScaleKey`);
  the tests then measure the exact 0..130 / 130..230 / 170..380 timings and the fixed-screen pivot.
- **Item 2, runs `51879761823` / `51879756819`**: the first version published the frame and the bytes
  together, so a loading tile never had a frame to show. The loader now runs three phases — duration
  (chip), first frame (shown while the thin spinner is still turning), bytes (done). A second add test
  needed one frame after adding a tile that has no animation (the held clock had not drawn it).
- **Item 3**: no app changes after its first push; the only failure in `51878827668` was the item-2 add
  test above, fixed in `cbab478` before the item-3 commit was re-based onto it.
- **Item 4, run `52067081690`** failed to compile: the new test used `click(Offset(...))` without
  `import androidx.compose.ui.test.click`. **Run `52067641894`** then failed two new tests because
  Roborazzi captures taken while the sheet was live disturbed the test clock (the sheet had not started
  sliding at 96 ms; the play node was gone after a 1 s idle). The tests now sample the sheet's top over
  frames (the animation's start is derived from the data like the composer tests), do the paused check
  before any capture, and test opacity in its own test captured at a mid-slide frame; the review
  screenshot is captured at the end. **Run `52068963220`** passed all 438 tests.

### Decisions recorded (rule 45)

- **Seek thumb "starts at x=44"** is read literally as the thumb's LEFT edge at 0 % (the owner gave
  "centre y=2048" for the vertical but "starts at x=44" for the horizontal; the track starts at 30, so the
  thumb begins 14 px inside it). Symmetric at 100 %: the thumb's right edge is 14 px inside the track's
  right end (x=1027), its left edge 988, so its 39 px centre travels 63.5..1007.5. The tap mapping stays the
  full track 30..1041. If the owner meant the thumb's CENTRE at x=44, only `thumbLeftStart` changes.
- **Video preview window:** moved from a Dialog to the activity window (like the round-10 image preview) so
  the footer to y=2400 is never under a separate window's frame and the slide has no see-through scrim.
  Fullscreen, not detailed by the owner, keeps its old behaviour: sheet fills 0..2400, header hidden,
  footer stays at 2159..2311.
- **Video bytes:** still sent to NO model; the chat writes the honest note for every model (unchanged).
