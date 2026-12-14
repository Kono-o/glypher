# Device spikes (milestone M1)

Questions only a real Phone (4a) Pro can answer. Run each, record the Nothing OS build
(`Settings > About phone`, or `adb shell getprop ro.build.display.id`), and write results to
`docs/DEVICE_FINDINGS.md`. The Diagnostics screen (M1) will automate the sending side; until
then, `adb shell am start` + the Home screen test buttons are enough.

Useful commands:
```sh
adb logcat -s GlyphDriver Glypher AndroidRuntime
adb shell dumpsys activity services dev.glypher
adb shell dumpsys battery set ac 1; adb shell dumpsys battery set level 42; adb shell dumpsys battery reset
adb shell settings list global | grep -iE 'led_|glyph'     # S7
```

| ID | Question | Procedure | Record |
|---|---|---|---|
| **S1** | Does app-channel content (`setAppMatrixFrame`) stay visible with the screen off, locked, and face down? | Show a static test pattern from the engine; lock; wait 10 s, 1 min, 5 min; flip face down | Visible? For how long? Behaviour on unlock |
| **S2** | AOD toy behaviour | Select Glypher as Always-on Glyph Toy; show (a) a static frame and (b) a 4 fps animation on the toy channel | Is animation shown between `EVENT_AOD` ticks? Tick interval actually observed |
| **S3** | Matrix auto-timeout | Keep a static frame on the app channel without re-sending | Time until dark, if any; does re-sending (re-assert) restore it? |
| **S4** | Raw value range | Send `int[]` directly with values 255 and 4095 (gradient) vs the bitmap path | Which range is correct? Visual linearity (gamma) |
| **S5** | AOD dimming | Same frame on toy vs app channel, photographed at fixed exposure | Relative brightness; compensation factor |
| **S6** | Glyph ringtone playback | Install a generated 169-col composition into `Ringtones/Compositions`; select it via the system ringtone picker; call the phone | Do lights play? Which picker path registers the light track? Per-contact ringtone? |
| **S7** | System glyph settings | `settings list global` before/after toggling each Glyph setting in Nothing's UI | Key names and values on 4a Pro; can `WRITE_SECURE_SETTINGS` toggle them? |
| **S8** | Battery cost | Default profile, 8 h screen-off idle, with and without Glypher; then a 30 fps animation for 30 min | % drain attributable to Glypher; wakeups (`dumpsys batterystats`) |
| **S9** | Coexistence | Trigger a Nothing notification glyph, an incoming call (contact identifier), and camera countdown while Glypher shows a scene | Does Glypher's frame return after each, with and without re-assert? Delay needed |
| **S10** | Call contexts | Incoming call with and without notification access | Ringing/offhook latency; caller name available from the dialer notification? |
