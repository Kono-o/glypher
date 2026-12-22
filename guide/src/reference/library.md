# The library

`implementation("dev.glypher:connect:1.1.0")` from `https://kono-o.github.io/glypher/maven`. Android 6.0 or later, written in
Java, no dependencies. Its source comes with it, so your IDE shows the documentation.

## Glypher

`Glypher.connect(context)` gives you the same instance every time. Event and value calls queue work in order. Use `access(listener)` on the UI thread. The synchronous `accessNow()` belongs on a worker thread.

| | |
|---|---|
| `moment(event)`, `moment(event, values)` | something happened |
| `start(state)`, `start(state, values)` | something is going on. Starting it again renews its time limit |
| `stop(state)` | it's over. Harmless when it wasn't on |
| `stopAll()` | everything is over |
| `update(value, to)`, `update(values)` | change values, `null` clears |
| `setGlyph(glyph)` | add or replace a [glyph made in code](../code.md) |
| `access(listener)` | where your app stands, on the main thread |
| `accessNow()` | the same, right away. Not on the main thread |
| `addAccessListener`, `removeAccessListener` | hear when that changes |
| `askAccess(activity)` | open the page that asks |
| `editGlyph(activity, event)` | open Studio on an event's glyph |
| `createGlyph(activity, event)` | open Studio on an empty matrix, for an event |
| `openSettings(activity)` | open your app's page in Glypher |
| `setProblemListener(listener)` | hear about refused calls, on a background thread |

`Access` is one of `ALLOWED`, `ASK`, `DENIED`, `NO_PACK` and `NOT_INSTALLED`.

## Timer

`seconds(n)`, `between(startMs, endMs)`, `since(startMs)`, `paused(leftMs, totalMs)`. See [Values and timers](../values.md#timers).

## Glyph

| | |
|---|---|
| `Glyph.create(id)` | lower-case letters, digits and `_` |
| `name(text)` | what people see |
| `length(ms)` | one round |
| `add(layer)` | on top of the ones before |
| `toJson()` | the glyph as it goes into a pack |

## Layer

| Start with | |
|---|---|
| `drawing(rows…)`, `animation(frameMs, pictures…)`, `path(totalMs, points)` | pictures |
| `script(lengthMs, fps, painter)` | [calculated pictures](../code.md#scripts) |
| `text(template)`, `number(template)` | text |
| `ring(value)`, `fill(value)`, `bar(value)`, `dots(value)`, `dial(value)` | gauges |
| `particles(kind)`, `widget(kind, name, value)` | [everything else](parts.md) |

| Then add | |
|---|---|
| `from(ms)`, `between(startMs, endMs)`, `once()`, `reverse()` | when, and which way (`reverse` since 1.1.0) |
| `key(atMs, dx, dy, opacity)`, `key(…, ease)` | [keyframes](../code.md#keyframes) |
| `enter(transition, ms)`, `exit(transition, ms)`, `effect(effect, amount, periodMs)` | how it moves |
| `font(name)`, `y(row)`, `scroll(ledsPerSecond)` | text |
| `set(setting, value)`, `range(empty, full)` | widgets and particles |
| `move(dx, dy)`, `opacity(0…1)`, `blend(blend)`, `name(text)` | anything |

## Picture

What a script draws on. x and y from 0 to 12, light from 0 to 1; where things overlap, the brighter one wins.

`dot(x, y, light)`, `spark(x, y, light)`, `line(x1, y1, x2, y2, light)`, `circle(x, y, radius, light)`,
`disc(x, y, radius, light)`, `box(x, y, width, height, light)`, `stamp(x, y, rows…)`

## From Java

```java
Glypher glypher = Glypher.connect(this);
glypher.start("resting", java.util.Collections.singletonMap("rest", Timer.seconds(90)));
```
