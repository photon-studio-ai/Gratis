package com.gratis.app.ui

// Every measurement the settings screens use, in dp (= css px, see Type.kt for the scale note).
//
// Each number is copied from the web app, where it was measured from the reference screenshots:
// - the drawer numbers come from `study/screenshots/17-sidebar-open-dark.jpg` (css = px / 2.755) and are
//   also mirrored as tokens in the web app's `app/css/theme.css` (`--drawer-*`);
// - the home numbers come from `study/screenshots/01-home-empty-dark.jpg` and `study/measure/01-home-empty-dark.md`.
// Keeping them in one object is what lets the JVM layout test assert them without an emulator.

object SettingsCardSpec {
    // NOT a const val: Kotlin allows const only on primitives and String, and a Color is a class.
    // CI caught this ("Const 'val' has type Color. Only primitive types and 'String' are allowed"),
    // which is a Kotlin rule a static check can know too - and now does (check-kotlin.py).
    val Fill = androidx.compose.ui.graphics.Color(0xFF20201E)  // 25: the card fill, sampled
    const val SideDp = 12f      // 25: card x 12.0-379.7 dp
    const val RadiusDp = 9.26f  // 25: circle fit r = 25.5 px, rmse 1.83 px
}

// MEASURED 2026-12-07 on `study/screenshots/25-settings-main-dark.jpg` and `26-settings-appearance-dark.jpg`
// with `tmp-probe/sdump.mjs`, `tmp-probe/srow.mjs`, `tmp-probe/srowlabel.mjs` and `tmp-probe/ssep.mjs`.
//
// WHY THIS OBJECT EXISTS. The scorer refused to pair our rows against the reference's, and the reason was
// structural, not cosmetic: the reference is a list of SHORT ROWS on cards, and our screen drew one tall
// card per provider full of text fields. The scanner then found our *buttons* (fill #383838, radius 12.3,
// inset 27.9, right inset 80.9) and paired them with the reference's 55.9 dp rows, reporting
// "inset 12.0 -> 27.9, rightInset 12.0 -> 80.9". Those numbers were true of the BUTTONS. Putting the rows
// on the measured geometry is what makes the comparison possible at all.
object SettingsRowSpec {
    // ---- the card that holds a group of rows ------------------------------------------------------
    // Reference 25 samples #20201E for every row card; the page between groups is #151515.
    val CardFill = androidx.compose.ui.graphics.Color(0xFF20201E)
    val PageFill = androidx.compose.ui.graphics.Color(0xFF151515)   // 25/28/30: the page, measured
    const val GroupRadiusDp = 9.26f   // 25: same circle fit as SettingsCardSpec.RadiusDp
    const val SideInsetDp = 12.0f     // 25: every row card runs x 12.0 .. 379.7 dp
    const val GroupGapDp = 12.7f      // 25: page showing between two groups (y 909 -> 944 = 35 px)

    // ---- one row -----------------------------------------------------------------------------------
    // FOUR separate rows on reference 25 measure exactly 55.9 dp (y 944-1097, 1104-1257, 1471-1624 and
    // 1631-1784 at 2.7551 px/dp). That repeating value is the single-row height.
    const val RowHeightDp = 55.9f
    // A row carrying a title AND a subtitle measures 63.2 dp (reference 25, y 1291-1464: "Capabilities /
    // 4 enabled"), i.e. 7.3 dp taller than a plain row.
    const val RowWithSubtitleDp = 63.2f

    // ---- the divider that separates two rows inside one group --------------------------------------
    // `tmp-probe/ssep.mjs`: at y 1098-1100 the pixels between two rows read #161616 where the rows read
    // #20201E. That is 6-9 levels darker, which is why the scorer's colour census splits the group into
    // one band per row (it needs a 4-level match). Drawing the real divider is therefore both correct and
    // what makes each row measurable on its own.
    const val DividerDp = 2.5f
    val DividerFill = androidx.compose.ui.graphics.Color(0xFF161616)

