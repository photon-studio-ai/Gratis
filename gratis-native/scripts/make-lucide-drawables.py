#!/usr/bin/env python3
"""Generate the Gratis Android icon drawables from the Lucide sources (ISC licence).

ROUND 23 PART 5 (owner, 2026-01-02): "Use Lucide icons (ISC licence, add the licence note) as vector
drawables: round caps, round joins, same stroke width everywhere, anti-aliased. No hand-drawn jagged
paths. Apply to: top bar, bottom bar, composer, Add to chat sheet, file and video previews, image
preview."

Source of truth: lucide-src/*.svg  (lucide-static 1.79.0, ISC — see app/src/main/assets/licenses/
lucide-ISC.txt and lucide-src/VERSION.txt). Every generated drawable keeps Lucide's own 24 x 24 grid,
stroke width 2, round caps and round joins — one stroke, one grid, one style for the whole app —
tinted at each call site.

Usage:  python3 scripts/make-lucide-drawables.py
"""
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
SRC = os.path.join(ROOT, "lucide-src")
OUT = os.path.join(ROOT, "app", "src", "main", "res", "drawable")

# our drawable name -> lucide svg name
MAP = {
    "ic_search": "search",
    "ic_camera": "camera",
    "ic_photos": "image",
    "ic_file": "file",
    "ic_archive": "archive",
    "ic_web": "globe",
    "ic_close": "x",
    "ic_back": "chevron-left",
    "ic_chevron_right": "chevron-right",
    "ic_chat": "message-circle",
    "ic_projects": "folder",
    "ic_code": "code-xml",
    "ic_artifacts": "copy",
    "ic_plus": "plus",
    "ic_plus_thin": "plus",
    "ic_mic": "mic",
    "ic_send": "arrow-up",
    "ic_stop": "square",
    "ic_stop_outline": "square",
    "ic_voice": "audio-lines",
    "ic_edit": "square-pen",
    "ic_edit_thin": "square-pen",
    "ic_more_vertical": "ellipsis-vertical",
    "ic_more_vertical_thin": "ellipsis-vertical",
    "ic_expand": "maximize-2",
    "ic_read": "volume-2",
    "ic_share": "upload",
    "ic_arrow_down": "arrow-down",
    "ic_thumb_up": "thumbs-up",
    "ic_thumb_down": "thumbs-down",
    "ic_retry": "rotate-cw",
    "ic_filter": "filter",
    "ic_check": "check",
    "ic_video": "video",
    "ic_connectors": "plug",
    "ic_private": "eye-off",
    "ic_text_icon": "text",
}

NUM = r"-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?"

import math


def _tok(d):
    return re.findall(r"[MmLlHhVvCcSsQqTtAaZz]|" + NUM, d)


def _cubic(p0, p1, p2, p3, t):
    mt = 1 - t
    return (mt ** 3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t ** 3 * p3[0],
            mt ** 3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t ** 3 * p3[1])


def _quad(p0, p1, p2, t):
    mt = 1 - t
    return (mt * mt * p0[0] + 2 * mt * t * p1[0] + t * t * p2[0],
            mt * mt * p0[1] + 2 * mt * t * p1[1] + t * t * p2[1])


def path_bbox(d):
    """Ink bbox of an SVG path (curve samples; arcs sampled at their endpoints + quarter points)."""
    toks = _tok(d)
    i = 0
    cur = (0.0, 0.0)
    start = (0.0, 0.0)
    pts = []
    cmd = None
    prev_ctrl = None
    while i < len(toks):
        t = toks[i]
        if re.match(r"[A-Za-z]", t):
            cmd = t
            i += 1
            if cmd in "Zz":
                cur = start
                continue
        if cmd is None:
            break

        def num():
            nonlocal i
            v = float(toks[i])
            i += 1
            return v

        rel = cmd.islower()
        c = cmd.upper()
        ox, oy = cur if rel else (0.0, 0.0)
        if c == "M":
            x, y = num() + ox, num() + oy
            cur = (x, y); start = cur; pts.append(cur)
            cmd = "l" if rel else "L"
            prev_ctrl = None
        elif c == "L":
            x, y = num() + ox, num() + oy
            cur = (x, y); pts.append(cur); prev_ctrl = None
        elif c == "H":
            x = num() + ox
            cur = (x, cur[1]); pts.append(cur); prev_ctrl = None
        elif c == "V":
            y = num() + oy
            cur = (cur[0], y); pts.append(cur); prev_ctrl = None
        elif c in ("C", "S"):
            if c == "C":
                p1 = (num() + ox, num() + oy)
            else:
                p1 = (2 * cur[0] - prev_ctrl[0], 2 * cur[1] - prev_ctrl[1]) if prev_ctrl else cur
            p2 = (num() + ox, num() + oy)
            p3 = (num() + ox, num() + oy)
            for k in range(1, 13):
                pts.append(_cubic(cur, p1, p2, p3, k / 12.0))
            prev_ctrl = p2
            cur = p3
        elif c in ("Q", "T"):
            if c == "Q":
                p1 = (num() + ox, num() + oy)
            else:
                p1 = (2 * cur[0] - prev_ctrl[0], 2 * cur[1] - prev_ctrl[1]) if prev_ctrl else cur
            p2 = (num() + ox, num() + oy)
            for k in range(1, 13):
                pts.append(_quad(cur, p1, p2, k / 12.0))
            prev_ctrl = p1
            cur = p2
        elif c == "A":
            rx, ry, rot, laf, sf = num(), num(), num(), num(), num()
            x, y = num() + ox, num() + oy
            # conservative: include the endpoint and a box of +-max(rx,ry) around the midpoint
            mx, my = (cur[0] + x) / 2.0, (cur[1] + y) / 2.0
            r = max(rx, ry)
            pts.extend([(x, y), (mx - r, my - r), (mx + r, my + r)])
            cur = (x, y); prev_ctrl = None
        else:
            i += 1
    xs = [p[0] for p in pts] or [0.0]
    ys = [p[1] for p in pts] or [0.0]
    return min(xs), min(ys), max(xs), max(ys)


