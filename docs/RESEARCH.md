# Glypher research notes

Research date: 2026-12-15. Target: **Nothing Phone (4a) Pro only**.

This file records what is known about the platform, where each fact comes from, and how sure we
are. Everything Glypher's design relies on is listed here; anything marked **unverified** has a
matching experiment in [DEVICE_SPIKES.md](DEVICE_SPIKES.md).

Confidence labels:
- **Official**: Nothing's own documentation or SDK repository.
- **Community-verified**: reported by working open-source apps that run on the device.
- **Reported**: claimed by one source, not cross-checked.
- **Unverified**: our assumption; needs a device test.

---

## 1. The hardware

| Fact | Value | Confidence / source |
|---|---|---|
| Matrix | Round, **13 × 13 grid, 137 LEDs** | Official: [GlyphMatrix-Developer-Kit README][gdk] supported-devices table; `image/25111_spec.svg` |
| SDK device id | `Glyph.DEVICE_25111p`; `Common.is25111p()` | Official |
| Glyph Touch (button) | **No** | Official: "`DEVICE_25111p` does not support Glyph Touch and only features AOD toys" |
| Third-party toy types | **AOD toys only** | Official |
| LED mask (lit columns per row) | 4-8, 2-10, 1-11, 1-11, 0-12 ×5, 1-11, 1-11, 2-10, 4-8 | Official spec image; matches the row-major index ranges in [SebiAi docs][sebiai] (4-8, 15-23, 27-37, 40-50, 52-116, 118-128, 131-141, 145-153, 160-164). Encoded and unit-tested in `core/matrix/MatrixSpec.kt` |
| Brightness range | About 3,000 nits peak (marketing) | Reported (launch coverage) |
| Hardware value depth | 12-bit (0..4095) on the raw `int[]` path | Reported by Glyph Lab (4a Pro app) and DotForge (Phone 3); consistent with the 0..4095 ringtone format. Glypher defaults to the documented bitmap path; see spike S4 |

Toy preview image spec (official `25111_spec.svg`): 512 × 512 canvas, 440 × 440 matrix, 30 × 30 px
LEDs, background `#000000`, lit `#FFFFFF`, unlit `#1C1C1C`.

## 2. The SDK (Glyph Matrix SDK 2.0)

Source: [GlyphMatrix-Developer-Kit][gdk] at commit `999b1143` (2026-03-10, "adds Phone (4a) Pro").
AAR `glyph-matrix-sdk-2.0.aar`, SHA-256 `be00ee9cd7115f6b11984c6e31fe98e298fb726940d1555063610685ef3bbf29`
(matches the hash recorded independently by CustomGlyph).

### API surface we use

| API | Notes |
|---|---|
| `GlyphMatrixManager.getInstance(ctx)` | Process-wide singleton. Only one owner may `unInit()`. |
| `init(Callback)` / `unInit()` | Binds the system Glyph service. |
| `register(Glyph.DEVICE_25111p)` | Returns **boolean** in the shipped AAR (README table says void). Community-verified (CustomGlyph, Dotwave). |
| `setAppMatrixFrame(int[])` | App channel. Needs system build **20250801+**. Official. |
| `closeAppMatrix()` | Stops app content. 20250801+. Official. |
| `setMatrixFrame(int[])` / `turnOff()` | Toy channel, only while our toy service is bound. Official. |
| `GlyphMatrixObject.Builder` | Bitmap source (must be 1:1), position, scale 0-200, orientation, brightness 0-255. Official. |
| `GlyphMatrixFrame.Builder().addTop/addMid/addLow(...).build(context).render()` | Max 3 objects per frame. **`build(Context)` is required in SDK 2.0**; the README sample shows `build()`. Community-verified (GlyphLIFE CI compile, Dotwave). |
| `Common.getDeviceMatrixLength()` | 13 on 4a Pro. **Returns 0 on the emulator, and the SDK then fails in `GlyphMatrixObject.Builder`.** Reported by CustomGlyph. So Glypher uses a fake driver off-device. |
| `GlyphToy.MSG_GLYPH_TOY`, `MSG_GLYPH_TOY_DATA`, `EVENT_AOD`, `EVENT_CHANGE`, `EVENT_ACTION_DOWN/UP` | Toy messages via `Messenger`. Only `EVENT_AOD` matters on 4a Pro. |
| `setGlyphMatrixTimeout(boolean)` | **Undocumented**; meaning unknown. Dotwave exposes it as an opt-in debug option. Glypher does not call it (spike S3). |

