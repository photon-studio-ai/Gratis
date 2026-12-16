# fonts-source — why the fonts are `.woff2` and what turns them into Android fonts

The web app ships three families as `.woff2` (Inter Tight, Source Serif 4 and JetBrains Mono). Those four
files here are byte-identical copies of `app/fonts/*_latin.woff2` — nothing was downloaded.

**Android's resource system cannot read `.woff2`.** `res/font` accepts only `.ttf`, `.otf` and `.ttc`. The
files are also VARIABLE fonts with a transformed `glyf` table, so a simple "unzip" is not enough — the Woff2
glyph transform has to be reversed by a real font library.

That is why the conversion is a build step and not a binary in the repo: it needs `fontTools` + `brotli`,
which are not available on the phone this project was written on. **No font is downloaded — only the tool.**

## What CI does (automatic, one step, before assembleDebug)

```bash
pip install --quiet fonttools brotli
python3 - <<'PY'
from fontTools.ttLib import TTFont
import pathlib
out = pathlib.Path("app/src/main/res/font"); out.mkdir(parents=True, exist_ok=True)
for src, dst in [("inter_tight","inter_tight"),("source_serif_4","source_serif_4"),
                 ("source_serif_4_italic","source_serif_4_italic"),("jetbrains_mono","jetbrains_mono")]:
    f = TTFont(f"fonts-source/{src}.woff2")
    f.flavor = None          # write a plain sfnt instead of woff2
    f.save(str(out / (dst + ".ttf")))
    print("wrote", dst + ".ttf")
PY
```

## What you do on the phone (only if you build locally)

Run the same two commands in a terminal that has Python, from inside `gratis-native/`. Then the four files
`app/src/main/res/font/{inter_tight,source_serif_4,source_serif_4_italic,jetbrains_mono}.ttf` exist and the
build compiles.

## Known limitation for Phase 0

These are the **latin** subsets. A word with an accented letter from another script would fall back to the
system font. The full families are one command away (`woff2` → same tool, `latin-ext` files are in the web
app), and that is listed in progress.md as a Phase 1 item.
