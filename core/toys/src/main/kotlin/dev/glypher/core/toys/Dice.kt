package dev.glypher.core.toys

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.matrix.PixelFont
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private typealias Matrix = DoubleArray // 3 x 3, row by row

private fun Matrix.times(o: Matrix) = DoubleArray(9) { i -> (0..2).sumOf { k -> this[i / 3 * 3 + k] * o[k * 3 + i % 3] } }
private fun turnAbout(x: Double, y: Double, z: Double, a: Double): Matrix {
    val c = cos(a); val s = sin(a); val t = 1 - c
    return doubleArrayOf(t * x * x + c, t * x * y - s * z, t * x * z + s * y, t * x * y + s * z, t * y * y + c, t * y * z - s * x, t * x * z - s * y, t * y * z + s * x, t * z * z + c)
}

/**
 * Real tumbling dice. A six-sided one is a solid cube drawn in three dimensions: it is thrown in
 * from a side, bounces (you feel each knock), spins slower and slower and settles on its face.
 */
internal class Dice(r: Random, o: Options) : Toy(r, o) {
    private val sides = number("sides", 6.0).toInt()
    private val count = number("count", 1.0).toInt().coerceIn(1, 2)
    private val dice = List(count) { Die() }
    private var rolled = false
    private val still get() = dice.all { it.t >= 1 }
    override val readout get() = if (!still) "" else if (rolled) "${dice.sumOf { it.face }}" else "Shake to roll"

    private inner class Die {
        var face = random.nextInt(sides) + 1
        var t = 1.0
        private var length = 1.0
        private var from = 1.0
        private var axis = doubleArrayOf(1.0, 0.0, 0.0)
        private var turns = 0.0
        private var bounces = 0

        fun throwIt(force: Double) {
            face = random.nextInt(sides) + 1
            t = 0.0; bounces = 0
            length = 1.25 + random.nextDouble() * 0.5 + force * 0.12
            from = if (random.nextBoolean()) 1.0 else -1.0
            val x = random.nextDouble(-1.0, 1.0); val y = random.nextDouble(-1.0, 1.0); val z = random.nextDouble(-0.5, 0.5)
            val n = sqrt(x * x + y * y + z * z).coerceAtLeast(0.2)
            axis = doubleArrayOf(x / n, y / n, z / n)
            turns = 2.2 + random.nextDouble() * 1.6 + force * 0.3
        }

        fun step(dt: Double) {
            if (t >= 1) return
            t = (t + dt / length).coerceAtMost(1.0)
            val hits = (hop * 4).toInt()
            if (hits > bounces) { bounces = hits; buzz(if (hits == 1) Buzz.THUD else if (hits < 4) Buzz.CLICK else Buzz.TICK) }
            if (t >= 1) buzz(Buzz.THUD)
        }

        /** 0..1 over the throw, quicker towards the end as the hops get shorter. */
        private val hop get() = (t / 0.86).coerceAtMost(1.0).pow(0.75)
        private val left get() = 1 - t

        /** What is still to be turned through before it lies flat. */
        val spin get() = turns * 2 * PI * left.pow(1.8)
        val lift get() = abs(sin(hop * 4 * PI)) * 3.4 * left.pow(1.3)
        val slide get() = from * 5.5 * left.pow(2.2)

        fun pose(): Matrix = turnAbout(axis[0], axis[1], axis[2], spin).times(FLAT[(face - 1) % 6])
    }

    override fun step(i: ToyInput) {
        if (i.flick && dice.all { it.t > 0.35 }) { rolled = true; dice.forEach { it.throwIt(i.shake.coerceAtMost(3.0)) }; buzz(Buzz.CLICK) }
        dice.forEach { it.step(i.dt) }
    }

