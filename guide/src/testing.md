# Testing and troubleshooting

## See what Glypher says

In a debug build the library names every problem in the log:

```sh
adb logcat -s Glypher GlypherConnect
```

```text
W Glypher       : moment set_dnoe: unknown_event
W GlypherConnect: Pack of com.example.fit: event "resting" shows "rest_rng", but there is no such glyph
```

`Glypher` is your app's side, `GlypherConnect` is Glypher's. Every code is explained under
[Replies and limits](reference/limits.md).

To catch problems in your own tests or logging:

```kotlin
glypher.setProblemListener { call, code -> Log.w("Matrix", "$call: $code") }
```

## Test without the back of the phone

- **Home** in Glypher mirrors the matrix, with the name of the event showing.
- **Connected apps › your app** shows your values as they arrive, with their ranges.
- **Simulator** plays your events and sets your values by hand, and fakes calls, charging and notifications, so you can see
  how your events get along with the rest.

The library works the same on an emulator with Glypher installed, but there's no matrix, and Nothing's fonts are missing.

## Nothing shows

| Check | How |
|---|---|
| Is Glypher the Always-on Glyph Toy? | Glypher's Home says **Live** |
| Is your app allowed? | `access { … }` gives `ALLOWED` |
| Did Glypher get the call? | nothing in the log means yes |
| Is the event switched on? | look it up on Glypher's Home, under Connected apps |
| Is something more important showing? | the Simulator lists what's waiting underneath |
| Are Nothing's own lights in the way? | they always win; see *Hub › Nothing's lights* |

## Common surprises

**"NO_PACK", but the file is there.** It must be `src/main/assets/app.glypher`, and a pack with a mistake in it isn't used at
all. The `GlypherConnect` log lines say what's wrong.

**I changed the pack and see the old one.** Glypher reads it again when your app is updated. Reinstall, rather than using
Android Studio's *Apply Changes*. If you changed that event yourself in Glypher, your change wins: use "Back to the app's own"
on its page.

**A state went away on its own.** States have a time limit, four hours unless your pack says otherwise. Call `start` again
now and then for things that take longer.

**The countdown stutters with the screen off.** The phone is dozing. Glypher never keeps it awake.

## Release builds

The library needs no ProGuard rules. Make sure resource shrinking isn't set up to remove assets, which it doesn't by default.
