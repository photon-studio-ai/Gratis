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
(to be filled: run id, workflow verdict, unit totals, the logcat lines that prove the cause or the plain
statement that the emulator did not reproduce it, artifact contents, APK name/sha256/signer)
