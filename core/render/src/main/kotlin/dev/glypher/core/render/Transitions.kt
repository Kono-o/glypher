package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.Transition
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Hand-overs between two pictures. [mix] is a pure function of the two frames and progress
 * (0 = all [from], 1 = all [to]), so the engine and the in-app previews look identical.
 */
object Transitions {
    /** Every effect a user can pick (AUTO is resolved before we get here). */
    val CHOICES: List<Transition> = Transition.entries.filter { it != Transition.AUTO }

    fun label(t: Transition): String = when (t) {
        Transition.AUTO -> "Default"
        Transition.CUT -> "Cut"
        Transition.FADE -> "Fade"
        Transition.DIP -> "Dip to dark"
        Transition.DISSOLVE -> "Dissolve"
        Transition.WIPE_DOWN -> "Wipe down"
        Transition.WIPE_UP -> "Wipe up"
        Transition.SWEEP -> "Sweep"
        Transition.IRIS -> "Iris"
        Transition.PUSH_UP -> "Push up"
    }

    /** Fixed pseudo-random order for DISSOLVE (stable across runs, so it looks designed). */
    private val dissolveRank: FloatArray = run {
        val lit = (0 until MatrixSpec.CELLS).filter { MatrixSpec.isLit(it) }
        val rnd = java.util.Random(0x6c797068L)
        val order = lit.shuffled(rnd)
        FloatArray(MatrixSpec.CELLS).also { r -> order.forEachIndexed { i, cell -> r[cell] = (i + 1f) / order.size } }
    }

    private val angle: FloatArray = FloatArray(MatrixSpec.CELLS) { i ->
        val x = i % MatrixSpec.SIZE - 6.0
        val y = i / MatrixSpec.SIZE - 6.0
        // 0 at 12 o'clock, growing clockwise, 0..1
        val a = atan2(x, -y)
        (((a + 2 * PI) % (2 * PI)) / (2 * PI)).toFloat()
    }

    private val radius: FloatArray = FloatArray(MatrixSpec.CELLS) { i ->
        val x = i % MatrixSpec.SIZE - 6.0
        val y = i / MatrixSpec.SIZE - 6.0
        (sqrt(x * x + y * y) / 8.5).toFloat()
    }

    fun mix(kind: Transition, from: Frame, to: Frame, progress: Float): Frame {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0f) return from
        if (p >= 1f || kind == Transition.CUT || kind == Transition.AUTO) return to
        val out = MutableFrame()
        when (kind) {
            Transition.FADE -> each(out) { i -> lerp(from[i], to[i], smooth(p)) }
            Transition.DIP -> each(out) { i ->
                if (p < 0.5f) (from[i] * (1 - smooth(p * 2))).roundToInt() else (to[i] * smooth(p * 2 - 1)).roundToInt()
            }
            Transition.DISSOLVE -> each(out) { i -> if (dissolveRank[i] <= p) to[i] else from[i] }
            Transition.WIPE_DOWN -> edge(out, from, to, p) { i -> (i / MatrixSpec.SIZE) / 12f }
            Transition.WIPE_UP -> edge(out, from, to, p) { i -> 1f - (i / MatrixSpec.SIZE) / 12f }
            Transition.SWEEP -> edge(out, from, to, p) { i -> angle[i] }
            Transition.IRIS -> edge(out, from, to, p) { i -> radius[i] }
            Transition.PUSH_UP -> {
                val shift = (smooth(p) * MatrixSpec.SIZE).roundToInt()
                for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
                    if (!MatrixSpec.isLit(x, y)) continue
                    val src = y + shift
                    out[x, y] = if (src < MatrixSpec.SIZE) from[x, src] else to[x, src - MatrixSpec.SIZE]
                }
            }
            else -> return to
        }
        return out.toFrame()
    }

    /**
     * Position-based wipes: a cell switches once progress passes its [order] (0..1). The cells
     * right at the edge glow, so the boundary reads as a moving line of light.
     */
    private inline fun edge(out: MutableFrame, from: Frame, to: Frame, p: Float, order: (Int) -> Float) {
        val front = p * 1.12f
        for (i in 0 until MatrixSpec.CELLS) {
            if (!MatrixSpec.isLit(i)) continue
            val o = order(i)
            val v = when {
                o < front - 0.12f -> to[i]
                o < front -> maxOf(to[i], 200)
                else -> from[i]
            }
            out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = v
        }
    }

    private inline fun each(out: MutableFrame, f: (Int) -> Int) {
        for (i in 0 until MatrixSpec.CELLS) if (MatrixSpec.isLit(i)) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = f(i)
    }

    private fun lerp(a: Int, b: Int, f: Float) = (a + (b - a) * f).roundToInt()

    private fun smooth(x: Float) = x * x * (3 - 2 * x)
}
