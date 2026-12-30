#!/usr/bin/env bash
# =============================================================================
# Gratis frame-timing proof driver  (gratis-native/diag/frame_proof.sh)
# =============================================================================
# Runs INSIDE reactivecircus/android-emulator-runner on ubuntu-latest, with an
# API 33 google_apis x86_64 pixel_6 emulator (1080x2400) already booted and
# attached to adb. The workflow `.github/workflows/frame-proof.yml` builds the
# RELEASE APK and calls this script as:  bash gratis-native/diag/frame_proof.sh
#
# What it drives on the installed RELEASE APK, through the REAL UI:
#   scene sheet_open : tap the composer "+" (content-desc "Add") -> the
#                      "Add to chat" sheet opens; wait 2.5 s; close it via the
#                      sheet's own Close node (or the scrim).
#   attach           : push a small PNG to /sdcard/Pictures, index it in
#                      MediaStore, tap "+" -> "Photos" -> system photo picker ->
#                      select the image -> "Add" (or "Add (1)") -> wait for the
#                      composer's "Attached image" tile.
#   scene removal    : tap the attachment tile's remove X, wait 2.5 s.
#
# The app (changed by the lead) emits tag `GratisFrame`:
#   FRAME scene=<sheet_open|removal> i=<index> dtMs=<ms>
#   FRAME_SUMMARY scene=<sheet_open|removal> frames=<n> longestMs=<max> averageMs=<avg>
# The current FrameTiming.kt traces 260 ms for sheet_open and 320 ms for removal; the driver waits
# 3.0 s / 2.5 s respectively, then reads the frame log before any UI work, so the windows are ample.
#
# Timing hygiene: animations stay ON. Before each scene logcat + gfxinfo are
# cleared, and during the measured window (3.0 s for sheet_open, 2.5 s for
# removal) the driver takes NO screenshot and NO uiautomator dump (both add CPU
# load on the software-GPU emulator). It first reads `adb logcat -d -s
# GratisFrame:V`; once the app's FRAME_SUMMARY is present the recording window is
# closed, so the gfxinfo dump, UI verification and screenshots that follow
# cannot pollute it. Full logcat + crash buffer + `dumpsys gfxinfo framestats`
# are collected as evidence; if the summary is absent the UI evidence is still
# captured and the run FAILS loudly.
#
# Exit codes:
#   0  PASS: release APK installed, no app crash, BOTH scenes produced a valid
#      FRAME_SUMMARY, and every UI step succeeded
#   1  setup failed before the scenes (missing APK/helper/adb, emulator boot,
#      install failure, launch failure)
#   2  measurement/completion failure (UI step failed, app crash, missing
#      FRAME_SUMMARY, missing attachment, ...)
# The summary is always written when possible; artifact evidence is under
# gratis-native/diag-out/ (uploaded as gratis-frame-<run_number>).
# =============================================================================
set -u
set -o pipefail
export PYTHONDONTWRITEBYTECODE=1

# android-emulator-runner runs this script with cwd = repo root; be explicit.
cd "${GITHUB_WORKSPACE:-$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)}" || exit 1

APP_ID="com.gratis.app.native"
MAIN_ACTIVITY="com.gratis.app.native/com.gratis.app.MainActivity"
APK="gratis-native/app/build/outputs/apk/release/app-release.apk"
OUT="gratis-native/diag-out"
HELPER="gratis-native/diag/frame_probe.py"
SIGNER_FILE="$OUT/release_signer.txt"
PNG_LOCAL="$OUT/frame_probe.png"
PNG_DEVICE="/sdcard/Pictures/gratis_frame_probe.png"
DEVICE_UI="/sdcard/frame_probe_ui.xml"
POLL_XML="${TMPDIR:-/tmp}/frame_probe_poll_$$.xml"
SCENES="sheet_open attach removal"

# Globals used across helpers.
ABORT_REASON=""
ADD_LINE=""
PHOTOS_LINE=""
ATTACHED_LINE=""

# --------------------------------------------------------------------------- #
# logging / metadata helpers
# --------------------------------------------------------------------------- #
step() { echo "FRAME-STEP: $*"; }
info() { echo "FRAME-INFO: $*"; }
warn() { echo "FRAME-WARN: $*" >&2; }

env_put() { printf '%s=%s\n' "$1" "$2" >> "$OUT/env.txt"; }

meta() { printf '%s=%s\n' "$2" "$3" >> "$OUT/scene_${1}_meta.txt"; }

meta_get() {
  local scene="$1" key="$2" value=""
  value=$(grep -E "^${key}=" "$OUT/scene_${scene}_meta.txt" 2>/dev/null | tail -n 1 \
    | cut -d= -f2- || true)
  printf '%s' "$value"
}

act() { # scene, message
  local scene="$1"
  shift
  printf '%s\n' "$*" >> "$OUT/scene_${scene}_actions.txt"
  printf '[%s] %s\n' "$scene" "$*" >> "$OUT/actions.txt"
}

# --------------------------------------------------------------------------- #
# adb helpers
# --------------------------------------------------------------------------- #
app_pid() {
  adb shell pidof "$APP_ID" 2>/dev/null | tr -d '\r' | awk '{print $1}' || true
}

