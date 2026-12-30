#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""frame_probe.py -- stdlib-only helper for .github/workflows/frame-proof.yml.

Used by gratis-native/diag/frame_proof.sh (inside reactivecircus/android-emulator-runner)
and by the job's summary step. It does four things:

  1. Read the XML written by `adb shell uiautomator dump` and pick the node to tap
     (`validate`, `pick`, `texts`).
  2. Find the attachment remove X (`remove`). The app's remove touch has NO content-desc
     of its own (Compose testTag is not exposed in a release build), so this uses the
     owner's locked geometry when no labelled node exists: the X's 132 px touch box is
     centred 50 px in from the tile's top and right edge (ComposerAttachmentStrip.kt /
     ComposerAttachment.kt, TILE_PX=264, REMOVE_CENTRE_INSET_PX=50). A clickable node
     labelled "Remove*" OR a clickable node whose centre is within a tight distance of
     that known point is used when present.
  3. Tell the driver whether a scene produced a valid FRAME_SUMMARY line (`has-summary`).
  4. Turn the collected evidence into out/summary.txt + out/result.txt (`summary`).

The GratisFrame log format this parses (emitted by the app, tag `GratisFrame`):
    FRAME scene=<sheet_open|removal> i=<index> dtMs=<ms>
    FRAME_SUMMARY scene=<sheet_open|removal> frames=<n> longestMs=<max> averageMs=<avg>

Summary exit codes: 0 = PASS, 2 = FAIL/measurement missing. PASS is STRICT: the release
APK installed, no app crash was seen, and BOTH scenes produced a valid FRAME_SUMMARY.
The requirement's minimum ("neither scene produced FRAME_SUMMARY" must fail) is covered;
a run with only one measured scene also fails rather than silently reporting success.
"""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import struct
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
import zlib

APP_PACKAGE = "com.gratis.app.native"
SCENES = ("sheet_open", "removal")
US = "\x1f"  # unit separator between fields printed by pick/remove

BOUNDS_RE = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")
FRAME_SUMMARY_RE = re.compile(r"FRAME_SUMMARY\s+(.*)$")
FRAME_RE = re.compile(r"\bFRAME\s+(scene=.*)$")

# The owner's locked attachment geometry, from ComposerAttachment.kt (screen px at 1080x2400).
TILE_PX = 264.0
REMOVE_CENTRE_INSET_PX = 50.0

# gfxinfo lines worth quoting as secondary evidence. The authoritative numbers are the
# app's own FRAME_SUMMARY lines; gfxinfo is a whole-window aggregate, not per-animation.
GFXINFO_PREFIXES = (
    "Total frames rendered",
    "Janky frames",
    "Janky frames (legacy)",
    "50th percentile",
    "90th percentile",
    "95th percentile",
    "99th percentile",
    "Number Missed Vsync",
    "Number High input latency",
    "Number Slow UI thread",
    "Number Slow bitmap uploads",
    "Number Slow issue draw commands",
    "Number Frame deadline missed",
)


# --------------------------------------------------------------------------- #
# small utilities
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


def parse_rect(bounds):
    """'[x1,y1][x2,y2]' -> (x1, y1, x2, y2) or None."""
    m = BOUNDS_RE.search(bounds or "")
    if not m:
        return None
    return tuple(int(v) for v in m.groups())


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


def fmt_seconds(value):
    try:
        return "%.1f" % float(value)
    except (TypeError, ValueError):
        return str(value)


# --------------------------------------------------------------------------- #
# uiautomator XML reading
# --------------------------------------------------------------------------- #
def load_ui(path):
    """Parse a uiautomator dump. Returns (nodes, screen_w, screen_h).

    Every node is a dict: package, text, desc, bounds, rect, clickable, enabled, cls.
    Raises ValueError when the file is not a usable uiautomator dump.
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


def make_pick_parser():
    parser = argparse.ArgumentParser(prog="frame_probe.py pick")
    add_pick_filters(parser)
    return parser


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
# subcommand: remove -- find the attachment tile's remove X
# --------------------------------------------------------------------------- #
def find_tile_node(nodes, sw, sh, package, tile_desc):
    """Largest tile-ish node labelled with the attachment content-desc."""
    cands = []
    needle = (tile_desc or "Attached").lower()
    for n in nodes:
        if n["package"] != package:
            continue
        label = (n["desc"] + " " + n["text"]).strip()
        if needle not in label.lower():
            continue
        r = n["rect"]
        if not r:
            continue
        x1, y1, x2, y2 = r
        w, h = x2 - x1, y2 - y1
        if w < 60 or h < 60:
            continue
        if w > 0.6 * sw or h > 0.6 * sh:
            continue
        if max(w, h) > 2.0 * min(w, h):
            continue
        cands.append(n)
    if not cands:
        return None
    cands.sort(key=lambda n: (n["rect"][2] - n["rect"][0]) * (n["rect"][3] - n["rect"][1]),
               reverse=True)
    return cands[0]


