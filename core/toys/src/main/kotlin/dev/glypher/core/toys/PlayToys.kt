package dev.glypher.core.toys

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.matrix.PixelFont
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAU = 2 * PI

internal class Bottle(r: Random, o: Options) : Toy(r, o) {
    private var angle = 0.7
    private var speed = 0.0
    private var landed = 9.0
    override val readout get() = if (speed == 0.0) "Shake or tap to spin" else ""
    override fun step(i: ToyInput) {
        landed += i.dt
        if (i.flick && abs(speed) < 16) speed = (if (random.nextBoolean()) 1 else -1) * (17 + random.nextDouble() * 12 + i.shake * 2)
        if (speed == 0.0) return
        val before = (angle * 12 / TAU).toInt()
        angle += speed * i.dt
        speed *= 1 - 0.62 * i.dt
        speed -= sign(speed) * 1.1 * i.dt
        if ((angle * 12 / TAU).toInt() != before) buzz(if (abs(speed) > 8) Buzz.TICK else Buzz.CLICK)
        if (abs(speed) < 0.25) { speed = 0.0; landed = 0.0; buzz(Buzz.THUD) }
    }
    override fun draw(out: MutableFrame) {
        for (i in MatrixSpec.ledIndices) {
            val x = i % N - 6.0
            val y = i / N - 6.0
            val along = x * sin(angle) - y * cos(angle)
            val across = abs(x * cos(angle) + y * sin(angle))
            val half = if (along in -5.2..0.9) 1.75 else if (along > 0.9 && along < 5.6) 0.75 else 0.0
            val v = (half + 0.45 - across).coerceIn(0.0, 1.0)
            if (half > 0 && v > 0) out[i % N, i / N] = (v * if (along > 0.9) 255 else if (across > 1.0 || along < -4.2) 170 else 70).toInt()
        }
        if (landed < 1.2 && (landed * 6).toInt() % 2 == 0) out.disc(6 + sin(angle) * 5.6, 6 - cos(angle) * 5.6, 1.1)
    }
}

internal class Coin(r: Random, o: Options) : Toy(r, o) {
    private var heads = true
    private var turns = 0.0
    private var total = 0.0
    private var tally = 0 to 0
    override val readout get() = if (turns > 0) "" else if (tally == 0 to 0) "Flick or tap to flip" else "${if (heads) "Heads" else "Tails"} · ${tally.first} to ${tally.second}"
    override fun step(i: ToyInput) {
        if (turns <= 0 && i.flick) { total = 7.0 + random.nextInt(2); turns = total; buzz(Buzz.CLICK) }
        if (turns <= 0) return
        val before = turns.toInt()
        turns -= i.dt * (3 + turns * 1.1)
        if (turns.toInt() != before) { heads = !heads; buzz(Buzz.TICK) }
        if (turns <= 0) { heads = random.nextBoolean(); tally = if (heads) tally.first + 1 to tally.second else tally.first to tally.second + 1; buzz(Buzz.THUD) }
    }
    override fun draw(out: MutableFrame) {
        val squash = if (turns > 0) abs(cos(turns * PI)).coerceAtLeast(0.09) else 1.0
        val lift = if (turns > 0) sin(PI * (1 - turns / total)) * 1.5 else 0.0
        val size = 6.1 - lift * 0.9
        val face = MutableFrame()
        face.text(if (heads) "H" else "T", 3, PixelFont.SERIF_BOLD, 255)
        for (i in MatrixSpec.ledIndices) {
            val x = i % N - 6.0
            val y = (i / N - 6.0 + lift) / squash
            val d = hypot(x, y)
            val rim = 1 - abs(d - size + 0.4) / 0.8
            if (rim > 0) out.plotMax(i % N, i / N, (rim * 255).toInt())
            if (d < size - 1 && squash > 0.3) out.plotMax(i % N, i / N, face[i % N, (6 + y).toInt()])
        }
        if (squash < 0.2) for (x in 1..11) out[x, (6 - lift).toInt()] = 255
    }
}

internal class EightBall(r: Random, o: Options) : Toy(r, o) {
    private var fog = 0.0
    private var answer: String? = null
    private var shown = 0.0
    override val readout get() = if (fog > 0) "…" else answer ?: "Ask, then shake"
    override fun step(i: ToyInput) {
        if (i.flick) { if (fog <= 0) buzz(Buzz.CLICK); fog = 1.1; answer = null }
        shown += i.dt
        if (fog > 0) { fog -= i.dt; if ((fog * 9).toInt() != ((fog + i.dt) * 9).toInt()) buzz(Buzz.TICK); if (fog <= 0) { answer = ANSWERS.random(random); shown = 0.0; buzz(Buzz.THUD) } }
    }
    override fun draw(out: MutableFrame) {
        val said = answer
        when {
            fog > 0 -> for (i in MatrixSpec.ledIndices) out[i % N, i / N] = (120 + 120 * sin(i * 12.9898 + shown * 23) * cos(i * 4.1 - shown * 17)).toInt().coerceIn(0, 255)
            said == null -> { out.ring(110); out.text("8", 3, PixelFont.SERIF_BOLD) }
            else -> { out.ring(26); out.ticker(said, shown * 12) }
        }
    }
    private companion object {
        val ANSWERS = listOf(
            "Yes", "No", "Oh, definitely", "Not a chance", "Looks good from here", "Ask again after lunch", "The dots say yes", "The dots say no", "Sleep on it", "Only if you hurry",
            "Without a doubt", "Better not", "Signs point up", "Signs point down", "Flip a coin instead", "Of course", "Hmm. Maybe", "It's written in the LEDs", "Don't count on it", "Why are you asking a phone?",
        )
    }
}

