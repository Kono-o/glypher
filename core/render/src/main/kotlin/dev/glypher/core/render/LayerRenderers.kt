package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.matrix.PixelFont
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.TextAlign
import dev.glypher.core.model.TextFlow
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.TextStyle
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Frame-by-frame animation playback. Decoded frames are cached by their Base64 string. */
class FramesRenderer {
    private val cache = object : LinkedHashMap<String, Frame>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Frame>?) = size > 512
    }

    private fun decode(pixels: String): Frame = synchronized(cache) { cache.getOrPut(pixels) { Frame.fromBase64OrBlank(pixels) } }

    /** Index of the frame showing at time t, plus the time the next frame starts (null = never). */
    fun position(source: FramesSource, t: Long): Pair<Int, Long?> {
        val frames = source.frames
        if (frames.isEmpty()) return -1 to null
        if (frames.size == 1) return 0 to null
        val durations = frames.map { it.durationMs.coerceAtLeast(1).toLong() }
        val sequence: List<Int> = when (source.loop) {
            LoopMode.PING_PONG -> frames.indices.toList() + (frames.size - 2 downTo 1).toList()
            else -> frames.indices.toList()
        }
        val cycle = sequence.sumOf { durations[it] }
        val time = when (source.loop) {
            LoopMode.ONCE -> if (t >= cycle) return sequence.last() to null else t
            else -> Math.floorMod(t, cycle)
        }
        var acc = 0L
        for (i in sequence) {
            acc += durations[i]
            if (time < acc) return i to (t - time + acc)
        }
        return sequence.last() to null
    }

    fun render(source: FramesSource, t: Long, out: MutableFrame) {
        val (index, _) = position(source, t)
        if (index < 0) return
        val frame = decode(source.frames[index].pixels)
        for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) out[x, y] = frame[x, y]
    }

    fun nextChangeAt(source: FramesSource, t: Long): Long? = position(source, t).second

    /** Length of one cycle in ms, or null if it does not loop/has no frames. */
    fun cycleMs(source: FramesSource): Long? =
        source.frames.takeIf { it.isNotEmpty() }?.sumOf { it.durationMs.toLong() }
}

class TextRenderer {
    fun render(source: TextSource, t: Long, ctx: RenderContext, out: MutableFrame) {
        val text = Templates.resolve(source.template, ctx).take(MAX_TEXT)
        if (text.isEmpty()) return
        val run = Line(PixelFont.byId(source.font), text, source, t)
        val value = source.brightness.coerceIn(0, 255)
        val ink = if (source.style == TextStyle.PLAIN) out else MutableFrame()
        if (!marquee(source, run.width)) {
            run.draw(ink, when (source.align) {
                TextAlign.START -> 0
                TextAlign.CENTER -> (MatrixSpec.SIZE - run.width) / 2
                TextAlign.END -> MatrixSpec.SIZE - run.width
            }, source.y, value)
        } else {
            val upright = source.flow == TextFlow.UP || source.flow == TextFlow.DOWN
            val period = (if (upright) run.font.height + 2 else run.width) + source.gap.coerceAtLeast(1)
            val forward = scrolled(source, t, period)
            val pos = if (source.flow == TextFlow.RIGHT || source.flow == TextFlow.DOWN) period - forward else forward
            val shift = floor(pos).toInt()
            val part = pos - shift
            fun at(target: MutableFrame, shift: Int) {
                for (k in -1..1) {
                    val along = MatrixSpec.SIZE - shift + k * period
                    if (upright) run.draw(target, (MatrixSpec.SIZE - run.width) / 2, along, value) else run.draw(target, along, source.y, value)
                }
            }
            if (!source.smooth || part < 0.04) at(ink, shift)
            else {
                // Between two LEDs: share the light between both positions.
                val near = MutableFrame().also { at(it, shift) }
                val far = MutableFrame().also { at(it, shift + 1) }
                for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
                    val v = near[x, y] * (1 - part) + far[x, y] * part
                    if (v > 0) ink[x, y] = v.roundToInt()
                }
            }
        }
        if (ink !== out) dress(source, run, ink, value, out)
    }

    /** One line of text with its spacing and wave. */
    private class Line(val font: PixelFont, val text: String, private val source: TextSource, private val t: Long) {
        val spacing = source.spacing?.coerceIn(-1, 6) ?: font.letterSpacing
        val width = font.measure(text, spacing)
        private val wave = source.wave.let { if (it.isNaN()) 0f else it.coerceIn(0f, 4f) }

        fun draw(out: MutableFrame, x: Int, y: Int, value: Int) {
            if (wave == 0f) { font.draw(out, text, x, y, value, spacing); return }
            var cx = x
            text.forEachIndexed { i, c ->
                font.draw(out, c.toString(), cx, y + (wave * sin(t / 260.0 - i * 0.9)).roundToInt(), value)
                cx += font.width(c) + spacing
            }
        }
    }

    private fun dress(source: TextSource, run: Line, ink: MutableFrame, value: Int, out: MutableFrame) {
        val size = MatrixSpec.SIZE
        for (y in 0 until size) for (x in 0 until size) when (source.style) {
            TextStyle.PLAIN -> out[x, y] = ink[x, y]
            TextStyle.BOXED -> if (y in source.y - 1..source.y + run.font.height) out[x, y] = (value - ink[x, y]).coerceAtLeast(0)
            TextStyle.OUTLINE -> {
                val near = (-1..1).maxOf { dy -> (-1..1).maxOf { dx -> ink[x + dx, y + dy] } }
                out[x, y] = (near - ink[x, y]).coerceAtLeast(0)
            }
            TextStyle.SHADOW -> out[x, y] = maxOf(ink[x, y], ink[x - 1, y - 1] / 4)
            TextStyle.FADED -> out[x, y] = (ink[x, y] * (1 - abs(x - 6) / 7.5)).toInt()
        }
    }

    private fun marquee(source: TextSource, width: Int) = source.mode == TextMode.MARQUEE || (source.mode == TextMode.AUTO && width > MatrixSpec.SIZE)

    /** Pixels scrolled into the current round, including the pause at the left edge. */
    private fun scrolled(source: TextSource, t: Long, period: Int): Double {
        val speed = source.speed.let { if (it.isNaN()) 10f else it }.coerceIn(0.1f, 1_000f) / 1000.0
        val hold = source.holdMs.coerceIn(0, 60_000)
        if (hold == 0) return Math.floorMod(floor(t * speed).toLong(), period.toLong()) + (t * speed).let { it - floor(it) }
        val align = minOf(MatrixSpec.SIZE, period - 1)
        val before = align / speed
        val round = period / speed + hold
        val at = (t.toDouble() % round + round) % round
        return when {
            at < before -> at * speed
            at < before + hold -> align.toDouble()
            else -> ((at - hold) * speed).coerceAtMost(period - 0.001)
        }
    }

    fun nextChangeAt(source: TextSource, t: Long, ctx: RenderContext): Long? {
        val font = PixelFont.byId(source.font)
        val marquee = marquee(source, font.measure(Templates.resolve(source.template, ctx).take(MAX_TEXT), source.spacing?.coerceIn(-1, 6) ?: font.letterSpacing))
        val step = (1000.0 / source.speed.let { if (it.isNaN()) 10f else it }.coerceAtLeast(0.1f)).toLong().coerceAtLeast(1)
        val scroll = when {
            source.wave > 0f -> t + 2 * WidgetRenderer.FRAME_MS
            !marquee -> null
            source.smooth || source.holdMs > 0 -> t + WidgetRenderer.FRAME_MS
            else -> (Math.floorDiv(t, step) + 1) * step
        }
        val clock = if (Templates.isLive(source.template)) t + msToNextSecond(ctx.wallClockMs) else null
        return listOfNotNull(scroll, clock).minOrNull()
    }

    private companion object { const val MAX_TEXT = 400 }
}