def compute_remove_target(nodes, sw, sh, package, tile_desc):
    """Return the tap point for the attachment's X, or None when no tile is found.

    The X circle is a 66 px disc centred 50 px in from the tile's top-right corner; its
    touch target is 132 px and is drawn above the thumbnail, so that centre is always the
    safest tap. When uiautomator exposes the remove clickable node (or a future labelled
    "Remove*" node), that node's centre is used if it sits within a tight distance of the
    known point; otherwise the known point is computed from the tile bounds.
    """
    tile = find_tile_node(nodes, sw, sh, package, tile_desc)
    if tile is None:
        return None
    x1, y1, x2, y2 = tile["rect"]
    w, h = x2 - x1, y2 - y1
    scale_x = w / TILE_PX
    scale_y = h / TILE_PX
    expected_x = x2 - REMOVE_CENTRE_INSET_PX * scale_x
    expected_y = y1 + REMOVE_CENTRE_INSET_PX * scale_y

    candidates = []
    for n in nodes:
        if n["package"] != package or not n["clickable"]:
            continue
        if n["bounds"] == tile["bounds"]:
            continue  # the tile itself
        r = n["rect"]
        if not r:
            continue
        cx, cy = center_of(n)
        if cx is None:
            continue
        cw, ch = r[2] - r[0], r[3] - r[1]
        if cw <= 0 or ch <= 0:
            continue
        # The X touch box extends 16 px past the tile top/right at 1080 px; its centre is
        # inside the tile's top-right area. Accept the centre only, so a box that straddles
        # the edge is fine.
        if not (x1 - 0.1 * w <= cx <= x2 + 0.1 * w and y1 - 0.1 * h <= cy <= y2 + 0.1 * h):
            continue
        dist = ((cx - expected_x) ** 2 + (cy - expected_y) ** 2) ** 0.5
        if dist > max(24.0, 0.18 * w):
            continue
        if cw > 0.85 * w or ch > 0.85 * h:
            continue
        label = (n["text"] + " " + n["desc"]).strip()
        pref = 0 if re.search(r"remove|delete|clear", label, re.I) else 1
        candidates.append((pref, dist, -cw * ch, n, label, cx, cy))

    if candidates:
        candidates.sort(key=lambda t: (t[0], t[1], t[2]))
        pref, dist, _area, node, label, cx, cy = candidates[0]
        mode = "remove_label" if pref == 0 else "remove_node"
        return {
            "x": cx,
            "y": cy,
            "mode": mode,
            "tile": tile,
            "node": node,
            "label": label,
            "expected_x": expected_x,
            "expected_y": expected_y,
            "distance": dist,
        }
    return {
        "x": int(round(expected_x)),
        "y": int(round(expected_y)),
        "mode": "tile_geometry",
        "tile": tile,
        "node": None,
        "label": "",
        "expected_x": expected_x,
        "expected_y": expected_y,
        "distance": 0.0,
    }


def add_remove_filters(p):
    p.add_argument("xml", help="uiautomator dump with the attachment tile")
    p.add_argument("--package", default=APP_PACKAGE)
    p.add_argument("--tile-desc", default="Attached",
                   help="substring of the attachment tile content-desc (default: Attached)")
    p.add_argument("--record", metavar="FILE",
                   help="append a readable TAP line about the remove target to FILE")
    p.add_argument("--note", metavar="LABEL", help="label for the recorded TAP line")
    p.add_argument("--quiet", action="store_true")


def cmd_remove(args):
    try:
        nodes, sw, sh = load_ui(args.xml)
    except Exception as exc:  # noqa: BLE001
        print("remove: cannot read %s: %s" % (args.xml, exc), file=sys.stderr)
        return 1
    target = compute_remove_target(nodes, sw, sh, args.package, args.tile_desc)
    if target is None:
        print("remove: no tile with content-desc containing %r was found in %s"
              % (args.tile_desc, args.xml), file=sys.stderr)
        return 1
    tile = target["tile"]
    node = target["node"]
    expected = "%d,%d" % (int(round(target["expected_x"])), int(round(target["expected_y"])))
    tile_bounds = tile["bounds"]
    node_bounds = node["bounds"] if node is not None else ""
    label = clean_field(target["label"])
    fields = [
        str(target["x"]), str(target["y"]), target["mode"], tile_bounds,
        node_bounds, expected, label,
    ]
    print(US.join(fields))
    if not args.quiet:
        print(
            "remove: target=(%d,%d) mode=%s tile=%s candidate=%s expected=%s label='%s'%s"
            % (
                target["x"], target["y"], target["mode"], tile_bounds,
                node_bounds or "(none)", expected, clean_display(target["label"]),
                (" [%s]" % args.note) if args.note else "",
            ),
            file=sys.stderr,
        )
    if args.record:
        line = (
            'TAP %s: target=(%d,%d) mode=%s tile=%s candidate=%s expected=%s label="%s"'
            % (
                clean_display(args.note) if args.note else "(auto)",
                target["x"], target["y"], target["mode"], tile_bounds,
                node_bounds or "(none)", expected, clean_display(target["label"]),
            )
        )
        with open(args.record, "a", encoding="utf-8") as fh:
            fh.write(line + "\n")
    return 0


# --------------------------------------------------------------------------- #
# GratisFrame parsing
# --------------------------------------------------------------------------- #
def parse_kv(rest):
    """Parse key=value tokens; tolerant of commas/semicolons/quotes around values."""
    out = {}
    for m in re.finditer(r"([A-Za-z_][A-Za-z0-9_]*)=([^\s]+)", rest or ""):
        out[m.group(1)] = m.group(2).strip('",;')
    return out


def normalize_scene(value):
    return (value or "").strip().strip('"').strip(",").lower()


def summary_is_valid(kv):
    if not kv.get("scene"):
        return False
    if not ("frames" in kv and "longestMs" in kv and "averageMs" in kv):
        return False
    try:
        frames = int(kv["frames"])
        longest = float(kv["longestMs"])
        average = float(kv["averageMs"])
    except (TypeError, ValueError):
        return False
    return frames >= 1 and longest >= 0.0 and average >= 0.0


def parse_scene_lines(lines, scene):
    """Extract FRAME_SUMMARY and FRAME lines belonging to `scene` from logcat lines."""
    scene = normalize_scene(scene)
    raw_summaries = []
    valid_summaries = []
    frame_lines = []
    for line in lines:
        m = FRAME_SUMMARY_RE.search(line)
        if m:
            kv = parse_kv(m.group(1))
            if normalize_scene(kv.get("scene")) == scene:
                raw_summaries.append((line.rstrip(), kv))
                if summary_is_valid(kv):
                    valid_summaries.append((line.rstrip(), kv))
            continue
        m = FRAME_RE.search(line)
        if m:
            kv = parse_kv(m.group(1))
            if normalize_scene(kv.get("scene")) == scene:
                frame_lines.append((line.rstrip(), kv))
    return {
        "raw_summaries": raw_summaries,
        "summaries": valid_summaries,
        "frame_lines": frame_lines,
    }


