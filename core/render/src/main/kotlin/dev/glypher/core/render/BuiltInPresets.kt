package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.Transition
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Shuffle
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource

/**
 * The presets Glypher ships with: several per context, so every rule has a few looks to pick
 * from. They are ordinary scenes (users can duplicate and edit them) plus a default profile
 * wiring the first of each to its context. Scene ids starting with "builtin." are read-only and
 * are refreshed to the shipped version on every start.
 */
object BuiltInPresets {

    // ---- art ----------------------------------------------------------------------------------

    private fun art(vararg rows: String): Frame =
        Frame.fromRows(List(MatrixSpec.SIZE) { y -> (rows.getOrNull(y) ?: "").padEnd(MatrixSpec.SIZE, '.').take(MatrixSpec.SIZE) })

    /** Side-on handset, earpiece top and mouthpiece bottom, facing right. */
    private val HANDSET = art(
        "", "", "..###", ".####", ".##", ".##", ".##", ".##", ".##", ".####", "..###",
    )
    private val BOLT = art(
        "", ".......#", "......##", ".....##", "....##", "...#######", ".......##", "......##", ".....##", ".....#",
    )
    private val BELL = art(
        "", "......#", ".....###", "....#####", "....#####", "....#####", "...#######", "..#########", "", ".....###",
    )
    private val NOTE = art(
        "", "", ".....######", ".....######", ".....#....#", ".....#....#", ".....#....#", "...###..###", "..####.####", "..###..###",
    )
    private val DOT = MutableFrame().apply { ellipse(4, 4, 8, 8, 255, filled = true) }.toFrame()
    private val SMALL_DOT = art("", ".....###", ".....###", ".....###")


    // ---- clock (idle) -------------------------------------------------------------------------

    val clock = Scene(
        id = "builtin.clock", name = "Digital", category = SceneCategory.CLOCK,
        description = "Rounded digits that roll over each minute, with a ticking dot",
        layers = listOf(Layer("clock", "Clock", widget(WidgetKind.CLOCK_STACKED, "font" to "round", "seconds" to "blink"))),
    )
    val clockSeconds = Scene(
        id = "builtin.clock.seconds", name = "Orbit seconds", category = SceneCategory.CLOCK,
        description = "Compact digits with a comet counting the seconds round the edge",
        layers = listOf(Layer("clock", "Clock", widget(WidgetKind.CLOCK_STACKED, "font" to "3x5", "seconds" to "ring"))),
    )
    val clockAnalog = Scene(
        id = "builtin.clock.analog", name = "Analog", category = SceneCategory.CLOCK,
        description = "Hands, hour marks and a sweeping seconds dot",
        layers = listOf(Layer("clock", "Clock", widget(WidgetKind.CLOCK_ANALOG))),
    )
    val clockRing = Scene(
        id = "builtin.clock.ring", name = "Hour ring", category = SceneCategory.CLOCK,
        description = "The hour, big; the minutes fill the ring",
        layers = listOf(Layer("clock", "Clock", widget(WidgetKind.CLOCK_HOUR_RING))),
    )
    val clockTicker = Scene(
        id = "builtin.clock.ticker", name = "Ticker", category = SceneCategory.CLOCK,
        description = "Time and date scrolling in large dot letters",
        layers = listOf(Layer("text", "Ticker", TextSource("{time:HH:mm} · {time:EEE d}", font = "5x7", mode = TextMode.MARQUEE, speed = 7f, y = 3))),
    )

    // ---- charging -----------------------------------------------------------------------------