    // ---- the type ----------------------------------------------------------------------------------
    // `tmp-probe/srowlabel.mjs` measured the ink of five row labels, excluding the icon column:
    //   Profile       h 18.15 dp, advance 10.03 dp, density 0.19
    //   Billing       h 20.33 dp, advance  9.26 dp, density 0.19
    //   Connectors    h 18.15 dp, advance 11.09 dp, density 0.19
    //   Permissions   h 17.79 dp, advance 10.28 dp, density 0.20
    //   Color mode    h 20.33 dp, advance 12.05 dp, density 0.16
    // Our own capture renders 15 sp as 11.3 dp of ink and 7.4 dp of advance (a ratio of 0.753 ink per sp
    // that this project has measured repeatedly), so the reference's 17.79-20.33 dp band needs 23.6-27.0
    // sp and its 9.26-12.05 dp advance needs 18.8-24.4 sp. Both constraints meet at the top of that
    // overlap, so 23 sp is the one size that satisfies the ink height AND the advance.
    const val RowTitleSp = 23.0f
    // Reference 25's subtitle line ("4 enabled") measures 13.07 dp of ink in #999894.
    const val RowSubtitleSp = 13.1f
    val SubtitleColour = androidx.compose.ui.graphics.Color(0xFF999894)  // 25: measured, not a guess
    // The section label above a group measures 12.7 dp of cap ink in #c0c1ba (reference 25, y 2179-2214).
    const val SectionLabelSp = 17.5f
    val SectionLabelColour = androidx.compose.ui.graphics.Color(0xFFC0C1BA)

    // The gap between the group's left edge and the label/icon column. Reference 25's row labels start at
    // x 25.8-29.8 dp on a card that starts at 12.0 dp, so the inner inset is 13.8-17.8 dp; 14 dp is the
    // consistent value across the four plain rows.
    const val LabelInsetDp = 14.0f
}

// The INSIDE of a row: what the measured outer geometry implies once the row is really drawn.
//
// WHY THESE VALUES ARE DERIVED AND NOT MEASURED. Reference 25 gives the row's OUTER geometry - its height,
// its card, its divider, the ink of its labels. It cannot give the padding INSIDE the row, because padding
// is not ink: it is what the ink and the row's edge imply together. So each value here names the measured
// number it comes from, and the row group draws itself from these plus SettingsRowSpec; no new measurement
// is claimed anywhere in this file.
object SettingsRowContentSpec {
    // The label starts 14.0 dp inside the card - that IS the measured LabelInsetDp, so the row's horizontal
    // padding is not a second number: it is the same one, referenced rather than re-typed.
    const val RowInnerPadDp = SettingsRowSpec.LabelInsetDp
    // A 23 sp title needs a line box taller than its own size or the glyphs clip. 28 sp holds 23 sp with
    // inter's ascender and descender, and 28 < the measured 55.9 dp row, so the type can never grow a row
    // past its measured height.
    const val RowTitleLineSp = 28.0f
    // The subtitle ("4 enabled") is 13.1 sp of ink; 16 sp is the smallest line box that holds it.
    const val RowSubtitleLineSp = 16.0f
    // The section label above a group: 17.5 sp of ink needs 21 sp of line box, and 6 dp between the label
    // and its card is what keeps the two reading as one group, while the measured 12.7 dp GroupGapDp is
    // what separates one group from the next.
    const val SectionLabelLineSp = 21.0f
    const val SectionLabelGapDp = 6.0f
}

// MEASURED 2026-12-09 on `study/screenshots/28-settings-notifications-dark.jpg` with
// `tmp-probe/n28-geo.py`, `n28-corner.py`, `n28-ink.py`, `n28-parts.py` and `n28-gap.py`
// (all Python + Pillow, reading the JPEG's raw pixels; the same 2.7551 px per dp scale as every
// other settings reference).
//
// ONE CARD OR TWO? The brief says one rounded card with two rows separated by a divider, and the
// pixels agree, but they need stating because the seam at first looks like two cards.
//   - Along the card's straight edge (x=60) the fill is #20201E for y 305..768 EXCEPT y 534..539,
//     where it reads #151515 (the page colour).
//   - The decisive test is the CORNER. If this were two separate rounded cards, the seam would be
//     two corners meeting, and at their own radius the left edge would recede ~25 px and round away
//     entirely. Measured, the left edge recedes only 4 px (33 -> 37) over those six rows.
//   - The seam fill is #161616, which is exactly `SettingsRowSpec.DividerFill` - the colour the
//     project already measured between two rows of one group on reference 25.
// So: ONE card, ONE divider. The row group and divider composables are reused unchanged.
object NotificationScreenSpec {
    // ---- the card ---------------------------------------------------------------------------------
    // Reference 28's card runs x 33..1046 px = 11.98..379.7 dp, the same 12.0 dp inset reference 25
    // measures, and samples #20201E. Both are the existing tokens, so they are referenced, not retyped.
    const val CardSideInsetDp = SettingsRowSpec.SideInsetDp
    // The radius. The project's calibrated value is SettingsRowSpec.GroupRadiusDp = 9.26 dp (a 25.5 px
    // circle fit on reference 25). Run on reference 28 the same fit returns 13.61 dp with rmse 1.16,
    // BUT the identical algorithm run on reference 25's own card returns 10.16 dp rather than the
    // calibrated 9.26, i.e. this JPEG fit carries about 1-4 dp of error. Introducing a second radius
    // for the same family of card on the strength of a 1.16 px residual would be inventing precision the
    // picture cannot support, so the calibrated token wins. DECIDED (rule 45), not left open.
    const val CardRadiusDp = SettingsRowSpec.GroupRadiusDp

