package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Kit.anim
import dev.glypher.core.render.Kit.look
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Calls and notifications in the manner of the phone's own signals, drawn from scratch: every LED
 * is fully on or fully off, shades are made of dots, shapes are symmetric, snap into place and
 * leave plenty of darkness between them.
 */
internal object SignalPresets {
    private const val STEP = 40
    private const val TRAIL = 0.45

    /** Is the LED at ([x], [y]) lit, [t] seconds in? */
    fun interface Shape { fun lit(x: Int, y: Int, t: Double): Boolean }

    private fun film(seconds: Double, shape: Shape): List<FrameData> {
        val out = ArrayList<FrameData>()
        var last: Frame? = null
        var held = 0
        // What just went out lingers for a moment at half, then a quarter: a soft trail behind every move.
        var glow = IntArray(MatrixSpec.CELLS)
        for (k in 0 until (seconds * 1000 / STEP).roundToInt()) {
            val t = k * STEP / 1000.0 + 1e-6
            glow = IntArray(MatrixSpec.CELLS) { if (shape.lit(it % 13, it / 13, t)) 255 else (glow[it] * TRAIL).toInt().let { v -> if (v < 40) 0 else v } }
            val f = Frame.of(glow.copyOf())
            if (f == last) { held += STEP; continue }
            last?.let { out += fd(it, held) }
            last = f; held = STEP
        }
        out += fd(last!!, held)
        return out
    }

    fun call(id: String, name: String, about: String, seconds: Double, shape: Shape): Scene =
        look("call.signal.$id", name, SceneCategory.CALL, about, anim("Signal", film(seconds, shape)), tags = "signal")

    /** Notifications end in the dark, so that playing one twice reads as two knocks. */
    fun note(id: String, name: String, about: String, seconds: Double, shape: Shape): Scene =
        look("notification.signal.$id", name, SceneCategory.NOTIFICATION, about, anim("Signal", film(seconds, shape)), tags = "signal")

    // ---- building blocks ----
    private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    /** A shade from 0 to 1 as a pattern of dots. */
    fun dots(x: Int, y: Int, k: Double) = k > (BAYER[y % 4 * 4 + x % 4] + 0.5) / 16
    fun far(x: Int, y: Int, cx: Double = 6.0, cy: Double = 6.0) = hypot(x - cx, y - cy)
    fun ring(x: Int, y: Int, r: Double, cx: Double = 6.0, cy: Double = 6.0) = r > 0 && abs(far(x, y, cx, cy) - r) < 0.55
    fun diamond(x: Int, y: Int) = abs(x - 6) + abs(y - 6)
    fun box(x: Int, y: Int) = maxOf(abs(x - 6), abs(y - 6))
    fun ease(t: Double) = t.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
    /** 0 at the ends, 1 in the middle. */
    fun hump(t: Double) = if (t <= 0 || t >= 1) 0.0 else sin(PI * t)
    fun noise(a: Int, b: Int): Double = (sin(a * 127.1 + b * 311.7) * 43758.5453).let { it - kotlin.math.floor(it) }

