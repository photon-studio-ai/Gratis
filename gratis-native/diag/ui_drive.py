#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ui_drive.py -- stdlib-only helper for the Gratis `emulator-proof` CI job.

Used by gratis-native/diag/emulator-diag.sh. It has two jobs:

  1. read the XML that `adb shell uiautomator dump` writes and tell the bash
     driver which node to tap (subcommands: validate, pick, texts);
  2. turn the recorded flow files in gratis-native/diag-out/ into
     summary.txt with the two FLOW_A_RESULT / FLOW_B_RESULT lines
     (subcommand: summary).

The selftest subcommand checks all of it against small fake UI XML files.

Subcommands
-----------
  validate XML
      Exit 0 when XML parses and has a <hierarchy> with <node>s.
  pick XML [filters] [--order doc|largest-y|smallest-y|smallest-xy]
      Pick ONE tappable node and print one line of fields separated by the
      ASCII unit separator (0x1f):
          x US y US package US bounds US text US desc
      so bash can do:  IFS=$'\\x1f' read -r x y pkg bounds text desc
      (a non-whitespace separator keeps empty fields from collapsing).
      --record FILE --note LABEL appends a readable TAP line to FILE.
  texts XML [--package PKG]
      Print every non-empty text / content-desc line (TEXT<TAB>.. / DESC<TAB>..).
  summary --out-dir DIR [--commit SHA] [--apk PATH] [--device TEXT]
          [--env-file FILE]
      Build DIR/summary.txt, print it, and exit 0 when both flows reached the
      +5 s observation, or 2 when a basic UI step failed.
  selftest [--work-dir DIR]
      Write fake uiautomator XMLs, exercise pick/texts/summary, exit 0 on pass.
"""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import sys
import tempfile
import xml.etree.ElementTree as ET
from xml.sax.saxutils import escape as _xml_escape

APP_PACKAGE = "com.gratis.app.native"
US = "\x1f"  # unit separator between fields on pick's stdout

BOUNDS_RE = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")
TIME_RE = re.compile(r"\d{1,2}:\d{2}(?::\d{2})?\s*/\s*\d{1,2}:\d{2}(?::\d{2})?")
DIAG_RE = re.compile(r"^(DIAG\b|state:|closed:|uri:|build:)")
STATE_OPEN_RE = re.compile(r"state:\s*OPEN\b")
STATE_CLOSED_RE = re.compile(r"state:\s*CLOSED\b")


# --------------------------------------------------------------------------- #
# uiautomator XML reading
# --------------------------------------------------------------------------- #
def parse_rect(bounds):
    """'[x1,y1][x2,y2]' -> (x1, y1, x2, y2) or None."""
    m = BOUNDS_RE.search(bounds or "")
    if not m:
        return None
    return tuple(int(v) for v in m.groups())


def load_ui(path):
    """Parse a uiautomator dump. Returns (nodes, screen_w, screen_h).

    Every node is a dict: package, text, desc, bounds, rect, clickable,
    enabled, cls. Raises ValueError when the file is not a uiautomator dump.
    """
    tree = ET.parse(path)
    root = tree.getroot()
    if root.tag != "hierarchy":
        raise ValueError("%s: root tag is <%s>, expected <hierarchy>" % (path, root.tag))
    nodes = []
    max_x = max_y = 0
    any_rect = False
    for el in root.iter("node"):
        rect = parse_rect(el.get("bounds") or "")
        node = {
            "package": el.get("package") or "",
            "text": el.get("text") or "",
            "desc": el.get("content-desc") or "",
            "bounds": el.get("bounds") or "",
            "rect": rect,
            "clickable": (el.get("clickable") or "").strip().lower() == "true",
            "enabled": (el.get("enabled") or "true").strip().lower() == "true",
            "cls": el.get("class") or "",
        }
        nodes.append(node)
        if rect:
            any_rect = True
            max_x = max(max_x, rect[2], rect[0])
            max_y = max(max_y, rect[3], rect[1])
    if not nodes:
        raise ValueError("%s: no <node> elements found" % path)
    # The window size: <hierarchy bounds="..."> when present, else the extent
    # of all nodes (the window root node usually spans the whole screen).
    hrect = parse_rect(root.get("bounds") or "")
    if hrect and hrect[2] > 0 and hrect[3] > 0:
        sw, sh = hrect[2], hrect[3]
    else:
        sw, sh = (max_x if any_rect else 0), (max_y if any_rect else 0)
    return nodes, (sw or 1080), (sh or 2400)


def center_of(node):
    """Centre (x, y) of a node's bounds, or None when the rect is empty."""
    r = node["rect"]
    if not r:
        return None
    x1, y1, x2, y2 = r
    if x2 <= x1 or y2 <= y1:
        return None
    return (x1 + x2) // 2, (y1 + y2) // 2


def node_matches(node, sw, sh, a):
    """Apply the pick filters (argparse namespace) to one node."""
    if getattr(a, "package", None) and node["package"] != a.package:
        return False
    for p in getattr(a, "exclude_package", None) or []:
        if node["package"] == p:
            return False
    if getattr(a, "text", None) is not None and node["text"] != a.text:
        return False
    if getattr(a, "desc", None) is not None and node["desc"] != a.desc:
        return False
    if getattr(a, "text_contains", None) and a.text_contains not in node["text"]:
        return False
    if getattr(a, "desc_contains", None) and a.desc_contains not in node["desc"]:
        return False
    if getattr(a, "label_contains", None):
        if a.label_contains not in node["text"] and a.label_contains not in node["desc"]:
            return False
    if getattr(a, "label_in", None):
        labels = set(parse_csv(a.label_in))
        if node["text"] not in labels and node["desc"] not in labels:
            return False
    if getattr(a, "label_regex", None):
        if not (re.search(a.label_regex, node["text"]) or re.search(a.label_regex, node["desc"])):
            return False
    if getattr(a, "clickable", False) and not node["clickable"]:
        return False
    r = node["rect"]
    if getattr(a, "size_range", None):
        if not r:
            return False
        lo, hi = a.size_range
        w, h = r[2] - r[0], r[3] - r[1]
        if not (lo <= w <= hi and lo <= h <= hi):
            return False
    if getattr(a, "min_top_frac", None) is not None:
        if not r or r[1] < a.min_top_frac * sh:
            return False
    if getattr(a, "max_bottom_frac", None) is not None:
        if not r or r[3] > a.max_bottom_frac * sh:
            return False
    return True


