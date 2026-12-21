# How it fits together

One idea explains the rest: **your app says what is happening, and Glypher decides what shows.** You never draw to the matrix,
wait for your turn or clean up after a phone call.

```text
your app                          Glypher                               the matrix
────────                          ───────                               ──────────
"resting", 90 s        ──▶   finds the glyph for "resting"
                             nothing more important going on?    ──▶    clock ⇝ rest ring
(a call comes in)            calls come first                    ──▶    rest ring ⇝ ringing
(the call ends)              still resting?                      ──▶    ringing ⇝ rest ring
                             the 90 s are over                   ──▶    rest ring ⇝ clock
```

## Moments and states

|  | Moment | State |
|---|---|---|
| **Is** | something that happens | something that goes on |
| **Examples** | set done, goal, order placed | resting, driving, on air |
| **Shows** | its glyph once, then it's over | its glyph over and over until you stop it |
| **You call** | `moment("set_done")` | `start("resting")` … `stop("resting")` |
| **Can have** | an intro | an intro and an outro |

If you're unsure, ask whether it makes sense to say "while". *While* resting: a state. *While* goal? A moment.

A moment plays over a state and hands back to it, so "set done" can flash up during "working out". You don't need to
stop one for the other.

## Values

A **value** is something your glyphs can show: a number, a text or a timer. A glyph with the text `{reps}` always shows the
last thing you said about `reps`:

```kotlin
glypher.update("reps", 12)
```

Values and events are separate. Update a value whenever it changes, whether or not its glyph is on.

## The pack

Your **pack**, `assets/app.glypher`, lists your events, values and glyphs. Because it's a file in your app, Glypher can show
people what you offer before your app has ever run.

## Who comes first

When several things want the matrix, the order decides:

1. Ringing, calls and alarms
2. **Your moments**
3. Notifications
4. **Your states**
5. Charging, music and other lasting things
6. The clock

Among your own events, the one listed first in the pack wins. That's only where they start out: people can reorder everything in Glypher's Flow, and your app can neither see nor
change it. So don't build something that relies on being seen: a glyph is a nice extra, never the only way to learn something.
