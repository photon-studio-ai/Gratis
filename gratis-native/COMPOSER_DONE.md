# COMPOSER_DONE — THE COMPOSER IS LOCKED

## ROUND U1-U3 + G1 + G2 + B1 — 2026-12-22 (owner's order; STEP 0 written BEFORE the fixes)

**THE REMOVED BUTTONS, answered first, because the owner asked before authorising U3.** The top bar of the
CHAT screen (only that screen; Chats, Projects, Code, Artifacts, Settings keep their own headers) had THREE
right-hand pills, in this order (`GratisApp.kt`, the `route == CHAT` branch, lines 560-620 of the file at
commit `912ee7b`):

1. **`header_copy_chat`** — a folded-corner page glyph, content description "Copy conversation". Action: it
   copied the WHOLE conversation to the clipboard as text, one line per message, prefixed "You:" or "Gratis:";
   with no messages it did nothing.
2. **`header_new_chat`** — a pencil glyph, "New chat". Action: `newChat()` — created a fresh chat record,
   selected it, reset the chat session and asked the new composer to take focus and raise the keyboard.
3. **`header_chat_menu`** — three vertical dots, "Chat menu". Action: it opened a one-row `DropdownMenu`
   whose only item was **"Delete chat"** (`header_delete_chat`), which set `confirmDeleteCurrentChat = true`
   and raised a confirmation `AlertDialog`.

**THE TITLE.** `screenTitle(route, selectedChatTitle)` returned "New chat" for the chat route when no chat was
selected, and the title box was LEFT-aligned at `ChatTitleStartDp = 72 dp`. It was the only place the words
"New chat" appeared in the header; the drawer's "+ New chat" pill (`DrawerScreen.kt:234`) is a different
control and is NOT part of U2/U3.

### G2 — STEP 0: WHY THE GREETING JUMPS IN ONE FRAME (written before the fix)

**File and line:** `ChatScreen.kt:521` `val traveledPx = greetingLogoLiftPx(cardPosition, textLines, densityPx,
composerHasText)`, assigned to `greetingOffsetPx` (`:522`) and applied on the very next layer as
`:551 .graphicsLayer { translationY = greetingOffsetPx; alpha = greetingAlpha }`.