fg_package() {
  local line token
  line=$(adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' \
    | grep -m1 -E "ResumedActivity|mFocusedApp" || true)
  token=$(printf '%s\n' "$line" | grep -oE "[A-Za-z0-9_.]+/[A-Za-z0-9_.\$]+" | head -1 || true)
  printf '%s' "${token%%/*}"
}

ensure_app_foreground() {
  local fg
  fg=$(fg_package || true)
  if [ "$fg" != "$APP_ID" ]; then
    step "app is not in front (foreground=${fg:-unknown}); launching $MAIN_ACTIVITY"
    adb shell am start -W -n "$MAIN_ACTIVITY" >/dev/null 2>&1 || true
    sleep 2
  fi
}

# --------------------------------------------------------------------------- #
# capture helpers
# --------------------------------------------------------------------------- #
png_ok() {
  [ -s "$1" ] || return 1
  [ "$(head -c 4 "$1" | od -An -tx1 | tr -d ' \n')" = "89504e47" ]
}

screencap() { # local path; exec-out first, shell+pull fallback
  local out="$1"
  if adb exec-out screencap -p > "$out" 2>/dev/null && png_ok "$out"; then
    return 0
  fi
  adb shell screencap -p /sdcard/_frame_probe_shot.png >/dev/null 2>&1 || true
  if adb pull /sdcard/_frame_probe_shot.png "$out" >/dev/null 2>&1 && png_ok "$out"; then
    return 0
  fi
  return 1
}

dump_ui() { # local path; uiautomator dump, retried up to 3 times, saved dump must parse
  local out="$1" i
  for i in 1 2 3; do
    adb shell rm -f "$DEVICE_UI" >/dev/null 2>&1 || true
    adb shell uiautomator dump "$DEVICE_UI" >/dev/null 2>&1 || true
    if adb pull "$DEVICE_UI" "$out" >/dev/null 2>&1 && [ -s "$out" ] \
       && PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" validate "$out" >/dev/null 2>&1; then
      return 0
    fi
    sleep 0.4
  done
  return 1
}

# --------------------------------------------------------------------------- #
# logcat / gfxinfo collection
# --------------------------------------------------------------------------- #
clear_buffers() {
  adb logcat -c >/dev/null 2>&1 || true
  adb logcat -b crash -c >/dev/null 2>&1 || true
  adb shell dumpsys gfxinfo "$APP_ID" reset >/dev/null 2>&1 || true
  sleep 0.3  # let the reset settle before the driver's tap can start the measured animation
}

count_crash() { # scene -> prints the number of app-related crash lines
  local scene="$1" crash="$OUT/logcat_${scene}_crash.txt" all="$OUT/logcat_${scene}_all.txt"
  local n=0 m=0
  n=$(grep -c 'com\.gratis\.app' "$crash" 2>/dev/null || true)
  m=$(grep -cE 'Process: com\.gratis\.app|FATAL EXCEPTION.*com\.gratis\.app' "$all" 2>/dev/null || true)
  n=${n:-0}
  m=${m:-0}
  if [ "$n" -lt "$m" ]; then n="$m"; fi
  printf '%s' "$n"
}

collect_scene_logs() { # scene -> logcat_gratisframe + all + crash, sets crash_lines
  local scene="$1"
  adb logcat -d -v time -s 'GratisFrame:V' 2>/dev/null | tr -d '\r' \
    > "$OUT/logcat_${scene}_gratisframe.txt" || true
  adb logcat -d -v time 2>/dev/null | tr -d '\r' \
    > "$OUT/logcat_${scene}_all.txt" || true
  adb logcat -b crash -d -v time 2>/dev/null | tr -d '\r' \
    > "$OUT/logcat_${scene}_crash.txt" || true
  local crash
  crash=$(count_crash "$scene")
  meta "$scene" crash_lines "${crash:-0}"
}

capture_gfxinfo() { # scene
  local scene="$1"
  adb shell dumpsys gfxinfo "$APP_ID" framestats 2>/dev/null | tr -d '\r' \
    > "$OUT/gfxinfo_${scene}.txt" || true
}

has_summary() { # scene -> 0 when a valid FRAME_SUMMARY for this scene is in the captured logs
  local scene="$1"
  PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" has-summary --scene "$scene" \
    "$OUT/logcat_${scene}_gratisframe.txt" "$OUT/logcat_${scene}_all.txt" >/dev/null 2>&1
}

# --------------------------------------------------------------------------- #
# summary / abort
# --------------------------------------------------------------------------- #
write_summary() {
  local commit model sdk device started
  local args=(summary --out-dir "$OUT")
  commit=$(git rev-parse HEAD 2>/dev/null || echo unknown)
  args+=(--commit "$commit" --apk "$APK")
  [ -f "$SIGNER_FILE" ] && args+=(--signer-file "$SIGNER_FILE")
  [ -f "$OUT/env.txt" ] && args+=(--env-file "$OUT/env.txt")
  model=""
  sdk=""
  if command -v adb >/dev/null 2>&1; then
    model=$(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r' | head -1 || true)
    sdk=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' | head -1 || true)
  fi
  device="${model:-emulator} / Android API ${sdk:-?} / pixel_6 / google_apis x86_64 / 1080x2400"
  args+=(--device "$device")
  started=$(cat .run_started_epoch 2>/dev/null || true)
  [ -n "$started" ] && args+=(--started-epoch "$started")
  [ -n "${ABORT_REASON:-}" ] && args+=(--abort-reason "$ABORT_REASON")
  PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" "${args[@]}"
}

early_abort() { # reason, human note, exit code
  local reason="$1" note="$2" code="${3:-1}" s
  ABORT_REASON="$reason"
  step "ABORT: $note"
  printf 'ABORT: %s\n' "$note" >> "$OUT/actions.txt"
  for s in $SCENES; do
    if [ -z "$(meta_get "$s" status || true)" ]; then
      meta "$s" status failed
      meta "$s" fail_reason "$reason"
    fi
  done
  write_summary || true
  if [ ! -s "$OUT/result.txt" ]; then
    printf 'FAIL\nreason: %s\n' "$reason" > "$OUT/result.txt"
  fi
  exit "$code"
}

finish_scene() { # scene, status (ok|failed), optional reason
  local scene="$1" status="$2" reason="${3:-}"
  local pid_before pid_after crash fg
  pid_before=$(meta_get "$scene" pid_before || true)
  pid_after=$(app_pid || true)
  meta "$scene" pid_after "${pid_after:-}"
  if [ -z "$pid_before" ]; then
    if [ "$status" = ok ]; then
      status=failed
      reason=app_not_running_before_scene
    fi
    meta "$scene" pid_changed no
  elif [ "$pid_before" != "${pid_after:-}" ]; then
    meta "$scene" pid_changed yes
    if [ "$status" = ok ]; then
      status=failed
      reason=app_restarted_or_crashed
    fi
  else
    meta "$scene" pid_changed no
  fi
  crash=$(meta_get "$scene" crash_lines || true)
  crash=${crash:-0}
  if [ "$crash" != "0" ]; then
    if [ "$status" = ok ]; then
      status=failed
      reason=app_crash
    elif [ -z "$reason" ] || [ "$reason" = "no_frame_summary" ]; then
      reason=app_crash
    fi
  fi
  fg=$(fg_package || true)
  meta "$scene" foreground_at_end "${fg:-unknown}"
  if [ "$status" = ok ] && [ "$fg" != "$APP_ID" ]; then
    status=failed
    reason=app_not_foreground_at_end
  fi
  meta "$scene" status "$status"
  [ -n "$reason" ] && meta "$scene" fail_reason "$reason"
  act "$scene" "RESULT status=$status${reason:+ reason=$reason} pid_before=${pid_before:-none} pid_after=${pid_after:-none} crash_lines=$crash foreground=${fg:-unknown}"
  if [ "$status" = ok ]; then
    step "scene $scene: OK"
  else
    step "scene $scene: FAILED ($reason)"
  fi
}

# --------------------------------------------------------------------------- #
# UI lookups
# --------------------------------------------------------------------------- #
find_add() { # tries (default 12) -> sets ADD_LINE, copies ui_add_found.xml
  local tries="${1:-12}" i line
  for i in $(seq 1 "$tries"); do
    if dump_ui "$POLL_XML"; then
      if line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
            --package "$APP_ID" --desc "Add" --quiet 2>/dev/null); then
        ADD_LINE="$line"
        cp "$POLL_XML" "$OUT/ui_add_found.xml" 2>/dev/null || true
        return 0
      fi
      # Fallback: a clickable node whose content-desc contains "Add", in the bottom composer area.
      if line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
            --package "$APP_ID" --desc-contains "Add" --clickable --min-top-frac 0.55 \
            --size-range 50 300 --quiet 2>/dev/null); then
        ADD_LINE="$line"
        cp "$POLL_XML" "$OUT/ui_add_found_fallback.xml" 2>/dev/null || true
        return 0
      fi
    fi
    sleep 0.6
  done
  return 1
}

