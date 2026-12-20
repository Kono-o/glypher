package dev.glypher.core.render

import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.SceneCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitTest {
    @Test
    fun `every picture really moves and stays readable`() {
        PortraitPresets.scenes.forEach { s ->
            val frames = (s.layers.single().source as FramesSource).frames
            assertTrue("${s.name} has only ${frames.distinctBy { it.pixels }.size} different frames", frames.distinctBy { it.pixels }.size >= 4)
            assertTrue("${s.name} is too nervous", frames.all { it.durationMs >= 60 })
        }
    }

    @Test
    fun `every picture stands on a shelf`() {
        assertEquals(PortraitPresets.shelves.toSet(), PortraitPresets.scenes.map { PortraitPresets.shelfOf(it) }.toSet())
        assertTrue(PortraitPresets.scenes.all { it.category == SceneCategory.PORTRAIT })
    }
}
