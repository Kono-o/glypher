package dev.glypher.core.matrix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameTest {

    @Test
    fun `mask is applied when building frames`() {
        val frame = Frame.of(IntArray(MatrixSpec.CELLS) { 255 })
        assertEquals(MatrixSpec.LED_COUNT, frame.litCount)
        assertEquals(0, frame[0, 0])
    }

    @Test
    fun `base64 round trip`() {
        val canvas = MutableFrame()
        canvas.line(0, 6, 12, 6, 200)
        val frame = canvas.toFrame()
        assertEquals(frame, Frame.fromBase64(frame.toBase64()))
    }

    @Test
    fun `rows round trip through ascii`() {
        val rows = listOf(
            "....#####....",
            "..#########..",
            ".###########.",
            ".###########.",
            "#############",
            "#############",
            "#############",
            "#############",
            "#############",
            ".###########.",
            ".###########.",
            "..#########..",
            "....#####....",
        )
        val frame = Frame.fromRows(rows)
        assertEquals(MatrixSpec.LED_COUNT, frame.litCount)
        val ascii = frame.toAscii().lines()
        assertEquals("    #####    ", ascii.first())
    }

    @Test
    fun `flood fill stays inside the LED mask`() {
        val canvas = MutableFrame()
        canvas.floodFill(6, 6, 255)
        assertEquals(MatrixSpec.LED_COUNT, canvas.toFrame().litCount)
    }

    @Test
    fun `font draws a stacked clock inside the circle`() {
        val canvas = MutableFrame()
        PixelFont.TINY_3X5.draw(canvas, "12", 3, 1)
        PixelFont.TINY_3X5.draw(canvas, "34", 3, 7)
        val frame = canvas.toFrame()
        // Nothing was clipped by the round mask: every drawn pixel survived.
        var drawn = 0
        for (y in 0 until 13) for (x in 0 until 13) if (canvas[x, y] > 0) drawn++
        assertEquals(drawn, frame.litCount)
        assertTrue(drawn > 20)
        assertEquals(7, PixelFont.TINY_3X5.measure("12"))
    }
}
