# The developer guide

Source of <https://kono-o.github.io/glypher/>, made with [mdBook](https://rust-lang.github.io/mdBook/). `mdbook serve guide` shows it while you write.

- `src/`: the pages. The pictures come from `scripts/make-guide-media.py`, drawn from the same code the pages show (`connect/src/test/java/dev/glypher/connect/Examples.java`).
- `maven/`: published versions of the library, served next to the guide. Never change one; raise `connectVersion` in `gradle.properties` and run `./gradlew :connect:publishReleasePublicationToGuideRepository`.
