package dev.glypher.core.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursTest {
    private val night = QuietHours(from = 23 * 60, to = 7 * 60)

    @Test fun `a night runs over midnight`() {
        assertTrue(night.covers(23 * 60))
        assertTrue(night.covers(0))
        assertTrue(night.covers(7 * 60 - 1))
        assertFalse(night.covers(7 * 60))
        assertFalse(night.covers(22 * 60 + 59))
    }

    @Test fun `knows when to look again`() {
        assertEquals(1, night.minutesUntilChange(22 * 60 + 59))
        assertEquals(8 * 60, night.minutesUntilChange(23 * 60))
        assertEquals(16 * 60, night.minutesUntilChange(7 * 60))
    }

    @Test fun `the same start and end is never quiet`() {
        assertFalse(QuietHours(60, 60).covers(60))
        assertNull(QuietHours(60, 60).minutesUntilChange(60))
    }
}
