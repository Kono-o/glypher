package dev.glypher.core.rules

import dev.glypher.core.model.ContextIs
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.FromApp
import dev.glypher.core.model.Not
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.TimeWindow
import dev.glypher.core.model.WhileContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {

    private val engine = RuleEngine(sceneCycleMs = { if (it == "ping") 1_000 else null })

    private val call = Rule("call", "Call", WhileContext(ContextKey.CALL_RINGING), RuleAction("call-scene"))
    private val camera = Rule("camera", "Camera", WhileContext(ContextKey.CAMERA_IN_USE), RuleAction("camera-scene"))
    private val charging = Rule("charging", "Charging", WhileContext(ContextKey.CHARGING), RuleAction("charge-scene"))
    private val notif = Rule(
        "notif", "Chat", OnEvent(EventKey.NOTIFICATION),
        RuleAction("ping", mode = DisplayMode.OVERLAY, duration = DurationPolicy.ForMillis(4_000), cooldownMs = 10_000),
        conditions = FromApp(setOf("chat.app")),
    )
    private val profile = Profile("p", "Default", idleSceneId = "clock", rules = listOf(call, camera, notif, charging))

    private fun eval(
        snapshot: ContextSnapshot,
        now: Long,
        state: EngineState = EngineState(),
        events: List<ContextEvent> = emptyList(),
        dismissed: Set<String> = emptySet(),
        p: Profile = profile,
    ) = engine.evaluate(p, snapshot, events, dismissed, state, now)

    @Test
    fun `idle scene shows when nothing is active`() {
        val e = eval(ContextSnapshot(), now = 0)
        assertEquals("clock", e.decision.base?.sceneId)
        assertNull(e.decision.base?.ruleId)
        assertTrue(e.decision.overlays.isEmpty())
    }

    @Test
    fun `highest priority takeover wins`() {
        val e = eval(ContextSnapshot(active = setOf(ContextKey.CHARGING, ContextKey.CALL_RINGING)), now = 0)
        assertEquals("call-scene", e.decision.base?.sceneId)
        val chargingTrace = e.trace.first { it.ruleId == "charging" }
        assertEquals(RuleStatus.ACTIVE_HIDDEN, chargingTrace.status)
    }

    @Test
    fun `when the call ends charging resumes`() {
        val s1 = eval(ContextSnapshot(active = setOf(ContextKey.CHARGING, ContextKey.CALL_RINGING)), now = 0)
        val s2 = eval(ContextSnapshot(active = setOf(ContextKey.CHARGING)), now = 1_000, state = s1.state)
        assertEquals("charge-scene", s2.decision.base?.sceneId)
    }

    @Test
    fun `notification overlay sits on top of charging and expires`() {
        val event = ContextEvent(EventKey.NOTIFICATION, at = 100, sourcePackage = "chat.app")
        val charging = ContextSnapshot(active = setOf(ContextKey.CHARGING))
        val e1 = eval(charging, now = 100, events = listOf(event))
        assertEquals("charge-scene", e1.decision.base?.sceneId)
        assertEquals(listOf("ping"), e1.decision.overlays.map { it.sceneId })

        val e2 = eval(charging, now = 4_200, state = e1.state)
        assertTrue(e2.decision.overlays.isEmpty())
    }

    @Test
    fun `overlay below a higher priority takeover is hidden`() {
        val event = ContextEvent(EventKey.NOTIFICATION, at = 0, sourcePackage = "chat.app")
        val e = eval(ContextSnapshot(active = setOf(ContextKey.CALL_RINGING)), now = 0, events = listOf(event))
        assertEquals("call-scene", e.decision.base?.sceneId)
        assertTrue(e.decision.overlays.isEmpty())
        assertEquals(RuleStatus.ACTIVE_HIDDEN, e.trace.first { it.ruleId == "notif" }.status)
    }

    @Test
    fun `events from other apps do not match`() {
        val event = ContextEvent(EventKey.NOTIFICATION, at = 0, sourcePackage = "mail.app")
        val e = eval(ContextSnapshot(), now = 0, events = listOf(event))
        assertTrue(e.decision.overlays.isEmpty())
    }

    @Test
    fun `cooldown suppresses repeat events`() {
        val ev = { t: Long -> ContextEvent(EventKey.NOTIFICATION, at = t, sourcePackage = "chat.app") }
        val e1 = eval(ContextSnapshot(), now = 0, events = listOf(ev(0)))
        val e2 = eval(ContextSnapshot(), now = 4_000, state = e1.state) // expired, cooldown starts
        assertTrue(e2.decision.overlays.isEmpty())
        val e3 = eval(ContextSnapshot(), now = 5_000, state = e2.state, events = listOf(ev(5_000)))
        assertTrue(e3.decision.overlays.isEmpty())
        assertEquals(RuleStatus.COOLDOWN, e3.trace.first { it.ruleId == "notif" }.status)
        val e4 = eval(ContextSnapshot(), now = 15_000, state = e3.state, events = listOf(ev(15_000)))
        assertEquals(listOf("ping"), e4.decision.overlays.map { it.sceneId })
    }

    @Test
    fun `until dismissed lasts until the notification is removed`() {
        val sticky = notif.copy(action = notif.action.copy(duration = DurationPolicy.UntilDismissed, cooldownMs = 0))
        val p = profile.copy(rules = listOf(sticky))
        val event = ContextEvent(EventKey.NOTIFICATION, at = 0, sourcePackage = "chat.app", dismissKey = "n1")
        val e1 = eval(ContextSnapshot(), now = 0, events = listOf(event), p = p)
        val e2 = eval(ContextSnapshot(), now = 600_000, state = e1.state, p = p)
        assertEquals(1, e2.decision.overlays.size)
        val e3 = eval(ContextSnapshot(), now = 600_001, state = e2.state, dismissed = setOf("n1"), p = p)
        assertTrue(e3.decision.overlays.isEmpty())
    }

    @Test
    fun `min display holds a level rule briefly after its context ends`() {
        val held = camera.copy(action = camera.action.copy(minDisplayMs = 2_000))
        val p = profile.copy(rules = listOf(held))
        val e1 = eval(ContextSnapshot(active = setOf(ContextKey.CAMERA_IN_USE)), now = 0, p = p)
        val e2 = eval(ContextSnapshot(), now = 500, state = e1.state, p = p)
        assertEquals("camera-scene", e2.decision.base?.sceneId)
        val e3 = eval(ContextSnapshot(), now = 2_500, state = e2.state, p = p)
        assertEquals("clock", e3.decision.base?.sceneId)
    }

    @Test
    fun `animation start time is stable across evaluations`() {
        val snap = ContextSnapshot(active = setOf(ContextKey.CHARGING))
        val e1 = eval(snap, now = 1_000)
        val e2 = eval(snap, now = 9_000, state = e1.state)
        assertEquals(1_000L, e2.decision.base?.since)
    }

    @Test
    fun `conditions combine and time windows wrap midnight`() {
        assertTrue(RuleEngine.inWindow(30, 23 * 60, 7 * 60))
        assertTrue(RuleEngine.inWindow(23 * 60 + 5, 23 * 60, 7 * 60))
        assertFalse(RuleEngine.inWindow(12 * 60, 23 * 60, 7 * 60))
        val night = charging.copy(conditions = Not(TimeWindow(7 * 60, 23 * 60)))
        val p = profile.copy(rules = listOf(night))
        val day = eval(ContextSnapshot(active = setOf(ContextKey.CHARGING), minuteOfDay = 12 * 60), now = 0, p = p)
        assertEquals("clock", day.decision.base?.sceneId)
        val nightEval = eval(ContextSnapshot(active = setOf(ContextKey.CHARGING), minuteOfDay = 1 * 60), now = 0, p = p)
        assertEquals("charge-scene", nightEval.decision.base?.sceneId)
        assertTrue(RuleEngine.conditionsHold(ContextIs(ContextKey.DO_NOT_DISTURB, active = false), ContextSnapshot(), null))
    }

    @Test
    fun `disabled rules are skipped and no idle scene means off`() {
        val p = Profile("p", "Off when idle", idleSceneId = null, rules = listOf(call.copy(enabled = false)))
        val e = eval(ContextSnapshot(active = setOf(ContextKey.CALL_RINGING)), now = 0, p = p)
        assertTrue(e.decision.isOff)
        assertEquals(RuleStatus.DISABLED, e.trace.single().status)
    }
}
