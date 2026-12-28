# ROUND 15 — THE VIDEO PREVIEW WORKS: REMOVE THE DEBUG PARTS, NO BLACK BEHIND THE SLIDE, PERMANENT KEY

Owner's order, 2026-12-28: "The video preview now works on my phone. Do these only. Everything else is
LOCKED. ... One commit per item, green CI, never weaken a test. RELEASE APK."

## ITEM 1 — REMOVE THE DEBUG BUILD PARTS (commit `bbfeb5f`)

Removed (all of it was round-14 diagnostic-build-only code):

| removed | what it was |
|---|---|
| `ui/VideoPreviewDiag.kt` | the `DIAG` log object: `filesDir/diag/video_preview_diag.txt`, crash file `video_preview_crash.txt`, open flag, uncaught-exception handler, `gratis_diag` launch command, the 5 s heartbeat, the caller stacks |
| `ui/PreviewDiagBox.kt` | the on-screen debug box (state / closed / exc / uri / player, Copy, More, Clear) |
| `MainActivity` calls | `VideoPreviewDiag.install/event`, the activity Back/BACK_ACTIVITY log, `onNewIntent`, `onDestroy` log, `handleDiagIntent` (`--es gratis_diag recorded`) |
| `ChatScreen` calls | the diagnostic command effect that copied `diag_clip.mp4` / `diag_input.mp4` into `chat_recordings` (the real camera path `attachRecordedVideo` stays) |
| `AttachmentPreview` calls | every `VideoPreviewDiag.*` line in the host state, close, Back handler, player callbacks and source check |
| `app/build.gradle.kts` | `BuildConfig.BUILD_COMMIT`, `BuildConfig.DIAG_BUILD`, `buildConfig = true`; `proguard-rules.pro` keeps only `SourceFile,LineNumberTable` |
| `app/src/main/assets/diag_clip.mp4` | the bundled 238 KB test clip |
| `.github/workflows/native.yml` `emulator-proof` job + `gratis-native/diag/` | the round-14 emulator proof rig (restored the workflow to its pre-round-14 content) |
| `VideoPreviewRound14DiagTest.kt` | the tests of the removed diagnostics |
| `gratis-native/.gitignore` | the `diag-out/` line |

Kept (the behaviour the owner said works):
* **header + X first, player afterwards** — `VideoSheetPreview` composes the header/X/footer immediately
  and creates the `VideoView` only one frame after the 200 ms open slide (`mountPlayer`). The state is
  published on the sheet as `PreviewPlayerMountedKey` (false on the first frames, true after the slide),
  so the order is still testable without the removed log.
* **closes only by X or Back** — `ImagePreviewHostState.item` refuses any other write of `null` for a
  VIDEO item; X/Back set a pending `X`/`BACK` reason before the slide and the overlay's `onDismiss` runs
  `clearOnDismiss()`, which accepts only that reason. Back while the sheet opens/closes is consumed; the
  activity-level callback in MainActivity consumes Back while a preview is open (never finishes the app);
  an in-process activity recreate restores the preview from `VideoPreviewKeepAlive`.
* A failed/unreadable video (including a `setVideoURI` that throws) keeps the sheet open with **"Can't
  play this video"** / locked **"Video no longer available"**.
* `VideoPreviewRound15Test` (new, 5 tests) guards all of it: header/X before player; state reset refused,
  X and Back close; a Back 32 ms into the slide is consumed and the activity is not finishing; an
  in-process recreate restores the preview; the sheet reports `opened` / `close-start` for item 2.

## ITEM 2 — BLACK BEHIND THE SLIDE (commit `c6a6fd6`)

**Cause (code, confirmed by the pixel tests):** `VideoSheetPreview`'s root was

```
Box(Modifier.fillMaxSize().background(Color.Black).pointerInput ... .testTag("preview_overlay"))
```

A full-screen opaque black layer behind the sheet (added in round 11 as "fully opaque, no see-through").
While the sheet slid up or down, everything above the sheet's top edge was therefore **black**, not the
chat; and when the 200 ms close slide ended the overlay was removed, so the chat "snapped back". The
black belongs only INSIDE the sheet (the page `#181818` and the black video area).

A second defect made the chat move during the slide: round 6 froze the page only for the IMAGE preview.
For a video the page was not held while `openPreview` cleared focus and the keyboard closed beneath it,
so with the chat now visible above the sheet it would have jumped as the IME animated.

**Fix (only the video preview):**
1. `AttachmentPreview.kt`: removed the root `.background(Color.Black)`. The root stays a full-screen touch
   blocker (`pointerInput`), but is transparent; the sheet page (rounded top corners, `#181818`) and its
   black video area are the only opaque pixels. The chat is visible above the moving sheet on the open
   slide AND on the close slide.
2. `ChatScreen.kt`: `openPreview` now holds the page for a VIDEO preview too (the round-6 freeze:
   `previewFreezeImePx = imeNowPx`). The sheet reports `onOpened` at the end of its slide and
   `onCloseStart` when a close begins; the freeze is released after the open slide and held from the
   close start through dismissal, so the chat does not move during either 200 ms slide. The locked FILE
   preview (Dialog) is untouched.