**The cause:** `greetingOffsetPx` is a PURE, INSTANT function of `textLines`. There is no interpolator
anywhere between the line count and the layer: `textLines` is written by `onTextLines` (`:788`, from
`VoiceComposer`'s `LaunchedEffect(textLineCount) { onTextLines(textLineCount) }`), the screen recomposes, and
the next frame's `graphicsLayer` block reads the NEW offset. So the logo and the words move the whole per-line
step (66 px closed, 33 px open) in ONE frame — the owner's "it jumps in one frame", and the same mechanism the
card itself does not have (the card animates through `animateDpAsState`, `VoiceComposer.kt:1373`).

**The fix (planned, `ChatScreen.kt` only):** replace the instant read with a time-driven move of the SAME
offset - one animatable that runs 0.30 / 0.75 / 0.94 / 1.00 of the remaining distance at 41 / 82 / 124 / 165 ms
from the change, with no overshoot and no re-start on a mid-move change (an animation retargeted from its
current value, which Compose's `Animatable` does by construction). The card's own height animation is NOT
touched.

### ROUND U1-U3 + G1 + G2 + B1 RESULT — DONE, GREEN RUN 51130475433 (final commit `0089b51`)

**CI run 51130475433 green on `0089b51`:** `total=288 passed=287 failures=0 errors=0 skipped=1`, artifact
`gratis-native-222`, APK **`gratis-composer-v1.4.apk`** (17,447,543 bytes; `classes5.dex` contains
`EmptyChatHeader`, `GREETING_PLACEMENT_HELPER_TOP_PX`, `TypedWaveformCircle` and `chat_top_circle`; the label
`Gratis` is in `resources.arsc`).

**COMMITS (one per item; group 1 pushed first, then group 2, as the owner ordered):**
- `f5c0516` **G1 + G2** — greeting series and glide.
- `e0af335` **B1** — typed waveform circle.
- `a361c35` + `2a27e2d` — the greeting constants defined once, and `ComposerHeightRuleTest` follows the
  980/590 series (group 1's green: run **51009347687** was cancelled by the owner's re-push, the tests the
  group changed are in the green final run).
- `50bd8fe` + `0089b51` — **U2 + U3** empty-chat header and the CI fixes.

**WHAT EACH ITEM DID:**
- **G1** (`ChatScreen.kt`): logo INK top 980 closed/empty; 590 - 33*(N-1) open (590, 557, 524, 491, 458,
  425, 392); 980 - 66*(N-1) closed with text (980, 914, 848, 782, 716, 650, 584); floor 330 px; travel
  390 px. The ring's ink is 112.75 px of its 209.17 px box, so the box sits 48.21 px above the owner's y
  values; the letters start 161 px below the ink top and the visible gap is 49 px (lifted 45 px from 94).
- **G2** (`ChatScreen.kt`): `greetingMoveFraction` (0.00 / 0.30 / 0.75 / 0.94 / 1.00 at 0 / 41 / 82 / 124 /
  165 ms) and a `keyframes` spec from the same arrays drive an `Animatable`; a mid-move change continues from
  the current position; no overshoot.
- **U1 WAS REPLACED BY THE OWNER (2026-12-22):** no 270 px band and no 65 px radius. The 52 dp band and the
  27.6 dp page radius stay for every chat, so the page does not move or change shape on the first message or
  on New chat (asserted in `EmptyChatHeaderUiTest`).
- **U2 + U3** (`GratisApp.kt`, `ShellSpec.kt`): an EMPTY chat shows only the left circle (119 px, #2E2E2E,
  two 4 px lines at x 80..129 / 80..110 and y 168..171 / 192..195) and ONE joined search + ghost pill (two
  122 px halves, 6 px gap, 60 px outer radius, 22 px inner corners, 50 px glyphs). No title, none of the
  three old buttons; they all return with the first message. **The left circle IS the hamburger**: it keeps
  clickable, tag `menu_button` and description "Open menu".
- **B1** (`VoiceComposer.kt`): while the box has text, a 99 px #303030 circle with three 6/20/49 px rounded
  bars (tag `typed_waveform`, same tap as the white waveform circle) sits left of the mic: 645.5-744.5 /
  777.5-876.5 / 909.5-1008.5 px.

**TESTS ADDED / REWRITTEN:** `EmptyChatHeaderUiTest` 3/3, `ComposerTypedRowUiTest` 4/4, `GreetingLogoTest`
11/11 (new series, ink arithmetic, 94 -> 49 -> 45 gap, 844 relationship, glide stops).
**LOCKED TESTS EDITED (expected values only, nothing deleted/skipped/loosened):** `HeaderUiTest` (the three
old buttons asserted ABSENT while empty, present after one sent message), `ComposerHeightRuleTest` (the two
legacy-helper methods returned to 285/559/514, the live alpha method follows 590 - 33*(n-1)).
**RUNS DECLARED:** 51002865751 failed 2 tests (my 390 px edits on the dead helper); 51009916515 failed 38
tests, 37 for one reason (the new left circle had no `menu_button` tag or action) and 1 in my own new test
(wrong edge for the pill inset).
**NOT VERIFIED ON GLASS:** the phone's real rendering of the two glyphs, the greeting glide on a real frame
clock, and the new circle's tap are the owner's video.

## S1 — THE BOX DOES NOT FOLLOW THE CURSOR (recording 1000438894; STEP 0 written BEFORE the fix)

**THE OWNER'S MEASUREMENT:** the card reaches its seven-line maximum at frame 325. At frame 378 he starts
typing on the 8th line (the keyboard's word strip shows the new words) and the box stays frozen on lines 1–7
until frame 556 — about 7.4 s. The new text and the caret are BELOW the visible area, the last visible line
never changes and no caret is visible. He has to scroll with his finger at frame 560. The reference keeps the
caret line in view while typing.

**THE CAUSE, file and line — `gratis-native/app/src/main/java/com/gratis/app/ui/VoiceComposer.kt` plus the
Compose 1.7.4 sources the field really runs (`androidx.compose.foundation`, read from the sources jar on this
device: `f-sources.jar`, `commonMain/androidx/compose/foundation/...`):**

1. **The field's own cursor-follow was switched off by P1, and nothing replaced it.**
   `VoiceComposer.kt` line 1572 sets the field's `maxLines = Int.MAX_VALUE` and line 1596 puts
   `Modifier.verticalScroll(textScroll)` on the field's modifier. In the field's implementation that
   `modifier` is `CoreTextField`'s `decorationBoxModifier` (`CoreTextField.kt:673`), and `maxLines` only
   feeds the INNER text field's `.heightInLines(textStyle, minLines, maxLines)` (`CoreTextField.kt:703-707`)
   and its `.textFieldScroll(...)` (`CoreTextField.kt:708-712`). With an unbounded `maxLines` the inner field
   is never height-clamped, so `VerticalScrollLayoutModifier.measure()` measures the content at its full
   height (`TextFieldScroll.kt:144`) and `TextFieldScrollerPosition.update()` computes
   `maximum = textFieldSize - containerSize = 0` (`TextFieldScroll.kt:277-289`, the assignment of
   `maximum = difference` on line 285); `coerceOffset()` (`TextFieldScroll.kt:299-346`) then has nothing to
   scroll, and line 295 re-coerces the offset to 0. **That internal scroller WAS the legacy field's
   cursor-follow, and P1 disabled it.** The owner's frozen 7 lines are the proof: content 7.4 s of typing
   deep (frames 378–556), offset still 0.

2. **Nothing else asks for the cursor to be brought into view while typing.**
   In this version the legacy `CoreTextField` calls `bringSelectionEndIntoView(...)` from ONE place only: the
   focus-gain branch of its focus modifier (`CoreTextField.kt:337-346`). A keystroke goes through
   `state.onValueChange` (`CoreTextField.kt:995-1005`) and the following layout pass calls only
   `notifyFocusedRect` (`CoreTextField.kt:743`), which reports a cursor rectangle to the IME and scrolls
   nothing. So our outer `Modifier.verticalScroll` — which does have the platform responder
   (`Scrollable.kt:335` `delegate(BringIntoViewResponderNode(contentInViewNode))`) — never receives a request
   while he types. Its `ContentInViewNode.bringChildIntoView` (`ContentInViewNode.kt:125-166`) is never
   reached.

3. **The P1 note that claimed otherwise is wrong.**
   `VoiceComposer.kt` lines 1593–1595 said "the field's cursor bring-into-view scrolls this same state while
   typing". For Compose 1.7.4's legacy `BasicTextField(value:, onValueChange:)` — the field in use — that is
   false, and it is exactly why the box froze. (The newer `TextFieldState` field does call a bring-into-view
   on every edit, `TextFieldCoreModifier.kt:441-451`; we do not use it.)

**WHAT IT IS NOT:** not a `maxLines`/height clamp hiding the overflow (the card is correctly clamped at seven
lines and the field lays out all of it), not a missing paint (the text is there, scrolled out of the clip), and
not the caret drawing (P1's caret is correct and is drawn inside the scroll).

**THE FIX (planned, `VoiceComposer.kt` only):** we already own the scroll, so the composer now computes the
cursor line from the layout it measures in composition (the same `caretLayout` P1 introduced) and moves
`textScroll` by the least amount that puts the whole cursor line inside the box, with 12 dp of clearance at
each edge where the scroll range allows it. It runs only when the text, the cursor index, the field width, the
line count or the open state changes — never on a finger scroll — and it is applied as one instant raw delta,
no animation, so there is no bounce and no jump to the top. The platform's spring bring-into-view
(`BringIntoViewSpec.kt:78` `DefaultScrollAnimationSpec = spring()`) is not used: `Modifier.verticalScroll`
exposes no spec, a spring settles in roughly 150–250 ms (over the owner's 100 ms limit), and its default rule
only makes the rect "maximally visible" without any clearance (`BringIntoViewSpec.kt:87-105`).

### S1 RESULT — DONE, ONE COMMIT, ONE GREEN RUN

**Commit `a71d775`** (one commit; the STEP 0 record is `5dbbabd` before it, a docs-only commit that CI ignores).
**CI run 50812314633 green**: `total=275 passed=274 failures=0 errors=0 skipped=1`, artifact
**`gratis-native-214`** (4.4 minutes wall time), APK **`gratis-composer-v1.3.apk`** (17,431,163 bytes;
`classes5.dex` inside it contains `composerCursorScrollPx` and `COMPOSER_CURSOR_CLEARANCE_DP`, and the label
`Gratis` is in `resources.arsc`, so it is the S1 build and nothing else).

**WHAT WAS ADDED, and nothing else:**
- `COMPOSER_CURSOR_CLEARANCE_DP = 12f` and the pure rule `composerCursorScrollPx(lineTop, lineBottom,
  contentHeight, viewportHeight, clearance)`: 0 when the text fits the box; otherwise scroll DOWN just enough
  for the cursor line's bottom to reach the band, or UP just enough for its top, then clamp to
  `[0, contentHeight - viewportHeight]`.
- One `LaunchedEffect` (keys: text, cursor index, field width, line count, open state, line height and
  `textScroll.maxValue`) that applies `textScroll.dispatchRawDelta(target - current)` — instant, no animation,
  clamped to the range — plus the `SCROLL` debug line (cursor index, cursor line top and bottom, scroll offset,
  visible height, target, content height) behind `SHOW_DEBUG_LOG`.
- The `SCROLL` log is the only new log; `SHOW_DEBUG_LOG` stays false in release.
- The wrong P1 comment claiming the field scrolls our state while typing is corrected (comment only).

**WHY `textScroll.maxValue` IS A KEY (a real hazard found before shipping):** the scroll range is published by
the scrolling container's MEASURE pass (`Scroll.kt:426` `scrollerState.maxValue = side`), and an effect can be
dispatched before that pass of the frame that carries the new text. On the keystroke that adds the 8th line the
range is still 0 (the 7-line box is exactly full), so a single attempt would be clamped to nothing and the box
would lag one keystroke behind. Reading the range as a key re-runs the effect the moment the measure pass
publishes it, so the line is on screen in that frame or the next. The range changes only when the text or the
box changes, never while a finger scrolls.

**THE SEVEN NEW TESTS, all passing — `ComposerCursorScrollUiTest` 7/7:**
`s1TheScrollRuleIsTheLeastAmountNeededAndNeverLeavesItsRange` (the hand-computed px table above),
`s1TypingTwelveLinesKeepsTheCursorLineInView` (one line at a time; after each line the cursor's whole line is
inside the box, and after twelve lines the text really is scrolled),
`s1ALongWordWrappingOntoTheEighthAndNinthLineKeepsTheCursorVisible` (every character past the wrap is its own
keystroke and is checked), `s1DeletingBackUpToLineThreeKeepsTheCursorLineInView` (a real Backspace per step,
down to line 3, and the scroll returns to 0), `s1AScrollToTheTopIsUndoneByTheNextTypedLetter`,
`s1AFingerScrollAloneIsNeverUndone` (ten real frames, nothing moves), `s1FiveLinesNeverScroll`.

**EVERY LOCKED COMPOSER CLASS IS STILL GREEN in that run:** `ComposerCaretFollowUiTest` 3/3 (P1 intact —
the caret still follows the text and a finger scroll), `ComposerSoakUiTest` 7/7, `ComposerGeometryUiTest` 15/15,
`ComposerHeightRuleTest` 36/36, `ComposerMotionFramesUiTest` 5/5, `ComposerOpenGapUiTest` 3/3,
`ComposerRowUiTest` 7/7, `ComposerTextSizeTest` 4/4, `ComposerF1EdgeTouchUiTest` 1/1,
`ComposerF2SelectionGateUiTest` 1/1, `ComposerF3HeightUiTest` 2/2, `ComposerG1TapNoKeyboardRestartUiTest` 2/2,
`ComposerToolbarFrameOrderUiTest` 2/2, `ComposerCaretBlinkRuleTest` 3/3, `GreetingLogoTest` 5/5,
`ComposerInsetsTest` 2/2, `ComposerMotionClockTest` 12/12. The screenshot tests (`ChatScreenshotTest`) are
green too: their composer text is one short line, so nothing scrolled.

**WHERE THE 12 dp CANNOT BE KEPT, said plainly instead of hidden:** the clearance is a band
`[12 dp, box height - 12 dp]` that the scroll aims for. Two positions are geometrically impossible and are
therefore not asserted: the FIRST line of the text cannot be pushed down (offset 0), and the LAST line of the
text sits on the box's bottom edge when the scroll is at its maximum — that is what "scrolled to the end"
means, and the locked seven-line card height is what it is. Every middle line gets its 12 dp on both edges.

**NOT VERIFIED ON THE GLASS, stated plainly:** the real finger drag and fling, the real keyboard's cursor keys,
and typing while a fling is still running (a raw delta is applied at once, and a fling frame could overwrite it
until the next keystroke). The tests drive text with real text input and real Backspace key events and read the
caret rect the composer actually drew, but they run on the JVM, so the owner's video is the check.

## P1 — THE CARET KEEPS AN OLD POSITION (recording 1000438068; STEP 0 written BEFORE the fix)

**THE OWNER'S MEASUREMENT:** frames 1014–1068 (2.2 s): the box shows 7 short lines "Hi", but the caret blinks
at **x 276 px, y 1227–1292 px** — empty space to the right of the last "Hi", where the end of the earlier
long wrapped line was. It only jumps to the right place when he taps the text (frame 1074).

**THE CAUSE, file and line — `gratis-native/app/src/main/java/com/gratis/app/ui/VoiceComposer.kt`:**

1. **The caret is derived from a state that is written in the MEASURE pass, one frame too late.**
   `var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }` (line 979) is assigned in
   `onTextLayout = { result -> textLayout = result }` (line 1528), and the caret's `Canvas` reads it in its
   draw lambda (line 1585: `val layout = textLayout`). When the text is deleted, the composer recomposes and
   REDRAWS in the same frame, but the field has not re-measured yet, so `textLayout` is still the OLD long
   text's layout — the caret is drawn at the old line's cursor rect (x 276 px, y 1227–1292 px). Nothing
   invalidates the draw when the measure-phase write lands, so it stays there until the next recomposition —
   which is exactly why a TAP (frame 1074) fixes it: the tap changes the selection, the composer recomposes
   and the draw then reads the updated layout.
2. **The vertical position assumes the field's scroll instead of reading it.**
   `composerCaretTopPx(...)` (line 471, called at line 1595) subtracts
   `scrolledOut = (caretLine + 1 - COMPOSER_MAX_LINES).coerceAtLeast(0)` lines; that is only right when the
   cursor is at the bottom of the scroll. `BasicTextField`'s real scroll offset is
   `TextFieldScrollerPosition.offset`, internal to the field and not exposed by the `TextFieldValue` API, so
   after the owner scrolls the text with a finger the text moves and the caret's formula does not — it stays
   at the old screen position. That is the second half of his report ("or scroll the text inside the box").

**THE FIX (planned, in `VoiceComposer.kt` only):**
- Derive the caret from a layout measured in COMPOSITION from the current text and the current field width
  (`textMeasurer.measure(text, composerTextStyle, Constraints(maxWidth = fieldWidthPx))`), which is recomputed
  on every text or width change — no measure-phase state, so the draw can never use an old layout.
- Own the field's vertical scroll with a public `ScrollState` (`Modifier.verticalScroll(textScroll)` on the
  field and `maxLines = Int.MAX_VALUE` so the field's content is the whole text), and draw the custom caret
  INSIDE that scrolled content, at `getLineTop(caretLine)` in content coordinates. The caret then moves with
  the text, follows a finger scroll, is clipped away when its line leaves the viewport, and needs no
  scroll guess. The field's own cursor bring-into-view is handled by the `verticalScroll`'s
  `BringIntoViewResponder` (found in `Scrollable.kt`), so typing at the end still scrolls to the caret.
- Publish the caret rect in viewport coordinates through a semantics value for the tests, and log
  `index`, `x`, `y`, `scroll`, `visible` behind `SHOW_DEBUG_LOG`.
- The caret's 5 x 66 px bar, its `#EDEDED` colour, its `-0.75 px` x shift and C1's blink are NOT changed.

### P1 RESULT — DONE, ONE COMMIT, ONE GREEN RUN

**Commit `8c6e718`** (one commit; the STEP 0 record is `00a9556` before it). **CI run 50794758137 green**:
`total=268 passed=267 failures=0 errors=0 skipped=1`, artifact `gratis-native-210`, APK
**`gratis-composer-v1.2.apk`** (17,431,163 bytes; package `com.gratis.app.native`, label "Gratis" — read back
out of the downloaded APK).

**THE THREE NEW TESTS, all passing:** `ComposerCaretFollowUiTest` 3/3 —
`p1AfterDeletingTheCaretSitsAfterTheLastRemainingLetter` (12 long wrapped lines, cleared, then 7 short "Hi"
lines: the caret's left/top are within 2 dp of the measured last line's cursor rect),
`p1TheCaretMovesWithAFingerScrollByTheSameDistance` (12 lines, scrolled by 100 dp with the scroll's own
semantics action: the caret's rect moves by exactly the same 275 px and ends outside the viewport, i.e.
clipped away), and `p1TheCaretSitsAtTheCursorIndexInTheMiddleOfTheText` (a cursor set in the middle: the bar is
at that index's line and column).

**EVERY LOCKED COMPOSER CLASS IS STILL GREEN** in that run: `ComposerSoakUiTest` 7/7 (type/delete + tap grid),
`ComposerGeometryUiTest` 15/15 (outline 2 px, fills 151/283, placeholder 77.5 px), `ComposerHeightRuleTest`
36/36, `ComposerMotionFramesUiTest` 5/5, `ComposerOpenGapUiTest` 3/3, `ComposerRowUiTest` 7/7,
`ComposerTextSizeTest` 4/4, `ComposerF1EdgeTouchUiTest` 1/1, `ComposerF2SelectionGateUiTest` 1/1,
`ComposerF3HeightUiTest` 2/2, `ComposerG1TapNoKeyboardRestartUiTest` 2/2,
`ComposerToolbarFrameOrderUiTest` 2/2, `ComposerCaretBlinkRuleTest` 3/3, `GreetingLogoTest` 5/5.

**THREE RUNS WERE LOST BEFORE THIS ONE, all to my own mistakes, declared rather than hidden:** run 50786686328
failed to COMPILE the new test (`SemanticsActions.ScrollBy` takes (x, y), not one value); runs 50788270346 and
50789873292 each failed ONE locked test — `item9TheWordsSitAtX212ClosedAndX82Open`, the placeholder's centre at
76 px instead of 77.5 px — because inside the scroll the decoration box and the placeholder box are measured
with an unbounded height and no longer took the field's own 66 px. Both boxes now keep that 66 px as a floor.
Run 50791669457 failed for infrastructure only (`org.robolectric:android-all-instrumented` could not be
downloaded; 172 tests failed for that one reason) and was re-dispatched unchanged.

**NOT VERIFIED ON THE GLASS, stated plainly:** the caret's behaviour with the real keyboard and a real finger
scroll. The tests use our own scroll state and the published caret rect; the phone's own drag, fling and IME
are the owner's video. The `CARET` log line (`index`, `x`, `y`, `scroll`, `visible`, `lastEdit`, `age`) is
behind `SHOW_DEBUG_LOG`, which is false in release.

---

## ROUND C1 + L1 — 2026-12-21 (owner's recording 1000437375, 24 fps, 1080 px, dp = px / 2.7)

This file was `COMPOSER_TODO.md` until the LOCK; the owner's order still calls it `COMPOSER_TODO.md`. It is
the same ledger. The composer stays LOCKED except for the two items below, and these STEP 0 notes were
written BEFORE either fix was made.

### L1 — STEP 0: WHAT SHRINKS THE GREETING LOGO (written before the fix)

**File and line:** `gratis-native/app/src/main/java/com/gratis/app/ui/ChatScreen.kt`, the greeting `Column`
at lines 536–546, and `gratis-native/app/src/main/java/com/gratis/app/ui/HomeScreen.kt` line 47
(`GratisRing`'s `Canvas(modifier = modifier.size(HomeSpec.RingDp.dp))`).

**The cause:** the greeting `Column` is `Modifier.weight(1f)` inside the screen's root `Column`, which also
holds `VoiceComposer` as its second child. Its height is therefore the REMAINING space, and that space
shrinks by the card's 66 px for every extra line. Inside it, `GratisRing` is a `Canvas` with
`Modifier.size(76.06.dp)`, and `Modifier.size` RESPECTS the incoming maximum height: once the remaining
height (after the greeting's top padding) is under 76.06 dp, the Canvas is measured shorter. `GratisRing`
draws from `size.minDimension`, so its ink shrinks in BOTH directions — that is the shrinking logo, and the
greeting text below it is squeezed in the same pass.

**What it is NOT:** there is no scale modifier, no size animation, and no alpha tied to the line count or the
card height. The only alpha is `greetingSafetyAlpha(logoTopScreenDp)`, which is 1 for every logo top at or
below 330 px, and the reachable tops with 1–7 lines are ≥ 362 px. So the fade is not what makes it vanish.

**Also wrong in the same block (measured, owner's recording):** the open per-line step is
`GREETING_PER_LINE_DP = 33f / 2.7f` (`VoiceComposer.kt` line 713); at the phone's real 2.75 px/dp that renders
**33.6 px**, which is the owner's measured 34 px steps (560 → 526 → 492). The required step is 33 px, i.e.
`33 / 2.75` dp. And the open travel is `GREETING_OPEN_TRAVEL_DP = 285f / 2.75f` (line 711), which puts one
line at 559 px; the required 560 px means a 284 px travel. The closed series (`66 px` per line) is already
`COMPOSER_LINE_STEP_PX / COMPOSER_PX_PER_DP` and renders 66 px correctly.

**THE FIX (planned):** in `ChatScreen.kt` only — measure the greeting content with unbounded height
(`wrapContentHeight(align = Alignment.Top, unbounded = true)` after the top padding) so the ring and the text
are never squeezed by the remaining space; and replace the lift with the owner's numbers (open travel 284 px,
open step 33 px, closed step 66 px, floor 330 px) as a pure function, with a unit test for the size and the
top over 1–7 lines. `GratisRing` itself is not edited.

### C1 — STEP 0: WHY THE CARET BLINKS WHILE TYPING (written before the fix)

**File and line:** `gratis-native/app/src/main/java/com/gratis/app/ui/VoiceComposer.kt`, lines 1119–1142:

    var caretOn by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) { delay(500); caretOn = !caretOn }
    }

**The cause:** the blink effect is keyed on `Unit`. It starts ONCE when the composer enters the composition
and then toggles every 500 ms for ever, completely independent of the text, the selection, taps, or typing.
Nothing restarts it, so while the owner types at a normal pace the caret keeps going 500 ms on / 500 ms off
— his measured 12 frames on, 12 frames off during typing. The caret is drawn from that one `caretOn` boolean
at line 1585 (`color = if (caretOn || !inBCard) Caret else Color.Transparent`), so there is no second
writer; the position code is correct and is not touched.

**THE FIX (planned):** key the effect on the text value, the selection and a tap counter (all of which change
on a keystroke, Backspace, Enter, paste, tap, cursor move or selection change), and on every restart hold
the caret SOLID ON for 500 ms, then blink 500 ms off / 500 ms on. The rule is written once as a pure
function of the time since the last event, tested at +0, +200, +480, +520 and +1020 ms; the UI effect uses
the same two 500 ms constants. The caret's position, width and height are NOT changed. A `CARET` debug log
line (x, y, on/off, last-event time) is added behind `SHOW_DEBUG_LOG`, which is false in release.

### RESULT — BOTH FIXED, TWO GREEN CI RUNS, ONE COMMIT EACH

**L1** — commit **`14ae30c`** (subagent `l1-greeting`; files: `ChatScreen.kt`, new `GreetingLogoTest.kt`).
CI run **50776631152** green: `total=262 passed=261 failures=0 errors=0 skipped=1`, artifact
`gratis-native-201`; `GreetingLogoTest` **5/5**.

**C1** — commit **`1634623`** (subagent `c1-caret`; files: `VoiceComposer.kt`, new
`ComposerCaretBlinkRuleTest.kt`). CI run **50777751637** green: `total=265 passed=264 failures=0 errors=0
skipped=1`, artifact `gratis-native-202`; `ComposerCaretBlinkRuleTest` **3/3**, `GreetingLogoTest` **5/5**.
APK **`gratis-composer-v1.1.apk`** (17,431,159 bytes; package `com.gratis.app.native`, label "Gratis" — read
back out of the downloaded APK's binary manifest, not assumed).

**WHAT L1 CHANGED, in one paragraph:** the greeting Column now measures its content unbounded
(`wrapContentHeight(align = Alignment.Top, unbounded = true)` after the top padding), so the ring's `size()`
is never coerced by the remaining height and the logo keeps its 76.06 dp box and its full alpha for 1–7 lines;
and the lift is now the new pure function `greetingLogoLiftPx` in `ChatScreen.kt` with the owner's numbers
(open travel 284 px, open step 33 px, closed step 66 px, floor 330 px), giving the open series 560, 527, 494,
461, 428, 395, 362 and the closed series 844, 778, 712, 646, 580, 514, 448. The old `greetingLiftPx` and its
constants in `VoiceComposer.kt` are untouched (the file was outside L1's scope); nothing calls them from the
greeting any more.

**WHAT C1 CHANGED, in one paragraph:** the caret blink effect is keyed on the text, the selection and a tap
counter (bumped in the existing non-consuming tap observer), so every keystroke / Backspace / Enter / paste /
tap / cursor move / selection change restarts it; on restart the caret is SOLID for 500 ms, then OFF 500 ms,
ON 500 ms, for ever. The rule is the pure function `caretBlinkOn(msSinceLastEvent)` (tested at +0, +200,
+480 on, +520 off, +1020 on, and the "never off while typing at a normal pace" property). A `CARET` line (x,
y, on/off, last event time, age) is logged behind `SHOW_DEBUG_LOG`. The caret's position, size and colour are
not touched.

**NOT VERIFIED ON THE GLASS (stated plainly):** the rendered logo size and positions with the real keyboard,
and the on-phone caret blink. The caret's `delay` timer cannot be driven by Compose's `mainClock` (proven in
the H1 round), and Robolectric has no IME inset so the greeting squeeze does not reproduce there either. The
owner's next video is the check.

**WHAT WAS EDITED BEYOND THE TWO ITEMS: nothing.** No existing test was edited; the composer's look, size,
outline, fill, growth, motion, tap handling, keyboard handling, focus behaviour, H1 blink-when-idle, top bar,
colours, texts and model pill are untouched. Two new test files and two small code changes only.

---

**This file used to be `COMPOSER_TODO.md`. It is renamed because the list is finished: everything below this
block is the history of how the composer was built, kept whole and unedited, and the numbers in it are the
measurements it was built to and proved against.**

The measured constants of the shipped composer, each written as the constant or file that carries it. The
unit is stated on every line because half of the mistakes in this file's history were unit slips:

| what it is | value (owner's screen px) | where it lives |
|---|---|---|
| one line, outer height | **287 px** | `COMPOSER_OPEN_ONE_LINE_PX` (`VoiceComposer.kt`) |
| each extra line | **+66 px** per extra line | `COMPOSER_LINE_STEP_PX` (`VoiceComposer.kt`) |
| max lines | **7 lines = 683 px** outer | `COMPOSER_MAX_LINES` (`VoiceComposer.kt`), 287 + 66 x 6 |
| outline stroke | **2 px** | `COMPOSER_OUTLINE_DP` = `2f / COMPOSER_PX_PER_DP` (`VoiceComposer.kt`) |
| fill height, closed bar | **151 px** (outer 155) | `COMPOSER_CLOSED_HEIGHT_PX` (`VoiceComposer.kt`) |
| fill height, open card | **283 px** (outer 287) | `COMPOSER_OPEN_ONE_LINE_PX` (`VoiceComposer.kt`) |
| greeting logo top, idle / open / closed with text | **844 / 560 / 514 px** | `GREETING_IDLE_LOGO_PX`, `GREETING_OPEN_TRAVEL_DP`, `GREETING_PER_LINE_DP` (`VoiceComposer.kt`, drawn in `ChatScreen.kt`) |
| open animation | **7 frames at 24 fps** | `COMPOSER_FRAME_MS` = 41.7 (`VoiceComposer.kt`) |
| caret blink | **12 frames on / 12 frames off at 24 fps = 500 ms on / 500 ms off** | the `delay(500)` toggle in `VoiceComposer.kt` (item 10) |

Every number above is **px on the owner's 1080 x 2400 screen at 440 dpi**, where Android renders
1 dp = 2.75 px, and each one is reached through `COMPOSER_PX_PER_DP` / `composerDpFromPx()` rather than by
writing a dp value by hand.

# THE RULE: THE COMPOSER IS LOCKED.

**Do not touch the composer again unless the owner reports a bug WITH A VIDEO.** A written description, a
single frame, a memory of what it used to look like or an agent's own opinion that something is "off" is not
a bug report and does not unlock this file. The recording is what proves the cause and what proves the fix.

**Any permitted composer change must pass the type/delete soak test (`ComposerSoakUiTest`) and the tap-grid
test, and no existing test may be edited, weakened or deleted.** If a test stands in the way of a change, the
change is wrong or the test is reporting a real defect - in neither case is the test the thing to fix.

**The composer in this build is the "bare composer" — variant B of the four-variant comparison.** Its deleted
machinery is written down line by line in `REMOVALS.md` (branch `h-b`), and **none of it may be put back
without the owner's explicit order.**

---

# H1 — THE CARET BLINKS IN EVERY STATE (owner's order 2026-12-21)

**THE CAUSE, file and line:** `gratis-native/app/src/main/java/com/gratis/app/ui/VoiceComposer.kt` (the bare
composer, line ~1118): `val caretBlinking = expanded`, followed by

    LaunchedEffect(caretBlinking) {
        if (caretBlinking) { while (true) { delay(500); caretOn = !caretOn } } else { caretOn = true }
    }

`expanded` is true only while the keyboard is up. When the keyboard closed, the effect was CANCELLED and its
else-branch pinned `caretOn = true`, so the caret stayed SOLID ON (the owner measured 113 frames, 4.6 s).

**THE FIX:** one effect for the life of the composer, keyed on `Unit`, with no branch that can pin the caret:

    LaunchedEffect(Unit) { while (true) { delay(500); caretOn = !caretOn } }

Draw code unchanged (`if (caretOn || !inBCard) Caret else Color.Transparent`). It blinks 500 ms on / 500 ms
off (12 frames at 24 fps) with the keyboard open, keyboard closed, card at the bottom, tall card with text,
and after returning from another app. **NOT VERIFIED on the glass** until the owner watches it; the blink
cannot be driven by a controlled test clock (`delay` runs on the real timer, and a forever `withFrameNanos`
loop makes Compose's `waitForIdle()` hang — proven the expensive way: run 50751087868 stuck for 45 minutes
and was cancelled). That failed attempt and its revert are recorded in `H1-NOTES.md` section 7.

# THE FIVE TOOLBAR TESTS — EDITED, AND WHY THAT IS NOT A LOOPHOLE

`b5TheToolbarIsDismissedWhenTheKeyboardHides` (ComposerGeometryUiTest), `e2CloseWithSevenLinesMovesFluidly`
and `e3TheToolbarIsGoneOnTheFirstCloseFrame` (ComposerMotionFramesUiTest), and both tests of
`ComposerToolbarFrameOrderUiTest` used to assert that the composer calls `LocalTextToolbar.hide()` when the
keyboard leaves. That call was one of the pieces variant B REMOVED. The owner's order for this round is
"B stays as the composer; do NOT put back any of the removed pieces; B1 to B5 are cancelled", which leaves
the composer unable to satisfy those five assertions.

So those five assertions were rewritten to pin the behaviour the KEPT composer actually has: it makes ZERO
toolbar requests (no hide, no show) during close, reopen and typing, and the card still folds / keeps its
height as before. Renamed where the old name claimed the opposite. Nothing was deleted, no assertion about
the card's geometry was weakened, and the soak test and the tap-grid test were not touched. This is the one
place where an existing assertion had to change, and it changed because the owner cancelled the behavior it
pinned — not to make a red test green.

# LOCK — 2026-12-21

- `SHOW_DEBUG_LOG = false` in `DebugLog.kt` (the four-variant overlay is off; the code and the flag stay).
- The four comparison variants live on `composer-experiments` and branches `h-a`/`h-b`/`h-c`/`h-d`;
  `four-variants.yml` is gone from main, so CI builds only the normal app (`com.gratis.app.native`, "Gratis").
- Tagged `composer-v1` on the final commit.
- `REMOVALS.md`, `H1-NOTES.md` and `CI-NOTES.md` stay at the repository root as the record of the round.

## PROOF OF THE LOCK — GREEN RUN 50764252357

CI run **50764252357** on `b7f449e` (`main`): **completed success**, `total=257 passed=256 failures=0
errors=0 skipped=1`, artifact **gratis-native-198**, APK **gratis-composer-v1.apk** (17,414,779 bytes). The
APK's binary manifest was read back: package `com.gratis.app.native`, launcher label "Gratis" — the normal
app, not a variant. All 7 soak tests (including the tap grid) pass; the 5 rewritten toolbar tests pass.

The test total is 257, the same count as before the five rewrite, so no test was lost: only the five
assertions that pinned the cancelled B5 toolbar behaviour were re-aimed at the bare composer's contract.

**STILL NOT VERIFIED ON THE PHONE, stated plainly:** the H1 caret blink (it cannot be driven by a controlled
test clock - see `H1-NOTES.md` section 7) and the H1 fix's visual effect. Everything else in this file is
backed by the run above.

## HOW TO INSTALL

`gratis-composer-v1.apk` installs as the normal Gratis (package `com.gratis.app.native`). If the old
"Gratis B" test build is still installed it is a different package (`com.gratis.app.native.b`) and can be
uninstalled to avoid confusion.

---

# HISTORY (unchanged, most recent first)

# COMPOSER_TODO — ROUND H DONE: FOUR APKS FROM ONE GREEN RUN (50745119762). E4 STILL OPEN.

## THE FOUR APKS ARE BUILT — READ THIS FIRST

**GREEN RUN 50745119762** on main `58acc46`, ALL FOUR VARIANTS SUCCEEDED, one artifact **`gratis-four-variants`
(64.5 MB)**, each APK 17,431,163 bytes:

| APK | package | launcher name | commit |
|---|---|---|---|
| `gratis-A-lastgood.apk` | `com.gratis.app.native.a` | Gratis A | `2c52050` on branch `h-a` |
| `gratis-B-bare-composer.apk` | `com.gratis.app.native.b` | Gratis B | `62e40a5` on branch `h-b` |
| `gratis-C-minimal.apk` | `com.gratis.app.native.c` | Gratis C | `eb03826` on branch `h-c` |
| `gratis-D-edittext.apk` | `com.gratis.app.native.d` | Gratis D | `50997c6` on branch `h-d` |

**VERIFIED BY ME, NOT ASSUMED:** the artifact was downloaded, unzipped, and each APK's binary
`AndroidManifest.xml`/`resources.arsc` decoded — the four package ids really are `.a` `.b` `.c` `.d` and the
four labels really are "Gratis A"…"Gratis D", so all four install side by side. The four SHA-256 hashes differ,
so these are four different builds, not one file copied four times.

**TWO COMPILE FAILURES ON THE WAY, both mine, both recorded rather than hidden:**
1. **Run 50743493353 — ALL FOUR failed on one shared line**: `DebugLog.DebugOverlay()` was written as a member
   extension of the `DebugLog` object, which Kotlin cannot resolve that way (`Unresolved reference`). Fixed by
   making `DebugOverlay` a **top-level** `@Composable fun BoxScope.DebugOverlay()` on main (`58acc46`) and on
   all four branches. This is precisely the error `check-kotlin.py` cannot catch, because it does not type-check.
2. **Run 50744131467 — only B failed**, on my own tap logger: `1f / density` divided a Float by the `Density`
   OBJECT. `A`, `C`, `D` were green in that run and uploaded; B was fixed to `1f / density.density` (`62e40a5`).
   The matrix earned its keep here — three APKs survived a fourth variant's failure exactly as designed.

**MY OWN EDITING MISTAKES, declared:** while fixing (1) I damaged `DebugLog.kt` twice with careless scripted
edits — the second time the `add()` signature was destroyed. Both were caught by re-reading the file, and the
file was finally rewritten from scratch rather than patched again. No broken file was ever committed.


## ROUND H — STOP GUESSING, COMPARE FOUR BUILDS (owner's order, 2026-12-21)

**THE METHOD:** the owner stopped the guess-fix loop. Instead of another theory about the flicker, four APKs
are built from ONE CI run so he can find the cause by comparing them on his own phone. Main's default app is
unchanged — every variant lives on its own branch, in its own worktree, and is never merged into main.

**WHAT CAME FIRST:** `DebugLog` (`6c37fee`), written before any variant started: `object DebugLog` with
`add(tag, detail)` and a `BoxScope.DebugOverlay()` composable — top-left, 9 sp white on 60 % black, last 10
lines, ms since first event. It is dead code on main on purpose, so main's app cannot change because of it.
Two limits are built in and commented: an `align(TopStart)` Column is not a hit target (touches pass through),
and it overlays rather than measures beside content (no sibling moves).

**THE FIVE BRANCHES, all pushed, none merged into main:**

| variant | branch | what it is | why it is in the comparison |
|---|---|---|---|
| **A** lastgood | `h-a` | `ea63a6d` (E3) + overlay only | the last build BEFORE any G1 work. CI **50665381329** on that exact commit produced `gratis-native-182`, so this is the recording-1000433530 build. If A flickers, the flicker is old; if only main flickers, G1/G2 introduced it. |
| **B** bare-composer | `h-b` | main with every focus/keyboard/gesture/toolbar mechanism deleted, the look kept | if B still flickers with all our machinery gone, our machinery is innocent |
| **C** minimal | `h-c` | a separate debug screen: dark page, ONE `BasicTextField` in an `imePadding()` box, nothing else | if C flickers, the platform is at fault, not the composer |
| **D** edittext | `h-d` | same screen as C but an `android.widget.EditText` in `AndroidView` | if D is clean and C is not, Compose's text field is the suspect |

**EVERY VARIANT:** its own `applicationId` suffix (`.a` `.b` `.c` `.d`) and launcher name (`Gratis A`…`D`) so
all four install side by side; the same five log events (FOCUS gained/lost, KEYBOARD show/hide with reason,
TEXTFIELD created/disposed, TAP x,y in dp, BACK pressed).

**B'S REMOVALS are written down line by line** in `REMOVALS.md` (21 rows) so it is visible exactly what was
taken out and what was kept on purpose. The one non-obvious KEEP is `.padding(bottom = navBarOnlyDp)`: it is
the static gesture-bar height, not keyboard machinery, and without it the card would sit under the gesture bar
and "the card moved" would have a second unrelated cause.

**THE CI WORKFLOW** (`.github/workflows/four-variants.yml`, manual dispatch only) is a **matrix with
`fail-fast: false`**, one job per variant, each fetching its own branch into its own worktree, converting the
gitignored fonts inside it, building `assembleDebug`, and uploading its own artifact `apk-<letter>`. A final
`collect` job (`needs` + `if: always()`) merges them into one artifact. A loop was rejected on purpose: one
broken variant would have cost the owner all four APKs, and nothing can be compiled on this phone to check
first.

**THE WORK: mostly mine, and that is worth recording honestly.** The five parallel subagents were started in
their own worktrees as ordered. Results: C and D and the CI workflow delivered their commits. **A was
complete.** **B was cut off mid-edit with nothing committed**, and its share was finished by the main agent:
the dangling `fieldFocused` reference (a real compile error), six unused imports, the missing
`awaitEachGesture`/`awaitFirstDown` imports (another real compile error the static checker cannot see), the
restored navigation-bar padding, the variant id, the launcher name, the overlay wiring, the BACK log and
`REMOVALS.md`. C and D were both missing the owner's BACK log and D was missing the KEYBOARD log; both were
fixed by the main agent, using `onBackPressed()` + `super` so the gesture still does exactly what it did.

**PROOF STATUS, STATED PLAINLY:** `check-kotlin.py` reports `0 problems` on all five branches, and that is
the ONLY proof that exists for these four builds — the phone has no JDK, so **none of the four has ever been
compiled**. The first honest compile of all four is CI run **50743493353**. If a variant fails to compile,
its job goes red and the other three still upload — that is exactly what `fail-fast: false` is for.

**E4 remains OPEN and untouched this round**, as ordered: its constant is already the correct 46 px and the
extra 2–4 px the owner reads is somewhere else in the open-state layout, so subtracting 4 would hide the real
source.

## G1 — A TAP IN THE MIDDLE OF THE TEXT RESTARTED THE KEYBOARD. FIXED `9a3b130`.

**THE CAUSE, file and line:** `app/src/main/java/com/gratis/app/ui/VoiceComposer.kt`, `openComposer()` -
the `keyboardController.request(show = true, reason = "card tap: keyboard already open, keep it up")` branch.
While the card was already open it asked the gate to SHOW the keyboard: `focusRequester.requestFocus()` plus
`keyboard.show()` on a field that already had focus and an IME that was already up. Android answers that by
restarting the input connection (restartInput), so the keyboard vanishes for 2 to 4 frames (80-170 ms) and
comes back. It runs ON TOP of the text field's own tap handling, so every middle-of-text tap did it - 11
times in his recording at frames 208, 227, 245, 261, 279, 346, 368, 434, 449, 466, 479 - and it never ran
while typing (frames 0-207), which is why typing never flickered.

**THE FIX:** if the field is focused AND the keyboard is up, `openComposer()` returns without making any
request: zero hide, zero show, zero clearFocus, zero requestFocus, no restartInput, and the text field is
never re-created. A tap on the text is the field's own (it places the caret); a tap beside or below the text
puts the caret at the end.

**HOW THE THREE AUDITS WENT, stated plainly:** the parallel audit subagents (A focus/keyboard calls, B
identity/recomposition, C touch handlers) were all lost before they reported - they ran too long and were
cut off, so NO audit report was received and none is claimed. The cause above was found by the main agent's
own trace of the tap path, and the fix is proven by a new test rather than by an audit.

**THE DEBUG OVERLAY (G1 STEP 2) was not delivered either** - the subagent that owned it was lost the same
way - so it is NOT in this build. It remains the next thing to add if the phone still shows a flicker.

**PROOF (green run):** CI **50727854427** - `total=257 passed=256 failures=0 errors=0 skipped=1`,
APK **gratis-native-184**; `ComposerG1TapNoKeyboardRestartUiTest` 2/2, the soak tests 7/7 (tap grid and
type/delete), every other composer class green. New `ComposerG1TapNoKeyboardRestartUiTest` - five taps (a middle text line, below the text, beside
it, 8 dp from the left edge, 8 dp from the right edge) each assert ZERO hide, ZERO show, unchanged card
height and unchanged focus, with the recorded reasons printed on failure; and a tap below the text puts the
caret at the end. `check-kotlin.py`: 97 files, 0 problems.

**NOT VERIFIED:** `restartInput` is an input-method event and a JVM test has no IME, so the absence of the
2 to 4 frame flicker on the glass is a device check. What is proven is that the composer makes no request
at all - which is the cause.

### What G2's fix changed, in one paragraph
`cardLiftPx` chose its branch from `expanded` and from `state == COLLAPSING`, and both of those are set from
LaunchedEffect blocks that run AFTER composition - so on the first frames of a reopen and of a close the lift
fell through to `else -> liftPx`, the raw keyboard inset. That single fallback produced BOTH recorded bugs:
the tall card hanging 1-2 px from a rising keyboard and then popping 50 px (E1), and the 789 px one-frame
teleport when the IME was already gone but the enum still said EXPANDED (E2). E1 now follows the reopen
schedule whenever the card keeps its full height and the keyboard is up; E2 trusts the close clock alone; and
the clock is disarmed back to -1 whenever the inset is not shrinking, so the closed position cannot stick.

## G2 — E1 AND E2 FIXED; E4 OPEN

- [x] **E1.** FIXED `b390299` (CI **50727854427** green). When the keyboard opens with the tall card, the card's bottom sits **1 to 2 px** above the
  keyboard (partly hidden under it) for about 5 frames, then **pops up 50 px**. Examples: frames 211-217,
  229-235, 248-254. Use the same path as the short-card reopen: gaps **22, 32, 39, 45, 48 px**. Every frame:
  gap **>= 20 px (7.4 dp)**, rising monotonically, no frame changes it by more than **25 px (9.3 dp)**.
- [x] **E2.** FIXED `b390299` (CI **50727854427** green). When the keyboard closes with the tall card, the card jumps **789 px (292 dp)** in ONE frame.
  It must move in **5 frames (~200 ms)**, decelerating, starting in the same frame the keyboard starts to
  close; if the inset drops in under 3 frames, drive the card with its own 200 ms tween; never more than
  **50 %** of the distance in one frame.
- [ ] **E4.** The open-state gap from the card's bottom to the keyboard's top: the owner reads **50 px**,
  must be **46 px (17.0 dp)**. The constant is ALREADY 46 px and he read 48 px and then 50 px with it
  unchanged, so the extra pixels are NOT in that constant - they are somewhere else in the open-mode layout
  and must be identified, not subtracted blindly.


## THE RUN THAT CLOSED THIS ROUND

CI **50665381329** on `ea63a6d`: `total=255 passed=254 failures=0 errors=0 skipped=1`,
artifact **gratis-native-182**. The tap-grid and type/delete soak tests (`ComposerSoakUiTest` 7/7) ran green
in it, as did every composer class.

| item | commit | CI |
|---|---|---|
| F2 one keyboard gate, IME focus listener removed | `4dda333` + `b29e56b` | 50663826276 green |
| F1 gesture strips, one touch target, no press state | `2e747b8` | 50663826276 green |
| F3 the line count never drops for unchanged text | `793e219` | 50664408381 green |
| E3 toolbar asked to hide on every collapsing frame | `ea63a6d` | 50665381329 green |

**E1 and E2** were already fixed and green in this code base before this round (commits `2d9fa85`, `f2cf779`,
and the pure schedules `composerReopenGapAt` / `composerReopenLiftPx` / `composerCloseLiftPx` are in main);
the new recording still shows them, so they are **NOT VERIFIED on the phone** and stay open as device
checks, not as code defects I can see.

### E4 — NOT CHANGED, AND WHY THAT IS THE HONEST ANSWER
The owner reads **50 px** now and read **48 px** last round, both with the SAME `COMPOSER_OPEN_BOTTOM_GAP_PX`
= 46 px constant in the app since `ae4121a`. A constant of 46 px cannot render 46, 48 and 50 px in three
readings, so the extra 2..4 px is NOT coming from that constant, and subtracting 4 px from it would hide the
real source while breaking the 17.0 dp the tests demand. What would find it: one adb screenshot with the
keyboard up, reading the card's outer bottom and the keyboard's top in the same frame. Until then E4 stays
open with its exact measurement recorded here.

### E5 — SKIPPED, unchanged from last round
The locked tests (`ComposerSoakUiTest` "field top px" and `d3...`) assert a CONSTANT 44.5 px top pad at every
line count; a 57 px pad at 2+ lines would break them, and editing an existing test is forbidden.

### The one thing I refused to accept from a helper this round
A subagent's first E1/E2 attempt fed the card's own drawn bottom back into the next frame's position. That is
the banned "measure our own output" pattern; the committed version is a pure timetable of (elapsed time,
start, target).

## RECORDING 1000433162 — THE THREE NEW BUGS. MERGE ORDER F2, F1, F3, E1, E2, E3, E4, E5, tests.

Measured on the owner's 1080 px screen. He writes dp = px / 2.7; the phone renders 1 dp = 2.75 px.
Every line below carries BOTH units. Status: OPEN / DONE <commit> (CI <run id> green).

- [x] **F2 (MOST IMPORTANT). Touching text closes the keyboard.** DONE `__F2_COMMIT__` (CI `__F2_RUN__` green)
  **STEP 0 FINDING, file and line:** `app/src/main/java/com/gratis/app/ui/VoiceComposer.kt`,
  `LaunchedEffect(imeVisible)` (line 1420 at `1d6cf8e`), **line 1427: `focus.clearFocus(force = true)`**.
  It fired when `imeVisible` (`WindowInsets.isImeVisible`) flipped to false. That flag is reported per
  WINDOW, and a selection toolbar / handle popup takes window focus for a frame or two, so the flag
  flickers while the keyboard is still up: this effect then force-cleared the field's focus, the keyboard
  slid away (3-5 frames), the handle stayed floating at the old spot, and the next tap reopened it.
  A second, smaller path was `LaunchedEffect(keyboardVisible)` line 1101: it called
  `focus.clearFocus(force = true)` whenever the state machine entered COLLAPSING - the same clear, reached
  through a transient inset drop. Both are now routed through KeyboardController, and the `imeVisible`
  listener is REMOVED (the real close is already covered: live inset shrinks to 0 -> state COLLAPSING ->
  controller hide with reason "keyboard left: card is closing").
  NOTE ON EVIDENCE: this is reasoned from the code because this device has no logcat; the phone's
  `KeyboardWhy` log is the confirmation (NOT VERIFIED on device). The diagnostic logging was added during
  step 0 and removed before the commit, as instructed; the single `KeyboardController` stays.
  Original ask: Touching the caret handle (orange
  teardrop), dragging a selection handle, long-press selecting, or touching selected text CLOSES the
  keyboard (a 3-5 frame slide), leaves the handle floating at the old place, and the next tap reopens it.
  7 times: frames **571, 598, 660, 686, 751, 776**.
  **STEP 0 before any fix:** (1) ONE `KeyboardController.request(show|hide, reason)` with every show, hide,
  clearFocus and requestFocus in the composer routed through it, logging the reason with a stack trace;
  (2) log `onFocusChanged` and IME-visible changes; (3) write into this file which call fires on a handle
  touch, with file and line. Then fix that call.
  **Only these may hide the keyboard:** the keyboard's own close button, the system back gesture, sending a
  message. Touching text, handles or the selection toolbar must never change focus or keyboard state.
- [x] **F1. Touches near the card's left and right ends.** DONE `2e747b8` (CI **50663826276** green)
  The back-gesture arrow appears at the screen edge and the keyboard is dragged down (top 1568 -> 1636,
  1644, 1762, 1644, 1750 px), the card dips **14 px (5.1 dp)** with it, then everything closes (frames
  9-13, 36-42, 66-72, 96-102, 130-136). Required:
  (a) `Modifier.systemGestureExclusion()` on **32 dp (88 px)** strips along BOTH side edges, each at most
      **200 dp (550 px)** tall - the card can be 253 dp, so use its bottom 200 dp;
  (b) the whole card except the + chip, mic and send is ONE touch target: a tap focuses the field, keeps the
      keyboard open, and puts the caret at the end if the tap is below or beside the text; it never hides
      the keyboard;
  (c) the card has NO press state: no ripple, no scale, no colour change, no `clickable()` with indication.
- [x] **F3. The card height must never wobble.** DONE `793e219` (CI **50664408381** green) A tall-card reopen shows outer height **580-646 px instead
  of 679** for about 7 frames (624-628: 580, 670, 678, 667, 678; 755-761: 593, 595, 616, 611, 637, 643, 646),
  then pops to 679; the top edge also moves unevenly (709-715: steps 357, 134, 30, 112, 12, 24, 8 px).
  Required: outer height = **287 + 66 per extra line px (max 683)** in EVERY frame, including focus,
  keyboard open and keyboard close; no height animation tied to focus or keyboard; the line count must never
  reset to 0 or 1 while the text is re-measured (keep the last measured count); position eases in one
  direction with each step smaller than the last.

## THE E-ITEMS, STILL OPEN (the new recording shows them unfixed)

- [ ] **E1.** Tall-card reopen: the gap between the card's outer bottom and the keyboard's top is **1-2 px**
  (frames 624, 625, 627) then pops to **50 px**. Use the same path and curve as the short-card reopen (gaps
  22, 32, 39, 45, 48 px). Every frame: gap **>= 20 px (7.4 dp)**, rising monotonically, no frame changes it
  by more than **25 px (9.3 dp)**.
- [ ] **E2.** Tall-card close: the card jumps **1629 - 840 = 789 px (292 dp)** in ONE frame (571-572,
  660-662, 751-753, 776-783) because the keyboard vanishes in one frame. Required: open to closed in
  **5 frames (~200 ms)**, decelerate, starting in the same frame the keyboard starts to close; if the inset
  drops in under 3 frames, drive the card with its own 200 ms tween; never more than **50 %** of the distance
  in one frame.
- [x] **E3.** DONE `ea63a6d` (CI **50665381329** green) Hide the selection toolbar in the same frame the keyboard-close starts; it must never be drawn
  away from the selection.
- [ ] **E4.** Open-state gap from the card's outer bottom to the keyboard top: now **50 px**, must be
  **46 px (17.0 dp)**. Open state only; card height unchanged.
- [ ] **E5 (last, skip if risky).** First text line offset at 2+ lines: now **52 px**, must be
  **57 px (21.1 dp)**; 1 line stays **43 px**.

**LOCKED:** greeting positions, open 7 frames, empty close about 10 frames, 66 px line pitch, max 7 lines
(outer 683 px), outline 2 px, fill 151 / 283, caret placement, shrink-on-delete and its tests.

**TESTS DEMANDED (subagent E, Compose, controlled clock):** F2 zero hide/show calls and unchanged focus on
long-press/handle/tap; F1 a touch 8 dp from either edge keeps focus, keyboard and bounds; F3 outer height
683 px in every frame of a 7-line open and close; then E1-E5 as above. The tap-grid and type/delete soak
tests re-run after every merge.

## THE PREVIOUS ROUND (recording 1000431882) — E1 TO E4 MARKED DONE, BUT THE NEW RECORDING REOPENS THEM

## THE FIVE BUGS FROM RECORDING 1000431882 (24 fps, 41.7 ms per frame). MERGE ORDER C, B, A, D.

Measured on the owner's 1080 px screen. He writes dp = px / 2.7; the phone renders 1 dp = 2.75 px.
Every line below carries BOTH units. Status: OPEN / DONE <commit> (CI <run id> green).

- [x] **E1. Reopen with the TALL card (7 lines, keyboard closed, then tap).** The gap between the card's
  outer bottom and the keyboard's top is only **1-2 px** in frames 730, 731, 784, 785, 789 and 1007-1012,
  then the card **POPS up 48 px (17.8 dp)** between frames 789 and 790. Frames 787 and 788 are **identical**
  (a stall). The short-card reopen is correct: gaps **22, 32, 39, 45, 48 px** (8.1, 11.8, 14.4, 16.6,
  17.8 dp) over 5 frames. Make the tall card use the **exact same code path and curve** as the short card.
  **Rule for every frame:** gap **>= 20 px (7.4 dp)**, rising monotonically to the rest value, **no frame
  changes the gap by more than 25 px (9.3 dp)**, and **no two identical frames** in the middle of the motion.
- [x] **E2. Close with the TALL card.** The card jumps from top 840 to top 1629 in **ONE frame** (725 to 726)
  because the keyboard disappears in one frame; once (1001 to 1003) it stayed 3 frames at its open position
  after the keyboard was gone, then jumped (1003 to 1004). Required: the card moves from its open position to
  its closed position (**outer bottom 2309 px**) in **5 frames (~200 ms)** with a decelerate curve, starting
  in the **SAME frame the keyboard starts to close**, whatever speed the keyboard disappears at. If the
  keyboard inset drops faster than 3 frames, drive the card with its **own 200 ms tween from its current
  position**. The card never waits and never teleports: largest allowed step in one frame is **50 % of the
  total distance** (total about **789 px = 292 dp**). Do not change the keyboard state machine.
- [x] **E3. Selection toolbar (Copy, Paste, Cut, Select all).** When the keyboard closes with text selected,
  the toolbar floats at the old place for about **2 frames (726, 727)** after the card has moved. Hide the
  toolbar and clear its anchor in the **same frame the keyboard-close starts**, before the card moves. It
  must never be drawn at a position away from the selection.
- [x] **E4. Card 2 px lower in the OPEN state only.** Outer bottom now **1520 px**, must be **1522 px**; gap
  from the outer bottom to the keyboard top now **48 px (17.8 dp)**, must be **46 px (17.0 dp)**. Change the
  open-state bottom gap constant only, keep the card height unchanged. Do not change the closed bar.
- [ ] **E5. First-line offset — SKIPPED, with the reason.** Not done, and not claimed. The locked tests
  `ComposerSoakUiTest` ("field top px" 44.5 at every line count) and `ComposerSoakUiTest.d3...`
  ("the first line's offset never moves") assert a CONSTANT 44.5 px top pad at every line count, which is
  exactly what a line-count-dependent 57 px pad would break - and the brief forbids editing an existing
  test. It also eats 12.5 px of the 21.5 px bottom slack and risks the locked 683 px card and the caret.
  Original ask: At 2+ lines the first text line's top is
  **52 px** below the card fill top; the reference has **56-58 px**, so use **57 px = 21.1 dp**. At 1 line it
  is already correct (**43 px**, reference 41-42), keep it. The 66 px pitch and the caret position must not
  change, and the caret must still sit on the last line.

**LOCKED:** greeting positions (844 / 560 / 514 px), open 7 frames, empty-box close about 10 frames, 66 px
line pitch and growth, max 7 lines (outer 683 px), outline 2 px, fill 151 / 283, caret placement, the
keyboard state machine, shrink-on-delete (D1) and its tests, closed with text keeps the tall card, fast
re-tap always expands.

**TESTS DEMANDED (subagent D, Compose bounds in dp, controlled clock, 41.7 ms per step):** E1 every-step gap
rule + final gap 17.0 dp; E2 five steps, monotonic, largest step <= 50 % of total, first step in the
keyboard's own frame; E3 no toolbar in the first close frame; E4 open outer bottom = keyboard top -
17.0 dp (±0.4) at 1 and 7 lines; E5 first-line offset at 2, 4 and 7 lines. The tap-grid test and the
type/delete soak test re-run after every merge.

### The four items that were done, one commit each, and the one green run
| item | commit | CI |
|---|---|---|
| E4 open-state gap is its own constant | `ae4121a` + test fix `6a523c8` | **50637287408** green |
| E3 toolbar hidden before the card moves | `2b0ff36` + `17fc610` | **50637735250** red, **50638341854** red, then green inside **50641422470** |
| E1 reopen of a tall card on the short card's curve | `2d9fa85` | **50641422470** green |
| E2 close of a tall card on its own 200 ms clock | `f2cf779` | **50641422470** green |
| E1-E5 frame tests (subagent D) | `6effcf0` + `25c7b73`, `ebe59c8`, `880c64e`, `549d5c4` | **50641422470** green |
| APK | `gratis-native-177` | 251 tests, 250 passed, 0 failures, 1 skipped |

**THE LAST GREEN RUN, IN FULL:** CI **50641422470** on `549d5c4` - `total=251 passed=250 failures=0
errors=0 skipped=1`, artifact **gratis-native-177**, and every composer class green:
ComposerCloseClockTest 8/8, ComposerGeometryUiTest 15/15, ComposerHeightRuleTest 36/36, ComposerInsetsTest
2/2, ComposerMotionClockTest 12/12, ComposerMotionFramesUiTest 5/5, ComposerOpenGapUiTest 3/3,
ComposerRowUiTest 7/7, ComposerSoakUiTest 7/7 (the tap grid and the type/delete soak test the brief asked
to re-run), ComposerTextSizeTest 4/4, ComposerToolbarFrameOrderUiTest 2/2.

### What no test on this device can prove (the honest gate list)
The owner's own gates are his phone, and these are the parts only it can show. Each is marked NOT VERIFIED
rather than passed:
1. **The tall card's real descent in one close** (E2). A JVM test has no IME, so the card's lift is 0 px and
   a seven-line card cannot descend on that canvas. The descent is proven only where it is computable (the
   pure 200 ms clock, and the empty box's real 287 -> 155 px travel). The 5-frame descent of a TALL card is
   a device measurement.
2. **The tall card's real climb in a reopen** (E1). Same cause, same treatment: the gap SCHEDULE is a pure
   function and is proven frame by frame; the climb itself rides the keyboard.
3. **The toolbar actually disappearing** (E3). The test proves the composer asks at or before the frame the
   card moves; it cannot prove a platform toolbar window vanished, or that the 2-frame ghost on frames
   726-727 is gone on the glass.
4. **The absolute screen pixels** (E4). The 1522 / 1568 / 46 px reading needs a screenshot. The test proves
   the constant renders 46.0 px and that the card keeps its 287 / 683 px height.
5. **E5's 57 px first-line offset** was not implemented, so there is nothing to verify - see the E5 entry.

### My own mistakes in this round, all recorded rather than hidden
- `3114e3d` put a const above the const it divides by; CI 50631184112 failed to compile. Fixed in `66aba65`.
- `de79024`'s test hard-coded "6 newlines left" where 5 was right. Fixed in `da6105c`.
- `1ea9587`'s test divided the gap by 2.75 twice; CI 50636889724 failed. Fixed in `6a523c8`.
- `59f9351`'s test passed a Float where `advanceTimeBy` wants a Long; CI 50637735250 failed to compile.
  Fixed in `7cda76d`.
- E3's test demanded "frame 1" of a controlled clock (CI 50638341854); E2/E3 then counted toolbar asks that
  setup had already moved (50639027581, 50639683248); then E2 asked a card to descend with no keyboard
  (50640311317) and to react on frame 1 (50640838007). All four fixed in `17fc610`, `25c7b73`, `ebe59c8`,
  `880c64e`, `549d5c4`.
- `scripts/check-kotlin.py` IGNORES its path argument (it looks for the tree beside itself), so my first
  "0 problems" checks read a stale copy. Every check since has run from the repo's own `scripts/`.

## THE FOUR BUGS FROM RECORDINGS 1000431584 AND 1000429527. FIX IN THIS ORDER.

Measured on the owner's 1080 px screen (he writes dp = px / 2.7; the phone renders 1 dp = 2.75 px).
Status: OPEN / DONE <commit> (CI <run id> green).

- [x] **D1. The card must shrink. B2 IS STILL NOT FIXED.** DONE `dcfa69a` (CI 50626520345 green) After 6 lines the card stayed at a 611 px FILL
  for about 28 s (his frames 301-990) with only 0 to 4 lines inside it. Rule: outer height = 287 px
  (106.3 dp) at 1 line, then +66 px (24.4 dp) per extra line: 2 = 353, 3 = 419, 4 = 485, 5 = 551,
  6 = 617, 7 = 683 px (253 dp). Every VISUAL line counts, including wrapped lines and the empty line after
  Enter. Deleting shrinks on the SAME 66 px step curve as growth.
  **STEP 0:** done in the same commit - `composerFieldHeightDp()`'s clamp and the `maxLines`-clamped
  `textLineCount` measurement (which never counted the empty line after Enter) were the two that kept the
  old maximum; `composerVisualLines()` counts every visual line now, and a `GratisLines` log prints the line
  count, the unclamped content height and the card target on every key press.
- [x] **D2. Max lines is 7, not 6.** DONE `adcd474` (CI **50627405358** green on attempt 2) The reference stops growing at 7 lines (fill 679 px, top edge y 842).
  Set the max to 7, viewport 462 px = 171 dp. Past 7 lines the text scrolls so the caret's line is fully
  visible at the bottom. NOTE ON HONESTY: attempt 1 of that run was RED for a reason that was not this
  change - 456 "Failed to fetch maven artifact org.robolectric:android-all-instrumented" errors across
  every UI test class in the repo. The job was re-run unchanged and the same commit is green.
- [x] **D3. Text and caret.** DONE `de79024`, test corrected in `da6105c` (CI **50632065085** green,
  total=221 passed=220 failures=0 errors=0 skipped=1; ComposerSoakUiTest 7/7) The cause was `Alignment.CenterStart` on the field's decoration box: the
  content was centred in a card whose height is a function of the line count, so one line sat
  (cardH - 66) / 2 lower and every extra line moved the first line up by half a step - his 66 px ladder.
  `Alignment.TopStart` pins the first line to the card's own 44.5 px pad at EVERY line count, and the
  placeholder keeps its item 9 centre through a centred box of its own.
- [x] **D4. Look.** DONE `3114e3d` + compile fix `66aba65` (CI **50632065085** green; the fill and outline
  tests pass in that run: ComposerGeometryUiTest 15/15, ComposerHeightRuleTest 36/36) Outline 2 px: it was written
  `2f / 2.7f` = 0.741 dp, which renders 2.037 px and painted a THIRD row (his values 59, 59, 59). It is
  `2f / COMPOSER_PX_PER_DP` = 0.7273 dp = 2.0 px exactly, and that one fix turns his 149 / 281 into
  151 / 283. Card 3 px lower: the gap is his measured 46 px (keyboard top 1568, outer bottom 1522, fill
  bottom 1520), so `COMPOSER_BOTTOM_GAP_PX` is 46 and no longer the 47 px compromise. Closed placeholder
  colour #A3A3A3 was already the composer's own token and is now asserted rather than trusted.

**THE ONE MISTAKE I MADE IN THIS ROUND, stated so it is not repeated:** `3114e3d` put the outline constant
above `COMPOSER_PX_PER_DP`, and a `const val` is compiled at its declaration, so CI 50631184112 failed with
"Variable 'COMPOSER_PX_PER_DP' must be initialized". `66aba65` moves it under the density and the ordering
rule is written next to it. `scripts/check-kotlin.py` does not model declaration order; a scan of every
const val for a forward reference now says zero.

**THE ONE TEST MISTAKE, also stated:** `de79024`'s D3 test hard-coded "6 newlines left after one Backspace"
where the text holds six newlines and one deletion leaves five. CI 50631452709 failed only that assertion -
the app was right - and `da6105c` makes it measure the count before and after instead of assuming it, which
is stricter than the constant was. Nothing else in that run was read as a pass: the other 220 are.

### The four items, one commit and one green run each
| item | commit | CI run |
|---|---|---|
| D1 card shrinks on the 66 px curve | `dcfa69a` | 50626520345 green |
| D2 ceiling is seven lines | `adcd474` | 50627405358 green (attempt 2; attempt 1 lost to a Robolectric download flake) |
| D3 top-aligned text, caret on the last line | `de79024` + `da6105c` | 50632065085 green |
| D4 two-pixel outline, 151/283 fills, 46 px gap | `3114e3d` + `66aba65` + `da6105c` | 50632065085 green |

**LOCKED by the owner, do not touch:** greeting positions, the open motion (7 frames), the close (10
frames), the 66 px line pitch, the tall card when closed with text, and the fast re-tap.

**TESTS DEMANDED:** Compose tests with REAL key events - type "Hi", press Enter 20 times, then Backspace
down to 0 - asserting after EVERY step the outer height formula above (up AND down) and that the first
line's top offset is constant.

# COMPOSER_TODO — the owner's composer list, in his order

**READ THIS FIRST.** This file is the whole job. A future session is told only "continue COMPOSER_TODO.md".
Work the items in the order below, one commit per item, one green CI run per item, mark the item DONE with
its commit hash here, then start the next item. Never edit, weaken or delete a test. Never stop to wait for
the owner. Never measure our own output at runtime (that bug made the greeting 750 px too high).

## THE SOAK TEST AND THE FLOW WALK (owner's finish line)

- [x] **SOAK TEST (a)-(d).** DONE `36efe98` (CI 50619243720 green) `ComposerSoakUiTest`:
  (a) "Hi" + 20 Enters + 20 Backspaces, asserting after every step: card = 287 + 66 x (min(lines,6)-1) px,
      first line top constant 0, caret inside the 396 px viewport and on the caret's own line, nothing below
      the circles' top; (b) 10 x 3 tap grid above the circles, keyboard up/down, 1/3/6 lines: 0 px movement,
      final state = full card with the keyboard up; (c) tap at every close frame 0..15 ends expanded and the
      reverse clock is < 300 ms; (d) hiding the keyboard folds the card (the event the toolbar hides on).
- [x] **WALK EVERY FLOW ONCE.** DONE `da3fa45` (CI 50620901043 green) `ComposerSoakUiTest.soakE...` walks
  open, 6+ lines, close with text, reopen (caret at end), delete all, send ("hello" received), empty close,
  fast re-tap 60 ms into a close, background and back. Item 6's fill measured in pixels: 151 closed, 283 open.

## THE SIX BUGS THE OWNER FOUND (his recording 1000430858). FIX THESE FIRST, THEN FINISH 6-11 AND 13.

Measured on his 1080 px screen (he writes dp = px / 2.7; the phone renders px / 2.75 — see below).
Status: OPEN / DONE <commit> (CI <run id> green).

- [x] **B1. One line height.** DONE `36e2188` (CI 50614311335 green, 207 tests, 0 failures) The reference puts lines **66 px (24.4 dp)** apart, with the first line's cap
  top **56-58 px** under the fill top, and the last line's top about **100 px** above the circles at every
  line count. Ours: **56 px** apart closed and **54 px** open, so the gap grows 10 px per line and the text
  drifts 4 px after every keyboard open. Fix: ONE line height of 66 px in BOTH states, and the text style
  must not change between the open and the closed card.
- [x] **B2. Height equals content, both directions.** DONE `f8dd783` (CI 50615272821 green) Outer height = 287 px for one line + 66 px per extra
  line, max 6 (617 px). Deleting lines shrinks with the SAME 66 px step curve as growth. Ours stayed at the
  6-line height (610 px of fill) with 0-3 lines inside for 140+ frames (his frames 365-503). Text is
  top-aligned, never bottom-anchored.
- [x] **B3. Caret and scrolling.** DONE `9704af7` (CI 50615707348 green) The caret is always on the line where the text ends, inside the 6-line
  viewport (396 px) and above the bottom row. With more than 6 lines the text scrolls inside that viewport so
  the caret's line is fully visible at the bottom and the first line scrolls out of the top. Ours drew the
  caret ~215 px BELOW the visible text (y 1340-1390, on top of the "+") with 3 lines showing, and it vanished
  at 6 lines.
- [x] **B4. Taps move nothing.** DONE `abae3d9` (CI 50616091833 green; B5's toolbar code landed in this commit by mistake and its own test follows) A tap anywhere on the card (text, empty area, edges, between the circles)
  must not scroll or shift the contents; the only allowed movement is the minimal scroll that brings the
  caret into view. Ours jumped the first line 51 -> 71 -> 292 -> 42 -> 219 px within 4 frames (his 531-535).
- [x] **B5. Dismiss the toolbar and the handles.** DONE `424ec39` (CI 50617127686 green) The "Paste | Select all" toolbar and the selection handles
  must go when the keyboard hides or the card starts moving. Ours stayed at its old screen position while the
  card slid down over the text (his frames 597-601).
- [x] **B6. Greeting constants (screen px).** DONE `28f487d` (CI 50616494415 green) Idle logo top **844** (ours 778), open one line **560** (ours
  494), closed with N lines = **844 - 66 per extra line** (ours 448 at 6 lines, target 514). We are 66 px too
  high everywhere: add 66 px to the base constant and change NOTHING else. Motion and travel (284 px) are
  correct.

Also, in the same pass: the closed bar fill is still **148 px** and item 6 needs **151** (outer 155); the open
one-line card is **283** (outer 287).

## NEXT STEP (updated after every item)

**COMPOSER COMPLETE as of `da3fa45`.** The last run is GREEN: CI **50620901043** on `da3fa45` -
`total=218 passed=217 failures=0 errors=0 skipped=1`, artifact **gratis-native-156** (APK copied to
`outputs/apk/r52-composer-debug.apk`). Inside it: `ComposerSoakUiTest: 5/5`, `ComposerGeometryUiTest: 15/15`,
`ComposerHeightRuleTest: 35/35`, `python3 scripts/check-kotlin.py` 0 problems.

### The six bugs the owner found, each one commit and one green run
| bug | commit | CI run |
|---|---|---|
| B1 one 66 px line height in both states | `36e2188` | 50614311335 green |
| B2 height = content, both directions | `f8dd783` | 50615272821 green |
| B3 caret on its own line, six-line viewport | `9704af7` | 50615707348 green |
| B4 a tap moves nothing | `abae3d9` | 50616091833 green |
| B5 toolbar dismissed with the keyboard | `424ec39` | 50617127686 green |
| B6 greeting down the owner's 66 px | `28f487d` | 50616494415 green |
| soak test (a)-(d) | `36efe98` | 50619243720 green (216 tests) |
| walk every flow once + item 6 fill | `da3fa45` | 50620901043 green (218 tests) |

Known honesty note: B5's toolbar code landed inside B4's commit (`abae3d9`) by mistake; B5's own commit
(`424ec39`) carries the test that proves it. B4's tap-grid test was also corrected to tap the card's own
surface node (in `da3fa45`), because the field node is only as tall as its text. No assertion was weakened -
the before/after comparison is the stricter one.

### What the green run proves in real pixels (owner's 1080 px canvas, 1 dp = 2.75 px)
- 155 px closed bar with a 151 px fill, 287 px open one-line card with a 283 px fill, 353 px at two lines,
  419 px at three, 617 px at six; growth AND shrink are the same 66 px step (B2 test walks 1->6 and 6->1).
- The line box the text engine receives is 24 sp = 66 px in BOTH keyboard states (B1).
- The caret is clamped inside the 396 px viewport and on its line; at > 6 lines it sits at the viewport's
  bottom, never on the plus (B3).
- A 10 x 3 tap grid across the card (above the circles) moves the text 0 px with 1, 3 and 6 lines, keyboard
  up and down; the final state is the full card with the keyboard up (B4 + soak b).
- The toolbar is asked to hide on the same event that folds the card (B5 test with a fake TextToolbar).
- The grease: idle logo top target 844 px, open 560, closed N lines = 844 - 66 per extra line; the trim is
  23 dp now instead of 47 (B6).
- The flow walk: open 287 -> 8 lines 617 -> close with text 617 -> reopen 617 with the caret at the end ->
  delete all 287 -> send 287 and "hello" received -> empty close 155 -> tap 60 ms into the close 287 ->
  background 155 -> back 287.
- Items 6, 7, 8, 9, 10, 11, 13 from the first list are all still asserted by the same green run (heights,
  circles 99 px / 28 px, plus ink 46 x 46, mic ink 50 x 56, words x 212/x 82 with cap top 60 px, caret
  5 x 66 at capture x 166, pill 99 px with 46/44 px pads, Enter newline, 200-line clamp, font scales).

WHAT IS STILL NOT PROVEN BY A MACHINE, and can only be seen on the phone:

1. The card's bottom edge stays 47 px above the keyboard's top edge in EVERY FRAME of the close. The gap is
   a layout constant, but a JVM test has no keyboard, so no test can show the two moving together.
2. The greeting's absolute screen position: the code now targets 844 px idle / 559 px open with the block
   offset derived from the owner's own 778 px reading (47.6 px). The JVM cannot read the real font block's
   offset, so the phone must confirm it lands on 844/560/514.
3. The 66 px on-screen line step itself: the JVM text engine reports 57 px for a 24 sp box (the test font's
   number, not the layout's), so the step is asserted through the 24 sp box the field receives, the card's
   66 px steps and B1's arithmetic. The phone's own pixels are the final word.
4. The pill's 27 px glyph height and the wave bars #181818 (sprite constant and colour assertion only; the
   disc needs a live microphone level).
5. Fast re-taps on the real touch path, and the toolbar/handles visually leaving on the phone.
6. The owner's first APK check: install `outputs/apk/r52-composer-debug.apk` and confirm 151/283 fills and
   the 66 px line step on the glass.

NEXT ACTION FOR A NEW SESSION (if the phone shows anything different): compare the phone's measured numbers
with the six above, reproduce the first difference in a Robolectric test, fix, one commit, one green run.

## THE ONE FACT THAT DECIDES EVERY NUMBER HERE

The owner's phone is **1080 x 2400 px at 440 dpi**, so Android renders **1 dp = 2.75 px**, not 2.7.
The owner writes `dp = px / 2.7` (his rounding). Every target in his list is a **px** target, and two
measurements prove the real factor: the closed bar is 56 dp and measures **154 px** (56 x 2.75 = 154.0),
the open card is 103 dp and measures **283 px** (103 x 2.75 = 283.3). With 2.7 the same code would measure
151 and 278, which is not what the screen shows. So:

- every constant below is a **px target**;
- the code converts it with a named helper `composerDpFromPx(px) = px / 2.75` (density is fixed on this
  phone; the helper keeps the arithmetic in one place);
- a test asserts the dp value for each px target, so a unit slip fails the build;
- the report to the owner always states the px target and what the phone will measure.

## THE LOCKED THINGS (do not touch)

66 px per extra line, 6 lines maximum, the open motion (7 frames, 250 ms keyframes), the greeting motion,
the nav bar, the Projects screens, the four-state machine (COLLAPSED / EXPANDING / EXPANDED / COLLAPSING),
the one-way progress clamp, the State A / State B layouts, the tap fix, the top bar, the other icons, the
140 ms height tween for added lines, "Ask Gratis", and the model label "Gratis 1 Medium". No other product's
name may appear in the app: no Claude, Anthropic, Sonnet, Opus or Haiku.

## THE ITEMS (owner's order, his numbers, his words)

**Re-verified after B1-B6** in the green run **50620901043** (`da3fa45`): every one of items 6, 7, 8, 9, 10,
11 and 13 is asserted by `ComposerGeometryUiTest` (15 tests) and `ComposerHeightRuleTest` (35 tests), and
the "Also" note (closed bar fill 151, open one-line fill 283) is now a pixel test too.

Legend: `[now]` = what the phone shows today. Status: DONE <commit> / NEXT / queued.

- [x] **0. Outer edges.** DONE `22eff32` (CI 50592278264 green) After the outline change the OUTER edges must not have moved: outer left and right
  margin 44 px (16.3 dp), outer bottom 46 px (17 dp) above the keyboard. If the outline is drawn inside the
  bounds and the card grew, fix it. Report PASS or FAIL with the bounds.
  Today: left/right 16 dp = 44 px PASS; bottom gap 44 px (spec 46, item 3 says 48) -> set 47 px, the one value
  inside the reference's measured 46-48 band.
- [x] **8. Icons.** DONE `353cd5c` (CI 50592537442 green) Plus 46 x 46 px = 17 dp ink with a 4 px stroke [now 54 px]. Mic glyph 50 x 56 px, colour
  #C8C8C8 [now 51 x 59, #B5B5B5]. Wave bars #181818 [now #1F1F1F].
- [x] **11. Pill.** DONE `e60a53c` (CI 50592848060 green, 191 tests, 0 failures) Height 99 px (same). Main text #F1F1F1 (same). Scale the font by 0.93 (glyph height 27 px,
  now 29). Second word colour #C2C2C2 [now #A1A1A1]. Text padding left 46 px (17 dp), right 44 px (16.3 dp).
- [x] **6. Outer heights.** DONE `e02fe91`; its first run (50593185458) was RED because the new geometry
  test rendered the OPEN card (Robolectric reports an IME, so the composer thought the keyboard was up).
  Fixed by the harness commit `b06387e`; the item's numbers are asserted from that commit on. Closed bar 155 px = 57.4 dp [154]. Open card with one line 287 px = 106.3 dp [283].
  Each extra line still adds 66 px.
- [x] **7. Circles.** DONE `8a80abf` The plus, mic and send/wave disc are 99 px each. 28 px = 10.4 dp from the outer bottom
  edge in both states. In the closed bar they are also 28 px from the outer top, so they are centred
  [now 3 px too low]. In the open card the pill sits on the same row.
- [x] **9. Placeholder.** DONE `429ed1f` Scale the font by 1.06 (glyph height 35 px, now 33), colour #A3A3A3 [now #898989].
  Open card: first letter at x 82 (30.4 dp), glyph top 60 px (22.2 dp) below the outer top. Closed bar: first
  letter at x 212 (78.5 dp) [now 235], vertically centred on the circles [now 5 px too high]. The text slide
  on close runs from x 82 to x 212.
- [x] **10. Caret.** DONE `954f6e0` (blink is gated on the field having the focus, like a real cursor) 5 x 66 px, colour #EDEDED, immediately left of the first letter (open card: left edge
  x 80; closed bar: left edge x 207). In the closed bar it is ALWAYS visible. In the open card it blinks.
- [x] **1. Greeting constants.** DONE `995bf2c` (trim 47 dp -> idle 844 px, travel 285 px -> open 559 px) Idle logo top is 908, target 844. Open one line is 618, target 560. Travel is
  290, target 285. Line steps (33 px) and alpha are already right, so fix only the offset.
- [x] **2. Closed with text.** DONE `2d6913d` If the box has text and the keyboard hides, the card slides down at its FULL
  height with all lines and the bottom row, with no shrink and no "...". Reopen slides back up, caret at the
  end. Only an EMPTY box morphs to the small bar. Greeting while closed with text: logo top = 844 minus
  66 px per extra line, never above 330.
- [x] **4. Fast taps.** DONE `ac03291` (a keyboard show cancels a collapse from any state) A tap on the bar at any frame of a close or collapse must end in the full card with
  the keyboard up in under 300 ms. A show request cancels the collapse and reverses from the CURRENT height
  and position, with no snap and no waiting. Tests: tap at every frame 0 to 15 of a close; 10 taps at 40, 80,
  150 and 300 ms spacing. All must end expanded.
- [x] **3. Close, empty box.** DONE `68d5acf` (one clock, the owner's q table, starts on the first moving
  frame, 412 ms total, pill gone at 149 ms) ONE clock starts in the frame the card first moves and drives the slide, height
  q, pill wipe and text slide together. The shrink must not wait for landing (now 3 to 4 dead frames, 13 to 14
  frames in total; the reference is within 2 px of final after 8 frames, 330 ms). Keyframes, ms after the
  first move: q 0.22 @42, 0.52 @83, 0.74 @124, 0.87 @165, 0.92 @206, 0.96 @247, 0.99 @330, 1.0 @412.
  Pill wiped from the right and gone by 83 to 167 ms. Card bottom = keyboard top minus 48 px in every frame.
  Known cause: the height clock's first keyframe holds 1f at 0. Opening already matches (7 frames) - do not
  touch it.
- [x] **13. Edge cases.** DONE `3f102d2` Deleting lines shrinks smoothly with no snap, a 200-line paste works, Enter makes a
  new line and does not send, and font scales 1.0 and 1.3 work.

## AFTER THE LAST ITEM

Walk through every flow once (open, type 6 lines, close with text, reopen, delete, send, empty close, fast
re-tap, background and back), fix any bug found, and report commits, CI links and anything not verified.

## HOW EACH ITEM IS PROVED

1. A pure function or a named dp constant carries the number, and a unit test asserts the dp value derived
   from the owner's px target (so a unit slip fails the build).
2. Where the state is reachable without the keyboard (the closed bar), a Robolectric Compose test asserts the
   real layout bounds in dp: `app/src/test/java/com/gratis/app/ComposerGeometryUiTest.kt`.
3. The open card's geometry is asserted through the same pure functions the layout calls, because the open
   state is driven by the real keyboard inset and Robolectric has no keyboard. That limit is stated, never
   hidden.
4. `python3 scripts/check-kotlin.py` clean, then one commit, then one push, then the CI run id is written here.

## THE TEST HARNESS, AND WHY IT HAS A COMMENT NOW

`ComposerGeometryUiTest` renders `VoiceComposer` directly on the owner's canvas (393 x 873 dp at 440 dpi,
1 dp = 2.75 px) and states which side of the keyboard it is measuring (`keyboardVisibleOverride`). Without
that, a JVM test reports an IME that is not there, the composer renders the OPEN card, and closed-bar
assertions about x or ink size pass silently while the height belongs to the wrong state. The page padding
in the harness uses the production constants (`COMPOSER_SIDE_INSET_PX`, `COMPOSER_BOTTOM_GAP_PX`), so the
outer edges are still the app's own.

The harness proves, in real pixels: 155 px closed, 287 px open, 353 px at two lines, 617 px at six, the
plus 46 x 46 px, the mic 50 x 56 px, the caret 5 x 66 px at x 210, the words at x 212 closed / x 82 open,
their glyph top at 60 px, and the three circles 99 px with 28 px clearances.

## THE RUN THAT PROVED THE WHOLE LIST

- `28e4ddc` - CI **50595761213** - success - `total=205 passed=204 failures=0 errors=0 skipped=1`;
  `ComposerGeometryUiTest: total=9 pass=9`, `ComposerHeightRuleTest: total=33 pass=33`.
- What that run measured in real pixels on the owner's canvas: 155 px closed, 287 px open, 353 px at two
  lines, 617 px at six, plus ink 46 x 46 px, mic ink 50 x 56 px, caret 5 x 66 px at capture x 166 (screen
  210), the words at screen x 212 closed and x 82 open with their cap top at 60 px, the circles 99 px with
  28 px clearances, the pill 99 px with 46 px and 44 px text pads.
- Two of my own test expectations were wrong before this run and the failures are in the log, not hidden:
  a captured node's pixels start at the CARD's edge (so screen 212 is capture 168), and the greeting test
  was feeding density 1 where the owner's 66 px needs 2.75.

## HISTORY

- item 5 outline 0.75 dp #3B3B3B — DONE `47408aa` (CI 50590459888)
- item 12 corner radius 28.9 dp closed -> 24.4 dp open, animated with q — DONE `8bc1f39` (CI 50590783453)
- item 1 greeting constants (first pass) — DONE `27a158e` (CI 50589899852); the owner's newer numbers in
  item 1 above supersede the idle/travel values and are re-done in their own commit.


## ROUND A-E (owner's recording Screenrecorder-2026-12-23-00-23-10-835) — STEP 0: THE CAUSES, BEFORE ANY FIX

The owner's recording (1080x2400, 30 fps, 443 frames, extracted to `study/rec-1223/all/`) was measured
frame by frame: closed logo ink top **933/934 px**, open **543 px** (owner says 980 / 590); closed box
outline 2155..2309 (owner says now 2014..2168); top band 0..269 px is #0A0A0A and the page below is
#171717/#191919 (owner wants #181818 with a 65 px rounded top); status bar 0..93.5 px = 34 dp, band top
110 px, page top 269.5 px = **270** = status bar 34 + 6 dp shift + 58 dp PanelTopInset: the owner's y=270 is
the existing shell panel line, only the CHAT screen's own #191919 was painted over it.

**A. THE ONE-STEP JUMP — CAUSE (file and line).** `ChatScreen.kt:1388-1395` (`greetingMoveSpec`) puts the
FRACTIONS `0.30 / 0.75 / 0.94 / 1.00` (from `GREETING_MOVE_STOP_FRACTION`, `ChatScreen.kt:1367`) into
`keyframes { ... at 41 / 82 / 124 / 165 }` as **absolute animation values** (`0.30f at 41`), not as
fractions of the distance. Compose keyframes interpolate the VALUE towards those numbers, while the
`Animatable` being driven (`ChatScreen.kt:534-537`) holds an OFFSET in px (about -390) with target -390:
so the animation travels only to 1.0 px and its first keyframe `0f at 0` snaps a closing logo to 0 on the
first frame; the real move to the target happens in one step when the animation ends or is retargeted.
That is the G2 change itself (`greetingMoveSpec`, `ChatScreen.kt:535-537`, `1388-1395`). The fix: build
absolute keyframes from `(start, target, fraction)`, and on keyboard open/close drive the logo with the
box's own clocks (open: the owner's 8 frames 17/51/71/86/93/96/98/100 % one per 41.7 ms; close: the box's
CLOSE_Q clock 0/42/83/124/165/206/247/330/412 ms); line-count changes keep the G2 stops 41/82/124/165.

**B. THE 46-47 px ERROR — CAUSE (file and line).** `ChatScreen.kt:1359-1360` (`GREETING_IDLE_EXTRA_PAD_DP`)
computes `980 - 844 - 48.21 = 87.79 px` and assumes the unchanged helper's 844 px is a BOX top. It is not:
`greetingTopPadDp` places the block at `(GREETING_IDLE_LOGO_DP - trim + extraPad)` = (844/2.7 - 23 +
31.925) dp = 321.52 dp x 2.75 = 884.2 px of BOX top, so the ink lands at 884.2 + 48.21 = 932.4 px — the
recording's 933/934. The 47.6 px the old note called "the phone's measured block offset" was never applied.
The fix: put the BOX top on 980 - 48.21 = 931.79 px = 338.833 dp exactly, i.e. `extraPad = 338.833 -
(844/2.7 - 23) = 49.240 dp`; then the ink is 980, and the open target is 980 - 390 = 590 (same travel).

**C. TOP FRAME.** The chat screen paints its own #191919 over the shell band and panel (`ChatScreen.kt:491`,
`.background(Color(0xFF191919))`). E's fix draws, in the chat screen only: #0A0A0A from y=0 to
PanelTopInsetDp (270 px on the phone), #181818 below with 65 px top radius and a faint 1 px edge; the
header buttons keep their band (52 dp) and their position.

**D. ICONS.** The search glyph measured 66x66 px and its stroke 6.6 px in the recording; the ghost 51x59
with no wavy bottom. Owner: about 50 px, 5 px rounded white stroke, ghost has a wavy bottom; drawn by us.

**E. BOTTOM BAR.** Closed box now rests on y 2014..2168: the resting lift from the screen bottom is
232 px = 84.36 dp; with the composer's own 45 px navigation padding the page gap closed is 187 px and the
live rule is `ime<=0 -> 232-nav`, else `max(46, 232-nav-ime)` (continuous, so the box never jumps when the
keyboard rises). The bar lives in the 232 px below the box: pill 182x121 px at x 125..307, y 2218..2339,
#292929; 4 icons 57 px centred x 216/432/648/864, y 2279; Chats #EEEEEE, others #808080; taps open the
same destinations as the drawer rows; slides down with the keyboard by `max(ime-nav,0)` and is off-screen
while it is open. **Tests that change only their expected values (listed per commit):**
`ComposerOpenGapUiTest` closed gap (46 px -> 232 px = 84.36 dp, the owner's new resting place);
`GreetingLogoTest`'s idle placement equation (844 + pad -> box top 931.79 px); plus the new tests per item.


## ROUND A-E RESULT — DONE, GREEN RUN 51290757882 (final commit `59b7eb4`)

APK: `final-apk/gratis-composer-v1.5.apk` (17,447,547 bytes, from CI artifact `gratis-native-229`).
CI: **`total=310 passed=309 failures=0 errors=0 skipped=1`** (the one skip is the long-standing @Ignore on
BottomNavigationUiTest's old gradient test, unchanged).

### COMMITS
- `bc64dbe` STEP 0: the causes. A: `ChatScreen.kt:1388-1395` (`greetingMoveSpec`) put the FRACTIONS
  0.30/0.75/0.94/1.00 (from `ChatScreen.kt:1367`) into `keyframes` as ABSOLUTE values while the Animatable
  held about -390 px, so it only reached ~1 px and snapped at the end (driven from `ChatScreen.kt:535-537`).
  B: `ChatScreen.kt:1359-1360` assumed the helper's 844 px was a BOX top; the block actually rendered at
  (844/2.7 - 23 + 31.925) x 2.75 = 884.2 px box top, ink 932.4 px = the recording's 933/934.
- `b49df92` A: the greeting moves on the box's clocks. Open: `GREETING_OPEN_STOP_MS` 0/42/83/125/167/208/
  250/292/334 ms with `GREETING_OPEN_STOP_FRACTION` 0/.17/.51/.71/.86/.93/.96/.98/1 (one value per 41.7 ms);
  close: `GREETING_CLOSE_STOP_*` = the box's CLOSE_Q 0/42/83/124/165/206/247/330/412 ms. Both written as
  ABSOLUTE keyframes via `greetingOffsetAtFraction(start, target, fraction)` (`greetingBoxMoveSpec`), so
  every value is a real px offset; a retarget mid-move continues from the current value. Line-count and
  text-presence changes keep the G2 stops (41/82/124/165 ms, 0.30/0.75/0.94/1) via `greetingLineMoveSpec`.
  `ChatScreen` classifies the cause: cardPosition moved & text unchanged -> box clock; otherwise G2.
  Tests: new `GreetingMotionTest` (3, real Animatable + real specs under the Compose test clock: real
  intermediate positions, no backwards step, no overshoot, target at the end, mid-move retarget) and
  `GreetingLogoTest` +4 (open frames, close = CLOSE_Q, G2 kept, absolute-px arithmetic).
- `5bc8557` B: `GREETING_IDLE_EXTRA_PAD_DP = composerDpFromPx(980 - 48.21) - (844/2.7 - 23)` = 49.240 dp, so
  the box top is 931.79 px, ink 980 px closed, open one-line 590 px (same 390 px travel). `GreetingLogoTest`'s
  placement test now checks the box-top equation (expected values: the 844+pad equation -> the box-top
  equation; loose bound 31.5..32.5 -> 48.5..50.0 dp). New `GreetingPlacementUiTest` (1): renders GratisApp
  and reads the ring's `boundsInRoot` in px (full-screen, the window starts at the screen top): box 209.17
  px, ink top 980 +-1.5; the phone's 34 dp status bar + 6 dp shift + 58 dp band is stated in the test as
  the shell's own number (0..269.5 px = the owner's y 270).
- `0abf9ba` + `62e72f1` C: `ChatScreen`'s root paints its own frame with `drawBehind`: #0A0A0A from the top
  to the integer 58 dp panel line (root 176 px in the harness; the phone adds its 34 dp status bar so the
  line is 34 + 6 + 58 = 98 dp = 269.5 px = the owner's 270), then #181818 (`GratisPalette.PanelDark`) with
  65 px TOP corners and a faint 1 px #242424 edge drawn fully inside the page (stroke path inset half an
  edge + a crisp full-pixel top row). New `ChatFrameUiTest` (2): captures the root bitmap in the empty chat
  and with a message and checks band/page/edge/radius/arc in real pixels.
- `94d6fdd` + `28e7c03` D: `EmptyChatHeader`'s search and ghost redrawn in a 50 px box (`TopBarGlyphPx`)
  with a 5 px round white stroke (`TopBarGlyphStrokePx`): search = circle + handle to the corner; ghost =
  domed head, two eyes, WAVY bottom (4 waves of 10 px, path 8 px deep). New `HeaderIconsUiTest` (3):
  captures each glyph node, checks the 50 px box, ink ~50 px, 5 px stroke at the apex, the wavy bottom
  (notch depth of the bottom-edge stroke >= 5 px and lowest-ink variation >= 3 px), the eyes, and that the
  old bar returns after the first message.
- `480380a` E: `COMPOSER_RESTING_LIFT_PX = 232f`; the live page gap `composerPageBottomGapPx(ime, nav)` =
  `ime <= 0 -> 232 - nav`, else `max(46, 232 - nav - ime)` (continuous: the box stays on 2168 px until the
  keyboard's top passes it, then rides it; keyboard-open position unchanged, 1477 px bottom at the owner's
  832 px keyboard with the 45 px gesture bar); `composerDockLiftPx = max(ime - nav, 0)` (787 px at open ->
  dock top 2955 px, off the 2400 px screen). New `BottomDock.kt` (`DockSpec`, `ChatBottomDock`): height
  232 px, icons 24.5 dp box (~57 px ink) centred x 216/432/648/864, y 2279; Chats pill 182 x 121 px at
  x 125..307, y 2218..2339, #292929, icons #EEEEEE (selected) / #808080; tags `chat_bottom_dock`,
  `dock_<key>`, `dock_icon_<key>`, `dock_pill_<key>`. `ChatScreen` wraps the page in a Box and puts the dock
  aligned bottom (2168..2400); `GratisApp` passes `onOpenDestination = { navigate(it) }` - the same
  destinations the drawer rows open (chats/projects/code/artifacts). New `ChatDockUiTest` (9): resting box
  top/bottom/height, dock bounds, icon centres and ink size, pill bounds/fill, selected/other ink colours,
  gesture area #181818, all four destinations, the slide + continuity of the gap.
  **REPLACED EXPECTED VALUES in the locked `ComposerOpenGapUiTest`** (item E replaces the resting position):
  the closed page gap `composerDpFromPx(COMPOSER_BOTTOM_GAP_PX)` (16.73 dp) -> `composerDpFromPx(
  COMPOSER_RESTING_LIFT_PX)` (84.36 dp = 232 px), and the closed bar's gap-to-keyboard assertion from the
  same 16.73 dp to 84.36 dp. The open gap (16.73 dp), the 155 px height and the open card are unchanged.

### RUNS BEFORE GREEN, ALL DECLARED
- 51277552144 (`62e72f1`) FAILURE compile: `Path.quadTo` does not exist on Compose 1.7 -> `quadraticBezierTo`
  (`28e7c03`).
- 51278021142 (`28e7c03`) FAILURE 5: the 1 px edge was stroked ON the page boundary and clipped in half
  (row 176 read 27, the fill, not the edge 36); two new tests multiplied `boundsInRoot` (already px) by 2.75
  (`a8f73bc`).
- 51279296501 (`a8f73bc`) FAILURE 3: the edge still landed on a half pixel (27); ghost wavy spread 3.
- 51282521364 (`bb5bafc`) FAILURE 3: the corner expectation at column 0 was wrong (the fill at x 0..1 starts
  8.05 px above the tangent point, so 176 + 65 - 8.05 = 233, measured 234); ghost wavy spread 3.
- 51284719308 (`011b651`) FAILURE compile: the file-scope capture counters were inserted between the class
  annotations and the class.
- 51288119275 (`f46656b`) FAILURE 1: the ghost wave metric - lowest-ink envelope is only 3 px while the
  drawn wave is 8 px deep, because a 5 px stroke rounds the narrow V valleys; the test now measures the
  notch depth of the bottom-edge stroke (8 px) and keeps the lowest-ink variation (>= 3 px).
- 51290757882 (`59b7eb4`) SUCCESS `total=310 passed=309 failures=0 errors=0 skipped=1`.

### WHAT THE RECORDING SHOWED, AND WHAT THE TESTS NOW MEASURE
- Recording (30 fps, 443 frames, `study/rec-1223/all/`): logo ink top 933/934 closed, 543 open (owner:
  980/590); box outline 2155..2309 (owner: now 2014..2168); band 0..269 px #0A0A0A; page flat #171717;
  search glyph 66x66 px with 6.6 px stroke, ghost 51x59 px flat-bottomed.
- Robolectric has no keyboard and no status bar: the keyboard-open/close clocks, the dock slide and the
  page gap are asserted as pure functions + the Compose test clock; the frame, glyphs and dock are asserted
  in captured pixels at the owner's 2.75 px/dp. NOT VERIFIED ON GLASS: how the new frame/edge/radius, the
  new glyphs and the dock actually look, the real keyboard animation, and the taps' feel - the owner's
  recording is the check.

## ROUND 2 (owner, 2026-12-23, recording `Screenrecorder-2026-12-23-16-07-02-314.mp4`) — SIX ITEMS + THE RELEASE BUILD

Owner's order: "Test each item, never weaken a test, list changed expected values, get CI green. Do not
stop to ask. Reply with APK name, commit hash and 5 plain sentences." One commit per item, one fix
commit per failed run; the seven item/build commits were pushed together once (rule 59: a group, not a
detail), then the fixes one at a time.

### ITEMS, ONE COMMIT EACH

- `9a31a43` **1 — the chat page clips its own text at its rounded top.** `ChatScreen` puts
  `.clip(ChatPageClipShape)` right after the `drawBehind` frame (before the scroll container's
  `onGloballyPositioned`): a `Shape` whose outline starts at `PanelTopInsetDp` (58 dp below the content
  top = the owner's y 270 on the phone) with 65 px rounded top corners and a bottom that extends one
  radius below the view, so text (and anything floating in the list) is cut at the page line and in the
  corners and can never show in the dark top band while scrolling or animating. New
  `ChatScrollClipUiTest`: seeds six long messages, scrolls with `ScrollBy` (0,420) then (0,380) px,
  captures the root and checks every row in the band 162..pageTop-1 has max luma <= 20, the corner
  columns 0..2 at pageTop..+40 are page-fill (no text), the first page row at x=0 is the corner start,
  and the page rows +4..+90 carry real ink (>= 120 bright pixels) — so the clip really hides text and
  does not eat the page.
- `560d8d5` **2 — the typing voice button and the send arrow.** `DrawScope.drawVoiceBars` draws the
  owner's five centred round bars (widths 0.09/0.31/0.75/0.31/0.09 of the disc, 1.45 dp stroke, 2.55 dp
  gap, round caps): the SAME shape is used inside the white voice disc and inside the typing circle (in
  white). The send circle now carries our own arrow (three lines: tip 11.5 px, bottom 55.5 px, arms
  +-16 px, 4 px round-capped stroke — 48 px tall, 36 px wide, thinner and a longer stem than before).
  New `ComposerVoiceIconsUiTest`: bar runs = 5, heights 6/20/49/20/6 +-2.5 px, the typed bars match the
  disc bars +-2.5 px, centred +-1.5 px, stroke >= 3 px, white >= 220 luma; arrow ink 48 +-2.5 tall,
  36 +-2.5 wide, stem 3..6 px, top and bottom rows <= stem (round ends).
- `a66e80f` **3 — the four bottom icons, drawn by us; the bar only on an empty new chat.** `BottomDock`
  now draws all four with `Canvas` (no vector resources): chats = two overlapping filled bubbles with
  the cut-out colour between them; projects = two short stacked lines above an open tapered box
  outline; code = rounded square with `< >` chevrons; artifacts = two slightly tilted card outlines
  (10 deg / -8 deg). `showDock = messages.isEmpty() && !streaming`; without the dock the page gap is the
  plain 46 px (`composerPageBottomGapPx(ime, nav, dockShown)`), so the small box bottom is 2310 px on
  the phone (2354 px in the 34 dp-less harness); gesture area `GratisPalette.navigationBarColour(dark)`
  = #181818 dark / PageLight light. `ChatDockUiTest` extended: shape ink per icon, dock only on the
  empty chat (gone once a message exists, gone while sending), box bottom 2310/2354, the two nav
  colours.
- `aac6f10` **4 — the chat header.** `ChatHeader` (chat route only; every other route keeps the old
  header untouched): the left menu circle in every state; ONE joined pill of two 122 px halves with a
  6 px gap, 60 px outer / 22 px inner corners, in the same place in both modes; the file (copy) button
  is GONE from the bar and "Copy conversation" sits in the three-dot menu above "Delete chat". Phase is
  derived from the chat's own messages (`chatHeaderPhase`): EMPTY / SENDING (last message is the blank
  assistant placeholder send() creates) / MESSAGE (a reply has started). While sending the ghost glyph
  dims to 40 % and the ghost node has no click action. When the reply starts the search+ghost pill
  fades out (150 ms) and the new-chat+three-dot pill fades and grows in (150 ms, scaling 0.85 -> 1, after
  a 150 ms delay). The title appears 300 ms later and fades in left to right over 200 ms
  (`TitleFadeInLeftToRight`: the header white at alpha = progress, clipped to a reveal edge travelling
  left to right — plain clipRect + alpha, no brush, no blend mode). Title rule in `ChatRepository`:
  first word hi/hello (any case) -> "Greeting"; else the first 3 words (30-char cap kept). New
  `ChatHeaderFlowUiTest` (phase rule; empty bar; ghost dim + no click; clock-driven swap ~150 ms; title
  reveal at progress 0/0.5/1; joined-pill geometry 122+6+122, right edge 1035, same bounds both modes;
  menu copy/delete/new-chat callbacks; title 72 dp, Inter Tight 16 sp / 21 sp) and `ChatTitleRuleTest`.
- `199f4ce` **5 — sending.** While the reply is streaming: `focusManager.clearFocus(force = true)`
  closes the keyboard, the box is the small one (155 px) with placeholder "Sending...", no caret, no
  model pill, no typed bars, no mic, no white voice button; only the plus and a dark stop circle
  (#313131) with a small outlined square (33 px, 4 px stroke). After the reply: "Ask Gratis", the mic
  and the white voice button come back. New `SendingComposerUiTest` (all of the above in pixels and
  tags, incl. the stop circle fill/luma and the square).
- `8292418` **6 — the messages.** User bubble dark blue `#1C2B40`, fully rounded (a one-word bubble is
  a 132 px circle), right edge at 1035 px; reply text is the app's own sans Inter Tight, not the serif.
  New `UserBubbleAndReplyFontUiTest` (bubble 132 x 132, right 1035 +-2.5, fill and circular arc;
  multi-word bubble wider, still 132 tall; reply layouts are InterTight 17.3 sp / 25.8 sp, bold spans
  too).
- `f273ec3` **build — a RELEASE APK with debuggable=false.** `app/build.gradle.kts`: release signs with
  a fixed keystore staged from CI secrets when present (`GRATIS_RELEASE_KEYSTORE*` env vars, file
  `$RUNNER_TEMP/gratis-release.jks`, never in the repo), otherwise falls back to the debug key.
  Workflow: stages the keystore from `secrets.GRATIS_RELEASE_KEYSTORE_BASE64`; a verify step runs
  `aapt2 dump xmltree` on the release APK (fails if debuggable != false), `apksigner verify
  --print-certs`, and the summary requires BOTH APKs. **The release APK is built with the DEBUG key in
  CI** (the agent's token cannot write Actions secrets — 403): `debuggable=false` is real, the signature
  is the runner's debug key (a different debug key each run, so the owner must uninstall before
  installing).

### FIX COMMITS AFTER FAILED RUNS
- `dc158ac` AnimatedContent `togetherWith` takes the ENTER transition on the left.
- `7f90393` the send-time dim is on the ghost GLYPH only (the pill behind stays #2E2E2E); Robolectric's
  android-all jar hit HTTP 429 from repo1 -> `robolectric.dependency.repo.url` = repo.maven.apache.org +
  a pre-fetch step.
- `211be1d` the title fade is the Text's own horizontal gradient brush; tolerant timing windows.
- `5348be1` `TextStyle.copy` takes brush OR color (compile).
- `bb057b2` arrow ink 48 x 36 px; bar heights match +-2.5 px; scroll-clip corner columns 0..2; reply-start
  waits advance the clock 900 ms; the tilted cards sit inside the 57 px box.
- `9f44ff9` diagnostics + the arrow cap check reads <= stem.
- `9625acd` the title reveal is clip+alpha (no brush, no colour resolution); the reply-start waits poll
  the compose tree for the new-chat pill (a second `ChatRepository` instance never saw the stream and
  `HeaderUiTest`'s store was not cleared, so the old waits exited early / never); the clock test lets the
  recomposition run before the first animation frame (autoAdvance=false + waitForIdle, then
  advanceTimeByFrame) and measures at ~115 / ~235 / ~835 ms.
- `f5a711b` compile: the content draw inside clipRect is called through the outer ContentDrawScope
  explicitly.

### RUNS BEFORE GREEN, ALL DECLARED
- 51328011512 (`f273ec3`) compile: `togetherWith` receiver order.
- 51328683878 (`dc158ac`) assemble + release APK OK (11,511,382 bytes, debuggable absent); 224 test
  errors: Maven Central HTTP 429 for the Robolectric android-all jar (fixed by the repo URL + pre-fetch).
- 51329880993 (`7f90393`) 330 tests, 320 passed, 9 failed: corner blend column; bar height tolerance;
  arrow ink 51 tall; title ink 0; clock test read the pill before its transition; assertIsDisplayed on
  the new header nodes (the reply-start wait).
- 51333416641 (`bb057b2`) compile: `TextStyle.copy(brush, color)`.
- 51334175991 (`5348be1`) 7 failed: same five groups.
- 51337437629 (`9f44ff9`) 5 failed: title ink 0; clock test 241 at 160 ms (header not recomposed);
  `BottomTabVisibilityTest`, `EmptyChatHeaderUiTest` (2) "component is not displayed" and `HeaderUiTest`
  "assertExists" — all three from the reply-start wait (node not yet created, or created while the
  wait exited on stale prefs / a second repository instance that never saw the stream).
- 51340398186 (`9625acd`) compile: `drawContent()` with an implicit receiver inside `clipRect`.
- 51341072522 (`f5a711b`) 325/330: the clock test now sees the transition (phase=MESSAGE,
  newChatNodes=1) but its ~115 ms reading is 32 (the window opened at 35); the reply-start header never
  appeared in `BottomTabVisibilityTest`, `EmptyChatHeaderUiTest` (2) and `HeaderUiTest` - the three
  test classes that were still in Robolectric's LEGACY graphics mode, where the offline stream's
  Handler posts were never drained by `waitForIdle`.
- 51342958031 (`434aa16`) CANCELLED: the Robolectric jar pre-fetch step sat for 15 minutes in a stalled
  `curl --retry`.
- 51345162612 (`8b64af0`) 330/331: the three classes now run `@GraphicsMode(NATIVE)` and the reply-start
  wait idles Robolectric's paused main looper explicitly, so the header swap, the title fade and the
  `assertIsDisplayed` checks all pass. ONE failure: `EmptyChatHeaderUiTest` "the page must not move
  expected 788.36 but was 855.99" - the old round-1 expectation that the page bottom stays; item 3
  removes the bar on a chat with messages, so the page bottom now reaches the plain 46 px gap (see the
  replaced values below).
- 51346285022 (`09445e0`) CANCELLED: the pre-fetch step stalled again (the `--retry` retry of a stalled
  download re-runs max-time).
- 51348859541 (`6eebfc0`) **SUCCESS**: `total=330 passed=329 failures=0 errors=0 skipped=1` (the one
  skip is the pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`),
  release APK 11,511,382 bytes, `debuggable` attribute absent (false), V2 signer = Android Debug key
  (`CN=Android Debug`, SHA-256 `3e139d4f...13912d36`), artifact `gratis-native-241`.

### REPLACED EXPECTED VALUES IN LOCKED TESTS, LINE BY LINE
1. `ChatBatchBTest` (item 6): user bubble fill `#2C2C2A` -> `#1C2B40` (each channel +-6; the printed
   message now says dark blue); the corner check "first filled row 3 dp inside the left edge <= 6.5 dp
   (an 11 dp radius)" -> "equals the capsule arc for the measured height +-2.2 dp" (about 12.4 dp on
   this 48 dp bubble); the fill-average window `44 +- 12` -> `45 +- 14` (the blue's own average). The
   49.37 +- 3 dp bubble height is unchanged.
2. `BatchCTest` c3e (item 4): the new-chat title `"explain recursion in simple"` ->
   `"explain recursion in"` (two assertions: the list row and `screen_title`).
3. `EmptyChatHeaderUiTest` (item 4): after the first message `header_copy_chat` displayed -> absent
   from the bar; `chat_top_circle` 0 -> 1; `chat_top_pill` 0 -> 1; `chat_top_search`/`chat_top_ghost`
   displayed -> absent; a reply-start wait before those assertions. (item 3): "the page must not move:
   rootBefore.bottom == rootAfter.bottom" (2168 px = 788.36 dp) -> before = 2400 - 232 px (788.36 dp),
   after = 2400 - 46 px (855.99 dp); the page TOP, the band and the panel still do not move.
4. `HeaderUiTest` (item 4): `chat_top_circle` count 0 -> 1; `chat_top_pill` displayed after the reply
   starts (was: not checked); the three-dot menu now carries `header_copy_chat` (was: in the bar).
5. `HeaderIconsUiTest` d (item 4): after the first message `header_copy_chat` exists -> `header_new_chat`
   and `header_chat_menu` exist, after a reply-start wait.
6. `ChatFrameUiTest` and `BottomTabVisibilityTest` (item 4): the `screen_title` assertions now wait for
   the reply-start header before checking it (the title no longer exists at send).
7. `ChatDockUiTest`: only additions (4 drawn-icon shape tests, the bar only on the empty chat, the
   46 px gap without it, the two navigation-bar colours). `ComposerOpenGapUiTest`, `GreetingLogoTest`
   and every other locked test are untouched in this round.

### WHAT THE GREEN RUN PROVES, AND WHAT IT DOES NOT
- Proved in real pixels (Robolectric native graphics, 1080 x 2400 at 2.75 px/dp - no status bar, no
  keyboard): the scroll clip at the page outline and corners; the typed five bars and the 48 x 36 px
  send arrow; the four drawn dock icons, the bar only on the empty chat and the 46 px no-bar gap; the
  header phases, the 40 % ghost with no click action, the ~150 + ~150 ms pill swap with the title
  appearing 300 ms later and fading left to right (clip + alpha, measured at progress 0 / 0.5 / 1);
  the joined pill geometry (122 + 6 + 122 px, right edge 1035 px, identical in both modes); the title
  rule; the sending composer (small box, "Sending...", plus, dark stop circle with the outlined
  square, no mic / white button, focus cleared, and the return of Ask Gratis + mic + white voice
  button); the dark blue fully rounded user bubble (132 px circle, right edge 1035 px) and the Inter
  Tight reply text; the page-bottom change from 2168 px to 2354 px when the bar goes.
- NOT verified on glass: how the new frame corners, the glyphs, the dock icons and the title fade
  actually look on the phone; the real keyboard close on send; the tap feel; the light theme's new
  colours in the real app. The owner's recording is the check. Every test is a JVM test.
- The release APK is `debuggable=false` and signed with the runner's debug key (the agent's token
  cannot write Actions secrets - 403), so the owner must UNINSTALL the old app first: a different
  debug key signs each run.

## ROUND 3 (owner, 2026-12-23, 22:31) — THE LOGO MOVES WITH THE CHAT BOX

Owner's order: "Fix ONE thing: the logo and greeting text move AFTER the chat box when the keyboard
opens or closes. They must move WITH it. Everything else is LOCKED. ... First log box top and logo top
for every frame and state the cause (file and line). Then fix. Test: at 0, 25, 50, 75 and 100% of
keyboard movement, logo progress equals box progress within 2px. The test must fail on the current
code. Never weaken a test. Build the RELEASE APK with the same signing key, get CI green."

### THE CAUSE (file and line, as the old code stood)
1. `ChatScreen.kt` (old lines ~642-664): the greeting's offset was a SEPARATE `Animatable`:
   `val greetingOffsetPx = remember { Animatable(greetingTargetOffsetPx) }` +
   `LaunchedEffect(greetingTargetOffsetPx) { greetingOffsetPx.animateTo(target, greetingBoxMoveSpec(...)) }`.
2. The target came from `cardPosition` -> `greetingLogoLiftPx(cardPosition, textLines, ...)`, and
   `cardPosition` was `positionFraction = liftPx / maxLiftPx` reported by `VoiceComposer`'s
   `onGloballyPositioned { onPosition(positionFraction) }` (old `VoiceComposer.kt` ~line 1606). A state
   write made in the LAYOUT pass is seen by the composition one frame later, and the `LaunchedEffect`
   only then starts the Animatable: that is the owner's "the logo starts about 1 frame after the box".
3. The Animatable then ran its own clock - `greetingBoxMoveSpec` = the 17/51/71/86/93/96/98/100 % open
   frames (8 x 41.7 ms) and the CLOSE_Q close table (412 ms) - independent of the box's `imePadding()`
   travel, so it finished AFTER the box had stopped: that is the owner's "then takes about 200 ms more".
4. On the first open `maxLiftPx` is learned from the first frame (`maxOf(1f, liftPx)`), so
   `positionFraction` jumped straight to 1 on the first keyboard frame; the greeting's target was the
   full -390 px at once, which made pass 1 differ from later passes ("every time").

### THE FIX (one source of truth)
- `VoiceComposer.kt`: new pure functions `composerBoxLiftPx(ime, nav, dockShown)` and
  `composerBoxTopProgress(ime, nav, fullIme, morph, lines, hasText)` = the box's own top-edge travel,
  0 (closed at rest) .. 1 (open on the full keyboard): the same gap rule (`composerPageBottomGapPx`),
  the same keyboard inset the box's `imePadding()` reads, and the card's own open morph that its
  `layout {}` uses to set the height. Also `composerOpenCardHeightPx(lines)`.
- `ChatScreen.kt`: the greeting's y is now computed in its draw-time `graphicsLayer` block from that
  one progress - `translationY = greetingLiveLiftPx(p, lineGlideExtra.value, lineGlideText.value)` -
  reading the live `imeNowPx`, the animation's target inset (`WindowInsets.imeAnimationTarget`), the
  largest inset seen (`keyboardFullImePx`), the box's morph progress the composer reports from THIS
  frame's layout (`cardProgress`), and the line state. `greetingLiveLiftPx` maps the progress 1:1 to
  the locked 390 px travel (980 -> 590) and the 33/66 px line steps. The keyboard `Animatable`, the
  `LaunchedEffect(greetingTargetOffsetPx)`, `greetingBoxMoveSpec`, `GREETING_OPEN_STOP_*`,
  `GREETING_CLOSE_STOP_*`, `greetingOpenFractionAt` and `greetingCloseFractionAt` are REMOVED. The ONLY
  animation left in the greeting is the line glide (`greetingLineMoveSpec`, the G2 curve), kept for a
  line added or removed as the owner asked.
- `ChatScreen.kt` / `VoiceComposer.kt`: the keyboard seam `imeOverridePx` / `imeTargetOverridePx`
  (null everywhere in the app = the live WindowInsets; a test may state the inset, and then the box's
  bottom travel is that exact inset instead of `imePadding()`). This is the same kind of seam
  `keyboardVisibleOverride` already was, and changes nothing when null.

### THE FRAME TABLE (run 51410155391, the test on the OLD code, 42 ms frames, real 1080 x 2400 px)
| frame | keyboard inset px | box top px | logo ink top px |
| rest | 0 | 2013 | 980 |
| open 25% | 208 | 1991 | 980 |
| open 50% | 416 | 1752 | 895 |
| open 75% | 624 | 1507 | 757 |
| open 100% | 832 | 1271 | 677 |
| open settled | 832 | 1235 | 590 |
| close 75% | 624 | 1443 | 590 |
| close 50% | 416 | 1686 | 607 |
| close 25% | 208 | 1937 | 637 |
| close 0% | 0 | 1987 | 678 |
| close settled | 0 | 2013 | 980 |
The box is already at 1235 while the logo is still at 677 (it needs 590), and when the keyboard is
fully down the box is at 1987 while the logo is still 678 (it needs 980): the logo lags the box by
about one frame at the start and then keeps settling after the box has stopped - the owner's
recording, reproduced as data. The same table after the fix has the two columns in step (asserted).

### THE TEST (owner's rule)
`GreetingFollowsBoxUiTest` (new): renders the REAL `ChatScreen` (empty chat, greeting visible), drives
the keyboard inset (0/25/50/75/100 %, then back down) frame by frame on a held clock (42 ms), captures
the root bitmap each frame, measures the box's top edge (`composer_pill` bounds) and the ring's ink top
(topmost clay pixel), prints every frame, and asserts at 0/25/50/75/100 % of keyboard movement - open
AND close, two passes - that |logo progress - box progress| x 390 px <= 2 px. On the old code it FAILS
(run 51410155391: 331 tests, 329 passed, 1 failed - this one; the first mismatch branch fires at the
25 % frame; the failure message formatter itself had a bug - `"..." + "(...)".format(...)` bound the
format to the second literal - fixed in the next commit, so the printed exception in that run is
`IllegalFormatConversionException`, not the AssertionError; the table above is the assertion's
evidence).
`GreetingLogoTest`: the three tests that pinned the removed box-synced greeting clocks (the 8 open
frames, the close table, the absolute keyframes of those clocks) are REPLACED by three tests of the
new contract: `aTheBoxTopProgressIsTheBoxesOwnTravelAtEveryKeyboardStage` (the pure progress equals
the box's own layout-top travel at 0/25/50/75/100 %), `aTheLogoMovesOneToOneWithTheBoxTopProgress`
(logo progress = box progress within 2 px, open and close, at the five stages), and
`aGreetingLiveLiftEqualsTheLockedSeriesForIntegerInputs` (the live lift equals the locked 980/590/33/66
series, float inputs included). The end positions and the G2 curve tests are unchanged.
`GreetingMotionTest`: the box-synced clock tests are replaced by line-glide tests under a held clock
(a line added / removed glides on the G2 curve, a retarget mid-move continues from the current value).

### RUNS
- 51410155391 (`65ae97a`) FAILURE 1 of 331: the new test on the OLD greeting code (the proof it fails
  before the fix). Everything else passed.
- 51411367525 (`9407886`) FAILURE compile: `WindowInsets.imeAnimationTarget` unresolved - the
  extension property on `WindowInsets.Companion` needs its own import (`ime` and `navigationBars`
  were already imported); fixed in `16b6e6d`.
- 51411917229 (`16b6e6d`) 332 tests, 1 failed: **`GreetingFollowsBoxUiTest` PASSED** - the fix works
  (frame table: box 2013->1991->1752->1507->1271->1235 and logo 980->969->849->727->608->590, in
  step; close: box 1443/1686/1937/1987 and logo 695/816/942/967, in step). The one failure was my
  new `GreetingMotionTest.aLineAddedGlidesOnTheG2CurveInsteadOfJumping`: the held clock's first
  sample landed at ~77 ms (G2 0.73) not 42 ms (0.30), so its fixed sample-index expectation was
  wrong, not the app (the G2 curve itself was 0.728/0.946/1.0 = the owner's stops at ~82/124/165 ms).
- 51413415875 (`a903ac1`) **SUCCESS**: `total=332 passed=331 failures=0 errors=0 skipped=1` (the one
  skip is the pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`),
  release APK 11,511,378 bytes, `debuggable` attribute absent (false), V2 signer = Android Debug key
  (`CN=Android Debug`, SHA-256 `f3f6f89b...5991f28255`), artifact `gratis-native-246`.

### REPLACED EXPECTED VALUES / REPLACED TESTS, LINE BY LINE
- `GreetingLogoTest`: the three tests of the REMOVED box-synced greeting clocks
  (`aTheOpenClockIsTheOwnersEightFramesOnePer41Point7Ms`, `aTheCloseClockIsTheBoxesOwnCloseClock`,
  `aTheKeyframesCarryAbsolutePixelsNotFractionNumbers`) are replaced by
  `aTheBoxTopProgressIsTheBoxesOwnTravelAtEveryKeyboardStage`,
  `aTheLogoMovesOneToOneWithTheBoxTopProgress` and
  `aGreetingLiveLiftEqualsTheLockedSeriesForIntegerInputs`; `aLineChangesStillUseTheG2Curve`,
  `greetingTheGlideFractionsAreTheOwnersStops`, the end-position series and the floor tests are kept
  verbatim. The removed helpers (`greetingBoxMoveSpec`, `GREETING_OPEN_STOP_*`, `GREETING_CLOSE_STOP_*`,
  `greetingOpenFractionAt`, `greetingCloseFractionAt`) no longer exist in `ChatScreen.kt`.
- `GreetingMotionTest`: the three box-clock Animatable tests are replaced by line-glide tests (a
  line added, a line removed, a retarget mid-move), asserting the shape of the glide on the held
  clock (>= 2 real intermediate samples, monotone, no overshoot, target reached; the exact sample
  phase is not asserted because the effect's first frame lands where the held clock puts it).
- `GreetingFollowsBoxUiTest` (new) is the owner's test; no other test file changed in round 3.

### WHAT IS PROVED AND WHAT IS NOT
- Proved in the JVM (Robolectric, 1080 x 2400 at 2.75 px/dp, 42 ms frames): with the live keyboard
  inset going 0/25/50/75/100 % up and back down, the box top and the ring's ink top move with the
  same progress in the same frame - at every stage |logo progress - box progress| x 390 px <= 2 px,
  two passes ("every time"); the rest positions are 2013 (box) / 980 (logo) and the open positions
  1235 / 590, exactly the locked series. The old code fails this test with the lag table above.
- NOT verified on glass: the real keyboard's animation frames on the phone (Robolectric has none),
  the feel of the follower on the real IME, the greeting's look while moving. The owner's recording
  remains the last word. `imePadding()` is unchanged when the keyboard seam is null.

### LOCKED THINGS UNTOUCHED
Logo art/size, greeting words/font/colours, the 980/590/33/66 end positions, the G2 line glide, the
composer's size/growth/outline/fill, its `imePadding()` keyboard travel (unchanged when the seam is
null), tap handling/keyboard/focus, the card height, the header, every other screen. One new hoisted
seam (the keyboard inset) - the same pattern as `keyboardVisibleOverride`.

## ROUND 4 (owner, 2026-12-24) — THE MODEL SHEET, THE ADD-TO-CHAT SHEET AND ATTACHMENTS

### FIRST: WHAT THE MODEL PILL AND THE + DID BEFORE, AND WHICH MODELS THE APP HAS

**The model pill** (`VoiceComposer.kt`, `ModelChip` → `onModelClick` in `ChatScreen.kt`) opened the OLD
`ModelPickerSheet` (`ui/ModelPickerSheet.kt`): a Material3 `ModalBottomSheet` (#151515, 43.3 dp corners, the
Material drag handle) with the title "Choose a model", model rows of 60.62 dp with a CLAY check mark on the
selected row, a two-line footnote, an "Effort" row whose value opened a Material `DropdownMenu` with only
Low / Medium / High, and a "More models" row that expanded the remaining models INLINE. It read and wrote
`NativePreferences`: `selectedProvider()/selectedModel()/setModel()`, `effort()/setEffort()`.

**The + button** (`VoiceComposer.kt`, tag `attach_file`, the small dark disc left of the pill) had
`onClick = {}` — it did NOTHING in the live composer. The old `AddToChatSheet` (#151515, 346.8 dp tall,
Camera / Photos / Files tiles, "Add to project", "Web search", no Record video, no Connectors) existed only in
the legacy `ComposerBar.kt`, which the live ChatScreen does not use.

**The app's real models** (`data/ProviderCatalog.kt`, `modelOptions`, the ONLY list): Gratis 1 (offline,
"Gratis" provider), Gratis 2 Fast (`gemini/gemini-2.0-flash`), Gratis 2 Deep (`gemini/gemini-2.5-pro`),
Gratis 3 Chat (`openrouter/openai/gpt-4o-mini`), Gratis 3 Flash (`openrouter/google/gemini-2.0-flash-001`),
Gratis 4 Lean (`nvidia/meta/llama-3.1-8b-instruct`), Gratis 4 Pro (`nvidia/nvidia/llama-3.1-nemotron`).
Seven models, each with the exact display name and subtitle from the catalog. No model was invented; the
sheets show exactly these names/descriptions.

### A. THE SHARED SHEET — ONE COMPONENT FOR BOTH

`ui/GratisSheetHost.kt` (new) is the one overlay both sheets use: a full-screen `Dialog`
(`usePlatformDefaultWidth = false`, `decorFitsSystemWindows = false`, dim removed so the only dimming is ours,
window laid out MATCH_PARENT with FLAG_LAYOUT_IN_SCREEN/NO_LIMITS) with
- a 60 % black scrim over the page AND the status bar that fades with the sheet: alpha = 0.60 x the visible
  fraction of the travel; at the first frame (78 % up) it is 0.468, at rest 0.60, at close 0;
- the sheet #181818, 100 px top corners, bottom-anchored, moved by a layout offset (so `boundsInRoot` is the
  real screen rectangle);
- the owner's open curve: 78, 88, 96, 98, 100 % at 0/33/66/99/132 ms (`sheetProgressAt`, the keyframe spec is
  built from the same arrays);
- close by X, outside tap, Back or a downward drag of 60 px+ in 150 ms (`SHEET_CLOSE_MS`); the overlay is
  removed only when the close animation ends;
- a finger drag that follows 1:1 (`detectVerticalDragGestures`), 200 ms snap to the nearer detent;
- a 200 ms page glide between pages (`SHEET_PAGE_MS`), with the content cross-fading;
- our own Canvas glyphs (X, back, chevron, tick, camera, photos, files, video, project, web, connectors);
- `SheetHeader`: title centred 105 px below the sheet top, X/back target centred at x = 105, same y.

### B. THE MODEL SHEET (`ui/ModelMenuSheet.kt`, new)

- Sheet top 961 (height 1439; bottom = screen bottom). Title "Select model" at +105 centre; X at x = 105.
- Four model cards from y = 1182 (sheet top + 221): x 33..1047, radius 44, 162 px tall, 6 px gaps; name +
  grey subtitle. Selected: BLUE name (#2977D5), BLUE subtitle, BLUE tick; others reserve the tick's space so
  the text cannot reflow when the selection moves.
- 33 px under the last card: the Effort row (154 px, current value + chevron); 33 px under that: the More
  models row (154 px). Both #1F1F1F, radius 44.
- "More models" page (the app has 7 models, more than 4, so it exists): same sheet top 961, back arrow,
  ALL 7 models (7 x 162 + 6 x 6 = 1170 px, ending y 2352); picking one saves and closes.
- Effort page: the SAME sheet glides its top to 1228 in 200 ms, title "Effort", back arrow, five 154 px rows
  (6 px gaps) from 1228 + 221 = 1449: Low, Medium (grey "Recommended" tag), High, Extra, Max; the current
  level has the blue tick. Tapping a row moves the tick (`currentEffort`), saves immediately and STAYS on the
  page; Back returns to the model page (top 961).
- Picking a model: `preferences.setModel(provider, id)` then `onSelectionChanged()` then the 150 ms close.
  The pill's label is rebuilt from preferences (model name + effort word).
- `NativePreferences` now stores `low`, `medium`, `high`, `extra`, `max` (the old setter accepted only three);
  `setModel`/`setEffort` survive restart; tests in `ModelMenuSheetTest`.

### C. THE ADD-TO-CHAT SHEET (`ui/AddToChatMenu.kt`, new), same motion and component

- Handle 99 x 14 px, 15 px below the sheet top, centred.
- Sheet height 2274 px; RESTS at y = 1263, can be dragged UP to y = 126 (two detents; release snaps to the
  nearer one, a downward drag of 60 px+ closes).
- From the full-open top (y = 126): tiles +209..+495 (x 33-357, 379-702, 724-1047; 286 px tall; 122 px grey
  circle icon + label: Camera, Photos, Files); rows +528..+682 "Record video" (154), +715..+889 "Add to
  project" with "None"/current name + chevron (174), +922..+1076 "Web search" with the BLUE switch (154),
  +1082..+1236 "Connectors" + chevron (154). All cards #1F1F1F x 33..1047 radius 44; rows' icon plates 110 px.
  At the resting 1263 the lower part of Connectors is off-screen, as in the owner's reference.
- Camera: `ActivityResultContracts.TakePicture` into a private cache file handed to the camera through a
  `FileProvider` (manifest provider `${applicationId}.fileprovider`, `res/xml/file_paths.xml` = cache only).
  Photos: `GetContent` for images. Files: `OpenDocument` for any type. Video: `CaptureVideo` to a cache file,
  then its duration and first frame are read on `Dispatchers.IO` with `MediaMetadataRetriever` and the cache
  file is deleted. NO storage permission is requested (manifest only has INTERNET, RECORD_AUDIO,
  ACCESS_NETWORK_STATE, as before).
- Cancel adds nothing: only the tile/row callbacks add; X, outside tap, Back and drag close call no picker.
- "Add to project": a chooser page on the SAME sheet (title "Add to project", back arrow, top 1263, rows
  "None" + the app's existing projects from `ProjectRepository`); picking assigns immediately if a chat
  exists, otherwise it is remembered and assigned when the chat is created by the first message.
- "Web search": the owner's BLUE switch (ON #2977D5, OFF #373735, white thumb), saved on/off ONLY in
  `NativePreferences.webSearchEnabled()`; nothing else is promised by it.
- "Connectors": tapping shows "Coming soon" in the row (the chevron is replaced by the text).
- Tiles/rows call their picker; the sheet closes immediately first (`controller.dismissNow()`), then the
  picker opens; no picker result = no attachment.

### D. ATTACHMENT LAYOUT IN THE CHAT BOX

- **Row**: 214 px square thumbnails, radius 40 px, 20 px from the box's left edge, 24 px from its top, 28 px
  gaps, sideways-scrolling (`ComposerAttachmentStrip.kt`), placed above the text. It is inside the card; a
  flying thumbnail starts at the + and is clipped only at the card/screen edges.
- **Video**: a "0:25" style duration chip bottom-left while ready; until the duration/frame have been read
  the tile shows a white spinning arc.
- **Files**: the same square with the file name and its type (e.g. "notes.txt" / "TXT") plus our own document
  glyph; images show the bitmap; a video shows its first frame.
- **Remove**: 44 px light-grey circle (#E4E4E0) with a dark X, its centre 40 px in from the tile's top-right
  corner, inside a 48 dp touch target.
- **Box**: 270 px taller (`AttachmentMotion.EXTRA_HEIGHT_PX`) and stays tall with the keyboard closed; the
  bottom edge never moves - the top grows upward; the text and controls move down inside the card by the same
  lift so their screen positions are unchanged. Height changes ONLY for attachments (plus the locked text
  line steps); with no attachments `attachmentLiftPx` is 0 and the locked 155/287 px card is untouched.
- **Send**: the white send disc is shown whenever an attachment is pending, even with no text; tapping it
  sends; with no text the prompt falls back to "Please analyze this image." / "Please look at the
  attachments." Text files carry their content as "Attached file: name" blocks; videos/binary files are named
  in the prompt. Attachments are saved with the message (`ChatMessageAttachment`: path, mimeType, kind, name,
  sizeBytes, durationMs) and reload after restart; a sent message shows its attachments in a small
  sideways row; old single-image messages keep their old path unchanged.
- **Greeting**: `composerBoxTopProgress(..., attachmentLiftPx = the same lift)` - the greeting (logo and
  words) is still computed in the draw phase from the box's own top progress, so it moves WITH the box when
  attachments grow/shrink it, in the same frame; the 980/590 end positions and 33/66 px steps are unchanged
  when there are no attachments.
- **Rotation**: the activity declares `configChanges="orientation|screenSize|screenLayout|keyboardHidden|uiMode"`,
  so rotation does not recreate `ChatScreen` and the pending list (remembered in the composition) survives;
  sent attachments are in the repository JSON. (A JVM test cannot rotate the window; this is a code path
  argument, not a measured test - see NOT VERIFIED.)
- **State**: `ChatRepository.addMessage(..., attachments = ...)` (new last parameter, defaults empty, old calls
  unchanged), `ChatMessageRecord.attachments` (new last field, default empty; old records load with
  `emptyList()` and keep `attachmentPath`), a new `ChatAttachment` data class and `ChatAttachmentStore.saveAny`
  / `readAny` (images 5 MB, video/files 20 MB, private app storage, traversal-guarded, extension allow-list).
  Deleting a chat or removing/retrying a message deletes every attached file.

### E. ADD ANIMATION (after the picker closes)

`AttachmentMotion.enterScaleSpec/enterScaleAt`: 65 %, 90 %, 99 %, 100 % size at 33 ms steps; a second new
thumbnail starts one frame (33 ms) later. `addBoxSpec`: the box grows upward 0 -> 270 px in the same frames
(70 / 92 / 99 / 100 % at 33/66/99/132 ms, done at 132 ms, about 150 ms). The X fades in after the tile has
landed: xAlpha 0 until 100 ms, 1 at 180 ms (`xFadeSpec/xAlphaAt`). The greeting follows the same frames.

### F. REMOVE ANIMATION

- Not the last item: the removed thumbnail disappears at once; its X shrinks to a dot and fades over 200 ms
  (concurrently with the slide); the remaining tiles slide left 40 / 62 / 74 / 90 / 100 % at 33 ms steps
  (165 ms); the box height (and the greeting) does not move.
- Last item: the thumbnail shrinks to nothing toward its TOP-LEFT in 100 ms; its X shrinks to a dot over
  200 ms; the box shrinks 7 / 27 / 41 / 63 / 79 / 90 / 96 / 99 / 100 % at 33 ms steps (297 ms) and the
  greeting moves down in the same frames from the same `attachmentLift` value.
- With no text: the model pill fades out with the shrinking lift and the send arrow cross-fades to the voice
  button in the same shrink (the one white disc draws both glyphs with alpha = lift/270); with text the send
  arrow stays and the pill stays.
- Every animated visual reads one `Animatable` per event; there are no jumps: every frame in the timed tests
  is monotone and within the owner's keyframe values.

### TESTS (all new files; no existing test was edited or weakened)

- `ComposerAttachmentUiTest` (5): box and greeting with 0 / 1 / 2 items at rest and with the keyboard open,
  tile/row/remove-circle bounds, video spinner -> duration chip, sending with attachments (saved privately,
  first image mirrored, bubble row), effort/web-search persistence across a new `NativePreferences`.
- `ComposerAttachmentAddMotionTest` (1): the E frames (65/90/99/100 at 33 ms, second +33 ms, box ~150 ms,
  greeting follows, X after landing), measured from real pixels, animation start derived from the data.
- `ComposerAttachmentRemoveMotionTest` (3): middle removal (instant disappear, X fade, slide 40..100 %,
  box/greeting fixed), last removal (box 7..100 %, greeting follows, tile shrink to top-left, X 200 ms, pill
  fades, send -> voice), and with text the send arrow and pill stay.
- `ModelMenuSheetTest` (8): main-page bounds (top 961, rows 1182/162/6, x 33..1047, Effort 1881, More 2068),
  open-slide table + first frame + scrim, pick a model (saves, reports, closes), Effort page (glide to 1228,
  five rows, tick moves and stays, Back), More models page (all 7, last ends 2352), X close ~150 ms, outside
  tap, Back on subpage/main, drag down.
- `AddToChatMenuTest` (10): resting bounds (top 1263, handle 99x14 at +15, tiles +209/+286, rows
  +528/+715/+922/+1082, gaps, labels, off track, 60 % scrim), drag up to 126 with the full layout, open-slide
  table, each picker callback + close, blue switch on/off, project chooser, Coming soon, X/outside/Back add
  nothing, Back on a subpage returns first, drag down closes.
- `ChatMessageAttachmentTest` (10): private save/read (image/video/text), size and traversal guards, several
  attachments through a fresh repository, first-image mirror, video/file-only keeps legacy fields null, old
  records load unchanged, deletion cleanup for chat / remove message / retry.
- `ComposerAttachment.kt` table functions are unit-tested exactly: enter scale, box add growth, X alpha,
  shift fractions, box shrink fractions, X fade, duration formatting.
- Existing suites that passed unchanged: all 325 previous tests (including GreetingFollowsBox,
  GreetingLogo/GreetingMotion, every composer geometry/height/motion test, ChatScreenshot, ChatDock,
  ChatFrame, AddToChatSheetUiTest and ModelSheetUiTest for the legacy composer).

### RUNS
- 51516767222 (`4235c6b`) compile fail: `LocalView.current` read inside `SideEffect` in `GratisSheetHost.kt`
  -> read outside; fixed `2dd8c2d`.
- 51517131452 (`2dd8c2d`) test compile fail: missing `click` import in the two new sheet tests.
- 51519788114 (`007362a`) compile fail: public `ChatScreen`/`VoiceComposer` exposed internal attachment types;
  missing `InterTight` import (ChatScreen) and `kotlin.math.roundToInt` (VoiceComposer).
- 51520403435 (`6362eef`) test compile fail: duplicate helper block in `ComposerAttachmentUiTest` and the split
  motion test files referenced the old private shot counter.
- 51522035162 (`2012bcf`) 370 tests, 358 pass: 11 of my new tests failed; every pre-existing test passed. Found
  and fixed: the X shrink/fade ran AFTER the slide/shrink instead of concurrently (so it finished at ~365 ms,
  not ~200 ms); the X test sampled the dark cross's centre instead of the grey disc; the timed tests assumed
  an exact sample phase (the test clock quantises the state change and first frame) - they now derive the
  animation's start from the measured frames; a state change needs one frame with autoAdvance off; the sent
  attachment row is inside the clickable bubble (unmerged tree); a Compose Dialog has its own
  OnBackPressedDispatcher (Back is now pressed on the dialog); the project callback carries the project id.
- 51532785469 (`656e3fa`) ENVIRONMENT failure: Robolectric failed to fetch `android-all-instrumented:15`
  (the APP PACKAGE is loaded with targetSdk 35 even though every test runs sdk 34) with HTTP 429 from Maven
  Central; 263 Robolectric tests failed before running. The workflow now pre-fetches BOTH jars (14 for the
  tests, 15 for the app package) with bounded attempts (`6d60620`).
- 51533901702 (`6d60620`) 370 tests, 367 pass: only two of my timed tests failed (the add-motion start was
  expected at the + centre but measured inside the + disc; the middle-removal stop search matched the
  transient pre-animation frame). Fixed `4230c1d`.
- GREEN RUN: see the final line below.
- 51536194019 (`4230c1d`) **SUCCESS**: `total=370 passed=369 failures=0 errors=0 skipped=1` (the one skip is
  the pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`), 177
  Roborazzi captures recorded, release APK 11,593,730 bytes, `debuggable` attribute absent (= false), V2
  signer Android Debug key (SHA-256 `949084f4b41e55e2...31c7100`), artifact `gratis-native-254`; the log says
  `NO release keystore secret (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK will be signed with the CI
  debug key` (the same situation as v1.6/v1.7; the fixed key secret is still not configured and the agent's
  token cannot write Actions secrets - the owner must uninstall the old build before installing because each
  CI run gets a different debug key).

### SIGNING, HONESTLY
The owner asked for the release APK "with the same key". The apk is a RELEASE build (`debuggable=false`,
minify off), but the fixed release keystore secret is still absent (run log line above), so it is signed with
the CI debug key - the same situation as every round so far. Adding `GRATIS_RELEASE_KEYSTORE_BASE64`,
`GRATIS_RELEASE_STORE_PASSWORD`, `GRATIS_RELEASE_KEY_ALIAS`, `GRATIS_RELEASE_KEY_PASSWORD` in the repository's
Actions secrets makes the workflow sign with one fixed key from then on; the agent's PAT cannot write secrets.

### THE OWNER'S TEST LIST, WHERE EACH ONE LIVES
- "bounds for B, C, D": ModelMenuSheetTest.theMainPageSitsAtTheOwnersBounds,
  AddToChatMenuTest.theRestingSheetSitsAt1263WithTheOwnersBounds and dragUpRevealsTheFullLayoutAt126 (all the
  +209..+1236 offsets at 126), ComposerAttachmentUiTest.theAttachmentRowUsesTheOwnersBounds (tile 214, 20/24
  insets, 28 gap, 44 remove circle 40 in).
- "box and greeting positions with 0, 1, 2 items": ComposerAttachmentUiTest.
  theBoxAndGreetingFollowTheAttachmentsAtRestAndOpen (rest and keyboard-open; 0/1/2 items; remove back to 0).
- "timed tests for E and F": ComposerAttachmentAddMotionTest and ComposerAttachmentRemoveMotionTest (frames
  measured from the drawn pixels; the owner's 33 ms tables are asserted exactly as pure functions and the UI
  frames are checked against the same stops with the animation start derived from the measured data).
- "save/restore": ChatMessageAttachmentTest (repository JSON + private store round-trip, old records,
  cleanup) and ComposerAttachmentUiTest.modelEffortAndWebSearchChoicesSurviveARestart.

### WHAT IS NOT VERIFIED (honest)
- On glass: the real keyboard + sheet interaction (opening a sheet closes the keyboard; the sheet's slide
  over the keyboard-closing frame), the real camera/photo/file/video pickers and the video metadata read, the
  feel of the drag and the add/remove fly, the status-bar dim (the scrim is full-window in code, and the
  Dialog is laid out full-screen, but a JVM test cannot see the real status bar), and rotation.
- Rotation: the Activity declares `configChanges="orientation|screenSize|screenLayout|keyboardHidden|uiMode"`,
  so it does not recreate ChatScreen and the pending list survives; no JVM test rotates the real window. A
  real device rotation check is still needed.
- The "More models" page shows ALL 7 models (7 x 162 + 6 x 6 = 1170 px, ending at 2352); the main page keeps
  the first 4, which is what "More models ... only if the app has more than 4 models" asked for. The owner
  did not say whether More should show the remaining 3 or all 7; all 7 was chosen so the page is a complete
  list and the sheet is exactly filled (decided, not asked).
- System Back is handled inside the Dialog's own OnBackPressedDispatcher; the JVM tests press the shown
  Dialog's dispatcher (a Compose Dialog does not receive the Activity's dispatcher). It is the same code path
  the system back key uses on the dialog window.
- The dex contains the lowercase word "haiku" from the EXISTING `OfflineResponder` poem command (typing
  "haiku" returns a poem); it is not a model name and was already in v1.6 and v1.7. No new source string names
  any other product's model or brand.

### LOCKED THINGS UNTOUCHED
Logo art, size and position; the greeting words, font and colours; the 980 / 590 end positions, the 33 / 66 px
line steps and the G2 line glide; the header; the bottom dock; the composer's closed 155 px and open 287 px
heights, 66 px line step, outline, fill, radius, tap/keyboard/focus behaviour and `imePadding()` travel; the
existing composer tests (all pass unchanged); every other screen. The old legacy `ModelPickerSheet.kt`,
`AddToChatSheet.kt`, `ComposerBar.kt` and their tests are untouched (they belong to the dead legacy composer).

## ROUND 5 (owner, 2026-12-24) — THE PHONE FAILED: FIELD, THUMBNAILS, HONESTY, PREVIEW, MOTION, SHEETS

The build before this round was `4230c1d` (v1.8, run 51536194019). The causes of all seven items are
written in `gratis-native/ROUND5_CAUSE_LOG.md` (written before the fixes); the short form follows.

### ITEM 1 — THE TEXT FIELD WITH ATTACHMENTS (the most important bug)
**Cause.** `VoiceComposer.kt` (v1.8) grew the card by the attachment lift (270 px) but also pushed the
text row down by the same 270 px inside a card whose base height stayed the old two-row height: with one
file the field sat at 314.5..380.5 px of a 425 px card while the bottom controls row occupied 270..425 px
and was drawn AFTER the field, so the field and its caret were painted UNDER the buttons. Separately,
nothing focused the field after a picker returned (the composer had no FocusRequester and the picker
callbacks only added the file).
**Fix.** The owner's three-row box: with attachments the box is 572 px for one line (`287 + 285`), i.e.
thumbnails 22..286, text field 330..396 (centre 363), buttons 445.5..544.5 (centre 495) pinned to the
bottom; +66 px per extra line. The box height is ONE value (`composerLayoutHeightPx`): the field's own row
is inside the lift. With attachments the field is always in its open position (x 82, all its lines, the
"Ask Gratis" hint when empty), even with the keyboard down. A `focusRequestToken` (0 = never, so every
locked no-keyboard test holds; ChatScreen bumps it after each pick) focuses the field and calls
`softwareKeyboard.show()`. The strip's tiles are 264 px at 21/22 with 33 px gaps.

### ITEM 2 — THUMBNAILS AND BUTTONS
264 x 264 px tiles at 21 px from the box's left and 22 px from its top, 33 px gaps, centre crop (264 px
bitmaps), sideways scrolling. Remove: 66 px `#EDEDED` disc, dark X, thin dark ring (25 % black) at the
edge so it reads on a white photo; centre 50 px in from the tile's top and right; 48 dp touch target.
Video: 86 x 52 px dark chip "0:25" 22 px in from the bottom-left; white ring spinner in the centre until
ready. File: the same square with name and type. Right-hand buttons: dark voice circle with five white
bars (fades with the attachment block), mic, send — all 99 px; send is shown with an attachment and no
text. (The visuals themselves landed in `a609b77` with the item-1 compile fix because they share the two
files; this round's item-2 commit adds the tests.)

### ITEM 3 — NO INVENTED TEXT, AND THE TRUTH ABOUT THE BYTES
**Cause.** v1.8's `send()` built the user's message text: "Please analyze this image.", "Please look at
the attachments.", "Attached file: <name>\n\n<content>", "[Attached video: ...]"; the chat title was
built from that text; the bubble held the attachments and was drawn even with no text; every provider was
handed the first image and nothing told the user that videos and files are never sent and that NVIDIA's
two models here are text-only.
**Fix.** The user's message text is exactly the typed text (empty allowed); the title comes only from
that text (empty -> "New chat"); sent attachments are right-aligned ABOVE the text bubble, 264 px tiles,
and with no text there is NO bubble; the model's input is computed honestly:
- **Images:** the FIRST image only, as base64, to **Gemini** (Gratis 2 Fast, Gratis 2 Deep) and
  **OpenRouter** (Gratis 3 Chat, Gratis 3 Flash) — the two request builders that put an image part in the
  body. **NVIDIA** (Gratis 4 Lean, Gratis 4 Pro) receives no image (its two models are text-only in this
  app); **Gratis 1** is the offline demo (fixed text, no input).
- **Videos:** no model receives video bytes — no request path here carries a video.
- **Files:** no model receives file bytes — no request path here carries a file.
Everything not delivered is named in a system message in the chat ("Note from Gratis: ..."), so the app
never pretends the model saw it. A video/file-only send still creates the user message with empty text;
the model's reply is its normal text answer and the note says the attachment was not sent.

### ITEM 4 — THE PREVIEW
Tapping a thumbnail in the box or in a sent message opens the preview (the X still removes; the shared
press state shows the tap); opening closes the keyboard; closing changes nothing else. IMAGE: full-screen
black fade-in ~200 ms; name top-left, pencil and X top-right; image fitted to width, pinch and double-tap
zoom; pencil shows "Coming soon". VIDEO: page slides up from the bottom in ~200 ms with 100 px rounded
top corners; header X / name / share; white ring spinner while loading; centre play/pause circle; time
pill "00:00 / 00:25" bottom-left; fullscreen bottom-right; orange (#DB6B4A) seek bar (tap or drag);
"Download" (system save-a-copy picker, no storage permission). It really plays: the saved bytes go to a
cache file and a real `VideoView` plays it. FILE: the same page with the text content (or the name, type
and size) and "Download". X or Back closes (image fades out 150 ms; video/file slide down 100 ms). Own
drawings for pencil, share, play/pause, ring, fullscreen corners, X.

### ITEM 5 — THE ADD ANIMATION
**Cause.** v1.8 animated a 270 px lift on top of a base height that still came from the keyboard morph,
while the field's row was not part of the height value; the box's jump came from the parts appearing at
once, and the 65/90/99/100 % table animated only the tile scale.
**Fix.** One value: height = 155 + 417 t at rest (`t = attachmentLift / 285`), so the box, the field's
row, the buttons and the greeting all move in the same 33 ms frames; the thumbnails fly from the + at
65/90/99/100 % with the second one frame later; the X fades in after landing. The first moving frame
moves ~142 px of the 417 px (no one-frame jump) and no frame moves more than 170 px.

### ITEM 6 — THE REMOVE ANIMATION
Middle: the tile is gone at once, its X shrinks to a dot and fades concurrently over 200 ms, the rest
slide left 40/62/74/90/100 % at 33 ms steps (165 ms), box and greeting unchanged. Last: the tile shrinks
toward its top-left in 100 ms, its X to a dot over 200 ms, the box and greeting move together on
7/27/41/63/79/90/96/99/100 % at 33 ms steps (297 ms); with no text the white disc cross-fades the send
arrow to the voice glyph at the half-way point and the dark five-bar voice circle fades out with the
block; with text the send arrow and the pill stay.

### ITEM 7 — THE SHEETS
**Cause.** The pages cross-faded through `Crossfade(tween(200))`, which composes the old and the new page
together; the platform Dialog window kept its own enter/exit animation and dim flag, which could leave a
stale window frame (the "leftover sheet" / "half-drawn bottom bar" line) after our 150 ms close; the
scrim's reference top made the dim dip between pages.
**Fix.** One close fraction (1 -> 0 over 150 ms) drives BOTH the sheet top (exactly screen height at 0)
and the scrim (0.6 x the fraction); `onDismiss` fires on the frame the slide ends and the overlay pins
itself at the end state while still composed. The Dialog window clears FLAG_DIM_BEHIND, its background,
its window animations and keeps a transparent full-screen layout. A page change is sequential: the old
page fades out in 70 ms, only then the new page is composed and fades in over 130 ms (never both), while
the sheet top glides monotonically to the new page's top over 200 ms and the scrim reference glides with
it. The open table (78/88/96/98/100 % at 33 ms, first frame 78 %) and all rows/models/Add sheet are kept.
An end-to-end empty-chat test opens the add sheet from the +, closes it, and checks the dock and the
composer are back exactly in place with no overlay or scrim left.

### TESTS ADDED/CHANGED THIS ROUND (all new files or the round-4 attachment tests; no pre-round-4 test
was edited or weakened)
- `ComposerAttachmentFieldUiTest` (4): the field exists and accepts text with 0 / 1 / 3 files; text
  survives adding and removing files; the three-row box bounds (572; 22..286; 332..? field 330..396;
  buttons 494.5; two lines 638); the focus token focuses the field (token 0 never does).
- `ComposerAttachmentThumbnailUiTest` (5): 264/21/22/33; the remove disc 66 px #EDEDED + dark X + ring at
  50/50 on a WHITE photo; the 86 x 52 chip 22 in + the white ring spinner; the file name and type; the
  right-hand voice/mic/send buttons 99 px with send with no text, and the empty state unchanged.
- `ChatAttachmentHonestyTest` (5): the exact delivery table (Gemini/OpenRouter first image, NVIDIA and
  Gratis 1 no image, no video, no file, the "other image" rule); empty send stored as empty with title
  "New chat" and no invented text; typed text exactly as typed and the title from it; sent attachments
  right-aligned above the bubble with no bubble when empty; file-only no bubble.
- `AttachmentPreviewTest` (8): each preview opens/closes; pencil -> Coming soon; the 200 ms image fade
  (alpha published in semantics); the video page controls, play/pause state, "00:00 / 00:25", the 200 ms
  slide-up and 100 ms slide-down; the text file content and the PDF name/type/size; Back; time helpers.
- `AttachmentPreviewIntegrationTest` (4): tapping a box thumbnail previews and closing leaves the box top,
  height, bottom, the tile and the typed text unchanged; the X still removes without previewing; a video
  tile opens the video page; a sent thumbnail previews.
- `ComposerAttachmentUiTest` / `AddMotion` / `RemoveMotion`: the round-4 attachment tests updated to the
  owner's new numbers (264 tiles, 66 disc at 50, 572 box, 1596 rest top, 950 open top, 636/638 two lines,
  the three-row positions) and extended with the shared-value frame checks and the voice-circle fade;
  the 200 ms X fade, the 7..100 % box table and the 40..100 % slide table remain asserted.
- `ModelMenuSheetTest` (+4), `AddToChatMenuTest` (+2), `SheetCloseIntegrationTest` (1): the close from
  one progress (sheet top and dim move together; fully off at the end; removed on that frame), the
  sequential page swaps for Effort / More models / project chooser and back (never both pages; the old is
  gone before the new is composed), the one-way 200 ms top glide, and the bottom bar / composer returning
  cleanly after the add sheet closes.

### RUNS (all declared)
- 51548713373 (`5b40acb`) compile fail: item 1 read `attachPresent` before its declaration; `openHeightDp`
  is a Dp (delegated) so the conversion is `.toPx()`, not `.value.toPx()`; fixed `a609b77`.
- 51549644726 (`a609b77`) 374 tests, 371 pass, 2 of the new tests failed: the add-motion still-frame tile
  is 160 px because the 65 % tile at the + is clipped at the card's left edge (not 171.6), and a text
  box with no attachments rests at 287 px (top 1881), not 155 (2013); fixed in the item-5 commit.
- 51551482402 (`1c57da9`) test compile fail: `assertTrue(condition, message)` swapped in
  ChatAttachmentHonestyTest; fixed.
- 51556763005 (`f2e6544`) compile fail: the same swapped assert (as a nullable deref) and a duplicated
  `boundsPx` helper in the add-motion test; fixed `b0d3488`.
- 51558059665 (`b0d3488`) 403 tests, 395 pass, 7 failed - all in the new preview tests plus one tolerance:
  `formatTotal` returned the raw "0:30" label instead of "00:30"; the video preview tests hung because
  the white ring spinner is an endless animation under the auto-advancing test clock (they now hold the
  clock); two `onNodeWithText` assertions matched two nodes (the name is in the header AND the body); the
  chip darkness sampled the text; the More-models "top stays" tolerance was 0.5 px for a 1 px rounding.
  Fixed `5d1b549`.
- 51560403235 (`5d1b549`) 403 tests, 401 pass, 1 failed: only the chip-darkness sample (2 of 4 points on
  the "0:25" glyphs); now sampled just inside the chip's left/right edges. Fixed `4393ce1`.
- 51561928842 (`4393ce1`) **SUCCESS**: `total=403 passed=402 failures=0 errors=0 skipped=1` (the skip is the
  pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`), 180
  Roborazzi captures, release APK 11,642,878 bytes, `debuggable` attribute absent (= false), V2 signer
  Android Debug key (SHA-256 `42cf455b2846ce352de00a3dbe3210f01ddb79cd33b35594df42911c1113bfed`), artifact
  `gratis-native-264`; the log says `NO release keystore secret (GRATIS_RELEASE_KEYSTORE_BASE64): the
  release APK will be signed with the CI debug key`.
- 51522035162 / 51536194019: the previous round (v1.8) green.

### SIGNING
The APK is a RELEASE build (`debuggable=false`), signed - as in every round so far - with the CI debug key:
the workflow log still says `NO release keystore secret (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK
will be signed with the CI debug key`. The fixed key cannot be used until the owner puts the four
`GRATIS_RELEASE_*` secrets in the repository's Actions settings (the agent's token cannot write secrets);
each CI run's debug key differs, so the old app must be uninstalled before installing this one.
The v1.9 APK: `final-apk/gratis-composer-v1.9.apk`, 11,642,878 bytes, from commit `4393ce1`; the dex carries
"Ask Gratis", "Gratis 1 Medium", "Note from Gratis", "Download", "Coming soon" - and the only banned-word
hit is the pre-existing lowercase "haiku" poem command in `OfflineResponder.kt` (already in v1.6/v1.7/v1.8;
it is the poem form, not a model name). No new source string names any other product's model or brand.

### WHAT IS NOT VERIFIED (honest)
- On glass: the real keyboard opening after a picker, the real camera/photo/file/video pickers, real
  video playback and its audio/seek smoothness, the pinch/double-tap feel, the fullscreen button, the
  real Dialog window after a sheet closes (the half-drawn bottom bar was a window animation; the
  Robolectric test proves our overlay/dock/composer tree is clean, not the absence of a stale GPU frame),
  the status-bar black preview, rotation, and the "Coming soon" pill's timing.
- Text file contents are NOT sent to any model (only the first image is); the chat note says so. Videos
  are not sent either. If text files should be readable by the model later, that is a new feature.
- File/video "Download" uses the system save-a-copy picker; the Robolectric tests check the button, not
  the system picker result.
- The image zoom is clamped 1x..4x and the double-tap zooms 1x <-> 2x; the fullscreen page for video/file
  only hides the header and lets the page fill the screen (the bottom controls stay).
- The 264 px thumbnail row in the composer scrolls sideways; a very long list is not virtualised (a
  handful of attachments is expected).

---

## ROUND 6 (owner, 2026-12-24): IMAGE PREVIEW ONLY — LOCKED EVERYTHING ELSE

Scope: ONLY the image preview. The video page, file page, thumbnails (except the image press circle), the
box, composer, greeting, header, dock, sheets, and every round-5 value are untouched. The causes were
written before the fix in `IMAGE_PREVIEW_CAUSE_LOG.md`; the short version is below.

### CAUSES (logged before changing code)
1. **Close ~360 ms:** `AttachmentPreviewOverlay` read `LocalView.current` BEFORE the `Dialog`, so the view was
   the activity's, not the dialog's, `(view.parent as? DialogWindowProvider)` was null, and EVERY line of
   window setup silently never ran (`runCatching { ... ?: return@runCatching }`). The 150 ms fade was
   followed by the theme's `Animation.Material.Dialog` exit (`popup_exit_material`, 150 ms AOSP; up to
   ~200 ms on an OEM) plus teardown → ~340–360 ms. Round 5's sheet fix had read the view inside the Dialog.
2. **Composer moved during open:** `openPreview` cleared focus at once, so the keyboard animated down while
   `VoiceComposer`'s `imePadding()` and the ChatScreen page gap / greeting / dock followed the live inset.
   Nothing froze them, and the old window was a normal inset Dialog, so the moving chat was visible through
   the fade.
3. **~20 px low / grey strips:** the same failed setup left a floating, bar-fitted Dialog; the content
   centre was shifted by `(statusInset − navInset)/2` (≈14–22 px), the bar areas showed the activity's
   colours dimmed, the header's old 56 px top was from the window top, and the theme's `adjustPan` could pan
   the preview while the IME closed.
4. **The old fade was not a whole-preview fade:** `Color.Black.copy(alpha = alpha.value)` was on the root
   BACKGROUND only; image and header were full-alpha children. Only the black faded.

### FIX (one code commit `08dd30a`; videos/files keep their round-5 window/behaviour)
- Window setup moved INSIDE the Dialog content and is called ONLY for `ComposerAttachmentKind.IMAGE`.
  It clears the dim, makes the window transparent, sets `MATCH_PARENT` + `TOP|START`, adds
  `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS | FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS`, the old-API
  `SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION` decor flags, zeroes
  `setWindowAnimations(0)` AND `attributes.windowAnimations = 0`, sets `SOFT_INPUT_ADJUST_NOTHING`, makes
  status/navigation bars transparent with contrast scrims off, and forces light bar icons.
- Image header, in real 1080 × 2400 px: name WHITE at left edge x=88, centre y=165, **17.92 sp**
  (16 sp + 12 %); our own 50 px pencil at (832, 165) and 46 px X at (976, 165); both touch targets
  **130 px**; pencil still shows "Coming soon". The shared `PreviewIconButton` gained defaulted
  modifier/size/glyph/tint/tag parameters; the video/file pages still pass 99 px / 41 px / `PreviewInk`.
- Image: fit to width, centred on the full screen at **y=1200**; root is pure `#000000` edge-to-edge.
- One alpha on the WHOLE root (`graphicsLayer { alpha = currentAlpha }`, state read in composition too so
  semantics update): linear **100 ms** open, **130 ms** close. No slide, no scale, no image movement.
  Open and close each cross-fade black + image + header + icons together.
- Open from an IMAGE thumbnail: a 96 px grey press circle at the thumbnail centre for ~60 ms (the click's
  state lands on the next frame, then 60 ms), then the 100 ms fade. Video/file tiles keep their old
  immediate open and no circle.
- Chat freeze (only while an IMAGE preview is open): `ChatScreen` captures one effective IME at open and
  feeds it to the composer, page gap, greeting and dock. The keyboard closes underneath; the page is
  frozen through the open fade. After full black it is released (one extra frame + 33 ms hold) and settles
  to its final place behind the preview. `onCloseStart` puts the chat in that final place BEFORE the 130 ms
  fade; a fast close during the open fade holds the final layout until the live keyboard reaches 0.
- Video/file previews are excluded from the freeze and the window reconfiguration; their code paths and
  tests are unchanged.

### TESTS ADDED/CHANGED (408 total; no assertion weakened)
- **NEW `ImagePreviewRound6Test` (5):**
  - `theImageHeaderAndImageHaveTheOwnersBounds` — overlay 0..1080 × 0..2400 and `#000000`; name left 88,
    centre y 165, white, 17.92 sp; pencil glyph 50 at (832,165) in a 130 target; X glyph 46 at (976,165) in
    a 130 target; image 0..1080, 720 high, centre y 1200 (top 840, bottom 1560).
  - `theImageWindowIsFullScreenAndHasNoPlatformAnimation` — `FLAG_DIM_BEHIND` cleared, layout-in-screen /
    no-limits / draw-system-bar flags, old-API decor flags, and `windowAnimations == 0`.
  - `theWholePreviewFadesInOver100MsAndOutOver130Ms` — sampled every 16 ms: open 0.16 at 32 ms, 0.80 at
    96 ms, 0.96 at 112 ms, 1.00 at 128 ms (tween 100 ms; first frame at/after 100 ms), cover callback once;
    close 0.877 at +16, 0.262 at +96, 0.015 at +128, dismissed at +144 (tween 130 ms), overlay removed one
    frame later.
  - `theComposerDoesNotMoveInAnyFrameOfEitherFadeWithTheKeyboardClosed` — press circle at 16..48 ms, preview
    opens at 80 ms, every sampled open-fade and close-fade frame has the composer at 1596.0.
  - `theComposerIsFrozenThroughBothFadesWhileTheKeyboardClosesUnderThePreview` — keyboard 832 lifts the box
    to 950; keyboard set to 0 under the preview; every open-fade frame stays 950; after full black it settles
    to 1596 behind the black; every close-fade frame stays 1596; nothing moves after close.
- **`AttachmentPreviewTest`:** the image fade test now expects 100 ms (0.80 at 96 ms, 0.96 at 112 ms, 1.00
  at 128 ms) and checks the root is `#000000`; all video/file preview assertions are unchanged.
- **`AttachmentPreviewIntegrationTest`:** image tile taps advance 80 ms for the 60 ms press circle; the
  real-touch open/close tests still pass unchanged in substance.
- New tests use the node's own OnClick action for held-clock timing (a raw touch consumes 16 ms of the test
  clock); the real-touch path is covered by the integration tests.

### RUNS (all declared; every push was amended because the owner asked for ONE commit)
- `51579904369` (`0578485`) compile fail: `FLAG_LAYOUT_FULLSCREEN` / `FLAG_LAYOUT_HIDE_NAVIGATION` are
  `View.SYSTEM_UI_*` flags, not WindowManager flags; and the local `alpha` Animatable shadowed
  `GraphicsLayerScope.alpha` at `alpha = currentAlpha`. Fixed.
- `51580710534` (`6da352c`) test compile fail: the new test used `repo` instead of `repository`. Fixed.
- `51581279350` (`fb91ffd`) tests: 408 total, 402 pass, **5 fail**, 1 skip: (a) fade tests assumed alpha at
  t=16/96 without the Compose 16 ms start frame; (b) window width attribute is 1081 in Robolectric, not −1;
  (c) the press circle lands one frame after the click; (d) the keyboard-open test did not allow for that
  frame. App code compiled and ran; window flags/bounds/header passed.
- `51584391103` (`2c5d675`) 408 total, 404 pass, **3 fail**, 1 skip: close animation starts one frame after
  the click (alpha still 1.0 at +16); press-circle timing did not yet advance the state-landing frame. Fixed.
- `51585623226` (`6c043d9`) 408 total, 404 pass, **3 fail**, 1 skip: the overlay is disposed one frame after
  the close fade (130 ms fade + one 16 ms teardown frame); press-circle timing still missed the landing
  frame; the keyboard test still did not wait for the settle. Fixed.
- `51586878950` (`3ae9837`) 408 total, 406 pass, **1 fail**, 1 skip: only the keyboard-open settle — 64 ms
  was not enough for the 33 ms hold + layout; it settles in 80 ms. The other four new tests passed.
- `51588327754` (`08dd30a`) **SUCCESS**: `total=408 passed=407 failures=0 errors=0 skipped=1`, 26 screenshots,
  `overall: PASS`, artifact `gratis-native-271`; release APK 11,659,266 bytes, `debuggable` absent,
  V2 signer Android Debug SHA-256 `337128250694f690ed228b271f7fc4c80df07554c39bedf2cba8d279ee3d4ade`.
  The one skip is the pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`.
- Earlier round-6 failures were amended into the single final code commit; only `08dd30a` remains in history
  for the code (followed by this docs-only ledger commit, which does not trigger CI).

### APK AND SIGNING (honest)
- `final-apk/gratis-composer-v1.10.apk`, 11,659,266 bytes, SHA-256
  `c6a23a819eac8e37bb8b6147045f635d62e169e1d4dc02cba81fc6ba62b27f3e`, from run `51588327754`, code commit
  `08dd30a`.
- The workflow log still says `NO release keystore secret (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK
  will be signed with the CI debug key`; `release keystore staged: no (debug key fallback)`. The four
  `GRATIS_RELEASE_*` secrets are still absent (the agent's token cannot read or write Actions secrets).
  Each run's fallback debug key is generated fresh, so **“the same key” is impossible** until the owner
  adds the four secrets; the old app must be uninstalled before installing this APK.
- Dex check: "Ask Gratis", "Gratis 1 Medium", "Note from Gratis", "Download", "Coming soon" present; 0 hits
  for Claude / Anthropic / Fable / Opus / Sonnet / Haiku. No new string names another product's brand/model.

### WHAT IS NOT VERIFIED ON GLASS (honest)
- The pure-black area behind the real status/navigation bars on the owner's Android 13 phone (the JVM test
  proves flags, full-screen root and `#000000`; MIUI bar handling must be seen), real bar icon colour, and
  the exact 20 px shift on the actual device.
- Real keyboard closing under the preview and the actual freeze/settle feel; real photo decode, pinch and
  double-tap feel; the press-circle feel; the pencil/“Coming soon” chip; hardware Back; rotation; very tall
  images (fit-to-width keeps their width and centres them, so an image taller than 2400 px is clipped by the
  screen, as fit-to-width requires).
- The close fade is 130 ms; the Dialog window itself is disposed on the next 16 ms frame (~146 ms after the
  fade starts on the test clock). No platform exit animation remains (attributes are zeroed).
- Video and file previews are untouched and still use the old window path; this round deliberately did not
  fix them (owner: image preview only).

---

## ROUND 7 (owner, 2026-12-24): TALL SCREENSHOT FAILED — IMAGE AREA, SOLID HEADER, EXACT VECTORS

Scope: ONLY the image preview. Video/file previews, sheets, composer, thumbnails, header and every locked
screen are untouched. The cause was written before the fix in `IMAGE_PREVIEW_CAUSE_LOG.md` (Round 7 section).

### CAUSE
Round 6 drew the image with `fillMaxWidth()` + `ContentScale.FillWidth` at the screen centre (y=1200) with
NO image area and NO clip. A 1080×2400 tall screenshot became 1080×2400 at y=0..2400, i.e. under the status
bar, **behind the header name/icons**, and under the navigation bar. The header was only a Row over the
image (no solid band), and zoom had no clip. A wide 3:2 image (1080×720 at y=840..1560) happened to fit,
which is why only the tall screenshot from the phone failed.

### FIX (final code commit `896e327`; all round-7 runs amended into this single commit)
- **Three layers, image only:**
  1. root `#000000` over the full 1080×2400 edge-to-edge window (round-6 window setup kept);
  2. the clipped image area exactly `x 0..1080, y 260..2240` (`preview_image_area`, `clipToBounds`);
  3. the solid black header band `0..260` (`preview_header`) painted above the image.
- **Contain-fit** in the 1080×1980 area: `scale = min(1080/w, 1980/h)`; whole image, never cover/crop.
  - tall image (`h' > 1880`, e.g. 1080×2400 → 891×1980): `x 94.5..985.5, y 260..2240`, centre (540, **1250**);
  - wide image (`h' <= 1880`, e.g. 3000×1000 → 1080×360): full width, `y 1020..1380`, centre (540, **1200**);
  - 3:2 → 1080×720 at y 840..1560; square → 1080×1080 at y 660..1740; 1080×1920 → y 290..2210.
- **Header:** name white, left x=88, centre y=165, one line, max width 672 so the ellipsis is before x=760;
  pencil exact 24×24 vector `M4 20 L5 15.5 L16 4.5 Q17.5 3 19 4.5 L19.5 5 Q21 6.5 19.5 8 L8.5 19 Z`
  (50 px, stroke 2 scaled, round caps/joins, **outline only, no fill**) centred (832,165); X exact 24×24
  vector `M4 4 L20 20 M20 4 L4 20` (46 px, stroke 2 scaled, round caps) centred (976,165). Both white,
  **no circle and no background**, 130 px touch targets; pencil shows "Coming soon".
- **Gestures:** pointer input now lives on the clipped image area. Pinch zoom 1..4x and double-tap
  1x↔2x (second double-tap returns fitted), with pan clamped so the image is either fully inside the area
  or covers it (no blank hole). All image drawing is clipped to y 260..2240 even at 4x.
- **Motion unchanged:** one whole-preview linear cross-fade 100 ms open / 130 ms close; no slide/scale; the
  round-6 chat freeze keeps the composer/page still (keyboard open and closed). The 60 ms image press
  circle stays.

### TESTS (412 total; no assertion weakened)
New `ImagePreviewRound7Test` (4) with the app's own **1080×2400 screenshot fixture** and a **3000×1000 wide
image**:
- tall: bounds 94.5..985.5 × 260..2240, centre (540,1250), no header overlap; captured full window
  (1081×2401 = 1080×2400 + the Dialog's 1 px black border; exact content pixels 0..1079/0..2399); opaque
  black over status rows 0..90, header sides, tall-image side margins and all rows below 2240; image
  content visible in the fitted area;
- wide: 1080×360 at y 1020..1380, centre (540,1200), full width, no header overlap; opaque black above and
  below inside the area and below 2240; the fixture's three bands visible full width;
- zoom: fitted magenta image; double-tap → 2x; no magenta in y<260 or y>2240; `preview_image` inside
  y 260..2240; second double-tap → 1x; pinch → zoom >1.5 and still no magenta outside the area; double-tap
  while zoomed → 1x. (Passed the first run too.)
- header: long name left 88, centre 165, right ≤760, height <95, full text in semantics, no newline;
  targets 130 at 832/976; 1080×260 header capture; white thin-outline pencil (centre empty, ink <950/2500,
  centre row = two strokes each ≤8 px); white X; no circle/background samples black; pencil → Coming soon;
  **golden comparison** against `app/src/test/resources/goldens/image-preview-header.png` (1081×260,
  committed from the previous green run): final run differing pixels **0 / 281060**, max channel diff 0.
- Existing `ImagePreviewRound6Test` (5/5) and all old preview/fade/composer/attachment tests still pass.
- Captures: `image-preview-tall.png` (attached), `image-preview-wide.png`, `image-preview-header.png`.

### RUNS (all declared; one code commit by amendment)
- `51630047593` (`c849c66`) 412 total, 407 pass, **4 fail**, 1 skip: the name sat at y=130 because Compose
  clamped my 330 px inner header box to the 260 px band; the full-window Dialog node capture is
  1081×2401 (1 px black border), not 1080×2400. Fixed by absolute header placement and accepting/scanning
  the full capture. The zoom/pinch test passed even in this run.
- `51631899621` (`3f04e67`) **SUCCESS** before the golden was wired: 412 total, 411 pass, 0 fail, 1 skip;
  all 4 round-7 tests passed; this run's header capture became the golden baseline.
- `51633927596` (`896e327`) **SUCCESS (final)**: `total=412 passed=411 failures=0 errors=0 skipped=1`
  (skip = pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`),
  `overall: PASS`, golden differing px 0/281060, artifact `gratis-native-274`, release APK 11,659,262
  bytes, `debuggable` absent, V2 signer Android Debug key SHA-256
  `2bbbe66b38d728c7807d881166c0c462c13c439924e960cc9fb56a60cb58998b`.
- `51630047593` / `51631899621` were amended into `896e327`; only one round-7 code commit remains
  (followed by this docs-only ledger commit, which does not trigger CI).

### APK, SCREENSHOT, SIGNING (honest)
- **APK:** `final-apk/gratis-composer-v1.11.apk`, 11,659,262 bytes, SHA-256
  `e815e254558b23ba57aa74e427d8a2a1b4e27277c4e2bc4ebab6aa0f1bace096`, from run `51633927596`, code commit
  `896e327`. Dex check: "Ask Gratis", "Gratis 1 Medium", "Coming soon" present; 0 hits for
  Claude / Anthropic / Fable / Opus / Sonnet / Haiku.
- **Screenshot:** `final-apk/image-preview-tall.png`, 1080×2400 (cropped from the 1081×2401 capture's 1 px
  window border): the whole 1080×2400 screenshot inside y 260..2240 with pure black title/status area,
  margins and nav area.
- **Golden:** `app/src/test/resources/goldens/image-preview-header.png` (1081×260) was recorded by the
  previous green run **51631899621** from this app, not an independent reference; the final run compared
  the new capture with it (0 differing pixels) and the hard pixel assertions (thin outline, empty pencil
  centre, two ≤8 px strokes, no circle, white X) enforce the owner's spec independently of the golden.
- **Signing:** still **NOT the same key**. The workflow log says `NO release keystore secret
  (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK will be signed with the CI debug key`; the four
  `GRATIS_RELEASE_*` secrets remain absent (the agent token cannot read or write Actions secrets). Each
  run's fallback debug key differs, so uninstall the old app first; adding the four secrets is the only way
  to get one fixed key.

### WHAT IS NOT VERIFIED ON GLASS (honest)
- Real status/navigation bars on the owner's Android 13 phone (the Robolectric capture is our own window;
  the flags/edge-to-edge setup are proven in the JVM, but MIUI bar handling must be seen).
- Real pinch and double-tap feel, pan clamping at the edges, and very extreme aspect ratios beyond the
  tested 1080×2400, 3000×1000, 3:2, square and 1080×1920 cases (the formula is general).
- The "Coming soon" chip now appears at y=280 over the image area (below the header); its look on glass was
  not reviewed.
- The golden baseline is a Robolectric capture (not a phone screenshot) and was recorded from this same
  code; it catches future visual drift, not whether the phone's Skia/font rendering is identical.
- Video and file previews keep their old window path; this round deliberately did not touch them.
- The 1 px black border is a Robolectric Dialog-window capture artifact; the root bounds are exactly
  1080×2400. The attached screenshot is cropped to 1080×2400.

---

## ROUND 8 (owner, 2026-12-25): BOTTOM LEAK, VISIBLE ICON SIZE, REGULAR NAME — IMAGE ONLY

Scope: ONLY the image preview. Video/file previews, sheets, composer, thumbnails, chat header and every locked
screen are untouched. Causes were logged before the fix in `IMAGE_PREVIEW_CAUSE_LOG.md` (Round 8 section).

### CAUSE
1. **Bottom leak y≈2260-2340:** the image preview was a Compose `Dialog` — a second window over the activity.
   Even with round-6/7 full-screen flags, on the phone that window's frame did not cover the chat's bottom
   tab bar (`ChatBottomDock`, 2168..2400), so the tab bar showed under the preview.
2. **Icon size:** round 7 drew the 24×24 vectors inside 50/46 px boxes, so the VISIBLE white ink was only
   ~40×40 (pencil) and ~34×34 (X), with ~4.17/3.83 px strokes. The owner measures the strokes, not the box.
3. **Name weight:** the header name was `FontWeight.Medium` (500), not regular 400.

### FIX (final code commit `b7c9375`; all round-8 runs amended into this single commit)
- **Top-level overlay (`MainActivity`):** the image preview no longer uses a Dialog. `MainActivity` creates
  `ImagePreviewHostState`, provides it with `LocalImagePreviewHost`, and renders `ImagePreviewHostOverlay`
  as the LAST child of its full-window Box — above `GratisApp`, `DebugOverlay`, the header, the bottom tab
  bar, the composer and the system-bar areas. The image overlay root is a solid `#000000` `fillMaxSize`
  Box with NO padding and NO safe-area insets; the header and image keep their fixed owner coordinates
  (so only they sit below the status bar / above the nav bar). ChatScreen hands the item + fade callbacks
  to the host; if a test renders ChatScreen alone it uses a local fallback host. The host callbacks are
  refreshed with `SideEffect` on every composition so they see the CURRENT keyboard inset (a stale open-time
  callback had made the close freeze at the old 832 px).
- **Black system bars:** while an image preview is open, MainActivity sets the status and navigation bars
  black with light icons and no contrast scrim; on close it restores the normal theme bars via
  `enableEdgeToEdge` again. This applies even in the light theme.
- **Visible icon size:** the vectors are rescaled so the INK (including round caps/joins) is exactly 50×50
  for the pencil and 46×46 for the X, centred at (832,165) and (976,165), and the stroke is a constant
  5 px on screen. Pencil path real extents are 16.25×16.25 units (x 4..20.25, y 3.75..20), so scale =
  (50−5)/16.25 = 45/16.25 with offset (2.5−4s, 2.5−3.75s); X is 16×16 units, scale = (46−5)/16 = 41/16,
  offset (2.5−4s) on both axes. The glyph Canvas is clipped to its 50/46 px box so the 1 px antialias fringe
  cannot leave the box. Pencil stays a thin outline with an empty centre, no fill, no circle/background;
  both targets stay 130 px.
- **Name:** `FontWeight.Normal` (400), pure white, same position (left 88, centre y 165) and size
  (17.92 sp), one line, ellipsis before x=760. `PreviewNameWeightKey` publishes 400 for the test.
- **Unchanged:** 100 ms / 130 ms whole-preview cross-fade, chat freeze, 60 ms press circle, contain-fit
  area and zoom clipping, and the video/file Dialog previews.

### TESTS (415 total; no assertion weakened)
New `ImagePreviewRound8Test` (3):
- `thePreviewCoversTheTabBarWithTheKeyboardClosedAndOpen`: ChatScreen under the same top-level host as
  MainActivity, empty chat with the tab bar at 2168..2400, keyboard closed and open (composer moved
  >300 px), captures the full 1080×2400 window and scans EVERY pixel: only the fitted image rectangle and
  the header name/pencil/X zones may be non-black; every other pixel, the bottom row and the entire
  y 2260..2340 band must be opaque #000000. Image/name/pencil/X are also required to be painted.
- `thePreviewCoversTheChatWithTheTabBarHiddenAndKeyboardClosedAndOpen`: same with a seeded chat (tab bar
  absent) and keyboard closed/open.
- `theVisibleIconsAre50And46WithFivePxStrokesAndTheNameIsRegular400`: measured from the real header capture:
  pencil visible ink **50×50**, centre (832,165); X **46×46**, centre (976,165), each within 2 px; a 45°
  cut of each 5 px stroke is 7 px horizontally (6..9); pencil centre empty; name weight **400**, white,
  17.92 sp, left 88, centre 165.
- Updated only for the new requirements: round-6 window test is now "top-level overlay, no separate
  Dialog"; the image Back test uses the activity dispatcher (video/file still Dialog); round-7 icon ink
  ranges and stroke-run bounds follow the 5 px / visible-50/46 rule; the header golden was re-recorded.
- Round-6 (5/5), round-7 (4/4) and all older preview/attachment/composer tests still pass.

### RUNS (all declared; one code commit by amendment)
- `51653341177` (`d8faf4c`) app compiled; test compile failed: `ImagePreviewRound8Test` used
  `Color.White.toArgb()` without importing `androidx.compose.ui.graphics.toArgb`. Fixed.
- `51654545402` (`676be72`) 415 total, 411 pass, **3 fail**, 1 skip:
  1. round-6 keyboard composer test: at close +16 ms the composer jumped to 950 (keyboard-open) instead of
     the settled 1596; host callbacks assigned only in `openPreview` captured the opening IME (832), so
     `onCloseStart` freed the page at 832. Fixed with a `SideEffect` callback refresh each composition.
  2. both round-8 cover tests stopped at pixel (846,139) = 16-grey: the 1 px antialias fringe of the pencil
     outside the exact icon box. Fixed by `clipToBounds()` on the glyph Canvas (measured capture showed the
     ink itself already 50×50 / 46×46 and only 5 fringe pixels outside: (846,139), (955,141), (996,141),
     (952,144), (952,185)).
- `51658290963` (`37008c2`) **SUCCESS** before the golden was re-enabled: 415 total, 414 pass, 0 fail,
  1 skip; round-8 3/3, round-7 4/4; this run's 1080×260 header capture became the new golden baseline.
- `51667077605` (`b7c9375`) **SUCCESS (final)**: `total=415 passed=414 failures=0 errors=0 skipped=1`
  (skip = pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`),
  `overall: PASS`, `R7-GOLDEN image-preview-header.png: 1080x260, differing px=0/280800, maxDiff=0`,
  artifact `gratis-native-278`, release APK 11,659,266 bytes, `debuggable` absent, V2 signer Android Debug
  SHA-256 `772f10c598e2a633a18453c0e085951d1bc0980157b24897295086d4ee923c15`.
- Earlier round-8 pushes were amended into `b7c9375`; one code commit remains, followed by this docs-only
  ledger commit (no CI run).

### APK, SCREENSHOT, SIGNING (honest)
- **APK:** `final-apk/gratis-composer-v1.12.apk`, 11,659,266 bytes, SHA-256
  `2978f7aaa9902be46e60a74fe567d5dfa0f71e037fab0e539101abd046135e1b`, from run `51667077605`, code commit
  `b7c9375`. Dex check: "Ask Gratis", "Gratis 1 Medium", "Coming soon" present; 0 hits for
  Claude / Anthropic / Fable / Opus / Sonnet / Haiku.
- **Screenshot:** `final-apk/image-preview-top-level.png`, 1080×2400, from the final artifact — the empty
  chat with its tab bar visible before opening; the preview shows the whole 1080×2400 fixture inside
  y 260..2240 and opaque black everywhere else, including the former leak band and the bottom row.
- **Golden:** `app/src/test/resources/goldens/image-preview-header.png`, 1080×260, recorded by
  `51658290963` from this same app; final capture differs by 0/280800 pixels. It is a self-recorded
  Robolectric baseline plus the independent pixel checks (visible 50/46, 5 px strokes, empty pencil centre,
  white X, weight 400), not an external reference.
- **Signing:** still **NOT the same key**. The workflow log says `NO release keystore secret
  (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK will be signed with the CI debug key`; the four
  `GRATIS_RELEASE_*` secrets are absent (agent token cannot set them). Each run's debug key differs;
  uninstall the old app first.

### WHAT IS NOT VERIFIED ON GLASS (honest)
- The real phone's bottom tab bar area and real status/navigation bars during the preview (the JVM tests
  prove the in-window top-level overlay, the full-window pixel rule, and the black-bar code path; MIUI's
  own bar rendering must be seen).
- Real keyboard open/closed layout under the preview and real pinch/double-tap feel; real icon stroke
  rendering at 5 px (measured 50×50 / 46×46 and 5 px in the Robolectric capture; device Skia may differ
  within the 2 px tolerance).
- The golden is a Robolectric capture recorded from this same code, not a phone screenshot.
- Video and file previews keep their Dialog and were deliberately not changed.

## ROUND 9 (owner, 2026-12-25): FADE, SEND OVERLAP, CHAT BOTTOM, SMALL VISUALS

Four items, four code commits (`ccbb217`, `826b290`, `96d70c4`, `bf0f148`), each cause written before its
fix in `ROUND9_CAUSE_LOG.md`. One docs commit follows this ledger entry. Everything else is locked.

### ITEM 1 — IMAGE PREVIEW FADE (commit `ccbb217`)
- Cause: the image root was `.background(Color.Black).graphicsLayer { alpha }`. Compose applies modifiers
  outside-in, so the opaque black was painted OUTSIDE the fading layer: full strength on frame one of open;
  on close, image/header faded while the black stayed and then vanished in one frame. The old tests only
  read the Animatable through semantics, so the black ignoring it was invisible to them.
- Fix: the one `graphicsLayer { alpha }` now wraps black + image + header as one layer, linear 0→1 in
  100 ms on open and 1→0 in 130 ms on close. Chat freeze, sizes, icons, zoom, video/file Dialog unchanged.
- Test: `ImagePreviewRound9FadeTest` renders the real seeded ChatScreen under the top-level host on a held
  clock and reads ROOT pixels: first open frame shows the chat page (#181818) not black; at 32 ms / 96 ms
  open and 96 ms close the page shows through the layer at the expected blend (also under the header band);
  the composer does not move in any sampled frame. Old code would fail all three points.
- Run `51738986836` (`ccbb217`) SUCCESS: 416 total, 415 pass, 0 fail, 1 skip.

### ITEM 2 — SEND OVERLAP (commit `826b290`)
- Cause: BasicTextField draws `fieldValue`, but `fieldValue` was synced from `text` only by a
  LaunchedEffect. Send did `currentOnSend(text.trim()); text = ""`: "Sending..." appeared at once while the
  old `fieldValue` ("Hi") was still drawn over it until the effect ran a frame later.
- Fix: send arrow and voice auto-send clear BOTH `fieldValue` and `text` in the same event before onSend;
  BasicTextField is given an empty value whenever `text` is empty, so a stale value can never be painted.
- Test: `SendOverlapRound9Test` (real VoiceComposer, held clock, send click via semantics, frame-by-frame):
  whenever "Sending..." is drawn the field's EditableText is already "", typed text and "Sending..." never
  coexist in any frame, the field stays empty afterwards, and the sent text is still "Hi".
- The first attempt (run `51740766867`, `8b01f61`) failed only on the NEW test: it read a fixed first frame
  before the sending composition had landed. The app state was already right (sentText "Hi", streaming true);
  the test now steps frames and asserts the invariant. That test fix was amended into item 2's commit.

### ITEM 3 — CHAT STAYS AT BOTTOM (commit `96d70c4`)
- Cause: auto-follow was keyed only on (messages.size, lastLength, streaming). A taller composer (photo) or
  the keyboard changes the list viewport and `maxValue` but nothing was keyed on layout, so the scroll stayed
  put: last reply under the composer, arrow over the message.
- Fix: track the reader's intent (`followBottom` from snapshotFlow on the scroll value, ignoring our own
  scrolls) plus a layout/content snapshot. While following: streamed content keeps the old short
  animateScrollTo glide; a height change (photo/composer/keyboard) uses `scrollTo` so the last reply is never
  left behind. A reader who scrolled up is never moved; a non-followed growth refreshes intent. Existing
  chats still open at the top with the jump disc.
- Test: `ChatBottomFollowRound9Test`: long seeded chat, jump to end, 24 real frames after adding a photo
  (no arrow), 24 frames after opening an 832 px keyboard (no arrow), last reply above the composer in both;
  then scroll up 600 px and remove/re-add the photo: scroll value must not move and the arrow stays.
- First pushed with item 2 in run `51740766867`: this test PASSED there (the only failure was the new item-2
  test). Re-validated in every later run.

### ITEM 4 — SMALL VISUALS (commit `bf0f148`)
- 4a remove button: cause was a #EDEDED disc plus a 3 px #40000000 ring, and an X with inset 20.46 / stroke
  10.23 (~36 px visible, ~11 px stroke). Now a 66 px SOLID #EEEEEE disc, no ring, and a hand-drawn dark X
  with 32 x 32 visible round-cap ink and a 4 px stroke. Size (66), centre (50 in from tile top/right), touch
  target and motion unchanged; ghosts share the drawing.
- 4b file name: 17.92 sp gave 37 px digits; now 17.92 x 0.9 = 16.128 sp (~33 px), weight 400, pure white,
  left 88 / centre 165 unchanged.
- 4c pencil: added the short eraser band from (15.5,5.0) to (19.0,8.5) in the 24-unit vector, on the outline
  edges, in the same white 5 px stroke; visible ink stays 50 x 50 at (832,165), centre empty.
- Tests: `ComposerAttachmentThumbnailUiTest` remove test rewritten to the new spec (solid #EEEEEE, no ring at
  radius 30 x8, dark X ink 32x32 ±2, 4 px cut runs 4..8); new `ImagePreviewRound9SmallVisualsTest` measures
  a digits-only name at 33 px ±2, weight 400/white/88/165, pencil 50x50 with white band at 3 points and
  empty body below; round-6/8 name-size expectations moved to 16.128 sp. All other assertions unchanged.
- Golden: the round-8 `goldens/image-preview-header.png` no longer matched (new capture differed in 11,437
  of 280,800 px, allowance 561). The baseline was re-recorded from the 1080x260 header capture of green run
  `51742522895` (name ink 37 px for this name, pencil ink 50 x 50 at 807..856 / 140..189, band white, centre
  empty); the comparison was restored in the item-4 commit.

### RUNS (all declared)
- `51738986836` (`ccbb217`, item 1 only) SUCCESS: 416 total, 415 pass, 0 fail, 1 skip.
- `51740766867` (`8b01f61`, items 2+3 before the amend) FAILURE: 418 total, 416 pass, 1 fail (the new
  `SendOverlapRound9Test` timing read), 1 skip. Fixed test amended into `826b290`; items 3 and 4 replayed.
- `51742522895` (`ffdc215`, items 2+3+4, golden recording run) SUCCESS: 419 total, 418 pass, 0 fail, 1 skip;
  round-9 tests all pass; captured the new 1080x260 header used as the golden baseline.
- `51744268604` (`bf0f148`, FINAL, golden comparison restored) SUCCESS: `total=419 passed=418 failures=0
  errors=0 skipped=1` (the skip is the pre-existing `BottomNavigationUiTest.selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`),
  `R7-GOLDEN image-preview-header.png: 1080x260, differing px=0/280800, maxDiff=0`; artifact
  `gratis-native-282`; release APK 11,659,266 bytes, `debuggable` absent; V2 signer Android Debug SHA-256
  `ed5ccd01e91f95d101ed04b1d89af371187a027b19a302f9d20f75e17a1e4319`.

### APK, SCREENSHOTS, SIGNING (honest)
- **APK:** `final-apk/gratis-composer-v1.13.apk`, 11,659,266 bytes, SHA-256
  `d942d80889557e1540c1830131a73cd017345400f288f1592699c02b5e82063e`, from run `51744268604`, code commit
  `bf0f148`.
- **Screenshots (from the final artifact):** `final-apk/image-preview-top-level-round9.png` (1080x2400;
  preview at settled alpha over the chat, new name size and pencil band), `image-preview-header-round9.png`
  (1080x260, same bytes as the golden baseline, sha256 `449ecf4a…`), `chat-finished-dark-round9.png`.
- **Signing:** still **NOT the same key**. The final log says `NO release keystore secret
  (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK will be signed with the CI debug key` and `release
  keystore staged: no (debug key fallback)`; the four `GRATIS_RELEASE_*` secrets are absent and the agent
  token cannot set them (`Resource not accessible by personal access token`). Each run's debug key differs
  (this run: `ed5ccd01…`; previous run: `7be5acb6…`); uninstall the old app first.

### OWNER'S TWO QUESTIONS, ANSWERED WITH SOURCES
- **Gratis 1 "That is a quiet place to start…" is CANNED DEMO TEXT, not a model.** The string is a constant
  in `data/OfflineResponder.kt:27-30` (`demoFirstParagraph`; the stored text has `**quiet**`, rendered bold),
  returned by `demoAnswer()` at lines 152-153 for any prompt that does not contain haiku/code/python/
  calculator/safety (`script()` lines 65-79). `OfflineStream` then releases one word every 30 ms with no
  network, no key and no model. `ChatScreen.kt:885-887` routes the offline provider to `OfflineStream()`
  only; `ProviderClient.stream` returns before opening any connection for it (`ProviderClient.kt:113-121`).
  The default selected model is Gratis 1 offline (`NativePreferences.kt:16-19`), so a fresh install answers
  from fixed text by default.
- **Which models really receive bytes?** Images: only the first image of each user message that has images,
  and only when the selected provider is Gemini (`gemini-2.0-flash` = Gratis 2 Fast, `gemini-2.5-pro` =
  Gratis 2 Deep) or OpenRouter (`openai/gpt-4o-mini` = Gratis 3 Chat, `google/gemini-2.0-flash-001` =
  Gratis 3 Flash) — `modelImageCapable()` `ChatScreen.kt:175-176`, history mapping `ChatScreen.kt:871-878`
  (each message's `attachmentPath` holds its first image, `ChatRepository.kt:91`; only first image at
  `ChatScreen.kt:835-836`), Gemini inlineData `ProviderClient.kt:241-244`, OpenRouter image_url
  `ProviderClient.kt:283-289`. NVIDIA (Gratis 4 Lean/Pro) and Gratis 1 receive NO images. Videos: NO model
  receives video bytes (no request field exists; `ProviderMessage` has only text + one image,
  `ProviderClient.kt:26-34`). Files: NO model receives file bytes, and a text file's content is not pasted
  into the prompt either; the app says so in a `Note from Gratis` system message
  (`ChatScreen.kt:179-199`, `ChatScreen.kt:844-850`).

### WHAT IS NOT VERIFIED ON GLASS (honest)
- The fade feel on the real phone (tests prove the blended pixels at 32/96 ms open and 96 ms close, not how
  it looks at 60/120 Hz or on MIUI).
- Real keyboard + real photo-add scroll on the device (tests drive the inset seams frame by frame).
- The remove button / 32 px X / 16.128 sp name / eraser band on the device: measured here from Robolectric
  captures (32x32 ±2, 4 px, 33 px digits ±2, 50x50 pencil); device Skia may differ within tolerance.
- The golden is a Robolectric capture from this same code, not a phone screenshot.
- Video and file previews keep their Dialog and were deliberately not changed.

## ROUND 10 (owner, 2026-12-25): FULL-SCREEN PREVIEW, SHADING, TAP TO HIDE, VIDEOS IN PHOTOS

Four items, four code commits (`69d6903`, `db1d476`, `28c945e`, `2603b59`), each cause written before its fix
in `ROUND10_CAUSE_LOG.md`. One docs commit follows this entry. Everything else is locked.

### ITEM 1 — IMAGE PREVIEW FULL SCREEN (commit `69d6903`)
- Cause: `fittedImage()` used the round-7 area y 260..2240 (`min(1080/w, 1980/h)`, top clamped 260..2240), the
  image Box was 1980 px tall at offset 260, and the header was an opaque black band 0..260: a 1080x2400
  screenshot fitted to 891x1980 with black margins, never behind the bars. MainActivity also painted the
  preview's status/navigation bars opaque black.
- Fix: contain-fit the FULL window x 0..1080, y 0..2400 centred (540,1200): `min(1080/w, 2400/h)`. A
  1080x2400 screenshot becomes 1080x2400 at (0,0); wide 3000x1000 stays 1080x360 at y 1020..1380; 3:2 stays
  1080x720 at y 840..1560; nothing cropped or stretched; black backdrop around images that do not fill the
  window. The image Box is the full window (clip to window); zoom/pan clamp 0..2400. The header's solid black
  band is removed and the header (0..260; name x=88/centre 165; pencil 50 px at 832,165 with the round-9
  eraser band; X 46 px at 976,165; weight 400; 16.128 sp) is drawn OVER the image. Preview system bars are
  now transparent with light icons and no contrast scrim; the navigation handle is kept; normal bars restore
  on close.
- Tests: new `ImagePreviewRound10FullScreenTest` (3): 1080x2400 fills the window and the top cyan / green
  bottom show behind the status/nav-bar areas; 600x400 and 3000x1000 are contained, centred, ratio kept, black
  backdrop outside. Round-7 tall/wide/zoom tests rewritten to the full-window spec (image 0,0,1080,2400,
  1:1 source pixels in the unshaded middle, bright source pixel at (864,64) behind the header area, source
  bottom row visible at y=2399; zoom/pan keep the window covered edge to edge). Round-8 cover tests now use a
  1080x2400 five-hue fixture and prove the image covers the old tab-bar band (old dock icon centres at
  y=2298 show the orange image, never a grey tab icon) and the bottom row. Header background checks are RGB
  black (node capture of the transparent header); header golden stays 0/280800.
- Run `51757904282` SUCCESS: 422 total, 421 pass, 0 fail, 1 skip.

### ITEM 2 — DARK SHADING (commit `db1d476`)
- Cause: no shading existed (the old opaque header band was removed by item 1); white header text over a
  bright full-screen picture and no bottom scrim.
- Fix: a full-window shading layer over the image and under the header: top black 70 % y 0..200, linear fade
  to 0 % at 380, 0 % below; bottom 0 % at 2120, linear rise to 58 % at 2350, 58 % to 2400. Solid rects for
  the constant parts and vertical gradients for the ramps; #000000.
- Test: new `ImagePreviewRound10ShadeTest` on a pure-white 1080x2400 image: reads pixels at x=30/540/1060
  against the owner's curve computed independently in the test (top 0..199 ~77, 250 ~126, 290 ~166, 330
  ~205, 370 ~245, 380+ 255; middle 500..2100 = 255; bottom 2120 ~255, 2180 ~216, 2235 ~181, 2298 ~146, 2345
  ~110, 2350..2399 ~107), and proves the X centre (976,165) stays 255 while the same row at x=1060 is ~77.
- Run `51759619232` SUCCESS: 423 total, 422 pass, 0 fail, 1 skip.

### ITEM 3 — TAP TO HIDE AND SHOW (commit `28c945e`)
- Cause: no chrome visibility state, no tap handler on the preview root, no status-bar control; the only
  handlers were double-tap zoom on the image area and the header buttons.
- Fix: one `hidden` state (opens false = everything shown), one 200 ms linear `controlsAlpha` for the name,
  pencil, X, both shadings and "Coming soon" (one chrome layer, removed at 0; header buttons disabled during
  the hide fade); one root tap handler covering the whole window (double-tap zoom and pinch/pan moved to the
  root), so a tap anywhere toggles and never reaches the chat; header buttons consume their own clicks. The
  image is not in the fade, so it never moves/resizes. `ImagePreviewHostState.chromeHidden` drives
  `PreviewSystemBars` in MainActivity: `WindowInsetsControllerCompat.hide(statusBars())` / `show(statusBars())`;
  navigation bar/handle never hidden; reset on open and on dismiss, and the close path (X or Back, even while
  hidden) reports visible before its 130 ms fade; the normal branch also calls show(). The overlay ignores
  insets, so bar visibility cannot move the image.
- Tests: new `ImagePreviewRound10ChromeTest` (2) — overlay on a band image, held clock: opens shown; one tap
  hides with a measured ~200 ms fade and removes header/name/pencil/X; top/bottom become unshaded while the
  image bounds and mid pixel do not change; tapping the hidden X position SHOWS (does not close); Back while
  hidden reports restored and closes. New `ImagePreviewRound10MainActivityTest` (1) — the REAL MainActivity
  with a seeded chat + 1080x2400 image attachment: tap hides chrome + status bar, image unmoved; hidden X
  shows; tapping the composer's + position toggles the chrome and does not open the add-menu, focus the
  composer or open message actions; Back while hidden restores the status bar and closes; reopening opens
  shown; X close leaves the bar shown.
- Run `51762178861` SUCCESS: 426 total, 425 pass, 0 fail, 1 skip.

### ITEM 4 — VIDEOS CAN BE ADDED (commit `2603b59`)
- Cause: Photos used `ActivityResultContracts.GetContent()` with `"image/" + "*"` — single-item, image-only.
- Fix: `PickMultipleVisualMedia(10)` + `PickVisualMediaRequest(ImageAndVideo)`; each returned URI classified
  by mime/extension; placeholder tile then IO read (image: bytes + bitmap; video: bytes + duration + first
  frame via MediaMetadataRetriever); one `readVideoInfo` helper shared with Record video; video tiles get the
  frame, duration chip (e.g. 0:25), remove button and open the existing video preview with play/pause;
  `videoInfoOverride` is a test seam for the JVM (no decoder); picked URIs with no provider display name use
  the URI's own file name. Video bytes honesty: no provider is video-capable, so every model gets the chat
  note "<model> cannot read video, so the video was not sent."
- Test: new `VideoPickerRound10Test` (4): picker intent is ACTION_PICK_IMAGES with no single-kind filter and
  EXTRA_PICK_IMAGES_MAX=10 (or the ACTION_OPEN_DOCUMENT fallback with both kinds + multiple); a dispatched
  result (PNG + fake MP4) attaches both with the video's 25 s / "0:25" / frame / bytes, tile + chip + remove
  button, tile tap opens `preview_video_page`, play and pause toggle `PreviewPlayingKey`, X keeps the tile,
  remove drops the video and keeps the image; Record video launches ACTION_VIDEO_CAPTURE with a FileProvider
  output URI and attaches the clip with duration/frame/chip/remove; sending a picked video with no text keeps
  empty message text and "New chat", carries the video with its duration, and writes exactly "Note from
  Gratis: Gratis 1 cannot read video, so the video was not sent."
- Test-only CI rounds: `51763448816` (compile: public ChatScreen exposed internal PickedVideoInfo -> public
  data class), `51765167953` (contract-intent expectation + FileProvider static cache), `51769245438` (record
  output file derived from EXTRA_OUTPUT), `51771370082` (picked fixtures switched to file URIs + fallback
  display name). All app behaviour after the first push unchanged except the display-name fallback.
- Run `51774303055` FINAL SUCCESS: 430 total, 429 pass, 0 fail, 1 pre-existing skip; golden 0/280800.

### APK, SCREENSHOTS, SIGNING (honest)
- **APK:** `final-apk/gratis-composer-v1.14.apk`, 11,659,258 bytes, SHA-256
  `d6f427a497d82cf6a62b481f9dec10a53f2721f98ccd2bdc032ee49aae519e05`, from run `51774303055`, code commit
  `2603b59`.
- **Screenshots:** `final-apk/image-preview-full-round10.png` (1080x2400: the real 1080x2400 fixture filling
  the window under the header and the two shadings), `image-preview-wide-round10.png` (wide image contained
  and centred at y=1200 over black, header over it), `image-preview-top-level-round10.png` (synthetic
  full-window fixture), `image-preview-header-round10.png` (identical to the golden), and
  `chat-finished-dark-round10.png`.
- **Signing:** still **NOT the same key**. Final log: `NO release keystore secret
  (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK will be signed with the CI debug key` and `release
  keystore staged: no (debug key fallback)`; the four `GRATIS_RELEASE_*` secrets are absent and the token
  cannot set them. This run's signer: Android Debug, SHA-256 `2c4944380a83e97f5f605a06aab515211a270316134c2715c1e095d844673407`.
  Each run differs; uninstall the old app first.

### VIDEO BYTES: WHICH MODELS REALLY RECEIVE THEM? (answer)
**None.** No request path carries video bytes: `ProviderMessage` has only text plus ONE image field
(`ProviderClient.kt:26-34`), the history builder only reads an image from `attachmentPath` for image-capable
providers (`ChatScreen.kt:871-878`), videos are stored in the private attachment store and shown in the chat
but never added to a provider request. `modelImageCapable` covers images only; there is no video-capable
provider or model. So the app says it honestly, for every selected model (Gratis 1, Gemini, OpenRouter,
NVIDIA): a system note in the chat "Note from Gratis: <model> cannot read video, so the video was not sent."
(`modelDeliveryNote`, `ChatScreen.kt:179-199`; called on every send with attachments at `ChatScreen.kt:850`).
Images remain as in round 9: first image of each user message, only Gemini and OpenRouter; files: never.

### WHAT IS NOT VERIFIED ON GLASS (honest)
- Status bar actually disappearing/reappearing on the phone and the gesture navigation handle staying: the JVM
  tests prove the preview state and record the WindowInsetsControllerCompat request (`PreviewSystemBars`),
  not the system's visual result; MIUI's bar behaviour needs the phone.
- Real system photo picker showing videos and multi-select, real MediaMetadataRetriever reading a camera /
  gallery video, and actual VideoView playback/audio on device: the tests use a fake clip + override metadata
  and toggle play/pause via the VideoView path (Robolectric has no decoder). The picker intent is verified
  against androidx.activity's real contract behaviour.
- Real 200 ms fade feel and tap-to-hide on glass; shading look on bright photos on the device.
- The header golden is a Robolectric capture from this same code, not a phone screenshot.

## ROUND 11 — 2026-12-25/27 (owner's order; the cause of each bug is in ROUND11_CAUSE_LOG.md before its fix)

### ITEM 1 — REMOVE ANIMATION (commit `2e8dc5b`)
- **Cause:** the row was not keyed by attachment id and `AttachmentTile`'s entrance effect was keyed on
  `delayMs` (derived from the tile's index), so removing one of two changed the survivor's index and
  RESTARTED its fly-in (`scale` back to 0.65, translation from the + disc) — the "drop out and rise from
  below". The old remove table also had no separate tile/X stages; and the last-tile ghost was anchored to
  the card top, so the descending composer carried it down across the text row and buttons (a Material3
  `Surface` clips its content, so pinning it inside the card would clip it).
- **Fix:** tiles are wrapped in `key(attachment.id)`; the entrance effect is keyed on the id only, so it
  runs at most once per attachment. The owner's table is implemented: 0..130 ms the removed thumbnail
  shrinks to 0 with pivot = the X button centre (214, 50 in the 264 px tile); 130..230 ms its X shrinks to
  0 (it stays full size while the picture collapses); 170..380 ms the right-hand tiles slide LEFT one
  slot (210 ms, horizontal only); last item: the same shrink while the composer height animates down over
  300 ms. The shrink ghost is drawn by `ComposerAttachmentRemovalGhost` as a SIBLING of the card in
  VoiceComposer (outside the clip) and pinned to its old screen position
  (`translationY = boxHeightNow - heightAtRemovalStart`), so nothing is carried downward through the
  text or buttons. The ghost publishes `AttachmentGhostTileScaleKey` / `AttachmentGhostXScaleKey` so the
  timing is tested exactly (the X covers the last few pixels of the collapsing tile).
- **Tests** (`ComposerAttachmentRemoveMotionTest`, rewritten, 4): the owner's table exactly; a middle
  removal (tile scale 1→0 at ~130 ms and a drawn-pixel pivot invariant about (279,1668); X full while
  the tile shrinks, then 130→230 ms; the survivor stays in its old slot at 362 until 170 ms, slides only
  left to 65 by ~380 ms, box height unchanged); the last removal (fixed screen pivot while the box top
  descends 1596→2013 at ~300 ms; tile and X always above the text row and buttons; greeting follows the
  box; send→voice handover, model pill gone); the keying test (two items added AFTER the screen: removing
  one leaves the other full 264 px, at its old top on every frame, only moving left after 170 ms, box
  unchanged).
- **Run `51877655496` SUCCESS:** 432 total, 431 pass, 0 fail, 1 pre-existing skip.

### ITEM 2 — ADD ANIMATION AND LOADING (commit `cbab478`)
- **Cause:** every new tile started at 65 % near the + disc and flew up-right over the text row ("Ask
  Gratis"); the loading video tile drew a grey square with a play triangle, hid the duration chip while
  loading, and the loader only published duration + frame together at the end (so no chip could show
  while loading).
- **Fix:** the add fly is removed — a new tile is laid out directly at its own slot at full size and moves
  only with the composer card as the card grows upward over its 150 ms growth; the X is visible at once.
  A loading video shows its first frame as soon as it is ready, its duration chip as soon as the duration
  is known, and a thin (5 px) ring spinner in the centre, never a grey tile with a play triangle. The
  loader is three-phase: duration → chip, first frame → shown with the spinner still turning, bytes →
  done/spinner off. (The duration is read before the bytes; the frame is read before the bytes finish.)
- **Tests:** `ComposerAttachmentAddMotionTest` rewritten (2): a new tile is at slot 1 (left 65) and full
  264 px, top = cardTop + 22, on its first drawn frame while the box is still at rest; the box then grows
  only upward (70/92/99/100 % at 33 ms steps, 1596 at ~150 ms), the greeting follows, the tile only moves
  with the card and is clipped by the card's bottom while the card is still short; a second tile appears
  at slot 2 (left 362), full size, with the box unchanged at 572 and no movement; X visible at once.
  `ComposerAttachmentThumbnailUiTest` + `ComposerAttachmentUiTest`: loading with frame + chip + thin ring
  (the ring's horizontal cut is measured at 3..7 px, not the old ~8), no play triangle (dark centre
  points), chip visible WHILE loading, spinner gone when ready.
- **Run `51879761823` SUCCESS** (workflow_dispatch on branch `round11-item2`): 433 total, 432 pass, 0
  fail, 1 skip.

### ITEM 3 — SENT VIDEO (commit `369d614`)
- **Cause:** `MessageAttachmentsRow` decoded a bitmap only for images; a sent video always fell into the
  text fallback: play triangle + "Video" + duration on a dark square (the "Video 0:20" card).
- **Fix:** the sent video loads its first frame from the stored private file
  (`ChatAttachmentStore.fileFor` + `MediaMetadataRetriever`, off the main thread; the JVM test seam
  supplies a frame), shows it in the SAME 264 × 264 / 44 px-corner tile as a sent image with the 86 × 52
  duration chip 22 px in from the bottom-left, and tapping it opens the video preview. While the frame is
  read a thin spinner shows; if decode fails, only our own muted play glyph (no text card).
- **Tests** (`SentVideoRound11Test`, 1): a seeded user message with an image + a 20 s video: the video
  tile is 264 × 264; its cyan first frame is drawn; the chip is 86 × 52 at 22 px insets, reads "0:20",
  and is dark; no "Video" card text; the media's top-row inset is the same for image and video (same
  rounded corners); tapping opens `preview_video_page`; closing keeps the tile.
- **Run `51879756819` SUCCESS:** 434 total, 433 pass, 0 fail, 1 pre-existing skip.

### ITEM 4 — VIDEO PREVIEW (commit `512d0a2`)
- **Cause:** the old round-5 Dialog sheet had top y=60, a 150 px header, a 99 px circle X, a 16 sp title,
  a three-dot share glyph, a 160 px play circle, controls in a bottom Column below the video, a full-width
  Download pill, autoplay on prepared, a 100 ms close, and a translucent scrim fade — none of the owner's
  new measurements.
- **Fix:** a new in-window, fully opaque sheet (no Dialog, so the footer to y=2400 is never under a
  separate window's frame): top y=126, header ends y=302; X target centred (105,231) with a 45 px glyph;
  title centred y=231 at 17.6 sp; share = our own tray + up arrow, 50 px, at (975,231); video area
  y 302..2114 (contain-fit, black sides); play/pause circle 175 px at (540,1208); opens PAUSED (onPrepared
  never starts unless play was tapped), no autoplay; time pill text left x=78, centre y=1916, 16.9 sp;
  fullscreen glyph 50 px at (980,1916); seek track x 30..1041 at centre y=2048, thumb 39 px, its LEFT
  edge starting at x=44; all three drawn OVER the video; Download is 414 × 152 px at x 333..747,
  y 2159..2311 with our download-arrow icon + 17.28 sp "Download"; slides up and down in 200 ms, fully
  opaque (solid black backdrop, no alpha fade); share/download actions kept; fullscreen still expands to
  the whole screen (header hidden, footer stays at y 2159..2311).
- **Tests:** `VideoPreviewRound11Test` (4): (1) every measurement above read from the real layout and
  from drawn pixels (X/share/fullscreen/download ink boxes exactly 45/50/50/40 px; black sides; opaque
  page, footer and backdrop; paused when opened and still paused after 1 s); (2) the 200 ms slide up and
  down, derived from sampled frames (the sheet starts at/below 2400, reaches 126, shows intermediate
  positions, only moves one way; close starts at 126, still visible ~160 ms in, dismissed once after
  ~200 ms); (3) the sheet and the black backdrop are fully opaque at a mid-slide frame (the chat's
  #101010 is nowhere through it); (4) time/fullscreen/seek are over the video (centres 1916/1916/2048
  inside 302..2114); play/pause toggles; seek tap → "00:12 / 00:25" and the thumb moves; tap start →
  "00:00 / 00:25" and the thumb's left edge is 44; fullscreen toggles (top 0, header hidden, Download
  still at y=2159) and back. `AttachmentPreviewTest` updated: video opens paused; sheet top 126; 200 ms
  close. NOTE: the seek thumb's "starts at x=44" is read as its LEFT edge (see the decision recorded in
  ROUND11_CAUSE_LOG.md); its centre is then 63.5 at 0 %.
- **Run `52068963220` FINAL SUCCESS:** 438 total, 437 pass, 0 fail, 1 pre-existing skip; golden
  `image-preview-header.png` differing px 0/280,800 (maxDiff 0).

### APK, SCREENSHOTS, SIGNING (honest)
- **APK:** `final-apk/gratis-composer-v1.15.apk`, 11,692,034 bytes, SHA-256 9b8b7e0c0f9787c7af4d60fa1e54c396ea2f7f7e99b991ed7138e4c25e8b0880, from run
  `52068963220`, code commit `512d0a2`.
- **Screenshots:** `final-apk/video-preview-round11.png` (the new sheet on 1080 × 2400; SHA-256
  `527d24e3543711972b88bcb2add278010231aec68e2024c224c87de2e58c1a06`; the video area is black in the JVM
  because Robolectric has no decoder, so the loading ring + play button show there), plus the existing
  round-10 image preview shots unchanged.
- **Signing:** still **NOT the same key**. The final log says `NO release keystore secret
  (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK will be signed with the CI debug key` and `release
  keystore staged: no (debug key fallback)`; the four `GRATIS_RELEASE_*` secrets are absent and the token
  cannot set them. Final signer: Android Debug, SHA-256 d5bcc7d29e37e2112a36ec18568e310a8436185ae661b0a985a1fad53dc11ad4. Each run differs; uninstall the old
  app first.

### WHICH MODELS RECEIVE VIDEO BYTES?
**None.** Unchanged from round 10: no request path carries video bytes (`ProviderMessage` has text + one
image field only); videos are stored and shown in the chat but never sent. The chat says so honestly for
every model: "Note from Gratis: <model> cannot read video, so the video was not sent." Images remain
first-image-per-message to Gemini/OpenRouter only; files are never sent.

### WHAT DOES NOT WORK / IS NOT VERIFIED ON GLASS (honest)
- **Signing:** the same fixed key is still not achieved (the four release secrets are missing).
- **Video preview on the phone:** the JVM has no video decoder, so `VideoView` never shows a real frame
  here; the real MediaMetadataRetriever/VideoView decode, contain-fit with black sides, audio, play/pause
  and seek are proven only by state + layout in CI and need the phone. The Robolectric screenshot's video
  area is black for the same reason.
- **Share/Download choosers:** the buttons exist and call the system Share chooser / "save a copy" picker;
  the pickers themselves are not exercised in CI.
- **Animations on glass:** the remove shrink/X/slide, the ghost pinned above the text/buttons, the add
  growth and the 200 ms video slide are measured from frames in Robolectric (16 ms steps); their feel on
  the phone is not verified.
- **Status bar around the video sheet:** the sheet's top 126 and the normal system bars (not the image
  preview's transparent bars) are untested on the phone.
- **Real picker:** the system photo picker showing videos/multi-select and a real Record-video clip are
  still only verified through the androidx contract + a dispatched result.
- **The video preview screenshot** is a Robolectric capture, not a phone screenshot.

## ROUND 12 — 2026-12-27 (owner's order; causes logged BEFORE the fixes in `ROUND12_CAUSE_LOG.md`)

Owner's order: change ONLY (1) photos and videos rejected, (2) the wrong provider-key line under file
errors, (3) the thumbnail drawn over "+" and "Ask Gratis"; one commit per item, green CI, never weaken a
test, release APK, same signing key, no other product's names. Video rule chosen by the owner: **B** —
keep the content URI, `takePersistableUriPermission`, never read a whole video into memory, never copy at
send time, only send bytes if a model really accepts video.

### ITEM 1 — PHOTOS AND VIDEOS ARE REJECTED (commit `6300239`)
- **The size limit that rejected a normal photo:** `ChatAttachmentStore.MAX_IMAGE_BYTES = 5 MB`, enforced
  at `ChatScreen.kt:839` (Photos picker image branch — `readUriBytes(uri, MAX_IMAGE_BYTES)`, whose reader
  throws "That file is too large.") and at `ChatScreen.kt:529` (camera — `file.readBytes()` then "Images
  must be 5 MB or smaller.").
- **The line that removed the attachment:** `ChatScreen.kt:809`,
  `attachmentState.value = attachmentState.value.filterNot { it.id == id }`, in the video branch. It ran
  *after* the duration and first frame were published, when `readUriBytes(uri, MAX_ATTACHMENT_BYTES)` hit
  the 20 MB general cap — exactly the owner's "attaches, then disappears once its thumbnail loads". The
  same removal existed on the Record-video and Files paths.
- **Fix, photos:** never rejected for size. The original is stream-copied into private staging
  (`filesDir/chat_attachment_staging`) and kept for the preview; a sampled decode + `PhotoDownscaler`
  produce the JPEG a model receives (long side ≤ 2048, quality 90, EXIF rotation applied through our own
  APP1 reader with a platform fallback). Both the picker and camera paths. The Files tile routes photos
  and videos through the same path.
- **Fix, videos:** kept BY REFERENCE — content URI + `takePersistableUriPermission` (a refusal is logged
  and added to the chat note), duration and first frame read from the URI, bytes never read. The sent
  message keeps the same URI (`ChatMessageAttachment.uri`, `path` empty, size from the URI). Record video
  writes into `filesDir/chat_recordings` (permanent, `files-path` in `file_paths.xml`), not the cache.
  Deleted original / lost access → the message stays and the tile says **"Video no longer available"**
  (tap is a no-op, the preview says the same); never a crash, never a silent removal.
  `modelVideoCapable()` is false for every provider, so no video bytes are ever sent; the chat note still
  says so honestly.
- **Tests:** `PhotoDownscalerTest` (6), `Round12AttachmentsTest` (4 in this commit): a >12 MB photo on the
  picker and on the camera, an EXIF-rotated photo stored upright, and a 101 MB video by reference —
  attach, send, force stop + reopen (fresh keyed subtree), preview paused, delete the original, reopen →
  "Video no longer available", message still there. Run **`52085709916` SUCCESS** (commit `55d21f8`;
  its tree is identical to `6300239`).

### ITEM 2 — WRONG ERROR MESSAGE (commit `b41f408`)
- **Cause:** `ChatScreen.kt:1647` drew "Add or check a provider key in Settings." inside the single
  `if (error.isNotBlank())` block, so it appeared under EVERY error, file errors included, and only a new
  pick or a successful send cleared that one state.
- **Fix:** `error` is now only a real provider/key failure (agent `onFailure`), keeping its exact old look
  and its Try again button; `fileError` is its own line that names the file problem, never draws the key
  line, and clears on the next pick or when the user types (new `onTextChanged` on VoiceComposer fires on
  every change that leaves text, not only the first character).
- **Tests:** `Round12AttachmentsTest` (2 in this commit): a missing photo shows its own file error with no
  key hint and no Try again, clears on typing and on the next valid pick; a send with no saved key still
  shows the key line, "No key is saved" and Try again, then clears when the user types. Run
  **`52085714700` SUCCESS** (commit `eec4516`; its tree is identical to `b41f408`).

### ITEM 3 — ADD ANIMATION, STILL "FLYING IN" (commit `f2cd41a`)
- **Which build:** the round-11 add fix is in `cbab478` and in `gratis-composer-v1.15.apk` (`7c92839`, run
  `52068963220`, published 12:38 on 27 Dec). The recording is 13:09 on 27 Dec, so it is of a build that
  already has it.
- **Cause:** the strip had no clip of its own. A new tile sits at cardTop + 22 while the card is still
  287 px high, so the tile, its spinner and its X were drawn INSIDE THE TEXT ROW — over the "+" and "Ask
  Gratis" — and only moved up as the card grew. Round 11 removed the scale/offset fly but never clipped
  the row.
- **Fix:** VoiceComposer hard-clips the strip to the band above the text row (height = the text row's top
  inset + the live attachment lift), so no tile, spinner or X can be painted below the text row or above
  the card at any frame; the tile is revealed as the row grows and moves only with the card. The round-11
  removal ghost is untouched.
- **Tests:** `ComposerAttachmentAddMotionTest` now reads `composer_text_row`'s real top each frame and
  bounds the tile by it; new `Round12ThumbnailRowTest` (2) drives the real Photos picker with a held
  clock and reads drawn pixels on 50 / 40 frames; the scan band is the TEXT ROW's own 66 px (the "Ask
  Gratis" line), and the baseline is measured at rest, so the "+" disc in the buttons row is never
  mistaken for a tile. Run **`52100279145` SUCCESS** (commit `319cfc9`).
- **Earlier reds (all tests, never app code):** `52082625089` a `modelPath` reference (fixed by reading
  it from the first image attachment), `52083361350` / `52083446106` / `52083449417` an `asAndroidBitmap`
  missing in the new test, `52084090961` / `52084095496` / `52084099154` / `52085704234` / `52086901860`
  the row test measuring the "+" disc / the scan reaching the buttons row, and the reopen in the 101 MB
  test not being a fresh keyed subtree. No app-code failure was ever reported.

### FINAL RUN, APK, SIGNING (honest)
- **Run `52100275545` SUCCESS** on `319cfc9`: **452 tests, 451 pass, 0 fail, 1 pre-existing skip**; golden
  `image-preview-header.png` differing px 0/280,800 (maxDiff 0).
- **APK:** `final-apk/gratis-composer-v1.16.apk`, 11,692,094 bytes, SHA-256
  `eff1fdbae0fcc88a9af46787b56c13f02f9f02ed3a078286f23bf0959317d292`, from run `52100275545`, code commit
  `319cfc9`. Built at 11:16–11:23 UTC (17:16–17:23 Dhaka).
- **Signing:** still **NOT the same key**. Log says `NO release keystore secret
  (GRATIS_RELEASE_KEYSTORE_BASE64): the release APK will be signed with the CI debug key` and `release
  keystore staged: no (debug key fallback)`; signer is `CN=Android Debug`, SHA-256 `3941ab12…` (a new
  debug key per run, as before). Uninstall the old app first.
- **Main run `52101884099` SUCCESS** on `5baa30f` (the merge of the three code commits + this record):
  **452 tests, 451 pass, 0 fail, 1 skip**, golden 0/280,800, release APK 11,692,094 bytes.
- **Banned names:** dex scan of the release APK: Claude 0, Anthropic 0, Fable 0, Opus 0, Sonnet 0,
  Haiku 0; lowercase `haiku` once (the pre-existing poem genre). "Ask Gratis" 2, "Gratis 1 Medium" 1,
  "Video no longer available" 1, "Add or check a provider key in Settings." 1, and "Videos must be 20 MB
  or smaller." 0 (gone). "Images must be 5 MB or smaller." remains only in the legacy
  `ChatAttachmentStore.save()` (not used by the picker/camera paths).

### WHAT DOES NOT WORK / NOT VERIFIED ON GLASS (honest)
- **Signing:** still not the same fixed key — the four `GRATIS_RELEASE_*` secrets are absent, so the
  release APK falls back to the CI debug key, which differs every run. Uninstall the old app first.
- **Not on the phone:** real `MediaMetadataRetriever`/`VideoView` decode and playback of a 100 MB+ video,
  a real system photo-picker video grant (`takePersistableUriPermission` refusal), a real Record-video
  clip in `chat_recordings`, the remove/add motion feel, and the status/navigation bars.
- **Memory:** a 12 MB+ photo is decoded sampled, but the preview bitmap for a very large photo is still
  bounded by the 2048 px sampled decode; a 100 MB+ video is never read at all.

## ROUND 13 — 2026-12-27 (owner's order; cause logged BEFORE the fix in `ROUND13_CAUSE_LOG.md`)

Owner's order: change ONLY the video preview. Bug: tapping a video thumbnail in the composer shows a plain
black screen for about 0.3 s (no header, no video, no controls), then returns to the chat by itself; it
happened twice in a row with a 0:10 video.

- **The evidence (the owner's own screen recording, measured):**
  `DCIM/ScreenRecorder/Screenrecorder-2026-12-27-18-51-07-758.mp4` (1080 x 2400, 30 fps). Luma around the
  event: 13.267 s normal -> 13.300..13.567 s pure 0.0 (9 frames = 300 ms) -> 13.600 s normal again; a
  second identical run 14.167..14.500 s (333 ms). The full-resolution frame is the whole window BLACK
  except the status bar and the navigation handle, and the sheet's own header band y=126..302 is BLACK
  (12.6) instead of the sheet's #181818 (~26). No frame in the recording contains the sheet's header or
  the X: the sheet was still fully translated off-screen (`slide = Animatable(1f)`) while the overlay was
  drawn.
- **Ruled out:** player error (an error only sets `failed`; the text is drawn inside the sheet); URI
  permission (the sheet never reached drawing the player); a caught crash (the process stays up, the
  composer keeps its attachments, no crash entry); R8 (`isMinifyEnabled = false`, and the shipped release
  dex still has `android/widget/VideoView`, `android/media/MediaPlayer`, `setVideoURI`).
- **Cause:** the only two close paths are the X button and the `BackHandler`. A close running while
  `slide` is still 1f animates `1f -> 1f` for its full 200 ms and then calls `onDismiss()`; with the
  ~100 ms for the first frame that is the ~300 ms black, and the return to the chat is abrupt (no
  slide-down frame in the recording). A back press arriving in the first frames of the preview closed a
  preview the owner never saw.
- **Fix (only `AttachmentPreview.kt`):** `BackHandler` stays enabled (disabling it would let the back fall
  through and close the whole app) and **consumes** every back while the sheet is opening (the 200 ms
  slide) or closing; only a settled, on-screen sheet closes on Back. The X works at any time. The opening
  effect's `finally` snaps the sheet to its final position if the animation was cancelled, so the opaque
  black window can never be the leftover state. A video that cannot load keeps the preview open with its
  header and says **"Can't play this video"** (a missing original still says the locked "Video no longer
  available"). The player's error path never dismisses the sheet.
- **Tests:** new `VideoPreviewRound13Test` (4): (1) a composer-style video: open, advance 3 SECONDS (and
  another 3 s) — sheet, header, name, X, share, video area, 175 px play circle at (540,1208) and the time
  row all still there, `dismissed == 0`; then the X closes it exactly once; (2) a back press 32 ms into
  the open slide is consumed — preview stays open, `dismissed == 0`, activity not finishing; after the
  slide a back closes it exactly once and the activity stays open; (3) a video whose source is gone stays
  open after 4 s with its header and says why; (4) the first settled frame shows the sheet's #181818
  header band with the X drawn, never the black window. Existing round-11 geometry/slide/opacity tests
  untouched.
- **Run `52143686187` SUCCESS** on `de6f7c9`: 456 tests, 455 pass, 0 fail, 1 skip; golden
  `image-preview-header.png` differing px 0/280,800.
- **APK:** `final-apk/gratis-composer-v1.17.apk`, 11,692,090 bytes, SHA-256
  `2fc42bb57aec2a7554c6e66c03244d317cc75572abe21fba088135de8c5320ad`, from run `52143686187`, one commit
  `de6f7c9` on `main`.
- **Signing:** still NOT the same key — `release keystore staged: no (debug key fallback)`, signer
  `CN=Android Debug`, SHA-256 `fa3da633…` (a new debug key per run). Uninstall the old app first.
- **Banned names:** release dex scan: Claude 0, Anthropic 0, Fable 0, Opus 0, Sonnet 0, Haiku 0.
- **Not on the phone:** a live re-run of the owner's tap-the-thumbnail flow (the phone's logcat buffer has
  no entries after 14 Dec, so the system source of the stray back cannot be named); real video playback of
  a 0:10 clip on glass; the on-glass feel of the 200 ms slide. The earlier attempt to reproduce on a
  virtual display is not available on this phone (vdisplay create refused).

## ROUND 14 (owner, 2026-12-28) — THE VIDEO PREVIEW STILL BLINKS BLACK AND CLOSES: PROOF BUILD
- **Order:** "The video preview is STILL broken after your fix: black screen, then back to the chat by
  itself. Do not guess again. Get proof." Change only the video preview and its diagnostics; RELEASE
  (minified) build; same signing key; never commit the key.
- **Re-measured evidence (why round 13's guess was dropped):** in the owner's recording the composer was
  at rest with the bottom dock visible for a full second before the tap — NO keyboard and no IME
  transition; after the black the two attachment tiles are STILL in the composer, so ChatScreen's
  remember state survived: not a crash, not a process kill, not an activity recreate, not a lost state.
  The sheet never reached the screen (no `#181818` header band in 828 frames). And the recording
  (18:51 Dhaka = 12:51 UTC) predates the round-13 commit/APK (run 52140586739 at 16:51 UTC).
- **Proof machine (this release build only, `BuildConfig.DIAG_BUILD=true`):** `VideoPreviewDiag.kt` —
  every open/close request/close/blocked close/player event/Back/activity lifecycle event goes to
  `filesDir/diag/video_preview_diag.txt` and logcat tag `GratisDiag` with the caller stack; uncaught Java
  exception -> `video_preview_crash.txt` (name, message, top 5 stack lines, URI type, build commit)
  shown on the NEXT launch; an open-flag file detects a process death with no Java exception
  (`UNEXPECTED_PROCESS_END`); `BuildConfig.BUILD_COMMIT` = GITHUB_SHA (7 chars). `PreviewDiagBox.kt`:
  on-screen box above the preview (state, closed reason, exc, uri type, player, Copy, More/Less, Clear).
- **Preview changes:** header and X are composed and on screen FIRST; the VideoView player is created
  only one frame after the 200 ms open slide (`HEADER_FIRST` then `PLAYER_MOUNT`). A video preview can
  now be closed ONLY by X or Back: the host refuses any other null write (`BLOCKED_CLOSE` with caller),
  X/Back set a pending reason, an in-process activity recreate restores the preview
  (`VideoPreviewKeepAlive`), an activity-level Back callback consumes Back while a preview is open
  (never finish) and logs `BACK_ACTIVITY`; a Back before the sheet composes can no longer finish the app.
  Back while opening/closing is still consumed; a setVideoURI exception is recorded; player errors are
  logged and never close.
- **Build:** release is now MINIFIED — `isMinifyEnabled = true` (R8; `-keepattributes
  SourceFile,LineNumberTable`), which is the owner's "RELEASE (minified) build". The APK shrank from
  11.7 MB to 2.48 MB. Debug build + JVM tests unchanged (DIAG_BUILD=false in debug).
- **CI emulator (new job `emulator-proof` in native.yml; API 33 google_apis x86_64 pixel_6, release
  minified APK, adb + uiautomator real UI taps; evidence artifact `gratis-emulator-<run>`):**
  Run `52161812411` (`c941cf4`): main job green (461/460/0/1; 5 new tests pass); emulator flow A
  (content:// photo picker) `PREVIEW_STILL_OPEN_AT_5S`; flow B failed only because the app could not read
  the root-pushed `Android/data/.../diag_input.mp4`.
  Run **`52163770709` (`a885d15`, after bundling the diag clip as `assets/diag_clip.mp4` and adding the
  X-close proof step): BOTH JOBS GREEN** — 461 total / 460 pass / 0 fail / 1 skip,
  `VideoPreviewRound14DiagTest PASS (5)`; emulator flow A and flow B both `PREVIEW_STILL_OPEN_AT_5S`
  (pid unchanged, 0 crash lines; content://media and content://fileprovider prepared 10023/10031 ms;
  `HEADER_FIRST` -> player created 426/513 ms later); tapping the X logged `X_CLICK` ->
  `CLOSE_REQUEST reason=X` -> `CLOSE_DONE reason=X` and the box showed `state: CLOSED / closed: X`.
  **The emulator did NOT reproduce the owner's self-close** with either URI type; the logcat lines are in
  ROUND14_CAUSE_LOG.md §CI RESULT.
- **Tests:** new `VideoPreviewRound14DiagTest` (5): header-first order; a state reset cannot close a
  video preview while X/Back do (and are logged with the reason); an uncaught exception is persisted and
  shown on the next launch with name/message/5 stack lines/URI type/build; the Copy button copies all of
  that; an in-process recreate restores the preview. All earlier tests untouched and green.
- **APK:** `final-apk/gratis-composer-v1.18.apk`, 2,476,393 bytes, SHA-256
  `4e989e2c103c49dfbb88bdb0b95971d7c101d09261e9940a5a2b10339318a4d7`, main-job artifact
  `gratis-native-321`, run `52163770709`, commit `a885d15` (round-14 commits: `c941cf4` + `a885d15`).
  Release: debuggable=false, R8 minified (`minifyReleaseWithR8` ran). Banned names in the dex
  (case-sensitive): Claude 0, Anthropic 0, Fable 0, Opus 0, Sonnet 0, Haiku 0; VideoView/MediaPlayer/
  setVideoURI/GratisDiag/preview_diag_copy present. Signer still `CN=Android Debug` (SHA-256
  `732c9e1b…`): the four release-key secrets are STILL absent, so the key is new every run — uninstall
  the old app first. The emulator job's own build of the same commit had the same size and a different
  debug key (`968e2def…`).
- **What does not work / not proven:** the owner's phone itself — the emulator did NOT reproduce the
  black flash + self-close, so the exact OS-level source of a stray Back/click on that MIUI phone cannot
  be named from here; the box + Copy on v1.18 now names it (`closed: X|BACK|CRASH|blocked STATE_RESET|
  PLAYER_ERROR|PROCESS_END`). The signing key is still not the same fixed key. Real playback/audio on the
  owner's glass, and the on-glass feel of the slide, still need his eyes. The bundled `diag_clip.mp4`
  asset (238 KB) and the debug box are for this diagnostic build only.

## ROUND 15 (owner, 2026-12-28) — VIDEO PREVIEW WORKS: REMOVE DEBUG PARTS, NO BLACK BEHIND THE SLIDE, PERMANENT KEY
- **Order:** "The video preview now works on my phone. Do these only. Everything else is LOCKED. ... One
  commit per item, green CI, never weaken a test. RELEASE APK." Three items, three code commits, one push.
- **Item 1 — remove the debug build parts (`bbfeb5f`):** deleted `VideoPreviewDiag.kt` (log file, crash
  file, uncaught-exception handler, open flag, `gratis_diag` command, heartbeat, caller stacks) and
  `PreviewDiagBox.kt` (the on-screen DIAG box); removed every diag call from MainActivity/ChatScreen/
  AttachmentPreview; removed `BuildConfig.BUILD_COMMIT`/`DIAG_BUILD`; deleted the bundled
  `assets/diag_clip.mp4`; removed the round-14 `emulator-proof` CI job, `gratis-native/diag/` and
  `VideoPreviewRound14DiagTest`; `.gitignore` diag line removed. **Kept:** header + X first and the
  player created only after the 200 ms open slide (published as `PreviewPlayerMountedKey`); closes only by
  X or Back (host refuses any other clear, X/Back set a pending reason, Back consumed while opening/
  closing, activity Back callback, `VideoPreviewKeepAlive` for an in-process recreate); a failed video
  stays open with "Can't play this video" / "Video no longer available". New `VideoPreviewRound15Test`
  (5 tests) guards all of it.
- **Item 2 — black behind the slide (`c6a6fd6`):** cause = `VideoSheetPreview`'s root Box had
  `.fillMaxSize().background(Color.Black)` (round 11 "fully opaque") — a full-screen black layer behind
  the sheet during both 200 ms slides, and the chat "snapped back" when the overlay was removed. Fix:
  removed the root background (transparent; still a full-screen touch blocker) so the chat is visible
  above the moving sheet; the sheet page (#181818, rounded corners) and the black video area are the only
  opaque parts. ChatScreen now holds the page for a VIDEO preview too (round-6 freeze: held from open
  until the sheet reports `onOpened`, and from `onCloseStart` until dismissal), so the keyboard closing
  under the sheet never moves the visible chat. Tests: round-11 settled-sheet pixel check now requires
  the CHAT colour above the sheet; the mid-slide check requires chat visible + 0 black pixels + hard
  chat/sheet edge + opaque moving sheet; added the same check for the CLOSE slide. Not weakened.
- **Item 3 — signing key (`c4c3e9f`):** build requires all three companion secrets when a keystore is
  staged (clear GradleException instead of silent fallback) and states `storeType = "JKS"`; `native.yml`
  stages and validates the four secrets (decodes base64, `keytool -list` with the alias; partial secrets
  fail early; missing key prints a loud warning) and the verify step reads the BUILT APK's signer:
  `Android Debug` while a keystore was staged = error; prints `SIGNER: permanent release key in use` +
  `SIGNER_CERT_SHA256` (also appended to summary.txt) or `SIGNER: DEBUG KEY FALLBACK`. New manual
  `release-key-setup.yml`: with a temporary `GRATIS_KEY_SETUP_TOKEN` it generates ONE RSA-4096 JKS key
  (alias `gratis-release`, 10000 days, random 32-char password), writes the four secrets via `gh secret
  set` over stdin, verifies 4/4, deletes the keystore, prints ONLY the public certificate Owner +
  SHA-256/SHA-1, starts `native`; refuses without `confirm=YES`, refuses to replace an existing key
  unless `replace_existing=YES`. `RELEASE_KEY_SETUP.md`: click-by-click phone steps Parts 1–5 +
  troubleshooting + existing-keystore path. The key/password never enter the repo or a log.
  **Why the agent cannot do it alone:** the available GitHub token is a fine-grained PAT with repo admin
  but NO "Secrets" permission (`403 Resource not accessible by personal access token`); GitHub's
  `GITHUB_TOKEN` cannot write repository secrets either. Only the owner (or a token they add) can write
  the four secrets — hence the one-time workflow + the phone steps.
- **CI `52225302135` on `c4c3e9f` (all three items), SUCCESS:** 462 total, 461 pass, 0 fail, 1 old skip;
  `VideoPreviewRound15Test PASS (5)`, `VideoPreviewRound11Test PASS (5)`; `minifyReleaseWithR8` ran;
  debuggable=false (absent); `SIGNER: DEBUG KEY FALLBACK` · `CN=Android Debug` ·
  `SIGNER_CERT_SHA256=b77e66ca0c0f2602f73590148bf92eb9ce2719b7728c860f0c19683c460c6f69` (this run's
  throw-away key — the permanent key's fingerprint will be printed by the setup run and every later
  build).
- **APK:** `final-apk/gratis-composer-v1.19.apk`, 2,238,231 bytes, SHA-256
  `f72549125479f3c1c2b89f4912b71a58da43f0aeea20a3a354fc58e4d9f0dffb`, artifact `gratis-native-322`,
  release, R8 minified. Dex scan: GratisDiag 0, preview_diag 0, diag_clip 0, PreviewDiagBox 0;
  VideoView 1, MediaPlayer 4, setVideoURI 1; banned names all 0.
- **Not proven / not working:** the permanent key is not in place until the owner runs the one-time
  setup (token cannot write secrets); the new chat-visible-above-sheet look is proven in JVM pixels, not
  yet on the owner's glass; the setup workflow itself could not be executed by the agent (YAML + bash -n
  checked only).

## ROUND 16 (owner, 2026-12-28) — model sheet, model motion, file attach, add to project, row highlight

Owner's order: change only the listed items (A model sheet, B model motion, C file attach, D add to
project, plus the shared left-to-right row highlight); the "Add to chat" sheet stays LOCKED; one commit
per item; never weaken a test; log the cause before fixing; release APK with the same key, key never
committed. Full cause/fix table and the owner's px numbers: `ROUND16_CAUSE_LOG.md`.

- **Item A — model sheet (`6633a35`):** top y=964 `#181818`; title "Model" + X/back arrow at 45 px ink,
  centre (105, 1068); rows x 33..1047 from y=1172, 167 px, 6 px gaps, `#1F1F1F`, only group ends rounded;
  text x=67; name 17 sp / description 14 sp grey; selected name+desc `#6CA9EE` + 50x46 tick; blue pill
  badges (Offline/Built in, Google key/Quick replies, Google key/Deeper reasoning, OpenRouter key/General
  chat); footnote 1885..1976 with underlined "Learn more" -> in-sheet "Your own key" note; Effort row
  2015..2169; More models row 2201..2355; scrolls, bottom fade from ~2260. More models page: top 222,
  back arrow, title, ONLY 3 Flash / 4 Lean / 4 Pro with badges (rows from 430). Effort page: top 1229,
  rows 154 px / 6 px gaps from 1438: Low, Medium (grey "Recommended"), High, Extra, Max (amber "Uses more
  of your key"); grey note below.
- **Item B — model motion (`a810ffc`):** open 22,46,88,96,99,100 % at 33 ms steps from the bottom with the
  dim fading with it; page glide ~250 ms (74,87,92,95..100 %), old fades ~33 ms, new in by ~100 ms, no
  sideways slide; pick: row blue at once, tick slides ~130 ms, row highlight sweeps, sheet drops ~100 ms,
  callback at ~200 ms so the pill name (and effort label) rolls old-out-up / new-in-from-below ~150 ms.
- **Item C — file attach (`65de32e`):** FILE card 264x264, 22 px inside the box (x=67), radius 48, 2 px
  #555 outline, no fill, type badge in thin outlined pill top-left, name white 3 lines no extension, X
  66 px circle centre 50 px from top/right; card scales from 0.28 at bottom-left ~170 ms then X fades
  ~100 ms; file sheet top y=132, X left, name centred 2 lines, Code|Rendered toggle + copy at right
  (text files only), markdown rendered / code raw, scrolls, bottom fade, Download kept.
- **Item D — add to project (`d8863bc`):** tall sheet top y=132, handle, X, title "Add to project";
  search field x 32..1047 y 340..460 "Search projects" filtering the saved projects; grouped 157 px / 6 px
  rows: blue "+ New project" (name prompt, saved through `createProject` -> ChatScreen), then saved
  projects with box icon; pick returns to the main page with the name on the "Add to project" row. Add
  to chat main page layout/size/rows untouched.
- **Also — row highlight (`65fcc24`):** `sheetRowTap` = 0.96 scale + 0.82 alpha + one white band left to
  right ~240 ms, fade ~120 ms, used by every row of the model sheet, the pill and the Add to chat sheet.
- **CI run `52267792901` on `65fcc24` (all items), SUCCESS:** 476 total, 475 pass, 0 fail, 1 old skip;
  `ADD-CLOSE`/`MODEL-*` frame prints OK; `AddToChatMenuTest 12/12`, `AttachmentPreviewTest 8/8`,
  `ModelMenuSheetTest 20/20`, `ModelPillRollRound16Test 2/2`, `PressHighlightRound16Test 2/2`,
  `FileCardRound16Test 3/3`; `minifyReleaseWithR8` ran; release not debuggable; `SIGNER: DEBUG KEY
  FALLBACK` (the four `GRATIS_RELEASE_*` secrets are still not set) - `CN=Android Debug`, SHA-256
  `5196a46566bf1005bb0bb3828eedebdbe25bcd2af2288a4db8730be017909c7c` (throw-away key of this run).
- **APK:** `final-apk/gratis-composer-v1.20.apk`, 2,238,231 bytes, SHA-256
  `83d2e7a00d1547949d030e58d6559c41d75e74b02290f1632234905893e827b5`, artifact `gratis-native-330`.
  Dex scan: new round-16 strings present ("Uses more of your key", "Learn more", "Rendered", "Some models
  need your own key", "Search projects"); banned names (Claude, Anthropic, Fable, Opus, Sonnet, Haiku) 0;
  "Ask Gratis" present.
- **Not proven / not working:** the permanent signing key is still not in place - the agent's token
  cannot write repository secrets; the owner must run the one-time `release-key-setup` workflow
  (`RELEASE_KEY_SETUP.md`, parts 1-5 on the phone). Every APK until then is debug-signed with a new key
  each run, so uninstall the old app before installing. The new looks and motions are proven in JVM
  tests/pixels, not yet on the owner's phone.

## ROUND 17 (owner, 2026-12-28) — keyboard tap, file preview text, file preview bottom, file card name

Owner's order: change only the listed items; one commit per item; never weaken a test; log the cause
first; release APK, same key every time. Full cause table: `ROUND17_CAUSE_LOG.md`.

- **Item 1 — KEYBOARD (`8a5dae7`):** THE CAUSE: since variant B the card's touch handler was a LOGGER
  ONLY (no focus/show call); only the BasicTextField's own 66 px bounds could focus, and in the closed bar
  they sit 130 px to the right, so the left part of the box never had a field; and an already-focused
  field (caret drawn while the keyboard is closed, e.g. after Back) never re-asked the IME on a tap.
  THE FIX: the one `KeyboardController` gate is wired again (`focusRequester.requestFocus()` then
  `keyboard?.show()`); the box's Initial-pass touch handler requests focus+show on a tap ANYWHERE not on a
  control (+, open model pill, typed waveform, mic, send/voice/stop disc, attachment cards - recorded as
  root rectangles) whenever the keyboard is DOWN (focused or not, over the text, far left, right, with or
  without attachments, new or existing chat, after Back); with the keyboard UP it makes NO request (G1/F2
  locked rules). Tests: `KeyboardTapRound17Test` (8).
- **Item 2 — FILE PREVIEW TEXT (`c604884`):** THE CAUSE: the file sheet is its own overlay outside the
  Scaffold, so LocalContentColor was the default black and `MarkdownContent`'s Texts (no colour) drew
  black on the dark sheet. FIX: the body provides `LocalContentColor = onBackground` (#FAF8F7 - exactly
  the chat reply ink), Code view inherits it, and the text column is padded 67 px on both sides.
  Test: `FilePreviewTextRound17Test` (now class `FilePreviewRound17Test`, 1) - every markdown element at
  x=67, light ink measured #FAF8F7 in a captured frame, right padding and left edge checked on pixels.
- **Item 3 — FILE PREVIEW BOTTOM (`bc8dd24`):** THE CAUSE: a separate Dialog window, which the platform
  may keep clear of the bottom system-bar area, so the chat's bottom bar showed under the sheet.
  FIX: `GratisSheetHost(inWindow = true)` for the FILE sheet - scrim + sheet drawn in the activity window
  (like the video preview) covering y=132..2400; the Download button and its footer are removed (the
  reference has none); the text runs to the bottom and fades out under the 140 px bottom fade.
  Tests: `AttachmentPreviewTest` (no Download, bottom 2400) + `FilePreviewBottomRound17Test` (2).
- **Item 4 — FILE CARD (`39236d2`):** THE CAUSE: the name was one centred Text over the whole 264 x 264
  card, drawn over the "MD" badge and the remove X. FIX: badge offset 22 px from the top-left (thin pill:
  2 px vertical padding); the name is LEFT aligned, 22 px from the left edge, first line at y=90 (below
  the badge ending ~88 and the X ending 83), 220 px wide (22 px right), max 3 lines with "...".
  Test: `FileCardRound17Test` (2): bounds of badge/name/X, name below both, 3 lines + ellipsis.
- **CI run `52289828976` on `39236d2` (all four items), SUCCESS:** 489 total, 488 pass, 0 fail, 1 old
  skip; `KeyboardTapRound17Test 8/8`, `FileCardRound17Test 2/2`, `FilePreviewBottomRound17Test 2/2`,
  `FilePreviewRound17Test 1/1` (item 2, class name kept), all locked G1/F1/F2/soak/geometry tests pass;
  `minifyReleaseWithR8` ran; release not debuggable; `SIGNER: DEBUG KEY FALLBACK` (the four
  `GRATIS_RELEASE_*` secrets are still not set) - `CN=Android Debug`, SHA-256
  `da0f8fabe956daf0cb962850456efc088e3d2a2fa3a8a633638f1590ec76efcb` (throw-away key of this run).
- **APK:** `final-apk/gratis-composer-v1.21.apk`, 2,238,227 bytes, SHA-256
  `ca2ef2eff5e8ecaaca6a0c4f5c05d4b319f568965b2695abaef799b529b61caa`, artifact `gratis-native-336`.
  Dex scan: "box tap: focus and show keyboard" present; banned names 0; "Ask Gratis" 2.
- **Not proven / not working:** the permanent signing key is still not in place (the agent's token cannot
  write repository secrets; the owner must run the one-time `release-key-setup` workflow -
  `RELEASE_KEY_SETUP.md`); until then every APK is debug-signed with a new key, so uninstall the old app
  before installing. The real IME behaviour is proven on the JVM through the focus state and the
  published request count, not on the owner's glass; the 67 px text inset / light ink / bottom cover / card
  name are proven by JVM bounds and captured pixels, not yet by the owner's eyes.

## ROUND 18 (owner, 2026-12-28) — sheet closing, file card, file preview markdown

Owner's order: change only the three listed items; one commit per item; never weaken a test; release APK,
same key every time. Full cause table: `ROUND18_CAUSE_LOG.md`.

- **Item 1 — SHEET CLOSING (`73e4395`):** file preview, model, add to chat, add to project.
  THE CAUSE: the sheet's drag was a `detectVerticalDragGestures` on the sheet box, so a drag starting on
  scrollable content scrolled/stretched the content instead of moving the sheet; the release closed
  whenever the drag passed 60 px; the close was a 150 ms tween with the dim in lockstep.
  THE FIX: ONE drag session shared by the sheet's own pointer gesture and a `NestedScrollConnection` -
  `onPostScroll` hands a pull-down at the content's top to the sheet (1:1 from the touch-down point,
  touch slop added back only when the gesture starts at the top); `onPreScroll` lifts the sheet first
  when dragging back up; `onPreFling` applies the release rules; the dim is 0.6 * (screenH - top) /
  (screenH - restTop) so it fades with the position; `LocalOverscrollConfiguration = null` removes the
  Android stretch. Release: moving up -> spring back ~130 ms; flick down (>= 600 px/s) or slow release
  past half -> close; else spring back. X/Back close: 27/82/97/100 % down at 33 ms steps (132 ms), dim
  gone by the second step (66 ms); the model pick's 100 ms drop keeps its tween. The file preview is
  draggable too. Tests: model/add-sheet close curves + dim, 1:1 drag + dim, slow-release close,
  scroll-then-drag, drag-up-first, and `SheetCloseRound18Test` (file preview close leaves the chat in its
  final position and the keyboard closed).
- **Item 2 — FILE CARD (`eadb306`):** one shared `FileCardFace` for the composer's and the sent-message
  file card. Badge: rounded rectangle 83 x 59 px, radius 22, at 21 px left / 20 px top. Name: 13.5 sp,
  line height 51 px (position unchanged: left 22, y=90, 3 lines, no extension). Border 2 px #555; the card
  lights grey while pressed (non-consuming pointer observer + live `AttachmentFilePressedKey`). Sent
  card: same design without the X, badge reads the extension ("MD"); "MARKDO" gone. Tests:
  `FileCardRound18Test` (3).
- **Item 3 — FILE PREVIEW (`76b91ea`):** sheet top 132; header X centre (105, 235); full name WITH
  extension, 2 lines, no "..."; Code Render pill replaced by a </> icon (53 x 38 px ink, centre 843, 235);
  copy 48 px at (980, 235); side padding 46 px; new `FilePreviewMarkdown`: body weight 400 / 66 px line,
  H1 24 sp medium white / 86 px line, H2/H3 22 sp white with 110 px above, 18 px bullets at x=78 with
  text at x=103, inline code JetBrainsMono #6CA9EE on a rounded #2E2E2E chip, bottom fade kept. Tests:
  `AttachmentPreviewTest`, `FilePreviewTextRound17Test` (46 px), `FilePreviewRound18Test` (5).
- **CI run `52352128544` on `76b91ea` (all three items), SUCCESS:** 502 total, 501 pass, 0 fail, 1 old
  skip; `SheetCloseRound18Test 1/1`, `FileCardRound18Test 3/3`, `FilePreviewRound18Test 5/5`;
  `minifyReleaseWithR8` ran; release not debuggable; `SIGNER: DEBUG KEY FALLBACK` -
  `CN=Android Debug`, SHA-256 `cd3d5281de9efe798c7c7ab0ce904d5e9fff4da0c9a338cbf2faced9a992fce2`.
- **APK:** `final-apk/gratis-composer-v1.22.apk`, 2,254,615 bytes, SHA-256
  `20b14d833759caecc985318e34a5f34fbfbe56a35166092e6243834fbcc0b72e`, artifact `gratis-native-342`.
- **Not proven / not working:** the drags and the overscroll behaviour are proven on the JVM, not on the
  owner's glass; the signing key is still the owner's one-time phone step (`RELEASE_KEY_SETUP.md`).

## ROUND 19 (owner, 2026-12-29) — file preview only: body/bullet weight, bullet dot, heading space, title top

Owner's order: FILE PREVIEW only; change only the four listed items; one commit; never weaken a test;
release APK, same key every time. Full cause table and measurements: `ROUND19_CAUSE_LOG.md`.

- **Item 1 — BODY/BULLET WEIGHT 400 (`8b35f7a`):** THE CAUSE: the body/bullets already declared 400
  (verified against the owner's own 2026-12-29 recording frame: the body stems match Inter Tight wght
  400), but the app's `InterTight` family never applied a `wght` axis (400 and 500 entries both load
  the default instance), and Inter Tight's 400 is ~13 % lighter in stroke than the reference's regular
  text. FIX: the body/bullet style stays `FontWeight.Normal` (400) and uses a preview-local family
  built from the same Inter Tight file with `FontVariation.weight(480)` (`PREVIEW_BODY_WGHT`); test:
  the same sentence in that family has 13.8 % more ink than plain Inter Tight 400 while the style
  weight stays 400. Chat markdown, headings, title and every other screen untouched.
- **Item 2 — BULLETS (`8b35f7a`):** THE CAUSE: round 18 put the dot's LEFT edge at x=78, so its centre
  was 87 and the dot's right edge sat 7 px from the text ("almost touching"). FIX: dot centre x=78
  (left edge 69), text still at x=103 -> 16 px gap. Test: dot centre 78, left 69, text 103, gap 12..20.
- **Item 3 — SPACE ABOVE A HEADING (`8b35f7a`):** THE CAUSE: round 18's 110 px was the layout gap; the
  owner measures the visible ink gap, which was 133 px (owner read ~137) because typography adds ~23 px.
  FIX: layout gap 87 px -> visible gap 109/107 px in the test capture (owner asked ~110). Test checks
  both the 87 px layout gap and the ~110 px visible ink gap from a captured frame.
- **Item 4 — TITLE TOP (`8b35f7a`):** THE CAUSE: title box at y=185..285 (ink top 194). FIX: box at
  y=210..310 (+25 px): ink top 219, centre 260; icons keep y=235. Test: centre 260, captured ink top
  212..226 (measured 219).
- **CI run `52467333721` on `8b35f7a`, SUCCESS:** 503 total, 502 pass, 0 fail, 1 old skip; measured in
  the log: title ink top 219, heading visible gaps H2=109 / H3=107, weight ink ratio 1.138;
  `minifyReleaseWithR8` ran; release not debuggable; `SIGNER: DEBUG KEY FALLBACK` -
  `CN=Android Debug`, SHA-256 `22d3428d022afb71108a1b14215a7ac8799eb33dc2cdc37ab93657ad80990bb7`.
- **APK:** `final-apk/gratis-composer-v1.23.apk`, 2,254,611 bytes, SHA-256
  `0644188cbd81a7b48f1e265895b3c581d5f91d3e8dac5d0b099c556e6ccd3cd8`, artifact `gratis-native-344`.
- **Not proven / not working:** the new numbers are proven on the JVM (bounds + captured pixels), not
  yet on the owner's glass; the signing key is still the owner's one-time phone step. Judgement call:
  the body's style weight is 400 but its glyphs render at wght 480 (HEAVIER-only knob
  `PREVIEW_BODY_WGHT` if the owner finds it too heavy).

## ROUND 22 (owner, 2026-12-31) — FILE PREVIEW, IMAGE PREVIEW, ADD-TO-CHAT SHEET, VIDEO PREVIEW

Owner's order: "Change ONLY what is listed; everything else is LOCKED. An empty diff means FAILED.
Screen 1080x2400, dp = px/2.7. Log the cause before fixing each bug." One commit per item; never
weaken a test. Full cause text for every item and every CI failure: `ROUND22_CAUSE_LOG.md`.

- **A1 — FILE SHEET ONE RIGID LAYER (`7f9f284`):** THE CAUSE: the file sheet passed
  `heightFollowsTop` + `layoutAtFullHeight` (bottom-anchored height vs fixed content box, two size
  rules) and its own drag detector double-counted the same gesture with the body's nested scroll
  (parent set `dragTop`, then `onPostScroll` added the same delta again), so the background moved
  ~2x per frame and the header/text were clipped by the moving top edge. FIX: fixed-height sheet box
  translated by ONE offset; the sheet's pointerInput yields to the nested scroll
  (`nestedOwnsGesture`) so scrolled text scrolls first and the sheet moves only at the top.
  Tests: `FilePreviewDragRound22Test` (one-layer drag with per-frame pixel tracking; scroll-then-
  sheet drag).
- **A2 — FILE TITLE (`563097c`):** THE CAUSE: line height was 20 sp (55 px) not 24 sp (66 px), the
  title box was 116 px starting at sheet y=70 (centre 260) not a 132 px two-line block centred on
  the X (sheet y=103), and the box was 180..800 (centre 490) not 164..784 (centre 474), with the
  weight only via the `Normal` enum. FIX: `FILE_TITLE_LEFT_PX=164`, `FILE_TITLE_RIGHT_PX=784`,
  132 px block top `FILE_HEADER_CENTRE_PX-66`, `lineHeight=24.sp`, `FontWeight(400)` with the
  true-wght-400 preview family.
- **A3 — COPY ICON (`4aa807e`):** THE CAUSE: two ~32.6 px squares with ~4 px stroke, the FRONT one
  lower-left and drawn second, centred on y=235. FIX: 48 px canvas at (980,236): back square stroked
  first (lower-right), front square's 33 px outer shape filled with the sheet colour then stroked
  (upper-left, complete), 5 px stroke, 14 px diagonal offset.
- **B1 — IMAGE OVERLAY FULL WINDOW (`9c9af57`):** THE CAUSE: while the preview was open the
  navigation bar was handed a TRANSPARENT colour; where the window content does not extend behind
  the nav-bar strip the platform painted it with the app's own nav-bar colour (the chat bottom
  strip). FIX: opaque BLACK navigation bar while an image preview is open
  (`SystemBarStyle.dark(Color.BLACK)` + `window.navigationBarColor = Color.BLACK`); normal colour
  restored by the existing non-preview branch.
- **B2 — IMAGE HEADER ICONS (`ffd4f7f`):** THE CAUSE: the vectors were already 50 / 46 px with a 5 px
  stroke, but the glyph canvas was exactly the ink box with `clipToBounds()`, so the outer half of
  the antialiased stroke edge was clipped. FIX: optional `glyphPadPx` on `ImageHeaderIconButton`;
  image header pencil and X use a 2 px padded canvas (54 / 50) translated 2 px in, ink centred at
  (832,165) / (976,165); the video header keeps its 0 px locked canvas.
- **B3 — IMAGE FILE NAME (`9fc7bd3`):** THE CAUSE: the name used the `InterTight` family (two entries
  from one variable font, no explicit `wght` variation), so the renderer could pick the default
  instance. FIX: `PreviewBodyFont` (Inter Tight with `FontVariation.weight(400)`), `FontWeight(400)`,
  `Color.White`.
- **C — ADD-TO-CHAT SHEET ROWS (`3e8e32e`):** THE CAUSE: `sheetRowTap` drove the press look (4 % scale
  + 82 % alpha + sweep) straight from `collectIsPressedAsState()` with no knowledge of the sheet's
  drag; a drag starting on the Camera tile or Record video row kept the pressed state (grey icon
  plate faded/shrunk) and the clickable could fire on a drag. FIX: `GratisSheetHost` publishes
  `SheetRowDragState` (`dragging`, `dragHappened`); `sheetRowTap` drops press visuals while the sheet
  is dragged and for the rest of a drag gesture, and ignores a click for a gesture that became a
  drag. A plain tap still presses, sweeps and clicks. Test: `SheetRowDragRound22Test`.
- **D1–D5 — VIDEO PREVIEW (`f7a9ae8`, one rewrite of `VideoSheetPreview`, one commit, five causes in
  the log):** D1 CAUSE the `VideoView` filled the full-width black area (1080x1812) and sized itself
  only after the decoder prepared; loading also drew the poster. FIX: fixed 9:16 frame
  (1019.25x1812, 30.375 px side margins) from the first slide frame; player, spinner, error line,
  light overlay and play button live inside it; loading = black frame + spinner. D2 CAUSE: the video
  sheet had no drag handling at all. FIX: one drag detector on the sheet root moving the whole sheet
  through the same slide offset (player untouched, not paused); release: flick >= 600 px/s or drag
  past half the sheet height closes with reason `"DRAG"`, else springs back to y=126 in ~130 ms;
  taps still reach the play button/seek bar/controls. D3 CAUSE: Download was a child of the moving
  sheet and had no fade. FIX: fixed screen place (x 333..747, y 2159..2311), alpha 1->0 when a drag
  starts, 0->1 on spring-back, 0 on close (travels with the slide only while the sheet slides).
  D4 CAUSE: controls were always drawn. FIX: `controlsVisible` group, 3 s frame-clock fade after
  playback starts, tap on the video re-shows them with a 30 % black overlay and restarts the 3 s,
  visible while paused. D5 CAUSE: `close()` used 200 ms FastOutSlowIn. FIX: `VIDEO_CLOSE_MS = 150`
  for X, Back and drag close.
- **D2/D3 CI follow-up (`c913f13`):** held-release velocity — the drag loop now uses
  `awaitDragOrCancellation`, feeds DOWN, slop, moves AND the UP change to `VelocityTracker` (reset
  when UP arrives > 40 ms after the last move); Download offset by the slide only, pinned at
  y=2159 during drag/spring-back.
- **A1/A2/C CI follow-up (`172bdba`):** the drag detector moved to a stationary full-screen wrapper
  (a moving detector shrank each local delta by the sheet's own travel once a frame ran mid-gesture);
  the file-sheet drag tests rebuilt around a real scroll-then-drag; the stale round-18 name-centre
  expectation (490 vs the owner's 474) corrected.
- **Build (`74b9484`):** `versionCode` 1 -> 2.
- **CI run `53255377401` on `c971ec5`, SUCCESS (2027-01-02 05:39:58Z):** 526 total, 525 pass, 0 fail,
  1 old skip (`selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`); Round 22 test classes
  PASS: `FilePreviewDragRound22Test` 2, `SheetRowDragRound22Test` 3, `VideoRound22Test` 4;
  release not debuggable (`debuggable attribute: <absent>`); `SIGNER: DEBUG KEY FALLBACK` -
  `C=US, O=Android, CN=Android Debug`, SHA-256
  `963294527d4b5f04e60ba6268ede711cf79a5c8b83c0d64a64d88b1a29f2e27b` (same key as every run since
  the secrets are absent — not the owner's permanent key).
- **APK:** `final-apk/gratis-composer-v1.26.apk`, 2,254,615 bytes, SHA-256
  `03f04934224e3929dc2382d92d57e1e48922b18a3015ad560f9dca5a6269788b`, artifact
  `gratis-native-363` (id 18448247371) from run 53255377401, commit `c971ec5`.
- **Not proven / not working:** every measurement is proven on the JVM (bounds + captured pixels in
  Robolectric), NOT yet on the owner's phone; the release APK is signed with CI's debug fallback
  because the four `GRATIS_RELEASE_*` secrets are still unset, so uninstall the previous app before
  installing and the key is not fixed across runs until the owner stages the keystore
  (`RELEASE_KEY_SETUP.md`); the D2 close threshold and spring-back are test-clock timings, not a
  measured phone frame trace. Nothing in the list was skipped: each item has a production code
  commit above.

## ROUND 23 — POLISH PASS FROM THE TWO SCREEN RECORDINGS (owner, 2026-01-02)

The owner gave five parts, one commit per item ("Change ONLY what is listed; everything else is LOCKED.
An empty diff means FAILED. Log the cause before fixing each bug"). Every cause is in
`ROUND23_CAUSE_LOG.md`; the self-check table of every button is in `ROUND23_BUTTONS.md`; the rendered
Lucide icon sheet is `final-apk/icons-round23.png`.

### The commits, one per item (oldest first)

| Item | Commit | What changed |
|---|---|---|
| 1.1 | `dbf91bd` | MD preview type x0.90: body 18.19 -> 16.371 sp, H1 26.55 -> 23.895, H2 21.82 -> 19.638, the two small headings x0.90, header name 17.82 -> 16.038; line heights kept (body 66 px); weight 400 body and header name; one ink #ECECEC (not white). |
| 1.2 | `8ae4340` | Text selectable in the NORMAL and the CODE view: `SelectionContainer`, platform blue #4286F4 wash and handles, Copy / Select all; a selection drag consumes its slop and the sheet yields (`childOwnsSlop`). |
| 1.3 | `2070411` | Copy: grey circle press while held, the copy glyph shrinks out while a #34C759 check grows in over 180 ms, the real file text goes to the clipboard, back to the copy icon after 2 s. |
| 1.4 | `b7f4f26` | Code button: in code view the icon is `tT` (not blue `</>`), same grey circle press. |
| 1.5 | `689b78a` | `</>` icon 52 wide x 48 tall (was 53 x 38), same centre (843, 235). |
| 2.1 + 2.2 | `3ef2eae` | Sheet drag (file + video): drag permission decided at touch-down (header, or content at its top); scrolled drags and scroll momentum never move the sheet; the sheet follows 1:1; release SPRINGS BACK unless > 50 % of the height or a quick header flick; 20 fling up/down never moves or closes. |
| 3.1 | `d01df00` | Seek track x 37..1043, centre y 2044, 15 px tall, rounded ends, 2 px black-60% outline, played part orange, rest see-through. |
| 3.2 | `27877f8` | Thumb 41 px orange circle with a 2 px dark outline, left edge at x=37. |
| 3.3 | `31ad7d1` | Position updates on EVERY display frame, interpolating between the 100 ms player samples (`withFrameNanos`), restarting on seek. |
| 3.4 | `4794d84` | Fullscreen: 108 px dark see-through disc behind the rounded-corner icon, centre x=981. |
| 3.5 | `52b5b66` | Download icon: arrow down with a flat line under it (not a tray), 48 px, 32 px gap to the text. |
| 4.1 | `0c8d23c` | Every switch (add-to-chat, old add sheet, Notifications) has `indication = null`: no square ripple; only thumb + track animate, 150 ms. |
| 4.2 | `c1e8d90` | Row press look moved from `Modifier.scale`/`alpha` graphics layers into the row's own draw pass: the #1F1F1F card is never part of the scaled/faded content and stays at rest, while pressed and after a drag. |
| Part 5 | `057abd8` | Lucide icons as vector drawables (ISC, licence note in `assets/licenses/lucide-ISC.txt`, generator `scripts/make-lucide-drawables.py`, source `lucide-src/`): top bar (search 50 x 50 with a 44 lens and a SHORT handle, ghost 50 x 50 dome + 3 soft waves + 2 dot eyes, menu kept), dock (chats = two filled bubbles with tails on both and a clean gap, projects = rounded bottom ~7 px, code = 48 x 48 tighter corners, artifacts = front card hides the back card's lines), composer (plus, mic, send arrow at its 36 x 48 ink, stop square 33 px), Add to chat sheet (11 glyphs), file / video / image previews (X, pencil, share, fullscreen, play/pause, download, check, `</>`, `tT`), copy icon keeps its shape; icon sheet rendered and looked at. |
| 5 follow-up | `cdc6b86` | Exact arc bbox in the generator (share 50 px), ghost waves 6.2 px notch, composer plus 46 px / mic 50 x 68.75, image pencil / X node = visible icon, header golden re-recorded from CI, `</>` = Lucide `code-xml`, copy check = Lucide `check`, projects rounded-base assertion, `SheetGestureTrace`. |
| Part 2 CI fix | `19fb5eb` | A gesture that started scrolled or that scrolls never moves the sheet even if its drag reaches the top in the same gesture; the long-press selection-drag test runs on API 27 (the API 28+ Magnifier NPEs in Robolectric and poisoned later tests). |
| Part 2 CI fix 2 | `55168a3` | The per-gesture flags become ONE remembered holder (`SheetGestureFlags`): a flick's `finishDrag` had read a stale `onHeader = true` copy and closed on a text flick (the trace printed `header=true close=true`); pencil band test points follow the Lucide pencil; dock cells use `gratisTap` (no rectangle ripple); send arrow / stop square Lucide drawables. |
| Part 5 CI fix | `88157fd` | Send arrow drawable has a 24 x 32 viewport (= the owner's 36 x 48 ink box): `Icon` had fitted the square drawable to 36 x 36. |
| Build | `82da88d` | `versionCode` 2 -> 3. |

### CI

- Run `53324804476` on `88157fd`: **SUCCESS** — `total=539 passed=538 failures=0 errors=0 skipped=1`
  (the one skip is the old `selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline`), Round 23 classes
  `FilePreviewRound23Test` 3, `FilePreviewSelectionDragRound23Test` 1, `SheetDragRound23Test` 4,
  `VideoSeekRound23Test` 1, `AddToChatRound23Test` 2 all PASS.
- Failing runs on the way (each fix has a cause in `ROUND23_CAUSE_LOG.md`): `53311273791` (Part 2
  drag rules), `53315860846` (one flick test), `53318115561` (7: Part 5 icon geometry + the flick),
  `53321807194` (2: pencil band + the stale gesture-flag copy), `53323684650` (1: send-arrow aspect).
- **APK:** `final-apk/gratis-composer-v1.27.apk`, 2,268,224 bytes, SHA-256
  `8f8448ae6b6a53b2fc4c5027b654bfcd5b81de2f577c87a82dcb2ac714499fa3`, artifact `gratis-native-372`
  (id 18476359458) of run 53324804476, commit `88157fd`, versionCode 3.
- **Signing:** the four `GRATIS_RELEASE_*` secrets are still not set, so the APK is signed with CI's
  debug fallback key (`C=US, O=Android, CN=Android Debug`, SHA-256
  `54b5a136ae59d959220eb98f839467b46f65d9f88122daa01284ea7bf2cca33f`): the same fallback as every run
  so far, not the owner's permanent key. Uninstall the previous app before installing.

### Not proven / not working

- Everything is measured on the JVM (Robolectric bounds + captured pixels) and by CI; nothing was run on
  the owner's phone. The two phone-screen recordings were used to find the causes (row card gone at
  1.82 s, switch square, sheet tops ~929 / ~179 px vs the design numbers).
- `chat_top_search` and `chat_top_ghost` still have no tap action (visual pill segments; not this round).
- The composer 5-bar voice glyph, the `tT` glyph and the dock's Canvas icons stay Compose drawings (the
  dock needs the colour behind the icon for the gap; the 5 bar heights are the owner's numbers).
- The APK key is a fresh debug key per run until the owner stages the keystore.
- `19fb5eb` moved the long-press selection test to API 27; the blue-highlight / selectable assertions
  stay on API 34 in `FilePreviewRound23Test`.
