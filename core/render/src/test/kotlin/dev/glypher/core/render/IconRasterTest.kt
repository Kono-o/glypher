package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconRasterTest {
    private val size = 96
    private fun paint(colour: (Int, Int) -> Int) = IntArray(size * size) { colour(it % size, it / size) }
    private fun disc(x: Int, y: Int, r: Int) = hypot(x - 47.5, y - 47.5) <= r

    private fun ascii(f: Frame) = f.toAscii()

    @Test fun `a disc fills the round matrix`() {
        val f = IconRaster.frame(IconRaster.fromAlpha(paint { x, y -> if (disc(x, y, 30)) -1 else 0 }))
        assertTrue(ascii(f!!), f.litCount > 115)
    }

    @Test fun `a symmetric mark stays symmetric`() {
        val cross = IconRaster.frame(IconRaster.fromAlpha(paint { x, y -> if ((x in 40..55 && y in 16..79) || (y in 40..55 && x in 16..79)) -1 else 0 }))!!
        for (y in 0..12) for (x in 0..12) {
            assertEquals(cross.toAscii(), cross[x, y], cross[12 - x, y])
            assertEquals(cross.toAscii(), cross[x, y], cross[x, 12 - y])
        }
    }

    @Test fun `a mark on a coloured tile is lifted off it`() {
        val green = 0xFF25D366.toInt()
        val flat = paint { x, y -> if (x !in 8..87 || y !in 8..87) 0 else if (disc(x, y, 22) && !disc(x, y, 10)) -1 else green }
        val f = IconRaster.frame(IconRaster.fromFlat(flat))!!
        assertEquals("the hole in the ring stays dark\n${f.toAscii()}", 0, f[6, 6])
        assertTrue(f.toAscii(), f[6, 1] > 0)
    }

    @Test fun `layers are told apart by colour`() {
        val white = -1
        val background = paint { _, _ -> white }
        val foreground = paint { x, y -> if (!disc(x, y, 30)) 0 else if (disc(x, y, 14)) white else 0xFFEA4335.toInt() }
        val f = IconRaster.frame(IconRaster.fromLayers(foreground, background))!!
        assertEquals(f.toAscii(), 0, f[6, 6])
        assertTrue(f.toAscii(), f[6, 0] > 0)
    }

    @Test fun `nothing to see gives no glyph`() {
        assertNull(IconRaster.frame(IconRaster.fromAlpha(paint { _, _ -> 0 })))
    }

    @Test fun `an arc path fills a circle`() {
        val shape = SvgShape.fill("M12 2a10 10 0 100 20a10 10 0 100-20z", size = 240)
        val area = shape.lit.toDouble()
        assertTrue("$area", kotlin.math.abs(area - Math.PI * 100 * 100) < 400)
    }

    @Test fun `every brand rasters to a clear mark`() {
        BrandIcons.all.forEach { brand ->
            val f = IconRaster.frame(SvgShape.fill(brand.path))!!
            assertTrue("${brand.name} lights ${f.litCount}\n${f.toAscii()}", f.litCount in 25..132)
        }
    }

    @Test fun `print the brand sheet`() {
        BrandIcons.all.forEach { println("= ${it.name}\n${IconRaster.frame(SvgShape.fill(it.path))!!.toAscii()}") }
    }
}
