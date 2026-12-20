package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Art.shifted
import dev.glypher.core.render.Kit.at
import dev.glypher.core.render.Kit.enter
import dev.glypher.core.render.Kit.exit
import dev.glypher.core.render.Kit.fx
import dev.glypher.core.render.Kit.path

/**
 * Looks for "something is going on" loops (scanning, pairing, alarms, navigation, recording)
 * and one-shots for things that just happened (connected, failed, battery low…).
 */
object MorePresets {

    private fun frames(list: List<FrameData>, once: Boolean = false) =
        FramesSource(list, if (once) LoopMode.ONCE else LoopMode.LOOP)

    private fun scene(id: String, name: String, category: SceneCategory, description: String, vararg layers: Layer, cycleMs: Long? = null) =
        Scene("builtin.$id", name, layers.toList(), cycleMs = cycleMs, category = category, description = description)

    private fun gen(kind: GeneratorKind, vararg p: Pair<String, Double>, seed: Long = 0) = GeneratorSource(kind, seed, p.toMap())

    private fun still(frame: Frame) = FramesSource(listOf(fd(frame, 1000)))

    // ---- searching: scanning, pairing, connecting ---------------------------------------------

    val btScan = scene(
        "search.bluetooth", "Bluetooth pulse", SceneCategory.SEARCHING, "The Bluetooth rune breathing inside slow ripples",
        Layer("ripple", "Ripple", gen(GeneratorKind.RIPPLE, "periodMs" to 1800.0, "width" to 1.0), opacity = 0.35f),
        Layer("rune", "Rune", frames(Art.breathing(Art.BLUETOOTH, 1600, 0.35))),
    )
    val radar = scene(
        "search.radar", "Radar", SceneCategory.SEARCHING, "A sweeping beam that finds the odd blip",
        Layer("rim", "Rim", gen(GeneratorKind.BREATHE, "ring" to 1.0, "min" to 30.0, "max" to 30.0)),
        Layer("beam", "Beam", gen(GeneratorKind.SPIN, "periodMs" to 1800.0, "trail" to 2.4)),
        Layer("blips", "Blips", gen(GeneratorKind.SPARKLE, "density" to 0.03, "fadeMs" to 1200.0, seed = 4)),
    )
    val searchingDots = scene(
        "search.dots", "Searching dots", SceneCategory.SEARCHING, "Three dots, one after another",
        Layer("dots", "Dots", frames(Art.searchingDots())),
    )
    val spinner = scene(
        "search.spinner", "Spinner", SceneCategory.SEARCHING, "A loading arc chasing round the edge",
        Layer("arc", "Arc", gen(GeneratorKind.SPIN, "periodMs" to 900.0, "inner" to 4.6, "trail" to 2.6)),
    )
    val linking = scene(
        "search.linking", "Linking", SceneCategory.SEARCHING, "Two dots reaching for each other",
        Layer("dots", "Dots", frames(Art.link().take(5) + Art.link().take(5).reversed())),
    )
    val wifiScan = scene(
        "search.wifi", "Wi-Fi arcs", SceneCategory.SEARCHING, "Wi-Fi arcs filling up, again and again",
        Layer("arcs", "Arcs", frames(Art.wifiFill())),
    )

    // ---- alarm and timer ----------------------------------------------------------------------

