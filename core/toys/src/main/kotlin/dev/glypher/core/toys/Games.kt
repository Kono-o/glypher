package dev.glypher.core.toys

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random


/** A paddle or ship position steered by tilt and nudged by keys and swipes. */
private class Steer(private val from: Double, private val to: Double, var x: Double = (from + to) / 2) {
    fun step(i: ToyInput) {
        // Leaning the phone is a position, not a push: where you lean is where it goes.
        val target = (from + to) / 2 + i.tiltX * 2.1 * (to - from)
        if (abs(i.tiltX) > 0.04 && abs(target - x) > 0.2) x += (target - x) * (9 * i.dt).coerceAtMost(1.0)
        (i.swipes + i.keys).forEach { if (it == Way.LEFT) x -= 2 else if (it == Way.RIGHT) x += 2 }
        i.taps.forEach { (tx, _) -> x += if (tx < 6) -1.5 else if (tx > 6) 1.5 else 0.0 }
        x = x.coerceIn(from, to)
    }
}

internal class Blocks(r: Random, o: Options) : Game(r, o) {
    private val w = 9; private val h = 11 // columns 2..10, rows 1..11: the largest block of LEDs with no gaps
    private var field = Array(h) { BooleanArray(w) }
    private var shape = SHAPES.random(random); private var px = 3; private var py = 0
    private var clock = 0.0; private var slide = 0.0; private var flash = 0.0
    private var full: List<Int> = emptyList()
    override fun reset() { field = Array(h) { BooleanArray(w) }; spawn(); full = emptyList() }
    private fun spawn() { shape = SHAPES.random(random); px = 3; py = 0; if (hits(shape, px, py)) end() }
    private fun hits(s: List<Pair<Int, Int>>, x: Int, y: Int) = s.any { (a, b) -> x + a !in 0 until w || y + b >= h || y + b >= 0 && field[y + b][x + a] }
    private fun shift(d: Int) { if (!hits(shape, px + d, py)) { px += d; buzz(Buzz.TICK) } }
    private fun turn() {
        val m = shape.maxOf { it.second }
        val t = shape.map { (x, y) -> m - y to x }
        listOf(0, -1, 1, -2).firstOrNull { !hits(t, px + it, py) }?.let { px += it; shape = t; buzz(Buzz.CLICK) }
    }
    override fun play(i: ToyInput) {
        if (full.isNotEmpty()) {
            flash -= i.dt
            if (flash <= 0) { val rows = field.filterIndexed { y, _ -> y !in full }; field = (List(h - rows.size) { BooleanArray(w) } + rows).toTypedArray(); full = emptyList(); spawn() }
            return
        }
        if (i.taps.isNotEmpty() || Way.UP in i.swipes) turn()
        (i.swipes + i.keys).forEach { if (it == Way.LEFT) shift(-1) else if (it == Way.RIGHT) shift(1) }
        slide -= i.dt
        if (abs(i.tiltX) > 0.2 && slide <= 0) { shift(if (i.tiltX > 0) 1 else -1); slide = (0.42 - abs(i.tiltX) * 0.5).coerceAtLeast(0.1) }
        val drop = Way.DOWN in i.swipes || i.shake > 1.6
        clock += i.dt
        val pace = (0.62 - score / 10 * 0.04).coerceAtLeast(0.14)
        if (!drop && clock < pace) return
        clock = 0.0
        if (drop) while (!hits(shape, px, py + 1)) py++ else if (!hits(shape, px, py + 1)) { py++; return }
        shape.forEach { (a, b) -> if (py + b >= 0) field[py + b][px + a] = true }
        buzz(Buzz.THUD)
        full = field.indices.filter { y -> field[y].all { it } }
        if (full.isEmpty()) spawn() else { flash = 0.28; score += listOf(1, 3, 5, 8)[full.size - 1]; buzz(Buzz.WIN) }
    }
    override fun paint(out: MutableFrame) {
        for (y in 0 until h) for (x in 0 until w) if (field[y][x]) out[x + 2, y + 1] = if (y in full) (if ((flash * 20).toInt() % 2 == 0) 255 else 60) else 120
        for (y in 1..11) { if (lit(1, y)) out[1, y] = 22; if (lit(11, y)) out[11, y] = 22 }
        if (full.isEmpty()) shape.forEach { (a, b) -> out[px + a + 2, py + b + 1] = 255 }
    }
    private companion object {
        val SHAPES = listOf(
            listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0), listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1), listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1), listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1),
            listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1), listOf(1 to 0, 2 to 0, 0 to 1, 1 to 1), listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1), listOf(0 to 0, 1 to 0, 2 to 0),
        )
    }
}

