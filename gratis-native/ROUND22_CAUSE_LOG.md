# ROUND 22 — CAUSES (logged BEFORE each fix)

Owner's order, 2026-12-31: change ONLY what is listed; an empty diff means FAILED.
Screen 1080 x 2400 px, dp = px / 2.7. One commit per item.

## A. FILE PREVIEW

### A1 — sheet is not one rigid layer (background moves ~2x while header/text move 1x)

CAUSE (logged before the fix):
1. `FileSheetPreview` passed `heightFollowsTop = true` AND `layoutAtFullHeight = true` to
   `GratisSheetHost`. With `heightFollowsTop` the sheet's height is `screenH - currentTop` (bottom
   anchored) while the content was wrapped in a `requiredHeight(screenH - restTop)` box: the page
   fill and the content were laid out by two different size rules while the top changed, so the
   grey page edge and the header/text did not travel as the same pixels.
2. The sheet's own drag detector (parent `pointerInput`) and the scrollable body's
   `nestedScroll` connection both drove the same drag: the parent set `dragTop = dragStartTop +
   totalDelta`, then `onPostScroll` read `base = dragTop` and added `available.y` again, so the
   sheet (its background) advanced ~2x per frame. The header/text were clipped by the sheet's
   moving top edge.
FIX: the file sheet uses the fixed-height sheet box translated by ONE offset (no
`heightFollowsTop`, no `layoutAtFullHeight` wrapper), and the sheet pointerInput yields the
gesture whenever the nested scroll connection owns it (`nestedOwnsGesture`), so scrollable
content scrolls first and the sheet moves only when the content is at its top.

### A2 — header title: weight 400, line height 24 sp, centred on the X icon at x=474

CAUSE (logged before the fix):
- The title style used `lineHeight = 20.sp` (55 px per line) instead of the owner's 24 sp (66 px), the
  title box was 116 px tall starting at sheet y=70 (screen 202..318, centre y=260) instead of a
  132 px two-line block centred on the X icon's centre line (sheet y=103, screen 235), and the box
  was 180..800 (centre 490) instead of 164..784 (centre 474). The weight was already `Normal`; it is
  now written explicitly as `FontWeight(400)` with the real-wght-400 preview family.
FIX: `FILE_TITLE_LEFT_PX = 164`, `FILE_TITLE_RIGHT_PX = 784`, block height 132 px, block top
`FILE_HEADER_CENTRE_PX - 66`, `lineHeight = 24.sp`, `fontWeight = FontWeight(400)`.

### A3 — copy icon: two 33 px rounded squares, 14 px diagonal offset, 5 px stroke, front upper-left

CAUSE (logged before the fix):
- The copy glyph was drawn as two 32.6 px rounded rects with an 8.5 % stroke (~4 px), the front one
  was the LOWER-LEFT square (drawn second), and the icon was centred on y=235. The owner's glyph is
  two 33 px visible squares offset 14 px diagonally (total ~48 px), 5 px stroke, FRONT = UPPER-LEFT
  and complete, BACK = LOWER-RIGHT hidden where the front covers it, centred (980, 236).
FIX: a 48 px canvas at (980, 236): back square stroked first (centre line inset by half the 5 px
stroke), the front square's 33 px outer shape filled with the sheet colour to hide the back square
under it, then the front square stroked.

## B. IMAGE PREVIEW

### B1 — the black overlay must cover the full window (no chat bottom bar under it)

CAUSE (logged before the fix):
- The preview's system-bar setup handed the navigation bar a TRANSPARENT colour. Where the window
  content does not extend behind the navigation-bar strip (the platform keeps the strip out of the
  app content), the system painted that strip with the app's own navigation-bar colour, which is the
  chat's bottom strip. The owner saw the bottom bar under the preview.
FIX: while an image preview is open the navigation bar is painted opaque BLACK
(`SystemBarStyle.dark(Color.BLACK)` + `window.navigationBarColor = Color.BLACK`); the normal colour
is restored by the existing non-preview branch when the preview closes.

