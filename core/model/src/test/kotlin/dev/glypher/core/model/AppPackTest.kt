package dev.glypher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPackTest {
    private val ring = Scene("ring", "Ring", listOf(
        Layer("a", "a", TextSource("{rest} {reps:0} {repsy} {time:HH}")),
        Layer("b", "b", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to "{rest.left}"))),
    ))
    private val pack = AppPack(name = "Fit", events = listOf(AppEvent("resting", kind = AppEvent.Kind.STATE, glyph = "ring")),
        values = listOf(AppValue("reps"), AppValue("rest", kind = AppValue.Kind.TIMER)), glyphs = listOf(ring))

    @Test
    fun `values get their owner on the way in and lose it on the way out`() {
        val scene = pack.scenes("com.x").single()
        assertEquals("app.com.x.ring", scene.id)
        assertEquals("{app_live.com.x.rest} {app.com.x.reps:0} {repsy} {time:HH}", (scene.layers[0].source as TextSource).template)
        assertEquals("{app_live.com.x.rest.left}", (scene.layers[1].source as WidgetSource).params["value"])
        assertEquals(ring, pack.local("com.x", scene))
    }

    @Test
    fun `round trip, and unknown fields from a later version are skipped`() {
        assertEquals(pack, AppPack.decode(AppPack.encode(pack)))
        assertEquals("A", AppPack.decode("""{"format":"glypher-pack","version":1,"device":"25111p","name":"A","later":1}""").name)
        assertThrows(GlyphFormatException::class.java) { AppPack.decode(AppPack.encode(pack).replace("\"version\":1", "\"version\":2")) }
        assertThrows(GlyphFormatException::class.java) { AppPack.decode("nope") }
        assertThrows(GlyphFormatException::class.java) { AppPack.decode("""{"format":"glypher"}""") }
    }

    @Test
    fun `problems are found`() {
        assertEquals(emptyList<String>(), pack.problems())
        val bad = AppPack(events = listOf(AppEvent("Bad Id", glyph = "gone"), AppEvent("a", glyph = "builtin.x", then = "b"), AppEvent("a", kind = AppEvent.Kind.STATE, glyph = "builtin.x", endsWith = "reps")))
        assertEquals(5, bad.problems().size)
    }

    @Test
    fun `ids tell apps, projects and presets apart`() {
        assertEquals("com.x.y", AppIds.ownerOf("app.com.x.y.ring"))
        assertEquals("com.x.y", AppIds.ownerOfRule("app.rule.com.x.y.set_done"))
        assertNull(AppIds.ownerOf("user.1"))
        assertTrue(AppIds.isReadOnly("app.com.x.ring") && AppIds.isReadOnly("builtin.clock"))
        assertTrue(!AppIds.isReadOnly("app.fit.ring") && !AppIds.isReadOnly("user.1"))
        assertEquals("set_done_2", AppPack.idFor("Set done!", listOf("set_done")))
        assertEquals("item", AppPack.idFor("123", emptyList()))
    }

    @Test
    fun `timers count by themselves`() {
        val t = AppTimer.until(0, 90_000)
        assertEquals("1:30", AppTimer.read(t, null, 0))
        assertEquals("0", AppTimer.read(t, "percent", 0))
        assertEquals("0:01", AppTimer.read(t, null, 89_500))
        assertEquals("0:00", AppTimer.read(t, null, 95_000))
        assertEquals("50", AppTimer.read(t, "left", 45_000))
        assertEquals("100", AppTimer.read(t, "percent", 95_000))
        assertEquals("1:05", AppTimer.read(AppTimer.since(0), null, 65_900))
        assertEquals("0:30", AppTimer.read(AppTimer.paused(30_000, 90_000), null, 1))
        assertTrue(AppTimer.isValid(t) && !AppTimer.isValid("until:5") && !AppTimer.isValid("x"))
        assertNull(AppTimer.endOf(AppTimer.since(4)))
    }
}