internal class Stack(r: Random, o: Options) : Game(r, o) {
    private val rows = ArrayList<IntRange>()
    private var wide = 5; private var x = 0.0; private var way = 1; private var drop = 0.0
    init { reset() }
    override fun reset() { rows.clear(); rows += 4..8; wide = 5; x = 0.0; way = 1 }
    override fun play(i: ToyInput) {
        drop = (drop - i.dt * 5).coerceAtLeast(0.0)
        x += way * (6 + score * 0.32) * i.dt
        if (x < 0) { x = 0.0; way = 1 } else if (x > N - wide) { x = (N - wide).toDouble(); way = -1 }
        if (!i.flick || drop > 0.4) return
        val at = x.roundToInt()
        val top = rows.last()
        val from = maxOf(at, top.first); val to = minOf(at + wide - 1, top.last)
        if (from > to) return end()
        if (to - from + 1 == wide) buzz(Buzz.WIN) else buzz(Buzz.THUD)
        rows += from..to; wide = to - from + 1; score++; drop = 1.0
        x = if (random.nextBoolean()) 0.0 else (N - wide).toDouble()
    }
    override fun paint(out: MutableFrame) {
        val base = 11
        rows.takeLast(8).asReversed().forEachIndexed { k, row -> val y = base - minOf(rows.size, 8) + 1 + k; for (c in row) out[c, y] = if (k == 0) 220 else 120 - k * 8 }
        val y = base - minOf(rows.size, 8) - 1 + if (drop > 0.5) 1 else 0
        val at = x.roundToInt(); for (c in at until at + wide) out[c, y] = 255
    }
}

internal class Snake(r: Random, o: Options) : Game(r, o) {
    private var body = ArrayDeque<Pair<Int, Int>>(); private var way = Way.RIGHT; private var next = Way.RIGHT
    private var food = 9 to 6; private var clock = 0.0; private var t = 0.0
    init { reset() }
    override fun reset() { body = ArrayDeque(listOf(5 to 6, 4 to 6, 3 to 6)); way = Way.RIGHT; next = way; place() }
    private fun place() { food = MatrixSpec.ledIndices.map { it % N to it / N }.filter { it !in body }.randomOrNull(random) ?: (6 to 6) }
    override fun play(i: ToyInput) {
        t += i.dt
        val lean = if (maxOf(abs(i.tiltX), abs(i.leanY)) < 0.25) null else if (abs(i.tiltX) > abs(i.leanY)) (if (i.tiltX > 0) Way.RIGHT else Way.LEFT) else if (i.leanY > 0) Way.DOWN else Way.UP
        // Keys and taps turn relative to where the snake is heading.
        val turns = i.keys.map { it == Way.RIGHT } + i.taps.map { it.first >= 6 }
        val order = listOf(Way.UP, Way.RIGHT, Way.DOWN, Way.LEFT)
        (i.swipes.lastOrNull() ?: turns.lastOrNull()?.let { right -> order[Math.floorMod(order.indexOf(way) + if (right) 1 else -1, 4)] } ?: lean)?.let { if ((order.indexOf(it) + 2) % 4 != order.indexOf(way)) next = it }
        clock += i.dt
        if (clock < (0.3 - score * 0.007).coerceAtLeast(0.11)) return
        clock = 0.0; way = next
        val (x, y) = body.first()
        val head = when (way) { Way.LEFT -> x - 1 to y; Way.RIGHT -> x + 1 to y; Way.UP -> x to y - 1; Way.DOWN -> x to y + 1 }
        if (!lit(head.first, head.second) || head in body.take(body.size - 1)) return end()
        body.addFirst(head)
        if (head == food) { score++; buzz(Buzz.THUD); place() } else body.removeLast()
    }
    override fun paint(out: MutableFrame) {
        body.forEachIndexed { k, (x, y) -> out[x, y] = if (k == 0) 255 else (190 - k * 7).coerceAtLeast(70) }
        if ((t * 5).toInt() % 2 == 0) out[food.first, food.second] = 255
    }
}