internal class Hamster(r: Random, o: Options) : Toy(r, o) {
    private var speed = 0.0
    private var turn = 0.0
    private var metres = 0.0
    private var idle = 0.0
    override val readout get() = if (idle > 4) "Asleep. Give the phone a shake" else "%.1f m · %.1f km/h".format(metres, speed * 1.3)
    override fun step(i: ToyInput) {
        val push = abs(i.tiltX).let { if (it > 0.18) (it - 0.18) * 9 else 0.0 } + (if (i.shake > 0.6) i.shake * 16 else 0.0) + if (i.act) 30.0 else 0.0
        speed = (speed + push * i.dt - speed * 0.7 * i.dt).coerceIn(0.0, 9.0)
        idle = if (speed < 0.15) idle + i.dt else 0.0
        val before = turn.toInt()
        turn += speed * i.dt * 1.6
        metres += speed * i.dt * 0.36
        if (turn.toInt() != before) buzz(Buzz.TICK)
    }
    override fun draw(out: MutableFrame) {
        out.ring(120)
        for (k in 0 until 6) out.ray(6.0, 6.0, TAU * k / 6 + turn * 0.6, 4.4, 5.6, 160.0)
        val lean = (speed * 0.22).coerceAtMost(1.6).toInt()
        if (idle > 4) { out.art("....###..", "..#######", ".########", dx = 2, dy = 7); if (idle % 2 < 1) out.text("z", 2, PixelFont.SANS, 150) }
        else if ((turn * 2).toInt() % 2 == 0) out.art(".....##.", ".#####.#", "########", ".######.", "#.#..#.#", dx = 2 + lean, dy = 5)
        else out.art(".....##.", "######.#", ".#######", ".######.", "..##.##.", dx = 2 + lean, dy = 5)
    }
}

/** One to three weights on sticks, swung by tilting the phone. */
internal class Pendulum(r: Random, o: Options) : Toy(r, o) {
    private val arms = number("arms", 1.0).toInt().coerceIn(1, 3)
    private val length = if (arms == 1) 5.0 else 7.6 / arms
    private val pivotY = 5.0
    private val x = DoubleArray(arms + 1) { 6.0 + it * length * 0.7 }
    private val y = DoubleArray(arms + 1) { pivotY + it * length * 0.7 }
    private val px = x.copyOf()
    private val py = y.copyOf()
    private val trail = ArrayDeque<Pair<Double, Double>>()
    private var side = 1.0
    private var owed = 0.0
    override val readout get() = "Tilt to swing it"
    override fun step(i: ToyInput) {
        // Always the same small step: this way of swinging gains and loses energy when steps vary.
        owed = (owed + i.dt).coerceAtMost(0.08)
        val h = 1 / 180.0
        while (owed >= h) {
            owed -= h
            for (k in 1..arms) {
                val vx = (x[k] - px[k]) * 0.9994
                val vy = (y[k] - py[k]) * 0.9994
                px[k] = x[k]; py[k] = y[k]
                val kick = if (i.shake > 0.8) i.shake * 14 * (random.nextDouble() - 0.5) else 0.0
                x[k] += vx + (i.tiltX * 70 + kick) * h * h
                y[k] += vy + i.tiltY * 70 * h * h
            }
            repeat(8) {
                for (k in 1..arms) {
                    val dx = x[k] - x[k - 1]
                    val dy = y[k] - y[k - 1]
                    val d = hypot(dx, dy).coerceAtLeast(1e-6)
                    val off = (d - length) / d
                    val share = if (k == 1) 1.0 else 0.5
                    x[k] -= dx * off * share; y[k] -= dy * off * share
                    if (k > 1) { x[k - 1] += dx * off * 0.5; y[k - 1] += dy * off * 0.5 }
                }
                x[0] = 6.0; y[0] = pivotY
            }
        }
        val now = sign((x[arms] - 6) * i.tiltY - (y[arms] - pivotY) * i.tiltX)
        if (now != 0.0 && now != side) { side = now; buzz(Buzz.TICK) }
        trail.addFirst(x[arms] to y[arms]); while (trail.size > 7) trail.removeLast()
    }
    override fun draw(out: MutableFrame) {
        trail.forEachIndexed { k, (a, b) -> out.dot(a, b, 110.0 - k * 14) }
        for (k in 1..arms) for (s in 0..10) out.dot(x[k - 1] + (x[k] - x[k - 1]) * s / 10, y[k - 1] + (y[k] - y[k - 1]) * s / 10, 120.0)
        for (k in 1..arms) out.disc(x[k], y[k], if (arms == 1) 1.5 else 0.7)
    }
}

