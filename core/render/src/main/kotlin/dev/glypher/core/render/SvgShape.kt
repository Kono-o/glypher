package dev.glypher.core.render

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fills an SVG path (one `d` attribute) on a square grid, non-zero winding. Just enough to raster
 * the bundled brand marks in pure Kotlin.
 */
internal object SvgShape {
    private class Point(val x: Double, val y: Double)

    fun fill(path: String, viewBox: Double = 24.0, size: Int = 192): IconRaster.Shape {
        val loops = loops(path, size / viewBox)
        val cover = FloatArray(size * size)
        val hits = ArrayList<Pair<Double, Int>>()
        for (row in 0 until size) {
            val y = row + 0.5
            hits.clear()
            loops.forEach { loop ->
                for (i in loop.indices) {
                    val a = loop[i]
                    val b = loop[(i + 1) % loop.size]
                    if ((a.y <= y) != (b.y <= y)) hits += a.x + (y - a.y) / (b.y - a.y) * (b.x - a.x) to if (b.y > a.y) 1 else -1
                }
            }
            hits.sortBy { it.first }
            var winding = 0
            var from = 0.0
            hits.forEach { (x, turn) ->
                if (winding == 0) from = x
                winding += turn
                if (winding == 0) for (col in ceil(from - 0.5).toInt().coerceAtLeast(0) until ceil(x - 0.5).toInt().coerceAtMost(size)) cover[row * size + col] = 1f
            }
        }
        return IconRaster.Shape(size, cover)
    }

    /** The path as closed polygons, scaled by [k]. */
    private fun loops(d: String, k: Double): List<List<Point>> {
        val loops = ArrayList<List<Point>>()
        var loop = ArrayList<Point>()
        var at = 0
        var x = 0.0
        var y = 0.0
        var startX = 0.0
        var startY = 0.0
        // The last curve's far control point, which S and T mirror.
        var ctrlX = 0.0
        var ctrlY = 0.0
        var last = ' '
        var command = ' '

        fun skip() { while (at < d.length && (d[at] == ' ' || d[at] == ',' || d[at] == '\n')) at++ }
        fun number(): Double {
            skip()
            val from = at
            if (at < d.length && (d[at] == '-' || d[at] == '+')) at++
            var dot = false
            while (at < d.length && (d[at].isDigit() || d[at] == '.' && !dot)) { if (d[at] == '.') dot = true; at++ }
            if (at < d.length && (d[at] == 'e' || d[at] == 'E')) { at += 2; while (at < d.length && d[at].isDigit()) at++ }
            return d.substring(from, at).toDouble()
        }
        /** Arc flags are single digits and may run straight into the next number. */
        fun flag(): Boolean { skip(); return d[at++] == '1' }
        fun close() { if (loop.size > 1) loops += loop; loop = ArrayList() }
        fun to(nx: Double, ny: Double) { x = nx; y = ny; loop += Point(nx * k, ny * k) }
        fun cubic(x1: Double, y1: Double, x2: Double, y2: Double, x3: Double, y3: Double) {
            val x0 = x
            val y0 = y
            for (s in 1..STEPS) {
                val t = s.toDouble() / STEPS
                val u = 1 - t
                to(u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3, u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3)
            }
            ctrlX = x2; ctrlY = y2
        }
        fun quad(x1: Double, y1: Double, x2: Double, y2: Double) {
            cubic(x + 2.0 / 3 * (x1 - x), y + 2.0 / 3 * (y1 - y), x2 + 2.0 / 3 * (x1 - x2), y2 + 2.0 / 3 * (y1 - y2), x2, y2)
            ctrlX = x1; ctrlY = y1
        }

        while (true) {
            skip()
            if (at >= d.length) break
            if (d[at].isLetter()) command = d[at++] else if (command == 'M') command = 'L' else if (command == 'm') command = 'l'
            val rel = command.isLowerCase()
            val ox = if (rel) x else 0.0
            val oy = if (rel) y else 0.0
            if (loop.isEmpty() && command.uppercaseChar() !in "MZ") loop += Point(x * k, y * k)
            when (command.uppercaseChar()) {
                'M' -> { close(); to(ox + number(), oy + number()); startX = x; startY = y }
                'L' -> to(ox + number(), oy + number())
                'H' -> to(ox + number(), y)
                'V' -> to(x, oy + number())
                'C' -> cubic(ox + number(), oy + number(), ox + number(), oy + number(), ox + number(), oy + number())
                'S' -> {
                    val mirrored = last.uppercaseChar() in "CS"
                    cubic(if (mirrored) 2 * x - ctrlX else x, if (mirrored) 2 * y - ctrlY else y, ox + number(), oy + number(), ox + number(), oy + number())
                }
                'Q' -> quad(ox + number(), oy + number(), ox + number(), oy + number())
                'T' -> {
                    val mirrored = last.uppercaseChar() in "QT"
                    quad(if (mirrored) 2 * x - ctrlX else x, if (mirrored) 2 * y - ctrlY else y, ox + number(), oy + number())
                }
                'A' -> {
                    val rx = number()
                    val ry = number()
                    val turn = number()
                    val large = flag()
                    val sweep = flag()
                    val ex = ox + number()
                    val ey = oy + number()
                    arc(x, y, rx, ry, turn, large, sweep, ex, ey, ::to)
                }
                'Z' -> { x = startX; y = startY; close() }
                else -> error("Unknown path command $command")
            }
            last = command
        }
        close()
        return loops
    }

    /** SVG's end-point arc, walked as a polyline (SVG 1.1, F.6.5). */
    private fun arc(x0: Double, y0: Double, rx0: Double, ry0: Double, degrees: Double, large: Boolean, sweep: Boolean, x: Double, y: Double, to: (Double, Double) -> Unit) {
        var rx = abs(rx0)
        var ry = abs(ry0)
        if (rx == 0.0 || ry == 0.0 || x0 == x && y0 == y) return to(x, y)
        val phi = degrees * PI / 180
        val px = cos(phi) * (x0 - x) / 2 + sin(phi) * (y0 - y) / 2
        val py = -sin(phi) * (x0 - x) / 2 + cos(phi) * (y0 - y) / 2
        val grow = sqrt(px * px / (rx * rx) + py * py / (ry * ry))
        if (grow > 1) { rx *= grow; ry *= grow }
        val den = rx * rx * py * py + ry * ry * px * px
        val root = sqrt(max(0.0, (rx * rx * ry * ry - den) / den)) * if (large == sweep) -1 else 1
        val cxp = root * rx * py / ry
        val cyp = -root * ry * px / rx
        val cx = cos(phi) * cxp - sin(phi) * cyp + (x0 + x) / 2
        val cy = sin(phi) * cxp + cos(phi) * cyp + (y0 + y) / 2
        fun angle(ux: Double, uy: Double) = kotlin.math.atan2(uy, ux)
        val start = angle((px - cxp) / rx, (py - cyp) / ry)
        var delta = angle((-px - cxp) / rx, (-py - cyp) / ry) - start
        if (sweep && delta < 0) delta += 2 * PI
        if (!sweep && delta > 0) delta -= 2 * PI
        for (s in 1..STEPS) {
            val a = start + delta * s / STEPS
            to(cx + rx * cos(a) * cos(phi) - ry * sin(a) * sin(phi), cy + rx * cos(a) * sin(phi) + ry * sin(a) * cos(phi))
        }
    }

    private const val STEPS = 24
}
