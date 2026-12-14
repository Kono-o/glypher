package dev.glypher.core.matrix

import kotlin.math.PI
import kotlin.math.atan2

/**
 * Geometry of the Nothing Phone (4a) Pro Glyph Matrix (SDK device id `25111p`).
 *
 * The matrix is addressed as a 13 x 13 row-major grid (index = y * 13 + x, origin top-left),
 * but it is round: only 137 of the 169 cells have an LED. Cells outside the circle are ignored
 * by the hardware and Glypher always renders them as 0.
 *
 * Source: Nothing's official preview spec `image/25111_spec.svg` in GlyphMatrix-Developer-Kit,
 * cross-checked against the visible index ranges documented by SebiAi/custom-nothing-glyph-tools
 * (`docs/9_Technical Details.md`): 4-8, 15-23, 27-37, 40-50, 52-116, 118-128, 131-141, 145-153, 160-164.
 */
object MatrixSpec {
    const val SIZE: Int = 13
    const val CELLS: Int = SIZE * SIZE
    const val LED_COUNT: Int = 137
    const val CENTER: Int = SIZE / 2

    /** Inclusive [first, last] lit column for each row, top to bottom. */
    private val ROW_SPANS: Array<IntRange> = arrayOf(
        4..8,
        2..10,
        1..11,
        1..11,
        0..12,
        0..12,
        0..12,
        0..12,
        0..12,
        1..11,
        1..11,
        2..10,
        4..8,
    )

    private val litMask: BooleanArray = BooleanArray(CELLS) { i -> (i % SIZE) in ROW_SPANS[i / SIZE] }

    /** Row-major indices of the 137 physical LEDs, in ascending order. */
    val ledIndices: IntArray = (0 until CELLS).filter { litMask[it] }.toIntArray()

    /**
     * The outermost ring of LEDs, ordered clockwise starting at 12 o'clock. Useful for progress
     * rings, spinners and charging animations. A cell is on the ring when it is lit and at least
     * one of its four neighbours is not.
     */
    val ringIndices: IntArray = ledIndices
        .filter { i ->
            val x = i % SIZE
            val y = i / SIZE
            listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).any { (nx, ny) -> !isLit(nx, ny) }
        }
        .sortedBy { i -> clockwiseAngle(i % SIZE, i / SIZE) }
        .toIntArray()

    fun index(x: Int, y: Int): Int = y * SIZE + x

    fun inBounds(x: Int, y: Int): Boolean = x in 0 until SIZE && y in 0 until SIZE

    /** True when (x, y) is inside the grid and has a physical LED. */
    fun isLit(x: Int, y: Int): Boolean = inBounds(x, y) && litMask[index(x, y)]

    fun isLit(index: Int): Boolean = index in 0 until CELLS && litMask[index]

    fun rowSpan(y: Int): IntRange = ROW_SPANS[y]

    /** Angle in [0, 2*PI) measured clockwise from 12 o'clock around the matrix centre. */
    fun clockwiseAngle(x: Int, y: Int): Double {
        val dx = (x - CENTER).toDouble()
        val dy = (y - CENTER).toDouble()
        val a = atan2(dx, -dy)
        return if (a < 0) a + 2 * PI else a
    }
}