### B2 — image header icons: pencil 50 px at (832,165), X 46 px at (976,165), 5 px stroke

CAUSE (logged before the fix):
- Both vectors were already scaled to 50 / 46 px of ink with a 5 px stroke, but the glyph Canvas was
  exactly the ink box and had `clipToBounds()`: the 5 px stroke touches all four edges, so the outer
  half of its antialiased edge was clipped and the visible ink measured slightly under 50 / 46 px.
FIX: `ImageHeaderIconButton` takes an optional `glyphPadPx`; the image header's pencil and X use 2 px
of padding (54 / 50 px canvas) and the glyph is translated 2 px in, so the FULL 50 x 50 / 46 x 46
visible ink with its 5 px stroke is drawn, centred at (832,165) / (976,165). The video header keeps
its 0 px canvas (locked geometry).

### B3 — image preview file name: weight 400, pure white

CAUSE (logged before the fix):
- The image header name used the `InterTight` family (two entries from the same variable font file,
  no explicit `wght` variation), so the renderer could pick the font's default instance instead of
  the real 400 instance, and the weight was only the `Normal` enum. The colour was already white.
FIX: the name now uses `PreviewBodyFont` (the bundled Inter Tight with `FontVariation.weight(400)`,
the same true-400 family as the file preview body), `FontWeight(400)` and `Color.White`.

## C. ADD-TO-CHAT SHEET

CAUSE (logged before the fix):
- `sheetRowTap` drove the row's press look (4 % scale + 82 % alpha on the whole row content, plus the
  left-to-right white sweep) straight from `collectIsPressedAsState()`, with no knowledge of the
  sheet's drag. A drag that started on the Camera tile or the Record video row pressed the row on
  touch-down; while the sheet followed the finger the row could keep that pressed state (the grey
  plate behind the icon faded to 82 % and shrank, the sweep stayed on), and the clickable could fire
  the row's click for the drag gesture. The grey card itself was painted outside the alpha layer, so
  what "lost its grey background" was the grey plate behind the icon.
FIX: `GratisSheetHost` publishes `SheetRowDragState` (`dragging`, `dragHappened`) to its content.
`sheetRowTap` drops the press visuals while the sheet is dragged and for the rest of a drag gesture,
and ignores a click for a gesture that became a drag. A plain tap still presses, sweeps and clicks.

## D. VIDEO PREVIEW

### D1 — one fixed 9:16 rectangle from the first slide frame; black + spinner while loading

CAUSE (logged before the fix):
- The `VideoView` was placed in the FULL-WIDTH black area (`fillMaxSize`, 1080 x 1812) and its own
  `onMeasure`/surface decided the video size only after the decoder prepared, so the video appeared
  edge to edge first and then changed size; the loading state also drew the poster thumbnail over
  the area instead of a black rectangle with the spinner.
FIX: a fixed 9:16 frame Box (`preview_video_frame`, 1019.25 x 1812 px, 30.375 px black margins,
centred in the video area) exists from the first composition of the sheet (first frame of the
slide-up) and in the playing state; the player, the spinner, the error line, the light overlay and
the play button all live inside it. The loading poster overlay is removed: loading shows the black
frame with the spinner inside it. No size jump.

### D2 — drag on header or video moves the whole sheet; video keeps playing; short springs back; long/fast closes

CAUSE (logged before the fix):
- The video sheet had no drag handling at all: only the X and Back closed it, so a drag on the header
  or the video did nothing.
FIX: the video sheet's root has one drag detector (`awaitVerticalTouchSlopOrCancellation` + `drag`)
that moves the whole sheet (header + video area + controls) through the same slide offset, so it is
one layer; the player is not paused or touched; on release a flick down (>= 600 px/s) or a drag past
half the sheet height closes (reason "DRAG"), anything else springs back to y=126 in ~130 ms. Taps
still reach the play button, the seek bar and the other controls (they are children and consume
their own taps/drags first).

### D3 — Download stays in place and fades out on drag, back in on spring-back

