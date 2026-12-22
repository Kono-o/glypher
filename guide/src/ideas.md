# Events, values and priority

Suppose a file transfer reaches 63%. The **event** is the transfer, the **value** is 63, and the **glyph** is a wave with a number on top. Separating those three lets someone replace the wave with a bar without changing how your app reports progress.

<div class="row">
<figure><img src="media/recipe_download.gif" alt="Liquid behind digits">Fill and number</figure>
<figure><img src="media/recipe_backup.gif" alt="A spiral of dots">Dot fill</figure>
<figure><img src="media/recipe_printing.gif" alt="Bar with percentage">Bar</figure>
</div>

## Moments and states

| Question | Moment | State |
|---|---|---|
| What does it represent? | A change or result | An ongoing condition |
| How does it end? | After its configured loops | When stopped, timed out or its linked timer expires |
| How do I trigger it? | `moment("saved")` | `start("download")` |
| What if the screen is busy? | A short signal may be missed | Still eligible when the interruption ends, if active |
| What can surround it? | An intro | An intro and an outro |

**Would the information still be useful to someone who looks over a minute later?** A download in progress usually would. A brief confirmation that a file was saved usually wouldn’t.

## Values

```kotlin
glypher.start("download", mapOf("percent" to 0))
// In a progress callback
glypher.update("percent", 63)
// Once the file is saved
glypher.stop("download")
glypher.moment("saved")
```

A value belongs to the app’s pack. Updating `percent` alone never starts a transfer. It changes the reading for every layer bound to `{percent}`. Pass the initial value with `start` so the first frame has the correct reading.

## The pack

The [jobs pack](packs/jobs.glypher) contains all three example designs above. Look up `download` in its `events` list, follow the `glyph` field to the matching design, then find `{percent}` in both layers. The `values` list defines the range and sample for that input.

The event ID is the stable name used by your code. The glyph ID is a design choice. They can be different, as in the [workout pack](workout.md), where `resting` displays `rest_ring`.

## Who comes first

By default, ringing, calls and alarms take priority over connected moments. Notifications follow, then connected states, longer-running phone events such as charging and music, and finally the clock. Among your states, the one listed first takes priority.

Try starting `download`, then `retry`. The chase covers the wave. Update `percent` to 80 while the chase is visible, then stop `retry`. The wave should return at 80%. Stopping `download` as well would leave nothing to resume.

People can reorder events in **Flow**, disable one, or choose a different glyph. Keep important feedback in the app even when the integration has access.
