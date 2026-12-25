# Glypher: product specification

Status: draft v1 (2026-12-15) · Device: **Nothing Phone (4a) Pro only** · Companion docs:
[ARCHITECTURE.md](ARCHITECTURE.md), [RESEARCH.md](RESEARCH.md), [DEVICE_SPIKES.md](DEVICE_SPIKES.md),
[GLYPHTONE_FORMAT.md](GLYPHTONE_FORMAT.md).

## 1. Vision

Glypher is a glyph studio and an all-purpose engine for the Phone (4a) Pro's 13 × 13 round Glyph
Matrix. Users design what the matrix shows (frames, animations, text, live widgets) and decide
**when** it shows it (rules over phone contexts such as calls, charging, camera, music and
notifications). One install replaces a drawer of single-purpose glyph toys.

> Design it. Decide when. Done.

### Goals

1. Full creative control of every pixel and frame, in a studio that is pleasant on a phone.
2. A rule system powerful enough for "call from Mum → heart, otherwise caller initials", and simple
   enough that defaults work with zero setup.
3. Honest about the platform: never promise to override what Nothing's firmware owns (see §3).
4. Battery-respectful: event-driven, no polling, no wake locks by default.
5. Private: no account, no tracking, notification content never stored. The only network use is the update check.

### Non-goals (v1)

- Other phones (Phone (3), strip-Glyph phones). The code isolates device geometry, but only the
  4a Pro is designed, tested and supported.
- Root, Xposed, or hidden-API tricks. (Optional ADB/Shizuku "takeover" is experimental, §6.10.)
- Commercial distribution before written permission from Nothing (SDK EULA §2.2).

## 2. Users and key scenarios

| Persona | Scenario |
|---|---|
| **Tinkerer** (primary) | Draws a pixel cat, animates it, sets it as the idle scene, adds a charging ring that fills with battery %. |
| **Commuter** | Phone face-down on a desk: sees who's calling (scrolling name), whether a delivery is arriving (progress ring), and music title. |
| **Night owl** | Night profile 23:00–07:00: dim clock only, no notification flashes, charging fill at 5% brightness. |
| **Creator** | Builds an animation + sound and exports it as a glyph ringtone; shares a `.glyph` pack with friends. |

## 3. Platform constraints (summary of RESEARCH.md)

- 137 LEDs, 13 × 13 round mask, 0..255 internal brightness per LED.
- Two output channels: **app channel** (`setAppMatrixFrame`, any time the process runs) and
  **AOD toy channel** (only while Glypher is the selected Always-on Glyph Toy; ticks once a minute).
- Nothing firmware lights outrank the app channel: notification glyphs, contact identifier (calls),
  camera countdown, flashlight, brightness/ringtone previews. Glypher **cannot override** them; it
  guides the user to switch them off and re-asserts its frame when they end.
- Ringtone *lights* can be customised by shipping a glyph ringtone file (§6.8), not by an API.
- No Glyph Touch on 4a Pro: no button interactions.

## 4. Concepts (glossary)

| Term | Meaning |
|---|---|
| **Frame** | One 13 × 13 picture, 169 values 0..255; cells outside the circle are always off. |
| **Scene** | What the matrix shows: an ordered stack of **layers**, composited bottom → top. The unit of design, sharing and rules. |
| **Layer** | One source + opacity + blend mode + transform. Sources: Frames, Text, Widget, Generator, Script (later). |
| **Variable** | A live value usable in text/widgets: `{battery.level}`, `{call.name}`, `{media.title}`, `{time:HH:mm}`, … |
| **Context** | A phone state (charging, call ringing, camera in use, …) or event (notification, missed call, …). |
| **Rule** | "When ⟨trigger⟩ [and ⟨conditions⟩] show ⟨scene⟩ as ⟨takeover/overlay⟩ for ⟨duration⟩." |
| **Profile** | An ordered rule list (order = priority) + an idle scene. One is active at a time. |
| **Takeover / Overlay** | Takeover replaces lower-priority content; an overlay draws on top of the current base scene. Every event with a rule has a "Transition in / Play on top" switch under its preview, on every tab; on top, the preview draws the glyph over the clock and intros and outros are skipped. People & apps pictures always transition in. |
| **Glyphtone** | A ringtone file (Ogg) carrying a light track for the matrix. |
| **`.glyph` file** | JSON document with scenes and/or profiles; Glypher's sharing and storage format. |

