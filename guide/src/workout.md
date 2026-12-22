# Walkthrough · A workout tracker

A workout has a running rep count, short celebrations and timed rests. A common mistake is to implement every change by stopping the current display and starting the next one. That loses the distinction between a workout ending and a workout briefly going into the background.

<div class="row">
<figure><img src="media/reps_lifting.gif" alt="Barbell over reps">Training</figure>
<figure><img src="media/reps_set_done.gif" alt="Set number with a wave">Set done</figure>
<figure><img src="media/reps_rest_ring.gif" alt="Countdown inside a ring">Rest</figure>
<figure><img src="media/reps_go.gif" alt="Flashing GO">Next set</figure>
<figure><img src="media/reps_record.gif" alt="Fireworks around a number">Record</figure>
</div>

[Sample app](https://github.com/Kono-o/glypher/tree/main/sample/workout) · [Download the workout pack](https://raw.githubusercontent.com/Kono-o/glypher/main/sample/workout/src/main/assets/app.glypher) · [Activity source](https://github.com/Kono-o/glypher/blob/main/sample/workout/src/main/kotlin/dev/glypher/sample/workout/MainActivity.kt)

## Map the session

| User action | Active states | What appears with default priority |
|---|---|---|
| Start workout | training | Barbell and zero reps |
| Finish rep 12 | training | Counter changes to 12 |
| Finish set 3 | training, resting | Set 3 moment, then the rest ring |
| Receive a call | training, resting | Call glyph while the countdown continues |
| Hang up before expiry | training, resting | Remaining rest time |
| Reach zero | training | GO plays twice, then the rep counter returns |
| End workout | none | Training outro, then the next eligible event |

## Keep the workout active

```kotlin
fun begin() {
    glypher.start("training", mapOf("reps" to 0, "set" to 1))
}
fun rep(n: Int) { glypher.update("reps", n) }
fun record(n: Int) { glypher.moment("record", mapOf("reps" to n)) }
```

The record moment and the counter read the same `reps` value. When the fireworks finish, the counter still shows the new record. If your record means a personal best from an earlier session, declare a separate `best` value instead.

## Start rest before the confirmation

```kotlin
fun setDone(n: Int) {
    glypher.start("resting", mapOf("rest" to Timer.seconds(90)))
    glypher.moment("set_done", mapOf("set" to n))
}
```

The timer begins at the end of the set. The confirmation uses part of those 90 seconds. In the pack, `resting` comes before `training`, so the ring takes precedence when the confirmation finishes.

```json
{
  "id": "resting", "kind": "state", "glyph": "rest_ring",
  "transition": "IRIS", "endsWith": "rest", "then": "go",
  "maxMinutes": 30
}
```

`endsWith` names a timer value. `then` names a moment. Swapping those two IDs makes the pack invalid. The 30-minute limit bounds the state if a timer is missing.

## Skip rest or end the session

```kotlin
fun nextSet() {
    glypher.stop("resting")
    glypher.update("reps", 0)
}
fun end() { glypher.stopAll() }
```

Call `nextSet` when the athlete begins the next set, including after natural expiry. Expiry clears the rest state but leaves the previous rep count intact. `stopAll` suits this sample because the workout owns every state in the app. If your app has unrelated sessions, stop the workout states by ID.

## Try an interruption

Set a short rest, trigger a call in the Simulator and let the timer expire before ending the call. The expired rest ring should stay gone. Your app should still indicate that the next set is due even if a higher-priority event covered GO.

For a smaller version of this pattern, try [muting a live stream](recipes/sound.md#mute-during-a-stream).