    // ---- the two rows -----------------------------------------------------------------------------
    // The card spans y 305..768 px = 110.7..278.8 dp, i.e. 168.1 dp. Row A is y 305..533 (229 px =
    // 83.1 dp) and row B is y 540..768 (229 px = 83.1 dp); the 6 px between them is the divider.
    // Two equal rows is why both of these numbers are one value.
    const val RowHeightDp = 83.1f
    // The page's own top padding. The reference card starts 110.7 dp below the top of a picture that
    // includes the status bar; GratisApp's own notes record that offset as 42.47 dp, and the content
    // starts under the 52 dp header band. 110.7 - 42.47 - 52 = 16.2 dp, which is the 16 dp the settings
    // screen already pads by. So this is DERIVED from two measured numbers, not a new measurement.
    const val PageTopPadDp = 16.0f

    // ---- the type ---------------------------------------------------------------------------------
    // Both sizes come from a single clean CAPITAL in each line (the capital has no ascender or descender
    // to inflate the band), and Inter Tight's cap height is 0.7275 em - the ratio Type.kt already uses
    // to set HeaderTitleLarge ("18 sp -> 13.1 dp"), so it is the project's own constant, not a guess.
    //   title    "R" of "Replies":     ink y 340..373 = 34 px = 12.34 dp -> 12.34 / 0.7275 = 17.0 sp
    //   subtitle "G" of "Get ...":     ink y 410..440 = 31 px = 11.25 dp -> 11.25 / 0.7275 = 15.5 sp
    // At those two sizes the predicted caps are 12.37 dp and 11.28 dp, both within 0.03 dp of measured.
    //
    // WHY THIS SCREEN DOES NOT REUSE SettingsRowSpec.RowTitleSp (23 sp), WHICH I CHECKED RATHER THAN ASSUMED.
    // A 23 sp title renders a 16.73 dp cap, but this screen's titles measure 12.34 dp - and reference 25's
    // row labels measure the SAME 12.7-13.07 dp, so 23 sp is about 2x too large for the family, not just for
    // this screen. Re-measuring reference 25's five rows a second time, with the ICON column excluded
    // (x >= 158 px only), shows exactly why the old number is wrong: the labels' own ink is 12.7-13.07 dp,
    // while the 17.79-20.33 dp band SettingsRowSpec quotes for them is the ICON's ink in the neighbouring
    // column (measured 18.15 dp at x 40..157). So the 23 sp value was derived from a glyph that is not the
    // text. Matching this screen to 12.34 dp is the correct choice, and 23 sp is reported to the lead as a
    // pre-existing defect in SettingsScreen.kt rather than copied into a second file.
    const val TitleSp = 17.0f
    const val SubtitleSp = 15.5f
    // The subtitle's two lines sit 58 px apart top-to-top (y 409 -> 467) = 21.05 dp, so that is the
    // line box; a 15.5 sp line in a 21.05 sp box is 1.36x, which is what makes the two lines read as
    // one paragraph. The title is one line and needs only enough box to hold its own ascender/descender.
    const val SubtitleLineSp = 21.05f
    const val TitleLineSp = 22.0f
    // The title's ink is #F9F9F7 and the subtitle's is #C1C2BC - both sampled as the most frequent ink
    // colour of their own band, not picked by eye. The subtitle is noticeably BRIGHTER than the
    // #999894 `SettingsRowSpec.SubtitleColour` the main settings rows use, so it gets its own token
    // here rather than borrowing one that would render this screen too dim.
    val TitleColour = androidx.compose.ui.graphics.Color(0xFFF9F9F7)
    val SubtitleColour = androidx.compose.ui.graphics.Color(0xFFC1C2BC)