**Tests (VideoPreviewRound11Test — changed to the owner's NEW rule, not weakened):**
* settled sheet: the area above the sheet must be the CHAT colour `#101010` (was "opaque black");
* mid-slide (open): chat pixels above the sheet > 0, black pixels above the sheet == 0, a hard edge
  (chat one pixel above the sheet top, opaque `#181818` just below), the moving sheet still opaque;
* mid-slide (close, new test): the same checks while the sheet slides DOWN, no black layer above it.
The round-13/15 keep-open tests and the geometry tests are untouched and green.

## ITEM 3 — SIGNING KEY (commit `c4c3e9f`)

**Why an uninstall was needed:** the four `GRATIS_RELEASE_*` secrets were never set, so `build.gradle.kts`
fell back to `signingConfigs.getByName("debug")`. The CI runner's `~/.android/debug.keystore` is new on
every run, so every APK had a different signer → Android refuses to update over it.

**What the build/CI do now:**
* `app/build.gradle.kts`: when the staged keystore exists, ALL THREE companion secrets (store password,
  key alias, key password) are required — a missing one throws a clear `GradleException`; the release
  signing config states `storeType = "JKS"`.
* `native.yml` staging step: decodes `GRATIS_RELEASE_KEYSTORE_BASE64`, proves the keystore opens with the
  stored password and holds the stored alias (`keytool -list ... -alias`), never prints the password;
  partial secrets fail early with the exact missing names; the no-key case prints a loud `::warning::`.
* `native.yml` verification step: reads the BUILT APK's real signer (`apksigner verify --print-certs`).
  When the permanent keystore was staged an `Android Debug` signer is an **error**; it prints
  `SIGNER: permanent release key in use`, `SIGNER_CERT_DN`, `SIGNER_CERT_SHA256` and appends the signer
  and fingerprint to `summary.txt`. Without secrets it prints `SIGNER: DEBUG KEY FALLBACK` (see the run
  result below).
* `release-key-setup.yml` (new, manual `workflow_dispatch` only): with a temporary secret
  `GRATIS_KEY_SETUP_TOKEN` it generates ONE RSA-4096 JKS key (alias `gratis-release`, 10000 days, random
  32-char password), sets the four repository secrets through `gh secret set` via stdin (never echoed,
  never printed), verifies 4/4 names, deletes the keystore, prints only the PUBLIC certificate Owner and
  SHA-256/SHA-1 fingerprint, and starts `native`. It refuses to run without `confirm=YES` and refuses to
  replace an existing key unless `replace_existing=YES`.
* `RELEASE_KEY_SETUP.md`: click-by-click phone steps for a non-coder (Parts 1–5), a troubleshooting table,
  and the manual path for an existing keystore. The key/password never enter the repository.

**Why the agent could not set the secrets itself:** the GitHub token available to me is a fine-grained
PAT with repository `admin` but **no "Secrets" permission** — `GET/PUT .../actions/secrets` returns
`403 Resource not accessible by personal access token` (probed 2026-12-28). A GitHub Actions
`GITHUB_TOKEN` cannot write repository secrets either (the GitHub API does not grant that). So the four
secrets can only be written by the owner (or with a token they add). That is why the one-time workflow +
the steps are the deliverable for the "create one permanent key" part.

## CI RESULT — run `52225302135` on `c4c3e9f` (all three commits), workflow `native`, SUCCESS

* Tests: **PASS — 462 total, 461 pass, 0 fail, 1 old skip**; `VideoPreviewRound15Test PASS (5)`,
  `VideoPreviewRound11Test PASS (5)` (the updated chat-visible / no-black checks included).
* Release build: `> Task :app:minifyReleaseWithR8` ran; debuggable attribute absent (false).
* Signer THIS run: `SIGNER: DEBUG KEY FALLBACK ...` · `CN=Android Debug` ·
  `SIGNER_CERT_SHA256=b77e66ca0c0f2602f73590148bf92eb9ce2719b7728c860f0c19683c460c6f69`
  (a throw-away debug key — the permanent key's fingerprint appears in the setup run's log and in every
  later build's verify step after the owner does the one-time setup).
* APK: `final-apk/gratis-composer-v1.19.apk`, **2,238,231 bytes**, SHA-256
  `f72549125479f3c1c2b89f4912b71a58da43f0aeea20a3a354fc58e4d9f0dffb`, artifact `gratis-native-322`.
* Minified release dex scan: `GratisDiag` 0, `preview_diag` 0, `diag_clip` 0, `PreviewDiagBox` 0 (the
  diagnostic build is really gone); `android/widget/VideoView` 1, `android/media/MediaPlayer` 4,
  `setVideoURI` 1 (the player survived R8); banned names Claude 0, Anthropic 0, Fable 0, Opus 0,
  Sonnet 0, Haiku 0.
* Commits: item 1 `bbfeb5f`, item 2 `c6a6fd6`, item 3 `c4c3e9f` (+ docs commit). First push of round 15
  was `bbfeb5f..c4c3e9f`; CI ran once, on `c4c3e9f`.

## WHAT DOES NOT WORK / NOT PROVEN

* The permanent release key is NOT in place yet — the owner must run the one-time `release-key-setup`
  workflow (Parts 1–4 of `RELEASE_KEY_SETUP.md`) because the agent's token cannot write secrets. Until
  then every build is still debug-signed with a fresh key (this run `b77e66ca…`), so one more uninstall
  is needed for v1.19.
* The new look (chat visible above the moving sheet, no black) is proven in pixels by the JVM tests, not
  yet on the owner's glass; the on-glass feel of the slide still needs his eyes.
* The one-time setup workflow itself was written and YAML/bash-syntax-checked but cannot be executed by
  the agent (it needs the owner's setup token); first run is the owner's.