find_photos() { # xml out -> sets PHOTOS_LINE; retries a few times if the sheet is still sliding in
  local xml="$1" i line
  for i in 1 2 3 4 5; do
    if dump_ui "$xml"; then
      if line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$xml" \
            --package "$APP_ID" --text "Photos" --quiet 2>/dev/null); then
        PHOTOS_LINE="$line"
        return 0
      fi
      if line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$xml" \
            --package "$APP_ID" --label-contains "Photos" --clickable --quiet 2>/dev/null); then
        PHOTOS_LINE="$line"
        return 0
      fi
    fi
    sleep 0.7
  done
  return 1
}

find_attached() { # xml out -> sets ATTACHED_LINE
  local xml="$1" i line fg
  for i in $(seq 1 20); do
    fg=$(fg_package || true)
    if [ "$fg" = "$APP_ID" ]; then
      if dump_ui "$xml"; then
        if line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$xml" \
              --package "$APP_ID" --desc-contains "Attached" --order largest-y --quiet 2>/dev/null); then
          ATTACHED_LINE="$line"
          return 0
        fi
      fi
    fi
    sleep 0.7
  done
  return 1
}

sheet_visible() { # xml -> 0 when the Add-to-chat sheet still shows in the dump
  local xml="$1"
  PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$xml" --package "$APP_ID" --text "Photos" \
    --quiet >/dev/null 2>&1 \
    || PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$xml" --package "$APP_ID" --text "Add to chat" \
    --quiet >/dev/null 2>&1
}

close_sheet() { # scene, xml out -> 0 when the sheet is gone and the closed dump parsed
  local scene="$1" xml="$2" line x y pkg bounds text desc
  if dump_ui "$POLL_XML" && line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
        --package "$APP_ID" --desc "Close" --prefer-clickable --quiet 2>/dev/null); then
    IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"
    act "$scene" "TAP the sheet's Close node at ($x,$y) bounds=$bounds"
    adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
    sleep 1.5
  else
    act "$scene" "TAP the scrim at (540,300) to close the sheet"
    adb shell input tap 540 300 >/dev/null 2>&1 || true
    sleep 1.5
  fi
  if ! dump_ui "$xml"; then
    act "$scene" "could not dump the UI after closing the sheet"
    return 1
  fi
  if sheet_visible "$xml"; then
    act "$scene" "sheet still present after the close tap; pressing Back"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
    sleep 1.5
    if ! dump_ui "$xml"; then
      act "$scene" "could not dump the UI after pressing Back"
      return 1
    fi
  fi
  if sheet_visible "$xml"; then
    return 1
  fi
  return 0
}

