#!/usr/bin/env python3
"""Rasterise the generated Lucide vector drawables into ONE PNG sheet (ROUND 23 PART 5 self-check).

No SVG/vector rasteriser is installed on the device, so this script parses the Android vector XML
(pathData: M/L/H/V/C/S/Q/T/A/Z + relative forms, group translate/scale, stroke/fill) and draws the
strokes with round caps and round joins directly. It is a *preview* of the drawable files (the real
rendering is Android's), good enough to eyeball the set.

Usage:  python3 scripts/render-icon-sheet.py <out.png>
"""
import math
import os
import re
import sys
import xml.etree.ElementTree as ET

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
DRAWABLE = os.path.join(ROOT, "app", "src", "main", "res", "drawable")
ANDROID = "{http://schemas.android.com/apk/res/android}"

ICONS = [
    "ic_search_50", "ic_ghost_50", "ic_menu_two", "ic_close", "ic_back", "ic_chevron_right",
    "ic_check", "ic_camera", "ic_photos", "ic_file", "ic_video", "ic_archive", "ic_web",
    "ic_connectors", "ic_plus", "ic_mic", "ic_send", "ic_stop", "ic_voice", "ic_edit_thin",
    "ic_more_vertical_thin", "ic_search", "ic_chat", "ic_projects", "ic_code", "ic_artifacts",
    "ic_read", "ic_share", "ic_expand", "ic_filter", "ic_arrow_down", "ic_retry",
    "ic_preview_x", "ic_preview_pencil", "ic_preview_share", "ic_preview_fullscreen",
    "ic_preview_play", "ic_preview_pause", "ic_download_48", "ic_thumb_up", "ic_thumb_down",
    "ic_private", "ic_copy", "ic_check", "ic_code_glyph", "ic_preview_check",
    "ic_send_arrow", "ic_stop_square",
]

NUM = r"-?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?"


def tok(d):
    return re.findall(r"[MmLlHhVvCcSsQqTtAaZz]|" + NUM, d)


def arc_points(x0, y0, rx, ry, phi_deg, large, sweep, x, y, n=24):
    if rx == 0 or ry == 0:
        return [(x, y)]
    phi = math.radians(phi_deg)
    dx, dy = (x0 - x) / 2.0, (y0 - y) / 2.0
    c, s = math.cos(phi), math.sin(phi)
    x1 = c * dx + s * dy
    y1 = -s * dx + c * dy
    rx, ry = abs(rx), abs(ry)
    lam = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry)
    if lam > 1:
        rx *= math.sqrt(lam)
        ry *= math.sqrt(lam)
    num = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1
    den = rx * rx * y1 * y1 + ry * ry * x1 * x1
    coef = math.sqrt(max(0.0, num / den)) * (-1 if large == sweep else 1)
    cxp = coef * rx * y1 / ry
    cyp = -coef * ry * x1 / rx
    cx = c * cxp - s * cyp + (x0 + x) / 2.0
    cy = s * cxp + c * cyp + (y0 + y) / 2.0
    def ang(ux, uy, vx, vy):
        dot = ux * vx + uy * vy
        ln = math.hypot(ux, uy) * math.hypot(vx, vy)
        a = math.acos(max(-1.0, min(1.0, dot / ln)))
        return -a if ux * vy - uy * vx < 0 else a
    th1 = ang(1, 0, (x1 - cxp) / rx, (y1 - cyp) / ry)
    dth = ang((x1 - cxp) / rx, (y1 - cyp) / ry, (-x1 - cxp) / rx, (-y1 - cyp) / ry)
    if not sweep and dth > 0:
        dth -= 2 * math.pi
    if sweep and dth < 0:
        dth += 2 * math.pi
    pts = []
    for i in range(1, n + 1):
        t = th1 + dth * i / n
        px, py = cx + rx * math.cos(t), cy + ry * math.sin(t)
        pts.append((c * px - s * py, s * px + c * py))
    return pts


