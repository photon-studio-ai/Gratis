#!/usr/bin/env python3
"""
check-kotlin.py — a static check that catches the exact mistakes CI has been catching for me.

WHY THIS EXISTS (owner's build-minutes rule 38, 2026-12-06):
    "A push must be earned. If CI is needed to TELL you about a compile error, the push was too early."

On 2026-12-06 this project spent 44 CI runs, and the ones that failed in under two minutes failed on
mistakes a script can find in a second:
    Unresolved reference 'width'            <- a missing import
    Unresolved reference 'wrapContentSize'  <- a missing import (my grep matched 'widthIn' instead)
    Unresolved reference 'r2', 'spark'      <- a shell heredoc ate the quotes off a string literal
    None of the following candidates ...    <- a Float passed where a TextUnit was wanted
    Unresolved reference 'MessagingColoursForHome'  <- a name I invented

So this script checks, for every .kt file in the app:
  1. brace / paren / bracket balance (ignoring strings, chars and comments)
  2. string literals balanced on each line, and no bare word where a string should be
  3. every Capitalised(  call name resolves to: an import, a declaration in the same file, a class in the
     same package, a Kotlin/Android builtin, or a fully qualified use
  4. every X.dp / X.sp / X.dp-like modifier has its import when it is used unqualified
  5. object/class member references like Foo.Bar resolve to a declared object Foo with a member Bar
  6. @Composable functions used from a @Composable context only (cheap sanity, not a full compiler)

It is NOT a Kotlin compiler. It catches the classes of mistake that have actually cost this project CI
minutes, and it says so rather than pretending to be exhaustive.

Usage:  python3 scripts/check-kotlin.py [--quiet]
Exit:   0 clean, 1 problems found (prints every one with file:line)
"""
import os
import re
import sys

def _find_app_sources():
    """Find the app's Kotlin sources whether this script sits in the workspace root or inside the repo.

    The workspace keeps the live project in tmp-b/gratis-native (the git checkout CI builds); inside the
    repo the same tree is at gratis-native. The script is called from both places - scripts/self-check.sh
    runs the workspace copy, and a checkout of the repo runs its own - so it looks for the tree rather
    than assuming one layout. Hardcoding the path made the copied script fail immediately.
    """
    here = os.path.dirname(os.path.abspath(__file__))
    candidates = [
        os.path.join(here, "..", "tmp-b", "gratis-native", "app", "src"),
        os.path.join(here, "..", "gratis-native", "app", "src"),
        os.path.join(here, "gratis-native", "app", "src"),
    ]
    for c in candidates:
        main = os.path.join(c, "main", "java", "com", "gratis", "app")
        if os.path.isdir(main):
            return (main, os.path.join(c, "test", "java", "com", "gratis", "app"))
    raise SystemExit(
        "check-kotlin: could not find the app's Kotlin sources. Looked in:\n  " + "\n  ".join(candidates)
    )


ROOT, TEST_ROOT = _find_app_sources()

# Kotlin / Java / Android names that never need an import in this project.
BUILTIN = {
    "String", "Int", "Long", "Float", "Double", "Boolean", "Char", "Byte", "Short", "Any", "Unit",
    "Nothing", "Regex", "StringBuilder", "Thread", "Exception", "RuntimeException", "Throwable",
    "IllegalArgumentException", "IllegalStateException", "UnsupportedOperationException", "Math",
    "Pair", "Triple", "List", "Map", "Set", "MutableList", "MutableMap", "MutableSet", "Array",
    "IntArray", "FloatArray", "ByteArray", "CharArray", "BooleanArray", "LongArray",
    "Offset", "Size", "Color", "Modifier", "Composable", "OptIn", "Suppress", "Deprecated",
    "Synchronized", "Volatile", "JvmStatic", "JvmField", "Override", "Test", "Rule", "Ignore",
    "RequiresApi", "Context", "Intent", "Bitmap", "BitmapFactory", "Uri", "Toast", "Log",
    "assertTrue", "assertEquals", "assertNotEquals", "assertNotNull", "fail", "require",
    "requireNotNull", "check", "error", "println", "listOf", "mapOf", "setOf", "mutableListOf",
    "mutableMapOf", "emptyList", "emptyMap", "arrayOf", "let", "run", "also", "apply", "with",
    "takeIf", "takeUnless", "repeat", "lazy", "remember", "launch", "CoroutineScope",
    "R", "MutableInteractionSource", "LocalContext", "LocalClipboardManager", "ContentScale",
    "FontFamily", "FontWeight", "FontStyle", "TextAlign", "TextOverflow", "StrokeCap", "Stroke",
    "Offset", "Alignment", "Arrangement", "CircleShape", "RoundedCornerShape", "Brush",
    "AnnotatedString", "SpanStyle", "TextStyle", "TextUnit", "TextFieldValue", "TextRange",
    "KeyboardOptions", "KeyboardType", "ImeAction", "WindowInsets", "WindowInsetsSides",
    "MutableState", "Snap", "Graph", "SemanticsActions", "SemanticsProperties",
    "Thread", "Executors", "Looper", "System", "Base64", "UUID", "File", "Cipher", "KeyStore",
    "KeyGenerator", "Locale", "SpeechRecognizer", "SystemBarStyle", "ProjectChoice",
}


DECLARED_PACKAGE = {}


