package dev.glypher.core.toys

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A "One Euro" filter: heavy smoothing while a reading is nearly still, almost none while it moves
 * fast. Hands and sensors tremble constantly; this takes the tremble out without adding lag.
 */
class Smoother(private val calm: Double = 0.9, private val eager: Double = 2.6) {
    private var value = Double.NaN
    private var speed = 0.0

    fun next(raw: Double, dt: Double): Double {
        if (value.isNaN() || dt <= 0 || dt > 0.5) { value = raw; speed = 0.0; return raw }
        speed += (((raw - value) / dt) - speed) * share(1.0, dt)
        value += (raw - value) * share(calm + eager * abs(speed), dt)
        return value
    }

    private fun share(cutoff: Double, dt: Double): Double = (2 * PI * cutoff * dt).let { it / (it + 1) }
}

/** Rounds to whole [step]s, but only lets go of the current one once the reading is clearly past it. */
internal class Sticky(private val step: Double = 1.0, private val grip: Double = 0.72) {
    private var at: Int? = null
    fun of(value: Double): Double {
        val now = at
        if (now == null || abs(value / step - now) > grip) at = (value / step).roundToInt()
        return at!! * step
    }
}

/**
 * Which side of the phone is being looked at.
 *
 * Gravity alone can't say: held overhead in bed, the screen points at the floor just as it does when
 * the phone is turned over to play on the matrix. So however it is held at first counts as looking
 * at the screen, and only turning it over within a moment changes that.
 */
class Sides {
    /** True once the phone has been turned over, until the screen points up again. */
    var back = false
        private set
    private var upAt = Double.NEGATIVE_INFINITY

    /** [down] is the pull of gravity out of the screen, in g: 1 with the screen to the floor. [now] is in seconds. */
    fun next(down: Double, now: Double): Boolean {
        if (down < -0.25) upAt = now
        if (back) { if (down < -0.4) back = false } else if (down > 0.5 && now - upAt < TURN_S) back = true
        return back
    }

    private companion object { const val TURN_S = 1.5 }
}