def select_nodes(nodes, sw, sh, args):
    """All tappable nodes that match the filters, in the requested order."""
    out = []
    for n in nodes:
        if not node_matches(n, sw, sh, args):
            continue
        if center_of(n) is None:
            continue  # zero-area rects cannot be tapped
        out.append(n)
    if not out:
        return []
    if getattr(args, "prefer_clickable", False):
        out = [n for n in out if n["clickable"]] + [n for n in out if not n["clickable"]]
    order = getattr(args, "order", "doc") or "doc"
    if order == "largest-y":
        out.sort(key=lambda n: (center_of(n)[1], center_of(n)[0]))
    elif order == "smallest-y":
        out.sort(key=lambda n: (center_of(n)[1], center_of(n)[0]))
    elif order == "smallest-xy":
        out.sort(key=lambda n: (n["rect"][1], n["rect"][0], n["rect"][3], n["rect"][2]))
    return out


def parse_csv(value):
    return [p.strip() for p in (value or "").split(",") if p.strip()]


def clean_field(value):
    """One-line-safe stdout field: no newlines, tabs or unit separators."""
    return (
        (value or "")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
        .replace(US, " ")
    )


def clean_display(value):
    """Readable single-line label for the actions log."""
    return " ".join((value or "").split()).replace('"', "'")


def iter_labels(nodes, package=None):
    """Yield (kind, line) for every non-empty text / content-desc line."""
    for n in nodes:
        if package is not None and n["package"] != package:
            continue
        for kind, val in (("text", n["text"]), ("desc", n["desc"])):
            if not val.strip():
                continue
            for line in val.splitlines():
                line = line.strip()
                if line:
                    yield kind, line


# --------------------------------------------------------------------------- #
# subcommand: validate
# --------------------------------------------------------------------------- #
def cmd_validate(args):
    try:
        nodes, sw, sh = load_ui(args.xml)
    except Exception as exc:  # noqa: BLE001 - any parse failure means "bad dump"
        print("invalid: %s" % exc, file=sys.stderr)
        return 1
    print("ok nodes=%d screen=%dx%d" % (len(nodes), sw, sh))
    return 0


# --------------------------------------------------------------------------- #
# subcommand: pick
# --------------------------------------------------------------------------- #
def add_pick_filters(p):
    p.add_argument("xml", help="path to a uiautomator dump XML")
    p.add_argument("--package", help="exact package name the node must belong to")
    p.add_argument("--exclude-package", action="append", default=[], metavar="PKG",
                   help="package to ignore (repeatable)")
    p.add_argument("--text", help="exact text")
    p.add_argument("--desc", help="exact content-desc")
    p.add_argument("--text-contains", help="substring the text must contain")
    p.add_argument("--desc-contains", help="substring the content-desc must contain")
    p.add_argument("--label-contains", help="substring of text OR content-desc")
    p.add_argument("--label-in", metavar="CSV",
                   help="CSV of exact labels; matches text OR content-desc")
    p.add_argument("--label-regex", metavar="RE",
                   help="regex that text OR content-desc must match (re.search)")
    p.add_argument("--clickable", action="store_true",
                   help="only nodes with clickable=true")
    p.add_argument("--prefer-clickable", action="store_true",
                   help="among matches, prefer clickable=true nodes")
    p.add_argument("--size-range", nargs=2, type=int, metavar=("MIN", "MAX"),
                   help="bounds width AND height must both be within MIN..MAX px")
    p.add_argument("--min-top-frac", type=float, metavar="FRAC",
                   help="node top must be >= FRAC * screen height (excludes the top toolbar)")
    p.add_argument("--max-bottom-frac", type=float, metavar="FRAC",
                   help="node bottom must be <= FRAC * screen height")
    p.add_argument("--order", choices=["doc", "largest-y", "smallest-y", "smallest-xy"],
                   default="doc",
                   help="which match wins: first in the dump, lowest/highest on screen, "
                        "or top-left-most (default: doc)")
    p.add_argument("--record", metavar="FILE",
                   help="append a readable TAP line about the picked node to FILE")
    p.add_argument("--note", metavar="LABEL", help="label for the recorded TAP line")
    p.add_argument("--quiet", action="store_true",
                   help="do not print the human-readable line to stderr")


def cmd_pick(args):
    try:
        nodes, sw, sh = load_ui(args.xml)
    except Exception as exc:  # noqa: BLE001
        print("pick: cannot read %s: %s" % (args.xml, exc), file=sys.stderr)
        return 1
    matches = select_nodes(nodes, sw, sh, args)
    if not matches:
        return 1
    node = matches[-1] if args.order == "largest-y" else matches[0]
    cx, cy = center_of(node)
    fields = [
        str(cx), str(cy), node["package"], node["bounds"],
        clean_field(node["text"]), clean_field(node["desc"]),
    ]
    print(US.join(fields))
    if not args.quiet:
        print(
            "pick: package=%s text='%s' desc='%s' bounds=%s center=%d,%d%s"
            % (
                node["package"], clean_display(node["text"]), clean_display(node["desc"]),
                node["bounds"], cx, cy,
                (" [%s]" % args.note) if args.note else "",
            ),
            file=sys.stderr,
        )
    if args.record:
        line = (
            'TAP %s: package=%s text="%s" desc="%s" bounds=%s center=%d,%d'
            % (
                clean_display(args.note) if args.note else "(auto)",
                node["package"], clean_display(node["text"]), clean_display(node["desc"]),
                node["bounds"], cx, cy,
            )
        )
        with open(args.record, "a", encoding="utf-8") as fh:
            fh.write(line + "\n")
    return 0


