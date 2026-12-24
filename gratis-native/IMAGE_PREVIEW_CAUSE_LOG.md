# ROUND 6 (owner, 2026-12-24): IMAGE PREVIEW — CAUSES WRITTEN BEFORE THE FIX

Round 6 changes ONLY the image preview. The video page, file page, thumbnails, composer, header, dock,
sheets and every previously locked value are untouched. This file records the causes of the two
motion defects the owner reported (close ~360 ms; composer moving during open) and the two facts that
follow from them (the image ~20 px low; grey strips at the system bars).

## 1. Why the close took about 360 ms

`AttachmentPreviewOverlay` read `LocalView.current` at the TOP of its own composable, **before**
`Dialog(...)` (AttachmentPreview.kt lines 139–155):

```kotlin
val view = LocalView.current          // <- the ACTIVITY's view, not the dialog's
SideEffect {
    runCatching {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@runCatching
        ...
        window.setWindowAnimations(0)
    }
}
Dialog(...) { ... }
```

The activity root's parent is not a `DialogWindowProvider`, so `?.window` was null, `?: return@runCatching`
returned silently, and **none** of the window setup ran: no `FLAG_DIM_BEHIND` clear, no transparent
background, no `MATCH_PARENT`, no `setWindowAnimations(0)`, and no `window.attributes.windowAnimations = 0`
(which is the extra line Round 5 added to the sheet host, where `LocalView.current` was read INSIDE the
Dialog content and therefore did reach the dialog window).

So the image close was:

- 150 ms: `alpha.animateTo(0f, tween(150, ...))` (AttachmentPreview.kt line 193), and
- then `onDismiss()` cleared `previewItem` and disposed the Dialog; the platform Dialog still had its
  default window exit animation.

The audit checked our theme chain (`Theme.Gratis` → `Theme.Material.NoActionBar` →
`ThemeOverlay.Material.Dialog`): it inherits `Animation.Material.Dialog`, whose `popup_exit_material`
alpha+translate is **150 ms** in AOSP (the 220 ms figure is the *enter* animation; an OEM can override
the exit to ~200 ms). So the observed close was:

**150 ms (our fade) + 150 ms (platform exit, 200 ms on an OEM that changes it) + a frame or two of
window teardown ≈ 340–360 ms.**

The platform exit was the hidden second half. Our 150 ms number was only the part visible in the JVM
test, because Robolectric does not run the platform window animation. The window attributes now zero
both `setWindowAnimations(0)` and `attributes.windowAnimations = 0`, so there is no second half to add
to the 130 ms fade.

## 2. Why the composer moved during open

Two things happened in the same frame:

1. `openPreview` (ChatScreen.kt lines 339–342) set `previewItem = item` **and immediately called
   `focusManager.clearFocus(force = true)`**. That starts the keyboard's close animation underneath.
   `VoiceComposer` reads the live `WindowInsets.ime` (through `Modifier.imePadding()` when no test
   override is set) and lifts/drops the card by that live value; `ChatScreen` feeds the same live inset
   to the page's bottom gap, the greeting and the dock. Nothing froze those values, so the whole chat
   layout followed the keyboard down while the preview was fading in over it.
2. The preview was transparent at the start of its fade and, because the window setup above never ran,
   it was a normal inset Dialog window rather than a full-screen black one. The chat (and the closing
   keyboard) stayed visible through the 200 ms fade. The owner therefore saw the composer move during
   the open, and the page behind did not stay still.

Round 6 fixes this with a preview freeze in `ChatScreen`: while the open fade runs, the chat's effective
IME is held at the value it had when the preview opened (the card, greeting, page bottom gap and dock all
read that one value). The keyboard may finish closing under the preview. When the black is fully opaque,
the freeze is released and the chat settles to its final (keyboard-closed) place behind the preview.
Closing freezes at that final place before the 130 ms fade starts, so nothing moves or jumps in the fade.

## 3. Why the image sat about 20 px low, and why there were grey strips

