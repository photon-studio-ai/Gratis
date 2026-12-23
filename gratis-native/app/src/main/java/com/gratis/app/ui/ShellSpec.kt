package com.gratis.app.ui

// The drawer-follow motion, taken from the owner's reference recording of the sidebar opening.
//
// MEASURED on study/recordings/b-sidebar-open-close.mp4 (1080x2400 px at 2.7551 px per dp, frames sampled
// at 10 fps): as the drawer slides in, the page behind does not stay still - it recedes and shifts right, so
// the two surfaces move as one gesture. At full open the page is visibly narrower than the screen.
//
// The numbers describe that:
//   DrawerPageShrink  the page's scale at full open, 0.94 = 6 % smaller
//   DrawerPageShiftDp how far right it slides at full open, 12 dp
//
// There is NO duration constant here on purpose: the page is transformed DIRECTLY from the drawer's own
// live offset, which the drawer already animates as it opens and follows exactly while dragging. An extra
// tween on top both lagged behind the drawer and crashed CI when the offset was NaN before layout.
object GratisShellSpec {
    // ---- the drawer-follow motion (see the measurement note above) ----
    const val DrawerPageShrink = 0.06f
    const val DrawerPageShiftDp = 12f

    const val PanelTopDp = 98.36f       // v2: the panel's top edge, y 271 px
    // 2026-12-17, from the owner's two 1080x2400 captures (2.7551 px per dp, same status bar): PanelTopDp
    // above is measured in the PICTURE, status bar included. THIS is the same edge in the space the app
    // lays out in, and the gap it is built from is its own measurement: Claude's header pills end at
    // 87.5 dp and its panel begins at 97.6 dp, a 10.2 dp gap, while ours was 4.0 dp. So the panel starts
    // 6 dp below the 52 dp band instead of flush with it: 52 + 6 = 58 dp. On the device, with those
    // captures' 33.9 dp status bar, the band spans 39.9..91.9 dp and the panel's top edge lands at
    // 39.9 + 58 = 97.9 dp against the reference's 97.6, a 0.3 dp rounding difference. The band stays
    // 52 dp - growing it would move the pills a second time, and their centre is already right.
    // Used for BOTH the panel's fill and the body screens' top padding: a screen that started at 52 dp
    // would paint its own background into the shell-coloured gap above the panel and show a seam.
    const val PanelTopInsetDp = 58f
    const val PanelRadiusDp = 27.6f     // v2: corner circle fit, r = 76 px
    const val HeaderPillDp = 43.9f      // v2: the header's rounded pill buttons are 43.6-44.6 dp
    const val HeaderPillInsetDp = 16.0f // v2: the left pill starts at x 16.0
    // v2-03-chat measures the right-hand group as 237.4..374.9 dp with THREE pills and a 2.5 dp gap
    // (the owner's own newer Claude recording agrees to 0.1 dp). One gap for the whole app, so the two-pill
    // headers keep their spacing too.
    const val HeaderPillGapDp = 2.5f
    // The right-hand pills are ROUNDED SQUARES, not circles: measured on the owner's Claude recording and
    // v2-03-chat, the pill is 123 px wide at the middle but still 53 px wide at its top row, which is a
    // corner radius of (123 - 53) / 2 = 35 px = 12.7 dp. The left hamburger pill IS a true circle.
    const val HeaderPillCornerDp = 12.7f
    // v2-03-chat and the owner's recording both put the chat title's ink at x 73.3 dp, LEFT-aligned next to
    // the hamburger - not centred. List screens keep their centred title, which is what their own references
    // show; only the chat header is left-aligned.
    const val ChatTitleStartDp = 72.0f
    // Leaves room for the three 43.9 dp pills plus their gaps, which start at 237.0 dp.
    const val ChatTitleEndPadDp = 156.0f
    // v2-01: the glyph INSIDE a header pill is 18.1 dp of ink (50 px / 2.7551), and the pill carries no
    // glyph taller than that. ic_private spans y 2..22 of a 24 viewBox plus a 1.5 stroke, so its ink is
    // box * 21.5/24: a 20 dp box paints 17.9 dp (0.2 dp off the reference) and its right edge lands at
    // 362.8 dp against the reference's 363.3. The 24 dp default painted 21.5 and was 3.7 dp too tall.
    const val HeaderMarkDp = 20f

    // ---- U2 + U3: THE EMPTY CHAT'S HEADER (owner's order, 2026-12-22) ---------------------------
    // The owner's px on his 1080x2400 phone (1080 px = 400 dp at 2.7); converted with composerDpFromPx so
    // the rendered px are his. The frame is UNCHANGED: the same 52 dp band and the same 27.6 dp page
    // radius, so the page does not move or change shape when the first message arrives.
    // U2: the left circle is y 121..241 (119 px = 43.3 dp) with two 4 px lines inside it.
    const val TopBarCirclePx = 119f
    // U3: one joined pill, y 121..241: search x 784..906, ghost x 913..1035, a 6 px gap between them,
    // 60 px radius on the two outer ends and 22 px on the two inner corners.
    const val TopBarPillHalvesPx = 122f
    const val TopBarPillGapPx = 6f
    const val TopBarPillOuterRadiusPx = 60f
    const val TopBarPillInnerRadiusPx = 22f
    // The two glyphs are "about 50 px tall" in the owner's words.
    const val TopBarGlyphPx = 50f
    // D (2026-12-23): the glyphs' stroke is the owner's 5 px, round-capped, in the header's white.
    const val TopBarGlyphStrokePx = 5f
}

// Reference 07's long-press action bar, measured in study/measure/chat-menus.md (§2 and §4). Every number
// here cites the measurement it came from. The bar is the ODD ONE OUT in the whole design: 2.3 dp radius
// where every other surface is 11-24 dp, and #424242 where every other surface is #20201E.
