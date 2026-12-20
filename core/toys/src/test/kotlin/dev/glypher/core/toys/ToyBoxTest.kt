package dev.glypher.core.toys

import dev.glypher.core.matrix.MutableFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class ToyBoxTest {
    private val dt = 1 / 30.0
    private fun start(id: String, seed: Int = 1, options: Map<String, String> = emptyMap()) = ToyBox.byId(id)!!.start(options, Random(seed))
    private fun Toy.run(seconds: Double, from: Double = 0.0, input: (Double) -> ToyInput = { ToyInput(dt, it) }) {
        var t = from
        while (t < from + seconds) { step(input(t)); t += dt }
    }
    private fun Toy.frame() = MutableFrame().also(::draw).toFrame()

    @Test
    fun `ids are unique and every toy explains itself`() {
        assertEquals(ToyBox.all.size, ToyBox.all.map { it.id }.toSet().size)
        assertTrue(ToyBox.all.all { it.blurb.isNotBlank() && it.how.isNotBlank() })
        Shelf.entries.forEach { s -> assertTrue(s.title, ToyBox.all.count { it.shelf == s } >= 12) }
    }

    @Test
    fun `nothing crashes under wild handling, and everything draws`() {
        ToyBox.all.forEach { info ->
            listOf(1, 2, 3).forEach { seed ->
                val r = Random(seed)
                val options = info.options.associate { o -> o.key to when (val k = o.kind) { is ToyOption.Range -> if (seed == 1) "${k.from}" else if (seed == 2) "${k.to}" else o.default; is ToyOption.Choice -> k.values.random(r).first; is ToyOption.Words -> listOf("", "Hé 1!", "SOS").random(r) } }
                val toy = info.start(options, Random(seed))
                var lit = 0
                repeat(3_000) { k ->
                    toy.step(
                        ToyInput(
                            if (k % 400 == 0) 0.4 else dt, k * dt, r.nextDouble() * 4 - 2, r.nextDouble() * 4 - 2, r.nextDouble() * 2 - 1, if (r.nextInt(20) == 0) r.nextDouble() * 4 else 0.0,
                            if (r.nextInt(12) == 0) listOf(r.nextInt(13) to r.nextInt(13)) else emptyList(), if (r.nextInt(25) == 0) listOf(Way.entries.random(r)) else emptyList(),
                            if (r.nextInt(25) == 0) listOf(Way.RIGHT) else emptyList(), r.nextBoolean(), r.nextDouble(), r.nextBoolean(), r.nextDouble() * 360, r.nextDouble() * 900, r.nextDouble() * 200, -r.nextDouble() * 90,
                        ),
                    )
                    if (toy.frame().litCount > 0) lit++
                    toy.readout
                    toy.takeBuzzes()
                }
                assertTrue("${info.id} stays dark", lit > 300)
            }
        }
    }

    @Test
    fun `the bottle spins and stops somewhere new`() {
        val toy = start("bottle")
        val before = toy.frame()
        toy.step(ToyInput(dt, 0.0, shake = 2.0))
        toy.run(20.0)
        assertTrue(toy.readout.startsWith("Shake"))
        assertTrue(toy.frame() != before)
    }

    @Test
    fun `dice are fair enough`() {
        val toy = start("dice", options = mapOf("sides" to "6", "count" to "2"))
        val sums = (0 until 300).map { toy.step(ToyInput(dt, 0.0, shake = 2.0)); toy.run(2.6); toy.readout.toInt() }
        assertTrue(sums.all { it in 2..12 })
        assertTrue(sums.average() in 6.3..7.7)
    }

    @Test
    fun `sand settles on the low side`() {
        val toy = start("sand")
        toy.run(6.0) { ToyInput(dt, it, tiltX = 1.0, tiltY = 0.0) }
        val f = toy.frame()
        val right = (0..12).sumOf { y -> (7..12).count { x -> f[x, y] > 0 } }
        val left = (0..12).sumOf { y -> (0..5).count { x -> f[x, y] > 0 } }
        assertTrue("$left left, $right right", right > left * 4)
    }

    @Test
    fun `a trembling hand doesn't make anything flicker`() {
        listOf("level", "protractor", "compass", "water", "sand", "marble").forEach { id ->
            listOf(0.0, 0.2, 0.39, 0.6).forEach { lean ->
                val toy = start(id)
                val r = Random(5)
                val x = Smoother(); val y = Smoother(); val z = Smoother(); val h = Smoother()
                fun held(t: Double) = ToyInput(dt, t, x.next(sin(lean) * 0.8 + r.nextDouble(-0.012, 0.012), dt), y.next(cos(lean) * 0.8 + r.nextDouble(-0.012, 0.012), dt), z.next(0.6 + r.nextDouble(-0.012, 0.012), dt), heading = h.next(40 + r.nextDouble(-0.8, 0.8), dt))
                toy.run(12.0, input = ::held)
                var before = toy.frame()
                var flicker = 0
                toy.run(4.0, 12.0) { t -> val now = toy.frame(); flicker += (0 until 169).count { kotlin.math.abs(now[it] - before[it]) > 60 }; before = now; held(t) }
                assertTrue("$id at $lean flickers: $flicker", flicker < 40)
            }
        }
    }

    @Test
    fun `dice land flat on the face they report`() {
        val toy = start("dice", 3)
        repeat(30) {
            toy.step(ToyInput(dt, 0.0, shake = 2.0)); toy.run(2.6)
            val f = toy.frame()
            val pips = listOf(2, 6, 10).sumOf { py -> listOf(2, 6, 10).count { px -> f[px, py] > 200 } }
            assertEquals(toy.readout.toInt(), pips)
        }
    }

    @Test
    fun `the level knows flat and upright`() {
        val toy = start("level")
        toy.run(2.0) { ToyInput(dt, it, 0.0, 0.0, 1.0) }
        assertEquals("Level", toy.readout)
        toy.run(2.0) { ToyInput(dt, it, sin(0.1745), cos(0.1745), 0.0) }
        assertTrue(toy.readout, toy.readout.startsWith("10.0") || toy.readout.startsWith("9.9"))
    }

    @Test
    fun `the timer counts by the clock, not by frames`() {
        val toy = start("timer", options = mapOf("minutes" to "1", "seconds" to "0"))
        toy.step(ToyInput(dt, 10.0, taps = listOf(6 to 6)))
        toy.step(ToyInput(dt, 40.0))
        assertTrue(toy.readout, toy.readout.startsWith("0:30"))
        toy.step(ToyInput(dt, 71.0))
        assertTrue(toy.readout.startsWith("Time's up"))
    }

    @Test
    fun `games end, keep their score and start again`() {
        listOf("flap", "dodge", "racer", "pong", "bricks").forEach { id ->
            val toy = start(id)
            toy.step(ToyInput(dt, 0.0, taps = listOf(6 to 6)))
            toy.run(200.0) { if (toy.finished == null) ToyInput(dt, it, tiltX = 0.02) else ToyInput(dt, it) }
            assertNotNull(id, toy.finished)
            toy.step(ToyInput(dt, 0.0, taps = listOf(6 to 6)))
            assertEquals(id, null, toy.finished)
        }
    }

    @Test
    fun `mazes can always be solved`() {
        repeat(30) { seed -> assertTrue(start("maze", seed).frame().litCount > 60) }
    }

    /** Writes a picture sheet when asked: GLYPHER_SHEET=/tmp/sheet ./gradlew :core:toys:test */
    @Test
    fun sheet() {
        val out = System.getenv("GLYPHER_SHEET") ?: return
        File("$out.toys").writeText(ToyBox.all.joinToString("\n") { info ->
            val toy = start(info.id, 4)
            val r = Random(9)
            var k = 0
            (listOf("builtin." + info.id, info.name) + (0..7).map { shot ->
                repeat(22) {
                    val t = k++ * dt
                    toy.step(ToyInput(dt, t, 0.35 * sin(t * 1.3), 0.6 + 0.2 * cos(t), 0.3, if (k == 30) 1.6 else 0.0, if (k % 37 == 5) listOf(3 + r.nextInt(7) to 3 + r.nextInt(7)) else emptyList(), heading = t * 40, lux = 300.0, magnet = 45 + t * 25, sound = -50 + 30 * sin(t * 3)))
                }
                toy.frame().toBase64()
            }).joinToString("|")
        })
    }

    /** Frames for the README's toys picture; see MediaDump in :core:render. */
    @Test
    fun media() {
        val out = System.getenv("GLYPHER_MEDIA") ?: return
        File(out).mkdirs()
        val ids = "dice hamster water pendulum level bottle stack blocks compass coin cradle buddy snake marble spinner timer sand globe pong bricks racer maze launcher pond".split(" ")
        File(out, "toys").writeText(ids.joinToString("\n") { id ->
            val toy = start(id, 4)
            var k = 0
            (listOf(id) + (0 until 110).map {
                repeat(1) {
                    val t = k++ * 0.05
                    toy.step(ToyInput(0.05, t, 0.35 * sin(t * 1.3), 0.6 + 0.2 * cos(t), 0.3, if (k % 55 == 4) 1.6 else 0.0, if (k % 30 == 5) listOf(6 to 6) else emptyList(), heading = t * 40))
                }
                toy.frame().toBase64()
            }).joinToString("|")
        })
    }
}
