# Values and timers

Declare a value in your pack once, then keep it up to date:

```kotlin
glypher.update("reps", 12)
glypher.update(mapOf("km" to 5.2, "pace" to "5:41"))

// Or along with an event:
glypher.moment("lap", mapOf("lap" to 3))
```

Call `update` as often as you like. The library gathers quick changes and sends only the newest.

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

Times are in milliseconds, as in `System.currentTimeMillis()`. To pause, send a paused timer; to go on, send a new one:

```kotlin
fun pause()  { glypher.update("rest", Timer.paused(leftMs, totalMs)) }
fun resume() { now().let { glypher.update("rest", Timer.between(it + leftMs - totalMs, it + leftMs)) } }
```

Every timer comes in several forms:

| In a glyph | At 1:30 of 2:00 left |
|---|---|
| `{rest}` | `1:30` |
| `{rest.seconds}` | `90` |
| `{rest.minutes}` | `1` |
| `{rest.left}` | `75`, for a ring that empties |
| `{rest.percent}` | `25`, for a ring that fills |

### Ending with the timer

Set **Ends when this runs out** on a state, and it stops by itself. Add **Then play** to follow it with a moment:

```json
{ "id": "resting", "kind": "state", "glyph": "rest_ring", "endsWith": "rest", "then": "rest_over" }
```

Your app doesn't have to be running for either. If the user adds fifteen seconds, send a new timer and everything moves with it.

> With the screen off, the phone may doze and update the matrix only about once a minute. A glyph can then be late. Keep using
> an alarm or notification for anything that has to be on time.