internal class Pong(r: Random, o: Options) : Game(r, o) {
    private val me = Steer(3.0, 9.0); private var foe = 6.0
    private var x = 6.0; private var y = 6.0; private var vx = 4.0; private var vy = 6.0
    override fun reset() { x = 6.0; y = 5.0; vx = if (random.nextBoolean()) 4.0 else -4.0; vy = 6.0; foe = 6.0 }
    override fun play(i: ToyInput) {
        me.step(i)
        foe += (x - foe).coerceIn(-1.0, 1.0) * (3.2 + score * 0.12) * i.dt; foe = foe.coerceIn(3.0, 9.0)
        x += vx * i.dt; y += vy * i.dt
        val half = 5.6 - abs(y - 6) * 0.15
        if (abs(x - 6) > half) { x = 6 + half * if (x > 6) 1 else -1; vx = -vx; buzz(Buzz.TICK) }
        if (vy > 0 && y > 10.2) { if (abs(x - me.x) < 2.1) { vy = -(vy * 1.05).coerceAtMost(16.0); vx = (x - me.x) * 4.2; y = 10.2; score++; buzz(Buzz.THUD) } else if (y > 12.2) end() }
        if (vy < 0 && y < 1.8) { if (abs(x - foe) < 2.2) { vy = -vy; vx = (x - foe) * 3.5 + random.nextDouble() - 0.5; y = 1.8; buzz(Buzz.TICK) } else if (y < -0.5) { score += 5; buzz(Buzz.WIN); x = 6.0; y = 3.0; vy = 6.0; vx = random.nextDouble() * 6 - 3 } }
    }
    override fun paint(out: MutableFrame) {
        for (d in -1..1) { out.dot(me.x + d, 11.0); out.dot(foe + d, 1.0, 150.0) }
        for (c in 1..11 step 2) out[c, 6] = 18
        out.disc(x, y, 0.5)
    }
}

internal class Bricks(r: Random, o: Options) : Game(r, o) {
    private val bat = Steer(3.0, 9.0); private val walls = HashMap<Pair<Int, Int>, Int>(); private var level = 0
    private var x = 6.0; private var y = 9.0; private var vx = 3.0; private var vy = -7.0
    init { build() }
    private fun build() { walls.clear(); for (row in 1..4) for (c in 0..5) { val bx = 1 + c * 2 - row % 2 * 0; if (lit(bx, row) && lit(bx + 1, row)) walls[bx to row] = if (row == 1 && level > 0) 2 else 1 }; x = bat.x; y = 9.0; vy = -(6.5 + level); vx = 3.0 }
    override fun reset() { level = 0; build() }
    override fun play(i: ToyInput) {
        bat.step(i)
        repeat(3) {
            x += vx * i.dt / 3; y += vy * i.dt / 3
            val half = 5.8
            if (abs(x - 6) > half) { x = 6 + half * if (x > 6) 1 else -1; vx = -vx }
            if (y < 0.3) { y = 0.3; vy = -vy }
            val row = y.roundToInt()
            walls.keys.firstOrNull { (bx, by) -> by == row && x > bx - 0.6 && x < bx + 1.6 }?.let { b -> walls[b] = walls.getValue(b) - 1; if (walls[b] == 0) walls.remove(b); vy = -vy; y += vy * 0.02; score++; buzz(Buzz.CLICK) }
            if (vy > 0 && y > 10.3 && y < 11.4 && abs(x - bat.x) < 2.1) { vy = -vy; vx = (x - bat.x) * 4; y = 10.3; buzz(Buzz.TICK) }
        }
        if (y > 13) return end()
        if (walls.isEmpty()) { level++; score += 10; build(); buzz(Buzz.WIN) }
    }
    override fun paint(out: MutableFrame) {
        walls.forEach { (b, n) -> for (d in 0..1) out[b.first + d, b.second] = (if (n > 1) 210 else 110) + if (b.first / 2 % 2 == b.second % 2) 25 else 0 }
        for (d in -1..1) out.dot(bat.x + d, 11.0)
        out.disc(x, y, 0.45)
    }
}

