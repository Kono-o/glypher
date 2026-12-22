package dev.glypher.core.render

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.GeneratorKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

private const val TAU = 2 * PI

/** The third family of generators: smoke, stars, water and charge. Pure functions of seed, parameters and time. */
internal fun flowParticles(kind: GeneratorKind, seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame): Boolean {
    fun run(period: Double) = Run(seed, params, t, period)
    when (kind) {
        GeneratorKind.SMOKE -> run(3600.0).smoke(out)
        GeneratorKind.STARFIELD -> run(6000.0).starfield(out)
        GeneratorKind.SHOOTING_STARS -> run(2600.0).shootingStars(out)
        GeneratorKind.DUST -> run(8000.0).dust(out)
        GeneratorKind.PUDDLE -> run(1600.0).puddle(out)
        GeneratorKind.GAS -> run(4000.0).gas(out)
        GeneratorKind.WATERFALL -> run(1400.0).waterfall(out)
        GeneratorKind.WELDING -> run(900.0).welding(out)
        GeneratorKind.CHARGE -> run(1600.0).charge(out)
        GeneratorKind.CURRENT -> run(1200.0).current(out)
        GeneratorKind.WHIRLPOOL -> run(3000.0).whirlpool(out)
        GeneratorKind.PETALS -> run(5200.0).petals(out)
        GeneratorKind.COMETS -> run(3200.0).comets(out)
        GeneratorKind.PULSE_RINGS -> run(2200.0).pulseRings(out)
        else -> return false
    }
    return true
}

/** Puffs that rise, widen and thin out. */
private fun Run.smoke(out: MutableFrame) {
    val wind = of("wind", 0.2)
    each(of("count", 9.0).toInt()) { i, age, _ ->
        val x = 6 + (n(i, 2) - 0.5) * 3 + wind * 8 * age + 1.2 * sin(age * 5 + i)
        val y = 13 - age * 15
        val r = 0.6 + age * 2.2
        val v = 200 * (1 - age) * (0.6 + 0.4 * n(i, 3))
        blob(out, x, y, r, v)
    }
}

/** Three layers of stars drifting sideways at their own speeds, twinkling. */
private fun Run.starfield(out: MutableFrame) {
    val count = of("count", 24.0).toInt()
    for (i in 0L until count) {
        val depth = 0.3 + 0.7 * n(i, 1)
        val x = ((n(i, 2) * 15 - time * 15 * depth) % 15 + 15) % 15 - 1
        val y = n(i, 3) * 13
        val tw = 0.65 + 0.35 * sin(t / 300.0 * (1 + n(i, 4)) + i)
        splat(out, x, y, 260 * depth * tw)
    }
}

/** Now and then a star shoots across with a long fading tail. */
private fun Run.shootingStars(out: MutableFrame) {
    each(of("count", 2.0).toInt()) { i, age, life ->
        if (age > 0.45) return@each
        val k = age / 0.45
        val sx = -2 + 6 * n(i, 10 + life)
        val sy = 1 + 5 * n(i, 20 + life)
        val dx = 1.0
        val dy = 0.35 + 0.4 * n(i, 30 + life)
        val head = k * 20
        for (s in 0 until 7) {
            val d = head - s * 0.8
            if (d < 0) break
            splat(out, sx + dx * d, sy + dy * d, 320 * (1 - s / 7.0) * (1 - k * 0.5))
        }
    }
}

/** Motes of dust wandering in a slow draught, catching the light. */
private fun Run.dust(out: MutableFrame) {
    for (i in 0L until of("count", 16.0).toInt()) {
        val a = TAU * time * (0.3 + 0.4 * n(i, 1))
        val x = 6 + 5.5 * sin(a + n(i, 2) * 9) * cos(a * 0.43 + n(i, 5) * 4)
        val y = 6 + 5.5 * sin(a * 0.71 + n(i, 3) * 9)
        val glint = sin(a * 2.3 + i).let { if (it > 0.92) 1.0 else 0.0 }
        splat(out, x, y, 70 + 50 * n(i, 4) + 200 * glint)
    }
}

