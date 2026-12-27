# ROUND 14 — THE VIDEO PREVIEW STILL BLINKS BLACK AND CLOSES ITSELF: GET PROOF

Owner's order, 2026-12-28: the round-13 fix did NOT stop the black flash that returns to the chat.
"Do not guess again. Get proof." Change only the video preview and its diagnostics; RELEASE (minified)
build; same signing key; never commit the key.

## 1. WHAT THE OWNER SAW (again)
Tapping a video thumbnail in the composer shows a plain black screen for about 0.3 s (no header, no
video, no controls), then it goes back to the chat by itself.

## 2. WHAT ROUND 13 GUESSED, AND WHY THE EVIDENCE DOES NOT SUPPORT IT
Round 13's cause was "a back event from the keyboard hand-over reached the new BackHandler". Re-measured
from the owner's own recording (`scratch-r13/rec-1851.mp4`, 1080x2400, 30 fps) at the two failures
(13.29-13.59 s and 14.17-14.50 s):

* **No keyboard was open, and none was moving.** For a full second before the tap the composer sits at
  its raised attachment state with the bottom dock visible under it (the dock only exists while the
  keyboard is closed). There is no IME transition at the tap, so a "keyboard back" cannot be the trigger.
* **The app state survived.** In the frames right after the black the composer STILL shows the same two
  attachment tiles (the 0:10 video and the second tile) with their X buttons. The composer's attachments
  live in `ChatScreen`'s `remember` state; a process crash/restart or an activity recreate would lose
  them. So this was NOT a crash, NOT a process kill, NOT an activity recreate, NOT a lost state: the
  overlay was removed **inside the running app** while the chat underneath was untouched.
* **The sheet never reached the screen.** In all 828 frames no frame shows the sheet's `#181818` header
  band (y 126..302) or the X: the 9-10 black frames are the overlay's own opaque root with the sheet
  still translated fully off-screen (`slide = 1f`), then the chat is back.

So the in-app close in v1.16/v1.17 is one of: an X click, a Back delivered to the sheet (or, before the
sheet composes, to the activity), or a write of `null` into the preview host. Nothing else in the code
calls the overlay's `onDismiss`. Round 14 therefore stops guessing and instruments ALL of them, and asks
the questions where the answer is observable: a CI emulator running the **release (minified)** build,
and the on-screen box on the owner's phone.

## 3. WHAT THIS BUILD RECORDS (the proof machine — `VideoPreviewDiag.kt`, `PreviewDiagBox.kt`)
Every event goes to ONE persisted file `filesDir/diag/video_preview_diag.txt` AND to logcat tag
`GratisDiag` (`adb logcat -s GratisDiag:V`), with a timestamp and the caller's stack:

