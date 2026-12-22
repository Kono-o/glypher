# Sport and games

Use a moment for a change in score and a state for a score that stays visible. The [workout walkthrough](../workout.md) combines both in a single session.

[Download the sport and games pack](../packs/play.glypher) · [Setup and imports](../cookbook.md#using-a-pack)

## Score after a goal

<div class="beside">
<img src="../media/recipe_goal.gif" alt="Fireworks give way to a score">
<div>

Fireworks play for 1.2 seconds. The score layer then has 2.4 seconds to display the result. Keeping the layers apart in time gives both the full matrix.

</div>
</div>

```kotlin
glypher.moment("goal", mapOf("score" to "2-1"))
```

Send one moment per confirmed goal. For a longer score like 10-11, extend the cycle in Studio until the entire result has scrolled past.

## Lap counter

<div class="beside">
<img src="../media/recipe_laps.gif" alt="A two-digit lap count">
<div>

ROLLING animates digit changes without rebuilding the glyph. Start with zero so the last session’s count never flashes up.

</div>
</div>

```kotlin
glypher.start("laps", mapOf("count" to 0))
// Each completed lap
glypher.update("count", 12)
// Finish
glypher.stop("laps")
```

Test the jump from 9 to 10 and check the position of both digits. If races exceed 30 laps, extend the sample range in Values.

## Five remaining lives

<div class="beside">
<img src="../media/recipe_lives.gif" alt="Three of five segments around a number">
<div>

The ring has five segments and a maximum of five. One lost life removes one segment. The number layer makes the exact count readable.

</div>
</div>

```kotlin
glypher.start("lives", mapOf("health" to 5))
glypher.update("health", 3)
glypher.update("health", 0)
```

At zero, leave the digit visible until the round ends, then stop `lives`. For a game with eight lives, change both the segment count and the gauge maximum.

## Turn reminder over the board

<div class="beside">
<img src="../media/recipe_turn.gif" alt="A comet traces the outer edge">
<div>

The `turn` moment sets `onTop` to true. The comet runs along the rim, leaving the middle available for the current glyph.

</div>
</div>

```kotlin
glypher.start("laps", mapOf("count" to 3))
glypher.moment("turn")
```

Compare this over the lap counter and over the lives ring. Two layers competing for the same outer LEDs make the cue hard to see. Switch to a takeover if the underlying display is busy.

## Run route and distance

<div class="beside">
<img src="../media/recipe_arrived.gif" alt="The bundled distance label before a route is supplied">
<div>

The pack ships a distance label. Replace the `arrived` glyph with a path drawn from the run, keeping the event ID stable. These example points are already in matrix coordinates.

</div>
</div>

```kotlin
val points = listOf(intArrayOf(2, 5), intArrayOf(5, 2),
    intArrayOf(7, 4), intArrayOf(10, 3), intArrayOf(10, 5))
val summary = Glyph.create("arrived").length(2600)
    .add(Layer.path(1000, points))
    .add(Layer.text("{km}").y(7).from(900))
glypher.setGlyph(summary).moment("arrived", mapOf("km" to "5.2"))
```

![A path appears above the distance](../media/route.gif)

For real coordinates, subtract the minimum longitude, invert latitude so north is up, and scale both axes by the same factor. Keep the line in rows 2–5. With fewer than two distinct points, use a text-only glyph. See [drawing in code](../code.md).

## Daily streak

<div class="beside">
<img src="../media/recipe_habit.gif" alt="A number over faint sparks">
<div>

Show a streak once, on the first completion of the day. The number stays bright against a low-opacity SPARKLE layer.

</div>
</div>

```kotlin
glypher.moment("habit", mapOf("streak" to 7))
```

Deduplicate by the habit and local date in your app. Replaying a sync response should not replay the celebration.

## Level unlock

<div class="beside">
<img src="../media/recipe_unlock.gif" alt="Stars accelerate out from the middle">
<div>

The event uses IRIS to reveal a WARP layer. The transition handles the entrance and the particle generator handles motion during the 1.8-second moment.

</div>
</div>

```kotlin
glypher.moment("unlock")
```

For a rarer achievement, try two loops in the event settings. Avoid sending the same event twice in quick succession.