def normalised_xml(parts, stroke=2.0, filled=False):
    boxes = [path_bbox(d) for d in parts]
    x0 = min(b[0] for b in boxes); y0 = min(b[1] for b in boxes)
    x1 = max(b[2] for b in boxes); y1 = max(b[3] for b in boxes)
    pad = 0.0 if filled else stroke / 2.0
    x0 -= pad; y0 -= pad; x1 += pad; y1 += pad
    w = x1 - x0; h = y1 - y0
    sc = 24.0 / max(w, h)
    tx = (24.0 - w * sc) / 2.0 - x0 * sc
    ty = (24.0 - h * sc) / 2.0 - y0 * sc
    body = '    <group android:translateX="%s" android:translateY="%s" android:scaleX="%s" android:scaleY="%s">\n' % (
        fmt(tx), fmt(ty), fmt(sc), fmt(sc))
    for d in parts:
        if filled:
            body += '        <path android:fillColor="#FF000000" android:pathData="%s" />\n' % d
        else:
            body += ('        <path android:fillColor="@android:color/transparent" android:strokeColor="#FF000000"\n'
                     '            android:strokeWidth="%s" android:strokeLineCap="round" android:strokeLineJoin="round"\n'
                     '            android:pathData="%s" />\n') % (fmt(stroke), d)
    body += '    </group>\n'
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Generated from Lucide (lucide-static 1.79.0, ISC licence - app/src/main/assets/licenses/\n'
            '     lucide-ISC.txt) by scripts/make-lucide-drawables.py. Normalised: the visible ink fills the\n'
            '     24 unit viewport, so a box of N px shows an N px icon. Stroke 2 (round caps/joins). -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="24dp"\n    android:height="24dp"\n'
            '    android:viewportWidth="24"\n    android:viewportHeight="24">\n' + body + '</vector>\n')


NORMALISED = {
    "ic_preview_x": ("x", False),
    "ic_preview_pencil": ("pencil", False),
    "ic_preview_share": ("upload", False),
    "ic_preview_fullscreen": ("maximize-2", False),
    "ic_preview_play": ("play", True),
    "ic_preview_pause": ("pause", True),
}


def fmt(v):
    s = ("%.3f" % v).rstrip("0").rstrip(".")
    return s if s not in ("", "-0") else "0"


