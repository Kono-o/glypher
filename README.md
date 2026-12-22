<p align="center">
  <a href="https://github.com/Kono-o/glypher/releases/latest"><img src="docs/media/banner.gif" alt="Glypher" width="100%"></a>
</p>

<h3 align="center">A studio, a toy box and a brain for the Glyph Matrix<br>of the Nothing Phone (4a) Pro</h3>

<p align="center">
  <a href="https://github.com/Kono-o/glypher/releases/latest"><img src="https://img.shields.io/badge/release-v0.0.6-f63535?style=flat-square&labelColor=111" alt="Latest release v0.0.6"></a>
  <a href="https://github.com/Kono-o/glypher/actions/workflows/android.yml"><img src="https://img.shields.io/github/actions/workflow/status/Kono-o/glypher/android.yml?style=flat-square&labelColor=111&label=tests" alt="Tests"></a>
  <a href="https://github.com/Kono-o/glypher/releases"><img src="https://img.shields.io/github/downloads/Kono-o/glypher/total?style=flat-square&color=333&labelColor=111" alt="Downloads"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-333?style=flat-square&labelColor=111" alt="MIT licence"></a>
  <img src="https://img.shields.io/badge/Kotlin-Compose-333?style=flat-square&labelColor=111&logo=kotlin&logoColor=white" alt="Kotlin and Compose">
  <img src="https://img.shields.io/badge/Android-14%2B-333?style=flat-square&labelColor=111&logo=android&logoColor=white" alt="Android 14 or later">
</p>

<p align="center">
  <a href="#install"><b>Install v0.0.6</b></a> ·
  <a href="#events">Events</a> ·
  <a href="#people--apps">People &amp; apps</a> ·
  <a href="#animals">Animals</a> ·
  <a href="#toys">Toys</a> ·
  <a href="#studio">Studio</a> ·
  <a href="#flow">Flow</a> ·
  <a href="#the-app">The app</a> ·
  <a href="#for-developers">For developers</a> ·
  <a href="#the-repository">Repository</a> ·
  <a href="#questions">Questions</a>
</p>

<p align="center"><img src="docs/media/montage.gif" alt="Forty-four glyphs in quick match cuts, each one starting in the shape the last one ended in" width="88%"></p>

Your phone has 137 LEDs on its back. Glypher decides what they show, and when: a call swings in, the battery fills
with liquid, every photo you take develops in its own way. Then it lets you draw your own.

<table align="center">
  <tr align="center">
    <td><h3>694</h3>glyphs</td>
    <td><h3>57</h3>events</td>
    <td><h3>53</h3>toys</td>
    <td><h3>44</h3>effects</td>
    <td><h3>34</h3>transitions</td>
    <td><h3>14</h3>fonts</td>
  </tr>
</table>

## Events

Calls, messages, charging, the camera, music, alarms, focus modes, earphones, Wi-Fi, the torch, QR codes and more. Each
has several glyphs and can take turns between them, so no two photos look the same.

<p align="center"><img src="docs/media/glyphs.gif" alt="A wall of forty-eight glyphs, each turning into another and back" width="100%"></p>

## People & apps

Give a friend, a group chat or an app its own lights. A cat can greet you when Sam writes on WhatsApp,
a rocket can launch when Sam calls, and a little robot can watch over your Discord server.

Open **Home → People & apps → + New**. Pick a contact, choose a recent sender or type the name as it appears
in the notification. Choose the apps, then pick a notification animation, the picture it turns into, and a glyph for
calls. The picture stays a few seconds and hands back to whatever was showing; turn on **Linger until seen** to keep it
until you dismiss the matching notifications.

Glypher uses the names and call details that apps share in their notifications. If an app hides the sender,
you can still set a glyph for the whole app.

### Moving pictures

Choose from **175 pictures** across seven shelves. Here are some app icons, faces, people, symbols and objects.

<p align="center"><img src="docs/media/people.gif" alt="32 animated pictures including WhatsApp, Discord, Instagram, Telegram, a waving figure and a launching rocket" width="100%"></p>

### Animals

All **42 animals** in the picker, from the cat flicking its tail to the pufferfish inflating.
Look for the snapping crab and the stingray in the second row.

<p align="center"><img src="docs/media/animals.gif" alt="42 animated animal glyphs including a seated cat and dog, two rows of sea creatures, birds, insects and a dinosaur" width="100%"></p>

### Calls and notifications

Pick from **32 ringtone animations** and **32 notification animations**. Calls loop while the phone rings.
Message alerts finish in the dark so you can tell two quick messages apart. Your sounds stay the same.

<p align="center"><img src="docs/media/signals.gif" alt="Eight looping call animations above eight short alerts including Drip, Jackpot and Sprout" width="100%"></p>

## Toys

Dice, a hamster wheel, falling blocks, a spirit level, a compass, a maze and dozens more. Tilt, shake and tap to play,
feel it in the vibration, and turn the phone over to play on the matrix itself.

<p align="center"><img src="docs/media/toys.gif" alt="Twenty-four toys being played" width="100%"></p>

## Studio

Layers, drawing, text, live values such as the time or the battery, gauges, particles, fireworks, effects and a
timeline. Start from nothing, or take any built-in glyph apart and make it yours.

What you make is also saved in `Documents/Glypher`, so it survives uninstalling, and any glyph can be shared as a file.

## Flow

One glyph leads to the next. Pick the transition between any two, and see who wins when two things happen at once.

