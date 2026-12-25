package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import kotlin.math.pow

/** A photo (or one frame of a GIF) as a glyph. */
object ImageRaster {
    enum class Style(val label: String) {
        /** Levels of light, like a tiny black and white photo. */
        SHADES("Shades"),
        /** Every LED fully on or off: for logos, silhouettes and line art. */
        BOLD("Bold"),
        /** On and off only, with shades as dot patterns. */
        DOTS("Dots"),
    }

    /** [argb] is a square picture; transparent parts count as black. */
    fun frame(argb: IntArray, style: Style, invert: Boolean = false): Frame {
        val n = kotlin.math.sqrt(argb.size.toDouble()).toInt()
        require(n >= MatrixSpec.SIZE && n * n == argb.size) { "Not a square picture" }
        val cell = FloatArray(MatrixSpec.CELLS)
        val count = IntArray(MatrixSpec.CELLS)
        for (y in 0 until n) for (x in 0 until n) {
            val c = argb[y * n + x]
            val at = y * MatrixSpec.SIZE / n * MatrixSpec.SIZE + x * MatrixSpec.SIZE / n
            cell[at] += ((c shr 16 and 0xFF) * 0.3f + (c shr 8 and 0xFF) * 0.59f + (c and 0xFF) * 0.11f) / 255f * ((c ushr 24) / 255f)
            count[at]++
        }
        for (i in cell.indices) cell[i] /= count[i]

        // Stretch what is there over the whole range, ignoring a stray spot at either end.
        val seen = MatrixSpec.ledIndices.map { cell[it] }.sorted()
        var low = seen[seen.size * 3 / 100]
        var high = seen[seen.size * 97 / 100]
        if (high - low < 0.08f) { low = 0f; high = 1f }
        val level = FloatArray(MatrixSpec.CELLS) { i -> ((cell[i] - low) / (high - low)).coerceIn(0f, 1f).let { if (invert) 1f - it else it } }

        val out = when (style) {
            // LEDs look brighter than their drive level, so the mid tones are held down.
            Style.SHADES -> IntArray(MatrixSpec.CELLS) { i -> (level[i].pow(GAMMA) * 255).toInt().takeIf { it >= FAINTEST } ?: 0 }
            Style.BOLD -> otsu(level).let { cut -> IntArray(MatrixSpec.CELLS) { if (level[it] > cut) 255 else 0 } }
            Style.DOTS -> dots(FloatArray(MatrixSpec.CELLS) { level[it].pow(GAMMA) })
        }
        return Frame.of(out)
    }

    private fun otsu(level: FloatArray): Float {
        val values = MatrixSpec.ledIndices.map { level[it] }.sorted()
        var best = 0f
        var cut = 0.5f
        var below = 0f
        val sum = values.sum()
        for (i in 0 until values.size - 1) {
            below += values[i]
            if (values[i] == values[i + 1]) continue
            val a = i + 1
            val b = values.size - a
            val gap = below / a - (sum - below) / b
            val score = a.toFloat() * b * gap * gap
            if (score > best) { best = score; cut = (values[i] + values[i + 1]) / 2 }
        }
        return cut
    }

    /** Floyd-Steinberg over the lit cells, snaking so no direction shows. */
    private fun dots(level: FloatArray): IntArray {
        val out = IntArray(MatrixSpec.CELLS)
        for (y in 0 until MatrixSpec.SIZE) {
            val forward = y % 2 == 0
            val step = if (forward) 1 else -1
            var x = if (forward) 0 else MatrixSpec.SIZE - 1
            repeat(MatrixSpec.SIZE) {
                if (MatrixSpec.isLit(x, y)) {
                    val i = y * MatrixSpec.SIZE + x
                    val on = level[i] >= 0.5f
                    if (on) out[i] = 255
                    val error = level[i] - if (on) 1f else 0f
                    fun spread(dx: Int, dy: Int, share: Int) {
                        if (MatrixSpec.isLit(x + dx, y + dy)) level[(y + dy) * MatrixSpec.SIZE + x + dx] += error * share / 16
                    }
                    spread(step, 0, 7); spread(-step, 1, 3); spread(0, 1, 5); spread(step, 1, 1)
                }
                x += step
            }
        }
        return out
    }

    private const val GAMMA = 1.7f
    private const val FAINTEST = 10
}