/** Drops landing at random spots, each spreading a ring. */
private fun Run.puddle(out: MutableFrame) {
    each(of("count", 3.0).toInt()) { i, age, life ->
        val cx = 2 + 9 * n(i, 10 + life)
        val cy = 2 + 9 * n(i, 20 + life)
        val r = age * 6
        val v = 230 * (1 - age)
        if (age < 0.08) splat(out, cx, cy, 255.0)
        ring(out, cx, cy, r, 0.7, v)
        if (r > 1.6) ring(out, cx, cy, r - 1.6, 0.6, v * 0.4)
    }
}

/** Molecules bouncing off the rim and off nothing at all. */
private fun Run.gas(out: MutableFrame) {
    val speed = of("speed", 1.0)
    for (i in 0L until of("count", 10.0).toInt()) {
        val vx = (n(i, 1) - 0.5) * 2
        val vy = (n(i, 2) - 0.5) * 2
        // Bounce inside a 1..11 box by folding the straight path.
        fun fold(p: Double): Double { val m = (p % 20 + 20) % 20; return (if (m > 10) 20 - m else m) + 1 }
        val x = fold(n(i, 3) * 10 + vx * time * 22 * speed)
        val y = fold(n(i, 4) * 10 + vy * time * 22 * speed)
        splat(out, x, y, 240.0)
    }
}

/** Water pouring over the top edge, splashing at the bottom. */
private fun Run.waterfall(out: MutableFrame) {
    val width = of("width", 5.0)
    each(of("count", 22.0).toInt()) { i, age, life ->
        val x = 6.5 - width / 2 + width * n(i, 10 + life) + 0.4 * sin(age * 9 + i)
        val y = -1 + age * age * 13
        splat(out, x, y, 120 + 160 * age)
        if (age > 0.85) {
            val s = (age - 0.85) / 0.15
            val side = if (n(i, 40 + life) > 0.5) 1 else -1
            splat(out, x + side * s * 2.5, 12 - s * 1.5 + s * s * 2, 220 * (1 - s))
        }
    }
}

/** Sparks raining from a point above and skittering along the bottom. */
private fun Run.welding(out: MutableFrame) {
    val sx = 6 + 3 * sin(time * 0.4 + (seed and 7))
    splat(out, sx, 1.5, 200 + 55 * n(t / 50, 1))
    each(of("count", 20.0).toInt()) { i, age, life ->
        val vx = (n(i, 10 + life) - 0.5) * 9
        val drop = age * 1.4
        val x = sx + vx * age
        var y = 1.5 + 2 * n(i, 20 + life) * age + 13 * drop * drop
        var v = 360 * (1 - age)
        if (y > 11.5) { y = 11.5 - (y - 11.5) * 0.15; v *= 0.7 }
        splat(out, x, y, v)
    }
}

/** Charge drawn in from every side to the middle, which brightens until it flashes. */
private fun Run.charge(out: MutableFrame) {
    val count = of("count", 16.0).toInt()
    for (i in 0L until count) {
        val a = TAU * (i.toDouble() / count + n(i, 1 + slot) * 0.3)
        val k = ((u + n(i, 2) * 0.35) % 1.0)
        val r = 7.5 * (1 - k * k)
        val swirl = a + k * 1.2
        splat(out, 6 + r * cos(swirl), 6 + r * sin(swirl), 120 + 200 * k)
    }
    val core = u * u
    blob(out, 6.0, 6.0, 0.8 + core * 1.6, 120 + 135 * core)
    if (u > 0.94) for (i in MatrixSpec.ledIndices) {
        val r = hypot(i % 13 - 6.0, i / 13 - 6.0)
        out.plotMax(i % 13, i / 13, (220 * (1 - r / 8)).toInt().coerceAtLeast(0))
    }
}

