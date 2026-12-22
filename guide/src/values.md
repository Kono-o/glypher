# Values and timers

Declare a value in your pack once, then keep it up to date:

```kotlin
glypher.update("reps", 12)
glypher.update(mapOf("km" to 5.2, "pace" to "5:41"))

// Or along with an event:
glypher.moment("lap", mapOf("lap" to 3))
```

The library groups rapid updates and keeps the latest reading for each ID. That suits progress readings. For a milestone that needs its own animation, send a moment. Keep the [call limits](reference/limits.md#limits) in mind.

| Kind | Send | Shown as |
|---|---|---|
| **number** | any number | `12`, `5.2` |
| **text** | a string of up to 120 characters | as it is |
| **timer** | a [`Timer`](#timers) | `1:30`, counting by itself |

`null` clears a value. To show something else while it's empty, give the glyph a fallback: `{km:0}`.

## In a glyph

Write the value's id in braces, in any text or gauge: `{reps}`, `Set {set}`. A gauge fills from the value's smallest to its
largest number, which you set on the Values tab.

You can mix in anything Glypher knows itself, such as `{time:HH:mm}` or `{battery.level}`.

## Describe a value

A useful definition lets someone build a second design without reading your source. In the [games pack](packs/play.glypher), five lives fill the ring. Give the number a name, a realistic sample and a description of what zero means.

```json
{
  "id": "health", "kind": "number", "name": "Lives left",
  "about": "Remaining lives in this round. Zero ends the round.",
  "min": 0, "max": 5, "step": 1, "unit": "lives", "sample": "3"
}
```

Use a gauge maximum of 5 and five segments. Sending 3 should light three segments. A scale of 0–100 would make the same reading almost invisible. When editing JSON directly, check the widget’s own `min` and `max` parameters as well.

For a small vocabulary, add `"choices": ["TEST", "BUILD", "SHIP"]` to a text value. Try each choice in **Simulator › Stories**. The connected app’s **Values** tab shows the readings your code sent.

## Timers

<div class="beside">
<img src="media/rest.gif" alt="A ring emptying around the seconds left">
<div>

Send a timer **once**. Glypher does the counting, so your app can go to sleep:

```kotlin
glypher.start("resting",
    mapOf("rest" to Timer.seconds(90)))
```

</div>
</div>

| | |
|---|---|
| `Timer.seconds(90)` | counts down from now |
| `Timer.between(start, end)` | counts down between two times |
| `Timer.since(start)` | counts up, like a stopwatch |
| `Timer.paused(left, total)` | stands still |

Only `Timer.seconds` accepts seconds. For `between` and `since`, use wall-clock timestamps in milliseconds. For `paused`, supply durations in milliseconds. The end must follow the start and the remaining duration must be between zero and the total.

To resume, reconstruct the original interval around the new deadline. This keeps the fraction complete unchanged.

```kotlin
fun pause(leftMs: Long, totalMs: Long) {
    glypher.update("rest", Timer.paused(leftMs, totalMs))
}
fun resume(leftMs: Long, totalMs: Long) {
    val end = System.currentTimeMillis() + leftMs
    glypher.update("rest", Timer.between(end - totalMs, end))
}
```

Every timer comes in several forms:

| In a glyph | At 1:30 of 2:00 left |
|---|---|
| `{rest}` | `1:30` |
| `{rest.seconds}` | `90` |
| `{rest.minutes}` | `1` |
| `{rest.left}` | `75`, for a ring that empties |
| `{rest.percent}` | `25`, for a ring that fills |

The seconds field gives the total seconds left, so a 90-second timer starts at 90. A count-up timer has no total duration, so its percentage fields both return zero. Use elapsed time instead. At one hour the formatted timer switches from minutes and seconds to hours and minutes.

### Ending with the timer

Set **Ends when this runs out** on a state, and it stops by itself. Add **Then play** to follow it with a moment:

```json
{ "id": "resting", "kind": "state", "glyph": "rest_ring", "endsWith": "rest", "then": "rest_over" }
```

Your app doesn't have to be running for either. If the user adds fifteen seconds, send a new timer and everything moves with it.

> With the screen off, the phone may doze and update the matrix only about once a minute. A glyph can then be late. Keep using
> an alarm or notification for anything that has to be on time.
