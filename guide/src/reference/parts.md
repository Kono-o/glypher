# Widgets, particles, effects, transitions

The same names work in the library (`Transition.IRIS`), in a pack (`"IRIS"`), and in Studio, where you can see them all move.

## Widgets

In code, `ring`, `fill`, `bar`, `dots`, `dial` and `number` cover the common ones. The rest go through
`Layer.widget(kind, name, value)`. Settings are added with `.set(name, value)`.

| Kind | Shows | Settings |
|---|---|---|
| `PROGRESS_RING` | a ring that fills | `thick` 1–4, `segments`, `start` degrees, `ccw`, `dim`, `sweep` fills up as it appears, `pulse` |
| `LEVEL_FILL` | the whole matrix filling | `from` bottom, top, left, right or centre; `wave`, `height`, `speed`, `dim` |
| `BAR` | a bar with its number | `y`, `thick`, `dim`, `number` |
| `DOT_FILL` | LEDs lighting one by one | `order` bottom, spiral, centre or scatter; `dim` |
| `NEEDLE` | a dial | `number`, `ticks`, `sweep` degrees |
| `STEPS` | stairs of bars | `bars` |
| `BATTERY` | a battery filling | `upright` |
| `HOURGLASS` | sand running down | |
| `CUP` | a cup that empties | `steam` |
| `ROLLING` | text whose characters move as they change | `font`, `x`, `y`, `style` roll, drop, slide, flip, fade or dissolve; `spin` |
| `BIG_VALUE` | up to three large digits | `font` 5x7 or 3x5 |
| `TIMER` | time since the glyph appeared | |
| `CLOCK_STACKED`, `CLOCK_ANALOG`, `CLOCK_ARCS`, `CLOCK_ORBIT`, `CLOCK_BINARY`, `CLOCK_HOUR_RING` | the time | see Studio |
| `MOON` | tonight's moon | |

Every gauge takes `min` and `max`, the values that count as empty and full (`range(0.0, 30.0)` in code).

**Fonts** for text and numbers: `3x5`, `4x5`, `5x7`, `round`, `serif`, `garamond`, `lcd`, `arcade`, `smooth-serif` and the others in Studio's font list (every id is in `PixelFont.kt`). An unknown name falls back to `3x5`.

## Particles

Each takes `periodMs`, how long one round lasts, unless it says otherwise. All of them also take `bright` (0–1), `hole` and
`reach` (the radius of a dark centre, and of the whole), `shiftX`, `shiftY` and `turn` (degrees).

