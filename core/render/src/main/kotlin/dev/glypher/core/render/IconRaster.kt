package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Turns an app icon into a 13 x 13 glyph. Two steps: [fromLayers] and [fromFlat] work out which
 * pixels of the artwork are the logo and which are its background, and [frame] fits that shape into
 * the round matrix and snaps it to the LEDs.
 */
object IconRaster {
    /** A square picture of how much each pixel belongs to the logo, 0..1. */
    class Shape(val size: Int, val cover: FloatArray) {
        init { require(cover.size == size * size) }
        val lit: Int get() = cover.count { it > 0.5f }
    }

    /** The alpha channel alone: for artwork already made to be a silhouette, like a themed icon. */
    fun fromAlpha(argb: IntArray): Shape = Shape(side(argb), FloatArray(argb.size) { alpha(argb[it]) })

    /**
     * A foreground over its own background layer (ARGB, same size). A pixel is logo where the
     * foreground covers it and stands out from what is underneath.
     */
    fun fromLayers(foreground: IntArray, background: IntArray): Shape {
        require(foreground.size == background.size)
        // A "foreground" that paints the whole tile is a finished picture: read it as one.
        if (foreground.count { alpha(it) > 0.9f } * 20 > foreground.size * 17) return fromFlat(IntArray(foreground.size) { over(foreground[it], background[it]) })
        val cover = FloatArray(foreground.size) { i ->
            val a = alpha(foreground[i])
            if (a == 0f) 0f else a * stands(distance(over(foreground[i], background[i]), background[i]))
        }
        val shape = Shape(side(foreground), cover)
        // A foreground the same colour as its background (rare) still has an outline.
        return if (shape.lit * 25 < foreground.count { alpha(it) > 0.5f }) fromAlpha(foreground) else shape
    }

    /**
     * One flat picture, usually a coloured tile with a mark on it. The tile's colour is read from just
     * inside its edge; the mark is whatever differs from it. Artwork with no clear tile (a free-standing
     * logo, a photo) keeps its own outline instead.
     */
    fun fromFlat(argb: IntArray): Shape {
        val size = side(argb)
        val opaque = argb.count { alpha(it) > 0.5f }
        if (opaque == 0) return Shape(size, FloatArray(argb.size))
        val tile = tileColour(argb, size) ?: return outlineOrLightness(argb, opaque)
        val cover = FloatArray(argb.size) { alpha(argb[it]) * stands(distance(argb[it], tile)) }
        val shape = Shape(size, cover)
        return if (shape.lit * 16 < opaque || shape.lit * 10 > opaque * 8) outlineOrLightness(argb, opaque) else shape
    }

    /**
     * A free-standing logo is its own outline. A full tile with no single colour (a gradient, a photo)
     * would be a solid block that way, so its lighter or darker part, whichever is smaller, is the mark.
     */
    private fun outlineOrLightness(argb: IntArray, opaque: Int): Shape {
        if (opaque * 4 < argb.size * 3) return fromAlpha(argb)
        val light = IntArray(argb.size) { (argb[it].let { c -> (c shr 16 and 0xFF) * 3 + (c shr 8 and 0xFF) * 6 + (c and 0xFF) }) / 10 }
        val counts = IntArray(256)
        argb.indices.forEach { if (alpha(argb[it]) > 0.5f) counts[light[it]]++ }
        // Otsu: the split that leaves the two halves most unlike each other.
        val total = counts.sum().toDouble()
        val sum = counts.indices.sumOf { it * counts[it].toDouble() }
        var below = 0.0
        var belowSum = 0.0
        var best = 0.0
        var cut = 127
        for (i in 0..255) {
            below += counts[i]
            belowSum += i * counts[i].toDouble()
            if (below == 0.0 || below == total) continue
            val gap = belowSum / below - (sum - belowSum) / (total - below)
            val score = below * (total - below) * gap * gap
            if (score > best) { best = score; cut = i }
        }
        val brightIsMark = argb.indices.count { alpha(argb[it]) > 0.5f && light[it] > cut } <= opaque / 2
        return Shape(side(argb), FloatArray(argb.size) { if (alpha(argb[it]) > 0.5f && (light[it] > cut) == brightIsMark) 1f else 0f })
    }

    /** The colour most of the rim of the opaque area has, if one colour really does run round it. */
    private fun tileColour(argb: IntArray, size: Int): Int? {
        fun solid(x: Int, y: Int) = x in 0 until size && y in 0 until size && alpha(argb[y * size + x]) > 0.5f
        val inset = max(2, size / 24)
        val rim = ArrayList<Int>()
        for (y in 0 until size) for (x in 0 until size) {
            if (!solid(x, y)) continue
            // Within [inset] of the edge, but not on the anti-aliased edge itself.
            val near = !solid(x - inset, y) || !solid(x + inset, y) || !solid(x, y - inset) || !solid(x, y + inset)
            if (near && solid(x - 1, y) && solid(x + 1, y) && solid(x, y - 1) && solid(x, y + 1)) rim += argb[y * size + x]
        }
        if (rim.size < size) return null
        val common = rim.groupBy { it and 0x00E0E0E0 }.values.maxBy { it.size }.first()
        return common.takeIf { rim.count { distance(it, common) < TILE_SPREAD } * 10 >= rim.size * 6 }
    }

