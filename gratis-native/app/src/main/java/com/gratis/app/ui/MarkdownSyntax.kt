package com.gratis.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.gratis.app.ui.theme.GratisPalette

/**
 * Syntax colouring for a code block, in the FOUR colours measured on reference 06.
 *
 * WHY THIS EXISTS: the code block was one flat grey, and the style score on the reference pair
 * (`06-code-block-dark.jpg` against our `code-block-dark.png`) failed on exactly that — the reference's
 * `#C080D0` keyword lines read `#94928E` in ours. Measured counts are in `theme/Color.kt`.
 *
 * WHAT IT IS NOT: this is not a language parser and it does not claim to be one. It is a small, honest
 * tokeniser that recognises the FOUR things the reference actually colours — keywords, numbers, quoted
 * strings and called names — and leaves every other character the plain grey. A real parser per language
 * is a much larger job and would be a lie to claim here; this is the subset that the picture shows.
 *
 * The tokeniser is deterministic and allocation-only: it never writes to the input, never loops without
 * advancing, and always returns a string of the same LENGTH and the same characters as it was given, so
 * copying or measuring the text is unaffected. `MarkdownSyntaxTest` proves those two properties.
 */
object MarkdownSyntax {

    // Keywords of the languages the offline demo and most short answers use. Deliberately a small list:
    // adding a word here only changes the colour of that word, never the text.
    private val KEYWORDS = setOf(
        "def", "class", "return", "if", "elif", "else", "for", "while", "in", "not", "and", "or",
        "import", "from", "as", "try", "except", "finally", "raise", "with", "lambda", "yield",
        "pass", "break", "continue", "global", "nonlocal", "assert", "del", "is",
        "fun", "val", "var", "when", "object", "interface", "override", "private", "public",
        "internal", "suspend", "const", "null", "true", "false", "None", "True", "False",
        "function", "let", "const", "new", "typeof", "this", "void", "static", "async", "await",
        "switch", "case", "default", "throw", "catch", "do", "enum", "struct", "type", "package"
    )

    private fun isWordStart(c: Char) = c.isLetter() || c == '_'
    private fun isWordPart(c: Char) = c.isLetterOrDigit() || c == '_'
    private fun isDigit(c: Char) = c in '0'..'9'

    /**
     * A language-less block, in ONE plain grey and nothing else.
     *
     * RULE 43 (manager, 2026-12-06): `v2-03-chat-dark.jpg` names no language and is 0% coloured - 0 purple,
     * 0 green, 0 orange out of 78,425 bright pixels - so a fence without a language must not be coloured.
     * This is not "highlight with none of the rules matching": it is deliberately one span over the whole
     * text, so the result cannot drift if the keyword list changes.
     */
    fun plain(code: String, ink: Color = GratisPalette.CodePlain): AnnotatedString =
        buildAnnotatedString {
            append(code)
            addStyle(SpanStyle(color = ink), 0, code.length)
        }

    /**
     * Colour [code] with the four measured colours. [plain] is the colour of everything else, so the
     * caller can keep whatever the surrounding block already used.
     */
    fun highlight(code: String, plain: Color = GratisPalette.CodePlain): AnnotatedString =
        buildAnnotatedString {
            append(code)
            // The base colour goes on first and covers the whole string; every coloured span added
            // afterwards sits on top of it, so punctuation keeps [plain] without a second pass.
            addStyle(SpanStyle(color = plain), 0, code.length)
            var i = 0
            while (i < code.length) {
                val c = code[i]
                when {
                    // a quoted string runs to its closing quote of the same kind, or to the end of the line
                    c == '"' || c == '\'' -> {
                        var j = i + 1
                        while (j < code.length && code[j] != c && code[j] != '\n') {
                            if (code[j] == '\\') j++      // an escaped character never closes the string
                            j++
                        }
                        val end = if (j < code.length && code[j] == c) j + 1 else minOf(j, code.length)
                        addStyle(SpanStyle(color = GratisPalette.CodeString), i, end)
                        i = end
                    }
                    // a number: digits with optional underscores, a decimal point and an exponent
                    isDigit(c) -> {
                        var j = i
                        while (j < code.length && (isDigit(code[j]) || code[j] == '_' ||
                                code[j] == '.' || code[j] == 'e' || code[j] == 'E' ||
                                ((code[j] == '-' || code[j] == '+') && j > i &&
                                        (code[j - 1] == 'e' || code[j - 1] == 'E')))
                        ) j++
                        addStyle(SpanStyle(color = GratisPalette.CodeNumber), i, j)
                        i = j
                    }
                    // a word: keyword, called name, or plain text
                    isWordStart(c) -> {
                        var j = i
                        while (j < code.length && isWordPart(code[j])) j++
                        val word = code.substring(i, j)
                        // the call test looks past trailing spaces for an opening bracket
                        var k = j
                        while (k < code.length && code[k] == ' ') k++
                        val isCall = k < code.length && code[k] == '('
                        if (word in KEYWORDS) {
                            addStyle(SpanStyle(color = GratisPalette.CodeKeyword), i, j)
                        } else if (isCall) {
                            addStyle(SpanStyle(color = GratisPalette.CodeName), i, j)
                        }
                        i = j
                    }
                    else -> i++
                }
            }
        }
}