def collect_log_lines(paths):
    lines = []
    for p in paths:
        txt = read_text(p)
        if txt:
            lines.extend(txt.splitlines())
    return lines


def cmd_has_summary(args):
    lines = collect_log_lines(args.files)
    parsed = parse_scene_lines(lines, args.scene)
    if parsed["summaries"]:
        return 0
    return 1


# --------------------------------------------------------------------------- #
# crash and gfxinfo helpers for summary
# --------------------------------------------------------------------------- #
def count_app_crash_lines(crash_text, all_text):
    """Count crash evidence that names our package (not unrelated system crashes)."""
    n = 0
    for line in (crash_text or "").splitlines():
        if "com.gratis.app" in line:
            n += 1
    m = 0
    for line in (all_text or "").splitlines():
        if re.search(r"(Process: com\.gratis\.app|FATAL EXCEPTION.*com\.gratis\.app)", line):
            m += 1
    return max(n, m)


def gfxinfo_stats(text):
    out = []
    for line in (text or "").splitlines():
        s = line.strip()
        if not s:
            continue
        for prefix in GFXINFO_PREFIXES:
            if s.startswith(prefix):
                if s not in out:
                    out.append(s)
                break
    return out


# --------------------------------------------------------------------------- #
# summary
# --------------------------------------------------------------------------- #
def build_summary(out_dir, commit=None, apk=None, device=None, env_file=None,
                  signer_file=None, started_epoch=None, abort_reason=None, echo=True):
    """Write out_dir/summary.txt + out_dir/result.txt; return 0 on PASS else 2."""
    env = read_meta(env_file) if env_file else {}
    fail_reasons = []
    if abort_reason:
        fail_reasons.append("aborted: %s" % abort_reason)
    install_state = env.get("install") or "unknown"
    if install_state != "ok":
        fail_reasons.append("APK install not confirmed (install=%s)" % install_state)

    scene_data = {}
    for scene in SCENES:
        base = os.path.join(out_dir, "scene_%s" % scene)
        meta = read_meta(base + "_meta.txt")
        actions = read_actions(base + "_actions.txt")
        gf_path = os.path.join(out_dir, "logcat_%s_gratisframe.txt" % scene)
        all_path = os.path.join(out_dir, "logcat_%s_all.txt" % scene)
        crash_path = os.path.join(out_dir, "logcat_%s_crash.txt" % scene)
        gfx_path = os.path.join(out_dir, "gfxinfo_%s.txt" % scene)
        gf_text = read_text(gf_path) or ""
        all_text = read_text(all_path) or ""
        crash_text = read_text(crash_path) or ""
        gfx_text = read_text(gfx_path) or ""

        gf_lines = gf_text.splitlines()
        all_lines = all_text.splitlines()

        # Prefer the filtered GratisFrame log; fall back to the full logcat if the filtered
        # file has no usable line (e.g. a tag-filter miss).
        parsed_gf = parse_scene_lines(gf_lines, scene)
        parsed_all = parse_scene_lines(all_lines, scene)
        if parsed_gf["summaries"]:
            parsed = parsed_gf
            source = "logcat_%s_gratisframe.txt" % scene
            chosen_lines = gf_lines
        elif parsed_all["summaries"]:
            parsed = parsed_all
            source = "logcat_%s_all.txt (filtered GratisFrame log had no valid summary)" % scene
            chosen_lines = all_lines
        elif parsed_gf["raw_summaries"] or parsed_gf["frame_lines"]:
            parsed = parsed_gf
            source = "logcat_%s_gratisframe.txt" % scene
            chosen_lines = gf_lines
        else:
            parsed = parsed_all
            source = ("logcat_%s_all.txt (filtered GratisFrame log was empty)" % scene
                      if all_lines else "(no logcat)")
            chosen_lines = all_lines

        valid_summaries = parsed["summaries"]
        # The first valid FRAME_SUMMARY is the scene's own animation (e.g. the open one); a later
        # summary in the same window (if the app ever logs the close too) is not reported.
        latest = valid_summaries[0] if valid_summaries else None
        raw_scene_summaries = parsed["raw_summaries"]
        frame_lines = parsed["frame_lines"]

        crash_meta = meta.get("crash_lines") or "0"
        try:
            crash_meta_n = int(crash_meta)
        except ValueError:
            crash_meta_n = 0
        crash_derived = count_app_crash_lines(crash_text, all_text)
        crash = max(crash_meta_n, crash_derived)
        pid_changed = (meta.get("pid_changed") or "").lower() == "yes"
        status = meta.get("status") or "not_run"
        scene_fail = meta.get("fail_reason") or ""
        valid = latest is not None

        if abort_reason:
            scene_ok = False
            scene_reason = "aborted: %s" % abort_reason
        elif status != "ok":
            scene_ok = False
            scene_reason = scene_fail or ("status=%s" % status)
        elif not valid:
            scene_ok = False
            if raw_scene_summaries:
                scene_reason = "invalid FRAME_SUMMARY line (missing/malformed frames/longestMs/averageMs)"
            elif frame_lines:
                scene_reason = ("no FRAME_SUMMARY; app emitted %d FRAME line(s) but no summary"
                                % len(frame_lines))
            else:
                scene_reason = "no FRAME_SUMMARY; app emitted no GratisFrame frame log"
        elif crash > 0:
            scene_ok = False
            scene_reason = "app crash detected (%d crash line(s))" % crash
        elif pid_changed:
            scene_ok = False
            scene_reason = "app process changed/restarted during the scene"
        else:
            scene_ok = True
            scene_reason = ""

        if not scene_ok:
            fail_reasons.append("%s: %s" % (scene, scene_reason))

        raw_display = []
        for line in chosen_lines:
            if re.search(r"\bFRAME(_SUMMARY)?\s", line):
                raw_display.append(line.rstrip())
        if not raw_display:
            # Some devices/tags print only inside a line; keep any line that mentions our tag.
            raw_display = [ln.rstrip() for ln in chosen_lines if "GratisFrame" in ln or "FRAME" in ln]

        scene_data[scene] = {
            "scene": scene,
            "meta": meta,
            "actions": actions,
            "gf_text": gf_text,
            "all_text": all_text,
            "crash_text": crash_text,
            "gfx_text": gfx_text,
            "parsed": parsed,
            "source": source,
            "latest": latest,
            "valid": valid,
            "raw_summaries": raw_scene_summaries,
            "frame_lines": frame_lines,
            "raw_display": raw_display,
            "crash": crash,
            "pid_changed": pid_changed,
            "status": status,
            "scene_ok": scene_ok,
            "scene_reason": scene_reason,
            "gf_lines_count": len(gf_lines),
            "all_lines_count": len(all_lines),
        }

    # The attach step is a prerequisite for the removal scene; include it in the verdict so a crash
    # or failed picker during attach can never be hidden behind "removal not measured".
    attach_meta = read_meta(os.path.join(out_dir, "scene_attach_meta.txt"))
    attach_actions = read_actions(os.path.join(out_dir, "scene_attach_actions.txt"))
    attach_crash_text = read_text(os.path.join(out_dir, "logcat_attach_crash.txt")) or ""
    attach_all_text = read_text(os.path.join(out_dir, "logcat_attach_all.txt")) or ""
    try:
        attach_crash_meta = int(attach_meta.get("crash_lines") or "0")
    except ValueError:
        attach_crash_meta = 0
    attach_crash = max(attach_crash_meta, count_app_crash_lines(attach_crash_text, attach_all_text))
    attach_present = bool(attach_meta) or bool(attach_actions)
    attach_status = attach_meta.get("status") or ("not_run" if not attach_present else "unknown")
    attach_reason = attach_meta.get("fail_reason") or ""
    attach_ok = (attach_present and attach_status == "ok"
                 and attach_meta.get("attached") == "yes" and attach_crash == 0)
    if not attach_ok and not abort_reason:
        why = attach_reason or ("status=%s" % attach_status)
        if attach_crash > 0:
            why = "app crash detected (%d crash line(s))" % attach_crash
        elif not attach_present:
            why = "attach step not recorded"
        fail_reasons.append("attach prerequisite: " + why)
    any_crash = any(d["crash"] > 0 for d in scene_data.values()) or attach_crash > 0

    overall_pass = ((not fail_reasons) and attach_ok
                    and all(d["scene_ok"] for d in scene_data.values()))

    # --- APK metadata ---------------------------------------------------------
    apk_size = None
    apk_sha = None
    if apk and os.path.isfile(apk):
        apk_size = os.path.getsize(apk)
        h = hashlib.sha256()
        with open(apk, "rb") as fh:
            for chunk in iter(lambda: fh.read(1 << 20), b""):
                h.update(chunk)
        apk_sha = h.hexdigest()

    # --- headline -------------------------------------------------------------
    lines = []
    L = lines.append
    L("Gratis frame-timing proof summary")
    L("=" * 78)
    L("RESULT: " + ("PASS" if overall_pass else "FAIL"))
    if abort_reason:
        L("aborted: " + abort_reason)
    for scene in SCENES:
        d = scene_data[scene]
        if d["valid"]:
            kv = d["latest"][1]
            L("%s: longestMs=%s averageMs=%s frames=%s" % (
                scene, kv.get("longestMs"), kv.get("averageMs"), kv.get("frames")))
        else:
            L("%s: NOT MEASURED (%s)" % (scene, d["scene_reason"]))
    L("")
    L("What was measured: the RELEASE (R8-minified, debuggable=false) APK on a freshly booted")
    L("API 33 google_apis x86_64 pixel_6 emulator (1080x2400), animations ON. The app emits")
    L("GratisFrame FRAME / FRAME_SUMMARY lines (tag GratisFrame); the driver parses FRAME_SUMMARY.")
    L("The emulator uses software GPU (-gpu swiftshader_indirect), so absolute ms are emulator")
    L("numbers, not phone numbers; compare the two scenes and watch for the longest frame.")
    L("")

    # --- build / APK / signer / device ---------------------------------------
    L("--- build and release APK ---")
    L("commit tested: %s" % (commit or "unknown"))
    L("release APK: %s" % (apk or "(not given)"))
    if apk_size is not None:
        L("release APK size: %d bytes" % apk_size)
        L("release APK sha256: %s" % apk_sha)
    else:
        L("release APK size: (file not found on the runner)")
        L("release APK sha256: (file not found on the runner)")
    if signer_file and os.path.isfile(signer_file):
        L("")
        L("--- release APK verification (from the workflow) ---")
        for ln in (read_text(signer_file) or "").splitlines():
            L("  " + ln)
    L("")
    L("--- device and environment ---")
    L("device: %s" % (device or "unknown"))
    for key in ("device_model", "device_sdk", "device_abi", "device_fingerprint",
                "wm_size", "wm_density", "emulator_profile", "emulator_image",
                "emulator_gpu", "anim_window", "anim_transition", "anim_animator",
                "install", "adb_root", "image_pushed", "media_indexed"):
        if key in env:
            L("%s: %s" % (key, env[key]))
    if started_epoch:
        try:
            elapsed = time.time() - float(started_epoch)
            L("wall time: %.1f min (%.0f s)" % (elapsed / 60.0, elapsed))
        except (TypeError, ValueError):
            L("wall time: NOT RECORDED (bad --started-epoch)")
    L("")

    # --- scene details ---------------------------------------------------------
    title = {
        "sheet_open": 'SCENE sheet_open -- composer "+" opens the "Add to chat" sheet, then close it',
        "removal": "SCENE removal -- attach one image via the real system photo picker, then tap its X",
    }
    for scene in SCENES:
        d = scene_data[scene]
        L("=" * 78)
        L(title[scene])
        L("=" * 78)
        L("scene status: %s%s" % (d["status"], (" (" + d["meta"].get("fail_reason", "") + ")")
                                   if d["meta"].get("fail_reason") else ""))
        L("measurement: %s" % ("PASS" if (d["scene_ok"] and d["valid"]) else "FAIL - " + d["scene_reason"]))
        if d["actions"]:
            L("actions (the real UI sequence the driver drove, in order):")
            for i, ln in enumerate(d["actions"], 1):
                L("  %02d. %s" % (i, ln))
        else:
            L("actions: (none recorded)")
        for key, label in (
            ("sheet_found", "sheet found"), ("sheet_closed", "sheet closed"),
            ("attached", "attachment attached"), ("removed", "attachment removed"),
            ("after_dump_ok", "UI dump after removal ok"),
            ("attached_after", "attachment present after tap"), ("preview_open", "preview open after tap"),
            ("remove_mode", "remove target mode"), ("remove_target", "remove tap target"),
            ("remove_expected", "tile-relative X centre"), ("tile_bounds", "attachment tile bounds"),
            ("remove_candidate_bounds", "remove clickable node bounds"),
            ("remove_candidate_label", "remove node label"),
            ("picker_package", "photo picker package"), ("picker_item_kind", "picker item match"),
            ("picker_bounds", "picker item bounds"), ("picker_text", "picker item text"),
            ("picker_desc", "picker item content-desc"),
            ("pid_before", "pid before"), ("pid_after", "pid after"),
            ("pid_changed", "pid changed"), ("crash_lines", "crash logcat lines"),
            ("foreground_at_end", "foreground package at end"),
        ):
            if d["meta"].get(key):
                L("%s: %s" % (label, d["meta"][key]))
        L("")
        if d["valid"]:
            kv = d["latest"][1]
            L("FRAME_SUMMARY (parsed, source %s):" % d["source"])
            L("  " + d["latest"][0].strip())
            if len(d["raw_summaries"]) > 1:
                L("  NOTE: %d FRAME_SUMMARY lines were seen for this scene; the first valid one is reported."
                  % len(d["raw_summaries"]))
            L("measured: longestMs=%s averageMs=%s frames=%s" % (
                kv.get("longestMs"), kv.get("averageMs"), kv.get("frames")))
        else:
            if abort_reason:
                L("FRAME_SUMMARY: NOT COLLECTED -- the run aborted (%s) before this scene could be "
                  "measured." % abort_reason)
            elif d["raw_summaries"]:
                L("FRAME_SUMMARY: MALFORMED -- raw line(s) matched scene=%s but lacked usable "
                  "frames/longestMs/averageMs:" % scene)
                for ln, _kv in d["raw_summaries"]:
                    L("  " + ln.strip())
            elif d["frame_lines"]:
                L("FRAME_SUMMARY: ABSENT -- the app emitted %d FRAME line(s) for scene=%s but no "
                  "FRAME_SUMMARY line, so there is no measured longestMs/averageMs/frames."
                  % (len(d["frame_lines"]), scene))
            else:
                L("FRAME_SUMMARY: ABSENT -- the app emitted NO frame log for scene=%s "
                  "(no FRAME / FRAME_SUMMARY GratisFrame line was captured)." % scene)
        L("")
        if d["raw_display"]:
            L("raw GratisFrame logcat (all matching lines, %d; file: %s):" % (
                len(d["raw_display"]), d["source"]))
            for ln in d["raw_display"][:300]:
                L("  " + ln)
            if len(d["raw_display"]) > 300:
                L("  ... (%d more lines in %s)" % (len(d["raw_display"]) - 300, d["source"]))
        else:
            L("raw GratisFrame logcat: (none captured)")
        if not d["valid"]:
            # Include raw logcat evidence in the summary itself when there is no summary.
            L("")
            L("raw logcat tail (last 40 lines of logcat_%s_all.txt; full file is in the artifact):" % scene)
            tail = d["all_text"].splitlines()[-40:]
            if tail:
                for ln in tail:
                    L("  " + ln)
            else:
                L("  (the full logcat file was empty or missing)")
        L("")
        gfx_lines = gfxinfo_stats(d["gfx_text"])
        if gfx_lines:
            L("dumpsys gfxinfo framestats (secondary, whole-window aggregate; raw file gfxinfo_%s.txt):" % scene)
            for ln in gfx_lines:
                L("  " + ln)
        else:
            L("dumpsys gfxinfo framestats: (not captured or no standard stats lines)")
        if d["crash_text"].strip():
            L("")
            L("crash buffer (logcat_%s_crash.txt, app-related lines):" % scene)
            crash_lines = [ln for ln in d["crash_text"].splitlines()
                           if "com.gratis.app" in ln or "FATAL EXCEPTION" in ln]
            for ln in crash_lines[:30]:
                L("  " + ln)
            if not crash_lines:
                L("  (crash buffer had lines, but none named %s)" % APP_PACKAGE)
        L("")

    # --- attach prerequisite ---------------------------------------------------
    L("=" * 78)
    L("ATTACH PREREQUISITE -- one image through the real system photo picker")
    L("=" * 78)
    L("status: %s%s" % (attach_status, (" (" + attach_reason + ")") if attach_reason else ""))
    if attach_present:
        L("attached: %s" % (attach_meta.get("attached") or "unknown"))
        for key, label in (
            ("tap_add", "composer '+' tap"), ("tap_photos", "Photos tap"),
            ("picker_package", "photo picker package"), ("picker_item_kind", "picker item match"),
            ("picker_bounds", "picker item bounds"), ("picker_text", "picker item text"),
            ("picker_desc", "picker item content-desc"), ("picker_confirm", "picker confirm"),
            ("picker_error", "picker error"), ("pid_before", "pid before"),
            ("pid_after", "pid after"), ("pid_changed", "pid changed"),
            ("crash_lines", "crash logcat lines"), ("foreground_at_end", "foreground package at end"),
        ):
            if attach_meta.get(key):
                L("%s: %s" % (label, attach_meta[key]))
        if attach_actions:
            L("actions (the real UI sequence the driver drove, in order):")
            for i, ln in enumerate(attach_actions, 1):
                L("  %02d. %s" % (i, ln))
        if attach_crash_text.strip():
            cl = [ln for ln in attach_crash_text.splitlines()
                  if "com.gratis.app" in ln or "FATAL EXCEPTION" in ln]
            if cl:
                L("crash buffer (logcat_attach_crash.txt, app-related lines):")
                for ln in cl[:20]:
                    L("  " + ln)
    else:
        L("(no attach evidence recorded; the run aborted before the attach step)")
    L("")

    # --- results ---------------------------------------------------------------
    L("=" * 78)
    L("RESULTS")
    L("=" * 78)
    for scene in SCENES:
        d = scene_data[scene]
        if d["valid"]:
            kv = d["latest"][1]
            L("scene=%s: %s longestMs=%s averageMs=%s frames=%s%s" % (
                scene, "PASS" if d["scene_ok"] else "FAIL",
                kv.get("longestMs"), kv.get("averageMs"), kv.get("frames"),
                "" if d["scene_ok"] else (" reason=" + d["scene_reason"])))
        else:
            L("scene=%s: FAIL reason=%s" % (scene, d["scene_reason"]))
    L("attach prerequisite: %s%s" % (
        "PASS" if attach_ok else "FAIL",
        "" if attach_ok else (" reason=" + (attach_reason or ("status=" + attach_status)))))
    L("install: %s" % install_state)
    L("crash: %s" % ("yes" if any_crash else "no"))
    if fail_reasons:
        L("failure reasons:")
        for r in fail_reasons:
            L("  - " + r)
    L("RESULT: " + ("PASS" if overall_pass else "FAIL"))
    L("")
    L("Grading rule: PASS requires install=ok, the attach prerequisite ok, no app crash, and a valid")
    L("FRAME_SUMMARY for BOTH scenes (and no failed UI step). A missing FRAME_SUMMARY is a FAIL,")
    L("never a silent success.")

    text = "\n".join(lines) + "\n"
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "summary.txt"), "w", encoding="utf-8") as fh:
        fh.write(text)
    result_lines = ["PASS" if overall_pass else "FAIL"]
    result_lines.extend("reason: " + r for r in fail_reasons)
    result_lines.append("attach=%s%s" % (
        "PASS" if attach_ok else "FAIL",
        "" if attach_ok else (" reason=" + (attach_reason or ("status=" + attach_status)))))
    for scene in SCENES:
        d = scene_data[scene]
        if d["valid"]:
            kv = d["latest"][1]
            result_lines.append("scene=%s status=%s longestMs=%s averageMs=%s frames=%s" % (
                scene, "PASS" if d["scene_ok"] else "FAIL",
                kv.get("longestMs"), kv.get("averageMs"), kv.get("frames")))
        else:
            result_lines.append("scene=%s status=FAIL reason=%s" % (scene, d["scene_reason"]))
    with open(os.path.join(out_dir, "result.txt"), "w", encoding="utf-8") as fh:
        fh.write("\n".join(result_lines) + "\n")
    if echo:
        sys.stdout.write(text)
        sys.stdout.flush()
    return 0 if overall_pass else 2