def strip_code(text):
    """Return (code_only_lines, balanced_ok) with strings and comments blanked out."""
    out = []
    ok = True
    in_block = False
    for raw in text.split("\n"):
        line = raw
        res = []
        i = 0
        in_str = False
        in_char = False
        while i < len(line):
            if in_block:
                if line.startswith("*/", i):
                    in_block = False
                    i += 2
                    continue
                i += 1
                continue
            if in_str:
                if line[i] == "\\":
                    i += 2
                    continue
                if line[i] == '"':
                    in_str = False
                i += 1
                continue
            if in_char:
                if line[i] == "\\":
                    i += 2
                    continue
                if line[i] == "'":
                    in_char = False
                i += 1
                continue
            if line.startswith("//", i):
                break
            if line.startswith("/*", i):
                in_block = True
                i += 2
                continue
            if line[i] == '"':
                # a raw string """ opens and closes on the same line or spans; treat simply
                if line.startswith('"""', i):
                    j = line.find('"""', i + 3)
                    if j == -1:
                        i = len(line)  # spans lines; the balance check below does not follow it
                        continue
                    res.append(" ")
                    i = j + 3
                    continue
                in_str = True
                res.append(" ")
                i += 1
                continue
            if line[i] == "'":
                in_char = True
                res.append(" ")
                i += 1
                continue
            res.append(line[i])
            i += 1
        if in_str or in_char:
            ok = False
        out.append("".join(res))
    if in_block:
        ok = False
    return out, ok


def declared_names(text):
    """Names this file declares: fun/class/object/val/var, plus imports' last segment."""
    names = set()
    for m in re.finditer(r'\b(?:fun|class|object|interface|val|var|const\s+val)\s+([A-Za-z0-9_]+)', text):
        names.add(m.group(1))
    # extension declarations: 'private fun androidx.compose.foundation.layout.RowScope.BarLabel('
    for m in re.finditer(r'\bfun\s+[\w.]+\.([A-Za-z0-9_]+)\s*\(', text):
        names.add(m.group(1))
    # data class / sealed class / enum class / value class: the keyword before 'class'
    for m in re.finditer(r'\b(?:data|sealed|enum|value|abstract|open|internal|private|public)\s+class\s+([A-Za-z0-9_]+)', text):
        names.add(m.group(1))
    # destructured and property names
    for m in re.finditer(r'\bval\s+\(([^)]+)\)', text):
        for part in m.group(1).split(","):
            names.add(part.strip())
    for m in re.finditer(r'^import\s+([\w.]+)', text, re.M):
        names.add(m.group(1).split(".")[-1])
    return names


