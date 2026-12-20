package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LayerEffect
import dev.glypher.core.model.LayerTransition
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayersTest {
    private val c = Compositor()
    private val ctx = RenderContext(wallClockMs = 1_797_291_223_957L, zone = java.time.ZoneOffset.UTC, values = mapOf("battery.level" to "64", "progress.percent" to "42"))
    private val icon = Layer("i", "i", FramesSource(listOf(FrameData(Art.BLUETOOTH.toBase64(), 1000))))

    @Test
    fun `layers come in and go out`() {
        val s = Scene("s", "s", listOf(icon.copy(enter = LayerTransition(Transition.FADE, 400), exit = LayerTransition(Transition.WIPE_DOWN, 400))), cycleMs = 2_000)
        assertEquals(0, c.render(s, 0, ctx).litCount)
        assertEquals(Art.BLUETOOTH, c.render(s, 1_000, ctx))
        assertTrue(c.render(s, 1_850, ctx).litCount < Art.BLUETOOTH.litCount)
        // It sleeps while nothing moves and wakes for the way out.
        assertEquals(1_600L, c.nextChangeAt(s, 1_000, ctx))
    }

    @Test
    fun `an enter effect never lights LEDs the layer doesn't have`() {
        Transition.entries.filter { it !in setOf(Transition.STARDUST, Transition.RECHARGE, Transition.GLITCH, Transition.PIXELATE, Transition.ZOOM, Transition.FLIP, Transition.ZAP) && !it.name.startsWith("PUSH") && it != Transition.BOUNCE && it != Transition.MELT }.forEach { k ->
            for (p in 1..9) {
                val f = Transitions.mix(k, Frame.BLANK, Art.BLUETOOTH, p / 10f, glow = false)
                (0 until 169).forEach { assertTrue("$k lights $it", f[it] <= Art.BLUETOOTH[it]) }
            }
        }
    }

    @Test
    fun `still effects let a still layer sleep and moving ones keep it awake`() {
        EffectKind.entries.forEach { k ->
            val next = c.nextChangeAt(Scene("s", "s", listOf(icon.copy(effects = listOf(LayerEffect(k, 1f))))), 0, ctx)
            if (Effects.moves(k)) assertNotNull(k.name, next) else assertNull(k.name, next)
        }
    }

    @Test
    fun `splitting a look into parts doesn't change how it looks`() {
        (listOf(BuiltInPresets.clockAnalog, BuiltInPresets.clock, BuiltInPresets.clockSeconds, BuiltInPresets.progressBar, BuiltInPresets.charging, BuiltInPresets.callActive, BuiltInPresets.callTimer)).forEach { s ->
            val parts = LayerParts.expand(s)
            assertTrue(s.id, parts.layers.size > s.layers.size)
            for (t in listOf(0L, 450L, 1_300L, 5_000L)) assertEquals("${s.id} at $t", c.render(s, t, ctx), c.render(parts, t, ctx))
        }
    }

    @Test
    fun `any layer can become a drawing`() {
        val drawn = LayerParts.rasterize(icon.copy(effects = listOf(LayerEffect(EffectKind.WOBBLE, 1f, 1_000))), 1_000, ctx, c)
        assertTrue((drawn.source as FramesSource).frames.size > 4)
        assertTrue(drawn.effects.isEmpty())
        assertEquals(1_000, (drawn.source as FramesSource).frames.sumOf { it.durationMs }, 90)
    }

    private fun assertEquals(expected: Int, actual: Int, within: Int) = assertTrue("$actual", kotlin.math.abs(expected - actual) <= within)

    @Test
    fun `stretching a look keeps its shape`() {
        val s = BuiltInPresets.scenes.first { it.id == "builtin.earphones.in" }
        val old = SceneTiming.onceLength(s)
        val slow = LayerParts.retime(s, old, old * 2)
        assertEquals(old * 2, SceneTiming.onceLength(slow))
        for (t in listOf(0L, 400L, 900L, 1_500L)) assertEquals(c.render(s, t, ctx), c.render(slow, t * 2, ctx))
    }

    @Test
    fun `clocks follow the 12 and 24 hour setting`() {
        val noonish = ctx.copy(wallClockMs = 1_797_291_223_957L) // 23:33
        listOf("{time:HH:mm}" to "11:33", "{time:H}" to "11", "{time:mm}" to "33").forEach { (t, want) -> assertEquals(want, Templates.resolve(t, noonish.copy(hour24 = false))) }
        assertEquals("23:33", Templates.resolve("{time:HH:mm}", noonish))
        BuiltInPresets.scenes.filter { it.layers.any { l -> (l.source as? WidgetSource)?.kind == WidgetKind.CLOCK_STACKED } }.forEach {
            assertNotEquals(it.id, c.render(it, 7_000, noonish), c.render(it, 7_000, noonish.copy(hour24 = false)))
        }
    }
}
