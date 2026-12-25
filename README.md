<p align="center">
  <a href="https://github.com/Kono-o/glypher/releases/latest"><img src="docs/media/banner.gif" alt="Glypher" width="100%"></a>
</p>

<h3 align="center">Custom glyphs and animations for the Nothing Phone (4a) Pro</h3>

<p align="center">
  <a href="https://github.com/Kono-o/glypher/releases/latest"><img src="https://img.shields.io/badge/release-v1.0.0-f63535?style=flat-square&labelColor=111" alt="Latest release v1.0.0"></a>
  <a href="https://github.com/Kono-o/glypher/actions/workflows/android.yml"><img src="https://img.shields.io/github/actions/workflow/status/Kono-o/glypher/android.yml?style=flat-square&labelColor=111&label=tests" alt="Tests"></a>
  <a href="https://github.com/Kono-o/glypher/releases"><img src="https://img.shields.io/github/downloads/Kono-o/glypher/total?style=flat-square&color=333&labelColor=111" alt="Downloads"></a>
  <a href="https://kono-o.github.io/glypher/"><img src="https://img.shields.io/badge/guide-read-333?style=flat-square&labelColor=111&logo=mdbook&logoColor=white" alt="Developer guide"></a>
  <a href="https://kono-o.github.io/glypher/reference/library.html"><img src="https://img.shields.io/badge/Connect-1.1.0-333?style=flat-square&labelColor=111" alt="Glypher Connect 1.1.0"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-333?style=flat-square&labelColor=111" alt="MIT licence"></a>
  <img src="https://img.shields.io/badge/Phone_(4a)_Pro-only-333?style=flat-square&labelColor=111&logo=nothing&logoColor=white" alt="Nothing Phone (4a) Pro only">
</p>

<p align="center">
  <a href="#install"><b>Install</b></a> ·
  <a href="#events-glyphs-and-rules">Events</a> ·
  <a href="#transitions-and-effects">Transitions &amp; effects</a> ·
  <a href="#people-and-apps">People &amp; apps</a> ·
  <a href="#toys-tools-and-games">Toys</a> ·
  <a href="#studio">Studio</a> ·
  <a href="#for-developers">For developers</a> ·
  <a href="https://kono-o.github.io/glypher/">Guide</a> ·
  <a href="#questions">Questions</a>
</p>

<p align="center"><img src="docs/media/montage.gif" alt="Forty-four glyphs in quick match cuts, each one starting in the shape the last one ended in" width="88%"></p>

Glypher lets you choose what the 137 LEDs on the back of your phone show. You might leave a clock on by default,
show the track title while music plays, and switch to the caller’s name when the phone rings.

Choose a preset for each event, edit it in **Studio**, or draw your own animation one frame at a time.

<table align="center">
  <tr align="center">
    <td><h3>748</h3>glyphs</td>
    <td><h3>58</h3>events</td>
    <td><h3>53</h3>toys</td>
    <td><h3>57</h3>particles</td>
    <td><h3>44</h3>effects</td>
    <td><h3>34</h3>transitions</td>
    <td><h3>44</h3>fonts</td>
  </tr>
</table>

## Events, glyphs and rules

An event is something your phone can respond to, like plugging in a charger, starting a timer or opening the camera.
Each event has its own set of presets. Choose one glyph or have Glypher use a different one each time.

<p align="center"><img src="docs/media/glyphs.gif" alt="A wall of forty-eight glyphs, each turning into another and back" width="100%"></p>

For charging, you can show the battery filling up, a cable plugging in or a hamster running on a wheel.
The gallery below shows 16 of the 40+ charging presets.

<p align="center"><img src="docs/media/charging.gif" alt="Sixteen charging glyphs: a smiling socket, a cable, a battery filling bar by bar, a hamster wheel, a sprout, the sun, gathering charge, lightning and more" width="100%"></p>

Rules decide how long a glyph stays on the matrix and what happens when events overlap. A message can briefly
appear over a clock. A call can replace the track title until you hang up.
You can also give each event its own intro and outro.

<table align="center">
  <tr>
    <td width="50%"><img src="docs/media/app-home.gif" alt="Recording: Home, with the live matrix, brightness, and the events list filtered by kind"></td>
    <td width="50%"><img src="docs/media/app-events.gif" alt="Recording: the Charging event and the glyphs it can show"></td>
  </tr>
  <tr align="center"><td><b>Home</b><br>Live matrix preview and event filters</td><td><b>Charging</b><br>Presets, intro and outro</td></tr>