## 5. Information architecture

Four destinations share bottom navigation. Detail pages use Back to return to the previous list.

1. **Home** shows the master switch, the live matrix, output status and every **event**: searchable,
   filtered by group, each with its own switch. A disabled event keeps its picture, greyed out and
   frozen; switching dims or brightens it. "+ Rule" makes a new rule from any trigger. An event's
   page has up to five tabs: Glyphs, My glyphs, Apps & people, Start & end, and Rule (conditions,
   duration, cooldown, effects).
2. **Toys** are things to play with or use: shelves for play, games and tools (§6.13).
3. **Studio** searches the library, filters personal glyphs and presets, and opens a full-screen
   editor: Layers, Draw (or Settings), Effects, Motion and Glyph share one canvas, timeline and
   playback controls. Presets can't be edited or deleted: opening one starts a **remix**, a copy
   taken apart into layers. Leaving with unsaved changes offers Save, Discard and Cancel. Personal
   glyphs can be deleted after a confirmation that names the events using them.
4. **Settings** contains toy setup, permission links, matrix output, the default transition and
   effect, vibration, updates, diagnostics, licences and who made it.

The dot-matrix face appears one to three times on a screen: section headings, one live name or
count, and plain numbers in toys. Titles stay in the headline serif; text, buttons and rows never use it.

**Flow** (linked from Home) shows how one glyph leads to the next:
- **Connections**: small stories drawn as diagrams ("A phone call", "Charging up", …), glyphs joined by
  arrows. The little matrix beside an arrow plays the effect between the two; tap it to change that
  effect. Tap a glyph to change, test or connect it. Red is happening now. Events outside the
  stories, including custom rules, and any extra connections the user made are listed below.
- **Priority**: every rule in order, reordered by dragging its grip (or accessibility actions).

**Simulator** plays short films (a call, charging, earphones, a delivery), switches ongoing events
on, fires one-off ones, and fakes battery and progress values. The header names what is on the
matrix and what is waiting under it.

## 6. Features

Priorities: **P0** = MVP (v0.1), **P1** = v0.2-0.3, **P2** = later.

### 6.1 Studio: scene editor (P0 unless noted)

