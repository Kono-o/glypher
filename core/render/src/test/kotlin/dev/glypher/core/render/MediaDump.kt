package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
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

    /** A glyph's frames; one that plays once and goes dark is cut there, so that it starts again. */
    private fun playing(id: String): List<Frame> {
        val frames = (0 until WALL_FRAMES + 60).map { look(id, 300 + it * 70L) }
        val last = frames.indexOfLast { f -> f.toByteArray().count { it.toInt() != 0 } > 4 }
        return frames.take((last + 4).coerceIn(1, frames.size))
    }

    @Test
    fun dump() {
        val out = System.getenv("GLYPHER_MEDIA") ?: return
        File(out).mkdirs()
        // The wall: each tile plays one glyph, changes to a second one with a transition, and changes back.
        File(out, "wall").writeText(
            WALL.mapIndexed { n, (first, second) ->
                val kind = Transitions.CHOICES.filter { it != Transition.CUT }.let { it[n * 5 % it.size] }
                val back = Transitions.CHOICES.filter { it != Transition.CUT }.let { it[(n * 7 + 3) % it.size] }
                val there = 14 + (n % 8 + n / 8) * 2
                val (one, two) = playing(first) to playing(second)
                val frames = (0 until WALL_FRAMES).map { t ->
                    val a = one[(if (t < 60) t + WALL_FRAMES else t) % one.size]
                    val b = two[t % two.size]
                    when {
                        t < there -> a
                        t < there + FADE -> Transitions.mix(kind, a, b, (t - there + 1f) / FADE)
                        t < there + 48 -> b
                        t < there + 48 + FADE -> Transitions.mix(back, b, a, (t - there - 47f) / FADE)
                        else -> a
                    }
                }
                (listOf("$first+$second") + frames.map { it.toBase64() }).joinToString("|")
            }.joinToString("\n"),
        )
        // Every glyph, for the script to find cuts where one picture has the shape of the next.
        File(out, "every").writeText(
            BuiltInPresets.scenes.joinToString("\n") { s ->
                val id = s.id.removePrefix("builtin.")
                (listOf("$id~${s.name}") + (0 until 50).map { look(id, 400 + it * 70L).toBase64() }).joinToString("|")
            },
        )
        // People & apps: pictures, and the phone-style signals.
        for ((file, ids) in listOf("people" to PEOPLE, "animals" to ANIMALS, "signals" to SIGNALS)) File(out, file).writeText(
            ids.joinToString("\n") { id ->
                // Short ones play again and again, with a moment of dark in between.
                val duration = (scenes.getValue(id).layers.single().source as dev.glypher.core.model.FramesSource).frames.sumOf { it.durationMs }
                val round = duration + if (id.startsWith("notification.")) 350L else 0L
                (listOf(id) + (0 until WALL_FRAMES).map { look(id, it * 70L % round).toBase64() }).joinToString("|")
            },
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
        const val WALL_FRAMES = 96
        const val FADE = 9
        val WALL = (
            "clock.flip+clock.orbits charging.galaxy+charging.volcano call.beloved+call.phone.ripple music.skyline+music.cassette " +
                "notification.rocket+notification.meteor photo.polaroid+camera.shutter dnd.sleep+dnd.zen airplane.climb+airplane.window " +
                "torch.lighthouse+torch.bulb ambient.galaxy+ambient.eye timer.glass+timer.tea unlock.key+unlock.print " +
                "battery.party+battery.drip qr.scan+qr.build dark.eclipse+light.bloom nav.car+nav.compass " +
                "rec.mic.waves+rec.tape alarm.sunrise+alarm.bell earphones.sound+earphones.case progress.van+progress.gravity " +
                "success.trophy+success.star notification.invader+fail.skull fun.ghost+fun.dice ambient.fireworks+ambient.atom " +
                "clock.hands+clock.moon charging.helix+charging.reactor incall.waveform+incall.voices music.disco+music.speaker " +
                "notification.mail+notification.heart camera.eye+camera.reel timer.hourglass+timer.candle wifi.globe+wifi.bars " +
                "ambient.campfire+ambient.lava search.radar+search.magnifier charging.tornado+charging.storm call.spotlight+call.phone.swing " +
                "clock.daylight+clock.binary music.record+music.waveform success.thumb+fail.sad connect.headphones+connect.plug " +
                "ambient.snake+ambient.plasma bluetooth.atom+bluetooth.waves unlock.door+lock.snap fun.cool+camera.smile " +
                "nav.radar+nav.pin battery.crown+battery.skull ambient.moon+ambient.fireflies torch.sunrise+screenshot"
            ).split(" ").map { it.substringBefore('+') to it.substringAfter('+') }
        val ANIMALS = (
            "cat dog rabbit mouse pig chicken duck " +
                "fish crab pufferfish angelfish stingray seahorse lobster " +
                "whale shark octopus jellyfish squid starfish seal " +
                "cat-face puppy panda bear fox monkey koala " +
                "bird owl penguin butterfly bee bat spider " +
                "elephant turtle snail snake frog dino unicorn"
            ).split(" ").map { "portrait.animals.$it" }
        val PEOPLE = (
            "apps.whatsapp apps.discord apps.instagram apps.telegram apps.signal apps.messenger apps.snapchat apps.github " +
                "faces.laughing faces.wink faces.in-love faces.cool faces.ghost faces.robot faces.alien faces.ninja " +
                "people.running people.dancing people.jumping people.lifting people.kicking people.waving people.superhero people.family " +
                "symbols.heart-beat symbols.infinity objects.rocket-launch objects.gift-box objects.bomb objects.rain-cloud objects.campfire objects.saturn"
            ).split(" ").map { "portrait.$it" }
        val SIGNALS = (
            "call.signal.stroll call.signal.rotary call.signal.cradle call.signal.doors call.signal.puddle call.signal.propeller call.signal.pinball call.signal.eclipse " +
                "notification.signal.capsule notification.signal.drip notification.signal.aperture notification.signal.dart notification.signal.dice notification.signal.jackpot notification.signal.sprout notification.signal.stack"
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