CAUSE (logged before the fix):
- The Download button was a child of the moving sheet (so it slid away with it) and had no fade.
FIX: the button is drawn at its fixed screen place (x 333..747, y 2159..2311) above the sheet and its
alpha is animated: 1 -> 0 when a drag starts, 0 -> 1 when the sheet springs back, 0 on close. It is
not clickable while faded.

### D4 — controls fade out 3 s after playback starts; tap shows them with a light dark overlay; stay visible while paused

CAUSE (logged before the fix):
- The play/pause circle, time pill, fullscreen button and seek bar were always drawn; nothing hid
  them after playback started and a tap on the video did nothing.
FIX: the controls are a `controlsVisible` group with one alpha; while playing they stay for 3 s
(frame-clock timed) and then fade out; a tap on the video shows them again (restarting the 3 s) and
shows a 30 % black overlay over the video; while paused they stay visible and no timer runs.

### D5 — X closes with a fast slide down (~150 ms)

CAUSE (logged before the fix):
- `close()` animated the slide down with `tween(200, FastOutSlowInEasing)`; the owner wants ~150 ms.
FIX: `VIDEO_CLOSE_MS = 150` is used for the X, Back and drag-close slides.

NOTE: D1-D5 are one rewrite of `VideoSheetPreview` (one function) and therefore share one commit;
every item has its own cause above and its own test in `VideoRound22Test` (D1/D2/D3/D4) and
`VideoPreviewRound11Test` (D5 close timing, updated to ~150 ms).

---

## CI 52949333999 — THE SEVEN FAILING TESTS AFTER THE ROUND-22 COMMITS: CAUSES AND FIXES

The round-22 commits built and ran; 7 of 526 tests failed. Every failure was traced to a cause before
touching code, and each test change leads with why the CODE (or the old expectation) was wrong.

1. **`AttachmentPreviewTest#aTextFilePreviewIsASheetAt132WithRenderedMarkdownACodeToggleAndCopy`**
   — expected file-name centre x 490, measured 474.5.
   CAUSE: round 22 A2 moved the owner's two-line title block to x 164..784 (centre 474; owner's order
   "horizontal centre about x=474"), but this older round-18 assertion still read the round-18 box
   centre 490. CODE is right; the stale expectation is updated to 474 (tolerance 3 px kept).

2. **`FilePreviewDragRound22Test#theFileSheetDragMovesTheBackgroundHeaderAndTextAsOneLayer`**
   — after a 300 px drag and release the sheet closed (top 2400) instead of springing back to 132.
   CAUSE: the sheet's release velocity came from a VelocityTracker that only received the MOVE
   samples (the `drag()` helper never hands the UP change to the callback). A drag that stops and
   HOLDS before lifting therefore still reported the fast move velocity and tripped the "flick down
   closes" rule (>= 600 px/s). FIX: the sheet drag loop now uses `awaitDragOrCancellation`, feeds
   every change (down, slop, moves AND up) to `VelocityTracker.addPointerInputChange`, which resets
   the tracker when the up arrives more than 40 ms after the last move (the platform's own
   held-finger rule). A held short drag springs back; a real fast swipe still closes. The same fix
   is applied to the video sheet's drag (D2).
   TEST: the drag now HOLDS 200 ms before `up()` (a slow release), matching "a short drag springs
   back"; the fast-swipe close stays covered by the long/fast drag assertions.

3. **`FilePreviewDragRound22Test#aDragOnScrolledTextScrollsTheTextFirstAndTheSheetDoesNotMove`**
   — "the text scrolled back down (block top 0.0 vs 0.0)".
   CAUSE: the test measured `preview_md_block_0`, which `swipeUp()` had scrolled out of view; a
   clipped-off block reports a zero rect at top 0.0 both before and after, so the assertion could
   never see the scroll. CODE was already scrolling the text first and holding the sheet at 132.
   TEST: now reads the scrollable's own scroll offset (`VerticalScrollAxisRange`) and checks the
   owner's full rule in one gesture: the text must first be scrolled (offset > 50), the next downward
   drag must reduce the offset while the sheet stays at 132, and only after the text reaches its top
   (offset 0) may the sheet move with the finger; the short pull then springs back.