- **Canvas**: 13 × 13 round grid at full width, LED-dot rendering identical to the hardware glyph;
  cells outside the mask are not drawable. Pinch-free (it's tiny): tap / drag to paint.
- **Tools**: pencil, eraser, line, rectangle, ellipse (outline/filled), flood fill, eyedropper,
  move/shift (wraps optional), mirror painting (H, V, quad), rotate 90°, flip, invert, clear.
- **Brightness**: 16-step palette (0..255) plus custom; "full" default.
- **Add a layer**: a gallery of icons, motion, clocks, text and gauges, searchable.
- **Layer effects**: any number per layer, in order, each with strength and round time (pulse,
  twinkle, wave, glow, outline, kaleidoscope, dither, evaporate…). A layer can come in and go out
  with any transition, and runs at 0.1× to 4× speed.
- **Take apart**: split a widget into its parts (hour, minutes, ring…), or turn any layer into
  frames to draw on. Copy and paste between frames, blend to the next frame, draw on every frame.
- **Length**: change how long a glyph lasts; "Stretch everything" retimes all layers to fit.
- **Frames timeline** (P0): thumbnails strip, add/duplicate/delete/reorder, per-frame duration,
  loop mode (loop / once / ping-pong), onion skin (previous frame at 25%), play/pause.
- **Layers** (P0): add/remove/reorder/hide, opacity, blend (max, normal, add, subtract, multiply,
  mask), transform (offset, rotate 90° steps, flip), play backwards (`reverse`).
- **Text layer** (P0): template with variables, fonts grouped by kind (hand-drawn pixel, digits, serif, sans, mono,
  display, and smooth ones that light LEDs at in-between brightness), modes static /
  marquee / auto, speed, vertical position, alignment, brightness.
- **Widget layers** (P0 clock, ring, level; P1 bars): stacked clock, progress ring, level fill,
  bars; each bound to variables.
- **Generator layers** (P0 four; P1 more): breathe, sparkle, ripple, orbit; P1: rain, game of
  life, spiral, comet, noise field, fire.
- **Live mirror** (P0): toggle to show the editor canvas on the real matrix while editing.
- **Undo/redo** (P0), autosave drafts.
- **Import a picture** (+ New › From a photo or GIF): the system photo picker, then a live matrix
  preview. Drag and pinch to crop; read as Shades (levels of light), Bold (on/off, threshold chosen
  from the picture) or Dots (Floyd–Steinberg); Invert. Levels are stretched automatically. A GIF
  becomes up to 60 frames (the first 12 MB of file at most; larger ones import as a still). "Open in
  Studio" saves it as one of the user's glyphs with one frames layer. Video import is P2.
- **Keyframe tweening** (P2): move/fade/rotate a layer between keyframes.
- **Scripting layer** (P2): sandboxed JS (QuickJS) `frame(t, ctx) → pixels`, with CPU time budget.

Validation: the editor warns when a scene used by the AOD toy animates faster than the toy can
show (once per minute), and when text can't fit in static mode.

### 6.2 Variables (P0 core set)

`time` (with pattern, e.g. `{time:HH:mm}`), `battery.level`, `battery.plug`, `call.name`,
`media.title`, `media.artist`, `media.app`, `progress.percent`, `progress.app`, `app.*` (values of
connected apps, §6.9). Fallback syntax `{name:default}`. P1: `date`, `notif.count`, `timer.remaining`,
`steps`, `weather.*` (opt-in network).

### 6.3 Contexts (triggers)

| Context | Type | P | Source |
|---|---|---|---|
| Idle (no rule active) | state | P0 | profile idle scene |
| Charging / fast charging / full / low battery | state | P0 | battery broadcast |
| Earphones, Bluetooth and Wi-Fi connected / disconnected / failed | event | P0 | system callbacks |
| Silent, Do Not Disturb, airplane mode switched on / off | state/event | P0 | broadcasts |
| Shaken side to side / up and down, turned face down / up | event | P0 | accelerometer, phone awake only |
| Charger connected / disconnected | event | P0 | battery broadcast |
| Call ringing / in call | state | P0 | TelephonyCallback |
| Missed call / call ended | event | P0 | TelephonyCallback |
| Camera in use / torch on | state | P0 | CameraManager callbacks |
| Media playing | state | P0 | MediaSession via notification listener |
| Notification (filter by app) | event | P0 | notification listener |
| Live progress (deliveries, rides, downloads) | state | P1 | ongoing progress notifications |
| Screen on/off, locked, unlocked | state/event | P0 | broadcasts |
| Do Not Disturb, headphones | state | P1 | system callbacks |
| Volume changed | event | P1 | volume broadcast |
| Face down | state | P1 | accelerometer |
| Photo taken, video started / saved, QR scanning, screenshot, screen recording | state/event | P0 | camera callbacks, new media, usage access, display/media callbacks |
| Torch on / off, dark / light theme, battery saver, location, sound mode | event | P0 | system callbacks |
| Timer running / finished (Glypher timer) | state/event | P2 | built-in |
| Events of connected apps, and of your own projects (Tasker, adb) | state/event | P1 | Glypher Connect (§6.9) |

### 6.4 Rules (P0)

- Rule = trigger + optional conditions + action. Shown as a sentence:
  *"While **charging**, show **Charging ring** (takeover)."*
  *"When **WhatsApp** posts a notification, show **Ping** on top for **2 loops**, at most every 3 s."*
- **Conditions** (P0: time window, days, app filter, context is/isn't; P1: battery range, attribute
  equals, nested any/all/not).
- **Action**: scene, takeover/overlay, duration (while active / N seconds / N loops / until the
  notification is dismissed), min display time (anti-flicker), cooldown, transition (Default =
  the app-wide setting, or one of 34 effects) for the start and, separately, for the end,
  optional **intro** (played once when the rule takes over) and **outro** (played once after a
  lasting event ends, skipped when something more important interrupts).
- **Taking turns**: an event (or the clock) can hold several glyphs and change every time, every few
  minutes, hour, day or week. Glyphs come from a shuffled deck: all get a turn before any repeats,
  and the same one never shows twice in a row. Turns survive a restart.
- **Apps & people**: notifications and calls can show a different glyph for an app or a person.
  People win over apps; everyone else gets the usual glyph.
- **People & apps rules** (Home › People & apps), after Nothing's Essential Notifications: a card per
  rule ("From Sam and 2 more in Discord and WhatsApp"), with a switch. A rule names any number of
  people or chats, apps and words (each list empty = any), and what their messages and calls show.
  A message plays a notification animation (their own, or the one chosen for Notification in Events),
  then hands over with the usual transitions to their picture, full screen, which stays for two rounds
  and hands back to whatever was showing. "Linger until seen" (default off) keeps the picture until
  the notification is gone; several messages keep it until all are gone. Without a picture, their
  messages just play their animation the way the usual notification does. Calls get their own
  ringing glyph (or the usual one). People are typed
  in, taken from contacts in Android's own picker, or picked from senders seen since the app started.
  Names match whole, ignoring case, emoji and punctuation ("sam" = "Sam 🌸", not "Sam Lee"); a name
  starting with `#` matches a channel inside a longer chat title; an app that doesn't say who wrote
  has the name looked for in its title. Words are whole words in the message or title. Calls ignore
  words; a rule with only words has no call glyph. A rule needs someone or something to match and a
  glyph, otherwise it does nothing. Rules run just above the general notification and ringing rules,
  in list order, so they beat those but not an alarm; a message a rule claims doesn't also start the
  general notification rule. "Try a message" and "Try a call" play the rule. The simulator lists them.
- **Show which app** (switch on People & apps, `Profile.appIcons`, off by default): every ordinary
  notification plays its usual animation and then holds the sender's app icon, taking the matrix over.
  The event's own choices are untouched: its glyph is used as the intro (an intro the user set stays,
  and the icon replaces the main glyph). Per-app and per-person glyphs and People & apps rules win.