| Kind | Looks like |
|---|---|
| `BREATHE` | Whole disc (or just the ring, ring=1) fades in and out. Settings: `periodMs`, `min`, `max`, `ring`. |
| `SPARKLE` | Random twinkling LEDs. Settings: `density` (0..1), `fadeMs`. |
| `RIPPLE` | Rings expanding from the centre. Settings: `periodMs`, `width`, `rings` (staggered copies). |
| `ORBIT` | A comet running around the outer ring. Settings: `periodMs`, `tail`. |
| `EQUALIZER` | Mirrored bars bouncing around the middle row. Settings: `bars`, `gap`, `speed`, `amp` (0..1). |
| `SPIN` | Arms sweeping round the centre with a fading trail. Settings: `periodMs`, `arms`, `radius`, `inner`, `trail` (radians). |
| `CHASE` | Ring split into lit/dim segments that rotate. Settings: `periodMs`, `segments`, `duty` (0..1), `dim`. |
| `RISE` | Bubbles rising from the bottom. Settings: `count`, `speed` (rows per second). |
| `SCAN` | A bright line sweeping up and down with a trail. Settings: `periodMs`. |
| `HEARTBEAT` | Two quick beats then a rest, like a pulse. Settings: `periodMs`, `max`, `ring`. |
| `BURST` | Spokes shooting out from the centre. Settings: `periodMs`, `spokes`. |
| `GRAVITY` | Particles spiralling into the centre. Settings: `periodMs`, `count`. |
| `FOUNTAIN` | Particles thrown up from the bottom edge and falling back. |
| `HELIX` | Two strands winding round each other. |
| `METEORS` | Diagonal streaks falling across the matrix. |
| `AURORA` | Slow ribbons of light. |
| `PULSAR` | A ring of particles breathing in and out of shape. |
| `WARP` | Stars streaking out of the centre, accelerating. |
| `RAIN` | Drops running down the columns. |
| `FIREWORKS` | Rockets that climb and burst. Settings: `style` (0 peony, 1 ring, 2 willow, 3 crackle, 4 palm, 5 all in turn), `rockets`, `spread`, `gravity`. |
| `LIGHTNING` | Jagged bolts that strike, flicker and fade. Settings: `periodMs`, `count` (bolts per strike). |
| `WAVEFORM` | A voice-like waveform running right to left. Settings: `speed`, `amp`, `gap`. |
| `SPIRAL` | Arms of light winding out of the centre. Settings: `periodMs`, `arms`. |
| `PLASMA` | Slow interference blobs. Settings: `periodMs`. |
| `SNAKE` | A snake wandering over the matrix. Settings: `periodMs` (per lap), `tail`. |
| `CONFETTI` | Scraps tumbling down, swaying. Settings: `periodMs`, `count`. |
| `ATOM` | Electrons on tilted orbits. Settings: `periodMs`, `count`. |
| `FLAME` | Fire licking up from the bottom edge. Settings: `periodMs` (per row climbed), `amp` (height, 0..1). |
| `SNOW` | Flakes drifting down. Settings: `periodMs`, `count`, `wind`, `pile` (rows of settled snow). |
| `EMBERS` | Glowing specks rising and dying. Settings: `periodMs`, `count`, `wind`. |
| `FIREFLIES` | Points of light wandering and blinking. Settings: `periodMs`, `count`. |
| `SPARKLER` | A hand-held sparkler spitting in every direction. Settings: `periodMs`, `count`, `spread`. |
| `EXPLOSION` | One blast after another from the centre. Settings: `periodMs`, `count`, `gravity`. |
| `VOLCANO` | Lava thrown out of a cone. Settings: `periodMs`, `count`, `spread`. |
| `GALAXY` | Stars turning round a bright core. Settings: `periodMs`, `count`, `arms`. |
| `TORNADO` | A funnel of debris. Settings: `periodMs`, `count`. |
| `CODE` | Glowing columns of falling code. Settings: `periodMs`, `count`, `tail`. |
| `BALLS` | Balls bouncing on the rim. Settings: `periodMs`, `count`. |
| `RADAR` | A sweeping beam that lights up targets. Settings: `periodMs`, `count`. |
| `LAVA` | Slow blobs that merge and part. Settings: `periodMs`, `count`. |
| `SWARM` | A flock turning together. Settings: `periodMs`, `count`. |
| `BLOOM` | Petals opening and closing. Settings: `periodMs`, `count` (petals). |
| `TUNNEL` | A square tunnel rushing past. Settings: `periodMs`, `count` (sides). |
| `SMOKE` | Puffs rising, widening and thinning. Settings: `periodMs`, `count`, `wind`. |
| `STARFIELD` | Layers of stars drifting sideways, twinkling. Settings: `periodMs`, `count`. |
| `SHOOTING_STARS` | Now and then a star shooting across. Settings: `periodMs`, `count`. |
| `DUST` | Motes wandering in a draught. Settings: `periodMs`, `count`. |
| `PUDDLE` | Drops landing, each spreading a ring. Settings: `periodMs`, `count`. |
| `GAS` | Molecules bouncing round a box. Settings: `periodMs`, `count`, `speed`. |
| `WATERFALL` | Water pouring from the top, splashing at the bottom. Settings: `periodMs`, `count`, `width`. |
| `WELDING` | Sparks raining from a point. Settings: `periodMs`, `count`. |
| `CHARGE` | Charge drawn in to the middle until it flashes. Settings: `periodMs`, `count`. |
| `CURRENT` | Packets of charge climbing up wires. Settings: `periodMs`, `lanes`. |
| `WHIRLPOOL` | Particles circling a drain. Settings: `periodMs`, `count`. |
| `PETALS` | Petals drifting down, turning. Settings: `periodMs`, `count`, `wind`. |
| `COMETS` | Comets on tilted ellipses. Settings: `periodMs`, `count`. |
| `PULSE_RINGS` | Soft rings breathing out from the middle. Settings: `periodMs`, `rings`. |

## Effects

An effect works on one layer. `amount` runs from 0 to 1.

