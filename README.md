<p align="center">
  <a href="https://github.com/Kono-o/glypher/releases/latest"><img src="docs/media/banner.gif" alt="Glypher" width="100%"></a>
</p>

<h3 align="center">Everything the Glyph Matrix on the back of the Nothing Phone (4a) Pro can show,<br>and a studio to make the rest</h3>

<p align="center">
  <a href="https://github.com/Kono-o/glypher/releases/latest"><img src="https://img.shields.io/badge/release-v0.0.7-f63535?style=flat-square&labelColor=111" alt="Latest release v0.0.7"></a>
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

The back of the phone has 137 LEDs. Glypher decides what they show and when: who is calling, how full the battery is,
which app just wrote, what is playing. Every glyph can be changed, taken apart in the studio, or replaced by one of
your own, and other apps can bring theirs.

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

Calls, messages, charging, the camera, music, alarms, timers, navigation, focus modes, earphones, Bluetooth, the torch,
QR codes, downloads, the volume and more: 58 events, each with its own shelf of glyphs. An event can keep one glyph or
take turns between several, so the tenth photo of the day doesn't look like the first.

<p align="center"><img src="docs/media/glyphs.gif" alt="A wall of forty-eight glyphs, each turning into another and back" width="100%"></p>

Charging alone has more than forty: by the kind of plug, a wireless pad, a magnet snapping on, or a socket that smiles.

<p align="center"><img src="docs/media/charging.gif" alt="Sixteen charging glyphs: a smiling socket, a cable, a battery filling bar by bar, a hamster wheel, a sprout, the sun, gathering charge, lightning and more" width="100%"></p>

Each event is a rule. Rules have an order, so a call covers the music and the music comes back after it; an event can
play once, stay while something lasts, sit on top of what is showing, or begin and end with an intro and an outro.

<table align="center">
  <tr>
    <td width="50%"><img src="docs/media/app-home.gif" alt="Recording: Home, with the live matrix, brightness, and the events list filtered by kind"></td>
    <td width="50%"><img src="docs/media/app-events.gif" alt="Recording: the Charging event and the glyphs it can show"></td>
  </tr>
  <tr align="center"><td><b>Home</b><br>the matrix as it is now, and every event</td><td><b>An event</b><br>its intro, glyph and outro, and its shelf</td></tr>
</table>

## Transitions and effects

Glyphs never just swap. Between any two there is a transition, chosen app-wide, per event, or for one pair in
**Flow**. Inside a glyph, any layer can have effects, and particle generators fill the space behind it.

<p align="center"><img src="docs/media/transitions.gif" alt="Sixteen transitions between a smiley and a heart: fade, dissolve, iris, stardust, vortex, shutter, recharge, glitch, zap, blinds, ripple, starburst, flip, melt, rainfall, pixelate" width="100%"></p>
<p align="center"><img src="docs/media/effects.gif" alt="Sixteen effects on one heart: pulse, twinkle, shimmer, wobble, swing, glitch, echo, spotlight, sparks, drip, orbiters, shockwave, glow, outline, halftone, kaleidoscope" width="100%"></p>
<p align="center"><img src="docs/media/particles.gif" alt="Sixteen particle generators: fireworks, galaxy, tornado, snow, lava, swarm, smoke, starfield, shooting stars, puddle, waterfall, welding, charge, whirlpool, petals, comets" width="100%"></p>

**Flow** draws the events as a map: what leads to what, the transition on every arrow, and which event wins when two
happen at once. The **Simulator** plays any of it without waiting for a real call.

<p align="center"><img src="docs/media/story.gif" alt="One glyph leading to the next: the time, a message, a call, charging, music, a photo" width="88%"></p>

<table align="center">
  <tr>
    <td width="50%"><img src="docs/media/app-flow.gif" alt="Recording: Flow, with events joined by arrows, then priority and style"></td>
    <td width="50%"><img src="docs/media/app-simulator.gif" alt="Recording: the Simulator playing an incoming call on the matrix"></td>
  </tr>
  <tr align="center"><td><b>Flow</b><br>what leads to what, and who wins</td><td><b>Simulator</b><br>a call, without anyone calling</td></tr>
</table>

## People and apps

