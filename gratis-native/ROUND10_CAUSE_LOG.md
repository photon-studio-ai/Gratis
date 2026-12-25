# ROUND 10 CAUSE LOG (owner, 2026-12-25)

Written BEFORE each fix. Every cause below was read from the code on disk.

## 1. IMAGE PREVIEW: FULL SCREEN — image fitted inside y 260..2240, not the window

Cause (read in `ui/AttachmentPreview.kt`): `fittedImage()` computed
`scale = min(1080 / w, 1980 / h)` and clamped `top` to the round-7 image AREA `y 260..2240`; the image area
Box itself was `.height(1980 px)` at `.offset(y = 260 px)` and the header was a separate opaque black band
`0..260`. A 1080x2400 screenshot therefore fitted to **891 x 1980** at x 94.5..985.5, y 260..2240, and the
top 260 and bottom 160 px were black, not image. Nothing could be drawn behind the status or navigation bar.

Fix: fit the image in the FULL window x 0..1080, y 0..2400: `scale = min(1080 / w, 2400 / h)`,
centred at (540, 1200). A 1080x2400 screenshot becomes **1080 x 2400 at (0,0)**. The image area becomes the
full window; the header is drawn OVER the image (no opaque band, no black margins). Zoom/pan clamp moves to
the full window. The root still paints black behind the image so images that do not cover the window (e.g.
a wide 3000x1000 image) keep the black backdrop.

Related cause in `MainActivity.kt`: during the preview the status and navigation bars were painted opaque
BLACK (`SystemBarStyle.dark(black)`, `window.statusBarColor = black`, `window.navigationBarColor = black`),
which would cover an image drawn behind them. With the image now full-screen, the preview bar styles must
be TRANSPARENT (light icons), keeping the navigation handle; the normal bars return on close.

## 2. IMAGE PREVIEW: DARK SHADING — there was no shading at all

Cause (read in `ui/AttachmentPreview.kt`): the header was a solid black band 0..260 (`preview_header` with
`.background(Color.Black)`). There was no gradient over the image at the top, and nothing at the bottom, so
with the image full-screen the header text/icons would sit on a bright image and the bottom has no scrim.

Fix: over the image and under the header, draw two black gradients (in the same controls layer as the header
so they hide with it):
- Top: black 70 % from y 0 to 200, then a smooth linear fade to 0 % at y 380, and 0 % below.
- Bottom: 0 % at y 2120, a smooth linear rise to black 58 % at y 2350, then 58 % to y 2400.
The header box becomes transparent (the solid black band is removed); the name/icons keep their exact
positions (x=88 / centre 165; pencil 50x50 at 832,165; X 46x46 at 976,165; rounded corners 50; weight 400;
white).

## 3. IMAGE PREVIEW: TAP TO HIDE AND SHOW — no controls state, no status-bar control, no 200 ms fade

Cause (read in `ui/AttachmentPreview.kt` and `MainActivity.kt`): the image preview had no visibility state
for its chrome. The name/pencil/X were always composed and always clickable; the shading (item 2) and header
had no fade; the header icons used `.gratisTap(...)` with no `enabled` gate. There was no tap handler at the
preview root (the only taps were double-tap zoom inside the image area and the header buttons), so a tap on
the picture did nothing. The status bar was always shown (black opaque) during the preview and MainActivity
only set its style; no `WindowInsetsControllerCompat.hide/show` was called. Taps outside the old image area
were on the root Box with no pointer input, so they could fall through to the chat after the old inset.

Fix:
- One `hidden` state in the image preview, starting false (the preview always opens with everything shown),
  reported to the host (`ImagePreviewHostState.chromeHidden`) and published on the preview root.
- One tap anywhere on the preview (root pointer input, covering the full window) toggles it. Double-tap
  zoom and pinch stay on the same root. Header buttons keep working; when hidden they are disabled/removed
  so they take no taps; after the fade the header nodes are gone from the tree. The tap handler consumes the
  event so the chat behind never receives it.
- A single 200 ms linear fade (`controlsAlpha`) for the name, pencil, X, both shadings and "Coming soon".
  The image itself is NOT in that fade and does not move or resize.
