package dev.glypher.core.rules

import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.FromWho
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.WhoRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WhoTest {
    private val engine = RuleEngine(sceneCycleMs = { 1_000 })
    private val sam = WhoRule("1", apps = listOf("discord", "whatsapp"), names = listOf("Sam"), messageSceneId = "cat", callSceneId = "run")
    private val base = Profile(
        "p", "p", "clock",
        listOf(
            Rule("ring", "Ring", WhileContext(ContextKey.CALL_RINGING), RuleAction("bell")),
            Rule("alarm", "Alarm", WhileContext(ContextKey.ALARM_RINGING), RuleAction("alarm")),
            Rule("ping", "Ping", OnEvent(EventKey.NOTIFICATION), RuleAction("envelope", duration = DurationPolicy.Loops(3))),
        ),
    )

    private fun message(app: String, person: String?, key: String = "k", extra: Map<String, String> = emptyMap()) =
        ContextEvent(EventKey.NOTIFICATION, 0, app, key, extra + listOfNotNull(person?.let { ContextEvent.PERSON to it }))

    private fun run(who: List<WhoRule>, events: List<ContextEvent>, snapshot: ContextSnapshot = ContextSnapshot(), state: EngineState = EngineState(), now: Long = 0, gone: Set<String> = emptySet()) =
        engine.evaluate(base.copy(who = who).expanded(), snapshot, events, gone, state, now)

    @Test
    fun `names match whole, whatever the case, emoji and punctuation`() {
        fun by(name: String, person: String?, chat: String? = null, title: String? = null) = WhoMatcher.matches(FromWho(names = listOf(name)), "a", person, chat, title)
        assertTrue(by("sam", "Sam 🌸"))
        assertTrue(by("O'Neil", "O’Neil"))
        assertTrue(by("🌸", "🌸"))
        assertTrue(by("मीना", "मीना"))
        assertFalse(by("मीना", "मनी"))
        assertFalse(by("🌸", "Sam"))
        assertFalse(by("Sam", "Sam Lee"))
        assertFalse(by("Sam", "Alex", title = "Sam and friends"))
        assertTrue(by("Book club", "Alex", chat = "Book Club"))
        assertTrue(by("#general", "Alex", chat = "#general (Some server)"))
        // An app that doesn't say who wrote.
        assertTrue(by("sam", null, title = "Sam sent you a message"))
        assertFalse(by("sam", null, title = "Samantha sent you a message"))
    }

    @Test
    fun `an alias tied to an app only counts there`() {
        val who = FromWho(apps = setOf("whatsapp"), names = listOf("Mayank", "lonely mc"), only = mapOf("lonely mc" to setOf("discord")))
        assertTrue(WhoMatcher.matches(who, "whatsapp", "Mayank"))
        assertTrue(WhoMatcher.matches(who, "discord", "lonely mc"))
        assertFalse(WhoMatcher.matches(who, "whatsapp", "lonely mc"))
        assertFalse(WhoMatcher.matches(who, "discord", "Mayank"))
        val rule = WhoRule("3", apps = listOf("whatsapp"), names = listOf("Mayank", "lonely mc"), nameApps = mapOf("lonely mc" to listOf("discord"), "gone" to listOf("x")), messageSceneId = "cat")
        assertEquals(listOf("whatsapp", "discord"), rule.allApps)
    }

    @Test
    fun `words are looked for in the text and an empty list means any`() {
        assertTrue(WhoMatcher.matches(FromWho(words = listOf("urgent", "now")), "a", "Sam", text = "Come NOW!"))
        assertFalse(WhoMatcher.matches(FromWho(words = listOf("urgent")), "a", "Sam", text = "insurgents"))
        assertFalse(WhoMatcher.matches(FromWho(words = listOf("urgent")), "a", "Sam"))
        assertTrue(WhoMatcher.matches(FromWho(apps = setOf("a")), "a"))
        assertFalse(WhoMatcher.matches(FromWho(apps = setOf("a")), null))
    }

    @Test
    fun `a person's message wins over the usual one and does not set both off`() {
        val hit = run(listOf(sam), listOf(message("discord", "Sam")))
        assertEquals("cat", hit.decision.base?.sceneId)
        assertEquals(setOf("who.message.1"), hit.state.activations.keys)
        assertEquals("envelope", run(listOf(sam), listOf(message("telegram", "Sam"))).decision.base?.sceneId)
        assertEquals("envelope", run(listOf(sam), listOf(message("discord", "Alex"))).decision.base?.sceneId)
        assertEquals("envelope", run(listOf(sam.copy(enabled = false)), listOf(message("discord", "Sam"))).decision.base?.sceneId)
    }

    @Test
    fun `it stays until every message is gone`() {
        val sam = sam.copy(stay = true)
        val one = run(listOf(sam), listOf(message("discord", "Sam", "a")))
        val two = run(listOf(sam), listOf(message("whatsapp", "Sam", "b")), state = one.state, now = 10)
        val later = run(listOf(sam), emptyList(), state = two.state, now = 900_000)
        assertEquals("cat", later.decision.base?.sceneId)
        val oneLeft = run(listOf(sam), emptyList(), state = later.state, now = 900_001, gone = setOf("b"))
        assertEquals("cat", oneLeft.decision.base?.sceneId)
        assertEquals("clock", run(listOf(sam), emptyList(), state = oneLeft.state, now = 900_002, gone = setOf("a")).decision.base?.sceneId)
        // Or the picture stays two rounds after the notification animation.
        assertEquals(3_000L, run(listOf(this.sam), listOf(message("discord", "Sam"))).state.activations.getValue("who.message.1").expiresAt)
    }

    @Test
    fun `the notification animation leads into the picture, full screen`() {
        val rule = { w: WhoRule -> base.copy(who = listOf(w)).expanded().rules.first { it.id == "who.message.1" }.action }
        rule(sam).let {
            assertEquals("envelope", it.enterSceneId)
            assertEquals("cat", it.sceneId)
            assertEquals(dev.glypher.core.model.DisplayMode.TAKEOVER, it.mode)
            assertEquals(DurationPolicy.Loops(2), it.duration)
        }
        assertEquals("ping", rule(sam.copy(signalSceneId = "ping")).enterSceneId)
        assertEquals(DurationPolicy.UntilDismissed, rule(sam.copy(stay = true)).duration)
        // Only an animation of their own: it plays like the usual one.
        rule(sam.copy(messageSceneId = null, signalSceneId = "ping")).let {
            assertEquals("ping", it.sceneId)
            assertNull(it.enterSceneId)
            assertEquals(DurationPolicy.Loops(3), it.duration)
        }
    }

    @Test
    fun `what a message says is not kept`() {
        val hit = run(listOf(sam.copy(words = listOf("hi"))), listOf(message("discord", "Sam", extra = mapOf(ContextEvent.TEXT to "hi there", ContextEvent.TITLE to "Sam"))))
        assertEquals(mapOf(ContextEvent.PERSON to "Sam"), hit.state.activations.getValue("who.message.1").event?.attributes)
    }

    @Test
    fun `calls know who and which app`() {
        fun ring(name: String?, app: String?) = run(listOf(sam), emptyList(), ContextSnapshot(active = setOf(ContextKey.CALL_RINGING), values = listOfNotNull(name?.let { "call.name" to it }, app?.let { "call.app" to it }).toMap())).decision.base?.sceneId
        assertEquals("run", ring("Sam", "whatsapp"))
        assertEquals("bell", ring("Sam", "dialer"))
        assertEquals("bell", ring(null, "whatsapp"))
    }

    @Test
    fun `unfinished rules do nothing and order is kept`() {
        assertSame(base, base.expanded())
        val blank = WhoRule("2", messageSceneId = "cat")
        val p = base.copy(who = listOf(blank))
        assertSame(p, p.expanded())
        assertEquals(listOf("who.call.1", "ring", "alarm", "who.message.1", "ping"), base.copy(who = listOf(sam)).expanded().rules.map { it.id })
        assertEquals(2, Profile("q", "q", null, who = listOf(sam)).expanded().rules.size)
        assertTrue(sam.copy(apps = emptyList(), names = emptyList(), words = listOf("x")).let { base.copy(who = listOf(it)).expanded().rules }.none { it.id.startsWith("who.call") })
    }

    // -- CallDesk ------------------------------------------------------------------------------

    private var state = CallDesk.State()
    private val over = ArrayList<String>()
    private val waiting = ArrayList<() -> Unit>()
    private val desk = CallDesk({ state = it }, { answered, name, app -> over += "$answered $name $app" }, { _, run -> waiting += run })
    private fun pause() { waiting.toList().forEach { it() }; waiting.clear() }

    @Test
    fun `an app call rings, is answered under another notification, and ends`() {
        desk.app("r", "whatsapp", "Sam", ringing = true)
        assertEquals(CallDesk.State(ringing = true, name = "Sam", app = "whatsapp"), state)
        desk.gone("r"); desk.app("a", "whatsapp", "Sam", ringing = false); pause()
        assertEquals(emptyList<String>(), over)
        assertTrue(state.active && !state.ringing)
        desk.gone("a"); pause()
        assertEquals(listOf("true Sam whatsapp"), over)
        assertEquals(CallDesk.State(), state)
    }

    @Test
    fun `an app call nobody takes is missed`() {
        desk.app("r", "discord", "Sam", ringing = true); desk.gone("r"); pause()
        assertEquals(listOf("false Sam discord"), over)
    }

    @Test
    fun `phone calls get their name from the phone app`() {
        desk.phone(CallDesk.Phase.RINGING)
        assertNull(state.name)
        desk.phoneCaller("d", "dialer", "Sam")
        assertEquals(CallDesk.State(ringing = true, name = "Sam", app = "dialer"), state)
        desk.phone(CallDesk.Phase.ACTIVE); desk.phone(CallDesk.Phase.IDLE)
        assertEquals(listOf("true Sam dialer"), over)
        assertNull(state.name)
        desk.phoneCaller("d", "dialer", "Sam"); desk.gone("d"); desk.phone(CallDesk.Phase.RINGING)
        assertNull(state.name)
    }
}