# --------------------------------------------------------------------------- #
# SCENE 1: sheet_open
# --------------------------------------------------------------------------- #
run_sheet_open() {
  local scene="sheet_open"
  local x y pkg bounds text desc pid_before found closed status reason t0
  act "$scene" "START: open the Add-to-chat sheet with the composer '+' (content-desc Add)"
  ensure_app_foreground
  if ! find_add 12; then
    cp "$POLL_XML" "$OUT/ui_fail_sheet_open_add.xml" 2>/dev/null || true
    screencap "$OUT/shot_sheet_open_failed.png" || true
    collect_scene_logs "$scene"
    finish_scene "$scene" failed add_button_not_found
    return 1
  fi
  IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$ADD_LINE"
  meta "$scene" tap_add "$x,$y"
  meta "$scene" add_bounds "$bounds"
  act "$scene" "TAP composer '+' at ($x,$y) bounds=$bounds package=$pkg"

  screencap "$OUT/shot_sheet_open_before.png" || true
  dump_ui "$OUT/ui_sheet_open_before.xml" || true
  pid_before=$(app_pid || true)
  meta "$scene" pid_before "$pid_before"

  sleep 0.6  # let the pre-scene UI dump/screencap load settle before the measured window
  clear_buffers
  adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
  t0=$(date +%s.%N)
  meta "$scene" tap_epoch "$t0"
  act "$scene" "tap injected; waiting 3.0 s (animations ON; no UI dump/screenshot/gfxinfo during the measured window)"
  sleep 3.0

  # Read the frame log FIRST. If the app already emitted FRAME_SUMMARY, its recording window is
  # closed, so the heavier UI verification below cannot add frames to the measured scene.
  collect_scene_logs "$scene"
  capture_gfxinfo "$scene"
  found=no
  if find_photos "$OUT/ui_sheet_open_open.xml"; then found=yes; fi
  meta "$scene" sheet_found "$found"
  act "$scene" "sheet open check after 3.0 s: sheet_found=$found"
  if [ "$found" = yes ]; then
    screencap "$OUT/shot_sheet_open_open.png" || true
    if close_sheet "$scene" "$OUT/ui_sheet_open_closed.xml"; then closed=yes; else closed=no; fi
  else
    screencap "$OUT/shot_sheet_open_failed.png" || true
    closed=no
  fi
  meta "$scene" sheet_closed "$closed"

  collect_scene_logs "$scene"
  status=ok
  reason=""
  if [ "$found" != yes ]; then
    status=failed
    reason=sheet_not_found
  elif [ "$closed" != yes ]; then
    status=failed
    reason=sheet_not_closed
  elif ! has_summary "$scene"; then
    status=failed
    reason=no_frame_summary
  fi
  finish_scene "$scene" "$status" "$reason"
  [ "$status" = ok ]
}

