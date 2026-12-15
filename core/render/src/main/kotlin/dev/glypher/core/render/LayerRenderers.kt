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
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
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
        val font = PixelFont.byId(source.font)
        val text = Templates.resolve(source.template, ctx)
        if (text.isEmpty()) return
        val width = font.measure(text)
        val marquee = source.mode == TextMode.MARQUEE || (source.mode == TextMode.AUTO && width > MatrixSpec.SIZE)
        val value = source.brightness.coerceIn(0, 255)
        if (!marquee) {
            val x = when (source.align) {
                TextAlign.START -> 0
                TextAlign.CENTER -> (MatrixSpec.SIZE - width) / 2
                TextAlign.END -> MatrixSpec.SIZE - width
            }
            font.draw(out, text, x, source.y, value)
            return
        }
        val period = width + source.gap.coerceAtLeast(1)
        val shift = floor(t * source.speed.coerceAtLeast(0.1f) / 1000.0).toLong()
        val x0 = MatrixSpec.SIZE - Math.floorMod(shift, period.toLong()).toInt()
        font.draw(out, text, x0, source.y, value)
        font.draw(out, text, x0 - period, source.y, value)
        font.draw(out, text, x0 + period, source.y, value)
    }

    fun nextChangeAt(source: TextSource, t: Long, ctx: RenderContext): Long? {
        val font = PixelFont.byId(source.font)
        val width = font.measure(Templates.resolve(source.template, ctx))
        val marquee = source.mode == TextMode.MARQUEE || (source.mode == TextMode.AUTO && width > MatrixSpec.SIZE)
        val step = (1000.0 / source.speed.coerceAtLeast(0.1f)).toLong().coerceAtLeast(1)
        val scroll = if (marquee) (t / step + 1) * step else null
        val clock = if (Templates.usesTime(source.template)) t + msToNextSecond(ctx.wallClockMs) else null
        return listOfNotNull(scroll, clock).minOrNull()
    }
}

class WidgetRenderer {
    fun render(source: WidgetSource, t: Long, ctx: RenderContext, out: MutableFrame) {
        val p = source.params
        when (source.kind) {
            WidgetKind.CLOCK_STACKED -> stackedClock(p, ctx, out)
            WidgetKind.CLOCK_ANALOG -> analogClock(p, ctx, out)
            WidgetKind.CLOCK_HOUR_RING -> hourRingClock(p, ctx, out)
            WidgetKind.TIMER -> timer(t, out)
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
                if (p["seconds"] == "false") t + (MINUTE_MS - msIntoMinute(wall)) else t + msToNextSecond(wall)
            WidgetKind.CLOCK_HOUR_RING -> t + msToNextHalfSecond(wall)
            WidgetKind.TIMER -> if (t % 1000 < ROLL_MS) t + FRAME_MS else (t / 1000 + 1) * 1000
            WidgetKind.PROGRESS_RING -> when {
                p["sweep"] == "true" && t < SWEEP_MS -> t + FRAME_MS
                p["pulse"] == "true" -> t + 2 * FRAME_MS
                else -> null
            }
            WidgetKind.LEVEL_FILL -> if (p["wave"] == "true") t + 2 * FRAME_MS else null
            WidgetKind.DOT_FILL -> t + 2 * FRAME_MS
            else -> null // changes only when its variables change
        }
    }

    // ---- clocks -------------------------------------------------------------------------------

    private fun stackedClock(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val h24 = p["format24"]?.toBooleanStrictOrNull() ?: true
        val v = p["brightness"]?.toIntOrNull() ?: 255
        val inMinute = msIntoMinute(ctx.wallClockMs)
        val rolling = p["transition"] != "none" && inMinute < ROLL_MS
        val before = dt.minusMinutes(1)
        val progress = if (rolling) ease(inMinute / ROLL_MS.toDouble()) else null
        val font = PixelFont.byId(p["font"] ?: "4x5")
        val x = (MatrixSpec.SIZE - font.measure("00")) / 2
        drawDigits(out, hourText(before.hour, h24), hourText(dt.hour, h24), x, 1, progress, v, font)
        drawDigits(out, "%02d".format(before.minute), "%02d".format(dt.minute), x, 7, progress, v, font)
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
        // Hour ticks: dim marks on the ring, 12/3/6/9 a little brighter.
        for (h in 0 until 12) {
            val (x, y) = ringCellAt(h / 12.0)
            out.plotMax(x, y, if (h % 3 == 0) 90 else 40)
        }
        val minutes = dt.minute + dt.second / 60.0
        val hours = (dt.hour % 12) + minutes / 60.0
        hand(out, hours / 12.0, 3.4, 170)
        hand(out, minutes / 60.0, 5.6, 255)
        if (p["seconds"] != "false") {
            val (x, y) = ringCellAt(dt.second / 60.0)
            out[x, y] = 255
        }
        out[6, 6] = 255
    }

