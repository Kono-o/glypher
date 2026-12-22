# The .glypher file

A pack is JSON. Glypher writes it for you, and you only need this page to edit one by hand or make one with a script.

```json
{
  "format": "glypher-pack",
  "version": 1,
  "device": "25111p",
  "name": "Reps",
  "about": "Sets, reps and rest on the back of the phone",
  "author": "You",
  "website": "https://example.com",
  "privacy": "https://example.com/privacy",
  "contact": "you@example.com",

  "events": [
    { "id": "set_done", "name": "Set done", "about": "The moment you finish a set",
      "kind": "moment", "glyph": "builtin.success.thumb" },

    { "id": "resting", "name": "Resting", "kind": "state", "glyph": "rest_ring",
      "transition": "IRIS", "endsWith": "rest", "then": "set_done", "maxMinutes": 30 }
  ],

  "values": [
    { "id": "reps", "name": "Reps", "about": "Reps done in this set", "kind": "number",
      "sample": "12", "max": 30, "unit": "reps" },
    { "id": "rest", "name": "Rest", "kind": "timer", "sample": "90" },
    { "id": "side", "name": "Side", "kind": "text", "choices": ["Left", "Right"] }
  ],

  "glyphs": [
    { "id": "rest_ring", "name": "Rest ring", "layers": [
      { "id": "ring", "name": "Ring",
        "source": { "type": "widget", "kind": "PROGRESS_RING", "params": { "value": "{rest.left}" } } },
      { "id": "left", "name": "Seconds left",
        "source": { "type": "widget", "kind": "ROLLING",
                    "params": { "value": "{rest.seconds}", "font": "4x5", "y": "4" } } }
    ] }
  ]
}
```

`format`, `version` and `device` are always as above. `website`, `privacy` and `contact` (a web address or an email) are
optional and show on your app's About page in Glypher; only `https://`, `http://` and `mailto:` links are opened. All ids are lower-case letters, digits and `_`, start with a letter and
have at most 32 characters.

## Events

Within a priority group, earlier events take precedence by default. See [the workout example](../workout.md) for two states that overlap.

| Field | |
|---|---|
| `id` | what your code says |
| `name`, `about` | what people read |
| `kind` | `"moment"` (if left out) or `"state"` |
| `glyph` | one of your glyphs, or a [built-in one](parts.md#built-in-glyphs) |
| `intro` | a glyph played once before it |
| `outro` | a glyph played once after it; states only |
| `transition`, `leave` | [how it comes and goes](parts.md#transitions) |
| `introHandover`, `outroHandover` | between intro, glyph and outro |
| `onTop` | `true` draws it over what's showing |
| `loops` | how often a moment plays, 1 to 20 |
| `maxMinutes` | a state's time limit: 240 if left out, 1440 at most |
| `endsWith` | a timer value that ends the state |
| `then` | a moment to play when that timer runs out |

## Values

| Field | |
|---|---|
| `id`, `name` | Stable code identifier and editable display label |
| `about` | what it is, in a sentence |
| `kind` | `"text"` (if left out), `"number"` or `"timer"` |
| `sample` | shown while designing. For a timer, its length in seconds |
| `min`, `max` | a number's range, 0 to 100 if left out. Gauges fill across it |
| `unit` | what a number counts, shown after it: `"reps"`, `"kg"` |
| `step` | the smallest change of a number, 1 if left out |
| `choices` | for text that is one of a few things, the things it can say |

## Glyphs

| Field | |
|---|---|
| `id`, `name`, `description` | Design identifier, title and optional notes |
| `cycleMs` | the length of one round. Leave it out for live values without a timeline |
| `layers` | bottom to top |

A **layer** has an `id`, a `name` and a `source`. These are optional: `startMs`, `endMs`, `opacity`, `brightness` (0.1–2), `blend`, `transform`
(`offsetX`, `offsetY`, `rotation`, `flipH`, `flipV`), `keyframes`, `effects` (`kind`, `amount`, `periodMs`), `enter` and
`exit` (`kind`, `ms`), `speed`, `freeRun`, `reverse`, `visible`.

A **keyframe** has `atMs` (from when the layer appears), `x`, `y`, `opacity` and `ease` (`SMOOTH`, `LINEAR` or `HOLD`).

A **source** is one of:

| `type` | Fields |
|---|---|
| `"frames"` | `frames`: a list of `pixels` and `durationMs`; `loop`: `LOOP`, `ONCE` or `PING_PONG` |
| `"text"` | `template`, `font`, `y`, `mode` (`STATIC`, `MARQUEE`, `AUTO`), `speed`, `align`, `style` |
| `"widget"` | `kind` and `params`, where every value is a string |
| `"generator"` | a particle `kind`, and `params`, where every value is a number |

`pixels` is Base64 of 169 bytes: 13 rows of 13, each 0 (dark) to 255.

## Making drawings with a script

```python
import base64

rows = [".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."]
px = bytearray(169)
top, left = (13 - len(rows)) // 2, (13 - len(rows[0])) // 2
for y, row in enumerate(rows):
    for x, c in enumerate(row):
        px[(top + y) * 13 + left + x] = 255 if c == "#" else 0
print(base64.b64encode(px).decode())
```