    /**
     * Fits [shape] to the matrix: centred, as large as the round window allows, at whichever of a few
     * close sizes puts most of its edges on whole LEDs. Null when there is nothing to show.
     */
    fun frame(shape: Shape): Frame? {
        val n = shape.size
        var left = n; var right = -1; var top = n; var bottom = -1
        for (y in 0 until n) for (x in 0 until n) if (shape.cover[y * n + x] > 0.5f) {
            left = min(left, x); right = max(right, x); top = min(top, y); bottom = max(bottom, y)
        }
        if (right < 0) return null
        val cx = (left + right + 1) / 2.0
        val cy = (top + bottom + 1) / 2.0
        var reach = 0.0
        for (y in top..bottom) for (x in left..right) if (shape.cover[y * n + x] > 0.5f) reach = max(reach, hypot(x + 0.5 - cx, y + 0.5 - cy))
        // Source pixels per LED: the box must fit the grid and the farthest pixel the round edge.
        val fit = max(max(right - left + 1, bottom - top + 1) / MatrixSpec.SIZE.toDouble(), reach / REACH)
        val best = SCALES.map { k -> sample(shape, cx, cy, fit * k).let { c -> c to fuzz(c) + (k - 1) * SHRINK_COST } }.minBy { it.second }.first
        val top2 = best.filter { it > 0.05f }.sortedDescending().let { it.getOrElse(it.size / 10) { 1f } }
        // Hairline logos never fill a whole LED; bring their strongest cells up to full.
        val gain = 1f / top2.coerceIn(0.45f, 1f)
        val level = IntArray(MatrixSpec.CELLS) { i ->
            val c = best[i] * gain
            if (c >= FULL) 255 else if (c >= HALF) HALF_LEVEL else 0
        }
        return Frame.of(shade(level)).takeUnless { it.isBlank }
    }

    /** Area average of [shape] under each LED, for LEDs [cell] source pixels wide around ([cx], [cy]). */
    private fun sample(shape: Shape, cx: Double, cy: Double, cell: Double): FloatArray {
        val n = shape.size
        val x0 = cx - cell * MatrixSpec.SIZE / 2
        val y0 = cy - cell * MatrixSpec.SIZE / 2
        return FloatArray(MatrixSpec.CELLS) { i ->
            val ax = x0 + (i % MatrixSpec.SIZE) * cell
            val ay = y0 + (i / MatrixSpec.SIZE) * cell
            var sum = 0.0
            for (y in floor(ay).toInt() until ceil(ay + cell).toInt()) {
                if (y !in 0 until n) continue
                val h = min(y + 1.0, ay + cell) - max(y.toDouble(), ay)
                for (x in floor(ax).toInt() until ceil(ax + cell).toInt()) {
                    if (x in 0 until n) sum += shape.cover[y * n + x] * h * (min(x + 1.0, ax + cell) - max(x.toDouble(), ax))
                }
            }
            (sum / (cell * cell)).toFloat()
        }
    }

    private fun fuzz(cover: FloatArray): Double = cover.indices.sumOf { if (MatrixSpec.isLit(it)) min(cover[it], 1f - cover[it]).toDouble() else cover[it] * 2.0 }

    /** As the other portraits do it: edges at full light, the inside of solid areas a little lower. */
    private fun shade(level: IntArray) = IntArray(MatrixSpec.CELLS) { i ->
        val x = i % MatrixSpec.SIZE
        val y = i / MatrixSpec.SIZE
        val inside = level[i] == 255 && (-1..1).all { dy -> (-1..1).all { dx -> x + dx in 0..12 && y + dy in 0..12 && level[(y + dy) * 13 + x + dx] == 255 } }
        if (inside) INSIDE_LEVEL else level[i]
    }

    private fun side(argb: IntArray) = sqrt(argb.size.toDouble()).toInt().also { require(it * it == argb.size) { "Not a square picture" } }
    private fun alpha(c: Int) = (c ushr 24) / 255f

    /** [top] painted over [under]. */
    private fun over(top: Int, under: Int): Int {
        val a = alpha(top)
        fun mix(shift: Int) = ((top shr shift and 0xFF) * a + (under shr shift and 0xFF) * (1 - a)).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** How different two colours look, 0..1. */
    private fun distance(a: Int, b: Int): Float {
        val r = abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) / 255f
        val g = abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) / 255f
        val bl = abs((a and 0xFF) - (b and 0xFF)) / 255f
        return sqrt(0.3f * r * r + 0.5f * g * g + 0.2f * bl * bl)
    }

    private fun stands(d: Float) = ((d - 0.08f) / 0.16f).coerceIn(0f, 1f)

    private const val TILE_SPREAD = 0.14f
    private const val REACH = 6.8
    private val SCALES = listOf(1.0, 1.03, 1.06, 1.1, 1.14)
    private const val SHRINK_COST = 70.0
    private const val FULL = 0.56f
    private const val HALF = 0.3f
    private const val HALF_LEVEL = 90
    private const val INSIDE_LEVEL = 170
}
