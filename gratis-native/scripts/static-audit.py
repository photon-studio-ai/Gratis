#!/usr/bin/env python3
"""Gratis native — static audit.

One script, no third-party packages, that catches the class of error the CI has been
hitting one at a time:

  a) comments (Kotlin BLOCK COMMENTS NEST), string literals, char literals, and the
     (), {}, [] brackets must balance in every .kt file
  b) every `import com.gratis.app...` must point at a top-level symbol that is declared
  c) every constructor call of our own data classes and every call of our own functions:
     argument count, named-argument names, and property access (.id, .title, ...) must
     match the declaration
  d) a name used from another file must be declared exactly once in the package and must
     not be `private` (private is file-scoped in Kotlin; `internal` is module-wide and is
     therefore legal from another file in this module, including the friend test module)
  e) a composable call must sit in a @Composable context, and the AlertDialog,
     ModalBottomSheet and Scaffold calls are validated against the Material3 1.3.x
     (Compose BOM 2024.10.01) parameter lists

Usage:
    python3 scripts/static-audit.py                 # audit, exit 1 on findings
    python3 scripts/static-audit.py --tree <dir>    # audit another tree
    python3 scripts/static-audit.py --quiet         # only the summary line

It is deliberately conservative: it reports only what it can tie to a declaration it has
read. Silence therefore means "nothing provably wrong", never "everything is correct".
"""
import argparse
import pathlib
import re
import sys

# ---------------------------------------------------------------- tokenising

def strip_comments(text):
    """Remove line and block comments (nesting honoured) but NEVER inside a string literal.

    Newlines are preserved so reported line numbers match the file.
    """
    out, i, n, depth = [], 0, len(text), 0
    while i < n:
        if depth:
            if text.startswith("/*", i):
                depth += 1
                i += 2
                continue
            if text.startswith("*/", i):
                depth -= 1
                i += 2
                continue
            if text[i] == "\n":
                out.append("\n")
            i += 1
            continue
        if text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            out.append("__S__" + "\n" * text[i:j].count("\n"))
            i = j
            continue
        c = text[i]
        if c in "\"'":
            q = c
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == q:
                    j += 1
                    break
                if text[j] == "\n":
                    break
                j += 1
            out.append("__S__")
            i = j
            continue
        if text.startswith("//", i):
            j = text.find("\n", i)
            i = n if j < 0 else j
            out.append("\n" if j < n else "")
            continue
        if text.startswith("/*", i):
            depth += 1
            i += 2
            continue
        out.append(c)
        i += 1
    return "".join(out)


def strip_strings(text):
    """Replace string/char literals with __S__ so their content cannot confuse scans."""
    out, i, n = [], 0, len(text)
    while i < n:
        if text.startswith('"""', i):
            j = text.find('"""', i + 3)
            i = n if j < 0 else j + 3
            out.append("__S__")
            continue
        c = text[i]
        if c in "\"'":
            q = c
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == q:
                    i += 1
                    break
                if text[i] == "\n":
                    break
                i += 1
            out.append("__S__")
            continue
        out.append(c)
        i += 1
    return "".join(out)


def line_of(text, offset):
    return text.count("\n", 0, offset) + 1


def match_bracket(text, open_idx):
    """text[open_idx] is ( or { or [ ; return index of the matching close, or -1."""
    pairs = {"(": ")", "{": "}", "[": "]"}
    opener = text[open_idx]
    closer = pairs[opener]
    depth = 0
    i = open_idx
    while i < len(text):
        if text[i] == opener:
            depth += 1
        elif text[i] == closer:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1


def split_top_level(inner):
    """Split on commas that are at nesting depth 0 (lambdas and arrows included)."""
    parts, depth, cur, i = [], 0, [], 0
    while i < len(inner):
        if inner.startswith("->", i):
            cur.append("->")
            i += 2
            continue
        ch = inner[i]
        if ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
        if ch == "," and depth == 0:
            parts.append("".join(cur))
            cur = []
        else:
            cur.append(ch)
        i += 1
    if "".join(cur).strip():
        parts.append("".join(cur))
    return parts


