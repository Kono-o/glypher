package dev.glypher.core.glyphtone

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Inflater

class GlyphtoneTest {

    @Test
    fun `author round trips and uses the composer CSV layout`() {
        val a = MutableFrame().apply { this[6, 6] = 255; this[4, 0] = 128 }.toFrame()
        val author = GlyphtoneCodec.encodeFrames(listOf(a, Frame.BLANK))
        // zlib header, best compression
        val raw = Base64.getDecoder().decode(author)
        assertEquals(0x78, raw[0].toInt() and 0xFF)
        assertEquals(0xDA, raw[1].toInt() and 0xFF)
        val csv = inflate(raw)
        val lines = csv.split("\r\n")
        assertEquals(3, lines.size) // two rows + trailing empty after final CRLF
        assertEquals("", lines.last())
        assertEquals(GlyphtoneCodec.COLUMNS, lines[0].trimEnd(',').split(',').size)
        assertTrue(lines[0].endsWith(","))

        val rows = GlyphtoneCodec.decodeAuthor(author)
        assertEquals(169, GlyphtoneCodec.columnsOf(rows))
        assertEquals(4095, rows[0][MatrixSpec.index(6, 6)])
        assertEquals(a, GlyphtoneCodec.rowToFrame(rows[0]))
        assertEquals(Frame.BLANK, GlyphtoneCodec.rowToFrame(rows[1]))
    }

    @Test
    fun `empty custom1 matches the known constant`() {
        assertEquals(
            GlyphtoneCodec.EMPTY_CUSTOM1,
            Base64.getEncoder().encodeToString(java.util.zip.Deflater(9).run {
                setInput(ByteArray(0)); finish()
                val buf = ByteArray(64); val n = deflate(buf); end(); buf.copyOf(n)
            }),
        )
    }

    @Test
    fun `ogg crc matches the reference value`() {
        // Standard check input; Ogg CRC-32 (poly 0x04C11DB7, init 0, no reflection, no xorout) gives 0x89A1897F.
        val crc = Ogg.crc("123456789".toByteArray())
        assertEquals(0x89A1897F.toInt(), crc)
    }

    @Test
    fun `opus tags are replaced and audio pages are preserved`() {
        val original = syntheticOpusFile(commentTags = listOf("ENCODER" to "android"), audioPackets = 5)
        val tags = GlyphtoneCodec.tags("Test tone", GlyphtoneCodec.encodeFrames(List(120) { Frame.BLANK }))
        val rewritten = Ogg.replaceOpusTags(original, tags)

        assertEquals(tags, Ogg.readTags(rewritten))
        val before = Ogg.parsePages(original)
        val after = Ogg.parsePages(rewritten) // also verifies every CRC
        assertArrayEquals(before.first().body, after.first().body)
        val audioBefore = before.drop(2).map { it.body.toList() to it.granule }
        val audioAfter = after.drop(after.size - audioBefore.size).map { it.body.toList() to it.granule }
        assertEquals(audioBefore, audioAfter)
        after.forEachIndexed { i, p -> assertEquals(i, p.sequence) }
    }

    @Test
    fun `large tags span several pages`() {
        val big = "x".repeat(200_000)
        val original = syntheticOpusFile(listOf("A" to "b"), audioPackets = 2)
        val rewritten = Ogg.replaceOpusTags(original, listOf("AUTHOR" to big))
        assertEquals(big, Ogg.readTags(rewritten).single().second)
        assertTrue(Ogg.parsePages(rewritten).size > 4)
    }

    private fun inflate(bytes: ByteArray): String {
        val inf = Inflater().apply { setInput(bytes) }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!inf.finished()) out.write(buf, 0, inf.inflate(buf))
        return out.toString(Charsets.US_ASCII)
    }

    /** OpusHead page, OpusTags page(s), then one page per fake audio packet. */
    private fun syntheticOpusFile(commentTags: List<Pair<String, String>>, audioPackets: Int): ByteArray {
        val serial = 0x1234
        val head = "OpusHead".toByteArray() + byteArrayOf(1, 1, 0x38, 0x01, 0x80.toByte(), 0xBB.toByte(), 0, 0, 0, 0, 0)
        val out = ByteArrayOutputStream()
        out.write(Ogg.writePage(Ogg.Page(0x02, 0, serial, 0, intArrayOf(head.size), head)))
        val tagPages = Ogg.paginate(Ogg.buildOpusTags("libopus", commentTags), serial, 1)
        tagPages.forEach { out.write(Ogg.writePage(it)) }
        var seq = 1 + tagPages.size
        repeat(audioPackets) { n ->
            val audio = ByteArray(40 + n) { (it * 7 + n).toByte() }
            val type = if (n == audioPackets - 1) 0x04 else 0
            out.write(Ogg.writePage(Ogg.Page(type, 960L * (n + 1), serial, seq++, intArrayOf(audio.size), audio)))
        }
        return out.toByteArray()
    }
}
