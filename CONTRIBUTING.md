# Contributing

Bug reports, new glyphs, toys and fixes are welcome.

1. Read [docs/SPEC.md](docs/SPEC.md) and [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before changing behaviour,
   and update them in the same pull request.
2. Fetch Nothing's SDK with `./scripts/fetch-glyph-sdk.sh`. Never commit the AAR and never decompile it:
   its licence forbids both.
3. Keep `core/*` pure Kotlin, and Nothing imports inside `:glyph`.
4. Run `./gradlew test testDebugUnitTest lintDebug` before you open a pull request.

**Adding a glyph**: add it to `core/render` (see `EventPresets.kt`), tag it with the events it suits, and
look at it with `GLYPHER_SHEET=/tmp/sheet ./gradlew :core:render:test --rerun`.

**Adding a toy**: extend `Toy` in `core/toys`, list it in `ToyBox.kt`. The tests then play it for you.

**Changing Glypher Connect** (`connect/`, packs, `ConnectProvider`): apps out there rely on it, so only add, never rename or
remove, and update the [guide](guide/README.md) in the same pull request.

Emulators show the wrong fonts and have no matrix, so please test on a Phone (4a) Pro if you can, and
say in the pull request if you couldn't.