# ---------------------------------------------------------------- the audit

FUN_RE = re.compile(
    r"^[ \t]*(?P<annots>(?:@\w+(?:\([^)]*\))?\s*)*)"
    r"(?P<vis>(?:public |internal |private |override |open |suspend |inline |operator |infix |tailrec )*)"
    r"fun\s+(?:<[^>]*>\s*)?(?P<name>\w+)\s*\(",
    re.M,
)
DATA_RE = re.compile(
    r"^(?P<annots>(?:@\w+(?:\([^)]*\))?\s*)*)"
    r"(?:(?:private|internal|public)\s+)?data class\s+(?P<name>\w+)\s*\(",
    re.M,
)
TOP_RE = re.compile(
    r"^(?P<annots>(?:@\w+(?:\([^)]*\))?\s*)*)"
    r"(?P<vis>(?:public |internal |private |abstract |open |sealed |data |enum |annotation |const |expect |actual )*)"
    r"(?P<kind>class|object|interface|fun|val|var)\s+(?:<[^>]*>\s*)?(?P<name>\w+)",
    re.M,
)

M3 = {
    "AlertDialog": {
        "allowed": {"onDismissRequest", "confirmButton", "modifier", "dismissButton", "icon",
                    "title", "text", "shape", "containerColor", "iconContentColor",
                    "titleContentColor", "textContentColor", "tonalElevation", "properties"},
        "required": {"onDismissRequest", "confirmButton"},
        "first_line": "AlertDialog",
    },
    "ModalBottomSheet": {
        "allowed": {"onDismissRequest", "modifier", "sheetState", "sheetMaxWidth", "shape",
                    "containerColor", "contentColor", "tonalElevation", "scrimColor",
                    "dragHandle", "contentWindowInsets", "properties", "content"},
        "required": {"onDismissRequest"},
        "first_line": "ModalBottomSheet",
    },
    "Scaffold": {
        "allowed": {"modifier", "topBar", "bottomBar", "snackbarHost", "floatingActionButton",
                    "floatingActionButtonPosition", "containerColor", "contentColor",
                    "contentWindowInsets", "content"},
        "required": set(),
        "first_line": "Scaffold",
    },
}

LIBRARY_COMPOSABLES = {
    "Text", "Icon", "IconButton", "Switch", "Surface", "Scaffold", "AlertDialog",
    "ModalBottomSheet", "DropdownMenu", "DropdownMenuItem", "TextButton", "OutlinedTextField",
    "ModalNavigationDrawer", "ModalDrawerSheet", "MaterialTheme", "CompositionLocalProvider",
    "SideEffect", "LaunchedEffect", "Canvas", "Image", "Column", "Row", "Box", "Spacer",
    "BasicTextField", "Divider", "HorizontalDivider", "Snackbar", "Button",
}

# Members that exist on any Kotlin/Compose type we do not model.
COMMON_MEMBERS = {
    "let", "also", "apply", "run", "takeIf", "takeUnless", "toString", "hashCode", "equals",
    "copy", "invoke", "first", "size", "length", "isEmpty", "isNotEmpty", "isBlank", "isNotBlank",
    "trim", "lowercase", "uppercase", "replace", "split", "contains", "substring", "substringAfterLast",
    "substringBeforeLast", "startsWith", "endsWith", "indexOf", "lastIndexOf", "filter", "map",
    "forEach", "forEachIndexed", "flatMap", "firstOrNull", "lastOrNull", "take", "drop", "orEmpty",
    "coerceAtLeast", "coerceIn", "coerceAtMost", "toInt", "toFloat", "toLong", "toDouble", "toByteArray",
    "toByteArrayOrNull", "sumOf", "sortedBy", "sortedByDescending", "distinct", "joinToString",
    "getOrNull", "getOrElse", "forEachIndexed", "zip", "count", "any", "none", "all", "indexOfFirst",
    "removeSuffix", "removePrefix", "plus", "times", "div", "minus", "second", "third", "first",
    "mapNotNull", "filterNot", "filterIsInstance", "associate", "associateBy", "groupBy", "sum", "max",
    "min", "maxBy", "minBy", "maxOf", "minOf", "sorted", "reversed", "toList", "toSet", "toMap",
    "toMutableList", "toMutableMap", "toMutableSet", "asSequence", "withIndex", "indices", "last",
    "lastIndex", "isNullOrBlank", "isNullOrEmpty", "orNull", "getValue", "getOrDefault", "optJSONObject",
    "isNotEmpty", "trimEnd", "trimStart", "padEnd", "padStart", "toString", "copy", "component1",
}


