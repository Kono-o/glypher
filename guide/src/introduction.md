# Glypher Connect

[Glypher](https://github.com/Kono-o/glypher) controls the 137 LEDs on the back of the Nothing Phone (4a) Pro. **Connect** lets an Android app send events and values to Glypher. You design how they look in Studio, and the person using your app can change those designs.

<div class="row">
<figure><img src="media/reps_lifting.gif" alt="A barbell above the current rep count">Counting reps</figure>
<figure><img src="media/reps_rest_ring.gif" alt="A shrinking ring around the seconds left">Rest between sets</figure>
<figure><img src="media/download.gif" alt="A wave rising behind a percentage">File transfer</figure>
<figure><img src="media/coffee.gif" alt="A steaming cup that empties">Tea timer</figure>
<figure><img src="media/route.gif" alt="A route appears above the distance">Run summary</figure>
</div>

## Where to start

| I want to… | Start with |
|---|---|
| Try a glyph on my phone without writing code | [Open a cookbook pack in the Simulator](cookbook.md#using-a-pack) |
| Add a first event to an Android app | [Quick start](quick-start.md) |
| See how a complete app handles interruptions | [Workout tracker walkthrough](workout.md) |
| Design a glyph around my own data | [Studio exercise](studio.md#build-a-download-indicator) or [drawing in code](code.md) |
| Trigger a glyph from a home automation | [Tasker, Home Assistant and adb](automation.md) |
| Diagnose a missing glyph | [Troubleshooting](testing.md) |

## What happens when you start a timer?

In the [timers pack](packs/time.glypher), the `brewing` event displays a cup. The cup reads a timer called `brew`. After the user grants access, one call starts a four-minute countdown.

```kotlin
glypher.start("brewing", mapOf("brew" to Timer.seconds(240)))
```

Glypher draws the steam and calculates the liquid level. If a call takes priority for a minute, the cup returns with a minute less tea. When the timer expires, Glypher closes the state and plays the pack’s **Ready** animation.

Three pieces make this work. The **pack** defines what your app can show. The **library** sends the start time and duration. **Glypher** handles animation, priority and the physical display.

> This guide uses Connect **1.1.0** and Glypher **0.0.7** or newer. The library supports Android 6.0 and above. Physical output requires the Phone (4a) Pro with Glypher selected as the Always-on Glyph Toy. You can use the on-screen preview on other devices. [Version details](reference/versions.md)