</table>

## Transitions and effects

Glypher fades between glyphs by default. You can change that transition for the whole app, for one event or
for a specific pair of events in **Flow**.

Effects change how a layer looks while it plays. The same heart can pulse, glow or break into sparks.
Particle layers add motion of their own, from drifting snow to fireworks.

<p align="center"><img src="docs/media/transitions.gif" alt="Sixteen transitions between a smiley and a heart: fade, dissolve, iris, stardust, vortex, shutter, recharge, glitch, zap, blinds, ripple, starburst, flip, melt, rainfall, pixelate" width="100%"></p>
<p align="center"><img src="docs/media/effects.gif" alt="Sixteen effects on one heart: pulse, twinkle, shimmer, wobble, swing, glitch, echo, spotlight, sparks, drip, orbiters, shockwave, glow, outline, halftone, kaleidoscope" width="100%"></p>
<p align="center"><img src="docs/media/particles.gif" alt="Sixteen particle generators: fireworks, galaxy, tornado, snow, lava, swarm, smoke, starfield, shooting stars, puddle, waterfall, welding, charge, whirlpool, petals, comets" width="100%"></p>

**Flow** maps the transitions between events and lets you set their priority. Use the **Simulator** to try a
sequence, like a message followed by a call, and see how the rules work together.

<p align="center"><img src="docs/media/story.gif" alt="One glyph leading to the next: the time, a message, a call, charging, music, a photo" width="88%"></p>

<table align="center">
  <tr>
    <td width="50%"><img src="docs/media/app-flow.gif" alt="Recording: Flow, with events joined by arrows, then priority and style"></td>
    <td width="50%"><img src="docs/media/app-simulator.gif" alt="Recording: the Simulator playing an incoming call on the matrix"></td>
  </tr>
  <tr align="center"><td><b>Flow</b><br>Event priorities and transitions</td><td><b>Simulator</b><br>Incoming call preview</td></tr>
</table>

## People and apps

Give a group chat its own icon or use a different animation when a particular person calls. Rules can match
a contact, the sender name shown in a notification, the app that sent it or words in the message.
If you rename a contact, the rule follows the change.

For each rule, choose the animation that plays when a notification arrives, the picture it settles on and
a separate animation for calls.

Glypher also turns the icon of every app on your phone into a glyph. Pick one as a picture, or switch on
**Show which app** to have each notification end on the sender's icon.

<table align="center">
  <tr>
    <td width="34%"><img src="docs/media/app-people.gif" alt="Recording: a new rule, choosing a picture from the animals and apps shelves, then the notification and call animations"></td>
    <td width="66%">
      <img src="docs/media/apps.gif" alt="App pictures: WhatsApp, Instagram, Discord, Telegram, Messenger, Signal, Snapchat, X, Reddit, YouTube, Spotify, Gmail, Slack, GitHub, Twitch, TikTok" width="100%"><br><br>
      <img src="docs/media/signals.gif" alt="Eight call animations above eight notification animations" width="100%">
    </td>
  </tr>
</table>

The library includes 207 animated pictures, with app icons, faces, symbols and 42 animals.

<p align="center"><img src="docs/media/people.gif" alt="32 animated pictures: app icons, faces, people waving and dancing, a launching rocket" width="100%"></p>
<p align="center"><img src="docs/media/animals.gif" alt="42 animated animals, from a cat flicking its tail to a pufferfish inflating" width="100%"></p>

## Toys, tools and games

Shake the phone to roll dice, tilt it to guide a ball through a maze or lay it flat to check a surface with the
spirit level. The 53 toys also include a compass, a metal detector, a Morse code tool and a falling-blocks game.
You can play on the screen or turn the phone over to use the matrix.

<p align="center"><img src="docs/media/toys.gif" alt="Twenty-four toys being played" width="100%"></p>

## Studio

Start with a blank matrix or open a preset as a **remix**. A remix gives you an editable copy of the original
layers, so you can change the timing of a firework or replace its burst without losing the preset.
You can also start from a photo or a GIF, crop it on the matrix and keep drawing from there.

Draw frame by frame, then layer in text, icons, clocks, gauges, particles or another glyph. On the timeline,
you can set when each layer appears, animate its position with keyframes, adjust its speed or play it backwards.