    val alarmBell = scene(
        "alarm.bell", "Ringing bell", SceneCategory.ALARM, "A bell that won't stop ringing",
        Layer("bell", "Bell", frames(Art.rattle(Art.BELL, restMs = 140))),
    )
    val alarmTime = scene(
        "alarm.time", "Flashing time", SceneCategory.ALARM, "The time, flashing like a bedside clock",
        Layer(
            "clock", "Clock", WidgetSource(WidgetKind.CLOCK_STACKED, mapOf("transition" to "none")),
            keyframes = listOf(Keyframe(0, opacity = 1f), Keyframe(500, opacity = 1f), Keyframe(560, opacity = 0.12f), Keyframe(940, opacity = 0.12f), Keyframe(1000, opacity = 1f)),
        ),
    )
    val alarmSunrise = scene(
        "alarm.sunrise", "Sunrise", SceneCategory.ALARM, "A sun climbing over the horizon",
        Layer("sun", "Sun", frames(Art.sunrise())),
    )
    val alarmSiren = scene(
        "alarm.siren", "Siren", SceneCategory.ALARM, "Spinning beams and a beating ring",
        Layer("beat", "Beat", gen(GeneratorKind.HEARTBEAT, "periodMs" to 900.0, "ring" to 1.0)),
        Layer("beams", "Beams", gen(GeneratorKind.SPIN, "periodMs" to 700.0, "arms" to 2.0, "trail" to 1.2)),
    )
    val timerHourglass = scene(
        "timer.hourglass", "Hourglass", SceneCategory.TIMER, "Sand running through an hourglass",
        Layer("glass", "Hourglass", frames(Art.hourglass())),
    )
    val timerTick = scene(
        "timer.tick", "Ticking ring", SceneCategory.TIMER, "A tick round the edge every second",
        Layer("rim", "Rim", gen(GeneratorKind.BREATHE, "ring" to 1.0, "min" to 25.0, "max" to 25.0)),
        Layer("tick", "Tick", gen(GeneratorKind.ORBIT, "periodMs" to 60_000.0, "tail" to 3.0)),
        Layer("pulse", "Pulse", frames(Art.breathing(Art.cells(6 to 6, 5 to 6, 7 to 6, 6 to 5, 6 to 7), 1000, 0.1))),
    )
    val timerPulse = scene(
        "timer.pulse", "Heartbeat", SceneCategory.TIMER, "A calm pulse while the timer runs",
        Layer("beat", "Beat", gen(GeneratorKind.HEARTBEAT, "periodMs" to 1000.0, "max" to 140.0)),
    )

    // ---- navigation and recording -------------------------------------------------------------

    val navArrow = scene(
        "nav.arrow", "Arrow", SceneCategory.NAVIGATION, "A navigation arrow nudging forward",
        Layer("arrow", "Arrow", frames(Art.bob(Art.ARROW.shifted(0, 1), 180))),
    )
    val navChevrons = scene(
        "nav.chevrons", "Road ahead", SceneCategory.NAVIGATION, "Chevrons streaming up the road",
        Layer("chevrons", "Chevrons", frames(Art.chevrons())),
    )
    val navCompass = scene(
        "nav.compass", "Compass", SceneCategory.NAVIGATION, "A slowly turning compass needle",
        Layer("rim", "Rim", gen(GeneratorKind.BREATHE, "ring" to 1.0, "min" to 50.0, "max" to 50.0)),
        Layer("needle", "Needle", gen(GeneratorKind.SPIN, "periodMs" to 6000.0, "radius" to 5.0, "trail" to 0.35)),
        Layer("hub", "Hub", still(Art.cells(6 to 6))),
    )
    val recMic = scene(
        "rec.mic", "Mic", SceneCategory.RECORDING, "A microphone with sound rippling out",
        Layer("ripple", "Ripple", gen(GeneratorKind.RIPPLE, "periodMs" to 1400.0), opacity = 0.3f),
        Layer("mic", "Mic", still(Art.MIC)),
    )
    val recVoice = scene(
        "rec.voice", "Waveform", SceneCategory.RECORDING, "A live-looking voice waveform",
        Layer("wave", "Wave", gen(GeneratorKind.EQUALIZER, "bars" to 11.0, "gap" to 0.0, "speed" to 1.6, "amp" to 0.8, seed = 12)),
    )
    val recDot = scene(
        "rec.dot", "On air", SceneCategory.RECORDING, "A recording light inside a dim ring",
        Layer("rim", "Rim", gen(GeneratorKind.BREATHE, "ring" to 1.0, "min" to 35.0, "max" to 35.0)),
        Layer("dot", "Dot", frames(Art.breathing(Art.cells(5 to 5, 6 to 5, 7 to 5, 5 to 6, 6 to 6, 7 to 6, 5 to 7, 6 to 7, 7 to 7), 1300, 0.15))),
    )

    // ---- one-shots: every one a stack of layers -------------------------------------------------

    private fun oneShot(id: String, name: String, c: SceneCategory, about: String, len: Long, vararg layers: Layer, tags: String = "") =
        Kit.look(id, name, c, about, *layers, len = len, tags = tags)

    /** A ring bursts out of the centre, the icon lands on it, then leaves. */
    private fun pop(name: String, icon: Frame, len: Long) = arrayOf(
        Kit.gen("Burst", GeneratorKind.RIPPLE, "periodMs" to 500, "width" to 1.2).at(0, 420),
        Kit.icon(name, icon).at(240, len).enter(Transition.FADE, 200).exit(Transition.FADE, 270),
    )

