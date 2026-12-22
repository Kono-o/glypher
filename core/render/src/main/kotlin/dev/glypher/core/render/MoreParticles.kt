package dev.glypher.core.render

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.GeneratorKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Parameters of one generator run, with the cycle already worked out. */
internal class Run(val seed: Long, val p: Map<String, Double>, val t: Long, period: Double) {
    val period = p["periodMs"] ?: period
    val time = t / this.period
    /** 0..1 through the current cycle, and which cycle it is. */
    val slot = floor(time).toLong()
    val u = time - slot
    fun of(key: String, default: Double) = p[key] ?: default
    fun n(a: Long, b: Long) = noise(seed, a, b)
    /** Each particle lives on its own offset of the cycle; gives its age and which life it is on. */
    inline fun each(count: Int, body: (i: Long, age: Double, life: Long) -> Unit) {
        for (i in 0L until count) {
            val local = time + n(i, 1)
            val life = floor(local).toLong()
            body(i, local - life, life)
        }
    }
}

private const val TAU = 2 * PI

/** The second family of generators. All are pure functions of seed, parameters and time. */
internal fun moreParticles(kind: GeneratorKind, seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame): Boolean {
    fun run(period: Double) = Run(seed, params, t, period)
    when (kind) {
        GeneratorKind.SNOW -> run(4200.0).snow(out)
        GeneratorKind.EMBERS -> run(2200.0).embers(out)
        GeneratorKind.FIREFLIES -> run(5000.0).fireflies(out)
        GeneratorKind.SPARKLER -> run(520.0).sparkler(out)
        GeneratorKind.EXPLOSION -> run(1400.0).explosion(out)
        GeneratorKind.VOLCANO -> run(1500.0).volcano(out)
        GeneratorKind.GALAXY -> run(9000.0).galaxy(out)
        GeneratorKind.TORNADO -> run(1300.0).tornado(out)
        GeneratorKind.CODE -> run(1700.0).code(out)
        GeneratorKind.BALLS -> run(2600.0).balls(out)
        GeneratorKind.RADAR -> run(2600.0).radar(out)
        GeneratorKind.LAVA -> run(9000.0).lava(out)
        GeneratorKind.SWARM -> run(5200.0).swarm(out)
        GeneratorKind.BLOOM -> run(3600.0).bloom(out)
        GeneratorKind.TUNNEL -> run(1800.0).tunnel(out)
        else -> return false
    }
    return true
}

private fun Run.snow(out: MutableFrame) {
    val wind = of("wind", 0.0)
    val pile = of("pile", 0.0)
    each(of("count", 14.0).toInt()) { i, age, life ->
        val size = 0.45 + 0.55 * n(i, 2)
        val x = n(i, 10 + life) * 16 - 1.5 + wind * 9 * (age - 0.5) + 0.8 * sin(age * 7 + i)
        splat(out, x, age * 15.5 - 1.5, 290 * size)
    }
    for (x in 0 until MatrixSpec.SIZE) {
        val depth = pile * (0.7 + 0.3 * sin(x * 0.9 + (seed and 15)))
        for (k in 0..6) {
            val v = ((depth - k).coerceIn(0.0, 1.0) * 200).toInt()
            val bottom = (MatrixSpec.SIZE - 1 downTo 0).firstOrNull { MatrixSpec.isLit(x, it) } ?: continue
            if (v > 0) out.plotMax(x, bottom - k, v)
        }
    }
}

private fun Run.embers(out: MutableFrame) {
    val wind = of("wind", 0.15)
    each(of("count", 16.0).toInt()) { i, age, life ->
        val x = 2.5 + 7 * n(i, 20 + life) + wind * 12 * age * age + 0.9 * sin(age * 8 + i * 2)
        val flicker = 0.7 + 0.3 * sin(t / 45.0 + i * 3)
        splat(out, x, 12.5 - age * 14 * (0.6 + 0.4 * n(i, 3)), 420 * (1 - age) * flicker)
    }
}

private fun Run.fireflies(out: MutableFrame) {
    for (i in 0L until of("count", 8.0).toInt()) {
        val a = TAU * time * (0.5 + n(i, 1)) + i
        val x = 6 + 4.8 * sin(a + n(i, 2) * 6) * cos(a * 0.37 + i)
        val y = 6 + 4.8 * cos(a * 0.81 + n(i, 3) * 6)
        val blink = sin(a * 3.1 + n(i, 4) * 6).coerceAtLeast(0.0)
        splat(out, x, y, 40 + 330 * blink * blink)
    }
}