    val charging = Scene(
        id = "builtin.charging", name = "Charging ring", category = SceneCategory.CHARGING,
        description = "The ring sweeps up to your level; the tip breathes",
        layers = listOf(
            Layer("ring", "Ring", widget(WidgetKind.PROGRESS_RING, "value" to "{battery.level}", "dim" to "18", "sweep" to "true", "pulse" to "true"), opacity = 0.6f),
            Layer("pct", "Percent", widget(WidgetKind.BIG_VALUE, "value" to "{battery.level}")),
        ),
    )
    val chargingLiquid = Scene(
        id = "builtin.charging.liquid", name = "Liquid", category = SceneCategory.CHARGING,
        description = "Battery level as a gently sloshing liquid",
        layers = listOf(
            Layer("fill", "Liquid", widget(WidgetKind.LEVEL_FILL, "value" to "{battery.level}", "wave" to "true"), opacity = 0.45f),
            Layer("pct", "Percent", TextSource("{battery.level}", mode = TextMode.STATIC, y = 4)),
        ),
    )
    val chargingBolt = Scene(
        id = "builtin.charging.bolt", name = "Bolt", category = SceneCategory.CHARGING,
        description = "A lightning bolt that keeps turning into your battery level",
        layers = listOf(
            Layer("ring", "Ring", widget(WidgetKind.PROGRESS_RING, "value" to "{battery.level}", "dim" to "0", "sweep" to "true"), opacity = 0.35f),
            Layer("bolt", "Bolt", FramesSource(breathing(BOLT, periodMs = 1800, min = 0.0)), endMs = 1800),
            Layer("pct", "Percent", widget(WidgetKind.BIG_VALUE, "value" to "{battery.level}"), startMs = 1800, keyframes = listOf(Keyframe(0, opacity = 0f), Keyframe(250, opacity = 1f), Keyframe(2100, opacity = 1f), Keyframe(2400, opacity = 0f))),
        ),
        cycleMs = 4_200,
    )
    val chargingBubbles = Scene(
        id = "builtin.charging.bubbles", name = "Bubbles", category = SceneCategory.CHARGING,
        description = "Bubbles rising through the charge",
        layers = listOf(
            Layer("fill", "Level", widget(WidgetKind.LEVEL_FILL, "value" to "{battery.level}", "wave" to "true"), opacity = 0.22f),
            Layer("bubbles", "Bubbles", GeneratorSource(GeneratorKind.RISE, seed = 3, params = mapOf("count" to 8.0, "speed" to 3.5))),
        ) + CreativePresets.number("{battery.level}"),
    )
    val chargingDots = Scene(
        id = "builtin.charging.dots", name = "Dots", category = SceneCategory.CHARGING,
        description = "LEDs fill from the bottom behind the level",
        layers = listOf(Layer("dots", "Dots", widget(WidgetKind.DOT_FILL, "value" to "{battery.level}"), opacity = 0.6f)) + CreativePresets.number("{battery.level}"),
    )

    // ---- incoming call ------------------------------------------------------------------------

    val callIncoming = Scene(
        id = "builtin.call", name = "Ripple", category = SceneCategory.CALL,
        description = "Ripples behind the caller's name",
        layers = listOf(
            Layer("ripple", "Ripple", GeneratorSource(GeneratorKind.RIPPLE, params = mapOf("periodMs" to 1400.0, "rings" to 2.0)), opacity = 0.45f),
            Layer("name", "Caller", TextSource("{call.name:CALL}", mode = TextMode.AUTO, speed = 12f), blend = BlendMode.NORMAL),
        ),
    )
    val callShake = Scene(
        id = "builtin.call.shake", name = "Ringing phone", category = SceneCategory.CALL,
        description = "A handset rattling inside a spinning ring",
        layers = listOf(
            Layer("ring", "Ring", GeneratorSource(GeneratorKind.CHASE, params = mapOf("periodMs" to 1600.0, "segments" to 6.0, "duty" to 0.35, "dim" to 0.0)), opacity = 0.7f),
            Layer("phone", "Handset", FramesSource(rattle(HANDSET.shifted(3, 0)))),
        ),
    )
    val callPulse = Scene(
        id = "builtin.call.pulse", name = "Heartbeat", category = SceneCategory.CALL,
        description = "The ring beats while the name scrolls",
        layers = listOf(
            Layer("beat", "Beat", GeneratorSource(GeneratorKind.HEARTBEAT, params = mapOf("periodMs" to 1200.0, "ring" to 1.0))),
            Layer("name", "Caller", TextSource("{call.name:CALL}", mode = TextMode.MARQUEE, speed = 11f)),
        ),
    )
    val callBigName = Scene(
        id = "builtin.call.name", name = "Big name", category = SceneCategory.CALL,
        description = "The caller's name in large dot letters",
        layers = listOf(
            Layer("orbit", "Orbit", GeneratorSource(GeneratorKind.ORBIT, params = mapOf("periodMs" to 1100.0, "tail" to 6.0)), opacity = 0.5f),
            Layer("name", "Caller", TextSource("{call.name:CALL}", font = "5x7", mode = TextMode.MARQUEE, speed = 13f, y = 3)),
        ),
    )

