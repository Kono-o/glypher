<p align="center">
  <img src="docs/media/banner.gif" alt="Glypher" width="100%">
</p>

<p align="center">
  <b>A studio, a toy box and a brain for the Glyph Matrix of the Nothing Phone (4a) Pro.</b>
</p>

<p align="center">
  <a href="https://github.com/Kono-o/glypher/releases/latest"><img src="https://img.shields.io/github/v/release/Kono-o/glypher?style=flat-square&color=000&labelColor=000&label=release" alt="Latest release"></a>
  <a href="https://github.com/Kono-o/glypher/actions/workflows/android.yml"><img src="https://img.shields.io/github/actions/workflow/status/Kono-o/glypher/android.yml?style=flat-square&labelColor=000&label=tests" alt="Tests"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-000?style=flat-square&labelColor=000" alt="MIT licence"></a>
</p>

<p align="center"><img src="docs/media/story.gif" alt="One glyph leading to the next: the time, a message, a call, charging, music, a photo" width="80%"></p>

Your phone has 137 LEDs on its back. Glypher decides what they show, and when: a call swings in, the
battery fills with liquid, every photo you take develops in its own way. Then it lets you draw your own.

## What it does

**Events.** Calls, messages, charging, the camera, music, alarms, focus modes, earphones, Wi-Fi, the torch, QR
codes and more. Each has several glyphs and can take turns between them, so no two photos look the same.

<p align="center"><img src="docs/media/glyphs.gif" alt="Twenty-four of the built-in glyphs, moving" width="100%"></p>

**Toys.** Dice, a hamster wheel, stacking blocks, a spirit level, a compass and dozens more. Tilt, shake and tap to
play, feel it in the vibration, and turn the phone over to play on the matrix itself.

<p align="center"><img src="docs/media/toys.gif" alt="Sixteen toys being played" width="100%"></p>

**Studio.** Layers, drawing, text in many pixel fonts, live values, gauges, particles, fireworks, effects and a timeline.
Take any built-in glyph apart and make it yours.

**Flow.** Pick the transition between any two glyphs, and see who wins when two things happen at once.

<p align="center">
  <img src="docs/media/home.png" alt="Home: the live matrix and every event" width="24%">
  <img src="docs/media/toybox.png" alt="Toys" width="24%">
  <img src="docs/media/studio.png" alt="Studio" width="24%">
  <img src="docs/media/flow.png" alt="Flow" width="24%">
</p>

## Install

1. Download the APK from the [latest release](https://github.com/Kono-o/glypher/releases/latest) and open it on your phone.
2. Open Glypher and follow **Set up Glyph**: choose Glypher as the Always-on Glyph Toy, and allow what you want it to react to.
3. Nothing's own lights (calls, notifications, torch) outrank every app. Switch off the ones you'd rather leave to Glypher in
   *Settings › Glyph Interface*.

Updates arrive in the app. It works on the **Phone (4a) Pro only**; elsewhere it is a preview.

**Private by design**: no account, no tracking. The only thing it asks the internet is whether there is a new version.
[More](PRIVACY.md)

## Build

JDK 21 and the Android SDK (`android-37.2`).

```sh
./scripts/fetch-glyph-sdk.sh        # Nothing's SDK; its licence keeps it out of this repository
./gradlew test testDebugUnitTest
./gradlew installDebug
```

Kotlin and Compose. The matrix, rules, renderer and toys are plain Kotlin modules with no Android in them, so they are
tested without a phone. [Architecture](docs/ARCHITECTURE.md) · [Specification](docs/SPEC.md) ·
[What we know about the hardware](docs/RESEARCH.md) · [Contributing](CONTRIBUTING.md)

## Credits

Made by **Arya** ([@Kono-o](https://github.com/Kono-o)). [MIT licence](LICENSE), third-party parts in [NOTICE](NOTICE).

Glypher is free and not affiliated with Nothing. "Nothing" and "Glyph" are trademarks of Nothing Technology Limited, whose
SDK may not be used commercially without their permission.