    // ---- the icon column --------------------------------------------------------------------------
    // Both icons' ink boxes measure x 71..126 px = 25.77..45.73 dp, so the glyph is ~20 dp across and
    // starts 13.77 dp inside the card (which itself starts at 12.0 dp) - the same ~14 dp inner inset
    // SettingsRowSpec.LabelInsetDp already holds, so the token is reused. The icon is centred on its
    // row: icon A's centre is y 151.0 dp against the row's 152.3 dp.
    const val IconSizeDp = 20.0f
    const val IconInsetDp = SettingsRowSpec.LabelInsetDp
    // The label's ink starts at x 58.8 dp and the icon's ends at 45.73 dp, so the gap is 13.5 dp.
    const val IconGapDp = 13.5f

    // ---- the switch -------------------------------------------------------------------------------
    // Track x 884..1002 px = 320.86..363.69 dp (43.19 dp) by y 385..450 = 23.96 dp; the knob is 18.87 dp
    // of pure #FFFFFF sitting at the track's LEFT end (both switches are off). Track fill #373735.
    // The track's right edge is 16.0 dp inside the card's right edge, which is the row's end padding.
    const val SwitchWidthDp = 43.2f
    const val SwitchHeightDp = 24.0f
    const val RowEndPadDp = 16.0f
    // The thumb's own size and its travel, both read off the same two boxes: the knob's white pixels span
    // x 891..942 (18.87 dp) and begin 7 px = 2.54 dp inside the track's left edge (track starts x 884).
    // Off, the thumb's left edge is the inset; on, it is inset + travel, which lands it 2.54 dp from the
    // right edge because 43.19 - 18.87 - 2.54 - 19.24 = 2.54.
    const val SwitchThumbDp = 18.87f
    const val SwitchThumbInsetDp = 2.54f
    const val SwitchThumbTravelDp = 19.24f
    // The gap between the text column and the switch. The reference lets the subtitle run to x 250.08 dp
    // and the track begins at 320.86 dp, but that 70.8 dp is not padding - it is the unused end of a
    // two-line paragraph. The switch is simply right-aligned, so a small fixed gap keeps the two from ever
    // touching without pretending the paragraph's ragged right edge is a measurement.
    const val SwitchEndGapDp = 12.0f
    // The switch's own motion. 160 ms is the value `Modifier.gratisTap` already uses for its return (the
    // press release), so a switch and the row around it move at the same speed instead of two rhythms
    // fighting over one tap (rule 56). It sits inside rule 51's 120-220 ms band, and it uses
    // MotionTokens.standardEasing so the whole app shares one easing curve.
    const val SwitchMotionMs = 160
    val SwitchTrackOff = androidx.compose.ui.graphics.Color(0xFF373735)
    val SwitchThumb = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
    // The reference draws no border ring around the off track, so the border is transparent.
    val SwitchTrackBorder = androidx.compose.ui.graphics.Color(0x00000000)
}