    // ---- on a call ----------------------------------------------------------------------------

    /** A handset with sound waves rippling out of it, for the whole time a call is connected. */
    val callActive = Scene(
        id = "builtin.call.active", name = "Handset waves", category = SceneCategory.IN_CALL,
        description = "Sound waves rippling out of a handset",
        layers = listOf(Layer("waves", "Handset + waves", FramesSource(callWaves()))),
    )
    val callVoice = Scene(
        id = "builtin.call.voice", name = "Voice", category = SceneCategory.IN_CALL,
        description = "Soft bars moving like a voice",
        layers = listOf(Layer("voice", "Voice", GeneratorSource(GeneratorKind.EQUALIZER, seed = 5, params = mapOf("bars" to 5.0, "gap" to 1.0, "speed" to 0.7, "amp" to 0.55)))),
    )
    val callTimer = Scene(
        id = "builtin.call.timer", name = "Call timer", category = SceneCategory.IN_CALL,
        description = "Minutes and seconds since the call connected",
        layers = listOf(Layer("timer", "Timer", widget(WidgetKind.TIMER))),
    )
    val callCalm = Scene(
        id = "builtin.call.calm", name = "Calm", category = SceneCategory.IN_CALL,
        description = "A small handset with a slow orbit",
        layers = listOf(
            Layer("orbit", "Orbit", GeneratorSource(GeneratorKind.ORBIT, params = mapOf("periodMs" to 4000.0, "tail" to 7.0)), opacity = 0.8f),
            Layer("phone", "Handset", FramesSource(listOf(FrameData(HANDSET.shifted(3, 0).scaled(0.7).toBase64(), 1000)))),
        ),
    )

    // ---- camera -------------------------------------------------------------------------------

    val camera = Scene(
        id = "builtin.camera", name = "Rec dot", category = SceneCategory.CAMERA,
        description = "A softly breathing recording light",
        layers = listOf(Layer("dot", "Rec dot", FramesSource(breathing(DOT, periodMs = 1600, min = 0.2)))),
    )
    val cameraIris = Scene(
        id = "builtin.camera.iris", name = "Aperture", category = SceneCategory.CAMERA,
        description = "Six blades turning like a lens iris",
        layers = listOf(
            Layer("ring", "Ring", GeneratorSource(GeneratorKind.BREATHE, params = mapOf("ring" to 1.0, "min" to 40.0, "max" to 40.0))),
            Layer("iris", "Iris", GeneratorSource(GeneratorKind.SPIN, params = mapOf("periodMs" to 3000.0, "arms" to 6.0, "radius" to 5.2, "inner" to 1.6, "trail" to 0.7))),
        ),
    )
    val cameraViewfinder = Scene(
        id = "builtin.camera.viewfinder", name = "Viewfinder", category = SceneCategory.CAMERA,
        description = "Focus brackets snapping in on a centre dot",
        layers = listOf(Layer("finder", "Viewfinder", FramesSource(viewfinder()))),
    )
    val cameraRec = Scene(
        id = "builtin.camera.rec", name = "REC", category = SceneCategory.CAMERA,
        description = "Blinking dot over the word REC",
        layers = listOf(
            Layer("dot", "Dot", FramesSource(breathing(SMALL_DOT, periodMs = 1200, min = 0.0))),
            Layer("rec", "REC", TextSource("REC", mode = TextMode.STATIC, y = 6)),
        ),
    )

    // ---- music --------------------------------------------------------------------------------