# --------------------------------------------------------------------------- #
# subcommand: texts
# --------------------------------------------------------------------------- #
def cmd_texts(args):
    try:
        nodes, _sw, _sh = load_ui(args.xml)
    except Exception as exc:  # noqa: BLE001
        print("texts: cannot read %s: %s" % (args.xml, exc), file=sys.stderr)
        return 1
    for kind, line in iter_labels(nodes, args.package):
        print("%s\t%s" % (kind.upper(), line))
    return 0


# --------------------------------------------------------------------------- #
# summary: read the recorded flow files and write summary.txt
# --------------------------------------------------------------------------- #
def read_text(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as fh:
            return fh.read()
    except OSError:
        return None


def read_meta(path):
    meta = {}
    txt = read_text(path) if path else None
    if txt:
        for line in txt.splitlines():
            if "=" in line:
                k, v = line.split("=", 1)
                meta[k.strip()] = v.strip()
    return meta


def read_actions(path):
    txt = read_text(path) or ""
    return [ln.strip() for ln in txt.splitlines() if ln.strip()]


def analyze_ui5(path):
    """Read a +5 s UI dump and pull out the preview / debug-box evidence."""
    info = {
        "ok": False, "error": None, "node_count": 0,
        "app_lines": [], "diag_lines": [], "preview_nodes": [],
        "close": False, "share": False, "fullscreen": False, "times": [],
        "state_open": False, "state_closed": False, "diag_present": False,
        "closed_lines": [], "uri_lines": [], "build_lines": [], "preview_open": False,
        "state_lines": [],
    }
    if not path or not os.path.exists(path):
        info["error"] = "missing"
        return info
    try:
        nodes, _sw, _sh = load_ui(path)
    except Exception as exc:  # noqa: BLE001
        info["error"] = "unreadable: %s" % exc
        return info
    info["ok"] = True
    info["node_count"] = len(nodes)
    seen = set()
    for kind, line in iter_labels(nodes, APP_PACKAGE):
        key = (kind, line)
        if key in seen:
            continue
        seen.add(key)
        info["app_lines"].append((kind, line))

    diag_seen = set()
    for kind, line in info["app_lines"]:
        if DIAG_RE.match(line) or line in ("Copy", "More"):
            if line not in diag_seen:
                diag_seen.add(line)
                info["diag_lines"].append(line)
        if line.startswith("DIAG"):
            info["diag_present"] = True
        if STATE_OPEN_RE.search(line):
            info["state_open"] = True
            info["state_lines"].append(line)
        if STATE_CLOSED_RE.search(line):
            info["state_closed"] = True
            info["state_lines"].append(line)
        if line.startswith("closed:"):
            info["closed_lines"].append(line)
        if line.startswith("uri:"):
            info["uri_lines"].append(line)
        if line.startswith("build:"):
            info["build_lines"].append(line)
        is_time = bool(TIME_RE.search(line))
        if kind == "desc" and line == "Close":
            info["close"] = True
            info["preview_nodes"].append("Close (content-desc)")
        elif kind == "desc" and line == "Share":
            info["share"] = True
            info["preview_nodes"].append("Share (content-desc)")
        elif kind == "desc" and line == "Full screen":
            info["fullscreen"] = True
            info["preview_nodes"].append("Full screen (content-desc)")
        elif is_time:
            info["times"].append(line)
            info["preview_nodes"].append("%s (text)" % line)
    # The preview counts as still open when the sheet's own UI is there: its
    # close X (content-desc Close) or its time label text ("00:00 / 00:10").
    info["preview_open"] = bool(info["close"] or info["times"])
    return info


def flow_result(letter, meta, ui):
    fail = (meta.get("fail") or "").strip()
    if fail:
        return "FLOW_%s_RESULT: FLOW_FAILED_%s" % (letter, fail)
    if (meta.get("attached_found") or "").strip().lower() == "no":
        return "FLOW_%s_RESULT: FLOW_FAILED_attached_video_not_found" % letter
    if not ui["ok"]:
        return "FLOW_%s_RESULT: FLOW_FAILED_no_ui_dump_at_5s" % letter
    if ui["preview_open"]:
        return "FLOW_%s_RESULT: PREVIEW_STILL_OPEN_AT_5S" % letter
    return "FLOW_%s_RESULT: PREVIEW_CLOSED" % letter


def flow_section(letter, out_dir):
    """Return (lines, result_line, failed) for flow A or B."""
    f = letter.lower()
    if letter == "A":
        title = "FLOW A -- content:// URI from the system photo picker (plain launch)"
    else:
        title = "FLOW B -- recorded clip via the diagnostic launch extra (--es gratis_diag recorded)"
    lines = []
    L = lines.append
    L("=" * 78)
    L(title)
    L("=" * 78)

    actions = read_actions(os.path.join(out_dir, "flow%s_actions.txt" % letter))
    meta = read_meta(os.path.join(out_dir, "flow%s_meta.txt" % letter))
    ui_path = os.path.join(out_dir, "flow%s_ui_after5s.xml" % letter)
    ui = analyze_ui5(ui_path)
    all_log = read_text(os.path.join(out_dir, "flow%s_logcat_all.txt" % letter)) or ""
    filt_log = read_text(os.path.join(out_dir, "flow%s_logcat_filtered.txt" % letter)) or ""
    crash_log = read_text(os.path.join(out_dir, "flow%s_logcat_crash.txt" % letter)) or ""
    focus = read_text(os.path.join(out_dir, "flow%s_focus.txt" % letter)) or ""

    L("actions (the UI sequence the driver tapped, in order):")
    if actions:
        for i, ln in enumerate(actions, 1):
            L("  %02d. %s" % (i, ln))
    else:
        L("  (no actions recorded)")

    L("attached_video_found: %s" % (meta.get("attached_found") or "unknown"))
    pid_before = meta.get("pid_before") or ""
    pid_after = meta.get("pid_after") or ""
    L("pid_before: %s" % (pid_before or "(none)"))
    L("pid_after: %s" % (pid_after or "(none)"))
    if pid_before and pid_after:
        L("pid_changed: %s" % ("yes" if pid_before != pid_after else "no"))
    else:
        L("pid_changed: unknown")
    if meta.get("tap_epoch"):
        L("tap_epoch (host clock, reference time 0 for the screenshots): %s" % meta["tap_epoch"])
    focus_lines = [ln.strip() for ln in focus.splitlines() if ln.strip()]
    if focus_lines:
        L("resumed_activity_at_end: %s" % focus_lines[0])

    if ui["ok"]:
        L("ui_dump_at_5s: %s (parsed OK, %d nodes)" % (os.path.basename(ui_path), ui["node_count"]))
        L("preview_open_at_5s: %s" % ("yes" if ui["preview_open"] else "no"))
        L("preview_checks_at_5s:")
        L("  close_node_found (content-desc Close): %s" % ("yes" if ui["close"] else "no"))
        L("  share_node_found (content-desc Share): %s" % ("yes" if ui["share"] else "no"))
        L("  fullscreen_node_found (content-desc Full screen): %s" % ("yes" if ui["fullscreen"] else "no"))
        L("  time_text_seen: %s" % (", ".join(ui["times"]) if ui["times"] else "(none)"))
        L("  diag_line_found (a line starting DIAG): %s" % ("yes" if ui["diag_present"] else "no"))
        L("  state_open_seen: %s" % ("yes" if ui["state_open"] else "no"))
        L("  state_closed_seen: %s" % ("yes" if ui["state_closed"] else "no"))
        L("  preview_nodes: %s" % ("; ".join(ui["preview_nodes"]) if ui["preview_nodes"] else "(none)"))
        L("diag_box_lines_at_5s:")
        if ui["diag_lines"]:
            for ln in ui["diag_lines"]:
                L("  " + ln)
        else:
            L("  (none)")
        L("app_package_labels_at_5s (every non-empty text / content-desc of %s):" % APP_PACKAGE)
        if ui["app_lines"]:
            for kind, ln in ui["app_lines"]:
                L("  %s: %s" % (kind, ln))
        else:
            L("  (none)")
    else:
        L("ui_dump_at_5s: %s (%s)" % (os.path.basename(ui_path), ui["error"] or "missing"))
        L("preview_open_at_5s: unknown")
        L("preview_checks_at_5s: (no UI dump to read)")

    grat = [ln for ln in all_log.splitlines() if "GratisDiag" in ln]
    if not grat:
        grat = [ln for ln in filt_log.splitlines() if "GratisDiag" in ln]
    L("GratisDiag logcat lines captured: %d (showing the last 25)" % len(grat))
    if grat:
        for ln in grat[-25:]:
            L("  " + ln)
    else:
        L("  (no GratisDiag lines in the captured logcat)")

    # ROUND 14 step 2: the X-close evidence captured after the +5 s observation.
    xclose_path = os.path.join(out_dir, "flow%s_ui_after_xclose.xml" % letter)
    if meta.get("xclose_tapped") == "yes" or os.path.exists(xclose_path):
        xui = analyze_ui5(xclose_path)
        L("after X close (the driver tapped the preview's Close node after the +5 s observation):")
        L("  xclose_tapped: %s" % (meta.get("xclose_tapped") or "unknown"))
        if xui["ok"]:
            L("  preview_open_after_x: %s" % ("yes" if xui["preview_open"] else "no"))
            L("  state_closed_seen_after_x: %s" % ("yes" if xui["state_closed"] else "no"))
            L("  state_open_seen_after_x: %s" % ("yes" if xui["state_open"] else "no"))
            L("  diag_box_lines_after_x:")
            for ln in (xui["diag_lines"] or ["(none)"]):
                L("    " + ln)
        else:
            L("  ui_dump_after_x: missing or unreadable (%s)" % (xui["error"] or "missing"))
        close_lines = [ln for ln in grat if "CLOSE_DONE" in ln or "CLOSE_REQUEST" in ln or "X_CLICK" in ln]
        L("  close log lines: %d" % len(close_lines))
        for ln in close_lines[-8:]:
            L("    " + ln)

    crash = [ln for ln in crash_log.splitlines() if ln.strip()]
    L("crash logcat lines: %d" % len(crash))
    if crash:
        for ln in crash[:80]:
            L("  " + ln)
        if len(crash) > 80:
            L("  ... (%d more crash lines)" % (len(crash) - 80))
    else:
        L("  (none)")

    result = flow_result(letter, meta, ui)
    L(result)
    return lines, result, "FLOW_FAILED_" in result


def build_summary(out_dir, commit=None, apk=None, device=None, env_file=None, echo=True):
    """Write out_dir/summary.txt and (optionally) print it.

    Returns 0 when both flows reached the +5 s observation, 2 when a flow
    failed a basic UI step (or setup aborted before the flows).
    """
    lines = []
    L = lines.append
    L("Gratis emulator-proof summary")
    L("=" * 78)
    L("commit tested: %s" % (commit or "unknown"))
    if apk:
        L("apk path: %s" % apk)
        if os.path.isfile(apk):
            size = os.path.getsize(apk)
            h = hashlib.sha256()
            with open(apk, "rb") as fh:
                for chunk in iter(lambda: fh.read(1 << 20), b""):
                    h.update(chunk)
            L("apk size: %d bytes" % size)
            L("apk sha256: %s" % h.hexdigest())
        else:
            L("apk size: (file not found on the runner)")
            L("apk sha256: (file not found on the runner)")
    else:
        L("apk path: (not given)")
    L("device: %s" % (device or "unknown"))
    env = read_meta(env_file) if env_file else {}
    if env:
        L("environment: " + " ".join("%s=%s" % (k, v) for k, v in sorted(env.items())))
    L("job: emulator-proof; flow A = photo-picker content:// URI, "
      "flow B = recorded clip via --es gratis_diag recorded")

    results = {}
    failed = False
    for letter in ("A", "B"):
        section, result, bad = flow_section(letter, out_dir)
        lines.append("")
        lines.extend(section)
        results[letter] = result
        failed = failed or bad

    L("")
    L("=" * 78)
    L("RESULTS")
    L("=" * 78)
    L(results["A"])
    L(results["B"])
    L("")

    text = "\n".join(lines) + "\n"
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "summary.txt"), "w", encoding="utf-8") as fh:
        fh.write(text)
    if echo:
        sys.stdout.write(text)
        sys.stdout.flush()
    return 2 if failed else 0


