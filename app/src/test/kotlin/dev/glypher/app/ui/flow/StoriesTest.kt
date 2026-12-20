package dev.glypher.app.ui.flow

import dev.glypher.app.ui.CustomEvent
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.GlyphEvent
import dev.glypher.app.ui.TriggerCatalog
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Shuffle
import dev.glypher.core.model.Transition
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.StampIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoriesTest {
    private val profile = BuiltInPresets.defaultProfile

    @Test
    fun `stories only mention real events, once each, and every event is somewhere`() {
        val ids = profile.rules.map { it.id } + Profile.IDLE_KEY
        Stories.ALL.forEach { s ->
            assertEquals(s.title, s.stops.size, s.stops.map { it.key }.toSet().size)
            assertEquals(s.title, s.stops.size, s.stops.map { it.col to it.row }.toSet().size)
            s.stops.forEach { assertTrue("${s.title}: ${it.key}", it.key in ids && it.col in 0 until Stories.COLUMNS) }
            s.links.forEach { (a, b) -> assertTrue("${s.title}: $a > $b", s.stops.any { it.key == a } && s.stops.any { it.key == b }) }
        }
        val shown = Stories.ALL.flatMap { it.stops }.map { it.key } + Stories.rest(profile).map { it.id }
        assertTrue(shown.containsAll(ids))
    }

    @Test
    fun `an effect for a pair beats the end effect, which beats the start effect`() {
        val charging = "builtin.rule.charging"
        val full = "builtin.rule.battery.full"
        assertEquals(Transition.FADE, Stories.effect(profile, charging, full, Transition.FADE))
        val starts = profile.copy(rules = profile.rules.map { if (it.id == full) it.copy(action = it.action.copy(transition = Transition.IRIS)) else it })
        assertEquals(Transition.IRIS, Stories.effect(starts, charging, full, Transition.FADE))
        val ends = starts.copy(rules = starts.rules.map { if (it.id == charging) it.copy(action = it.action.copy(exitTransition = Transition.MELT)) else it })
        assertEquals(Transition.MELT, Stories.effect(ends, charging, full, Transition.FADE))
        assertEquals(Transition.ZAP, Stories.effect(ends.withRoute(charging, full, Transition.ZAP), charging, full, Transition.FADE))
    }

    @Test
    fun `every built-in event has its rule and every trigger its glyph and icon`() {
        GlyphContext.entries.filter { it.ruleId != null }.forEach { assertNotNull(it.name, profile.rules.firstOrNull { r -> r.id == it.ruleId && r.trigger == it.trigger }) }
        val glyphs = BuiltInPresets.scenes.map { it.id }.toSet()
        TriggerCatalog.kinds.forEach { k ->
            assertTrue("${k.title}: ${k.glyph}", k.glyph in glyphs)
            assertTrue("${k.title}: ${k.icon}", StampIcons.icons.any { it.name == k.icon })
        }
    }

    @Test
    fun `a new rule becomes a event of its own and can shuffle glyphs`() {
        val rule = CustomEvent.create(TriggerCatalog.kinds.first())
        val p = profile.copy(rules = listOf(rule) + profile.rules)
        val event = GlyphEvent.of(p, rule)!!
        assertTrue(event.custom)
        val shuffled = event.setShuffle(p, Shuffle(listOf("x", "y")))
        assertEquals("x", event.sceneId(shuffled))
        assertEquals(listOf("x", "y"), event.shuffle(shuffled)?.sceneIds)
        assertEquals(p.rules.drop(1), shuffled.rules.drop(1))
    }
}
