#!/usr/bin/env bash
# =============================================================================
# Gratis emulator-proof driver  (gratis-native/diag/emulator-diag.sh)
# =============================================================================
# Runs INSIDE reactivecircus/android-emulator-runner on ubuntu-latest, with an
# API 33 google_apis x86_64 pixel_6 emulator (1080x2400) already booted and
# attached to adb. The workflow job `emulator-proof` in
# .github/workflows/native.yml builds the RELEASE APK, generates diag10.mp4,
# then calls this script as:   bash gratis-native/diag/emulator-diag.sh
#
# It drives the installed RELEASE APK through the real UI with adb, through a
# system photo picker (flow A: content:// URI) and the recorded-clip diag extra
# (flow B: --es gratis_diag recorded), and records the evidence into
# gratis-native/diag-out/ (screenshots, screen recordings, UI dumps, logcat,
# summary.txt). The evidence is the product.
#
# Exit codes:
#   0  both flows reached the +5 s observation (a CLOSED preview is still 0)
#   2  a basic UI step failed (could not install, or could not find the
#      composer '+' / 'Attached video' / a UI dump) -- summary.txt still written
#   1  the script aborted before the flows (missing APK / adb / test video)
#
# Every important line is prefixed DIAG-STEP: / DIAG-INFO: so the job log is
# readable. UI parsing lives in gratis-native/diag/ui_drive.py.
# =============================================================================
set -u
set -o pipefail

cd "$GITHUB_WORKSPACE" || exit 1

APP_ID="com.gratis.app.native"
MAIN_ACTIVITY="com.gratis.app.native/com.gratis.app.MainActivity"
APK="gratis-native/app/build/outputs/apk/release/app-release.apk"
OUT="gratis-native/diag-out"
HELPER="gratis-native/diag/ui_drive.py"
TEST_VIDEO="gratis-native/diag-out/diag10.mp4"
DEVICE_MOVIE="/sdcard/Movies/diag10.mp4"
DEVICE_INPUT="/sdcard/Android/data/com.gratis.app.native/files/diag_input.mp4"
DEVICE_UI="/sdcard/ui.xml"

# --------------------------------------------------------------------------- #
# logging helpers
# --------------------------------------------------------------------------- #
step() { echo "DIAG-STEP: $*"; }
info() { echo "DIAG-INFO: $*"; }
elapsed() { awk -v a="$1" -v b="$2" 'BEGIN { printf "%.2f", b - a }'; }

write_meta() { # $1 = flow letter, $2 = key, $3 = value
  echo "$2=$3" >> "$OUT/flow${1}_meta.txt"
}

meta_fail() { # $1 = flow letter, $2 = short reason token, $3 = human note
  local f="$1" reason="$2" note="$3"
  write_meta "$f" fail "$reason"
  echo "FLOW_FAILED: $note" >> "$OUT/flow${f}_actions.txt"
  step "FLOW$f FAILED: $note (fail=$reason)"
}

