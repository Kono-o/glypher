# Timers and focus

A countdown needs two decisions. Which part of the interval should the LEDs represent, and what should happen at zero? The previews speed up long timers. Keep your app’s own alarms for time-critical reminders.

[Download the timers and focus pack](../packs/time.glypher) · [Setup and imports](../cookbook.md#using-a-pack)

## Tea timer

<div class="beside">
<img src="../media/recipe_brewing.gif" alt="Steam above a cup that slowly empties">
<div>

The cup reads `{brew.left}`, the percentage remaining. The pack links `brewing` to the `brew` timer with `endsWith` and plays the `ready` moment through `then`.

</div>
</div>

```kotlin
glypher.start("brewing", mapOf("brew" to Timer.seconds(240)))
```

At two minutes the cup should be half full. Cancel with `glypher.stop("brewing")` if the user removes the tea bag early. Let Glypher handle normal expiry so you don’t send two completion signals.

## Focus session with pause

<div class="beside">
<img src="../media/recipe_working.gif" alt="A ring fills around the minutes remaining">
<div>

A growing ring makes progress visible across a room. The digits show whole minutes left. For a 25-minute session paused after ten minutes, keep the original duration so the ring stays at 40%.

</div>
</div>

```kotlin
val total = 25 * 60_000L
glypher.start("working", mapOf("focus" to Timer.seconds(1500)))

// Pause with 15 minutes left
val left = 15 * 60_000L
glypher.update("focus", Timer.paused(left, total))

// Resume from the same position
val end = System.currentTimeMillis() + left
glypher.update("focus", Timer.between(end - total, end))
```

Run each block from its corresponding control. Starting a fresh 15-minute timer would reset the ring. In the final minute, `{focus.minutes}` reads zero. Use `{focus.seconds}` if that distinction matters.

## Speaker time limit

<div class="beside">
<img src="../media/recipe_speaking.gif" alt="Sand draining through an hourglass">
<div>

An hourglass gives a speaker a quiet time cue. If the presentation started before the display connected, send the original timestamps so the sand reflects time already spent.

</div>
</div>

```kotlin
fun showTalk(startMs: Long) {
    val endMs = startMs + 8 * 60_000L
    if (endMs > System.currentTimeMillis()) {
        glypher.start("speaking", mapOf("talk" to Timer.between(startMs, endMs)))
    } else glypher.stop("speaking")
}
```

This state ends silently. To signal the end, select **Ready** under **Then play**. Test by passing a start time seven minutes in the past.

## Elapsed time

<div class="beside">
<img src="../media/recipe_stopwatch.gif" alt="Elapsed minutes and seconds">
<div>

Use `Timer.since` when the finish time is unknown. The stopwatch starts from a wall-clock timestamp. A count-up timer has no natural end.

</div>
</div>

```kotlin
glypher.start("stopwatch", mapOf("elapsed" to Timer.since(System.currentTimeMillis())))
// When the session ends
glypher.stop("stopwatch")
```

Try a duration of ten minutes in the Simulator. If the full time scrolls too slowly, show whole minutes with `{elapsed.minutes}`.

## Photo countdown

<div class="beside">
<img src="../media/recipe_shutter.gif" alt="Large digits count down from three">
<div>

A short countdown gives people facing the rear camera a cue. The camera app still controls the shutter. The pack follows the countdown with GO.

</div>
</div>

```kotlin
glypher.start("shutter", mapOf("delay" to Timer.seconds(3)))
```

On cancellation, stop `shutter` immediately. Test alongside the phone’s camera event in Flow to check priority.

## Paced breathing

<div class="beside">
<img src="../media/recipe_breathing.gif" alt="An outer ring slowly brightens and dims">
<div>

For a repeating visual rhythm, use the BREATHE generator with `ring=1` and `periodMs=8000`. One full rise and fall takes eight seconds.

</div>
</div>

```kotlin
glypher.start("breathing")
// When the exercise ends
glypher.stop("breathing")
```

Change the period to 6000 in Studio and compare the pace. Keep the centre free if you want to add a session clock.
