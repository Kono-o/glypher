# Cookbook

Pick a project to try on your phone or look up a pattern you can adapt. Each chapter includes a pack, rendered previews and Kotlin calls that use the IDs in that pack.

<div class="row">
<figure><a href="recipes/time.html"><img src="media/recipe_brewing.gif" alt="Steam above a cup that slowly empties">Timers</a></figure>
<figure><a href="recipes/jobs.html"><img src="media/recipe_download.gif" alt="A wave rises behind rolling digits">Transfers</a></figure>
<figure><a href="recipes/home.html"><img src="media/recipe_doorbell.gif" alt="Two waves expand from the centre">Home</a></figure>
<figure><a href="recipes/play.html"><img src="media/recipe_goal.gif" alt="Fireworks give way to a score">Sport</a></figure>
<figure><a href="recipes/sound.html"><img src="media/recipe_on_air.gif" alt="A pulsing O with expanding ripples">Media</a></figure>
</div>

## Using a pack

1. Download one of the files below. If your browser opens JSON, save the file with its `.glypher` extension.
2. In Glypher, choose **Hub › Connected apps › Open a pack**. Select the file and inspect its **Events**, **Values** and **Glyphs**.
3. Open **Home › Simulator**. Trigger a one-off event in **Moments**, toggle a state in **Ongoing**, and change its inputs in **Stories**. Turn off the state before trying another example.
4. To run the Kotlin examples, bundle that same pack as `app/src/main/assets/app.glypher`, follow the [Android setup](quick-start.md) and grant access. A project imported on the phone and a pack bundled with an app are separate. Export and rebuild to carry edits across.

The snippets assume `val glypher = Glypher.connect(context)`. Use these imports as needed.

```kotlin
import dev.glypher.connect.Glypher
import dev.glypher.connect.Timer
import dev.glypher.connect.Glyph
import dev.glypher.connect.Layer
```

Calls separated by comments represent different points in your app’s lifecycle. Running start and stop in the same click handler can end a state before you see it.

## Browse by use case

### Timers and focus

[Open chapter](recipes/time.md) · [Download time.glypher](packs/time.glypher)

- [Tea timer](recipes/time.md#tea-timer)
- [Focus session with pause](recipes/time.md#focus-session-with-pause)
- [Speaker time limit](recipes/time.md#speaker-time-limit)
- [Elapsed time](recipes/time.md#elapsed-time)
- [Photo countdown](recipes/time.md#photo-countdown)
- [Paced breathing](recipes/time.md#paced-breathing)

### Transfers and background jobs

[Open chapter](recipes/jobs.md) · [Download jobs.glypher](packs/jobs.glypher)

- [Download with a result](recipes/jobs.md#download-with-a-result)
- [Reconnect during a transfer](recipes/jobs.md#reconnect-during-a-transfer)
- [Backup by file count](recipes/jobs.md#backup-by-file-count)
- [Queue depth](recipes/jobs.md#queue-depth)
- [Build pipeline](recipes/jobs.md#build-pipeline)
- [Long print job](recipes/jobs.md#long-print-job)

### Home and travel

[Open chapter](recipes/home.md) · [Download home.glypher](packs/home.glypher)

- [Doorbell](recipes/home.md#doorbell)
- [Laundry cycle](recipes/home.md#laundry-cycle)
- [Vehicle charging](recipes/home.md#vehicle-charging)
- [Platform change](recipes/home.md#platform-change)
- [Courier nearby](recipes/home.md#courier-nearby)
- [Chance of rain](recipes/home.md#chance-of-rain)
- [Find a phone from a tag](recipes/home.md#find-a-phone-from-a-tag)

### Sport and games

[Open chapter](recipes/play.md) · [Download play.glypher](packs/play.glypher)

- [Score after a goal](recipes/play.md#score-after-a-goal)
- [Lap counter](recipes/play.md#lap-counter)
- [Five remaining lives](recipes/play.md#five-remaining-lives)
- [Turn reminder over the board](recipes/play.md#turn-reminder-over-the-board)
- [Run route and distance](recipes/play.md#run-route-and-distance)
- [Daily streak](recipes/play.md#daily-streak)
- [Level unlock](recipes/play.md#level-unlock)

### Media and signals

[Open chapter](recipes/sound.md) · [Download sound.glypher](packs/sound.glypher)

- [Live broadcast](recipes/sound.md#live-broadcast)
- [Mute during a stream](recipes/sound.md#mute-during-a-stream)
- [Recording duration](recipes/sound.md#recording-duration)
- [Scrolling track title](recipes/sound.md#scrolling-track-title)
- [Volume dial](recipes/sound.md#volume-dial)
- [Listener milestone](recipes/sound.md#listener-milestone)
- [Scene switch confirmation](recipes/sound.md#scene-switch-confirmation)

## Browse by technique

| Technique | Worked example |
|---|---|
| Keep a state underneath a higher-priority one | [Workout tracker](workout.md) or [mute during a stream](recipes/sound.md#mute-during-a-stream) |
| Let a timer finish a state and play a moment | [Tea timer](recipes/time.md#tea-timer) |
| Preserve progress across a pause | [Focus session](recipes/time.md#focus-session-with-pause) |
| Use a single value in two layers | [Download indicator](studio.md#build-a-download-indicator) |
| Draw on top of another glyph | [Turn reminder](recipes/play.md#turn-reminder-over-the-board) |
| Replace a static design at runtime | [Run route](recipes/play.md#run-route-and-distance) |
| Use a broadcast instead of an Android library | [Laundry cycle](automation.md#laundry-from-adb) |

## Combining recipes

Each pack is a collection of independent examples. When you combine two, copy the event, its referenced glyphs, its values and any follow-up moment. Check the [pack limits](reference/limits.md#limits) and give unrelated measurements distinct IDs. Two states reading `percent` will both see the latest value, even when one is hidden.

The previews use the app’s renderer with sample inputs. Long countdowns and transfers are accelerated. A static preview means the glyph changes when its input changes.
