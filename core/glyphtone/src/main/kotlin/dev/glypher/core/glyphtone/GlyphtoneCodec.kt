package dev.glypher.core.glyphtone

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Glyph Composer "composition" metadata for the Nothing Phone (4a) Pro.
 *
 * A glyph ringtone is an Ogg audio file whose comment header carries the light track:
 * - AUTHOR:   Base64(zlib(CSV)). One CSV row per 1/60 s, 169 comma-terminated columns (row-major
 *             13 x 13, values 0..4095), rows end with CRLF, the data ends with a final CRLF.
 * - COMPOSER: "v1-" + Build.DEVICE + " Glyph Composer"; for the 4a Pro "v1-FroggerPro Glyph Composer".
 * - CUSTOM2:  column count, "169cols".
 * - CUSTOM1:  Composer timeline dots (zlib+Base64); we write an empty one.
 *
 * Format documented by SebiAi/custom-nothing-glyph-tools (docs/9_Technical Details.md), see
 * docs/GLYPHTONE_FORMAT.md. COMPOSER and CUSTOM2 must match the device or import is refused.
 */
object GlyphtoneCodec {
    const val FRAME_RATE_HZ: Int = 60
    const val MAX_VALUE: Int = 4095
    const val COLUMNS: Int = MatrixSpec.CELLS // 169
    const val COMPOSER_4A_PRO: String = "v1-FroggerPro Glyph Composer"
    const val CUSTOM2_4A_PRO: String = "169cols"
    const val EMPTY_CUSTOM1: String = "eNoDAAAAAAE="
    const val ALBUM: String = "Glypher"

    /** Duration of one CSV row in ms (16.666...). */
    const val ROW_MS: Double = 1000.0 / FRAME_RATE_HZ

    /** Scales Glypher's 0..255 frame values to the composer's 0..4095 range (masked cells stay 0). */
    fun frameToRow(frame: Frame): IntArray = IntArray(COLUMNS) { i ->
        if (MatrixSpec.isLit(i)) (frame[i] * MAX_VALUE + 127) / 255 else 0
    }

    fun rowToFrame(row: IntArray): Frame = Frame.of(IntArray(COLUMNS) { i -> (row[i].coerceIn(0, MAX_VALUE) * 255 + MAX_VALUE / 2) / MAX_VALUE })

    /** Encodes 60 Hz rows (each 169 values 0..4095) into the AUTHOR tag value. */
    fun encodeAuthor(rows: List<IntArray>): String {
        val csv = StringBuilder(rows.size * COLUMNS * 3)
        for (row in rows) {
            require(row.size == COLUMNS) { "Each row needs $COLUMNS columns, got ${row.size}" }
            for (v in row) csv.append(v.coerceIn(0, MAX_VALUE)).append(',')
            csv.append("\r\n")
        }
        return Base64.getEncoder().encodeToString(zlib(csv.toString().toByteArray(Charsets.US_ASCII)))
    }

    fun encodeFrames(frames60Hz: List<Frame>): String = encodeAuthor(frames60Hz.map(::frameToRow))

    /**
     * Decodes an AUTHOR value. Accepts any column count (so other devices' files can be inspected),
     * returns the rows as parsed. Use [columnsOf] to validate before treating them as 4a Pro rows.
     */
    fun decodeAuthor(author: String): List<IntArray> {
        val csv = unzlib(Base64.getDecoder().decode(author.trim())).toString(Charsets.US_ASCII)
        return csv.split("\r\n", "\n")
            .filter { it.isNotBlank() }
            .map { line -> line.trimEnd(',').split(',').map { it.trim().toInt() }.toIntArray() }
    }

    fun columnsOf(rows: List<IntArray>): Int? = rows.map { it.size }.distinct().singleOrNull()

    /** All Vorbis-comment tags for a 4a Pro composition. */
    fun tags(title: String, author: String, album: String = ALBUM): List<Pair<String, String>> = listOf(
        "TITLE" to title,
        "ALBUM" to album,
        "AUTHOR" to author,
        "COMPOSER" to COMPOSER_4A_PRO,
        "CUSTOM1" to EMPTY_CUSTOM1,
        "CUSTOM2" to CUSTOM2_4A_PRO,
    )

    /** Number of 60 Hz rows needed to cover [durationMs]. */
    fun rowsFor(durationMs: Long): Int = kotlin.math.ceil(durationMs / ROW_MS).toInt()

    private fun zlib(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf))
        deflater.end()
        return out.toByteArray()
    }

    private fun unzlib(input: ByteArray): ByteArray {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (!inflater.finished()) {
            val n = inflater.inflate(buf)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buf, 0, n)
        }
        inflater.end()
        return out.toByteArray()
    }
}