class Audit:
    def __init__(self, roots):
        self.findings = []
        self.roots = roots
        self.files = []
        self.code = {}
        self.raw = {}
        self.pkg = {}
        self.top_decls = {}
        self.funcs = {}
        self.dataclasses = {}
        self._read()
        self._index()

    # ---------- reading
    def _read(self):
        for root in self.roots:
            for path in sorted(pathlib.Path(root).rglob("*.kt")):
                raw = path.read_text(encoding="utf-8", errors="replace")
                self.raw[path] = raw
                self.code[path] = strip_comments(raw)
                self.files.append(path)

    def _index(self):
        for path in self.files:
            code = self.code[path]
            pkg = (re.search(r"^package\s+([\w.]+)", code, re.M) or [None, "<none>"])[1]
            self.pkg[path] = pkg
            self.top_decls.setdefault(pkg, {})
            for m in TOP_RE.finditer(code):
                name = m.group("name")
                vis = "private" if "private" in m.group("vis") else (
                    "internal" if "internal" in m.group("vis") else "public")
                self.top_decls[pkg].setdefault(name, []).append((path, vis, m.group("kind")))
            for m in FUN_RE.finditer(code):
                open_idx = m.end() - 1
                close = match_bracket(code, open_idx)
                if close < 0:
                    continue
                params, defaults = parse_params(code[open_idx + 1:close])
                self.funcs.setdefault(m.group("name"), []).append({
                    "file": path, "pkg": pkg, "params": params, "defaults": defaults,
                    "vis": "private" if "private" in m.group("vis") else (
                        "internal" if "internal" in m.group("vis") else "public"),
                    "line": line_of(code, m.start()),
                    "composable": "@Composable" in m.group("annots"),
                    "body": (close + 1, self._body_end(code, close + 1)),
                })
            for m in DATA_RE.finditer(code):
                open_idx = m.end() - 1
                close = match_bracket(code, open_idx)
                if close < 0:
                    continue
                params, defaults = parse_params(code[open_idx + 1:close], only_val=True)
                self.dataclasses.setdefault(m.group("name"), []).append({
                    "file": path, "pkg": pkg, "params": params, "defaults": defaults,
                    "line": line_of(code, m.start()),
                })

    @staticmethod
    def _body_end(code, start):
        """End of a declaration body.

        A braced body ends at the matching brace of its first top-level '{'. An expression body
        (`fun f() = expr` or `val x = ...`) ends where the next top-level declaration begins.
        """
        decl_start = re.compile(r"^(?:@|fun |private |internal |public |override |open |data class |"
                                r"sealed |enum |class |object |val |var |abstract |expect |actual )")
        i, depth, brace = start, 0, -1
        while i < len(code):
            c = code[i]
            if c == "{" and depth == 0:
                brace = i
                break
            if c in "([{":
                depth += 1
            elif c in ")}]":
                depth -= 1
                if depth < 0:
                    return i
            i += 1
        d, j = -1, code.find("\n", start)
        while j != -1 and j + 1 < len(code):
            k = j + 1
            if code[k] not in " \t\n" and decl_start.match(code[k:k + 12]):
                d = j
                break
            j = code.find("\n", j + 1)
        if brace == -1:
            return d if d != -1 else len(code)
        if d != -1 and d < brace:
            return d
        end_brace = match_bracket(code, brace)
        return len(code) if end_brace < 0 else end_brace

    def add(self, check, path, line, message):
        self.findings.append((check, str(path), line, message))

    # ---------- a) balance
    def check_balance(self):
        for path in self.files:
            text = self.raw[path]
            # re-lex to find unclosed block comment and unbalanced brackets
            i, n, depth = 0, len(text), 0
            stack = []
            opened_at = []
            nested_openers = []
            while i < n:
                if depth:
                    if text.startswith("/*", i):
                        depth += 1
                        opened_at.append(line_of(text, i))
                        nested_openers.append((line_of(text, i), True))
                        i += 2
                        continue
                    if text.startswith("*/", i):
                        depth -= 1
                        if opened_at:
                            opened_at.pop()
                        i += 2
                        continue
                    i += 1
                    continue
                if text.startswith('"""', i):
                    j = text.find('"""', i + 3)
                    if j < 0:
                        self.add("a", path, line_of(text, i), "unterminated raw string")
                        break
                    i = j + 3
                    continue
                c = text[i]
                if c in "\"'":
                    q = c
                    j = i + 1
                    ok = False
                    while j < n:
                        if text[j] == "\\":
                            j += 2
                            continue
                        if text[j] == q:
                            ok = True
                            j += 1
                            break
                        if text[j] == "\n":
                            break
                        j += 1
                    if not ok:
                        self.add("a", path, line_of(text, i), f"unterminated {q} literal")
                    i = j
                    continue
                if text.startswith("//", i):
                    j = text.find("\n", i)
                    i = n if j < 0 else j
                    continue
                if text.startswith("/*", i):
                    depth += 1
                    opened_at.append(line_of(text, i))
                    i += 2
                    continue
                if c in "([{":
                    stack.append((c, line_of(text, i)))
                elif c in ")]}":
                    pairs = {")": "(", "]": "[", "}": "{"}
                    if not stack:
                        self.add("a", path, line_of(text, i), f"stray closing '{c}'")
                    else:
                        op, ln = stack.pop()
                        if op != pairs[c]:
                            self.add("a", path, line_of(text, i),
                                     f"'{c}' closes '{op}' opened on line {ln}")
                i += 1
            if depth:
                self.add("a", path, opened_at[0] if opened_at else 1,
                         f"unclosed block comment (nesting depth {depth})")
            for ln, inner_nested in nested_openers:
                self.add("a", path, ln,
                         "nested block-comment opener inside a comment: this opens a SECOND comment, "
                         "so the first closing marker does not end the outer one (use // comments)")
            for op, ln in stack:
                self.add("a", path, ln, f"unclosed '{op}'")

    # ---------- b) imports
    def check_imports(self):
        for path in self.files:
            for m in re.finditer(r"^import\s+(com\.gratis\.app\.)?([\w.]+?)\.(\w+)\s*$",
                                 self.code[path], re.M):
                if not m.group(1):
                    continue
                pkg, name = "com.gratis.app." + m.group(2), m.group(3)
                if name == "R":
                    continue
                if name not in self.top_decls.get(pkg, {}):
                    self.add("b", path, line_of(self.code[path], m.start()),
                             f"import {pkg}.{name} — no such top-level declaration in package {pkg}")

    # ---------- c) calls and property access
    def check_calls(self):
        for path in self.files:
            code = strip_strings(self.code[path])
            receiver_blocks = []
            for rm in re.finditer(r"\.(?:apply|also|run)\s*\{|\bwith\s*\(", code):
                brace = code.find("{", rm.end() - 1)
                if brace >= 0:
                    end = match_bracket(code, brace)
                    if end > 0:
                        receiver_blocks.append((brace, end))
            for name, decls in list(self.funcs.items()) + list(self.dataclasses.items()):
                for m in re.finditer(r"(?<!fun )(?<!class )(?<!\.)\b" + re.escape(name) + r"\s*\(", code):
                    # a '.' may sit on the previous line (`editor\n    .put(...)`): that is a method call
                    back = m.start() - 1
                    while back >= 0 and code[back] in " \t\n\r":
                        back -= 1
                    if back >= 0 and code[back] == ".":
                        continue
                    # `val x: String get() = ...` / `var x set(v) = ...` are property accessors,
                    # not calls: a type (identifier or '>') sits immediately before them.
                    if m.group(0).startswith(("get", "set")) and back >= 0 and (
                            code[back].isalnum() or code[back] in ">?"):
                        continue
                    # inside `apply { }` / `also { }` / `run { }` / `with(x) { }` the receiver is
                    # implicit, so an unqualified name there is not necessarily one of our functions
                    if any(a <= m.start() <= b for a, b in receiver_blocks):
                        continue
                    open_idx = m.end() - 1
                    close = match_bracket(code, open_idx)
                    if close < 0:
                        continue
                    args = [a for a in split_top_level(code[open_idx + 1:close]) if a.strip()]
                    named = {}
                    positional = 0
                    for a in args:
                        mm = re.match(r"\s*(\w+)\s*=(?!=)", a)
                        if mm:
                            named[mm.group(1)] = True
                        else:
                            positional += 1
                    trailing = False
                    k = close + 1
                    while k < len(code) and code[k] in " \t\n\r":
                        k += 1
                    if k < len(code) and code[k] == "{":
                        trailing = True
                    ok = False
                    problems = []
                    for d in decls:
                        params = d["params"]
                        bad_named = [k2 for k2 in named if k2 not in params]
                        required = [p for p in params if not d["defaults"].get(p)]
                        supplied = set(named) | set(positional_names(params, positional))
                        if trailing and params:
                            supplied.add(params[-1])
                        missing = [p for p in required if p not in supplied]
                        total_slots = positional + (1 if trailing else 0)
                        if total_slots > len(params):
                            problems.append(f"too many arguments: {total_slots} for {len(params)} parameter(s)")
                            continue
                        if not bad_named and not missing:
                            ok = True
                            break
                        if bad_named:
                            problems.append(f"named {bad_named} not in {params}")
                        if missing:
                            problems.append(f"missing required {missing}")
                    if not ok and problems:
                        self.add("c", path, line_of(code, m.start()),
                                 f"{name}(...) vs declaration {decls[0]['params']}: " + "; ".join(problems))
            self._check_property_access(path, code)

    def _check_property_access(self, path, code):
        def _enclosing_end(offset):
            """End of the innermost function body that contains this offset."""
            best = len(code)
            for _n, _ds in self.funcs.items():
                for _d in _ds:
                    if _d["file"] == path and _d["body"][0] <= offset <= _d["body"][1]:
                        best = min(best, _d["body"][1])
            return best
        bindings = {}  # var name -> list of (offset, TypeName, scope_end)
        for m in re.finditer(r"\b(?:val|var)\s+(\w+)\s*:\s*(?![A-Z])?([A-Z]\w*)", code):
            bindings.setdefault(m.group(1), []).append((m.start(), m.group(2), _enclosing_end(m.start())))
        for m in re.finditer(r"\b(?:val|var)\s+(\w+)\s+by\s+(?:remember\s*(?:\([^)]*\))?\s*\{\s*)?"
                             r"mutableStateOf<\s*([A-Z]\w*)", code):
            bindings.setdefault(m.group(1), []).append((m.start(), m.group(2), _enclosing_end(m.start())))
        for m in re.finditer(r"\b(?:val|var)\s+(\w+)\s*=\s*([A-Z]\w*)\s*\(", code):
            bindings.setdefault(m.group(1), []).append((m.start(), m.group(2), _enclosing_end(m.start())))
        for m in re.finditer(r"\b(?:val|var)\s+(\w+)\s*=\s*listOf<\s*([A-Z]\w*)", code):
            bindings.setdefault(m.group(1), []).append((m.start(), "List<" + m.group(2) + ">", _enclosing_end(m.start())))
        for m in re.finditer(r"\b(?:val|var)\s+(\w+)\s*=\s*(?:[\w.]+\(\)\.)?(?:\w+\s*\.\s*)?listOf\s*\(\s*([A-Z]\w*)\s*\(", code):
            bindings.setdefault(m.group(1), []).append((m.start(), "List<" + m.group(2) + ">", _enclosing_end(m.start())))
        for m in re.finditer(r"\b(?:val|var)\s+(\w+)\s*=.*?\.map\s*\{\s*([A-Z]\w*)\s*\(", code):
            bindings.setdefault(m.group(1), []).append((m.start(), "List<" + m.group(2) + ">", _enclosing_end(m.start())))
        # function parameters, scoped to their own body
        for name, decls in self.funcs.items():
            for d in decls:
                if d["file"] != path:
                    continue
                body_start, body_end = d["body"]
                for pname, ptype, _ in d.get("typed_params", []):
                    bindings.setdefault(pname, []).append((body_start, ptype, body_end))
        # lambda parameters over typed collections: xs.forEach { x -> }, xs.forEachIndexed { i, x -> }
        for m in re.finditer(r"(\w+)\s*\.\s*(?:forEach|forEachIndexed|map|filter|firstOrNull|any|all|none)"
                             r"\s*\{\s*(?:(\w+)\s*,\s*)?(\w+)\s*->", code):
            recv, pname = m.group(1), m.group(3)
            for start, typ, scope_end in bindings.get(recv, []):
                if start < m.start() < scope_end:
                    elem = re.sub(r"^List<(\w+)>$", r"\1", typ)
                    if elem and elem[0].isupper():
                        bindings.setdefault(pname, []).append((m.end(), elem, _enclosing_end(m.start())))
        for m in re.finditer(r"(\w+)\s*\.\s*(?:forEach|forEachIndexed|map|filter|firstOrNull|any|all|none|"
                             r"indexOfFirst|lastOrNull|count|find|sortedBy|sumOf)\s*\{\s*(?!\w+\s*->)", code):
            recv = m.group(1)
            brace = code.find("{", m.end() - 1)
            end = match_bracket(code, brace) if brace >= 0 else -1
            if end < 0:
                continue
            for start, typ, scope_end in bindings.get(recv, []):
                if start < m.start() < scope_end:
                    elem = re.sub(r"^List<(\w+)>$", r"\1", typ)
                    if elem and elem[0].isupper():
                        bindings.setdefault("it", []).append((m.end(), elem, end))
        for m in re.finditer(r"(\w+)\s*\??\.\s*let\s*\{\s*(\w+)\s*->", code):
            recv, pname = m.group(1), m.group(2)
            for start, typ, scope_end in bindings.get(recv, []):
                if start < m.start() < scope_end:
                    base = re.sub(r"[?<>]", "", typ)
                    if base and base[0].isupper():
                        bindings.setdefault(pname, []).append((m.end(), base, _enclosing_end(m.start())))
        for var, entries in bindings.items():
            for m in re.finditer(r"\b" + re.escape(var) + r"\s*\??\.\s*(\w+)", code):
                before = [e for e in entries if e[0] < m.start() < e[2]]
                if not before:
                    continue
                typ = max(before, key=lambda e: e[0])[1]
                typ = re.sub(r"^List<(\w+)>$", r"\1", typ)
                if typ not in self.dataclasses:
                    continue
                props = set()
                for d in self.dataclasses[typ]:
                    props |= set(d["params"])
                member = m.group(1)
                if member in props or member in COMMON_MEMBERS:
                    continue
                self.add("c", path, line_of(code, m.start()),
                         f"{var}.{member} — {typ} declares {sorted(props)}")

    # ---------- d) visibility and duplicates
    def check_visibility(self):
        for pkg, names in self.top_decls.items():
            for name, decls in names.items():
                shapes = {(str(d[0]), d[2]) for d in decls}
                same_kind = [d for d in decls if d[2] in ("fun", "class", "object")]
                if len(same_kind) > 1 and len({d[0] for d in same_kind}) > 1:
                    kinds = {d[2] for d in same_kind}
                    if len(kinds) == 1 and kinds != {"fun"}:
                        self.add("d", same_kind[1][0], 1,
                                 f"{name} declared more than once in package {pkg}: "
                                 + ", ".join(f"{d[0].name}" for d in same_kind))
                if all(d[1] == "private" for d in decls):
                    home = decls[0][0]
                    for path in self.files:
                        if path == home:
                            continue
                        code = self.code[path]
                        if re.search(r"(?<!\.)\b" + re.escape(name) + r"\b", code):
                            self.add("d", path, 1,
                                     f"'{name}' is private in {home.name} but used here")

    # ---------- e) composable context and Material3 parameters
    def check_composables(self):
        for path in self.files:
            code = strip_strings(self.code[path])
            composable_names = {n for n, ds in self.funcs.items() if any(d["composable"] for d in ds)}
            targets = composable_names | LIBRARY_COMPOSABLES
            allowed_spans = []
            for m in re.finditer(r"\bsetContent\s*[({]", code):
                brace = code.find("{", m.end() - 1)
                if brace >= 0:
                    end = match_bracket(code, brace)
                    if end > 0:
                        allowed_spans.append((brace, end))
            for name, decls in self.funcs.items():
                for d in decls:
                    if d["file"] != path or d["composable"]:
                        continue
                    start, end = d["body"]
                    body = code[start:end]
                    for tname in targets:
                        for m in re.finditer(r"(?<!\.)\b" + re.escape(tname) + r"\s*[({]", body):
                            abs_off = start + m.start()
                            if any(a <= abs_off <= b for a, b in allowed_spans):
                                continue
                            self.add("e", path, line_of(code, abs_off),
                                     f"composable call {tname}(...) inside non-@Composable "
                                     f"fun {name}()")
            for name, spec in M3.items():
                for m in re.finditer(r"(?<!\.)\b" + re.escape(name) + r"\s*\(", code):
                    open_idx = m.end() - 1
                    close = match_bracket(code, open_idx)
                    if close < 0:
                        continue
                    args = [a for a in split_top_level(code[open_idx + 1:close]) if a.strip()]
                    named = []
                    for a in args:
                        mm = re.match(r"\s*(\w+)\s*=(?!=)", a)
                        if mm:
                            named.append(mm.group(1))
                    bad = [k for k in named if k not in spec["allowed"]]
                    missing = [k for k in spec["required"] if k not in named]
                    if bad:
                        self.add("e", path, line_of(code, m.start()),
                                 f"{name}: unknown parameter(s) {bad} for Material3 1.3.x")
                    if missing:
                        self.add("e", path, line_of(code, m.start()),
                                 f"{name}: missing required parameter(s) {missing}")

    def check_names(self):
        """Every .kt file name must be a plain identifier, and a top-level name may appear in only
        one file per package (a stray duplicate such as a copied 'Drawer screen.kt' redeclares
        everything in it)."""
        import re as _re
        name_re = _re.compile(r"^[A-Za-z0-9_]+\.kt$")
        for path in self.files:
            if not name_re.match(path.name):
                self.add("f", path, 1,
                         f"file name {path.name!r} does not match ^[A-Za-z0-9_]+" + "\\.kt$" + " "
                         f"(spaces/punctuation cause a duplicate copy of the file)")
        seen = {}
        for path in self.files:
            pkg = self.pkg[path]
            code = self.code[path]
            for m in _re.finditer(r"^(?P<annots>(?:@\w+(?:\([^)]*\))?\s*)*)"
                                  r"(?P<vis>(?:public |internal |private |abstract |open |sealed |data |enum |"
                                  r"annotation |const )*)(?P<kind>class|object|interface|fun|val|var)\s+"
                                  r"(?:<[^>]*>\s*)?(?P<name>\w+)", code, _re.M):
                name = m.group("name")
                vis = "private" if "private" in m.group("vis") else "public"
                key = (pkg, name)
                seen.setdefault(key, []).append((path, vis, m.group("kind")))
        for (pkg, name), decls in seen.items():
            files_with = {d[0] for d in decls}
            if len(files_with) > 1 and not all(d[1] == "private" for d in decls):
                self.add("f", sorted(files_with)[1], 1,
                         f"top-level '{name}' declared in {len(files_with)} files of package {pkg}: "
                         + ", ".join(sorted(p.name for p in files_with)))

    def run(self):
        self.check_balance()
        self.check_names()
        self.check_imports()
        self.check_calls()
        self.check_visibility()
        self.check_composables()
        return self.findings


