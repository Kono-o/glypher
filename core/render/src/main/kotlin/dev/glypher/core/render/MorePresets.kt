package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Art.plus
import dev.glypher.core.render.Art.scaled
import dev.glypher.core.render.Art.shifted

/**
 * Looks for "something is going on" loops (scanning, pairing, alarms, navigation, recording)
 * and one-shots for things that just happened (connected, failed, battery low…).
 */
object MorePresets {

    private fun frames(list: List<FrameData>, once: Boolean = false) =
        FramesSource(list, if (once) LoopMode.ONCE else LoopMode.LOOP)

    private fun scene(id: String, name: String, category: SceneCategory, description: String, vararg layers: Layer, cycleMs: Long? = null) =
        Scene("builtin.$id", name, layers.toList(), cycleMs = cycleMs, category = category, description = description)

    /** One-shot made of frames: plays once and its cycle is the frames' total length. */
    private fun oneShot(id: String, name: String, category: SceneCategory, description: String, list: List<FrameData>) =
        scene(id, name, category, description, Layer("anim", name, frames(list, once = true)))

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

    // ---- success ------------------------------------------------------------------------------

    val check = oneShot("success.check", "Check", SceneCategory.SUCCESS, "A tick drawn in one stroke, then a flash", Art.drawOn(Art.CHECK_PATH))
    val ringDone = oneShot("success.ring", "Ring complete", SceneCategory.SUCCESS, "The ring closes and the disc flashes", Art.ringComplete())
    val btPaired = oneShot(
        "success.bluetooth", "Paired", SceneCategory.SUCCESS, "Bluetooth rune, then a tick",
        Art.pop(Art.BLUETOOTH, 500) + Art.drawOn(Art.CHECK_PATH, holdMs = 400),
    )
    val sparkle = scene(
        "success.sparkle", "Sparkle", SceneCategory.SUCCESS, "Spokes and sparkles bursting out",
        Layer("burst", "Burst", gen(GeneratorKind.BURST, "periodMs" to 900.0)),
        Layer("sparkle", "Sparkle", gen(GeneratorKind.SPARKLE, "density" to 0.25, "fadeMs" to 500.0, seed = 7), startMs = 300),
        cycleMs = 1400,
    )
    val unlocked = oneShot(
        "success.unlock", "Unlock", SceneCategory.SUCCESS, "The padlock springs open",
        listOf(fd(Art.LOCK, 350), fd(Art.LOCK_OPEN, 500)) + Art.fadeOut(Art.LOCK_OPEN),
    )
    val batteryFull = oneShot(
        "success.battery", "Battery full", SceneCategory.SUCCESS, "The battery fills up and flashes",
        (0..7).map { fd(Art.battery(it), 70) } + Art.blink(Art.battery(7), 2, 200, 120) + fd(Art.battery(7), 500) + Art.fadeOut(Art.battery(7)),
    )
    val downloadDone = oneShot(
        "success.download", "Download done", SceneCategory.SUCCESS, "An arrow drops into the tray",
        (-6..0).map { fd(Art.DOWNLOAD.shifted(0, it), 50) } + fd(Art.DOWNLOAD.plus(Art.ring()), 80) + fd(Art.DOWNLOAD, 700) + Art.fadeOut(Art.DOWNLOAD),
    )

    // ---- failure ------------------------------------------------------------------------------

    val cross = oneShot("fail.cross", "Cross", SceneCategory.FAILURE, "An X drawn, then a shake", Art.drawOn(Art.CROSS_PATH, thickness = false, holdMs = 120).dropLast(6) + Art.shake(Art.CROSS, 300, fadeIn = false))
    val shakeNo = oneShot("fail.shake", "Shake", SceneCategory.FAILURE, "A ring shaking its head", Art.shake(Art.ring()))
    val blinkFail = oneShot("fail.blink", "Blink", SceneCategory.FAILURE, "Three quick blinks of the whole matrix", Art.blink(Art.disc(160), 3, 150, 150))
    val fizzle = oneShot("fail.fizzle", "Fizzle", SceneCategory.FAILURE, "The matrix crumbles away", Art.fizzle(3))
    val btFailed = oneShot("fail.bluetooth", "Bluetooth failed", SceneCategory.FAILURE, "The Bluetooth rune shakes, then crumbles", Art.shake(Art.BLUETOOTH, 200).dropLast(6) + Art.fizzle(5).map { f ->
        fd(Frame.fromBase64(f.pixels).let { fr -> Frame.of(IntArray(169) { if (fr[it] > 0) Art.BLUETOOTH[it] else 0 }) }, f.durationMs)
    })
    val wifiFailed = oneShot(
        "fail.wifi", "Wi-Fi failed", SceneCategory.FAILURE, "Wi-Fi flickers and gives up",
        Art.blink(Art.WIFI, 2, 160, 120) + Art.drawOn(Art.CROSS_PATH, base = Art.WIFI.scaled(0.2), thickness = false, holdMs = 500),
    )

