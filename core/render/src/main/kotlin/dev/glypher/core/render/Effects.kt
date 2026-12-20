package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.LayerEffect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Live effects on one layer's finished picture. Pure functions of the picture and time. */
object Effects {
    private const val N = MatrixSpec.SIZE
    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

    /** False for effects that only reshape the picture, so a still layer can stay asleep. */
    fun moves(kind: EffectKind): Boolean = kind < EffectKind.GLOW

    fun label(kind: EffectKind): String = when (kind) {
        EffectKind.SCROLL_X -> "Scroll sideways"
        EffectKind.SCROLL_Y -> "Scroll up"
        EffectKind.TYPE_ON -> "Type on"
        EffectKind.RAIN_LIT -> "Rain on it"
        EffectKind.HARD_EDGE -> "Hard edges"
        else -> kind.name.lowercase().replaceFirstChar { it.uppercase() }
    }

    /** Lays [effects] over a finished picture. ECHO needs a layer's earlier moments, so it does nothing here. */
    fun finish(frame: Frame, effects: List<LayerEffect>, t: Long): Frame {
        if (effects.isEmpty()) return frame
        val px = effects.fold(IntArray(MatrixSpec.CELLS) { frame[it] }) { acc, e -> apply(e, acc, t) }
        return MutableFrame().also { out -> for (i in MatrixSpec.ledIndices) out[i % N, i / N] = px[i].coerceIn(0, 255) }.toFrame()
    }

    /** Effects that make sense over a whole picture. */
    val FINISHES: List<EffectKind> = EffectKind.entries - EffectKind.ECHO

    /** [kind] at a strength and pace that show it off. */
    fun starter(kind: EffectKind) = LayerEffect(
        kind,
        amount = when (kind) {
            EffectKind.SHAKE, EffectKind.BOB, EffectKind.WOBBLE, EffectKind.GLOW, EffectKind.PIXELATE -> 0.4f
            EffectKind.PULSE, EffectKind.BLINK, EffectKind.STROBE, EffectKind.SPOTLIGHT, EffectKind.SHIMMER, EffectKind.EVAPORATE, EffectKind.INVERT, EffectKind.STROKE, EffectKind.RAIN_LIT -> 0.9f
            else -> 0.6f
        },
        periodMs = when (kind) {
            EffectKind.SPIN, EffectKind.SCROLL_X, EffectKind.SCROLL_Y, EffectKind.TYPE_ON, EffectKind.SPOTLIGHT, EffectKind.EVAPORATE, EffectKind.CRUMBLE, EffectKind.SNOWFALL, EffectKind.DUST, EffectKind.ORBITERS -> 2_400
            else -> 1_200
        },
    )

    internal fun amount(e: LayerEffect): Float = if (e.amount.isNaN()) 0.5f else e.amount.coerceIn(0f, 1f)

