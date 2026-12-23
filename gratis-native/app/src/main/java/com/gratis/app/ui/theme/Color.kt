package com.gratis.app.ui.theme

import androidx.compose.ui.graphics.Color

// Gratis native — colour tokens.
//
// EVERY value here is copied from the web app's `app/css/theme.css`, which was itself measured from the
// reference screenshots. The comment on each line names the token it came from, so the two apps can be kept
// in step by reading one file against the other. Nothing in this project may write a colour anywhere else.
object GratisPalette {

    // ---- light theme (theme.css :root) ------------------------------------------------------------
    val PageLight = Color(0xFFF9F9F7)          // --theme-page
    val CardLight = Color(0xFFFFFFFF)          // --theme-card
    val SurfaceLight = Color(0xFFF0EFEB)       // --theme-surface / --theme-raised
    val BorderLight = Color(0xFFE4E3DF)        // --theme-border
    val TextLight = Color(0xFF121210)          // --theme-primary / --theme-text
    val MutedLight = Color(0xFF5F5E5A)         // --theme-muted
    val QuietLight = Color(0xFF4A4945)         // --theme-quiet
    val NoteLight = Color(0xFF6B6A66)          // --theme-note
    val PlaceholderLight = Color(0xFF8A8984)   // --theme-placeholder
    val ActiveLight = Color(0xFFE5E5E2)        // --theme-active
    val CircleLight = Color(0xFFE7E6E2)        // --theme-circle

    // ---- dark theme (theme.css [data-theme='dark']) -----------------------------------------------
    val PageDark = Color(0xFF151515)           // --theme-page
    // ---- the v2 shell (references of 2026-12-05, study/screenshots-v2) ----------------------------
    // The current Claude app draws TWO background levels where every older reference had one flat page:
    // a darker shell behind, and one large rounded panel in front that holds the screen's content. Both
    // values are samples, not derivations: #0B0B0B at x 20 y 200 and #151515 at x 540 y 600 of
    // v2-01-home-dark.jpg. The panel's top edge is at 98.36 dp and its corner radius fits 27.6 dp
    // (circle fit, rmse 2.69 px over 76 rows).
    val ShellDark = Color(0xFF0A0A0A)          // v2: the page BEHIND the panel
    val PanelDark = Color(0xFF181818)          // v2: the panel itself
    val HeaderPillDark = Color(0xFF2C2C2C)     // v2: the header's rounded pill buttons, 43.6-44.6 dp
    // The v2 composer is 56.3 dp tall (the old one was 52) and its voice control is a FILLED WHITE disc
    // 35.9 dp across, where the older references showed a grey disc.
    val ComposerV2Dark = Color(0xFF20201E)
    val ComposerDiscV2Dark = Color(0xFF313131)
    val VoiceDiscV2Light = Color(0xFFFFFFFF)
    val CardDark = Color(0xFF272727)           // --theme-card
    val SurfaceDark = Color(0xFF1F1F1F)        // --theme-surface / --theme-raised
    val BorderDark = Color(0xFF363636)         // --theme-border
    val TextDark = Color(0xFFFAF8F7)           // --theme-primary
    val BodyDark = Color(0xFFECECEA)           // --theme-text
    val MutedDark = Color(0xFFA8A7A2)          // --theme-muted
    val QuietDark = Color(0xFF979592)          // --theme-quiet
    val NoteDark = Color(0xFFC2C2BB)           // --theme-note
    val PlaceholderDark = Color(0xFF7E7D79)    // --theme-placeholder
    val ActiveDark = Color(0xFF333333)         // --theme-active
    val CircleDark = Color(0xFF303030)         // --theme-circle