/** Grains that fall where gravity points, pile up and lie still. */
internal class Sandbox(r: Random, o: Options) : Toy(r, o) {
    private val full = Array(N) { BooleanArray(N) }
    private var clock = 0.0
    private var restless = 0
    private var eighth: Int? = null
    private var side = 1
    init { MatrixSpec.ledIndices.sortedByDescending { it / N }.take(MatrixSpec.LED_COUNT * number("amount", 35.0).toInt() / 100).forEach { full[it / N][it % N] = true } }
    override val readout get() = "Tilt to pour, tap to add a pinch"
    override fun step(i: ToyInput) {
        for ((x, y) in i.taps) for ((dx, dy) in listOf(0 to 0, 1 to 0, 0 to 1)) if (lit(x + dx, y + dy)) full[y + dy][x + dx] = true
        clock += i.dt
        if (i.shake > 1.0) repeat(14) {
            val a = MatrixSpec.ledIndices.random(random)
            val b = MatrixSpec.ledIndices.random(random)
            val t = full[a / N][a % N]; full[a / N][a % N] = full[b / N][b % N]; full[b / N][b % N] = t
        }
        if (hypot(i.tiltX, i.tiltY) < 0.14) return
        // Grains know eight directions. The one in use holds until the tilt is well past it, so a
        // hand that trembles on the edge between two doesn't keep the pile shuffling.
        val angle = atan2(i.tiltY, i.tiltX) / (PI / 4)
        if (eighth.let { it == null || abs(Math.IEEEremainder(angle - it, 8.0)) > 0.68 }) eighth = Math.floorMod(Math.round(angle).toInt(), 8)
        var rounds = 0
        while (clock > 0.034 && rounds++ < 4) { clock -= 0.034; flow(eighth!!) }
        if (rounds >= 4) clock = 0.0
        if (restless > 5) buzz(if (restless > 24) Buzz.CLICK else Buzz.TICK)
    }
    private fun flow(eighth: Int) {
        side = -side
        val tries = listOf(0, side, -side).map { DIRECTIONS[Math.floorMod(eighth + it, 8)] }
        val (gx, gy) = DIRECTIONS[eighth]
        // Those furthest along go first, so a falling column moves as one. Every move is downhill, so it always settles.
        var changes = 0
        for (c in MatrixSpec.ledIndices.sortedByDescending { it % N * gx + it / N * gy }) {
            val x = c % N; val y = c / N
            if (!full[y][x]) continue
            val (dx, dy) = tries.firstOrNull { (dx, dy) -> lit(x + dx, y + dy) && !full[y + dy][x + dx] } ?: continue
            full[y][x] = false; full[y + dy][x + dx] = true
            changes++
        }
        restless = (restless * 2 + changes) / 3
    }
    override fun draw(out: MutableFrame) { for (i in MatrixSpec.ledIndices) if (full[i / N][i % N]) out[i % N, i / N] = 150 + (i % N * 37 + i / N * 61) % 105 }
    private companion object { val DIRECTIONS = listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1) }
}

internal class Spinner(r: Random, o: Options) : Toy(r, o) {
    private val arms = number("arms", 3.0).toInt().coerceIn(2, 6)
    private var angle = 0.0
    private var speed = 0.0
    private var best = 0.0
    private var since = 0.0
    override val readout get() = if (abs(speed) < 0.1) "Swipe or flick to spin" else "${(abs(speed) * 60 / TAU).toInt()} rpm · best ${(best * 60 / TAU).toInt()}"
    override fun step(i: ToyInput) {
        val way = when { i.swipes.any { it == Way.LEFT || it == Way.UP } -> -1.0; i.swipes.isNotEmpty() || i.act -> 1.0; i.shake > 1.0 -> if (speed < 0) -1.0 else 1.0; else -> 0.0 }
        if (way != 0.0) { speed = (speed + way * 11).coerceIn(-60.0, 60.0); buzz(Buzz.CLICK) }
        best = maxOf(best, abs(speed))
        val before = (angle * arms / TAU).toInt()
        angle += speed * i.dt
        speed *= 1 - 0.16 * i.dt
        if (abs(speed) < 0.35) speed = 0.0
        since += i.dt
        if ((angle * arms / TAU).toInt() != before && since > 0.045) { buzz(Buzz.TICK); since = 0.0 }
    }
    override fun draw(out: MutableFrame) {
        // Past what 30 frames a second can show, smear it like the eye would.
        val blur = (abs(speed) / 14).toInt().coerceIn(1, 6)
        for (b in 0 until blur) for (k in 0 until arms) {
            val a = angle - b * speed * 0.011 + TAU * k / arms
            out.ray(6.0, 6.0, a, 0.8, 3.0, 200.0 / blur + 30)
            out.disc(6 + sin(a) * 4.3, 6 - cos(a) * 4.3, 1.35, 255 / blur + 25)
        }
        out.disc(6.0, 6.0, 0.8)
    }
}

