#!/usr/bin/env python3
"""
Rasterises open-licence fonts into matrix fonts: core/matrix/.../TracedFonts.kt.

Each font is drawn at the size where its capital H is exactly `cap` LEDs tall, either hard-edged
(FreeType's own monochrome hinting, the classic aliased look) or smooth (anti-aliased, kept as
dimmer LEDs: `1`..`9` in the output). Fonts are found by family with fc-match, so they must be
installed. Every font here is SIL OFL, Bitstream (Charter) or WTFPL
(Gohu), see NOTICE. Needs Pillow.  python3 scripts/make-fonts.py
"""
import pathlib
import subprocess
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "core/matrix/src/main/kotlin/dev/glypher/core/matrix/TracedFonts.kt"
CHARS = [chr(c) for c in range(33, 127)]

GAR, GAR_IT, OXA, QUICK = "EB Garamond", "EB Garamond:italic", "Oxanium", "Quicksand:bold"

# id, label, kind, fontconfig pattern, cap, smooth, weight (variable fonts), rows above the capitals, rows below, size
FONTS = [
    ("garamond", "Garamond", "SERIF", GAR, 7, False, 560, 2, 2, None),
    ("garamond-italic", "Garamond italic", "SERIF", GAR_IT, 7, False, 600, 2, 2, None),
    ("book", "Book", "SERIF", "Bitstream Charter:bold", 7, False, None, 2, 2, None),
    ("poster", "Poster", "SANS", "Lato:black", 7, False, None, 2, 2, None),
    ("rounded", "Rounded", "SANS", QUICK, 7, False, None, 2, 2, None),
    ("techno", "Techno", "DISPLAY", OXA, 7, False, 700, 2, 2, None),
    ("humanist", "Humanist", "SANS", "Cantarell:bold", 7, False, None, 2, 2, None),
    ("code", "Code", "MONO", "JetBrains Mono:bold", 7, False, None, 2, 2, None),
    ("terminal", "Terminal", "PIXEL", "Gohu GohuFont", 8, False, None, 1, 2, 11),
    ("garamond-tall", "Garamond tall", "SERIF", GAR, 9, False, 560, 2, 3, None),
    ("grotesk", "Grotesk", "SANS", "Lato:bold", 9, False, None, 2, 3, None),
    ("newsprint", "Newsprint", "SERIF", "Liberation Serif:bold", 9, False, None, 2, 3, None),
    ("techno-tall", "Techno tall", "DISPLAY", OXA, 9, False, 650, 2, 3, None),
    ("smooth-serif", "Smooth serif", "SMOOTH", GAR, 9, True, 620, 2, 3, None),
    ("smooth-italic", "Smooth italic", "SMOOTH", GAR_IT, 9, True, 650, 2, 3, None),
    ("smooth-sans", "Smooth sans", "SMOOTH", "Lato:bold", 9, True, None, 2, 3, None),
    ("smooth-round", "Smooth round", "SMOOTH", QUICK, 9, True, None, 2, 3, None),
]


def find(pattern):
    path = subprocess.run(["fc-match", "-f", "%{file}", pattern], capture_output=True, text=True, check=True).stdout
    family = subprocess.run(["fc-query", "-f", "%{family}", path], capture_output=True, text=True).stdout
    if pattern.split(":")[0].lower() not in family.lower():
        raise SystemExit(f"{pattern} is not installed (fc-match gave {path})")
    return path


def load(path, size, weight):
    font = ImageFont.truetype(path, size)
    if weight:
        font.set_variation_by_axes([weight])
    return font


def draw(font, ch, smooth, base=30):
    img = Image.new("L", (60, 40), 0)
    d = ImageDraw.Draw(img)
    d.fontmode = "L" if smooth else "1"
    d.text((10, base), ch, font=font, fill=255, anchor="ls")
    return img


def cap_height(font, smooth):
    box = draw(font, "H", smooth).point(lambda v: 255 if v > 60 else 0).getbbox()
    return box[3] - box[1] if box else 0


def fit(path, cap, smooth, weight):
    """The smallest size whose H is `cap` tall (or the first that passes it: hinting jumps)."""
    for tenth in range(40, 400):
        if cap_height(load(path, tenth / 10, weight), smooth) >= cap:
            return tenth / 10
    raise SystemExit(f"{path}: no size gives a {cap}-row capital")


def trace(path, cap, smooth, weight, above, below, size):
    font = load(path, size or fit(path, cap, smooth, weight), weight)
    base = 30
    top = base - cap - above
    glyphs = {}
    for ch in CHARS:
        px = draw(font, ch, smooth, base).load()
        cols = [x for x in range(60) if any(px[x, y] > 40 for y in range(top, base + below))]
        if not cols:
            continue
        rows = []
        for y in range(top, base + below):
            row = ""
            for x in range(min(cols), max(cols) + 1):
                v = px[x, y]
                if not smooth:
                    row += "#" if v > 127 else "."
                else:
                    q = round(v / 25.5)
                    row += "#" if q >= 9 else "." if q <= 1 else str(q)
            rows.append(row)
        glyphs[ch] = rows
    return glyphs


def kotlin(text):
    return text.replace("$", "${'$'}")


def main():
    parts = []
    for fid, label, kind, path, cap, smooth, weight, above, below, size in FONTS:
        glyphs = trace(find(path), cap, smooth, weight, above, below, size)
        body = "\n".join(f"{ch} {'/'.join(rows)}" for ch, rows in glyphs.items())
        parts.append(f'        PixelFont.parse("{fid}", "{label}", FontKind.{kind}, height = {cap}, above = {above}, data = """\n{kotlin(body)}\n"""),')
    OUT.write_text(
        "package dev.glypher.core.matrix\n\n"
        "// Made by scripts/make-fonts.py: do not edit by hand, change the script and run it again.\n\n"
        "/** Fonts rasterised from open-licence typefaces (see NOTICE), hard-edged and smooth. */\n"
        "internal object TracedFonts {\n"
        "    val ALL: List<PixelFont> by lazy {\n        listOf(\n" + "\n".join(parts) + "\n        )\n    }\n}\n"
    )
    print(OUT, sum(1 for _ in FONTS), "fonts")


if __name__ == "__main__":
    main()
