package dev.glypher.core.glyphtone

import java.io.ByteArrayOutputStream

/**
 * Minimal Ogg container support: page parsing/writing with CRC, and replacing the comment header
 * of an Ogg Opus stream (as produced by Android's MediaMuxer OGG output) without touching audio.
 *
 * Why: Android can encode Opus and mux Ogg, but cannot write arbitrary Vorbis-comment tags.
 * Glyph ringtones need AUTHOR/COMPOSER/CUSTOM1/CUSTOM2 tags, so we rewrite the OpusTags packet.
 */
object Ogg {

    class Page(
        val headerType: Int,
        val granule: Long,
        val serial: Int,
        val sequence: Int,
        /** Lacing values (segment sizes). */
        val segments: IntArray,
        val body: ByteArray,
    ) {
        val isContinuation: Boolean get() = headerType and 0x01 != 0
        val isBos: Boolean get() = headerType and 0x02 != 0
        val isEos: Boolean get() = headerType and 0x04 != 0
    }

    fun parsePages(data: ByteArray): List<Page> {
        val pages = ArrayList<Page>()
        var pos = 0
        while (pos < data.size) {
            require(pos + 27 <= data.size) { "Truncated Ogg page header at $pos" }
            require(data[pos] == 'O'.code.toByte() && data[pos + 1] == 'g'.code.toByte() &&
                data[pos + 2] == 'g'.code.toByte() && data[pos + 3] == 'S'.code.toByte()) { "Missing OggS capture pattern at $pos" }
            val headerType = data[pos + 5].toInt() and 0xFF
            val granule = readLongLE(data, pos + 6)
            val serial = readIntLE(data, pos + 14)
            val sequence = readIntLE(data, pos + 18)
            val storedCrc = readIntLE(data, pos + 22)
            val nSegs = data[pos + 26].toInt() and 0xFF
            val segments = IntArray(nSegs) { data[pos + 27 + it].toInt() and 0xFF }
            val headerLen = 27 + nSegs
            val bodyLen = segments.sum()
            require(pos + headerLen + bodyLen <= data.size) { "Truncated Ogg page body at $pos" }
            val pageBytes = data.copyOfRange(pos, pos + headerLen + bodyLen)
            for (i in 22..25) pageBytes[i] = 0
            require(crc(pageBytes) == storedCrc) { "Bad CRC in Ogg page $sequence" }
            pages += Page(headerType, granule, serial, sequence, segments, data.copyOfRange(pos + headerLen, pos + headerLen + bodyLen))
            pos += headerLen + bodyLen
        }
        return pages
    }

    fun writePage(page: Page): ByteArray {
        val out = ByteArrayOutputStream(27 + page.segments.size + page.body.size)
        out.write("OggS".toByteArray(Charsets.US_ASCII))
        out.write(0) // version
        out.write(page.headerType)
        writeLongLE(out, page.granule)
        writeIntLE(out, page.serial)
        writeIntLE(out, page.sequence)
        writeIntLE(out, 0) // CRC placeholder
        out.write(page.segments.size)
        page.segments.forEach { out.write(it) }
        out.write(page.body)
        val bytes = out.toByteArray()
        val c = crc(bytes)
        bytes[22] = c.toByte(); bytes[23] = (c ushr 8).toByte(); bytes[24] = (c ushr 16).toByte(); bytes[25] = (c ushr 24).toByte()
        return bytes
    }

    /** Reads the comment tags of an Ogg Opus or Ogg Vorbis file (first logical stream). */
    fun readTags(data: ByteArray): List<Pair<String, String>> {
        val packet = commentPacket(parsePages(data)).packet
        val (offset, magicOk) = when {
            packet.startsWith("OpusTags".toByteArray()) -> 8 to true
            packet.size > 7 && packet[0] == 3.toByte() && packet.copyOfRange(1, 7).contentEquals("vorbis".toByteArray()) -> 7 to true
            else -> 0 to false
        }
        require(magicOk) { "Second packet is not an Opus or Vorbis comment header" }
        var p = offset
        val vendorLen = readIntLE(packet, p); p += 4 + vendorLen
        val count = readIntLE(packet, p); p += 4
        return List(count) {
            val len = readIntLE(packet, p); p += 4
            val s = String(packet, p, len, Charsets.UTF_8); p += len
            val eq = s.indexOf('=')
            if (eq < 0) s to "" else s.substring(0, eq).uppercase() to s.substring(eq + 1)
        }
    }

