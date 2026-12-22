# Glyphs made in code

Use a live value when only a number or label changes. Use a generated glyph when the shape itself depends on data, such as a route, a chart or a game board.

The examples use `import dev.glypher.connect.*` and `import kotlin.math.*`. The first example assumes an event called `arrived`, a placeholder glyph called `route` and a value called `km`. For a downloadable version with matching event and glyph IDs, see [Run route and distance](recipes/play.md#run-route-and-distance).

```kotlin
val points = listOf(intArrayOf(2, 5), intArrayOf(5, 2), intArrayOf(7, 4), intArrayOf(10, 3), intArrayOf(10, 5))

val route = Glyph.create("route").length(2600)
    .add(Layer.path(1000, points).exit(Transition.FADE, 300))
    .add(Layer.text("{km}").y(7).from(900)
        .enter(Transition.PUSH_UP, 300)
        .exit(Transition.FADE, 300))

glypher.setGlyph(route).moment("arrived", mapOf("km" to 5.2))
```

<div class="row"><figure><img src="media/route.gif" alt="A line drawing itself, then 5.2 pushing up below it">route</figure></div>

`setGlyph` puts it in your pack under its id. If the pack already has a `route`, this one replaces it, and the event that shows
`route` picks it up. So ship a placeholder with the same id, and your event has something to show from the start.

It's a normal glyph. People can open it in Studio, take the layers apart and change them.

## Layers

A glyph is a stack of layers, the first at the bottom. Each `Layer.` method starts one:

| | |
|---|---|
| `drawing(rows…)` | a picture made of strings |
| `animation(ms, pictures…)` | several, one after another |
| `path(ms, points)` | a line that draws itself |
| `script(ms, fps) { p, t -> … }` | [calculated pictures](#scripts) |
| `text("{km} km")` | text, scrolling when it's too long |
| `number("{reps}")` | digits that roll when they change |
| `ring`, `fill`, `bar`, `dots`, `dial` | gauges |
| `particles(Particles.SNOW)` | light that moves by itself |
| `widget("CUP", …)` | [anything else](reference/parts.md) |

## Drawing with strings

`#` is a lit LED, `1` to `9` are dimmer ones, and anything else is dark. Small pictures are centred.

<div class="beside">
<img src="media/hello.gif" alt="A heart zooming in, beating and bursting">
<div>

```kotlin
Glyph.create("hello").length(1600)
    .add(Layer.drawing(
        ".##.##.",
        "#######",
        "#######",
        ".#####.",
        "..###..",
        "...#...")
        .enter(Transition.ZOOM, 300)
        .effect(Effect.HEARTBEAT, 0.6f, 800)
        .exit(Transition.STARDUST, 400))
```

</div>
</div>

## Timing

`length` is one round, in milliseconds. A moment plays it once, a state repeats it. Within that round:

- `from(900)` starts a layer later, and `between(500, 2000)` also ends it.
- `enter` and `exit` bring the layer in and take it away, with any [transition](reference/parts.md#transitions).
- `effect` adds one of 44 [effects](reference/parts.md#effects), for as long as the layer shows.

Leave `length` out for glyphs that only show live values, such as a timer ring.

## Keyframes

`key` says where a layer is at a moment and how bright. Glypher glides from each to the next, so a few keyframes make a whole
movement. They work on every layer: drawings, text, gauges.

<div class="beside">
<img src="media/bounce.gif" alt="A ball bouncing across the matrix">
<div>

```kotlin
// at ms, LEDs right, LEDs down, light
val ball = arrayOf(".###.", "#####", "#####", "#####", ".###.")
Layer.drawing(*ball)
    .key(0, -9, -3, 1f)
    .key(450, -3, 4, 1f, Ease.LINEAR)
    .key(800, 0, -2, 1f)
    .key(1150, 3, 4, 1f, Ease.LINEAR)
    .key(1500, 6, 0, 1f)
    .key(1800, 9, 4, 0f)
```

</div>
</div>

`Ease.SMOOTH` sets off and arrives gently and is used if you don't say. `LINEAR` keeps its speed, `HOLD` waits and jumps.
In Studio they're the diamonds on the timeline.

## Scripts

When you'd rather calculate than draw, `script` hands you an empty picture for every moment. `t` runs from 0 to 1.

<div class="beside">
<img src="media/solar.gif" alt="Two planets circling a sun">
<div>

```kotlin
Layer.script(2400, 20) { p, t ->      // ms, pictures a second
    p.disc(6f, 6f, 1f, 1f)
    for (i in 1..2) {
        val a = 2 * PI * t * (3 - i) + i
        val r = 2.6f * i
        p.circle(6f, 6f, r, 0.12f)
        p.spark(6 + cos(a).toFloat() * r,
                6 + sin(a).toFloat() * r, 1f)
    }
}
```

</div>
</div>

The picture has `dot`, `spark` (between LEDs, for smooth movement), `line`, `circle`, `disc`, `box` and `stamp`.

Your script runs in your app, once, when you make the glyph. What it drew is what Glypher gets, so there's nothing to slow the
phone down and no code of yours running elsewhere. For numbers that change while it shows, put a text or gauge layer on top. A
glyph holds 300 pictures; ones that look the same are merged.

## More examples

<div class="beside">
<img src="media/goal.gif" alt="Fireworks, then the word GOAL scrolling past">
<div>

```kotlin
Glyph.create("goal").length(3000)
    .add(Layer.particles(Particles.FIREWORKS)
        .set("rockets", 2).set("count", 20)
        .between(0, 1300).exit(Transition.FADE, 200))
    .add(Layer.text("GOAL").font("3x5")
        .scroll(14f).from(1200))
```

</div>
</div>

<div class="beside">
<img src="media/download.gif" alt="Liquid rising behind a percentage">
<div>

```kotlin
Glyph.create("download").length(3000)
    .add(Layer.fill("{percent}")
        .set("wave", true).opacity(0.35f))
    .add(Layer.number("{percent}")
        .font("4x5").y(4))
```

</div>
</div>

<div class="beside">
<img src="media/washing.gif" alt="A round window with light turning in it">
<div>

```kotlin
val window = arrayOf(
    "...#####...", ".##.....##.", ".#.......#.",
    "#.........#", "#.........#", "#.........#",
    "#.........#", "#.........#", ".#.......#.",
    ".##.....##.", "...#####..."
)
Glyph.create("washing").length(1200)
    .add(Layer.drawing(*window))
    .add(Layer.particles(Particles.SPIN)
        .set("periodMs", 1200)
        .set("arms", 2).set("radius", 4)
        .opacity(0.7f))
```

</div>
</div>

Up to 16 glyphs can be made this way. They're kept, so set one again only when it has changed.