internal class SnowGlobe(r: Random, o: Options) : Toy(r, o) {
    private class Flake(var x: Double, var y: Double, var vx: Double = 0.0, var vy: Double = 0.0)
    private val flakes = List(number("flakes", 26.0).toInt()) { Flake(1 + random.nextDouble() * 10, 10 + random.nextDouble() * 1.5) }
    private var t = 0.0
    override val readout get() = "Shake it"
    override fun step(i: ToyInput) {
        t += i.dt
        val stir = if (i.act) 2.0 else if (i.shake > 0.7) i.shake else 0.0
        if (stir > 0) buzz(Buzz.TICK)
        flakes.forEachIndexed { k, f ->
            if (stir > 0) { f.vx += (random.nextDouble() - 0.5) * 16 * stir; f.vy += (random.nextDouble() - 0.75) * 14 * stir }
            f.vx += (i.tiltX * 5 + sin(t * 1.4 + k) * 1.4) * i.dt
            f.vy += i.tiltY * 5 * i.dt
            val drag = 1 - 1.9 * i.dt
            f.vx *= drag; f.vy *= drag
            f.x += f.vx * i.dt; f.y += f.vy * i.dt
            val d = hypot(f.x - 6, f.y - 6)
            if (d > 6.1) { f.x = 6 + (f.x - 6) * 6.1 / d; f.y = 6 + (f.y - 6) * 6.1 / d; f.vx *= 0.2; f.vy *= 0.2 }
        }
    }
    override fun draw(out: MutableFrame) {
        out.art("", "", "", "......#", ".....###", "....#####", ".....###", "....#####", "...#######", "......#", "......#", "...#######", v = 80)
        flakes.forEach { out.dot(it.x, it.y, 300.0) }
    }
}

internal class Buddy(r: Random, o: Options) : Toy(r, o) {
    private var t = 0.0
    private var blink = 2.0
    private var dizzy = 0.0
    private var happy = 0.0
    private var still = 0.0
    private var gx = 0.0
    private var gy = 0.0
    private val lookX = Sticky()
    private val lookY = Sticky()
    private var love = 0
    override val readout get() = when { still > 14 -> "Shh, asleep"; dizzy > 0 -> "Whoa!"; happy > 0 -> if (love > 6) "Best friends" else "Hee hee"; else -> "Tap to tickle, shake to upset" }
    override fun step(i: ToyInput) {
        t += i.dt
        blink -= i.dt; if (blink < -0.12) blink = 1.5 + random.nextDouble() * 3.5
        dizzy -= i.dt; happy -= i.dt
        if (i.shake > 1.2) { dizzy = 2.2; happy = 0.0; still = 0.0; love = 0; buzz(Buzz.THUD) }
        else if (i.act) { happy = 1.3; still = 0.0; love++; buzz(if (love > 6) Buzz.WIN else Buzz.CLICK) }
        still = if (i.shake > 0.15) 0.0 else still + i.dt
        gx += ((i.tiltX * 3).coerceIn(-1.6, 1.6) - gx) * 6 * i.dt
        gy += (((i.tiltY - 0.6) * 2).coerceIn(-1.2, 1.2) - gy) * 6 * i.dt
    }
    override fun draw(out: MutableFrame) {
        val ex = lookX.of(gx).toInt(); val ey = lookY.of(gy).toInt()
        when {
            still > 14 -> { out.art("", "", "", "", "", "..###.###", dx = 1, v = 170); if (t % 2.4 < 1.2) { out.text("z", 0, PixelFont.SANS, 130, 9) }; if (t % 3 < 1.5) out.art("###", dx = 5, dy = 9, v = 120) else out.art("#", dx = 6, dy = 9, v = 120) }
            dizzy > 0 -> {
                for (side in listOf(3.5, 8.5)) for (k in 0..9) { val a = k * 0.75 + t * 9; out.dot(side + cos(a) * k * 0.24, 5 + sin(a) * k * 0.24, 255.0) }
                out.art(".#.#.", "#.#.#", dx = 4, dy = 9)
            }
            happy > 0 -> { val up = if ((t * 8).toInt() % 2 == 0) 0 else 1; out.art(".##...##.", "#..#.#..#", dx = 2, dy = 4 - up); out.art("#######", ".#####.", "..###..", dx = 3, dy = 8 - up) }
            else -> {
                if (blink < 0) out.art("###.###", dx = 3 + ex, dy = 5 + ey) else out.art("##...##", "##...##", "##...##", dx = 3 + ex, dy = 3 + ey)
                out.art("#...#", ".###.", dx = 4 + ex / 2, dy = 8 + ey / 2)
            }
        }
    }
}

