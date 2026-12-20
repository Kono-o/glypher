package dev.glypher.core.rules

import dev.glypher.core.model.EventKey
import kotlin.math.abs

/**
 * Turns accelerometer samples (m/s², phone axes) into shakes and flips. Pure, so it can be tested
 * with recorded or made-up motion. A shake is several quick changes of direction along one axis;
 * a single bump or a walk doesn't have them.
 */
class GestureDetector {
    private val gravity = FloatArray(3)
    private var primed = false
    private val turns = arrayOf(ArrayDeque<Long>(), ArrayDeque<Long>())
    private val lastSign = IntArray(2)
    private var quietUntil = Long.MIN_VALUE
    private var sideSince: Long? = null
    private var candidateDown = false

    /** Whether the phone lies (or is held) screen-down; null until known. */
    var faceDown: Boolean? = null
        private set

    fun sample(timeMs: Long, x: Float, y: Float, z: Float): List<EventKey> {
        val raw = floatArrayOf(x, y, z)
        if (!primed) { raw.copyInto(gravity); primed = true }
        for (i in 0..2) gravity[i] += (raw[i] - gravity[i]) * GRAVITY_FOLLOW
        val out = ArrayList<EventKey>(1)

        for (axis in 0..1) {
            val push = raw[axis] - gravity[axis]
            val sign = if (push > SHAKE_FORCE) 1 else if (push < -SHAKE_FORCE) -1 else 0
            if (sign != 0 && sign != lastSign[axis]) {
                lastSign[axis] = sign
                turns[axis].addLast(timeMs)
            }
            while (turns[axis].isNotEmpty() && timeMs - turns[axis].first() > SHAKE_WINDOW_MS) turns[axis].removeFirst()
        }
        val winner = if (turns[0].size >= turns[1].size) 0 else 1
        if (turns[winner].size >= SHAKE_TURNS && timeMs >= quietUntil) {
            out += if (winner == 0) EventKey.SHAKE_SIDEWAYS else EventKey.SHAKE_UP_DOWN
            turns.forEach { it.clear() }
            lastSign.fill(0)
            quietUntil = timeMs + QUIET_MS
        }

        // Flips: the screen has to point clearly one way, and stay there for a moment.
        if (abs(z) > FACING) {
            val down = z < 0
            if (sideSince == null || down != candidateDown) { sideSince = timeMs; candidateDown = down }
            if (timeMs - (sideSince ?: timeMs) >= SETTLE_MS && faceDown != down) {
                if (faceDown != null) out += if (down) EventKey.FLIPPED_FACE_DOWN else EventKey.FLIPPED_FACE_UP
                faceDown = down
            }
        } else sideSince = null
        return out
    }

    private companion object {
        const val GRAVITY_FOLLOW = 0.1f
        const val SHAKE_FORCE = 8f
        const val SHAKE_TURNS = 4
        const val SHAKE_WINDOW_MS = 1_000L
        const val QUIET_MS = 1_500L
        const val FACING = 8f
        const val SETTLE_MS = 350L
    }
}
