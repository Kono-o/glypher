package dev.glypher.core.render

import org.junit.Test
import java.io.File

class PresetSheetDump {
    @Test
    fun dump() {
        val out = System.getenv("GLYPHER_SHEET") ?: return
        val c = Compositor()
        val ctx = RenderContext(
            values = mapOf("battery.level" to "64", "progress.percent" to "42", "media.title" to "Song", "media.artist" to "Band", "call.name" to "Sam"),
            wallClockMs = 1_797_291_223_957L, zone = java.time.ZoneOffset.UTC,
        )
        val sb = StringBuilder()
        BuiltInPresets.scenes.forEach { s ->
            sb.append("== ${s.id} (${s.name})\n")
            val frames = listOf(0L, 250L, 500L, 900L, 1400L).map { c.render(s, it, ctx).toAscii().lines() }
            for (row in frames[0].indices) sb.append(frames.joinToString("   ") { it.getOrElse(row) { "" }.padEnd(13) }).append('\n')
        }
        File(out).writeText(sb.toString())
    }
}