The same failed window setup is the cause. Compose 1.7.5's Dialog with
`ThemeOverlay.Material.Dialog` has `windowIsFloating = true`; `PhoneWindow` strips `LAYOUT_IN_SCREEN` /
`INSET_DECOR` and fits the system bars. `DialogLayout` then centres the content in the bar-excluded
frame, so the centre moves by `(statusInset − navInset) / 2` — measured about 14–22 px on this phone,
i.e. the reported ~20 px low. The bar areas were not our content either: they showed the activity's
`#0A0A0A` / `#181818` dimmed by the dialog's 60 %, which is the grey strip. The header's old top padding
(56 px) was also measured from the window's top, not the screen top.

With the window setup moved INSIDE the Dialog content, the window is `MATCH_PARENT` with
`FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS | FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS` plus the old-API
`SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION` decor flags, transparent
status/navigation bars, no contrast scrim, decor fitting disabled and window animations
zeroed. The root then fills the real 1080 × 2400 screen: the black covers the bars, the header is
measured from y = 0, and the image is centred at y = 1200. The audit also noted the theme's keyboard mode
was left at `adjustPan`; `SOFT_INPUT_ADJUST_NOTHING` is now set so a closing IME cannot pan the preview.

With the window setup moved INSIDE the Dialog content, the window is `MATCH_PARENT` with
`FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`, transparent status/navigation bars, no contrast scrim,
decor fitting disabled and window animations zeroed. The root then fills the real 1080 × 2400 screen:
the black covers the bars, the header is measured from y = 0, and the image is centred at y = 1200.

## 4. What was actually wrong with the fade itself

`ImagePreview` applied `Color.Black.copy(alpha = alpha.value)` to the root **background** only
(AttachmentPreview.kt line 202). The image and the header were full-alpha children. So the old "fade"
was a black rectangle fading in/out over static image and header, not a cross-fade of the whole preview.
Round 6 moves the ONE alpha to the root's `graphicsLayer`, so image, header, black and icons fade as one
picture, linearly, 100 ms open and 130 ms close.

## 5. Round 6 changes (image preview only)

- One root alpha (`graphicsLayer { alpha = alpha.value }`), linear 100 ms open / 130 ms close; open and
  close each cross-fade the whole preview. No slide, no scale, no image movement.
- Window setup moved inside the Dialog content, with attributes zeroed, full-screen flags, transparent
  bars, no contrast scrim, no dim, and `SOFT_INPUT_ADJUST_NOTHING`, so system bars are pure black and
  never resize the preview.
- Header: name white, left edge 88 px, centre y 165 px, 17.92 sp (16 sp + 12 %); pencil 50 px centred at
  (832, 165); X 46 px centred at (976, 165); both touch areas 130 px (centres 832/976, y 165).
- Image: fit to width, centred on the full 1080 × 2400 screen at y = 1200.
- Open: a grey press circle on the image thumbnail for ~60 ms, then the 100 ms cross-fade.
- Close: X or Back starts one 130 ms cross-fade of the whole preview; no pre-delay.
- Chat freeze through the fade (keyboard open and closed), with the chat settled to its final place.
- Video and file previews, sheets, composer, thumbnails and all locked screens are untouched; the shared
  icon button keeps its old 99 px / 41 px defaults, and the image header passes its own 130 px / 50 px /
  46 px sizes.

## 6. Tests

New: `ImagePreviewRound6Test` — header and image bounds, name 12 % size, whole-preview alpha timeline
(100 ms open, 130 ms close), window flags/bar setup, press-circle timing, and composer position identical
in every frame of both fades with the keyboard open and with it closed.

Updated (only the values round 6 replaces): the image fade test now expects 100 ms, the close tests expect
130 ms, and image header expectations are the new positions. No assertion was weakened; all old video/file
preview assertions stay.

---

# ROUND 7 (owner, 2026-12-24): TALL SCREENSHOT FAILED — IMAGE AREA, HEADER, EXACT ICONS

## 1. Why a tall screenshot failed on the real phone
Round 6 drew the image with `Modifier.fillMaxWidth()` + `ContentScale.FillWidth`, centred in the full
screen Box (screen centre y=1200), with NO image area and NO clipping.

