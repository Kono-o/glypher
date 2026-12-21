# Agent guide for Glypher

Read `docs/SPEC.md` and `docs/ARCHITECTURE.md` before changing behaviour; `docs/RESEARCH.md` holds
the platform facts (with confidence levels) the design depends on.

## Hard rules

- **Target device: Nothing Phone (4a) Pro only** (`Glyph.DEVICE_25111p`, 13×13, 137 LEDs, AOD toys only, no Glyph Touch).
- **Never commit `app/libs/*.aar`.** Nothing's SDK EULA forbids redistribution. Use `./scripts/fetch-glyph-sdk.sh`.
- **Never decompile/`javap` the SDK** (EULA §2.1(b)). Use the documented API and `docs/RESEARCH.md`.
- Only `:glyph` may import `com.nothing.*`.
- `core/*` modules stay pure Kotlin/JVM (no Android imports).
- No wake locks, hidden APIs or reflection into Nothing internals without an ADR in `docs/`.
- Notification content is never stored or logged.
- When behaviour changes, update SPEC/ARCHITECTURE in the same change.

## Commands

```sh
./scripts/fetch-glyph-sdk.sh
./gradlew test testDebugUnitTest      # all unit tests
./gradlew :core:rules:test            # one module
./gradlew assembleDebug
```
First builds are slow (several minutes); run long Gradle commands in the background.

## Conventions

- Kotlin official style, 4 spaces, trailing commas.
- Versions only in `gradle/libs.versions.toml`; module setup in `build-logic/convention`.
- compileSdk 37 (required by AndroidX), targetSdk 36, minSdk 34. AGP 9 built-in Kotlin: do not apply `org.jetbrains.kotlin.android`.
- DI is manual (`engine/GlypherRuntime`), not Hilt; see ARCHITECTURE §2.
- Tests: golden ASCII frames (`Frame.toAscii()`) for rendering, scenario tests for the rule engine.
- Anything only a real device can answer goes in `docs/DEVICE_SPIKES.md`, results in `docs/DEVICE_FINDINGS.md`.
- Vocabulary: *glyph* (what the matrix shows), *event* (when), *toy* (what you play with). Code still says Scene, Rule and Trigger for the model.
- Toys: shapes snap to LEDs through `crisp()`; readings go through `Smoother`/`Sticky`. Never draw raw sensor values.
- Icon, splash and toy preview come from `scripts/make-icon.py`, README pictures from `scripts/make-media.py`.
- Glypher Connect is public API: `connect/`, the pack format (`AppPack`), `ConnectProvider`'s methods and replies, and enum names in the model. Only add. Update `guide/` with it.
- `guide/maven/` holds published library versions: never change one. Raise `connectVersion`, then `./gradlew :connect:publishReleasePublicationToGuideRepository`.
- Guide pictures come from `scripts/make-guide-media.py`; `mdbook serve guide` previews the guide.
- Releases: bump `glypherVersion`, add to CHANGELOG.md, run `scripts/release.sh --publish`. Always the same key; never commit it.