def cmd_summary(args):
    return build_summary(
        out_dir=args.out_dir,
        commit=args.commit,
        apk=args.apk,
        device=args.device,
        env_file=args.env_file,
    )


# --------------------------------------------------------------------------- #
# selftest: fake uiautomator dumps
# --------------------------------------------------------------------------- #
def _attr(value):
    """XML attribute value: escape &, <, >, quotes and keep newlines via &#10;."""
    return _xml_escape(value or "", {'"': "&quot;", "\n": "&#10;", "\r": "&#13;", "\t": "&#9;"})


def _node_xml(package, text="", desc="", bounds="[0,0][0,0]", clickable="false",
              cls="android.widget.FrameLayout"):
    return (
        '  <node index="0" text="%s" resource-id="" class="%s" package="%s" '
        'content-desc="%s" checkable="false" checked="false" clickable="%s" enabled="true" '
        'focusable="false" focused="false" scrollable="false" long-clickable="false" '
        'password="false" selected="false" bounds="%s" />'
        % (_attr(text), cls, package, _attr(desc), clickable, bounds)
    )


def _write_xml(path, nodes, w=1080, h=2400):
    xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes" ?>\n'
        '<hierarchy rotation="0">\n'
        + "\n".join(nodes)
        + "\n</hierarchy>\n"
    )
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(xml)