- A 1080×2400 tall screenshot therefore became **1080×2400 at y=0..2400**: it sat under the status bar,
  under the header text/icons, and under the navigation bar. The header was only a Row over the image
  (no solid band), so the screenshot really showed through behind the name and pencil/X.
- There was no clip at y=260..2240, so pinch/double-tap zoom could also draw the image under the header.
- A wide 3:2 image was 1080×720 at y=840..1560 (already full width, centre 1200) — which is why only the
  tall screenshot from the owner's phone exposed the bug.

Round 7 gives the image one explicit area, `x 0..1080, y 260..2240`, clips all image drawing to it, draws
the header on a solid `#000000` band `y 0..260` above it, and uses contain-fit.

## 2. Contain-fit and the two centres
For a bitmap `w × h`, `scale = min(1080 / w, 1980 / h)`; displayed size `w' = w * scale`, `h' = h * scale`;
`left = (1080 - w') / 2`; every fitted rect is inside `y 260..2240`:
- if `h' <= 1880` (full-width / wide images, including 3:2, 4:3 and square): `centreY = 1200`,
  `top = 1200 - h'/2` (top ≥ 260, bottom ≤ 2140);
- if `h' > 1880` (tall screenshots, e.g. 1080×2400 → 891×1980): `centreY = 1250`,
  `top = 1250 - h'/2` (top ≥ 260, bottom ≤ 2240; a 1080×2400 image is exactly 260..2240).
A tall image therefore fills the image area's height with its whole content visible and centred at
(540, 1250); a wide image stays full width and centred at (540, 1200).

## 3. Other round-7 fixes (image preview only)
- Header band: solid `#000000` 0..260, drawn AFTER the image area; image is clipped at 260, so it can
  never appear under the header or status bar, even at 4x zoom and full pan.
- Name: white, left edge x=88, centre y=165, one line, ellipsis at x=760 (max width 672 px; was 660).
- Pencil: the owner's 24×24 vector `M4 20 L5 15.5 L16 4.5 Q17.5 3 19 4.5 L19.5 5 Q21 6.5 19.5 8 L8.5 19 Z`,
  scaled to 50 px, stroke 2 (scaled), round caps and joins, **outline only, no fill**, white, no circle or
  background, centre (832, 165), touch area 130 px. Replaces the old filled three-bar drawing.
- X: the owner's 24×24 vector `M4 4 L20 20 M20 4 L4 20`, scaled to 46 px, stroke 2 (scaled), round caps,
  white, no circle or background, centre (976, 165), touch area 130 px.
- Gestures now live on the clipped image-area Box: pinch zoom (1..4x) and double-tap 1x <-> 2x (second
  double-tap returns fitted) with pan clamped to the zoom growth; all image drawing is clipped to
  `x 0..1080, y 260..2240`.
- Motion stays the round-6 whole-preview cross-fade: 100 ms open, 130 ms close, no slide/scale; the chat
  behind stays frozen (round-6 freeze, image only).
- Video/file previews, sheets, composer, thumbnails, header and all other screens are untouched.

## 4. Tests (round 7)
New `ImagePreviewRound7Test`: tall 1080×2400 screenshot and wide 3000×1000 image; fitted bounds and
contain-fit; zoomed bounds/clipping with pixel scans (no image pixels in the header band y<260 or below
y>2240); no header overlap; full-window black coverage; double-tap 1x↔2x and pinch; pixel assertions on the
thin-outline pencil (empty middle) and X; golden header/icons captures. Round-6 motion/composer tests stay.

---

# ROUND 8 (owner, 2026-12-25): BOTTOM LEAK, VISIBLE ICON SIZE, REGULAR NAME

## 1. Why the bottom tab bar leaked at y≈2260-2340
The image preview was a Compose `Dialog`: a SECOND window over the activity. Even with round-6/7's
full-screen flags, on the real phone that window's frame did not cover the chat's bottom tab bar (the
`ChatBottomDock`, 2168..2400), so the tab bar showed under the preview around y 2260-2340. The activity
window itself already draws edge to edge (MainActivity enableEdgeToEdge); the fix is to keep the image
preview in that window.