def parse_params(inner, only_val=False):
    """Return (ordered parameter names, {name: has_default})."""
    names, defaults = [], {}
    for part in split_top_level(inner):
        if not part.strip():
            continue
        head = part.split("=", 1)[0]
        if only_val:
            m = re.search(r"(?:val|var)\s+(\w+)\s*:", head)
        else:
            m = re.search(r"(\w+)\s*:", head)
        if not m:
            continue
        names.append(m.group(1))
        defaults[m.group(1)] = "=" in part
    return names, defaults


def positional_names(params, count):
    return params[:count]


def attach_typed_params(audit):
    """Give each function its parameter types so lambda/property analysis can use them."""
    for path in audit.files:
        code = audit.code[path]
        for name, decls in audit.funcs.items():
            for d in decls:
                if d["file"] != path:
                    continue
                m = re.search(r"\bfun\s+(?:<[^>]*>\s*)?" + re.escape(name) + r"\s*\(", code)
                if not m:
                    d.setdefault("typed_params", [])
                    continue
                open_idx = m.end() - 1
                close = match_bracket(code, open_idx)
                typed = []
                if close > 0:
                    for part in split_top_level(code[open_idx + 1:close]):
                        mm = re.search(r"(\w+)\s*:\s*(?:List<)?(\w+)", part)
                        if mm:
                            full = re.search(r"(\w+)\s*:\s*(List<\w+>|\w+)", part)
                            typed.append((mm.group(1), full.group(2) if full else mm.group(2), part))
                d["typed_params"] = typed