internal class HotPotato(r: Random, o: Options) : Toy(r, o) {
    private var fuse = 0.0
    private var left = 0.0
    private var bang = 9.0
    private var next = 0.0
    private var t = 0.0
    override val readout get() = when { bang < 3 -> "Boom! You lose"; left > 0 -> "Pass it on!"; else -> "Tap to light the fuse" }
    override fun step(i: ToyInput) {
        t += i.dt; bang += i.dt
        if (left <= 0) { if (i.act && bang > 1.5) { fuse = number("least", 8.0) + random.nextDouble() * number("extra", 18.0); left = fuse; next = 0.0; bang = 9.0 } else return }
        left -= i.dt; next -= i.dt
        if (next <= 0) { buzz(if (left < 3) Buzz.CLICK else Buzz.TICK); next = 0.09 + 0.75 * left / fuse }
        if (left <= 0) { bang = 0.0; repeat(3) { buzz(Buzz.THUD) } }
    }
    override fun draw(out: MutableFrame) {
        if (bang < 1.4) {
            for (i in MatrixSpec.ledIndices) { val d = abs(hypot(i % N - 6.0, i / N - 6.0) - bang * 8); if (d < 2.4) out[i % N, i / N] = (255 * (1 - bang / 1.4) * (1 - d / 2.4) + 0).toInt() }
            return
        }
        val tense = if (left > 0) 1 - left / fuse else 0.0
        out.disc(5.6, 7.6, 3.9 + if (left > 0) 0.35 * sin(t * (6 + tense * 26)) else 0.0, 190)
        for ((x, y) in listOf(8 to 4, 9 to 3, 10 to 3)) out[x, y] = 150
        if (left > 0) { val on = (t * 14).toInt() % 2; out[11, 2 + on] = 255; out[11, 3 - on] = 120; out[10, 2] = 200 }
    }
}

internal class RockPaperScissors(r: Random, o: Options) : Toy(r, o) {
    private var pumps = 0
    private var cool = 0.0
    private var shown: Int? = null
    private var t = 0.0
    override val readout get() = shown?.let { listOf("Rock", "Paper", "Scissors")[it] } ?: if (pumps > 0) "$pumps…" else "Pump the phone three times"
    override fun step(i: ToyInput) {
        t += i.dt; cool -= i.dt
        if (cool > 0 || !i.flick) return
        cool = 0.32
        if (shown != null) { shown = null; pumps = 0; if (i.act) cool = 0.4; return }
        pumps++
        buzz(if (pumps < 3) Buzz.CLICK else Buzz.THUD)
        if (pumps >= 3) { shown = random.nextInt(3); cool = 1.2 }
    }
    override fun draw(out: MutableFrame) = when (shown) {
        0 -> out.art("", "", "", "...#####", "..##.##.##", ".#########.", ".#+#+##+##.", ".##########", ".##########", "..########", "...######")
        1 -> out.art("", "...#.#.#", "...#.#.#.", "...#.#.#.#", "...#.#.#.#", "...#######", ".#.#######", ".#########", "..########", "...#######", "....#####")
        2 -> out.art("", "..#.....#", "..##...##", "...#...#", "...##.##", "....#.#", ".....#", "....#.#", "..###.###", "..#.#.#.#", "..###.###")
        else -> { val y = if (cool > 0.16) 1 else 0; out.art("", "", "", "...#####", "..##.##.##", ".#########.", ".##########", ".##########", "..########", "...######", dy = y); for (k in 0 until pumps) out[4 + k * 2, 12] = 255 }
    }
}

internal class Cradle(r: Random, o: Options) : Toy(r, o) {
    private val balls = number("balls", 5.0).toInt().coerceIn(3, 5)
    private var swing = 1.0
    private var phase = 0.0
    private var lift = 1
    override val readout get() = "Tap to pull one, twice for two"
    private var lastTap = 9.0
    override fun step(i: ToyInput) {
        lastTap += i.dt
        if (i.flick) { lift = if (lastTap < 0.6) (lift % (balls - 1)) + 1 else 1; if (i.act) lastTap = 0.0; swing = 1.0; phase = 0.0 }
        val before = cos(phase)
        phase += i.dt * 4.6
        swing *= 1 - 0.045 * i.dt
        if (before * cos(phase) < 0 && swing > 0.06) buzz(if (swing > 0.5) Buzz.CLICK else Buzz.TICK)
    }
    override fun draw(out: MutableFrame) {
        val left = 6.0 - (balls - 1)
        for (x in 1..11) out[x, 1] = 90
        val c = cos(phase) * swing
        for (b in 0 until balls) {
            val a = when { c > 0 && b < lift -> -c * 0.85; c < 0 && b >= balls - lift -> -c * 0.85; else -> 0.0 }
            val x0 = left + b * 2
            val x = x0 + sin(a) * 7.4; val y = 1.6 + cos(a) * 7.4
            for (k in 1..9) out.dot(x0 + (x - x0) * k / 10, 1.6 + (y - 1.6) * k / 10, 55.0)
            for ((dx, dy) in listOf(0.0 to 0.0, 0.0 to 1.0)) { out.dot(x + dx, y + dy); }
        }
    }
}