class WidgetRenderer {
    fun render(source: WidgetSource, t: Long, ctx: RenderContext, out: MutableFrame) {
        draw(source, t, ctx, out)
        val bright = source.params["bright"]?.toDoubleOrNull()?.takeIf { it in 0.0..1.0 } ?: return
        for (i in MatrixSpec.ledIndices) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = (out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] * bright).toInt()
    }

    private fun draw(source: WidgetSource, t: Long, ctx: RenderContext, out: MutableFrame) {
        val p = source.params
        when (source.kind) {
            WidgetKind.NEEDLE -> Gauges.needle(p, percent(p, ctx), p["value"].orEmpty().let { Templates.resolve(it, ctx).trim() }, out)
            WidgetKind.HOURGLASS -> Gauges.hourglass(percent(p, ctx), t, out)
            WidgetKind.CUP -> Gauges.cup(percent(p, ctx), p["steam"] != "false", t, out)
            WidgetKind.BATTERY -> Gauges.battery(percent(p, ctx), p["upright"] == "true", out)
            WidgetKind.STEPS -> Gauges.steps(percent(p, ctx), p["bars"]?.toIntOrNull() ?: 4, out)
            WidgetKind.MOON -> Gauges.moon(p["value"]?.takeIf { it.isNotBlank() }?.let { percent(p, ctx) / 100.0 } ?: Templates.moonPhase(ctx.wallClockMs), out)
            WidgetKind.CLOCK_STACKED -> stackedClock(p, ctx, out)
            WidgetKind.CLOCK_ANALOG -> analogClock(p, ctx, out)
            WidgetKind.CLOCK_HOUR_RING -> hourRingClock(p, ctx, out)
            WidgetKind.TIMER -> timer(p, t, out)
            WidgetKind.ROLLING -> rolling(p, ctx, out)
            WidgetKind.CLOCK_ARCS -> arcs(p, ctx, out)
            WidgetKind.CLOCK_ORBIT -> orbits(p, ctx, out)
            WidgetKind.CLOCK_BINARY -> binary(ctx, out)
            WidgetKind.PROGRESS_RING -> progressRing(p, t, ctx, out)
            WidgetKind.LEVEL_FILL -> levelFill(p, t, ctx, out)
            WidgetKind.BIG_VALUE -> bigValue(p, ctx, out)
            WidgetKind.BAR -> bar(p, ctx, out)
            WidgetKind.DOT_FILL -> dotFill(p, t, ctx, out)
            WidgetKind.BARS -> {
                val bars = (p["bars"]?.toIntOrNull() ?: 5).coerceIn(1, 13)
                val barWidth = (MatrixSpec.SIZE / bars).coerceAtLeast(1)
                val startX = (MatrixSpec.SIZE - barWidth * bars) / 2
                for (b in 0 until bars) {
                    val pct = percent(p["value$b"], ctx)
                    val height = (MatrixSpec.SIZE * pct + 50) / 100
                    for (dx in 0 until barWidth - (if (barWidth > 1) 1 else 0)) {
                        val x = startX + b * barWidth + dx
                        for (h in 0 until height) out[x, MatrixSpec.SIZE - 1 - h] = 255
                    }
                }
            }
        }
    }

    fun nextChangeAt(source: WidgetSource, t: Long, ctx: RenderContext): Long? {
        val p = source.params
        val wall = ctx.wallClockMs
        return when (source.kind) {
            WidgetKind.CLOCK_STACKED -> {
                val inMinute = msIntoMinute(wall)
                if (p["transition"] != "none" && inMinute < ROLL_MS) return t + FRAME_MS
                val minute = t + (MINUTE_MS - inMinute)
                val extra = when (p["seconds"]) {
                    "blink" -> t + msToNextHalfSecond(wall)
                    "ring" -> {
                        val n = MatrixSpec.ringIndices.size
                        val stepMs = MINUTE_MS / n.toDouble()
                        t + (stepMs - (inMinute % stepMs)).toLong().coerceAtLeast(1)
                    }
                    else -> null
                }
                listOfNotNull(minute, extra).min()
            }
            WidgetKind.CLOCK_ANALOG ->
                when (p["seconds"]) {
                    "false" -> t + (MINUTE_MS - msIntoMinute(wall))
                    "sweep" -> t + 2 * FRAME_MS
                    else -> t + msToNextSecond(wall)
                }
            WidgetKind.CLOCK_ARCS, WidgetKind.CLOCK_ORBIT, WidgetKind.CLOCK_BINARY -> t + msToNextSecond(wall)
            WidgetKind.ROLLING -> {
                val spin = spinEvery(p)
                val template = p["value"].orEmpty()
                val busy = Templates.isLive(template) && Math.floorMod(wall, 1000L) < ROLL_MS
                when {
                    busy || (spin != null && Math.floorMod(wall, spin) < SPIN_MS) -> t + FRAME_MS
                    Templates.isLive(template) || spin != null -> t + msToNextSecond(wall)
                    else -> null
                }
            }
            WidgetKind.CLOCK_HOUR_RING -> t + msToNextHalfSecond(wall)
            WidgetKind.TIMER -> if (t % 1000 < ROLL_MS) t + FRAME_MS else (t / 1000 + 1) * 1000
            WidgetKind.PROGRESS_RING -> when {
                p["sweep"] == "true" && t < SWEEP_MS -> t + FRAME_MS
                p["pulse"] == "true" -> t + 2 * FRAME_MS
                else -> live(p, t, wall)
            }
            WidgetKind.LEVEL_FILL -> if (p["wave"] == "true") t + 2 * FRAME_MS else live(p, t, wall)
            WidgetKind.DOT_FILL, WidgetKind.HOURGLASS -> t + 2 * FRAME_MS
            WidgetKind.CUP -> if (p["steam"] != "false") t + 4 * FRAME_MS else live(p, t, wall)
            WidgetKind.MOON -> t + 3_600_000
            else -> live(p, t, wall) // otherwise changes only when its variables change
        }
    }

    private fun live(p: Map<String, String>, t: Long, wall: Long): Long? = if (Templates.isLive(p["value"].orEmpty())) t + msToNextSecond(wall) else null

    // ---- clocks -------------------------------------------------------------------------------

    private fun stackedClock(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val h24 = p["format24"]?.toBooleanStrictOrNull() ?: ctx.hour24
        val part = p["part"]
        val style = p["transition"]
        val v = p["brightness"]?.toIntOrNull() ?: 255
        val inMinute = msIntoMinute(ctx.wallClockMs)
        val rolling = p["transition"] != "none" && inMinute < ROLL_MS
        val before = dt.minusMinutes(1)
        val progress = if (rolling) ease(inMinute / ROLL_MS.toDouble()) else null
        val font = PixelFont.byId(p["font"] ?: "4x5")
        val x = (MatrixSpec.SIZE - font.measure("00")) / 2
        if (part == null || part == "hours") drawDigits(out, hourText(before.hour, h24), hourText(dt.hour, h24), x, 1, progress, v, font, style)
        if (part == null || part == "minutes") drawDigits(out, "%02d".format(before.minute), "%02d".format(dt.minute), x, 7, progress, v, font, style)
        if (part != null && part != "seconds") return
        when (p["seconds"]) {
            "blink" -> if (Math.floorMod(ctx.wallClockMs, 1000L) < 500) out[6, 6] = v
            "ring" -> {
                val ring = MatrixSpec.ringIndices
                val head = (inMinute * ring.size / MINUTE_MS).toInt()
                for (k in 0 until 4) {
                    val idx = ring[Math.floorMod(head - k, ring.size)]
                    out.plotMax(idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE, v * (4 - k) / 5)
                }
            }
        }
    }

    private fun analogClock(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val part = p["part"]
        fun shows(name: String) = part == null || part == name
        // Hour ticks: dim marks on the ring, 12/3/6/9 a little brighter.
        if (shows("ticks")) when (p["ticks"]) {
            "none" -> Unit
            "60" -> for (i in MatrixSpec.ringIndices) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = 45
            else -> for (h in 0 until 12) {
                if (p["ticks"] == "4" && h % 3 != 0) continue
                val (x, y) = ringCellAt(h / 12.0)
                out.plotMax(x, y, if (h % 3 == 0) 90 else 40)
            }
        }
        val minutes = dt.minute + dt.second / 60.0
        val hours = (dt.hour % 12) + minutes / 60.0
        when (p["hands"]) {
            "dots" -> {
                if (shows("hour")) blob(out, hours / 12.0, 3.0, 190)
                if (shows("minute")) blob(out, minutes / 60.0, 5.0, 255)
            }
            "sector" -> for (i in MatrixSpec.ledIndices) {
                val x = i % MatrixSpec.SIZE
                val y = i / MatrixSpec.SIZE
                val r = kotlin.math.hypot(x - 6.0, y - 6.0)
                val turn = MatrixSpec.clockwiseAngle(x, y) / (2 * PI)
                if (shows("minute") && r in 3.4..5.5 && turn < minutes / 60.0) out.plotMax(x, y, 110)
                if (shows("hour") && r < 3.4 && turn < hours / 12.0) out.plotMax(x, y, 255)
            }
            else -> {
                fun size(key: String, default: Double, most: Double) = p[key]?.toDoubleOrNull()?.takeIf { it.isFinite() }?.coerceIn(0.0, most) ?: default
                if (shows("hour")) hand(out, hours / 12.0, size("hourLength", 3.4, 7.0), size("hourBright", 170.0, 255.0).toInt())
                if (shows("minute")) hand(out, minutes / 60.0, size("minuteLength", 5.6, 7.0), size("minuteBright", 255.0, 255.0).toInt())
            }
        }
        if (shows("seconds")) when (p["seconds"]) {
            "false" -> Unit
            "hand" -> hand(out, dt.second / 60.0, 5.9, 90)
            "sweep" -> hand(out, (dt.second + dt.nano / 1e9) / 60.0, 5.9, 90)
            else -> ringCellAt(dt.second / 60.0).let { (x, y) -> out[x, y] = 255 }
        }
        if (shows("hub") && p["hands"] != "sector") out[6, 6] = 255
    }

    /** A 2-LED-wide soft dot on an orbit. */
    private fun blob(out: MutableFrame, turn: Double, radius: Double, v: Int) {
        val cx = 6 + sin(2 * PI * turn) * radius
        val cy = 6 - cos(2 * PI * turn) * radius
        for (i in MatrixSpec.ledIndices) {
            val d = kotlin.math.hypot(i % MatrixSpec.SIZE - cx, i / MatrixSpec.SIZE - cy)
            if (d < 1.75) out.plotMax(i % MatrixSpec.SIZE, i / MatrixSpec.SIZE, (v * (1.75 - d).coerceAtMost(1.0)).toInt())
        }
    }

    /** Minutes as the outer arc, hours as a thick inner one, seconds as a dot between them. */
    private fun arcs(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val part = p["part"]
        val minutes = (dt.minute + dt.second / 60.0) / 60
        val hours = ((dt.hour % 12) + minutes) / 12
        for (i in MatrixSpec.ledIndices) {
            val x = i % MatrixSpec.SIZE
            val y = i / MatrixSpec.SIZE
            val r = kotlin.math.hypot(x - 6.0, y - 6.0)
            val turn = MatrixSpec.clockwiseAngle(x, y) / (2 * PI)
            if ((part == null || part == "minute") && r > 5.5) out.plotMax(x, y, if (turn <= minutes) 255 else 22)
            if ((part == null || part == "hour") && r in 2.4..4.1) out.plotMax(x, y, if (turn <= hours) 200 else 16)
        }
        if (p["seconds"] != "false" && (part == null || part == "seconds") && dt.second % 2 == 0) out[6, 6] = 255
    }

    private fun orbits(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val part = p["part"]
        val minutes = (dt.minute + dt.second / 60.0) / 60
        if (part == null || part == "paths") for (i in MatrixSpec.ledIndices) {
            val r = kotlin.math.hypot(i % MatrixSpec.SIZE - 6.0, i / MatrixSpec.SIZE - 6.0)
            if (abs(r - 2.9) < 0.5 || abs(r - 5.1) < 0.5) out.plotMax(i % MatrixSpec.SIZE, i / MatrixSpec.SIZE, 20)
        }
        if (part == null || part == "sun") for ((x, y) in listOf(6 to 6, 5 to 6, 7 to 6, 6 to 5, 6 to 7)) out.plotMax(x, y, if (x == 6 && y == 6) 255 else 110)
        if (part == null || part == "hour") blob(out, ((dt.hour % 12) + minutes) / 12, 2.9, 230)
        if (part == null || part == "minute") blob(out, minutes, 5.1, 255)
        if (p["seconds"] != "false" && (part == null || part == "seconds")) ringCellAt(dt.second / 60.0).let { (x, y) -> out.plotMax(x, y, 150) }
    }

    /** One column per digit of HHMM, least significant bit at the bottom. */
    private fun binary(ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val hour = if (ctx.hour24) dt.hour else (dt.hour % 12).let { if (it == 0) 12 else it }
        listOf(hour / 10, hour % 10, dt.minute / 10, dt.minute % 10).forEachIndexed { c, digit ->
            val x = 1 + c * 3
            for (bit in 0..3) {
                val y = 9 - bit * 2
                val v = if (digit shr bit and 1 == 1) 255 else 28
                out[x, y] = v
                out[x + 1, y] = v
            }
        }
    }

    private fun spinEvery(p: Map<String, String>): Long? = p["spin"]?.toLongOrNull()?.takeIf { it > 0 }?.coerceIn(2_000L, 3_600_000L)

    private fun rolling(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val template = p["value"] ?: "{time:HH}"
        val font = PixelFont.byId(p["font"] ?: "4x5")
        val text = Templates.resolve(template, ctx).trim().take(12)
        if (text.isEmpty()) return
        val into = Math.floorMod(ctx.wallClockMs, 1000L)
        val before = if (into < ROLL_MS && Templates.isLive(template)) {
            Templates.resolve(template, ctx.copy(wallClockMs = ctx.wallClockMs - into - 1)).trim().take(12)
        } else text
        val x = p["x"]?.toIntOrNull()?.coerceIn(-40, 40) ?: ((MatrixSpec.SIZE - font.measure(text)) / 2)
        val y = p["y"]?.toIntOrNull()?.coerceIn(-12, 24) ?: 4
        val v = p["brightness"]?.toIntOrNull()?.coerceIn(0, 255) ?: 255
        val spinAt = spinEvery(p)?.let { Math.floorMod(ctx.wallClockMs, it) }
        if (spinAt != null && spinAt < SPIN_MS) {
            // Slot machine: digits race past and land one after another.
            var cx = x
            text.forEachIndexed { i, ch ->
                val stop = SPIN_MS * (i + 2) / (text.length + 1)
                if (ch.isDigit() && spinAt < stop) {
                    val left = (stop - spinAt) / 70.0
                    val step = floor(left).toInt()
                    fun digit(k: Int) = Math.floorMod(ch - '0' - k, 10).toString()
                    drawDigits(out, digit(step + 1), digit(step), cx, y, 1 - (left - step), v, font)
                } else font.draw(out, ch.toString(), cx, y, v)
                cx += font.width(ch) + font.letterSpacing
            }
            return
        }
        val progress = if (before != text) ease(into / ROLL_MS.toDouble()) else null
        drawDigits(out, before, text, x, y, progress, v, font, p["style"])
    }

    private fun hourRingClock(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val h24 = p["format24"]?.toBooleanStrictOrNull() ?: ctx.hour24
        val part = p["part"]
        val hour = (if (h24) dt.hour else (dt.hour % 12).let { if (it == 0) 12 else it }).toString()
        val font = PixelFont.DOT_5X7
        if (part != "ring") font.draw(out, hour, (MatrixSpec.SIZE - font.measure(hour)) / 2, 3, 255)
        if (part == "hour") return
        val ring = MatrixSpec.ringIndices
        val lit = ring.size * dt.minute / 60
        val blinkOn = Math.floorMod(ctx.wallClockMs, 1000L) < 500
        ring.forEachIndexed { i, idx ->
            val v = when {
                i < lit -> 150
                i == lit -> if (blinkOn) 255 else 60
                else -> 22
            }
            out[idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE] = v
        }
    }

    private fun timer(p: Map<String, String>, t: Long, out: MutableFrame) {
        val inSecond = t % 1000
        val progress = if (t >= 1000 && inSecond < ROLL_MS) ease(inSecond / ROLL_MS.toDouble()) else null
        fun parts(ms: Long): Pair<String, String> {
            val totalS = ms / 1000
            val m = totalS / 60
            // Past 99 minutes switch to hours over minutes.
            return if (m > 99) "%02d".format((m / 60) % 100) to "%02d".format(m % 60) else "%02d".format(m) to "%02d".format(totalS % 60)
        }
        val (topNew, bottomNew) = parts(t)
        val (topOld, bottomOld) = parts((t - 1000).coerceAtLeast(0))
        val font = PixelFont.byId(p["font"] ?: "4x5")
        val x = (MatrixSpec.SIZE - font.measure("00")) / 2
        if (p["part"] != "bottom") drawDigits(out, topOld, topNew, x, 1, progress, 255, font, p["style"])
        if (p["part"] != "top") drawDigits(out, bottomOld, bottomNew, x, 7, progress, 255, font, p["style"])
    }

    // ---- values -------------------------------------------------------------------------------

    private fun progressRing(p: Map<String, String>, t: Long, ctx: RenderContext, out: MutableFrame) {
        var pct = percent(p, ctx).toDouble()
        if (p["sweep"] == "true" && t < SWEEP_MS) pct *= ease(t / SWEEP_MS.toDouble())
        val dim = p["dim"]?.toIntOrNull()?.coerceIn(0, 255) ?: 24
        val pulse = p["pulse"] == "true"
        val start = (p["start"]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0) / 360
        val ccw = p["ccw"] == "true"
        val thick = p["thick"]?.toIntOrNull()?.coerceIn(1, 4) ?: 1
        val segments = p["segments"]?.toIntOrNull()?.coerceIn(0, 24) ?: 0
        val ring = MatrixSpec.ringIndices
        val lit = ((ring.size * pct + 50) / 100).toInt()
        val shift = (start * ring.size).roundToInt()
        fun level(i: Int): Int = when {
            segments > 1 && (i * segments) % ring.size < segments -> 0
            p["part"] == "track" && i < lit || p["part"] == "fill" && i >= lit -> 0
            pulse && i == lit - 1 -> (70 + 185 * (0.5 + 0.5 * cos(2 * PI * t / 1400.0))).toInt()
            i < lit -> 255
            else -> dim
        }
        if (thick == 1) {
            ring.indices.forEach { i -> ring[Math.floorMod((if (ccw) -i else i) + shift, ring.size)].let { out[it % MatrixSpec.SIZE, it / MatrixSpec.SIZE] = level(i) } }
            return
        }
        for (idx in MatrixSpec.ledIndices) {
            val x = idx % MatrixSpec.SIZE
            val y = idx / MatrixSpec.SIZE
            if (kotlin.math.hypot(x - 6.0, y - 6.0) < 6.5 - thick) continue
            val turn = (MatrixSpec.clockwiseAngle(x, y) / (2 * PI) - start).let { if (ccw) -it else it }
            out[x, y] = level(((turn - floor(turn)) * ring.size).toInt().coerceIn(0, ring.size - 1))
        }
    }

    private fun levelFill(p: Map<String, String>, t: Long, ctx: RenderContext, out: MutableFrame) {
        val pct = percent(p, ctx)
        val wave = p["wave"] == "true"
        fun number(key: String, default: Double, most: Double) = p[key]?.toDoubleOrNull()?.takeIf { it.isFinite() }?.coerceIn(0.0, most) ?: default
        val height = number("height", 1.0, 4.0)
        val speed = number("speed", 1.0, 5.0)
        val dim = number("dim", 0.0, 255.0).toInt()
        val from = p["from"]
        for (a in 0 until MatrixSpec.SIZE) {
            val surface = MatrixSpec.SIZE * pct / 100.0 +
                if (wave && pct in 1..99) height * (0.55 * sin(a * 0.85 + t * 0.004 * speed) + 0.25 * sin(a * 1.7 - t * 0.0065 * speed)) else 0.0
            for (b in 0 until MatrixSpec.SIZE) {
                val (x, y) = when (from) {
                    "top" -> a to b
                    "left" -> b to a
                    "right" -> MatrixSpec.SIZE - 1 - b to a
                    else -> a to MatrixSpec.SIZE - 1 - b
                }
                if (!MatrixSpec.isLit(x, y)) continue
                val depth = if (from == "centre") kotlin.math.hypot(x - 6.0, y - 6.0) * 2 else b.toDouble()
                val cover = (surface - depth).coerceIn(0.0, 1.0)
                val v = maxOf((255 * cover).toInt(), dim)
                if (v > 0) out[x, y] = v
            }
        }
    }

    private fun bigValue(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val text = p["value"]?.let { Templates.resolve(it, ctx).trim() }?.toDoubleOrNull()?.toInt()?.coerceIn(0, 999)?.toString() ?: return
        val shown = text + p["unit"].orEmpty().take(2)
        val wanted = p["font"]?.let(PixelFont::byId) ?: PixelFont.DOT_5X7
        // The size asked for, or the small one when the number wouldn't fit.
        val font = if (wanted.measure(shown) <= MatrixSpec.SIZE) wanted else PixelFont.TINY_3X5
        val x = (MatrixSpec.SIZE - font.measure(shown)) / 2
        val y = p["y"]?.toIntOrNull()?.coerceIn(-8, 12) ?: ((MatrixSpec.SIZE - font.height) / 2)
        val grow = if (p["grow"] == "1") 1 else 0
        for (dy in -grow..grow) for (dx in -grow..grow) font.draw(out, shown, x + dx, y + dy, 255)
    }

    private fun bar(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val pct = percent(p, ctx)
        val font = p["font"]?.let(PixelFont::byId) ?: PixelFont.TINY_3X5
        val text = pct.toString()
        val top = p["y"]?.toIntOrNull()?.coerceIn(0, 12) ?: 8
        if (p["part"] != "bar" && p["number"] != "false") font.draw(out, text, (MatrixSpec.SIZE - font.measure(text)) / 2, top - 1 - font.height, 255)
        if (p["part"] == "number") return
        val cols = 1..11
        val lit = cols.count() * pct / 100.0
        val dim = p["dim"]?.toIntOrNull()?.coerceIn(0, 255) ?: 30
        cols.forEachIndexed { i, x ->
            // The last LED glows in proportion, so every percent moves the bar.
            val v = maxOf(dim, ((lit - i).coerceIn(0.0, 1.0) * 255).toInt())
            for (k in 0 until (p["thick"]?.toIntOrNull()?.coerceIn(1, 8) ?: 2)) out[x, top + k] = v
        }
    }

    private fun dotFill(p: Map<String, String>, t: Long, ctx: RenderContext, out: MutableFrame) {
        val order = FILL_ORDERS[p["order"]] ?: BOTTOM_UP
        val count = (order.size * percent(p, ctx) + 50) / 100
        val dim = p["dim"]?.toIntOrNull()?.coerceIn(0, 255) ?: 18
        for (i in order.indices) {
            val idx = order[i]
            val v = when {
                i < count - 1 -> 200
                i == count - 1 -> (110 + 145 * (0.5 + 0.5 * sin(t * 0.006))).toInt()
                else -> dim
            }
            out[idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE] = v
        }
    }

    // ---- helpers ------------------------------------------------------------------------------

    /**
     * Draws two characters at (x, y). Where a character differs between [old] and [new] and a
     * [progress] is given, the old one rolls up out of its cell while the new one rolls in from
     * below, clipped to the cell so neighbouring rows are untouched.
     */
    private fun drawDigits(
        out: MutableFrame, old: String, new: String, x: Int, y: Int, progress: Double?, v: Int,
        font: PixelFont = PixelFont.TINY_3X5, style: String? = null,
    ) {
        var cx = x
        new.forEachIndexed { i, ch ->
            val w = font.width(ch)
            val o = old.getOrNull(i)
            if (progress == null || o == null || o == ch) {
                font.draw(out, ch.toString(), cx, y, v)
            } else {
                val h = font.height
                val scratch = MutableFrame()
                val other = MutableFrame()
                when (style) {
                    "drop" -> {
                        val shift = (progress * (h + 1)).roundToInt()
                        font.draw(scratch, o.toString(), cx, y + shift, v)
                        font.draw(scratch, ch.toString(), cx, y - h - 1 + shift, v)
                    }
                    "slide" -> {
                        val shift = (progress * (w + 1)).roundToInt()
                        font.draw(scratch, o.toString(), cx - shift, y, v)
                        font.draw(scratch, ch.toString(), cx + w + 1 - shift, y, v)
                    }
                    "fade" -> {
                        font.draw(scratch, o.toString(), cx, y, (v * (1 - progress)).toInt())
                        font.draw(scratch, ch.toString(), cx, y, (v * progress).toInt())
                    }
                    "dissolve" -> {
                        font.draw(scratch, o.toString(), cx, y, v)
                        font.draw(other, ch.toString(), cx, y, v)
                        for (yy in y until y + h) for (xx in cx until cx + w) {
                            if (Math.floorMod(xx * 7 + yy * 13 + xx * yy * 5, 17) / 17.0 < progress) scratch[xx, yy] = other[xx, yy]
                        }
                    }
                    "flip" -> {
                        // Folds shut on its middle row, then opens as the new digit.
                        font.draw(other, (if (progress < 0.5) o else ch).toString(), cx, y, v)
                        val open = abs(1 - 2 * progress).coerceAtLeast(0.08)
                        val mid = y + h / 2
                        for (yy in y until y + h) {
                            val src = mid + ((yy - mid) / open).roundToInt()
                            if (src in y until y + h) for (xx in cx until cx + w) scratch[xx, yy] = other[xx, src]
                        }
                    }
                    else -> {
                        val shift = (progress * (h + 1)).roundToInt()
                        font.draw(scratch, o.toString(), cx, y - shift, v)
                        font.draw(scratch, ch.toString(), cx, y + h + 1 - shift, v)
                    }
                }
                for (yy in y until y + h) for (xx in cx until cx + w) out.plotMax(xx, yy, scratch[xx, yy])
            }
            cx += w + font.letterSpacing
        }
    }

    /** Anti-aliased-ish clock hand from the centre: samples along the line, brightest at the tip. */
    private fun hand(out: MutableFrame, turn: Double, length: Double, v: Int) {
        val a = 2 * PI * turn
        var r = 0.0
        while (r <= length) {
            val x = (6 + sin(a) * r).roundToInt()
            val y = (6 - cos(a) * r).roundToInt()
            out.plotMax(x, y, v)
            r += 0.35
        }
    }

    private fun hourText(hour: Int, h24: Boolean) =
        "%02d".format(if (h24) hour else (hour % 12).let { if (it == 0) 12 else it })

    private fun percent(template: String?, ctx: RenderContext): Int =
        template?.let { Templates.resolve(it, ctx).trim().toDoubleOrNull()?.toInt() }?.coerceIn(0, 100) ?: 0

    /** A gauge's value as 0..100, after mapping its own min..max range. */
    private fun percent(p: Map<String, String>, ctx: RenderContext): Int {
        val value = p["value"]?.let { Templates.resolve(it, ctx).trim().toDoubleOrNull() }?.takeIf { it.isFinite() } ?: return 0
        val min = p["min"]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
        val max = p["max"]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 100.0
        return if (max == min) 0 else ((value - min) / (max - min) * 100).toInt().coerceIn(0, 100)
    }

    companion object {
        const val FRAME_MS = 33L
        const val ROLL_MS = 420L
        const val SWEEP_MS = 900L
        const val SPIN_MS = 1_100L
        private const val MINUTE_MS = 60_000L

        /** LED indices bottom row first, left to right within a row. */
        private val BOTTOM_UP: IntArray = MatrixSpec.ledIndices.sortedWith(
            compareByDescending<Int> { it / MatrixSpec.SIZE }.thenBy { it % MatrixSpec.SIZE },
        ).toIntArray()

        private fun byRadius(i: Int) = kotlin.math.hypot(i % MatrixSpec.SIZE - 6.0, i / MatrixSpec.SIZE - 6.0)
        private val FILL_ORDERS: Map<String?, IntArray> = mapOf(
            "spiral" to MatrixSpec.ledIndices.sortedByDescending { byRadius(it).roundToInt() * 10 - MatrixSpec.clockwiseAngle(it % MatrixSpec.SIZE, it / MatrixSpec.SIZE) }.toIntArray(),
            "centre" to MatrixSpec.ledIndices.sortedBy { byRadius(it) }.toIntArray(),
            "scatter" to MatrixSpec.ledIndices.sortedBy { noise(7, it.toLong(), 1) }.toIntArray(),
        )
    }
}

