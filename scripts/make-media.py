#!/usr/bin/env python3
"""Draws the README's banner and animations from frames the app's own renderer wrote.

  GLYPHER_MEDIA=/tmp/media ./gradlew :core:render:test :core:toys:test --rerun
  python3 scripts/make-media.py /tmp/media        # needs Pillow; writes docs/media/
"""
import base64
import math
import pathlib
import sys

from PIL import Image, ImageDraw, ImageFont

OUT = pathlib.Path(__file__).resolve().parent.parent / "docs/media"
SPANS = [(4, 8), (2, 10), (1, 11), (1, 11)] + [(0, 12)] * 5 + [(1, 11), (1, 11), (2, 10), (4, 8)]
LETTERS = {  # the icon's G, and the rest of the name in the same 5 x 5 cells
    "G": [".###.", "#....", "#.R##", "#...#", ".###."], "L": ["#...", "#...", "#...", "#...", "####"],
    "Y": ["#...#", ".#.#.", "..#..", "..#..", "..#.."], "P": ["####.", "#...#", "####.", "#....", "#...."],
    "H": ["#...#", "#...#", "#####", "#...#", "#...#"], "E": ["#####", "#....", "####.", "#....", "#####"],
    "R": ["####.", "#...#", "####.", "#..#.", "#...#"],
}
CARD, OFF, MUTED = (17, 17, 17), 34, (150, 150, 150)


def shade(v):
    return OFF + round((v / 255) ** 0.6 * (255 - OFF)) if v else OFF


def matrix(draw, frame, x, y, pitch):
    led = pitch * 0.86
    for r, (a, b) in enumerate(SPANS):
        for c in range(a, b + 1):
            v = shade(frame[r * 13 + c])
            px, py = x + c * pitch, y + r * pitch
            draw.rounded_rectangle([px, py, px + led, py + led], pitch * 0.14, fill=(v, v, v))


def rows(source, name):
    for line in (source / name).read_text().split("\n"):
        key, *frames = line.split("|")
        yield key, [base64.b64decode(f) for f in frames]


def font(size):
    for name in ("JetBrainsMonoNL-Regular.ttf", "DejaVuSansMono.ttf"):
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            pass
    return ImageFont.load_default(size)


def save(name, images, ms=50):
    grey = Image.new("P", (1, 1))
    grey.putpalette([v for i in range(48) for v in [round(255 * (i / 47) ** 1.4)] * 3] + [246, 53, 53, 130, 28, 28])
    # One palette for every frame and no dithering, or the dark LEDs would shimmer.
    images = [i.quantize(palette=grey, dither=Image.Dither.NONE) for i in images]
    images[0].save(OUT / name, save_all=True, append_images=images[1:], duration=ms, loop=0, optimize=False, disposal=1)


def grid(name, items, cols, pitch, count, gap=14, pad=16):
    cell = round(13 * pitch) + pad * 2
    lines = -(-len(items) // cols)
    images = []
    for t in range(count):
        im = Image.new("RGB", (cols * (cell + gap) - gap, lines * (cell + gap) - gap))
        d = ImageDraw.Draw(im)
        for k, (_, frames) in enumerate(items):
            x, y = k % cols * (cell + gap), k // cols * (cell + gap)
            d.rounded_rectangle([x, y, x + cell, y + cell], 20, fill=CARD)
            matrix(d, frames[t], x + pad, y + pad, pitch)
        images.append(im)
    save(name, images)


def story(items, pitch=26):
    side = 13 * pitch
    images = []
    big, small = font(40), font(20)
    for k, (caption, frames) in enumerate(items):
        for t, frame in enumerate(frames):
            im = Image.new("RGB", (960, side + 80))
            d = ImageDraw.Draw(im)
            matrix(d, frame, 60, 40, pitch)
            typed = caption[: t // 2 + 1] if t < 44 else caption
            fade = 255 if t < 44 else round(255 * (1 - (t - 43) / 11))
            d.text((480, side / 2 + 10), typed, font=big, fill=(fade, fade, fade))
            for n in range(len(items)):
                on = n == k
                d.rounded_rectangle([482 + n * 26, side / 2 + 80, 494 + n * 26, side / 2 + 92], 3, fill=(255, 255, 255) if on else (50, 50, 50))
            images.append(im)
    save("story.gif", images)


def banner(count=48):
    """The name on one wide sheet of LEDs; ripples of light leave the red one and pass behind the letters."""
    w, h, pitch = 1280, 368, 16
    p, cols, lines = pitch * 2, w // pitch, h // pitch
    word = "GLYPHER"
    x = (cols - sum(len(LETTERS[c][0]) + 1 for c in word) + 1) // 2
    top = (lines - 5) // 2
    lit, red = {}, None
    for c in word:
        for r, row in enumerate(LETTERS[c]):
            for i, ch in enumerate(row):
                if ch != ".":
                    lit[x + i, top + r] = (255, 255, 255)
                if ch == "R":
                    red = (x + i, top + r)
        x += len(LETTERS[c][0]) + 1
    lit[red] = (246, 53, 53)
    near = {(a + i, b + j) for a, b in lit for i in (-1, 0, 1) for j in (-1, 0, 1)}
    images = []
    for t in range(count):
        im = Image.new("RGB", (w * 2, h * 2))
        d = ImageDraw.Draw(im)
        for r in range(lines):
            for c in range(cols):
                v = lit.get((c, r))
                if v is None:
                    away = math.hypot(c - red[0], r - red[1])
                    # Three rings on the sheet at a time, each fading as it travels.
                    wave = max(0.0, math.cos((away / 26 - t / count) * 2 * math.pi)) ** 6
                    edge = min(1.0, (min(c, cols - 1 - c) + 1) / 9) * min(1.0, (min(r, lines - 1 - r) + 1) / 4)
                    level = round((14 + 105 * wave * math.exp(-away / 34) * (0.12 if (c, r) in near else 1)) * edge)
                    v = (level, level, level)
                d.rounded_rectangle([c * p + 2, r * p + 2, c * p + 2 + p * 0.84, r * p + 2 + p * 0.84], p * 0.2, fill=v)
        images.append(im.resize((w, h), Image.LANCZOS))
    save("banner.gif", images, 60)
    images[8].save(OUT / "banner.png", optimize=True)  # still, for the social preview


def logo():
    size = 512
    im = Image.new("RGBA", (size * 2, size * 2))
    d = ImageDraw.Draw(im)
    d.ellipse([0, 0, size * 2 - 1, size * 2 - 1], fill=(0, 0, 0, 255))
    p = size * 2 / 9
    for r, row in enumerate([".###.", "#ooo.", "#oR##", "#ooo#", ".###."]):
        for c, ch in enumerate(row):
            if ch != ".":
                x, y = size + (c - 2.46) * p, size + (r - 2.46) * p
                d.rounded_rectangle([x, y, x + p * 0.92, y + p * 0.92], p * 0.2, fill={"o": (36, 36, 36), "#": (255, 255, 255), "R": (246, 53, 53)}[ch])
    im.resize((size, size), Image.LANCZOS).save(OUT / "logo.png", optimize=True)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    banner()
    logo()
    if len(sys.argv) > 1:
        source = pathlib.Path(sys.argv[1])
        grid("glyphs.gif", list(rows(source, "montage")), 8, 6.6, 72, gap=10, pad=12)
        grid("toys.gif", list(rows(source, "toys")), 8, 6.6, 110, gap=10, pad=12)
        story(list(rows(source, "story")))
