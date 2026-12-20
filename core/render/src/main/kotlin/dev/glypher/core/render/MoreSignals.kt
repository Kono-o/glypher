package dev.glypher.core.render

import dev.glypher.core.render.SignalPresets.box
import dev.glypher.core.render.SignalPresets.call
import dev.glypher.core.render.SignalPresets.diamond
import dev.glypher.core.render.SignalPresets.dots
import dev.glypher.core.render.SignalPresets.ease
import dev.glypher.core.render.SignalPresets.far
import dev.glypher.core.render.SignalPresets.hump
import dev.glypher.core.render.SignalPresets.noise
import dev.glypher.core.render.SignalPresets.note
import dev.glypher.core.render.SignalPresets.ring
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** The second set of [SignalPresets]: same on-or-off dots, but every one of them is a small scene. */
internal object MoreSignals {
    /** Is ([x], [y]) within [half] of the line from a to b? */
    private fun stroke(x: Int, y: Int, ax: Double, ay: Double, bx: Double, by: Double, half: Double = 0.55): Boolean {
        val dx = bx - ax; val dy = by - ay
        val long = dx * dx + dy * dy
        val k = if (long == 0.0) 0.0 else (((x - ax) * dx + (y - ay) * dy) / long).coerceIn(0.0, 1.0)
        return hypot(x - ax - k * dx, y - ay - k * dy) < half
    }

    /** 0..1 clockwise from the top. */
    private fun turn(x: Int, y: Int, cx: Double = 6.0, cy: Double = 6.0) = ((atan2(x - cx, cy - y) / (2 * PI)) + 1) % 1.0

    private fun art(x: Int, y: Int, left: Int, top: Int, vararg rows: String) = rows.getOrNull(y - top)?.getOrNull(x - left) == '#'