# --------------------------------------------------------------------------- #
# ATTACH: push PNG -> + -> Photos -> system picker -> select -> confirm -> tile
# --------------------------------------------------------------------------- #
run_attach() {
  local scene="attach"
  local x y pkg bounds text desc line pid_before status reason fg fg2 i
  local attached=no picked=no picker_kind="" picker_pkg="" item_line="" confirmed=""
  status=ok
  reason=""
  act "$scene" "START: attach one image through the real system photo picker"
  ensure_app_foreground
  meta "$scene" pid_before "$(app_pid || true)"
  clear_buffers

  if ! find_add 10; then
    cp "$POLL_XML" "$OUT/ui_fail_attach_add.xml" 2>/dev/null || true
    screencap "$OUT/shot_attach_failed.png" || true
    status=failed
    reason=add_button_not_found
  fi

  if [ "$status" = ok ]; then
    IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$ADD_LINE"
    meta "$scene" tap_add "$x,$y"
    act "$scene" "TAP composer '+' at ($x,$y) bounds=$bounds package=$pkg"
    adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
    sleep 2.5
    if ! find_photos "$OUT/ui_attach_sheet.xml"; then
      cp "$OUT/ui_attach_sheet.xml" "$OUT/ui_fail_attach_sheet.xml" 2>/dev/null || true
      screencap "$OUT/shot_attach_failed.png" || true
      status=failed
      reason=photos_tile_not_found
    fi
  fi

  if [ "$status" = ok ]; then
    IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$PHOTOS_LINE"
    meta "$scene" tap_photos "$x,$y"
    meta "$scene" photos_bounds "$bounds"
    act "$scene" "TAP 'Photos' at ($x,$y) bounds=$bounds package=$pkg"
    adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
    sleep 1.2

    # ---- system photo picker ----
    for i in $(seq 1 20); do
      fg=$(fg_package || true)
      if [ -n "$fg" ] && [ "$fg" != "$APP_ID" ]; then
        if dump_ui "$POLL_XML"; then
          item_line=""
          picker_kind=""
          if item_line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
                --package "$fg" --label-contains "gratis_frame_probe" --prefer-clickable \
                --size-range 150 600 --min-top-frac 0.05 --order smallest-xy --quiet 2>/dev/null); then
            picker_kind="filename"
          elif item_line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
                --package "$fg" --label-contains "frame_probe" --prefer-clickable \
                --size-range 150 600 --min-top-frac 0.05 --order smallest-xy --quiet 2>/dev/null); then
            picker_kind="filename-partial"
          elif item_line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
                --package "$fg" --label-contains "Photo taken" --prefer-clickable \
                --size-range 150 600 --min-top-frac 0.05 --order smallest-xy --quiet 2>/dev/null); then
            picker_kind="photo-taken-label"
          elif [ "$i" -ge 5 ] && item_line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
                --package "$fg" --clickable --size-range 150 600 --min-top-frac 0.05 \
                --order smallest-xy --quiet 2>/dev/null); then
            picker_kind="first-grid-clickable"
          elif [ "$i" -ge 5 ] && item_line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
                --package "$fg" --size-range 150 600 --min-top-frac 0.05 \
                --order smallest-xy --quiet 2>/dev/null); then
            picker_kind="first-grid-any"
          fi
          if [ -n "$item_line" ]; then
            picked=yes
            picker_pkg="$fg"
            cp "$POLL_XML" "$OUT/ui_picker.xml" 2>/dev/null || true
            break
          fi
        fi
      fi
      sleep 1
    done

    if [ "$picked" != yes ]; then
      dump_ui "$OUT/ui_fail_attach_picker.xml" || cp "$POLL_XML" "$OUT/ui_fail_attach_picker.xml" 2>/dev/null || true
      screencap "$OUT/shot_attach_failed.png" || true
      meta "$scene" picker_error "no picker item found within 20 s (last foreground=${fg:-unknown})"
      act "$scene" "photo picker item NOT found within 20 s (last foreground=${fg:-unknown})"
      status=failed
      reason=picker_item_not_found
    else
      IFS=$'\x1f' read -r x y picker_pkg bounds text desc <<< "$item_line"
      meta "$scene" picker_package "$picker_pkg"
      meta "$scene" picker_item_kind "$picker_kind"
      meta "$scene" picker_bounds "$bounds"
      meta "$scene" picker_text "$text"
      meta "$scene" picker_desc "$desc"
      act "$scene" "TAP picker item ($picker_kind) at ($x,$y) package=$picker_pkg bounds=$bounds text='$text' desc='$desc'"
      adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
      sleep 0.9

      # Multi-select picker: if it is still in front, tap Add/Select/Done.
      confirmed=""
      for i in $(seq 1 8); do
        fg2=$(fg_package || true)
        if [ "$fg2" = "$APP_ID" ]; then
          confirmed="already"
          break
        fi
        [ -z "$fg2" ] && fg2="$picker_pkg"
        if dump_ui "$POLL_XML"; then
          if line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
                --package "$fg2" --label-in "Add,Select,Done,Open,Insert,Choose" \
                --prefer-clickable --order largest-y --quiet 2>/dev/null); then
            confirmed="label"
            break
          fi
          if line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$POLL_XML" \
                --package "$fg2" --label-regex '^(Add|Select|Done|Open|Insert|Choose)(\b.*)?$' \
                --prefer-clickable --order largest-y --quiet 2>/dev/null); then
            confirmed="regex"
            break
          fi
        fi
        sleep 0.7
      done
      if [ "$confirmed" = label ] || [ "$confirmed" = regex ]; then
        cp "$POLL_XML" "$OUT/ui_picker_confirm.xml" 2>/dev/null || true
        IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"
        meta "$scene" picker_confirm "tapped at $x,$y text='$text' desc='$desc' ($confirmed)"
        act "$scene" "TAP picker confirm at ($x,$y) package=$pkg text='$text' desc='$desc' ($confirmed)"
        adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
        sleep 1.0
      elif [ "$confirmed" = already ]; then
        meta "$scene" picker_confirm "not needed (app returned to front after the item tap)"
        act "$scene" "picker returned to the app after the item tap; no confirm tap needed"
      else
        meta "$scene" picker_confirm "not found"
        act "$scene" "no picker confirm button found within ~6 s; continuing to wait for the attachment"
      fi

      if find_attached "$OUT/ui_attached.xml"; then
        attached=yes
        act "$scene" "attachment tile found (content-desc contains 'Attached'); settling 1.5 s for the add animation / IME"
        sleep 1.5
        screencap "$OUT/shot_attached.png" || true
      else
        cp "$POLL_XML" "$OUT/ui_fail_attach_tile.xml" 2>/dev/null || true
        screencap "$OUT/shot_attach_failed.png" || true
        act "$scene" "no attachment tile appeared in the app within 20 s after the picker"
        status=failed
        reason=attachment_tile_not_found
      fi
    fi
  fi

  meta "$scene" attached "$attached"
  collect_scene_logs "$scene"
  finish_scene "$scene" "$status" "$reason"
  [ "$attached" = yes ] && [ "$status" = ok ]
}

