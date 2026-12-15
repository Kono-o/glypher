package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.FrameData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max

/**
 * Pixel art and animation builders for the built-in presets. Everything here produces plain
 * frames, so presets stay ordinary, editable scenes.
 */
internal object Art {

    // ---- drawing helpers ----------------------------------------------------------------------

    fun art(vararg rows: String): Frame =
        Frame.fromRows(List(MatrixSpec.SIZE) { y -> (rows.getOrNull(y) ?: "").padEnd(MatrixSpec.SIZE, '.').take(MatrixSpec.SIZE) })

    fun cells(vararg xy: Pair<Int, Int>, v: Int = 255): Frame {
        val f = MutableFrame()
        xy.forEach { (x, y) -> f[x, y] = v }
        return f.toFrame()
    }

    fun Frame.shifted(dx: Int, dy: Int): Frame {
        val out = MutableFrame()
        for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) out[x + dx, y + dy] = this[x, y]
        return out.masked()
    }

    fun Frame.scaled(k: Double): Frame = Frame.of(IntArray(MatrixSpec.CELLS) { (this[it] * k).toInt().coerceIn(0, 255) })

    fun Frame.plus(other: Frame): Frame = Frame.of(IntArray(MatrixSpec.CELLS) { max(this[it], other[it]) })

    private fun MutableFrame.masked(): Frame {
        val f = toFrame()
        return Frame.of(IntArray(MatrixSpec.CELLS) { if (MatrixSpec.isLit(it)) f[it] else 0 })
    }

    fun circle(radius: Double, v: Int = 255, width: Double = 0.6): Frame {
        val out = IntArray(MatrixSpec.CELLS)
        for (i in MatrixSpec.ledIndices) {
            val d = abs(hypot(i % 13 - 6.0, i / 13 - 6.0) - radius)
            if (d < width) out[i] = (v * (1 - d / width)).toInt()
        }
        return Frame.of(out)
    }

    fun ring(fraction: Double = 1.0, v: Int = 255): Frame {
        val ring = MatrixSpec.ringIndices
        val lit = (ring.size * fraction).toInt()
        val out = IntArray(MatrixSpec.CELLS)
        for (k in 0 until lit.coerceAtMost(ring.size)) out[ring[k]] = v
        return Frame.of(out)
    }

    fun disc(v: Int): Frame = Frame.of(IntArray(MatrixSpec.CELLS) { if (MatrixSpec.isLit(it)) v else 0 })

    fun fd(frame: Frame, ms: Int) = FrameData(frame.toBase64(), ms)

    // ---- icons --------------------------------------------------------------------------------

    val BLUETOOTH = art(
        "", "", "......#", "......##", "....#.#.#", ".....###", "......#", ".....###", "....#.#.#", "......##", "......#",
    )
    val WIFI_ARCS: List<Frame> = listOf(
        cells(6 to 10, 6 to 9),
        cells(5 to 7, 6 to 7, 7 to 7, 4 to 8, 8 to 8),
        cells(4 to 5, 5 to 5, 6 to 5, 7 to 5, 8 to 5, 3 to 6, 9 to 6, 2 to 7, 10 to 7),
        cells(4 to 3, 5 to 3, 6 to 3, 7 to 3, 8 to 3, 2 to 4, 3 to 4, 9 to 4, 10 to 4, 1 to 5, 11 to 5),
    )
    val WIFI = WIFI_ARCS.reduce { a, b -> a.plus(b) }
    val CHECK_PATH = listOf(3 to 6, 4 to 7, 5 to 8, 6 to 7, 7 to 6, 8 to 5, 9 to 4, 10 to 3)
    val CROSS_PATH = listOf(3 to 3, 4 to 4, 5 to 5, 6 to 6, 7 to 7, 8 to 8, 9 to 9, 9 to 3, 8 to 4, 7 to 5, 5 to 7, 4 to 8, 3 to 9)
    val CHECK = thick(CHECK_PATH)
    val CROSS = cells(*CROSS_PATH.toTypedArray())
    val PLUG = art(
        "", "", "....#...#", "....#...#", "...#######", "...#######", "....#####", ".....###", "......#", "......#", "......#", "......#", "......#",
    )
    val HEADPHONES = art(
        "", "", "....#####", "...#.....#", "..#.......#", "..#.......#", ".###.....###", ".###.....###", ".###.....###", ".###.....###",
    )
    val LOCK = art(
        "", ".....###", "....#...#", "....#...#", "....#...#", "...#######", "...#######", "...###.###", "...###.###", "...#######", "...#######",
    )
    val LOCK_OPEN = art(
        ".....###", "....#...#", "....#...#", "....#", "....#", "...#######", "...#######", "...###.###", "...###.###", "...#######", "...#######",
    )
    val BATTERY_SHELL = art("", "", "", "", ".#########", ".#.......##", ".#.......##", ".#.......##", ".#########")
    fun battery(fill: Int): Frame { // fill 0..7 columns
        val f = BATTERY_SHELL.toMutable()
        for (x in 2 until 2 + fill.coerceIn(0, 7)) for (y in 5..7) f[x, y] = 255
        return f.toFrame()
    }
    val BELL = art(
        "", "......#", ".....###", "....#####", "....#####", "....#####", "...#######", "..#########", "", ".....###",
    )
    val BELL_SLASH = BELL.toMutable().apply {
        for (k in 0..10) { this[1 + k, 1 + k] = 255; this[2 + k, 1 + k] = 0 }
    }.toFrame()
    val MOON: Frame = Frame.of(
        IntArray(MatrixSpec.CELLS) { i ->
            val x = i % 13 - 6.0
            val y = i / 13 - 6.0
            if (hypot(x, y) <= 4.6 && hypot(x - 2.2, y + 1.6) > 3.9) 255 else 0
        },
    )
    val PLANE = art(
        "", "......#", "......#", ".....###", "...#######", ".###########", ".....###", "......#", "......#", ".....###", "....#####",
    )
    val MIC = art(
        "", ".....###", ".....###", ".....###", ".....###", ".....###", "...#.###.#", "...#.....#", "....#...#", ".....###", "......#", ".....###",
    )
    val ARROW = art(
        "", "......#", ".....###", ".....###", "....#####", "....#####", "...###.###", "...##...##", "..##.....##", "..#.......#",
    )
    val EXCLAIM = art("", "", ".....##", ".....##", ".....##", ".....##", ".....##", ".....##", "", ".....##", ".....##")
    val HANDSET = art("", "", "..###", ".####", ".##", ".##", ".##", ".##", ".##", ".####", "..###")
    val DOWNLOAD = art(
        "", "......#", "......#", "......#", "......#", "....#.#.#", ".....###", "......#", "", "..#.......#", "..#########",
    )
    val HOURGLASS_SHELL = cells(
        3 to 1, 4 to 1, 5 to 1, 6 to 1, 7 to 1, 8 to 1, 9 to 1,
        4 to 2, 8 to 2, 4 to 3, 8 to 3, 5 to 4, 7 to 4, 6 to 5, 6 to 6, 5 to 7, 7 to 7, 4 to 8, 8 to 8, 4 to 9, 8 to 9,
        3 to 10, 4 to 10, 5 to 10, 6 to 10, 7 to 10, 8 to 10, 9 to 10,
        v = 150,
    )
    val SUN_RAYS = cells(6 to 1, 2 to 3, 10 to 3, 1 to 7, 11 to 7, v = 255)

    private fun thick(path: List<Pair<Int, Int>>): Frame =
        cells(*(path + path.map { (x, y) -> x to y + 1 }).toTypedArray())

    // ---- one-shot builders --------------------------------------------------------------------

    /** Fade [frame] from 0 to full over [steps] frames. */
    fun fadeIn(frame: Frame, steps: Int = 5, ms: Int = 40) = (1..steps).map { fd(frame.scaled(it.toDouble() / steps), ms) }
    fun fadeOut(frame: Frame, steps: Int = 6, ms: Int = 45) = (steps - 1 downTo 0).map { fd(frame.scaled(it.toDouble() / steps), ms) }

    /** A ring bursts out from the centre, then the icon fades in, holds and fades away. */
    fun pop(icon: Frame, holdMs: Int = 800): List<FrameData> {
        val burst = (0..5).map { k -> fd(circle(1.0 + k * 1.2, (255 * (1 - k / 7.0)).toInt()), 40) }
        return burst + fadeIn(icon) + fd(icon, holdMs) + fadeOut(icon)
    }

    /** Cells light one by one along [path], then a ring flash, hold and fade. */
    fun drawOn(path: List<Pair<Int, Int>>, base: Frame = Frame.BLANK, thickness: Boolean = true, holdMs: Int = 700): List<FrameData> {
        val acc = base.toMutable()
        val steps = path.map { (x, y) ->
            acc[x, y] = 255
            if (thickness) acc[x, y + 1] = 255
            fd(acc.toFrame(), 35)
        }
        val done = acc.toFrame()
        val flash = listOf(fd(done.plus(ring(1.0, 255)), 70), fd(done.plus(ring(1.0, 120)), 70), fd(done.plus(ring(1.0, 40)), 70))
        return steps + flash + fd(done, holdMs) + fadeOut(done)
    }

    /** Head-shake "no": the icon jolts left and right, then fades. */
    fun shake(icon: Frame, holdMs: Int = 400, fadeIn: Boolean = true): List<FrameData> {
        val jolts = listOf(-2, 2, -2, 2, -1, 1, 0).map { fd(icon.shifted(it, 0), 55) }
        return (if (fadeIn) fadeIn(icon, 3) else emptyList()) + jolts + fd(icon, holdMs) + fadeOut(icon)
    }

    fun blink(icon: Frame, times: Int = 3, onMs: Int = 260, offMs: Int = 180): List<FrameData> =
        (0 until times).flatMap { listOf(fd(icon, onMs), fd(Frame.BLANK, offMs)) }

    /** Slides [icon] in from [dy] rows away, then flashes the ring. */
    fun slideIn(icon: Frame, dy: Int, holdMs: Int = 700): List<FrameData> {
        val steps = kotlin.math.abs(dy)
        val dir = if (dy > 0) 1 else -1
        val move = (steps downTo 0).map { k -> fd(icon.shifted(0, k * dir), 45) }
        val flash = listOf(fd(icon.plus(ring(1.0, 255)), 70), fd(icon.plus(ring(1.0, 110)), 70))
        return move + flash + fd(icon, holdMs) + fadeOut(icon)
    }

    fun slideOut(icon: Frame, dy: Int): List<FrameData> =
        listOf(fd(icon, 500)) + (1..8).map { k -> fd(icon.shifted(0, k * dy / 8).scaled(1 - k / 9.0), 45) } + fd(Frame.BLANK, 120)

    /** The ring fills clockwise, the disc flashes, then everything fades. */
    fun ringComplete(): List<FrameData> {
        val sweep = (1..14).map { k -> fd(ring(k / 14.0), 32) }
        val flash = listOf(fd(disc(120).plus(ring()), 60), fd(disc(50).plus(ring()), 60))
        return sweep + flash + fd(ring(), 400) + fadeOut(ring())
    }

    /** Rings collapse inwards to a point and vanish. */
    fun collapse(): List<FrameData> =
        (0..6).map { k -> fd(circle(6.2 - k, 255 - k * 25), 55) } + fd(cells(6 to 6), 150) + fd(Frame.BLANK, 100)

    /** Rings expand from a point to the edge, then a soft flash. */
    fun expand(): List<FrameData> =
        listOf(fd(cells(6 to 6), 120)) + (0..6).map { k -> fd(circle(k + 0.2), 50) } + fd(disc(70), 80) + fadeOut(disc(30), 4)

    private fun dot(cx: Int, cy: Int, v: Int = 255) = cells(cx to cy, cx + 1 to cy, cx to cy + 1, cx + 1 to cy + 1, v = v)

    /** Two dots meet in the middle and merge with a pop. */
    fun link(): List<FrameData> {
        val approach = (0..4).map { k -> fd(dot(1 + k, 6).plus(dot(10 - k, 6)), 60) }
        val merged = dot(5, 6).plus(dot(6, 6))
        return approach + fd(merged.plus(circle(2.5)), 70) + fd(merged.plus(circle(4.0, 150)), 70) + fd(merged, 600) + fadeOut(merged)
    }

    /** One dot splits in two that drift apart and fade. */
    fun unlink(): List<FrameData> {
        val start = dot(5, 6).plus(dot(6, 6))
        return listOf(fd(start, 400)) + (0..4).map { k -> fd(dot(5 - k, 6, 255 - k * 40).plus(dot(6 + k, 6, 255 - k * 40)), 70) } + fd(Frame.BLANK, 120)
    }

    /** Random LEDs go dark until nothing is left. */
    fun fizzle(seed: Int = 1): List<FrameData> {
        val order = MatrixSpec.ledIndices.toList().shuffled(java.util.Random(seed.toLong()))
        val lit = order.toMutableSet()
        return (0 until 10).map { k ->
            order.drop(k * order.size / 10).take(order.size / 10).forEach { lit -= it }
            fd(Frame.of(IntArray(MatrixSpec.CELLS) { if (it in lit) 200 - k * 15 else 0 }), 50)
        } + fd(Frame.BLANK, 80)
    }

    // ---- loop builders ------------------------------------------------------------------------

    /** Smooth fade in and out of [frame] (min..1 of full brightness). */
    fun breathing(frame: Frame, periodMs: Int, min: Double, steps: Int = 16): List<FrameData> =
        (0 until steps).map { i ->
            val phase = 0.5 - 0.5 * cos(2 * PI * i / steps)
            fd(frame.scaled(min + (1 - min) * phase), periodMs / steps)
        }

    /** Quick left-right shake, then a rest: a ringing phone or bell. */
    fun rattle(frame: Frame, restMs: Int = 500): List<FrameData> =
        listOf(-1, 1, -1, 1, -1, 1, 0).map { fd(frame.shifted(it, 0), 60) } + fd(frame, restMs)

    fun bob(frame: Frame, ms: Int = 220): List<FrameData> = listOf(0, -1, -1, 0, 1, 1).map { fd(frame.shifted(0, it), ms) }

    /** Three dots with a brightness wave running through them. */
    fun searchingDots(): List<FrameData> = (0 until 6).map { k ->
        val f = MutableFrame()
        listOf(2, 5, 8).forEachIndexed { i, x ->
            val v = when ((k - i + 6) % 6) { 0 -> 255; 1 -> 150; else -> 50 }
            for (dx in 0..1) for (dy in 0..1) f[x + dx, 5 + dy] = v
        }
        fd(f.toFrame(), 140)
    }

    /** Wi-Fi arcs filling one by one, then all, then reset. */
    fun wifiFill(): List<FrameData> {
        val dim = WIFI.scaled(0.15)
        var acc = dim
        return WIFI_ARCS.map { arc -> acc = acc.plus(arc); fd(acc, 260) } + fd(WIFI, 400) + fd(dim, 220)
    }

    fun wifiDrain(): List<FrameData> =
        listOf(fd(WIFI, 400)) + (WIFI_ARCS.size - 1 downTo 0).map { k ->
            fd(WIFI_ARCS.take(k).fold(WIFI.scaled(0.12)) { a, b -> a.plus(b) }, 180)
        } + fadeOut(WIFI.scaled(0.12), 3)

    /** Sand running from the top bulb to the bottom one. */
    fun hourglass(): List<FrameData> {
        val top = listOf(5 to 2, 6 to 2, 7 to 2, 5 to 3, 6 to 3, 7 to 3, 6 to 4)
        val bottom = listOf(6 to 9, 5 to 9, 7 to 9, 6 to 8, 5 to 8, 7 to 8, 6 to 7)
        return (0..top.size).map { k ->
            val f = HOURGLASS_SHELL.toMutable()
            top.drop(k).forEach { (x, y) -> f[x, y] = 255 }
            bottom.take(k).forEach { (x, y) -> f[x, y] = 255 }
            if (k in 1 until top.size) f[6, 6] = 255
            fd(f.toFrame(), if (k == top.size) 500 else 300)
        }
    }

    /** A sun rising over the horizon with flickering rays. */
    fun sunrise(): List<FrameData> = (0..8).map { k ->
        val f = MutableFrame()
        val cy = 12.0 - k * 0.8
        for (i in MatrixSpec.ledIndices) {
            val x = i % 13
            val y = i / 13
            if (y <= 10 && hypot(x - 6.0, y - cy) <= 3.2) f[x, y] = 255
        }
        for (x in 0..12) f[x, 10] = 120
        val frame = if (k >= 6 && k % 2 == 0) f.toFrame().plus(SUN_RAYS) else f.toFrame()
        fd(frame, if (k == 8) 600 else 160)
    }

    /** Chevrons scrolling upwards, like a route ahead. */
    fun chevrons(): List<FrameData> = (0 until 4).map { k ->
        val f = MutableFrame()
        for (row in listOf(1, 5, 9)) {
            val y = row + 3 - k
            for (d in 0..3) {
                f.plotMax(6 - d, y + d, 255 - d * 30)
                f.plotMax(6 + d, y + d, 255 - d * 30)
            }
        }
        fd(f.toFrame(), 150)
    }
}
