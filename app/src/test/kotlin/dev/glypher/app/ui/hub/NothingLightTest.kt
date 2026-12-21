package dev.glypher.app.ui.hub

import dev.glypher.data.GlyphVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NothingLightTest {
    @Test
    fun `a sound tells whether it brings its lights`() {
        assertEquals(NothingLight.State.OFF, NothingLight.soundState("content://media/internal/audio/media/32?title=ripple&soundOnly=1"))
        assertEquals(NothingLight.State.ON, NothingLight.soundState("content://media/internal/audio/media/32?title=ripple&soundOnly=0"))
        assertEquals("not something to guess", NothingLight.State.UNKNOWN, NothingLight.soundState("content://media/internal/audio/media/32?title=ripple"))
        assertEquals("silent", NothingLight.State.OFF, NothingLight.soundState(null as String?))
    }

    @Test
    fun `files are named so people know them and no two collide`() {
        assertTrue(GlyphVault.fileName("Cat", "a").startsWith("Cat "))
        assertNotEquals(GlyphVault.fileName("Cat", "a"), GlyphVault.fileName("Cat", "b"))
        assertFalse('/' in GlyphVault.fileName("../a/b", "a"))
        assertTrue(GlyphVault.fileName("🐈", "a").startsWith("Glyph "))
        assertTrue(GlyphVault.isPack("{\"format\": \"glypher-pack\",\"version\":1}"))
        assertFalse(GlyphVault.isPack("{\"format\":\"glypher\"}"))
    }
}