def shapes_to_path(svg_text):
    parts = []
    for m in re.finditer(r"<path\b([^>]*)/?>", svg_text):
        d = re.search(r'\bd="([^"]+)"', m.group(1))
        if d:
            parts.append(d.group(1).strip())
    for m in re.finditer(r"<circle\b([^>]*)/?>", svg_text):
        a = m.group(1)
        cx = float(re.search(r'cx="(%s)"' % NUM, a).group(1))
        cy = float(re.search(r'cy="(%s)"' % NUM, a).group(1))
        r = float(re.search(r'\br="(%s)"' % NUM, a).group(1))
        parts.append("M%s,%s a%s,%s 0 1,0 %s,0 a%s,%s 0 1,0 %s,0 Z" % (
            fmt(cx - r), fmt(cy), fmt(r), fmt(r), fmt(2 * r), fmt(r), fmt(r), fmt(-2 * r)))
    for m in re.finditer(r"<line\b([^>]*)/?>", svg_text):
        a = m.group(1)
        x1 = float(re.search(r'x1="(%s)"' % NUM, a).group(1))
        y1 = float(re.search(r'y1="(%s)"' % NUM, a).group(1))
        x2 = float(re.search(r'x2="(%s)"' % NUM, a).group(1))
        y2 = float(re.search(r'y2="(%s)"' % NUM, a).group(1))
        parts.append("M%s,%s L%s,%s" % (fmt(x1), fmt(y1), fmt(x2), fmt(y2)))
    for m in re.finditer(r"<polyline\b([^>]*)/?>", svg_text):
        a = m.group(1)
        pts = [float(x) for x in re.findall(NUM, re.search(r'points="([^"]+)"', a).group(1))]
        d = "M%s,%s" % (fmt(pts[0]), fmt(pts[1]))
        for i in range(2, len(pts) - 1, 2):
            d += " L%s,%s" % (fmt(pts[i]), fmt(pts[i + 1]))
        parts.append(d)
    for m in re.finditer(r"<polygon\b([^>]*)/?>", svg_text):
        a = m.group(1)
        pts = [float(x) for x in re.findall(NUM, re.search(r'points="([^"]+)"', a).group(1))]
        d = "M%s,%s" % (fmt(pts[0]), fmt(pts[1]))
        for i in range(2, len(pts) - 1, 2):
            d += " L%s,%s" % (fmt(pts[i]), fmt(pts[i + 1]))
        parts.append(d + " Z")
    for m in re.finditer(r"<rect\b([^>]*)/?>", svg_text):
        a = m.group(1)
        x = float(re.search(r'\bx="(%s)"' % NUM, a).group(1))
        y = float(re.search(r'\by="(%s)"' % NUM, a).group(1))
        w = float(re.search(r'\bwidth="(%s)"' % NUM, a).group(1))
        h = float(re.search(r'\bheight="(%s)"' % NUM, a).group(1))
        rx_m = re.search(r'\brx="(%s)"' % NUM, a)
        rx = float(rx_m.group(1)) if rx_m else 0.0
        if rx > 0:
            parts.append(
                "M%s,%s h%s a%s,%s 0 0,1 %s,%s v%s a%s,%s 0 0,1 %s,%s h%s a%s,%s 0 0,1 %s,%s v%s a%s,%s 0 0,1 %s,%s Z" % (
                    fmt(x + rx), fmt(y), fmt(w - 2 * rx), fmt(rx), fmt(rx), fmt(rx), fmt(rx),
                    fmt(h - 2 * rx), fmt(rx), fmt(rx), fmt(-rx), fmt(rx), fmt(-(w - 2 * rx)),
                    fmt(rx), fmt(rx), fmt(-rx), fmt(-rx), fmt(-(h - 2 * rx)), fmt(rx), fmt(rx),
                    fmt(rx), fmt(-rx)))
        else:
            parts.append("M%s,%s h%s v%s h%s Z" % (fmt(x), fmt(y), fmt(w), fmt(h), fmt(-w)))
    return parts


def _paths_xml(parts, stroke, indent):
    out = []
    for d in parts:
        out.append(
            indent + '<path\n'
            + indent + '    android:fillColor="@android:color/transparent"\n'
            + indent + '    android:strokeColor="#FF000000"\n'
            + indent + '    android:strokeWidth="%s"\n' % fmt(stroke)
            + indent + '    android:strokeLineCap="round"\n'
            + indent + '    android:strokeLineJoin="round"\n'
            + indent + '    android:pathData="%s" />\n' % d
        )
    return "".join(out)


def drawable_xml(name, parts, stroke=2.0):
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- Generated from Lucide (lucide-static 1.79.0, ISC licence - see app/src/main/assets/licenses/\n'
        '     lucide-ISC.txt) by scripts/make-lucide-drawables.py. 24 unit grid, stroke 2, round caps and\n'
        '     joins: one stroke and one style everywhere; tinted at the call site. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="24dp"\n'
        '    android:height="24dp"\n'
        '    android:viewportWidth="24"\n'
        '    android:viewportHeight="24">\n'
        + _paths_xml(parts, stroke, '    ') + '</vector>\n'
    )


def main():
    missing = []
    count = 0
    for ours, lucide in MAP.items():
        src = os.path.join(SRC, lucide + ".svg")
        if not os.path.exists(src):
            missing.append((ours, lucide))
            continue
        svg = open(src, encoding="utf-8").read()
        data = shapes_to_path(svg)
        if not data:
            missing.append((ours, lucide + " (no shapes)"))
            continue
        open(os.path.join(OUT, ours + ".xml"), "w", encoding="utf-8").write(drawable_xml(ours, data))
        count += 1
    for ours, (lucide, filled) in NORMALISED.items():
        src = os.path.join(SRC, lucide + ".svg")
        if not os.path.exists(src):
            missing.append((ours, lucide))
            continue
        data = shapes_to_path(open(src, encoding="utf-8").read())
        if not data:
            missing.append((ours, lucide + " (no shapes)"))
            continue
        open(os.path.join(OUT, ours + ".xml"), "w", encoding="utf-8").write(normalised_xml(data, filled=filled))
        count += 1
    print("wrote %d Lucide drawables" % count)
    if missing:
        for ours, lucide in missing:
            print("MISSING source for %s: %s" % (ours, lucide))
        sys.exit(1)


if __name__ == "__main__":
    main()