    val music = Scene(
        id = "builtin.music", name = "Now playing", category = SceneCategory.MUSIC,
        description = "Song and artist scrolling inside an orbit",
        layers = listOf(
            Layer("orbit", "Orbit", GeneratorSource(GeneratorKind.ORBIT, params = mapOf("periodMs" to 2400.0, "tail" to 10.0))),
            Layer("title", "Title", TextSource("{media.title:MUSIC}  {media.artist}", mode = TextMode.MARQUEE, speed = 9f)),
        ),
    )
    val musicEq = Scene(
        id = "builtin.music.eq", name = "Equalizer", category = SceneCategory.MUSIC,
        description = "Bouncing mirrored bars",
        layers = listOf(Layer("eq", "Equalizer", GeneratorSource(GeneratorKind.EQUALIZER, seed = 1, params = mapOf("bars" to 6.0, "gap" to 1.0, "speed" to 1.3)))),
    )
    val musicVinyl = Scene(
        id = "builtin.music.vinyl", name = "Vinyl", category = SceneCategory.MUSIC,
        description = "A record spinning under the needle",
        layers = listOf(
            Layer("rim", "Rim", GeneratorSource(GeneratorKind.BREATHE, params = mapOf("ring" to 1.0, "min" to 60.0, "max" to 60.0))),
            Layer("arm", "Groove", GeneratorSource(GeneratorKind.SPIN, params = mapOf("periodMs" to 1800.0, "arms" to 2.0, "radius" to 5.4, "inner" to 1.5, "trail" to 1.1))),
            Layer("label", "Label", FramesSource(listOf(FrameData(SMALL_DOT.shifted(0, 4).toBase64(), 1000)))),
        ),
    )
    val musicPulse = Scene(
        id = "builtin.music.pulse", name = "Beat", category = SceneCategory.MUSIC,
        description = "Ripples on the beat",
        layers = listOf(
            Layer("glow", "Glow", GeneratorSource(GeneratorKind.HEARTBEAT, params = mapOf("periodMs" to 1000.0, "max" to 45.0))),
            Layer("ripple", "Ripple", GeneratorSource(GeneratorKind.RIPPLE, params = mapOf("periodMs" to 500.0, "width" to 1.4))),
        ),
    )
    val musicNote = Scene(
        id = "builtin.music.note", name = "Note", category = SceneCategory.MUSIC,
        description = "A bobbing note among sparkles",
        layers = listOf(
            Layer("sparkle", "Sparkle", GeneratorSource(GeneratorKind.SPARKLE, seed = 9, params = mapOf("density" to 0.06, "fadeMs" to 900.0)), opacity = 0.6f),
            Layer("note", "Note", FramesSource(bob(NOTE))),
        ),
    )

    // ---- live progress ------------------------------------------------------------------------

    /** Deliveries, rides, downloads: any ongoing notification with a determinate progress bar. */
    val progress = Scene(
        id = "builtin.progress", name = "Fill", category = SceneCategory.PROGRESS,
        description = "The disc fills up with the percent on top",
        layers = listOf(
            Layer("fill", "Fill", widget(WidgetKind.LEVEL_FILL, "value" to "{progress.percent}", "wave" to "true"), opacity = 0.35f),
            Layer("pct", "Percent", TextSource("{progress.percent}", mode = TextMode.STATIC, y = 4)),
        ),
    )
    val progressRing = Scene(
        id = "builtin.progress.ring", name = "Ring", category = SceneCategory.PROGRESS,
        description = "A ring around a big number",
        layers = listOf(
            Layer("ring", "Ring", widget(WidgetKind.PROGRESS_RING, "value" to "{progress.percent}", "dim" to "18", "sweep" to "true", "pulse" to "true"), opacity = 0.6f),
            Layer("pct", "Percent", widget(WidgetKind.BIG_VALUE, "value" to "{progress.percent}")),
        ),
    )
    val progressBar = Scene(
        id = "builtin.progress.bar", name = "Bar", category = SceneCategory.PROGRESS,
        description = "A loading bar under the number",
        layers = listOf(Layer("bar", "Bar", widget(WidgetKind.BAR, "value" to "{progress.percent}"))),
    )
    val progressDots = Scene(
        id = "builtin.progress.dots", name = "Dots", category = SceneCategory.PROGRESS,
        description = "LEDs light up one by one",
        layers = listOf(Layer("dots", "Dots", widget(WidgetKind.DOT_FILL, "value" to "{progress.percent}"))),
    )