- **Aliases**: a rule's names are one person's names (or several people). Each name can be tied to
  apps (`WhoRule.nameApps`): it then counts only in those apps, whatever the rule's app list says;
  untied names count in the rule's apps. Picking someone from "Wrote or called lately" ties the name to
  the app they wrote in. Profile pictures come from the contact picker or the sender's notification.
- **Hand-overs inside an event**: an event with an intro (or outro) can choose the transition from intro
  to main glyph (`introHandover`, default a fade) and from main glyph to outro (`outroHandover`,
  default a quick fade), by tapping the line between the stages.
- **Trying things out**: only the Simulator plays events and sets values by hand, connected apps' included;
  the rest of the app shows and edits.
- **Calls from apps**: WhatsApp, Discord, Instagram, Telegram and any app that posts a call
  notification (`CATEGORY_CALL`) ring and hold calls like phone calls: ringing for incoming call
  notifications (call type, or a full-screen intent without a running timer), in a call for the
  ongoing ones, with the caller's name and the app. When the notification goes away the call ends or,
  if it was never answered, is missed (after 1.5 s, since apps swap notifications when answering).
- **Music players**: the Music playing event's "Apps" tab lists which media apps count as music.
  Music players (Spotify, YouTube Music, Apple Music…) light it up; video, social, chat and browser
  apps (YouTube, Instagram, TikTok…) stay dark. Each installed app on either list has a switch, apps can
  be added to either list, "Other apps" decides for the rest (default on), and Reset goes back to the
  shipped lists (`MediaPlayers`). Choices are app-wide settings. A player that isn't allowed doesn't
  count as playing at all, so its title doesn't reach `{media.title}` either.
