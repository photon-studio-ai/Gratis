# ROUND 9 CAUSE LOG (owner, 2026-12-25)

This file is written BEFORE each fix. Each cause below was read from the code on disk, not guessed
after the fact. The owner's four items are independent; each item has its own commit.

## 1. IMAGE PREVIEW FADE — black does not fade with the layer

Cause (read in `ui/AttachmentPreview.kt`, `ImagePreview`): the root Box applies its modifiers in this
order:

```kotlin
.fillMaxSize()
.background(Color.Black)
.graphicsLayer { alpha = currentAlpha }
```

Compose modifiers apply from the outside in. `graphicsLayer { alpha = currentAlpha }` creates a layer for
the content that FOLLOWS it (the image area and the header), but `.background(Color.Black)` is applied
BEFORE the layer. The black is therefore drawn by the outer background modifier at full alpha and is not
part of the fading layer. On open the screen shows opaque black on the first frame and only the image and
header fade in under it; on close the image and header fade out over an opaque black that is then removed
in one frame when the overlay is disposed. The existing alpha semantics only reported the Animatable value,
so the tests never saw that the black ignored it.

Fix: put the one `graphicsLayer { alpha = currentAlpha }` OUTSIDE (before) `.background(Color.Black)`, so
the layer contains the black background, the image and the header. Keep the linear 100 ms open / 130 ms
close.

## 2. SEND OVERLAP — the typed text is still drawn while "Sending..." shows

Cause (read in `ui/VoiceComposer.kt`): the field is a controlled `BasicTextField(value = fieldValue, ...)`
but `fieldValue` is only brought in line with `text` by `LaunchedEffect(text)`. The send button runs
`currentOnSend(text.trim()); text = ""`. `text` becomes empty immediately, so the same composition shows
the `"Sending..."` placeholder (`if (text.isEmpty())`), but `fieldValue` still holds "Hi" until the effect
runs on a later frame. `inner()` draws the old `fieldValue` over the new placeholder for those frames.

Fix: clear BOTH `fieldValue` and `text` synchronously in the same event as `currentOnSend`, in every path
that sends from the box (send arrow and voice auto-send). Also make the field draw empty whenever `text` is
empty so a stale `fieldValue` can never be painted over the placeholder.

## 3. CHAT STAYS AT BOTTOM — only message growth follows, not layout growth

Cause (read in `ui/ChatScreen.kt`, the chat list): the only auto-follow is
`LaunchedEffect(messages.size, lastLength, streaming)`, which follows when message text/size changes. When
a photo is added the composer animates taller (`attachmentLift`), and when the keyboard opens the page's
bottom padding (`composerPageBottomGapDpFor(imeNowPx, ...)`) grows; both shrink the list viewport and
therefore raise `listScroll.maxValue`, but nothing in that effect is keyed on layout. The scroll position
stays where it was, so the last reply slides under the composer and `listScroll.canScrollForward` becomes
true, which draws the scroll-down arrow. The arrow simply tests `canScrollForward`, so it is shown even
while the list was at the end before the height change and sits over the visible message.

Fix: track whether the list was at the bottom (user intent, initial layout at the top stays at the top) and
whether a new `maxValue` came from content growth or from the viewport shrinking. If the list was at the
bottom, follow the new end: instant `scrollTo` for viewport/composer/keyboard changes (so the last reply
stays above the composer on every height frame), animated `animateScrollTo` for streamed content as before.
If the user had scrolled up, do not move the list. Hide the arrow while following; show it only when the
user is genuinely scrolled up and the list can still scroll forward.

## 4. SMALL VISUALS

### 4a. Thumbnail remove button

Cause (read in `ui/ComposerAttachmentStrip.kt`, `RemoveCircle`): the disc is drawn as `#EDEDED` and then a
second `drawCircle` paints a `#40000000` ring 3 px wide just inside the edge; the X is drawn with
`stroke = 66 * 0.155 = 10.23 px` and `inset = 66 * 0.31 = 20.46 px`, which with round caps gives a visible
X about 35–36 px across with an ~11 px stroke.

Fix: fill `#EEEEEE` only (no ring). Draw the X with a 4 px stroke whose visible round-cap ink is 32 x 32 px
(centres: start 19, end 47 in the 66 px canvas; 19 - 2 = 17 and 47 + 2 = 49 → 32 px).

### 4b. Preview file name size

Cause (read in `ui/AttachmentPreview.kt`): `IMAGE_PREVIEW_NAME_SIZE_SP = 17.92f` is 16 sp x 1.12 and gives
the owner's measured 37 px digit height, not the requested 33 px. Weight/white/position are already the
round-8 values (400, white, x=88, centre y=165).

Fix: size x0.9 → 16.128 sp, keep weight 400, pure white, left x=88 and centre y=165. The header golden is
re-recorded for the new size and the pencil change below.

### 4c. Preview pencil eraser band

Cause (read in `ui/AttachmentPreview.kt`, `drawPencilVector`): the path is only the pencil outline plus its
rounded top; there is no short diagonal band line across the top (eraser end).

Fix: add a short diagonal band line near the top of the pencil, inside the existing 50 x 50 glyph and
unchanged centre (832,165), drawn in the same white 5 px stroke so the visible outer size and position do
not change. The pencil tip/outline stays; the centre stays empty.

## OUTCOMES (measured in CI, 2026-12-25)
- Item 1: run `51738986836` green; `ImagePreviewRound9FadeTest` passes and the old `.background` before
  `.graphicsLayer` order would fail its first-frame and mid-fade pixel checks.
- Item 2: run `51740766867` failed only on the new test's fixed-frame read; the test now steps frames and
  asserts "Sending... never coexists with typed text". Run `51742522895` / `51744268604` pass it.
- Item 3: `ChatBottomFollowRound9Test` passed in `51740766867` and every later run.
- Item 4: `ComposerAttachmentThumbnailUiTest` (new remove spec) and `ImagePreviewRound9SmallVisualsTest`
  passed in `51742522895` / `51744268604`; digits-only name ink 33 px ±2, pencil ink 50 x 50 at 807..856 /
  140..189, eraser band white, body empty. Header golden re-recorded and matches 0/280800 in
  `51744268604`.
- The four code commits are `ccbb217`, `826b290`, `96d70c4`, `bf0f148`; a docs-only commit follows.