    // ---- notification (overlay, played a couple of times) --------------------------------------

    val notification = Scene(
        id = "builtin.notification", name = "Ping", category = SceneCategory.NOTIFICATION, cycleMs = 1_200,
        description = "A double ripple from the centre",
        layers = listOf(Layer("ripple", "Ripple", GeneratorSource(GeneratorKind.RIPPLE, params = mapOf("periodMs" to 1200.0, "rings" to 2.0)))),
    )
    val notificationFlash = Scene(
        id = "builtin.notification.flash", name = "Flash", category = SceneCategory.NOTIFICATION, cycleMs = 600,
        description = "The whole matrix blinks",
        layers = listOf(Layer("flash", "Flash", GeneratorSource(GeneratorKind.BREATHE, params = mapOf("periodMs" to 600.0)))),
    )
    val notificationBell = Scene(
        id = "builtin.notification.bell", name = "Bell", category = SceneCategory.NOTIFICATION,
        description = "A ringing bell",
        layers = listOf(Layer("bell", "Bell", FramesSource(rattle(BELL, restMs = 300)))),
    )
    val notificationBurst = Scene(
        id = "builtin.notification.burst", name = "Burst", category = SceneCategory.NOTIFICATION, cycleMs = 900,
        description = "Spokes shooting out from the centre",
        layers = listOf(Layer("burst", "Burst", GeneratorSource(GeneratorKind.BURST, params = mapOf("periodMs" to 900.0)))),
    )
    val notificationChase = Scene(
        id = "builtin.notification.chase", name = "Chase", category = SceneCategory.NOTIFICATION, cycleMs = 700,
        description = "A comet racing round the edge",
        layers = listOf(Layer("comet", "Comet", GeneratorSource(GeneratorKind.ORBIT, params = mapOf("periodMs" to 700.0, "tail" to 12.0)))),
    )

    val scenes: List<Scene> = listOf(
        clock, clockSeconds, clockAnalog, clockRing, clockTicker,
        charging, chargingLiquid, chargingBolt, chargingBubbles, chargingDots,
        callIncoming, callShake, callPulse, callBigName,
        callActive, callVoice, callTimer, callCalm,
        camera, cameraIris, cameraViewfinder, cameraRec,
        music, musicEq, musicVinyl, musicPulse, musicNote,
        progress, progressRing, progressBar, progressDots,
        notification, notificationFlash, notificationBell, notificationBurst, notificationChase,
    ).plus(MorePresets.scenes).plus(CreativePresets.scenes).plus(LayeredPresets.scenes).plus(EventPresets.scenes).plus(DeliveryPresets.scenes).plus(PowerPresets.scenes).plus(ChargePresets.scenes).plus(IdlePresets.scenes).map(LayerParts::expand)
        // Drawn as whole pictures: their dots are shades and their frames change shape, so there are no parts to take apart.
        .plus(SignalPresets.scenes).plus(PortraitPresets.scenes)

