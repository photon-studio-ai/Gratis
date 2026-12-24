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
