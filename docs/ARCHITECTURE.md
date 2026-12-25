# Glypher architecture

Companion to [SPEC.md](SPEC.md). Read [RESEARCH.md](RESEARCH.md) for the platform facts this design
depends on.

## 1. Principles

1. **Pure core, thin Android shell.** Geometry, model, rules, rendering and the ringtone codec are
   plain Kotlin/JVM modules with unit tests. Android modules adapt them to the system.
2. **One renderer everywhere.** The studio preview, the simulator, the home mirror, the AOD toy
   and the matrix all use `Compositor`, so what you see is what the matrix shows.
3. **Derived state, not scripted transitions.** Each evaluation recomputes what should show from
   (rules, contexts, events, time). "Charging resumes after the call" needs no code.
4. **Event-driven, sleep when static.** Context sources push; the director wakes only on change or
   when the renderer says the picture changes next.
5. **One owner per scarce resource.** One SDK link (ref-counted), one engine thread, one director.
6. **The SDK is quarantined.** Only `:glyph` imports `com.nothing.*`.

## 2. Modules

```
              ┌──────────────────────────── :app (Compose UI, Application) ───────────────────────────┐
              │  Home · Toys · Studio · Settings · Simulator · Diagnostics                          │
              └──────────────┬───────────────────────────────────────────────┬────────────────────────┘
                             │                                               │
                    ┌────────▼─────────┐                                     │
                    │     :engine      │  GlypherRuntime (manual DI) · Director · ContextHub
                    │                  │  ContextSources · GlypherToyService (runs the engine)  
                    │                  │  GlypherNotificationListener                 
                    └──┬──────┬─────┬──┘
                       │      │     │
            ┌──────────▼┐ ┌───▼───┐ ┌▼──────────────┐
            │   :data   │ │:glyph │ │ :core:rules   │
            │ Room +    │ │ SDK   │ │ RuleEngine    │
            │ DataStore │ │driver │ └──────┬────────┘
            └─────┬─────┘ └───┬───┘        │
                  │           │     ┌──────▼────────┐   ┌────────────────┐
                  │           │     │ :core:render  │   │ :core:glyphtone│
                  │           │     │ Compositor,   │   │ AUTHOR codec,  │
                  │           │     │ presets       │   │ Ogg rewriter   │
                  │           │     └──┬─────────┬──┘   └───────┬────────┘
                  │           │        │         │              │
             ┌────▼───────────┴────────▼┐   ┌────▼──────────────▼──┐
             │       :core:model        │   │     :core:matrix     │
             │ Scene/Layer/Rule/Profile │   │ 13×13 mask, Frame,   │
             │ .glyph JSON              │   │ drawing, pixel font  │
             └──────────────────────────┘   └──────────────────────┘
```

| Module | Kind | Depends on | Responsibility |
|---|---|---|---|
| `:core:matrix` | JVM | – | `MatrixSpec` (13 × 13, 137-LED mask, ring order), `Frame` (immutable 169 bytes), `MutableFrame` (drawing), `PixelFont` |
| `:core:model` | JVM | kotlinx.serialization | Scene/Layer/LayerSource, Rule/Trigger/Condition/Profile, `.glyph` file + `GlyphJson` |
| `:core:render` | JVM | model, matrix | `Compositor`, layer renderers, `Templates` (variables), `BuiltInPresets` |
| `:core:rules` | JVM | model | `RuleEngine` (pure), `ContextSnapshot`, `ContextEvent`, `Decision`, trace |
| `:core:toys` | JVM | matrix | Toys, games and tools: `Toy` (step → draw → buzz), `ToyInput`, `ToyBox` (catalogue), `Smoother` and `Sticky` against jitter |
| `:core:glyphtone` | JVM | matrix | `GlyphtoneCodec` (AUTHOR/tags), `Ogg` (CRC, pages, OpusTags rewrite, tag reading) |
| `:data` | Android lib | model, render | Room DB (scenes, profiles as JSON), `LibraryRepository`, `SettingsRepository` (DataStore) |
| `:glyph` | Android lib | matrix, SDK (compileOnly) | `MatrixDriver` + `NothingMatrixDriver` + `FakeMatrixDriver`, `ToyEvents`, toys-manager link |
| `:engine` | Android lib | render, rules, data, glyph | Runtime graph, director loop, context sources, services, receivers |
| `:app` | Android app | engine | Compose UI; packages the SDK AAR |
| `:connect` | Android lib (Java, minSdk 23) | nothing | What other apps add to talk to Glypher. Shares no code with the app; tests check it against `:core` |
| `:sample:workout` | Android app | connect | "Reps", the example the guide walks through |

