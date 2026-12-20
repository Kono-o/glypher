package dev.glypher.core.render

import dev.glypher.core.matrix.MatrixSpec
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
        else -> kind.name.lowercase().replaceFirstChar { it.uppercase() }
    }

    internal fun amount(e: LayerEffect): Float = if (e.amount.isNaN()) 0.5f else e.amount.coerceIn(0f, 1f)

    internal fun apply(e: LayerEffect, px: IntArray, t: Long): IntArray {
        val a = amount(e)
        val period = e.periodMs.coerceIn(80, 60_000)
        val phase = Math.floorMod(t, period.toLong()).toFloat() / period
        val turn = 2 * PI * phase
        val wave = sin(turn).toFloat()
        return when (e.kind) {
            EffectKind.PULSE -> level(px, 1 - a * (0.5f - 0.5f * cos(turn).toFloat()))
            EffectKind.BLINK -> level(px, if (phase < 0.5f) 1f else 1 - a)
            EffectKind.STROBE -> level(px, if (phase < 0.12f || phase in 0.2f..0.3f) 1f else 1 - a)
            EffectKind.TWINKLE -> each(px) { i, v -> (v * (1 - a * (0.5f + 0.5f * sin(turn + rank(i) * 40).toFloat()))).toInt() }
            EffectKind.SHIMMER -> each(px) { i, v ->
                val d = abs((i % N + i / N) / 24f - (phase * 1.6f - 0.3f))
                (v * (1 - a * 0.85f * (d / 0.22f).coerceAtMost(1f))).toInt()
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
