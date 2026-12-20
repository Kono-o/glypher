package dev.glypher.core.render

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.GeneratorKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Adds a soft dot at a fractional position, spread over the four nearest LEDs. */
private fun splat(out: MutableFrame, x: Double, y: Double, level: Double) {
    val left = floor(x).toInt()
    val top = floor(y).toInt()
    for (i in left..left + 1) for (j in top..top + 1) {
        if (!MatrixSpec.isLit(i, j)) continue
        val v = (level * (1 - abs(i - x)) * (1 - abs(j - y))).roundToInt()
        out[i, j] = maxOf(out[i, j], v.coerceIn(0, 255))
    }
}

/** Repeatable 0..1 noise: the same inputs always give the same value. */
private fun noise(seed: Long, a: Long, b: Long): Double {
    var h = seed * -0x61c8864680b583ebL + a * -0x40a7b892e31b1a47L + b * -0x6b2fb644ecceee15L
    h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L
    h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L
    return ((h xor (h ushr 31)) ushr 11).toDouble() / (1L shl 53)
}

/** Seeded paths with subpixel splatting. Evaluate directly at any playhead, including after sleep. */
internal fun particles(kind: GeneratorKind, seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val count = (params["count"] ?: 14.0).toInt()
    val phase = (t % (params["periodMs"] ?: 2000.0)) / (params["periodMs"] ?: 2000.0)
    val tau = PI * 2
    fun light(x: Double, y: Double, level: Double) = splat(out, x, y, level)
    // Fast straight-line movers need a longer tail to read as streaks.
    val gap = if (kind == GeneratorKind.METEORS || kind == GeneratorKind.RAIN || kind == GeneratorKind.WARP) 0.055 else 0.022
    for (i in 0 until count) {
        val a = (i * .618033989 + (seed and 255) / 256.0) % 1.0
        val f = i.toDouble() / count
        for (trail in 0..3) {
            val time = phase - trail * gap
            val u = (time + f + 1) % 1.0
            val glow = 310.0 / (1 + trail)
            when (kind) {
                GeneratorKind.GRAVITY -> {
                    val r = 7.4 * (1 - u)
                    val theta = a * tau + u * u * 3.8
                    light(6 + r * cos(theta), 6 + r * sin(theta), glow)
                }
                GeneratorKind.FOUNTAIN -> light(6 + (a - .5) * u * 14, 12 - 44 * u * (1 - u), glow * (1 - u * u))
                GeneratorKind.HELIX -> {
                    val theta = tau * (f + time) + (i % 2) * PI
                    light(6 + 4.7 * cos(theta), f * 12, glow * (.62 + .38 * sin(theta)))
                }
                GeneratorKind.METEORS -> light(a * 17 - 5 * u, u * 16 - 2, glow)
                GeneratorKind.AURORA -> light(f * 13, 6 + 3 * sin(tau * (f + time)) + 2 * cos(tau * (2 * f - time)), glow)
                GeneratorKind.PULSAR -> {
                    val r = 4.4 + 1.8 * sin(tau * (time + f * 3))
                    light(6 + r * cos(f * tau), 6 + r * sin(f * tau), glow)
                }
                GeneratorKind.WARP -> {
                    val r = 8 * u * u
                    light(6 + r * cos(a * tau), 6 + r * sin(a * tau), glow * (0.25 + 0.75 * u))
                }
                GeneratorKind.RAIN -> light(floor(a * 13), u * 18 - 3, glow)
                else -> return
            }
        }
    }
}

/** Two rockets out of step: each climbs, then bursts into sparks that sag and fade. */
internal fun fireworks(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val period = params["periodMs"] ?: 2000.0
    val sparks = (params["count"] ?: 14.0).toInt()
    for (rocket in 0L..1L) {
        val time = t / period + rocket * 0.5
        val slot = floor(time).toLong()
        val u = time - slot
        val x = 3 + 6 * noise(seed, slot, rocket)
        val y = 3 + 3 * noise(seed, slot, rocket + 2)
        if (u < CLIMB) {
            val k = u / CLIMB
            for (trail in 0..2) splat(out, x, 13 - (13 - y) * k + trail, 255.0 / (1 + trail))
        } else {
            val k = (u - CLIMB) / (1 - CLIMB)
            if (k < 0.12) splat(out, x, y, 255.0)
            for (i in 0 until sparks) {
                val angle = 2 * PI * (i + noise(seed, slot, 10L + i) * 0.5) / sparks
                val reach = (2.6 + 2.4 * noise(seed, slot, 100L + i)) * (1 - (1 - k) * (1 - k))
                splat(out, x + reach * cos(angle), y + reach * sin(angle) + 2.2 * k * k, 480 * (1 - k))
            }
        }
    }
}

