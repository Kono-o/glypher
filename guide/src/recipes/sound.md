# Media and signals

A face-down phone may be visible to everyone at a table. Offer a simple symbol for shared spaces and let people opt into titles or counts. Keep recording and mute indicators in the app itself.

[Download the media and signals pack](../packs/sound.glypher) · [Setup and imports](../cookbook.md#using-a-pack)

## Live broadcast

<div class="beside">
<img src="../media/recipe_on_air.gif" alt="A pulsing O with expanding ripples">
<div>

Both layers use a one-second period. The ripple is dimmer than the central O, so the symbol survives even when the wave passes through it.

</div>
</div>

```kotlin
glypher.start("on_air")
// When the stream disconnects
glypher.stop("on_air")
```

Send the start after the streaming service confirms the connection. During setup, a live indicator would be misleading.

## Mute during a stream

<div class="beside">
<img src="../media/recipe_muted.gif" alt="A stationary X">
<div>

The pack lists `muted` above `on_air`. Starting mute temporarily covers the live indicator without changing the underlying stream state.

</div>
</div>

```kotlin
glypher.start("on_air")
glypher.start("muted")
glypher.stop("muted")
```

End a stream while muted as a separate test. Stop `on_air` first, then `muted`, so the live symbol cannot return briefly.

## Recording duration

<div class="beside">
<img src="../media/recipe_record.gif" alt="An elapsed time readout">
<div>

Pass the actual start timestamp through `Timer.since`. Use the same timestamp when reconnecting to a recorder that is already running.

</div>
</div>

```kotlin
fun recordingStarted(startedAtMs: Long) {
    glypher.start("record", mapOf("live" to Timer.since(startedAtMs)))
}
fun recordingEnded() { glypher.stop("record") }
```

A count-up timer includes time spent paused. For a recorder that excludes pauses, compute the accumulated duration in your app and send an adjusted start on resume.

## Scrolling track title

<div class="beside">
<img src="../media/recipe_track.gif" alt="A song title moves across dim bars">
<div>

AUTO text centres short titles and scrolls longer ones. The equalizer is a decorative animation. It has no audio input.

</div>
</div>

```kotlin
glypher.start("track", mapOf("title" to "Orbit"))
// On track change
glypher.update("title", "Night Train")
// On playback stop
glypher.stop("track")
```

Test a single letter, a long title and a missing title. For a missing title, choose a short fallback such as PLAY before sending.

## Volume dial

<div class="beside">
<img src="../media/recipe_level.gif" alt="A needle shows the volume setting">
<div>

Convert your mixer’s native range to a percentage once. A moment lets the user check the new setting and then returns to playback.

</div>
</div>

```kotlin
fun volumeSettled(level: Int, maximum: Int) {
    if (maximum <= 0) return
    val amount = 100.0 * level.coerceIn(0, maximum) / maximum
    glypher.moment("level", mapOf("volume" to amount))
}
```

Call this when the slider is released. For continuous feedback while dragging, change the event to a state and use start, update and stop.

## Listener milestone

<div class="beside">
<img src="../media/recipe_audience.gif" alt="A listener count in rolling digits">
<div>

The audience moment shows a snapshot. Trigger it at a meaningful milestone rather than on every join and leave.

</div>
</div>

```kotlin
glypher.moment("audience", mapOf("listeners" to 25))
```

Keep the highest announced milestone for this session. A count of 25, 24, 25 should produce one announcement.

## Scene switch confirmation

<div class="beside">
<img src="../media/recipe_scene.gif" alt="A scene letter slides up">
<div>

Map full production names to compact cues. The pack’s `cue` value offers A, B and C so each option can be previewed in the Simulator.

</div>
</div>

```kotlin
glypher.moment("scene", mapOf("cue" to "B"))
```

Send the cue after the switch succeeds. In a shared studio, a letter also avoids revealing the full scene title.