    val check = oneShot("success.check", "Check", SceneCategory.SUCCESS, "A tick drawn in one stroke, then a flash", 1500,
        Kit.stroke("Tick", Art.CHECK_PATH).exit(Transition.FADE, 270), Kit.flashRing(290))
    val ringDone = oneShot("success.ring", "Ring complete", SceneCategory.SUCCESS, "The ring closes and the disc flashes", 1250,
        Kit.icon("Ring", Art.ring()).enter(Transition.SWEEP, 450).exit(Transition.FADE, 270), Kit.icon("Disc", Art.disc(110)).at(450, 620).exit(Transition.FADE, 120))
    val btPaired = oneShot("success.bluetooth", "Paired", SceneCategory.SUCCESS, "Bluetooth rune, then a tick", 2300,
        *pop("Rune", Art.BLUETOOTH, 1050), Kit.stroke("Tick", Art.CHECK_PATH).at(1100, 2300).exit(Transition.FADE, 270), Kit.flashRing(1390), tags = "bluetooth paired")
    val sparkle = oneShot("success.sparkle", "Sparkle", SceneCategory.SUCCESS, "Spokes and sparkles bursting out", 1400,
        Kit.gen("Burst", GeneratorKind.BURST, "periodMs" to 900).at(0, 900),
        Kit.gen("Sparkle", GeneratorKind.SPARKLE, "density" to 0.25, "fadeMs" to 500, seed = 7).at(300, 1400).exit(Transition.DISSOLVE, 400))
    val unlocked = oneShot("success.unlock", "Unlock", SceneCategory.SUCCESS, "The padlock springs open", 1300,
        Kit.icon("Closed", Art.LOCK).at(0, 350), Kit.icon("Open", Art.LOCK_OPEN).at(350, 1300).exit(Transition.FADE, 270), tags = "unlock")
    val batteryFull = oneShot("success.battery", "Battery full", SceneCategory.SUCCESS, "The battery fills up and flashes", 1900,
        Kit.icon("Shell", Art.BATTERY_SHELL).exit(Transition.FADE, 270),
        Kit.icon("Charge", Art.cells(*(2..8).flatMap { x -> (5..7).map { x to it } }.toTypedArray())).enter(Transition.PUSH_RIGHT, 560).exit(Transition.FADE, 270).fx(EffectKind.BLINK, 0.7f, 420), tags = "full battery")
    val downloadDone = oneShot("success.download", "Download done", SceneCategory.SUCCESS, "An arrow drops into the tray", 1400,
        Kit.icon("Arrow", Art.cells(6 to 1, 6 to 2, 6 to 3, 6 to 4, 6 to 5, 4 to 5, 8 to 5, 5 to 6, 6 to 6, 7 to 6, 6 to 7)).enter(Transition.BOUNCE, 420).exit(Transition.FADE, 270),
        Kit.icon("Tray", Art.cells(2 to 9, 10 to 9, *(2..10).map { it to 10 }.toTypedArray())).exit(Transition.FADE, 270), Kit.flashRing(300), tags = "download")

    private val CROSS_A = (3..9).map { it to it }
    private val CROSS_B = (3..9).map { 12 - it to it }
    private fun crossOut(start: Long, end: Long, shake: Boolean = false) = listOf(
        Kit.stroke("Stroke one", CROSS_A, thick = false), Kit.stroke("Stroke two", CROSS_B, thick = false),
    ).mapIndexed { i, l -> l.at(start + i * 250L, end).exit(Transition.FADE, 270).let { if (shake) it.fx(EffectKind.SHAKE, 0.4f, 900) else it } }.toTypedArray()