private const val CLIMB = 0.28

/** A strike at the start of each period: jagged bolts, a faint sky flash, a flicker, then dark. */
internal fun lightning(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val period = params["periodMs"] ?: 1200.0
    val bolts = (params["count"] ?: 1.0).toInt().coerceIn(1, 4)
    val slot = floor(t / period).toLong()
    val u = t / period - slot
    if (u > 0.6) return
    val flicker = if (u in 0.14..0.2) 0.25 else 1.0
    val glow = (1 - u / 0.6) * flicker
    if (u < 0.08) for (i in MatrixSpec.ledIndices) out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = 46
    for (b in 0 until bolts) {
        var x = (3 + 6 * noise(seed, slot, 40L + b)).roundToInt()
        for (y in 0 until MatrixSpec.SIZE) {
            if (MatrixSpec.isLit(x, y)) out[x, y] = maxOf(out[x, y], (255 * glow).roundToInt())
            // A short side branch now and then.
            val turn = noise(seed + b, slot, 60L + y)
            if (turn > 0.8 && MatrixSpec.isLit(x + 1, y)) out[x + 1, y] = maxOf(out[x + 1, y], (120 * glow).roundToInt())
            x += if (turn < 0.36) -1 else if (turn > 0.64) 1 else 0
        }
    }
}

/** Smooth noise scrolling upwards, cooled with height: tongues of flame. */
internal fun flame(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val rise = t / (params["periodMs"] ?: 130.0)
    val height = 2 + 12 * (params["amp"] ?: 0.6)
    for (i in MatrixSpec.ledIndices) {
        val x = i % MatrixSpec.SIZE
        val y = i / MatrixSpec.SIZE
        val fx = x / 2.0
        val fy = (y + rise) / 2.6
        val x0 = floor(fx).toLong()
        val y0 = floor(fy).toLong()
        val kx = ease(fx - x0)
        val ky = ease(fy - y0)
        val top = noise(seed, x0, y0) * (1 - kx) + noise(seed, x0 + 1, y0) * kx
        val bottom = noise(seed, x0, y0 + 1) * (1 - kx) + noise(seed, x0 + 1, y0 + 1) * kx
        val heat = (top * (1 - ky) + bottom * ky) * 1.25 - (MatrixSpec.SIZE - 1 - y) / height + 0.35
        val v = (heat.coerceIn(0.0, 1.0).let { it * it } * 255).roundToInt()
        if (v > 8) out[x, y] = v
    }
}

private fun wave1(seed: Long, x: Double): Double {
    val i = floor(x).toLong()
    return noise(seed, i, 7) + (noise(seed, i + 1, 7) - noise(seed, i, 7)) * ease(x - i)
}

/** Every other column is a trough, so the wave reads as spikes rather than a blob. */
private fun spike(seed: Long, i: Long) = noise(seed, i, 3) * if (Math.floorMod(i, 2L) == 0L) 1.0 else 0.4

