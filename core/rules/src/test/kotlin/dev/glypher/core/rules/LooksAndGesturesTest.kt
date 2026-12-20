package dev.glypher.core.rules

import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.LookVariant
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.Shuffle
import dev.glypher.core.model.WhileContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class LooksAndGesturesTest {
    private val engine = RuleEngine(sceneCycleMs = { if (it == "long") 4_000 else 1_000 })

    @Test
    fun `shuffled looks never repeat back to back and all get a turn`() {
        for (n in 2..9) for (key in listOf("a", "idle", "rule.x")) {
            val ids = List(n) { "s$it" }
            val run = (-50L..2_000L).map { LookPicker.pick(key, ids, it)!! }
            run.zipWithNext().forEachIndexed { i, (a, b) -> assertNotEquals("n=$n at $i", a, b) }
            // Every full deck deals each look exactly once.
            (0L until 50).forEach { d -> assertEquals(ids.toSet(), (0 until n).map { LookPicker.pick(key, ids, d * n + it) }.toSet()) }
        }
        assertNull(LookPicker.pick("a", emptyList(), 3))
        assertEquals("x", LookPicker.pick("a", listOf("x", "x"), 3))
    }

    @Test
    fun `weekly looks change on Monday`() {
        val mondayNoon = 4L * 1_440 + 720 // 5 January 1970
        assertEquals(LookPicker.slotAt(mondayNoon, Shuffle.WEEKLY), LookPicker.slotAt(mondayNoon + 6 * 1_440, Shuffle.WEEKLY))
        assertNotEquals(LookPicker.slotAt(mondayNoon, Shuffle.WEEKLY), LookPicker.slotAt(mondayNoon - 1_440, Shuffle.WEEKLY))
        assertEquals(15, LookPicker.minutesLeft(60 * 5 + 45, Shuffle.HOURLY))
    }

    @Test
    fun `a new look every time the moment starts, but not while it goes on`() {
        val rule = Rule("r", "Music", WhileContext(ContextKey.MEDIA_PLAYING), RuleAction("a", shuffle = Shuffle(listOf("a", "b", "c"), Shuffle.EVERY_TIME)))
        val profile = Profile("p", "p", null, listOf(rule))
        val on = ContextSnapshot(active = setOf(ContextKey.MEDIA_PLAYING))
        var state = EngineState()
        var now = 0L
        val seen = List(8) {
            val first = engine.evaluate(profile, on, emptyList(), emptySet(), state, now++)
            val second = engine.evaluate(profile, on, emptyList(), emptySet(), first.state, now++)
            assertEquals(first.decision.base?.sceneId, second.decision.base?.sceneId)
            state = engine.evaluate(profile, ContextSnapshot(), emptyList(), emptySet(), second.state, now++).state
            first.decision.base!!.sceneId
        }
        seen.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
        assertEquals(setOf("a", "b", "c"), seen.toSet())
    }

    private val ping = Rule(
        "n", "Ping", OnEvent(EventKey.NOTIFICATION),
        RuleAction(
            "default", duration = DurationPolicy.Loops(1),
            variants = listOf(
                LookVariant(LookVariant.Match.APP, "com.chat", "Chat", "chat"),
                LookVariant(LookVariant.Match.APP, "com.noisy", "Noisy", null),
                LookVariant(LookVariant.Match.PERSON, "Sam", "Sam", "long"),
            ),
        ),
    )

    private fun notify(app: String, person: String? = null) = engine.evaluate(
        Profile("p", "p", null, listOf(ping)), ContextSnapshot(),
        listOf(ContextEvent(EventKey.NOTIFICATION, 0, app, attributes = person?.let { mapOf(ContextEvent.PERSON to it) }.orEmpty())),
        emptySet(), EngineState(), 0,
    )

    @Test
    fun `apps and people get their own look, people first, and muted apps show nothing`() {
        assertEquals("default", notify("com.other").decision.base?.sceneId)
        assertEquals("chat", notify("com.chat", "Alex").decision.base?.sceneId)
        val sam = notify("com.chat", " sam")
        assertEquals("long", sam.decision.base?.sceneId)
        assertEquals(4_000L, sam.state.activations.getValue("n").expiresAt) // lasts as long as Sam's look
        assertNull(notify("com.noisy").decision.base)
    }

    @Test
    fun `a caller has their own look, and ignored callers leave the matrix alone`() {
        val rule = Rule(
            "c", "Call", WhileContext(ContextKey.CALL_RINGING),
            RuleAction("ring", variants = listOf(LookVariant(LookVariant.Match.PERSON, "Sam", "Sam", "heart"), LookVariant(LookVariant.Match.PERSON, "Spam", "Spam", null))),
        )
        fun look(name: String?) = engine.evaluate(
            Profile("p", "p", "idle", listOf(rule)), ContextSnapshot(active = setOf(ContextKey.CALL_RINGING), values = name?.let { mapOf("call.name" to it) }.orEmpty()),
            emptyList(), emptySet(), EngineState(), 0,
        ).decision.base?.sceneId
        assertEquals("ring", look(null))
        assertEquals("heart", look("SAM"))
        assertEquals("idle", look("Spam"))
    }

    @Test
    fun `losing looks repairs an action`() {
        val a = RuleAction("a", enterSceneId = "x", shuffle = Shuffle(listOf("a", "b", "c")), variants = listOf(LookVariant(LookVariant.Match.APP, "p", "P", "x"), LookVariant(LookVariant.Match.APP, "q", "Q", null)))
        val fixed = a.mapScenes { it.takeIf { id -> id != "a" && id != "x" } }!!
        assertEquals("b", fixed.sceneId)
        assertNull(fixed.enterSceneId)
        assertEquals(listOf("b", "c"), fixed.shuffle?.sceneIds)
        assertEquals(listOf("q"), fixed.variants.map { it.value })
        assertNull(RuleAction("a").mapScenes { null })
    }

    private fun motion(ms: IntRange, at: (Float) -> Triple<Float, Float, Float>): List<EventKey> {
        val d = GestureDetector()
        return (ms step 40).flatMap { t -> at(t / 1000f).let { (x, y, z) -> d.sample(t.toLong(), x, y, z) } }
    }

    @Test
    fun `shakes are told apart by direction`() {
        val wave = { t: Float -> 22f * sin(t * 2 * Math.PI.toFloat() * 3.5f) }
        assertEquals(listOf(EventKey.SHAKE_SIDEWAYS), motion(0..1_400) { Triple(wave(it), 2f, 9f) })
        assertEquals(listOf(EventKey.SHAKE_UP_DOWN), motion(0..1_400) { Triple(1f, 5f + wave(it), 7f) })
        assertTrue("walking", motion(0..10_000) { Triple(3f * sin(it * 12), 9.8f + 4f * sin(it * 12), 1f) }.isEmpty())
        assertTrue("one bump", motion(0..3_000) { Triple(if (it in 1f..1.1f) 25f else 0f, 0f, 9.8f) }.isEmpty())
    }

    @Test
    fun `turning the phone over counts once, and only after it settles`() {
        assertEquals(listOf(EventKey.FLIPPED_FACE_DOWN, EventKey.FLIPPED_FACE_UP), motion(0..6_000) { Triple(0f, 0f, if (it in 2f..4f) -9.8f else 9.8f) })
        assertTrue(motion(0..4_000) { Triple(0f, 0f, if (it in 2f..2.2f) -9.8f else 9.8f) }.isEmpty())
    }
}