internal class BubbleWrap(r: Random, o: Options) : Toy(r, o) {
    private val cells = (0..3).flatMap { y -> (0..3).map { x -> x to y } }
    private val popped = HashMap<Pair<Int, Int>, Double>()
    private var count = 0
    private var t = 0.0
    override val readout get() = if (count == 0) "Pop them" else "$count popped"
    private fun at(c: Pair<Int, Int>) = c.first * 3 + 1 to c.second * 3 + 1
    private fun pop(c: Pair<Int, Int>) { if (c !in popped) { popped[c] = t; count++; buzz(Buzz.THUD) } }
    override fun step(i: ToyInput) {
        t += i.dt
        for ((x, y) in i.taps) cells.firstOrNull { c -> at(c).let { (a, b) -> x in a - 1..a + 1 && y in b - 1..b + 1 } }?.let(::pop)
        if (i.keys.isNotEmpty() || i.shake > 1.3) cells.filter { it !in popped }.randomOrNull(random)?.let(::pop)
        if (popped.size == cells.size && popped.values.all { t - it > 0.5 }) { popped.clear(); buzz(Buzz.WIN) }
    }
    override fun draw(out: MutableFrame) = cells.forEach { c ->
        val (x, y) = at(c)
        val since = popped[c]?.let { t - it }
        for (dx in 0..1) for (dy in 0..1) out[x + dx, y + dy] = if (since == null) 255 else if (since < 0.1) 120 else if ((dx + dy) % 2 == 0) 45 else 12
    }
}

internal class Marble(r: Random, o: Options) : Toy(r, o) {
    private val bounce = number("bounce", 70.0) / 100
    private var x = 6.0; private var y = 6.0; private var vx = 4.0; private var vy = 0.0
    private var seenX = 6.0; private var seenY = 6.0
    private val trail = ArrayDeque<Pair<Double, Double>>()
    override val readout get() = "Tilt to roll, shake to kick"
    override fun step(i: ToyInput) {
        repeat(4) {
            val h = i.dt / 4
            vx += i.tiltX * 46 * h; vy += i.tiltY * 46 * h
            vx *= 1 - 0.25 * h; vy *= 1 - 0.25 * h
            x += vx * h; y += vy * h
            val d = hypot(x - 6, y - 6)
            if (d > R) {
                val nx = (x - 6) / d; val ny = (y - 6) / d
                val hit = vx * nx + vy * ny
                x = 6 + nx * R; y = 6 + ny * R
                if (hit > 0) { vx -= (1 + bounce) * hit * nx; vy -= (1 + bounce) * hit * ny; if (hit > 9) buzz(Buzz.THUD) else if (hit > 2.5) buzz(Buzz.TICK) }
            }
        }
        if (i.shake > 1.0 || i.act) { val a = random.nextDouble() * TAU; vx += cos(a) * 14; vy += sin(a) * 14 }
        // What is drawn follows the marble with a little give, so tiny knocks at rest don't show.
        val give = (hypot(x - seenX, y - seenY) * 22 * i.dt).coerceIn(0.0, 1.0)
        seenX += (x - seenX) * give; seenY += (y - seenY) * give
        trail.addFirst(seenX to seenY); while (trail.size > 6) trail.removeLast()
    }
    override fun draw(out: MutableFrame) {
        out.ring(30)
        trail.forEachIndexed { k, (a, b) -> if (k > 0) out.disc(a, b, 0.6, 130 - k * 20) }
        out.disc(seenX, seenY, 1.0)
    }
    private companion object { const val R = 5.1 }
}

internal class Launcher(r: Random, o: Options) : Toy(r, o) {
    private class Spark(var x: Double, var y: Double, var vx: Double, var vy: Double, var life: Double)
    private class Rocket(val x: Double, var y: Double, val top: Double)
    private val sparks = ArrayList<Spark>()
    private val rockets = ArrayList<Rocket>()
    private var count = 0
    private var cool = 0.0
    override val readout get() = if (count == 0) "Tap or flick to launch" else "$count launched"
    override fun step(i: ToyInput) {
        cool -= i.dt
        val where = i.taps.map { (x, y) -> x.toDouble() to y.toDouble().coerceIn(2.0, 8.0) } + if (i.keys.isNotEmpty() || i.shake > 1.1 && cool <= 0) listOf(2 + random.nextDouble() * 8 to 2 + random.nextDouble() * 4) else emptyList()
        where.take(3).forEach { (x, y) -> rockets += Rocket(x, 13.0, y); count++; cool = 0.3; buzz(Buzz.TICK) }
        rockets.forEach { it.y -= 19 * i.dt }
        rockets.filter { it.y <= it.top }.forEach { b ->
            buzz(Buzz.THUD)
            val n = 14 + random.nextInt(12); val ringed = random.nextInt(3) == 0
            repeat(n) { k -> val a = TAU * k / n; val v = if (ringed) 9.0 else 3 + random.nextDouble() * 9; sparks += Spark(b.x, b.y, cos(a) * v, sin(a) * v, 0.7 + random.nextDouble() * 0.7) }
        }
        rockets.removeAll { it.y <= it.top }
        sparks.forEach { s -> s.vx += i.tiltX * 7 * i.dt; s.vy += 8 * i.dt; s.vx *= 1 - 1.6 * i.dt; s.vy *= 1 - 1.2 * i.dt; s.x += s.vx * i.dt; s.y += s.vy * i.dt; s.life -= i.dt }
        sparks.removeAll { it.life <= 0 }
        while (sparks.size > 160) sparks.removeAt(0)
    }
    override fun draw(out: MutableFrame) {
        rockets.forEach { r -> for (k in 0..3) out.dot(r.x, r.y + k * 0.8, 255.0 / (1 + k)) }
        sparks.forEach { out.dot(it.x, it.y, 330 * it.life.coerceAtMost(1.0)) }
        if (count == 0) out.art("......#", ".....###", ".....###", ".....###", "....#.#.#", dy = 4, v = 160)
    }
}