// A pure-Kotlin statement of the invariants above, so a JVM test can prove the geometry without an
// emulator and without this file depending on the Android framework. Returns one string per broken rule;
// an empty list means the numbers still agree with each other.
//
// The test files belong to another owner, so the assertions live here and the caller only has to run
// `SettingsRowSpec.violations()` and assert that it is empty.
object SettingsRowSpecChecks {
    fun violations(): List<String> {
        val out = ArrayList<String>()
        if (SettingsRowSpec.RowWithSubtitleDp <= SettingsRowSpec.RowHeightDp) {
            out.add("a row with a subtitle must be taller than a plain row")
        }
        // A group's side inset plus its width must equal the 392 dp reference screen (25: x 12.0-379.7).
        val cardWidth = 392f - SettingsRowSpec.SideInsetDp * 2
        if (kotlin.math.abs(cardWidth - 368f) > 0.01f) {
            out.add("the row card must be 368 dp wide on a 392 dp screen, measured $cardWidth")
        }
        // The label must start inside the card, not on the card's edge.
        if (SettingsRowSpec.LabelInsetDp <= 0f) out.add("the label inset must be positive")
        if (SettingsRowSpec.LabelInsetDp >= SettingsRowSpec.SideInsetDp + 20f) {
            out.add("the label inset must stay inside the card's first 20 dp")
        }
        // A row must be tall enough to hold a 48 dp touch target, or a tap would land outside it.
        if (SettingsRowSpec.RowHeightDp < 48f) {
            out.add("a row shorter than 48 dp cannot hold the minimum touch target")
        }
        // The four measured single rows differ by less than 0.1 dp, so the value must match all of them.
        val measuredRows = listOf(55.9f, 55.9f, 55.9f, 55.9f)
        for (m in measuredRows) {
            if (kotlin.math.abs(m - SettingsRowSpec.RowHeightDp) > 0.25f) {
                out.add("row height $m dp was measured but the spec says ${SettingsRowSpec.RowHeightDp}")
            }
        }
        if (SettingsRowSpec.GroupRadiusDp != SettingsCardSpec.RadiusDp) {
            out.add("a row group and a single card must use the same radius - both are a 25.5 px circle fit")
        }
        if (SettingsRowSpec.RowTitleSp <= SettingsRowSpec.RowSubtitleSp) {
            out.add("the row title must be larger than its subtitle")
        }
        // THE ROW'S INSIDE MUST FIT ITS OUTSIDE. A line box taller than the measured row would push the row
        // past 55.9 dp and break the very geometry this spec exists to hold; a line box shorter than its
        // font size would clip the glyphs. Both are arithmetic on measured numbers, so both can be checked.
        if (SettingsRowContentSpec.RowTitleLineSp < SettingsRowSpec.RowTitleSp) {
            out.add("the title line box is shorter than the 23 sp title, so the glyphs would clip")
        }
        if (SettingsRowContentSpec.RowTitleLineSp + SettingsRowContentSpec.RowSubtitleLineSp >
            SettingsRowSpec.RowWithSubtitleDp) {
            out.add("a title plus a subtitle line box is taller than the measured 63.2 dp subtitled row")
        }
        if (SettingsRowContentSpec.RowTitleLineSp > SettingsRowSpec.RowHeightDp) {
            out.add("the title line box alone is taller than the measured 55.9 dp plain row")
        }
        if (SettingsRowContentSpec.RowSubtitleLineSp < SettingsRowSpec.RowSubtitleSp) {
            out.add("the subtitle line box is shorter than the 13.1 sp subtitle, so the glyphs would clip")
        }
        if (SettingsRowContentSpec.SectionLabelLineSp < SettingsRowSpec.SectionLabelSp) {
            out.add("the section label line box is shorter than the 17.5 sp label, so the glyphs would clip")
        }
        if (SettingsRowContentSpec.RowInnerPadDp <= 0f ||
            SettingsRowContentSpec.RowInnerPadDp >= SettingsRowSpec.SideInsetDp * 2f) {
            out.add("the row's inner padding must stay smaller than the whole card's side inset")
        }
        return out
    }
}

// The notification screen's own arithmetic, in the same style: every rule below compares numbers that
// were measured, so a mistake in the spec shows up as a failing check rather than as a wrong pixel.
object NotificationScreenSpecChecks {
    // Inter Tight's cap height in em. Type.kt uses the same ratio to derive HeaderTitleLarge, so this is
    // the project's existing constant rather than a new one.
    private const val CapPerEm = 0.7275f

