# Without the library

The library is a thin layer over one Android call. If you can't use it, from Flutter or a game engine for example, you can make
the call yourself.

## The manifest

```xml
<queries>
    <package android:name="dev.glypher" />
</queries>

<!-- Lets Glypher find your app, and tells you when access changes. It carries no data. -->
<receiver android:name=".PlugReceiver" android:exported="true">
    <intent-filter>
        <action android:name="dev.glypher.connect.PLUG" />
    </intent-filter>
</receiver>
```

Your pack goes in `assets/app.glypher`, as always. In Flutter, that's `android/app/src/main/assets/`.

## The call

Everything goes through one content provider. Android tells Glypher which app is calling, so you don't send a name or a key.

```kotlin
val values = Bundle().apply { putString("reps", "12") }

val answer = contentResolver.call(
    Uri.parse("content://dev.glypher.connect"),
    "start",                                      // what
    "resting",                                    // the event
    Bundle().apply { putBundle("values", values) },
)
val reply = answer?.getString("reply")            // "ok"
```

Make it from a background thread: it may have to start Glypher. When Glypher isn't installed, it throws
`IllegalArgumentException`.

| Method | `arg` | Extras | Answer besides `reply` |
|---|---|---|---|
| `hello` | | | `protocol` (int), `live` (is Glypher the chosen toy?) |
| `moment` | event | `values` | |
| `start` | event | `values` | |
| `update` | | `values` | |
| `stop` | event, or null for all | | |
| `glyph` | | `glyph`: the glyph as JSON | |
| `ask` | | | `page`: a `PendingIntent` |
| `open` | | | `page` |
| `edit`, `create` | event | | `page` |

`values` is a Bundle of strings. Timers are written `until:<start>:<end>`, `since:<start>` or `paused:<left>:<total>`, all in
milliseconds.

Open a `page` with `startIntentSenderForResult` from your activity. On Android 14 and later, pass options with
`setPendingIntentBackgroundActivityStartMode(MODE_BACKGROUND_ACTIVITY_START_ALLOWED)`.

## The broadcast

Glypher sends `dev.glypher.connect.PLUG` to your app when the user allows it or switches it off. Call `hello` to see which, and
if it's `ok`, start the states that are on.

[Replies and limits](limits.md) apply here too.
