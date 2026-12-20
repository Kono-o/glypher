package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource

/** Taking looks apart and putting them back together, for remixing. */
object LayerParts {
    private val PARTS: Map<WidgetKind, List<Pair<String, String>>> = mapOf(
        WidgetKind.CLOCK_STACKED to listOf("hours" to "Hours", "minutes" to "Minutes", "seconds" to "Seconds"),
        WidgetKind.CLOCK_ANALOG to listOf("ticks" to "Hour marks", "seconds" to "Seconds", "hour" to "Hour hand", "minute" to "Minute hand", "hub" to "Hub"),
        WidgetKind.CLOCK_HOUR_RING to listOf("ring" to "Minute ring", "hour" to "Hour"),
        WidgetKind.CLOCK_ARCS to listOf("minute" to "Minute arc", "hour" to "Hour arc", "seconds" to "Seconds"),
        WidgetKind.CLOCK_ORBIT to listOf("paths" to "Orbits", "sun" to "Sun", "hour" to "Hour planet", "minute" to "Minute planet", "seconds" to "Seconds"),
        WidgetKind.TIMER to listOf("top" to "Minutes", "bottom" to "Seconds"),
        WidgetKind.PROGRESS_RING to listOf("track" to "Track", "fill" to "Ring"),
        WidgetKind.BAR to listOf("number" to "Number", "bar" to "Bar"),
    )

    /** The pieces of [layer] as layers of their own that look the same together, or null if it is one piece already. */
    fun split(layer: Layer): List<Layer>? {
        if (layer.blend != BlendMode.MAX && layer.blend != BlendMode.NORMAL) return null
        return when (val src = layer.source) {
            is WidgetSource -> {
                if ("part" in src.params) return null
                val parts = PARTS[src.kind]?.filterNot { (id, _) ->
                    id == "seconds" && src.params["seconds"].let { it == "false" || it == "none" || (it == null && src.kind == WidgetKind.CLOCK_STACKED) } ||
                        id == "hub" && src.params["hands"] == "sector" || id == "ticks" && src.params["ticks"] == "none"
                } ?: return null
                parts.map { (id, name) -> layer.copy(id = "${layer.id}.$id", name = name, source = src.copy(params = src.params + ("part" to id))) }
            }
            is FramesSource -> splitFrames(layer, src)
            else -> null
        }
    }

    /** What never changes goes on one layer, what moves on another. */
    private fun splitFrames(layer: Layer, src: FramesSource): List<Layer>? {
        if (src.frames.size < 2 || src.loop == LoopMode.ONCE) return null
        val frames = src.frames.map { Frame.fromBase64OrBlank(it.pixels) }
        val fixed = IntArray(MatrixSpec.CELLS) { i -> frames[0][i].takeIf { v -> frames.all { it[i] == v } } ?: 0 }
        if (fixed.count { it > 0 } < 4) return null
        val moving = frames.mapIndexed { k, f ->
            src.frames[k].copy(pixels = Frame.of(IntArray(MatrixSpec.CELLS) { if (fixed[it] > 0) 0 else f[it] }).toBase64())
        }
        if (moving.all { Frame.fromBase64OrBlank(it.pixels).litCount == 0 }) return null
        return listOf(
            layer.copy(id = "${layer.id}.still", name = "Still part", source = FramesSource(listOf(FrameData(Frame.of(fixed).toBase64(), 1_000)))),
            layer.copy(id = "${layer.id}.moving", name = "Moving part", source = src.copy(frames = moving)),
        )
    }

    /** [scene] with every layer taken as far apart as it goes. */
    fun expand(scene: Scene): Scene = scene.copy(layers = scene.layers.flatMap { split(it) ?: listOf(it) })

    /** Turns any layer into a drawing you can repaint pixel by pixel: [fps] pictures a second for [lengthMs]. */
    fun rasterize(layer: Layer, lengthMs: Long, ctx: RenderContext, compositor: Compositor, fps: Int = 12): Layer {
        val step = 1_000 / fps.coerceIn(1, 30)
        val end = (layer.endMs ?: lengthMs).coerceIn(layer.startMs + step, layer.startMs + 10_000)
        val alone = layer.copy(visible = true, opacity = 1f, blend = BlendMode.MAX, startMs = 0, endMs = end - layer.startMs)
        val frames = ArrayList<FrameData>()
        for (t in 0 until end - layer.startMs step step.toLong()) {
            val px = compositor.render(listOf(alone), t, ctx.copy(wallClockMs = ctx.wallClockMs + t), null).toBase64()
            val last = frames.lastOrNull()
            if (last != null && last.pixels == px) frames[frames.lastIndex] = last.copy(durationMs = last.durationMs + step) else frames += FrameData(px, step)
        }
        return layer.copy(
            source = FramesSource(frames), transform = dev.glypher.core.model.Transform(), keyframes = emptyList(),
            effects = emptyList(), enter = null, exit = null, speed = 1f, freeRun = false,
        )
    }

    /** Stretches or squeezes a whole look to [newLength]: windows, keyframes, frames and effects alike. */
    fun retime(scene: Scene, oldLength: Long, newLength: Long): Scene {
        val to = newLength.coerceIn(200, 30_000)
        val k = to.toDouble() / oldLength.coerceAtLeast(1)
        fun ms(v: Long) = (v * k).toLong()
        fun small(v: Int) = (v * k).toInt().coerceAtLeast(1)
        return scene.copy(
            cycleMs = to,
            layers = scene.layers.map { l ->
                l.copy(
                    startMs = ms(l.startMs), endMs = l.endMs?.let(::ms), keyframes = l.keyframes.map { it.copy(atMs = ms(it.atMs)) },
                    source = (l.source as? FramesSource)?.let { f -> f.copy(frames = f.frames.map { it.copy(durationMs = small(it.durationMs)) }) } ?: l.source,
                    speed = if (l.source is GeneratorSource || l.source is TextSource) (l.speed / k).toFloat().coerceIn(0.05f, 10f) else l.speed,
                    effects = l.effects.map { it.copy(periodMs = small(it.periodMs)) },
                    enter = l.enter?.let { it.copy(ms = small(it.ms)) }, exit = l.exit?.let { it.copy(ms = small(it.ms)) },
                )
            },
        )
    }
}