Build logic lives in `build-logic/convention` (`glypher.jvm.library`, `glypher.android.library`,
`glypher.android.application`, `glypher.android.compose`). Versions: `gradle/libs.versions.toml`.
Toolchain: Gradle 9.9, AGP 9.5 (built-in Kotlin), Kotlin 2.5, KSP 2.3, compileSdk 37.2 (required by
AndroidX core 1.19 / Compose 1.13), targetSdk 36 (the 4a Pro's Android 16), minSdk 34, Java 17
bytecode. `gradle.properties` is tuned for 8 GB machines (3 GB heap, in-process Kotlin compiler).

**DI decision:** a hand-written `GlypherRuntime` container instead of Hilt. Glypher is one process
whose system-bound services (AOD toy, notification listener) and the UI must share one driver,
hub and director; there are ~10 singletons. Revisit if the graph grows (ADR-worthy).

### Compose navigation

GlypherRoot owns a saveable route stack. The four tabs share Home as their Back destination.
Each route has its own saveable state for list position, search and filters. Editors open on
separate routes so tab changes cannot bypass the unsaved changes dialog. Page keeps the header
visible and moves pinned previews into the list on short displays. Library and event lists
compose visible rows lazily. The simulator and Home observe the same director and overrides.

## 3. Runtime components

| Component | Android type | Lifetime | Job |
|---|---|---|---|
| `GlypherRuntime` | process singleton | process | Builds and owns everything below |
| `GlypherToyService` | bound service (`com.nothing.glyph.TOY`, `aod_support=1`) | while selected as AOD toy and system binds it | Holds the engine (context sources + director) and is the only thing that lets frames reach the matrix. On `EVENT_AOD`: poke director, mirror current frame on toy channel |
| `ToyStandIn` | part of the runtime | from an update until the toy is bound again | An update kills the process without unbinding the toy, which leaves the last frame lit until the next unlock. If the toy was bound, `UpdatedReceiver` lets the director draw meanwhile. Ends 20 s after an unlock without a bind, or after an hour, so it can't cover another toy for long |
| `GlypherNotificationListener` | `NotificationListenerService` | while notification access granted | Notification events, dismissals, caller name, calls in apps, live progress, media sessions |
| `MainActivity` | activity | while on screen | Also holds the engine, for the live preview only. No output unless the toy is bound |
| `Director` | coroutine on a single-thread dispatcher | while engine runs | Evaluate → render → submit → schedule |
| `ToyHost` | coroutine, 30 fps | while a toy is open | Registers only the sensors the toy asks for, filters them, steps the toy, plays its vibrations. Its frame replaces the director's. `RuleGame` (`:core:rules`) opens and closes it for rules with a `toyId` |
| `Updater` | process singleton in `:app` | process | GitHub release check, download, checksum, `PackageInstaller` session (Android enforces the signing key) |
| `NothingMatrixDriver` | `HandlerThread` | ref-counted | All SDK calls, conflation, dedupe, reconnect |

**Decision (2026-12-15): no foreground service.** Glypher runs only while it is the selected
Always-on Glyph Toy (plus while its UI is open, preview only). An earlier always-on `EngineService`
drew on the app channel, which outranks every AOD toy, so it covered whatever toy the user had
picked and needed a permanent notification. Engine lifetime is ref-counted by holders
(`GlypherRuntime.hold/release`: `"toy"`, `"ui"`); output is gated on the toy being bound.

## 4. Data flow

```
 Context sources ──setActive/setValues──▶ ContextHub.snapshot (StateFlow) ──┐
 (battery, screen, camera,                ContextHub.events   (SharedFlow) ─┤ poke
  calls, DND, listener…)                  ContextHub.dismissals (SharedFlow)┤
                                                                            ▼
 Settings / Profiles / Scenes (Flows) ─────────────────────────────▶ Director.tick(now)
                                                                            │
     RuleEngine.evaluate(profile, snapshot, newEvents, dismissed, state, now)
                                                                            │ Decision(base, overlays)
     Compositor.renderStack([(scene, now - since)…], RenderContext(values, wallClock))
                                                                            │ Frame (169 × 0..255)
     MatrixDriver.submit(APP, frame, brightness) ──▶ Brightness.apply ──▶ dedupe ──▶ SDK
                                                                            │
     next wake = min(renderer nextChangeAt, activation expiry, minDisplay end, re-assert),
                 floored by 1000/maxFps ──▶ sleep until then or until poked
```

The simulator writes overrides into `ContextHub` (`simulate(key, on)`) and fires events
(`emitNow`), so the same path is exercised in tests, on emulators and on the device.

## 5. Rule engine semantics (`core/rules/RuleEngine.kt`)

Input: active profile (ordered rules), `ContextSnapshot`, new events since last tick, dismissed
keys, previous `EngineState`, monotonic `now`. Output: `Decision`, new `EngineState`, per-rule trace.

1. Expire activations whose `expiresAt ≤ now`; remove those whose `dismissKey` was dismissed.
2. For each enabled rule, in priority order:
   - **`WhileContext(k)` / `Always`**: active iff the context is active and conditions hold; or
     still within `minDisplayMs` of when it started showing (anti-flicker hold).
   - **`OnEvent(e)`**: each matching event (conditions evaluated against the snapshot *and* the
     event, e.g. `FromApp`) starts or restarts an activation unless the rule is cooling down
     (`now < lastEndedAt + cooldownMs` and not currently active). Expiry by `DurationPolicy`:
     `ForMillis(n)` → n; `Loops(k)` → k × scene cycle; `WhileActive` → 5 s default;
     `UntilDismissed` → no expiry, ended by dismissal.
   The engine runs `Profile.expanded()`: each `WhoRule` (People & apps) becomes a message rule
   (`OnEvent(NOTIFICATION)`, `FromWho`, exclusive; a TAKEOVER whose intro is the notification
   animation and whose main glyph is the picture, `Loops(2)` or `UntilDismissed`) placed before the
   first general notification rule, and a call rule (`WhileContext(CALL_RINGING)`) before the first
   ringing rule, each copying that rule's conditions and timing. `WhoMatcher` does the matching.
3. **Base** = highest-priority active `TAKEOVER`; else the profile's idle scene; else off.
4. **Overlays** = active `OVERLAY` rules with higher priority than the base, at most 2, drawn
   bottom-to-top with the highest priority on top.
   Rules with `exclusive` (those made from People & apps) claim the events they start: rules below
   don't see them. `UntilDismissed` activations remember every notification that restarted them
   (`alsoWaiting`) and end once all are gone. An activation keeps its event without `title`/`text`.
   A shown rule's glyph is, in order: the matching `LookVariant` (PERSON before APP), the current
   turn of its `Shuffle`, its `sceneId`. `LookPicker` deals from a shuffled deck, computed
   from the rule id and the turn number (local time, or `EngineState.starts`), so a round never repeats a glyph and a new round never opens
   with the last one. An event activation keeps the glyph it started with.
5. `since` for each display is preserved across evaluations (animation continuity); `lastEndedAt`
   is set when a rule stops showing (cooldown reference).
6. Trace statuses: SHOWING, ACTIVE_HIDDEN (with the rule hiding it), INACTIVE, CONDITIONS_FALSE,
   COOLDOWN, DISABLED.

Properties: pure, deterministic, O(rules + events), fully unit-tested (`RuleEngineTest`).

## 6. Rendering (`core/render`)

- A scene is composited into an `IntArray(169)`; each layer renders into a scratch `MutableFrame`,
  then blends (opacity, blend mode) through an inverse transform (offset, 90° rotation, flips).
  The LED mask is applied when the final `Frame` is built.
- A layer's source is drawn at `t × speed`, then goes through its `effects` in order
  (`Effects.kt`), then its `enter`/`exit` transition near the ends of its window. `LayerParts`
  splits widgets into parts, rasterizes a layer into frames and retimes a scene; every built-in
  passes through `LayerParts.expand`, so presets are stacks of layers.
- `{time:H…}` and the clock widgets follow `RenderContext.hour24` unless the layer fixes it.
- Blend modes: MAX (default, "light adds as brightest"), NORMAL, ADD, SUBTRACT, MULTIPLY, MASK.
- Time `t` = ms since the display started; frames layers loop/once/ping-pong by per-frame durations.
- `nextChangeAt(scene, t, ctx)` returns the next time the output can change (frame boundary,
  marquee step, clock second, generator tick), or null for static content.
- Variables: `Templates.resolve` handles `{name}`, `{name:fallback}`, `{time:pattern}`, `{{`/`}}`.
- **Brightness and gamma are not applied in the compositor**; the driver applies global brightness
  (`Brightness.apply`) so previews and hardware match.
- Overlays: `renderStack` composites base + overlays with MAX blending.
- Hostile input never throws or hangs: generator params are clamped (`sanitize`), bad frame data
  decodes blank (`Frame.fromBase64OrBlank`); `RobustnessTest` fuzzes thousands of random scenes.

- **App icons** (`IconRaster`, pure JVM): `fromAlpha` / `fromLayers` / `fromFlat` separate a logo from
  its background into a coverage map; `frame` centres its bounding box, scales it to fit the grid and
  the round edge, tries a few slightly smaller sizes and keeps the one with the fewest half-covered
  LEDs, then quantises to off / half / full with dimmer interiors. `:engine`'s `AppIcons` renders the
  drawables, caches frames per `lastUpdateTime` in `filesDir/app-icons.txt` (bump `VERSION` when the
  rastering changes), watches package broadcasts and publishes `icon.*` scenes, which
  `LibraryRepository.scenes` merges in without storing them. `icon.app` is resolved by `Director` from
  `Display.app` (`IconIds.resolve`). `ImageRaster` does the same job for photos and GIF frames.
- **Quiet hours** (`core/rules/QuietHours`) scale the output brightness in `Director`, which also
  wakes at the next boundary.

### 6a. Presentation state machine (`core/render/Presenter.kt`)

The rule engine stays derived-state (it says *what* should show); the presenter, called by the
`Director` each tick, decides *how it gets there*:

- Stages: `ENTER` (the rule's intro, played once) → `MAIN` (the glyph, looping) → `EXIT` (outro,
  played once after the rule's context ended) → whatever is next. An "off" stage renders dark.
- Every hand-over (different rule, different glyph for the same rule, end of an outro, from/to
  dark) runs a `Transition` (`Transitions.mix`, a pure function of two frames and progress). The
  effect is, in order: `Profile.routes[destination][source]` (set in Flow, one direction
  only), the outgoing rule's `exitTransition` if that event is over, the incoming rule's transition, the setting (default Fade, 450 ms). An intro hands over to its main glyph with a fade unless `introHandover` says otherwise. `AUTO` means
  "next in line". `Status.fromKey` names the source while a hand-over runs.
- An outro plays only if the outgoing rule is no longer active *and* the next target is lower
  priority; an incoming call never waits. A more important target interrupts an outro; the
  context returning during an outro resumes the loop.
- Intros play once per activation: regaining the screen after an interruption resumes the loop.
- During a hand-over both looks run on `HandoverClock`: the old one plays up to its last picture and
  never starts over (a loop without a visible seam keeps turning), the new one always sets off from
  its first picture, slowly at first and at full speed when the hand-over is done. Intros and outros
  start handing over half a transition before their end.
- A hand-over starting mid-transition starts from the still-running mix (no jumps, no freeze).
- Scenes that throw while rendering show blank and are logged once a minute, never crashing the loop.
- One-shot (`Loops`) activations are extended by the intro's length.

## 7. Hardware output (`:glyph`)

- `MatrixDriver` interface; `MatrixDrivers.create()` returns `NothingMatrixDriver` only when the SDK
  class exists **and** `Common.is25111p()`; otherwise `FakeMatrixDriver` (preview-only).
- `NothingMatrixDriver`:
  - ref-counted `acquire()/release()`; first acquire connects (`init` → `register(DEVICE_25111p)`,
    boolean checked); last release `unInit()`s.
  - generation ids on callbacks; reconnect with exponential backoff (0.5 s … 8 s, 5 tries).
  - `submit(channel, frame, brightness)`: conflated per channel on the driver thread; identical
    frames skipped; `invalidate()` clears the dedupe cache (used for re-assert).
  - frame path: 13 × 13 ARGB bitmap → `GlyphMatrixObject` (scale 100, orientation 0, brightness
    255) → `GlyphMatrixFrame.Builder().addTop(obj).build(context).render()` → `setAppMatrixFrame` /
    `setMatrixFrame`. Bitmap reused; render completes before any reuse (CustomGlyph lesson).
  - Raw 12-bit path (`Brightness.toRaw12Bit`) exists for the spike only.
- `mirror: StateFlow<Frame>` feeds the in-app LED mirror and future widget.

## 8. Coexistence and re-assert policy

Firmware lights above the app channel can cover Glypher without notice. The director:
- re-sends the current frame every `reassertMs` (default 3 s) while showing (invalidate + submit),
- pokes on screen-on / unlock (via context changes),
- (M2) re-sends ~1.5 s after a notification event, after Nothing's own notification glyph ends.

`NothingLight` (`:app`) reads, and never writes, the state of Nothing's own lights: `soundOnly` in the default ringtone and
notification addresses, `flip_to_glyph_charging_meter_enabled` and `glyph_progress_main_switch` (System), `led_effect_music_enalbe`
(Global). Undocumented, so anything unexpected counts as unknown. The Glyph app's inner pages need a permission only Nothing's
apps get (`com.nothing.glyph.permission.OPEN_ROUTE`), so we open its first page.

**Live progress** takes any ongoing notification with a bar (including Android's Live Updates). Without a bar, Live Updates and
known delivery and ride apps count through `Arrival` (`:core:rules`), which reads only the minutes.

## 9. Takeover mode (experimental, P2)

`SystemGlyphSettings` (planned, `:engine`): reads community-observed `Settings.Global` keys
(`led_effect_enable`, `led_effect_charging_enable`, …; RESEARCH.md §4) to show the user's current
setup and follow their Glyph bedtime. If the user grants `WRITE_SECURE_SETTINGS` via ADB, a
`TakeoverController` may switch a system glyph feature off while the corresponding Glypher rule
is active and restore it afterwards (journaled so a crash still restores). Off by default; behind
an "experimental" toggle; gated on spike S7.

## 10. Persistence

- **Room** `glypher.db` (schema exported to `data/schemas/`):
  - `scenes(id PK, name, category, json, thumbnail BLOB(169), built_in, updated_at)`
  - `profiles(id PK, name, json, position, built_in, updated_at)`
  The JSON columns hold the canonical `.glyph` model (`GlyphJson`), so storage and export never
  drift. Decoding is lenient (unknown keys ignored); corrupt rows are skipped.
- **DataStore** `settings`: master switch, brightness, max fps, active profile, preview-only,
  re-assert interval, onboarding state, clock format, quiet hours, and whose turn it is among shuffled glyphs.
- Built-ins (`builtin.*` ids) are seeded with `INSERT OR IGNORE` and are read-only; edits go to a
  duplicate.
- **`GlyphVault`** mirrors the user's glyphs and projects to files, 1.5 s after a change. The database stays the truth. Files are
  deleted only when the user deletes a glyph, never because one is missing from the database, and only files the vault wrote
  itself. Without a chosen folder it writes to Documents/Glypher by path, which needs no permission; files of an earlier install
  are readable only through a folder the user picks (`ACTION_OPEN_DOCUMENT_TREE`).
- Migrations: Room auto-migrations for columns; model evolution through optional JSON fields and
  `GlyphFile.version`.

## 11. `.glyph` format

```json
{
  "format": "glypher",
  "version": 1,
  "device": "25111p",
  "meta": { "title": "Cat pack", "author": "me" },
  "scenes": [
    {
      "id": "cat",
      "name": "Cat",
      "category": "AMBIENT",
      "layers": [
        { "id": "l1", "name": "Frames",
          "source": { "type": "frames", "loop": "PING_PONG",
                      "frames": [ { "pixels": "<base64 of 169 bytes>", "durationMs": 120 } ] } },
        { "id": "l2", "name": "Clock", "blend": "ADD",
          "source": { "type": "text", "template": "{time:HH:mm}", "mode": "MARQUEE", "speed": 10 } }
      ]
    }
  ],
  "profiles": [ { "id": "night", "name": "Night", "idleSceneId": "cat", "rules": [ … ] } ]
}
```
Polymorphic types use the `"type"` discriminator (`frames`, `text`, `widget`, `generator`,
`script`; triggers `while`/`on`/`while_app`/`on_app`/`always`; conditions `all`/`any`/`not`/`time`/`days`/`battery`/
`context`/`app`/`attr`). Readers reject other `format`s, newer `version`s and other `device`s.
MIME `application/vnd.glypher+json`, extension `.glyph`.

## 11a. Glypher Connect

```
 other app                              Glypher
 assets/app.glypher ──read by──────────▶ AppLink ─▶ PackRepository (filesDir/packs/<owner>.json)
 :connect ──ContentResolver.call──▶ ConnectProvider ─▶ AppDesk ─▶ ContextHub.setApps ─▶ RuleEngine
 Tasker, adb ──broadcast──▶ AutomationReceiver ─┘ (projects only, off by default)
```

- **Identity** is `ContentProvider.getCallingPackage()`, which Android checks. Nothing in a call can name another app.
- **`AppPack`** (`:core:model`) is the parsed pack. `scenes(owner)` and `rules(owner)` turn it into ordinary scenes and rules
  with stable ids (`app.<owner>.<glyph>`, `app.rule.<owner>.<event>`), so Flow, Studio, the simulator and the renderer need
  no special case. Triggers `while_app` and `on_app` name an owner and an event. Projects use owners without a dot, which no
  package can have.
- **Updates**: `Profile.withApp(owner, old, new)` compares each rule with what the *old* pack gave. Only fields the user
  hasn't touched take the new value, and a new event order is followed unless the user moved that app's events. App scenes are read-only like `builtin.*`; edits go to a duplicate.
- **`AppDesk`** (`:core:rules`, pure) holds what apps have said: states with their deadline, values, timers. It checks access,
  event kinds and value types, limits the rate (10/s, bursts of 30; `stop` is always let through), and answers with an
  `AppReply`. Saved across restarts of the process, dropped after a reboot.
- **Timers** are stored as wall-clock points. Templates read them as `{rest.seconds}`, `.minutes`, `.percent`, `.left`, so a
  countdown wakes the renderer once per change and costs the other app nothing.
- **Asking** goes through `PendingIntent`s that Glypher makes and the app launches, so `AskActivity` (a sheet over that app) and `ConnectActivity` aren't exported and
  know which app sent it.
- **The library** queues calls on one thread, gathers `update`s, swallows everything when Glypher is missing, and repeats the
  active states and values when access is granted (Glypher sends `dev.glypher.connect.PLUG` to that app).
- **Compatibility is a promise** (guide, *Versions and promises*): pack v1, protocol 1, names and reply codes are only added to.
- **Published** as `dev.glypher:connect` in a static Maven repository, `guide/maven/`, deployed with the guide by
  `.github/workflows/guide.yml`. A published version is never changed.

## 12. Glyphtone pipeline (M5)

```
scene/timeline ──Compositor @60 Hz──▶ frames ──GlyphtoneCodec.encodeFrames──▶ AUTHOR
audio ──MediaExtractor/MediaCodec decode──▶ PCM ──MediaCodec Opus encode──▶ MediaMuxer(OGG)
      ──Ogg.replaceOpusTags(tags(TITLE, ALBUM, AUTHOR, COMPOSER, CUSTOM1, CUSTOM2))──▶ .ogg
      ──MediaStore (Ringtones/Compositions, IS_RINGTONE)──▶ RingtoneManager / per-contact
```

## 13. Threading

| Thread | Owner | Work |
|---|---|---|
| main | Android | UI, binder callbacks, receivers (forward to hub; no heavy work) |
| engine (`Dispatchers.Default.limitedParallelism(1)`) | Director | evaluate, render, schedule |
| `glyph-driver` HandlerThread | NothingMatrixDriver | all SDK calls |
| IO dispatchers | Room/DataStore | persistence |

`ContextHub` uses `StateFlow`/`SharedFlow` and is safe to call from any thread.

## 14. Power

- No polling. Receivers/callbacks only; the minute tick comes from `ACTION_TIME_TICK`.
- Static scenes: zero wakes between context changes (renderer returns null).
- Animations: wake at the next frame boundary, never faster than `maxFps`.
- `MotionSource` reads the accelerometer only while an enabled rule needs it. It is a non-wake-up
  sensor and there is no wake lock, so shakes and flips are missed while the phone sleeps.
- No wake locks by default. With the screen off the CPU may suspend and animations pause; the AOD
  toy tick (≈1/min) refreshes the picture. "Animate with screen off" (P1) is opt-in with a warning.

## 15. Privacy and security

- `INTERNET` is used by `Updater` alone: one request to the GitHub releases API a day (or on demand) and the
  user-initiated APK download. On resume, a successful automatic check marks a newer release
  as pending in `UpdateState.Available`. Home presents the changelog and consumes that prompt
  on dismissal or acceptance. Manual checks do not queue a prompt. No identifiers are sent. An APK signed with another key is refused.
- The microphone is open only while the sound meter is on screen; samples become one loudness number.
- Notification listener stores package + key for events; caller name, media title/artist and
  progress live only in memory while relevant. A notification's sender, chat and title are
  matched against "people" glyphs in memory and dropped; its text is read only while some People &
  apps rule looks for words, and is dropped once the rules are checked. `Faces` keeps a 96 px picture for each name in a People & apps rule (from the contact picker or the
  sender's notification icon) in `filesDir/faces`, and deletes those no rule names. `ContextHub.senders` keeps the
  last 40 sender names (and their pictures) in memory (not on disk) to offer when choosing people. Only names and words the
  user typed in or picked are stored. Nothing is logged.
- Calls: `CallDesk` (`:core:rules`) joins telephony (`CallSource`) and app call notifications into
  `CALL_RINGING`/`CALL_ACTIVE`, `call.name`, `call.app`, and `CALL_ENDED`/`CALL_MISSED` events.
- Glypher Connect (§11a): the provider is exported, but every call is refused until the user allows the calling app. Packs
  are data with size limits, and apps get nothing back but reply codes and whether Glypher is the chosen toy. What apps send
  stays on the phone and is never logged. Broadcasts can't be traced to a sender, so they are off by default and reach only
  projects.
- App icons are read and rastered on the device; which apps are installed never leaves it. Pictures
  for import come from the system photo picker, which needs no storage permission.
- Imported `.glyph` files are data only; the script layer (P2) runs in a QuickJS sandbox with CPU
  and memory budgets and no host APIs.

## 16. Testing strategy

| Layer | Tests |
|---|---|
| `:core:*` | JUnit: mask/geometry (incl. documented index ranges), frame codecs, drawing, golden ASCII renders (clock), frame timing, marquee, blends/transforms, templates, rule engine scenarios (priority, overlays, expiry, cooldown, dismissal, minDisplay, conditions), `.glyph` round trip/compat, AUTHOR codec, Ogg CRC/rewrite/multi-page |
| `:glyph` | JVM tests for fake driver + brightness; instrumented test on device (M1) |
| `:engine` | Director with fake driver + test dispatcher + fake clock (M2) |
| `:app` | Compose UI tests for editor interactions (M3) |
| Device | Diagnostics screen runs DEVICE_SPIKES S1–S8 and exports results |

CI (`.github/workflows/android.yml`): fetch SDK → unit tests, lint, debug build. `guide.yml` publishes the developer guide and the Connect library to GitHub Pages. Releases are built and signed locally by `scripts/release.sh`; the key is never in CI.

## 17. Coding conventions

- Kotlin official style, 4-space indent, 120 columns (`.editorconfig`).
- `core:*` modules must not depend on Android.
- Only `:glyph` imports `com.nothing.*`.
- No wake locks, hidden APIs or reflection on Nothing internals without an ADR.
- Public behaviour changes update SPEC/ARCHITECTURE in the same change.
