package com.gratis.app

import com.gratis.app.ui.MarkdownSyntax
import com.gratis.app.ui.theme.GratisPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The four properties of the code colouring that must never break, whether or not the keyword list
 * changes: the text is untouched, the colours are the MEASURED ones, every span is sane, and no input
 * can make the tokeniser hang.
 *
 * These are honest tests of a small tokeniser. They do NOT claim it parses any language.
 */
class MarkdownSyntaxTest {

    private val sample = """
        def divide(a, b):
            if b == 0:
                raise ZeroDivisionError("Cannot divide by zero")
            return a / b

        days = [4, 8, 15]
        total = float(input("Enter: "))
    """.trimIndent()

    @Test
    fun theTextIsNeverChangedByColouring() {
        // Whatever colouring does, copying the message must yield the original characters, or the copy
        // button and the "expand" view would hand the person different code than the model wrote.
        val annotated = MarkdownSyntax.highlight(sample)
        assertEquals("colouring must never change the text", sample, annotated.text)
    }

    @Test
    fun everySpanIsInsideTheTextAndNeverOverlapsAnother() {
        val annotated = MarkdownSyntax.highlight(sample)
        var lastEnd = 0
        annotated.spanStyles.sortedBy { it.start }.forEach { span ->
            assertTrue("a span starts before 0: ${span.start}", span.start >= 0)
            assertTrue("a span ends past the text: ${span.end} > ${sample.length}", span.end <= sample.length)
            assertTrue("a span is inverted: ${span.start}..${span.end}", span.start <= span.end)
            // the first span is the base colour over the whole string, so only compare the rest
            if (!(span.start == 0 && span.end == sample.length)) {
                assertTrue(
                    "spans must not overlap: ${span.start}..${span.end} after $lastEnd",
                    span.start >= lastEnd
                )
                lastEnd = span.end
            }
        }
    }

    @Test
    fun theFourMeasuredColoursAreExactlyTheOnesUsed() {
        // Measured on 06-code-block-dark.jpg and recorded with their pixel counts in theme/Color.kt.
        assertEquals("keyword purple", androidx.compose.ui.graphics.Color(0xFFC080D0), GratisPalette.CodeKeyword)
        assertEquals("called-name blue", androidx.compose.ui.graphics.Color(0xFF68A8E0), GratisPalette.CodeName)
        assertEquals("string green", androidx.compose.ui.graphics.Color(0xFF98B880), GratisPalette.CodeString)
        assertEquals("number orange", androidx.compose.ui.graphics.Color(0xFFE0C080), GratisPalette.CodeNumber)
        assertEquals("plain grey", androidx.compose.ui.graphics.Color(0xFFA8B0B8), GratisPalette.CodePlain)
    }

    @Test
    fun aKeywordACallAStringAndANumberAreEachFound() {
        val code = """def f(x): return "hi" + 42"""
        val annotated = MarkdownSyntax.highlight(code)
        val coloured = annotated.spanStyles.filter { it.item.color != GratisPalette.CodePlain }
        val byColour = coloured.groupBy { it.item.color }
        fun sliceOf(span: androidx.compose.ui.text.AnnotatedString.Range<androidx.compose.ui.text.SpanStyle>) =
            code.substring(span.start, span.end)
        assertTrue(
            "def must be a keyword",
            byColour[GratisPalette.CodeKeyword]?.any { sliceOf(it) == "def" } == true
        )
        assertTrue(
            "f(...) must be a called name",
            byColour[GratisPalette.CodeName]?.any { sliceOf(it) == "f" } == true
        )
        assertTrue(
            "the quoted text must be a string",
            byColour[GratisPalette.CodeString]?.any { sliceOf(it) == "\"hi\"" } == true
        )
        assertTrue(
            "42 must be a number",
            byColour[GratisPalette.CodeNumber]?.any { sliceOf(it) == "42" } == true
        )
    }

    @Test
    fun noInputCanMakeItHang() {
        // Every one of these has ended or crashed a naive tokeniser at some point. The test asserts they
        // simply return; the JUnit timeout is the real guard, this is the documented list.
        listOf(
            "",
            "\"",
            "'",
            "\"unterminated string",
            "\\",
            "\"trailing backslash\\\"",
            "12345678901234567890",
            "0x1f2e.3e-4",
            "def",
            "def(",
            "((((((((((",
            "))))))))))",
            "ünïcödé_ſélect",
            "def a():\n\treturn \"x\"\n"
        ).forEach { input ->
            val annotated = MarkdownSyntax.highlight(input)
            assertEquals("text must survive: $input", input, annotated.text)
        }
    }

    /**
     * MANAGER'S RULE 43 (2026-12-06), pinned as a test.
     *
     * The two reference sets do not disagree - they show two different kinds of block, and this was
     * measured: 06-code-block names "Python" and is 55.5% coloured ink; v2-03-chat names no language and
     * is 0% coloured (0 purple, 0 green, 0 orange out of 78,425 bright pixels).
     *
     * So the rule is: a language-carrying fence is coloured, a language-less one is not.
     */
    @Test
    fun aLanguageLessBlockIsOneColourAndALanguageBlockIsNot() {
        val code = """def add(a, b): return "x" + 42"""

        // the language-less path: exactly ONE span, the plain ink, over the whole text
        val plain = MarkdownSyntax.plain(code)
        assertEquals("plain must not change the text", code, plain.text)
        assertEquals("a plain block carries exactly one span", 1, plain.spanStyles.size)
        assertEquals(
            "that one span must be the plain ink",
            GratisPalette.CodePlain, plain.spanStyles[0].item.color
        )

        // the coloured path: more than one span, because keywords and strings take their own colour
        val coloured = MarkdownSyntax.highlight(code)
        assertEquals("highlight must not change the text", code, coloured.text)
        assertTrue(
            "a language block must carry several colours, saw ${coloured.spanStyles.size} spans",
            coloured.spanStyles.size > 2
        )
        val colours = coloured.spanStyles.map { it.item.color }.toSet()
        assertTrue(
            "a language block must include the keyword colour",
            colours.contains(GratisPalette.CodeKeyword)
        )
    }
}
