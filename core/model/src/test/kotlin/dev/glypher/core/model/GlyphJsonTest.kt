package dev.glypher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphJsonTest {

    private val scene = Scene(
        id = "charging-ring",
        name = "Charging ring",
        category = SceneCategory.CHARGING,
        layers = listOf(
            Layer("ring", "Ring", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to "{battery.level}"))),
            Layer("pct", "Percent", TextSource("{battery.level}", mode = TextMode.STATIC), blend = BlendMode.ADD),
            Layer("glow", "Glow", GeneratorSource(GeneratorKind.BREATHE, params = mapOf("periodMs" to 2000.0)), opacity = 0.3f),
        ),
    )

    private val profile = Profile(
        id = "default",
        name = "Default",
        idleSceneId = "clock",
        rules = listOf(
            Rule(
                id = "r-call",
                name = "Incoming call",
                trigger = WhileContext(ContextKey.CALL_RINGING),
                action = RuleAction("call-pulse"),
            ),
            Rule(
                id = "r-notif",
                name = "Chat ping",
                trigger = OnEvent(EventKey.NOTIFICATION),
                conditions = AllOf(listOf(FromApp(setOf("com.whatsapp")), Not(ContextIs(ContextKey.DO_NOT_DISTURB)))),
                action = RuleAction("ping", mode = DisplayMode.OVERLAY, duration = DurationPolicy.ForMillis(4000)),
            ),
        ),
    )

    @Test
    fun `glyph file round trips`() {
        val file = GlyphFile(scenes = listOf(scene), profiles = listOf(profile), meta = GlyphFile.Meta(title = "Test"))
        val text = GlyphJson.encode(file)
        assertTrue(text.contains("\"type\":\"widget\""))
        assertEquals(file, GlyphJson.decode(text))
    }

    @Test
    fun `unknown fields are ignored for forward compatibility`() {
        val text = GlyphJson.encode(GlyphFile(scenes = listOf(scene)))
            .replaceFirst("{", "{\"futureField\":42,")
        assertEquals(listOf(scene), GlyphJson.decode(text).scenes)
    }

    @Test
    fun `newer versions and other devices are rejected`() {
        val newer = GlyphJson.encode(GlyphFile()).replace("\"version\":1", "\"version\":99")
        assertThrows(GlyphFormatException::class.java) { GlyphJson.decode(newer) }
        val phone3 = GlyphJson.json.encodeToString(GlyphFile.serializer(), GlyphFile(device = "23112"))
        assertThrows(GlyphFormatException::class.java) { GlyphJson.decode(phone3) }
        assertThrows(GlyphFormatException::class.java) { GlyphJson.decode("not json") }
    }
}