internal class Flap(r: Random, o: Options) : Game(r, o) {
    private var y = 5.0; private var v = 0.0; private val pipes = ArrayList<DoubleArray>(); private var started = false; private var t = 0.0
    init { reset() }
    override fun reset() { y = 5.0; v = 0.0; pipes.clear(); pipes += doubleArrayOf(14.0, 5.0, 0.0); pipes += doubleArrayOf(21.5, 7.0, 0.0); started = false }
    override fun play(i: ToyInput) {
        t += i.dt
        if (i.flick) { v = -9.4; started = true; buzz(Buzz.TICK) }
        if (!started) return
        v += 27 * i.dt; y += v * i.dt
        val gap = 2.5 - (score * 0.02).coerceAtMost(0.5)
        for (p in pipes) {
            p[0] -= (4.4 + score * 0.06) * i.dt
            if (p[0] < -2) { p[0] += 15.0; p[1] = 3.5 + random.nextDouble() * 5; p[2] = 0.0 }
            if (p[2] == 0.0 && p[0] < 2.5) { p[2] = 1.0; score++; buzz(Buzz.CLICK) }
            if (abs(p[0] - 3.5) < 1.2 && abs(y - p[1]) > gap) return end()
        }
        if (y > 12.5 || y < -2) end()
    }
    override fun paint(out: MutableFrame) {
        val gap = 2.5
        for (p in pipes) for (dx in 0..1) { val x = (p[0] + dx - 0.5).roundToInt(); for (r in 0 until N) if (lit(x, r) && abs(r - p[1]) > gap) out[x, r] = 105 }
        out.disc(3.5, y, 0.75); if (!started && (t * 3).toInt() % 2 == 0) out.dot(3.5, y + 2, 120.0)
    }
}

internal class Dodge(r: Random, o: Options) : Game(r, o) {
    private val ship = Steer(1.5, 10.5); private val rocks = ArrayList<DoubleArray>(); private var wait = 0.8; private var t = 0.0
    override fun reset() { rocks.clear(); t = 0.0; wait = 0.8 }
    override fun play(i: ToyInput) {
        ship.step(i); t += i.dt; wait -= i.dt; score = (t * 2).toInt()
        if (wait <= 0) { rocks += doubleArrayOf(0.5 + random.nextDouble() * 11, -1.0, 4.5 + t * 0.11 + random.nextDouble() * 3, if (random.nextInt(4) == 0) 1.3 else 0.6); wait = (0.75 - t * 0.011).coerceAtLeast(0.2) }
        rocks.forEach { it[1] += it[2] * i.dt }
        if (rocks.any { hypot(it[0] - ship.x, it[1] - 10.6) < it[3] + 0.65 }) return end()
        if (rocks.any { it[1] in 10.0..11.0 && hypot(it[0] - ship.x, it[1] - 10.6) < it[3] + 1.7 } && (t * 30).toInt() % 6 == 0) buzz(Buzz.TICK)
        rocks.removeAll { it[1] > 14 }
    }
    override fun paint(out: MutableFrame) {
        rocks.forEach { out.disc(it[0], it[1], it[3] - 0.1, 140) }
        out.dot(ship.x, 10.0); for (d in -1..1) out.dot(ship.x + d, 11.0, 210.0)
        if ((t * 16).toInt() % 2 == 0) out.dot(ship.x, 12.0, 120.0)
    }
}

internal class Catch(r: Random, o: Options) : Game(r, o) {
    private val basket = Steer(1.5, 10.5); private val fruit = ArrayList<DoubleArray>(); private var wait = 0.4; private var lives = 3; private var t = 0.0
    override val readout get() = if (finished != null) super.readout else "$score · " + "●".repeat(lives)
    override fun reset() { fruit.clear(); lives = 3; t = 0.0; wait = 0.4 }
    override fun play(i: ToyInput) {
        basket.step(i); t += i.dt; wait -= i.dt
        // Every sixth thing is a bomb: let it go by.
        if (wait <= 0) { fruit += doubleArrayOf(1.5 + random.nextDouble() * 9, 0.0, 3.6 + t * 0.05, if (random.nextInt(6) == 0) 1.0 else 0.0); wait = (1.1 - t * 0.008).coerceAtLeast(0.4) }
        fruit.forEach { it[1] += it[2] * i.dt }
        val here = fruit.filter { it[1] > 9.8 && it[1] < 11.2 && abs(it[0] - basket.x) < 2.0 }
        here.forEach { if (it[3] > 0) { lives--; buzz(Buzz.LOSE) } else { score++; buzz(Buzz.CLICK) } }; fruit.removeAll(here.toSet())
        val lost = fruit.filter { it[1] > 12.6 }; lives -= lost.count { it[3] == 0.0 }; if (lost.any { it[3] == 0.0 }) buzz(Buzz.THUD); fruit.removeAll(lost.toSet())
        if (lives <= 0) { lives = 0; end() }
    }
    override fun paint(out: MutableFrame) {
        fruit.forEach { f -> if (f[3] > 0) { if ((t * 10).toInt() % 2 == 0) out.disc(f[0], f[1], 1.0, 255) else out.disc(f[0], f[1], 1.0, 60) } else out.disc(f[0], f[1], 0.5, 255) }
        for (d in -2..2) out.dot(basket.x + d, 11.0, 200.0); out.dot(basket.x - 2, 10.0, 200.0); out.dot(basket.x + 2, 10.0, 200.0)
    }
}

