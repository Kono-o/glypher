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
| Engine FGS (`specialUse`) | Starts and stays foreground |
| Bug found | `Templates` regex with a bare `}` compiles on the desktop JVM but throws `PatternSyntaxException` on Android ICU. Fixed by escaping all braces. Lesson: JVM unit tests do not catch Android regex dialect differences. |
| Resilience | A failing render crashed the whole engine. Director ticks are now caught and retried after 5 s. |
| Charging context | USB charging at 49% → Charging ring rule took over, ring and "49" rendered |

Still to confirm by eye on the back of the phone: that the physical matrix matches the in-app mirror.