    // ---- the chat message tokens ------------------------------------------------------------------
    // Every value below was measured with the midpoint edge method from the 1080 x 2400 px reference
    // screenshots in study/screenshots, on the batch B gap table. They are used in BOTH themes: the
    // references only ship a dark chat screen, so there is no measured light value to invert.
    val UserBubble = Color(0xFF2C2C2A)         // 05: bubble fill, median of its own pixels
    // MEASURED 2026-12-06 with checks/tools/card-box.mjs (dominant fill, tol 1, 20% row coverage):
    // the v2 reference's user bubble is BLUE-TINTED #17293B (rgb 23,41,59 - blue 36 levels above red),
    // where the older 05 reference's bubble is grey #2C2C2A. This is a real design change between the
    // two picture sets, not a measurement artifact: both were sampled the same way.
    val UserBubbleV2 = Color(0xFF17293B)
    // ITEM 6 (owner, 2026-12-23): the user's own bubble is DARK BLUE #1C2B40 on the chat page. The
    // owner gave the exact hex; the recording (study/rec-1223 round 2) measures the bubble fill at the
    // same blue after H.264 shifts it two levels. Used for the user bubble on the chat screen.
    val UserBubbleBlue = Color(0xFF1C2B40)
    // C4, owner's correction: the first value here (#918F8A) was the MEDIAN of the reference glyph
    // pixels, which a JPEG drags dark; the owner read the same glyphs lighter. The two values below are
    // the owner's numbers and the median measured on 05 for the same rows agrees to within 3 units.
    val ActionInk = Color(0xFF94928E)          // 05: the six grey glyphs under a finished reply
    // RE-MEASURED on 05 with the same strong-half median the scorer uses: the reference's own notice
    // ink reads #888785 and this value reads #848381 on our capture, 4 levels apart, which is JPEG noise
    // on 10 dp glyph strokes and not a difference anybody can see. Left as measured, not guessed at.
    val DisclaimerInk = Color(0xFF848381)      // 05: "AI can make mistakes" line ink
    val ScrollButtonFill = Color(0xFF20201E)   // 06: jump-to-the-end disc fill
    val ScrollButtonRing = Color(0xFF3C3C3A)   // 06: that disc's 1 px ring
    val ScrollButtonArrow = Color(0xFFF8F8F8)  // 06: that disc's arrow

    // C2, measured on 18-chats-list-search-dark.jpg: the search field's fill (26,26,24 at its own
    // pixels), its 1 px border (72,72,70 along the top edge), the placeholder ink and the grey the chat
    // rows' glyphs and "N minutes ago" lines use (the reference row's median was #93928E).
    val ChatsSearchFill = Color(0xFF1A1A18)
    val ChatsSearchBorder = Color(0xFF484848)
    val ChatsSearchInk = Color(0xFF84847F)

    /**
     * ITEM 3 (owner, 2026-12-23): "Gesture area #181818, not #0A0A0A." The system navigation bar was
     * painted with ShellDark (#0A0A0A, the status bar's colour), so the gesture strip under the page
     * read #0A0A0A. It is handed the PAGE colour instead: PanelDark #181818 in the dark theme and
     * PageLight in the light one. MainActivity passes this to enableEdgeToEdge's navigationBarStyle.
     */
    fun navigationBarColour(dark: Boolean): Color = if (dark) PanelDark else PageLight
    val ChatRowNoteInk = Color(0xFF93928E)

    // Screens 22 and 24, measured in study/measure/projects-artifacts.md: the empty-state body text and
    // its illustration share #C3C3BC / #C3C3B7 (the same grey), and the near-white "New project" pill
    // carries dark #1E1E1C ink. Note the pill is near-white, NOT clay: this screen has no accent at all.
    val ProjectsEmptyInk = Color(0xFFC3C3BC)
    val PillLabelInk = Color(0xFF1E1E1C)