    internal fun apply(e: LayerEffect, px: IntArray, t: Long): IntArray {
        val a = amount(e)
        val period = e.periodMs.coerceIn(80, 60_000)
        val shift = e.phase.let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }
        val phase = (Math.floorMod(t, period.toLong()).toFloat() / period + shift) % 1f
        val size = e.size.let { if (it.isNaN()) 0.5f else it.coerceIn(0f, 1f) }
        val turn = 2 * PI * phase
        val wave = sin(turn).toFloat()
        return when (e.kind) {
            EffectKind.PULSE -> level(px, 1 - a * (0.5f - 0.5f * cos(turn).toFloat()))
            EffectKind.BLINK -> level(px, if (phase < 0.5f) 1f else 1 - a)
            EffectKind.STROBE -> level(px, if (phase < 0.12f || phase in 0.2f..0.3f) 1f else 1 - a)
            EffectKind.TWINKLE -> each(px) { i, v -> (v * (1 - a * (0.5f + 0.5f * sin(turn + rank(i) * 40).toFloat()))).toInt() }
            EffectKind.SHIMMER -> each(px) { i, v ->
                // The band runs along the chosen direction; 90 degrees keeps the classic diagonal.
                val along = if (e.angle == 90) (i % N + i / N) / 24f else (0.5 + ((i % N - 6) * cos(e.angle * PI / 180) - (i / N - 6) * sin(e.angle * PI / 180)) / 13).toFloat()
                val d = abs(along - (phase * 1.6f - 0.3f))
                (v * (1 - a * 0.85f * (d / (0.08f + size * 0.28f)).coerceAtMost(1f))).toInt()
            }
            EffectKind.RADIATE -> each(px) { i, v -> (v * (1 - a * (0.5f - 0.5f * cos(2 * PI * (radius(i) / 6.0 - phase)).toFloat()))).toInt() }
            EffectKind.SHAKE -> if (phase > 0.55f) px else move(px, (if ((phase * 20).toInt() % 2 == 0) 1 else -1) * (1 + 2 * a).roundToInt(), 0)
            EffectKind.WOBBLE -> move(px, (wave * 4 * a).roundToInt(), 0)
            EffectKind.BOB -> move(px, 0, (wave * 4 * a).roundToInt())
            EffectKind.WAVE -> sample(px) { x, y -> (x + (sin(turn + y * 0.75) * 3.2 * a).roundToInt()) to y }
            EffectKind.SWING -> rotate(px, wave * a * 0.9)
            EffectKind.SPIN -> rotate(px, turn)
            EffectKind.ZOOM -> {
                val k = 1 + a * 0.7 * wave
                sample(px) { x, y -> (6 + (x - 6) / k).roundToInt() to (6 + (y - 6) / k).roundToInt() }
            }
            EffectKind.SCROLL_X -> (phase * N).toInt().let { s -> sample(px) { x, y -> (x + s) % N to y } }
            EffectKind.SCROLL_Y -> (phase * N).toInt().let { s -> sample(px) { x, y -> x to (y + s) % N } }
            EffectKind.GLITCH -> {
                val slot = t / 90
                if (rank((Math.floorMod(slot * 37, 169L)).toInt()) > 0.25f + 0.5f * a) px
                else sample(px) { x, y -> Math.floorMod(slot * 7 + y * 31L, 11L).toInt().let { r -> if (r < 4) x + r - 2 else x } to y }
            }
            EffectKind.TYPE_ON -> (phase * (N + 5)).let { front -> each(px) { i, v -> if (i % N < front) v else 0 } }
            EffectKind.SPOTLIGHT -> {
                val cx = 6 + 3.6 * cos(turn)
                val cy = 6 + 3.6 * sin(turn)
                each(px) { i, v -> (v * (1 - a * (hypot(i % N - cx, i / N - cy) / 3.4 - 0.5).coerceIn(0.0, 1.0))).toInt() }
            }
            EffectKind.EVAPORATE -> (0.5f - 0.5f * cos(turn).toFloat()).let { gone -> each(px) { i, v -> if (rank(i) < gone * a * 1.05f) 0 else v } }
            EffectKind.SPARKS, EffectKind.EMBERS, EffectKind.DRIP, EffectKind.SNOWFALL, EffectKind.ORBITERS, EffectKind.DUST, EffectKind.FIREWORK ->
                emit(e.kind, px, t + (shift * period).toLong(), period, a, size, e.angle)
            EffectKind.CRUMBLE -> {
                // Falls apart from the bottom up, then builds itself again.
                val gone = (0.5f - 0.5f * cos(turn).toFloat()) * a * 1.3f
                val out = IntArray(px.size)
                for (i in px.indices) if (px[i] > 0) {
                    val loose = (gone - rank(i) * 0.6f - (N - 1 - i / N) / 40f).coerceAtLeast(0f)
                    val x = i % N + (loose * 6 * (rank(i * 3 + 1) - 0.5f)).roundToInt()
                    val y = i / N + (loose * loose * 22).roundToInt()
                    if (MatrixSpec.isLit(x, y)) out[y * N + x] = maxOf(out[y * N + x], (px[i] * (1 - loose).coerceAtLeast(0f)).toInt())
                }
                out
            }
            EffectKind.SHOCKWAVE -> {
                // A ring runs out from the centre and pushes the picture aside as it passes.
                val front = phase * 12
                sample(px) { x, y ->
                    val r = hypot(x - 6.0, y - 6.0)
                    val push = if (r < 0.1) 0.0 else sin(((r - front) / (1 + size * 3)).coerceIn(-1.0, 1.0) * PI) * 3 * a / r
                    (x - (x - 6) * push).roundToInt() to (y - (y - 6) * push).roundToInt()
                }
            }
            EffectKind.RAIN_LIT -> each(px) { i, v ->
                // Drops run down unseen until they cross something lit.
                val own = rank(i % N * 17 + 3)
                val head = ((phase * (1 + (own * 2).toInt()) + own) % 1f) * (N + 6)
                val behind = head - i / N
                (v * (1 - a) + if (behind in 0f..(2 + size * 5)) v * a * (1 - behind / (2 + size * 5)) else 0f).toInt()
            }
            EffectKind.STROKE -> {
                // A light runs round the outline.
                each(px) { i, v ->
                    if (v == 0 || !edge(px, i)) (v * (1 - a)).toInt()
                    else {
                        val at = (MatrixSpec.clockwiseAngle(i % N, i / N) / (2 * PI)).toFloat()
                        val behind = (phase - at + 1) % 1f
                        (v * (1 - a + a * (1 - behind / (0.15f + size * 0.6f)).coerceAtLeast(0f))).toInt()
                    }
                }
            }
            EffectKind.HEARTBEAT -> {
                fun beat(at: Float) = (1 - abs(phase - at) / 0.09f).coerceAtLeast(0f)
                val k = 1 + a * 0.45 * maxOf(beat(0.12f), beat(0.34f) * 0.7f)
                sample(px) { x, y -> (6 + (x - 6) / k).roundToInt() to (6 + (y - 6) / k).roundToInt() }
            }
            EffectKind.PIXELATE -> (2 + (a * 3).roundToInt()).let { n -> each(px) { i, _ -> block(px, i % N / n * n, i / N / n * n, n) } }
            EffectKind.THIN -> each(px) { i, v -> if (v > 0 && !edge(px, i)) (v * (1 - a)).toInt() else v }
            EffectKind.HALFTONE -> each(px) { i, v -> if ((i % N + i / N) % 2 == 0) v else (v * (1 - a)).toInt() }
            EffectKind.HARD_EDGE -> each(px) { _, v -> if (v > 255 * a * 0.6f) 255 else 0 }
            EffectKind.ECHO -> px // needs earlier moments; done by the compositor
            EffectKind.GLOW -> each(px) { i, v -> maxOf(v, (around(px, i) * a * 0.4f).toInt()) }
            EffectKind.OUTLINE -> each(px) { i, v -> if (v > 0 && edge(px, i)) v else (v * (1 - a) * 0.5f).toInt() }
            EffectKind.INVERT -> each(px) { _, v -> ((255 - v) * a + v * (1 - a)).toInt() }
            EffectKind.MIRROR -> each(px) { i, v -> maxOf(v, px[i / N * N + (N - 1 - i % N)]) }
            EffectKind.KALEIDOSCOPE -> each(px) { i, v ->
                val x = i % N
                val y = i / N
                maxOf(v, px[y * N + N - 1 - x], maxOf(px[(N - 1 - y) * N + x], px[(N - 1 - y) * N + N - 1 - x]), px[x * N + y])
            }
            EffectKind.VIGNETTE -> each(px) { i, v -> (v * (1 - a * ((radius(i) - 1.5) / 5).coerceIn(0.0, 1.0))).toInt() }
            EffectKind.SCANLINES -> each(px) { i, v -> if (i / N % 2 == 0) v else (v * (1 - a)).toInt() }
            EffectKind.DITHER -> each(px) { i, v -> if (v * (0.4f + a) > BAYER[i / N % 4 * 4 + i % N % 4] * 16 + 8) 255 else 0 }
        }
    }

    /**
     * Particles that leave the picture's own LEDs. Each one is born on a lit LED picked by its
     * number and how many times it has been born, so the result still depends only on time.
     */
    private fun emit(kind: EffectKind, px: IntArray, t: Long, period: Int, a: Float, size: Float, angle: Int): IntArray {
        val lit = px.indices.filter { px[it] > 60 }
        if (lit.isEmpty()) return px
        val out = dev.glypher.core.matrix.MutableFrame()
        for (i in px.indices) out[i % N, i / N] = px[i]
        val count = (4 + size * 26).toInt()
        val dir = angle * PI / 180
        for (p in 0L until count) {
            val time = t.toDouble() / period + noise(11, p, 1)
            val life = kotlin.math.floor(time).toLong()
            val age = time - life
            val from = lit[(noise(12, p, life) * lit.size).toInt().coerceAtMost(lit.lastIndex)]
            val x = (from % N).toDouble()
            val y = (from / N).toDouble()
            val r1 = noise(13, p, life) - 0.5
            val r2 = noise(14, p, life)
            val glow = 255 * a * 1.5
            when (kind) {
                EffectKind.SPARKS -> {
                    val way = dir + r1 * 2.6
                    val far = age * (3 + 5 * r2)
                    splat(out, x + cos(way) * far, y - sin(way) * far + 7 * age * age, glow * (1 - age))
                }
                EffectKind.EMBERS -> splat(out, x + cos(dir) * 6 * age + sin(age * 9 + p) * 0.8, y - sin(dir) * 8 * age, glow * (1 - age) * (0.7 + 0.3 * sin(t / 40.0 + p)))
                EffectKind.DRIP -> splat(out, x, y + if (age < 0.35) 0.0 else (age - 0.35) * (age - 0.35) * 30, glow * (1 - age * 0.6))
                EffectKind.SNOWFALL -> splat(out, r2 * 14 - 1 + sin(age * 6 + p), age * 15 - 1, glow * 0.6)
                EffectKind.DUST -> {
                    val far = age * (2 + 4 * r2)
                    splat(out, x + cos(dir) * far + r1 * 3 * age, y - sin(dir) * far + r1 * 2 * age, glow * 0.7 * (1 - age))
                }
                EffectKind.ORBITERS -> {
                    val turn = 2 * PI * (t.toDouble() / period + p.toDouble() / count)
                    for (k in 0..2) splat(out, 6 + 5.8 * cos(turn - k * 0.12), 6 + 5.8 * sin(turn - k * 0.12), glow / (1 + k))
                    if (p >= 4) break
                }
                else -> { // FIREWORK: one burst per round, all sparks together
                    val round = kotlin.math.floor(t.toDouble() / period).toLong()
                    val at = t.toDouble() / period - round
                    val way = 2 * PI * p / count
                    val far = (2 + 4.5 * noise(15, p, round)) * (1 - (1 - at) * (1 - at))
                    splat(out, 2 + 8 * noise(16, round, 1) + cos(way) * far, 2 + 6 * noise(16, round, 2) + sin(way) * far + 3 * at * at, glow * 1.4 * (1 - at))
                }
            }
        }
        return IntArray(px.size) { out[it % N, it / N] }
    }

    private fun block(px: IntArray, x0: Int, y0: Int, n: Int): Int {
        var sum = 0
        var cells = 0
        for (y in y0 until minOf(N, y0 + n)) for (x in x0 until minOf(N, x0 + n)) if (MatrixSpec.isLit(x, y)) { sum += px[y * N + x]; cells++ }
        return if (cells == 0) 0 else sum / cells
    }

    private fun level(px: IntArray, k: Float) = IntArray(px.size) { (px[it] * k).toInt() }

    private inline fun each(px: IntArray, f: (Int, Int) -> Int): IntArray {
        val out = IntArray(px.size)
        for (i in px.indices) if (MatrixSpec.isLit(i)) out[i] = f(i, px[i]).coerceIn(0, 255)
        return out
    }

    /** Builds the picture by asking where each LED takes its light from. */
    private inline fun sample(px: IntArray, from: (Int, Int) -> Pair<Int, Int>): IntArray = each(px) { i, _ ->
        val (x, y) = from(i % N, i / N)
        if (MatrixSpec.isLit(x, y)) px[y * N + x] else 0
    }

    private fun move(px: IntArray, dx: Int, dy: Int) = if (dx == 0 && dy == 0) px else sample(px) { x, y -> x - dx to y - dy }

    private fun rotate(px: IntArray, by: Double): IntArray {
        val c = cos(by)
        val s = sin(by)
        return sample(px) { x, y -> (6 + (x - 6) * c + (y - 6) * s).roundToInt() to (6 - (x - 6) * s + (y - 6) * c).roundToInt() }
    }

    private fun radius(i: Int) = hypot(i % N - 6.0, i / N - 6.0)
    private fun rank(i: Int) = Math.floorMod(i * 7919 + i * i * 31, 997) / 997f
    private fun around(px: IntArray, i: Int): Int {
        val x = i % N
        val y = i / N
        var best = 0
        for (dy in -1..1) for (dx in -1..1) if ((dx == 0 || dy == 0) && x + dx in 0 until N && y + dy in 0 until N) best = maxOf(best, px[(y + dy) * N + x + dx])
        return best
    }
    private fun edge(px: IntArray, i: Int): Boolean {
        val x = i % N
        val y = i / N
        return listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).any { (dx, dy) -> !MatrixSpec.isLit(x + dx, y + dy) || px[(y + dy) * N + x + dx] == 0 }
    }
}