    val cross = oneShot("fail.cross", "Cross", SceneCategory.FAILURE, "An X drawn, then a shake", 1500, *crossOut(0, 1500, shake = true))
    val shakeNo = oneShot("fail.shake", "Shake", SceneCategory.FAILURE, "A ring shaking its head", 1200,
        Kit.icon("Ring", Art.ring()).enter(Transition.FADE, 120).exit(Transition.FADE, 270).fx(EffectKind.SHAKE, 0.5f, 800))
    val blinkFail = oneShot("fail.blink", "Blink", SceneCategory.FAILURE, "Three quick blinks of the whole matrix", 900, Kit.icon("Disc", Art.disc(160)).fx(EffectKind.BLINK, 1f, 300))
    val fizzle = oneShot("fail.fizzle", "Fizzle", SceneCategory.FAILURE, "The matrix crumbles away", 700, Kit.icon("Disc", Art.disc(190)).exit(Transition.DISSOLVE, 620))
    val btFailed = oneShot("fail.bluetooth", "Bluetooth failed", SceneCategory.FAILURE, "The Bluetooth rune shakes, then crumbles", 1300,
        Kit.icon("Rune", Art.BLUETOOTH).enter(Transition.FADE, 120).exit(Transition.DISSOLVE, 500).fx(EffectKind.SHAKE, 0.5f, 900), tags = "bluetooth")
    val wifiFailed = oneShot("fail.wifi", "Wi-Fi failed", SceneCategory.FAILURE, "Wi-Fi flickers and gives up", 1900,
        Kit.icon("Flicker", Art.WIFI).at(0, 560).fx(EffectKind.BLINK, 1f, 280), Kit.icon("Wi-Fi", Art.WIFI, opacity = 0.2f).at(560, 1900).exit(Transition.FADE, 270), *crossOut(560, 1900), tags = "wifi")

    val link = oneShot("connect.link", "Link", SceneCategory.CONNECTED, "Two dots meet and merge", 1300,
        Kit.icon("Left", Art.cells(5 to 6, 5 to 7, 4 to 6, 4 to 7)).path(Keyframe(0, -3, 0), Keyframe(320, 0, 0)).copy(loop = false).exit(Transition.FADE, 270),
        Kit.icon("Right", Art.cells(7 to 6, 7 to 7, 6 to 6, 6 to 7)).path(Keyframe(0, 4, 0), Keyframe(320, 0, 0)).copy(loop = false).exit(Transition.FADE, 270),
        Kit.gen("Shock", GeneratorKind.RIPPLE, "periodMs" to 600).at(320, 820))
    val expand = oneShot("connect.expand", "Expand", SceneCategory.CONNECTED, "Rings spread out from the centre", 900,
        Kit.gen("Ring", GeneratorKind.RIPPLE, "periodMs" to 520).at(0, 520), Kit.icon("Glow", Art.disc(70)).at(430, 900).exit(Transition.FADE, 420))
    val btConnected = oneShot("connect.bluetooth", "Bluetooth", SceneCategory.CONNECTED, "The Bluetooth rune pops in", 1500, *pop("Rune", Art.BLUETOOTH, 1500), tags = "bluetooth")
    val wifiConnected = oneShot("connect.wifi", "Wi-Fi", SceneCategory.CONNECTED, "Wi-Fi arcs fill up and stay", 1650,
        *Art.WIFI_ARCS.mapIndexed { i, a -> Kit.icon("Arc ${i + 1}", a).at(i * 170L, 1650).enter(Transition.FADE, 120).exit(Transition.FADE, 270) }.toTypedArray(), Kit.flashRing(620), tags = "wifi")
    val plugIn = oneShot("connect.plug", "Plug in", SceneCategory.CONNECTED, "A plug slides into place", 1500,
        Kit.icon("Plug", Art.PLUG).enter(Transition.PUSH_UP, 360).exit(Transition.FADE, 270), Kit.flashRing(340), tags = "charger")
    val headphonesIn = oneShot("connect.headphones", "Headphones", SceneCategory.CONNECTED, "Headphones drop on", 1500,
        Kit.icon("Headphones", Art.HEADPHONES).enter(Transition.BOUNCE, 450).exit(Transition.FADE, 270), Kit.flashRing(380), tags = "earphones")

