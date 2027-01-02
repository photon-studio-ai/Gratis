package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.res.painterResource
import com.gratis.app.ui.theme.GratisPalette
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.ui.theme.InterTight
import com.gratis.app.ui.theme.JetBrainsMono

// THE LIST MARKER HANGS TO THE LEFT OF THE TEXT. MEASURED on
// study/owner-2026-12-17/claude-chat.jpg (1080x2400, 2.7551 px/dp):
//   - paragraph text starts at x=115 px = 41.7 dp;
//   - bullet TEXT starts at the SAME 41.7 dp, so a list line is NOT indented;
//   - the bullet DOT sits at x=80 px = 29.0 dp, i.e. 41.7 - 29.0 = 12.7 dp to the LEFT of the text.
// A Row with the marker first (the old shape) pushed the text right by the marker width plus an 8 dp
// gap, which is the defect this fixes. So the text keeps the paragraph's x and only the marker moves,
// by Modifier.offset - offset does not change layout width, so the list gets no leading column and the
// dot draws into the container's own left padding (42 dp inset - 13 dp = 29 dp, still clear of the edge).
// 13 dp is the rounded 12.7 dp measurement.
private val ListMarkerHang = (-13).dp

internal sealed interface MarkdownBlock {
    data class Paragraph(val text: String, val heading: Int = 0) : MarkdownBlock
    data class Code(val language: String, val text: String) : MarkdownBlock
    data class ListItem(val text: String, val marker: String) : MarkdownBlock
}

internal fun parseMarkdownBlocks(source: String): List<MarkdownBlock> {
    val result = mutableListOf<MarkdownBlock>()
    var codeLanguage: String? = null
    val codeLines = mutableListOf<String>()
    val paragraphLines = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphLines.isNotEmpty()) {
            result += MarkdownBlock.Paragraph(paragraphLines.joinToString("\n"))
            paragraphLines.clear()
        }
    }

    source.lines().forEach { line ->
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (codeLanguage == null) {
                flushParagraph()
                codeLanguage = trimmed.removePrefix("```").trim()
            } else {
                result += MarkdownBlock.Code(codeLanguage.orEmpty(), codeLines.joinToString("\n"))
                codeLanguage = null
                codeLines.clear()
            }
        } else if (codeLanguage != null) {
            codeLines += line
        } else if (line.isBlank()) {
            flushParagraph()
        } else if (trimmed.startsWith("#")) {
            flushParagraph()
            val level = trimmed.takeWhile { it == '#' }.length.coerceAtMost(4)
            result += MarkdownBlock.Paragraph(trimmed.drop(level).trim(), level)
        } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ") ||
            Regex("""^\d+\. """).containsMatchIn(trimmed)) {
            flushParagraph()
            val marker = if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) "•"
                else trimmed.substringBefore(" ")
            val content = if (marker == "•") trimmed.drop(2) else trimmed.substringAfter(" ")
            result += MarkdownBlock.ListItem(content, marker)
        } else {
            paragraphLines += line
        }
    }
    if (codeLanguage != null) result += MarkdownBlock.Code(codeLanguage.orEmpty(), codeLines.joinToString("\n"))
    flushParagraph()
    return result
}

internal fun parseInlineMarkdown(source: String): AnnotatedString {
    val token = Regex("""\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`""")
    return buildAnnotatedString {
        var cursor = 0
        token.findAll(source).forEach { match ->
            append(source.substring(cursor, match.range.first))
            val value = match.value
            when {
                value.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(value.substring(2, value.length - 2))
                }
                value.startsWith("*") -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(value.substring(1, value.length - 1))
                }
                else -> withStyle(SpanStyle(fontFamily = JetBrainsMono)) {
                    append(value.substring(1, value.length - 1))
                }
            }
            cursor = match.range.last + 1
        }
        append(source.substring(cursor))
    }
}

