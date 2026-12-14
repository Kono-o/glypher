# Glypher

A glyph studio and all-purpose glyph engine for the **Nothing Phone (4a) Pro**'s 13 × 13 Glyph
Matrix. Design what the matrix shows (pixel frames, animations, scrolling text, live widgets), and
decide when it shows it (rules over calls, charging, camera, music, notifications and more).

> Status: **M0 foundations**. Core engine, renderer, rule engine, ringtone codec and an app shell
> are in place; the full studio and rule editor are next. See [docs/SPEC.md](docs/SPEC.md) §9.

Glypher supports the Phone (4a) Pro only. On other phones and emulators it runs in preview mode.

## Docs

| Doc | What's in it |
|---|---|
| [docs/SPEC.md](docs/SPEC.md) | Product spec: concepts, features, priorities, permissions, milestones |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Modules, data flow, rule engine semantics, rendering, driver, persistence, `.glyph` format |
| [docs/RESEARCH.md](docs/RESEARCH.md) | Platform facts with sources and confidence, community app survey, lessons learned |
| [docs/DEVICE_SPIKES.md](docs/DEVICE_SPIKES.md) | Experiments to run on a real 4a Pro (milestone M1) |
| [docs/GLYPHTONE_FORMAT.md](docs/GLYPHTONE_FORMAT.md) | Glyph ringtone format for the 4a Pro |

## Build

Requirements: JDK 17+ (21 recommended), Android SDK with platform `android-37.2`.

```sh
./scripts/fetch-glyph-sdk.sh        # downloads Nothing's SDK AAR into app/libs/ (gitignored, checksum-verified)
./gradlew test testDebugUnitTest    # unit tests
./gradlew assembleDebug             # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug              # onto a connected phone
```

Nothing's Glyph Matrix SDK is **not** in this repository: its licence forbids redistribution and
requires Nothing's written permission for commercial use. Read
[its licence](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit/blob/main/LICENSE.md)
before sharing APKs.

## On the phone

1. Install, open Glypher, turn on the master switch.
2. Home › Setup: grant notification access (music, notifications, caller name) and phone state (calls).
3. Select **Glypher** as the Always-on Glyph Toy: *Settings › Glyph Interface › Flip to Glyph › Always-on Glyph Toy*
   (the Setup button opens Nothing's toy manager).
4. Nothing's own glyphs (notifications, calls, camera countdown, flashlight) have priority over
   apps. Turn them off in *Settings › Glyph Interface* for the moments you want Glypher to handle.

Debugging: `adb logcat -s GlyphDriver Glypher`.

## Layout

```
core/matrix     13×13 geometry (137-LED mask), Frame, drawing, pixel font        (pure Kotlin)
core/model      Scene / Layer / Rule / Profile, .glyph JSON format               (pure Kotlin)
core/render     Compositor, layer renderers, templates, built-in presets          (pure Kotlin)
core/rules      RuleEngine: contexts + rules → what to show, with explanations    (pure Kotlin)
core/glyphtone  Glyph ringtone codec + Ogg Opus tag rewriter                      (pure Kotlin)
data            Room + DataStore repositories
glyph           The only code that talks to Nothing's SDK (real + preview drivers)
engine          Runtime, director loop, context sources, services
app             Compose UI
build-logic     Gradle convention plugins
```

## Licence

Not chosen yet (owner decision; see SPEC §10). Third-party notices: [NOTICE](NOTICE).
"Nothing" and "Glyph" are trademarks of Nothing Technology Limited. Glypher is not affiliated with Nothing.
