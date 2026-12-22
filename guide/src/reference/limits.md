# Replies and limits

## Replies

What `setProblemListener` and the log tell you.

| Code | Means | Do |
|---|---|---|
| `ok` | it worked | |
| `not_installed` | there's no Glypher here, or an old one | nothing, or suggest it |
| `ask` | the user hasn't decided | offer `askAccess` |
| `denied` | the user switched your app off | respect it |
| `no_pack` | `assets/app.glypher` is missing or has mistakes | look for `GlypherConnect` in the log |
| `unknown_event` | the pack has no such event | check the spelling, and that the new pack is in the app |
| `wrong_kind` | `moment` on a state, or `start` on a moment | Compare the call with the event kind in the installed pack |
| `unknown_value` | the pack has no such value | nothing of that call was used |
| `bad_value` | not a number, or not a timer | nothing of that call was used |
| `bad_glyph` | a glyph made in code can't be used | the log says why |
| `slow_down` | too many calls | see below |

New codes may be added, so treat one you don't know as "it didn't work".

## Limits

| | |
|---|---|
| Calls | 10 per second, with bursts of up to 30. The library batches rapid value updates |
| Events, values | 32 each |
| Glyphs | 64 in a pack, 16 made in code |
| One glyph | 24 layers and 300 frames; 200 kB when made in code |
| Pack | 2 MB of text |
| Text value | 120 characters |
| State | 4 hours, or up to 24 if your pack says so |

`stop` is never refused for being too fast.

## What Glypher keeps

States and values stay on the phone, survive Glypher being restarted, and are cleared when the phone restarts or your app is
switched off. Nothing is sent anywhere.
