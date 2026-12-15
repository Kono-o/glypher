package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LayerSource
import dev.glypher.core.model.Rotation
import dev.glypher.core.model.Scene
import dev.glypher.core.model.ScriptSource
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.Transform
import dev.glypher.core.model.WidgetSource

/**
 * Renders scenes to frames. Pure and deterministic: the same (scene, t, ctx) always gives the same
 * frame, which is what makes golden tests, the in-app simulator and the device agree.
 *
 * Time `t` is milliseconds since the scene started showing (see `Display.since` in :core:rules).
 * Brightness scaling and gamma are NOT applied here; that is the output stage's job.
 */
class Compositor(
    private val frames: FramesRenderer = FramesRenderer(),
    private val text: TextRenderer = TextRenderer(),
    private val widgets: WidgetRenderer = WidgetRenderer(),
    private val generators: GeneratorRenderer = GeneratorRenderer(),
) {

    /**
     * Renders [scene] at [t]. When the scene has a timeline length ([Scene.cycleMs]) its timeline
     * loops: layers appear inside their [Layer.startMs]..[Layer.endMs] window and follow their
     * keyframes; free-running layers keep their own clock across loops.
     */
    fun render(scene: Scene, t: Long, ctx: RenderContext): Frame = render(scene.layers, t, ctx, scene.cycleMs)

    /** Composites several scenes bottom-to-top with MAX blending (base scene + overlays). */
    fun renderStack(scenes: List<Pair<Scene, Long>>, ctx: RenderContext): Frame {
        val out = IntArray(MatrixSpec.CELLS)
        for ((scene, t) in scenes) {
            val f = render(scene, t, ctx)
            for (i in out.indices) out[i] = maxOf(out[i], f[i])
        }
        return Frame.of(out)
    }

    fun render(layers: List<Layer>, t: Long, ctx: RenderContext, cycleMs: Long? = null): Frame {
        val acc = IntArray(MatrixSpec.CELLS)
        val layerBuf = MutableFrame()
        val tl = timelineTime(t, cycleMs)
        for (layer in layers) {
            if (!layer.visible || layer.opacity <= 0f || !inWindow(layer, tl)) continue
            val pose = Motion.pose(layer, tl - layer.startMs)
            if (pose.opacity <= 0f) continue
            layerBuf.clear()
            renderSource(layer.source, if (layer.freeRun) t else tl - layer.startMs, ctx, layerBuf)
            blend(acc, layerBuf, layer, pose)
        }
        return Frame.of(acc)
    }

    /**
     * Earliest time > [t] at which the output may change, or null if it only changes when the
     * context changes. The engine uses this to sleep instead of ticking at a fixed frame rate.
     */
    fun nextChangeAt(scene: Scene, t: Long, ctx: RenderContext): Long? {
        val cycle = scene.cycleMs?.takeIf { it > 0 }
        val tl = timelineTime(t, cycle)
        val candidates = ArrayList<Long>()
        for (layer in scene.layers) {
            if (!layer.visible || layer.opacity <= 0f) continue
            // Appearing / disappearing.
            if (layer.startMs > tl) candidates += t + (layer.startMs - tl)
            layer.endMs?.let { if (it > tl) candidates += t + (it - tl) }
            if (!inWindow(layer, tl)) continue
            val rel = tl - layer.startMs
            if (layer.freeRun) nextChange(layer.source, t, ctx)?.let { candidates += it }
            else nextChange(layer.source, rel, ctx)?.let { candidates += t + (it - rel) }
            Motion.nextChange(layer, rel)?.let { candidates += t + it }
        }
        if (cycle != null) candidates += t + (cycle - tl)
        return candidates.filter { it > t }.minOrNull()
    }

    private fun timelineTime(t: Long, cycleMs: Long?): Long =
        if (cycleMs != null && cycleMs > 0) Math.floorMod(t, cycleMs) else t

    private fun inWindow(layer: Layer, tl: Long): Boolean =
        tl >= layer.startMs && layer.endMs.let { it == null || tl < it }

    private fun renderSource(source: LayerSource, t: Long, ctx: RenderContext, out: MutableFrame) = when (source) {
        is FramesSource -> frames.render(source, t, out)
        is TextSource -> text.render(source, t, ctx, out)
        is WidgetSource -> widgets.render(source, t, ctx, out)
        is GeneratorSource -> generators.render(source, t, out)
        is ScriptSource -> Unit // Scripting milestone; renders blank for now.
    }

    private fun nextChange(source: LayerSource, t: Long, ctx: RenderContext): Long? = when (source) {
        is FramesSource -> frames.nextChangeAt(source, t)
        is TextSource -> text.nextChangeAt(source, t, ctx)
        is WidgetSource -> widgets.nextChangeAt(source, t, ctx)
        is GeneratorSource -> t + GeneratorRenderer.FRAME_MS
        is ScriptSource -> null
    }

    private fun blend(acc: IntArray, layer: MutableFrame, spec: Layer, pose: Motion.Pose) {
        val opacity = (spec.opacity * pose.opacity).coerceIn(0f, 1f)
        val tf = if (pose.x == 0 && pose.y == 0) spec.transform
        else spec.transform.copy(offsetX = spec.transform.offsetX + pose.x, offsetY = spec.transform.offsetY + pose.y)
        for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
            val i = MatrixSpec.index(x, y)
            val (sx, sy) = sourceCoords(x, y, tf)
            val src = (layer[sx, sy] * opacity).toInt()
            val dst = acc[i]
            acc[i] = when (spec.blend) {
                BlendMode.NORMAL -> if (src > 0) src else dst
                BlendMode.MAX -> maxOf(dst, src)
                BlendMode.ADD -> minOf(255, dst + src)
                BlendMode.SUBTRACT -> maxOf(0, dst - src)
                BlendMode.MULTIPLY -> (dst * src) / 255
                BlendMode.MASK -> if (src > 0) dst else 0
            }
        }
    }

    /** Maps a destination cell back to the layer's own coordinates (inverse of the transform). */
    private fun sourceCoords(x: Int, y: Int, tf: Transform): Pair<Int, Int> {
        if (tf == IDENTITY) return x to y
        var sx = x - tf.offsetX
        var sy = y - tf.offsetY
        val n = MatrixSpec.SIZE - 1
        val rotated = when (tf.rotation) {
            Rotation.R0 -> sx to sy
            Rotation.R90 -> sy to n - sx
            Rotation.R180 -> n - sx to n - sy
            Rotation.R270 -> n - sy to sx
        }
        sx = rotated.first
        sy = rotated.second
        if (tf.flipH) sx = n - sx
        if (tf.flipV) sy = n - sy
        return sx to sy
    }

    private companion object {
        val IDENTITY = Transform()
    }
}