def add_summary_filters(p):
    p.add_argument("--out-dir", required=True)
    p.add_argument("--commit", default=None)
    p.add_argument("--apk", default=None)
    p.add_argument("--device", default=None)
    p.add_argument("--env-file", default=None)
    p.add_argument("--signer-file", default=None)
    p.add_argument("--started-epoch", default=None)
    p.add_argument("--abort-reason", default=None)


def cmd_summary(args):
    return build_summary(
        out_dir=args.out_dir,
        commit=args.commit,
        apk=args.apk,
        device=args.device,
        env_file=args.env_file,
        signer_file=args.signer_file,
        started_epoch=args.started_epoch,
        abort_reason=args.abort_reason,
    )


# --------------------------------------------------------------------------- #
# subcommand: make-png
# --------------------------------------------------------------------------- #
def write_probe_png(path, width=320, height=240):
    """Write a small valid PNG (std lib only) to push to /sdcard/Pictures."""
    raw = bytearray()
    for y in range(height):
        raw.append(0)  # filter type 0 for this scanline
        for x in range(width):
            border = x < 18 or y < 18 or x >= width - 18 or y >= height - 18
            if border:
                rgb = (24, 24, 24)
            elif abs((x - 18) - (y - 18)) < 7 or abs((width - 19 - x) - (y - 18)) < 7:
                rgb = (219, 107, 74)  # clay accent
            elif (x // 40 + y // 40) % 2 == 0:
                rgb = (42, 42, 42)
            else:
                rgb = (31, 31, 31)
            raw.extend(rgb)

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
           + chunk(b"IEND", b""))
    parent = os.path.dirname(os.path.abspath(path))
    if parent:
        os.makedirs(parent, exist_ok=True)
    with open(path, "wb") as fh:
        fh.write(png)
    return len(png)


