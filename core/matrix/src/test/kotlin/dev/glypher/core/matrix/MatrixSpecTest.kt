package dev.glypher.core.matrix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatrixSpecTest {

    @Test
    fun `has 137 LEDs on a 13 x 13 grid`() {
        assertEquals(169, MatrixSpec.CELLS)
        assertEquals(MatrixSpec.LED_COUNT, MatrixSpec.ledIndices.size)
    }

    @Test
    fun `visible index ranges match the documented glyph composer ranges`() {
        // From SebiAi/custom-nothing-glyph-tools "Nothing Phone (4a) Pro indexes".
        val documented = listOf(4..8, 15..23, 27..37, 40..50, 52..116, 118..128, 131..141, 145..153, 160..164)
            .flatMap { it.toList() }
        assertEquals(documented, MatrixSpec.ledIndices.toList())
    }

    @Test
    fun `corners have no LED and the centre does`() {
        assertFalse(MatrixSpec.isLit(0, 0))
        assertFalse(MatrixSpec.isLit(12, 12))
        assertFalse(MatrixSpec.isLit(3, 0))
        assertTrue(MatrixSpec.isLit(4, 0))
        assertTrue(MatrixSpec.isLit(6, 6))
        assertFalse(MatrixSpec.isLit(-1, 6))
    }

    @Test
    fun `ring starts at 12 o'clock and runs clockwise`() {
        val ring = MatrixSpec.ringIndices
        // Topmost centre cell first.
        assertEquals(MatrixSpec.index(6, 0), ring.first())
        // A quarter of the way round we should be on the right-hand side.
        val quarter = ring[ring.size / 4]
        assertTrue("expected right side, got x=${quarter % 13}", quarter % 13 >= 10)
        // Every ring cell is a real LED, and no duplicates.
        assertTrue(ring.all { MatrixSpec.isLit(it) })
        assertEquals(ring.size, ring.toSet().size)
    }
}