/** Cell on the outer ring nearest to [turn] (0..1 clockwise from 12 o'clock). */
internal fun ringCellAt(turn: Double): Pair<Int, Int> {
    val ring = MatrixSpec.ringIndices
    val idx = ring[Math.floorMod((turn * ring.size).roundToInt(), ring.size)]
    return idx % MatrixSpec.SIZE to idx / MatrixSpec.SIZE
}

internal fun ease(x: Double): Double {
    val c = x.coerceIn(0.0, 1.0)
    return c * c * (3 - 2 * c)
}

/**
 * Safe ranges for generator parameters. Stored looks can come from imports or older versions, so
 * every value is clamped here (NaN and infinities are dropped, falling back to the default)
 * instead of trusting each generator to guard its own loops and divisions.
 */
private val PARAM_RANGES: Map<String, ClosedFloatingPointRange<Double>> = mapOf(
    "periodMs" to 50.0..60_000.0, "fadeMs" to 1.0..60_000.0,
    "arms" to 1.0..12.0, "inner" to 0.0..6.5, "radius" to 0.5..8.0, "trail" to 0.05..8.0, "tail" to 1.0..60.0,
    "segments" to 1.0..32.0, "duty" to 0.0..1.0, "dim" to 0.0..255.0, "width" to 0.1..8.0, "rings" to 1.0..8.0,
    "min" to 0.0..255.0, "max" to 0.0..255.0, "ring" to 0.0..1.0, "density" to 0.0..1.0,
    "bars" to 1.0..13.0, "gap" to 0.0..6.0, "speed" to 0.01..50.0, "amp" to 0.0..1.0, "count" to 1.0..60.0, "spokes" to 1.0..32.0,
    "rockets" to 1.0..5.0, "style" to 0.0..5.0, "spread" to 0.1..3.0, "gravity" to -2.0..3.0, "wind" to -2.0..2.0, "pile" to 0.0..6.0,
    "bright" to 0.0..1.0, "contrast" to 0.2..4.0, "hole" to 0.0..7.0, "reach" to 0.0..9.0, "shiftX" to -12.0..12.0, "shiftY" to -12.0..12.0, "turn" to -360.0..360.0, "mirror" to 0.0..3.0,
)

