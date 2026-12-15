package dev.glypher.core.matrix

import java.util.Base64

/**
 * One immutable picture on the Glyph Matrix: 169 brightness values (0..255), row-major,
 * cells outside the round LED mask are always 0.
 *
 * 0..255 is Glypher's internal scale. Output stages map it to whatever the hardware path needs
 * (the SDK bitmap path, the raw 0..4095 path, or Glyph Composer ringtone data).
 */
class Frame private constructor(private val data: ByteArray) {

    operator fun get(x: Int, y: Int): Int =
        if (MatrixSpec.inBounds(x, y)) data[MatrixSpec.index(x, y)].toInt() and 0xFF else 0

    operator fun get(index: Int): Int = data[index].toInt() and 0xFF

    /** A copy of the 169 values as ints 0..255. */
    fun toIntArray(): IntArray = IntArray(MatrixSpec.CELLS) { data[it].toInt() and 0xFF }

    fun toByteArray(): ByteArray = data.copyOf()

    fun toMutable(): MutableFrame = MutableFrame(data.copyOf())

    val isBlank: Boolean get() = data.all { it.toInt() == 0 }

    /** Number of LEDs with a non-zero value. */
    val litCount: Int get() = data.count { it.toInt() != 0 }

    /** Compact transport/storage form: standard Base64 of the 169 raw bytes. */
    fun toBase64(): String = Base64.getEncoder().encodeToString(data)

    /**
     * Human-readable rows, one char per cell: '.' off, '1'..'9' dim..bright, '#' full, ' ' no LED.
     * Used by golden tests and debug logs.
     */
    fun toAscii(): String = buildString {
        for (y in 0 until MatrixSpec.SIZE) {
            for (x in 0 until MatrixSpec.SIZE) {
                append(
                    when {
                        !MatrixSpec.isLit(x, y) -> ' '
                        else -> asciiFor(get(x, y))
                    }
                )
            }
            if (y < MatrixSpec.SIZE - 1) append('\n')
        }
    }

    override fun equals(other: Any?): Boolean = other is Frame && data.contentEquals(other.data)

    override fun hashCode(): Int = data.contentHashCode()

    override fun toString(): String = "Frame(lit=$litCount)"

    companion object {
        val BLANK: Frame = Frame(ByteArray(MatrixSpec.CELLS))

        /** Builds a frame from 169 values; values are clamped to 0..255 and the LED mask is applied. */
        fun of(values: IntArray): Frame {
            require(values.size == MatrixSpec.CELLS) { "Expected ${MatrixSpec.CELLS} values, got ${values.size}" }
            return Frame(ByteArray(MatrixSpec.CELLS) { i ->
                if (MatrixSpec.isLit(i)) values[i].coerceIn(0, 255).toByte() else 0
            })
        }

        fun fromBytes(bytes: ByteArray): Frame {
            require(bytes.size == MatrixSpec.CELLS) { "Expected ${MatrixSpec.CELLS} bytes, got ${bytes.size}" }
            return Frame(ByteArray(MatrixSpec.CELLS) { i -> if (MatrixSpec.isLit(i)) bytes[i] else 0 })
        }

        fun fromBase64(encoded: String): Frame = fromBytes(Base64.getDecoder().decode(encoded))

        /**
         * Lenient decode for stored and imported data: bad Base64 gives a blank frame, short or
         * long data is padded or cut to 169 cells. Never throws.
         */
        fun fromBase64OrBlank(encoded: String): Frame = try {
            val bytes = Base64.getDecoder().decode(encoded.trim())
            fromBytes(bytes.copyOf(MatrixSpec.CELLS))
        } catch (_: IllegalArgumentException) {
            BLANK
        }

        /**
         * Parses 13 rows of 13 chars. '.', ' ' and '0' are off, '#' is full, '1'..'9' map to
         * brightness steps, 'a'..'f' are hex steps (value * 17). Cells outside the mask are ignored.
         */
        fun fromRows(vararg rows: String): Frame = fromRows(rows.toList())

        fun fromRows(rows: List<String>): Frame {
            require(rows.size == MatrixSpec.SIZE) { "Expected ${MatrixSpec.SIZE} rows, got ${rows.size}" }
            val values = IntArray(MatrixSpec.CELLS)
            rows.forEachIndexed { y, row ->
                require(row.length == MatrixSpec.SIZE) { "Row $y must have ${MatrixSpec.SIZE} chars: '$row'" }
                row.forEachIndexed { x, c -> values[MatrixSpec.index(x, y)] = valueFor(c) }
            }
            return of(values)
        }

        private fun valueFor(c: Char): Int = when (c) {
            '.', ' ', '0' -> 0
            '#' -> 255
            in '1'..'9' -> ((c - '0') * 255) / 10
            in 'a'..'f' -> (c - 'a' + 10) * 17
            in 'A'..'F' -> (c - 'A' + 10) * 17
            else -> throw IllegalArgumentException("Unknown pixel char '$c'")
        }

        private fun asciiFor(v: Int): Char = when {
            v == 0 -> '.'
            v >= 250 -> '#'
            else -> ('0' + ((v * 10) / 255).coerceIn(1, 9))
        }
    }
}
