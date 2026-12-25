# Changelog

Versions follow [semantic versioning](https://semver.org). The notes of each GitHub release are
what the app shows on its Updates page.

## 1.0.0 (2026-12-25)

- App icons on the matrix: every installed app's own icon is turned into a glyph on your phone, and heads the Apps shelf. The bundled marks for well-known apps are now rastered from the real logos.
- "Their app's icon": choose it for a notification, a call, music or a People & apps rule, and it becomes whichever app it is.
- Show which app: one switch on People & apps plays the usual notification animation, then the sender's icon.
- Studio can make a glyph from a photo or a GIF, with crop, three styles and invert.
- Quiet hours in Hub: dim or darken the matrix overnight; calls and alarms still show.
- A Quick Settings tile switches Glypher on and off.
- The app list in pickers opens faster.

## 0.0.8 (2026-12-24)

- 32 more pictures for people and apps: faces with something floating over them (dreaming, smitten, singing, crying, dizzy and more), people at what they do (listening, on the phone, coffee break, gaming), and app characters (chats, mail, calendar, camera, maps, weather, shopping, alarm).
- The update offer now appears whenever you open the app, even though Glypher has been running in the background. Tapping Update no longer counts as Later, so a cancelled update is offered again.
- Event pages: the in and out transitions sit beside the big preview, leaving more room for the glyph list.

## 0.0.7 (2026-12-22)

- 22 more charging glyphs: a socket that smiles, a cable snaking in, bar-by-bar battery, hamster wheel, sprout, sunshine, gather, current, shockwave, whirlpool, strike, fizz, sweep, fuel gauge, Tesla coil, comets, sparks, pour, hyperdrive, recharge, refuel and starlight.
- 14 new particle effects for Studio and glyphs: smoke, starfield, shooting stars, dust, puddle, gas, waterfall, welding, charge, current, whirlpool, petals, comets and pulse rings.
- 28 new fonts in Studio, grouped by kind. Hand-drawn pixel fonts: Pixel 5x8 with real lower case and its italic, Compact 4x6, Narrow digits 3x7, Arcade and Arcade bold, and three seven-segment LCDs (one with ghost segments). Shadow, Glow and Serif shadow. And 17 rasterised from open fonts, hard-edged (Garamond, Garamond italic, Book, Poster, Rounded, Techno, Humanist, Code, Terminal, Garamond tall, Grotesk, Newsprint, Techno tall) and smooth (Smooth serif, italic, sans and round). Fonts can now light LEDs at in-between brightness.
- Studio: **Play backwards** on any layer runs its frames, particles and movement in reverse.
- Transitions fade by default: intros now fade into the main glyph, people's pictures fade in, and the app-wide transition is a fade.
- Only the Simulator plays things: the play buttons on connected apps and "Try it" in Flow are gone. Connected apps' values are set by hand in the Simulator, on Stories.
- Connected apps: values can say what they are, their unit, step and choices, and the Values tab shows them with their range and what they say now. Apps can give a website, privacy policy and contact, shown on a fuller About page with the app's version. Glypher Connect 1.1.0 adds the new particles and `Layer.reverse()`.

## 0.0.6 (2026-12-22)

- **Volume on the matrix**, the way Nothing does it: press the buttons and the level shows at once, follows every press live, and goes a moment after the last. Seven looks to pick from
- **Brightness on Home**: three segments to tap or drag, with **auto dimming** that follows the room light
- **Knows when Glyph is set**: the Home button says "Glyph is set" the moment Glypher is picked as the Always-on Glyph Toy, and "Enable Glyph" (straight to the toy list) when it isn't
- **Notifications fade** in and out quickly on top instead of popping in
- **Clock is now Idle**, with nine new idle animations, and every glyph says what it is: pop-up, sticky, idle or picture
- **New charger glyphs** for USB-C, wall plugs, three-pin, the car, wireless pads, magnets and power banks, and **battery saver** glyphs for on and off
- **Ringtones and notifications** move more smoothly with soft trails, and people and app pictures have depth
- **People & apps** follow renamed contacts, and have their own transitions
- **Flow** has a Style tab for the default transition, effect, smoothness and refresh; arrows show which way things flow
- **Events**: in and out transitions sit above the intro and outro, playing live; + Event, filters with search that opens in place, and one button for all connected apps
- **Simulator** redone around the live matrix, with stories, ongoing states and moments by group
- **Studio**: a brightness control for each layer, and glyph type tags
- **Light or dark app icon**, picked in Hub
- Calmer pages that grow in from the centre, boxes that grow and shrink smoothly, icons on menus, and fewer explanations in the way

- **Glypher Connect**: other apps can bring their own events, live values and glyphs, like a workout app showing your reps and counting down your rest. Nothing shows until you allow the app, and you can change every glyph and transition it brings. Connected apps sit on Home as a row of icons; tap one for its events and glyphs. While an app's event shows, its icon is beside the event's name
- **Projects**: make your own events and values and set them off from Tasker, Home Assistant or adb, or export them as the file an app developer needs
- **For developers**: a small library with keyframes and scripts, a sample app and [a guide with recipes](https://kono-o.github.io/glypher/)
- **Nothing's own lights**: a page in the Hub lists every light show of the phone that plays over Glypher, whether it's on, and how to switch it off. A small red mark on the Hub points to it once, and never again after you've looked
- **Your glyphs outlive the app**: everything you make is also saved in Documents/Glypher. After reinstalling, choose that folder once to get it all back. Hub › Your glyphs shows where they are and how much, and can delete it all
- **Import and export**: save one glyph (the arrow in Studio) or all of them as a .glypher file anywhere you like, and add glyphs from files
- **Eight delivery glyphs** with shading and the percent on top: a redrawn van, a scooter, your ride, hot food, a burger, groceries, a parcel on a parachute and a plane
- The cat no longer has a stray dot in front of its face
- **Live progress** understands more: deliveries and rides that only say "arriving in 12 mins" now fill up too, and Studio has "Minutes to go"
- **Settings is now the Hub**: setup, connected apps, your glyphs, updates and the settings
- **No more frozen matrix after an update**: Glypher carries on by itself, without locking and unlocking the phone. This works from the first update *after* this version
- Ring and liquid gauges with live values now refresh as the value changes
- **Smoother transitions**: the old glyph now plays out to its end instead of starting over under the transition, and the new one always comes in from its beginning. Both keep moving the whole time, also around intros and outros and when one transition interrupts another. The previews in the app match

## 0.0.5 (2026-12-21)

- **Updates pop up on their own**: every time you open Glypher it checks for a new release and offers it with the changelog. Say Later and that release won't ask again; the next one will
- Profile pictures from notifications load in the background, so a big picture can't make the app stutter

## 0.0.4 (2026-12-21)

- **Delete what you made**: rules you created have a bin in their header, and you can hold one on Home or in People & apps to delete it, always after asking. Connections you added in Flow can be removed
- **Rules can start a game**: pick a game, toy or tool under "Start a game" on any rule. Face down or charging plays it while that lasts; a shake or flip plays one round. Only while Glypher is your Always-on Glyph Toy, and never over a toy you opened yourself
- **Transition in or play on top**: every event has the switch right under its preview, so a notification can either take over with its transitions or draw over what's already showing
- **Search** no longer drops the keyboard as you type, in the app pickers (including music players), glyph pickers and Add a layer. App search also matches package names

## 0.0.3 (2026-12-21)

- **Aliases**: give a person every name they go by and tie each one to its app, so "lonely mc" only counts on Discord and "Mayank" on WhatsApp. Names picked from recent messages are tied to their app for you
- **Transitions inside an event**: tap the line between intro and main glyph (or main and outro) to choose how one hands over to the next
- **Fireworks** have bright sparks again, with a sharp bang that slows down naturally
- **People & apps** shows profile pictures: from your contacts, and from the pictures WhatsApp, Telegram, Instagram and other apps put on their notifications
- **Home** fits more: a more compact top, search tucked behind an icon, so events show as soon as you open the app
- **Fireworks** burst properly now: a quick spark goes up and opens into a round, even burst that twinkles out, instead of a long streak and a drooping blob
- **Home** is tidier: a smaller matrix, People & apps and Flow as tiles, and compact event filters. People & apps rules read as one sentence, with app icons and glyphs in the line
- **People & apps**: a message now plays its notification animation, then turns into the person's picture with the usual transitions and goes back after a few seconds, instead of drawing the picture on top. Choose the animation and the picture separately, and turn on Linger to keep the picture until you've seen the message
- **Music playing** only lights up for music apps such as Spotify and YouTube Music, not YouTube, Instagram or TikTok. Choose your own in the event's Apps tab
- Home now asks before downloading an update and shows the changelog, version and size. Choose Later to keep using Glypher

## 0.0.2 (2026-12-21)

- **People & apps** lets you choose different glyphs for a friend's messages and calls. Match contacts, recent senders, group chats, apps or keywords. Keep a glyph lit until you dismiss the matching notifications.
- **App calls** can trigger call glyphs in WhatsApp, Discord, Instagram, Telegram and other apps that share call details in notifications.
- **175 moving pictures** include 42 animals, app icons, faces, people, symbols, objects and shapes. Watch the cat flick its tail, the dog wag and the pufferfish puff up.
- **64 light animations** give you 32 loops for incoming calls and 32 short notification effects. Your ringtone and notification sounds stay the same.
- **Toys** now use your starting position as the front. Holding the phone overhead no longer makes the screen go black or reverses the controls.

## 0.0.1 (2026-12-21)

The first public release, for the Nothing Phone (4a) Pro.

- **Events**: calls, messages, charging, camera, music, alarms, focus modes, connections and more, each with several glyphs to choose from, taking turns if you like
- **Studio**: layers, text with live values, gauges, particles, effects and a timeline
- **Toys**: games, fidgets and tools on the matrix, played by tilting, shaking and tapping
- **Flow**: choose the transition between any two glyphs
- **Rules** of your own, from any trigger
- **Updates** inside the app
