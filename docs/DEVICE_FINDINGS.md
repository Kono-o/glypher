# Device findings (milestone M1)

Results of [DEVICE_SPIKES.md](DEVICE_SPIKES.md) on real hardware. Newest first.

## 2026-12-15: first install

Device: Nothing Phone (4a) Pro, model `A069P`, `ro.product.device=FroggerPro`
(matches the glyphtone COMPOSER string `v1-FroggerPro Glyph Composer`), product `FroggerProIND`,
**Android 17**, Nothing OS build `C5.0-261021-1625` (2026-10-21, newer than the 20250801 /
20250829 requirements).

| Item | Result |
|---|---|
| SDK link | `Common.is25111p()` true; `register(DEVICE_25111p)` accepted; app shows MATRIX CONNECTED |
| Engine FGS (`specialUse`) | Started and stayed foreground; removed 2026-12-15 (engine now runs only while the AOD toy is bound) |
| Bug found | `Templates` regex with a bare `}` compiles on the desktop JVM but throws `PatternSyntaxException` on Android ICU. Fixed by escaping all braces. Lesson: JVM unit tests do not catch Android regex dialect differences. |
| Resilience | A failing render crashed the whole engine. Director ticks are now caught and retried after 5 s. |
| Charging context | USB charging at 49% → Charging ring rule took over, ring and "49" rendered |

Still to confirm by eye on the back of the phone: that the physical matrix matches the in-app mirror.

## Always-on Glyph Toy picker (2026-12-15)

- `com.nothing.thirdparty/.matrix.toys.manager.ToysManagerActivity` (the SDK README's "Manage Glyph Toys" jump) starts with result 0 and then finishes at once on this build. Nothing appears.
- The real picker is `com.nothing.thirdparty/.matrix.toys.manager.AodToySelectActivity`. It is exported, and Glypher is listed in it. `MatrixDrivers.openToysManager` tries it first.
- The Glyph app (`com.nothing.glyph/.MainActivity`) has an "Always-on Glyph Toy" card on its home screen. `com.nothing.settings.glyphs.ACTION_FLIP_TO_GLYPH` needs `com.nothing.glyph.permission.OPEN_ROUTE`, so apps cannot use it.
- No setting or API reports which toy is selected. The UI shows "ACTIVE" only while the system has `GlypherToyService` bound.

## App updates and the AOD toy (2026-12-22)

Updating Glypher kills it (`killDueToPackageUpdate`, 02:29:01) while its last frame stays on the LEDs. Nothing OS
(`com.nothing.thirdparty`) did not bind the toy again until the phone was locked and unlocked (02:34:43). See `ToyStandIn`.

## Which toy is the Always-on Glyph Toy (2026-12-22)

The system only binds a toy service while the always-on display is up, so "bound" can't say whether
Glypher is picked while the screen is on. `com.nothing.thirdparty` exposes its toy list at
`content://com.nothing.glyphtoyprovider` (columns include `package_name`, `service_name`, `is_aod`,
`is_aod_active`); the row with `is_aod_active=1` is the chosen AOD toy. Glypher reads only its own row and
watches the URI for changes, so picking or unpicking shows at once (`glyph/ToySelection.kt`). If the
query fails it falls back to the last bind.