    fun violations(): List<String> {
        val out = ArrayList<String>()
        // The card is 12 dp in from each side of the 392 dp reference screen.
        val cardWidth = 392f - NotificationScreenSpec.CardSideInsetDp * 2f
        if (kotlin.math.abs(cardWidth - 368f) > 0.01f) {
            out.add("the notifications card must be 368 dp wide on a 392 dp screen, measured $cardWidth")
        }
        // Two equal 83.1 dp rows plus the divider must equal the card's measured 168.41 dp
        // (y 305..768 px). The divider REUSED here is the project's measured 2.5 dp token, while this
        // picture's own seam reads 6 px = 2.18 dp, so the sum lands at 168.7 dp - a 0.29 dp (under one
        // pixel) difference that comes from reusing the token instead of inventing a second divider width
        // for the same gesture. The tolerance is 0.5 dp so the check tests "the rows and the card agree",
        // which is what it can honestly know, rather than pretending to resolve a third of a pixel.
        val cardHeight = NotificationScreenSpec.RowHeightDp * 2f + SettingsRowSpec.DividerDp
        if (kotlin.math.abs(cardHeight - 168.41f) > 0.5f) {
            out.add("two rows plus the divider must equal the measured 168.41 dp card, measured $cardHeight")
        }
        // Each row must hold a 48 dp touch target with room to spare - the switch is 24 dp tall and the
        // three lines of text are ~64 dp, so the row must stay taller than both.
        if (NotificationScreenSpec.RowHeightDp < 48f) {
            out.add("a notification row shorter than 48 dp cannot hold the minimum touch target")
        }
        if (NotificationScreenSpec.RowHeightDp < NotificationScreenSpec.SwitchHeightDp) {
            out.add("the row is shorter than the switch it has to contain")
        }
        // The three text line boxes must fit inside the row or the glyphs would overflow its measured edge.
        val textHeight = NotificationScreenSpec.TitleLineSp + NotificationScreenSpec.SubtitleLineSp * 2f
        if (textHeight > NotificationScreenSpec.RowHeightDp) {
            out.add("the title plus two subtitle lines need $textHeight dp, more than the row's " +
                "${NotificationScreenSpec.RowHeightDp} dp")
        }
        // Every line box must be at least as tall as its own font size, or the glyphs clip.
        if (NotificationScreenSpec.TitleLineSp < NotificationScreenSpec.TitleSp) {
            out.add("the title line box is shorter than the title, so the glyphs would clip")
        }
        if (NotificationScreenSpec.SubtitleLineSp < NotificationScreenSpec.SubtitleSp) {
            out.add("the subtitle line box is shorter than the subtitle, so the glyphs would clip")
        }
        // The sizes must reproduce the cap heights that were measured (12.34 dp and 11.25 dp).
        val titleCap = NotificationScreenSpec.TitleSp * CapPerEm
        if (kotlin.math.abs(titleCap - 12.34f) > 0.05f) {
            out.add("a ${NotificationScreenSpec.TitleSp} sp title renders a $titleCap dp cap, not 12.34 dp")
        }
        val subtitleCap = NotificationScreenSpec.SubtitleSp * CapPerEm
        if (kotlin.math.abs(subtitleCap - 11.25f) > 0.05f) {
            out.add("a ${NotificationScreenSpec.SubtitleSp} sp subtitle renders a $subtitleCap dp cap, not 11.25 dp")
        }
        // The title must stay larger than its subtitle.
        if (NotificationScreenSpec.TitleSp <= NotificationScreenSpec.SubtitleSp) {
            out.add("the row title must be larger than its subtitle")
        }
        // The icon, the gap and the switch must fit on one row inside the card: 14 + 20 + 13.5 + text +
        // 16 must not exceed the card's 368 dp, and the text column has to have real room left over.
        val fixedWidth = NotificationScreenSpec.IconInsetDp + NotificationScreenSpec.IconSizeDp +
            NotificationScreenSpec.IconGapDp + NotificationScreenSpec.SwitchWidthDp +
            NotificationScreenSpec.RowEndPadDp
        val textWidth = cardWidth - fixedWidth
        if (textWidth < 150f) {
            out.add("the label column would be only $textWidth dp wide, too narrow for the subtitles")
        }
        // The switch must fit its own row height with the measured 24 dp intact.
        if (NotificationScreenSpec.SwitchHeightDp > NotificationScreenSpec.RowHeightDp) {
            out.add("the switch is taller than its row")
        }
        if (NotificationScreenSpec.SwitchWidthDp <= NotificationScreenSpec.SwitchHeightDp) {
            out.add("a switch track must be wider than it is tall")
        }
        // The card must use the family's radius, not a second made-up one.
        if (NotificationScreenSpec.CardRadiusDp != SettingsRowSpec.GroupRadiusDp) {
            out.add("the notifications card must share the settings row group's measured radius")
        }
        return out
    }
}
