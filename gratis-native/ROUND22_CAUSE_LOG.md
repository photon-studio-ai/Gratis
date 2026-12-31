# ROUND 22 — CAUSES (logged BEFORE each fix)

Owner's order, 2026-12-31: change ONLY what is listed; an empty diff means FAILED.
Screen 1080 x 2400 px, dp = px / 2.7. One commit per item.

## A. FILE PREVIEW

### A1 — sheet is not one rigid layer (background moves ~2x while header/text move 1x)

CAUSE (logged before the fix):
1. `FileSheetPreview` passed `heightFollowsTop = true` AND `layoutAtFullHeight = true` to
   `GratisSheetHost`. With `heightFollowsTop` the sheet's height is `screenH - currentTop` (bottom
   anchored) while the content was wrapped in a `requiredHeight(screenH - restTop)` box: the page
   fill and the content were laid out by two different size rules while the top changed, so the
   grey page edge and the header/text did not travel as the same pixels.
2. The sheet's own drag detector (parent `pointerInput`) and the scrollable body's
   `nestedScroll` connection both drove the same drag: the parent set `dragTop = dragStartTop +
   totalDelta`, then `onPostScroll` read `base = dragTop` and added `available.y` again, so the
   sheet (its background) advanced ~2x per frame. The header/text were clipped by the sheet's
   moving top edge.
FIX: the file sheet uses the fixed-height sheet box translated by ONE offset (no
`heightFollowsTop`, no `layoutAtFullHeight` wrapper), and the sheet pointerInput yields the
gesture whenever the nested scroll connection owns it (`nestedOwnsGesture`), so scrollable
content scrolls first and the sheet moves only when the content is at its top.

### A2 — header title: weight 400, line height 24 sp, centred on the X icon at x=474

CAUSE (logged before the fix):
- The title style used `lineHeight = 20.sp` (55 px per line) instead of the owner's 24 sp (66 px), the
  title box was 116 px tall starting at sheet y=70 (screen 202..318, centre y=260) instead of a
  132 px two-line block centred on the X icon's centre line (sheet y=103, screen 235), and the box
  was 180..800 (centre 490) instead of 164..784 (centre 474). The weight was already `Normal`; it is
  now written explicitly as `FontWeight(400)` with the real-wght-400 preview family.
FIX: `FILE_TITLE_LEFT_PX = 164`, `FILE_TITLE_RIGHT_PX = 784`, block height 132 px, block top
`FILE_HEADER_CENTRE_PX - 66`, `lineHeight = 24.sp`, `fontWeight = FontWeight(400)`.
