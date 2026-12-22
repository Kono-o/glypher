# Testing and troubleshooting

Test the design, the installed app and the hardware separately. A working Simulator preview confirms the project can render. It doesn’t confirm that your APK contains the same pack or that the user granted access.

## Nothing shows

| Where it fails | What to check |
|---|---|
| Simulator | Open the project’s event and inspect **Glyph & style**. Try a known input in **Stories**. Use **Ongoing** for states and **Moments** for one-off events. |
| Simulator works, app doesn’t | Query `glypher.access`. Check the package, asset path and event ID. The installed app and imported project are separate. |
| App values arrive but the glyph is missing | Check the event is enabled and inspect priority in **Flow**. Stop any test states left running. |
| Home shows the correct glyph but the back stays dark | On a Phone (4a) Pro select Glypher as the Always-on Glyph Toy. Confirm Home says **Glyph is set**. |
| Only charging or ringing looks wrong | Check **Hub › Nothing's lights**. The system’s own lighting takes precedence. |

On an emulator, use the Home preview. The physical LEDs and Nothing’s fonts are unavailable there.

## See what Glypher says

```sh
adb logcat -s Glypher GlypherConnect
```

`Glypher` reports library problems in a debug build. `GlypherConnect` reports pack validation and automation results. For example, `moment set_dnoe: unknown_event` means you should compare the ID with `set_done` in the installed pack. A quiet log alone cannot confirm that a glyph appeared.

```kotlin
glypher.setProblemListener { call, code ->
    android.util.Log.w("Matrix", "$call: $code")
}
```

This callback runs on a background thread. Avoid logging personal values. See [all reply codes and limits](reference/limits.md).

## Is the right pack installed?

For `NO_PACK`, inspect the built APK using Android Studio’s APK Analyzer. Look for exactly `assets/app.glypher`. A validation error in one event can prevent the whole pack from loading. Check the first problem reported in the log.

For stale designs, rebuild and install the updated APK. Apply Changes may leave the old asset in place. If only one event looks stale, check for an override before changing the pack. Restoring the app’s default replaces that event’s personal selection.

## Before shipping

| Test | Expected result |
|---|---|
| Decline access, then use the main feature | The app works without LEDs or repeated prompts. |
| Allow access halfway through a session | An active state can appear with its current value. Old moments stay in the past. |
| Start a timed state, interrupt it and wait past its deadline | The expired state stays closed when the interruption ends. |
| Cancel during a retry | Both the retry and the underlying job stop. |
| Send the shortest and longest supported text | Labels fit or have enough time to scroll. |
| Install an update over a customised event | Personal changes remain. Unmodified events use the new defaults. |

## Timing and release builds

A state times out after four hours by default. Set `maxMinutes` in the pack or renew a genuinely active job with `start`. Screen-off doze can delay updates, so use the app’s own notification or alarm for a deadline.

Connect requires no extra ProGuard rules. Repeat the access and asset checks with the release APK, especially if you have custom packaging rules.
