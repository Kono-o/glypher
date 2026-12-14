# Glyph ringtone ("glyphtone") format: Phone (4a) Pro

Implemented in `core/glyphtone` (`GlyphtoneCodec`, `Ogg`). Source of truth for the format:
[SebiAi/custom-nothing-glyph-tools, docs/9_Technical Details.md](https://github.com/SebiAi/custom-nothing-glyph-tools/blob/main/docs/9_Technical%20Details.md)
(facts only; no code used).

## Container

- Ogg audio file (`.ogg`). Glypher writes **Ogg Opus** (Android: `MediaCodec` Opus encoder +
  `MediaMuxer` `MUXER_OUTPUT_OGG`, API 29+), then replaces the comment header (`OpusTags`) with
  `Ogg.replaceOpusTags`, because MediaMuxer cannot write custom tags.
- Audio length decides the composition length. Light data longer than the audio is not played.
- The stock Composer caps at 10 s; custom files may be longer.

## Tags

| Tag | Value for 4a Pro | Notes |
|---|---|---|
| `TITLE` | free text | Shown in the normal ringtone picker. The Composer shows the filename instead. |
| `ALBUM` | free text | Sound pack name; Glypher writes `Glypher`. |
| `AUTHOR` | Base64(zlib(CSV)) | The light track, see below. |
| `COMPOSER` | `v1-FroggerPro Glyph Composer` | `"v1-" + Build.DEVICE + " Glyph Composer"`. Must match the device. |
| `CUSTOM1` | `eNoDAAAAAAE=` | Composer timeline dots (zlib+Base64 of `ms-id,` pairs). Empty is valid. |
| `CUSTOM2` | `169cols` | Must correlate with COMPOSER or import is refused. |

## AUTHOR CSV

- zlib with best compression (header `78 DA`), no preset dictionary, then standard Base64.
- One row per **1/60 s** (16.666 ms).
- Each row: **169** values, each followed by a comma (`v,v,...,v,`), row-major 13 × 13 (index
  `y * 13 + x`, origin top-left).
- Values **0..4095**. Glypher maps its 0..255 values with `round(v * 4095 / 255)`.
- Rows end with `\r\n`; the data ends with a final `\r\n`.
- Only these indexes have LEDs (137): 4-8, 15-23, 27-37, 40-50, 52-116, 118-128, 131-141,
  145-153, 160-164. Others should be 0.

## Installing on the phone

1. Write the file with `MediaStore.Audio` to `RELATIVE_PATH = "Ringtones/Compositions/"`, with
   `IS_RINGTONE = 1` (and `IS_NOTIFICATION`/`IS_ALARM` as chosen).
2. The official Glyph Composer app does not support the 4a Pro, so its "Import" path is not
   available; files in `Ringtones/Compositions` are picked up by the system (manual import path).
3. Set it as the ringtone: system picker (`RingtoneManager.ACTION_RINGTONE_PICKER`), or
   `RingtoneManager.setActualDefaultRingtoneUri` with `WRITE_SETTINGS`. Per-contact: `ContactsContract.Contacts.CUSTOM_RINGTONE` (needs `WRITE_CONTACTS`).
4. A plain audio player or "My sounds" picker plays the audio but **may not register the light
   track** (Glyph DAW note). Spike S6 confirms the right path on 4a Pro.

## Import

`Ogg.readTags` reads Opus or Vorbis comment headers. `GlyphtoneCodec.decodeAuthor` returns rows;
`columnsOf(rows) == 169` means a 4a Pro composition, which `rowToFrame` turns into Glypher frames
(60 fps). Files for other devices are rejected with a clear message (or, later, remapped).
