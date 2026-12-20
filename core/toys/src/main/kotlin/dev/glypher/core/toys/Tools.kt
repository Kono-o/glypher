package dev.glypher.core.toys

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.matrix.PixelFont
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = 2 * PI
private fun clock(seconds: Double) = seconds.toInt().coerceAtLeast(0).let { s -> if (s >= 3600) "%02d".format(s / 3600) to "%02d".format(s / 60 % 60) else "%02d".format(s / 60) to "%02d".format(s % 60) }
private fun MutableFrame.twoRows(pair: Pair<String, String>, v: Int = 255) { text(pair.first, 1, PixelFont.BOLD_4X5, v); text(pair.second, 7, PixelFont.BOLD_4X5, v) }

/** Lying flat it is a bullseye; on its edge it is a ruler's spirit level with the angle. */
internal class Level(r: Random, o: Options) : Toy(r, o) {
    private val exact = number("tolerance", 1.0)
    private var zeroX = 0.0; private var zeroY = 0.0
    private var x = 0.0; private var y = 0.0; private var z = 1.0
    private var level = false; private var since = 0.0
    private val tenths = Sticky(0.1, 0.9)
    private val whole = Sticky()
    private val line = Sticky(0.5, 0.8)
    private val flat get() = abs(z) > 0.75
    /** Degrees the long or short edge is off true, whichever is nearer. */
    private val lean get() = Math.toDegrees(atan2(x, y)).let { a -> val quarter = Math.round(a / 90) * 90.0; a - quarter }
    private val tilt get() = Math.toDegrees(atan2(hypot(x - zeroX, y - zeroY), abs(z)))
    override val readout get() = if (level) "Level" else "%.1f°".format(tenths.of(if (flat) tilt else abs(lean)))
    override fun step(i: ToyInput) {
        val k = (7 * i.dt).coerceAtMost(1.0)
        x += (i.tiltX - x) * k; y += (i.tiltY - y) * k; z += (i.tiltZ - z) * k
        if (i.act) { if (zeroX == 0.0 && zeroY == 0.0 && flat) { zeroX = x; zeroY = y } else { zeroX = 0.0; zeroY = 0.0 }; buzz(Buzz.CLICK) }
        since += i.dt
        // Harder to lose than to find, or it would flicker right on the edge.
        val now = (if (flat) tilt else abs(lean)) < if (level) exact * 1.6 else exact
        if (now && !level && since > 0.4) { buzz(Buzz.THUD); since = 0.0 }
        level = now
    }
    override fun draw(out: MutableFrame) {
        if (flat) {
            out.ring(if (level) 255 else 60)
            for ((a, b) in listOf(4 to 6, 8 to 6, 6 to 4, 6 to 8)) out[a, b] = 80
            // The bubble rises to the high side.
            val far = ((tilt / 18).coerceAtMost(1.0)) * 4.6
            val a = atan2(-(y - zeroY), -(x - zeroX))
            out.disc(6 + cos(a) * far, 6 + sin(a) * far, if (level) 1.7 else 1.2)
        } else {
            val a = Math.toRadians(line.of(Math.toDegrees(atan2(x, y))))
            // A line that stays true to the horizon whatever the phone does.
            for (k in -12..12) out.dot(6 + cos(a) * k / 2.0, 6 - sin(a) * k / 2.0, if (level) 255.0 else 170.0)
            if (level) { for (k in -8..8) for (s in listOf(-1, 1)) out.dot(6 + cos(a) * k / 2.0 + sin(a) * s, 6 - sin(a) * k / 2.0 + cos(a) * s, 120.0) }
            else out.text("${whole.of(abs(lean)).toInt()}", 0, v = 255, x = 5)
        }
    }
}

