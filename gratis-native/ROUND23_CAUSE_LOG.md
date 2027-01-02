# ROUND 23 — CAUSES (logged BEFORE each fix)

Owner's order, 2026-01-02: polish pass from two screen recordings. Screen 1080x2400, dp = px/2.7.
"Change ONLY what is listed; everything else is LOCKED. An empty diff means FAILED. Log the cause
before fixing each bug. Do the parts in order, one commit per item."

## PART 1 — MD FILE PREVIEW

### 1.1 — every preview font size x0.90, weight 400 body/header (500 max headings), colour #ECECEC

CAUSE (logged before the fix):
- `MarkdownContent.kt` still carried the round-20 size table (`PREVIEW_BODY_SIZE_SP = 18.19f`,
  `PREVIEW_H1_SIZE_SP = 26.55f`, `PREVIEW_H2_SIZE_SP = 21.82f`, body tracking 0.20 sp) and the file
  header name in `AttachmentPreview.kt` was 17.82 sp with tracking 0.40 sp. On the owner's phone the
  rendered probes measured 812 / 802 / 516 px — about 10 % bigger than the JVM probes (733 / 714 /
  466), consistent with a 1.1 system font scale on the owner's device. That is why the owner asks for
  x0.90 on every size; the JVM probe widths are therefore expected to be 0.90 of the round-20 ones
  (733/714/466/548 -> 660/643/419/493 px), and the owner's phone probes 812/802/516 -> 730/714/468 as
  the owner wrote.
- The body and the list numbers inherited `LocalContentColor = onBackground` (#FAF8F7), the headings
  and bullet dots used #FFFFFF, and the file header name used PreviewInk (#F0F0EE) — the owner wants
  one ink, #ECECEC, not pure white.

FIX: multiply the four listed sizes by 0.90 (body/bullets 18.19 -> 16.371 sp, H1 26.55 -> 23.895 sp,
H2 21.82 -> 19.638 sp, header name 17.82 -> 16.038 sp), keep the line heights (body 24 sp = 66 px,
H1 31.3 sp, H2 28 sp) and the tracking ratio (body 0.20 -> 0.18 sp; header 0.40 -> 0.36 sp); weight
stays 400 everywhere; add `PreviewTextInk = #ECECEC` and use it for body, bullets, numbers, headings,
header name and code view text.

### 1.2 — preview text selectable in normal AND code view; selection never moves the sheet

CAUSE (logged before the fix):
- Both views render plain `Text` / `Text`-based markdown with NO `SelectionContainer`: a long press
  does nothing, so there is no highlight, no drag handles, no magnifier and no Copy / Select all
  toolbar. The code view (`preview_file_content`) had the same problem.
- `GratisSheetHost`'s stationary-wrapper drag detector consumes the touch-slop change itself and
  never checked whether a child (a text selection drag) had already consumed it, so a selection drag
  starting on the text could also start the sheet drag.

FIX: wrap the rendered markdown column and the code-view text in `SelectionContainer`, with
`LocalTextSelectionColors` provided from OUTSIDE the container (so both the wash and the handles
take it) using the platform blue #4286F4 (owner: "blue highlight"), alpha 0.4 for the wash; add the
child-consumed guard to the wrapper's slop handler (and to the video sheet's root detector) so a
selection drag never starts the sheet drag. Test tags: `preview_file_selectable`,
`preview_code_selectable`; semantics keys `PreviewSelectableKey` / `PreviewSelectionArgbKey`.

### 1.3 — copy button: grey circle press, copy icon shrinks out, GREEN check grows in (~180 ms), text to clipboard, back after 2 s

CAUSE (logged before the fix):
- The copy button was one static Canvas inside `.gratisTap(...)`: its only press feedback was the
  shared 4 % scale + 82 % alpha, there was no grey press circle, no check state, no animation and
  no reset timer. The clipboard write itself was already the real file text
  (`clipboard.setText(AnnotatedString(text ?: ""))`), but nothing showed the copy had happened.

