package dev.glypher.core.render

import dev.glypher.core.matrix.MatrixSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageRasterTest {
    private val size = 130
    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    private fun picture(f: (Int, Int) -> Int) = IntArray(size * size) { f(it % size, it / size) }
    private val halves = picture { x, _ -> grey(if (x < 65) 40 else 220) }
    private val ramp = picture { x, _ -> grey(x * 255 / size) }

    @Test fun `bold is all or nothing and follows the picture`() {
        val f = ImageRaster.frame(halves, ImageRaster.Style.BOLD)
        assertEquals(f.toAscii(), 0, f[1, 6])
        assertEquals(f.toAscii(), 255, f[11, 6])
        assertTrue(MatrixSpec.ledIndices.all { f[it] == 0 || f[it] == 255 })
    }

    @Test fun `invert swaps light and dark`() {
        val f = ImageRaster.frame(halves, ImageRaster.Style.BOLD, invert = true)
        assertEquals(255, f[1, 6])
        assertEquals(0, f[11, 6])
    }

    @Test fun `shades rise with the picture`() {
        val f = ImageRaster.frame(ramp, ImageRaster.Style.SHADES)
        assertTrue(f.toAscii(), (1..12).all { f[it, 6] >= f[it - 1, 6] })
        assertTrue(f.toAscii(), f[12, 6] > 240 && f[0, 6] < 20)
    }

    @Test fun `dots keep the overall brightness`() {
        val f = ImageRaster.frame(ramp, ImageRaster.Style.DOTS)
        fun lit(columns: IntRange) = columns.sumOf { x -> (0..12).count { y -> f[x, y] > 0 } }
        assertTrue(f.toAscii(), lit(8..12) > lit(0..4) * 3)
        assertTrue(MatrixSpec.ledIndices.all { f[it] == 0 || f[it] == 255 })
    }

    @Test fun `a plain picture stays plain`() {
        assertTrue(ImageRaster.frame(picture { _, _ -> grey(0) }, ImageRaster.Style.SHADES).isBlank)
        assertEquals(137, ImageRaster.frame(picture { _, _ -> grey(255) }, ImageRaster.Style.BOLD).litCount)
    }
}