- **Custom rules**: any trigger can have rules of the user's own, which they can rename and delete
  (bin in the rule's header, or hold it on Home; always after a confirmation). Built-in events can
  only be switched off. People & apps rules are deleted the same way, and connections the user made
  in Flow have a Remove button.
- **Hand-overs keep moving**: the old glyph runs to its end without starting over and the new one plays
  from its start; neither is frozen, also when one hand-over interrupts another.
- **Hand-overs per pair**: the profile can name an effect for one source → destination (e.g. Clock →
  Charging = Zap, and something else on the way back). It beats the rule's own transition.
- **Priority** = order in the list; drag to reorder. Highest active takeover wins; up to 2 overlays
  above it.
- **"Why is this showing?"** (P0): per-rule status (showing / active but hidden by X / inactive /
  conditions false / cooling down / disabled).
- **Simulator** (P0): toggle any context or fire any event, see the result on the in-app mirror
  (and the matrix if enabled). Works on emulators.
- Default profile "Everyday" (P0): idle clock; call > camera > notification ping > charging > music.

### 6.5 Profiles (P1)

Multiple profiles (Everyday, Night, Focus, Party…). Switch manually, on a schedule, or when a
context is active (e.g. DND → Night). Each has its own idle scene and rules; rules can be copied.

### 6.6 Always-on Glyph Toy (P0)

Glypher registers one AOD toy, "Glypher". When selected, each `EVENT_AOD` tick (≈1/min) wakes the
engine and mirrors the current picture on the toy channel. Onboarding opens Nothing's Toys manager
and asks the user to confirm the selection (there is no API to check it).

### 6.7 Library and sharing

- Built-in presets (P0): stacked clock, charging ring, incoming call, camera dot, now playing,
  notification ping. About 345
  now, all stacks of layers. Read-only; remixing makes a copy.
- `.glypher` import/export through the file picker (P0): one glyph, or all. `.glyph` files of early versions are read too.
- Everything the user makes is mirrored to `Documents/Glypher` or a folder they choose, one file per glyph or project, so it
  survives uninstalling. After a reinstall the user picks the folder once. *Hub › Your glyphs* shows folder and stats, and can
  delete everything.
- Packs (`.glyphpack` zip of `.glyph` + previews) (P1). QR code for small scenes (P2).
- Community gallery (P2, needs a backend and moderation; out of scope for v1).

### 6.8 Glyphtones (P1)

- **Export**: pick a scene (or a frames timeline), an audio file (or built-in sound), trim ≤ 30 s,
  preview on the matrix in sync with audio; export Ogg Opus with 4a Pro tags
  ([GLYPHTONE_FORMAT.md](GLYPHTONE_FORMAT.md)) to `Ringtones/Compositions`; set as ringtone,
  notification sound, alarm, or per-contact ringtone.
- **Import**: open a 4a Pro composition, view its light track as frames, edit, re-export.
- **Auto-compose** (P2): generate lights from audio onsets/energy.

### 6.9 Integrations (P1)

**Glypher Connect.** Other apps say what happens; Glypher decides what shows. The developer guide is in
[`guide/`](../guide/src/introduction.md), published at <https://kono-o.github.io/glypher/>.

- An app ships a **pack** (`assets/app.glypher`): events, values and glyphs, designed in Studio. An event is a *moment*
  (plays once) or a *state* (lasts until stopped or its time limit, 4 h unless the pack says otherwise, at most 24 h).
- Home shows connected apps as a row of icons, not among the events; an icon opens the app's own events and glyphs, and a
  red dot marks an app waiting for an answer.
- **Values** are text, numbers or timers. Timers are sent once and counted by Glypher.
- **Consent**: nothing of an app shows until the user allows it. *Hub › Connected apps* lists every app and switches it
  off again. The question is a page the app opens from its own screen, never a notification.
- **Priority**: an app orders its own events only. Between apps, and against Glypher's own events, the user decides in Flow.
- **The app's glyphs are read-only.** Editing makes a copy, which app updates never overwrite; changed event settings are
  kept too. Everything can go back to the app's original.
- Apps can open their own page in Glypher, Studio on an event's glyph, or Studio on an empty matrix for an event.
  They can also build glyphs in code.
- **Projects**: packs made on the phone. They become a developer's `app.glypher` by exporting, or stay on the phone and are
  driven by broadcasts from Tasker or adb (`dev.glypher.action.MOMENT/START/UPDATE/STOP`). Broadcasts are off by default,
  because any app could send them, and reach projects only, never connected apps.
- Uninstalling an app removes its events and glyphs; copies the user edited stay.
- Out of scope: apps drawing live frames, raising their own priority, or learning anything about the phone from Glypher.

### 6.10 Coexistence with system glyphs ("takeover guide") (P0 guide, P2 automation)

Built as **Hub › Nothing's lights**. Each light that outranks Glypher shows ON, OFF or CHECK (when it can't be read), what it covers,
the steps, and a button to the nearest page. A mark on the Hub tab points there while something is on, until the page has been
opened once; after that there are no reminders. No notifications, no dialogs.

