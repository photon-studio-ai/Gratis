package com.gratis.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gratis.app.R

// KOTLIN TRAP, learned from a CI "Syntax error: Unclosed comment" in this very file: block comments
// NEST. A "slash star" written inside a block comment or KDoc opens a SECOND comment, so the first
// "star slash" only closes the inner one, the rest of the file is swallowed, and every name declared
// below it becomes "unresolved reference". Never write a path glob (the star-slash patterns used for
// file names) inside a block comment - put such a note on a line comment like this one, where nothing
// is interpreted, or simply spell the pattern out in words.

// Gratis native — type.
//
// THE FONTS. The web app ships Inter Tight (interface), Source Serif 4 (headings, replies, the wordmark) and
// JetBrains Mono (code) as `.woff2` files. Android's resource system cannot read `.woff2`, so the SAME files
// are kept in `gratis-native/fonts-source/` and turned into TrueType by one documented step before the build:
//
// python -c "from fontTools.ttLib import TTFont; f=TTFont('in.woff2'); f.flavor=None; f.save('out.ttf')"
//
// (see gratis-native/README-ci.md — CI runs it automatically, and it is the ONLY thing CI installs). The
// files land in res/font under exactly these names, which is why the ids below can be written now.
//
// THE SCALE. Phase 0 treats 1 css px = 1 dp and 1 css px = 1 sp. The owner measured the reference screenshots
// at 2.755 device px per css px (1080 px / 392 css) while Android's own scale on the same class of phone is
// 2.75 at xxhdpi (1080 / 392.7), so the two agree to 0.2 %. Every size below is a css number from
// the files in study/measure or from app/css/theme.css, not a guess.
// Reference conversion: 1080 px / 392 dp = 2.7551 px per dp.
// Interface tracking token: +0.02em, defined once below and applied to all interface styles.
val InterTight = FontFamily(
    Font(R.font.inter_tight, FontWeight.Normal),
    Font(R.font.inter_tight, FontWeight.Medium)
)

// THE ONE composer text token: the same style draws the placeholder ("Type or hold to talk" /
// "Chat with Gratis") and the typed lines, so they can never drift apart.
//
// WHY 16.35 sp. The advance sums below were measured from this project's own
// `fonts-source/inter_tight.woff2` through the Skia text stack (canvas measureText, the same glyph
// advances Android uses — 1 em = 1 sp here because Phase 0 treats 1 css px = 1 dp = 1 sp):
//
// "Type or hold to talk" = 8.1782 em without tracking, 8.5782 em with this token's 0.02 em
// tracking (20 characters x 0.02)
// "Chat with Gratis"     = 6.8784 em without tracking, 7.1984 em with tracking
//
// The placeholder must be 140 dp wide, so the size is 140 / 8.5782 = 16.33 sp. 16.35 sp renders
// 140.3 dp, which sits in the middle of the 137..143 dp window and leaves about 2 % of slack in
// BOTH directions for the 1 dp integer rounding of the measured bounds. (The 194 dp figure quoted
// for the old 24 sp placeholder is internally inconsistent: it implies 8.08 em, while the real font
// is 1.2 % wider, so "reduce by 28 %" would have overshot to 148 dp.)
// B5 corrected this size. The batch A value was 16.35 sp, which renders the resting placeholder at
// 15.24 dp of ink; the reference measures 16.70 dp, a ratio of 1.096, so the token is 18 sp and the
// resting placeholder now measures about 16.8 dp of ink. Proof picture: study/screenshots/
// 05-reply-done-dark.jpg, with 01-home-empty-dark.jpg and 06-code-block-dark.jpg agreeing to the
// hundredth of a dp. ComposerTextSizeTest.theTokenSizeAndLineHeightAreTheMeasuredNumbers pinned the
// old 16.35 sp and was corrected in the same push.
val ComposerText = TextStyle(
    fontFamily = InterTight,
    fontSize = 18.sp,
    lineHeight = (18f * 1.35f).sp,
    letterSpacing = (18f * InterfaceLetterSpacingEm).sp
)

