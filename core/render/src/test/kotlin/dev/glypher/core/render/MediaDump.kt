package dev.glypher.core.render

import dev.glypher.core.model.Transition
import org.junit.Test
import java.io.File
import java.time.ZoneOffset

/**
 * Writes the frames behind the README's pictures when asked, straight from the app's own renderer:
 * `GLYPHER_MEDIA=/tmp/media ./gradlew :core:render:test :core:toys:test --rerun`, then `scripts/make-media.py`.
 */
class MediaDump {
    private val compositor = Compositor()
    private val scenes = BuiltInPresets.scenes.associateBy { it.id.removePrefix("builtin.") }
    private fun look(id: String, at: Long) = compositor.render(
        scenes.getValue(id), at,
        RenderContext(
            values = mapOf("battery.level" to "64", "progress.percent" to "42", "media.title" to "Song", "media.artist" to "Band", "call.name" to "Sam"),
            wallClockMs = 1_797_291_223_957L + at, zone = ZoneOffset.UTC,
        ),
    )

    @Test
    fun dump() {
        val out = System.getenv("GLYPHER_MEDIA") ?: return
        File(out).mkdirs()
        File(out, "montage").writeText(
            MONTAGE.joinToString("\n") { id -> (listOf(id) + (0 until 72).map { look(id, it * 50L).toBase64() }).joinToString("|") },
        )
        File(out, "story").writeText(
            STORY.indices.joinToString("\n") { k ->
                val (caption, id, kind) = STORY[k]
                val (_, next, _) = STORY[(k + 1) % STORY.size]
                val frames = (0 until 44).map { look(id, 500 + it * 50L) } +
                    (1..11).map { Transitions.mix(kind, look(id, 2700 + it * 50L), look(next, it * 45L), it / 11f) }
                (listOf(caption) + frames.map { it.toBase64() }).joinToString("|")
            },
        )
    }

    private companion object {
        val MONTAGE = (
            "clock.flip charging.galaxy call.beloved music.skyline notification.rocket photo.polaroid dnd.sleep airplane.climb " +
                "torch.lighthouse ambient.galaxy timer.glass unlock.key battery.party qr.scan dark.eclipse nav.car " +
                "rec.mic.waves alarm.sunrise earphones.sound progress.van success.trophy notification.invader fun.ghost ambient.fireworks"
            ).split(" ")
        val STORY = listOf(
            Triple("It's 23:33", "clock.flip", Transition.STARDUST),
            Triple("A message lands", "notification.letter", Transition.DISSOLVE),
            Triple("Sam calls", "call.phone.name", Transition.IRIS),
            Triple("You're talking", "incall.waveform", Transition.DISSOLVE),
            Triple("You plug in", "charging.liquid", Transition.ZAP),
            Triple("Music plays", "music.skyline", Transition.DISSOLVE),
            Triple("You take a photo", "photo.polaroid", Transition.DISSOLVE),
        )
    }
}
