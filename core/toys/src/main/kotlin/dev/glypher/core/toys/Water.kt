package dev.glypher.core.toys

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Water as one body with a surface: the surface swings towards level like a pendulum, overshoots,
 * ripples and comes to rest. The same amount of light is always in the glass.
 */
internal class Water(r: Random, o: Options) : Toy(r, o) {
    private class Drop(var x: Double, var y: Double, var vx: Double, var vy: Double)

    private val volume = MatrixSpec.LED_COUNT * number("amount", 45.0) / 100
    private var down = PI / 2
    private var speed = 0.0
    private var ripple = 0.0
    private var phase = 0.0
    private var way = 1.0
    private val rest = Sticky(0.03, 0.9)
    private val drops = ArrayList<Drop>()
    override val readout get() = "Tilt to slosh"

    override fun step(i: ToyInput) {
        val pull = hypot(i.tiltX, i.tiltY)
        // Nearly flat there is no downhill, so the water stays where it was.
        if (pull > 0.12) {
            val target = rest.of(atan2(i.tiltY, i.tiltX))
            val off = Math.IEEEremainder(target - down, 2 * PI)
            repeat(4) {
                speed += (off * 46 * pull.coerceAtMost(1.0) - speed * 3.1) * i.dt / 4
                down += speed * i.dt / 4
            }
        } else speed *= 1 - 3 * i.dt
        val shove = if (i.act) 1.6 else if (i.shake > 0.5) i.shake else 0.0
        if (shove > 0) speed += (random.nextDouble() - 0.5) * shove * 5
        ripple = (ripple + (abs(speed) * 0.45 + shove * 2) * i.dt - ripple * 1.1 * i.dt).coerceIn(0.0, 1.5)
        phase += (6 + abs(speed)) * i.dt
        if (speed * way < -0.5) { way = -way; buzz(if (abs(speed) > 3) Buzz.CLICK else Buzz.TICK) }
        if (shove > 1 && drops.size < 14) {
            buzz(Buzz.THUD)
            repeat(5) { drops += Drop(3 + random.nextDouble() * 6, 6.0, (random.nextDouble() - 0.5) * 12, 0.0).also { d -> val up = 8 + random.nextDouble() * 6; d.vx -= cos(down) * up; d.vy -= sin(down) * up } }
        }
        drops.forEach { it.vx += cos(down) * 30 * i.dt; it.vy += sin(down) * 30 * i.dt; it.x += it.vx * i.dt; it.y += it.vy * i.dt }
        drops.removeAll { hypot(it.x - 6, it.y - 6) > 7 }
    }

    private fun depth(led: Int): Double {
        val x = led % N - 6.0; val y = led / N - 6.0
        val across = -x * sin(down) + y * cos(down)
        return x * cos(down) + y * sin(down) + ripple * (sin(across * 0.85 + phase) * 0.8 + sin(across * 1.7 - phase * 1.3) * 0.4)
    }

    override fun draw(out: MutableFrame) {
        val depths = MatrixSpec.ledIndices.map { it to depth(it) }
        // The level at which exactly this much water is below it.
        var low = -9.0; var high = 9.0
        repeat(18) { val mid = (low + high) / 2; if (depths.sumOf { (_, d) -> (d - mid + 0.5).coerceIn(0.0, 1.0) } > volume) low = mid else high = mid }
        for ((led, d) in depths) {
            val under = d - low
            val cover = crisp(under + 0.5)
            // A bright line of light on the surface, even and darker below.
            if (cover > 0) out[led % N, led / N] = (cover * if (under < 1) 255 else 80).toInt()
        }
        drops.forEach { out.dot(it.x, it.y, 230.0) }
    }
}