<p align="center"><img src="docs/media/story.gif" alt="One glyph leading to the next: the time, a message, a call, charging, music, a photo" width="88%"></p>

## The app

<table align="center">
  <tr>
    <td width="33%"><img src="docs/media/app-home.gif" alt="Recording: the app opens and its logo flies onto the matrix on Home"></td>
    <td width="33%"><img src="docs/media/app-studio.gif" alt="Recording: drawing a smile in Studio and making it twinkle"></td>
    <td width="33%"><img src="docs/media/app-toys.gif" alt="Recording: the toy box, then the hamster wheel"></td>
  </tr>
  <tr align="center"><td><b>Home</b><br>what the matrix shows right now</td><td><b>Studio</b><br>draw it, then bring it to life</td><td><b>Toys</b><br>the box, and who lives in it</td></tr>
  <tr>
    <td width="33%"><img src="docs/media/app-flow.gif" alt="Recording: Flow, with glyphs joined by arrows"></td>
    <td width="33%"><img src="docs/media/app-simulator.gif" alt="Recording: the simulator playing an incoming call"></td>
    <td width="33%"><img src="docs/media/app-update.gif" alt="Recording: an update downloading in the app"></td>
  </tr>
  <tr align="center"><td><b>Flow</b><br>what leads to what</td><td><b>Simulator</b><br>try a call without getting one</td><td><b>Updates</b><br>downloaded inside the app</td></tr>
</table>

## Install

> [!IMPORTANT]
> Glypher is made for the **Nothing Phone (4a) Pro** only. On any other phone it is just a preview on the screen.

1. Download the APK (about 4 MB) from the [latest release](https://github.com/Kono-o/glypher/releases/latest) and open it on your phone.
2. Open Glypher and follow **Set up Glyph**: choose Glypher as the Always-on Glyph Toy, and allow what you want it to react to.
3. Nothing's own lights (ringtones, notifications, charging, Glyph Progress) outrank every app. **Hub › Nothing's lights** shows
   which are on and how to leave them to Glypher.

Later updates arrive in the app. To check that a download is genuine, compare its signature with the one in
[SECURITY.md](SECURITY.md).

**Private by design.** No account, no ads, no tracking. The only thing it asks the internet is whether there is a new
version, and you can switch that off. [More](PRIVACY.md)

## For developers

**Glypher Connect** puts your own app on the matrix. Say what happens, and Glypher shows it: your events, your live
values, and glyphs you design in Studio, with all the effects and transitions on this page.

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
val glypher = Glypher.connect(context)

glypher.start("resting", mapOf("rest" to Timer.seconds(90)))   // counts down by itself
glypher.moment("record", mapOf("kg" to 100))                   // plays once
```

Design the glyphs on your phone, export one file into your app's assets, and add one small library. People allow your app
once, and can then change every glyph and transition to their taste. On phones without Glypher, those lines do nothing.

**[Read the guide](https://kono-o.github.io/glypher/)** ·
[Quick start](https://kono-o.github.io/glypher/quick-start.html) ·
[Cookbook](https://kono-o.github.io/glypher/cookbook.html) ·
[Sample app](sample/workout)

Connect needs Glypher 0.0.6 or newer. Tasker, Home Assistant and `adb` [work too](https://kono-o.github.io/glypher/automation.html), without an app of your own.

## The repository

Kotlin and Jetpack Compose, in small modules. The matrix, rules, renderer and toys are plain Kotlin with no Android in
them, so they are tested without a phone, and the pictures above come from the same renderer as the lights on the back.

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
| [`engine/`](engine) · [`glyph/`](glyph) · [`data/`](data) | Listening to the phone, driving the LEDs, saving your work |
| [`app/`](app) | Home, Toys, Studio, Flow and Settings |
| [`connect/`](connect) · [`sample/`](sample/workout) · [`guide/`](guide) | The library for other apps, an app that uses it, and [its guide](https://kono-o.github.io/glypher/) |
| [`docs/`](docs) | [Architecture](docs/ARCHITECTURE.md), [specification](docs/SPEC.md), and [what we know about the hardware](docs/RESEARCH.md) |
| [`scripts/`](scripts) | Fetching the SDK, making a release, drawing the icon and the pictures on this page |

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
python3 scripts/make-media.py /tmp/media
```

</details>

[What's new](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Report a bug or ask for a glyph](https://github.com/Kono-o/glypher/issues) · [Security](SECURITY.md)

## Questions

<details>
<summary><b>Nothing shows on the back of my phone</b></summary>

Glypher only draws while it is the chosen Always-on Glyph Toy. Open **Set up Glyph** on Home, and choose it there.
</details>

<details>
<summary><b>Nothing's own animation plays over mine</b></summary>

The phone gives its own ringtone and notification lights priority over every app. Turn those off in
**Hub › Nothing's lights** and Glypher takes over.
</details>

<details>
<summary><b>Does it work on the Phone (3) or other Nothing phones?</b></summary>

No. Their lights have a different shape and size, and every glyph here is drawn for these 137 LEDs.
</details>

## Credits

Made by **Arya** ([@Kono-o](https://github.com/Kono-o)). [MIT licence](LICENSE), third-party parts in [NOTICE](NOTICE).

Glypher is free and not affiliated with Nothing. "Nothing" and "Glyph" are trademarks of Nothing Technology Limited, whose
SDK may not be used commercially without their permission.