@Composable
fun MarkdownContent(text: String, onCopyCode: (String) -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parseMarkdownBlocks(text).forEach { block ->
            when (block) {
                is MarkdownBlock.Paragraph -> {
                    // ITEM 6 (owner, 2026-12-23): "Reply text uses the app's sans font, not serif."
                    // The reply was drawn in Source Serif (the greeting's face); it is now Inter Tight,
                    // the app's interface sans, at the SAME measured sizes (the size/line-height
                    // assertions in ChatBatchBTest stay unchanged). Headings keep their theme sizes.
                    val headingStyle = when (block.heading) {
                        1 -> MaterialTheme.typography.titleLarge.copy(fontFamily = InterTight)
                        2 -> MaterialTheme.typography.titleMedium.copy(fontFamily = InterTight)
                        3, 4 -> MaterialTheme.typography.titleSmall.copy(fontFamily = InterTight)
                        // C4: reference 05's reply lines measure 48 px = 17.42 dp of ink (a line with
                        // both ascenders and descenders) on the same 25.77 dp pitch; our 15.5 sp
                        // rendered 43 px = 15.61 dp on that pitch. 15.5 * 48 / 43 = 17.30, so the size
                        // is 17.3 sp and the line height is left alone so the pitch cannot move.
                        else -> MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = InterTight,
                            fontSize = 17.3.sp,
                            lineHeight = 25.8.sp
                        )
                    }
                    Text(parseInlineMarkdown(block.text), style = headingStyle)
                }
                is MarkdownBlock.ListItem -> {
                    // Hanging indent, not an indented list: the content sits at the paragraph's own x
                    // (so the reply reads as one straight left edge) and the marker hangs beside it in
                    // the gutter. Box is the shape that makes this exact - the two Texts share the same
                    // top-left origin, and only the marker is shifted by the negative offset.
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            parseInlineMarkdown(block.text),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = InterTight, fontSize = 17.3.sp, lineHeight = 25.8.sp
                            )
                        )
                        Text(
                            block.marker,
                            modifier = Modifier.offset(x = ListMarkerHang),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                is MarkdownBlock.Code -> {
                    var expanded by remember(block.text) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            // MEASURED on 06 (2026-12-07): the code card's corners are ROUND. The earlier
                            // "square corners" note measured the wrong edge - it read the top of the
                            // BODY fill (#111111, which starts at y=712, i.e. 110 px INSIDE the card) and
                            // an interior row is square whatever the corner does. The card's real outer
                            // top edge is y=602, and there the fill steps in. Fitted against a circular
                            // arc on the sub-pixel edge, the top-left corner is r=30.25 px and the
                            // top-right r=30.30 px - 10.98 / 11.00 dp, RMS 0.38 px, stable across every
                            // edge threshold from 15 to 20. Our capture's edge is dead straight at
                            // x=54.5 for every row from the top down (arc 0 px), so the card was the ONE
                            // visibly wrong thing left: a hard square where the reference is rounded.
                            // 11 dp is that measurement. Its box is 352.07 dp wide with 19.96 dp side
                            // margins, which is the reply's own 20 dp column, so the card simply fills
                            // the text column.
                            // MEASURED on 06: the code card's fill is #101010, darker than the page
                            // (#131313) and darker than the v2 panel, across a 90.4 dp band inset
                            // 17.8 dp on both sides. Using the theme's surface here made the card the
                            // panel colour and gave it no inset at all, which the scorer reported as
                            // "inset 19.6 vs 0.0".
                            .background(
                                GratisPalette.CodeCardFill,
                                androidx.compose.foundation.shape.RoundedCornerShape(CodeCardSpec.RadiusDp.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // MANAGER'S RULE 43 (2026-12-06), which settled an apparent conflict between the
                        // two reference sets with a measurement rather than a preference:
                        //
                        //   06-code-block-dark.jpg  names "Python" -> 55.5% of its ink is coloured
                        //   v2-03-chat-dark.jpg     names NO language -> 0% coloured (0 purple, 0 green,
                        //                           0 orange out of 78,425 bright pixels), and it has
                        //                           NO header row at all
                        //
                        // The two pictures never disagreed: they show two DIFFERENT KINDS of block. So a
                        // fenced block that names a language gets the four colours AND this header row
                        // with its two marks; a language-less block is plain grey with NO header row.
                        val hasLanguage = block.language.isNotBlank()
                        if (hasLanguage) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(block.language, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.weight(1f))
                            // Reference 06 shows TWO marks on this line and no word: a copy mark and an
                            // expand mark, both the same 20 dp grey glyph as the reply's action row. The
                            // word "Expand" was ours and is not in the reference.
                            IconButton(
                                onClick = { onCopyCode(block.text) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    painterResource(com.gratis.app.R.drawable.ic_copy),
                                    contentDescription = "Copy code",
                                    tint = GratisPalette.ActionInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { expanded = !expanded },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    painterResource(com.gratis.app.R.drawable.ic_expand),
                                    contentDescription = if (expanded) "Collapse code" else "Expand code",
                                    tint = GratisPalette.ActionInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(max = if (expanded) 1200.dp else 240.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        ) {
                            // Reference 06 colours four things in a code block (measured in
                            // theme/Color.kt): keywords purple, called names blue, strings green and
                            // numbers orange. Everything else stays the plain grey #A8B0B8, which is
                            // the dominant ink in the reference (3302 sampled pixels).
                            // RULE 43: colour ONLY a language-carrying fence. A language-less block is
                            // plain grey, which is what v2-03 shows (0% coloured ink out of 78,425
                            // bright pixels). Passing it through the highlighter regardless was the
                            // whole of the apparent disagreement between the two reference sets.
                            Text(
                                text = if (hasLanguage) MarkdownSyntax.highlight(block.text)
                                       else MarkdownSyntax.plain(block.text),
                                fontFamily = JetBrainsMono,
                                fontSize = 14.sp,
                                lineHeight = 21.sp
                            )
                        }
                    }
                }
            }
        }
    }
}


// ---- ROUND 18 ITEM 3: THE FILE PREVIEW'S MARKDOWN ------------------------------------------------
//
// The owner's numbers (px on the 1080 x 2400 screen; 1 dp = 2.75 px):
//   - body: weight 400 (not light), line height 66 px;
//   - H1: large, medium weight, line height 86 px; H2/H3 clearly bigger than body and WHITE, about
//     110 px of space above;
//   - bullets: an 18 px dot at x=78, the text at x=103 (the content column starts at the 46 px side
//     padding, so relative to the column the dot is at 32 px and the text at 57 px);
//   - inline code: monospace, light blue, on a rounded dark grey chip.
// The CHAT reply markdown (MarkdownContent) is locked and unchanged.

// ROUND 20 (owner, 2026-12-30): THE FILE PREVIEW'S TYPE IS MATCHED BY RENDERED WIDTH, not by an
// approximate size change. The owner gave four probe strings and their target widths on the
// 1080 x 2400 screen (1 sp = 2.75 px here):
//   body     "Read all of this first. Last updated" = 733 px -> 18.19 sp, weight 400
//   H1       "Gratis: handoff context"              = 714 px -> 26.55 sp, weight 400
//   H2       "1. Who, what, how"                    = 466 px -> 21.82 sp, weight 400
//   header   "Gratis-handoff-context-s"             = 548 px -> 17.82 sp, weight 400
// The old styles were body 17.3 sp (style weight 400 but rendered at a fake wght 480), H1 24 sp /
// weight 500, H2 22 sp / weight 500, and header 16 sp / weight 500. The numbers below are set from
// real Compose measurements at true wght 400 (Robolectric), not from a guess; the font/metric proof
// is FilePreviewRound20Test. Body and header carry the small explicit tracking needed because
// Compose quantises glyph advances: at 18.19 sp the body probe jumps from 722 to 746 px without
// tracking, and 0.20 sp lands it at 734.8 px (ink 728.9), inside 6 px of 733. The header probe is
// 546.4 px at the inherited 0.32 sp tracking and 551.7 px at 0.40 sp, inside 6 px of 548.
// Everything else (line heights, bullet geometry, gaps, colours) is unchanged.
//
// ROUND 23 ITEM 1.1 (owner, 2026-01-02): "Text is too big and heavy. Multiply every font size (header
// name, headings, body, bullets) by 0.90. Keep line heights (body 66 px)." The owner's phone probes
// measured 812 / 802 / 516 px for the three probe strings; every size below is therefore x0.90 of
// the round-20 value (body 18.19 -> 16.371, H1 26.55 -> 23.895, H2 21.82 -> 19.638, header 17.82 ->
// 16.038) and the tracking keeps its ratio (body 0.20 -> 0.18, header 0.40 -> 0.36). The line
// heights are UNCHANGED: body 24 sp = 66 px, H1 31.3 sp = 86 px, H2 28 sp.
private const val PREVIEW_FONT_SCALE = 0.90f
private const val PREVIEW_BODY_SIZE_SP = 18.19f * PREVIEW_FONT_SCALE
private const val PREVIEW_BODY_LETTER_SPACING_SP = 0.2f * PREVIEW_FONT_SCALE
private const val PREVIEW_BODY_LINE_HEIGHT_SP = 24f // 66 px
// H1 line height stays 86 px (31.3 sp) and H2 stays 28 sp: the owner changed size and weight, not
// the vertical rhythm. The 23.895 sp H1 still fits inside the 86 px line.
private const val PREVIEW_H1_SIZE_SP = 26.55f * PREVIEW_FONT_SCALE
private const val PREVIEW_H1_LINE_HEIGHT_SP = 31.3f // 86 px
private const val PREVIEW_H2_SIZE_SP = 21.82f * PREVIEW_FONT_SCALE
private const val PREVIEW_H2_LINE_HEIGHT_SP = 28f
// ROUND 23 ITEM 1.1: the file header name is part of the same x0.90 scale (17.82 -> 16.038 sp); it
// lives here so the markdown and the header name are ONE size table (the header's own tracking 0.40
// -> 0.36 keeps its ratio to the font size). Its line height stays 24 sp (66 px), as in round 22.
internal const val PREVIEW_HEADER_SIZE_SP = 17.82f * PREVIEW_FONT_SCALE
internal const val PREVIEW_HEADER_LETTER_SPACING_SP = 0.4f * PREVIEW_FONT_SCALE
// ROUND 19 ITEM 3 (owner, 2026-12-29): "Space above a section heading: about 110px between the last
// text line's centre and the heading's centre (now about 137px)." Measured on the owner's 1080x2400
// frame (density 2.75): with the round-18 layout gap of 110 px the visible gap from the last body
// line's ink to the heading's ink was 133 px (the owner read ~137). The visible gap is the layout gap
// plus the heading's cap-top offset (~17 px) and the last body line's descender tail (~6 px) = ~23 px.
// So the layout gap is now 87 px: 110 - 23 = 87 -> the space the owner measures is ~110 px.
private const val PREVIEW_HEADING_LAYOUT_GAP_PX = 87f
private const val PREVIEW_BULLET_DOT_PX = 18f
// ROUND 19 ITEM 2 (owner, 2026-12-29): "Bullets: dot centre x=78, text starts x=103 (the dot now
// almost touches the text)." Round 18 put the dot's LEFT edge at 78 (so its centre was 87, 7 px from
// the text at 103). The dot's centre is now x=78: left edge = 78 - 18/2 = 69 = 46 + 23 in the 46 px
// padded column; the text still starts at x=103 (46 + 57). The gap from the dot's right edge (87) to
// the text is now 16 px.
private const val PREVIEW_BULLET_DOT_LEFT_PX = 23f // 46 + 23 = 69 (centre 78) on the screen
private const val PREVIEW_BULLET_TEXT_LEFT_PX = 57f // 46 + 57 = 103 on the screen
// ROUND 20 (owner, 2026-12-30): the preview's text is a TRUE weight 400, not the round-19 wght 480
// workaround. The bundled Inter Tight file is a variable font with a real wght 400 instance; the
// preview-local family selects that instance explicitly, so Android neither synthesises a fake bold
// nor falls back to another face. The chat's MarkdownContent and every other screen keep the locked
// global InterTight family and are untouched.
internal const val PREVIEW_BODY_WGHT = 400

@OptIn(ExperimentalTextApi::class)
internal val PreviewBodyFont = FontFamily(
    Font(
        resId = com.gratis.app.R.font.inter_tight,
        weight = FontWeight.Normal,
        style = FontStyle.Normal,
        loadingStrategy = FontLoadingStrategy.Blocking,
        variationSettings = FontVariation.Settings(FontVariation.weight(PREVIEW_BODY_WGHT)),
    )
)
private val PreviewInlineCodeInk = Color(0xFF6CA9EE)
private val PreviewInlineCodeChip = Color(0xFF2E2E2E)
// ROUND 23 ITEM 1.1 (owner, 2026-01-02): "Colour #ECECEC, not pure white." One ink for the whole
// preview text (body, bullets, numbers, headings); the code view in AttachmentPreview uses the same
// value through PreviewTextInk.
internal val PreviewTextInk = Color(0xFFECECEC)
private val PreviewHeadingInk = PreviewTextInk

/** An inline-parsed preview line plus the [start..end] ranges of its inline code spans. */
internal data class PreviewInline(val annotated: AnnotatedString, val codeRanges: List<IntRange>)

/** ROUND 18 ITEM 3: inline markdown for the preview: **bold**, *italic*, and `code` as monospace light blue. */
internal fun parseInlineMarkdownPreview(source: String): PreviewInline {
    val token = Regex("""\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`""")
    val ranges = mutableListOf<IntRange>()
    val annotated = buildAnnotatedString {
        var cursor = 0
        token.findAll(source).forEach { match ->
            append(source.substring(cursor, match.range.first))
            val value = match.value
            when {
                value.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(value.substring(2, value.length - 2))
                }
                value.startsWith("*") -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(value.substring(1, value.length - 1))
                }
                else -> {
                    val start = length
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMono,
                            color = PreviewInlineCodeInk,
                        )
                    ) { append(value.substring(1, value.length - 1)) }
                    ranges += start..(length - 1)
                }
            }
            cursor = match.range.last + 1
        }
        append(source.substring(cursor))
    }
    return PreviewInline(annotated, ranges)
}