def extra_checks(files):
    """Checks added after the CI rounds: duplicate @Test names, and leftover placeholders."""
    out = []
    for path in files:
        text = path.read_text(errors="replace")
        seen = {}
        for m in re.finditer(
                r"@Test\b[^\n]*\n(?:\s*@[A-Za-z][^\n]*\n)*\s*fun\s+([A-Za-z0-9_]+)", text):
            name = m.group(1)
            line = line_of(text, m.start(1))
            if name in seen:
                out.append(("test-duplicate", str(path), line,
                            f"@Test {name} is already declared on line {seen[name]}"))
            else:
                seen[name] = line
        for m in re.finditer(r"\b(TODO|FIXME)\b", text):
            out.append(("placeholder", str(path), line_of(text, m.start()),
                        f"{m.group(1)} left in the file"))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=None)
    ap.add_argument("--quiet", action="store_true")
    args = ap.parse_args()
    base = pathlib.Path(args.tree) if args.tree else \
        pathlib.Path(__file__).resolve().parent.parent / "app/src"
    roots = [base / "main", base / "test"]
    if not roots[0].exists():
        roots = [base]
    audit = Audit(roots)
    attach_typed_params(audit)
    findings = audit.run()
    findings.extend(extra_checks(audit.files))
    if findings and not args.quiet:
        print("FINDINGS:")
        for check, path, line, message in findings:
            short = path.split("app/src/")[-1]
            print(f"  [{check}] {short}:{line}  {message}")
    main_n = len([p for p in audit.files if "/main/" in str(p)])
    test_n = len([p for p in audit.files if "/test/" in str(p)])
    print(f"static-audit: {len(findings)} findings in {len(audit.files)} files "
          f"({main_n} main, {test_n} test)")
    return 1 if findings else 0


if __name__ == "__main__":
    sys.exit(main())