    val unlink = oneShot("disconnect.unlink", "Unlink", SceneCategory.DISCONNECTED, "One dot splits and drifts apart", 1000,
        Kit.icon("Left", Art.cells(5 to 6, 5 to 7, 4 to 6, 4 to 7)).path(Keyframe(0), Keyframe(350), Keyframe(800, -4, 0, 0f)).copy(loop = false),
        Kit.icon("Right", Art.cells(7 to 6, 7 to 7, 6 to 6, 6 to 7)).path(Keyframe(0), Keyframe(350), Keyframe(800, 5, 0, 0f)).copy(loop = false))
    val collapse = oneShot("disconnect.collapse", "Collapse", SceneCategory.DISCONNECTED, "Rings fall in to a point", 800,
        Layer("anim", "Collapse", frames(Art.collapse(), once = true)))
    val btGone = oneShot("disconnect.bluetooth", "Bluetooth off", SceneCategory.DISCONNECTED, "The Bluetooth rune fades out", 1100, Kit.icon("Rune", Art.BLUETOOTH).exit(Transition.FADE, 600), tags = "bluetooth")
    val wifiLost = oneShot("disconnect.wifi", "Wi-Fi lost", SceneCategory.DISCONNECTED, "Wi-Fi arcs drain away", 1300,
        Kit.icon("Shadow", Art.WIFI, opacity = 0.12f).exit(Transition.FADE, 200),
        *Art.WIFI_ARCS.mapIndexed { i, a -> Kit.icon("Arc ${i + 1}", a).at(0, 1000 - i * 180L).exit(Transition.FADE, 120) }.toTypedArray(), tags = "wifi")
    val unplug = oneShot("disconnect.plug", "Unplug", SceneCategory.DISCONNECTED, "The plug slides out", 1000, Kit.icon("Plug", Art.PLUG).exit(Transition.PUSH_DOWN, 420), tags = "charger")
    val headphonesOut = oneShot("disconnect.headphones", "Headphones off", SceneCategory.DISCONNECTED, "Headphones lift away", 1000, Kit.icon("Headphones", Art.HEADPHONES).exit(Transition.PUSH_UP, 420), tags = "earphones")

    val batteryLow = oneShot("alert.battery", "Battery low", SceneCategory.ALERT, "An almost empty battery blinking", 2000,
        Kit.icon("Shell", Art.BATTERY_SHELL).exit(Transition.FADE, 270), Kit.icon("Last drop", Art.cells(2 to 5, 2 to 6, 2 to 7)).exit(Transition.FADE, 270).fx(EffectKind.BLINK, 1f, 500), tags = "low battery")
    val exclaim = oneShot("alert.exclaim", "Heads-up", SceneCategory.ALERT, "An exclamation mark blinking", 1400, Kit.icon("Mark", Art.EXCLAIM).fx(EffectKind.BLINK, 1f, 450).exit(Transition.FADE, 200))
    val missedCall = oneShot("alert.missed", "Missed call", SceneCategory.ALERT, "A phone with a blinking dot", 2000,
        Kit.icon("Phone", Icons.PHONE).enter(Transition.FADE, 120).exit(Transition.FADE, 270),
        Kit.icon("Dot", Art.cells(9 to 2, 10 to 2, 9 to 3, 10 to 3)).fx(EffectKind.BLINK, 1f, 480).exit(Transition.FADE, 270), tags = "missed")
    val silent = oneShot("alert.silent", "Silent", SceneCategory.ALERT, "A bell with a line through it", 1500, *pop("Bell", Art.BELL_SLASH, 1500), tags = "silent")
    val dnd = oneShot("alert.dnd", "Do Not Disturb", SceneCategory.ALERT, "A crescent moon rising", 1500,
        Kit.icon("Moon", Art.MOON).enter(Transition.PUSH_UP, 500).exit(Transition.FADE, 270), tags = "dnd")
    val airplane = oneShot("alert.airplane", "Airplane", SceneCategory.ALERT, "A plane flying across the matrix", 1100,
        Kit.icon("Plane", Art.PLANE).path(Keyframe(0, 0, 11), Keyframe(1050, 0, -12)).copy(loop = false), tags = "airplane")

    val scenes: List<Scene> = listOf(
        btScan, radar, searchingDots, spinner, linking, wifiScan,
        alarmBell, alarmTime, alarmSunrise, alarmSiren,
        timerHourglass, timerTick, timerPulse,
        navArrow, navChevrons, navCompass,
        recMic, recVoice, recDot,
        check, ringDone, btPaired, sparkle, unlocked, batteryFull, downloadDone,
        cross, shakeNo, blinkFail, fizzle, btFailed, wifiFailed,
        link, expand, btConnected, wifiConnected, plugIn, headphonesIn,
        unlink, collapse, btGone, wifiLost, unplug, headphonesOut,
        batteryLow, exclaim, missedCall, silent, dnd, airplane,
    )
}