private fun Run.sparkler(out: MutableFrame) {
    val spread = of("spread", 1.0)
    splat(out, 6.0, 6.0, 255 + 160 * n(t / 40, 5))
    each(of("count", 18.0).toInt()) { i, age, life ->
        val angle = TAU * n(i, 30 + life)
        val far = (2.5 + 5 * n(i, 60 + life)) * spread * (1 - (1 - age) * (1 - age))
        splat(out, 6 + far * cos(angle), 6 + far * sin(angle) + 1.6 * age * age, 420 * (1 - age))
    }
}

private fun Run.explosion(out: MutableFrame) {
    val pull = of("gravity", 0.4)
    if (u < 0.07) for (i in MatrixSpec.ledIndices) {
        val r = hypot(i % 13 - 6.0, i / 13 - 6.0)
        if (r < 2 + u * 60) out[i % 13, i / 13] = (255 * (1 - r / 9)).toInt()
    }
    val go = 1 - (1 - u) * (1 - u) * (1 - u)
    for (i in 0L until of("count", 28.0).toInt()) {
        val angle = TAU * (i * 0.618 + n(i, 200 + slot))
        val far = go * (2.4 + 5.6 * n(i, 300 + slot))
        splat(out, 6 + far * cos(angle), 6 + far * sin(angle) + pull * 8 * u * u, 460 * (1 - u) * (1 - u))
    }
    // The ring of pressure in front of the debris.
    if (u < 0.45) for (i in MatrixSpec.ledIndices) {
        val d = abs(hypot(i % 13 - 6.0, i / 13 - 6.0) - u * 17)
        if (d < 0.8) out.plotMax(i % 13, i / 13, (170 * (1 - u / 0.45)).toInt())
    }
}

private fun Run.volcano(out: MutableFrame) {
    val spread = of("spread", 1.0)
    each(of("count", 16.0).toInt()) { i, age, life ->
        val vx = (n(i, 40 + life) - 0.5) * 11 * spread
        val up = 15 + 9 * n(i, 70 + life)
        for (k in 0..2) (age - k * 0.025).takeIf { it > 0 }?.let { a -> splat(out, 6 + vx * a, 8.5 - up * a + 22 * a * a, 420 * (1 - a) / (1 + k)) }
    }
    for (y in 9..12) for (x in 6 - (y - 7)..6 + (y - 7)) if (MatrixSpec.isLit(x, y)) out[x, y] = max(out[x, y], if (x == 6 || y == 9) 150 else 60)
}

private fun Run.galaxy(out: MutableFrame) {
    val arms = of("arms", 2.0).toInt().coerceIn(1, 6)
    val count = of("count", 46.0).toInt()
    for (i in 0L until count) {
        val r = 0.6 + 6.0 * Math.sqrt((i + 0.5) / count)
        // Outer stars take longer to go round, like the real thing.
        val a = TAU * (time * 2.2 / (0.6 + r * 0.22) * 0.5 + (i % arms).toDouble() / arms) + r * 0.62 + (n(i, 2) - 0.5) * 0.8
        splat(out, 6 + r * cos(a), 6 + r * sin(a), (90 + 190 * n(i, 3)) * (0.75 + 0.25 * sin(t / 180.0 + i)))
    }
    splat(out, 6.0, 6.0, 420.0)
}

private fun Run.tornado(out: MutableFrame) {
    for (i in 0L until of("count", 34.0).toInt()) {
        val h = (n(i, 1) + time * 0.22 * (0.5 + n(i, 2))) % 1.0
        val wide = 0.7 + 5.2 * h * h
        val a = TAU * (time * (1.6 - h * 0.7) + n(i, 3))
        val sway = 1.2 * sin(TAU * time / 5 + h * 3)
        splat(out, 6 + sway * (1 - h * 0.4) + wide * cos(a), 12 - h * 12.5 + 0.5 * sin(a), 130 + 140 * sin(a).coerceAtLeast(-0.6))
    }
}

private fun Run.code(out: MutableFrame) {
    val tail = of("tail", 6.0)
    val columns = of("count", 9.0).toInt().coerceIn(1, 13)
    for (x in 0 until MatrixSpec.SIZE) {
        val own = n(x.toLong(), 1)
        if (n(x.toLong(), 9) * 13 > columns + 3) continue
        val local = time * (0.6 + 0.8 * own) + n(x.toLong(), 2)
        val head = (local - floor(local)) * (MatrixSpec.SIZE + tail)
        for (y in 0 until MatrixSpec.SIZE) {
            val behind = head - y
            if (behind < 0 || behind > tail) continue
            val glyph = 0.55 + 0.45 * n(x * 31L + y, t / 110)
            out.plotMax(x, y, (if (behind < 1) 255.0 else 215 * (1 - behind / tail) * glyph).toInt())
        }
    }
}

