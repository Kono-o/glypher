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
