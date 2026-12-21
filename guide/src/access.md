# Asking for access

An app shows nothing until its user says so in Glypher. Ask when they've just shown interest, not on first launch:

```kotlin
glypher.askAccess(activity)
```

A sheet slides up over your app with your glyphs playing, and two buttons: **Allow** and **Don't allow**. If you want the answer straight away, it
arrives in `onActivityResult` with `Glypher.REQUEST_ACCESS`: `RESULT_OK` means allowed.

## Showing where things stand

```kotlin
glypher.access { access ->          // on the main thread
    when (access) {
        Access.ALLOWED       -> showCustomiseButton()
        Access.ASK,
        Access.DENIED        -> showAllowButton()
        Access.NOT_INSTALLED -> hideTheWholeSection()
        Access.NO_PACK       -> error("Glypher can't read assets/app.glypher")
    }
}
```

People can also switch your app on or off in Glypher. To hear about it:

```kotlin
glypher.addAccessListener(listener)   // onStart
glypher.removeAccessListener(listener) // onStop
```

## You don't have to check first

Calls made without access are ignored, so there's no need to wrap each one in an `if`. States that are on when the user taps
**Allow** appear at that moment: a workout that's already running shows up at once.

## Good manners

- Put the button in your settings, next to the feature it belongs to.
- Hide it when Glypher isn't installed. Most phones don't have a matrix.
- If the answer is no, leave it at that. Keep the button, drop the reminders.
