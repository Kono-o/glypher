package dev.glypher.glyph

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class FakeMatrixDriverTest {

    @Test
    fun `identical frames are sent once per channel`() {
        val driver = FakeMatrixDriver()
        driver.acquire()
        val f = Frame.of(IntArray(MatrixSpec.CELLS) { 200 })
        driver.submit(MatrixChannel.APP, f)
        driver.submit(MatrixChannel.APP, f)
        driver.submit(MatrixChannel.TOY, f)
        assertEquals(2, driver.history.size)
        driver.invalidate()
        driver.submit(MatrixChannel.APP, f)
        assertEquals(3, driver.history.size)
    }

    @Test
    fun `brightness keeps dim pixels lit`() {
        val f = Frame.of(IntArray(MatrixSpec.CELLS) { 2 })
        val dimmed = Brightness.apply(f, 0.1f)
        assertEquals(1, dimmed[6, 6])
        assertEquals(0, Brightness.apply(f, 0f)[6, 6])
        assertEquals(4095, Brightness.toRaw12Bit(Frame.of(IntArray(MatrixSpec.CELLS) { 255 }))[MatrixSpec.index(6, 6)])
    }
}
