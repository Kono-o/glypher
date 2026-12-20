package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition
import dev.glypher.core.render.Presenter.Phase
import dev.glypher.core.render.Presenter.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresenterTest {
    private val ctx = RenderContext()

    /** A still look that lights one cell. */
    private fun still(id: String, x: Int, y: Int, once: Long? = null) = Scene(
        id, id,
        listOf(Layer("l", "l", FramesSource(listOf(FrameData(MutableFrame().apply { this[x, y] = 255 }.toFrame().toBase64(), (once ?: 1000).toInt())), if (once != null) LoopMode.ONCE else LoopMode.LOOP))),
        cycleMs = once,
    )

    private val scenes = listOf(
        still("clock", 6, 6), still("charging", 2, 6), still("call", 10, 6),
        still("intro", 6, 2, once = 600), still("outro", 6, 10, once = 400),
    ).associateBy { it.id }

    private val idle = Target("idle", "clock", 0)
    private fun charging(since: Long = 0) = Target("rule.charging", "charging", since, enterSceneId = "intro", exitSceneId = "outro", priority = 5)
    private fun call(since: Long) = Target("rule.call", "call", since, priority = 0)

    private class Run(val p: Presenter = Presenter()) {
        fun step(target: Target?, now: Long, active: Set<String> = emptySet(), kind: Transition = Transition.FADE, ms: Long = 400) =
            p.step(target, emptyList(), active, { id -> scenesRef[id] }, now, RenderContext(), kind, ms)
        companion object { lateinit var scenesRef: Map<String, Scene> }
    }

    private fun run() = Run().also { Run.scenesRef = scenes }

    @Test
    fun `first look fades in from dark`() {
        val r = run()
        val start = r.step(idle, 0)
        assertEquals(0, start.frame[6, 6])
        assertEquals(Transition.FADE, start.status.transition)
        val mid = r.step(idle, 200).frame[6, 6]
        assertTrue("half way should be partly lit, was $mid", mid in 1..254)
        assertEquals(255, r.step(idle, 400).frame[6, 6])
        assertNull(r.step(idle, 401).status.transition)
    }

    @Test
    fun `intro plays before the loop, outro after the rule ends`() {
        val r = run()
        r.step(idle, 0, kind = Transition.CUT)
        // Plugged in: intro first.
        val a = r.step(charging(1000), 1000, setOf("rule.charging"), kind = Transition.CUT)
        assertEquals(Phase.ENTER, a.status.phase)
        assertEquals(255, a.frame[6, 2])
        assertEquals(1600L, a.nextWakeAt) // intro is 600 ms long
        val b = r.step(charging(1000), 1600, setOf("rule.charging"), kind = Transition.CUT)
        assertEquals(Phase.MAIN, b.status.phase)
        assertEquals(255, b.frame[2, 6])
        // Unplugged: the rule's context ended, the outro plays, then the clock returns.
        val c = r.step(idle, 5000, emptySet(), kind = Transition.CUT)
        assertEquals(Phase.EXIT, c.status.phase)
        assertEquals("rule.charging", c.status.key)
        val d = r.step(idle, 5400, emptySet(), kind = Transition.CUT)
        assertEquals("idle", d.status.key)
        assertEquals(255, d.frame[6, 6])
    }

    @Test
    fun `something more important skips the outro`() {
        val r = run()
        r.step(charging(0), 0, setOf("rule.charging"), kind = Transition.CUT)
        r.step(charging(0), 700, setOf("rule.charging"), kind = Transition.CUT)
        // A call comes in while charging: charging is still active, just outranked.
        val out = r.step(call(800), 800, setOf("rule.charging", "rule.call"), kind = Transition.CUT)
        assertEquals("rule.call", out.status.key)
        assertEquals(Phase.MAIN, out.status.phase)
    }

    @Test
    fun `a call during the outro interrupts it`() {
        val r = run()
        r.step(charging(0), 0, setOf("rule.charging"), kind = Transition.CUT)
        r.step(charging(0), 700, setOf("rule.charging"), kind = Transition.CUT)
        assertEquals(Phase.EXIT, r.step(idle, 1000, kind = Transition.CUT).status.phase)
        assertEquals("rule.call", r.step(call(1100), 1100, setOf("rule.call"), kind = Transition.CUT).status.key)
    }

    @Test
    fun `context coming back during the outro returns to the loop`() {
        val r = run()
        r.step(charging(0), 0, setOf("rule.charging"), kind = Transition.CUT)
        r.step(charging(0), 700, setOf("rule.charging"), kind = Transition.CUT)
        assertEquals(Phase.EXIT, r.step(idle, 1000, kind = Transition.CUT).status.phase)
        val back = r.step(charging(0), 1100, setOf("rule.charging"), kind = Transition.CUT)
        assertEquals(Phase.MAIN, back.status.phase)
        assertEquals(255, back.frame[2, 6])
    }

    @Test
    fun `switching rules mixes the two looks`() {
        val r = run()
        r.step(idle, 0, kind = Transition.CUT)
        r.step(call(1000), 1000, setOf("rule.call"), kind = Transition.DISSOLVE)
        val mid = r.step(call(1000), 1200, setOf("rule.call"), kind = Transition.DISSOLVE)
        assertEquals(Transition.DISSOLVE, mid.status.transition)
        assertEquals(255, r.step(call(1000), 1400, setOf("rule.call"), kind = Transition.DISSOLVE).frame[10, 6])
    }

    @Test
    fun `a rule's own transition beats the default`() {
        val r = run()
        r.step(idle, 0, kind = Transition.CUT)
        val out = r.step(call(10).copy(transition = Transition.IRIS), 10, setOf("rule.call"), kind = Transition.FADE)
        assertEquals(Transition.IRIS, out.status.transition)
    }

    @Test
    fun `missing scenes go dark instead of failing`() {
        val r = run()
        val out = r.step(Target("x", "does-not-exist", 0), 0)
        assertEquals(Frame.BLANK, out.frame)
    }

    @Test
    fun `every transition stays on the LEDs and ends on the new picture`() {
        val a = Frame.of(IntArray(MatrixSpec.CELLS) { if (MatrixSpec.isLit(it)) 255 else 0 })
        val b = Frame.BLANK
        for (kind in Transitions.CHOICES) {
            for (step in 0..10) {
                val f = Transitions.mix(kind, a, b, step / 10f)
                for (i in 0 until MatrixSpec.CELLS) if (!MatrixSpec.isLit(i)) assertEquals("$kind lit a dead cell", 0, f[i])
            }
            assertEquals(kind.name, b, Transitions.mix(kind, a, b, 1f))
            assertEquals(kind.name, a, Transitions.mix(kind, a, b, 0f))
            if (kind != Transition.CUT) assertNotEquals("$kind should be under way at 0.3", b, Transitions.mix(kind, a, b, 0.3f))
        }
    }

    @Test
    fun `getting the screen back after an interruption skips the intro`() {
        val r = run()
        r.step(charging(0), 0, setOf("rule.charging"), kind = Transition.CUT)
        r.step(charging(0), 700, setOf("rule.charging"), kind = Transition.CUT)
        r.step(call(800), 800, setOf("rule.charging", "rule.call"), kind = Transition.CUT)
        // Call over, still charging: straight back to the loop.
        val back = r.step(charging(5000), 5000, setOf("rule.charging"), kind = Transition.CUT)
        assertEquals(Phase.MAIN, back.status.phase)
        // Unplug and plug in again: a fresh activation gets its intro.
        r.step(idle, 6000, emptySet(), kind = Transition.CUT)
        r.step(idle, 6500, emptySet(), kind = Transition.CUT)
        assertEquals(Phase.ENTER, r.step(charging(7000), 7000, setOf("rule.charging"), kind = Transition.CUT).status.phase)
    }

    @Test
    fun `a hand-over chosen for one pair beats the rule and the default, in that direction only`() {
        val r = run()
        val toCall = call(1000).copy(transition = Transition.IRIS, arrivals = mapOf("idle" to Transition.ZAP))
        r.step(idle, 0, kind = Transition.CUT)
        val there = r.step(toCall, 1000, setOf("rule.call"), kind = Transition.FADE)
        assertEquals(Transition.ZAP, there.status.transition)
        assertEquals("idle", there.status.fromKey)
        assertEquals("rule.call", there.status.key)
        r.step(toCall, 2000, setOf("rule.call"), kind = Transition.FADE)
        assertNull(r.step(toCall, 2001, setOf("rule.call"), kind = Transition.FADE).status.fromKey)
        assertEquals(Transition.FADE, r.step(idle, 3000, kind = Transition.FADE).status.transition)
    }
}
