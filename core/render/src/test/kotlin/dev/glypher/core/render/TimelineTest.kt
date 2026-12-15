package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.Ease
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import org.junit.Assert.assertEquals
import org.junit.Test

/** Layer windows, keyframed motion and looping on the scene timeline. */
class TimelineTest {
    private val compositor = Compositor()
    private val ctx = RenderContext()

    /** One lit LED at the centre (6, 6). */
    private val dot: FramesSource = FramesSource(listOf(FrameData(MutableFrame().apply { this[6, 6] = 255 }.toFrame().toBase64(), 1000)))

    private fun render(layer: Layer, t: Long, cycle: Long = 2000): Frame =
        compositor.render(Scene("s", "s", listOf(layer), cycleMs = cycle), t, ctx)

    @Test
    fun `layer only shows inside its window`() {
        val layer = Layer("a", "a", dot, startMs = 500, endMs = 1500)
        assertEquals(0, render(layer, 200)[6, 6])
        assertEquals(255, render(layer, 600)[6, 6])
        assertEquals(0, render(layer, 1600)[6, 6])
        // The timeline loops: 2600 is 600 into the second cycle.
        assertEquals(255, render(layer, 2600)[6, 6])
    }

    @Test
    fun `keyframes move the layer linearly`() {
        val layer = Layer(
            "a", "a", dot, loop = false,
            keyframes = listOf(Keyframe(0, x = -4, ease = Ease.LINEAR), Keyframe(1000, x = 4)),
        )
        assertEquals(255, render(layer, 0)[2, 6])
        assertEquals(255, render(layer, 500)[6, 6])
        assertEquals(255, render(layer, 1000)[10, 6])
        // Not looping: holds the last key.
        assertEquals(255, render(layer, 1800)[10, 6])
    }

    @Test
    fun `looping keyframes repeat while visible`() {
        val layer = Layer(
            "a", "a", dot, loop = true,
            keyframes = listOf(Keyframe(0, x = 0, ease = Ease.LINEAR), Keyframe(400, x = 4)),
        )
        assertEquals(255, render(layer, 200)[8, 6])
        assertEquals(255, render(layer, 600)[8, 6])
    }

    @Test
    fun `hold ease jumps at the next key`() {
        val layer = Layer(
            "a", "a", dot, loop = false,
            keyframes = listOf(Keyframe(0, y = 0, ease = Ease.HOLD), Keyframe(1000, y = 3)),
        )
        assertEquals(255, render(layer, 999)[6, 6])
        assertEquals(255, render(layer, 1000)[6, 9])
    }

    @Test
    fun `opacity keyframes fade the layer`() {
        val layer = Layer(
            "a", "a", dot, loop = false,
            keyframes = listOf(Keyframe(0, opacity = 0f, ease = Ease.LINEAR), Keyframe(1000, opacity = 1f)),
        )
        assertEquals(0, render(layer, 0)[6, 6])
        val mid = render(layer, 500)[6, 6]
        assert(mid in 100..155) { "half way should be about half bright, was $mid" }
        assertEquals(255, render(layer, 1000)[6, 6])
    }

    @Test
    fun `wakes up for a window boundary`() {
        val layer = Layer("a", "a", dot, startMs = 500, endMs = 1500)
        val scene = Scene("s", "s", listOf(layer), cycleMs = 2000)
        val next = compositor.nextChangeAt(scene, 100, ctx)
        assert(next != null && next <= 500) { "expected a wake-up by 500, got $next" }
    }
}