    /**
     * Returns a copy of an Ogg **Opus** file with its comment header replaced by [tags].
     * Audio pages are kept byte-identical except for renumbered sequence numbers and CRCs.
     */
    fun replaceOpusTags(data: ByteArray, tags: List<Pair<String, String>>, vendor: String = "Glypher"): ByteArray {
        val pages = parsePages(data)
        require(pages.isNotEmpty() && pages[0].body.startsWith("OpusHead".toByteArray())) { "Not an Ogg Opus file" }
        val comment = commentPacket(pages)
        require(comment.packet.startsWith("OpusTags".toByteArray())) { "Second packet is not OpusTags" }
        require(comment.trailingBytesOnLastPage == 0) {
            "Audio shares a page with the comment header; Ogg Opus forbids this (RFC 7845 §3)"
        }
        val serial = pages[0].serial
        val newHeaderPages = paginate(buildOpusTags(vendor, tags), serial, firstSequence = 1)
        val out = ByteArrayOutputStream(data.size + 4096)
        out.write(writePage(pages[0]))
        newHeaderPages.forEach { out.write(writePage(it)) }
        var sequence = 1 + newHeaderPages.size
        for (page in pages.drop(comment.lastPageIndex + 1)) {
            out.write(writePage(Page(page.headerType, page.granule, page.serial, sequence++, page.segments, page.body)))
        }
        return out.toByteArray()
    }

    fun buildOpusTags(vendor: String, tags: List<Pair<String, String>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("OpusTags".toByteArray(Charsets.US_ASCII))
        val v = vendor.toByteArray(Charsets.UTF_8)
        writeIntLE(out, v.size); out.write(v)
        writeIntLE(out, tags.size)
        for ((k, value) in tags) {
            val entry = "$k=$value".toByteArray(Charsets.UTF_8)
            writeIntLE(out, entry.size); out.write(entry)
        }
        return out.toByteArray()
    }

    /** Splits one packet into header pages (granule 0), 255 segments max per page. */
    fun paginate(packet: ByteArray, serial: Int, firstSequence: Int): List<Page> {
        val lacing = ArrayList<Int>()
        var remaining = packet.size
        while (remaining >= 255) { lacing += 255; remaining -= 255 }
        lacing += remaining // terminating segment (< 255, may be 0)
        val pages = ArrayList<Page>()
        var segIndex = 0
        var bodyOffset = 0
        var seq = firstSequence
        while (segIndex < lacing.size) {
            val segs = lacing.subList(segIndex, minOf(segIndex + 255, lacing.size)).toIntArray()
            val len = segs.sum()
            val headerType = if (segIndex == 0) 0 else 0x01
            pages += Page(headerType, 0L, serial, seq++, segs, packet.copyOfRange(bodyOffset, bodyOffset + len))
            segIndex += segs.size
            bodyOffset += len
        }
        return pages
    }

    private class CommentPacket(val packet: ByteArray, val lastPageIndex: Int, val trailingBytesOnLastPage: Int)

    /** Reassembles the second packet of the stream (the comment header). */
    private fun commentPacket(pages: List<Page>): CommentPacket {
        val serial = pages.first().serial
        val buf = ByteArrayOutputStream()
        var packetIndex = 0
        for ((pi, page) in pages.withIndex()) {
            if (page.serial != serial) continue
            var offset = 0
            for ((si, seg) in page.segments.withIndex()) {
                if (packetIndex == 1) buf.write(page.body, offset, seg)
                offset += seg
                if (seg < 255) {
                    if (packetIndex == 1) {
                        val trailing = page.body.size - offset
                        val trailingSegs = page.segments.size - si - 1
                        return CommentPacket(buf.toByteArray(), pi, if (trailingSegs > 0) trailing.coerceAtLeast(1) else 0)
                    }
                    packetIndex++
                }
            }
        }
        throw IllegalArgumentException("Ogg stream has no complete comment header")
    }

    /** Ogg CRC-32: polynomial 0x04C11DB7, initial 0, no reflection, no final XOR. */
    fun crc(bytes: ByteArray): Int {
        var c = 0
        for (b in bytes) c = (c shl 8) xor CRC_TABLE[((c ushr 24) xor (b.toInt() and 0xFF)) and 0xFF]
        return c
    }

    private val CRC_TABLE = IntArray(256) { i ->
        var r = i shl 24
        repeat(8) { r = if (r and 0x80000000.toInt() != 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }
        r
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private fun readIntLE(b: ByteArray, p: Int): Int =
        (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8) or
            ((b[p + 2].toInt() and 0xFF) shl 16) or ((b[p + 3].toInt() and 0xFF) shl 24)

    private fun readLongLE(b: ByteArray, p: Int): Long =
        (readIntLE(b, p).toLong() and 0xFFFFFFFFL) or (readIntLE(b, p + 4).toLong() shl 32)

    private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v ushr 8) and 0xFF); out.write((v ushr 16) and 0xFF); out.write((v ushr 24) and 0xFF)
    }

    private fun writeLongLE(out: ByteArrayOutputStream, v: Long) {
        writeIntLE(out, (v and 0xFFFFFFFFL).toInt()); writeIntLE(out, (v ushr 32).toInt())
    }
}
