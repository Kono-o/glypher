package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.Scene
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * How the two looks' own animations run while one hands over to the other. The old look plays up to
 * its last picture and never starts over; the new one sets off from its first picture, slowly while
 * it is still half hidden and at full speed once it is alone. Neither ever stands still.
 */
object HandoverClock {
    private const val STEP_MS = 33L
    /** A look with little left plays it up to this much faster, to finish with the hand-over. */
    private const val HURRY = 2
    private const val LOOK_BACK_MS = 2_000L

    /** Time inside a look that arrived [elapsed] ms ago with a hand-over of [ease] ms. */
    fun arriving(elapsed: Long, ease: Long): Long = when {
        elapsed <= 0 -> 0
        ease <= 0 -> elapsed
        elapsed >= ease -> elapsed - lag(ease)
        else -> (elapsed.toDouble() / ease).let { ease * it * it * it / 3 }.roundToLong()
    }

    /** How far behind a normal clock a look stays after easing in. */
    fun lag(ease: Long): Long = ease - ease / 3

    /** Time inside a look that began leaving at [from], [elapsed] ms ago. [end] = its last moment, if it has one. */
    fun leaving(from: Long, end: Long?, elapsed: Long, duration: Long): Long {
        if (end == null) return from + elapsed
        val left = (end - from).coerceAtLeast(0)
        if (left > duration * HURRY || duration <= 0) return minOf(from + elapsed, end)
        return from + left * elapsed.coerceIn(0, duration) / duration
    }

    /**
     * Where [scene] should start and stop while it leaves, as (from, end). [now] is its clock, [seen]
     * its clock at the last picture shown: the tick that ends a look often comes just after it wrapped.
     */
    fun window(scene: Scene, now: Long, seen: Long, render: (Long) -> Frame): Pair<Long, Long?> {
        val cycle = SceneTiming.cycleOf(scene)?.takeIf { it > 0 } ?: return now to null
        val round = maxOf(seen.coerceIn(0, now) / cycle, (now - 1).coerceAtLeast(0) / cycle - 1)
        val end = (round + 1) * cycle - 1
        // A loop without a seam (a turning ring) has no end to stop at: let it turn.
        if (seamless(end, cycle, render)) return now to null
        return minOf(now, end) to end
    }

    /** True when starting over changes the picture no more than any other moment of the loop does. */
    private fun seamless(end: Long, cycle: Long, render: (Long) -> Frame): Boolean {
        val last = render(end)
        if ((0 until MatrixSpec.CELLS).all { last[it] == 0 }) return false
        val jump = change(last, render(end + 1))
        if (jump == 0) return true
        val steps = ArrayList<Int>()
        var newer = last
        for (back in STEP_MS until minOf(cycle, LOOK_BACK_MS) step STEP_MS) {
            val older = render(end - back)
            change(older, newer).takeIf { it > 0 }?.let(steps::add)
            newer = older
        }
        if (steps.isEmpty()) return false
        return jump <= steps.sorted()[steps.size / 2] * 3 / 2
    }

    private fun change(a: Frame, b: Frame): Int = (0 until MatrixSpec.CELLS).sumOf { abs(a[it] - b[it]) }
}
