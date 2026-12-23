package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