/** Roll the marble to the blinking exit. A new maze every time. */
internal class Maze(r: Random, o: Options) : Game(r, o) {
    private var open = HashSet<Pair<Int, Int>>(); private var x = 5.0; private var y = 1.0; private var vx = 0.0; private var vy = 0.0
    private var goal = 7 to 11; private var left = 45.0; private var t = 0.0
    override val readout get() = if (finished != null) super.readout else "$score · %.0f s".format(left)
    init { build() }
    private fun build() {
        val rooms = (0..5).flatMap { a -> (0..5).map { b -> a * 2 + 1 to b * 2 + 1 } }.filter { lit(it.first, it.second) }
        open = HashSet(); val start = rooms.random(random); val todo = ArrayDeque(listOf(start)); open += start
        val far = HashMap<Pair<Int, Int>, Int>(); far[start] = 0
        while (todo.isNotEmpty()) {
            val (a, b) = todo.last()
            val go = listOf(2 to 0, -2 to 0, 0 to 2, 0 to -2).map { a + it.first to b + it.second }.filter { it in rooms && it !in open }.randomOrNull(random)
            if (go == null) { todo.removeLast(); continue }
            open += go; open += (a + go.first) / 2 to (b + go.second) / 2; far[go] = far.getValue(a to b) + 1; todo += go
        }
        x = start.first.toDouble(); y = start.second.toDouble(); vx = 0.0; vy = 0.0; goal = far.maxBy { it.value }.key
    }
    override fun reset() { left = 45.0; build() }
    private fun free(a: Double, b: Double) = (a.roundToInt() to b.roundToInt()) in open
    override fun play(i: ToyInput) {
        t += i.dt; left -= i.dt
        if (left <= 0) return end()
        vx += i.tiltX * 30 * i.dt; vy += i.leanY * 30 * i.dt
        (i.swipes + i.keys).forEach { when (it) { Way.LEFT -> vx = -7.0; Way.RIGHT -> vx = 7.0; Way.UP -> vy = -7.0; Way.DOWN -> vy = 7.0 } }
        val drag = 1 - 1.6 * i.dt; vx *= drag; vy *= drag
        repeat(4) {
            val nx = x + vx * i.dt / 4; if (free(nx, y)) x = nx else { if (abs(vx) > 3) buzz(Buzz.TICK); vx = -vx * 0.2 }
            val ny = y + vy * i.dt / 4; if (free(x, ny)) y = ny else { if (abs(vy) > 3) buzz(Buzz.TICK); vy = -vy * 0.2 }
        }
        // Ease towards the middle of the corridor, so corners are forgiving.
        if (abs(vx) > abs(vy)) y += (y.roundToInt() - y) * 8 * i.dt else x += (x.roundToInt() - x) * 8 * i.dt
        if (hypot(x - goal.first, y - goal.second) < 0.7) { score++; left = (left + 12).coerceAtMost(60.0); buzz(Buzz.WIN); build() }
    }
    override fun paint(out: MutableFrame) {
        for (c in MatrixSpec.ledIndices) if ((c % N to c / N) !in open) out[c % N, c / N] = 62
        if ((t * 4).toInt() % 2 == 0) out[goal.first, goal.second] = 190
        out.dot(x, y, 330.0)
    }
}

