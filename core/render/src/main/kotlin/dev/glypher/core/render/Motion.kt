package dev.glypher.core.render

import dev.glypher.core.model.Ease
import dev.glypher.core.model.Layer
import kotlin.math.roundToInt

/** Keyframe interpolation for layer position and opacity. */
object Motion {
    data class Pose(val x: Int, val y: Int, val opacity: Float)

    private val REST = Pose(0, 0, 1f)

    /** Pose at [rel] ms after the layer's start. */
    fun pose(layer: Layer, rel: Long): Pose {
        val keys = layer.keyframes.sortedBy { it.atMs }
        if (keys.isEmpty()) return REST
        if (keys.size == 1) return keys[0].let { Pose(it.x, it.y, it.opacity) }
        val time = loopTime(layer, rel, keys.last().atMs).let { if (layer.reverse) keys.last().atMs - it + keys.first().atMs else it }
        if (time <= keys.first().atMs) return keys.first().let { Pose(it.x, it.y, it.opacity) }
        if (time >= keys.last().atMs) return keys.last().let { Pose(it.x, it.y, it.opacity) }
        val i = keys.indexOfLast { it.atMs <= time }
        val a = keys[i]
        val b = keys[i + 1]
        val raw = (time - a.atMs).toDouble() / (b.atMs - a.atMs).coerceAtLeast(1)
        val f = when (a.ease) {
            Ease.LINEAR -> raw
            Ease.SMOOTH -> ease(raw)
            Ease.HOLD -> 0.0
        }
        return Pose(
            (a.x + (b.x - a.x) * f).roundToInt(),
            (a.y + (b.y - a.y) * f).roundToInt(),
            (a.opacity + (b.opacity - a.opacity) * f).toFloat(),
        )
    }

    /** Ms from [rel] until the pose may change, or null if it never will. */
    fun nextChange(layer: Layer, rel: Long): Long? {
        val keys = layer.keyframes.sortedBy { it.atMs }
        if (keys.size < 2) return null
        val span = keys.last().atMs
        val time = loopTime(layer, rel, span)
        if (time >= span) return if (layer.loop && span > 0) 1 else null
        if (time < keys.first().atMs) return keys.first().atMs - time
        val i = keys.indexOfLast { it.atMs <= time }
        val a = keys[i]
        val b = keys[i + 1]
        val moving = a.ease != Ease.HOLD && (a.x != b.x || a.y != b.y || a.opacity != b.opacity)
        return if (moving) WidgetRenderer.FRAME_MS else b.atMs - time
    }

    private fun loopTime(layer: Layer, rel: Long, span: Long): Long =
        if (layer.loop && span > 0 && rel >= 0) Math.floorMod(rel, span) else rel
}