internal class Pond(r: Random, o: Options) : Toy(r, o) {
    private var a = Array(N) { DoubleArray(N) }
    private var b = Array(N) { DoubleArray(N) }
    private var wait = 1.0
    override val readout get() = "Tap the water"
    override fun step(i: ToyInput) {
        i.taps.forEach { (x, y) -> drop(x, y, 5.0); buzz(Buzz.CLICK) }
        if (i.keys.isNotEmpty() || i.shake > 0.9) { drop(2 + random.nextInt(9), 2 + random.nextInt(9), 4.0); buzz(Buzz.TICK) }
        wait -= i.dt; if (wait < 0) { wait = 1.5 + random.nextDouble() * 2.5; drop(1 + random.nextInt(11), 1 + random.nextInt(11), 2.0) }
        for (y in 0 until N) for (x in 0 until N) {
            if (!lit(x, y)) continue
            fun at(i: Int, j: Int) = if (lit(i, j)) a[j][i] else a[y][x]
            val v = (at(x - 1, y) + at(x + 1, y) + at(x, y - 1) + at(x, y + 1)) / 2 - b[y][x]
            b[y][x] = v * 0.965
        }
        val t = a; a = b; b = t
    }
    private fun drop(x: Int, y: Int, v: Double) { if (lit(x, y)) a[y][x] += v }
    override fun draw(out: MutableFrame) { for (i in MatrixSpec.ledIndices) out[i % N, i / N] = (24 + a[i / N][i % N] * 130).toInt().coerceIn(0, 255) }
}

internal class Life(r: Random, o: Options) : Toy(r, o) {
    private var alive = seed()
    private var clock = 0.0
    private var generation = 0
    private var stale = 0
    private val heat = Array(N) { DoubleArray(N) }
    private val pace = 1 / number("speed", 5.0).coerceIn(1.0, 15.0)
    private fun seed() = Array(N) { BooleanArray(N) { random.nextInt(100) < 36 } }
    override val readout get() = "Generation $generation · tap to draw, shake to reseed"
    override fun step(i: ToyInput) {
        if (i.shake > 1.2 || i.keys.isNotEmpty()) { alive = seed(); generation = 0; buzz(Buzz.THUD) }
        i.taps.forEach { (x, y) -> for ((dx, dy) in listOf(0 to 0, 1 to 0, 2 to 0, 2 to -1, 1 to -2)) alive[Math.floorMod(y + dy, N)][Math.floorMod(x + dx, N)] = true; buzz(Buzz.CLICK) }
        for (y in 0 until N) for (x in 0 until N) heat[y][x] = if (alive[y][x]) (heat[y][x] + i.dt * 6).coerceAtMost(1.0) else (heat[y][x] - i.dt * 2.5).coerceAtLeast(0.0)
        clock += i.dt
        if (clock < pace) return
        clock = 0.0; generation++
        val next = Array(N) { y -> BooleanArray(N) { x ->
            var near = 0
            for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && alive[Math.floorMod(y + dy, N)][Math.floorMod(x + dx, N)]) near++
            near == 3 || near == 2 && alive[y][x]
        } }
        stale = if ((0 until N).all { next[it].contentEquals(alive[it]) } || next.sumOf { r -> r.count { it } } < 4) stale + 1 else 0
        alive = if (stale > 8) seed().also { stale = 0; generation = 0 } else next
    }
    override fun draw(out: MutableFrame) { for (i in MatrixSpec.ledIndices) out[i % N, i / N] = (heat[i / N][i % N].let { it * it } * 255).toInt() }
}

internal class Candle(r: Random, o: Options) : Toy(r, o) {
    private var burning = true
    private var lean = 0.0
    private var t = 0.0
    private var smoke = 9.0
    override val readout get() = if (burning) "Shake, or blow from close up, to put it out" else "Tap to light it"
    override fun step(i: ToyInput) {
        t += i.dt; smoke += i.dt
        lean += (-i.tiltX * 3 - lean) * 5 * i.dt
        if (burning && (i.shake > 1.1 || (i.sound ?: -99.0) > -14)) { burning = false; smoke = 0.0; buzz(Buzz.THUD) }
        else if (!burning && i.act) { burning = true; buzz(Buzz.CLICK) }
    }
    override fun draw(out: MutableFrame) {
        for (y in 9..12) for (x in 4..8) out[x, y] = if (x == 4) 90 else 140
        out[6, 8] = 120
        if (burning) for (k in 0..12) {
            val h = k / 12.0
            val wide = 1.7 * sin(PI * (0.18 + h * 0.82)).coerceAtLeast(0.0) + 0.1
            val x = 6 + lean * h * h * 1.5 + sin(t * 9 + h * 4) * 0.4 * h + sin(t * 23) * 0.15
            for (s in -2..2) out.dot(x + s * wide / 2, 7.4 - h * 6.4, 300 * (1 - abs(s) * 0.22) * (1 - h * 0.35))
        }
        else if (smoke < 3) for (k in 0..5) out.dot(6 + sin(t * 3 + k) * 0.9, 7 - k - smoke, 110 * (1 - smoke / 3))
    }
}

