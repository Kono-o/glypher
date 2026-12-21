# Letting people make it theirs

Every glyph you ship can be changed by the person using it. You add a button, and Glypher does the rest:

```kotlin
glypher.editGlyph(activity, "resting")    // Studio, on what "resting" shows now
glypher.createGlyph(activity, "resting")  // Studio, on an empty matrix
glypher.openSettings(activity)            // all your events, glyphs and transitions
```

Studio opens in your app's task. When they save, their glyph is used for that event from then on, and they're back in your app.

Your values are there too, so someone can put `{reps}` next to a clock, or build a gauge you never thought of.

## Whose is what

- **Your originals never change.** Editing one makes a copy, and "Back to your app's own" undoes it.
- **Updates are safe.** When your app ships a new pack, events the user left alone follow it. Events they changed stay the way
  they made them.
- **Uninstalling your app** removes its events and glyphs. Copies people made are theirs to keep.

## What your app can't see

It isn't told which glyph someone chose, what else is on the matrix, or which other apps are connected. If a glyph matters to
how your app works, that's a sign to rethink the design.