internal class Compass(r: Random, o: Options) : Toy(r, o) {
    private var h: Double? = null; private var mark = -1
    private val shown = Sticky(1.0, 1.1)
    private val needle = Sticky(2.0, 0.8)
    private val style = choice("style", "needle")
    private var mirrored = false
    override val readout get() = h?.let { "${shown.of(it).toInt() % 360}° ${NAMES[((it + 22.5) / 45).toInt() % 8]}" } ?: "Hold it flat, away from metal"
    override fun step(i: ToyInput) {
        mirrored = i.fromBack
        val new = i.heading ?: return
        val old = h ?: new
        val turn = ((new - old + 540) % 360) - 180
        h = (old + turn * (6 * i.dt).coerceAtMost(1.0) + 360) % 360
        val now = if (mark >= 0 && abs(Math.IEEEremainder(h!! / 15 - mark, 24.0)) < 0.7) mark else (h!! / 15).roundToInt() % 24
        if (now != mark) { if (mark >= 0) buzz(if (now == 0) Buzz.THUD else if (now % 6 == 0) Buzz.CLICK else Buzz.TICK); mark = now }
    }
    override fun draw(out: MutableFrame) {
        val at = h?.let(needle::of)
        if (at == null) { out.ring(40); return }
        val north = (if (mirrored) at else -at) * PI / 180
        if (style == "letters") {
            out.text(NAMES[((at + 22.5) / 45).toInt() % 8], 3, if (NAMES[((at + 22.5) / 45).toInt() % 8].length == 1) PixelFont.SERIF_BOLD else PixelFont.DOT_5X7)
            out.disc(6 + sin(north) * 6, 6 - cos(north) * 6, 0.8); return
        }
        for (k in 0 until 12) out.dot(6 + sin(north + TAU * k / 12) * 6, 6 - cos(north + TAU * k / 12) * 6, if (k % 3 == 0) 110.0 else 40.0)
        for (c in MatrixSpec.ledIndices) {
            val x = c % N - 6.0; val y = c / N - 6.0
            val along = x * sin(north) - y * cos(north); val across = abs(x * cos(north) + y * sin(north))
            val half = 1.7 * (1 - abs(along) / 5.4)
            val v = (half + 0.4 - across).coerceIn(0.0, 1.0)
            if (abs(along) < 5.4 && v > 0) out.plotMax(c % N, c / N, (v * if (along > 0) 255 else 70).toInt())
        }
    }
    private companion object { val NAMES = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW") }
}

/** Set one edge of the phone against something, tap to zero, then turn it. */
internal class Protractor(r: Random, o: Options) : Toy(r, o) {
    private var a = 0.0; private var zero = 0.0; private var last = 0; private var flat = false
    private val tenths = Sticky(0.1, 0.9)
    private val whole = Sticky()
    private val angle get() = ((a - zero + 540) % 360) - 180
    override val readout get() = if (flat) "Stand the phone on its edge" else "%.1f° · tap to zero".format(tenths.of(abs(angle)))
    override fun step(i: ToyInput) {
        flat = hypot(i.tiltX, i.tiltY) < 0.3
        if (flat) return
        val now = Math.toDegrees(atan2(i.tiltX, i.tiltY))
        a += (((now - a + 540) % 360 + 360) % 360 - 180) * (7 * i.dt).coerceAtMost(1.0)
        if (i.act) { zero = a; buzz(Buzz.CLICK) }
        val n = whole.of(angle).toInt(); if (n != last) { if (n % 45 == 0) buzz(Buzz.THUD) else if (n % 5 == 0) buzz(Buzz.TICK); last = n }
    }
    override fun draw(out: MutableFrame) {
        val k = angle / 360
        val ring = MatrixSpec.ringIndices
        for (i in ring.indices) { val t = i.toDouble() / ring.size; val on = if (k >= 0) t <= k else 1 - t <= -k; out[ring[i] % N, ring[i] / N] = if (on) 255 else if (i % 9 == 0) 80 else 26 }
        out.text("${abs(last)}", 4)
    }
}

internal class Metronome(r: Random, o: Options) : Toy(r, o) {
    private var bpm = number("bpm", 100.0); private val beats = number("beats", 4.0).toInt()
    private var phase = 0.0; private var beat = -1; private val taps = ArrayDeque<Double>()
    override val readout get() = "${bpm.roundToInt()} bpm · tap along to set it"
    override fun step(i: ToyInput) {
        if (i.act) {
            if (taps.isNotEmpty() && i.now - taps.last() > 2.2) taps.clear()
            taps += i.now; while (taps.size > 6) taps.removeFirst()
            if (taps.size > 2) { bpm = (60 * (taps.size - 1) / (taps.last() - taps.first())).coerceIn(30.0, 260.0) }
            phase = 0.0; beat = -1
        }
        if (Way.UP in i.swipes) bpm += 1; if (Way.DOWN in i.swipes) bpm -= 1
        phase += i.dt * bpm / 60
        if (phase.toInt() != beat) { beat = phase.toInt(); buzz(if (beats > 1 && beat % beats == 0) Buzz.THUD else Buzz.CLICK) }
    }
    override fun draw(out: MutableFrame) {
        val into = phase % 1
        val a = cos(phase * PI) * 0.75
        for (k in 0..18) out.dot(6 + sin(a) * k * 0.55, 11.5 - cos(a) * k * 0.55, 200.0)
        out.disc(6 + sin(a) * 6.2, 11.5 - cos(a) * 6.2, 1.2)
        if (into < 0.16) out.ring(if (beats > 1 && beat % beats == 0) 255 else 90)
        for (b in 0 until beats.coerceAtMost(8)) out[6 - beats.coerceAtMost(8) / 2 + b, 12] = if (b == Math.floorMod(beat, beats)) 255 else 40
    }
}

internal class Stopwatch(r: Random, o: Options) : Toy(r, o) {
    private var since: Double? = null; private var before = 0.0; private var now = 0.0; private val laps = ArrayList<Double>()
    private val total get() = before + (since?.let { now - it } ?: 0.0)
    override val readout get() = "%d:%04.1f".format((total / 60).toInt(), total % 60) + if (laps.isNotEmpty()) " · lap ${laps.size}: %.1f".format(laps.last()) else if (since == null && total == 0.0) " · tap to start" else if (since == null) " · shake to reset" else ""
    override fun step(i: ToyInput) {
        now = i.now
        if (i.swipes.isNotEmpty() && since != null) { laps += total - laps.sum(); buzz(Buzz.TICK) }
        else if (i.act) { if (since == null) since = i.now else { before = total; since = null }; buzz(Buzz.THUD) }
        else if (i.shake > 1.5 && since == null && total > 0) { before = 0.0; laps.clear(); buzz(Buzz.LOSE) }
        if (since != null && (total.toInt() != (total - i.dt).toInt()) && total.toInt() % 60 == 0) buzz(Buzz.CLICK)
    }
    override fun draw(out: MutableFrame) {
        out.twoRows(clock(total), if (since == null && total > 0 && (now * 2).toInt() % 2 == 0) 110 else 255)
        val k = total % 1.0; if (since != null) out.ring(150, (k - 0.12).coerceAtLeast(0.0), k)
    }
}

/** A sand timer: turn the phone upside down to start it again. */
internal class Sand(r: Random, o: Options) : Toy(r, o) {
    private val length = number("minutes", 3.0) * 60 + number("seconds", 0.0)
    private var end: Double? = null; private var paused = length; private var now = 0.0; private var up = 1; private var rang = 0.0
    private val left get() = end?.let { it - now } ?: paused
    override val readout get() = if (left <= 0) "Time's up · tap to reset" else "%d:%02d".format((left / 60).toInt(), (left % 60).toInt()) + if (end == null) " · tap to start" else " left"
    override fun step(i: ToyInput) {
        now = i.now
        val way = if (i.tiltY > 0.6) 1 else if (i.tiltY < -0.6) -1 else up
        if (way != up) { up = way; end = now + length; buzz(Buzz.THUD) }
        else if (i.act) { if (left <= 0) { end = null; paused = length } else if (end == null) end = now + paused else { paused = left; end = null }; buzz(Buzz.CLICK) }
        if (end != null && left <= 0) { rang += i.dt; if (rang > 0.8 && left > -60) { rang = 0.0; buzz(Buzz.WIN) } } else if (end != null && left < 10 && left.toInt() != (left + i.dt).toInt()) buzz(Buzz.TICK)
    }
    override fun draw(out: MutableFrame) {
        if (left <= 0) { if ((now * 3).toInt() % 2 == 0) { out.ring(255); out.text("0", 3, PixelFont.DOT_5X7) }; return }
        val part = 1 - left / length
        val glass = MutableFrame()
        dev.glypher.core.render.Compositor().render(
            listOf(dev.glypher.core.model.Layer("g", "g", dev.glypher.core.model.WidgetSource(dev.glypher.core.model.WidgetKind.HOURGLASS, mapOf("value" to "${(part * 100).coerceIn(0.0, 100.0)}")))),
            if (end == null) 0 else (now * 1000).toLong(), dev.glypher.core.render.RenderContext(),
        ).let { f -> for (c in MatrixSpec.ledIndices) glass[c % N, c / N] = f[c % N, c / N] }
        // Show the glass most of the time and the digits every few seconds.
        if (now % 8 < 5.5) for (c in MatrixSpec.ledIndices) out[c % N, if (up < 0) 12 - c / N else c / N] = glass[c % N, c / N] else out.twoRows(clock(left + 0.99))
    }
}

internal class Pomodoro(r: Random, o: Options) : Toy(r, o) {
    private val work = number("work", 25.0) * 60; private val rest = number("rest", 5.0) * 60
    private var working = true; private var end: Double? = null; private var held = work; private var now = 0.0; private var done = 0
    private val left get() = end?.let { it - now } ?: held
    override val readout get() = (if (working) "Focus" else "Break") + (if (end == null) " · tap to start" else "") + if (done > 0) " · $done done" else ""
    override fun step(i: ToyInput) {
        now = i.now
        if (i.act) { if (end == null) end = now + held else { held = left; end = null }; buzz(Buzz.CLICK) }
        if (Way.LEFT in i.swipes || end != null && left <= 0) { if (working) done++; working = !working; held = if (working) work else rest; end = now + held; buzz(Buzz.WIN); buzz(Buzz.WIN) }
    }
    override fun draw(out: MutableFrame) {
        val part = left / if (working) work else rest
        out.ring(28); out.ring(if (working) 255 else 140, 0.0, part.coerceIn(0.0, 1.0))
        if (end == null && (now * 1.5).toInt() % 2 == 0) { for (y in 4..8) { out[4, y] = 255; out[5, y] = 255; out[7, y] = 255; out[8, y] = 255 } } else out.text("${kotlin.math.ceil(left / 60).toInt()}", 4)
    }
}

internal class Counter(r: Random, o: Options) : Toy(r, o) {
    private var n = number("start", 0.0).toInt(); private var pop = 0.0
    override val readout get() = "Tap or volume up adds one, volume down or swipe takes one away"
    override fun step(i: ToyInput) {
        pop = (pop - i.dt * 5).coerceAtLeast(0.0)
        val d = i.taps.size + i.keys.count { it == Way.RIGHT } - i.keys.count { it == Way.LEFT } - i.swipes.size
        if (d != 0) { n = (n + d).coerceIn(-99, 999); pop = 1.0; buzz(if (n % 10 == 0) Buzz.THUD else Buzz.CLICK) }
    }
    override fun draw(out: MutableFrame) { if (pop > 0) out.ring((200 * pop).toInt()); out.number(n) }
}

internal class Light(r: Random, o: Options) : Toy(r, o) {
    private val mode = choice("mode", "steady"); private val size = number("size", 100.0) / 100; private val level = number("level", 100.0) / 100
    private var on = true; private var t = 0.0
    override val readout get() = if (on) "Tap to switch off" else "Tap to switch on"
    override fun step(i: ToyInput) { t += i.dt; if (i.act) { on = !on; buzz(Buzz.THUD) } }
    override fun draw(out: MutableFrame) {
        if (!on) { out[6, 6] = 40; return }
        val v = level * when (mode) {
            "sos" -> if (SOS[(t / 0.2).toInt() % SOS.length] == '#') 1.0 else 0.0
            "beacon" -> if (t % 2 < 0.35) 1.0 else 0.04
            "breathe" -> 0.5 - 0.45 * cos(t * TAU / 6)
            "candle" -> 0.62 + 0.2 * sin(t * 9) * sin(t * 2.3) + 0.12 * sin(t * 21)
            else -> 1.0
        }
        out.disc(6.0, 6.0, 0.4 + 6.4 * size, (255 * v).toInt())
    }
    private companion object { const val SOS = "#.#.#...###.###.###...#.#.#......." }
}

internal class Breathe(r: Random, o: Options) : Toy(r, o) {
    private val steps = when (choice("pattern", "box")) { "478" -> listOf(4.0, 7.0, 8.0, 0.0); "calm" -> listOf(4.0, 0.0, 6.0, 0.0); "coherent" -> listOf(5.5, 0.0, 5.5, 0.0); else -> listOf(4.0, 4.0, 4.0, 4.0) }
    private var t = 0.0; private var last = -1; private var tick = 0.0
    private fun at(): Triple<Int, Double, Double> { var u = t % steps.sum(); steps.forEachIndexed { k, s -> if (u < s) return Triple(k, u / s, s - u); u -= s }; return Triple(0, 0.0, 0.0) }
    override val readout get() = at().let { (k, _, left) -> listOf("Breathe in", "Hold", "Breathe out", "Hold")[k] + " · ${kotlin.math.ceil(left).toInt()}" }
    override fun step(i: ToyInput) {
        t += i.dt; tick -= i.dt
        val (k, u, _) = at()
        if (k != last) { last = k; buzz(Buzz.THUD); tick = 0.4 }
        // A quickening patter on the way in, slowing on the way out.
        if (tick <= 0 && k % 2 == 0) { buzz(Buzz.TICK); tick = if (k == 0) 0.42 - 0.26 * u else 0.16 + 0.34 * u }
    }
    override fun draw(out: MutableFrame) {
        val (k, u, _) = at()
        val s = (1 - cos(u * PI)) / 2
        val r = when (k) { 0 -> 1 + 5.2 * s; 1 -> 6.2; 2 -> 6.2 - 5.2 * s; else -> 1.0 }
        for (c in MatrixSpec.ledIndices) { val d = hypot(c % N - 6.0, c / N - 6.0); val v = (r - d + 0.5).coerceIn(0.0, 1.0); out[c % N, c / N] = (v * (90 + 165 * (d / r.coerceAtLeast(1.0)))).toInt().coerceAtMost(255) }
    }
}

internal class SoundMeter(r: Random, o: Options) : Toy(r, o) {
    private var db = 0.0; private var peak = 0.0; private val past = ArrayDeque<Double>(); private var t = 0.0; private var quiet = true
    private val steady = Sticky(1.0, 1.6)
    override val readout get() = if (quiet) "Needs the microphone" else "About ${steady.of(db).toInt()} dB · peak ${peak.roundToInt()}"
    override fun step(i: ToyInput) {
        val s = i.sound ?: return; quiet = false
        val now = (s + 95).coerceIn(0.0, 120.0) // phone microphones clip at roughly 95 dB
        db += (now - db) * (if (now > db) 14 else 4) * i.dt; peak = maxOf(peak - i.dt * 0.6, db)
        t += i.dt; if (t > 0.07) { t = 0.0; past.addFirst(now); while (past.size > N) past.removeLast() }
        if (i.act) peak = db
    }
    override fun draw(out: MutableFrame) {
        past.forEachIndexed { x, v -> val h = ((v - 25) / 70 * 7).coerceIn(0.4, 7.0); for (y in 0..6) { val c = (h - y).coerceIn(0.0, 1.0); out[12 - x, 12 - y] = (c * (90 + 24 * y)).toInt() } }
        out.text("${steady.of(db).toInt()}", 1)
    }
}

internal class LightMeter(r: Random, o: Options) : Toy(r, o) {
    private var lux = 0.0
    override val readout get() = "${lux.roundToInt()} lux · " + when { lux < 5 -> "dark"; lux < 50 -> "dim"; lux < 200 -> "cosy"; lux < 600 -> "good for reading"; lux < 5000 -> "bright"; else -> "daylight" }
    override fun step(i: ToyInput) { i.lux?.let { lux += (it - lux) * (6 * i.dt).coerceAtMost(1.0) } }
    override fun draw(out: MutableFrame) {
        val k = (log10(lux + 1) / 4.5).coerceIn(0.0, 1.0)
        out.disc(6.0, 6.0, 1.6 + k * 1.6)
        for (r in 0 until 12) { val a = TAU * r / 12; val on = k * 12 > r; out.ray(6.0, 6.0, a, 5.0, 6.0, if (on) 255.0 else 26.0) }
    }
}

internal class MetalDetector(r: Random, o: Options) : Toy(r, o) {
    private var field = 0.0; private var base: Double? = null; private var next = 0.0; private var t = 0.0
    private val near get() = (abs(field - (base ?: field)) / 120).coerceIn(0.0, 1.0)
    override val readout get() = "${field.roundToInt()} µT" + if (near > 0.15) " · something's there" else " · tap to zero"
    override fun step(i: ToyInput) {
        t += i.dt; val m = i.magnet ?: return
        field += (m - field) * (12 * i.dt).coerceAtMost(1.0)
        if (base == null && t > 1 || i.act) base = field
        next -= i.dt; if (near > 0.08 && next <= 0) { buzz(if (near > 0.6) Buzz.THUD else if (near > 0.3) Buzz.CLICK else Buzz.TICK); next = 0.5 - 0.43 * near }
    }
    override fun draw(out: MutableFrame) {
        for (c in MatrixSpec.ledIndices) { val d = hypot(c % N - 6.0, c / N - 6.0); val w = 0.5 + 0.5 * sin(d * 1.5 - t * (3 + near * 16)); out[c % N, c / N] = (26 + 229 * near * w * (1 - d / 9)).toInt().coerceIn(0, 255) }
        out.disc(6.0, 6.0, 0.6 + near * 2.4)
    }
}

internal class Sign(r: Random, o: Options) : Toy(r, o) {
    private val words = choice("text", "Back in 5").ifBlank { "Hello" }; private val font = PixelFont.byId(choice("font", "serif-bold")); private val speed = number("speed", 11.0)
    private var t = 0.0; private var run = true
    override val readout get() = words
    override fun step(i: ToyInput) { if (i.act) { run = !run; buzz(Buzz.TICK) }; if (run) t += i.dt }
    override fun draw(out: MutableFrame) = out.ticker(words, t * speed, (N - font.height) / 2, font)
}

internal class Morse(r: Random, o: Options) : Toy(r, o) {
    private val words = choice("text", "SOS").uppercase().filter { it in CODE || it == ' ' }.ifBlank { "SOS" }; private val unit = 1.2 / number("speed", 8.0).coerceIn(3.0, 20.0)
    private val tape = StringBuilder(); private val letters = ArrayList<Char>()
    private var t = 0.0; private var lit = false
    init { for (c in words) { if (c == ' ') { repeat(4) { tape.append('.'); letters += ' ' }; continue }; CODE.getValue(c).forEach { s -> val on = if (s == '-') 3 else 1; repeat(on) { tape.append('#'); letters += c }; tape.append('.'); letters += c }; repeat(2) { tape.append('.'); letters += ' ' } }; repeat(6) { tape.append('.'); letters += ' ' } }
    private val at get() = (t / unit).toInt() % tape.length
    override val readout get() = "$words · ${letters[at]}"
    override fun step(i: ToyInput) { t += i.dt; if (i.act) t = 0.0; val now = tape[at] == '#'; if (now && !lit) buzz(Buzz.CLICK); lit = now }
    override fun draw(out: MutableFrame) { if (tape[at] == '#') for (c in MatrixSpec.ledIndices) out[c % N, c / N] = 255 else out[6, 6] = 30 }
    private companion object {
        val CODE = mapOf(
            'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--", 'Z' to "--..",
            '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-", '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
        )
    }
}

internal class Scoreboard(r: Random, o: Options) : Toy(r, o) {
    private var a = 0; private var b = 0; private val last = ArrayDeque<Boolean>(); private var hot = 0.0
    override val readout get() = "$a : $b · tap a side, swipe to undo, shake to reset"
    override fun step(i: ToyInput) {
        hot = (hot - i.dt * 3).coerceAtLeast(0.0)
        fun point(left: Boolean) { if (left) a++ else b++; last += left; hot = 1.0; buzz(Buzz.THUD) }
        i.taps.forEach { point(it.first < 6) }; i.keys.forEach { point(it == Way.LEFT) }
        if (i.swipes.isNotEmpty()) last.removeLastOrNull()?.let { if (it) a-- else b--; buzz(Buzz.TICK) }
        if (i.shake > 1.8 && a + b > 0) { a = 0; b = 0; last.clear(); buzz(Buzz.LOSE) }
    }
    override fun draw(out: MutableFrame) {
        val left = last.lastOrNull()
        out.text("${a % 100}", 4, v = if (left == true) 255 else 150, x = if (a > 9) 0 else 2); out.text("${b % 100}", 4, v = if (left == false) 255 else 150, x = if (b > 9) 7 else 8)
        for (y in 1..11) out[6, y] = 34 + (hot * 180).toInt()
    }
}

internal class Picker(r: Random, o: Options) : Toy(r, o) {
    private val most = number("most", 10.0).toInt().coerceAtLeast(2); private var n: Int? = null; private var spin = 0.0; private var next = 0.0; private val deck = ArrayList<Int>()
    private val repeats = choice("repeats", "yes") == "yes"
    override val readout get() = if (spin > 0) "" else if (n == null) "Shake for a number up to $most" else if (repeats) "1 to $most" else "${deck.size} left in the hat"
    override fun step(i: ToyInput) {
        if (spin <= 0 && i.flick) { spin = 1.0; next = 0.0 }
        if (spin <= 0) return
        spin -= i.dt; next -= i.dt
        if (next <= 0) { n = random.nextInt(most) + 1; next = 0.05 + (1 - spin) * 0.14; buzz(Buzz.TICK) }
        if (spin <= 0) { if (!repeats) { if (deck.isEmpty()) { deck += 1..most; deck.shuffle(random) }; n = deck.removeAt(deck.lastIndex) }; buzz(Buzz.WIN) }
    }
    override fun draw(out: MutableFrame) { val v = n; if (v == null) out.text("?", 3, PixelFont.SERIF_BOLD) else out.number(v); out.ring(if (spin > 0) 60 else 130) }
}