internal fun sanitize(params: Map<String, Double>): Map<String, Double> {
    if (params.isEmpty()) return params
    val out = HashMap<String, Double>(params.size)
    for ((k, v) in params) {
        if (v.isNaN() || v.isInfinite()) continue
        out[k] = v.coerceIn(PARAM_RANGES[k] ?: -1e6..1e6)
    }
    return out
}

internal fun msIntoMinute(wallClockMs: Long): Long = Math.floorMod(wallClockMs, 60_000L)

internal fun msToNextHalfSecond(wallClockMs: Long): Long = 500 - Math.floorMod(wallClockMs, 500L)

class GeneratorRenderer {
    fun render(source: GeneratorSource, t: Long, out: MutableFrame) {
        val p = sanitize(source.params)
        if (p.keys.none { it in SHAPING }) return draw(source, p, t, out)
        val raw = MutableFrame()
        draw(source, p, t, raw)
        shape(raw, p, out)
    }

    /** The adjustments every generator shares: where its light goes and how hard it is. */
    private fun shape(raw: MutableFrame, p: Map<String, Double>, out: MutableFrame) {
        val bright = p["bright"] ?: 1.0
        val contrast = p["contrast"] ?: 1.0
        val hole = p["hole"] ?: 0.0
        val reach = p["reach"] ?: 9.0
        val mirror = (p["mirror"] ?: 0.0).toInt()
        val angle = (p["turn"] ?: 0.0) * PI / 180
        val dx = p["shiftX"] ?: 0.0
        val dy = p["shiftY"] ?: 0.0
        for (i in MatrixSpec.ledIndices) {
            var x = i % MatrixSpec.SIZE - 6.0
            var y = i / MatrixSpec.SIZE - 6.0
            if (hypot(x, y).let { it < hole || it > reach }) continue
            if (mirror and 1 == 1) x = -abs(x)
            if (mirror and 2 == 2) y = -abs(y)
            x -= dx; y -= dy
            val sx = (6 + x * cos(angle) + y * sin(angle)).roundToInt()
            val sy = (6 - x * sin(angle) + y * cos(angle)).roundToInt()
            val v = Math.pow(raw[sx, sy] / 255.0, contrast) * 255 * bright
            if (v > 0) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = v.roundToInt()
        }
    }

