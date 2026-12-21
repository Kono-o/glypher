package dev.glypher.core.rules

import dev.glypher.core.model.AppEvent
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppPack
import dev.glypher.core.model.AppTimer
import dev.glypher.core.model.AppValue
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.withApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDeskTest {
    private val fit = "com.example.fit"
    private val pack = AppPack(
        name = "Fit",
        events = listOf(
            AppEvent("set_done", glyph = "builtin.x"), AppEvent("rest_over", glyph = "builtin.x"),
            AppEvent("resting", kind = AppEvent.Kind.STATE, glyph = "builtin.x", maxMinutes = 10, endsWith = "rest", then = "rest_over"),
        ),
        values = listOf(AppValue("reps", kind = AppValue.Kind.NUMBER), AppValue("rest", kind = AppValue.Kind.TIMER), AppValue("song")),
    )
    private var t = 1_000_000L
    private var states = emptySet<String>()
    private var values = emptyMap<String, String>()
    private val moments = ArrayList<String>()
    private fun desk() = AppDesk({ if (it == fit) pack else null }, { t }, { s, v -> states = s; values = v }, { _, m -> moments += m })

    @Test
    fun `a state goes on until it is stopped, and values keep their last text`() {
        val d = desk()
        assertEquals(AppReply.OK, d.start(fit, "resting", mapOf("reps" to "12.0")))
        assertEquals(setOf("$fit/resting"), states)
        assertEquals("12", values["app.$fit.reps"])
        assertEquals(AppReply.OK, d.stop(fit, "resting"))
        assertEquals(emptySet<String>(), states)
        assertEquals("12", values["app.$fit.reps"])
        // Cleared is not the same as empty: a glyph's fallback shows again.
        d.update(fit, mapOf("reps" to ""))
        assertFalse("app.$fit.reps" in values)
    }

    @Test
    fun `a forgotten state ends at its limit without a moment`() {
        val d = desk()
        d.start(fit, "resting")
        assertEquals(t + 600_000, d.sweep())
        t += 600_000
        assertNull(d.sweep())
        assertTrue(states.isEmpty() && moments.isEmpty())
    }

    @Test
    fun `a timer running out ends the state and plays what follows`() {
        val d = desk()
        d.start(fit, "resting", mapOf("rest" to AppTimer.until(t, t + 90_000)))
        assertEquals(t + 90_000, d.sweep())
        // Fifteen seconds more.
        d.update(fit, mapOf("rest" to AppTimer.until(t, t + 105_000)))
        t += 90_000
        assertEquals(t + 15_000, d.sweep())
        t += 15_000
        d.sweep()
        assertEquals(listOf("rest_over"), moments)
        assertTrue(states.isEmpty())
    }

    @Test
    fun `mistakes are named and change nothing`() {
        val d = desk()
        assertEquals(AppReply.NO_PACK, d.moment("com.other", "x"))
        assertEquals(AppReply.UNKNOWN_EVENT, d.moment(fit, "nope"))
        assertEquals(AppReply.WRONG_KIND, d.start(fit, "set_done"))
        assertEquals(AppReply.WRONG_KIND, d.moment(fit, "resting"))
        assertEquals(AppReply.UNKNOWN_VALUE, d.update(fit, mapOf("nope" to "1")))
        assertEquals(AppReply.BAD_VALUE, d.moment(fit, "set_done", mapOf("reps" to "many")))
        assertEquals(AppReply.BAD_VALUE, d.update(fit, mapOf("rest" to "until:9:3")))
        assertTrue(moments.isEmpty() && states.isEmpty() && values.isEmpty())
    }

    @Test
    fun `too many calls are refused, stopping never is, and it recovers`() {
        val d = desk()
        d.start(fit, "resting")
        val replies = (1..60).map { d.update(fit, mapOf("reps" to "$it")) }
        assertEquals(AppReply.SLOW_DOWN, replies.last())
        assertEquals(AppReply.OK, d.stop(fit, "resting"))
        t += 1_000
        assertEquals(AppReply.OK, d.update(fit, mapOf("reps" to "1")))
    }

    @Test
    fun `it all comes back after a restart`() {
        val a = desk()
        a.start(fit, "resting", mapOf("rest" to AppTimer.until(t, t + 90_000), "song" to "tab\there"))
        val saved = a.save()
        states = emptySet(); values = emptyMap()
        desk().load(saved)
        assertEquals(setOf("$fit/resting"), states)
        assertEquals("tabhere", values["app.$fit.song"])
        t += 10 * 60_000
        desk().load(saved)
        assertTrue(states.isEmpty())
        assertTrue("slept through it", moments.isEmpty())
    }

    @Test
    fun `app rules run in the engine like any other, under calls`() {
        val call = Rule("call", "Call", WhileContext(ContextKey.CALL_RINGING), RuleAction("ring"))
        val profile = Profile("p", "p", "clock", listOf(call)).withApp(fit, null, pack)
        assertEquals("call", profile.rules.first().id)
        val engine = RuleEngine()
        fun show(s: ContextSnapshot, st: EngineState = EngineState(), vararg e: ContextEvent) = engine.evaluate(profile, s, e.toList(), emptySet(), st, 0)
        val on = ContextSnapshot(apps = setOf("$fit/resting"))
        assertEquals(AppIds.rule(fit, "resting"), show(on).decision.base?.ruleId)
        assertNull(show(ContextSnapshot(apps = setOf("com.other/resting"))).decision.base?.ruleId)
        assertEquals("call", show(on.copy(active = setOf(ContextKey.CALL_RINGING))).decision.base?.ruleId)
        val moment = ContextEvent(EventKey.CUSTOM, 0, fit, attributes = mapOf(ContextEvent.MOMENT to "set_done"))
        assertEquals(AppIds.rule(fit, "set_done"), show(on, EngineState(), moment).decision.base?.ruleId)
        assertNull(show(ContextSnapshot(), EngineState(), moment.copy(sourcePackage = "com.other")).decision.base?.ruleId)
    }

    @Test
    fun `an app update keeps what the user changed`() {
        val first = Profile("p", "p", "clock").withApp(fit, null, pack)
        val id = AppIds.rule(fit, "set_done")
        val edited = first.copy(rules = first.rules.map { if (it.id == id) it.copy(action = it.action.copy(sceneId = "user.mine")) else it }).withRoute("idle", id, Transition.ZAP)
        val newer = pack.copy(events = pack.events.map { it.copy(glyph = "builtin.y") } + AppEvent("fresh", glyph = "builtin.x") - pack.events.map { it.copy(glyph = "builtin.y") }.last())
        val after = edited.withApp(fit, pack, newer)
        assertEquals("user.mine", after.rules.first { it.id == id }.action.sceneId)
        assertEquals("builtin.y", after.rules.first { it.id == AppIds.rule(fit, "rest_over") }.action.sceneId)
        assertTrue(after.rules.any { it.id == AppIds.rule(fit, "fresh") })
        assertFalse(after.rules.any { it.id == AppIds.rule(fit, "resting") })
        val gone = after.withApp(fit, newer, null)
        assertTrue(gone.rules.isEmpty() && gone.routes.isEmpty())
    }

    @Test
    fun `an app update brings the app's new order, unless the user moved things`() {
        fun state(id: String) = AppEvent(id, kind = AppEvent.Kind.STATE, glyph = "builtin.x")
        fun Profile.order() = rules.map { it.id.substringAfterLast('.') }
        val old = pack.copy(events = listOf(AppEvent("ping", glyph = "builtin.x"), state("training"), state("resting")))
        val new = pack.copy(events = listOf(AppEvent("ping", glyph = "builtin.x"), state("resting"), state("paused"), state("training")))
        val note = Rule("note", "Note", dev.glypher.core.model.OnEvent(EventKey.NOTIFICATION), RuleAction("n"))
        val dock = Rule("dock", "Dock", WhileContext(ContextKey.CHARGING), RuleAction("d"))
        val first = Profile("p", "p", "clock", listOf(note, dock)).withApp(fit, null, old)
        assertEquals(listOf("ping", "note", "training", "resting", "dock"), first.order())
        assertEquals(listOf("ping", "note", "resting", "paused", "training", "dock"), first.withApp(fit, old, new).order())
        val (ping, n, training, resting, d) = first.rules
        val moved = first.copy(rules = listOf(resting, ping, n, d, training)).withApp(fit, old, new).order()
        assertEquals(listOf("resting", "ping", "note", "dock", "training"), moved - "paused")
    }
}