write_summary_file() {
  local commit model sdk
  commit=$(git rev-parse HEAD 2>/dev/null || echo unknown)
  model=$(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r' | head -1 || true)
  sdk=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' | head -1 || true)
  python3 "$HELPER" summary --out-dir "$OUT" --commit "$commit" --apk "$APK" \
    --device "${model:-emulator} / Android API ${sdk:-?} / x86_64 / pixel_6 profile" \
    --env-file "$OUT/env.txt"
}

# abort before the flows could run: write an honest summary and exit 1
early_fail() { # $1 = short reason token, $2 = human note
  local reason="$1" note="$2" f
  step "FAIL: $note"
  for f in A B; do
    printf 'ABORTED: %s\n' "$note" > "$OUT/flow${f}_actions.txt"
    printf 'fail=%s\nattached_found=no\npid_before=\npid_after=\n' "$reason" > "$OUT/flow${f}_meta.txt"
  done
  step "setup failed before the flows; writing the aborted summary"
  write_summary_file || true
  step "emulator-proof driver aborted: $reason"
  exit 1
}

# --------------------------------------------------------------------------- #
# adb helpers
# --------------------------------------------------------------------------- #
app_pid() {
  adb shell pidof "$APP_ID" 2>/dev/null | tr -d '\r' | awk '{print $1}' || true
}

fg_package() {
  # Parsed on the runner host (GNU grep -oE), not with the device's toybox grep.
  local line token
  line=$(adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' \
    | grep -m1 -E "ResumedActivity|mFocusedApp" || true)
  token=$(printf '%s\n' "$line" | grep -oE "[A-Za-z0-9_.]+/[A-Za-z0-9_.\$]+" | head -1 || true)
  echo "${token%%/*}"
}

png_ok() {
  [ -s "$1" ] || return 1
  [ "$(head -c 4 "$1" | od -An -tx1 | tr -d ' \n')" = "89504e47" ]
}

screencap() { # $1 = local path; exec-out first, shell+pull fallback
  local out="$1"
  if adb exec-out screencap -p > "$out" 2>/dev/null && png_ok "$out"; then
    return 0
  fi
  adb shell screencap -p /sdcard/_diag_shot.png >/dev/null 2>&1 || true
  if adb pull /sdcard/_diag_shot.png "$out" >/dev/null 2>&1 && png_ok "$out"; then
    return 0
  fi
  return 1
}

dump_ui() { # $1 = local path; uiautomator dump, retried up to 3 times, saved dump must parse
  local out="$1" i
  for i in 1 2 3; do
    adb shell rm -f "$DEVICE_UI" >/dev/null 2>&1 || true
    adb shell uiautomator dump "$DEVICE_UI" >/dev/null 2>&1 || true
    if adb pull "$DEVICE_UI" "$out" >/dev/null 2>&1 && [ -s "$out" ] \
       && python3 "$HELPER" validate "$out" >/dev/null 2>&1; then
      return 0
    fi
    sleep 0.4
  done
  return 1
}

capture_evidence() { # $1 = flow letter: focus + all/crash/filtered logcat
  local f="$1"
  adb shell dumpsys activity activities 2>/dev/null \
    | tr -d '\r' | grep -E "ResumedActivity|mFocusedApp" > "$OUT/flow${f}_focus.txt" || true
  adb logcat -d -v time > "$OUT/flow${f}_logcat_all.txt" 2>/dev/null || true
  adb logcat -b crash -d -v time > "$OUT/flow${f}_logcat_crash.txt" 2>/dev/null || true
  adb logcat -d -v time -s GratisDiag:V AndroidRuntime:E ActivityManager:I MediaPlayer:V VideoView:V \
    > "$OUT/flow${f}_logcat_filtered.txt" 2>/dev/null || true
  step "flow$f evidence saved: flow${f}_focus.txt, flow${f}_logcat_all.txt, flow${f}_logcat_crash.txt, flow${f}_logcat_filtered.txt"
}

sleep_until() { # $1 = T0 epoch seconds, $2 = offset seconds
  local target remaining
  target=$(awk -v a="$1" -v b="$2" 'BEGIN { printf "%.3f", a + b }')
  remaining=$(awk -v t="$target" -v n="$(date +%s.%N)" 'BEGIN { r = t - n; if (r > 0.02) printf "%.3f", r; else printf "0" }')
  if [ "$remaining" != "0" ]; then sleep "$remaining"; fi
}

# --------------------------------------------------------------------------- #
# screen recording (device side, started right before the thumbnail tap)
# --------------------------------------------------------------------------- #
start_recording() { # $1 = device path, $2 = flow letter
  local dev="$1" f="$2" pid="" size
  adb shell rm -f "$dev" >/dev/null 2>&1 || true
  # exactly as specified: 540x1200, 2 Mbps, 40 s cap, backgrounded on the device
  size="540x1200"
  adb shell "screenrecord --size 540x1200 --bit-rate 2000000 --time-limit 40 $dev >/dev/null 2>&1 &" 2>/dev/null || true
  sleep 0.8
  pid=$(adb shell pidof screenrecord 2>/dev/null | tr -d '\r' | awk '{print $1}' || true)
  if [ -z "$pid" ]; then
    # 540 is not a multiple of 16; some encoders reject it. Fall back and SAY so.
    size="720x1600"
    echo "NOTE screenrecord(540x1200) was not alive 0.8 s after start; retrying with 720x1600" >> "$OUT/flow${f}_actions.txt"
    adb shell "screenrecord --size 720x1600 --bit-rate 2000000 --time-limit 40 $dev >/dev/null 2>&1 &" 2>/dev/null || true
    sleep 0.8
    pid=$(adb shell pidof screenrecord 2>/dev/null | tr -d '\r' | awk '{print $1}' || true)
  fi
  if [ -z "$pid" ]; then
    size="default"
    echo "NOTE screenrecord(720x1600) was not alive either; retrying with the default size" >> "$OUT/flow${f}_actions.txt"
    adb shell "screenrecord --bit-rate 2000000 --time-limit 40 $dev >/dev/null 2>&1 &" 2>/dev/null || true
    sleep 0.8
    pid=$(adb shell pidof screenrecord 2>/dev/null | tr -d '\r' | awk '{print $1}' || true)
  fi
  echo "NOTE screenrecord started for flow$f: path=$dev size=$size bit-rate=2000000 time-limit=40 pid=${pid:-NONE}" >> "$OUT/flow${f}_actions.txt"
  step "flow$f: screenrecord started ($size, bit-rate 2000000, 40 s cap, pid=${pid:-NONE}) -> $dev"
}

stop_recording() { # $1 = device path, $2 = local path, $3 = flow letter
  local dev="$1" local_path="$2" f="$3" sz=""
  adb shell pkill -INT screenrecord >/dev/null 2>&1 || true
  adb shell 'kill -INT $(pidof screenrecord) 2>/dev/null' >/dev/null 2>&1 || true
  sleep 2
  adb shell pkill -INT screenrecord >/dev/null 2>&1 || true
  if adb pull "$dev" "$local_path" >/dev/null 2>&1 && [ -s "$local_path" ]; then
    sz=$(stat -c%s "$local_path" 2>/dev/null || echo "?")
    step "flow$f: screen recording pulled to $local_path ($sz bytes)"
    echo "NOTE recording saved: $local_path ($sz bytes)" >> "$OUT/flow${f}_actions.txt"
  else
    step "flow$f: WARN could not pull the screen recording $dev -> $local_path"
    echo "NOTE recording pull FAILED: $dev -> $local_path" >> "$OUT/flow${f}_actions.txt"
  fi
}

# --------------------------------------------------------------------------- #
# the shared observation after the 'Attached video' tile is tapped
# --------------------------------------------------------------------------- #
screencap_schedule() { # $1 = flow letter, $2 = T0 epoch
  local f="$1" t0="$2" entry tag offset before after png_name
  # +0.2 s, +0.5 s, +1.0 s, +2.0 s, +3.0 s, +5.0 s  ->  t02 t05 t10 t20 t30 t50
  for entry in "02 0.2" "05 0.5" "10 1.0" "20 2.0" "30 3.0" "50 5.0"; do
    tag="${entry%% *}"
    offset="${entry##* }"
    sleep_until "$t0" "$offset"
    before=$(date +%s.%N)
    png_name="flow${f}_t${tag}.png"
    if screencap "$OUT/$png_name"; then
      after=$(date +%s.%N)
      echo "NOTE screenshot $png_name requested at +$(elapsed "$t0" "$before") s after the tap; capture took $(elapsed "$before" "$after") s" >> "$OUT/flow${f}_actions.txt"
    else
      echo "NOTE screenshot $png_name FAILED at +$(elapsed "$t0" "$before") s after the tap" >> "$OUT/flow${f}_actions.txt"
      step "flow$f: WARN screenshot $png_name failed"
    fi
  done
}

tap_preview_and_observe() { # $1 = flow letter (attached_found must already be yes in meta)
  local f="$1"
  local actions="$OUT/flow${f}_actions.txt" meta="$OUT/flow${f}_meta.txt"
  local line="" x y pkg bounds text desc xml i found=no
  local pid_before pid_after tap_start t0 ui5 dumped crash_n

  # re-dump and pick the 'Attached video' node (if there are several, the lowest on screen)
  for i in 1 2 3; do
    xml="$OUT/flow${f}_before_tap_${i}.xml"
    if dump_ui "$xml"; then
      if line=$(python3 "$HELPER" pick "$xml" --package "$APP_ID" --desc "Attached video" --order largest-y --record "$actions" --note "video attachment tile: open the preview" --quiet 2>/dev/null); then
        found=yes
        break
      fi
    fi
    sleep 0.5
  done
  if [ "$found" != yes ]; then
    meta_fail "$f" attached_video_not_found "no tappable 'Attached video' node was found right before the tap"
    write_meta "$f" attached_found no
    write_meta "$f" pid_before "$(app_pid)"
    write_meta "$f" pid_after "$(app_pid)"
    capture_evidence "$f"
    return 1
  fi
  IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"

  pid_before=$(app_pid)
  write_meta "$f" attached_found yes
  write_meta "$f" pid_before "$pid_before"
  echo "NOTE pid before the tap: ${pid_before:-none}" >> "$actions"
  echo "NOTE tapping the 'Attached video' tile at ($x,$y) bounds=$bounds package=$pkg" >> "$actions"

  # screen recording starts right before the thumbnail tap
  start_recording "/sdcard/rec_flow${f}.mp4" "$f"

  # T0 is taken when the `input tap` command returns; on the emulator the tap lands
  # a few tens of ms before that (the injection is the last thing `input` does).
  tap_start=$(date +%s.%N)
  adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
  t0=$(date +%s.%N)
  write_meta "$f" tap_epoch "$t0"
  echo "NOTE tap injected; T0=$t0 (the 'input tap' command took $(elapsed "$tap_start" "$t0") s; T0 is when it returned)" >> "$actions"
  step "flow$f: tapped 'Attached video' at ($x,$y) -- observing +0.2/+0.5/+1.0/+2.0/+3.0/+5.0 s"

  screencap_schedule "$f" "$t0"

  # UI dump at about +5 s (right after the t50 screenshot)
  ui5="$OUT/flow${f}_ui_after5s.xml"
  dumped=no
  for i in 1 2 3; do
    if dump_ui "$ui5"; then dumped=yes; break; fi
    sleep 0.3
  done
  echo "NOTE UI dump for +5 s: flow${f}_ui_after5s.xml ok=$dumped at +$(elapsed "$t0" "$(date +%s.%N)") s after the tap" >> "$actions"
  if [ "$dumped" != yes ]; then
    meta_fail "$f" no_ui_dump_at_5s "uiautomator dump failed at +5 s"
  fi

  stop_recording "/sdcard/rec_flow${f}.mp4" "$OUT/flow${f}_rec.mp4" "$f"

  # ROUND 14 step 2 (added after run 52161812411): after the +5 s observation tap the preview's Close (X)
  # and prove that the one other allowed close works and is LOGGED as X (X_CLICK / CLOSE_REQUEST reason=X /
  # CLOSE_DONE reason=X) and that the diag box then says state: CLOSED / closed: X.
  if line=$(python3 "$HELPER" pick "$ui5" --package "$APP_ID" --desc "Close" --quiet 2>/dev/null); then
    IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"
    adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
    echo "NOTE tapped the preview's Close (X) at ($x,$y) bounds=$bounds after the +5 s observation; waiting 1.2 s" >> "$actions"
    sleep 1.2
    if screencap "$OUT/flow${f}_t_xclose.png"; then echo "NOTE saved flow${f}_t_xclose.png after the X close" >> "$actions"; fi
    if dump_ui "$OUT/flow${f}_ui_after_xclose.xml"; then echo "NOTE saved flow${f}_ui_after_xclose.xml after the X close" >> "$actions"; fi
    write_meta "$f" xclose_tapped yes
  else
    echo "NOTE no Close (X) node in the +5 s dump; the X was not tapped" >> "$actions"
    write_meta "$f" xclose_tapped no
  fi

  pid_after=$(app_pid)
  write_meta "$f" pid_after "$pid_after"
  echo "NOTE pid after the +5 s observation and the X close: ${pid_after:-none}" >> "$actions"

  capture_evidence "$f"
  crash_n=$(grep -c . "$OUT/flow${f}_logcat_crash.txt" 2>/dev/null || true)
  echo "NOTE crash logcat lines: ${crash_n:-0}; pid before=${pid_before:-none} after=${pid_after:-none}" >> "$actions"
  step "flow$f: observation done (pid before=${pid_before:-none} after=${pid_after:-none}, crash logcat lines=${crash_n:-0})"
  return 0
}

# --------------------------------------------------------------------------- #
# FLOW A -- content:// URI from the system photo picker (plain launch)
# --------------------------------------------------------------------------- #
run_flow_a() {
  local actions="$OUT/flowA_actions.txt" meta="$OUT/flowA_meta.txt"
  : > "$actions"
  : > "$meta"
  local i xml line="" x y pkg bounds text desc fg fg2
  local add_ok=no photos_ok=no picked=no picked_kind="" confirmed=no attached=no

  step "FLOW A: content:// URI from the system photo picker (plain launch)"
  adb logcat -c >/dev/null 2>&1 || true
  step "flowA: am force-stop $APP_ID"
  adb shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
  sleep 1
  step "flowA: launch the app: am start -W -n $MAIN_ACTIVITY"
  adb shell am start -W -n "$MAIN_ACTIVITY" 2>&1 | tr -d '\r' | tee "$OUT/flowA_am_start.txt" || true
  sleep 3
  if screencap "$OUT/flowA_00_launch.png"; then step "flowA: saved flowA_00_launch.png"; else step "flowA: WARN flowA_00_launch.png failed"; fi
  echo "NOTE launched plain (no diagnostic extra); waited 3 s after am start" >> "$actions"

  # ---- 1) the composer '+' button: content-desc Add in the app package
  step "flowA: waiting up to 15 s for the composer '+' (content-desc Add, package $APP_ID)"
  for i in $(seq 1 15); do
    xml="$OUT/flowA_wait_add_$(printf '%02d' "$i").xml"
    if dump_ui "$xml"; then
      if line=$(python3 "$HELPER" pick "$xml" --package "$APP_ID" --desc "Add" --record "$actions" --note "composer '+' button" --quiet 2>/dev/null); then
        add_ok=yes
        break
      fi
    fi
    sleep 1
  done
  if [ "$add_ok" != yes ]; then
    write_meta A attached_found no
    write_meta A pid_before "$(app_pid)"
    write_meta A pid_after "$(app_pid)"
    meta_fail A add_not_found "the composer '+' (content-desc Add) was not found within 15 s of launch"
    capture_evidence A
    return 0
  fi
  IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"
  step "flowA: tap Add at ($x,$y) [bounds=$bounds package=$pkg]"
  adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
  sleep 1.5

  # ---- 2) 'Photos' tile in the Add-to-chat sheet
  step "flowA: waiting up to ~6 s for the Add-to-chat sheet tile 'Photos'"
  for i in $(seq 1 8); do
    xml="$OUT/flowA_sheet_$(printf '%02d' "$i").xml"
    if dump_ui "$xml"; then
      if line=$(python3 "$HELPER" pick "$xml" --package "$APP_ID" --text "Photos" --record "$actions" --note "Add-to-chat sheet: 'Photos' tile" --quiet 2>/dev/null); then
        photos_ok=yes
        break
      fi
    fi
    sleep 0.7
  done
  if [ "$photos_ok" != yes ]; then
    write_meta A attached_found no
    write_meta A pid_before "$(app_pid)"
    write_meta A pid_after "$(app_pid)"
    meta_fail A photos_not_found "the 'Photos' tile did not appear in the Add-to-chat sheet"
    capture_evidence A
    return 0
  fi
  IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"
  step "flowA: tap 'Photos' at ($x,$y) [bounds=$bounds package=$pkg]"
  adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
  sleep 2.5

  # ---- 3) the system photo picker: 20 s loop, prefer the diag10 item,
  #         fall back to the first grid item after 5 tries
  step "flowA: waiting up to 20 s for the photo picker; looking for a node whose text or content-desc contains 'diag10'"
  for i in $(seq 1 20); do
    xml="$OUT/flowA_picker_$(printf '%02d' "$i").xml"
    if dump_ui "$xml"; then
      fg=$(fg_package)
      if [ -z "$fg" ]; then
        echo "NOTE picker try $i: foreground package unknown" >> "$actions"
      elif [ "$fg" = "$APP_ID" ]; then
        echo "NOTE picker try $i: foreground is still $APP_ID (the picker is not in front yet)" >> "$actions"
      else
        if line=$(python3 "$HELPER" pick "$xml" --package "$fg" --label-contains "diag10" --record "$actions" --note "photo picker: 'diag10' item (foreground=$fg)" --quiet 2>/dev/null); then
          picked=yes
          picked_kind="diag10"
          break
        fi
        if [ "$i" -ge 5 ]; then
          if line=$(python3 "$HELPER" pick "$xml" --package "$fg" --clickable --size-range 150 600 --min-top-frac 0.05 --order smallest-xy --record "$actions" --note "photo picker: first grid item fallback, clickable (foreground=$fg)" --quiet 2>/dev/null); then
            picked=yes
            picked_kind="grid-item"
            break
          fi
          if line=$(python3 "$HELPER" pick "$xml" --package "$fg" --size-range 150 600 --min-top-frac 0.05 --order smallest-xy --record "$actions" --note "photo picker: first grid item fallback, non-clickable (foreground=$fg)" --quiet 2>/dev/null); then
            picked=yes
            picked_kind="grid-item-any"
            break
          fi
        fi
        echo "NOTE picker try $i: foreground=$fg, no matching item yet" >> "$actions"
      fi
    else
      echo "NOTE picker try $i: ui dump failed" >> "$actions"
    fi
    sleep 1
  done
  if [ "$picked" != yes ]; then
    write_meta A attached_found no
    write_meta A pid_before "$(app_pid)"
    write_meta A pid_after "$(app_pid)"
    meta_fail A picker_item_not_found "no picker item / grid item could be found within 20 s (foreground=$fg)"
    capture_evidence A
    return 0
  fi
  IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"
  step "flowA: tap picker item ($picked_kind) at ($x,$y) [package=$pkg bounds=$bounds text='$text' desc='$desc']"
  adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
  sleep 0.8

  # ---- 4) if the picker is still in front, tap its confirm button
  fg=$(fg_package)
  if [ "$fg" != "$APP_ID" ]; then
    step "flowA: foreground is '$fg' after the item tap; looking for an Add/Select/Done/Open/Insert/Choose confirm button"
    for i in $(seq 1 6); do
      fg2=$(fg_package)
      if [ "$fg2" = "$APP_ID" ]; then
        confirmed=already
        break
      fi
      [ -z "$fg2" ] && fg2="${fg:-$APP_ID}"
      xml="$OUT/flowA_confirm_$(printf '%02d' "$i").xml"
      if dump_ui "$xml"; then
        if line=$(python3 "$HELPER" pick "$xml" --package "$fg2" --label-in "Add,Select,Done,Open,Insert,Choose" --prefer-clickable --record "$actions" --note "picker confirm button (foreground=$fg2)" --quiet 2>/dev/null); then
          confirmed=yes
          break
        fi
        # relaxed: a counting button may say "Add (1)" / "Select (2)" instead of the bare label
        if line=$(python3 "$HELPER" pick "$xml" --package "$fg2" --label-regex '^(Add|Select|Done|Open|Insert|Choose)( \([0-9]+\))?$' --prefer-clickable --record "$actions" --note "picker confirm button, relaxed label (foreground=$fg2)" --quiet 2>/dev/null); then
          confirmed=yes
          break
        fi
      fi
      sleep 0.7
    done
    if [ "$confirmed" = yes ]; then
      IFS=$'\x1f' read -r x y pkg bounds text desc <<< "$line"
      step "flowA: tap confirm at ($x,$y) [package=$pkg text='$text' desc='$desc']"
      adb shell input tap "$x" "$y" >/dev/null 2>&1 || true
      sleep 0.8
    elif [ "$confirmed" = already ]; then
      echo "NOTE flowA: the app is already in front again; no confirm tap was needed" >> "$actions"
    else
      echo "NOTE flowA: no confirm button found; continuing to wait for the attached tile" >> "$actions"
    fi
  else
    echo "NOTE flowA: the app is in front right after the item tap; no confirm tap needed" >> "$actions"
  fi

  # ---- 5) wait for the composer's 'Attached video' node
  step "flowA: waiting up to 15 s for the composer node content-desc 'Attached video'"
  for i in $(seq 1 21); do
    xml="$OUT/flowA_attach_$(printf '%02d' "$i").xml"
    if dump_ui "$xml"; then
      if python3 "$HELPER" pick "$xml" --package "$APP_ID" --desc "Attached video" --quiet >/dev/null 2>&1; then
        attached=yes
        break
      fi
    fi
    sleep 0.7
  done
  if [ "$attached" != yes ]; then
    write_meta A attached_found no
    write_meta A pid_before "$(app_pid)"
    write_meta A pid_after "$(app_pid)"
    meta_fail A attached_video_not_found "no 'Attached video' node appeared in the composer within 15 s after the picker"
    capture_evidence A
    return 0
  fi
  echo "NOTE 'Attached video' node found (wait step $i of 21, ~$((i - 1)) s)" >> "$actions"
  write_meta A attached_found yes
  if screencap "$OUT/flowA_01_attached.png"; then step "flowA: 'Attached video' found; saved flowA_01_attached.png"; else step "flowA: WARN flowA_01_attached.png failed"; fi

  # ---- 6) start recording, tap the tile, observe at +0.2 .. +5 s
  tap_preview_and_observe A || true
  return 0
}

# --------------------------------------------------------------------------- #
# FLOW B -- recorded clip: app started with --es gratis_diag recorded
# --------------------------------------------------------------------------- #
run_flow_b() {
  local actions="$OUT/flowB_actions.txt" meta="$OUT/flowB_meta.txt"
  : > "$actions"
  : > "$meta"
  local i xml attached=no

  step "FLOW B: recorded clip via the diagnostic launch extra (--es gratis_diag recorded)"
  adb logcat -c >/dev/null 2>&1 || true
  step "flowB: am force-stop $APP_ID"
  adb shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
  sleep 1
  step "flowB: launch the app: am start -W -n $MAIN_ACTIVITY --es gratis_diag recorded"
  adb shell am start -W -n "$MAIN_ACTIVITY" --es gratis_diag recorded 2>&1 | tr -d '\r' | tee "$OUT/flowB_am_start.txt" || true
  sleep 2
  if screencap "$OUT/flowB_00_launch.png"; then step "flowB: saved flowB_00_launch.png"; else step "flowB: WARN flowB_00_launch.png failed"; fi
  echo "NOTE launched with '--es gratis_diag recorded'; waited 2 s after am start" >> "$actions"

  step "flowB: waiting up to 15 s for the composer node content-desc 'Attached video'"
  for i in $(seq 1 21); do
    xml="$OUT/flowB_attach_$(printf '%02d' "$i").xml"
    if dump_ui "$xml"; then
      if python3 "$HELPER" pick "$xml" --package "$APP_ID" --desc "Attached video" --quiet >/dev/null 2>&1; then
        attached=yes
        break
      fi
    fi
    sleep 0.7
  done
  if [ "$attached" != yes ]; then
    write_meta B attached_found no
    write_meta B pid_before "$(app_pid)"
    write_meta B pid_after "$(app_pid)"
    meta_fail B attached_video_not_found "the recorded-clip launch extra did not produce an 'Attached video' node within 15 s"
    capture_evidence B
    return 0
  fi
  echo "NOTE 'Attached video' node found (wait step $i of 21, ~$((i - 1)) s)" >> "$actions"
  write_meta B attached_found yes

  # start recording, tap the tile (lowest 'Attached video' node), observe at +0.2 .. +5 s
  tap_preview_and_observe B || true
  return 0
}

# --------------------------------------------------------------------------- #
# main
# --------------------------------------------------------------------------- #
main() {
  mkdir -p "$OUT"
  : > "$OUT/env.txt"
  step "emulator-proof driver start: cwd=$(pwd) out=$OUT helper=$HELPER"
  step "APK=$APK ($( [ -f "$APK" ] && stat -c%s "$APK" || echo MISSING ) bytes)"
  step "host: $(uname -srm | tr '\n' ' '); python3=$(python3 --version 2>&1 | head -1); adb=$(command -v adb || echo MISSING)"
  command -v adb >/dev/null 2>&1 || early_fail adb_missing "adb is not on PATH"
  [ -f "$HELPER" ] || { echo "DIAG-STEP: FAIL: helper $HELPER missing"; exit 1; }

  # ---- 1) device ready, unlock, adb root, animations ON
  step "waiting for the emulator to be connected to adb"
  adb wait-for-device || early_fail adb_unavailable "adb wait-for-device failed"
  local boot=no i model sdk abi
  for i in $(seq 1 60); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then boot=yes; break; fi
    sleep 1
  done
  model=$(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r' || true)
  sdk=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r' || true)
  abi=$(adb shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r' || true)
  step "emulator: model=${model:-?} sdk=${sdk:-?} abi=${abi:-?} boot_completed=$boot"
  echo "boot_completed=$boot" >> "$OUT/env.txt"

  step "unlocking the screen: KEYCODE_WAKEUP, wm dismiss-keyguard"
  adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  sleep 1

  step "trying 'adb root' (google_apis images allow it; continuing either way)"
  local root_ok=no uid root_out
  root_out=$(adb root 2>&1); echo "$root_out" | tr -d '\r' | sed 's/^/DIAG-INFO: adb root: /'
  sleep 2
  adb wait-for-device >/dev/null 2>&1 || true
  uid=$(adb shell id -u 2>/dev/null | tr -d '\r' || true)
  if [ "$uid" = "0" ]; then root_ok=yes; fi
  echo "adb_root=$root_ok" >> "$OUT/env.txt"
  step "adb root: uid=${uid:-unknown} -> root=$root_ok"

  step "keeping animations ON (window_animation_scale / transition_animation_scale / animator_duration_scale = 1)"
  local k
  for k in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb shell settings put global "$k" 1 >/dev/null 2>&1 || true
    echo "DIAG-INFO: global $k=$(adb shell settings get global "$k" 2>/dev/null | tr -d '\r')"
  done
  adb shell input keyevent 82 >/dev/null 2>&1 || true
  adb shell svc power stayon true >/dev/null 2>&1 || true

  local kg
  kg=$(adb shell dumpsys window 2>/dev/null | tr -d '\r' \
    | grep -E "mDreamingLockscreen|isStatusBarKeyguard|mShowingLockscreen" | head -3 || true)
  info "keyguard state: ${kg:-<no keyguard lines>}"
  if echo "$kg" | grep -q "true"; then
    step "keyguard still showing; swiping up and dismissing again"
    adb shell input swipe 540 2100 540 500 250 >/dev/null 2>&1 || true
    sleep 1
    adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
    adb shell input keyevent 82 >/dev/null 2>&1 || true
  fi

  # ---- 2) install the RELEASE APK (fail loudly)
  step "installing the RELEASE APK: adb install -r $APK"
  [ -f "$APK" ] || early_fail apk_missing "the release APK was not built at $APK"
  local install_out install_rc
  install_out=$(adb install -r "$APK" 2>&1); install_rc=$?
  echo "$install_out" | tr -d '\r' | sed 's/^/DIAG-INFO: install: /'
  if [ "$install_rc" -ne 0 ] || ! echo "$install_out" | grep -q "Success"; then
    early_fail install_failed "adb install -r failed (rc=$install_rc)"
  fi
  step "installed OK"
  echo "installed=yes" >> "$OUT/env.txt"
  info "package: $(adb shell dumpsys package "$APP_ID" 2>/dev/null | grep -m1 "versionName" | tr -d '\r' | tr -s ' ' || true)"

  # ---- 3) push the test video + MediaStore index
  step "pushing the test video to $DEVICE_MOVIE"
  [ -f "$TEST_VIDEO" ] || early_fail diag10_missing "the workflow did not generate $TEST_VIDEO"
  local push_out
  push_out=$(adb push "$TEST_VIDEO" "$DEVICE_MOVIE" 2>&1); echo "$push_out" | tr -d '\r' | sed 's/^/DIAG-INFO: push diag10: /'

  step "indexing the video in MediaStore: content call scan_volume external_primary, then verifying the query"
  local scan_out indexed=no qout="" local_sz remote_sz local_rc=0
  scan_out=$(adb shell content call --uri content://media --method scan_volume --arg external_primary 2>&1 | tr -d '\r' || true)
  info "scan_volume -> ${scan_out:-<no output>}"
  for i in $(seq 1 15); do
    qout=$(adb shell "content query --uri content://media/external/video/media --projection _id:_display_name" 2>/dev/null | tr -d '\r' || true)
    if echo "$qout" | grep -q diag10; then indexed=yes; break; fi
    if [ "$i" -eq 3 ]; then
      info "diag10 not in MediaStore yet; trying content call scan_file"
      adb shell content call --uri content://media --method scan_file --arg "$DEVICE_MOVIE" 2>&1 | tr -d '\r' | sed 's/^/DIAG-INFO: scan_file: /' || true
    fi
    if [ "$i" -eq 6 ]; then
      info "diag10 not in MediaStore yet; trying the MEDIA_SCANNER_SCAN_FILE broadcast"
      adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$DEVICE_MOVIE" 2>&1 | tr -d '\r' | sed 's/^/DIAG-INFO: broadcast: /' || true
    fi
    sleep 1
  done
  if [ "$indexed" = yes ]; then
    step "MediaStore indexed diag10.mp4 (verified after ~${i} s)"
    info "query row: $(echo "$qout" | grep diag10 | head -1)"
  else
    step "WARN: diag10.mp4 was NOT found in MediaStore after 15 s (the picker may not list it)"
    info "last MediaStore query output: ${qout:-<empty>}"
  fi
  echo "mediastore_indexed=$indexed" >> "$OUT/env.txt"

  # ---- 4) push diag_input.mp4 into the app's external files dir (flow B input)
  step "pushing diag_input.mp4 into the app's external files dir: $DEVICE_INPUT"
  local_sz=$(stat -c%s "$TEST_VIDEO" 2>/dev/null || echo 0)
  adb shell mkdir -p "/sdcard/Android/data/$APP_ID/files" >/dev/null 2>&1 || true
  push_out=$(adb push "$TEST_VIDEO" "$DEVICE_INPUT" 2>&1); local_rc=$?
  if [ "$local_rc" -ne 0 ]; then
    info "first push to Android/data failed (rc=$local_rc): $push_out"
    step "retrying the diag_input.mp4 push after adb root"
    adb root >/dev/null 2>&1 || true
    sleep 2
    adb wait-for-device >/dev/null 2>&1 || true
    adb shell mkdir -p "/sdcard/Android/data/$APP_ID/files" >/dev/null 2>&1 || true
    push_out=$(adb push "$TEST_VIDEO" "$DEVICE_INPUT" 2>&1); local_rc=$?
    info "second push rc=$local_rc: $push_out"
  fi
  remote_sz=$(adb shell stat -c %s "$DEVICE_INPUT" 2>/dev/null | tr -d '\r' || true)
  local input_ok=no
  if [ "$remote_sz" = "$local_sz" ] && [ -n "$remote_sz" ]; then input_ok=yes; fi
  step "diag_input.mp4 push: remote_size=${remote_sz:-missing} local_size=$local_sz ok=$input_ok"
  info "ls files dir: $(adb shell ls -l "/sdcard/Android/data/$APP_ID/files/" 2>/dev/null | tr -d '\r' | tr '\n' ' ' || true)"
  echo "diag_input_pushed=$input_ok" >> "$OUT/env.txt"
  if [ "$input_ok" != yes ]; then
    step "WARN: flow B's diag_input.mp4 is NOT in place; flow B will likely fail to attach a video"
  fi

  # ---- 5) the two flows, one emulator session, force-stop between them
  run_flow_a
  run_flow_b

  # ---- 6) summary.txt (also exits non-zero when a basic UI step failed)
  step "writing $OUT/summary.txt and printing it to the job log"
  write_summary_file
  local sum_rc=$?
  step "summary helper exit=$sum_rc (0 = both flows reached the +5 s observation; 2 = a basic UI step failed)"
  if [ "$sum_rc" -eq 0 ]; then
    step "emulator-proof driver finished: OK"
  else
    step "emulator-proof driver finished: FAILED (exit $sum_rc)"
  fi
  exit "$sum_rc"
}

main