### Manifest requirements

- `<uses-permission android:name="com.nothing.ketchum.permission.ENABLE"/>` (official).
- Toy service: action `com.nothing.glyph.TOY`, meta-data `com.nothing.glyph.toy.name` and `.image`
  (required), `.summary` and `.introduction` (optional), and on 4a Pro **`com.nothing.glyph.toy.aod_support = 1`** (required).
- `NothingKey` meta-data: the Glyph-Developer-Kit says the key restriction "has been removed starting
  from Android B (Android 16)", yet still "highly recommended to keep the NothingKey meta-data … to
  avoid potential stability issues". Debug uses `"test"`. Glypher targets API 36 and keeps the entry.
- `<queries><package android:name="com.nothing.thirdparty"/></queries>`: harmless precaution used by
  Dotwave for package visibility.

### Toys manager deep link (official, system 20250829+)

```
component = com.nothing.thirdparty/com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity
```
There is **no API to read or set** the user's selected AOD toy (CustomGlyph). Onboarding must ask the
user to confirm they selected it.

### Debug mode (legacy strip SDK, may not apply to Matrix)

`adb shell settings put global nt_glyph_interface_debug_enable 1`. Auto-disables after 48 h.

### Licence (important)

`LICENSE.md` (Glyph SDK EULA):
- §2.1(b) no reverse engineering or decompiling (so we only use the documented API and the
  community's documented findings, and never `javap` the AAR ourselves),
- §2.1(c) no redistribution (so the AAR is **gitignored** and fetched by `scripts/fetch-glyph-sdk.sh`),
- §2.2 **commercial use requires prior written permission from Nothing**.

## 3. Display priority (official)

From `image/23111_25111_priority.svg`, high → low:

1. Glyph Flashlight
2. Preview (Glyph brightness)
3. Camera Countdown Preview
4. Contact Identifier
5. Preview (Notification/Ringtone)
6. *Toy (GDK), Phone (3) only*
7. Notification
8. Essential Recording Light Effect
9. **Third-Party App Usage (GDK)**: our `setAppMatrixFrame`
10. Flip to Glyph
11. Volume Indicator
12. NFC Triggered Light Effects
13. Essential Notification
14. **AOD Toy (GDK)**: our toy service

Consequences for Glypher:
- The app channel beats Flip to Glyph, volume, NFC and Essential notifications, and our own AOD toy.
- Nothing's **notification glyphs, contact identifier (calls), camera countdown and flashlight beat us**.
  Glypher cannot override them; it can only (a) ask the user to switch them off, and (b) re-send its
  frame after they finish. The app is never told it was covered (DotForge's finding), so the engine
  re-asserts periodically and on screen-on/unlock.
- Ringtone glyph playback is not on the ladder. The ringtone-with-glyph route goes through glyph
  ringtone files (section 6).

## 4. System behaviour we can rely on, and what we can't

| Question | Status |
|---|---|
| Can a third-party app replace system ringtone/notification/charging/camera glyphs? | **No API.** Official docs have nothing; community apps agree. |
| Can an app draw while not selected as a toy? | **Yes**, app channel (`setAppMatrixFrame`), as long as the process runs. Official + community. |
| Does app-channel content stay visible with the screen off/locked? | **Unverified** (Dotwave lists it as open; CustomGlyph only uses the app route while unlocked on Phone 3). Spike S1. |
| Does the matrix time out by itself? | GitHub issue on the official example reports a dark matrix after 3-4 min on Phone (3); **unverified on 4a Pro**. Spike S3. |
| Are AOD toy frames dimmed by the system? | Reported by Glyph Lab (4a Pro): the AOD path "additionally dims raw frames"; they compensate only for `setMatrixFrame`. Spike S5. |
| AOD toy cadence | `EVENT_AOD` about once a minute. Official. Whether a fast animation keeps running between ticks is unverified (spike S2). |
| Foreground-only? | Legacy Glyph-Developer-Kit: "Only foreground applications are allowed." The Matrix app channel works from a foreground *service* (Dotwave, DotForge). Spike S1 confirms on 4a Pro. |

### Nothing settings keys (community-observed, **unverified on 4a Pro**)

Read/written via `Settings.Global` by Nothing Modes (with Shizuku/ADB-granted `WRITE_SECURE_SETTINGS`)
and DotForge (read-only):
`led_effect_enable` (Glyph Interface master), `led_effect_charging_enable`,
`led_effect_volume_indicator_enable`, `led_notification_mode`, `led_effect_schedule_time_ebable`
(sic), `led_bed_time_custom_*`, `led_default_ringtone_sound_mode`, `glyph_toy_timeout`.
Glypher may read these to mirror the user's Glyph bedtime, and (experimental, opt-in) write them
for "takeover mode". See ARCHITECTURE.md §9.

## 5. Android APIs for contexts

| Context | API | Permission | Notes |
|---|---|---|---|
| Charging / level / full | `ACTION_BATTERY_CHANGED` (sticky) | none | No public "fast charging" flag; heuristic `BATTERY_PROPERTY_CURRENT_NOW` ≥ 2.5 A (Dotwave) |
| Calls | `TelephonyCallback.CallStateListener` | `READ_PHONE_STATE` | Missed = RINGING→IDLE without OFFHOOK |
| Caller name | Dialer's `CATEGORY_CALL` notification, `EXTRA_CALL_PERSON` | notification access | Avoids READ_CONTACTS/READ_CALL_LOG |
| Camera in use | `CameraManager.AvailabilityCallback` | none | Cannot tell which app |
| Torch | `CameraManager.TorchCallback` | none | |
| Media | `MediaSessionManager.getActiveSessions(listenerComponent)` | notification access | Title/artist/state |
| Audio visualiser | `android.media.audiofx.Visualizer(0)` | `RECORD_AUDIO` | Some players block it; FGS microphone rules apply. Fallback: a beat pulse driven by metadata |
| Notifications | `NotificationListenerService` | notification access | Package + key only; content never stored |
| Live progress | Ongoing notifications with `EXTRA_PROGRESS(_MAX)`; Android 16 promoted ongoing / ProgressStyle | notification access | Glyph Progress app parses these broadly |
| Volume | `android.media.VOLUME_CHANGED_ACTION` (undocumented) + settings observers | none | Dotwave's approach |
| DND | `ACTION_INTERRUPTION_FILTER_CHANGED` | none | |
| Headphones | `AudioDeviceCallback` | none | |
| Screen / lock / unlock | `SCREEN_ON/OFF`, `USER_PRESENT`, `KeyguardManager` | none | |
| Face down | Accelerometer (`SensorManager`) | none | Battery cost; batch or only when screen off |

## 6. Glyph ringtones ("compositions") on the 4a Pro

Fully documented by [SebiAi/custom-nothing-glyph-tools][sebiai] (`docs/9_Technical Details.md`), which
lists the 4a Pro. Details in [GLYPHTONE_FORMAT.md](GLYPHTONE_FORMAT.md). Summary:

- Ogg audio; light data in Vorbis-comment tags.
- `COMPOSER = "v1-FroggerPro Glyph Composer"` (built as `"v1-" + Build.DEVICE + " Glyph Composer"`).
- `CUSTOM2 = "169cols"`. COMPOSER and CUSTOM2 must match the device or import is refused.
- `AUTHOR` = Base64(zlib(CSV)): one row per 1/60 s, 169 comma-terminated values 0..4095, CRLF rows,
  final CRLF. Row-major 13 × 13; only the 137 visible indexes matter.
- The official Glyph Composer app does **not** support the 4a Pro, but the system plays
  compositions placed in `Ringtones/Compositions` (manual import path), so custom glyph ringtones
  work. Community tools (Glyphify, GLYPH Studio, Solid Pixel's composer) ship 4a Pro ringtones.

## 7. Survey of open-source projects

| Project | Device | Licence | What it does | What we take from it |
|---|---|---|---|---|
| [Dotwave (AK-120/GlyphControllers)][dotwave] | 4a Pro | MIT | AOD, volume, charging, notification, music animations; JSON animation format; priority order | Closest precedent. Derived-state controller, ref-counted SDK link, single render thread, dedupe, FGS + boot receiver, "hard limits" list, fast-charge heuristic |
| [DotForge (mahikshith/nothing_glyph)][dotforge] | Phone (3) | see repo NOTICE | Full studio, rules as sentences, alerts, spam filter, ringtone import/export, live progress, Tasker API | Arbiter re-send policy (every 3 s, on screen-on/unlock, 1.5 s after own notification), rule-as-sentence UX, specificity ordering, pure-Kotlin Ogg repager, fetch-SDK script + CI pattern, compileOnly AAR in driver module |
| [CustomGlyph][customglyph] | Phone (3), 4a Pro experimental | MIT | Image/GIF editor | SDK findings: register() boolean, emulator matrix length 0, bitmap lifetime bug (render before recycling), AAR hash, toys-manager activities |
| [Glyph Lab (AbdulKus/nothing_matrix_apps)][glyphlab] | 4a Pro | see repo | 7 effects, weather, AOD toy | 12-bit raw range + gamma; AOD toy path dims frames; targetSdk 36 without test key |
| [GlyphType][glyphtype] | 4a Pro | see repo | Scrolling text | 5x5 font; text toy |
| [Glyf1][glyf1] | Phone 3 / 4a Pro | see repo | F1 data toy + widget | App-less toy + widget pattern |
| [GlyphLIFE][glyphlife] | 4a Pro | see repo | Pet/game | Stub flavour without SDK for CI; `build(Context)` finding |
| [Glyph Progress][glyphprogress] | multiple | see repo | Live Updates → Glyph | Android 16/17 promoted-ongoing parsing |
| [Nothing Modes][nothingmodes] | all | GPL-3.0 | Automation (Shizuku) | Nothing settings keys, Glyph Interface toggling via WRITE_SECURE_SETTINGS |
| [Better Nothing Glyph Composer][bngc], [Glyph DAW][glyphdaw] | strip phones (+3) | see repos | Web ringtone composers | Composition encoding cross-check |
| [SebiAi custom-nothing-glyph-tools][sebiai] | all incl. 4a Pro | GPL-3.0 | Python composition tools | **Authoritative composition format** (facts only; no code copied) |

No code was copied from any project; Glypher reimplements from documented facts. If code is ever
adapted from a permissively licensed project, record it in `NOTICE`.

### Lessons learned (design inputs)

1. **One owner for the SDK singleton.** Ref-count it; never let two components `unInit()` (Dotwave, DotForge).
2. **Single render thread, conflate, dedupe.** Newest frame wins; skip identical frames (all three big apps).
3. **Derive state, don't script transitions.** "Volume interrupts charging, then charging resumes" falls out of priority evaluation (Dotwave). Glypher's rule engine is built on this.
4. **Firmware lights win silently. Re-assert.** (DotForge.)
5. **Emulator ≠ device.** The SDK fails on the emulator; ship a fake driver and a simulator.
6. **Bitmap lifetime.** Render to `int[]` before recycling the bitmap (CustomGlyph build-3 crash).
7. **No wake locks by default.** Screen-off animation costs battery; make it opt-in (Dotwave, CustomGlyph).
8. **Rules as sentences** test well with users (DotForge).
9. **Keep the AAR out of git** and fetch it in CI (DotForge, GlyphLIFE).

[gdk]: https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit
[sebiai]: https://github.com/SebiAi/custom-nothing-glyph-tools
[dotwave]: https://github.com/AK-120/GlyphControllers
[dotforge]: https://github.com/mahikshith/nothing_glyph
[customglyph]: https://github.com/thetejasagrawal/CustomGlyph-
[glyphlab]: https://github.com/AbdulKus/nothing_matrix_apps
[glyphtype]: https://github.com/deepudxd/GlyphType
[glyf1]: https://github.com/dfrost90/glyf1
[glyphlife]: https://github.com/yuki19990315-hub/GlyphLIFE
[glyphprogress]: https://github.com/gelolaus/nothing-glyph-progress
[nothingmodes]: https://github.com/Dvorinka/Nothing_Modes
[bngc]: https://github.com/Krishnagopal-Sinha/better-nothing-glyph-composer
[glyphdaw]: https://github.com/blankrdm/glyph-daw

Other references: [Glyph-Developer-Kit](https://github.com/Nothing-Developer-Programme/Glyph-Developer-Kit) (API key + debug notes),
[GlyphMatrix-Example-Project](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Example-Project),
[Glyphtones guide](https://glyphtones.firu.dev/guide), [Glyphify](https://glyphify.app/),
[Solid Pixel Glyph Matrix Composer](https://solid-pixel.itch.io/glyph-matrix-composer).