Round 8 moves the image preview to a **top-level overlay in MainActivity's full-window Box**, after
GratisApp and DebugOverlay. `ChatScreen` no longer draws a Dialog for an image; it hands the item and its
fade callbacks to a shared `ImagePreviewHostState` (`LocalImagePreviewHost`), and `MainActivity` renders
`ImagePreviewHostOverlay` last. The black root of `ImagePreview` fills the whole activity window
(0..2400) with NO padding or safe-area inset; the header and image keep their fixed owner coordinates
(so those areas, and only those, sit below the status bar / above the nav bar). While an image preview is
open MainActivity also makes the status and navigation bars black with light icons and no contrast
scrim, and restores the normal theme bars on close. The chat behind still freezes (round 6).
Video and file previews keep their Dialog and are untouched.

## 2. Visible icon size vs icon box
The owner measures the white strokes. Round 7 drew the 24×24 vectors inside 50 px / 46 px boxes, so the
visible ink was only ~40×40 (pencil) and ~34×34 (X), with a 4.17/3.83 px scaled stroke. Round 8 scales the
actual path extents so the INK (including rounded caps/joins) is exactly 50×50 and 46×46 on screen,
centred at (832,165) and (976,165), and keeps the stroke at a constant **5 px** on screen (not scaled with
the path). The pencil is still an outline with an empty centre, no fill, no circle/background; both
targets stay 130 px.

Exact geometry:
- pencil path real extents x 4..20.25, y 3.75..20 (16.25×16.25 units; the quadratic tops are y=3.75 and
  x=20.25). With a 5 px stroke, ink = path*scale + 5, so scale = (50-5)/16.25 = 45/16.25 ≈ 2.769 and the
  path is offset by (2.5 - 4*s, 2.5 - 3.75*s). Ink box then spans 0..50 in its 50 px Canvas.
- X path extents 4..20 (16 units). scale = (46-5)/16 = 41/16 = 2.5625, offset (2.5 - 4*s) on both axes;
  ink box spans 0..46 in its 46 px Canvas.

## 3. Name weight
The header name was `FontWeight.Medium` (500). It is now `FontWeight.Normal` (400), pure white, unchanged
position (left 88, centre y 165) and size (17.92 sp), one line, ellipsis before 760. A semantics key
`PreviewNameWeightKey` publishes 400 so the weight is tested, not assumed; the header golden is re-recorded.

## 4. Tests (round 8)
New `ImagePreviewRound8Test`:
- `thePreviewCoversTheTabBarWithTheKeyboardClosedAndOpen`: ChatScreen under the SAME top-level host
  MainActivity uses, empty chat with the bottom dock at 2168..2400, keyboard closed and open; captures the
  full window and scans EVERY pixel: only the fitted image rect and the header name/pencil/X zones may be
  non-black; every other pixel, the bottom row and the whole y 2260..2340 band must be opaque #000000.
- `thePreviewCoversTheChatWithTheTabBarHiddenAndKeyboardClosedAndOpen`: same with a seeded chat (dock
  absent) and keyboard closed/open.
- `theVisibleIconsAre50And46WithFivePxStrokesAndTheNameIsRegular400`: captures the header and measures the
  white ink bounding boxes (pencil 50×50 at 832,165; X 46×46 at 976,165; each within 2 px), the 45° stroke
  runs (5 px stroke cuts ~7 px horizontally, 6..9 px), the empty pencil centre, and the name weight 400,
  pure white, 17.92 sp, left 88, centre 165.
- Existing tests updated only where the new requirement replaces an expected value: round-6 window test is
  now "image preview is a top-level overlay, not a separate Dialog"; the image Back test uses the activity
  dispatcher when there is no Dialog; round-7 icon ink ranges/stroke runs follow the 5 px / visible-50/46
  rule; the old header golden baseline is re-recorded from the first green round-8 run.