    override fun draw(out: MutableFrame) {
        if (sides == 6) return dice.forEachIndexed { d, die ->
            if (count == 1) cube(out, die, 6.0, 6.0, 5.6, 0.714, 0.27) else cube(out, die, if (d == 0) 4.0 else 8.0, if (d == 0) 3.0 else 9.0, 2.55, 0.784, 0.25)
        }
        dice.forEachIndexed { d, die ->
            val text = "${if (die.t < 0.8) (die.face + (die.t * 23).toInt()) % sides + 1 else die.face}"
            if (count == 1) {
                // Dice with other shapes: their outline spins round the number and foreshortens as it turns over.
                val corners = when (sides) { 4 -> 3; 8, 10 -> 4; 12 -> 5; 20 -> 6; else -> 10 }
                val squash = 1 - 0.65 * abs(sin(die.spin * 0.8)) * (1 - die.t)
                for (k in 0 until corners) {
                    val a = 2 * PI * k / corners + die.spin; val b = 2 * PI * (k + 1) / corners + die.spin
                    for (n in 0..12) { val q = n / 12.0; out.dot(6 + die.slide * 0.5 + (sin(a) + (sin(b) - sin(a)) * q) * 6, 6 - die.lift * 0.6 - (cos(a) + (cos(b) - cos(a)) * q) * 6 * squash, 120.0) }
                }
                out.text(text, 4 - (die.lift * 0.6).toInt() + if (sides == 4) 1 else 0)
            } else out.text(text, (if (d == 0) 1 else 7) - (die.lift * 0.5).toInt(), PixelFont.TINY_3X5)
        }
    }

    private fun cube(out: MutableFrame, die: Die, cx: Double, cy: Double, s: Double, spread: Double, pip: Double) {
        val m = die.pose()
        val x0 = cx + die.slide * s / 5.6
        val y0 = cy - die.lift * s / 5.6
        // Smaller in the air, so there is room to see it turn; it comes closer as it lands.
        val size = s * (0.64 + 0.36 * die.t.pow(3))
        val reach = size * 1.75
        // The way the viewer looks, as the cube sees it.
        val d = doubleArrayOf(m[6], m[7], m[8])
        for (led in MatrixSpec.ledIndices) {
            if (abs(led % N - x0) > reach || abs(led / N - y0) > reach) continue
            // One look per LED, no smoothing: hard edges are what makes it read as a cube this small.
            val px = led % N - x0; val py = led / N - y0
            val o = DoubleArray(3) { m[it] * px + m[3 + it] * py }
            // Where the line of sight enters the cube, and through which face.
            var near = -1e9; var far = 1e9; var axis = 0
            for (k in 0..2) {
                if (abs(d[k]) < 1e-9) { if (abs(o[k]) > size) far = -1e9; continue }
                val a = (-size - o[k]) / d[k]; val b = (size - o[k]) / d[k]
                if (minOf(a, b) > near) { near = minOf(a, b); axis = k }
                far = minOf(far, maxOf(a, b))
            }
            if (near > far) continue
            val side = if (o[axis] + d[axis] * near > 0) 1 else -1
            val face = if (side > 0) axis + 1 else 6 - axis
            val u = (o[(axis + 1) % 3] + d[(axis + 1) % 3] * near) / size
            val v = (o[(axis + 2) % 3] + d[(axis + 2) % 3] * near) / size
            val dotted = PIPS[face - 1].any { (a, b) -> maxOf(abs(u - a * spread), abs(v - b * spread)) < pip }
            // Lit from the upper left, so every side of the cube has its own shade.
            val light = side * (-0.45 * m[axis] - 0.6 * m[3 + axis] - 0.66 * m[6 + axis])
            out.plotMax(led % N, led / N, if (dotted) 255 else (8 + 85 * light.coerceAtLeast(0.0).pow(1.6)).toInt())
        }
    }

    private companion object {
        val PIPS: List<List<Pair<Int, Int>>> = listOf(
            listOf(0 to 0), listOf(-1 to -1, 1 to 1), listOf(-1 to -1, 0 to 0, 1 to 1), listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1),
            listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1), listOf(-1 to -1, -1 to 0, -1 to 1, 1 to -1, 1 to 0, 1 to 1),
        )

        /** The turn that brings each face to the front. Faces 1, 2, 3 look along +x, +y, +z; opposite faces add up to 7. */
        val FLAT: List<Matrix> = listOf(
            turnAbout(0.0, 1.0, 0.0, PI / 2), turnAbout(1.0, 0.0, 0.0, -PI / 2), turnAbout(0.0, 1.0, 0.0, PI),
            turnAbout(0.0, 1.0, 0.0, 0.0), turnAbout(1.0, 0.0, 0.0, PI / 2), turnAbout(0.0, 1.0, 0.0, -PI / 2),
        )
    }
}
