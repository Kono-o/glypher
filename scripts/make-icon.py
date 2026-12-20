#!/usr/bin/env python3
"""Writes the launcher icon: a G on a 5 x 5 patch of matrix with two empty rings of cells round it."""
import pathlib

G = [".###.", "#ooo.", "#oR##", "#ooo#", ".###."]
VISIBLE, CANVAS = 72, 108          # dp: what a launcher shows of the adaptive icon's canvas
PITCH = VISIBLE / 9                # 5 cells and two rings of padding, the weight of Nothing's own Glyph icon
LED, RADIUS = PITCH * 0.92, PITCH * 0.2
RES = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/drawable"


def led(cx, cy):
    x, y, s, r = cx - LED / 2 + RADIUS, cy - LED / 2, LED - 2 * RADIUS, RADIUS
    arc = f"a{r:.2f},{r:.2f} 0,0 1"
    return (f"M{x:.2f},{y:.2f}h{s:.2f}{arc} {r:.2f},{r:.2f}v{s:.2f}{arc} -{r:.2f},{r:.2f}"
            f"h-{s:.2f}{arc} -{r:.2f},-{r:.2f}v-{s:.2f}{arc} {r:.2f},-{r:.2f}z")


def path(kinds, color):
    cells = [led(CANVAS / 2 + (x - 2) * PITCH, CANVAS / 2 + (y - 2) * PITCH)
             for y, row in enumerate(G) for x, c in enumerate(row) if c in kinds]
    return f'    <path android:fillColor="{color}" android:pathData="{" ".join(cells)}" />'


def vector(name, comment, *paths):
    (RES / name).write_text(f"""<?xml version="1.0" encoding="utf-8"?>
<!-- {comment} Made by scripts/make-icon.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{CANVAS}dp" android:height="{CANVAS}dp"
    android:viewportWidth="{CANVAS}" android:viewportHeight="{CANVAS}">
""" + "\n".join(paths) + "\n</vector>\n")


vector("ic_launcher_foreground.xml", "A G on a small Glyph Matrix: lit LEDs white, one red, the rest dark.",
       path("o", "#FF242424"), path("#", "#FFFFFFFF"), path("R", "#FFF63535"))
vector("ic_launcher_monochrome.xml", "The same G for themed icons.", path("#R", "#FFFFFFFF"))


def splash():
    """The same G, switched on LED by LED from the red one outwards. Half a second in all."""
    cells, targets = [], []
    for y, row in enumerate(G):
        for x, kind in enumerate(row):
            if kind == ".":
                continue
            color = {"o": "#FF242424", "#": "#FFFFFFFF", "R": "#FFF63535"}[kind]
            name, delay = f"led{x}{y}", 0 if kind == "R" else round(70 + 85 * ((x - 2) ** 2 + (y - 2) ** 2) ** 0.5)
            cx, cy = CANVAS / 2 + (x - 2) * PITCH, CANVAS / 2 + (y - 2) * PITCH
            cells.append(f"""            <group android:name="{name}" android:pivotX="{cx:.2f}" android:pivotY="{cy:.2f}" android:scaleX="0" android:scaleY="0">
                <path android:fillColor="{color}" android:pathData="{led(cx, cy)}" />
            </group>""")
            moves = "".join(f"""
                    <objectAnimator android:propertyName="{p}" android:valueFrom="0" android:valueTo="1" android:startOffset="{delay}"
                        android:duration="210" android:interpolator="@android:interpolator/overshoot" />""" for p in ("scaleX", "scaleY"))
            targets.append(f"""    <target android:name="{name}">
        <aapt:attr name="android:animation">
            <set>{moves}
            </set>
        </aapt:attr>
    </target>""")
    (RES / "splash.xml").write_text(f"""<?xml version="1.0" encoding="utf-8"?>
<!-- {splash.__doc__} Made by scripts/make-icon.py. -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt">
    <aapt:attr name="android:drawable">
        <vector android:width="{CANVAS}dp" android:height="{CANVAS}dp" android:viewportWidth="{CANVAS}" android:viewportHeight="{CANVAS}">
""" + "\n".join(cells) + """
        </vector>
    </aapt:attr>
""" + "\n".join(targets) + "\n</animated-vector>\n")


splash()


def toy():
    """What Nothing's Always-on Glyph Toy list shows: the icon's G, pixel for pixel, on the 13 x 13 matrix."""
    size, pitch = 512, 32.0  # the matrix keeps the margin inside the disc that the other toys' pictures have
    lit, r = pitch * 0.86, 4.0
    spans = [(4, 8), (2, 10), (1, 11), (1, 11)] + [(0, 12)] * 5 + [(1, 11), (1, 11), (2, 10), (4, 8)]
    cells = {"o": [], "#": [], "R": []}
    for y, (a, b) in enumerate(spans):
        for x in range(a, b + 1):
            kind = G[y - 4][x - 4] if 4 <= x <= 8 and 4 <= y <= 8 else "."
            px, py, s = size / 2 + (x - 6) * pitch - lit / 2 + r, size / 2 + (y - 6) * pitch - lit / 2, lit - 2 * r
            arc = f"a{r:g},{r:g} 0,0 1"
            cells["o" if kind == "." else kind].append(
                f"M{px:.1f},{py:.1f}h{s:.1f}{arc} {r:g},{r:g}v{s:.1f}{arc} -{r:g},{r:g}h-{s:.1f}{arc} -{r:g},-{r:g}v-{s:.1f}{arc} {r:g},-{r:g}z")
    paths = "\n".join(f'    <path android:fillColor="{c}" android:pathData="{" ".join(cells[k])}" />'
                      for k, c in (("o", "#FF1C1C1C"), ("#", "#FFFFFFFF"), ("R", "#FFF63535")))
    out = RES.parents[4] / "engine/src/main/res/drawable/img_toy_preview.xml"
    out.write_text(f"""<?xml version="1.0" encoding="utf-8"?>
<!-- {toy.__doc__} Made by scripts/make-icon.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="512dp" android:height="512dp"
    android:viewportWidth="512" android:viewportHeight="512">
    <path android:fillColor="#FF000000" android:pathData="M256,0a256,256 0,1 1,-0.1 0z" />
{paths}
</vector>
""")


toy()