def cmd_make_png(args):
    size = write_probe_png(args.path)
    print("wrote %s (%d bytes, %dx%d)" % (args.path, size, 320, 240))
    return 0


# --------------------------------------------------------------------------- #
# selftest: no emulator needed
# --------------------------------------------------------------------------- #
def _attr(value):
    return (value or "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") \
        .replace('"', "&quot;").replace("\n", "&#10;")


def _node_xml(package, text="", desc="", bounds="[0,0][0,0]", clickable="false",
              cls="android.view.View"):
    return (
        '  <node index="0" text="%s" resource-id="" class="%s" package="%s" '
        'content-desc="%s" checkable="false" checked="false" clickable="%s" enabled="true" '
        'focusable="false" focused="false" scrollable="false" long-clickable="false" '
        'password="false" selected="false" bounds="%s" />'
        % (_attr(text), cls, package, _attr(desc), clickable, bounds)
    )


def _write_ui_xml(path, nodes, w=1080, h=2400):
    xml = ('<?xml version="1.0" encoding="UTF-8" standalone="yes" ?>\n'
           '<hierarchy rotation="0" bounds="[0,0][%d,%d]">\n' % (w, h)
           + "\n".join(nodes) + "\n</hierarchy>\n")
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(xml)


def cmd_selftest(args):
    checks = 0
    with tempfile.TemporaryDirectory(prefix="frame_probe_selftest_") as td:
        # 1) pick the Add button
        xml = os.path.join(td, "add.xml")
        _write_ui_xml(xml, [
            _node_xml(APP_PACKAGE, desc="Add", bounds="[100,2200][200,2300]", clickable="true"),
            _node_xml(APP_PACKAGE, text="Photos", bounds="[379,1472][702,1758]", clickable="true"),
        ])
        ns = argparse.Namespace(package=APP_PACKAGE, exclude_package=[], text=None, desc="Add",
                                text_contains=None, desc_contains=None, label_contains=None,
                                label_in=None, label_regex=None, clickable=False,
                                prefer_clickable=False, size_range=None, min_top_frac=None,
                                max_bottom_frac=None, order="doc", record=None, note=None,
                                quiet=True)
        nodes, sw, sh = load_ui(xml)
        matches = select_nodes(nodes, sw, sh, ns)
        assert matches and center_of(matches[0]) == (150, 2250), "Add pick failed"
        checks += 1

        # 2) remove: exposed clickable node near the known X centre
        xml = os.path.join(td, "remove_node.xml")
        _write_ui_xml(xml, [
            _node_xml(APP_PACKAGE, desc="Attached image", bounds="[44,2100][296,2352]",
                      clickable="true"),
            _node_xml(APP_PACKAGE, bounds="[185,2085][311,2211]", clickable="true"),
        ])
        nodes, sw, sh = load_ui(xml)
        t = compute_remove_target(nodes, sw, sh, APP_PACKAGE, "Attached")
        assert t is not None and t["mode"] == "remove_node", "remove node mode failed: %r" % (t,)
        assert (t["x"], t["y"]) == (248, 2148), "remove node target failed: %r" % (t,)
        checks += 1

        # 3) remove: no exposed X node -> tile geometry (264 px tile, 50 px inset)
        xml = os.path.join(td, "remove_geom.xml")
        _write_ui_xml(xml, [
            _node_xml(APP_PACKAGE, desc="Attached image", bounds="[44,2100][296,2352]",
                      clickable="true"),
        ])
        nodes, sw, sh = load_ui(xml)
        t = compute_remove_target(nodes, sw, sh, APP_PACKAGE, "Attached")
        assert t is not None and t["mode"] == "tile_geometry", "geometry mode failed: %r" % (t,)
        assert (t["x"], t["y"]) == (248, 2148), "geometry target failed: %r" % (t,)
        checks += 1

        # 4) no tile -> None
        xml = os.path.join(td, "notile.xml")
        _write_ui_xml(xml, [_node_xml(APP_PACKAGE, desc="Add", bounds="[100,2200][200,2300]")])
        nodes, sw, sh = load_ui(xml)
        assert compute_remove_target(nodes, sw, sh, APP_PACKAGE, "Attached") is None
        checks += 1

        # 5) parse FRAME and FRAME_SUMMARY lines
        gf = [
            "12-30 12:00:00.000  100  100 I GratisFrame: FRAME scene=sheet_open i=0 dtMs=16.7",
            "12-30 12:00:00.016  100  100 I GratisFrame: FRAME scene=sheet_open i=1 dtMs=8.2",
            "12-30 12:00:00.100  100  100 I GratisFrame: FRAME_SUMMARY scene=sheet_open "
            "frames=2 longestMs=16.7 averageMs=12.5",
        ]
        p = parse_scene_lines(gf, "sheet_open")
        assert len(p["summaries"]) == 1 and len(p["frame_lines"]) == 2, "parse failed: %r" % (p,)
        assert p["summaries"][0][1]["longestMs"] == "16.7"
        assert len(parse_scene_lines(gf, "removal")["summaries"]) == 0
        checks += 1

        # 6) summary PASS when both scenes have a valid FRAME_SUMMARY
        out = os.path.join(td, "out")
        os.makedirs(out)
        with open(os.path.join(out, "env.txt"), "w") as fh:
            fh.write("install=ok\ndevice_model=test\n")
        for scene in SCENES:
            with open(os.path.join(out, "scene_%s_meta.txt" % scene), "w") as fh:
                fh.write("status=ok\npid_before=100\npid_after=100\ncrash_lines=0\n")
            with open(os.path.join(out, "logcat_%s_gratisframe.txt" % scene), "w") as fh:
                fh.write("12-30 12:00:00.000  100  100 I GratisFrame: FRAME scene=%s i=0 dtMs=9.0\n"
                         % scene)
                fh.write("12-30 12:00:00.100  100  100 I GratisFrame: FRAME_SUMMARY "
                         "scene=%s frames=3 longestMs=%s averageMs=6.0\n"
                         % (scene, "16.7" if scene == "sheet_open" else "33.4"))
            with open(os.path.join(out, "logcat_%s_all.txt" % scene), "w") as fh:
                fh.write("12-30 12:00:00.000  100  100 I GratisFrame: FRAME_SUMMARY "
                         "scene=%s frames=3 longestMs=%s averageMs=6.0\n"
                         % (scene, "16.7" if scene == "sheet_open" else "33.4"))
            with open(os.path.join(out, "logcat_%s_crash.txt" % scene), "w") as fh:
                fh.write("")
        with open(os.path.join(out, "scene_attach_meta.txt"), "w") as fh:
            fh.write("status=ok\nattached=yes\npid_before=100\npid_after=100\ncrash_lines=0\n")
        with open(os.path.join(out, "scene_attach_actions.txt"), "w") as fh:
            fh.write("TAP composer '+' at (150,2200)\nTAP 'Photos' at (540,1615)\n")
        with open(os.path.join(out, "logcat_attach_crash.txt"), "w") as fh:
            fh.write("")
        with open(os.path.join(out, "logcat_attach_all.txt"), "w") as fh:
            fh.write("")
        rc = build_summary(out, commit="deadbeef", apk=None, device="selftest device",
                           env_file=os.path.join(out, "env.txt"), echo=False)
        text = read_text(os.path.join(out, "summary.txt"))
        assert rc == 0, "summary should PASS, got %r" % rc
        assert "longestMs=16.7" in text and "longestMs=33.4" in text, "measured values missing"
        assert "RESULT: PASS" in text
        assert read_text(os.path.join(out, "result.txt")).splitlines()[0] == "PASS"
        checks += 1

        # 7) summary FAIL when removal has only FRAME lines (no FRAME_SUMMARY)
        only_frame = ("12-30 12:00:00.000  100  100 I GratisFrame: FRAME scene=removal i=0 dtMs=9.0\n")
        for name in ("logcat_removal_gratisframe.txt", "logcat_removal_all.txt"):
            with open(os.path.join(out, name), "w") as fh:
                fh.write(only_frame)
        rc = build_summary(out, commit="deadbeef", apk=None, device="selftest device",
                           env_file=os.path.join(out, "env.txt"), echo=False)
        text = read_text(os.path.join(out, "summary.txt"))
        assert rc == 2, "summary should FAIL when removal has no FRAME_SUMMARY, got %r" % rc
        assert "FRAME_SUMMARY: ABSENT" in text and "no FRAME_SUMMARY" in text
        assert read_text(os.path.join(out, "result.txt")).splitlines()[0] == "FAIL"
        checks += 1

        # 8) summary FAIL when a scene emitted no GratisFrame line at all
        with open(os.path.join(out, "logcat_removal_gratisframe.txt"), "w") as fh:
            fh.write("")
        with open(os.path.join(out, "logcat_removal_all.txt"), "w") as fh:
            fh.write("12-30 12:00:00.000  100  100 I ActivityManager: unrelated\n")
        rc = build_summary(out, commit="deadbeef", apk=None, device="selftest device",
                           env_file=os.path.join(out, "env.txt"), echo=False)
        text = read_text(os.path.join(out, "summary.txt"))
        assert rc == 2 and "emitted NO frame log" in text, "missing no-frame-log text"
        checks += 1

        # 9) summary FAIL when crash lines are present even with both summaries
        for name in ("logcat_removal_gratisframe.txt", "logcat_removal_all.txt"):
            with open(os.path.join(out, name), "w") as fh:
                fh.write("12-30 12:00:00.100  100  100 I GratisFrame: FRAME_SUMMARY "
                         "scene=removal frames=3 longestMs=33.4 averageMs=6.0\n")
        with open(os.path.join(out, "logcat_removal_crash.txt"), "w") as fh:
            fh.write("12-30 12:00:00.200  100  100 E AndroidRuntime: FATAL EXCEPTION: main\n"
                     "12-30 12:00:00.200  100  100 E AndroidRuntime: Process: com.gratis.app.native\n")
        rc = build_summary(out, commit="deadbeef", apk=None, device="selftest device",
                           env_file=os.path.join(out, "env.txt"), echo=False)
        assert rc == 2 and "app crash detected" in read_text(os.path.join(out, "summary.txt"))
        checks += 1

        # 10) summary FAIL when the attach prerequisite failed, even if both scenes claim PASS
        for name in ("logcat_removal_gratisframe.txt", "logcat_removal_all.txt"):
            with open(os.path.join(out, name), "w") as fh:
                fh.write("12-30 12:00:00.100  100  100 I GratisFrame: FRAME_SUMMARY "
                         "scene=removal frames=3 longestMs=33.4 averageMs=6.0\n")
        with open(os.path.join(out, "logcat_removal_crash.txt"), "w") as fh:
            fh.write("")
        with open(os.path.join(out, "scene_attach_meta.txt"), "w") as fh:
            fh.write("status=failed\nfail_reason=picker_item_not_found\nattached=no\n"
                     "crash_lines=0\n")
        rc = build_summary(out, commit="deadbeef", apk=None, device="selftest device",
                           env_file=os.path.join(out, "env.txt"), echo=False)
        text = read_text(os.path.join(out, "summary.txt"))
        assert rc == 2 and "ATTACH PREREQUISITE" in text and "attach prerequisite: FAIL" in text
        assert "picker_item_not_found" in text
        checks += 1

        # 11) make-png produces a valid PNG
        png = os.path.join(td, "probe.png")
        write_probe_png(png)
        with open(png, "rb") as fh:
            head = fh.read(8)
        assert head == b"\x89PNG\r\n\x1a\n" and os.path.getsize(png) > 100, "bad PNG"
        checks += 1

    print("frame_probe.py selftest: PASS (%d checks)" % checks)
    return 0