def _ns(**kw):
    return argparse.Namespace(**kw)


def _pick_ns(**kw):
    base = dict(
        package=None, exclude_package=[], text=None, desc=None, text_contains=None,
        desc_contains=None, label_contains=None, label_in=None, label_regex=None, clickable=False,
        prefer_clickable=False, size_range=None, min_top_frac=None, max_bottom_frac=None,
        order="doc", record=None, note=None, quiet=True,
    )
    base.update(kw)
    return argparse.Namespace(**base)


class _Capture:
    """Capture pick's stdout (the US-separated fields) without printing a line."""

    def __init__(self, argv):
        self.argv = argv
        self.fields = None
        self.rc = None

    def run(self):
        # argv[0] is the subcommand word ("pick"); the parser is a pick parser.
        args = _make_pick_parser().parse_args(self.argv[1:])
        args.quiet = True
        old = sys.stdout
        import io
        buf = io.StringIO()
        sys.stdout = buf
        try:
            self.rc = cmd_pick(args)
        finally:
            sys.stdout = old
        if self.rc == 0:
            self.fields = buf.getvalue().strip().split(US)
        return self


def _make_pick_parser():
    p = argparse.ArgumentParser(prog="ui_drive.py pick", add_help=True)
    add_pick_filters(p)
    return p


