#!/usr/bin/env python3
"""Draws the developer guide's glyphs from frames the app's own renderer wrote.

  GLYPHER_GUIDE=/tmp/guide ./gradlew :connect:testDebugUnitTest --rerun
  python3 scripts/make-guide-media.py /tmp/guide        # needs Pillow; writes guide/src/media/
"""
import base64
import pathlib
import sys

from PIL import Image, ImageDraw

OUT = pathlib.Path(__file__).resolve().parent.parent / "guide/src/media"
SPANS = [(4, 8), (2, 10), (1, 11), (1, 11)] + [(0, 12)] * 5 + [(1, 11), (1, 11), (2, 10), (4, 8)]
PITCH, PAD, BACK, OFF = 14, 13, 17, 42


def picture(frame):
    """A dark disc with the LEDs on it, on nothing, so it sits on any page."""
    size = 13 * PITCH + 2 * PAD
    big = Image.new("L", (size * 3, size * 3), 0)
    ImageDraw.Draw(big).ellipse([0, 0, size * 3 - 1, size * 3 - 1], fill=255)
    mask = big.resize((size, size), Image.LANCZOS).point(lambda v: 255 if v > 127 else 0)
    im = Image.new("L", (size, size), BACK)
    d = ImageDraw.Draw(im)
    for y, (a, b) in enumerate(SPANS):
        for x in range(a, b + 1):
            v = min(255, round(frame[y * 13 + x] / 16) * 16)
            v = OFF + round((v / 255) ** 0.6 * (255 - OFF)) if v else OFF
            d.rounded_rectangle([PAD + x * PITCH + 1, PAD + y * PITCH + 1, PAD + (x + 1) * PITCH - 2, PAD + (y + 1) * PITCH - 2], 2, fill=v)
    return im, mask


def main(source, filename="examples"):
    OUT.mkdir(parents=True, exist_ok=True)
    for line in (pathlib.Path(source) / filename).read_text().split("\n"):
        name, *frames = line.split("|")
        images = []
        for f in frames:
            grey, mask = picture(base64.b64decode(f))
            p = grey.point(lambda v: v // 4 + 1).convert("P")
            p.putpalette([0, 0, 0] + [c for i in range(1, 256) for c in [min(255, (i - 1) * 4 + 2)] * 3])
            p.paste(0, mask=mask.point(lambda v: 255 - v))
            images.append(p)
        images[0].save(OUT / f"{name}.gif", save_all=True, append_images=images[1:], duration=50, loop=0, transparency=0, disposal=2, optimize=False)
    print(len(list(OUT.glob("*.gif"))), "pictures,", sum(f.stat().st_size for f in OUT.glob("*.gif")) // 1000, "kB")


main(sys.argv[1])
if (pathlib.Path(sys.argv[1]) / "recipes").exists():
    main(sys.argv[1], "recipes")