# --------------------------------------------------------------------------- #
# SCENE 2: removal
# --------------------------------------------------------------------------- #
run_removal() {
  local scene="removal"
  local line x y mode tile_bounds candidate_bounds expected candidate_label
  local pid_before status reason removed attached_after preview_open summary_ok t0 after_dump_ok
  act "$scene" "START: tap the attachment tile's remove X, then wait 2.5 s"
  ensure_app_foreground
  sleep 1.0

  if ! dump_ui "$OUT/ui_removal_before.xml"; then
    screencap "$OUT/shot_removal_failed.png" || true
    collect_scene_logs "$scene"
    finish_scene "$scene" failed ui_dump_before_removal_failed
    return 1
  fi
  if ! line=$(PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" remove "$OUT/ui_removal_before.xml" \
        --package "$APP_ID" --tile-desc "Attached" \
        --record "$OUT/scene_removal_actions.txt" --note "attachment remove X" \
        --quiet 2>/dev/null); then
    PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" texts "$OUT/ui_removal_before.xml" \
      --package "$APP_ID" > "$OUT/ui_removal_before_labels.txt" 2>/dev/null || true
    screencap "$OUT/shot_removal_failed.png" || true
    collect_scene_logs "$scene"
    finish_scene "$scene" failed attachment_tile_not_found
    return 1
  fi
  candidate_label=""
  IFS=$'\x1f' read -r x y mode tile_bounds candidate_bounds expected candidate_label <<< "$line"
  meta "$scene" remove_mode "$mode"
  meta "$scene" tile_bounds "$tile_bounds"
  meta "$scene" remove_candidate_bounds "$candidate_bounds"
  meta "$scene" remove_candidate_label "$candidate_label"
  meta "$scene" remove_target "$x,$y"
  meta "$scene" remove_expected "$expected"
  act "$scene" "remove target: tap ($x,$y) mode=$mode tile=$tile_bounds candidate=${candidate_bounds:-none} expected=$expected label='${candidate_label}'"

  screencap "$OUT/shot_removal_before.png" || true
  pid_before=$(app_pid || true)
  meta "$scene" pid_before "$pid_before"

  sleep 0.6  # let the pre-scene UI dump/screencap load settle before the measured window
  clear_buffers
  adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
  t0=$(date +%s.%N)
  meta "$scene" tap_epoch "$t0"
  act "$scene" "tap injected; waiting 2.5 s (animations ON; no UI dump/screenshot/gfxinfo during the measured window)"
  sleep 2.5

  # Read the frame log FIRST (same hygiene as sheet_open): once FRAME_SUMMARY is in, the recording
  # window is closed and the gfxinfo dump + UI verification below cannot pollute it.
  collect_scene_logs "$scene"
  summary_ok=no
  if has_summary "$scene"; then summary_ok=yes; fi
  meta "$scene" summary_seen "$summary_ok"
  capture_gfxinfo "$scene"

  attached_after=yes
  preview_open=no
  removed=no
  after_dump_ok=no
  if dump_ui "$OUT/ui_removal_after.xml"; then
    after_dump_ok=yes
    if ! PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$OUT/ui_removal_after.xml" \
          --package "$APP_ID" --desc-contains "Attached" --quiet >/dev/null 2>&1; then
      attached_after=no
    fi
    if PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" pick "$OUT/ui_removal_after.xml" \
          --package "$APP_ID" --desc "Close" --quiet >/dev/null 2>&1; then
      preview_open=yes
    fi
  fi
  if [ "$attached_after" = no ] && [ "$preview_open" = no ]; then removed=yes; fi
  meta "$scene" after_dump_ok "$after_dump_ok"
  meta "$scene" attached_after "$attached_after"
  meta "$scene" preview_open "$preview_open"
  meta "$scene" removed "$removed"
  screencap "$OUT/shot_removal_after.png" || true

  status=ok
  reason=""
  if [ "$summary_ok" != yes ]; then
    status=failed
    if [ "$preview_open" = yes ]; then
      reason=remove_tap_opened_preview
    elif [ "$attached_after" = yes ]; then
      reason=remove_tap_no_effect
    else
      reason=no_frame_summary
    fi
  elif [ "$removed" != yes ]; then
    status=failed
    if [ "$after_dump_ok" != yes ]; then
      reason=ui_dump_after_removal_failed
    elif [ "$preview_open" = yes ]; then
      reason=attachment_still_present_preview_open
    else
      reason=attachment_still_present_after_tap
    fi
  fi
  finish_scene "$scene" "$status" "$reason"
  [ "$status" = ok ]
}

# --------------------------------------------------------------------------- #
# device setup / image / install / launch
# --------------------------------------------------------------------------- #
setup_device() {
  local i boot=no model sdk abi fp uid root_ok=no root_out
  local k anim_window anim_transition anim_animator wm_size wm_density
  step "waiting for the emulator to finish booting"
  adb wait-for-device || early_abort adb_unavailable "adb wait-for-device failed" 1
  for i in $(seq 1 120); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
      boot=yes
      break
    fi
    sleep 1
  done
  if [ "$boot" != yes ]; then
    early_abort emulator_boot_failed "the emulator did not report sys.boot_completed=1 within 120 s" 1
  fi
  for i in $(seq 1 30); do
    [ "$(adb shell getprop init.svc.bootanim 2>/dev/null | tr -d '\r')" = "stopped" ] && break
    sleep 1
  done

  model=$(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r' | head -1 || true)
  sdk=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' | head -1 || true)
  abi=$(adb shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r' | head -1 || true)
  fp=$(adb shell getprop ro.build.fingerprint 2>/dev/null | tr -d '\r' | head -1 || true)
  env_put device_model "${model:-unknown}"
  env_put device_sdk "${sdk:-unknown}"
  env_put device_abi "${abi:-unknown}"
  env_put device_fingerprint "${fp:-unknown}"
  env_put emulator_profile "pixel_6 (1080x2400)"
  env_put emulator_image "system-images;android-33;google_apis;x86_64"
  env_put emulator_gpu "swiftshader_indirect (software GPU; absolute ms are emulator numbers)"
  step "emulator: model=${model:-?} sdk=${sdk:-?} abi=${abi:-?}"

  step "unlocking the screen and keeping it on"
  adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  adb shell svc power stayon true >/dev/null 2>&1 || true
  adb shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1 || true
  adb shell input keyevent 82 >/dev/null 2>&1 || true
  sleep 1

  step "trying 'adb root' (google_apis images allow it; continuing either way)"
  root_out=$(adb root 2>&1 || true)
  printf '%s\n' "$root_out" | tr -d '\r' | sed 's/^/FRAME-INFO: adb root: /'
  sleep 2
  adb wait-for-device >/dev/null 2>&1 || true
  sleep 1
  uid=$(adb shell id -u 2>/dev/null | tr -d '\r' | head -1 || true)
  if [ "$uid" = "0" ]; then root_ok=yes; fi
  env_put adb_root "$root_ok"
  step "adb root: uid=${uid:-unknown} -> root=$root_ok"

  step "keeping animations ON: window/transition/animator scales = 1"
  for k in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb shell settings put global "$k" 1 >/dev/null 2>&1 || true
  done
  anim_window=$(adb shell settings get global window_animation_scale 2>/dev/null | tr -d '\r' || true)
  anim_transition=$(adb shell settings get global transition_animation_scale 2>/dev/null | tr -d '\r' || true)
  anim_animator=$(adb shell settings get global animator_duration_scale 2>/dev/null | tr -d '\r' || true)
  env_put anim_window "${anim_window:-unknown}"
  env_put anim_transition "${anim_transition:-unknown}"
  env_put anim_animator "${anim_animator:-unknown}"
  info "animation scales: window=${anim_window:-?} transition=${anim_transition:-?} animator=${anim_animator:-?}"

  adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  adb shell input keyevent 82 >/dev/null 2>&1 || true
  sleep 1
  local kg
  kg=$(adb shell dumpsys window 2>/dev/null | tr -d '\r' \
    | grep -E "mDreamingLockscreen|isStatusBarKeyguard|mShowingLockscreen" | head -3 || true)
  if printf '%s' "$kg" | grep -q "true"; then
    step "keyguard still showing; swiping up and dismissing"
    adb shell input swipe 540 2100 540 500 250 >/dev/null 2>&1 || true
    sleep 1
    adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
    adb shell input keyevent 82 >/dev/null 2>&1 || true
    sleep 1
  fi
  wm_size=$(adb shell wm size 2>/dev/null | tr -d '\r' | head -1 || true)
  wm_density=$(adb shell wm density 2>/dev/null | tr -d '\r' | head -1 || true)
  env_put wm_size "${wm_size:-unknown}"
  env_put wm_density "${wm_density:-unknown}"
  info "screen: size=${wm_size:-?} density=${wm_density:-?}"
}

prepare_image() {
  local i push_out local_sz remote_sz pushed=no indexed=no qout=""
  step "generating a small test PNG and pushing it to $PNG_DEVICE"
  PYTHONDONTWRITEBYTECODE=1 python3 "$HELPER" make-png "$PNG_LOCAL" \
    || early_abort image_generate_failed "could not generate the test PNG with $HELPER" 1
  [ -s "$PNG_LOCAL" ] || early_abort image_generate_failed "the generated test PNG is missing" 1
  adb shell mkdir -p /sdcard/Pictures >/dev/null 2>&1 || true
  push_out=$(adb push "$PNG_LOCAL" "$PNG_DEVICE" 2>&1 || true)
  printf '%s\n' "$push_out" | tr -d '\r' | sed 's/^/FRAME-INFO: push png: /'
  local_sz=$(stat -c%s "$PNG_LOCAL" 2>/dev/null || echo 0)
  remote_sz=$(adb shell stat -c %s "$PNG_DEVICE" 2>/dev/null | tr -d '\r' || true)
  if [ -n "$remote_sz" ] && [ "$remote_sz" = "$local_sz" ]; then pushed=yes; fi
  env_put image_pushed "$pushed"
  if [ "$pushed" != yes ]; then
    warn "PNG push size mismatch (local=$local_sz remote=${remote_sz:-missing}); the photo picker may be empty"
  fi

  step "indexing the PNG in MediaStore (scan_volume + scan_file + MEDIA_SCANNER_SCAN_FILE)"
  adb shell content call --uri content://media --method scan_volume --arg external_primary \
    >/dev/null 2>&1 || true
  adb shell content call --uri content://media --method scan_file --arg "$PNG_DEVICE" \
    >/dev/null 2>&1 || true
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
    -d "file://$PNG_DEVICE" >/dev/null 2>&1 || true

  for i in $(seq 1 20); do
    qout=$(adb shell "content query --uri content://media/external/images/media --projection _id:_display_name:_data" \
      2>/dev/null | tr -d '\r' || true)
    if printf '%s\n' "$qout" | grep -q "gratis_frame_probe"; then
      indexed=yes
      break
    fi
    if [ "$i" = 4 ]; then
      adb shell content call --uri content://media --method scan_file --arg "$PNG_DEVICE" \
        >/dev/null 2>&1 || true
    fi
    if [ "$i" = 8 ]; then
      adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
        -d "file://$PNG_DEVICE" >/dev/null 2>&1 || true
    fi
    sleep 1
  done
  env_put media_indexed "$indexed"
  if [ "$indexed" = yes ]; then
    step "MediaStore indexed gratis_frame_probe.png"
    info "MediaStore row: $(printf '%s\n' "$qout" | grep gratis_frame_probe | head -1)"
  else
    warn "gratis_frame_probe.png was NOT found in MediaStore after 20 s; the picker may be empty"
    info "last MediaStore query output: ${qout:-<empty>}"
  fi
}

install_apk() {
  local install_out install_rc
  step "uninstalling any old $APP_ID first (fresh app data, so no restored chats/recents)"
  adb uninstall "$APP_ID" >/dev/null 2>&1 || true
  sleep 1
  step "installing the RELEASE APK: adb install -r $APK"
  install_out=$(adb install -r "$APK" 2>&1)
  install_rc=$?
  printf '%s\n' "$install_out" | tr -d '\r' | sed 's/^/FRAME-INFO: install: /'
  if [ "$install_rc" -ne 0 ] || ! printf '%s\n' "$install_out" | grep -q "Success"; then
    env_put install failed
    early_abort install_failed "adb install -r failed (rc=$install_rc): $(printf '%s' "$install_out" | tr '\n' ' ' | cut -c1-300)" 1
  fi
  env_put install ok
  step "release APK installed OK"
  info "package: $(adb shell dumpsys package "$APP_ID" 2>/dev/null | tr -d '\r' | grep -m1 versionName || true)"
}

launch_app() {
  step "launching $MAIN_ACTIVITY on a fresh app install"
  adb shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
  adb logcat -c >/dev/null 2>&1 || true
  adb logcat -b crash -c >/dev/null 2>&1 || true
  adb shell am start -W -n "$MAIN_ACTIVITY" 2>&1 | tr -d '\r' | tee "$OUT/am_start.txt" || true
  sleep 3
  screencap "$OUT/shot_launch.png" || true
  if find_add 15; then
    env_put launch ok
    step "composer '+' (content-desc Add) found; the app is ready"
    return 0
  fi
  cp "$POLL_XML" "$OUT/ui_fail_launch.xml" 2>/dev/null || true
  screencap "$OUT/shot_launch_failed.png" || true
  adb logcat -d -v time 2>/dev/null | tr -d '\r' > "$OUT/logcat_launch_all.txt" || true
  adb logcat -b crash -d -v time 2>/dev/null | tr -d '\r' > "$OUT/logcat_launch_crash.txt" || true
  env_put launch add_not_found
  return 1
}

# --------------------------------------------------------------------------- #
# main
# --------------------------------------------------------------------------- #
main() {
  mkdir -p "$OUT"
  : > "$OUT/env.txt"
  : > "$OUT/actions.txt"
  local s
  for s in $SCENES; do
    : > "$OUT/scene_${s}_meta.txt"
    : > "$OUT/scene_${s}_actions.txt"
  done
  # Remove only files this script generates; keep release_signer.txt written by the workflow.
  rm -f "$OUT"/logcat_* "$OUT"/gfxinfo_* "$OUT"/shot_* "$OUT"/ui_* "$OUT"/summary.txt \
    "$OUT"/result.txt "$OUT"/frame_probe.png "$OUT"/am_start.txt 2>/dev/null || true

  step "frame-proof driver start: cwd=$(pwd) out=$OUT helper=$HELPER"
  step "APK=$APK ($( [ -f "$APK" ] && stat -c%s "$APK" || echo MISSING ) bytes)"
  step "host: $(uname -srm | tr '\n' ' '); python3=$(python3 --version 2>&1 | head -1); adb=$(command -v adb || echo MISSING)"

  if ! command -v adb >/dev/null 2>&1 && [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/platform-tools" ]; then
    export PATH="$ANDROID_HOME/platform-tools:$PATH"
  fi
  if ! command -v adb >/dev/null 2>&1; then
    printf 'FAIL\nreason: adb is not on PATH\n' > "$OUT/result.txt"
    early_abort adb_missing "adb is not on PATH" 1
  fi
  if [ ! -f "$HELPER" ]; then
    printf 'FAIL\nreason: helper missing\n' > "$OUT/result.txt"
    echo "FRAME-FAIL: helper $HELPER is missing" >&2
    exit 1
  fi
  if [ ! -f "$APK" ]; then
    env_put install missing
    early_abort apk_missing "the release APK was not built at $APK" 1
  fi

  setup_device
  prepare_image
  install_apk

  if ! launch_app; then
    early_abort add_button_not_found "the composer '+' (content-desc Add) was not found within 15 s of launch; see ui_fail_launch.xml, shot_launch_failed.png and logcat_launch_*" 2
  fi

  # Scene 1: sheet open.
  run_sheet_open || true

  # Attachment prerequisite.
  run_attach || true

  # Scene 2: removal, only when an attachment is really on screen and the app is alive.
  if [ "$(meta_get attach attached || true)" = yes ] \
     && [ "$(meta_get attach crash_lines || true)" = "0" ] \
     && [ -n "$(app_pid || true)" ]; then
    run_removal || true
  else
    meta removal status failed
    meta removal fail_reason attachment_not_attached
    act removal "SKIPPED: the attach step did not leave an attachment tile on screen (see scene_attach evidence)"
    step "scene removal: FAILED (attachment_not_attached)"
  fi

  step "writing $OUT/summary.txt and $OUT/result.txt"
  local rc=0
  write_summary || rc=$?
  if [ ! -s "$OUT/result.txt" ]; then
    printf 'FAIL\nreason: summary helper wrote no result.txt\n' > "$OUT/result.txt"
    [ "$rc" -eq 0 ] && rc=2
  fi
  step "frame-proof driver finished: exit=$rc (0 = PASS; non-zero = FAIL; see summary.txt)"
  exit "$rc"
}

main