def cmd_selftest(args):
    work = args.work_dir or tempfile.mkdtemp(prefix="gratis_ui_selftest_")
    os.makedirs(work, exist_ok=True)
    checks = []

    def check(name, cond, extra=""):
        checks.append((name, bool(cond)))
        print("%s %s%s" % ("PASS" if cond else "FAIL", name, (" -- " + str(extra)) if extra and not cond else ""))
        return bool(cond)

    app = APP_PACKAGE
    sysui = "com.android.systemui"
    media = "com.google.android.providers.media.module"

    # ---- 1. composer dump: Add / Photos / Attached video / debug box / preview
    composer = [
        _node_xml(app, text="", desc="Add", bounds="[1010,2180][1070,2240]", clickable="true"),
        _node_xml(app, text="Photos", desc="", bounds="[60,1880][400,2000]", clickable="true"),
        _node_xml(app, text="", desc="Attached video", bounds="[40,2000][300,2180]", clickable="true"),
        _node_xml(app, text="", desc="Attached video", bounds="[700,2000][1040,2300]", clickable="true"),
        # debug box (Compose Texts) at the top-left
        _node_xml(app, text="DIAG r13 build=minified", bounds="[20,140][700,180]"),
        _node_xml(app, text="state: OPEN", bounds="[20,190][400,230]"),
        _node_xml(app, text="closed: no", bounds="[20,240][400,280]"),
        _node_xml(app, text="uri: content://media/external/video/media/42", bounds="[20,290][900,330]"),
        _node_xml(app, text="build: release-minified", bounds="[20,340][700,380]"),
        _node_xml(app, text="Copy", bounds="[20,400][140,440]", clickable="true"),
        _node_xml(app, text="More", bounds="[160,400][300,440]", clickable="true"),
        # preview sheet controls
        _node_xml(app, text="", desc="Close", bounds="[960,120][1040,200]", clickable="true"),
        _node_xml(app, text="", desc="Share", bounds="[40,120][120,200]", clickable="true"),
        _node_xml(app, text="", desc="Full screen", bounds="[500,120][580,200]", clickable="true"),
        _node_xml(app, text="00:00 / 00:10", bounds="[40,300][300,360]"),
        # system bars must never be picked when filtering by the app package
        _node_xml(sysui, text="", desc="Add", bounds="[0,0][100,100]", clickable="true"),
    ]
    composer_xml = os.path.join(work, "composer.xml")
    _write_xml(composer_xml, composer)

    rc = cmd_validate(_ns(xml=composer_xml))
    check("validate composer.xml -> exit 0", rc == 0)

    r = _Capture(["pick", composer_xml, "--package", app, "--desc", "Add"]).run()
    check("pick Add -> (1040, 2210)", r.rc == 0 and r.fields[:2] == ["1040", "2210"], r.fields)
    check("pick fields are 6 units: x,y,package,bounds,text,desc",
          r.rc == 0 and len(r.fields) == 6 and r.fields[2] == app and r.fields[5] == "Add", r.fields)

    r = _Capture(["pick", composer_xml, "--package", app, "--text", "Photos"]).run()
    check("pick Photos -> (230, 1940)", r.rc == 0 and r.fields[:2] == ["230", "1940"], r.fields)

    r = _Capture(["pick", composer_xml, "--package", app, "--desc", "Attached video",
                  "--order", "largest-y"]).run()
    check("pick Attached video --order largest-y -> lowest tile (870, 2150)",
          r.rc == 0 and r.fields[:2] == ["870", "2150"], r.fields)

    r = _Capture(["pick", composer_xml, "--package", app, "--desc", "Attached video"]).run()
    check("pick Attached video (default doc order) -> first tile (170, 2090)",
          r.rc == 0 and r.fields[:2] == ["170", "2090"], r.fields)

    r = _Capture(["pick", composer_xml, "--package", app, "--desc", "NoSuchThing"]).run()
    check("pick missing node -> exit 1", r.rc == 1 and r.fields is None, r.rc)

    # ---- 2. picker dump: a diag10 label wins over other grid items
    picker = [
        _node_xml(media, desc="Back", bounds="[40,80][120,160]", clickable="true"),
        _node_xml(media, text="", desc="Video, 10 seconds", bounds="[0,300][360,660]", clickable="true"),
        _node_xml(media, text="diag10.mp4", desc="", bounds="[400,500][680,560]"),
        _node_xml(media, text="", desc="Video, 3 seconds", bounds="[360,300][720,660]", clickable="true"),
        _node_xml(sysui, text="diag10 status bar", bounds="[0,0][300,40]"),
    ]
    picker_xml = os.path.join(work, "picker_diag10.xml")
    _write_xml(picker_xml, picker)
    r = _Capture(["pick", picker_xml, "--package", media, "--label-contains", "diag10"]).run()
    check("picker: --label-contains diag10 -> (540, 530)",
          r.rc == 0 and r.fields[:2] == ["540", "530"] and r.fields[4] == "diag10.mp4", r.fields)

    # ---- 3. picker grid fallback: clickable, 150..600 px, not in the top toolbar
    grid = [
        _node_xml(media, desc="Back", bounds="[40,80][120,160]", clickable="true"),
        # sizeable node sitting in the top toolbar: must be excluded by --min-top-frac
        _node_xml(media, desc="Top toolbar chip", bounds="[300,100][660,400]", clickable="true"),
        _node_xml(media, desc="Video, 10 seconds", bounds="[0,300][360,660]", clickable="true"),
        _node_xml(media, desc="Video, 8 seconds", bounds="[360,300][720,660]", clickable="true"),
        _node_xml(media, desc="Video, 5 seconds", bounds="[0,660][360,1020]", clickable="true"),
        # bottom bar button too flat for the size range
        _node_xml(media, text="Add", bounds="[200,2200][500,2300]", clickable="true"),
        _node_xml(sysui, text="", desc="Home", bounds="[0,2300][360,2400]", clickable="true"),
    ]
    grid_xml = os.path.join(work, "picker_grid.xml")
    _write_xml(grid_xml, grid)
    r = _Capture(["pick", grid_xml, "--package", media, "--clickable", "--size-range", "150", "600",
                  "--min-top-frac", "0.05", "--order", "smallest-xy"]).run()
    check("picker grid fallback -> first grid item (180, 480), toolbar excluded",
          r.rc == 0 and r.fields[:2] == ["180", "480"], r.fields)

    r = _Capture(["pick", grid_xml, "--package", media, "--size-range", "150", "600",
                  "--min-top-frac", "0.05", "--order", "smallest-xy"]).run()
    check("picker grid fallback without --clickable -> still (180, 480)",
          r.rc == 0 and r.fields[:2] == ["180", "480"], r.fields)

    # ---- 4. picker confirm button: prefer the enabled one
    confirm = [
        _node_xml(media, text="Add", bounds="[900,100][1040,200]", clickable="false"),
        _node_xml(media, text="Add", bounds="[850,2180][1030,2280]", clickable="true"),
        _node_xml(media, text="Select", bounds="[850,2000][1030,2080]", clickable="false"),
    ]
    confirm_xml = os.path.join(work, "picker_confirm.xml")
    _write_xml(confirm_xml, confirm)
    r = _Capture(["pick", confirm_xml, "--package", media,
                  "--label-in", "Add,Select,Done,Open,Insert,Choose", "--prefer-clickable"]).run()
    check("picker confirm: --label-in Add,... --prefer-clickable -> (940, 2230)",
          r.rc == 0 and r.fields[:2] == ["940", "2230"] and r.fields[4] == "Add", r.fields)

    # 4b. relaxed confirm label: "Add (1)" is what a counting multi-pick button says
    confirm2 = [
        _node_xml(media, text="Add", bounds="[900,100][1040,200]", clickable="false"),
        _node_xml(media, text="Add (1)", bounds="[820,2180][1040,2280]", clickable="true"),
    ]
    confirm2_xml = os.path.join(work, "picker_confirm2.xml")
    _write_xml(confirm2_xml, confirm2)
    confirm_re = r"^(Add|Select|Done|Open|Insert|Choose)( \([0-9]+\))?$"
    r = _Capture(["pick", confirm2_xml, "--package", media,
                  "--label-in", "Add,Select,Done,Open,Insert,Choose"]).run()
    check("picker confirm: exact --label-in does NOT match 'Add (1)' (so bash falls back)",
          r.rc == 0 and r.fields[:2] == ["970", "150"], r.fields)
    r = _Capture(["pick", confirm2_xml, "--package", media, "--label-regex", confirm_re,
                  "--prefer-clickable"]).run()
    check("picker confirm: --label-regex ... --prefer-clickable -> 'Add (1)' (930, 2230)",
          r.rc == 0 and r.fields[:2] == ["930", "2230"] and r.fields[4] == "Add (1)", r.fields)

    # ---- 5. record line
    rec = os.path.join(work, "actions.txt")
    if os.path.exists(rec):
        os.remove(rec)
    r = _Capture(["pick", composer_xml, "--package", app, "--desc", "Add", "--record", rec,
                  "--note", "composer '+' button"]).run()
    rec_text = read_text(rec) or ""
    check("pick --record writes one TAP line",
          r.rc == 0 and "TAP composer '+' button: package=%s" % app in rec_text
          and 'desc="Add"' in rec_text and "center=1040,2210" in rec_text, rec_text)

    # ---- 6. texts: only the app package, newlines split into lines
    texts_xml = os.path.join(work, "texts.xml")
    _write_xml(texts_xml, [
        _node_xml(app, text="DIAG line one\nstate: OPEN", desc="Add", bounds="[0,0][10,10]"),
        _node_xml(app, text="Photos", bounds="[0,0][10,10]"),
        _node_xml(sysui, text="Battery 100%", desc="Status bar", bounds="[0,0][10,10]"),
    ])
    import io
    old = sys.stdout
    buf = io.StringIO()
    sys.stdout = buf
    try:
        rc = cmd_texts(_ns(xml=texts_xml, package=app))
    finally:
        sys.stdout = old
    out_lines = buf.getvalue().splitlines()
    check("texts --package app: splits embedded newlines, drops other packages",
          rc == 0 and "TEXT\tDIAG line one" in out_lines and "TEXT\tstate: OPEN" in out_lines
          and "DESC\tAdd" in out_lines and "TEXT\tPhotos" in out_lines
          and not any("Battery" in ln for ln in out_lines), out_lines)

    # ---- 7. summary: flow A open at 5 s, flow B closed, last-25 logcat lines
    out_dir = os.path.join(work, "diag-out")
    os.makedirs(out_dir, exist_ok=True)
    closed_xml = os.path.join(out_dir, "flowB_ui_after5s.xml")
    _write_xml(closed_xml, [
        _node_xml(app, text="DIAG r13 build=minified", bounds="[20,140][700,180]"),
        _node_xml(app, text="state: CLOSED(reason=back)", bounds="[20,190][500,230]"),
        _node_xml(app, text="closed: 1", bounds="[20,240][200,280]"),
        _node_xml(app, text="uri: content://media/external/video/media/42", bounds="[20,290][900,330]"),
        _node_xml(app, text="build: release-minified", bounds="[20,340][700,380]"),
        _node_xml(app, text="", desc="Add", bounds="[1010,2180][1070,2240]", clickable="true"),
    ])
    with open(os.path.join(out_dir, "flowA_ui_after5s.xml"), "w", encoding="utf-8") as fh:
        with open(composer_xml, encoding="utf-8") as src:
            fh.write(src.read())
    for letter, ui_ok in (("A", True), ("B", True)):
        with open(os.path.join(out_dir, "flow%s_actions.txt" % letter), "w", encoding="utf-8") as fh:
            fh.write('TAP composer: package=%s desc="Add" bounds=[1010,2180][1070,2240] center=1040,2210\n'
                     'TAP video tile: package=%s desc="Attached video" bounds=[700,2000][1040,2300] center=870,2150\n'
                     % (app, app))
        with open(os.path.join(out_dir, "flow%s_meta.txt" % letter), "w", encoding="utf-8") as fh:
            fh.write("attached_found=yes\npid_before=1234\npid_after=1234\ntap_epoch=1700000000.5\n")
        log = []
        for i in range(1, 31):
            log.append("01-01 00:00:%02d.000  1234  1234 I GratisDiag: diag line %03d" % (i % 60, i))
        with open(os.path.join(out_dir, "flow%s_logcat_all.txt" % letter), "w", encoding="utf-8") as fh:
            fh.write("01-01 00:00:00.000  1234  1234 I ActivityManager: unrelated\n" + "\n".join(log) + "\n")
        with open(os.path.join(out_dir, "flow%s_logcat_filtered.txt" % letter), "w", encoding="utf-8") as fh:
            fh.write("\n".join(log) + "\n")
        with open(os.path.join(out_dir, "flow%s_logcat_crash.txt" % letter), "w", encoding="utf-8") as fh:
            fh.write("")
        with open(os.path.join(out_dir, "flow%s_focus.txt" % letter), "w", encoding="utf-8") as fh:
            fh.write("  ResumedActivity: ActivityRecord{abc u0 %s/com.gratis.app.MainActivity t7}\n" % app)
    fake_apk = os.path.join(work, "app-release.apk")
    with open(fake_apk, "wb") as fh:
        fh.write(b"hello")
    with open(os.path.join(out_dir, "env.txt"), "w", encoding="utf-8") as fh:
        fh.write("adb_root=yes\nmediastore_indexed=yes\ndiag_input_pushed=yes\n")

    rc = build_summary(out_dir, commit="deadbeef", apk=fake_apk, device="sdk_gphone64_x86_64 / Android API 33",
                       env_file=os.path.join(out_dir, "env.txt"), echo=False)
    summary = read_text(os.path.join(out_dir, "summary.txt")) or ""
    check("summary exit 0 when no basic-UI step failed (preview closing is not a failure)", rc == 0, rc)
    check("summary has commit, apk size and sha256",
          "commit tested: deadbeef" in summary and "apk size: 5 bytes" in summary
          and "apk sha256: 2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824" in summary)
    check("summary: flow A -> PREVIEW_STILL_OPEN_AT_5S", "FLOW_A_RESULT: PREVIEW_STILL_OPEN_AT_5S" in summary)
    check("summary: flow B -> PREVIEW_CLOSED", "FLOW_B_RESULT: PREVIEW_CLOSED" in summary)
    check("summary: diag-box lines include state/closed/uri/build",
          "state: OPEN" in summary and "closed: no" in summary
          and "uri: content://media/external/video/media/42" in summary
          and "build: release-minified" in summary)
    check("summary: preview nodes include Close and the time text",
          "Close (content-desc)" in summary and "00:00 / 00:10 (text)" in summary)
    check("summary: state CLOSED line reported for flow B",
          "state: CLOSED(reason=back)" in summary and "state_closed_seen: yes" in summary)
    check("summary: last 25 GratisDiag lines only (line 006..030, not 005)",
          "diag line 006" in summary and "diag line 030" in summary and "diag line 005" not in summary)
    check("summary: pid before/after + resumed activity reported",
          "pid_before: 1234" in summary and "pid_after: 1234" in summary
          and "resumed_activity_at_end:" in summary)
    check("summary: RESULTS block has both result lines",
          summary.count("FLOW_A_RESULT: PREVIEW_STILL_OPEN_AT_5S") == 2
          and summary.count("FLOW_B_RESULT: PREVIEW_CLOSED") == 2)

    # ---- 8. summary: a failed basic step exits 2 and says FLOW_FAILED_<reason>
    with open(os.path.join(out_dir, "flowB_meta.txt"), "w", encoding="utf-8") as fh:
        fh.write("attached_found=no\npid_before=1234\npid_after=1234\nfail=attached_video_not_found\n")
    rc = build_summary(out_dir, commit="deadbeef", apk=fake_apk, device="emu",
                       env_file=None, echo=False)
    summary = read_text(os.path.join(out_dir, "summary.txt")) or ""
    check("summary exit 2 when flow B failed to find Attached video", rc == 2, rc)
    check("summary: FLOW_B_RESULT: FLOW_FAILED_attached_video_not_found",
          "FLOW_B_RESULT: FLOW_FAILED_attached_video_not_found" in summary)
    check("summary: flow A is still reported on its own evidence",
          "FLOW_A_RESULT: PREVIEW_STILL_OPEN_AT_5S" in summary)

    # ---- 9. summary: missing UI dump at 5 s is reported, not invented
    with open(os.path.join(out_dir, "flowB_meta.txt"), "w", encoding="utf-8") as fh:
        fh.write("attached_found=yes\npid_before=1234\npid_after=1234\n")
    os.remove(closed_xml)
    rc = build_summary(out_dir, commit="deadbeef", apk=fake_apk, device="emu", echo=False)
    summary = read_text(os.path.join(out_dir, "summary.txt")) or ""
    check("summary: missing +5 s dump -> FLOW_FAILED_no_ui_dump_at_5s and exit 2",
          rc == 2 and "FLOW_B_RESULT: FLOW_FAILED_no_ui_dump_at_5s" in summary, rc)

    # ---- 10. time label regex sanity
    check("TIME_RE accepts 00:00 / 00:10 and 0:00:01 / 0:00:10",
          bool(TIME_RE.search("00:00 / 00:10")) and bool(TIME_RE.search("0:00:01 / 0:00:10")))
    check("TIME_RE rejects a plain number", not TIME_RE.search("42"))

    failed = [name for name, ok in checks if not ok]
    print("")
    print("selftest: %d checks, %d passed, %d failed" % (len(checks), len(checks) - len(failed), len(failed)))
    print("selftest work dir: %s" % work)
    if failed:
        print("SELFTEST FAILED: " + "; ".join(failed))
        return 1
    print("SELFTEST OK")
    return 0