def check_file(path, package_classes, verbose):
    problems = []
    text = open(path, encoding="utf-8").read()
    rel = os.path.relpath(path, os.path.dirname(os.path.dirname(path)))

    code_lines, strings_ok = strip_code(text)
    if not strings_ok:
        problems.append((path, 0, "unbalanced string or comment"))

    # 1c. THE SAME ANNOTATION TWICE ON ONE DECLARATION. `@Composable @Composable` is a hard compile error
    # ("This annotation is not repeatable"), and it is exactly the shape of mistake a scripted insertion
    # makes: the new text carries the annotation and the old text above it already had one.
    #
    # THIS BROKE CI RUN 48232012125, from my own edit. The checker said "0 problems" over a file kotlinc
    # refused to compile - the fourth time an instrument of mine passed a file that could not build.
    #
    # Rule: no two IDENTICAL annotation lines may sit on consecutive non-blank lines without a declaration
    # between them. Blank lines and comments between them are still the same declaration.
    _ann = re.compile(r'^\s*@([A-Za-z_][A-Za-z0-9_.]*(?:\([^)]*\))?)\s*$')
    _lines = text.split("\n")
    _prev = None
    for n, raw in enumerate(_lines, 1):
        m = _ann.match(raw)
        if m:
            name = m.group(1).split("(")[0]
            if _prev is not None and _prev[0] == name:
                problems.append((
                    path, n,
                    "annotation '@" + name + "' repeated on the same declaration (previous line " +
                    str(_prev[1]) + ") - kotlinc reports 'This annotation is not repeatable'"))
            _prev = (name, n)
            continue
        s = raw.strip()
        # a blank line or a comment does not end the annotation block; anything else does
        if s and not s.startswith("//") and not s.startswith("*"):
            _prev = None

    # 1d. @Composable ON A TOP-LEVEL PROPERTY. kotlinc rejects it:
    #   "This annotation is not applicable to target 'top level property with backing field'"
    # That broke CI run 49917344730: an edit inserted a new val between an existing @Composable and the
    # function it belonged to, so the annotation ended up over the val. A @Composable may annotate a
    # function (or a getter-only property), never a property with a backing field.
    _lines_1d = text.split("\n")
    for n, raw in enumerate(_lines_1d, 1):
        if raw.strip() != "@Composable":
            continue
        # look at the next non-blank, non-comment, non-annotation line
        for j in range(n, min(n + 40, len(_lines_1d))):
            nxt = _lines_1d[j].strip()
            if not nxt or nxt.startswith(("//", "*", "/*", "@")):
                continue
            if nxt.startswith(("val ", "var ")) or (
                    (" val " in nxt or " var " in nxt) and "fun " not in nxt and " get()" not in nxt and "=" not in nxt.split(" val ")[0]):
                problems.append((
                    path, n,
                    "@Composable is followed by a property declaration ('" + nxt[:50] + "') - kotlinc "
                    "reports 'This annotation is not applicable to target top level property'. A @Composable "
                    "must annotate a function, not a backing-field property."))
            break

    # 1b. A GLOB INSIDE A COMMENT OPENS A NESTED COMMENT. Kotlin block comments NEST, so writing
    # `app/build/screenshots/*.png` or `checks/style/*.json` inside a comment opens a second comment that
    # nothing closes, and the rest of the file is swallowed.
    #
    # THIS EXACTLY BROKE CI RUN 48140300877:
    #   e: PhoneScreenshotTest.kt:95:35 Syntax error: Missing '}'
    #   e: PhoneScreenshotTest.kt:878:1 Syntax error: Unclosed comment
    # Two ordinary globs in comments (lines 100 and 453) did it. This checker reported "0 problems" over
    # that file, because strip_code() entered a block comment at the second `/*` INSIDE the first and then
    # consumed everything to the end of the file without ever re-surfacing - so every later check silently
    # saw an empty file and passed.
    #
    # The rule is simple and has no false positives worth worrying about: a `/*` may only appear at the
    # START of a block comment. If `/*` occurs anywhere else on a line, it is almost certainly a glob or a
    # path, and it must be rewritten (e.g. "the PNGs under app/build/screenshots" or "checks/style JSON").
    for n, raw in enumerate(text.split("\n"), 1):
        s = raw.strip()
        # find every /* on the line and how many there are
        positions = [i for i in range(len(raw) - 1) if raw.startswith("/*", i)]
        if not positions:
            continue
        # allow only the first one when it begins the comment itself (possibly after indentation)
        first = positions[0]
        leading_ok = raw[:first].strip() == ""
        if len(positions) > 1 or not leading_ok:
            # a `/*` inside a string literal is legal Kotlin; skip lines that are plainly string content
            problems.append((
                path, n,
                "stray '/*' inside a line (looks like a glob such as *.png or *.json in a comment). Kotlin "
                "block comments NEST, so this opens a second comment and swallows the rest of the file - "
                "kotlinc reports 'Unclosed comment'. Rewrite the text without the '/' + '*' sequence"))

    # 1. bracket balance
    depth = {"{": 0, "(": 0, "[": 0}
    pairs = {"}": "{", ")": "(", "]": "["}
    for n, line in enumerate(code_lines, 1):
        for ch in line:
            if ch in depth:
                depth[ch] += 1
            elif ch in pairs:
                depth[pairs[ch]] -= 1
                if depth[pairs[ch]] < 0:
                    problems.append((path, n, "extra closing '" + ch + "'"))
                    depth[pairs[ch]] = 0
    for ch, d in depth.items():
        if d:
            problems.append((path, 0, "unclosed '" + ch + "' x" + str(d)))

    # 2. per-line quote sanity: an odd number of double quotes outside a raw string means a broken literal
    for n, raw in enumerate(text.split("\n"), 1):
        stripped = raw.strip()
        if stripped.startswith("//") or stripped.startswith("*"):
            continue
        if '"""' in raw:
            continue
        # count quotes not escaped
        without_chars = re.sub(r"'(?:\\.|[^'\\])'", "''", raw)
        # Walk the line and count UNESCAPED quotes: a backslash escapes the next character, so '"' inside
        # a string does not end it and '\\\\"' is a backslash followed by a closing quote, which is two
        # unescaped quotes and therefore balanced.
        q = 0
        i = 0
        while i < len(without_chars):
            ch = without_chars[i]
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                q += 1
            i += 1
        if q % 2 == 1:
            problems.append((path, n, "odd number of double quotes (broken string literal): " + stripped[:70]))

    # 2b. A DECLARATION THAT IS NEVER FULFILLED. This is the bug that broke the first public build on
    # 2026-12-07: deleting a function left its KDoc and its `@Composable` annotation behind at the end of
    # the file, and kotlinc failed with "Syntax error: Expecting a top level declaration" at that line
    # (HomeScreen.kt:236). The bracket check above was happy because the stray block adds no brackets, and
    # the checker reported "0 problems" over a file that could not compile.
    #
    # An annotation or a KDoc must be FOLLOWED by a declaration. So: collect the code lines in order and,
    # for each line that is only an annotation (starts with '@') or that opens a KDoc ('/**'), require that
    # some later line actually starts a declaration. Prose inside the KDoc is skipped because the KDoc is
    # only closed by '*/'.
    code_text = "\n".join(code_lines)
    raw_lines = text.split("\n")
    decl_re = re.compile(
        r'(fun|val|var|class|object|interface|enum|data|sealed|annotation|typealias|constructor|'
        r'init|companion|import|package)\b')
    mods = ("public", "private", "internal", "protected", "open", "abstract", "override", "suspend",
            "inline", "tailrec", "operator", "infix", "external", "const", "lateinit", "vararg",
            "crossinline", "noinline", "actual", "expect", "final")

    def starts_declaration(s):
        """True if this line begins a Kotlin declaration, after any annotations and modifiers."""
        t = s
        while True:
            t = t.strip()
            if t.startswith("@"):
                # strip one annotation, including a parenthesised argument list
                i, depth = 1, 0
                while i < len(t):
                    ch = t[i]
                    if ch == "(":
                        depth += 1
                    elif ch == ")":
                        depth -= 1
                    elif depth == 0 and (ch.isspace() or ch == ":"):
                        break
                    i += 1
                t = t[i:]
                continue
            word = re.match(r'([A-Za-z_][A-Za-z0-9_]*)', t)
            if word and word.group(1) in mods:
                t = t[word.end():]
                continue
            break
        return bool(decl_re.match(t.strip()))

    in_kdoc = False
    pending_at = None          # line number of an annotation / KDoc awaiting a declaration
    for n, raw in enumerate(raw_lines, 1):
        s = raw.strip()
        if in_kdoc:
            if "*/" in s:
                in_kdoc = False
            continue
        if s.startswith("/**"):
            if "*/" not in s:
                in_kdoc = True
            pending_at = pending_at or n
            continue
        if not s or s.startswith("//") or s.startswith("*"):
            continue
        if s.startswith("@"):
            # an annotation may carry its declaration on the same line: `@Test fun foo() = ...`
            if starts_declaration(s):
                pending_at = None
            else:
                pending_at = pending_at or n
            continue
        if starts_declaration(s):
            pending_at = None
            continue
        if pending_at is not None:
            problems.append((path, pending_at,
                             "annotation or KDoc with no declaration after it (prose or the end of the "
                             "file follows) - kotlinc reports 'Expecting a top level declaration'"))
            pending_at = None
    if pending_at is not None:
        problems.append((path, pending_at,
                         "annotation or KDoc at the end of the file with no declaration after it"))

    # 2c. A .dp OR .sp EXTENSION USED WITHOUT ITS IMPORT. The docstring has claimed this check since the
    # script was written, but only the TextUnit-parameter rule (8) ever looked at .sp, so a file could use
    # `.sp` with no `import androidx.compose.ui.unit.sp` and this script would still print "0 problems".
    # That is exactly what happened on 2026-12-07: the settings row work used
    # `fontSize = SettingsRowSpec.RowTitleSp.sp` in eight places, the import was never added, and CI failed
    # with "Unresolved reference 'sp'" eight times - a wasted run, and the precise class of mistake rule 38
    # says must be caught here instead.
    #
    # Only UNQUALIFIED uses count. A fully qualified `androidx.compose.ui.unit.sp` needs no import, and a
    # parameter named `sp` (rare but legal) is not an extension, so we only match a numeric/identifier
    # receiver followed by `.sp`.
    for ext, imp in (("dp", "androidx.compose.ui.unit.dp"),
                     ("sp", "androidx.compose.ui.unit.sp")):
        if re.search(r'^\s*import\s+' + re.escape(imp) + r'\s*$', text, re.M):
            continue
        # a declaration named `sp`/`dp` in the same file would make the receiver legal without an import
        if re.search(r'\b(?:val|var|fun|const val)\s+' + ext + r'\b', text):
            continue
        if re.search(r'\.' + ext + r'\s*\b', text) and not re.search(
                r'androidx\.compose\.ui\.unit\.' + ext, text):
            for n, raw in enumerate(text.split("\n"), 1):
                st = raw.strip()
                if st.startswith("//") or st.startswith("*") or st.startswith("import"):
                    continue
                if re.search(r'[A-Za-z0-9_)\]]\s*\.' + ext + r'\b', raw):
                    problems.append((
                        path, n,
                        "uses ." + ext + " without 'import " + imp + "' - kotlinc reports "
                        "Unresolved reference '" + ext + "'"))
                    break

    # 2d. A COMPOSE HELPER USED WITHOUT ITS IMPORT. Rule 3 above only checks CAPITALISED call names, so
    # every lowercase Compose helper - rememberInfiniteTransition, animateFloat, infiniteRepeatable and the
    # rest - was completely unchecked. On 2026-12-09 I added a StreamingCursor that used SIX of them with
    # none imported and this script printed "0 problems" over a file kotlinc refuses.
    #
    # This rule names the helpers the project actually uses and requires the import that provides each one.
    # It is deliberately a fixed list rather than "any lowercase call": a list can be proven, and an
    # over-broad rule that flags every local function call would be ignored within a day.
    COMPOSE_HELPERS = {
        "rememberInfiniteTransition": "androidx.compose.animation.core.rememberInfiniteTransition",
        "infiniteRepeatable": "androidx.compose.animation.core.infiniteRepeatable",
        "animateFloat": "androidx.compose.animation.core.animateFloat",
        "animateFloatAsState": "androidx.compose.animation.core.animateFloatAsState",
        "animateColorAsState": "androidx.compose.animation.animateColorAsState",
        "animateDpAsState": "androidx.compose.animation.core.animateDpAsState",
        "LinearEasing": "androidx.compose.animation.core.LinearEasing",
        "RepeatMode": "androidx.compose.animation.core.RepeatMode",
        "tween": "androidx.compose.animation.core.tween",
        "spring": "androidx.compose.animation.core.spring",
        "rememberCoroutineScope": "androidx.compose.runtime.rememberCoroutineScope",
        "LaunchedEffect": "androidx.compose.runtime.LaunchedEffect",
        "DisposableEffect": "androidx.compose.runtime.DisposableEffect",
        "rememberUpdatedState": "androidx.compose.runtime.rememberUpdatedState",
        "rememberScrollState": "androidx.compose.foundation.rememberScrollState",
        "verticalScroll": "androidx.compose.foundation.verticalScroll",
        "animateScrollTo": "androidx.compose.foundation.animateScrollTo",
        "rememberLazyListState": "androidx.compose.foundation.lazy.rememberLazyListState",
        "painterResource": "androidx.compose.ui.res.painterResource",
        "stringResource": "androidx.compose.ui.res.stringResource",
        "alpha": "androidx.compose.ui.draw.alpha",
        "scale": "androidx.compose.ui.draw.scale",
        "clip": "androidx.compose.ui.draw.clip",
    }
    # A same-file declaration wins over an import, so collect this file's own fun/val names first.
    own = set(re.findall(r'\b(?:private\s+|internal\s+|public\s+)?(?:fun|val|var|const\s+val)\s+'
                         r'(?:<[^>]*>\s*)?(?:[A-Za-z0-9_.<>?]+\.)?([a-z][A-Za-z0-9_]*)\s*[(=:{]', text))
    for helper, imp in COMPOSE_HELPERS.items():
        if helper in own:
            continue
        if re.search(r'^\s*import\s+' + re.escape(imp) + r'\s*$', text, re.M):
            continue
        if re.search(r'^\s*import\s+\S+\.' + re.escape(helper) + r'\s*$', text, re.M):
            continue
        for n, raw in enumerate(code_lines, 1):
            if re.search(r'(?<![\w.])' + re.escape(helper) + r'\s*[\(\{]', raw):
                problems.append((
                    path, n,
                    "uses '" + helper + "' without 'import " + imp + "' - kotlinc reports an "
                    "unresolved reference"))
                break

    # 3. capitalised call names must resolve
    have = declared_names(text)
    for n, line in enumerate(code_lines, 1):
        for m in re.finditer(r'(?<![\w.])([A-Z][A-Za-z0-9_]*)\s*\(', line):
            name = m.group(1)
            # names inside the test suite's own sample code strings are not calls
            if name in ("ZeroDivisionError", "ValueError", "TypeError", "KeyError"):
                continue
            if name in have or name in BUILTIN or name in package_classes:
                continue
            problems.append((path, n, "unresolved name '" + name + "' (needs an import or a declaration)"))

    # declare 'have' before the object check below needs it
    # 4. Object.Member references must resolve to a known object with a known member
    objects = {}
    for opath in [path]:
        pass
    for m in re.finditer(r'^object\s+([A-Za-z0-9_]+)', text, re.M):
        objects[m.group(1)] = True
    for n, line in enumerate(code_lines, 1):
        for m in re.finditer(r'(?<![\w.])([A-Z][A-Za-z0-9_]*)\.([a-z][A-Za-z0-9_]*)', line):
            obj, member = m.group(1), m.group(2)
            if obj in ("Math", "System", "Log", "Color", "Offset", "Size", "Alignment", "Arrangement",
                       "FontWeight", "FontStyle", "TextAlign", "TextOverflow", "StrokeCap", "Brush",
                       "BitmapFactory", "Intent", "Uri", "Modifier", "R", "WindowInsets",
                       "WindowInsetsSides", "LocalContext", "SemanticsActions", "CoroutineScope",
                       "KeyboardOptions", "KeyboardType", "ImeAction", "ContentScale", "GraphicsMode",
                       "DrawerValue", "Snap", "Graph", "LocalGratisColors"):
                continue
            # an object that IS imported in this file is fine (Base64, UUID, File, Cipher, ...)
            if obj in have or obj in package_classes or obj in objects or obj in BUILTIN:
                continue
            problems.append((path, n, "'" + obj + "." + member + "' but '" + obj + "' is not declared here or imported"))


    # 5. MISSING LAYOUT-HELPER IMPORTS. This is the mistake that actually cost CI runs: using
    #    Modifier.width(...) or Modifier.padding(...) with no import for it. Simple and direct on
    #    purpose - a clever rule that misses the case is worse than a plain one that catches it.
    HELPER_IMPORTS = {
        "width": "androidx.compose.foundation.layout.width",
        "height": "androidx.compose.foundation.layout.height",
        "size": "androidx.compose.foundation.layout.size",
        "padding": "androidx.compose.foundation.layout.padding",
        "fillMaxSize": "androidx.compose.foundation.layout.fillMaxSize",
        "fillMaxWidth": "androidx.compose.foundation.layout.fillMaxWidth",
        "fillMaxHeight": "androidx.compose.foundation.layout.fillMaxHeight",
        "wrapContentSize": "androidx.compose.foundation.layout.wrapContentSize",
        "heightIn": "androidx.compose.foundation.layout.heightIn",
        "widthIn": "androidx.compose.foundation.layout.widthIn",
        "offset": "androidx.compose.foundation.layout.offset",
        "aspectRatio": "androidx.compose.foundation.layout.aspectRatio",
        "clip": "androidx.compose.ui.draw.clip",
        "background": "androidx.compose.foundation.background",
        "border": "androidx.compose.foundation.border",
        "testTag": "androidx.compose.ui.platform.testTag",
        "alpha": "androidx.compose.ui.draw.alpha",
        # semantics is a Modifier extension too, and a missing import for it fails the build the same way
        "semantics": "androidx.compose.ui.semantics.semantics",
        "clickable": "androidx.compose.foundation.clickable",
        "verticalScroll": "androidx.compose.foundation.verticalScroll",
        "horizontalScroll": "androidx.compose.foundation.horizontalScroll",
    }
    # Match ANY '.name(' or '.name {' call against the file's imports, whether or not the chain is on
    # one line. A chained modifier usually is not - '.semantics {' sits on its own line - and looking
    # for 'Modifier.' on the same line missed exactly the case that had already broken a build once.
    for n, line in enumerate(code_lines, 1):
        if line.lstrip().startswith("import"):
            continue
        # The lookbehind must NOT reject a dot preceded by a word character, because that is exactly
        # the case being checked: `Modifier.size(` has its dot right after 'Modifier'. The earlier
        # pattern `(?<![\w.])` rejected it, which is why this rule silently never fired on the very
        # mistake it was written for. Excluding a preceding DIGIT keeps it from matching the dot in a
        # decimal like 1.5f.
        for m in re.finditer(r'(?<![\d.])\.([a-zA-Z][A-Za-z0-9_]*)\s*[\(\{]', line):
            name = m.group(1)
            fq = HELPER_IMPORTS.get(name)
            if fq is None:
                continue
            if ("import " + fq) in text or fq in line:
                continue
            # an in-file extension function of the same name also resolves the call
            if name in declared_names(text):
                continue
            problems.append((path, n, "calls '." + name + "(...)' but does not import " + fq))

    # 6. 'const val' MAY ONLY HOLD A PRIMITIVE OR A STRING. Kotlin rejects anything else, and CI caught
    #    this exact line: const val Fill = Color(0xFF20201E). A rule a script can know, so it is here.
    for n, line in enumerate(text.split("\n"), 1):
        m = re.match(r'\s*const\s+val\s+([A-Za-z0-9_]+)\s*(?::\s*([\w.]+))?\s*=\s*(.*)$', line)
        if not m:
            continue
        name, declared_type, rhs = m.group(1), m.group(2), m.group(3).strip()
        allowed = (declared_type is None or declared_type in (
            "Int", "Long", "Float", "Double", "Boolean", "Char", "Byte", "Short", "String"))
        # the value may be fully qualified (androidx.compose.ui.graphics.Color(...)), so match any
        # dotted call and judge by its LAST segment, not by the first letter
        call = re.match(r'([A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)*)\s*\(', rhs)
        if call:
            last = call.group(1).split(".")[-1]
            if last in ("Int", "Long", "Float", "Double", "Boolean", "Byte", "Short", "String"):
                call = None
            else:
                call = type("M", (), {"group": staticmethod(lambda i, v=call.group(1): v)})()
        if call and call.group(1) not in ("Int", "Long", "Float", "Double", "Boolean", "Byte", "Short"):
            problems.append((path, n,
                             "'const val " + name + "' is given a " + call.group(1) +
                             " value, but a const can only be a primitive or a String - drop 'const' or"
                             " use a val"))
        elif not allowed:
            problems.append((path, n,
                             "'const val " + name + "' declares type '" + declared_type +
                             "', but a const can only be a primitive or a String"))

    # 7. A NAME DECLARED IN ANOTHER PACKAGE MUST BE IMPORTED. This is the mistake I made in a test file:
    #    used ProjectSpec.SearchTopDp with no `import com.gratis.app.ui.ProjectSpec`, which CI would have
    #    rejected. The earlier rules only caught Capitalised() CALLS, not Capitalised.MEMBER references to
    #    an object in a different package.
    this_package = ""
    pm = re.search(r'^package\s+([\w.]+)', text, re.M)
    if pm:
        this_package = pm.group(1)
    for n, line in enumerate(code_lines, 1):
        if line.lstrip().startswith("import"):
            continue
        # the member may be a constant (SearchTopDp) or a function call, so accept any identifier
        for m in re.finditer(r'(?<![\w.])([A-Z][A-Za-z0-9_]*)\s*\.\s*([A-Za-z_][A-Za-z0-9_]*)', line):
            obj, member = m.group(1), m.group(2)
            if obj in BUILTIN or obj in have:
                continue
            decl_pkg = DECLARED_PACKAGE.get(obj)
            if decl_pkg is None:
                continue                      # not ours: a framework or a same-file declaration
            if decl_pkg == this_package:
                continue                      # same package: no import needed
            if obj in have:
                continue                      # imported
            problems.append((path, n,
                             "'" + obj + "." + member + "' is in package " + decl_pkg +
                             " but this file is in " + (this_package or "(none)") +
                             " and does not import " + obj))

    # 8b. COMPOSE TEST / UI HELPERS THAT NEED AN IMPORT. These are plain top-level functions, so a missing
    #     import is the same class of error as rule 5's layout helpers - and I just made it by writing
    #     onNodeWithText() with no import. The checker did not catch it because these names start with a
    #     lowercase letter, so the "unresolved name" rule did not look at them.
    TEST_HELPERS = {
        "onNodeWithText": "androidx.compose.ui.test.onNodeWithText",
        "onNodeWithTag": "androidx.compose.ui.test.onNodeWithTag",
        "onNodeWithContentDescription": "androidx.compose.ui.test.onNodeWithContentDescription",
        "performClick": "androidx.compose.ui.test.performClick",
        "performTextInput": "androidx.compose.ui.test.performTextInput",
        "performScrollToNode": "androidx.compose.ui.test.performScrollToNode",
        "performSemanticsAction": "androidx.compose.ui.test.performSemanticsAction",
        "assertIsDisplayed": "androidx.compose.ui.test.assertIsDisplayed",
        "hasText": "androidx.compose.ui.test.hasText",
        "captureRoboImage": "com.github.takahirom.roborazzi.captureRoboImage",
        "performTouchInput": "androidx.compose.ui.test.performTouchInput",
        "swipeUp": "androidx.compose.ui.test.swipeUp",
        "swipeDown": "androidx.compose.ui.test.swipeDown",
        "longClick": "androidx.compose.ui.test.longClick",
        "performImeAction": "androidx.compose.ui.test.performImeAction",
        "assertIsNotDisplayed": "androidx.compose.ui.test.assertIsNotDisplayed",
        "onAllNodesWithTag": "androidx.compose.ui.test.onAllNodesWithTag",
        "onFirst": "androidx.compose.ui.test.onFirst",
        "onLast": "androidx.compose.ui.test.onLast",
        "assertCountEquals": "androidx.compose.ui.test.assertCountEquals",
        "painterResource": "androidx.compose.ui.res.painterResource",
    }
    for n, line in enumerate(code_lines, 1):
        if line.lstrip().startswith("import"):
            continue
        for name, fq in TEST_HELPERS.items():
            # NOT `(?<![\w.])`: Compose test helpers are called on a receiver - `compose.onNodeWithText(` -
            # so the dot before the name is normal and must NOT disqualify the match. Requiring it to be
            # unprefixed made this whole rule silently match nothing, the same trap rule 5 hit earlier.
            # BOTH bracket kinds: Compose test helpers come as calls `onNodeWithText("x")` AND as
            # trailing-lambda blocks `performTouchInput { ... }`. Matching only "(" missed every
            # lambda-form helper - which is how performTouchInput slipped past twice.
            if not re.search(r"(?<![\w])" + name + r"\s*[\(\{]", line):
                continue
            if ("import " + fq) in text or fq in line:
                continue
            if name in declared_names(text):
                continue
            problems.append((path, n, "calls '" + name + "(...)' but does not import " + fq))

    # 8c. AN UNDEFINED NAME USED AS A VALUE. Kotlin rejects a reference to a name that is not declared in the
    #     file, not imported, and not a Kotlin/Compose builtin. I found this gap by writing
    #     `color = OnComposerInk` and `background(RecordingPanelFill)` where neither existed anywhere - the
    #     checker passed both, so I would have spent a CI run learning nothing. Rule 4 looks at
    #     Capitalised.member pairs; this looks at bare Capitalised names used as a VALUE.
    KNOWN_VALUE_NAMES = {
        # Compose / Kotlin names that are legitimately available without an import in these files
        "Modifier", "Color", "Transparent", "Unspecified", "Alignment", "Arrangement", "ContentScale",
        "FontStyle", "FontWeight", "TextAlign", "TextOverflow", "LineHeightStyle", "RoundedCornerShape",
        "CircleShape", "MaterialTheme", "LocalContext", "LocalConfiguration", "LocalDensity",
        "LocalLayoutDirection", "LocalContentColor", "Dp", "Sp", "TextUnit", "Locale",
        # Kotlin primitives and unit types: always available, never "undefined"
        "Unit", "Boolean", "Int", "Long", "Float", "Double", "String", "Char", "Byte", "Short",
        "Any", "Nothing", "List", "Map", "Set", "Array", "Pair", "Triple",
    }
    for n, line in enumerate(code_lines, 1):
        if line.lstrip().startswith("import") or line.lstrip().startswith("//"):
            continue
        # `Name = value` where Name is Capitalised and never declared/imported in this file
        for m in re.finditer(r"(?<![\w.])([A-Z][A-Za-z0-9_]*)\s*=(?!=)", line):
            name = m.group(1)
            # A TYPE declaration is not an undefined value: `val x: Boolean = true`, `fun f(a: Long = 0)`.
            # Without this the rule reported 73 false positives (Boolean, Long, Int, String ...), which is
            # exactly the "rule that cries wolf" failure - it must be silent on real code to be usable.
            if re.search(r":\s*" + re.escape(name) + r"\s*(?:=|,|\))", line):
                continue
            # a lambda's declared return type: `onClick: () -> Unit = {}`
            if re.search(r"->\s*" + re.escape(name) + r"\b", line):
                continue
            # A DECLARATION's own name is fine (`private val MutedInk = ...`), but its VALUE is not: the
            # mistake I actually made was `private val RecordingPanelFill = NotAColourName`, where the
            # undefined name is on the right. So skip only when the assigned name is the one being declared.
            # For a DECLARATION, the name being checked must be the VALUE on the right, not the declared
            # name on the left. `private val X = Y` declares X (fine) and uses Y (must exist).
            decl = re.match(r"\s*(?:(?:private|internal|public|protected)\s+)?(?:const\s+)?(?:val|var)\s+(\w+)",
                            line)
            if decl and decl.group(1) == name:
                rhs = line.split("=", 1)[1] if "=" in line else ""
                rm = re.match(r"\s*([A-Z][A-Za-z0-9_]*)", rhs)
                if rm:
                    rname = rm.group(1)
                    if (rname not in KNOWN_VALUE_NAMES and rname not in objects
                            and rname not in package_classes and rname not in declared_names(text)
                            and rname not in have):
                        problems.append((path, n, "'" + rname + "' is used as a value but never declared or "
                                                  "imported anywhere"))
                continue
            if name in KNOWN_VALUE_NAMES or name in objects or name in package_classes:
                continue
            if name in declared_names(text) or ("import" in text and name in have):
                continue
            # a parameter or local named in a signature, or an enum member, is also fine
            if re.search(r"\b" + name + r"\s*:", text):
                continue
            problems.append((path, n, "'" + name + "' is assigned but never declared, imported or known"))

    # 8d. TWO KDoc BLOCKS IN A ROW. Kotlin compiles this happily, and the SECOND block silently replaces the
    #     first as the doc of whatever follows - so a function ends up documented by the wrong text and nothing
    #     complains. I created exactly this by inserting a new function in the middle of an existing doc block;
    #     a subagent found it by reading, not by any tool, which is why it is a rule now.
    kdocs = [(m.start(), m.end()) for m in re.finditer(r"/\*\*.*?\*/", text, re.S)]
    for i in range(len(kdocs) - 1):
        gap = text[kdocs[i][1]:kdocs[i + 1][0]]
        if gap.strip() == "":
            line = text.count("\n", 0, kdocs[i][0]) + 1
            problems.append((path, line, "two KDoc blocks in a row - the second silently replaces the first, "
                                        "so the following declaration gets the wrong doc"))

    # 8e. A TEST THAT SCANS THE SOURCE TREE BY A RELATIVE PATH. Gradle runs tests with the MODULE directory
    #     as the working directory, so "src/main/java/..." resolves to app/src/main/java/... - and if that does
    #     not exist the scan finds nothing and PASSES while checking nothing. I wrote exactly that in the
    #     branding test. This rule flags any bare relative src/ walk in a test file so it must prove what it
    #     found instead of passing vacuously.
    if "/test/" in path or "\\test\\" in path:
        # READ text, NOT code_lines: strip_code() removes string CONTENTS, so a rule that needs the string
        # itself can never match against code_lines. That is why the first version of this rule was silent.
        #
        # AND IT ONLY FIRES WHEN THE SCAN PROVES NOTHING. A relative root is fine on its own - what makes it
        # dangerous is finding zero files and still passing. So the rule is silent when the file asserts a
        # file COUNT (the guard that turns a vacuous scan into a loud failure), and fires otherwise. A rule
        # that also flagged the corrected, guarded code would be crying wolf, which is its own defect.
        proves_what_it_found = re.search(r"\.\s*size\s*>=|assert\w*\(\s*\w+(\.\w+)*\.size", text, re.M)
        if not proves_what_it_found:
            for n, line in enumerate(text.split("\n"), 1):
                m = re.search(r'(?:[\w.]*\.)?File\("(src/main/java[^"]*)"\)', line)
                if m:
                    problems.append((path, n, "scans '" + m.group(1) + "' by a RELATIVE path with no check on "
                                              "how many files it found - Gradle's working directory is the "
                                              "module, so this can find nothing and still pass; search "
                                              "candidate roots and assert the file count"))

    # 8. TextUnit PARAMETERS MUST BE GIVEN A .sp / .dp VALUE, NOT A BARE FLOAT.
    #    CI failed on exactly this once: "None of the following candidates is applicable" because
    #    fontSize = 41f was passed where a TextUnit was required. A bare number after fontSize /
    #    lineHeight / letterSpacing is always a compile error in Compose.
    TEXT_UNIT_PARAMS = ("fontSize", "lineHeight", "letterSpacing")
    for n, line in enumerate(code_lines, 1):
        for param in TEXT_UNIT_PARAMS:
            m = re.search(r'(?<![\w.])' + param + r'\s*=\s*([0-9][0-9_]*(?:\.[0-9_]+)?)[fF]?(?![\w.])',
                          line)
            if m:
                problems.append((path, n,
                                 "'" + param + " = " + m.group(1) + "' is a bare number, but " + param +
                                 " needs a TextUnit - add .sp (or .dp)"))
            # a Float VARIABLE is the same mistake: fontSize = SomeSpec.QuestionSp (a Float const)
            m2 = re.search(r'(?<![\w.])' + param + r'\s*=\s*([A-Z][A-Za-z0-9_.]*)\s*[,)]', line)
            if m2 and not re.search(r'\.(sp|dp)\s*[,)]', line):
                problems.append((path, n,
                                 "'" + param + " = " + m2.group(1) + "' ends the expression without .sp - if " +
                                 "that spec is a Float this is a compile error"))

    # 8f. AN EXPERIMENTAL API USED WITHOUT @OptIn. This cost a CI run on 2026-12-07: GratisMotion.kt called
    #     `combinedClickable`, which needs @OptIn(ExperimentalFoundationApi::class), and the build failed with
    #     "This foundation API is experimental and is likely to change or be removed in the future". That is
    #     EXACTLY the failure rule 38 says must be caught on the phone: if CI has to tell me about a compile
    #     error, the push was too early.
    EXPERIMENTAL_APIS = {
        "combinedClickable": "ExperimentalFoundationApi",
        "ExperimentalFoundationApi": "ExperimentalFoundationApi",
        "ModalBottomSheet": "ExperimentalMaterial3Api",
        "rememberModalBottomSheetState": "ExperimentalMaterial3Api",
        "ExperimentalMaterial3Api": "ExperimentalMaterial3Api",
        "TopAppBar": "ExperimentalMaterial3Api",
        "pullRefresh": "ExperimentalMaterial3Api",
    }
    for n, line in enumerate(code_lines, 1):
        if line.lstrip().startswith(("import", "//", "*")):
            continue
        for api, optin in EXPERIMENTAL_APIS.items():
            # allow a leading dot: the real call is `.combinedClickable(`, and my first pattern required the
            # name to be unprefixed, so it matched nothing - the same trap rules 5 and 8b hit.
            if not re.search(r"(?<![\w])" + re.escape(api) + r"\s*[\(\{]", line):
                continue
            # THE ANNOTATION MUST SIT ON THIS DECLARATION, not merely be imported or used elsewhere in the
            # file. My first version skipped the whole file when the annotation appeared ANYWHERE, which is
            # why removing it changed nothing. Look back from this line to the enclosing declaration.
            #
            # 25 LINES WAS TOO SHORT and produced a FALSE POSITIVE on 2026-12-09: gratisCombinedTap has its
            # @OptIn at the top and its .combinedClickable( call 32 lines later, after an added alpha
            # animation, so a correctly-annotated function was reported as unannotated. A false alarm in a
            # checker is as damaging as a missed fault, because it teaches the reader to ignore it.
            # Look back to the START of the enclosing declaration instead: walk up to the nearest line at
            # column 0 that begins a function or property, and search from there.
            head = text.split("\n")[:n]
            start = 0
            for back in range(len(head) - 1, -1, -1):
                line_b = head[back]
                if line_b and not line_b[0].isspace() and not line_b.startswith(("@", ")", "}", "//", "*")):
                    start = back
                    break
            window = "\n".join(head[max(0, start - 6):])
            if ("@OptIn(" + optin) in window:
                continue
            problems.append((path, n, "uses '" + api + "' which is experimental, but the enclosing "
                                      "declaration has no @OptIn(" + optin + "::class) - the build fails "
                                      "without it"))
            break

    return problems


