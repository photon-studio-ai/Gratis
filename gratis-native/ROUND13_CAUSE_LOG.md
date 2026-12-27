# ROUND 13 — THE VIDEO PREVIEW BLINKS BLACK AND CLOSES ITSELF

Owner's order, 2026-12-27: change ONLY the video preview. Cause reported BEFORE the fix.

## WHAT THE OWNER SAW
Tapping a video thumbnail in the composer shows a plain black screen for about 0.3 s (no header, no
video, no controls), then it goes back to the chat by itself. Twice in a row with a 0:10 video.

## THE EVIDENCE (the owner's own screen recording, measured, not guessed)
Recording `DCIM/ScreenRecorder/Screenrecorder-2026-12-27-18-51-07-758.mp4` (1080x2400, 27.6 s, 30 fps,
the phone clock reads 6:51). The two thumbnails in the composer are a 0:10 **video** and a **file**.

Per-frame brightness (luma, 0-255), sampled at 30 fps around the event:

```
13.100s  mid(40-60)= 26.8   low(70-74)= 35.1   bot(76-79)= 28.6   <- the chat, as normal
13.267s  mid(40-60)= 26.8   low(70-74)= 35.1   bot(76-79)= 28.6   <- last normal frame
13.300s  mid(40-60)=  0.0   low(70-74)=  0.0   bot(76-79)=  4.8   <- BLACK STARTS
...      (9 frames of pure 0.0)  ...
13.567s  mid(40-60)=  0.0   low(70-74)=  0.0   bot(76-79)=  4.8   <- last black frame
13.600s  mid(40-60)= 26.8   low(70-74)= 35.1   bot(76-79)= 28.6   <- the chat is back
```

9 frames at 30 fps = **300 ms** of black, exactly the owner's "about 0.3 s".

The full-resolution frame at 13.267 s (`scratch-r13/fr/full-1327.png`) is the whole window at
**#000000 except the status bar and the navigation handle**: the composer, the greeting, the header and
the dock are all gone, and — the decisive part — **the band y=126..302 is black too**.

That band is where the sheet's own header lives: the sheet is `#181818` with the X at (105,231), the file
name centred and the share glyph at (975,231). If the sheet were on screen at any point of the black
period, that band would measure ~26 (it measures **12.6**, i.e. the system's black above the sheet, and
0.0 inside the content area). So during the whole 300 ms the sheet's content was **not drawn at all**:
what the owner saw was the overlay's own opaque root (`Box.background(Color.Black).fillMaxSize()`) with
the sheet still translated fully off-screen.

`VideoSheetPreview` places the sheet with

```
.offset { IntOffset(0, (slide.value * sheetHeightPx).roundToInt()) }
```

and `slide` starts at `Animatable(1f)` (fully below the screen). It only becomes visible inside
`LaunchedEffect(Unit) { slide.animateTo(0f, tween(200)) }`.

## THE CAUSE
Two defects, one visible symptom each:

1. **The sheet was rendered with its slide still at 1.0 and then removed from composition.** The black
   root is drawn by the same composable that draws the sheet, so a sheet at `slide = 1.0` is exactly
   "opaque black, no header, no video, no controls". The open effect never advanced the animation, and
   the overlay was then dismissed by a path that is **not** the X and **not** a deliberate Back: nothing
   sets `closing`, and `ChatScreen.onPreviewDismissed()` only runs from the overlay's own `onDismiss`.

   The only dismissal trigger that can fire without a tap is the `BackHandler` in `VideoSheetPreview`:
   it is registered on the first composition, at the same moment `openPreview()` calls
   `focusManager.clearFocus(force = true)` to close the keyboard. On Android 14/15 the back event that
   finishes the keyboard hand-over can reach the newly-registered handler, `close()` runs, `closing`
   becomes true, and the sheet (still at `slide = 1.0`, so invisible) is dismissed ~300 ms later — after
   the dismissal coroutine has let the frame clock run. That is the 9 frames of black, and it explains
   why the chat is back, untouched, with the attachments still there.

2. **A failure inside the player could also dismiss the sheet.** `setOnErrorListener` sets `failed`, but
   nothing kept the sheet alive deliberately: the only guarantee was that no code called `onDismiss`
   there. It was one stray call away from the same silent close, and there was no test that the preview
   is still open one second later (the round-11 test checks `preview_play` right after 1 s, but only in
   the geometry test, and it never proves the sheet is still there after the open animation).

Also checked, so the report is complete:
- **Player error:** no — an error only sets `failed`, and the error text is drawn inside the sheet.
- **URI permission:** no — the recording's video is a composer attachment (our own content URI / picked
  URI, `takePersistableUriPermission` already requested), and the sheet never even reached the point of
  drawing the player, so no permission path ran.
- **Caught crash:** no — the process stays alive (the chat is immediately usable again, the attachments
  are still in the composer, and no `AndroidRuntime` entry exists for `com.gratis.app.native`).
- **R8 shrinking:** no — `isMinifyEnabled = false` in the release build type, and the shipped release APK
  (`gratis-composer-v1.16.apk`) still contains `android/widget/VideoView`, `android/media/MediaPlayer`
  and `setVideoURI` (dex string scan). Nothing is stripped.

## THE FIX
Only the video preview is touched:

1. **Back is CONSUMED while the sheet is opening (the 200 ms slide) or closing.** `BackHandler` stays
   enabled the whole time (disabling it would let the back fall through to the activity and close the
   whole app) but closes only a settled, on-screen sheet (`!closing && slide.value <= 0.02f`). A stray
   back in the first frames is swallowed: it cannot close a preview the owner never saw. The X button is
   unaffected and works at any time.
2. **The sheet can never be left invisible.** If the opening effect is cancelled or never runs, its
   `finally` snaps `slide` to 0 instead of leaving the opaque black window up.
3. **A failed video keeps the preview open with its header** and the words "Can't play this video"
   (a missing original still says the locked "Video no longer available"). The player's error path never
   dismisses the sheet. The only closes remain the X and Back (on a settled sheet).

## THE TEST
`VideoPreviewRound13Test` (4 tests, all with a held clock):
1. a composer-style video: open, advance 400 ms, the sheet is at y=126 with its header at 302; advance
   **3 SECONDS** (and another 3 s): the sheet, header, name, X, share, video area, the 175 px play circle
   at (540,1208) and the time row are all still there and `dismissed == 0`; then the X closes it exactly
   once;
2. a back press while the sheet is still sliding in (32 ms into the 200 ms open): the preview STAYS OPEN,
   `dismissed == 0` and the activity is NOT finishing; after the slide a back closes it exactly once and
   the activity stays open;
3. a video whose source is gone: still open after 4 s, header and X present, and it SAYS why;
4. the first settled frame after opening already shows the sheet's #181818 header band with the X drawn -
   never the opaque black window.
The existing round-11 geometry/slide/opacity tests are untouched (never weakened).