# --------------------------------------------------------------------------- #
# CLI
# --------------------------------------------------------------------------- #
def build_parser():
    p = argparse.ArgumentParser(
        prog="ui_drive.py",
        description="Read Gratis uiautomator dumps, pick tap targets, build emulator-proof summary.txt.",
        epilog="pick prints: x US y US package US bounds US text US desc  (US = 0x1f)",
    )
    sub = p.add_subparsers(dest="command")

    v = sub.add_parser("validate", help="check that a file is a readable uiautomator dump")
    v.add_argument("xml")
    v.set_defaults(func=cmd_validate)

    pk = sub.add_parser("pick", help="pick ONE tappable node and print its centre")
    add_pick_filters(pk)
    pk.set_defaults(func=cmd_pick)

    t = sub.add_parser("texts", help="print every non-empty text / content-desc line")
    t.add_argument("xml")
    t.add_argument("--package", help="only nodes of this package")
    t.set_defaults(func=cmd_texts)

    s = sub.add_parser("summary", help="build and print diag-out/summary.txt")
    s.add_argument("--out-dir", required=True, dest="out_dir")
    s.add_argument("--commit", help="the git commit the APK was built from")
    s.add_argument("--apk", help="path to the release APK (size + sha256 are reported)")
    s.add_argument("--device", help="one-line device description")
    s.add_argument("--env-file", dest="env_file", help="key=value file written by the driver")
    s.set_defaults(func=cmd_summary)

    st = sub.add_parser("selftest", help="run the fake-XML self-test")
    st.add_argument("--work-dir", dest="work_dir", help="directory for the fake XML files (default: a temp dir)")
    st.set_defaults(func=cmd_selftest)
    return p


def main(argv=None):
    parser = build_parser()
    args = parser.parse_args(argv)
    if not getattr(args, "func", None):
        parser.print_help()
        return 2
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