    // ---- connected / disconnected -------------------------------------------------------------

    val link = oneShot("connect.link", "Link", SceneCategory.CONNECTED, "Two dots meet and merge", Art.link())
    val expand = oneShot("connect.expand", "Expand", SceneCategory.CONNECTED, "Rings spread out from the centre", Art.expand())
    val btConnected = oneShot("connect.bluetooth", "Bluetooth", SceneCategory.CONNECTED, "The Bluetooth rune pops in", Art.pop(Art.BLUETOOTH))
    val wifiConnected = oneShot(
        "connect.wifi", "Wi-Fi", SceneCategory.CONNECTED, "Wi-Fi arcs fill up and stay",
        Art.wifiFill().dropLast(1).map { fd(Frame.fromBase64(it.pixels), 180) } + fd(Art.WIFI.plus(Art.ring()), 80) + fd(Art.WIFI, 600) + Art.fadeOut(Art.WIFI),
    )
    val plugIn = oneShot("connect.plug", "Plug in", SceneCategory.CONNECTED, "A plug slides into place", Art.slideIn(Art.PLUG, 7))
    val headphonesIn = oneShot("connect.headphones", "Headphones", SceneCategory.CONNECTED, "Headphones drop on", Art.slideIn(Art.HEADPHONES, -5))

    val unlink = oneShot("disconnect.unlink", "Unlink", SceneCategory.DISCONNECTED, "One dot splits and drifts apart", Art.unlink())
    val collapse = oneShot("disconnect.collapse", "Collapse", SceneCategory.DISCONNECTED, "Rings fall in to a point", Art.collapse())
    val btGone = oneShot(
        "disconnect.bluetooth", "Bluetooth off", SceneCategory.DISCONNECTED, "The Bluetooth rune fades out",
        listOf(fd(Art.BLUETOOTH, 500)) + Art.fadeOut(Art.BLUETOOTH, 10, 60),
    )
    val wifiLost = oneShot("disconnect.wifi", "Wi-Fi lost", SceneCategory.DISCONNECTED, "Wi-Fi arcs drain away", Art.wifiDrain())
    val unplug = oneShot("disconnect.plug", "Unplug", SceneCategory.DISCONNECTED, "The plug slides out", Art.slideOut(Art.PLUG, 8))
    val headphonesOut = oneShot("disconnect.headphones", "Headphones off", SceneCategory.DISCONNECTED, "Headphones lift away", Art.slideOut(Art.HEADPHONES, -8))

    // ---- alerts -------------------------------------------------------------------------------

    val batteryLow = oneShot(
        "alert.battery", "Battery low", SceneCategory.ALERT, "An almost empty battery blinking",
        Art.blink(Art.battery(1), 3, 300, 200) + fd(Art.battery(1), 400) + Art.fadeOut(Art.battery(1)),
    )
    val exclaim = oneShot("alert.exclaim", "Heads-up", SceneCategory.ALERT, "An exclamation mark blinking", Art.blink(Art.EXCLAIM, 3) + Art.fadeOut(Art.EXCLAIM))
    private val handsetRight = Art.HANDSET.shifted(2, 0)
    val missedCall = oneShot(
        "alert.missed", "Missed call", SceneCategory.ALERT, "A handset with a blinking dot",
        Art.fadeIn(handsetRight, 3) + (0 until 3).flatMap {
            listOf(fd(handsetRight.plus(Art.cells(9 to 3, 10 to 3, 9 to 4, 10 to 4)), 300), fd(handsetRight, 180))
        } + fd(handsetRight, 300) + Art.fadeOut(handsetRight),
    )
    val silent = oneShot("alert.silent", "Silent", SceneCategory.ALERT, "A bell with a line through it", Art.pop(Art.BELL_SLASH))
    val dnd = oneShot("alert.dnd", "Do Not Disturb", SceneCategory.ALERT, "A crescent moon rising", Art.slideIn(Art.MOON, 5, 600))
    val airplane = oneShot(
        "alert.airplane", "Airplane", SceneCategory.ALERT, "A plane flying across the matrix",
        (11 downTo -11).map { fd(Art.PLANE.shifted(0, it), 45) },
    )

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
