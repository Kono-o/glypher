package dev.glypher.core.matrix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FontsTest {
    @Test
    fun `every font has its own id and draws digits inside the matrix`() {
        val ids = PixelFont.ALL.map { it.id }
        assertEquals("duplicate font ids", ids.size, ids.toSet().size)
        for (font in PixelFont.ALL) {
            val canvas = MutableFrame()
            font.draw(canvas, "1", (MatrixSpec.SIZE - font.measure("1")) / 2, (MatrixSpec.SIZE - font.height) / 2)
            assertTrue("${font.id} drew nothing", canvas.toFrame().let { fr -> (0 until MatrixSpec.CELLS).any { fr[it] > 0 } })
            assertTrue("${font.id} is ${font.height} tall", font.height in 3..11)
        }
    }

    @Test
    fun `letters come out of the fonts that have them`() {
        for (font in PixelFont.ALL.filterNot { it.digitsOnly }) {
            assertTrue(font.id, font.measure("Ag") > 0)
            val canvas = MutableFrame()
            font.draw(canvas, "A", 0, 2)
            assertTrue("${font.id} has no A", canvas.toFrame().let { fr -> (0 until MatrixSpec.CELLS).any { fr[it] > 0 } })
        }
    }

    @Test
    fun `smooth fonts light some LEDs dimmer than full`() {
        val canvas = MutableFrame()
        PixelFont.byId("smooth-serif").draw(canvas, "O", 2, 2)
        val f = canvas.toFrame()
        assertTrue((0 until MatrixSpec.CELLS).any { f[it] in 1..254 })
    }
}
