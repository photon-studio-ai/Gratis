# ROUND 17 — KEYBOARD TAP, FILE PREVIEW TEXT, FILE PREVIEW BOTTOM, FILE CARD NAME

Owner's order, 2026-12-28: "Change only what is listed; everything else is LOCKED. An empty diff means
FAILED. ... Never write Claude, Anthropic, Fable, Opus, Sonnet or Haiku in the app." One commit per item,
green CI, never weaken a test, log the cause first, release APK signed with the same key every build.

Commits (in order):
| item | commit |
|---|---|
| 1 — KEYBOARD: a tap anywhere in the chat box focuses the field and shows the keyboard | `8a5dae7` |
| 2 — FILE PREVIEW TEXT: light ink like the chat replies, 67 px padding both sides | `c604884` |
| 3 — FILE PREVIEW BOTTOM: covers to the screen bottom, no Download button, text fades out | `bc8dd24` |
| 4 — FILE CARD: name below the MD badge and the X, left aligned, 22 px in, first line y=90 | `39236d2` |

## CI failures on the way (seen in the logs, cause → fix)

| run | what went wrong | cause | fix |
|---|---|---|---|
| `52283066715` | compile: `KeyboardTapRound17Test.kt:137 Unresolved reference 'click'` | the UI test file used `click(Offset)` inside `performTouchInput` without importing `androidx.compose.ui.test.click` | import added |
| `52284111054` | G1 and F2 recorded a `box tap` show request while the field was focused and the keyboard was up | `fieldFocused` was FALSE at the tap: the composer's `onFocusChanged` observer was placed AFTER `.focusRequester(...)` in the modifier chain and never received the focus events (it had only ever been a debug-log line) | the observer moved ABOVE `.focusRequester` (the documented order); and the decision was then simplified to the keyboard alone: **keyboard already up → no request at all; keyboard down → always request** (see below) |
| `52284111054` | FileCardRound17Test: `badge left expected 44, was 58` | the badge's `testTag` sat after the inner `padding(horizontal = 14)`, and a semantics node's bounds start after the padding before the tag | `testTag` moved before the inner padding (bounds = the badge's outer rectangle) |
| `52285803319` | FileCardRound17Test: `name top 112, badge bottom 116` | the 11 sp text plus 5 px vertical padding made the 22 px-offset badge 72 px tall → its bottom at 94 px inside the card, 4 px below the name's first line at 90 | badge vertical padding 5 px → 2 px (badge 66 px tall: 22..88, clear of the name at 90) |
| `52288255365` | KeyboardTapRound17Test: a tap at the far left did NOT focus the field (all 7 tap tests) | `keyboardUpNow` was `keyboardVisible || WindowInsets.isImeVisible`, and the JVM test environment reports `isImeVisible` **true with no keyboard at all**; so the tap thought the keyboard was already up and made no request | the live flag is `keyboardVisible` alone - the same flag the card's state machine uses: the live IME inset (>0 and not closing) or the test's override - which is exactly what the phone reports |

### The final keyboard rule (commit `8a5dae7`)
* A touch down in the box that is NOT on a control (+, model pill while enabled, typed waveform,
  mic, send/voice/stop disc, any attachment card) and the **keyboard is DOWN** → the one
  `KeyboardController` is asked to show: `focusRequester.requestFocus()` then `keyboard?.show()`. This is
  the same whether the field had focus (the caret-with-closed-keyboard state after Back) or not (the
  left part of the closed box, where the field's own bounds never reach).
* **Keyboard UP** → a tap in the box makes NO focus and NO keyboard request at all (the owner's G1 rule:
  re-asking restarts the IME and flickers for 2-4 frames; F2's selection gestures stay silent too).
* Tapping a control does its own job and never opens the keyboard; a card tap opens the preview.
* `fieldFocused`/`onFocusChanged` (reordered) and `composer_surface`'s `ComposerKeyboardShowCountKey`
  stay for tests/diagnostics; they no longer decide anything.

## THE KEYBOARD CAUSE (item 1 — logged before the fix)

The owner asked: "In my recording the box sometimes shows a caret with the keyboard closed. Log the cause
first (tap area too small, something covering it, or the field already focused so a tap does nothing)."

Read from the code `gratis-native/app/src/main/java/com/gratis/app/ui/VoiceComposer.kt` at commit `90621c2`:

1. **THE TAP AREA WAS TOO SMALL (the main cause).** Since "variant B", the composer card's touch handler was
   a LOGGER ONLY:
   ```kotlin
   .pointerInput(Unit) {
       awaitEachGesture {
           val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
           DebugLog.add("TAP", "...")   // writes a log line and nothing else
           caretTapTick++
       }
   }
   ```
   Nothing in the file called `requestFocus()` or `keyboard.show()` on a tap. The only thing that could
   focus the field was the `BasicTextField`'s own tap handler, which handles ONLY its own 66 px-tall
   bounds. While the box is closed (the resting bar), those bounds are translated 130 px to the RIGHT
   (`fieldOpen = 0` -> `translationX = 130 dp`), so the left part of the box - the whole left gap, the
   left padding and the area where the hidden model pill sits - had **no field at all** under the finger.
   A tap there did nothing (the logger wrote "TAP" and stopped).
2. **THE FIELD WAS ALREADY FOCUSED, SO A TAP DID NOTHING.** The owner's "caret with the keyboard closed"
   is exactly the state after the keyboard is closed with Back: the field keeps its focus (variant B
   removed the `focus.clearFocus` effect), and the hand-drawn caret is always drawn in the closed bar
   (`caretOn || !inBCard`). Tapping the field again changes no state (it is already focused), and Compose
   never asks the IME to show for a focus event that did not happen - so the keyboard stayed down for ever
   until the field lost focus and regained it.
3. **Nothing was covering the box.** The scrim/dock/sheets are not on the chat screen path while the box
   is visible; the logger's "TAP" line proved the down events DID reach the card. The two causes above
   are the whole of it.
4. **The G1 special case** (locked test `ComposerG1TapNoKeyboardRestartUiTest`): when the field is focused
   AND the keyboard is already up, a tap must make NO show/hide request at all - asking again restarts the
   IME (a 2-4 frame flicker in the owner's earlier recording). The fix keeps that rule exactly.

### The fix (item 1, commit `ca1f627`)
* The ONE `KeyboardController` gate is wired back: `PlatformKeyboardController(softwareKeyboard,
  focusManager, focusRequester)` = `focusRequester.requestFocus()` then `keyboard?.show()`. The
  `keyboardControllerOverride` seam (previously ignored) now injects a recording fake for tests. The
  after-picker `focusRequestToken` and the new box tap both go through it.
* The composer surface's Initial-pass pointer handler (still non-consuming, so the caret and every
  control keep working) now DECIDES on every touch down: a down that is NOT on a control calls
  `requestKeyboardForTap()` - focus + show - **even when the field already has focus**. When the field
  is focused and the keyboard is up (`keyboardVisible || WindowInsets.isImeVisible`, read live through
  `rememberUpdatedState`) no request is made at all (the G1 rule).
* Controls are recorded as root rectangles as they are laid out (plain remembered holders, no state
  invalidation): the `+` button, the model pill (only while enabled - open or carrying attachments), the
  typed waveform, the mic, the send / voice / stop disc and each attachment CARD (`onTileBounds` from
  `ComposerAttachmentStrip`). Blank space around the cards is NOT a control: a tap there is a box tap
  and opens the keyboard. Tapping a card, `+`, the pill or a circle does its own job and does NOT open
  the keyboard.
* `onFocusChanged` records `fieldFocused` again; the show-request count is published on
  `composer_surface` as `ComposerKeyboardShowCountKey` for the JVM tests.
* Tests (new `KeyboardTapRound17Test`, 8): far left / left half (hidden pill area) / middle / right of
  the closed box each focus and ask to show exactly once; an already-focused field with the keyboard DOWN
  asks again; with an attachment (left / middle / right of the text row ask, the card opens its preview
  and does not ask); `+` and the open model pill fire their callback and do not ask; ChatScreen new chat,
  existing chat and new chat with an attachment (left/middle/right); after the keyboard closes: field
  keeps focus, the caret is still drawn, and left / middle / right taps ask again.

## ITEM 2 — FILE PREVIEW TEXT (commit `8c4d468`)

**Cause:** the file preview sheet is its own overlay (not inside the app's `Scaffold`). Compose's
`LocalContentColor` there is the default **black**; the chat replies look light because the Scaffold
provides `contentColorFor(background)` = `onBackground` (`#FAF8F7` in the dark theme; measured from the
chat screenshot: the reply ink is exactly `(250,248,247)`). `MarkdownContent`'s `Text`s set no colour of
their own -> body, bullets, headings, numbers, tables and code were `#000000` on the `#181818` sheet:
invisible.

**Fix:** the file sheet's body is wrapped in
`CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground)` - the same
colour the chat replies inherit. The raw Code view uses `Color.Unspecified` so it inherits it too. The
text column is padded **67 px on both sides** (was 33 px) for the markdown, the code view and the binary
file block. The list bullet keeps the chat's hanging indent (13 dp left of the 67 px column, about 31 px
from the edge - clear of the edge).

**Test** (new `FilePreviewTextRound17Test`): every listed element (heading, body, both bullets, both
numbers, the table row) has its text node left edge at 67 px; the code line is at least 67 px in and ends
before the right padding; a captured 1080x2400 frame of the sheet shows >1500 light pixels in the body,
the dominant ink is exactly `#FAF8F7`, no ink touches the left edge (leftmost >= 26 px - the hanging
bullet) and no ink crosses the right padding (rightmost <= 1015 px, >= 880 px so the text really uses
the column); the Code view also draws light ink starting at 67 px.

## ITEM 3 — FILE PREVIEW BOTTOM (commit `4f9d9db`)

**Cause:** the file preview ran in a separate `Dialog` window (the shared `GratisSheetHost`). The
platform may keep a Dialog window clear of the bottom system-bar area, so the sheet's bottom edge sat
above the bottom of the screen and the chat's bottom bar showed through beneath it. The sheet also had
a Download footer the reference does not have.

**Fix:** `GratisSheetHost` gained `inWindow: Boolean = false`. With `true` it draws the same scrim +
sheet straight into the caller's own full-screen box (the activity window, edge to edge) instead of
opening a Dialog; every other sheet (model, add-to-chat) keeps its Dialog unchanged. The FILE sheet
passes `inWindow = true` (it is already rendered in the activity's preview host, in-window like the
video preview), so it covers y=132..2400 - the chat's bottom bar cannot show under it. The Download
button and its 150 px footer are removed from the file sheet (no `preview_download` node, no
"Download" text for a file; the VIDEO preview's own Download is untouched). The text area runs to the
bottom of the sheet and fades out under the existing 140 px bottom fade (`preview_file_fade`, ending at
y=2400).

**Tests:** `AttachmentPreviewTest` now asserts the sheet has NO Download button and its bottom is the
screen bottom (2400). New `FilePreviewBottomRound17Test` (2): no Download node/text; sheet top 132,
right 1080, bottom 2400; a captured frame is sheet fill `#181818` at y=2380 and y=2392 on the left,
middle and right (the chat behind - `#101010` in the test - never shows under the sheet); the fade is
140 px tall and ends at 2400; and after scrolling a long file to its end the sheet still reaches 2400
with the fade.

## ITEM 4 — FILE CARD NAME (commit `6fe612f`)

**Cause:** the FILE card's name was ONE centred `Text` over the whole 264 x 264 card
(`align(Center).fillMaxWidth().padding(22)`), drawn in the same box as the badge and the X, so a 3-line
name ran over the "MD" badge at the top-left and over the remove X at the top-right.

**Fix (only the FILE branch of `AttachmentThumbnail`):** the badge is placed with an OFFSET at the
top-left, **22 px in**; the name is **LEFT aligned** (`TextAlign.Start`), its box starts **22 px from the
card's left edge** and **90 px from the card's top** (the badge ends ~88 px, the 66 px X circle ends
83 px), is 220 px wide (22 px from the right edge too = 264 - 44), max 3 lines with "..."
(`TextOverflow.Ellipsis`), white 15 sp / 19 sp, without the extension. The X stays the 66 px light circle
with its centre 50 px from the top and the right.

**Test** (new `FileCardRound17Test`, 2): card 264 x 264; badge at +22/+22; X centre at +50 from top and
right; name bounds left = card.left+22, top = card.top+90 (±3), width 220, right = card.right-22; the
name starts BELOW the badge (`badge.bottom <= name.top + 3`) and BELOW the X (`x.bottom <= name.top + 1`);
a very long name is clamped to exactly 3 lines, the 3rd line is ellipsized (`isLineEllipsized(2)`), the
first line is left-aligned at the box's left and the 3-line block stays inside the card.
