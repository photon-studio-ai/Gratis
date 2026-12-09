package com.gratis.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownContentTest {
    @Test
    fun parsesHeadingsParagraphsAndFencedCode() {
        val blocks = parseMarkdownBlocks("# Title\nA paragraph\n\n```kotlin\nfun main() {}\n```")
        assertEquals(3, blocks.size)
        assertEquals(MarkdownBlock.Paragraph("Title", 1), blocks[0])
        assertEquals(MarkdownBlock.Paragraph("A paragraph"), blocks[1])
        assertEquals(MarkdownBlock.Code("kotlin", "fun main() {}"), blocks[2])
    }

    @Test
    fun parsesUnorderedAndOrderedLists() {
        val blocks = parseMarkdownBlocks("- first\n2. second")
        assertEquals(MarkdownBlock.ListItem("first", "•"), blocks[0])
        assertEquals(MarkdownBlock.ListItem("second", "2."), blocks[1])
    }

    @Test
    fun stylesInlineBoldItalicAndCodeWithoutChangingText() {
        val parsed = parseInlineMarkdown("**bold** *italic* `code`")
        assertEquals("bold italic code", parsed.text)
        assertTrue(parsed.spanStyles.isNotEmpty())
    }
}