internal class Reflex(r: Random, o: Options) : Toy(r, o) {
    private var state = 0; private var left = 0.0; private var ms = 0.0; private var rounds = ArrayList<Int>()
    override val readout get() = when (state) { 0 -> "Tap to start. Then tap when it lights up"; 1 -> "Wait for it…"; 2 -> "Now!"; 3 -> "Too soon"; else -> "${ms.toInt()} ms · average ${rounds.average().toInt()}" }
    override val finished get() = if (state == 4) ms.toInt() else null
    override fun step(i: ToyInput) {
        when (state) {
            1 -> { left -= i.dt; if (i.flick) { state = 3; buzz(Buzz.LOSE) } else if (left <= 0) { state = 2; ms = 0.0; buzz(Buzz.THUD) } }
            2 -> { ms += i.dt * 1000; if (i.flick) { rounds += ms.toInt(); state = 4; buzz(Buzz.WIN) } else if (ms > 3000) state = 0 }
            else -> if (i.act) { state = 1; left = 1.2 + random.nextDouble() * 3.5 }
        }
    }
    override fun draw(out: MutableFrame) = when (state) {
        0 -> out.art("....###", "...#...#", "...#...#", "....###", "......#", ".....#", "......", ".....#", dx = 1, dy = 2, v = 200)
        1 -> { out.ring(40); out[6, 6] = 70 }
        2 -> for (c in MatrixSpec.ledIndices) out[c % N, c / N] = 255
        3 -> for (k in -4..4) { out[6 + k, 6 + k] = 255; out[6 + k, 6 - k] = 255 }
        else -> out.text("${ms.toInt().coerceAtMost(999)}", 4)
    }
}

/** Four quarters light up in a growing order; give it back by tapping or tilting. */
internal class Echo(r: Random, o: Options) : Game(r, o) {
    private val order = ArrayList<Way>(); private var showing = 0.0; private var at = 0; private var lit: Way? = null; private var litFor = 0.0; private var centred = true
    override val readout get() = if (finished != null) super.readout else if (showing >= 0) "Watch" else "Your turn: $at of ${order.size}"
    init { grow() }
    private fun grow() { order += Way.entries.random(random); showing = -0.0; at = 0; showing = 0.0 }
    override fun reset() { order.clear(); grow() }
    private val beat get() = (0.62 - order.size * 0.02).coerceAtLeast(0.28)
    override fun play(i: ToyInput) {
        litFor -= i.dt
        if (showing >= 0) {
            val before = ((showing - 0.6) / beat).toInt(); showing += i.dt
            if (showing < 0.6) { lit = null; return }
            val k = ((showing - 0.6) / beat).toInt()
            if (k >= order.size) { showing = -1.0; lit = null; return }
            lit = if (((showing - 0.6) / beat) % 1 < 0.72) order[k] else null
            if (k != before || showing - i.dt < 0.6) buzz(Buzz.CLICK)
            return
        }
        if (litFor <= 0) lit = null
        val lean = when { abs(i.tiltX) > 0.45 -> if (i.tiltX > 0) Way.RIGHT else Way.LEFT; i.leanY > 0.36 -> Way.DOWN; i.leanY < -0.36 -> Way.UP; else -> null }
        val tapped = i.taps.firstOrNull()?.let { (x, y) -> if (abs(x - 6) > abs(y - 6)) (if (x > 6) Way.RIGHT else Way.LEFT) else if (y > 6) Way.DOWN else Way.UP }
        val pick = tapped ?: i.swipes.firstOrNull() ?: lean.takeIf { centred }
        centred = lean == null
        if (pick == null) return
        lit = pick; litFor = 0.25
        if (pick != order[at]) return end()
        buzz(Buzz.CLICK); at++
        if (at == order.size) { score = order.size; grow(); buzz(Buzz.WIN) }
    }
    override fun paint(out: MutableFrame) {
        for (c in MatrixSpec.ledIndices) {
            val dx = c % N - 6; val dy = c / N - 6
            if (abs(dx) == abs(dy) || hypot(dx.toDouble(), dy.toDouble()) < 2) continue
            val w = if (abs(dx) > abs(dy)) (if (dx > 0) Way.RIGHT else Way.LEFT) else if (dy > 0) Way.DOWN else Way.UP
            out[c % N, c / N] = if (w == lit) 255 else 34
        }
        if (showing < 0) out[6, 6] = 200
    }
}