    val defaultProfile = Profile(
        id = "builtin.profile.default",
        name = "Everyday",
        idleSceneId = clock.id,
        rules = listOf(
            Rule("builtin.rule.call", "Incoming call", WhileContext(ContextKey.CALL_RINGING), RuleAction(callIncoming.id)),
            Rule("builtin.rule.call.active", "On a call", WhileContext(ContextKey.CALL_ACTIVE), RuleAction(callActive.id)),
            Rule("builtin.rule.alarm", "Alarm ringing", WhileContext(ContextKey.ALARM_RINGING), RuleAction(MorePresets.alarmBell.id)),
            // Like Nothing's own: up while the buttons are pressed, following the level live, gone a moment after.
            Rule("builtin.rule.volume.live", "Volume", WhileContext(ContextKey.VOLUME_CHANGING), RuleAction("builtin.volume.fill", transition = Transition.CUT)),
            Rule("builtin.rule.qr", "Scanning a code", WhileContext(ContextKey.QR_SCANNING), RuleAction("builtin.qr.scan")),
            // One-shots: play once, take over briefly, then whatever was showing comes back.
            oneShot("missed", "Missed call", EventKey.CALL_MISSED, MorePresets.missedCall.id),
            oneShot("call.ended", "Call ended", EventKey.CALL_ENDED, "builtin.ended.hangup"),
            oneShot("bt.paired", "Bluetooth paired", EventKey.BLUETOOTH_PAIRED, MorePresets.btPaired.id),
            oneShot("bt.failed", "Bluetooth pairing failed", EventKey.BLUETOOTH_PAIR_FAILED, MorePresets.btFailed.id),
            oneShot("bt.connected", "Bluetooth connected", EventKey.BLUETOOTH_CONNECTED, MorePresets.btConnected.id, cooldownMs = 10_000),
            oneShot("bt.disconnected", "Bluetooth disconnected", EventKey.BLUETOOTH_DISCONNECTED, MorePresets.btGone.id, cooldownMs = 10_000),
            oneShot("wifi.connected", "Wi-Fi connected", EventKey.WIFI_CONNECTED, MorePresets.wifiConnected.id, cooldownMs = 10_000),
            oneShot("wifi.failed", "Wi-Fi failed", EventKey.WIFI_FAILED, MorePresets.wifiFailed.id),
            oneShot("wifi.disconnected", "Wi-Fi disconnected", EventKey.WIFI_DISCONNECTED, MorePresets.wifiLost.id, cooldownMs = 10_000),
            oneShot("charger.in", "Charger connected", EventKey.CHARGER_CONNECTED, MorePresets.plugIn.id),
            oneShot("charger.out", "Charger disconnected", EventKey.CHARGER_DISCONNECTED, MorePresets.unplug.id),
            oneShot("battery.full", "Battery full", EventKey.BATTERY_FULL, MorePresets.batteryFull.id),
            oneShot("battery.low", "Battery low", EventKey.BATTERY_LOW, MorePresets.batteryLow.id),
            oneShot("headphones.in", "Earphones connected", EventKey.HEADPHONES_CONNECTED, "builtin.earphones.in"),
            oneShot("headphones.out", "Earphones disconnected", EventKey.HEADPHONES_DISCONNECTED, "builtin.earphones.out"),
            oneShot("download.done", "Download finished", EventKey.PROGRESS_DONE, MorePresets.downloadDone.id),
            oneShot("silent", "Silent mode on", EventKey.SILENT_ON, MorePresets.silent.id),
            oneShot("dnd", "Do Not Disturb on", EventKey.DND_ON, MorePresets.dnd.id),
            oneShot("airplane", "Airplane mode on", EventKey.AIRPLANE_ON, MorePresets.airplane.id),
            oneShot("silent.off", "Ringer back on", EventKey.SILENT_OFF, "builtin.sound.on"),
            oneShot("dnd.off", "Do Not Disturb off", EventKey.DND_OFF, "builtin.dnd.off"),
            oneShot("airplane.off", "Airplane mode off", EventKey.AIRPLANE_OFF, "builtin.airplane.back"),
            oneShot("photo", "Photo taken", EventKey.PHOTO_TAKEN, EventPresets.photoDeck.first(), cooldownMs = 0).let {
                it.copy(action = it.action.copy(shuffle = Shuffle(EventPresets.photoDeck, Shuffle.EVERY_TIME)))
            },
            oneShot("video.saved", "Video saved", EventKey.VIDEO_SAVED, "builtin.video.saved"),
            oneShot("video.started", "Filming started", EventKey.VIDEO_STARTED, "builtin.video.start", enabled = false),
            oneShot("image", "Screenshot or saved picture", EventKey.IMAGE_SAVED, "builtin.screenshot"),
            oneShot("torch.on", "Flashlight on", EventKey.TORCH_ON, "builtin.torch.on"),
            oneShot("torch.off", "Flashlight off", EventKey.TORCH_OFF, "builtin.torch.off"),
            oneShot("dark.on", "Dark theme on", EventKey.DARK_ON, "builtin.dark.on"),
            oneShot("dark.off", "Light theme on", EventKey.DARK_OFF, "builtin.light.on"),
            oneShot("vibrate", "Vibrate on", EventKey.VIBRATE_ON, "builtin.vibrate.on"),
            oneShot("saver.on", "Battery saver on", EventKey.POWER_SAVER_ON, "builtin.saver.on"),
            oneShot("saver.off", "Battery saver off", EventKey.POWER_SAVER_OFF, "builtin.saver.off"),
            oneShot("location.on", "Location on", EventKey.LOCATION_ON, "builtin.location.on", enabled = false),
            oneShot("location.off", "Location off", EventKey.LOCATION_OFF, "builtin.location.off", enabled = false),
            oneShot("alarm.stopped", "Alarm stopped", EventKey.ALARM_STOPPED, "builtin.alarm.stopped"),
            oneShot("screenrec.ended", "Screen recording saved", EventKey.SCREEN_RECORDING_ENDED, "builtin.video.reel"),
            oneShot("locked", "Locked", EventKey.LOCKED, "builtin.lock.snap", enabled = false),
            oneShot("unlocked", "Unlocked", EventKey.UNLOCKED, MorePresets.unlocked.id, enabled = false),
            Rule(
                "builtin.rule.notification", "Notification ping", OnEvent(EventKey.NOTIFICATION),
                RuleAction(notification.id, mode = DisplayMode.OVERLAY, duration = DurationPolicy.Loops(2), cooldownMs = 3_000),
            ),
            // Loops while something is going on. Filming and scanning are kinds of camera use, so they come first.
            Rule("builtin.rule.video", "Filming", WhileContext(ContextKey.VIDEO_RECORDING), RuleAction("builtin.video.roll")),
            Rule("builtin.rule.camera", "Camera in use", WhileContext(ContextKey.CAMERA_IN_USE), RuleAction(camera.id, minDisplayMs = 1_000)),
            Rule("builtin.rule.screenrec", "Screen recording", WhileContext(ContextKey.SCREEN_RECORDING), RuleAction("builtin.screenrec.dot")),
            Rule("builtin.rule.bt.pairing", "Bluetooth pairing", WhileContext(ContextKey.BLUETOOTH_PAIRING), RuleAction(MorePresets.linking.id)),
            Rule("builtin.rule.bt.scanning", "Bluetooth scanning", WhileContext(ContextKey.BLUETOOTH_SCANNING), RuleAction(MorePresets.btScan.id)),
            Rule("builtin.rule.wifi.connecting", "Wi-Fi connecting", WhileContext(ContextKey.WIFI_CONNECTING), RuleAction(MorePresets.wifiScan.id)),
            Rule("builtin.rule.timer", "Timer running", WhileContext(ContextKey.TIMER_RUNNING), RuleAction(MorePresets.timerHourglass.id)),
            Rule("builtin.rule.nav", "Navigating", WhileContext(ContextKey.NAVIGATING), RuleAction(MorePresets.navArrow.id)),
            Rule("builtin.rule.mic", "Microphone in use", WhileContext(ContextKey.MIC_IN_USE), RuleAction(MorePresets.recMic.id)),
            // Charging lasts hours, so it ranks below the shorter-lived things you want to see.
            Rule("builtin.rule.progress", "Live progress", WhileContext(ContextKey.LIVE_PROGRESS), RuleAction(progress.id)),
            Rule("builtin.rule.music", "Music", WhileContext(ContextKey.MEDIA_PLAYING), RuleAction(music.id)),
            Rule("builtin.rule.charging", "Charging", WhileContext(ContextKey.CHARGING), RuleAction(charging.id)),
        ),
    )

