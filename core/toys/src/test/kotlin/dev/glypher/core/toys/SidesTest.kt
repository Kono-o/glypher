package dev.glypher.core.toys

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidesTest {
    private val sides = Sides()
    private var now = 100.0

    /** Moves gravity from [from] to [to] over [seconds], as the sensor would report it. */
    private fun turn(from: Double, to: Double, seconds: Double): Boolean {
        val steps = (seconds * 50).toInt().coerceAtLeast(1)
        for (k in 1..steps) { now += 0.02; sides.next(from + (to - from) * k / steps, now) }
        return sides.back
    }

    @Test
    fun `opened overhead, the screen is still the front`() {
        assertFalse(turn(0.8, 0.8, 5.0))
        assertFalse(turn(0.8, 0.3, 1.0))
        assertFalse(turn(0.3, 1.0, 1.0))
    }

    @Test
    fun `turning it over switches to the matrix, and back again`() {
        assertFalse(turn(-0.7, -0.7, 2.0))
        assertTrue(turn(-0.7, 0.9, 0.6))
        assertTrue(turn(0.9, 0.0, 1.0))
        assertFalse(turn(0.0, -0.8, 0.5))
    }

    @Test
    fun `lying down slowly with the phone is not turning it over`() {
        assertFalse(turn(-0.7, 0.0, 2.0))
        assertFalse(turn(0.0, 0.0, 1.0))
        assertFalse(turn(0.0, 0.8, 1.5))
    }
}
