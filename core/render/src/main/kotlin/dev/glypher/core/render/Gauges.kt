package dev.glypher.core.render

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.matrix.PixelFont
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Gauges drawn as things: a dial, a battery, sand, tea, the moon. [pct] is always 0..100. */
internal object Gauges {
    fun needle(p: Map<String, String>, pct: Int, text: String, out: MutableFrame) {
        val sweep = (p["sweep"]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 240.0).coerceIn(60.0, 360.0) / 360
        val ring = MatrixSpec.ringIndices
        fun turn(k: Double) = -sweep / 2 + sweep * k
        if (p["ticks"] != "false") {
            for (idx in ring) {
                val at = MatrixSpec.clockwiseAngle(idx % 13, idx / 13) / (2 * PI)
                val k = ((if (at > 0.5) at - 1 else at) + sweep / 2) / sweep
                if (k in 0.0..1.0) out[idx % 13, idx / 13] = if (k * 100 <= pct) 200 else 34
            }
        }
        val a = 2 * PI * turn(pct / 100.0)
        val numbered = p["number"] == "true" && text.length <= 3
        val from = if (numbered) 3.4 else 0.0
        for (k in 0..14) {
            val r = from + (4.9 - from) * k / 14
            splat(out, 6 + sin(a) * r, 6 - cos(a) * r, 300.0)
        }
        if (numbered) PixelFont.TINY_3X5.let { it.draw(out, text, (13 - it.measure(text)) / 2, 5, 255) } else out[6, 6] = 255
    }

    private val GLASS = (1..11).map { y -> val half = when (y) { 1, 11 -> 4; 2, 10 -> 3; 3, 9 -> 3; 4, 8 -> 2; 5, 7 -> 1; else -> 0 }; y to half }

    fun hourglass(pct: Int, t: Long, out: MutableFrame) {
        for ((y, half) in GLASS) {
            if (y == 1 || y == 11) for (x in 6 - half..6 + half) out[x, y] = 255
            else { out[6 - half - 1, y] = 150; out[6 + half + 1, y] = 150 }
        }
        val rows = listOf(2, 3, 4, 5)
        val grains = rows.sumOf { y -> 2 * GLASS[y - 1].second + 1 }
        var above = (grains * (100 - pct) / 100.0).roundToInt()
        var below = grains - above
        for (y in rows.reversed()) for (x in centreOut(GLASS[y - 1].second)) if (above > 0) { out[x, y] = 255; above-- }
        for (y in rows.map { 12 - it }) for (x in centreOut(GLASS[y - 1].second)) if (below > 0) { out[x, y] = 255; below-- }
        if (pct in 1..99) out[6, 6 + (t / 110 % 4).toInt()] = 255
    }

    private fun centreOut(half: Int) = (6 - half..6 + half).sortedBy { abs(it - 6) }

    fun cup(pct: Int, steam: Boolean, t: Long, out: MutableFrame) {
        for (y in 5..10) { out[2, y] = 255; out[8, y] = 255 }
        for (x in 3..7) out[x, 11] = 255
        for ((x, y) in listOf(9 to 6, 10 to 6, 11 to 7, 11 to 8, 10 to 9, 9 to 9)) out[x, y] = 255
        val level = 5.0 * pct / 100
        for (y in 6..10) for (x in 3..7) out[x, y] = ((level - (10 - y)).coerceIn(0.0, 1.0) * 130).toInt()
        // Hot while there is something left to drink.
        if (steam && pct > 4) for (wisp in 0..1) for (k in 0..3) {
            splat(out, 4.0 + wisp * 2.2 + 0.9 * sin(t / 420.0 + k * 1.1 + wisp * 2), 3.6 - k, (170 - 40 * k) * (0.6 + 0.4 * sin(t / 600.0 + wisp)))
        }
    }

    fun battery(pct: Int, upright: Boolean, out: MutableFrame) {
        fun put(x: Int, y: Int, v: Int) = if (upright) out.plotMax(y, 12 - x, v) else out.plotMax(x, y, v)
        for (x in 1..10) { put(x, 4, 255); put(x, 8, 255) }
        for (y in 4..8) { put(1, y, 255); put(10, y, 255) }
        for (y in 5..7) put(11, y, 255)
        val lit = 8 * pct / 100.0
        for (i in 0 until 8) for (y in 5..7) put(2 + i, y, ((lit - i).coerceIn(0.0, 1.0) * 210).toInt())
    }

    fun steps(pct: Int, bars: Int, out: MutableFrame) {
        val n = bars.coerceIn(2, 6)
        val wide = if (n <= 4) 2 else 1
        val left = (13 - (n * (wide + 1) - 1)) / 2
        for (b in 0 until n) {
            val tall = 2 + 7 * b / (n - 1)
            val v = if (pct >= 100 * (b + 1) / n || pct > 0 && b == 0) 255 else 32
            for (dx in 0 until wide) for (y in 10 - tall + 1..10) out[left + b * (wide + 1) + dx, y] = v
        }
    }

    /** [phase] 0 = new moon, 0.5 = full. Craters stay put; the shadow's edge moves across. */
    fun moon(phase: Double, out: MutableFrame) {
        val k = cos(2 * PI * phase)
        for (i in MatrixSpec.ledIndices) {
            val dx = i % 13 - 6.0
            val dy = i / 13 - 6.0
            if (hypot(dx, dy) > 5.4) continue
            val edge = sqrt((29.2 - dy * dy).coerceAtLeast(0.0))
            val sunlit = if (phase < 0.5) dx - edge * k else -dx - edge * k
            val crater = CRATERS.any { (x, y) -> x == i % 13 && y == i / 13 }
            out[i % 13, i / 13] = ((sunlit + 0.5).coerceIn(0.0, 1.0) * (if (crater) 120 else 235) + 14).toInt()
        }
    }

    private val CRATERS = setOf(4 to 4, 5 to 4, 4 to 5, 8 to 7, 8 to 8, 5 to 9, 7 to 3)
}