# --------------------------------------------------------------------------- #
# main
# --------------------------------------------------------------------------- #
def build_parser():
    parser = argparse.ArgumentParser(
        description="Gratis frame-proof helper: uiautomator pick/remove, GratisFrame parsing, summary.")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p = sub.add_parser("validate", help="validate a uiautomator XML dump")
    p.add_argument("xml")
    p.set_defaults(func=cmd_validate)

    p = sub.add_parser("pick", help="pick one tappable node from a UI dump")
    add_pick_filters(p)
    p.set_defaults(func=cmd_pick)

    p = sub.add_parser("texts", help="list every non-empty text/content-desc line")
    p.add_argument("xml")
    p.add_argument("--package")
    p.set_defaults(func=cmd_texts)

    p = sub.add_parser("remove", help="find the attachment tile's remove X")
    add_remove_filters(p)
    p.set_defaults(func=cmd_remove)

    p = sub.add_parser("has-summary", help="exit 0 when a log has a valid FRAME_SUMMARY for --scene")
    p.add_argument("--scene", required=True)
    p.add_argument("files", nargs="+")
    p.set_defaults(func=cmd_has_summary)

    p = sub.add_parser("summary", help="write summary.txt + result.txt from collected evidence")
    add_summary_filters(p)
    p.set_defaults(func=cmd_summary)

    p = sub.add_parser("make-png", help="write the small PNG pushed for the photo picker")
    p.add_argument("path")
    p.set_defaults(func=cmd_make_png)

    p = sub.add_parser("selftest", help="run the local stdlib selftest")
    p.set_defaults(func=cmd_selftest)

    return parser


def main(argv=None):
    parser = build_parser()
    args = parser.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