4. **`SheetRowDragRound22Test#draggingFromTheCameraTile…` and `#draggingFromTheRecordVideoRow…`**
   — the sheet followed only 120 px of a 240 px finger drag.
   CAUSE: the sheet's drag detector sat ON the sheet box. Pointer positions are local to the
   detector's own node, and the sheet box moves down with the finger; once a frame runs mid-gesture
   (the row press animation runs frames), the next move's local delta shrinks by the distance the
   sheet has already moved. CI's file-sheet drag (300/300) only passed because no frame happened to
   run between its two moves. FIX: the drag detector moved to a stationary full-screen wrapper
   around the scrim and the sheet; its coordinates never move, so `position.y - down.y` is always
   the finger's real travel (touch slop included) and the sheet follows 1:1. Children still receive
   events first in the Main pass (a scrollable body consumes the slop and the sheet yields to the
   nested scroll; a clickable row is cancelled when the drag consumes the moves), and the sheet
   keeps a no-op pointer input so a tap on a non-interactive part of the sheet cannot fall through
   to the scrim and close it.

5. **`VideoPreviewRound11Test#theChatStaysVisibleAboveTheMovingSheetAndTheSheetItselfIsOpaque`**
   — the moving sheet's fill read (42, 42, 42) instead of #181818.
   CAUSE: 0x2A2A2A is the Download button's grey. D3 drew the button at its FINAL screen place
   (y 2159..2311) with alpha 1 from the first frame, so during the slide-up it floated over the
   still-rising sheet and (540, mid + 50) sampled the button instead of the sheet header. FIX: the
   button now travels with the sheet's open/close slide (offset by the slide only) and keeps its
   resting screen place ONLY while a drag (and its spring-back) owns the sheet, fading out as the
   owner ordered. At rest and during a drag it stays at y=2159; while the sheet slides it is inside
   the sheet, never over the chat.

6. **`VideoRound22Test#draggingTheHeaderOrTheVideoMovesTheWholeSheetWhileItKeepsPlaying`**
   — "the video area moves with the sheet expected 366, measured 542".
   CAUSE: the old assertion compared the VIDEO AREA's top with the sheet's top, but the area starts
   176 px below the sheet top (header 0..176). After the 240 px drag the sheet top is 366 and the
   area top is 366 + 176 = 542 — the sheet and the area both moved exactly 240 px. CODE was right;
   the expectation was wrong. TEST: expects `draggedTop + areaOffset` (and the same for the video
   drag), keeping the "area keeps its offset from the sheet top" check that already passed.

All changes are in `GratisSheetHost.kt` (drag wrapper + held-release velocity), `AttachmentPreview.kt`
(video drag velocity + Download with the slide), and the three test files above.

---

## CI 53197447501 — THE ONE REMAINING FAILURE AFTER THE c913f13 FIXES

**`VideoRound22Test#draggingTheHeaderOrTheVideoMovesTheWholeSheetWhileItKeepsPlaying`**
— "a long drag closes the preview" at line 218. 525 of 526 tests passed.

CAUSE: the test harness was not the production host. `render()` mounted `AttachmentPreviewOverlay`
unconditionally and its `onDismiss` only incremented a counter; it never removed the overlay. The real
host (`ImagePreviewHostOverlay`) holds `item` in state and `clearOnDismiss()` sets it to null, which
removes the composable. The earlier short-drag assertions (sheet top 366.0, spring back to 126.0) and
the video drag all passed; only `!exists("preview_overlay")` could never become true, because the
composable stayed mounted even after the close slide called `onDismiss`. The APP code is right (a long
drag calls `close("DRAG", endPx)`, reports DRAG and dismisses once); the test model was wrong.

FIX: `VideoRound22Test.render()` now has an `opened` state (reset to true in render) and mounts the
overlay inside `if (opened.value)`, with `onDismiss = { opened.value = false; dismissed.value++ }` —
the same gate `VideoPreviewRound11Test` already used. No production code changed.