internal class Fishing(r: Random, o: Options) : Toy(r, o) {
    private var state = 0 // 0 waiting, 1 biting, 2 landed, 3 gone
    private var left = 4.0
    private var t = 0.0
    private var size = 0
    private var best = 0
    override val readout get() = when (state) { 1 -> "Now! Pull!"; 2 -> "$size cm" + if (size >= best) " · your biggest" else " · biggest $best"; 3 -> "It got away"; else -> "Wait for a bite, then flick up" }
    override fun step(i: ToyInput) {
        t += i.dt; left -= i.dt
        val pull = i.shake > 1.0 || i.act
        when (state) {
            0 -> { if (left > 0.6 && random.nextDouble() < i.dt * 0.25) buzz(Buzz.TICK); if (pull && left > 0 && t > 1) { state = 3; left = 1.6 } else if (left <= 0) { state = 1; left = 0.75; buzz(Buzz.THUD); buzz(Buzz.THUD) } }
            1 -> if (pull) { state = 2; left = 2.6; size = (8 + random.nextDouble().let { it * it * it } * 140).toInt(); best = maxOf(best, size); buzz(Buzz.WIN) } else if (left <= 0) { state = 3; left = 1.6; buzz(Buzz.TICK) }
            else -> if (left <= 0) { state = 0; left = 2.5 + random.nextDouble() * 7; t = 0.0 }
        }
    }
    override fun draw(out: MutableFrame) {
        if (state == 2) {
            val flop = if ((t * 7).toInt() % 2 == 0) 0 else 1
            if (size < 45) out.art("#..####..", "##########", "###.######", "#..####..", dx = 1, dy = 2 + flop) else out.art("#...#####...", "##.########.", "#########.##", "##.########.", "#...#####...", dy = 1 + flop)
            out.text("$size", 8, v = 220); return
        }
        for (x in 0 until N) { val y = 8 + sin(t * 2 + x * 0.8) * 0.6; out.dot(x.toDouble(), y, 110.0); for (d in 2..5) out.dot(x.toDouble(), y + d, 24.0) }
        val dip = if (state == 1) 2.2 + sin(t * 30) * 0.7 else sin(t * 2 + 4.8) * 0.6
        for (k in 0..6) out.dot(10.0 - k * 0.6, 1.0 + k * (6 + dip) / 7, 50.0)
        out.disc(6.0, 7.2 + dip, 0.9)
        if (state == 1) out.art("#", "#", "#", ".", "#", dx = 6, dy = 0)
    }
}

/** Turn the phone like a dial: ticks all the way round, a deeper click on the right number. */
internal class Safe(r: Random, o: Options) : Toy(r, o) {
    private var code = List(3) { random.nextInt(24) }
    private var found = 0
    private var at = 0
    private var dwell = 0.0
    private var open = 0.0
    private var seconds = 0.0
    override val readout get() = if (open > 0) "Open! %.0f s".format(seconds) else "Turn the phone. Stop on the heavy click: $found of 3"
    override fun step(i: ToyInput) {
        if (open > 0) { open += i.dt; if (open > 2.5 && i.act) { code = List(3) { random.nextInt(24) }; found = 0; open = 0.0; seconds = 0.0 }; return }
        seconds += i.dt
        if (hypot(i.tiltX, i.tiltY) > 0.35) {
            val turned = atan2(-i.tiltX, i.tiltY) / TAU * 24
            val now = if (abs(Math.IEEEremainder(turned - at, 24.0)) < 0.72) at else Math.floorMod(Math.round(turned).toInt(), 24)
            if (now != at) { at = now; dwell = 0.0; buzz(if (now == code[found]) Buzz.THUD else Buzz.TICK) }
        }
        dwell += i.dt
        if (at == code[found] && dwell > 1.1) { found++; dwell = 0.0; if (found == 3) { found = 2; open = 0.01; buzz(Buzz.WIN) } else buzz(Buzz.CLICK) }
    }
    override fun draw(out: MutableFrame) {
        if (open > 0) { out.art("..#######", ".#......#", ".#..##..#", ".#.####.#", ".#..##..#", ".#......#", "..#######", dx = 2, dy = 3, v = 90); out.ring(255, 0.0, (open / 1.2).coerceAtMost(1.0)); out.text("OK", 4); return }
        val a = TAU * at / 24
        for (k in 0 until 24) out.dot(6 + sin(TAU * k / 24) * 6, 6 - cos(TAU * k / 24) * 6, if (k % 6 == 0) 130.0 else 45.0)
        out.disc(6.0, 6.0, 3.3, 50)
        out.ray(6.0, 6.0, a, 0.5, 5.4)
        for (k in 0 until found) out[5 + k * 2, 11] = 255
        if (at == code[found] && dwell > 0.15) out.ring(200, 0.0, dwell / 1.1)
    }
}
