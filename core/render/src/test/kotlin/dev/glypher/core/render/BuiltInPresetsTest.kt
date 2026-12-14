package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.WhileContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInPresetsTest {
    private val callFrames = (BuiltInPresets.callActive.layers.single().source as FramesSource).frames
        .map { Frame.fromBase64(it.pixels) }

    @Test
    fun `on-a-call animation stays on the physical LEDs`() {
        callFrames.forEach { frame ->
            for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
                if (frame[x, y] > 0) assertTrue("($x,$y) is off the matrix", MatrixSpec.isLit(x, y))
            }
        }
    }

    @Test
    fun `on-a-call animation keeps the handset and moves the wave front`() {
        assertEquals(4, callFrames.size)
        assertTrue(callFrames.all { it[1, 6] == 255 }) // handset spine in every frame
        assertEquals(0, callFrames[0][7, 6])
        assertEquals(255, callFrames[1][7, 6])
        assertEquals(255, callFrames[3][11, 6])
        assertTrue(callFrames[3][7, 6] in 1..254) // passed arcs fade
    }

    @Test
    fun `call rules ring first then stay while connected`() {
        val rules = BuiltInPresets.defaultProfile.rules
        val ringing = rules.indexOfFirst { (it.trigger as? WhileContext)?.context == ContextKey.CALL_RINGING }
        val active = rules.indexOfFirst { (it.trigger as? WhileContext)?.context == ContextKey.CALL_ACTIVE }
        assertTrue(ringing >= 0 && active == ringing + 1)
        assertEquals(BuiltInPresets.callActive.id, rules[active].action.sceneId)
    }
}
