package dev.glypher.core.matrix

import kotlin.math.abs

/**
 * A drawable 13 x 13 surface. Writes outside the grid are ignored; writes to cells without an LED
 * are stored but dropped when [toFrame] applies the mask, so shapes can be drawn naively.
 */
class MutableFrame(internal val data: ByteArray = ByteArray(MatrixSpec.CELLS)) {

    init {
        require(data.size == MatrixSpec.CELLS)
    }

    operator fun get(x: Int, y: Int): Int =
        if (MatrixSpec.inBounds(x, y)) data[MatrixSpec.index(x, y)].toInt() and 0xFF else 0

    operator fun set(x: Int, y: Int, value: Int) {
        if (MatrixSpec.inBounds(x, y)) data[MatrixSpec.index(x, y)] = value.coerceIn(0, 255).toByte()
    }

    fun clear(value: Int = 0) = data.fill(value.coerceIn(0, 255).toByte())

    /** Keeps the brighter of the existing and new value (the default glyph blend). */
    fun plotMax(x: Int, y: Int, value: Int) {
        if (value > get(x, y)) set(x, y, value)
    }

    fun line(x0: Int, y0: Int, x1: Int, y1: Int, value: Int = 255) {
        var x = x0
        var y = y0
        val dx = abs(x1 - x0)
        val dy = -abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx + dy
        while (true) {
            set(x, y, value)
            if (x == x1 && y == y1) break
            val e2 = 2 * err
            if (e2 >= dy) { err += dy; x += sx }
            if (e2 <= dx) { err += dx; y += sy }
        }
    }

    fun rect(x0: Int, y0: Int, x1: Int, y1: Int, value: Int = 255, filled: Boolean = false) {
        val (left, right) = minOf(x0, x1) to maxOf(x0, x1)
        val (top, bottom) = minOf(y0, y1) to maxOf(y0, y1)
        for (y in top..bottom) for (x in left..right) {
            if (filled || x == left || x == right || y == top || y == bottom) set(x, y, value)
        }
    }

    /** Midpoint ellipse inside the bounding box. */
    fun ellipse(x0: Int, y0: Int, x1: Int, y1: Int, value: Int = 255, filled: Boolean = false) {
        val left = minOf(x0, x1)
        val right = maxOf(x0, x1)
        val top = minOf(y0, y1)
        val bottom = maxOf(y0, y1)
        val cx = (left + right) / 2.0
        val cy = (top + bottom) / 2.0
        val rx = (right - left) / 2.0 + 0.5
        val ry = (bottom - top) / 2.0 + 0.5
        for (y in top..bottom) for (x in left..right) {
            val nx = (x - cx) / rx
            val ny = (y - cy) / ry
            val d = nx * nx + ny * ny
            if (d <= 1.0) {
                val edge = run {
                    val ix = (x + (if (x < cx) -1 else 1) - cx) / rx
                    val iy = (y + (if (y < cy) -1 else 1) - cy) / ry
                    ix * ix + ny * ny > 1.0 || nx * nx + iy * iy > 1.0
                }
                if (filled || edge) set(x, y, value)
            }
        }
    }

    /** 4-way flood fill of the region containing (x, y), limited to physical LEDs. */
    fun floodFill(x: Int, y: Int, value: Int) {
        if (!MatrixSpec.isLit(x, y)) return
        val target = get(x, y)
        val newValue = value.coerceIn(0, 255)
        if (target == newValue) return
        val stack = ArrayDeque<Int>()
        stack.addLast(MatrixSpec.index(x, y))
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            val cx = i % MatrixSpec.SIZE
            val cy = i / MatrixSpec.SIZE
            if (!MatrixSpec.isLit(cx, cy) || get(cx, cy) != target) continue
            set(cx, cy, newValue)
            if (cx < MatrixSpec.SIZE - 1) stack.addLast(MatrixSpec.index(cx + 1, cy))
            if (cx > 0) stack.addLast(MatrixSpec.index(cx - 1, cy))
            if (cy < 12) stack.addLast(MatrixSpec.index(cx, cy + 1))
            if (cy > 0) stack.addLast(MatrixSpec.index(cx, cy - 1))
        }
    }

    fun invert() {
        for (i in data.indices) data[i] = (255 - (data[i].toInt() and 0xFF)).toByte()
    }

    fun toFrame(): Frame = Frame.fromBytes(data)
}