    // ---- code syntax colours, measured on 06-code-block-dark.jpg -----------------------------------
    // Bucketed by hue over every ink pixel inside the code card (y 712..1590), then the most common
    // 5-bit-quantised value in each bucket. The counts are in the comment so the next reader can see
    // this is a measurement and not a palette someone liked.
    val CodeKeyword = Color(0xFFC080D0)   // purple, 969 px — def / if / try / return / except
    val CodeName    = Color(0xFF68A8E0)   // blue,   527 px — called names and parameters
    val CodeString  = Color(0xFF98B880)   // green,  112 px — quoted text
    val CodeNumber  = Color(0xFFE0C080)   // orange,  87 px — numeric literals
    val CodePlain   = Color(0xFFA8B0B8)   // grey,  3302 px — everything else (the dominant ink)
    // The code card's own fill, measured on 06-code-block-dark.jpg: #101010 across a 90.4 dp band at a
    // 17.8 dp inset. It is DARKER than the page (#131313 around it) and darker than the v2 panel
    // (#151515), which is why it cannot reuse the theme's surface token.
    val CodeCardFill = Color(0xFF101010)
    val CodeCardInsetDp = 17.8f

    // ---- reference 07 (long-press selection), measured in study/measure/chat-menus.md --------------
    // The bar is #424242 - much lighter than every other surface in the app, and with a 2.3 dp radius
    // rather than the 11-24 dp everywhere else. The selection behind the text is a clay-brown wash and
    // its two drag handles are the lighter clay.
    val ActionBarFill = Color(0xFF424242)      // 07: flat run across row 1490
    val SelectionWash = Color(0xFF643C2F)      // 07: the highlight behind the three selected lines
    val SelectionHandle = Color(0xFFDA7853)    // 07: the two teardrop handles

    // ---- v2 home, measured on v2-01-home-dark.jpg --------------------------------------------------
    // The question line and the plan pill's "Free plan - Upgrade" words are the same near-white as the
    // reference's other body text; sampled from the question's own ink.
    val QuestionInkV2 = Color(0xFFFAFAF9)
    // The v2 spark's clay, measured on v2-01-home-dark.jpg by taking the strong-half median of its own
    // clay pixels: #D77B5B (5,140 pixels). That is LIGHTER than the older Accent #C46141, which measured
    // from a different reference. Both are real; they belong to different pictures, so the spark uses
    // this one and the older accent keeps its own uses.
    val LeafClay = Color(0xFFD77B5B)

    // ---- the one accent: clay. Same in both themes (theme.css) ------------------------------------
    val Accent = Color(0xFFC46141)             // measured clay send accent from Chat reference 03
    val OnAccent = Color(0xFF121210)           // --theme-on-accent (text on clay)
    val IconOnAccent = Color(0xFFFFFFFF)       // --theme-icon-on-accent
    val IconOnCircleLight = Color(0xFF121210)  // --theme-icon-on-circle, light half
    val IconOnCircleDark = Color(0xFFC1C1BB)   // --theme-icon-on-circle, dark half

    // ---- the drawer's own tokens (measured from 17-sidebar-open-dark.jpg) --------------------------
    val DrawerSurfaceLight = Color(0xFFF5F5F3) // --drawer-surface, light value (derived)
    val DrawerSurfaceDark = Color(0xFF111111)  // --drawer-surface, dark value (measured)
    val DrawerActiveLight = Color(0xFFE3E2DE)  // --drawer-active, light value (derived)
    val DrawerActiveDark = Color(0xFF414141)   // --drawer-active, dark value (measured)
    val DrawerDividerLight = Color(0xFFE6E5E2) // --drawer-divider, light value (derived)
    val DrawerDividerDark = Color(0xFF202020)  // --drawer-divider, dark value (measured)
    val PillFillLight = Color(0xFF20201E)      // --drawer-pill-fill, light value (inverted pill)
    val PillFillDark = Color(0xFFF9F9F7)       // --drawer-pill-fill, dark value (measured)
    val PillInkLight = Color(0xFFF9F9F7)       // --drawer-pill-ink, light value
    val PillInkDark = Color(0xFF20201E)        // --drawer-pill-ink, dark value (measured)
}