    private fun oneShot(id: String, name: String, event: EventKey, sceneId: String, cooldownMs: Long = 2_000, enabled: Boolean = true) =
        Rule("builtin.rule.$id", name, OnEvent(event), RuleAction(sceneId, duration = DurationPolicy.Loops(1), cooldownMs = cooldownMs), enabled = enabled)

    /**
     * Rule id orders of earlier shipped versions of [defaultProfile]. A profile still exactly in one
     * of these orders (with unedited rules) is untouched by the user and is upgraded wholesale.
     */
    val previousDefaultRuleOrders: List<List<String>> = listOf(
        listOf("builtin.rule.call", "builtin.rule.camera", "builtin.rule.notification", "builtin.rule.charging", "builtin.rule.music"),
        listOf("builtin.rule.call", "builtin.rule.call.active", "builtin.rule.camera", "builtin.rule.notification", "builtin.rule.charging", "builtin.rule.music"),
        listOf(
            "builtin.rule.call", "builtin.rule.call.active", "builtin.rule.camera", "builtin.rule.notification",
            "builtin.rule.progress", "builtin.rule.music", "builtin.rule.charging",
        ),
    )

    fun isBuiltIn(id: String): Boolean = id.startsWith("builtin.")

    private fun Frame.shifted(dx: Int, dy: Int): Frame {
        val out = MutableFrame()
        for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) out[x + dx, y + dy] = this[x, y]
        return out.toFrame()
    }

    private fun Frame.scaled(k: Double): Frame = Frame.of(IntArray(MatrixSpec.CELLS) { (this[it] * k).toInt() })

    private fun widget(kind: WidgetKind, vararg params: Pair<String, String>) = WidgetSource(kind, params.toMap())

    /** Smooth fade in and out of [frame] as frames (min..1 of full brightness). */
    private fun breathing(frame: Frame, periodMs: Int, min: Double, steps: Int = 16): List<FrameData> =
        (0 until steps).map { i ->
            val phase = 0.5 - 0.5 * kotlin.math.cos(2 * Math.PI * i / steps)
            FrameData(frame.scaled(min + (1 - min) * phase).toBase64(), periodMs / steps)
        }

    /** Quick left-right shake, then a rest: a ringing phone or bell. */
    private fun rattle(frame: Frame, restMs: Int = 500): List<FrameData> {
        val shakes = listOf(-1, 1, -1, 1, -1, 1, 0).map { FrameData(frame.shifted(it, 0).toBase64(), 60) }
        return shakes + FrameData(frame.toBase64(), restMs)
    }

    /** Gentle up-and-down bob. */
    private fun bob(frame: Frame): List<FrameData> =
        listOf(0, -1, -1, 0, 1, 1).map { FrameData(frame.shifted(0, it).toBase64(), 220) }

    private fun viewfinder(): List<FrameData> {
        val wide = art(
            "", ".###.....###.", ".#.........#.", ".#.........#.", "", "", "", "", "", ".#.........#.", ".#.........#.", ".###.....###.",
        )
        val tight = art(
            "", "", "..###...###", "..#.......#", "..#.......#", "", "......#", "", "..#.......#", "..#.......#", "..###...###",
        )
        return listOf(FrameData(wide.toBase64(), 700), FrameData(tight.toBase64(), 900))
    }

    private fun callWaves(): List<FrameData> {
        val arcs = listOf(
            listOf(6 to 5, 7 to 6, 6 to 7),
            listOf(8 to 4, 9 to 5, 9 to 6, 9 to 7, 8 to 8),
            listOf(10 to 3, 11 to 4, 11 to 5, 11 to 6, 11 to 7, 11 to 8, 10 to 9),
        )
        // Frame k: arc k is the bright wave front, the arcs it already passed fade behind it.
        return (0..arcs.size).map { front ->
            val f = HANDSET.toMutable()
            arcs.forEachIndexed { i, arc ->
                val v = when {
                    i == front - 1 -> 255
                    i < front - 1 -> 70
                    else -> 0
                }
                arc.forEach { (x, y) -> f[x, y] = v }
            }
            FrameData(f.toFrame().toBase64(), if (front == arcs.size) 500 else 300)
        }
    }
}