A friend, a group chat or an app can have its own lights. A rule says who it is for (contacts, names as they appear in
notifications, apps, or words in the message), then picks three things: the notification animation, the picture it turns
into, and what plays when they call. It works with any app that posts notifications; names stay up to date when
contacts are renamed.

<table align="center">
  <tr>
    <td width="34%"><img src="docs/media/app-people.gif" alt="Recording: a new rule, choosing a picture from the animals and apps shelves, then the notification and call animations"></td>
    <td width="66%">
      <img src="docs/media/apps.gif" alt="App pictures: WhatsApp, Instagram, Discord, Telegram, Messenger, Signal, Snapchat, X, Reddit, YouTube, Spotify, Gmail, Slack, GitHub, Twitch, TikTok" width="100%"><br><br>
      <img src="docs/media/signals.gif" alt="Eight call animations above eight notification animations" width="100%">
    </td>
  </tr>
</table>

175 moving pictures to choose from, on seven shelves: apps, faces, people, symbols, objects and 42 animals.

<p align="center"><img src="docs/media/people.gif" alt="32 animated pictures: app icons, faces, people waving and dancing, a launching rocket" width="100%"></p>
<p align="center"><img src="docs/media/animals.gif" alt="42 animated animals, from a cat flicking its tail to a pufferfish inflating" width="100%"></p>

## Toys, tools and games

53 of them. Dice, a spirit level, a compass, a metal detector, Morse code, a hamster wheel, falling blocks, a maze you
tilt. Shake, tilt and tap to play, feel it in the vibration, or turn the phone over and play on the matrix itself.

<p align="center"><img src="docs/media/toys.gif" alt="Twenty-four toys being played" width="100%"></p>

## Studio

Glyphs are stacks of layers: drawings and frame-by-frame animation, icons, text, clocks, gauges, particles, other glyphs.
Every layer has a place on the timeline, keyframed movement, effects, a way in and out, a speed, and can play backwards.
Any of the 748 built-in glyphs opens as a remix, already taken apart into its layers; the original stays as it is.

<table align="center">
  <tr>
    <td width="50%"><img src="docs/media/app-studio.gif" alt="Recording: remixing the Firework preset in Studio, changing its burst, effects and layers"></td>
    <td width="50%"><img src="docs/media/app-text.gif" alt="Recording: a new glyph with a text layer showing the song that is playing, trying fonts"></td>
  </tr>
  <tr align="center"><td><b>Remix</b><br>any glyph, taken apart</td><td><b>Text</b><br>live values, in any font</td></tr>
</table>

Text and gauges read live values: `{time:HH:mm}`, `{battery.level}`, `{media.title}`, `{call.name}`,
`{progress.percent}`, `{volume.percent}`, and whatever connected apps send.

<p align="center"><img src="docs/media/variables.gif" alt="Live values on the matrix: the time, the battery, a song scrolling past, a caller, progress, the volume, the day and the seconds" width="100%"></p>

44 fonts, grouped by kind: hand-drawn pixel fonts such as a 5 × 8 with real lower case, seven-segment displays, digits
for clocks, serifs, monospace, and smooth ones that use the LEDs' in-between brightness.

<p align="center"><img src="docs/media/fonts.gif" alt="Sixteen of the fonts" width="100%"></p>

What you make is also kept in `Documents/Glypher`, so it survives uninstalling, and any glyph can be shared as one file.

## For developers

**Glypher Connect** puts your own app on the matrix. Your app says what is happening; Glypher shows it with glyphs you
design on the phone, and with everything above: transitions, effects, priorities, intros and outros. People allow your
app once, and can then change any of your glyphs to their taste.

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

Your events, values and glyphs live in one `.glypher` file in your app's assets, made in Glypher itself. Values say what
they are: a range, a unit, a step, or a set of choices, so gauges fill the right way and people know what they are
looking at. On phones without Glypher, the library does nothing.

<table align="center">
  <tr>
    <td width="34%"><img src="docs/media/app-connect.gif" alt="Recording: a connected app's events, values with their ranges, its glyphs and its About page"></td>
    <td>