/** Speech: syllables with gaps between them, travelling right to left, mirrored on the middle row. */
internal fun waveform(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val speed = params["speed"] ?: 7.0
    val amp = params["amp"] ?: 1.0
    val gap = (params["gap"] ?: 0.0).toInt()
    val travel = t / 1000.0 * speed
    for (x in 0 until MatrixSpec.SIZE) {
        if (gap > 0 && x % (gap + 1) != 0) continue
        // With gaps the bars stand still and only their height changes.
        val at = if (gap > 0) x * 1.7 + travel else floor(travel) + x
        val syllable = (wave1(seed, at / 5.5) * 1.5 - 0.25).coerceIn(0.0, 1.0)
        val half = 0.35 + 6.4 * amp * syllable * (0.12 + 0.88 * if (gap > 0) wave1(seed + 1, at) else spike(seed, floor(at).toLong()))
        for (y in 0 until MatrixSpec.SIZE) {
            val d = abs(y - 6)
            val v = ((half - d + 0.65).coerceIn(0.0, 1.0) * (255 - 14 * d)).toInt()
            if (v > 0 && MatrixSpec.isLit(x, y)) out[x, y] = v
        }
    }
}

internal fun spiral(params: Map<String, Double>, t: Long, out: MutableFrame) {
    val period = params["periodMs"] ?: 2400.0
    val arms = (params["arms"] ?: 2.0).toInt().coerceIn(1, 6)
    for (i in MatrixSpec.ledIndices) {
        val x = i % MatrixSpec.SIZE
        val y = i / MatrixSpec.SIZE
        val r = kotlin.math.hypot(x - 6.0, y - 6.0)
        val turn = MatrixSpec.clockwiseAngle(x, y) / (2 * PI) * arms - r / 5.0 + t / period * arms
        val v = 0.5 + 0.5 * cos(2 * PI * turn)
        out[x, y] = (255 * v * v * v).toInt()
    }
}

internal fun plasma(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val a = 2 * PI * t / (params["periodMs"] ?: 6000.0) + (seed and 63)
    for (i in MatrixSpec.ledIndices) {
        val x = i % MatrixSpec.SIZE - 6.0
        val y = i / MatrixSpec.SIZE - 6.0
        val v = sin(x * 0.62 + a) + sin(y * 0.55 - a * 1.3) + sin((x + y) * 0.42 + a * 0.7) + sin(kotlin.math.hypot(x, y) * 0.8 - a * 2)
        out[i % MatrixSpec.SIZE, i / MatrixSpec.SIZE] = (255 * (v / 4 + 0.32).coerceIn(0.0, 1.0).let { it * it * 1.6 }).toInt().coerceAtMost(255)
    }
}

internal fun snake(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val period = params["periodMs"] ?: 5000.0
    val tail = (params["tail"] ?: 9.0).toInt().coerceIn(1, 40)
    val shift = (seed and 7) * 0.4
    for (k in tail * 2 downTo 0) {
        val a = 2 * PI * (t / period - k * 0.011) + shift
        splat(out, 6 + 4.9 * sin(2 * a), 6 + 4.9 * sin(3 * a + 0.7), 300.0 * (1 - k / (tail * 2 + 1.0)))
    }
}

internal fun confetti(seed: Long, params: Map<String, Double>, t: Long, out: MutableFrame) {
    val period = params["periodMs"] ?: 2400.0
    val count = (params["count"] ?: 16.0).toInt()
    for (i in 0 until count) {
        val u = (t / period * (0.7 + 0.6 * noise(seed, i.toLong(), 1)) + noise(seed, i.toLong(), 2)) % 1.0
        val x = noise(seed, i.toLong(), 3) * 12 + 1.4 * sin(u * 9 + i)
        // Scraps catch the light as they tumble.
        splat(out, x, u * 16 - 1.5, 120 + 170 * abs(sin(u * 14 + i * 1.7)))
    }
}

internal fun atom(params: Map<String, Double>, t: Long, out: MutableFrame) {
    val period = params["periodMs"] ?: 1800.0
    val rings = (params["count"] ?: 3.0).toInt().coerceIn(1, 4)
    splat(out, 6.0, 6.0, 255.0)
    for (o in 0 until rings) {
        val tilt = PI * o / rings
        for (k in 0..70) {
            val ahead = k / 71.0
            val a = 2 * PI * (t / period + o * 0.31 - ahead)
            val u = 5.8 * cos(a)
            val v = 2.0 * sin(a)
            splat(out, 6 + u * cos(tilt) - v * sin(tilt), 6 + u * sin(tilt) + v * cos(tilt), if (k < 12) 330 * (1 - k / 13.0) + 12 else 14.0)
        }
    }
}
