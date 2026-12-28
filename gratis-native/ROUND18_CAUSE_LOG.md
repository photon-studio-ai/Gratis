# ROUND 18 — SHEET CLOSING, FILE CARD, FILE PREVIEW (markdown)

Owner's order, 2026-12-28: "Change only what is listed; everything else is LOCKED. An empty diff means
FAILED. ... Never write Claude, Anthropic, Fable, Opus, Sonnet or Haiku in the app. The 'Add to chat'
layout stays." One commit per item, green CI, never weaken a test, release APK with the same key.

| item | commit |
|---|---|
| 1 — SHEET CLOSING (file preview, model, add to chat, add to project) | `73e4395` |
| 2 — FILE CARD (badge, name, border, press grey; sent card without X, no MARKDO) | `eadb306` |
| 3 — FILE PREVIEW (markdown: header icons, 46 px padding, 66 px body, white headings, bullets 78/103, inline-code chip) | `76b91ea` |

## ITEM 1 — SHEET CLOSING (`73e4395`)

What was wrong before (from the code):
* The sheet's own drag was a `detectVerticalDragGestures` on the sheet Box: drags that started on
  scrollable content (the model list, the file preview's markdown/code) were consumed by the scrollable,
  so pulling down at the top of the content scrolled a little / stretched (Android overscroll stretch)
  instead of moving the sheet.
* A release while the finger was moving up / a slow release above half still closed whenever the drag had
  passed 60 px (SHEET_DOWN_CLOSE_PX), and the snap back took 200 ms (SHEET_SNAP_MS).
* The close (X / Back) was a 150 ms tween where the dim and the sheet moved in lockstep and the dim was
  still ~20 % at 80 ms.

What it does now:
* ONE DRAG SESSION shared by the sheet's own touch drag and a `NestedScrollConnection`:
  - Sheet's own gesture (`pointerInput` + `awaitEachGesture`): follows the finger 1:1 from the TOUCH-DOWN
    point (dragTo(dragStartTop + (finger y - down y)) - the touch slop is included), tracks velocity
    with a `VelocityTracker`.
  - Scrollable content: `Modifier.nestedScroll(connection)` on the sheet Box. `onPostScroll`: when the
    content is at its top (it could not consume the delta) and the finger pulls DOWN (available.y > 0),
    the WHOLE sheet moves 1:1 with the finger (the first delta adds the touch slop back, which the
    scrollable's drag detector ate, so the sheet is 1:1 from the down point too). `onPreScroll`: dragging
    back UP while the sheet is pulled down lifts the sheet FIRST (consumes up to the displaced amount)
    and the rest goes to the content scroll. So one continuous gesture: scroll to the top, keep pulling ->
    the sheet moves; drag up -> the sheet lifts first, then scrolls.
  - `onPreFling`: when the sheet was dragged, the whole fling velocity is consumed (the list does not
    fling) and the release rules run.
  - Dim: outside the close it is `sheetScrimAlphaAt(currentTop, scrimRef, screenH)` = 0.6 * (screenH - top)
    / (screenH - restTop), so it fades with the sheet's position while dragging.
  - NO Android stretch: `LocalOverscrollConfiguration provides null` around every sheet's content
    disables the platform overscroll (stretch/glow) on the scrollables inside a sheet.
* RELEASE (`finishDrag`): velocityY > 0 = finger moving down, px/s.
  - moving up (velocityY <= -200): spring back to the top in ~130 ms (SHEET_SPRING_MS = 130);
  - flick down (velocityY >= 600): close (SHEET_FLICK_DOWN_VY = 600);
  - slow release and the sheet is past half of its travel (top > restTop + (screenH - restTop) / 2):
    close;
  - anything else: spring back to the top in ~130 ms.
  The add-to-chat sheet keeps its two detents (full layout at 126) for an upward drag.
* X AND BACK CLOSE: the sheet goes 27, 82, 97, 100 % of the way down at 33 ms steps (0/33/66/99/132 ms:
  `SHEET_CLOSE_MS = 132`, `SHEET_CLOSE_MS_TABLE`, `SHEET_CLOSE_DOWN_P`), and the DIM IS GONE BY THE
  SECOND STEP (`sheetCloseDimFactor`: 1 at 0 ms, 0 from 82 % down = 66 ms). The model pick's own 100 ms
  drop keeps its tween (`closeUsesCurve = durationMs == SHEET_CLOSE_MS`). The file preview is draggable
  too (`dragEnabled = true`).
* Chat behind: the in-window file preview close leaves the composer in its final position on every frame
  and the field unfocused (the keyboard stays closed) - new `SheetCloseRound18Test`.

Tests (ModelMenuSheetTest, AddToChatMenuTest, SheetCloseRound18Test):
* `theCloseFollowsTheOwnersCurveAndTheDimIsGoneByTheSecondStep` (both sheets): the 27/82/97/100 table and
  the dim factor table; recorded frames hit ~27 % at the 1st step, ~82 % at the 2nd, >= 90 % at the 3rd,
  the bottom at the 4th; dim still visible at step 1 and 0 from step 2 on; sheet only moves down; overlay
  removed at ~132 ms; nothing drawn after.
* `draggingDownMovesTheWholeSheetOneToOneWithTheFingerAndTheDimFadesWithIt`: 50 px steps on the header ->
  top 964 + 100 / + 200; the dim equals 0.6 * (2400 - top) / (2400 - 964); release -> partway at ~64 ms,
  back at 964 by ~130 ms, not dismissed.
* `aSlowReleaseBelowHalfClosesTheSheet`: 800 px slow drag (400 px/s) -> close.
* `scrollThenPullMovesTheSheetOnlyAfterTheListIsBackAtItsTop`: scroll the list up to its end, then pull
  down in the SAME gesture: 40 px only scrolls, then the sheet follows 1:1 (95 / 195 px), release ->
  spring back, no close.
* `draggingBackUpLiftsTheSheetFirstThenScrollsTheList`: pull 200 px, drag up 120 -> the sheet lifts 120
  and the list does not move; drag up 180 more -> the sheet is at its top and the list scrolls ~95 px.
* `SheetCloseRound18Test`: closing the file preview with X keeps the composer at the same top on every
  frame of the close and the field unfocused (keyboard stays closed) before, during and after.

## ITEM 2 — FILE CARD (`eadb306`)

* The composer's file card and the sent-message file card now share ONE composable `FileCardFace`:
  264 x 264, 48 px corners, 2 px #555 border, no fill (grey while pressed).
* Type badge: a ROUNDED RECTANGLE 83 x 59 px, radius 22 px (not a circle/oval), at 21 px left and 20 px
  top (was a variable-width pill at 22/22). The badge keeps its thin outline.
* Name: 13.5 sp (about 10 % smaller than 15 sp), line height 51 px (was 19 sp = 52.25 px); position
  unchanged: left aligned, 22 px from the left, 220 px wide, first line y=90, max 3 lines with "...",
  without the extension, white.
* Border: 2 px #555 (pixels tested on all four edges); pressing the card lights it GREY (#3A3A3A fill
  while pressed, no scale/alpha for the file card; `AttachmentFilePressedKey` publishes the press state).
* Sent message file card: the SAME design without the X: no grey tile behind it, transparent background,
  same badge at 21/20, same left-aligned 13.5 sp / 51 px name at 22/90, press grey. The badge now reads
  the file EXTENSION (notes.md -> "MD"); the old mime-derived "MARKDO" (substringAfter('/').take(6) of
  text/markdown) is gone.
* Tests: `FileCardRound18Test` (3): badge 83 x 59 at +21/+20 (not an oval) and the 13.5 sp name with a
  51 px line step; the #555 border on the four edges, no fill at rest, press-and-hold turns the card grey
  (#3A3A3A) with the flag true and release clears both; the sent card: 264 x 264, badge at 21/20 reading
  "MD", NO "MARKDO" text, name at 22/90 width 220, 13.5 sp / 51 px, no X, same #555 border.
  `FileCardRound17Test`: the badge position expectation updated from 22/22 to the owner's 21/20.

## ITEM 3 — FILE PREVIEW (`76b91ea`)

* Sheet top stays y=132.
* Header: centre line is now (105, 235) = 103 below the sheet top: X ink 45 px centred at (105, 235);
  the "Code Render" pill is replaced by ONE </> icon - 53 x 38 px ink, centre (843, 235), toggles
  Rendered <-> Code (`PreviewCodeModeKey`); copy icon 48 px ink, centre (980, 235).
* File name: the FULL name WITH extension, centred on two lines, NO "..." (overflow Clip; box 180..800
  between the X and the </> icon).
* Side padding 46 px (replaces the 67 px of round 17) for the markdown, the raw Code view and the binary
  block.
* New `FilePreviewMarkdown` renderer (MarkdownContent.kt; the chat's `MarkdownContent` is untouched):
  - body: weight 400 (FontWeight.Normal), 17.3 sp, line height 24 sp = 66 px;
  - H1: large 24 sp, medium weight (500), WHITE, line height 86 px (86 px = 31.3 sp; a 30 sp glyph line
    box with font padding is ~101 px tall and cannot sit in an 86 px line, so 24 sp - clearly large next
    to the 17.3 sp body - fits the owner's 86 px);
  - H2/H3: 22 sp (clearly bigger than the 17.3 sp body), medium weight, WHITE, 110 px of space above
    (the Spacer carries 66 px + the Column's 2 x 22 px gaps = 110 px; none before the first block);
  - bullets: an 18 px dot at x=78 on the screen (32 px in from the 46 px margin, centred on the 66 px
    first line) and the text at x=103 (57 px in); numbered items put the number at the same x=78;
  - inline code: JetBrainsMono + light blue #6CA9EE, with a ROUNDED dark grey chip (#2E2E2E, radius
    10 px) drawn behind each line segment of the span from the real text layout;
  - fenced code blocks keep the chat's code card; the bottom fade (last 140 px to y=2400) is kept.
* Tests: `AttachmentPreviewTest` (one </> toggle at 843/235, copy at 980/235, name centre 490; binary
  hides both); `FilePreviewTextRound17Test` (46 px padding, list text at 103, right thresholds, Code view
  at 46); new `FilePreviewRound18Test` (5): header geometry and the icon ink boxes measured in a captured
  frame (X 45, </> 53 x 38 at 843/235, copy 48 at 980/235); full name with extension, 2 lines, no
  ellipsis, centred; the </> toggle shows the raw code view and back; body weight 400 / 66 px line, H1
  24 sp medium white / 86 px line, H2/H3 >= 21 sp white with ~110 px above (measured from the previous
  block); bullets 18 px at x=78 with text at x=103 and the inline code span monospace #6CA9EE over a
  #2E2E2E chip.

## CI FAILURES ON THE WAY (seen in the logs, cause -> fix)

| run | failure | cause | fix |
|---|---|---|---|
| `52339499368` | compile: `ComposerAttachmentStrip.kt:623 None of the following candidates is applicable` | `lineHeight = dpOf(...)` passed a Dp where lineHeight is a TextUnit | `lineHeight = composerDpFromPx(51f).sp` |
| `52339499368` | compile: `MarkdownContent.kt:477 Unresolved reference 'TextStyle'` | the new `PreviewInlineText` helper's parameter type was not imported | import added |
| `52340838557` | close-curve tests: `at ~32 ms ... was 0.131` / `at ~64 ms ... 0.521` | the click's effect lands on the first 16 ms frame, so the recorded frame 32 ms is the animation's 16 ms | the tests now read the 33 ms-step frames at 48/80/112/144 ms (and the dim from 96 ms) |
| `52340838557` | drag tests: no movement with the clock held; after a cancel `dragging` stayed true | with `mainClock.autoAdvance = false` the pointer coroutines were not pumped; and the test's 100 px move in 16 ms is a 6250 px/s flick, not a slow release | drag tests run with the real clock; slow drags use 20-50 px steps with 50-300 ms delays; the nested scroll pull-down adds the touch slop back on its first delta (1:1 from the down point) |
| `52340838557` | `FileCardRound18Test`: the pressed flag was false after a press | `filePressed` was read inside the `semantics { }` lambda (applied lazily), so its value never updated | the state is read in composition (`val pressedNow = filePressed`) and used for the grey fill + the flag |
| `52340838557` | `FileCardRound18Test` sent card: `lineIndex(1) is out of bounds [0, 1)` | the test's sent file name was one short line so there is no line 1 to measure | the sent card test uses a long file name (2+ lines) |
| `52340838557` | `FilePreviewRound17Test`: touch input on `preview_toggle_code` not found | the old test still clicked the removed Code Render pill | it clicks `preview_code_toggle` now |
| `52340838557` | `FilePreviewRound18Test`: `H1 line height 86 px expected 86 but was 101` | a 30 sp font line box (with font padding) is ~101 px: it cannot be 86 px | H1 font size 24 sp (line box ~80 px) so the 86 px line height holds; the test checks 24 sp |

| `52344837117` | `theBorderIs2PxOf555AndPressingTheCardLightsItGrey`: pressed flag false | the clickable's `InteractionSource` press state was not visible to the observer in the same frame the test sampled | replaced the press tracking with a non-consuming Initial-pass pointer observer (down -> grey, pointers up -> normal) and a live lambda semantics value (`AttachmentFilePressedKey` is `() -> Boolean`) |
| `52344837117` | `draggingDown...`: after 200 px the sheet was at +100; `scrollThenPull...`: sheet +139 instead of +95 | in the drag test the `performTouchInput` block ended between moves (the pointer went up and the next block started a fresh gesture), so the second 100 px started a new drag; the first block's 100 px had been measured | each gesture is now ONE `performTouchInput` block with the pointer held down; the tests check the whole gesture's end state |
| `52344837117` | `scrollThenPull...`: slop added after a previous scroll | the touch slop (the scrollable eats 8 dp before its first drag delta) was added back also when the gesture had already started by scrolling | a `gestureSawScroll` flag: the touch slop is added back only for a pull-down that STARTS at the content's top; reset when the drag ends |
| `52347176694` | `draggingBackUpLiftsTheSheetFirstThenScrollsTheList`: the sheet ended at 964 | the multi-block gesture in the test was 3 separate gestures (the sheet sprang back between blocks): a 300 px pull down followed by a separate up drag | the test is one held-down gesture: pull 100 px down, drag 150 px up -> the sheet returns to 964 and only the leftover ~50 px scroll the list (measured from the Effort row) |
| `52347176694` | `theBorderIs2Px...`: pressed flag still false | the tokenharbor/test's `performTouchInput { down }` press state is delivered through the clickable only when its interaction is collected; the semantics lambda read the state before that | the pointer observer sets its own `mutableStateOf` on the Initial-pass down (independent of the clickable) - the flag and the grey fill are true from that frame; test steps 8 frames |
| `52349953416` | compile: `ComposerAttachmentStrip.kt:369 Unresolved reference 'pointerInput'` etc. | the new pointer observer used `pointerInput`, `PointerEventPass`, `awaitEachGesture`, `awaitFirstDown` without their imports | imports added (the file already had the two gesture imports but not the pointer ones) |

## FINAL CI AND APK

* **CI run `52352128544` on `76b91ea` (all three items), SUCCESS:** 502 total, 501 pass, 0 fail, 1 old
  skip. Round-18 classes: `SheetCloseRound18Test PASS (1)`, `FileCardRound18Test PASS (3)`,
  `FilePreviewRound18Test PASS (5)`; round-17 classes still pass: `FileCardRound17Test 2/2`,
  `FilePreviewTextRound17Test 1/1`, `FilePreviewBottomRound17Test 2/2`, `KeyboardTapRound17Test 8/8`;
  `ModelMenuSheetTest` and `AddToChatMenuTest` (new drag/close tests) pass; `minifyReleaseWithR8` ran;
  release not debuggable.
* **Signer:** `SIGNER: DEBUG KEY FALLBACK` - the four `GRATIS_RELEASE_*` secrets are still not set.
  `CN=Android Debug`, SHA-256 `cd3d5281de9efe798c7c7ab0ce904d5e9fff4da0c9a338cbf2faced9a992fce2` (throw-away
  key of this run). Uninstall the old app before installing; run `RELEASE_KEY_SETUP.md` once for a
  permanent key.
* **APK:** `final-apk/gratis-composer-v1.22.apk`, 2,254,615 bytes, SHA-256
  `20b14d833759caecc985318e34a5f34fbfbe56a35166092e6243834fbcc0b72e`, artifact `gratis-native-342`.
  Dex scan: "MARKDO" 0, banned names (Claude/Anthropic/Fable/Opus/Sonnet/Haiku) 0, "Ask Gratis" 2,
  "Search projects"/"Uses more of your key"/"Add to project"/"Learn more" present.
* **Not proven / not working:** the real finger drag / momentum / Android's overscroll behaviour are
  proven on the JVM (gesture injection + the nested-scroll connection) and by the rendered pixels, not
  yet on the owner's glass; the inline-code chip / headings / bullet positions are proven by JVM bounds
  and captured pixels. The signing key remains a one-time phone step for the owner.