private fun Run.balls(out: MutableFrame) {
    for (i in 0L until of("count", 3.0).toInt()) {
        val bounce = time * (0.8 + 0.5 * n(i, 1)) + n(i, 2)
        val u = bounce - floor(bounce)
        val high = 9.5 * (0.6 + 0.4 * n(i, 3))
        val x = 6 + 4.0 * sin(TAU * time * 0.31 * (0.6 + n(i, 4)) + i * 2.1)
        val floorY = 11.0 - abs(x - 6) * 0.35
        val y = floorY - 4 * high * u * (1 - u)
        for (d in listOf(0.0, 0.9)) for (e in listOf(0.0, 0.9)) splat(out, x + d - 0.45, y + e - 0.45, 330.0)
        if (u < 0.08) splat(out, x, floorY + 1, 200.0)
    }
}

private fun Run.radar(out: MutableFrame) {
    for (i in MatrixSpec.ledIndices) {
        val x = i % 13
        val y = i / 13
        val behind = (u - MatrixSpec.clockwiseAngle(x, y) / TAU + 1) % 1.0
        val r = hypot(x - 6.0, y - 6.0)
        val beam = if (behind < 0.03) 235.0 else 110 * exp(-behind * 7)
        out.plotMax(x, y, max(beam, if (r > 5.5) 34.0 else if (r in 2.6..3.5) 16.0 else 0.0).toInt())
    }
    for (k in 0L until of("count", 3.0).toInt()) {
        val round = (slot + k) / 3
        val angle = n(k, 50 + round)
        val r = 2 + 3.4 * n(k, 80 + round)
        val since = (u - angle + 1) % 1.0
        splat(out, 6 + r * sin(TAU * angle), 6 - r * cos(TAU * angle), 420 * exp(-since * 3))
    }
}

private fun Run.lava(out: MutableFrame) {
    val count = of("count", 5.0).toInt().coerceIn(1, 10)
    val blobs = (0L until count).map { i ->
        val a = TAU * (time * (0.6 + 0.8 * n(i, 1)) + n(i, 2))
        Triple(6 + 3.4 * sin(a * 0.5 + i * 2), 6 - 5.6 * cos(a), 2.6 + 2.4 * n(i, 3))
    }
    for (i in MatrixSpec.ledIndices) {
        val x = i % 13
        val y = i / 13
        val heat = blobs.sumOf { (bx, by, s) -> s / ((x - bx) * (x - bx) + (y - by) * (y - by) + 0.8) }
        out.plotMax(x, y, (((heat - 0.75) / 0.9).coerceIn(0.0, 1.0) * 255).toInt())
    }
}

private fun Run.swarm(out: MutableFrame) {
    for (i in 0L until of("count", 16.0).toInt()) for (k in 0..2) {
        val a = TAU * (time - k * 0.012)
        val lag = n(i, 1) * 0.9
        val cx = 6 + 3.6 * sin(a - lag) + 1.2 * sin(3 * a - lag)
        val cy = 6 + 3.2 * sin(2 * a - lag * 2)
        splat(out, cx + 3.2 * (n(i, 2) - 0.5) + sin(a * 5 + i) * 0.7, cy + 3.2 * (n(i, 3) - 0.5) + cos(a * 4 + i) * 0.7, 250.0 / (1 + k * 1.6))
    }
}

private fun Run.bloom(out: MutableFrame) {
    val petals = of("count", 5.0).toInt().coerceIn(2, 12)
    val open = 0.5 - 0.5 * cos(TAU * u)
    for (i in MatrixSpec.ledIndices) {
        val dx = i % 13 - 6.0
        val dy = i / 13 - 6.0
        val r = hypot(dx, dy)
        val edge = 1.2 + 5.2 * open * (0.55 + 0.45 * cos(petals * (atan2(dy, dx) + time * 0.9)))
        val v = ((edge - r + 0.5).coerceIn(0.0, 1.0)) * (110 + 145 * (r / 6.5))
        out.plotMax(i % 13, i / 13, v.toInt().coerceAtMost(255))
    }
}

private fun Run.tunnel(out: MutableFrame) {
    val sides = of("count", 4.0).toInt().coerceIn(3, 12)
    for (i in MatrixSpec.ledIndices) {
        val dx = i % 13 - 6.0
        val dy = i / 13 - 6.0
        val a = atan2(dy, dx) + time * 0.25
        val wedge = TAU / sides
        val r = hypot(dx, dy) * cos(((a % wedge + wedge) % wedge) - wedge / 2) / cos(wedge / 2)
        val ring = 7.0 / (r + 1.1) + time * 1.6
        val wall = abs((ring - floor(ring)) - 0.5) * 2
        out.plotMax(i % 13, i / 13, (255 * ((wall - 0.35) / 0.4).coerceIn(0.0, 1.0) * (0.25 + 0.12 * r)).roundToInt().coerceAtMost(255))
    }
}

