package dev.glypher.core.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArrivalTest {
    @Test
    fun `minutes are found in what delivery apps say`() {
        assertEquals(12, Arrival.minutes("Arriving in 12 mins"))
        assertEquals(20, Arrival.minutes("Your order is on the way · 20-25 min"))
        assertEquals(65, Arrival.minutes("Pick-up in 1 hr 5 min"))
        assertNull(Arrival.minutes("Delivered 5 mins ago"))
        assertNull(Arrival.minutes("Your order has 3 items"))
        assertNull(Arrival.minutes("Order #12 is being prepared"))
    }

    @Test
    fun `the way shrinks as the minutes do, and starts over for the next order`() {
        val a = Arrival()
        assertEquals(4, a.percent("k", 20))
        assertEquals(50, a.percent("k", 10))
        assertEquals(60, a.percent("k", 8))
        assertEquals("a longer wait is the new whole", 4, a.percent("k", 30))
        assertEquals(4, a.percent("other", 8))
        assertEquals(100, a.percent("other", 0))
    }
}