def parse_path(d):
    """Return list of (points, closed) using absolute coordinates."""
    t = tok(d)
    i = 0
    cur = (0.0, 0.0)
    start = (0.0, 0.0)
    subs = []
    pts = []
    closed = False
    cmd = None

    def num():
        nonlocal i
        v = float(t[i])
        i += 1
        return v

    def flush():
        nonlocal pts, closed
        if len(pts) > 1:
            subs.append((pts, closed))
        pts = []
        closed = False

    while i < len(t):
        if re.match(r"[A-Za-z]", t[i]):
            cmd = t[i]
            i += 1
            if cmd in "Zz":
                if pts:
                    pts.append(start)
                closed = True
                flush()
                cur = start
                continue
        if cmd is None:
            break
        rel = cmd.islower()
        c = cmd.upper()
        ox, oy = cur if rel else (0.0, 0.0)
        if c == "M":
            flush()
            cur = (num() + ox, num() + oy)
            start = cur
            pts = [cur]
            cmd = "l" if rel else "L"
        elif c == "L":
            cur = (num() + ox, num() + oy)
            pts.append(cur)
        elif c == "H":
            cur = (num() + ox, cur[1])
            pts.append(cur)
        elif c == "V":
            cur = (cur[0], num() + oy)
            pts.append(cur)
        elif c == "C":
            p1 = (num() + ox, num() + oy)
            p2 = (num() + ox, num() + oy)
            p3 = (num() + ox, num() + oy)
            for k in range(1, 13):
                mt = 1 - k / 12.0
                tt = k / 12.0
                pts.append((
                    mt ** 3 * cur[0] + 3 * mt * mt * tt * p1[0] + 3 * mt * tt * tt * p2[0] + tt ** 3 * p3[0],
                    mt ** 3 * cur[1] + 3 * mt * mt * tt * p1[1] + 3 * mt * tt * tt * p2[1] + tt ** 3 * p3[1]))
            cur = p3
        elif c == "S":
            p2 = (num() + ox, num() + oy)
            p3 = (num() + ox, num() + oy)
            px, py = pts[-1] if pts else cur
            p1 = (2 * px - p2[0] if False else px, py)  # simplified: treat as quadratic start
            for k in range(1, 13):
                mt = 1 - k / 12.0
                tt = k / 12.0
                pts.append((mt * mt * cur[0] + 2 * mt * tt * p2[0] + tt * tt * p3[0],
                            mt * mt * cur[1] + 2 * mt * tt * p2[1] + tt * tt * p3[1]))
            cur = p3
        elif c == "Q":
            p1 = (num() + ox, num() + oy)
            p2 = (num() + ox, num() + oy)
            for k in range(1, 13):
                mt = 1 - k / 12.0
                tt = k / 12.0
                pts.append((mt * mt * cur[0] + 2 * mt * tt * p1[0] + tt * tt * p2[0],
                            mt * mt * cur[1] + 2 * mt * tt * p1[1] + tt * tt * p2[1]))
            cur = p2
        elif c == "T":
            p2 = (num() + ox, num() + oy)
            for k in range(1, 13):
                mt = 1 - k / 12.0
                tt = k / 12.0
                pts.append((mt * mt * cur[0] + 2 * mt * tt * p2[0] + tt * tt * p2[0],
                            mt * mt * cur[1] + 2 * mt * tt * p2[1] + tt * tt * p2[1]))
            cur = p2
        elif c == "A":
            rx, ry, rot, laf, sf = num(), num(), num(), num(), num()
            x, y = num() + ox, num() + oy
            pts.extend(arc_points(cur[0], cur[1], rx, ry, rot, int(laf), int(sf), x, y))
            cur = (x, y)
        else:
            i += 1
    flush()
    return subs


def render_icon(name, size):
    root = ET.parse(os.path.join(DRAWABLE, name + ".xml")).getroot()
    vw = float(root.get(ANDROID + "viewportWidth", "24"))
    vh = float(root.get(ANDROID + "viewportHeight", "24"))
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    sc = size / max(vw, vh)

    def draw_path(p, gscale, gdx, gdy, color, filled):
        for pts, closed in parse_path(p.get(ANDROID + "pathData")):
            pp = [((x * gscale + gdx) * sc, (y * gscale + gdy) * sc) for x, y in pts]
            if len(pp) < 2:
                continue
            if filled:
                dr.polygon(pp, fill=color)
            else:
                sw = float(p.get(ANDROID + "strokeWidth", "2")) * gscale * sc
                w = max(1, int(round(sw)))
                r = sw / 2.0
                for a, b in zip(pp, pp[1:]):
                    dr.line([a, b], fill=color, width=w)
                for x, y in pp:
                    dr.ellipse([x - r, y - r, x + r, y + r], fill=color)

    def walk(node, gscale=1.0, gdx=0.0, gdy=0.0):
        for child in node:
            tag = child.tag.split("}")[-1]
            if tag == "group":
                s = float(child.get(ANDROID + "scaleX", "1"))
                tx = float(child.get(ANDROID + "translateX", "0"))
                ty = float(child.get(ANDROID + "translateY", "0"))
                walk(child, gscale * s, gdx + tx, gdy + ty)
            elif tag == "path":
                fc = child.get(ANDROID + "fillColor", "@android:color/transparent")
                filled = fc not in ("@android:color/transparent", "#00000000")
                draw_path(child, gscale, gdx, gdy, (0, 0, 0, 255), filled)

    walk(root)
    return img


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "..", "final-apk", "icons-round23.png")
    cols = 8
    cell = 96
    pad = 18
    rows = (len(ICONS) + cols - 1) // cols
    sheet = Image.new("RGB", (cols * cell, rows * (cell + 26) + 12), (24, 24, 24))
    dr = ImageDraw.Draw(sheet)
    for idx, name in enumerate(ICONS):
        r, c = divmod(idx, cols)
        x = c * cell + (cell - 64) // 2
        y = r * (cell + 26) + pad
        ic = render_icon(name, 64)
        tint = Image.new("RGBA", ic.size, (236, 236, 236, 255))
        sheet.paste(tint, (x, y), ic)
        dr.text((c * cell + 6, r * (cell + 26) + cell), name[3:], fill=(150, 150, 150))
    os.makedirs(os.path.dirname(out), exist_ok=True)
    sheet.save(out)
    print("wrote", out, sheet.size)


if __name__ == "__main__":
    main()