<table align="center">
  <tr>
    <td width="50%"><img src="docs/media/app-studio.gif" alt="Recording: remixing the Firework preset in Studio, changing its burst, effects and layers"></td>
    <td width="50%"><img src="docs/media/app-text.gif" alt="Recording: a new glyph with a text layer showing the song that is playing, trying fonts"></td>
  </tr>
  <tr align="center"><td><b>Remix</b><br>Editing the Firework preset</td><td><b>Text</b><br>Choosing a font for the track title</td></tr>
</table>

A text layer can scroll the current song title with `{media.title}` or show a clock with `{time:HH:mm}`.
Use `{battery.level}` to drive a gauge that fills as the phone charges. Other live values include
`{call.name}`, `{progress.percent}`, `{volume.percent}` and values from connected apps.

<p align="center"><img src="docs/media/variables.gif" alt="Live values on the matrix: the time, the battery, a song scrolling past, a caller, progress, the volume, the day and the seconds" width="100%"></p>

The 44 fonts include a hand-drawn 5 × 8 alphabet with lowercase letters, seven-segment digits, serifs and
monospaced faces. Some use intermediate LED brightness levels to smooth the edges of letters.

<p align="center"><img src="docs/media/fonts.gif" alt="Sixteen of the fonts" width="100%"></p>

You can share a glyph as a single file. Glypher also saves a copy in `Documents/Glypher` or a folder you choose,
so your designs stay on the phone if you uninstall the app.

## For developers

**Glypher Connect** is an Android library for sending events and live values to Glypher. A workout app, for
example, can update a rep counter after each lift and start a countdown between sets.

Users approve the connection once. They can then customise your app’s glyphs, transitions and priorities
alongside the built-in events.

<table align="center" width="100%">
  <tr align="center">
    <td width="20%"><img src="guide/src/media/reps_lifting.gif" alt="A barbell going up and down over a rep counter" width="100%"><br>Workout</td>
    <td width="20%"><img src="guide/src/media/reps_rest_ring.gif" alt="A ring that empties around the seconds left" width="100%"><br>Resting</td>
    <td width="20%"><img src="guide/src/media/download.gif" alt="Liquid rising behind a percentage" width="100%"><br>Downloading</td>
    <td width="20%"><img src="guide/src/media/coffee.gif" alt="A steaming cup that slowly empties" width="100%"><br>Brewing</td>
    <td width="20%"><img src="guide/src/media/route.gif" alt="A route drawing itself, then its distance" width="100%"><br>Arrived</td>
  </tr>
</table>

```kotlin
// build.gradle.kts: repositories { maven("https://kono-o.github.io/glypher/maven") }
implementation("dev.glypher:connect:1.1.0")
```

```kotlin
val glypher = Glypher.connect(context)

glypher.start("resting", mapOf("rest" to Timer.seconds(90)))   // stays until it's over, counting down by itself
glypher.moment("record", mapOf("kg" to 100))                   // plays once
glypher.update("reps", 12)                                     // a live value, for any glyph to show
```

Create a pack in Glypher and bundle the exported `.glypher` file in your app’s assets. The pack defines your
events, glyphs and values. You can give each value a description, unit, range, step or list of choices.
Glypher uses the range to scale gauges.

If Glypher isn’t installed, calls to the library have no effect.

<table align="center">
  <tr>
    <td width="34%"><img src="docs/media/app-connect.gif" alt="Recording: a connected app's events, values with their ranges, its glyphs and its About page"></td>
    <td>