    val calls = listOf(
        call("rotary", "Rotary", "Somebody dials the old way", 4.2) { x, y, t ->
            // Each number: wind up quickly, run back slowly.
            val starts = doubleArrayOf(0.0, 1.0, 2.3)
            val reach = doubleArrayOf(0.35, 0.65, 0.5)
            val n = starts.indexOfLast { t >= it }
            val s = t - starts[n]
            val wound = reach[n] * if (s < 0.3) ease(s / 0.3) else 1 - ((s - 0.35) / (reach[n] * 1.1)).coerceIn(0.0, 1.0)
            val hole = (0..7).any { k ->
                val a = (k / 10.0 + wound + 0.2) * 2 * PI
                far(x, y, 6 + 4.7 * sin(a), 6 - 4.7 * cos(a)) < 0.75
            }
            t < 3.7 && (hole || far(x, y) < (if (s in 0.3..0.4) 2.3 else 1.1))
        },
        call("cassette", "Cassette", "Side A, then a quick rewind", 4.0) { x, y, t ->
            val a = if (t < 2.2) t * 0.5 else 1.1 - (t - 2.2) * 2.2
            val shell = (y == 2 || y == 10) && x in 2..10 || (x == 0 || x == 12) && y in 4..8 || (x == 1 || x == 11) && (y == 3 || y == 9)
            fun reel(cx: Double) = far(x, y, cx, 6.0).let { r -> r < 2.5 && r > 0.4 && ((turn(x, y, cx, 6.0) + a) * 4).toInt() % 2 == 0 }
            t < 3.6 && (shell || reel(3.0) || reel(9.0))
        },
        call("cradle", "Cradle", "Three balls on strings pass a push along", 3.6) { x, y, t ->
            // The outer bob can travel only two columns before it hits the circular mask.
            val swing = sin(t * 2 * PI / 1.2)
            (0..2).any { n ->
                val pivot = 3 + n * 3
                val arc = when (n) {
                    0 -> minOf(swing, 0.0)
                    2 -> maxOf(swing, 0.0)
                    else -> 0.0
                }
                val bx = pivot + (2 * arc).roundToInt()
                val by = 8 - (arc * arc).roundToInt()
                val string = y in 2..5 && y % 2 == 1 && x == pivot + ((bx - pivot) * (y - 1.0) / (by - 1)).roundToInt()
                y == 1 && x == pivot || string || abs(x - bx) + abs(y - by) <= 1
            }
        },
        call("doors", "Lift", "Ping. The doors open, somebody waves, and they close", 4.4) { x, y, t ->
            val open = (ease((t - 0.5) / 0.5) - ease((t - 2.9) / 0.5)) * 5.5
            val gap = abs(x - 6)
            val door = gap > open && (gap < open + 1 || gap > 5 || y == 1 || y == 11) || open > 5 && gap > 5
            val up = (t * 5).toInt() % 2
            val guest = gap < open && (art(x, y, 4, 2, "..##.${if (up == 0) "#" else "."}.", "..##.${if (up == 0) "#" else "."}#", "...#.#.", "..###..", ".#.#...", "#..#...", "...#...", "..#.#..", "..#.#.."))
            val ping = t < 0.35 && (t * 10).toInt() % 2 == 0 && y == 6 && gap in 2..3
            if (t > 3.8) false else door || guest || ping
        },
        call("telex", "Telex", "A message arrives line by line", 4.0) { x, y, t ->
            val line = t / 0.45
            val n = floor(line).toInt()
            val typed = (line - n) * 18
            // The paper moves up by two rows for every new line.
            val row = (y - 10) / 2 + n
            t < 3.6 && y % 2 == 0 && row in 0..n && x in 1..11 && (if (row == n) x - 1 < typed else true) && noise(x * 3, row + 5) > 0.28 || t < 3.6 && y == 11 && x == (1 + typed.toInt()).coerceAtMost(11)
        },
        call("vinyl", "Record", "Light slides over the grooves", 3.2) { x, y, t ->
            val r = far(x, y)
            val a = (turn(x, y) * 2 + t / 0.8) % 1.0
            val groove = r > 2.4 && r < 6.6 && (r.roundToInt() % 2 == 0 || a < 0.22)
            r < 0.6 || r > 1.3 && r < 2.3 && a < 0.5 || groove && !(a in 0.5..0.62)
        },
        call("pulse", "Monitor", "A line that skips a beat", 3.6) { x, y, t ->
            val trace = listOf(0.0 to 6.0, 4.0 to 6.0, 5.0 to 1.0, 7.0 to 11.0, 8.0 to 5.0, 9.0 to 6.0, 12.0 to 6.0)
            val head = (t % 1.2) / 0.75 * 13
            x < head && x > head - 8 && trace.zipWithNext().any { (a, b) -> stroke(x, y, a.first, a.second, b.first, b.second, 0.5) }
        },
        call("puddle", "Puddle", "A drop falls, the surface answers", 3.6) { x, y, t ->
            val s = t % 1.8
            val drop = s < 0.45 && x == 6 && y in ((s / 0.45).let { it * it } * 8).roundToInt().let { it - 1..it }
            val flat = hypot((x - 6).toDouble(), (y - 9) * 2.4)
            val wave = s > 0.45 && listOf(0.0, 0.28, 0.56).any { d -> ((s - 0.45 - d) * 8.5).let { it > 0.3 && it < 7.4 && abs(flat - it) < 0.65 } }
            val splash = s in 0.45..0.7 && y == 6 - ((s - 0.45) * 6).toInt() && abs(x - 6) == 2 + ((s - 0.45) * 8).toInt()
            drop || wave && y > 5 || splash
        },
        call("propeller", "Propeller", "Spins up until it stands still", 4.0) { x, y, t ->
            val a = (t * t * 0.42) % 0.5
            val blade = (turn(x, y) % 0.5 - a + 0.5) % 0.5
            val r = far(x, y)
            if (t > 3.5) false else if (t > 2.7) r < 1.1 || r < 6.6 && (x + y) % 2 == 0 && r > 2 else r < 1.1 || r < 6.6 && (blade < 0.07 || blade > 0.43)
        },
        call("stairs", "Escalator", "One small dot takes the stairs", 3.2) { x, y, t ->
            val go = (t / 0.16).toInt()
            val step = Math.floorMod(x + go, 4) == 0
            val height = 12 - (x + go) / 2 + go / 2
            val rider = t < 2.9 && far(x, y, 1.0 + t * 3.4, 8.2 - t * 1.75 - abs(sin(t * 9)) * 0.9) < 1.0
            rider || y == height && !step || step && y in height..height + 1 || y > height + 1 && (x + y + go) % 4 == 0
        },
        call("blinds", "Blinds", "Somebody peeks out", 3.6) { x, y, t ->
            val slat = y % 3
            val open = when { t < 0.5 -> 0; t < 0.7 -> 1; t < 2.3 -> 2; t < 2.5 -> 1; t < 3.1 -> 0; else -> 3 }
            val look = if (t < 1.2) 0 else if (t < 1.6) -2 else if (t < 2.0) 2 else 0
            val eye = y in 5..7 && listOf(3, 9).any { e -> abs(x - e - look * 0.5) < 1.2 }
            when (open) { 0 -> slat != 2; 1 -> slat == 0 || slat == 1 && x % 2 == 0; 2 -> slat == 0 && y !in 5..7 || eye; else -> false }
        },
        call("nest", "Nesting", "Square in circle in square", 3.2) { x, y, t ->
            val grow = t * 3.4
            (0..7).any { n ->
                val r = grow - n * 2.0
                r > 0.3 && r < 6.6 && t < 2.7 && (if (n % 2 == 0) abs(box(x, y) - r) < 0.5 else ring(x, y, r))
            }
        },
        call("oxo", "Noughts", "A whole game, and you win", 4.0) { x, y, t ->
            val turnNo = ((t - 0.4) / 0.3).toInt()
            val plays = listOf(1 to 1, 0 to 0, 2 to 0, 1 to 0, 0 to 2)
            val grid = (x == 4 || x == 8 || y == 4 || y == 8) && (t < 0.5 || (x + y) % 2 == 0)
            val cellX = x / 4; val cellY = y / 4
            val u = x % 4 - 2; val v = y % 4 - 2
            val mark = plays.indexOf(cellX to cellY).takeIf { it in 0..turnNo && t > 0.4 }?.let { if (it % 2 == 0) abs(u) == abs(v) && abs(u) < 2 else abs(u) + abs(v) == 1 } == true
            val inCell = x % 4 != 0 && y % 4 != 0
            if (t < 2.3) grid || inCell && mark else if (t < 3.6) (t * 7).toInt() % 2 == 0 && inCell && mark && plays.indexOf(cellX to cellY) % 2 == 0 else false
        },
        call("pinball", "Pinball", "Off the bumpers, again and again", 4.0) { x, y, t ->
            val path = listOf(6.0 to 12.0, 3.5 to 5.6, 8.8 to 5.0, 6.0 to 8.8, 4.0 to 5.8, 6.5 to 1.0, 9.0 to 5.4, 6.4 to 9.0, 1.0 to 8.0, 5.6 to 9.2, 6.0 to 13.5)
            val at = t / 0.34
            val k = at.toInt()
            if (k >= path.size - 1) return@call false
            val (ax, ay) = path[k]; val (bx, by) = path[k + 1]
            val s = at - k
            val ball = far(x, y, ax + (bx - ax) * s, ay + (by - ay) * s) < 0.8
            val bumpers = listOf(3.0 to 4.0, 9.0 to 4.0, 6.0 to 7.5)
            ball || bumpers.any { (px, py) ->
                val hit = k > 0 && hypot(ax - px, ay - py) < 2.4 && s < 0.45
                if (hit) far(x, y, px, py) < 2.1 else ring(x, y, 1.2, px, py)
            }
        },
        call("eclipse", "Eclipse", "The moon takes its time, the corona doesn't", 4.0) { x, y, t ->
            val off = 11 - t * 5.5
            val sun = far(x, y) < 3.7
            val moon = far(x, y, 6 + off, 6 - off * 0.35) < 3.8
            val total = abs(off) < 1.2
            if (t > 3.8) false
            else if (total) !moon && far(x, y) < 5.6 + 1.2 * sin(turn(x, y) * 8 * PI + t * 22) && (x + y) % 2 == 0 || ring(x, y, 3.9)
            else sun && !moon
        },
        call("helix", "Helix", "Two strands wind round each other", 3.2) { x, y, t ->
            val a = y * 0.52 + t / 1.6 * 2 * PI
            val l = 6 + 4.2 * sin(a); val r = 6 - 4.2 * sin(a)
            val front = cos(a) > 0
            abs(x - l) < (if (front) 1.0 else 0.5) || abs(x - r) < (if (front) 0.5 else 1.0) || y % 3 == 0 && x > minOf(l, r) && x < maxOf(l, r) && x % 2 == 0
        },
        call("gears", "Gears", "Two wheels that fit", 3.2) { x, y, t ->
            fun gear(cx: Double, cy: Double, size: Double, teeth: Int, a: Double): Boolean {
                val r = far(x, y, cx, cy)
                return r > 1.2 && (r < size || r < size + 1.3 && ((turn(x, y, cx, cy) + a) * teeth + 10) % 1.0 < 0.5)
            }
            // They stop for a moment after every notch, like a clockwork.
            val k = t / 0.4
            val a = (floor(k) + ease((k - floor(k)) / 0.5)) / 16
            gear(4.0, 8.0, 2.7, 8, a) || gear(9.0, 3.0, 1.6, 6, -a * 8 / 6)
        },
        call("knock", "Knock knock", "Three knocks, and the door flies open", 4.0) { x, y, t ->
            val knocks = doubleArrayOf(0.3, 0.6, 0.9, 1.9, 2.15)
            val hit = knocks.any { t >= it && t < it + 0.1 }
            val open = if (t > 2.7) ease((t - 2.7) / 0.25) * 5 else 0.0
            val jump = if (hit) 1 else 0
            val right = 9 - open + if (hit) jump else 0
            val door = x >= 3 + jump && x <= right && y in 1..11 && (x == 3 + jump || x == right.toInt() || y == 1 || y == 11)
            val knob = open == 0.0 && y == 6 && x == 8 + jump
            val light = open > 3 && x > right + 1 && (x + y) % 2 == 0 && abs(y - 6) < (x - 2) * 0.9
            val bang = hit && (x == 0 && y in 5..7 || x == 1 && (y == 4 || y == 8))
            t < 3.6 && (door || knob || light || bang)
        },
        call("snack", "Snake game", "It eats, it grows, it wins", 4.4) { x, y, t ->
            val route = ArrayList<Pair<Int, Int>>()
            for (i in 2..10) route += i to 3
            for (i in 4..6) route += 10 to i
            for (i in 9 downTo 3) route += i to 6
            for (i in 7..9) route += 3 to i
            for (i in 4..9) route += i to 9
            val head = (t / 0.12).toInt()
            val bites = listOf(6, 13, 21)
            val long = 3 + bites.count { head >= it } * 3
            if (head < route.size) (x to y) in route.subList((head - long).coerceAtLeast(0), head + 1) || bites.firstOrNull { it > head }?.let { route[it] == x to y && (t * 8).toInt() % 3 != 0 } == true
            else t < 4.1 && (t * 8).toInt() % 2 == 0 && (x to y) in route.takeLast(long + 1)
        },
        call("kaleido", "Kaleidoscope", "Eight mirrors and a handful of dots", 3.6) { x, y, t ->
            val k = (t / 0.2).toInt()
            if (k % 6 == 5) return@call false
            val u = maxOf(abs(x - 6), abs(y - 6)); val v = minOf(abs(x - 6), abs(y - 6))
            noise(u * 3 + k / 2, v * 5 + k / 3) > 0.52 && far(x, y) < 2.5 + (k % 6) * 1.2
        },
    )

    val notes = listOf(
        note("drip", "Drip", "One drop, one ring", 1.1) { x, y, t ->
            val dx = abs(x - 6)
            val impact = t - 0.35
            if (impact < 0) {
                val tip = (7 * (t / 0.35) * (t / 0.35)).roundToInt()
                return@note x == 6 && y in tip - 2..tip || dx == 1 && y == tip - 1
            }
            val splash = hump(impact / 0.35)
            val spray = impact < 0.35 && dx == 1 + (impact * 12).roundToInt() && y == 7 - (4 * splash).roundToInt()
            val ripple = hypot(dx.toDouble(), (y - 8) * 2.0)
            spray || impact < 0.55 && abs(ripple - impact * 13) < 0.7 ||
                impact in 0.25..0.55 && abs(ripple - (impact - 0.25) * 10) < 0.6
        },
        note("zip", "Zip", "Opens all the way down", 1.1) { x, y, t ->
            val pull = t / 0.5 * 13
            val apart = if (y < pull) minOf((pull - y) * 0.55, 6.0) else 0.0
            val gap = abs(x - 6)
            t < 0.85 && (apart == 0.0 && (gap == 0 || gap == 1 && y % 2 == 0) || apart > 0 && abs(gap - apart) < 0.6 || abs(y - pull) < 1 && gap < 2)
        },
        note("aperture", "Aperture", "Six blades close, and it has you", 1.1) { x, y, t ->
            val size = if (t < 0.35) 6.4 - ease(t / 0.3) * 5.2 else if (t < 0.45) 1.2 else 1.2 + ease((t - 0.45) / 0.25) * 6
            val a = (turn(x, y) * 6 + size * 0.12) % 1.0 - 0.5
            val edge = far(x, y) * cos(a * PI / 3)
            t < 0.7 && edge > size && !(abs(a) > 0.44 && far(x, y) > size + 1) || t in 0.78..0.86 && diamond(x, y) < 2
        },
        note("bubble", "Bubble", "Swells, wobbles, pops", 1.1) { x, y, t ->
            val r = 1 + ease(t / 0.5) * 4
            val wob = sin(t * 30) * 0.35
            when {
                t < 0.6 -> abs(hypot((x - 6) * (1 + wob / r), (y - 6) * (1 - wob / r)) - r) < 0.55 || t > 0.2 && x == 6 - (r * 0.4).toInt() && y == 6 - (r * 0.5).toInt()
                t < 0.8 -> abs(far(x, y) - 5.2 - (t - 0.6) * 5) < 0.6 && (turn(x, y) * 8 + 0.25) % 1.0 < 0.4
                else -> false
            }
        },
        note("dart", "Dart", "Thrown from the left, stuck on the right", 1.1) { x, y, t ->
            val tip = -2 + ease(t / 0.28) * 12
            val shake = if (t in 0.28..0.6) sin(t * 60).roundToInt() else 0
            val tail = tip - x
            t < 0.9 && (tail > 0 && tail < 7 && y == 6 + (if (tail > 4) shake else 0) || tail in 5.0..7.5 && abs(y - 6 - shake) == 1) || t in 0.25..0.9 && x == 11 && y in 3..9
        },
        note("seal", "Sealed", "An envelope folds itself shut", 1.2) { x, y, t ->
            val flap = (-4 + ease(t / 0.4) * 8).roundToInt()
            val body = (y == 3 && t > 0.1 || y == 10) && x in 1..11 || (x == 1 || x == 11) && y in 3..10
            val fold = y == 3 + (flap * (5 - abs(x - 6)) / 5.0).roundToInt() && x in 1..11
            t < 0.75 && (body && !(flap < 0 && y == 3) || fold) || t in 0.45..0.75 && far(x, y, 6.0, 7.0) < 1.2 || t in 0.8..0.95 && far(x, y, 6.0, 7.0) < 1.2
        },
        note("scan", "Scan", "A line goes over, dots stay behind", 1.1) { x, y, t ->
            val at = (t / 0.4 * 13).toInt()
            y == at || y < at && (x * 5 + y * 3) % 7 == 0 && t < 0.6 || t in 0.6..0.9 && (x * 5 + y * 3) % 7 == 0 && y > (t - 0.6) / 0.3 * 13
        },
        note("spring", "Spring", "Pressed down and let go", 1.1) { x, y, t ->
            val s = (t - 0.2).coerceAtLeast(0.0)
            val high = if (t < 0.2) 8 - t * 25 else 8 + cos(s * 17 + PI) * 5 * (1 - s / 0.7).coerceAtLeast(0.0)
            val up = (11 - y) / high
            t < 0.95 && (y == 12 - 1 && abs(x - 6) < 4 || up in 0.0..1.0 && abs(x - 6 - 2.6 * sin(up * 5 * PI)) < 0.8 || abs(y - (10.5 - high)) < 0.6 && abs(x - 6) < 4)
        },
        note("dice", "Dice", "Rolls, and lands on six", 1.2) { x, y, t ->
            val k = (t / 0.1).toInt()
            val face = intArrayOf(1, 3, 2, 5, 4, 6, 6, 6, 0, 6, 0, 0)[k.coerceAtMost(11)]
            fun pip(a: Int, b: Int) = abs(x - 6 - a * 3.5) + abs(y - 6 - b * 3.5) < 1.6
            val pips = when (face) {
                1 -> pip(0, 0); 2 -> pip(-1, -1) || pip(1, 1); 3 -> pip(-1, 1) || pip(0, 0) || pip(1, -1)
                4 -> pip(-1, -1) || pip(1, 1) || pip(-1, 1) || pip(1, -1); 5 -> pip(-1, -1) || pip(1, 1) || pip(-1, 1) || pip(1, -1) || pip(0, 0)
                6 -> (-1..1).any { pip(-1, it) || pip(1, it) }; else -> false
            }
            pips || face != 0 && k < 5 && k % 2 == 0 && box(x, y) == 6
        },
        note("jackpot", "Jackpot", "Three reels, one line", 1.3) { x, y, t ->
            val reel = (x - 1) / 4
            val column = x - 1 - reel * 4
            if (column !in 0..2 || y !in 3..9 || t >= 1.1) return@note false
            // Scroll the same strip of sevens to a stop, one reel at a time.
            val steps = (6 + 4 * reel - (t * 20).toInt()).coerceAtLeast(0)
            val row = (y - 4 + steps).mod(7)
            val seven = when (row) {
                0 -> true
                1 -> column == 2
                2 -> column == 1
                3, 4 -> column == 0
                else -> false
            }
            if (t in 0.85..0.95) !seven else seven
        },
        note("orbit", "Lap", "Once round the edge, as fast as it can", 1.0) { x, y, t ->
            val head = ease(t / 0.6) * 1.0
            val behind = head - turn(x, y)
            val r = far(x, y)
            t < 0.6 && r > 5.0 && r < 6.6 && behind > 0 && behind < 0.05 + 0.4 * hump(t / 0.6) && (behind < 0.15 || (x + y) % 2 == 0) || t in 0.6..0.75 && x == 6 && y < 4
        },
        note("sonar", "Signal", "Arcs leave the corner", 1.1) { x, y, t ->
            val r = far(x, y, 2.0, 10.0)
            val k = (t / 0.11).toInt()
            val arc = x >= 2 && y <= 10 && (1..3).any { n -> abs(r - n * 2.9) < 0.6 && (if (k < 5) k >= n else k - 5 < n) }
            k < 8 && (r < 1.1 || arc)
        },
        note("sand", "Hourglass", "Time's up, turn it over", 1.2) { x, y, t ->
            if (t < 0.7) {
                val v = abs(y - 6); val u = abs(x - 6)
                val glass = v == 5 && u < 5 || u == (v * 0.8).roundToInt() && v < 5
                val run = t / 0.7 * 4
                val sand = y < 6 && u < v * 0.8 - 0.4 && 5 - v > run - 0.3 || y > 6 && u < v * 0.8 - 0.4 && y > 11 - run || x == 6 && y in 6..10
                glass || sand
            } else if (t < 0.8) { val u = abs(y - 6); val v = abs(x - 6); v == 5 && u < 5 || u == (v * 0.8).roundToInt() && v < 5 } else false
        },
        note("stamp", "Stamp", "Approved", 1.1) { x, y, t ->
            val size = if (t < 0.12) 6 else if (t < 0.2) 5 else 4
            val shake = if (t in 0.2..0.3) 1 else 0
            val b = maxOf(abs(x - 6 - shake), abs(y - 6))
            val tick = listOf(4 to 6, 5 to 7, 6 to 8, 7 to 7, 8 to 6, 9 to 5).any { it.first - 0 == x - shake && it.second - 1 == y }
            if (t < 0.2) b == size && (x + y) % 2 == 0 else t < 0.8 && b <= 4 && !tick || t in 0.2..0.35 && b == 6 && (x + y) % 3 == 0 || t in 0.8..0.95 && tick
        },
        note("fold", "Origami", "A sheet folds in half, and in half again", 1.2) { x, y, t ->
            val u = x - 6; val v = y - 6
            when ((t / 0.12).toInt()) {
                0 -> box(x, y) < 5; 1 -> box(x, y) < 5 && u + v < 4; 2 -> box(x, y) < 5 && u + v < 1; 3 -> box(x, y) < 5 && u + v < 1 && u - v > -4; 4 -> box(x, y) < 5 && u + v < 1 && u - v > -1
                5 -> u + v < 1 && u - v > -1 && v > -3; 6 -> diamond(x, y) < 2; 7 -> x == 6 && y == 6; else -> false
            }
        },
        note("sprout", "Sprout", "Something grew", 1.3) { x, y, t ->
            val dx = abs(x - 6)
            val tip = 10 - (5 * ease(t / 0.4)).roundToInt()
            val shoot = x == 6 && y in tip..10
            val soil = y == 11 && dx <= 3
            val growth = ease((t - if (x < 6) 0.25 else 0.4) / 0.3)
            val leaf = dx in 1..(4 * growth).roundToInt() && when (dx) {
                1 -> y in 5..6
                2 -> y in 4..6
                3 -> y in 3..5
                else -> y in 3..4
            }
            val spark = t in 0.7..0.95 && abs(y - 1) + dx == (if (t < 0.8) 0 else 1)
            t < 1.1 && (soil || shoot || leaf || spark)
        },
        note("static", "Static", "Noise, then one clear dot", 1.1) { x, y, t ->
            val k = (t / 0.05).toInt()
            val r = 7.5 - t * 13
            t < 0.6 && far(x, y) < r && noise(x + k * 13, y + k * 7) > 0.5 || t in 0.5..0.85 && diamond(x, y) < (if (t < 0.6) 2 else 1)
        },
        note("twist", "Twist", "A plus becomes a cross becomes a plus", 1.0) { x, y, t ->
            val a = ease(t / 0.25) * PI / 4 + ease((t - 0.4) / 0.25) * PI / 4
            val u = (x - 6) * cos(a) + (y - 6) * sin(a); val v = -(x - 6) * sin(a) + (y - 6) * cos(a)
            t < 0.8 && (abs(u) < 0.9 && abs(v) < 5.6 || abs(v) < 0.9 && abs(u) < 5.6) && (t < 0.7 || far(x, y) > 3)
        },
        note("stack", "Perfect fit", "The last piece drops, the row clears", 1.3) { x, y, t ->
            val fall = (minOf(t / 0.4, 1.0) * 8).toInt()
            val piece = y == fall + 1 && x in 5..7 || y == fall + 2 && x == 6 || y == fall + 2 - 1 && x == 6
            val floor = y == 10 && x in 2..10 && x != 6 || y == 11 && x in 3..9 && x % 3 != 2
            when {
                t < 0.45 -> piece || floor
                t < 0.75 -> (t * 14).toInt() % 2 == 0 && y == 10 && x in 2..10 || y == 9 && x in 5..7 || y == 11 && x in 3..9 && x % 3 != 2
                t < 1.0 -> y == 10 && x in 5..7 || y == 11 && x in 3..9 && x % 3 != 2
                else -> false
            }
        },
        note("bars", "Level", "Bars jump once and settle", 1.0) { x, y, t ->
            if (x % 2 == 1 || x == 0 || x == 12) return@note false
            val n = x / 2
            val s = t - n * 0.04
            val high = 5.5 * hump(s / 0.3) * (0.6 + noise(n, 3) * 0.5) + 3.5 * hump((s - 0.3) / 0.25) * (0.5 + noise(n, 8) * 0.6)
            s > 0 && t < 0.8 && abs(y - 6) < high.coerceAtLeast(0.6)
        },
    )
}