    /** A walker seen from the side, four steps to a stride, facing right. Five wide, nine high. */
    private val WALK = listOf(
        listOf("..#..", "..#..", ".##..", ".###.", ".#.#.", ".##..", ".#.#.", "#..#.", "#...#"),
        listOf("..#..", "..#..", ".##..", ".##..", ".##..", ".##..", ".###.", ".#.#.", "#..#."),
        listOf("..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "..##."),
        listOf("..#..", "..#..", ".##..", ".##..", ".##..", "..#..", ".##..", ".#.#.", ".#..#"),
    )
    private fun walker(x: Int, y: Int, at: Double, step: Int, left: Boolean): Boolean {
        val px = (x - at).roundToInt() + 2
        val py = y - 2
        return px in 0..4 && py in 0..8 && WALK[Math.floorMod(step, 4)][py][if (left) 4 - px else px] == '#'
    }

    val calls = listOf(
        call("stroll", "Passing by", "Somebody walks past, stops, and turns back", 5.2) { x, y, t ->
            when {
                t < 1.1 -> walker(x, y, -3 + t / 1.1 * 9, (t * 9).toInt(), false)
                t < 1.7 -> walker(x, y, 6.0, 2, t > 1.4)
                t < 2.6 -> walker(x, y, 6 - (t - 1.7) / 0.9 * 9, (t * 9).toInt(), true)
                t < 3.1 -> false
                t < 4.7 -> walker(x, y, 15 - (t - 3.1) / 1.6 * 18, (t * 14).toInt(), true)
                else -> false
            }
        },
        call("overlap", "Overlap", "Two rings meet, and what they share goes dark", 3.6) { x, y, t ->
            val a = far(x, y, 3.0, 9.0) < t * 6 && far(x, y, 3.0, 9.0) > t * 6 - 4.2
            val b = t > 0.35 && far(x, y, 9.0, 3.0) < (t - 0.35) * 6 && far(x, y, 9.0, 3.0) > (t - 0.35) * 6 - 4.2
            t < 2.9 && (a != b)
        },
        call("satellite", "Satellites", "A steady dot, and something thrown from it", 4.0) { x, y, t ->
            val k = (t / 0.5).toInt()
            val s = t % 0.5
            val turn = intArrayOf(0, 2, 5, 7, 4, 1, 3, 6)[k] * PI / 4
            val r = 1.2 + ease(s / 0.2) * 4.0
            val core = if (s < 0.1) diamond(x, y) == 1 else x == 6 && y == 6
            core || s < 0.28 && far(x, y, 6 + r * sin(turn), 6 - r * cos(turn)) < 0.6 + r * 0.22
        },
        call("tiles", "Floor tiles", "A patterned floor that re-lays itself", 3.2) { x, y, t ->
            val u = abs(x - 6); val v = abs(y - 6)
            when ((t / 0.2).toInt()) {
                0 -> u < 2 && v < 2
                1 -> (u / 2 + v / 2) % 2 == 0 && u + v < 7
                2, 3, 4 -> (u + 1) / 3 % 2 != (v + 1) / 3 % 2 || u < 2 && v < 2
                5 -> (u + 1) / 2 % 2 == (v + 1) / 2 % 2
                6, 7, 8 -> (u + 1) / 3 % 2 == (v + 1) / 3 % 2 && u + v > 1
                9 -> (u + v) % 2 == 0
                10 -> (u + v) % 4 == 0
                11 -> u + v == 8
                else -> false
            }
        },
        call("swell", "Swell", "A wave made of dots, up and down", 4.0) { x, y, t ->
            val lean = sin(x * 0.45 + t * 3) * 1.4
            val crest = 6 + 8.5 * cos(t * PI / 2 * 1.0) * (if (t < 2) 1 else 1) + lean
            val k = 1 - abs(y - crest) / 4.2
            dots(x, y, k * k * if (k > 0) 1.0 else 0.0)
        },
        call("moonball", "Lamp and ball", "A ball, and a lamp that can't sit still", 3.6) { x, y, t ->
            val k = (t / 0.3).toInt()
            val s = t % 0.3
            val lamp = doubleArrayOf(0.12, 0.12, 0.37, 0.87, 0.62, 0.12, 0.5, 0.0, 0.5, 0.12)
            if (k >= lamp.size || s > 0.22) return@call false
            val a = lamp[k] * 2 * PI
            val dx = (x - 6) / 6.6; val dy = (y - 6) / 6.6
            val z = sqrt((1 - dx * dx - dy * dy).coerceAtLeast(0.0))
            dots(x, y, (dx * sin(a) * 0.85 - dy * cos(a) * 0.85 + z * 0.55 + if (s < 0.1) 0.35 else 0.0))
        },
        call("lattice", "Lattice", "Threads cross, fill, and come undone", 4.0) { x, y, t ->
            val long = ease(t / 1.2) * 13 - ease((t - 2.5) / 1.0) * 13
            val fill = t in 1.5..2.4
            val p = x + y; val q = x - y + 12
            val lines = (p == 8 && x < long || p == 16 && 12 - x < long || q == 8 && y < long || q == 16 && 12 - y < long)
            lines || fill && when (((t - 1.5) / 0.15).toInt()) { 0 -> diamond(x, y) < 2; 1 -> diamond(x, y) < 4 && (x + y) % 2 == 0; 2, 3 -> (x + y) % 2 == 0; 4 -> diamond(x, y) > 4 && (x + y) % 2 == 0; else -> false }
        },
        call("quilt", "Quilt", "Patches turned a quarter at a time", 3.4) { x, y, t ->
            val k = (t / 0.17).toInt()
            if (k >= 15 || k == 7) return@call false
            val u = abs(x - 6); val v = abs(y - 6)
            val (a, b) = if ((if (x < 6) 0 else 1) + (if (y < 6) 0 else 2) == k % 4) u to v else v to u
            when (k / 4) { 0 -> a % 3 != 1 || b % 4 == 0; 1 -> a % 4 < 2 != (b % 4 < 2); 2 -> (a * 2 + b) % 5 < 3; else -> (a + 2 * b) % 4 < 2 }
        },
        call("lens", "Lens", "A slit that opens into an eye", 3.2) { x, y, t ->
            val s = t % 1.6
            val open = ease(s / 0.35) * 5.2 - ease((s - 0.7) / 0.3) * 5.2
            if (s > 1.05) return@call false
            val v = abs(y - 6)
            val wide = open * sqrt((1 - v * v / 38.0).coerceAtLeast(0.0))
            abs(abs(x - 6) - wide) < 0.5 && v < 6 || s in 0.3..0.8 && far(x, y) < (if (s in 0.4..0.65) 1.8 else 1.1)
        },
        call("frame", "Round square", "Can't decide what shape to be", 3.6) { x, y, t ->
            val s = t % 1.8
            val mix = 0.5 - 0.5 * cos(s / 1.1 * 2 * PI)
            val r = mix * box(x, y) * 1.12 + (1 - mix) * far(x, y)
            if (s < 1.1) abs(r - 5.4) < 0.6 else (s * 5).toInt() % 2 == 0 && diamond(x, y) < (if (t < 1.8) 2 else 3)
        },
        call("juggler", "Juggler", "Three balls, two hands, one call", 2.4) { x, y, t ->
            val body = x == 6 && y in 7..9 || (x == 5 || x == 7) && y == 10 || (x == 4 || x == 8) && y == 11 || x == 6 && y == 5
            val arm = (t * 5).toInt() % 2
            val arms = y == 7 && (x == 5 || x == 7) || x == 4 && y == 7 - arm || x == 8 && y == 6 + arm
            val balls = (0..2).any { n ->
                val p = (t / 1.2 + n / 3.0) % 1.0
                val left = p < 0.5
                val q = p % 0.5 * 2
                val bx = if (left) 3 + 6 * q else 9 - 6 * q
                val by = 5.5 - 5.2 * sin(PI * q)
                x == bx.roundToInt() && y == by.roundToInt()
            }
            body || arms || balls
        },
        call("equinox", "Day and night", "Light chases dark round the disc", 3.2) { x, y, t ->
            val a = MatrixSpec.clockwiseAngle(x, y) / (2 * PI)
            val turn = (a - t / 1.6 + 10) % 1.0
            val inner = far(x, y) < 2.6
            if (inner) turn > 0.5 else dots(x, y, if (turn < 0.5) 1 - turn * 2.2 else 0.0)
        },
    )

    val notes = listOf(
        note("capsule", "Capsule", "A pill turns over", 1.0) { x, y, t ->
            val k = (t / 0.1).toInt()
            val p = x + y - 12; val q = x - y
            val (along, across) = if (k < 3) q to p else p to q
            when (k) { 0 -> x == 6 && y == 6; 1 -> abs(along) < 4 && abs(across) < 2; 2, 3 -> abs(along) < 9 && abs(across) < 4; 4 -> abs(along) < 9 && abs(across) in 2..3; 5 -> abs(across) < 1 && abs(along) < 9; 6 -> abs(across) < 1 && abs(along) > 5; else -> false }
        },
        note("flashbulb", "Flashbulb", "All at once, then dot by dot", 1.0) { x, y, t ->
            t < 0.1 || t < 0.7 && dots(x, y, (1.15 - (t - 0.1) * 1.9) * (1.2 - far(x, y) / 9))
        },
        note("bricks", "Patchwork", "Blocks shuffle into a new place", 1.0) { x, y, t ->
            val k = (t / 0.12).toInt()
            k < 5 && noise((x + if (k % 2 == 0) 0 else 2) / 4 + k / 2 * 7, (y + if (k % 2 == 0) 1 else 3) / 4 + k) > 0.45
        },
        note("target", "Target", "Rings settle outwards and break up", 1.1) { x, y, t ->
            when ((t / 0.1).toInt()) {
                0 -> far(x, y) < 2.6; 1 -> ring(x, y, 2.2) || x == 6 && y == 6; 2 -> ring(x, y, 3.2) || ring(x, y, 5.8); 3 -> ring(x, y, 4.2) || ring(x, y, 6.0); 4, 5 -> ring(x, y, 5.6)
                6 -> ring(x, y, 6.0) && (x + y) % 2 == 0; 7 -> ring(x, y, 6.0) && (x + y) % 4 == 0; else -> false
            }
        },
        note("bolt", "Short circuit", "A crooked line looks for its way", 0.9) { x, y, t ->
            val k = (t / 0.08).toInt()
            val bend = 6 + ((noise(y / 2, k) - 0.5) * (7 - k)).roundToInt()
            k < 6 && x == bend || k in 6..7 && (y + k) % 4 == 0 && x == 6
        },
        note("aim", "Crosshair", "Swings in and locks", 1.0) { x, y, t ->
            val off = (4 * (1 - ease(t / 0.28))).roundToInt()
            val blink = t < 0.45 || t in 0.53..0.65
            blink && (x == 6 + off && y <= 6 || x == 6 - off && y >= 6 || y == 6 - off && x <= 6 || y == 6 + off && x >= 6) && (t < 0.3 || diamond(x, y) != 1) || t in 0.65..0.75 && diamond(x, y) == 0
        },
        note("corners", "Corners", "Four arrows push outwards", 1.0) { x, y, t ->
            val u = abs(x - 6); val v = abs(y - 6)
            val k = (t / 0.09).toInt()
            k in 0..4 && (u == k + 1 && v <= k + 1 && v > k - 2 || v == k + 1 && u <= k + 1 && u > k - 2) || k in 5..6 && u == 4 && v == 4
        },
        note("grid", "Nine dots", "Dots appear, trade places and go", 1.0) { x, y, t ->
            val gap = intArrayOf(1, 2, 3, 4, 4, 3, 5).getOrNull((t / 0.1).toInt()) ?: return@note false
            val u = abs(x - 6); val v = abs(y - 6)
            (u == 0 || u == gap) && (v == 0 || v == gap) && (t < 0.4 || u != v || u == 0)
        },
        note("stripes", "Stripes", "One way, then the other", 1.0) { x, y, t ->
            val k = (t / 0.1).toInt()
            when (k) { 0, 1 -> (x + y + k) % 4 < 2; 2 -> (x + y) % 4 == 0; 3 -> false; 4, 5 -> Math.floorMod(x - y + k, 4) < 2; 6 -> Math.floorMod(x - y, 4) == 0; 7 -> Math.floorMod(x - y, 4) == 0 && x % 2 == 0; else -> false }
        },
        note("bloom", "Dot bloom", "Opens from the middle", 1.0) { x, y, t ->
            val r = t / 0.45 * 8
            t < 0.75 && (x + y) % 2 == 0 && diamond(x, y) < r && diamond(x, y) > (t - 0.25) / 0.5 * 11 || t < 0.1 && diamond(x, y) < 2
        },
        note("blink", "Blink", "It saw that", 1.1) { x, y, t ->
            val open = when ((t / 0.09).toInt()) { 0 -> 0.5; 1 -> 2.2; 2, 3, 4 -> 4.0; 5 -> 1.2; 6 -> 0.3; 7, 8 -> 4.0; 9 -> 1.0; else -> return@note false }
            val lid = open * (1 - (x - 6) * (x - 6) / 38.0)
            abs(abs(y - 6) - lid) < 0.5 || open > 2 && far(x, y) < 1.8
        },
        note("hopper", "Hop", "Something small crosses in three jumps", 1.1) { x, y, t ->
            val p = t / 0.9 * 3
            val bx = -1 + t / 0.9 * 14
            val by = 8.5 - abs(sin(p * PI)) * 5
            t < 0.95 && far(x, y, bx, by) < 1.3 || t < 0.95 && y == 10 && abs(x - bx) < 1.0 + abs(cos(p * PI)) * 1.2
        },
    )

    val scenes: List<Scene> get() = calls + MoreSignals.calls + notes + MoreSignals.notes
}
