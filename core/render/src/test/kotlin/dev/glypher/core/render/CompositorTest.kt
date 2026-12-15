package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Rotation
import dev.glypher.core.model.Scene
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.Transform
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class CompositorTest {
    private val compositor = Compositor()
    private val utc = ZoneOffset.UTC
    private fun at(h: Int, m: Int, s: Int = 0) =
        RenderContext(wallClockMs = LocalDateTime.of(2026, 12, 15, h, m, s).toInstant(utc).toEpochMilli(), zone = utc)

    private fun scene(vararg layers: Layer) = Scene("s", "s", layers.toList())

    @Test
    fun `stacked clock renders 12 over 34`() {
        // Compact 3x5 variant, one second into the minute (the roll animation is over by then).
        val scene = Scene("t", "t", listOf(Layer("c", "c", WidgetSource(WidgetKind.CLOCK_STACKED, mapOf("font" to "3x5")))))
        val frame = compositor.render(scene, 0, at(12, 34, 1))
        val expected = listOf(
            "             ",
            "   .#. ###   ",
            "   ##. ..#   ",
            "   .#. ###   ",
            "   .#. #..   ",
            "   ### ###   ",
            "             ",
            "   ### #.#   ",
            "   ..# #.#   ",
            "   .## ###   ",
            "   ..# ..#   ",
            "   ### ..#   ",
            "             ",
        )
        val actual = frame.toAscii().lines()
        for (y in 0 until 13) for (x in 0 until 13) {
            val e = expected[y][x]
            if (e == '#' || e == '.') {
                assertEquals("cell ($x,$y)\n${frame.toAscii()}", e, actual[y][x])
            } else if (MatrixSpec.isLit(x, y)) {
                assertEquals("cell ($x,$y) should be off\n${frame.toAscii()}", '.', actual[y][x])
            }
        }
    }

    @Test
    fun `frames advance by duration and loop`() {
        val a = MutableFrame().apply { this[6, 6] = 255 }.toFrame()
        val b = MutableFrame().apply { this[6, 7] = 255 }.toFrame()
        val src = FramesSource(listOf(FrameData(a.toBase64(), 100), FrameData(b.toBase64(), 200)))
        val s = scene(Layer("f", "f", src))
        assertEquals(a, compositor.render(s, 50, RenderContext()))
        assertEquals(b, compositor.render(s, 150, RenderContext()))
        assertEquals(a, compositor.render(s, 310, RenderContext()))
        assertEquals(100L, compositor.nextChangeAt(s, 50, RenderContext()))
        assertEquals(300L, compositor.nextChangeAt(s, 150, RenderContext()))
        val once = scene(Layer("f", "f", src.copy(loop = LoopMode.ONCE)))
        assertEquals(b, compositor.render(once, 10_000, RenderContext()))
        assertNull(compositor.nextChangeAt(once, 10_000, RenderContext()))
    }

    @Test
    fun `marquee scrolls and schedules its next step`() {
        val s = scene(Layer("t", "t", TextSource("HELLO", mode = TextMode.MARQUEE, speed = 10f)))
        val f0 = compositor.render(s, 0, RenderContext())
        val f1 = compositor.render(s, 100, RenderContext())
        assertNotEquals(f0, f1)
        assertEquals(200L, compositor.nextChangeAt(s, 150, RenderContext()))
    }

    @Test
    fun `progress ring lights about half the ring at 50 percent`() {
        val s = scene(Layer("r", "r", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to "{battery.level}", "dim" to "0"))))
        val frame = compositor.render(s, 0, RenderContext(values = mapOf("battery.level" to "50")))
        val ringSize = MatrixSpec.ringIndices.size
        assertEquals((ringSize + 1) / 2, frame.litCount)
        assertNull(compositor.nextChangeAt(s, 0, RenderContext()))
    }

    @Test
    fun `templates resolve variables, fallbacks and time`() {
        val ctx = at(9, 5).copy(values = mapOf("call.name" to "Sam"))
        assertEquals("Sam", Templates.resolve("{call.name}", ctx))
        assertEquals("CALL", Templates.resolve("{media.title:CALL}", ctx))
        assertEquals("", Templates.resolve("{missing}", ctx))
        assertEquals("09:05", Templates.resolve("{time}", ctx))
        assertEquals("{x}", Templates.resolve("{{x}}", ctx))
    }

    @Test
    fun `rotation and blend modes`() {
        val dot = MutableFrame().apply { this[6, 1] = 255 }.toFrame()
        val src = FramesSource(listOf(FrameData(dot.toBase64())))
        val rotated = compositor.render(scene(Layer("d", "d", src, transform = Transform(rotation = Rotation.R90))), 0, RenderContext())
        assertEquals(255, rotated[11, 6])

        val full = Frame.of(IntArray(MatrixSpec.CELLS) { 200 })
        val sub = compositor.render(
            scene(
                Layer("a", "a", FramesSource(listOf(FrameData(full.toBase64())))),
                Layer("b", "b", src, blend = BlendMode.SUBTRACT),
            ),
            0, RenderContext(),
        )
        assertEquals(0, sub[6, 1])
        assertEquals(200, sub[6, 6])
    }

    @Test
    fun `every built-in scene renders inside the mask`() {
        val ctx = at(23, 59).copy(values = mapOf("battery.level" to "64", "media.title" to "Song", "media.artist" to "Band"))
        BuiltInPresets.scenes.forEach { s ->
            for (t in listOf(0L, 333L, 1_000L)) {
                val f = compositor.render(s, t, ctx)
                assertTrue("${s.id} lit cells outside the mask", f.litCount <= MatrixSpec.LED_COUNT)
            }
        }
        // The default profile only references scenes that exist.
        val ids = BuiltInPresets.scenes.map { it.id }.toSet()
        assertTrue(BuiltInPresets.defaultProfile.rules.all { it.action.sceneId in ids })
    }
}