    private fun draw(source: GeneratorSource, p: Map<String, Double>, t: Long, out: MutableFrame) {
        if (moreParticles(source.kind, source.seed, p, t, out)) return
        if (flowParticles(source.kind, source.seed, p, t, out)) return
        when (source.kind) {
            GeneratorKind.GRAVITY, GeneratorKind.FOUNTAIN, GeneratorKind.HELIX,
            GeneratorKind.METEORS, GeneratorKind.AURORA, GeneratorKind.PULSAR,
            GeneratorKind.WARP, GeneratorKind.RAIN ->
                particles(source.kind, source.seed, p, t, out)
            GeneratorKind.FIREWORKS -> fireworks(source.seed, p, t, out)
            GeneratorKind.LIGHTNING -> lightning(source.seed, p, t, out)
            GeneratorKind.FLAME -> flame(source.seed, p, t, out)
            GeneratorKind.WAVEFORM -> waveform(source.seed, p, t, out)
            GeneratorKind.SPIRAL -> spiral(p, t, out)
            GeneratorKind.PLASMA -> plasma(source.seed, p, t, out)
            GeneratorKind.SNAKE -> snake(source.seed, p, t, out)
            GeneratorKind.CONFETTI -> confetti(source.seed, p, t, out)
            GeneratorKind.ATOM -> atom(p, t, out)
            GeneratorKind.BREATHE -> {
                val period = p["periodMs"] ?: 3000.0
                val min = p["min"] ?: 0.0
                val max = p["max"] ?: 255.0
                val phase = 0.5 - 0.5 * cos(2 * PI * (t % period.toLong().coerceAtLeast(1)) / period)
                fill(out, (min + (max - min) * phase).toInt(), ringOnly = (p["ring"] ?: 0.0) > 0)
            }
            GeneratorKind.HEARTBEAT -> {
                val period = (p["periodMs"] ?: 1400.0).toLong().coerceAtLeast(400)
                val max = p["max"] ?: 255.0
                val x = (t % period).toDouble() / period
                // Two beats at 0 and 0.22 of the cycle, each a fast attack and slower decay.
                fun beat(at: Double, strength: Double): Double {
                    val d = x - at
                    return if (d < 0 || d > 0.2) 0.0 else strength * (if (d < 0.04) d / 0.04 else 1 - (d - 0.04) / 0.16)
                }
                val v = (max * maxOf(beat(0.0, 1.0), beat(0.22, 0.7))).toInt()
                fill(out, v, ringOnly = (p["ring"] ?: 0.0) > 0)
            }
            GeneratorKind.SPARKLE -> {
                val density = (p["density"] ?: 0.15).coerceIn(0.0, 1.0)
                val fade = (p["fadeMs"] ?: 600.0).toLong().coerceAtLeast(1)
                for (i in MatrixSpec.ledIndices) {
                    // Each LED gets its own phase so sparkles don't all change at once.
                    val offset = hash(source.seed, i.toLong(), -1) % fade
                    val slot = (t + offset) / fade
                    val r = (hash(source.seed, i.toLong(), slot) % 10_000) / 10_000.0
                    if (r < density) {
                        val within = ((t + offset) % fade).toDouble() / fade
                        out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = (255 * sin(PI * within)).toInt()
                    }
                }
            }
            GeneratorKind.RIPPLE -> {
                val period = p["periodMs"] ?: 1500.0
                val width = p["width"] ?: 1.2
                val rings = (p["rings"] ?: 1.0).toInt().coerceIn(1, 4)
                val maxR = hypot(6.5, 6.5)
                for (k in 0 until rings) {
                    val phase = ((t + k * period / rings) % period) / period
                    val radius = phase * maxR
                    val fadeOut = 1 - phase * 0.6
                    for (i in MatrixSpec.ledIndices) {
                        val x = i % MatrixSpec.SIZE
                        val y = i / MatrixSpec.SIZE
                        val delta = abs(hypot(x - 6.0, y - 6.0) - radius)
                        if (delta < width) out.plotMax(x, y, (255 * (1 - delta / width) * fadeOut).toInt())
                    }
                }
            }
            GeneratorKind.ORBIT -> {
                val period = p["periodMs"] ?: 1200.0
                val tail = (p["tail"] ?: 8.0).toInt().coerceAtLeast(1)
                val ring = MatrixSpec.ringIndices
                val pos = (t % period.toLong().coerceAtLeast(1)) / period * ring.size
                val head = pos.toInt()
                val frac = pos - head
                for (k in 0..tail) {
                    val idx = ring[Math.floorMod(head - k + 1, ring.size)]
                    // Sub-pixel motion: the leading cell fades in as the comet approaches it.
                    val strength = if (k == 0) frac else (1.0 - (k - 1 + frac) / tail).coerceAtLeast(0.0)
                    out.plotMax(idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE, (255 * strength * strength).toInt())
                }
            }
            GeneratorKind.EQUALIZER -> {
                val bars = (p["bars"] ?: 6.0).toInt().coerceIn(1, 13)
                val gap = (p["gap"] ?: 1.0).toInt().coerceIn(0, 2)
                val speed = p["speed"] ?: 1.0
                val amp = (p["amp"] ?: 1.0).coerceIn(0.0, 1.0)
                val width = ((MatrixSpec.SIZE + gap) / bars - gap).coerceAtLeast(1)
                val total = bars * width + (bars - 1) * gap
                val startX = (MatrixSpec.SIZE - total) / 2
                val time = t / 1000.0 * speed
                for (b in 0 until bars) {
                    val seedA = 1.3 + (hash(source.seed, b.toLong(), 7) % 1000) / 400.0
                    val seedB = 2.1 + (hash(source.seed, b.toLong(), 11) % 1000) / 300.0
                    val level = 0.5 + 0.3 * sin(time * seedA * 2 + b) + 0.2 * sin(time * seedB * 3.1 + b * 2.3)
                    val half = (level.coerceIn(0.05, 1.0) * 6.0 * amp)
                    for (dx in 0 until width) {
                        val x = startX + b * (width + gap) + dx
                        for (y in 0 until MatrixSpec.SIZE) {
                            val d = abs(y - 6.0)
                            if (d <= half) out.plotMax(x, y, (255 * (1 - 0.55 * d / 6.5)).toInt())
                            else if (d <= half + 1) out.plotMax(x, y, (90 * (half + 1 - d)).toInt())
                        }
                    }
                }
            }
            GeneratorKind.SPIN -> {
                val period = p["periodMs"] ?: 1600.0
                val arms = (p["arms"] ?: 1.0).toInt().coerceIn(1, 12)
                val radius = p["radius"] ?: 6.6
                val inner = p["inner"] ?: 0.0
                val trail = (p["trail"] ?: 1.6).coerceAtLeast(0.1)
                val rotation = 2 * PI * (t % period.toLong().coerceAtLeast(1)) / period
                val sector = 2 * PI / arms
                for (i in MatrixSpec.ledIndices) {
                    val x = i % MatrixSpec.SIZE
                    val y = i / MatrixSpec.SIZE
                    val r = hypot(x - 6.0, y - 6.0)
                    if (r > radius || r < inner) continue
                    // Angle behind the leading edge of the nearest arm.
                    val behind = Math.floorMod(((rotation - MatrixSpec.clockwiseAngle(x, y)) * 1000).toLong(), (sector * 1000).toLong()) / 1000.0
                    if (behind < trail) out.plotMax(x, y, (255 * (1 - behind / trail)).let { it * it / 255 }.toInt())
                }
            }
            GeneratorKind.CHASE -> {
                val period = p["periodMs"] ?: 1200.0
                val segments = (p["segments"] ?: 4.0).coerceAtLeast(1.0)
                val duty = (p["duty"] ?: 0.5).coerceIn(0.05, 0.95)
                val dim = (p["dim"] ?: 20.0).toInt()
                val ring = MatrixSpec.ringIndices
                val shift = (t % period.toLong().coerceAtLeast(1)) / period
                ring.forEachIndexed { i, idx ->
                    val pos = (i.toDouble() / ring.size + shift) * segments
                    val v = if (pos - floor(pos) < duty) 255 else dim
                    out.plotMax(idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE, v)
                }
            }
            GeneratorKind.RISE -> {
                val count = (p["count"] ?: 7.0).toInt().coerceIn(1, 30)
                val speed = p["speed"] ?: 4.0
                for (k in 0 until count) {
                    val x = (hash(source.seed, k.toLong(), 3) % MatrixSpec.SIZE).toInt()
                    val rate = speed * (0.6 + (hash(source.seed, k.toLong(), 5) % 1000) / 1250.0)
                    val offset = (hash(source.seed, k.toLong(), 9) % 1000) / 1000.0 * 17
                    val travel = (t / 1000.0 * rate + offset) % 17.0
                    val y = MatrixSpec.SIZE + 1 - travel
                    val wobble = if (sin(t / 300.0 + k) > 0.6) 1 else 0
                    val cy = floor(y).toInt()
                    out.plotMax(x + wobble, cy, 230)
                    out.plotMax(x + wobble, cy + 1, 70)
                }
            }
            GeneratorKind.SCAN -> {
                val period = p["periodMs"] ?: 2000.0
                val phase = (t % period.toLong().coerceAtLeast(1)) / period
                val tri = if (phase < 0.5) phase * 2 else 2 - phase * 2
                val pos = tri * (MatrixSpec.SIZE - 1)
                val down = phase < 0.5
                for (y in 0 until MatrixSpec.SIZE) {
                    val d = if (down) pos - y else y - pos
                    val v = when {
                        abs(pos - y) < 0.5 -> 255
                        d in 0.0..3.0 -> (110 * (1 - d / 3)).toInt()
                        else -> 0
                    }
                    if (v > 0) for (x in MatrixSpec.rowSpan(y)) out.plotMax(x, y, v)
                }
            }
            GeneratorKind.BURST -> {
                val period = p["periodMs"] ?: 900.0
                val spokes = (p["spokes"] ?: 8.0).toInt().coerceIn(2, 16)
                val phase = (t % period.toLong().coerceAtLeast(1)) / period
                val front = 1.0 + phase * 6.5
                val fade = 1 - phase
                for (i in MatrixSpec.ledIndices) {
                    val x = i % MatrixSpec.SIZE
                    val y = i / MatrixSpec.SIZE
                    val r = hypot(x - 6.0, y - 6.0)
                    if (r < 0.5 || r > front) continue
                    val a = MatrixSpec.clockwiseAngle(x, y) / (2 * PI) * spokes
                    val off = abs(a - Math.round(a))
                    if (off < 0.5 * spokes / (2 * PI * r).coerceAtLeast(1.0) + 0.06) {
                        val tail = ((r - (front - 3)) / 3).coerceIn(0.0, 1.0)
                        out.plotMax(x, y, (255 * tail * fade).toInt())
                    }
                }
            }
            else -> Unit // handled above
        }
    }

    private fun fill(out: MutableFrame, v: Int, ringOnly: Boolean) {
        val cells = if (ringOnly) MatrixSpec.ringIndices else MatrixSpec.ledIndices
        for (i in cells) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = v
    }

    private fun hash(seed: Long, a: Long, b: Long): Long {
        var h = seed * 0x9E3779B97F4A7C15uL.toLong() + a * 0xBF58476D1CE4E5B9uL.toLong() + b * 0x94D049BB133111EBuL.toLong()
        h = (h xor (h ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
        h = (h xor (h ushr 27)) * 0x94D049BB133111EBuL.toLong()
        h = h xor (h ushr 31)
        return h and Long.MAX_VALUE
    }

    companion object {
        /** Generators are continuous; they are sampled at this interval (≈30 fps) and capped by the engine. */
        const val FRAME_MS: Long = 33
        private val SHAPING = setOf("bright", "contrast", "hole", "reach", "shiftX", "shiftY", "turn", "mirror")
    }
}

internal fun msToNextSecond(wallClockMs: Long): Long = 1000 - Math.floorMod(wallClockMs, 1000L)