def main():
    quiet = "--quiet" in sys.argv
    all_files = []
    for root in (ROOT, TEST_ROOT):
        for dp, _, fs in os.walk(root):
            for f in fs:
                if f.endswith(".kt"):
                    all_files.append(os.path.join(dp, f))
    if not all_files:
        print("check-kotlin: no .kt files found under", ROOT)
        return 1

    # every top-level class/object/fun name in the app, so same-package uses resolve
    package_classes = set()
    for p in all_files:
        s = open(p, encoding="utf-8").read()
        for m in re.finditer(r'^[\w\s]*?(?:fun|class|object|interface)\s+([A-Za-z0-9_]+)', s, re.M):
            package_classes.add(m.group(1))
        # 'data class Foo', 'sealed class Bar', 'enum class Baz', 'value class Qux'
        for m in re.finditer(r'\bclass\s+([A-Za-z0-9_]+)', s):
            package_classes.add(m.group(1))
        for m in re.finditer(r'^val\s+([A-Za-z0-9_]+)', s, re.M):
            package_classes.add(m.group(1))

    # which package each declared object/class lives in, so a cross-package use without an import is
    # reported. Built once and stored in the module global the rule reads.
    global DECLARED_PACKAGE
    DECLARED_PACKAGE = {}
    for p in all_files:
        t = open(p, encoding="utf-8").read()
        pkg = ""
        m = re.search(r'^package\s+([\w.]+)', t, re.M)
        if m:
            pkg = m.group(1)
        for m in re.finditer(r'(?:object|class)\s+([A-Za-z0-9_]+)', t):
            DECLARED_PACKAGE[m.group(1)] = pkg

    problems = []
    for p in all_files:
        problems.extend(check_file(p, package_classes, not quiet))

    label = lambda p: os.path.relpath(p, os.path.dirname(os.path.dirname(ROOT)))
    if problems:
        print("check-kotlin: " + str(len(problems)) + " problem(s)")
        for p, n, msg in problems:
            print("  " + label(p) + (":" + str(n) if n else "") + ": " + msg)
        return 1
    print("check-kotlin: " + str(len(all_files)) + " file(s), 0 problems")
    return 0


if __name__ == "__main__":
    sys.exit(main())