    private fun hourRingClock(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val dt = ctx.dateTime
        val h24 = p["format24"]?.toBooleanStrictOrNull() ?: true
        val hour = (if (h24) dt.hour else (dt.hour % 12).let { if (it == 0) 12 else it }).toString()
        val font = PixelFont.DOT_5X7
        font.draw(out, hour, (MatrixSpec.SIZE - font.measure(hour)) / 2, 3, 255)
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

    private fun timer(t: Long, out: MutableFrame) {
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
        drawDigits(out, topOld, topNew, 2, 1, progress, 255, PixelFont.BOLD_4X5)
        drawDigits(out, bottomOld, bottomNew, 2, 7, progress, 255, PixelFont.BOLD_4X5)
    }

    // ---- values -------------------------------------------------------------------------------

    private fun progressRing(p: Map<String, String>, t: Long, ctx: RenderContext, out: MutableFrame) {
        var pct = percent(p["value"], ctx).toDouble()
        if (p["sweep"] == "true" && t < SWEEP_MS) pct *= ease(t / SWEEP_MS.toDouble())
        val dim = p["dim"]?.toIntOrNull() ?: 24
        val ring = MatrixSpec.ringIndices
        val lit = ((ring.size * pct + 50) / 100).toInt()
        val pulse = p["pulse"] == "true"
        ring.forEachIndexed { i, idx ->
            val v = when {
                pulse && i == lit - 1 -> (70 + 185 * (0.5 + 0.5 * cos(2 * PI * t / 1400.0))).toInt()
                i < lit -> 255
                else -> dim
            }
            out[idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE] = v
        }
    }

    private fun levelFill(p: Map<String, String>, t: Long, ctx: RenderContext, out: MutableFrame) {
        val pct = percent(p["value"], ctx)
        val wave = p["wave"] == "true"
        for (x in 0 until MatrixSpec.SIZE) {
            val surface = MatrixSpec.SIZE * pct / 100.0 +
                if (wave && pct in 1..99) 0.55 * sin(x * 0.85 + t * 0.004) + 0.25 * sin(x * 1.7 - t * 0.0065) else 0.0
            for (y in 0 until MatrixSpec.SIZE) {
                if (!MatrixSpec.isLit(x, y)) continue
                val rowFromBottom = MatrixSpec.SIZE - 1 - y
                val cover = (surface - rowFromBottom).coerceIn(0.0, 1.0)
                if (cover > 0) out[x, y] = (255 * cover).toInt()
            }
        }
    }

    private fun bigValue(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val text = p["value"]?.let { Templates.resolve(it, ctx).trim() }?.toDoubleOrNull()?.toInt()?.coerceIn(0, 999)?.toString() ?: return
        val font = if (text.length <= 2) PixelFont.DOT_5X7 else PixelFont.TINY_3X5
        val y = if (font == PixelFont.DOT_5X7) 3 else 4
        font.draw(out, text, (MatrixSpec.SIZE - font.measure(text)) / 2, y, 255)
    }

    private fun bar(p: Map<String, String>, ctx: RenderContext, out: MutableFrame) {
        val pct = percent(p["value"], ctx)
        val font = PixelFont.TINY_3X5
        val text = pct.toString()
        font.draw(out, text, (MatrixSpec.SIZE - font.measure(text)) / 2, 2, 255)
        val cols = 1..11
        val lit = (cols.count() * pct + 50) / 100
        cols.forEachIndexed { i, x ->
            val v = if (i < lit) 255 else 30
            out[x, 8] = v
            out[x, 9] = v
        }
    }

    private fun dotFill(p: Map<String, String>, t: Long, ctx: RenderContext, out: MutableFrame) {
        val pct = percent(p["value"], ctx)
        val count = (BOTTOM_UP.size * pct + 50) / 100
        for (i in 0 until BOTTOM_UP.size) {
            val idx = BOTTOM_UP[i]
            val v = when {
                i < count - 1 -> 200
                i == count - 1 -> (110 + 145 * (0.5 + 0.5 * sin(t * 0.006))).toInt()
                else -> 18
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
        font: PixelFont = PixelFont.TINY_3X5,
    ) {
        var cx = x
        new.forEachIndexed { i, ch ->
            val w = font.width(ch)
            val o = old.getOrNull(i)
            if (progress == null || o == null || o == ch) {
                font.draw(out, ch.toString(), cx, y, v)
            } else {
                val shift = (progress * (font.height + 1)).roundToInt()
                val scratch = MutableFrame()
                font.draw(scratch, o.toString(), cx, y - shift, v)
                font.draw(scratch, ch.toString(), cx, y + font.height + 1 - shift, v)
                for (yy in y until y + font.height) for (xx in cx until cx + w) out.plotMax(xx, yy, scratch[xx, yy])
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

    companion object {
        const val FRAME_MS = 33L
        const val ROLL_MS = 420L
        const val SWEEP_MS = 900L
        private const val MINUTE_MS = 60_000L

        /** LED indices bottom row first, left to right within a row. */
        private val BOTTOM_UP: IntArray = MatrixSpec.ledIndices.sortedWith(
            compareByDescending<Int> { it / MatrixSpec.SIZE }.thenBy { it % MatrixSpec.SIZE },
        ).toIntArray()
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
        when (source.kind) {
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
    }
}

internal fun msToNextSecond(wallClockMs: Long): Long = 1000 - Math.floorMod(wallClockMs, 1000L)