internal class Racer(r: Random, o: Options) : Game(r, o) {
    private val car = Steer(1.0, 11.0); private var t = 0.0; private val road = ArrayDeque<Double>(); private var drift = 0.0; private var clock = 0.0
    init { reset() }
    override fun reset() { t = 0.0; drift = 0.0; road.clear(); repeat(N + 1) { road += 6.0 } }
    private val half get() = (3.6 - t * 0.016).coerceAtLeast(2.0)
    override fun play(i: ToyInput) {
        car.step(i); t += i.dt; clock += i.dt; score = (t * 3).toInt()
        val pace = (0.17 - t * 0.0011).coerceAtLeast(0.07)
        if (clock > pace) { clock -= pace; drift = (drift + (random.nextDouble() - 0.5) * 0.9).coerceIn(-0.9, 0.9); var c = road.first() + drift; if (c < 3.5 || c > 8.5) { drift = -drift * 0.5; c = c.coerceIn(3.5, 8.5) }; road.addFirst(c); road.removeLast() }
        val off = abs(car.x - road[10])
        if (off > half) end() else if (off > half - 0.7 && (t * 30).toInt() % 4 == 0) buzz(Buzz.CLICK)
    }
    override fun paint(out: MutableFrame) {
        for (y in 0 until N) for (x in 0 until N) if (lit(x, y)) { val d = abs(x - road[y]); if (d > half + 0.4) out[x, y] = 50 else if (d > half - 0.5) out[x, y] = 120; if (d < 0.5 && (y + (t * 12).toInt()) % 4 < 2) out[x, y] = 26 }
        out.dot(car.x, 9.6, 300.0); out.dot(car.x, 10.5, 300.0)
    }
}

internal class Hopper(r: Random, o: Options) : Game(r, o) {
    private val me = Steer(0.5, 11.5); private var y = 9.0; private var v = -12.0; private var climbed = 0.0; private val steps = ArrayList<DoubleArray>()
    init { reset() }
    override fun reset() { y = 9.0; v = -13.0; climbed = 0.0; steps.clear(); for (k in 0..4) steps += doubleArrayOf(if (k == 0) 6.0 else 2 + random.nextDouble() * 8, 11.5 - k * 3.0) }
    override fun play(i: ToyInput) {
        me.step(i); v += 30 * i.dt; y += v * i.dt
        if (v > 0) steps.firstOrNull { abs(it[0] - me.x) < 2.1 && y + 1 > it[1] - 0.2 && y + 1 < it[1] + 0.2 + v * i.dt * 1.5 }?.let { v = -14.2; buzz(Buzz.CLICK) }
        if (y < 5) { val up = 5 - y; y = 5.0; climbed += up; steps.forEach { it[1] += up }; score = (climbed / 3).toInt() }
        steps.filter { it[1] > 13 }.forEach { it[1] = steps.minOf { s -> s[1] } - 3.0 - (climbed * 0.006).coerceAtMost(0.8); it[0] = 2 + random.nextDouble() * 8 }
        if (y > 13.5) end()
    }
    override fun paint(out: MutableFrame) { steps.forEach { for (d in -1..1) out.dot(it[0] + d, it[1], 130.0) }; out.disc(me.x, y, 0.7) }
}

/** Two people, one phone: hammer your half. */
internal class Tug(r: Random, o: Options) : Toy(r, o) {
    private var rope = 0.0; private var won: String? = null; private var since = 0.0; private var t = 0.0
    override val readout get() = won ?: "One taps the top half, one the bottom. Go!"
    override fun step(i: ToyInput) {
        t += i.dt; since += i.dt
        if (won != null) { if (since > 1.2 && i.act) { won = null; rope = 0.0 }; return }
        i.taps.forEach { (_, y) -> rope += if (y < 6) -0.42 else 0.42; buzz(Buzz.TICK) }
        i.keys.forEach { rope += if (it == Way.RIGHT) -0.42 else 0.42 }
        if (abs(rope) > 5.5) { won = if (rope < 0) "Top wins" else "Bottom wins"; since = 0.0; buzz(Buzz.WIN) }
    }
    override fun draw(out: MutableFrame) {
        for (c in MatrixSpec.ledIndices) { val edge = 6 + rope * -1; val top = c / N < edge; out[c % N, c / N] = if (won != null && (since * 6).toInt() % 2 == 1) 0 else if (top) 40 else 150 }
        for (x in 0 until N) out.dot(x.toDouble(), 6 - rope, 255.0)
    }
}
