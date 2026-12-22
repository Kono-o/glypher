# Asking for access

Offer an explicit action such as **Show workout on the matrix** next to the workout settings. Tap it to call `glypher.askAccess(activity)`. Glypher previews the pack and asks the user to allow or decline it.

## Decide what to show

The callback runs on the main thread. Here the result is a label for a settings row. A missing pack is a packaging problem for the developer to investigate.

```kotlin
import dev.glypher.connect.Glypher
import dev.glypher.connect.Glypher.Access
```

```kotlin
fun labelFor(access: Access): String? = when (access) {
    Access.ALLOWED -> "Customise glyphs"
    Access.ASK, Access.DENIED -> "Enable glyphs"
    Access.NOT_INSTALLED, Access.NO_PACK -> null
}

val listener = Glypher.AccessListener { access ->
    val label = labelFor(access)
    button.visibility = if (label == null) android.view.View.GONE else android.view.View.VISIBLE
    button.text = label
    button.setOnClickListener {
        if (access == Access.ALLOWED) glypher.openSettings(activity)
        else glypher.askAccess(activity)
    }
}
```

Here `activity` is the current Activity and `button` is an Android Button. Keep the listener as a field while that screen exists. If someone declines, let them return to the setting when they choose.

## Handle changes outside the app

```kotlin
// In onStart
glypher.addAccessListener(listener)
glypher.access(listener)

// In onStop
glypher.removeAccessListener(listener)
```

The initial query covers changes made while the screen was closed. The listener covers changes while it is open. Remove the same listener instance you registered. In Compose, use `DisposableEffect` as in the [sample Activity](https://github.com/Kono-o/glypher/blob/main/sample/workout/src/main/kotlin/dev/glypher/sample/workout/MainActivity.kt).

If you handle activity results directly, check for `Glypher.REQUEST_ACCESS` and `Activity.RESULT_OK`. A successful result means the user granted access. Physical display still depends on Always-on Glyph Toy selection and priority.

## What if a session is already running?

The library remembers active states and their values in the current process. When access is granted, it resends them. A workout started before approval can become visible immediately. Earlier one-off moments are not replayed.

After process recreation, restore an ongoing session from your own app data. For a countdown, send the original deadline with `Timer.between` to avoid restarting it. If the deadline has passed, skip the start. [Timer examples](values.md#timers)
