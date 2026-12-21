# Cookbook

Small, complete recipes. Each has the interesting part of the pack and the code that goes with it.

## Workout: reps, rest, go

<div class="row">
<figure><img src="media/reps_lifting.gif" alt="A barbell over a number">training</figure>
<figure><img src="media/reps_set_done.gif" alt="S3 bouncing in with a wave around it">set_done</figure>
<figure><img src="media/reps_rest_ring.gif" alt="A ring emptying">resting</figure>
<figure><img src="media/reps_go.gif" alt="GO, flashing">go</figure>
<figure><img src="media/reps_record.gif" alt="A number in fireworks">record</figure>
</div>

```json
"events": [
  { "id": "set_done", "glyph": "set_done", "transition": "ZOOM" },
  { "id": "go",       "glyph": "go", "loops": 2 },
  { "id": "record",   "glyph": "record", "transition": "STARBURST" },
  { "id": "resting",  "kind": "state", "glyph": "rest_ring", "transition": "IRIS",
    "endsWith": "rest", "then": "go" },
  { "id": "training", "kind": "state", "glyph": "lifting", "outro": "finished" }
]
```

```kotlin
fun begin()          { glypher.start("training", mapOf("reps" to 0, "set" to 1)) }
fun rep(n: Int)      { glypher.update("reps", n) }
fun setDone(n: Int)  {
    glypher.start("resting", mapOf("rest" to Timer.seconds(90)))
    glypher.moment("set_done", mapOf("set" to n))
}
fun nextSet()        { glypher.stop("resting") }
fun end()            { glypher.stopAll() }
```

Two states are on at once here. *Training* waits underneath *resting* and comes back when it's over, because **the pack
lists resting first**. This is the
[sample app](https://github.com/Kono-o/glypher/tree/main/sample/workout), so you can run it.

## Tea timer: fire and forget

<div class="beside">
<img src="media/coffee.gif" alt="A steaming cup that empties">
<div>

```json
{ "id": "brewing", "kind": "state",
  "glyph": "cup",
  "endsWith": "brew", "then": "ready" }
```

```kotlin
glypher.start("brewing",
    mapOf("brew" to Timer.seconds(240)))
```

</div>
</div>

One call, and the cup empties, the state ends and "ready" plays. The cup is a widget: `Layer.widget("CUP", "Cup", "{brew.left}")`,
or **Cup** in Studio.

## Upload or download: progress

<div class="beside">
<img src="media/download.gif" alt="Liquid rising behind a percentage">
<div>

```kotlin
glypher.start("downloading",
    mapOf("percent" to 0))

onProgress { glypher.update("percent", it) }

onDone { ok ->
    glypher.stop("downloading")
    glypher.moment(if (ok) "saved" else "failed")
}
```

</div>
</div>

No need to slow `onProgress` down. Built-in glyphs do nicely for the endings: `"glyph": "builtin.success.download"`.

## Delivery: a state that changes its mind

Use one state for each stage, and stop the old one after starting the new one. That way they hand over directly, without
the clock flashing up in between:

```kotlin
fun stage(now: String, before: String?) {
    glypher.start(now)
    before?.let { glypher.stop(it) }
}

stage("cooking", null)
stage("on_the_way", "cooking")
glypher.update("eta", Timer.between(orderedAt, arrivesAt))
```

## Football scores: a moment with text

<div class="beside">
<img src="media/goal.gif" alt="Fireworks and the word GOAL">
<div>

```kotlin
glypher.moment("goal", mapOf(
    "scorer" to "Saka",
    "score" to "2-1"))
```

A second layer with `{scorer} {score}` scrolls past after the fireworks.

</div>
</div>

## Podcast or livestream: on air

<div class="beside">
<img src="media/on_air.gif" alt="A pulsing dot sending out rings">
<div>

```kotlin
Glyph.create("on_air").length(1000)
    .add(Layer.drawing("###", "###", "###")
        .effect(Effect.PULSE, 0.8f, 1000))
    .add(Layer.particles(Particles.RIPPLE)
        .set("periodMs", 1000)
        .opacity(0.35f))
```

</div>
</div>

Show how long you've been live with `"live" to Timer.since(startedAt)` and `{live}`.

## A run: drawing the route

Scale your points to the matrix, then use `Layer.path`:

```kotlin
/** Fits a route into 11 x 6 LEDs at the top, with the distance below. */
fun routeGlyph(points: List<Location>): Glyph {
    val west = points.minOf { it.longitude }; val east = points.maxOf { it.longitude }
    val south = points.minOf { it.latitude }; val north = points.maxOf { it.latitude }
    val size = maxOf(east - west, north - south, 1e-6)
    val dots = points.map {
        intArrayOf(3 + ((it.longitude - west) / size * 6).roundToInt(), 6 - ((it.latitude - south) / size * 5).roundToInt())
    }
    return Glyph.create("route").length(2600)
        .add(Layer.path(1000, dots).exit(Transition.FADE, 300))
        .add(Layer.text("{km}").y(7).from(900).enter(Transition.PUSH_UP, 300).exit(Transition.FADE, 300))
}
```