// The screen title in the header. Reference 05 measures its ink at 11.61 dp tall and SANS, the same
// interface face as the user's own bubble text, not the reply's serif; and its ink sits on the same line
// as the pencil's (title 59.89..71.14 dp, pencil 56.62..74.41 dp).
//
// WHY 16 sp, and not the 15 sp this token shipped with (2026-12-17). The owner installed the build and
// said the top bar does not match Claude, so his two 1080x2400 captures were measured at 2.7551 px per dp
// with the same status bar: Claude's title ink is 32 px = 11.61 dp of cap, ours was 30 px = 10.89 dp, so
// ours was 6.6 % too small. 15 sp renders 0.726 dp of cap per sp here (10.89 / 15), so 11.61 dp needs
// 16 sp, which renders 11.62 dp. Both captures agree on the reference's 11.61 dp, so 16 sp is the size.
// lineHeight grows with the glyph, 16 x 1.31 = 21 sp (it was 20 sp at 15 sp), so the line box moves with
// the ink instead of clipping it; the tracking stays the one shared token formula.
val HeaderTitle = TextStyle(
    fontFamily = InterTight,
    fontSize = 16.sp,
    lineHeight = 21.sp,
    letterSpacing = (16f * InterfaceLetterSpacingEm).sp
)

// C3d. Reference 18-chats-list-search-dark.jpg measures the "Chats" cap at 36 px = 13.07 dp, which is
// 18 sp of Inter Tight (capHeight 0.7275 em -> 13.1 dp). The chat screen keeps the 16 sp above (it was
// 15 sp until 2026-12-17), because reference 05 measures THAT title at 11.61 dp and the owner's own
// capture showed 15 sp rendering 10.89 dp - so the 16 sp above is what matches that picture now.
val HeaderTitleLarge = TextStyle(
    fontFamily = InterTight,
    fontSize = 18.sp,
    lineHeight = 23.sp,
    letterSpacing = (18f * InterfaceLetterSpacingEm).sp
)

// The user's own message inside its bubble. Reference 05: that text is SANS, not the reply's serif -
// the crops outputs/ref05-bubbletext.png and outputs/ours-bubbletext.png show it side by side. Its ink is
// 11.61 dp high and 159.70 dp wide for "Write a haiku about rain", and the bubble around it measures
// 186.21 x 49.37 dp with 12.5 dp of padding. The size comes from a CI capture, not from a guess: at
// 15.4 sp the bubble measured 185.10 dp wide and its text ink 159.34 dp by 11.98 dp, against the
// reference's 186.21 dp bubble and 159.70 by 11.61 dp of ink. 16 sp was measured first and wrapped the
// text onto two lines (bubble 189.09 x 68.96 dp), which is why this is 15.4 sp.
val UserBubbleText = TextStyle(
    fontFamily = InterTight,
    fontSize = 15.4.sp,
    lineHeight = 24.4.sp,
    letterSpacing = (15.4f * InterfaceLetterSpacingEm).sp
)