| Kind | Does |
|---|---|
| `PULSE`, `BLINK`, `STROBE`, `TWINKLE`, `SHIMMER`, `RADIATE` | Brightness over time. |
| `SHAKE`, `WOBBLE`, `BOB`, `WAVE`, `SWING`, `SPIN`, `ZOOM`, `SCROLL_X`, `SCROLL_Y`, `GLITCH` | Movement. |
| `ECHO` | Repeats of earlier moments, like a light trail. |
| `TYPE_ON`, `SPOTLIGHT`, `EVAPORATE` | Reveal and hide. |
| `SPARKS`, `EMBERS`, `CRUMBLE`, `DRIP`, `FIREWORK`, `SNOWFALL`, `ORBITERS`, `DUST` | Particles given off by the lit LEDs. |
| `SHOCKWAVE`, `RAIN_LIT`, `STROKE`, `HEARTBEAT` | Light and shape travelling through the picture. |
| `GLOW`, `OUTLINE`, `PIXELATE`, `THIN`, `HALFTONE`, `HARD_EDGE`, `INVERT`, `MIRROR`, `KALEIDOSCOPE`, `VIGNETTE`, `SCANLINES`, `DITHER` | Shape and tone; these don't move by themselves. |

## Transitions

For events (`transition`, `leave`, `introHandover`, `outroHandover`) and for layers (`enter`, `exit`).

| Kind | Does |
|---|---|
| `CUT` | Instant switch. |
| `FADE` | Cross-fade. |
| `DIP` | The old glyph fades out completely before the new one fades in. |
| `DISSOLVE` | LEDs flip over one by one in a fixed random order, like a dot-matrix refresh. |
| `WIPE_DOWN` | A line sweeps from top to bottom. |
| `WIPE_UP` | A line sweeps from bottom to top. |
| `SWEEP` | A clock hand sweeps round clockwise from 12. |
| `IRIS` | A circle opens from the centre. |
| `PUSH_UP` | The old glyph slides up and away as the new one rises in. |
| `STARDUST` | Every lit LED flies outwards while the new picture's LEDs fly in. |
| `VORTEX` | The new glyph spirals out of the centre. |
| `SHUTTER` | Opens from the middle row to the top and bottom. |
| `PLASMA` | A ragged, glowing front burns outwards. |
| `RECHARGE` | The old glyph streams off the top as the new one rises in, LED by LED. |
| `SPLIT` | Odd and even rows slide in from opposite sides. |
| `CURTAIN` | Opens from the middle column to both sides. |
| `GLITCH` | Rows jitter sideways and swap over one at a time. |
| `ZAP` | A lightning bolt strikes, the matrix flashes, and the new glyph is left glowing. |
| `DIAGONAL` | Corner to corner. |
| `BLINDS` | Four slats open together. |
| `CHECKER` | Squares of a chessboard turn over, one colour after the other. |
| `RIPPLE` | A wave runs outwards with echoes behind it. |
| `STARBURST` | Spokes shoot out and fill in. |
| `PUSH_DOWN`, `PUSH_LEFT`, `PUSH_RIGHT` | Like `PUSH_UP`, the other ways. |
| `ZOOM` | The old glyph rushes past; the new one grows out of the centre. |
| `FLIP` | Turns over like a coin. |
| `MELT` | The old glyph drips away. |
| `RAINFALL` | The new glyph falls in, drop by drop. |
| `WAVEFORM` | Opens along a jumping waveform. |
| `PIXELATE` | Breaks into big blocks and sharpens again. |
| `BOUNCE` | The new glyph drops in and bounces. |
| `FLASH` | Everything lights up, and the new glyph is there when it fades. |

An event without a transition uses the one the person chose in Glypher, which is a good default.

## Blending

How a layer meets those below it. Set it with `blend(Blend.SUBTRACT)`.

| Kind | Does |
|---|---|
| `NORMAL` | Replace lower layers where this layer is non-zero. |
| `MAX` | Brighter of the two values (the natural "light" blend; default). |
| `ADD` | Sum, clamped to 255. |
| `SUBTRACT` | Lower minus this layer, clamped to 0. Good for "cut-outs". |
| `MULTIPLY` | Multiply (this layer acts as a brightness mask for everything below). |
| `MASK` | Show lower layers only where this layer is lit. |

## Built-in glyphs

Events can show Glypher's own glyphs by id. A few that suit apps:

`builtin.success.check`, `builtin.success.thumb`, `builtin.success.heart`, `builtin.success.star`, `builtin.success.trophy`,
`builtin.success.fireworks`, `builtin.success.download`, `builtin.fail.cross`, `builtin.fail.sad`, `builtin.fail.shake`,
`builtin.alert.exclaim`, `builtin.alert.siren`, `builtin.timer.tea`, `builtin.timer.hourglass`, `builtin.progress.orbit`,
`builtin.progress.waveform`, `builtin.nav.radar`, `builtin.fun.confetti`, `builtin.ambient.galaxy`

Pick any of the others in Studio, and the export has its id.
