package dev.glypher.core.render

import org.junit.Test
import java.io.File

class PresetSheetDump {
    @Test
    fun dump() {
        val out = System.getenv("GLYPHER_SHEET") ?: return
        val c = Compositor()
        val ctx = RenderContext(
            values = mapOf("battery.level" to "64", "progress.percent" to "42", "media.title" to "Song", "media.artist" to "Band", "call.name" to "Sam", "volume.percent" to "55"),
            wallClockMs = 1_797_291_223_957L, zone = java.time.ZoneOffset.UTC,
        )
        val sb = StringBuilder()
        BuiltInPresets.scenes.forEach { s ->
            sb.append("== ${s.id} (${s.name})\n")
            val frames = listOf(0L, 250L, 500L, 900L, 1400L).map { c.render(s, it, ctx).toAscii().lines() }
            for (row in frames[0].indices) sb.append(frames.joinToString("   ") { it.getOrElse(row) { "" }.padEnd(13) }).append('\n')
        }
        File(out).writeText(sb.toString())
        // Same looks with brightness, for turning into a contact sheet: id|name|base64 frames…
        val times = listOf(0L, 200L, 450L, 700L, 1000L, 1400L, 1900L, 2600L)
        val rows = BuiltInPresets.scenes.map { s -> (listOf(s.id, s.name) + times.map { c.render(s, it, ctx).toBase64() }).joinToString("|") } +
            Transitions.CHOICES.map { k ->
                val a = c.render(BuiltInPresets.clock, 0, ctx)
                val b = c.render(BuiltInPresets.charging, 2000, ctx)
                (listOf("transition", k.name) + (0..7).map { Transitions.mix(k, a, b, it / 7f).toBase64() }).joinToString("|")
            }
        val kinds = dev.glypher.core.model.GeneratorKind.entries.map { k -> (listOf("gen", k.name) + times.map { c.render(listOf(Kit.gen("x", k)), it, ctx).toBase64() }).joinToString("|") } +
            dev.glypher.core.model.EffectKind.entries.map { k -> (listOf("effect", k.name) + (0..7).map { c.render(listOf(Kit.icon("x", Icons.HEART).copy(effects = listOf(dev.glypher.core.model.LayerEffect(k, 0.8f, 1400)))), it * 175L, ctx).toBase64() }).joinToString("|") } +
            dev.glypher.core.matrix.PixelFont.ALL.map { font -> (listOf("font", font.id) + listOf("Ag", "Sam", "Rq", "08", "27", "Wi", "Éñ", "g@").map { w -> c.render(listOf(Kit.text("x", w, (13 - font.height) / 2, font = font.id)), 0, ctx).toBase64() }).joinToString("|") }
        File("$out.kinds").writeText(kinds.joinToString("\n"))
        // Hand-made animations frame by frame: id|name|ms:base64…
        File("$out.drawn").writeText(
            BuiltInPresets.scenes.mapNotNull { s ->
                (s.layers.singleOrNull()?.source as? dev.glypher.core.model.FramesSource)?.frames?.let { fs -> (listOf(s.id, s.name) + fs.map { "${it.durationMs}:${it.pixels}" }).joinToString("|") }
            }.joinToString("\n"),
        )
        File("$out.frames").writeText(rows.joinToString("\n"))
    }
}