val SourceSerif = FontFamily(
    Font(R.font.source_serif_4, FontWeight.Normal),
    Font(R.font.source_serif_4_italic, FontWeight.Normal, FontStyle.Italic)
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

// The sizes the two Phase 0 screens use, each one a measured css number.
object TypeSizes {
    // The greeting ("Code, freely."). RE-MEASURED 2026-12-07 from the reference's own ink:
    // v2-01-home-dark's greeting band is y 439.9..456.6 dp = 22.1 dp tall; ours was 25.4 dp at 26 sp
    // (measured y 452.3..477.3 on our capture). Our ink-per-sp ratio is 0.9769, so 22.1 dp needs
    // 22.62 sp, and 22.6 sp renders 22.1 dp. The old comment said "26 css" without saying which picture
    // it came from - it was our own render read back as the reference, the same trap as the drawer text.
    const val Greeting = 22.6f
    // The drawer wordmark: measured cap ink 21.1 css, Source Serif 4 cap ratio 0.670 -> 29 css.
    const val Wordmark = 29f
    // 17-sidebar: the four nav labels, cap ink 11.6 css.
    const val NavLabel = 16f
    // 17-sidebar: recents titles. RE-MEASURED 2026-12-07 by comparing the FIRST CAPITAL LETTER of a
    // recents row in both pictures (same letter shape, no descender, so it is a fair cap-height
    // comparison): reference 12.34 dp, ours 10.89 dp at 14.4 sp. Our cap-per-sp ratio is 0.7562, so
    // 12.34 dp needs 16.32 sp; 16.3 sp renders 12.33 dp. The old comment said "cap 10.5 css", which was
    // our own render read back as if it were the reference - that is how the size stayed too small.
    const val RecentTitle = 16.3f
    // 17-sidebar: the "Recents" label, ink 55.2 css wide.
    const val SectionLabel = 15.5f
    // The composer's placeholder: measured 15 css.
    const val Composer = 15f
}

// Single source of truth for interface tracking; do not set letter spacing per screen.
const val InterfaceLetterSpacingEm = 0.02f

private fun interfaceStyle(style: TextStyle): TextStyle = style.copy(
    fontFamily = InterTight,
    letterSpacing = style.fontSize * InterfaceLetterSpacingEm
)

private fun serifStyle(style: TextStyle): TextStyle = style.copy(
    fontFamily = SourceSerif,
    letterSpacing = 0.sp
)

val GratisTypography = Typography().let { base ->
    base.copy(
        displayLarge = serifStyle(base.displayLarge).copy(
            fontWeight = FontWeight.Normal,
            fontSize = TypeSizes.Greeting.sp,
            lineHeight = (TypeSizes.Greeting * 1.15f).sp
        ),
        displayMedium = serifStyle(base.displayMedium),
        displaySmall = serifStyle(base.displaySmall),
        headlineLarge = serifStyle(base.headlineLarge),
        headlineMedium = serifStyle(base.headlineMedium),
        headlineSmall = serifStyle(base.headlineSmall),
        titleLarge = serifStyle(base.titleLarge).copy(
            fontWeight = FontWeight.Normal,
            fontSize = TypeSizes.Wordmark.sp,
            lineHeight = (TypeSizes.Wordmark * 1.1f).sp
        ),
        titleMedium = serifStyle(base.titleMedium),
        titleSmall = serifStyle(base.titleSmall),
        bodyLarge = interfaceStyle(base.bodyLarge).copy(
            fontWeight = FontWeight.Normal,
            fontSize = TypeSizes.Composer.sp,
            lineHeight = (TypeSizes.Composer * 1.5f).sp
        ),
        bodyMedium = interfaceStyle(base.bodyMedium),
        bodySmall = interfaceStyle(base.bodySmall),
        labelLarge = interfaceStyle(base.labelLarge).copy(
            fontWeight = FontWeight.Normal,
            fontSize = TypeSizes.NavLabel.sp,
            lineHeight = (TypeSizes.NavLabel * 1.4f).sp
        ),
        labelMedium = interfaceStyle(base.labelMedium).copy(
            fontWeight = FontWeight.Normal,
            fontSize = TypeSizes.RecentTitle.sp,
            lineHeight = (TypeSizes.RecentTitle * 1.4f).sp
        ),
        labelSmall = interfaceStyle(base.labelSmall).copy(
            fontWeight = FontWeight.Normal,
            fontSize = TypeSizes.SectionLabel.sp,
            lineHeight = (TypeSizes.SectionLabel * 1.4f).sp
        )
    )
}

// The serif italic the greeting uses for its second word.
val GreetingItalic: TextStyle = TextStyle(
    fontFamily = SourceSerif,
    fontStyle = FontStyle.Italic,
    fontWeight = FontWeight.Normal,
    fontSize = TypeSizes.Greeting.sp
)
