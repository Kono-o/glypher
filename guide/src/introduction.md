# Your app, on the back of the phone

The Nothing Phone (4a) Pro has a round matrix of 137 LEDs on its back. [Glypher](https://github.com/Kono-o/glypher) runs it:
it decides what shows, and when. **Glypher Connect** lets your app join in.

<div class="row">
<figure><img src="media/reps_lifting.gif" alt="A barbell going up and down over a rep counter">Working out</figure>
<figure><img src="media/reps_rest_ring.gif" alt="A ring that empties around the seconds left">Resting</figure>
<figure><img src="media/download.gif" alt="Liquid rising behind a percentage">Downloading</figure>
<figure><img src="media/coffee.gif" alt="A steaming cup that slowly empties">Brewing</figure>
<figure><img src="media/route.gif" alt="A route drawing itself, then its distance">Arrived</figure>
</div>

You say what is happening:

```kotlin
val glypher = Glypher.connect(context)

glypher.start("resting", mapOf("rest" to Timer.seconds(90)))
```

Glypher does the rest. It fades out the clock, plays your glyph, counts the ninety seconds down, steps aside for a
phone call, comes back after it, and hands over to the clock when you're done.

## What you get

- **Events**: moments that happen, and states that go on.
- **Glyphs** designed in Glypher's Studio, with layers, text, gauges, particles, keyframes, 44 effects and 34 transitions. No drawing code, unless you like [scripts](code.md#scripts).
- **Live values**: numbers, text and timers that your glyphs show.
- **Customising for free**: your users can change every glyph and transition, without you building a settings screen.

## What it costs

One small library without dependencies, one file in your assets, and a line of code for each thing that happens. On phones
without Glypher those lines do nothing.

> **Glypher works on the Phone (4a) Pro only**, and shows on the matrix while it is the chosen Always-on Glyph Toy.
> Connect needs Glypher **0.0.6** or newer.

Ready? The [quick start](quick-start.md) takes about ten minutes.