/**
 * ROUND 18 ITEM 3: the file preview's markdown. Same block parser as the chat; the preview's own type
 * scale, its 18 px bullet dot at 32 px (text at 57 px) and the rounded chip behind inline code.
 */
@Composable
internal fun FilePreviewMarkdown(
    text: String,
    modifier: Modifier = Modifier,
    // ROUND 21 ITEM 4: the file preview parses the markdown BEFORE the sheet's slide clock starts, so
    // the first visible frame is already laid out (the old in-composition parse made the first frame
    // ~75 % up and then jump).
    preParsed: List<MarkdownBlock>? = null,
) {
    val blocks = preParsed ?: parseMarkdownBlocks(text)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is MarkdownBlock.Paragraph -> {
                    val isHeading = block.heading > 0
                    val style = when (block.heading) {
                        0 -> MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = PreviewBodyFont,
                            fontSize = PREVIEW_BODY_SIZE_SP.sp,
                            lineHeight = PREVIEW_BODY_LINE_HEIGHT_SP.sp,
                            fontWeight = FontWeight.Normal, // weight 400, not light
                            letterSpacing = PREVIEW_BODY_LETTER_SPACING_SP.sp,
                            color = PreviewTextInk,
                        )
                        1 -> MaterialTheme.typography.titleLarge.copy(
                            fontFamily = PreviewBodyFont,
                            fontSize = PREVIEW_H1_SIZE_SP.sp,
                            lineHeight = PREVIEW_H1_LINE_HEIGHT_SP.sp,
                            fontWeight = FontWeight.Normal,
                            color = PreviewHeadingInk,
                        )
                        else -> MaterialTheme.typography.titleMedium.copy(
                            fontFamily = PreviewBodyFont,
                            fontSize = PREVIEW_H2_SIZE_SP.sp,
                            lineHeight = PREVIEW_H2_LINE_HEIGHT_SP.sp,
                            fontWeight = FontWeight.Normal,
                            color = PreviewHeadingInk,
                        )
                    }
                    if (isHeading && block.heading >= 2 && index > 0) {
                        // The Column gap (8 dp = 22 px) is added on BOTH sides of this Spacer, so the
                        // spacer carries 87 - 44 = 43 px: the total layout gap is 87 px, which renders
                        // as the owner's ~110 px of visible space above the heading.
                        Spacer(Modifier.height(dpFromPx(PREVIEW_HEADING_LAYOUT_GAP_PX - 2f * 22f)))
                    }
                    val inline = parseInlineMarkdownPreview(block.text)
                    PreviewInlineText(inline, style, Modifier.fillMaxWidth().testTag("preview_md_block_$index"))
                }
                is MarkdownBlock.ListItem -> {
                    val inline = parseInlineMarkdownPreview(block.text)
                    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = PreviewBodyFont,
                        fontSize = PREVIEW_BODY_SIZE_SP.sp,
                        lineHeight = PREVIEW_BODY_LINE_HEIGHT_SP.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = PREVIEW_BODY_LETTER_SPACING_SP.sp,
                        color = PreviewTextInk,
                    )
                    Box(Modifier.fillMaxWidth().testTag("preview_md_block_$index")) {
                        if (block.marker == "•") {
                            // 18 px dot at x=78 on the screen (32 px in the 46 px-padded column),
                            // centred on the first line (66 px line height -> 24 px down).
                            Box(
                                Modifier
                                    .offset(x = dpFromPx(PREVIEW_BULLET_DOT_LEFT_PX), y = dpFromPx((66f - PREVIEW_BULLET_DOT_PX) / 2f))
                                    .size(dpFromPx(PREVIEW_BULLET_DOT_PX))
                                    .background(PreviewHeadingInk, CircleShape)
                                    .testTag("preview_md_bullet_$index"),
                            )
                        } else {
                            Text(
                                block.marker,
                                style = bodyStyle,
                                color = PreviewTextInk,
                                modifier = Modifier.offset(x = dpFromPx(PREVIEW_BULLET_DOT_LEFT_PX)).testTag("preview_md_number_$index"),
                            )
                        }
                        PreviewInlineText(
                            inline,
                            bodyStyle,
                            Modifier.padding(start = dpFromPx(PREVIEW_BULLET_TEXT_LEFT_PX)).fillMaxWidth().testTag("preview_md_item_$index"),
                        )
                    }
                }
                is MarkdownBlock.Code -> {
                    // The code block keeps the chat's code card (fenced, highlighted, scrollable).
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                GratisPalette.CodeCardFill,
                                androidx.compose.foundation.shape.RoundedCornerShape(CodeCardSpec.RadiusDp.dp)
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val hasLanguage = block.language.isNotBlank()
                        if (hasLanguage) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(
                                block.language,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = if (hasLanguage) MarkdownSyntax.highlight(block.text)
                                       else MarkdownSyntax.plain(block.text),
                                fontFamily = JetBrainsMono,
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                modifier = Modifier.testTag("preview_md_block_$index"),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** px -> dp through the project's one conversion (2.75 px per dp). */
private fun dpFromPx(px: Float) = (px / 2.75f).dp

/**
 * A paragraph / list line of the preview. Inline code spans are drawn monospace light blue by the
 * AnnotatedString; this composable draws the ROUNDED dark grey chip behind each of them (drawn behind
 * the text from the real text layout, per line, so it follows wrapped lines).
 */
@Composable
private fun PreviewInlineText(
    inline: PreviewInline,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    var layout by remember(inline.annotated) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        inline.annotated,
        style = style,
        onTextLayout = { layout = it },
        modifier = modifier.drawBehind {
            val l = layout ?: return@drawBehind
            for (range in inline.codeRanges) {
                if (range.last < range.first) continue
                for (line in 0 until l.lineCount) {
                    val lineStart = l.getLineStart(line)
                    val lineEnd = l.getLineEnd(line, visibleEnd = true)
                    val a = maxOf(lineStart, range.first)
                    val b = minOf(lineEnd, range.last + 1)
                    if (a >= b) continue
                    val first = l.getBoundingBox(a)
                    val last = l.getBoundingBox(b - 1)
                    val top = l.getLineTop(line)
                    val bottom = l.getLineBottom(line)
                    val padX = 6f
                    val padY = 8f
                    drawRoundRect(
                        color = PreviewInlineCodeChip,
                        topLeft = Offset(first.left - padX, top + padY),
                        size = Size((last.right - first.left) + padX * 2f, (bottom - top) - padY * 2f),
                        cornerRadius = CornerRadius(10f, 10f),
                    )
                }
            }
        },
    )
}