// ---- fireworks ------------------------------------------------------------------------------------

private const val CLIMB = 0.16

/** One LED at full strength (or [level]): spark heads are points, not smudges. */
private fun point(out: MutableFrame, x: Double, y: Double, level: Int = 255) {
    val i = x.roundToInt(); val j = y.roundToInt()
    if (MatrixSpec.isLit(i, j)) out[i, j] = maxOf(out[i, j], level.coerceIn(0, 255))
}

/** How far a spark has flown: a bang that throws it out hard, then air that slows it right down. */
private fun burst(k: Double, sharpness: Double = 6.5) = (1 - exp(-sharpness * k)) / (1 - exp(-sharpness))

/**
 * Rockets out of step: a quick spark goes up and bursts. Every spark is a bright point with a dim trail
 * pointing back to the centre; bursts fly out fast, slow down, sag a touch and twinkle out.
 */
internal fun fireworks(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val period = params["periodMs"] ?: 2000.0
    val sparks = (params["count"] ?: 14.0).toInt().coerceIn(6, 32)
    val rockets = (params["rockets"] ?: 2.0).toInt().coerceIn(1, 5)
    val spread = params["spread"] ?: 1.0
    val sag = (params["gravity"] ?: 0.4) * 1.8
    for (rocket in 0L until rockets) {
        val time = t / period + rocket.toDouble() / rockets
        val slot = floor(time).toLong()
        val u = time - slot
        val x = 3.5 + 5 * noise(seed, slot, rocket)
        val y = 3.5 + 2.5 * noise(seed, slot, rocket + 20)
        if (u < CLIMB) {
            val k = u / CLIMB
            val at = 13 - (13 - y) * (1 - (1 - k) * (1 - k))
            point(out, x, at)
            point(out, x, at + 1.3, 60)
            continue
        }
        val k = (u - CLIMB) / (1 - CLIMB)
        // The bang: everything at full strength for a moment, then a bright core that shrinks away.
        when {
            k < 0.035 -> for (dx in -1..1) for (dy in -1..1) point(out, x + dx, y + dy)
            k < 0.09 -> { point(out, x, y); for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) point(out, x + dx, y + dy, 140) }
            k < 0.14 -> point(out, x, y, 150)
        }
        val go = burst(k)
        val style = (params["style"] ?: 0.0).toInt().let { if (it >= 5) (noise(seed, slot, rocket + 50) * 5).toInt() else it }
        for (i in 0 until sparks) {
            val jitter = noise(seed, slot, 100L + i)
            val angle = 2 * PI * (i + 0.5 * noise(seed, slot, 200L)) / sparks
            // Full bright while flying, then each one twinkles out on its own.
            val alive = k < 0.55 || noise(seed, t / 60, 300L + i + rocket * 50) < 1.15 - k * 1.1
            val head = if (k < 0.55) 255 else (255 * (1.1 - k)).roundToInt().coerceAtLeast(90)
            fun spark(far: Double, drop: Double, trail: Int = 1, tail: Double = 0.9) {
                if (!alive) return
                val sx = x + far * cos(angle); val sy = y + far * sin(angle) + drop
                point(out, sx, sy, head)
                // The trail points back the way it came and fades as the spark slows down.
                val fast = (1 - k).coerceAtLeast(0.0)
                for (s in 1..trail) point(out, sx - s * tail * cos(angle), sy - s * tail * sin(angle) - drop * 0.15 * s, (head * 0.38 * fast / s).roundToInt())
            }
            when (style) {
                1 -> spark(5.0 * spread * go, sag * k * k) // Ring: one clean circle.
                2 -> spark((3.6 + 1.2 * jitter) * spread * burst(k, 4.0), sag * 3.2 * k * k, trail = 3, tail = 0.8) // Willow: long, drooping tails.
                3 -> { // Crackle: they go out, then pop.
                    val far = (3.0 + 2.0 * jitter) * spread * go
                    val pop = k < 0.45 || noise(seed, t / 45, 400L + i) > 0.5
                    if (pop) spark(far, sag * k * k, trail = 0)
                }
                4 -> spark(5.2 * spread * go, sag * 0.5 * k * k, trail = 3, tail = 1.0) // Chrysanthemum: long straight rays.
                else -> spark((3.2 + 1.8 * jitter) * spread * go, sag * k * k) // Peony: a full ball.
            }
        }
    }
}
