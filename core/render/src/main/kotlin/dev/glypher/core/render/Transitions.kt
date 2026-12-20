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

    /** Share of a zap spent on the bolt coming down, and the bolt's column in each row. */
    private const val STRIKE = 0.3f
    private val BOLT = intArrayOf(8, 8, 7, 6, 5, 6, 8, 7, 6, 5, 6, 5, 4)

    fun label(t: Transition): String = when (t) {
        Transition.STARDUST -> "Stardust"
        Transition.VORTEX -> "Vortex"
        Transition.SHUTTER -> "Shutter"
        Transition.PLASMA -> "Plasma"
        Transition.RECHARGE -> "Recharge"
        Transition.SPLIT -> "Split"
        Transition.CURTAIN -> "Curtain"
        Transition.GLITCH -> "Glitch"
        Transition.ZAP -> "Zap"
        Transition.DIAGONAL -> "Diagonal"
        Transition.BLINDS -> "Blinds"
        Transition.CHECKER -> "Checker"
        Transition.RIPPLE -> "Ripple"
        Transition.STARBURST -> "Starburst"
        Transition.PUSH_DOWN -> "Push down"
        Transition.PUSH_LEFT -> "Push left"
        Transition.PUSH_RIGHT -> "Push right"
        Transition.ZOOM -> "Zoom"
        Transition.FLIP -> "Flip"
        Transition.MELT -> "Melt"
        Transition.RAINFALL -> "Rainfall"
        Transition.WAVEFORM -> "Waveform"
        Transition.PIXELATE -> "Pixelate"
        Transition.BOUNCE -> "Bounce"
        Transition.FLASH -> "Flash"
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

    /** [glow] lights the moving edge of a wipe; layers turn it off so only their own pixels show. */
    fun mix(kind: Transition, from: Frame, to: Frame, progress: Float, glow: Boolean = true): Frame {
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0f) return from
        if (p >= 1f || kind == Transition.CUT || kind == Transition.AUTO) return to
        val out = MutableFrame()
        when (kind) {
            Transition.STARDUST, Transition.RECHARGE -> {
                // Move real pixels along staggered paths, with a short tail behind each particle.
                val rise = kind == Transition.RECHARGE
                for (i in 0 until MatrixSpec.CELLS) {
                    if (!MatrixSpec.isLit(i)) continue
                    val x = i % 13 - 6
                    val y = i / 13 - 6
                    val local = smooth((p * 1.6f - dissolveRank[i] * .6f).coerceIn(0f, 1f))
                    for (side in 0..1) {
                        val incoming = side == 1
                        val intensity = if (incoming) to[i] else from[i]
                        if (intensity == 0) continue
                        val d = if (incoming) 1 - local else local
                        val dx = if (rise) 0 else x
                        val dy = if (rise) (if (incoming) 13 else -13) else y
                        for (k in 0..2) {
                            val offset = (d + (if (incoming) k else -k) * .08f).coerceIn(0f, 1f)
                            val xx = 6 + x + (dx * offset).roundToInt()
                            val yy = 6 + y + (dy * offset).roundToInt()
                            if (!MatrixSpec.isLit(xx, yy)) continue
                            val v = (intensity * (1 - d) / (k + 1)).roundToInt()
                            out[xx, yy] = maxOf(out[xx, yy], v)
                        }
                    }
                }
            }
            Transition.VORTEX -> edge(out, from, to, p, glow) { (angle[it] + radius[it] * 1.5f) % 1f }
            Transition.SHUTTER -> edge(out, from, to, p, glow) { kotlin.math.abs(it / 13 - 6) / 6f }
            Transition.PLASMA -> edge(out, from, to, p, glow) { .65f * radius[it] + .35f * dissolveRank[it] }
            Transition.SPLIT -> edge(out, from, to, p, glow) { if (it / 13 % 2 == 0) it % 13 / 12f else 1f - it % 13 / 12f }
            Transition.CURTAIN -> edge(out, from, to, p, glow) { kotlin.math.abs(it % 13 - 6) / 6f }
            Transition.GLITCH -> {
                // Jitter is strongest half way; each row swaps to the new picture at its own moment.
                val beat = (p * 9).toInt()
                val amp = (3.4f * kotlin.math.sin(Math.PI.toFloat() * p)).roundToInt()
                for (y in 0 until MatrixSpec.SIZE) {
                    val src = if (dissolveRank[MatrixSpec.index(6, y)] < p) to else from
                    val shift = if (amp == 0) 0 else Math.floorMod(y * 31 + beat * 17 + y * beat * 7, 2 * amp + 1) - amp
                    for (x in MatrixSpec.rowSpan(y)) {
                        val sx = x - shift
                        if (MatrixSpec.isLit(sx, y)) out[x, y] = src[sx, y]
                    }
                }
            }
            Transition.ZAP -> if (p < STRIKE) {
                val reach = (p / STRIKE * 1.4f * MatrixSpec.SIZE).toInt()
                each(out) { from[it] }
                BOLT.forEachIndexed { y, x -> if (y <= reach && MatrixSpec.isLit(x, y)) out[x, y] = 255 }
            } else {
                val s = smooth((p - STRIKE) / (1 - STRIKE))
                each(out) { i -> maxOf((to[i] * s).roundToInt(), if (glow) (255 * (1 - s) * (1 - s)).roundToInt() else 0) }
            }
            Transition.FADE -> each(out) { i -> lerp(from[i], to[i], smooth(p)) }
            Transition.DIP -> each(out) { i ->
                if (p < 0.5f) (from[i] * (1 - smooth(p * 2))).roundToInt() else (to[i] * smooth(p * 2 - 1)).roundToInt()
            }
            Transition.DISSOLVE -> each(out) { i -> if (dissolveRank[i] <= p) to[i] else from[i] }
            Transition.WIPE_DOWN -> edge(out, from, to, p, glow) { i -> (i / MatrixSpec.SIZE) / 12f }
            Transition.WIPE_UP -> edge(out, from, to, p, glow) { i -> 1f - (i / MatrixSpec.SIZE) / 12f }
            Transition.SWEEP -> edge(out, from, to, p, glow) { i -> angle[i] }
            Transition.IRIS -> edge(out, from, to, p, glow) { i -> radius[i] }
            Transition.PUSH_UP -> push(out, from, to, 0, smooth(p))
            Transition.PUSH_DOWN -> push(out, from, to, 1, smooth(p))
            Transition.PUSH_LEFT -> push(out, from, to, 2, smooth(p))
            Transition.PUSH_RIGHT -> push(out, from, to, 3, smooth(p))
            Transition.BOUNCE -> push(out, from, to, 1, bounce(p))
            Transition.DIAGONAL -> edge(out, from, to, p, glow) { (it % 13 + it / 13) / 24f }
            Transition.BLINDS -> edge(out, from, to, p, glow) { (it / 13 % 4) / 4f + it % 13 / 60f }
            Transition.CHECKER -> edge(out, from, to, p, glow) { (it % 13 / 3 + it / 13 / 3) % 2 * .5f + dissolveRank[it] * .4f }
            Transition.STARBURST -> edge(out, from, to, p, glow) {
                val spoke = kotlin.math.abs((angle[it] * 8) % 1f - .5f) * 2
                (radius[it] * .55f + (1 - spoke) * .5f).coerceAtMost(1f)
            }
            Transition.RIPPLE -> {
                val front = p * 1.5f
                each(out) { i ->
                    val behind = front - radius[i] * 1.18f
                    val base = if (behind > 0) to[i] else from[i]
                    val wave = if (behind in 0f..0.55f) (200 * (0.5f + 0.5f * kotlin.math.cos(behind * 34f)) * (1 - behind / 0.55f)).toInt() else 0
                    if (glow) maxOf(base, (wave * (1 - p)).toInt()) else base
                }
            }
            Transition.ZOOM -> {
                val grow = 1 + 3 * p * p
                val small = smooth(p).coerceAtLeast(.05f)
                each(out) { i ->
                    val x = i % 13 - 6
                    val y = i / 13 - 6
                    maxOf((sample(from, x / grow, y / grow) * (1 - p) * (1 - p)).roundToInt(), sample(to, x / small, y / small))
                }
            }
            Transition.FLIP -> {
                val width = kotlin.math.abs(kotlin.math.cos(Math.PI.toFloat() * p)).coerceAtLeast(.04f)
                val side = if (p < .5f) from else to
                each(out) { i -> sample(side, (i % 13 - 6) / width, (i / 13 - 6).toFloat()) }
            }
            Transition.MELT -> each(out) { i ->
                val x = i % 13
                val drop = (smooth((p * 1.7f - dissolveRank[78 + x] * .7f).coerceIn(0f, 1f)) * 13).roundToInt()
                val y = i / 13
                if (y < drop) to[i] else from[x, y - drop]
            }
            Transition.RAINFALL -> each(out) { i ->
                val head = (p * 1.8f - dissolveRank[78 + i % 13] * .7f) * 14
                val y = i / 13
                when {
                    y < head - 1 -> to[i]
                    y < head && glow -> 255
                    else -> from[i]
                }
            }
            Transition.WAVEFORM -> each(out) { i ->
                val x = i % 13
                val d = kotlin.math.abs(i / 13 - 6)
                val jump = .5f + .5f * kotlin.math.sin(x * 1.9f + p * 16f) * kotlin.math.cos(x * .8f - p * 9f)
                val h = (p * 1.15f + jump * .55f * kotlin.math.sin(Math.PI.toFloat() * p)) * 7
                if (d < h - 1) to[i] else if (d < h && glow) maxOf(to[i], 210) else if (d < h) to[i] else from[i]
            }
            Transition.PIXELATE -> {
                val side = if (p < .5f) from else to
                val block = 1 + (5 * (1 - kotlin.math.abs(p * 2 - 1))).roundToInt()
                each(out) { i ->
                    val bx = i % 13 / block * block
                    val by = i / 13 / block * block
                    var sum = 0
                    var n = 0
                    for (y in by until by + block) for (x in bx until bx + block) if (MatrixSpec.isLit(x, y)) { sum += side[x, y]; n++ }
                    if (n == 0) 0 else sum / n
                }
            }
            Transition.FLASH -> if (p < .25f) each(out) { i -> lerp(from[i], if (glow) 255 else to[i], p * 4) }
            else each(out) { i -> lerp(if (glow) 255 else to[i], to[i], smooth((p - .25f) / .75f)) }
        }
        return out.toFrame()
    }

    /**
     * Position-based wipes: a cell switches once progress passes its [order] (0..1). The cells
     * right at the edge glow, so the boundary reads as a moving line of light.
     */
    private inline fun edge(out: MutableFrame, from: Frame, to: Frame, p: Float, glow: Boolean, order: (Int) -> Float) {
        val front = p * 1.12f
        for (i in 0 until MatrixSpec.CELLS) {
            if (!MatrixSpec.isLit(i)) continue
            val o = order(i)
            val v = when {
                o < front - 0.12f -> to[i]
                o < front -> if (glow) maxOf(to[i], 200) else to[i]
                else -> from[i]
            }
            out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = v
        }
    }

    /** Slides [to] in and [from] out. [way]: 0 up, 1 down, 2 left, 3 right. */
    private fun push(out: MutableFrame, from: Frame, to: Frame, way: Int, amount: Float) {
        val n = MatrixSpec.SIZE
        val s = (amount * n).roundToInt()
        each(out) { i ->
            val x = i % n
            val y = i / n
            when (way) {
                0 -> if (y + s < n) from[x, y + s] else to[x, y + s - n]
                1 -> if (y - s >= 0) from[x, y - s] else to[x, y - s + n]
                2 -> if (x + s < n) from[x + s, y] else to[x + s - n, y]
                else -> if (x - s >= 0) from[x - s, y] else to[x - s + n, y]
            }
        }
    }

    private fun bounce(p: Float): Float {
        val fall = .62f
        if (p < fall) return (p / fall).let { it * it }
        val q = (p - fall) / (1 - fall)
        return 1 - .22f * (1 - q) * kotlin.math.abs(kotlin.math.sin(q * Math.PI.toFloat() * 2))
    }

    /** Nearest LED of [f] at an offset from the centre. */
    private fun sample(f: Frame, dx: Float, dy: Float): Int {
        val x = (6 + dx).roundToInt()
        val y = (6 + dy).roundToInt()
        return if (MatrixSpec.isLit(x, y)) f[x, y] else 0
    }

    private inline fun each(out: MutableFrame, f: (Int) -> Int) {
        for (i in 0 until MatrixSpec.CELLS) if (MatrixSpec.isLit(i)) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = f(i)
    }

    private fun lerp(a: Int, b: Int, f: Float) = (a + (b - a) * f).roundToInt()

    private fun smooth(x: Float) = x * x * (3 - 2 * x)
}