| event | what it proves |
|---|---|
| `OPEN ... uriType=content/file ... persistedRead=.. caller=..` | the preview opened, from which URI type and from which code path |
| `HEADER_FIRST` | the header and X are on screen BEFORE any player exists (owner's test of the cause) |
| `PLAYER_MOUNT` / `PLAYER_CREATED` / `PLAYER_PREPARED` | when the VideoView is created and when the clip is ready |
| `SOURCE_CHECK ... readable=.. persistedRead=..` | the URI is readable or not (URI permission) |
| `PLAYER_ERROR what=.. extra=.. exception=..` | a player error or a setVideoURI exception — logged, never a close |
| `X_CLICK`, `CLOSE_REQUEST reason=X|BACK caller=..` | the two allowed close requests and who made them |
| `BACK_SHEET closing=.. slide=.. settled=..` | every Back that reaches the sheet, with the slide position |
| `BACK_ACTIVITY preview=..` | a Back that reached the activity (sheet not composed) — consumed, never finishes the app |
| `BLOCKED_CLOSE ... caller=..` | a close that is NOT X/Back was REFUSED (the preview stays open) |
| `CLOSE_DONE reason=..` | the sheet really dismissed, and why |
| `OVERLAY_TAP x=.. y=.. slide=..` | a tap on the overlay itself (rules a second finger/tap in or out) |
| `ACTIVITY_CREATE` / `ACTIVITY_DESTROY` / `PREVIEW_RESTORED` | activity lifecycle; an in-process recreate restores the preview |
| `STILL_OPEN_AT_5S ...` | the preview was still open five seconds after it opened |
| `UNEXPECTED_PROCESS_END` | the process died while the preview was open with NO Java exception (native crash / kill) |
| `CRASH name: message stack=..` + crash file | an uncaught Java exception (name, message, top 5 stack lines, URI type, build commit) |

The on-screen box (`PreviewDiagBox`, drawn last in MainActivity's root Box, so above the preview too)
shows `DIAG <commit>`, `state: OPEN|CLOSED`, `closed: <X|BACK|CRASH|...>`, `blocked: STATE_RESET (...)`,
`exc: <name: message>`, `uri: <type + authority>`, `player: <state>`, a **Copy** button (copies the
summary + last crash + last 40 events), More/Less, and Clear for the last crash. It is drawn only when
`BuildConfig.DIAG_BUILD` is true, which is set **only in the release build type** of this round, so the
JVM tests (debug) and a normal debug app are unchanged. The last crash is read back and shown on the
NEXT launch (`install()` in `MainActivity.onCreate`), and is kept until Clear is tapped.

## 4. WHAT THE PREVIEW CAN AND CANNOT DO NOW
* **Close only by X or Back.** `ImagePreviewHostState.item` refuses any other write of `null` while a
  VIDEO preview is open and logs `BLOCKED_CLOSE` with the caller's stack; `clearOnDismiss()` only
  accepts a pending `X` or `BACK` request set by the sheet's own close. The host is now an activity
  property, an in-process recreate restores the preview from `VideoPreviewKeepAlive`, and an
  activity-level Back callback consumes Back while a preview is open (even before the sheet composes),
  so a Back can never finish the app — and it is logged. The sheet's own `BackHandler` still swallows a
  Back while the sheet is sliding in or already closing, and only a settled sheet closes on Back.
* **Header first, player afterwards** (the owner's test of the cause): the sheet composes the header, X,
  share, time row, seek bar and Download immediately; the `AndroidView`/`VideoView` is created only one
  frame after the 200 ms open slide has finished (log: `HEADER_FIRST` then `PLAYER_MOUNT`). If creating
  the player is what closes the preview, the header/X are already on screen and the CI recording shows
  it; the log says which event came first.
* **The release build is now MINIFIED** (`isMinifyEnabled = true`, R8 with
  `-keepattributes SourceFile,LineNumberTable`); this is the build the CI emulator installs.
* `BuildConfig.BUILD_COMMIT` is the CI's `GITHUB_SHA` (7 chars, "local" off CI) — the box shows it.

## 5. THE CI EMULATOR PROOF (release, minified)
Job `emulator-proof` in `.github/workflows/native.yml` (workflow `emulator-proof.yml` if split): boots
API 33 google_apis x86_64 (pixel_6, 1080x2400), installs the release APK, pushes a 10 s H.264/AAC test
clip, and drives the REAL UI with adb + uiautomator for two flows:
* **A — content:// from the photo picker**: taps `Add` (+) -> `Photos` -> the system photo picker ->
  the test clip -> `Add`, then taps the composer's `Attached video` tile.
* **B — recorded clip**: `am start ... --es gratis_diag recorded` makes the app copy the pushed
  `diag_input.mp4` into `filesDir/chat_recordings/` through the same `attachRecordedVideo` path the
  camera result uses; the script taps the `Attached video` tile.
For each flow: a device screen recording (`screenrecord`), screenshots at +0.2/+0.5/+1.0/+2.0/+3.0/
+5.0 s, the UI dump at +5 s (the diag box text, the `Close`/time nodes), the full logcat, the crash
buffer, the `GratisDiag` filtered logcat, `pidof` before/after, and a summary that states
`PREVIEW_STILL_OPEN_AT_5S` / `PREVIEW_CLOSED` / `FLOW_FAILED_...`.

**RESULT (filled from the run):** see the "CI RESULT" section at the bottom of this file.

## 6. THE TESTS (never weakening a locked test)
`VideoPreviewRound14DiagTest` (new): header-first order; a state reset cannot close a video preview;
X and Back close it with the right reason; an uncaught exception is persisted and shown on the next
launch with name, message, top 5 stack lines, URI type, build commit; the Copy button puts all of that
on the clipboard; an in-process recreate restores the preview. All earlier tests untouched.

## CI RESULT

**THE EMULATOR DID NOT REPRODUCE THE OWNER'S SELF-CLOSE.** On a clean API 33 google_apis x86_64 emulator
(pixel_6, 1080x2400), with the RELEASE **minified** APK built from commit `a885d15` (run `52163770709`,
both jobs green), the real UI taps produced:

* **Flow A — content:// from the system photo picker** (tapped `Add` -> `Photos` -> photo picker item
  "Video taken on Dec 27, 2026, 8:05:41 PM with duration 00:10" -> `Add (1)` -> the composer's
  `Attached video` tile at (195,1005)):
  ```
  20:09:38.458 OPEN id=cef0d456... kind=VIDEO name=1000000018.mp4 uriType=content detail=content://media/1000000018 persistedRead=true
  20:09:38.716 HEADER_FIRST header and X are on screen; the video player is created afterwards
  20:09:39.142 PLAYER_MOUNT creating VideoView for uriType=content content://media/1000000018   (+426 ms after HEADER_FIRST)
  20:09:39.154 PLAYER_CREATED
  20:09:39.542 SOURCE_CHECK ... readable=true persistedRead=true
  20:09:40.157 PLAYER_PREPARED duration=10023 failed=false
  20:09:43.718 STILL_OPEN_AT_5S closing=false slide=0.00 prepared=true failed=false playing=false mounted=true
  ```
  At +5 s the UI dump had the preview still open: `Close`, `Share`, `Full screen`, `00:00 / 00:10`;
  the box said `state: OPEN / closed: none / uri: content content://media/1000000018 /
  player: prepared duration=10023ms`. pid before = after = 5251; crash logcat lines = 0.
  Then the driver tapped the X at (100,329):
  ```
  20:09:52.310 X_CLICK the sheet's close X was tapped
  20:09:52.314 CLOSE_REQUEST reason=X
  20:09:52.315 CLOSE_START reason=X slide=0.00 playing=false
  20:09:52.571 CLOSE_ANIM_DONE reason=X
  20:09:52.576 CLOSE_DONE reason=X
  ```
  and the box then showed `state: CLOSED / closed: X`; the preview was gone. `FLOW_A_RESULT:
  PREVIEW_STILL_OPEN_AT_5S`.
* **Flow B — recorded clip** (`am start ... --es gratis_diag recorded`; the app copied its own bundled
  10 s H.264/AAC asset into `filesDir/chat_recordings/gratis_video_diag_*.mp4` through
  `attachRecordedVideo` — the camera-result path; URI `content://com.gratis.app.native.fileprovider/...`):
  ```
  20:10:02.687 DIAG_COMMAND_ATTACH recorded clip source=asset diag_clip.mp4 at gratis_video_diag_1798402202685.mp4 bytes=238041
  20:10:14.955 OPEN ... name=Video uriType=content detail=content://com.gratis.app.native.fileprovider/gratis_video_diag_1798402202685.mp4 persistedRead=false
  20:10:15.201 HEADER_FIRST
  20:10:15.714 PLAYER_MOUNT ...   (+513 ms after HEADER_FIRST)
  20:10:15.719 PLAYER_CREATED
  20:10:15.842 SOURCE_CHECK ... readable=true persistedRead=false
  20:10:16.722 PLAYER_PREPARED duration=10031 failed=false
  20:10:20.203 STILL_OPEN_AT_5S closing=false slide=0.00 prepared=true failed=false playing=false mounted=true
  20:10:29.125 X_CLICK -> CLOSE_REQUEST reason=X -> CLOSE_START -> CLOSE_ANIM_DONE -> CLOSE_DONE reason=X
  ```
  At +5 s: `state: OPEN`, preview nodes present, pid before = after = 6897, crash lines = 0.
  `FLOW_B_RESULT: PREVIEW_STILL_OPEN_AT_5S`.

Screenshots of the run (artifact `gratis-emulator-321`, saved in `scratch-r14/`): at +0.2 s the sheet's
header and X are already on screen with the box saying `player: not created yet` (`flowA_t02.png`); at
+5 s the sheet is fully up with the video frame, the play circle, `00:00 / 00:10`, the seek bar and
Download (`flowA_t50.png`, `flowB_t50.png`). The full evidence (screenshots +0.2/+0.5/+1.0/+2.0/+3.0/
+5.0 s, screen recordings `flowA_rec.mp4`/`flowB_rec.mp4`, UI dumps, full/crash/filtered logcat,
summary.txt) is the artifact `gratis-emulator-321` of run `52163770709` (and the same driver on the
first run `52161812411`).

**What the emulator's result rules OUT for the cause:** on the emulator the preview does NOT close itself
with either URI type, the player prepares and the header is on screen first (`HEADER_FIRST` -> player
created 426/513 ms later), so "creating the video player closes the preview" is NOT what happens here;
there is no Java crash, no native crash, no state reset (a state reset would log `BLOCKED_CLOSE`), and
no player error. Combined with the re-measured recording (the chat state survived; the sheet never showed
a frame) the remaining explanation is a close request that is NOT the player and NOT a state reset — on
the owner's phone the on-screen box will now NAME it: `X_CLICK`/`closed: X`, `BACK_SHEET`/`BACK_ACTIVITY`/
`closed: BACK`, `blocked: STATE_RESET`, `closed: PLAYER_ERROR`, `closed: CRASH`, or `closed:
PROCESS_END`. The exact system source of a stray Back/click on that phone cannot be named from here;
the emulator did not reproduce it and no logcat of the owner's phone moment exists (its logcat buffer is
stale and the phone is not connected to adb).

**Timeline fact about the round-13 evidence:** the owner's recording (18:51 Dhaka = 12:51 UTC on
2026-12-27) predates the round-13 commit/APK (run `52140586739` at 16:51 UTC); the round-14 work is the
first build that can name the cause on the phone itself.