A checklist screen explaining which Nothing features outrank Glypher, with deep links to the
right Settings pages: Glyph notifications, contact identifier (call glyphs), charging meter,
ringtone glyphs, Flip to Glyph. Per context, the user can let Nothing handle it (disable Glypher's
rule) or let Glypher handle it (switch Nothing's off).

Experimental (P2, off by default): with ADB-granted `WRITE_SECURE_SETTINGS` (or Shizuku), Glypher
toggles the community-observed `led_effect_*` keys itself while a rule is active, and restores
them afterwards. Unverified on 4a Pro (spike S7).

### 6.11 Settings (P0)

Master switch (on Home, and as a Quick Settings tile the user can add); global brightness; clock format (12-hour, 24-hour, like the phone); max fps (default 30); re-assert interval (default 3 s; 0 = off);
preview-only mode; keep animating with screen off (P1, warns about battery); quiet hours (Hub: off by
default, 23:00 to 07:00; the matrix is Dim 20%, Very dim 8% or Dark meanwhile; calls and alarms still
show, at 25% at least; toys opened by hand are unaffected; following Nothing's Glyph bedtime is P2);
diagnostics (link status, frames sent, last error,
rule trace, event log; export as text).

### 6.15 Signals and pictures

- 32 ringtone and 32 notification glyphs in the manner of the phone's own (tag `signal`): every LED
  fully on or off, shades as dot patterns, symmetric, snappy, with dark pauses. They are original
  drawings, not copies of Nothing's. Notification ones end dark so two in a row read as two knocks.
- 207 pictures for people and apps (category `PORTRAIT`) on seven shelves: animals, faces, people,
  apps, symbols, objects, shapes. Each is one to six drawings plus a script of moves (shift, squash,
  lean, turn, wave, glint, sparks…) giving at least four different frames. The picture picker shows
  them by shelf, then the event's own glyphs, the user's and everything.
- **App icons as glyphs** (`icon.<package>`): every app with a launcher icon, plus any other that
  sends a notification, is rastered on the device from its own icon: the themed (monochrome) layer
  when the app ships one, otherwise the mark lifted off its background colour. The shape is fitted to
  the round matrix and snapped to whole LEDs. They are read-only (remix to change), are redone when an
  app is updated, and head the Apps shelf. The 19 bundled brand marks (rastered from Simple Icons)
  are offered only for apps that aren't installed.
- **Their app's icon** (`icon.app`): a choice wherever an event knows its app (notifications, calls,
  music, progress) and in People & apps. It becomes the sending app's icon when the moment happens;
  if that app has no glyph, a stand-in tile shows. On an event's Loop slot it also switches the event
  to "Transition in", since an icon drawn over a clock can't be read.

### 6.13 Toys and tools

Opened from the app, or by a rule the user set up to start one. While one opened from the app is
open its frames go to the matrix even if another Always-on toy is selected, because the user asked
for it; closing it hands the matrix back.

- **Started by a rule** ("Start a game" on any rule): only while Glypher is the Always-on Glyph Toy,
  and never over a toy that is already open. A rule held by a state (face down, charging…) plays it
  while the state lasts; one started by an event (a shake, a flip) plays one round and goes back a
  few seconds after it ends. A game the user closes or swaps is left alone, and none runs past 15
  minutes. It starts with the options last chosen for that toy.

- **Input**: tilt, shake, tap, swipe, the volume keys, heading, light, magnetic field and loudness.
  Every sensor only runs while a toy that uses it is open. Readings are smoothed with a filter that
  is heavy at rest and light in motion, and numbers and marks have hysteresis, so nothing flickers
  in a still hand.
- **Turned over**, the screen dims and left and right swap, so toys can be played on the matrix. However
  the phone is held when a toy opens counts as looking at the screen, also overhead in bed; only
  turning it over within a moment switches sides.
- **Feel**: five vibration patterns (tick, click, thud, win, lose), off switch in Settings.
- **Look**: shapes sit on whole LEDs and blend only while crossing between two.
- Each toy remembers its options; games remember the best score.
- Timers run only while Glypher is open.

### 6.14 Updates

Every time the app is opened, Glypher checks GitHub, even though its process has been running all along
for the toy; coming back to a screen that was left open checks again at most every three hours. Automatic checks can be disabled. A newer release pops up on Home with its version, download
size and scrollable changelog. Later (or dismissing it) is remembered for that release: it won't pop up
again until a newer one is out, and the Home row and Updates still offer it.
Update is not Later: if it is cancelled or fails, the next opening offers it again. Update starts the download and opens the progress screen. Installation requires a separate tap.
Manual checks show the release directly in Updates.
An update is accepted only if it carries the same signing key as the installed app.

### 6.12 Onboarding (P0)

1. Device check: is this a Phone (4a) Pro? If not: preview-only mode banner (app still usable).
2. System version check: needs a Nothing OS build from 2025-08-01 or later for the app channel,
   2025-08-29 or later for the Toys manager link (show the build string; best effort).
3. Optional, per feature: notification access (notifications, media, caller name, progress), phone
   state (calls). Each with a one-line why.
4. Select "Glypher" as the Always-on Glyph Toy (opens the AOD toy picker). Required: Glypher only
   runs and draws while it is the active toy, and posts no notification of its own.
5. Takeover guide (can skip).
6. Test buttons: "Simulate call", "Simulate charging", "Ping".

## 7. Non-functional requirements

| Area | Requirement |
|---|---|
| Latency | Context change → frame handed to SDK ≤ 150 ms (p95) while the CPU is awake. |
| Battery | Idle static scene: no periodic wake-ups beyond the clock's 1/min. Animated scenes capped by max fps. No wake locks unless the user opts in. Target < 1.5%/day attributable drain with default profile (measure in spike S8). |
| Frame rate | ≤ 30 fps default, ≤ 60 max; identical frames never re-sent (except re-assert). |
| Robustness | SDK disconnects → reconnect with exponential backoff (5 tries). Engine restarts after reboot/app update when enabled. Corrupt scene JSON never crashes: skipped and listed in diagnostics. |
| Privacy | The network is used only to check GitHub for updates (can be switched off). Notification content not stored or logged; only package + key for events, and caller name / media / progress values in memory while relevant. |
| Accessibility | All controls labelled; studio usable with TalkBack via a grid-cell list mode; colour-independent indications. |
| Localisation | All strings in resources; pixel font covers A–Z, 0–9, common punctuation; unsupported characters render as a box. |
| Compatibility | minSdk 34, targetSdk 36. Builds and runs (preview-only) on emulators and other phones. |

## 8. Permissions

| Permission | Why | When requested |
|---|---|---|
| `com.nothing.ketchum.permission.ENABLE` | Glyph SDK | Install time |
| `READ_PHONE_STATE` | Call contexts | When a call rule is enabled |
| Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE`) | Notifications, media, caller name, progress | When such a rule is enabled |
| `RECORD_AUDIO` | Sound meter tool. Only loudness is computed; nothing is recorded | When the tool is opened |
| Usage access | Knowing that the camera app is scanning a QR code | Setup, optional |
| `INTERNET` | Update check and download | Install time |
| `REQUEST_INSTALL_PACKAGES` | Installing an update the user asked for | First update |
| `VIBRATE` | Toys | Install time |
| `WRITE_SETTINGS` (P1) | Set default ringtone directly | Glyphtone "set as ringtone" (else use system picker) |
| `WRITE_CONTACTS` (P1) | Per-contact glyphtone | Only for that action |

## 9. Milestones

| Milestone | Content | Exit criteria |
|---|---|---|
| **M0 Foundations** ✅ (this repo) | Modules, build, CI, docs, geometry, model, rule engine, renderer, glyphtone codec, driver, engine skeleton, app shell | `./gradlew check assembleDebug` green; pure modules tested |
| **M1 Device spikes** | Run [DEVICE_SPIKES.md](DEVICE_SPIKES.md) S1–S8 on a real 4a Pro via the Diagnostics screen | `docs/DEVICE_FINDINGS.md` written; open questions in RESEARCH.md resolved |
| **M2 Engine MVP** | All P0 contexts, default profile, re-assert policy, AOD toy, onboarding | Daily-driver usable with presets |
| **M3 Studio MVP** | Editor tools, frames, layers, text, widgets, generators, mirror, library, `.glyph` I/O | Make + share a custom animated scene in < 5 min |
| **M4 Rules UX** | Sentence editor, conditions, simulator, Why panel, profiles | 5 user tests without help |
| **M5 Glyphtones** | Export/import, set as ringtone/per-contact | Custom ringtone lights up on incoming call on 4a Pro |
| **M6 Integrations & polish** | Glypher Connect, Tasker, more fonts/generators, import images/GIF | — |
| **M7 Release** | Permission from Nothing if commercial; GitHub/F-Droid release; privacy policy | — |

## 10. Open questions

1. Does app-channel content stay visible screen-off/locked on 4a Pro, and for how long? (S1, S3)
2. What exactly does the AOD toy path do between ticks (static only? dimmed?) (S2, S5)
3. Raw `int[]` value range: 0..255 or 0..4095? (S4)
4. Which Nothing setting switches off each competing system glyph on 4a Pro, and do the
   community `led_effect_*` keys exist there? (S7)
5. Does placing a composition in `Ringtones/Compositions` and choosing it in the ringtone picker
   play its lights on 4a Pro? (S6)
6. Licence for Glypher's own code (MIT/Apache/GPL), and whether to seek Nothing's permission for
   a Play Store release. **Owner decision.**
