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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Frame-by-frame animation playback. Decoded frames are cached by their Base64 string. */
class FramesRenderer {
    private val cache = object : LinkedHashMap<String, Frame>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Frame>?) = size > 512
    }

    private fun decode(pixels: String): Frame = synchronized(cache) { cache.getOrPut(pixels) { Frame.fromBase64(pixels) } }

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
    fun render(source: WidgetSource, ctx: RenderContext, out: MutableFrame) {
        val p = source.params
        when (source.kind) {
            WidgetKind.CLOCK_STACKED -> {
                val dt = ctx.dateTime
                val h24 = p["format24"]?.toBooleanStrictOrNull() ?: true
                val hour = if (h24) dt.hour else (dt.hour % 12).let { if (it == 0) 12 else it }
                val font = PixelFont.TINY_3X5
                val v = p["brightness"]?.toIntOrNull() ?: 255
                font.draw(out, "%02d".format(hour), 3, 1, v)
                font.draw(out, "%02d".format(dt.minute), 3, 7, v)
            }
            WidgetKind.PROGRESS_RING -> {
                val pct = percent(p["value"], ctx)
                val dim = p["dim"]?.toIntOrNull() ?: 24
                val ring = MatrixSpec.ringIndices
                val lit = (ring.size * pct + 50) / 100
                ring.forEachIndexed { i, idx ->
                    out[idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE] = if (i < lit) 255 else dim
                }
            }
            WidgetKind.LEVEL_FILL -> {
                val pct = percent(p["value"], ctx)
                val levelRows = MatrixSpec.SIZE * pct / 100.0
                for (y in 0 until MatrixSpec.SIZE) {
                    val rowFromBottom = MatrixSpec.SIZE - 1 - y
                    val cover = (levelRows - rowFromBottom).coerceIn(0.0, 1.0)
                    if (cover <= 0) continue
                    val v = (255 * cover).toInt()
                    for (x in MatrixSpec.rowSpan(y)) out[x, y] = v
                }
            }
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

    fun nextChangeAt(source: WidgetSource, t: Long, ctx: RenderContext): Long? = when (source.kind) {
        WidgetKind.CLOCK_STACKED -> t + msToNextSecond(ctx.wallClockMs)
        else -> null // changes only when its variables change
    }

    private fun percent(template: String?, ctx: RenderContext): Int =
        template?.let { Templates.resolve(it, ctx).trim().toDoubleOrNull()?.toInt() }?.coerceIn(0, 100) ?: 0
}

class GeneratorRenderer {
    fun render(source: GeneratorSource, t: Long, out: MutableFrame) {
        val p = source.params
        when (source.kind) {
            GeneratorKind.BREATHE -> {
                val period = p["periodMs"] ?: 3000.0
                val min = p["min"] ?: 0.0
                val max = p["max"] ?: 255.0
                val phase = 0.5 - 0.5 * cos(2 * PI * (t % period.toLong().coerceAtLeast(1)) / period)
                val v = (min + (max - min) * phase).toInt()
                for (i in MatrixSpec.ledIndices) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = v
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
                        val v = (255 * sin(PI * within)).toInt()
                        out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = v
                    }
                }
            }
            GeneratorKind.RIPPLE -> {
                val period = p["periodMs"] ?: 1500.0
                val width = p["width"] ?: 1.2
                val maxR = hypot(6.5, 6.5)
                val radius = (t % period.toLong().coerceAtLeast(1)) / period * maxR
                for (i in MatrixSpec.ledIndices) {
                    val x = i % MatrixSpec.SIZE
                    val y = i / MatrixSpec.SIZE
                    val d = hypot(x - 6.0, y - 6.0)
                    val delta = kotlin.math.abs(d - radius)
                    if (delta < width) out[x, y] = (255 * (1 - delta / width)).toInt()
                }
            }
            GeneratorKind.ORBIT -> {
                val period = p["periodMs"] ?: 1200.0
                val tail = (p["tail"] ?: 8.0).toInt().coerceAtLeast(1)
                val ring = MatrixSpec.ringIndices
                val head = ((t % period.toLong().coerceAtLeast(1)) / period * ring.size).toInt()
                for (k in 0 until tail) {
                    val idx = ring[Math.floorMod(head - k, ring.size)]
                    out[idx % MatrixSpec.SIZE, idx / MatrixSpec.SIZE] = 255 * (tail - k) / tail
                }
            }
        }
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