**[Read the guide](https://kono-o.github.io/glypher/)**

- [Quick start](https://kono-o.github.io/glypher/quick-start.html), from nothing to a glyph on the back of the phone
- [Cookbook](https://kono-o.github.io/glypher/cookbook.html), recipes for common apps
- [The library](https://kono-o.github.io/glypher/reference/library.html) and [the `.glypher` file](https://kono-o.github.io/glypher/reference/pack.html)
- [Tasker, Home Assistant and `adb`](https://kono-o.github.io/glypher/automation.html), without an app of your own
- [Sample app](sample/workout), a workout tracker

</td>
  </tr>
</table>

## Install

> [!IMPORTANT]
> Glypher is made for the **Nothing Phone (4a) Pro** only. On other phones it shows the matrix on the screen and nothing more.

1. Download the APK from the [latest release](https://github.com/Kono-o/glypher/releases/latest) and open it on the phone.
2. Open Glypher and tap **Enable Glyph**: choose Glypher as the Always-on Glyph Toy, then allow what it should react to.
3. Nothing's own lights (ringtones, notifications, charging) come before every app. **Hub › Nothing's lights** shows which
   are on and how to hand them over.

Updates arrive inside the app. To check that a download is genuine, compare its signature with the one in
[SECURITY.md](SECURITY.md).

**Private.** No account, no ads, no analytics. Notifications are read on the phone and never stored. The only request to the
internet asks whether there is a new version, and it can be switched off. [More](PRIVACY.md)

## The repository

Kotlin and Jetpack Compose, in small modules. The matrix, the rules, the renderer and the toys are plain Kotlin with no
Android in them, so they are tested without a phone, and every picture on this page comes from the same renderer as the
lights.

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
| [`engine/`](engine) · [`glyph/`](glyph) · [`data/`](data) | Listening to the phone, driving the LEDs, keeping your work |
| [`app/`](app) | Home, Toys, Studio, Flow, the Simulator and the Hub |
| [`connect/`](connect) · [`sample/`](sample/workout) · [`guide/`](guide) | The library for other apps, an app that uses it, and [its guide](https://kono-o.github.io/glypher/) |
| [`docs/`](docs) | [Architecture](docs/ARCHITECTURE.md), [specification](docs/SPEC.md), and [what is known about the hardware](docs/RESEARCH.md) |
| [`scripts/`](scripts) | Fetching the SDK, releasing, drawing the icon, the fonts and the pictures on this page |

<details>
<summary><b>Build it yourself</b></summary>

JDK 21 and the Android SDK (`android-37.2`).

```sh
git clone https://github.com/Kono-o/glypher && cd glypher
./scripts/fetch-glyph-sdk.sh        # Nothing's SDK; its licence keeps it out of this repository
./gradlew test testDebugUnitTest
./gradlew installDebug
```

The pictures on this page:

```sh
GLYPHER_MEDIA=/tmp/media ./gradlew :core:render:test :core:toys:test --rerun
python3 scripts/make-media.py /tmp/media [recordings]   # recordings: home.mp4, studio.mp4… from adb screenrecord
```

</details>

[What's new](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Report a bug or ask for a glyph](https://github.com/Kono-o/glypher/issues) · [Security](SECURITY.md)

## Questions

<details>
<summary><b>Nothing shows on the back of the phone</b></summary>

Glypher draws only while it is the chosen Always-on Glyph Toy. On Home, **Enable Glyph** opens the list to choose it from;
once it is chosen the button says **Glyph is set**.
</details>

<details>
<summary><b>Nothing's own animation plays instead of mine</b></summary>

The phone puts its own ringtone, notification and charging lights before every app. Turn those off as
**Hub › Nothing's lights** describes, and Glypher takes over.
</details>

<details>
<summary><b>Does it work on the Phone (3) or other Nothing phones?</b></summary>

No. Their lights have a different shape and size, and every glyph here is drawn for these 137 LEDs.
</details>

## Credits

Made by **Arya** ([@Kono-o](https://github.com/Kono-o)). [MIT licence](LICENSE); third-party parts, fonts included, in
[NOTICE](NOTICE). The app pictures refer to apps so that people can tell them apart; those names and logos belong to their
owners.

Glypher is free and not affiliated with Nothing. "Nothing" and "Glyph" are trademarks of Nothing Technology Limited, whose
SDK may not be used commercially without their permission.
