# The developer guide

Source of <https://kono-o.github.io/glypher/>, made with [mdBook](https://rust-lang.github.io/mdBook/). `mdbook serve guide` shows it while you write.

- `src/`: the pages. The pictures come from `scripts/make-guide-media.py`, drawn from the same code the pages show (`connect/src/test/java/dev/glypher/connect/Examples.java`).
- `maven/`: published versions of the library, served next to the guide. Never change one; raise `connectVersion` in `gradle.properties` and run `./gradlew :connect:publishReleasePublicationToGuideRepository`.

## Cookbook projects

The files in `src/packs/` are real pack downloads. Each chapter in `src/recipes/` uses one of those packs.
Keep the event and value IDs in the Kotlin examples in sync with the file. The Connect tests decode the packs,
check their references and render the scenes using sample inputs.

From the repository root, regenerate the guide previews with JDK 21 and Python 3 with Pillow installed.

```sh
GLYPHER_GUIDE=/tmp/glypher-guide ./gradlew :connect:testDebugUnitTest --rerun
python3 scripts/make-guide-media.py /tmp/glypher-guide
mdbook build guide
```

`CookbookTest.java` produces the cookbook frames. Keep glyph IDs unique across the example packs because
each output is named `recipe_<glyph-id>.gif`. For a new topic add its filename to the test and link its chapter
from both `src/SUMMARY.md` and `src/cookbook.md`.
