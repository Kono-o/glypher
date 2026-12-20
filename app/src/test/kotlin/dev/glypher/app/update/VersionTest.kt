package dev.glypher.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    private fun v(s: String) = Version.parse(s)!!

    @Test
    fun `newer versions sort after older ones`() {
        assertTrue(v("0.0.2") > v("v0.0.1"))
        assertTrue(v("0.0.10") > v("0.0.9"))
        assertTrue(v("0.1.0") > v("0.0.99"))
        assertTrue(v("0.0.1") > v("0.0.1-beta"))
        assertEquals(0, v("v1.2.3").compareTo(v("1.2.3")))
    }

    @Test
    fun `nonsense is not a version`() {
        listOf("", "latest", "1.2", "1.2.3.4", "99999.0.0").forEach { assertNull(it, Version.parse(it)) }
    }
}
