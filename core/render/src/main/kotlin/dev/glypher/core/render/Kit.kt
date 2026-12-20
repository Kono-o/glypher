package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LayerEffect
import dev.glypher.core.model.LayerSource
import dev.glypher.core.model.LayerTransition
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Art.plus
import dev.glypher.core.render.Art.shifted
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Shorthand for building looks as stacks of separately editable layers. */
internal object Kit {
    fun look(id: String, name: String, c: SceneCategory, about: String, vararg layers: Layer, len: Long? = null, tags: String = "") =
        Scene("builtin.$id", name, layers.toList(), cycleMs = len, tags = tags.split(' ').filter { it.isNotEmpty() }, category = c, description = about)

    fun layer(name: String, source: LayerSource, opacity: Float = 1f, blend: BlendMode = BlendMode.MAX) = Layer(name.lowercase(), name, source, opacity = opacity, blend = blend)

    fun icon(name: String, frame: Frame, opacity: Float = 1f, blend: BlendMode = BlendMode.MAX) = layer(name, FramesSource(listOf(fd(frame, 1000))), opacity, blend)
    fun anim(name: String, frames: List<FrameData>, opacity: Float = 1f, once: Boolean = false) = layer(name, FramesSource(frames, if (once) LoopMode.ONCE else LoopMode.LOOP), opacity)
    fun gen(name: String, kind: GeneratorKind, vararg p: Pair<String, Number>, opacity: Float = 1f, seed: Long = 1) =
        layer(name, GeneratorSource(kind, seed, p.associate { it.first to it.second.toDouble() }), opacity)
    fun widget(name: String, kind: WidgetKind, vararg p: Pair<String, String>, opacity: Float = 1f, blend: BlendMode = BlendMode.MAX) = layer(name, WidgetSource(kind, p.toMap()), opacity, blend)
    fun roll(name: String, value: String, y: Int, font: String = "4x5", vararg p: Pair<String, String>) = widget(name, WidgetKind.ROLLING, "value" to value, "y" to "$y", "font" to font, *p)
    fun text(name: String, template: String, y: Int = 4, mode: TextMode = TextMode.STATIC, font: String = "3x5", speed: Float = 10f, hold: Int = 0, smooth: Boolean = false) =
        layer(name, TextSource(template, font = font, mode = mode, y = y, speed = speed, holdMs = hold, smooth = smooth))

    fun Layer.fx(kind: EffectKind, amount: Float = 0.5f, ms: Int = 1200) = copy(effects = effects + LayerEffect(kind, amount, ms))
    fun Layer.enter(kind: Transition, ms: Int = 320) = copy(enter = LayerTransition(kind, ms))
    fun Layer.exit(kind: Transition, ms: Int = 320) = copy(exit = LayerTransition(kind, ms))
    fun Layer.at(start: Long, end: Long? = null) = copy(startMs = start, endMs = end)
    fun Layer.path(vararg k: Keyframe) = copy(keyframes = k.toList())
    fun Layer.times(k: Float) = copy(speed = k)

    /** The same picture one LED fatter, cut out of whatever is behind it. */
    fun halo(frame: Frame, name: String = "Halo") = icon(name, (-1..1).flatMap { dx -> (-1..1).map { dy -> frame.shifted(dx, dy) } }.reduce { a, b -> a.plus(b) }, blend = BlendMode.SUBTRACT)

    fun flashRing(at: Long, name: String = "Flash") = icon(name, Art.ring()).at(at, at + 360).exit(Transition.FADE, 320)

    /** Arcs leaving ([cx], [cy]) towards [angle] (degrees, 0 = right, 90 = up): a signal, a voice, a ring tone. */
    fun waves(name: String, cx: Double, cy: Double, angle: Double, radii: List<Double>, spread: Double = 50.0, ms: Int = 260, rest: Int = 420, opacity: Float = 1f): Layer {
        fun arc(r: Double, v: Int): Frame = Frame.of(
            IntArray(MatrixSpec.CELLS) { i ->
                val dx = i % 13 - cx
                val dy = cy - i / 13
                val turn = abs(((atan2(dy, dx) * 180 / PI - angle + 540) % 360) - 180)
                if (MatrixSpec.isLit(i) && turn <= spread && abs(hypot(dx, dy) - r) < 0.52) v else 0
            },
        )
        val steps = listOf(fd(Frame.BLANK, ms)) + radii.indices.map { front ->
            fd((0..front).map { arc(radii[it], if (it == front) 255 else 70) }.reduce { a, b -> a.plus(b) }, if (front == radii.lastIndex) rest else ms)
        }
        return anim(name, steps, opacity)
    }

    /** Lights [path] LED by LED and then stays. */
    fun stroke(name: String, path: List<Pair<Int, Int>>, thick: Boolean = true, ms: Int = 35): Layer {
        val acc = Frame.BLANK.toMutable()
        return anim(name, path.map { (x, y) -> acc[x, y] = 255; if (thick) acc[x, y + 1] = 255; fd(acc.toFrame(), ms) }, once = true)
    }
}