**[Read the guide](https://kono-o.github.io/glypher/)**

- [Quick start](https://kono-o.github.io/glypher/quick-start.html) — display your first glyph
- [Cookbook](https://kono-o.github.io/glypher/cookbook.html) — examples for common integrations
- [Library reference](https://kono-o.github.io/glypher/reference/library.html) and [`.glypher` file format](https://kono-o.github.io/glypher/reference/pack.html)
- [Automation with Tasker, Home Assistant and `adb`](https://kono-o.github.io/glypher/automation.html)
- [Sample workout app](sample/workout)

</td>
  </tr>
</table>

## Install

> [!IMPORTANT]
> Only the **Nothing Phone (4a) Pro** supports Glypher on the rear display. Other phones can preview glyphs on screen.

1. Download the APK from the [latest release](https://github.com/Kono-o/glypher/releases/latest) and open it to install Glypher.
2. In Glypher, tap **Enable Glyph** and select **Glypher** as your Always-on Glyph Toy.
3. Grant the permissions needed for the events you want to use.

Nothing’s built-in lighting takes priority over Glypher for ringtones, notifications and charging.
Open **Hub › Nothing's lights** to see which settings are active and how to turn them off.

For the night, **Hub › Quiet hours** dims or darkens the matrix while calls and alarms still show. You can
also add Glypher to Quick Settings and switch it on and off from there.

You can check for updates in **Hub › Updates**. To verify an APK, compare its signing certificate fingerprint
with the one in [SECURITY.md](SECURITY.md).

Glypher has no accounts, ads or analytics. It processes notifications on your phone and never saves or logs
their content. Network access is limited to checking GitHub for updates and downloading releases you choose.
You can turn off automatic checks in **Hub › Updates**. [Privacy details](PRIVACY.md)

## The repository

Glypher uses Kotlin and Jetpack Compose. The matrix model, rule engine, renderer and toys run on the JVM,
so you can test them without an Android device. The glyph animations in this README use the same renderer
that drives the LEDs.

```mermaid
flowchart LR
  app[":app<br>screens"] --> engine[":engine<br>what to show, when"]
  engine --> glyph[":glyph<br>the LEDs"]
  engine --> data[":data<br>your glyphs and rules"]
  engine --> rules[":core:rules<br>who wins"]
  engine --> render[":core:render<br>glyphs, effects, transitions"]
  engine --> toys[":core:toys<br>toys, games, tools"]
  other["other apps<br>with :connect"] -.-> engine
```

| | |
|---|---|
| [`core/`](core) | The 13 × 13 matrix and its fonts, the model, the renderer, the rules, the toys, the ringtone format |
| [`engine/`](engine) · [`glyph/`](glyph) · [`data/`](data) | Phone events, LED output and local storage |
| [`app/`](app) | Home, Toys, Studio, Flow, the Simulator and the Hub |
| [`connect/`](connect) · [`sample/`](sample/workout) · [`guide/`](guide) | Connect library, sample workout app and [developer guide](https://kono-o.github.io/glypher/) |
| [`docs/`](docs) | [Architecture](docs/ARCHITECTURE.md), [specification](docs/SPEC.md), and [hardware notes](docs/RESEARCH.md) |
| [`scripts/`](scripts) | SDK setup, releases, icon and font generation, and README media |

<details>
<summary><b>Build it yourself</b></summary>

Install JDK 21 and the Android SDK platform `android-37.2` before building.

```sh
git clone https://github.com/Kono-o/glypher && cd glypher
./scripts/fetch-glyph-sdk.sh        # Nothing's SDK; its licence keeps it out of this repository
./gradlew test testDebugUnitTest
./gradlew installDebug
```

To regenerate the README media, render the frames first, then run the media script. Optionally pass a folder
of screen recordings as the second argument.

```sh
GLYPHER_MEDIA=/tmp/media ./gradlew :core:render:test :core:toys:test --rerun
python3 scripts/make-media.py /tmp/media [recordings]   # recordings: home.mp4, studio.mp4… from adb screenrecord
```

</details>

[What's new](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Report a bug or ask for a glyph](https://github.com/Kono-o/glypher/issues) · [Security](SECURITY.md)

## Questions

<details>
<summary><b>Why is the matrix blank?</b></summary>

On **Home**, tap **Enable Glyph** and select Glypher as your Always-on Glyph Toy. Return to Home and check
that the button now reads **Glyph is set**.
</details>

<details>
<summary><b>Why do I still see Nothing’s built-in animations?</b></summary>

Nothing’s ringtone, notification and charging animations take priority. Open **Hub › Nothing's lights** and
follow the instructions for the animation you want Glypher to handle.
</details>

<details>
<summary><b>Does it work on the Phone (3) or other Nothing phones?</b></summary>

No. Glypher’s designs use the specific layout of the 137 LEDs on the Phone (4a) Pro.
</details>

## Credits

Created by **Arya** ([@Kono-o](https://github.com/Kono-o)) and released under the [MIT licence](LICENSE).
See [NOTICE](NOTICE) for third-party components and fonts. App names and logos belong to their respective owners.

Glypher is free and not affiliated with Nothing. "Nothing" and "Glyph" are trademarks of Nothing Technology Limited, whose
SDK may not be used commercially without their permission.