FIX: the copy button becomes one interaction-driven control: a grey circle (#3A3A3A) fades in behind
the icon while pressed (~90 ms, `PreviewCopyPressKey`); on tap the file text goes to the clipboard
and a `copied` flag drives ONE 180 ms progress (`PreviewCopyShownKey`): the copy glyph fades to 0 and
scales 1 -> 0.65 while a #34C759 check fades 0 -> 1 and scales 0.55 -> 1 over the same 180 ms; a
`LaunchedEffect(copied)` resets the flag after 2 s so the copy icon returns.

### 1.4 — code button: its icon becomes a "tT" (text) icon in code view, not a blue </>, same grey circle press

CAUSE (logged before the fix):
- The file-header code toggle always drew the `</>` glyph; in code mode its ink switched to the
  link blue #6CA9EE (`val ink = if (rendered) PreviewInk else Color(0xFF6CA9EE)`). The owner wants
  the code view's button to show a "tT" text icon instead (to go back to the rendered text), in the
  normal header ink, not blue.
- Its press feedback was only the shared `.gratisTap` scale/alpha; the copy button now uses a grey
  circle press (item 1.3), and this button must share it.

FIX: while `rendered` is true the button draws the `</>` glyph; in code view (`rendered` false) it
draws a "tT" text glyph (big T + small t) in PreviewInk — no blue any more. The button gets the same
90 ms grey circle (#3A3A3A) press as the copy button, behind the icon (tag `preview_code_press`),
and publishes the glyph state with `PreviewCodeTextGlyphKey`.

### 1.5 — the `</>` icon is 52 wide x 48 tall (was 53 x 38)

CAUSE (logged before the fix):
- `FILE_CODE_INK_W_PX = 53f` and `FILE_CODE_INK_H_PX = 38f` in `AttachmentPreview.kt` sized the code
  toggle's glyph canvas; the owner measured the icon as "about 36 tall" and wants 52 x 48 visible.
  The glyph path is drawn in fractions of the canvas, so only the two constants change; the stroke
  scales with the height (h * 0.115) and the visible ink fills the canvas edge to edge.

FIX: `FILE_CODE_INK_W_PX = 52f`, `FILE_CODE_INK_H_PX = 48f`; the icon stays centred at (843, 235).
Tests updated: the ink box is measured over a window wide enough for the 52 px glyph and asserts
52 x 48.

## PART 2 — SHEET DRAG (file and video previews)

### 2.1 — scrolling and releasing closes the preview; drags on scrolled text move the sheet; momentum moves it

CAUSE (logged before the fix):
- `GratisSheetHost`'s nested scroll connection (`onPostScroll`) moved the sheet for ANY leftover
  pull-down at the content's top, including the leftover of a FLING (`NestedScrollSource.SideEffect`),
  and the wrapper's drag detector would also start a drag at the slop for any gesture the scrollable
  did not claim. So a scroll that reached the top with momentum moved the sheet; `onPreFling` then
  called `finishDrag(available.y)` with that momentum, which read as a fast flick and CLOSED the
  preview. A drag that started on scrolled text could also take the sheet once the text hit the top
  in the same gesture.
- On the video sheet the root drag detector accepted a drag anywhere (header OR video) and the
  release rule closed on a flick anywhere.

FIX (file sheet, `GratisSheetHost` restricted mode; video sheet, `VideoSheetPreview`):
- The drag permission is decided at TOUCH-DOWN: file sheet — only on the header (sheet y < 210 px) or
  on the content while the scroll position is 0 (`contentAtTop()`); video sheet — only on the header
  (screen y within the sheet's 176 px header band). Any other new drag (scrolled text, video area)
  does not move the sheet.
- Momentum never moves the sheet: `onPostScroll` in restricted mode ignores every source that is
  not a finger drag (`source != NestedScrollSource.Drag`) and every gesture that did not start at
  the content top. A fling that reaches the top therefore stops there.
- The sheet follows the finger 1:1 while held (unchanged geometry: dragTop = startTop + finger
  travel from touch-down, slop added back for a pull-down that starts at the top).
- Release: a short drag SPRINGS BACK; a drag past 50 % of the sheet's height closes; a flick down
  closes ONLY when it started on the header. A flick down on the text at its top springs back.

## PART 3 — VIDEO SEEK BAR AND CONTROLS

### 3.1 — track x 37..1043, centre y 2044, 15 px tall, rounded ends, 2 px black-60 % outline, played part orange, rest see-through

CAUSE (logged before the fix):
- The seek track was the round-11 drawing: x 30..1041 at centre y 2048, 8 px tall, a solid grey
  rest fill (#3A3A38) and no outline. The owner measured the new track at x 37..1043, centre y 2044,
  15 px tall with a 2 px black-60 % outline around the whole track; the unplayed part must be
  see-through (no fill) and only the played part orange.
- The touch strip was 132 px tall centred on the old y=2048 (bottom at 2114 = the footer top); with
  the centre moving to 2044 the strip is made 140 px so its bottom still ends at the footer top.

FIX: `VIDEO_SEEK_TRACK_LEFT_PX = 37f`, `VIDEO_SEEK_TRACK_RIGHT_PX = 1043f`,
`VIDEO_SEEK_CENTRE_Y_PX = 2044f`, `VIDEO_SEEK_TRACK_H_PX = 15f`,
`VIDEO_SEEK_OUTLINE_PX = 2f`, outline colour `Color(0x99000000)` (black 60 %); the track draws the
played part as an orange rounded fill and the outline around the whole rounded track; the rest has
no fill. Thumb travel: left edge at the track's left end (37) at 0 % and right edge at the track's
right end (1043) at 100 %.

### 3.2 — thumb: 41 px circle, orange, 2 px dark outline

CAUSE (logged before the fix):
- `VIDEO_SEEK_THUMB_PX = 39f` and the thumb was a plain orange Box with no outline; its left edge
  started 14 px inside the track's old start (44). The owner measured a 41 px circle with a 2 px
  dark outline.
- With the new track (x 37..1043, item 3.1) the thumb travel is re-derived from the owner's two
  numbers: its LEFT edge sits at the track's left end (x=37) at 0 % and its RIGHT edge sits at the
  track's right end (x=1043) at 100 % — so the left edge travels 37..1002 and the centre 57.5..
  1022.5.

FIX: `VIDEO_SEEK_THUMB_PX = 41f`, `VIDEO_SEEK_THUMB_START_PX = 37f`; the thumb keeps its orange fill
and gets `Modifier.border(2 px, Color(0x99000000), CircleShape)`.

### 3.3 — the seek bar/hand moves every display frame from the player position, interpolating between player updates

CAUSE (logged before the fix):
- `VideoSheetPreview` polled the player every 100 ms with
  `LaunchedEffect(playing) { while (playing) { positionMs = player.currentPosition; delay(100) } }` and
  the displayed position WAS that polled value. The seek bar and the thumb therefore jumped in 100 ms
  steps (about 6-10 px per step on a 25 s clip), while the screen refreshes every ~16 ms.
- The displayed reading is a plain state no test could drive without a decoder (Robolectric has no
  player), so there was no seam to prove a per-frame update.

FIX: keep the 100 ms player sampling, but the DISPLAYED position is now computed on every display
frame: `LaunchedEffect(playing, seekEpoch)` runs a `withFrameNanos` loop that holds the last sampled
player position + the frame clock time at which it was sampled and writes
`baseMs + (now - baseNanos) / 1_000_000` (clamped to the duration) into `positionMs` on every
frame — i.e. linear interpolation at playback speed between player updates, re-synced at each poll.
`seekTo` increments `seekEpoch` so a seek restarts the interpolation from the new position.
Test seam: `LocalPreviewVideoPosition` (a position probe) and `PreviewPositionMsKey` on the seek
strip; `VideoSeekRound23Test` drives the clock frame by frame with a player probe that only changes
every 100 ms and asserts the displayed position moves on every 16 ms frame.

### 3.4 — fullscreen button: dark see-through circle 108 px behind the rounded-corner icon, centre x=981

CAUSE (logged before the fix):
- The fullscreen button was the round-22 `ImageHeaderIconButton`: a bare 50 px corner-bracket glyph
  at centre (980, 1916) with NO surface behind it, so on bright video frames the white corner marks
  sat directly on the picture. The owner measured a dark see-through 108 px circle behind the
  rounded corner icon with the centre at x=981.

FIX: `ImageHeaderIconButton` gets an optional `discPx`/`discColor` pair; the fullscreen call passes
`discPx = 108f` and a black-50 % colour (`Color(0x80000000)`, see-through) drawn as a circle behind
the same 50 px glyph; `VIDEO_FULLSCREEN_CENTRE_X_PX = 981f` (y stays 1916). The disc node is tagged
`preview_fullscreen_disc` for the test.

### 3.5 — Download icon: arrow down with a flat line under it (not a tray), 48 px, 32 px gap to the text

CAUSE (logged before the fix):
- `drawDownloadVector` drew a down arrow INTO A TRAY (a U-shaped tray path around the arrowhead) at
  `VIDEO_DOWNLOAD_ICON_PX = 40f`, and the Row used `Spacer(width = 16 px)` between the icon and the
  "Download" text. The owner wants the plain arrow-with-a-flat-line glyph (no tray walls), a 48 px
  visible icon and a 32 px gap.

FIX: the glyph is redrawn in a 48 px box: a vertical stem + two arrowhead strokes + ONE flat
horizontal line under the arrow (no tray), stroke 5 px, round caps, ink filling the 48 px box;
`VIDEO_DOWNLOAD_ICON_PX = 48f` and `VIDEO_DOWNLOAD_ICON_GAP_PX = 32f` replaces the 16 px spacer.

## PART 4 — "ADD TO CHAT" SHEET

### 4.1 — tapping the Web search switch shows a grey/white SQUARE over it: remove it; only thumb + track animate, ~150 ms; check every switch

CAUSE (logged before the fix, from the owner's first recording):
- Every switch in the app used a bare `Modifier.toggleable(...)` (AddToChatMenu's `AddSwitch`,
  AddToChatSheet's `AddSheetSwitch`, NotificationsScreen's `GratisSwitch`) with NO
  `interactionSource`/`indication`, so Compose's default Material ripple was drawn bounded to the
  toggleable box — a rounded grey/white square overlay flashing over/around the switch when tapped
  (visible in the recording frames at 4.45-4.65 s: a pale square around the switch). The add-menu
  switch also animated its thumb and track over 180 ms, not ~150 ms.

FIX: pass `interactionSource = remember { MutableInteractionSource() }, indication = null` to EVERY
`toggleable` switch in the app (the Web search switch, the older add-sheet switch, the Notifications
switches) so only the thumb slides and the track changes colour — no ripple, no overlay.
`AddSwitch` and `AddSheetSwitch` animate with `tween(150)` (were 180 ms).

### 4.2 — the "Record video" row loses its grey background after a drag or press; all tiles and rows keep their background always

CAUSE (logged before the fix, from the owner's first recording, frame by frame):
- The recording shows the Record video row WITH its #1F1F1F card at rest, a slightly brighter
  sweep band during the press, and the card COMPLETELY GONE from the frame where the press
  animation ends during the drag (sheet-drag frames at 1.78 s -> 1.82 s: the row's card pixel goes
  from #1F1F1F to the sheet fill #181818 and never comes back until the sheet is reopened). The
  same happens after a press (any row that stays on screen).
- `sheetRowTap` applied the press look as `.scale(scale).alpha(contentAlpha)` — two graphics-layer
  modifiers on the row node — while the row's card is `.background(SheetCard)` earlier in the same
  chain. On the device, when the press scale/alpha animation finishes (scale -> 1, alpha -> 1) the
  row's background card is no longer drawn (a layer/compositing defect around the row node): the
  card disappears and stays gone for the life of that composition.
- The unit tests only read the alpha/sweep semantics keys, never a pixel of the card, so they could
  not see it.

FIX: `sheetRowTap` no longer puts `Modifier.scale`/`Modifier.alpha` (graphics layers) on the row
node. The press look (4 % shrink + 82 % fade) is drawn INSIDE the row's `drawWithContent` pass, as
a saved layer around `drawContent()` only (`scale(...)` + Paint alpha). The row's own
`.background(SheetCard)` / `.background(SheetCard)` card is drawn by an earlier modifier, OUTSIDE
this node, so it is never part of the scaled/faded content and always stays at its full size and
opacity at rest, during the press and during a drag. The sweep highlight band is drawn after the
restore at full strength. A pixel test (SheetRowRound23Test) captures the Record video row and the
Camera tile before, during and after a press-drag and asserts the #1F1F1F card is present in all
three frames.

## PART 5 — ICONS (Lucide, ISC)

CAUSE (logged before the fix):
- The icon set was a mix of hand-drawn Canvas glyphs and hand-written vector XMLs with different
  stroke widths (1.25, 1.5, 1.6, 1.7, 1.8, 2.6, 4 and 5 px), different grids and several jagged
  shapes: the top-bar search was a small lens with a long handle; the ghost was 45 px wide with
  jagged teeth; the dock's chats icon had a tail on only one bubble; projects had sharp bottom
  corners; the code box was 51 px with wide corners; the artifacts cards' back card lines crossed the
  front card; previews drew their own X / pencil / share / fullscreen / play / download glyphs;
  the Add-to-chat sheet used eleven hand-drawn Canvas glyphs. There was no Lucide licence note in
  the app assets.

FIX (lucide-static 1.79.0, ISC — lucide-src/, app/src/main/assets/licenses/lucide-ISC.txt):
- `scripts/make-lucide-drawables.py` generates Android vector drawables from the Lucide SVGs: one
  24-unit grid, stroke 2, round caps and round joins, tinted at the call site (37 app drawables
  replaced/added: camera, photos, file, archive, web, close, back, chevron, check, plus, mic, send,
  stop, voice (audio-lines), edit, more, expand, read, share (upload), arrow-down, thumbs, retry,
  filter, video, connectors (plug), private (eye-off), text …). Six preview drawables are normalised
  so the visible ink fills the 24-unit viewport (a box of N px shows an N px icon): x, pencil,
  share, fullscreen (maximize-2), filled play, filled pause.
- Top bar: search → Lucide `search` at visible 50 x 50 px with a 44 px lens and a SHORT handle
  (`ic_search_50.xml`); ghost → Lucide `ghost` idea at visible 50 x 50 px with a round dome, 2 dot
  eyes and 3 soft waves at the bottom (`ic_ghost_50.xml`); menu KEPT as is.
- Bottom dock (Canvas, because the bubble gap needs the dynamic pill/page cut colour): chats = two
  filled rounded bubbles, clean gap, small tails on BOTH; projects = tray with rounded bottom
  corners (~7 px); code = 48 px visible box (was 51) with tighter corners (centre-line radius 9 px);
  artifacts = two rounded cards, the front card filled with the cut colour so the back card's lines
  are hidden.
- Add-to-chat sheet: `SheetGlyphIcon` now draws the Lucide drawables (camera, image, file, video,
  archive, globe, plug, chevron-right, check, x, chevron-left) at the same glyphSize/tint.
- Previews: X (file, video, image), pencil (image), share, fullscreen, play/pause and the download
  arrow-down-to-line are Lucide vector drawables at their existing positions/sizes; the copy icon
  keeps its current shape (owner's order) and the Gratis logo is untouched.
- Licence: `app/src/main/assets/licenses/lucide-ISC.txt` added; Settings' licence line already
  names "Lucide icons: ISC license".
- Icon sheet: `scripts/render-icon-sheet.py` rasterised the drawables to `final-apk/icons-round23.png`.


### PART 5 follow-ups (CI 53318115561)

- The first Lucide pass normalised the preview glyphs to their ink box with a *conservative* arc
  bounding box (a square around the arc): the share icon came out 44 px wide instead of 50. The
  generator now samples the SVG endpoint arcs exactly (spec F.6.5) and every preview glyph's ink
  fills its 24-unit viewport to the pixel (share 50 x 50, fullscreen 50, X 46, pencil 50, play 70).
- The top-bar ghost's three waves were too shallow (notch depth 3 px, the existing test wants >= 5):
  the wave valleys are now y=19.6 units and the crests y=22.55, giving a 6.2 px notch with the ink
  still inside the 50 px box.
- The composer's plus and mic are now the Lucide drawables (stroke 2 on the 24 grid): the visible
  plus ink is still 46 px (its stroke is Lucide's 2/16 of the ink = 5.75 px) and the mic is still
  50 px wide, now 68.75 px tall (Lucide's mic ink is 16 x 22 units; the old hand-drawn one was
  50 x 56). The constants and their tests follow the new geometry.
- The image preview's pencil and X are the normalised Lucide drawables: the node IS the visible
  50 / 46 px icon (the old 2 px Canvas pad is gone), so the two glyph-box assertions read 50 / 46.
- Image preview header golden (image-preview-header.png) was re-recorded from the CI screenshot of
  the new Lucide pencil/X (863 pixels differed, the golden is the baseline of the new icons).
- The projects dock icon's rounded bottom corners turn the tray's base into one curved run: the
  "wide rim or base line" scan now starts at 30 % of the ink and accepts a 32 px run.
- Round-23 flick test still failed once after the drag fix with no visible reason:
  `SheetGestureTrace` now records WHY a gesture ended or a close was requested and the failure
  message prints it, so the next CI run names the cause instead of guessing.

### PART 2 — the flick-on-text close (CI 53321807194, traced by SheetGestureTrace)

CAUSE: the per-gesture flags (`sawScroll`, `nestedOwns`, `onHeader`, `startedAtTop`, `allowedDrag`) were
plain local `var`s in the `GratisSheetHost` composable body. The touch-down block inside the
`Modifier.pointerInput` coroutine wrote them, while `finishDrag` / the nested-scroll callbacks are
closures re-created on every recomposition: after a recomposition the reader saw a DIFFERENT copy of the
variable, so the flick's `finishDrag` read the default `onHeader = true` (the trace printed
`header=true ... close=true`) and closed the preview on a flick that started on the text, below the 342 px
header line. (The same defect also made `sawScroll` unreliable between the two closures.)

FIX: one `remember { SheetGestureFlags() }` holder per sheet, shared by the pointer-input coroutine, the
nested-scroll callbacks and `finishDrag`; the trace now also records `downY` / `sheetTop` so a failure
names the touch-down position.

### PART 5 — the composer send arrow's aspect (CI 53323684650)

The Lucide `arrow-up` drawable was 24 x 24 dp with its ink normalised to fill the viewport, and the composer
icon was put in a 36 x 48 px box: Compose's `Icon` fits a painter uniformly, so a square drawable came out
36 x 36 px centred (the test read "arrow ink height px expected 48, was 36"). The generator now takes an
aspect for a normalised drawable: the send arrow's viewport is 24 x 32 units (= the owner's 36 x 48 box),
so a 36 x 48 px `Icon` shows the full 36 x 48 ink.