**Run `52163770709` (commit `a885d15`) — BOTH JOBS GREEN:**
* build-and-test: **tests PASS, 461 total, 460 pass, 0 fail, 1 old skip**;
  `VideoPreviewRound14DiagTest PASS (5)` (plus the untouched round 13/12/11 video tests);
  `:app:minifyReleaseWithR8` ran; release APK debuggable attribute absent (false).
* emulator-proof: flow A and flow B both `PREVIEW_STILL_OPEN_AT_5S`, X close proven and logged, 0 crash
  lines, pid unchanged; artifact `gratis-emulator-321` (4,348,466 bytes).
* **APK (deliverable): `final-apk/gratis-composer-v1.18.apk`, 2,476,393 bytes, SHA-256
  `4e989e2c103c49dfbb88bdb0b95971d7c101d09261e9940a5a2b10339318a4d7`** (main-job artifact
  `gratis-native-321`). Signer: `CN=Android Debug`, SHA-256 `732c9e1b…` — still the CI debug key because
  the four release-key secrets are still absent (the key is new every run; uninstall the old app first).
  The emulator job built its own copy of the same commit (same size 2,476,393, SHA-256 `968e2def…`,
  different debug key) and installed it there.
* Banned names in the minified release dex (case-sensitive): Claude 0, Anthropic 0, Fable 0, Opus 0,
  Sonnet 0, Haiku 0 (the lowercase word "haiku" in OfflineResponder is the offline demo poem, unchanged);
  `android/widget/VideoView` 1, `android/media/MediaPlayer` 4, `setVideoURI` 1, `GratisDiag` 1,
  `preview_diag_copy` 1 (the diagnostic code and the player survive R8).
* First run `52161812411` (commit `c941cf4`): main job green (461/460/0/1, 5 new tests pass), emulator
  flow A `PREVIEW_STILL_OPEN_AT_5S`, flow B failed only because the app could not read the
  adb/root-pushed `Android/data/.../diag_input.mp4` (C10 `DIAG_COMMAND_FAILED ... diag_input.mp4
  missing`); fixed in `a885d15` by bundling the clip as the APK's own `assets/diag_clip.mp4`. That run
  also proved the process-death detector (`UNEXPECTED_PROCESS_END` after `am force-stop` with the
  preview open) — which is why the driver now closes the preview with its X before force-stopping.

**What is NOT proven:** the owner's phone itself. The emulator run proves the build works there and
gives the logcat lines of a working open; it does NOT reproduce his black flash + return. His next run
with v1.18 writes the answer into the box (Copy) and into `filesDir/diag/video_preview_diag.txt`, and
the crash file is shown on the next launch.
