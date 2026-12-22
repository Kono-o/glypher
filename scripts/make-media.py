#!/usr/bin/env python3
"""Draws the README's banner and animations from frames the app's own renderer wrote.

  GLYPHER_MEDIA=/tmp/media ./gradlew :core:render:test :core:toys:test --rerun
  python3 scripts/make-media.py /tmp/media        # needs Pillow and ffmpeg; writes docs/media/
"""
import base64
import math
import pathlib
import subprocess
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFont

OUT = pathlib.Path(__file__).resolve().parent.parent / "docs/media"
SPANS = [(4, 8), (2, 10), (1, 11), (1, 11)] + [(0, 12)] * 5 + [(1, 11), (1, 11), (2, 10), (4, 8)]
LETTERS = {  # the icon's G, and the rest of the name in the same 5 x 5 cells
    "G": [".###.", "#....", "#.R##", "#...#", ".###."], "L": ["#...", "#...", "#...", "#...", "####"],
    "Y": ["#...#", ".#.#.", "..#..", "..#..", "..#.."], "P": ["####.", "#...#", "####.", "#....", "#...."],
    "H": ["#...#", "#...#", "#####", "#...#", "#...#"], "E": ["#####", "#....", "####.", "#....", "#####"],
    "R": ["####.", "#...#", "####.", "#..#.", "#...#"],
}
CARD, OFF, LEVELS = 17, 42, 40
ICONS = [  # what the letters turn into for a moment; the red LED stays where it is
    [".###.", "#...#", "#.R.#", "#...#", ".###."], ["..#.", ".#..", "####", "..#.", ".#.."],
    ["..##.", "..#.#", "..#..", "###..", "###.."], [".#.#.", "#####", "#####", ".###.", "..#.."],
    ["#####", "##.##", "#.#.#", "#...#", "#####"], ["..#..", ".###.", ".###.", "#####", "..#.."],
    [".#.#.", ".#.#.", ".....", "#...#", ".###."],
]


def shade(v):
    return OFF + round((v / 255) ** 0.6 * (255 - OFF)) if v else OFF


_leds = {}