- MainActivity reads `host.chromeHidden` during composition and, in its SideEffect, calls
  `WindowInsetsControllerCompat.hide(statusBars)` when hidden and `show(statusBars)` when shown. The
  navigation bar/handle is never hidden. On open the status bar is shown; on close (X, and the Back handler
  which works while hidden) the preview reports hidden=false before the fade and MainActivity's normal
  branch calls `show(statusBars)` as well, so the status bar is always restored.
- Because the preview is edge-to-edge and the overlay ignores insets, hiding/showing the status bar cannot
  move or resize the image.
- A small internal `PreviewSystemBars` object records the last requested status-bar visibility for the JVM
  tests (the real controller call is in the same function); on-glass visibility still needs the phone.

## 4. VIDEOS CANNOT BE ADDED — the Photos picker is image-only and single-select

Cause (read in `ui/ChatScreen.kt`): the Photos tile calls `onPickImage`, which ran
`imagePicker.launch(IMAGE_PICKER_MIME)` where `imagePicker` was
`rememberLauncherForActivityResult(ActivityResultContracts.GetContent())` and
`IMAGE_PICKER_MIME = "image/" + "*"`. `GetContent` is a single-item picker and the MIME type excluded every
video, so the system picker offered only still images. The rest of the video pipeline already existed and
was used by Record video (thumbnail with frame/spinner, 0:25 duration chip, remove button, video preview
Dialog with VideoView play/pause, send + delivery note).

Fix: replace the image picker with
`ActivityResultContracts.PickMultipleVisualMedia()` launched with
`PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)`, so the system Photo Picker
shows both images and videos and allows multiple selection. Each returned URI is classified:
- image → placeholder tile, then bytes + decoded bitmap on the IO dispatcher (5 MB image limit as before);
- video → placeholder tile with the spinner, then bytes (20 MB limit), duration and first frame read from
  MediaMetadataRetriever on the IO dispatcher; the tile then shows the frame, the duration chip (e.g. 0:25)
  and the remove button; tapping it opens the existing video preview (play/pause).
Record video already attaches a clip through the same `ComposerAttachment` data; it stays on the same path
and now shares the same metadata helper. A test seam (`videoInfoOverride`) lets the JVM tests state the
duration/first frame of a fake clip because Robolectric has no video decoder.

Honesty for video bytes is already in the app: `modelDeliveryNote` adds "X cannot read video, so the video
was not sent." for every model (no provider is video-capable) and the send path writes it as a system note
in the chat. No model receives video bytes.

## OUTCOMES (measured in CI, 2026-12-25)
- Item 1: run `51757904282` green (422 tests); new `ImagePreviewRound10FullScreenTest` passes (3/3); the full
  window now shows the 1080x2400 image behind the header and bars; header golden 0/280800.
- Item 2: run `51759619232` green (423 tests); new `ImagePreviewRound10ShadeTest` passes (1/1): top 70 % ->
  0 % at 380 and bottom 0 % at 2120 -> 58 % at 2350 match the owner's curve pixel for pixel (±6), and the X
  glyph stays pure white above the shading.
- Item 3: run `51762178861` green (426 tests); new `ImagePreviewRound10ChromeTest` (2/2) and
  `ImagePreviewRound10MainActivityTest` (1/1) pass: one tap hides the chrome + status bar with a 200 ms
  fade, the next tap shows them; the image bounds and a mid pixel do not change; hidden buttons take no taps;
  taps on the composer's + position do not reach the chat; Back while hidden restores the status bar and
  closes; reopening opens shown.
- Item 4: `VideoPickerRound10Test` (4/4) passes in the final run. Three test-only rounds were needed
  (`51763448816` compile: internal type exposed -> public `PickedVideoInfo`; `51765167953` / `51769245438` /
  `51771370082`: test harness expectations for the real androidx contract and Robolectric FileProvider cache;
  see the commit message for the exact list). The app fixes themselves were unchanged after the first push
  except the display-name fallback in `addPickedUris` (picked URIs with no provider display name now use the
  URI's own file name).
- FINAL run `51774303055` (commit `2603b59`): 430 total, 429 passed, 0 failed, 1 pre-existing skip;
  `R7-GOLDEN image-preview-header.png: 1080x260, differing px=0/280800, maxDiff=0`; APK 11,659,258 bytes.
- Code commits: `69d6903` (item 1), `db1d476` (item 2), `28c945e` (item 3), `2603b59` (item 4); docs follow.