/** Current running up wires, packets of charge climbing in lanes. */
private fun Run.current(out: MutableFrame) {
    val lanes = of("lanes", 4.0).toInt().coerceIn(1, 7)
    val gap = 12.0 / (lanes + 1)
    for (l in 0 until lanes) {
        val x = gap * (l + 1)
        for (y in 0 until 13) out.plotMax(x.toInt(), y, 22)
        for (k in 0..2) {
            val p = ((time * (0.8 + 0.4 * n(l.toLong(), 1)) + k / 3.0 + n(l.toLong(), 2)) % 1.0)
            val y = 13.5 - p * 16
            for (s in 0..2) splat(out, x, y + s, 280.0 * (1 - s / 3.0))
        }
    }
}

/** Particles circling a drain, falling in and coming back round. */
private fun Run.whirlpool(out: MutableFrame) {
    each(of("count", 22.0).toInt()) { i, age, _ ->
        val r = 6.4 * (1 - age) + 0.3
        val a = TAU * n(i, 1) + time * TAU * 0.6 + 2.6 / (r + 0.4)
        splat(out, 6 + r * cos(a), 6 + r * sin(a), 110 + 170 * age)
    }
}

/** Petals drifting down sideways, turning as they go: every other one shows its thin edge. */
private fun Run.petals(out: MutableFrame) {
    val wind = of("wind", 0.6)
    each(of("count", 8.0).toInt()) { i, age, life ->
        val x = n(i, 10 + life) * 13 - wind * 4 + wind * 9 * age + 1.6 * sin(age * 6 + i)
        val y = age * 15 - 1.5
        val turn = sin(age * 11 + i * 2)
        splat(out, x, y, 260.0)
        splat(out, x + turn, y + 0.5, 120 * abs(turn))
    }
}

/** Comets on tilted ellipses round the middle, each with its tail. */
private fun Run.comets(out: MutableFrame) {
    val count = of("count", 3.0).toInt()
    for (i in 0L until count) {
        val tilt = PI * n(i, 1)
        val a = 5.6
        val b = 2.2 + 2.5 * n(i, 2)
        val speed = (0.7 + 0.6 * n(i, 3)) * if (i % 2 == 0L) 1 else -1
        for (s in 0 until 6) {
            val th = TAU * (time * speed + n(i, 4)) - s * 0.16 * speed
            val ex = a * cos(th)
            val ey = b * sin(th)
            splat(out, 6 + ex * cos(tilt) - ey * sin(tilt), 6 + ex * sin(tilt) + ey * cos(tilt), 280 * (1 - s / 6.0))
        }
    }
    splat(out, 6.0, 6.0, 150.0)
}

/** Soft rings breathing out from the middle one after another, the way charge pulses. */
private fun Run.pulseRings(out: MutableFrame) {
    val rings = of("rings", 3.0).toInt().coerceAtLeast(1)
    for (k in 0 until rings) {
        val p = (u + k.toDouble() / rings) % 1.0
        ring(out, 6.0, 6.0, p * 8, 1.1, 240 * (1 - p) * (1 - p))
    }
}

/** A soft round blob of light. */
private fun blob(out: MutableFrame, cx: Double, cy: Double, r: Double, v: Double) {
    for (i in MatrixSpec.ledIndices) {
        val d = hypot(i % 13 - cx, i / 13 - cy)
        if (d < r + 1) out.plotMax(i % 13, i / 13, (v * exp(-(d * d) / (r * r + 0.2))).toInt().coerceIn(0, 255))
    }
}

/** A ring [width] thick at radius [r]. */
private fun ring(out: MutableFrame, cx: Double, cy: Double, r: Double, width: Double, v: Double) {
    for (i in MatrixSpec.ledIndices) {
        val d = abs(hypot(i % 13 - cx, i / 13 - cy) - r)
        if (d < width) out.plotMax(i % 13, i / 13, (v * (1 - d / width)).toInt().coerceIn(0, 255))
    }
}