def led(value, pitch, back):
    """One LED: a square with soft corners and a clear dark border, as on the phone."""
    key = value, pitch, back
    if key not in _leds and pitch < 12:  # small ones are drawn pixel by pixel, which is crisper and packs better
        im = Image.new("L", (pitch, pitch), back)
        ImageDraw.Draw(im).rectangle([1, 1, pitch - 2, pitch - 2], fill=value)
        for corner in ((1, 1), (1, pitch - 2), (pitch - 2, 1), (pitch - 2, pitch - 2)):
            im.putpixel(corner, (value + back) // 2)
        _leds[key] = im
    elif key not in _leds:
        size, gap = pitch * 8, pitch * 8 * 0.24
        im = Image.new("L", (size, size), back)
        ImageDraw.Draw(im).rounded_rectangle([gap / 2, gap / 2, size - gap / 2, size - gap / 2], size * 0.14, fill=value)
        _leds[key] = im.resize((pitch, pitch), Image.BOX)
    return _leds[key]


def matrix(im, frame, x, y, pitch, back=0):
    for r, (a, b) in enumerate(SPANS):
        for c in range(a, b + 1):
            v = shade(round(frame[r * 13 + c] / 32) * 32 and min(255, round(frame[r * 13 + c] / 32) * 32))  # few steps keep the files small
            im.paste(led(v, pitch, back), (x + c * pitch, y + r * pitch))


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


def squeeze(source, filters, target, colours=64):
    graph = f"{filters}split[a][b];[a]palettegen=max_colors={colours}[p];[b][p]paletteuse=dither=none:diff_mode=rectangle"
    subprocess.run(["ffmpeg", "-v", "error", "-y", *map(str, source), "-filter_complex", graph, "-loop", "0", str(target)], check=True)


# Which part of each recording to keep, in seconds.
CLIPS = (
    ("home", 1.0, 13.5), ("events", 2.0, 13.5), ("people", 0.5, 25.0), ("studio", 0.5, 38.0), ("text", 0.5, 32.0),
    ("flow", 1.0, 17.5), ("simulator", 0.5, 15.5), ("toys", 0.5, 21.0), ("connect", 0.5, 21.0),
)


def recording(name, video, start, end, hold=1.5):
    """A screen recording from the phone, without its status bar, which may show somebody's notifications,
    or the gesture bar. Made for the (4a) Pro's 1260 x 2800 screen."""
    squeeze(
        ["-ss", start, "-to", end, "-i", video],
        f"fps=12,crop=iw:ih-150-90:0:150,scale=360:-2:flags=lanczos,tpad=stop_mode=clone:stop_duration={hold},",
        OUT / name, 64,
    )
    print(name, round((OUT / name).stat().st_size / 1e6, 2), "MB")


def save(name, images, ms=50, red=False):
    """One palette for every frame and no dithering, or the dark LEDs would shimmer. `ms` may be a list."""
    tones = [round(255 * (i / (LEVELS - 1)) ** 1.5) for i in range(LEVELS)]
    table = Image.new("P", (1, 1))
    table.putpalette([v for t in tones for v in [t] * 3] + ([246, 53, 53, 130, 28, 28, 190, 40, 40] if red else []))
    images = [(i if red else i.convert("RGB")).quantize(palette=table, dither=Image.Dither.NONE) for i in images]
    raw = OUT / f"raw-{name}"
    images[0].save(raw, save_all=True, append_images=images[1:], duration=ms, loop=0, optimize=False, disposal=1)
    # Same colours, a third of the size: ffmpeg stores only the pixels that change.
    squeeze(["-i", raw], "", OUT / name)
    raw.unlink()
    print(name, images[0].size, len(images), "frames", round((OUT / name).stat().st_size / 1e6, 2), "MB")


def grid(name, items, cols, pitch=11, gap=8, pad=10, ms=70):
    cell = 13 * pitch + pad * 2
    lines = -(-len(items) // cols)
    base = Image.new("L", (cols * (cell + gap) - gap, lines * (cell + gap) - gap))
    places = [(k % cols * (cell + gap), k // cols * (cell + gap)) for k in range(len(items))]
    for x, y in places:
        ImageDraw.Draw(base).rounded_rectangle([x, y, x + cell - 1, y + cell - 1], 18, fill=CARD)
    images = []
    for t in range(len(items[0][1])):
        im = base.copy()
        for (_, frames), (x, y) in zip(items, places):
            matrix(im, frames[t], x + pad, y + pad, pitch, CARD)
        images.append(im)
    save(name, images, ms)


def labelled(name, items, cols, pitch=10, gap=8, pad=10, ms=60, size=19):
    """A grid like the one above, each tile named underneath: transitions, effects, fonts and the rest."""
    cell = 13 * pitch + pad * 2
    text = size + 14
    lines = -(-len(items) // cols)
    base = Image.new("L", (cols * (cell + gap) - gap, lines * (cell + text + gap) - gap))
    places = [(k % cols * (cell + gap), k // cols * (cell + text + gap)) for k in range(len(items))]
    d = ImageDraw.Draw(base)
    small = font(size)
    for (label, _), (x, y) in zip(items, places):
        d.rounded_rectangle([x, y, x + cell - 1, y + cell + text - 1], 18, fill=CARD)
        w = d.textlength(label, font=small)
        while w > cell - 12 and len(label) > 4:
            label = label[:-2] + "…"
            w = d.textlength(label, font=small)
        d.text((x + (cell - w) / 2, y + cell - 2), label, font=small, fill=150)
    images = []
    for t in range(len(items[0][1])):
        im = base.copy()
        for (_, frames), (x, y) in zip(items, places):
            matrix(im, frames[t], x + pad, y + pad, pitch, CARD)
        images.append(im)
    save(name, images, ms)


def story(items, pitch=28):
    side = 13 * pitch
    images = []
    big = font(44)
    for k, (caption, frames) in enumerate(items):
        for t, frame in enumerate(frames):
            im = Image.new("L", (1040, side + 60))
            d = ImageDraw.Draw(im)
            matrix(im, frame, 60, 30, pitch)
            typed = caption[: t // 2 + 1] if t < 44 else caption
            fade = 255 if t < 44 else round(255 * (1 - (t - 43) / 11))
            d.text((520, side / 2 - 10), typed, font=big, fill=fade)
            for n in range(len(items)):
                d.rounded_rectangle([522 + n * 28, side / 2 + 64, 535 + n * 28, side / 2 + 77], 3, fill=255 if n == k else 50)
            images.append(im)
    save("story.gif", images)


def soft(frame):
    """A slightly blurred, flattened picture, so shapes one LED apart still count as alike."""
    im = Image.new("L", (15, 15))
    im.paste(Image.frombytes("L", (13, 13), bytes(round((v / 255) ** 0.5 * 255) for v in frame)), (1, 1))
    wide = ImageChops.add(im.resize((5, 5), Image.BOX).resize((15, 15), Image.BILINEAR), im, 2)
    return wide.tobytes()


def apart(a, b):
    return sum(abs(x - y) for x, y in zip(a, b)) / (sum(a) + sum(b) + 1)


def montage(items, cuts=44, pitch=32):
    """Match cuts: every clip ends on a picture that the next one, an unrelated glyph, starts with."""
    clips = []
    for key, frames in items:
        glyph, label = key.split("~", 1)
        if len(label) <= 15:
            clips.append((glyph, label, frames, [soft(f) if sum(v > 60 for v in f) > 14 else None for f in frames]))
    used, at, start = set(), next(i for i, c in enumerate(clips) if c[0] == "clock.flip"), 0
    shots = []
    groups = []
    for n in range(cuts):
        glyph, label, frames, shapes = clips[at]
        length = 12 if n < 3 else 8 if n < 12 else 6 if n < 34 else 4 if n < cuts - 1 else 12
        used.add(at)
        groups.append(glyph.split(".")[0])
        shots.append((label, [frames[min(start + i, len(frames) - 1)] for i in range(length)]))
        end = shapes[min(start + length - 1, len(frames) - 1)] or next(s for s in shapes if s)
        best = None
        for i, (g, _, f, s) in enumerate(clips):
            if i in used or g.split(".")[0] in groups[-4:]:
                continue
            for t in range(0, len(f) - 12, 3):
                if s[t]:
                    d = apart(end, s[t])
                    # The same drawing again is no cut at all; a glyph that stands still is a dull one.
                    d += 0.5 if d < 0.05 else 0
                    d += 0.12 if f[t] == f[t + 6] else 0
                    if best is None or d < best[0]:
                        best = d, i, t
        _, at, start = best
    side, images = 13 * pitch, []
    big, small = font(46), font(24)
    for n, (label, frames) in enumerate(shots):
        for frame in frames:
            im = Image.new("L", (1200, side + 60))
            d = ImageDraw.Draw(im)
            matrix(im, frame, 50, 30, pitch)
            d.text((540, side / 2 - 34), label, font=big, fill=255)
            d.text((542, side / 2 + 38), f"{n + 1:02d} / {cuts}", font=small, fill=120)
            done = (n + 1) / cuts
            for i in range(44):
                d.rectangle([542 + i * 13, side / 2 + 88, 550 + i * 13, side / 2 + 96], fill=255 if i < done * 44 else 42)
            images.append(im)
    save("montage.gif", images, 70)
    print(" > ".join(label for label, _ in shots))


def banner(count=96):
    """The name on one wide sheet of LEDs. Rings of light leave the red one, the letters become icons and come back."""
    w, h, pitch = 1600, 420, 20
    cols, lines = w // pitch, h // pitch
    word = "GLYPHER"
    x = (cols - sum(len(LETTERS[c][0]) + 1 for c in word) + 1) // 2
    top = (lines - 5) // 2
    letters, icons, red = set(), set(), None
    for c, icon in zip(word, ICONS):
        for r in range(5):
            for i, ch in enumerate(LETTERS[c][r]):
                if ch != ".":
                    letters.add((x + i, top + r))
                if ch == "R":
                    red = (x + i, top + r)
            icons |= {(x + i, top + r) for i, ch in enumerate(icon[r]) if ch != "."}
        x += len(LETTERS[c][0]) + 1
    near = {(a + i, b + j) for a, b in letters | icons for i in (-1, 0, 1) for j in (-1, 0, 1)}
    cells = {}

    def cell(v):
        v = tuple(min(255, n // 4 * 4) for n in v)
        if v not in cells:
            big = Image.new("RGB", (pitch * 8, pitch * 8))
            ImageDraw.Draw(big).rounded_rectangle([14, 14, pitch * 8 - 14, pitch * 8 - 14], pitch * 1.3, fill=v)
            cells[v] = big.resize((pitch, pitch), Image.BOX)
        return cells[v]

    def ramp(v):
        return max(0.0, min(1.0, v))

    images = []
    for t in range(count):
        im = Image.new("RGB", (w, h))
        # Two fronts leave the red LED: the first turns letters into icons, the second turns them back.
        out, back = (t - 38) * 3.6, (t - 70) * 3.6
        for r in range(lines):
            for c in range(cols):
                away = math.hypot(c - red[0], r - red[1])
                ring = max(0.0, math.cos((away / 27.5 - t * 3 / count) * 2 * math.pi)) ** 6 * math.exp(-away / 45)
                front = max(ramp(1 - abs(away - f) / 2.2) if f > 0 else 0 for f in (out, back))
                edge = min(1.0, (min(c, cols - 1 - c) + 1) / 9) * min(1.0, (min(r, lines - 1 - r) + 1) / 4)
                sheet = (16 + 105 * ring * (0.15 if (c, r) in near else 1) + 120 * front * math.exp(-away / 60)) * edge
                turned = ramp((out - away) / 2) * (1 - ramp((back - away) / 2))
                lit = ((c, r) in letters) * (1 - turned) + ((c, r) in icons) * turned
                glint = ramp(1 - abs((c + r) - (t - 8) * 2.6) / 4) if t < 38 else 0
                level = max(sheet, lit * (214 + 41 * max(glint, front)))
                if (c, r) == red:
                    beat = 0.5 + 0.5 * math.cos(t * 3 / count * 2 * math.pi)
                    v = (round(200 + 46 * beat), round(40 + 13 * beat), round(40 + 13 * beat))
                else:
                    v = (round(level),) * 3
                im.paste(cell(v), (c * pitch, r * pitch))
        images.append(im)
    save("banner.gif", images, 70, red=True)
    images[0].save(OUT / "banner.png", optimize=True)  # still, for the social preview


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
        story(list(rows(source, "story")))
        grid("glyphs.gif", list(rows(source, "wall")), 8)
        grid("toys.gif", list(rows(source, "toys")), 8, ms=50)
        grid("animals.gif", list(rows(source, "animals")), 7, pitch=9)
        grid("people.gif", list(rows(source, "people")), 8)
        grid("signals.gif", list(rows(source, "signals")), 8)
        montage(list(rows(source, "every")))
        grid("charging.gif", list(rows(source, "charging")), 8)
        labelled("transitions.gif", list(rows(source, "transitions")), 8, ms=50)
        labelled("effects.gif", list(rows(source, "effects")), 8, ms=50)
        labelled("particles.gif", list(rows(source, "particles")), 8, ms=50)
        labelled("fonts.gif", list(rows(source, "fonts")), 8, ms=50, size=16)
        labelled("apps.gif", list(rows(source, "apps")), 8)
        labelled("variables.gif", list(rows(source, "variables")), 8)
    # Screen recordings, if there are any: home.mp4, studio.mp4 and so on (adb shell screenrecord).
    for name, start, end in CLIPS:
        if len(sys.argv) > 2 and (clip := pathlib.Path(sys.argv[2]) / f"{name}.mp4").exists():
            recording(f"app-{name}.gif", clip, start, end)
