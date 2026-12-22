package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.matrix.PixelFont
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.render.Kit.fx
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
    private fun look(id: String, at: Long) = render(scenes.getValue(id), at)
    private fun render(scene: Scene, at: Long) = compositor.render(
        scene, at,
        RenderContext(
            values = mapOf("battery.level" to "64", "progress.percent" to "42", "media.title" to "Song", "media.artist" to "Band", "call.name" to "Sam", "volume.percent" to "55"),
            wallClockMs = 1_797_291_223_957L + at, zone = ZoneOffset.UTC,
        ),
    )
    private fun made(vararg layers: dev.glypher.core.model.Layer, len: Long? = null) = Kit.look("media", "Media", SceneCategory.AMBIENT, "", *layers, len = len)

    /** Labelled tiles: `label|frame|frame…` per line. */
    private fun labelled(out: File, name: String, tiles: List<Pair<String, List<Frame>>>) =
        File(out, name).writeText(tiles.joinToString("\n") { (label, frames) -> (listOf(label) + frames.map { it.toBase64() }).joinToString("|") })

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
        // The new families: charging, transitions, effects, particles, fonts, app pictures, live text.
        File(out, "charging").writeText(CHARGING.joinToString("\n") { id -> (listOf(id) + playing("charger.$id").let { f -> (0 until WALL_FRAMES).map { f[it % f.size] } }.map { it.toBase64() }).joinToString("|") })
        val from = Frame.of(IntArray(MatrixSpec.CELLS) { Icons.SMILE[it] })
        val to = Frame.of(IntArray(MatrixSpec.CELLS) { Icons.HEART[it] })
        labelled(File(out), "transitions", TRANSITIONS.map { kind ->
            Transitions.label(kind) to (0 until WALL_FRAMES).map { t ->
                when {
                    t < 18 -> from
                    t < 34 -> Transitions.mix(kind, from, to, (t - 17) / 16f)
                    t < 66 -> to
                    t < 82 -> Transitions.mix(kind, to, from, (t - 65) / 16f)
                    else -> from
                }
            }
        })
        labelled(File(out), "effects", EFFECTS.map { kind ->
            val scene = made(Kit.icon("Heart", to).fx(kind, 0.7f, 1200))
            kind.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() } to (0 until WALL_FRAMES).map { render(scene, it * 50L) }
        })
        labelled(File(out), "particles", PARTICLES.map { kind ->
            val scene = made(Kit.gen("Particles", kind))
            kind.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() } to (0 until WALL_FRAMES).map { render(scene, 4000 + it * 50L) }
        })
        labelled(File(out), "fonts", FONTS.map { id ->
            val font = PixelFont.byId(id)
            val words = if (font.digitsOnly) listOf("12", "45", "09", "7:3") else listOf("Ag", "Hi", "12", "ok")
            font.label to (0 until WALL_FRAMES).map { t ->
                val w = words[t / 24 % words.size].let { w -> (w.length downTo 1).map(w::take).first { font.measure(it) <= 13 || it.length == 1 } }
                MutableFrame().also { font.draw(it, w, (13 - font.measure(w)) / 2, (13 - font.height) / 2) }.toFrame()
            }
        })
        labelled(File(out), "apps", APPS.map { id ->
            val duration = (scenes.getValue("portrait.apps.$id").layers.single().source as dev.glypher.core.model.FramesSource).frames.sumOf { it.durationMs }
            (scenes.getValue("portrait.apps.$id").name) to (0 until WALL_FRAMES).map { look("portrait.apps.$id", it * 70L % duration) }
        })
        labelled(File(out), "variables", VARIABLES.map { (label, layers) ->
            val scene = made(*layers.toTypedArray())
            label to (0 until WALL_FRAMES).map { render(scene, it * 70L) }
        })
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
        val CHARGING = "socket cable segments hamster sprout solar gather current shockwave strike fizz sweep weld pour warp usbc".split(" ")
        val TRANSITIONS = listOf(
            Transition.FADE, Transition.DISSOLVE, Transition.IRIS, Transition.STARDUST, Transition.VORTEX, Transition.SHUTTER,
            Transition.RECHARGE, Transition.GLITCH, Transition.ZAP, Transition.BLINDS, Transition.RIPPLE, Transition.STARBURST,
            Transition.FLIP, Transition.MELT, Transition.RAINFALL, Transition.PIXELATE,
        )
        val EFFECTS = listOf(
            EffectKind.PULSE, EffectKind.TWINKLE, EffectKind.SHIMMER, EffectKind.WOBBLE, EffectKind.SWING, EffectKind.GLITCH,
            EffectKind.ECHO, EffectKind.SPOTLIGHT, EffectKind.SPARKS, EffectKind.DRIP, EffectKind.ORBITERS, EffectKind.SHOCKWAVE,
            EffectKind.GLOW, EffectKind.OUTLINE, EffectKind.HALFTONE, EffectKind.KALEIDOSCOPE,
        )
        val PARTICLES = listOf(
            GeneratorKind.FIREWORKS, GeneratorKind.GALAXY, GeneratorKind.TORNADO, GeneratorKind.SNOW, GeneratorKind.LAVA, GeneratorKind.SWARM,
            GeneratorKind.SMOKE, GeneratorKind.STARFIELD, GeneratorKind.SHOOTING_STARS, GeneratorKind.PUDDLE, GeneratorKind.WATERFALL,
            GeneratorKind.WELDING, GeneratorKind.CHARGE, GeneratorKind.WHIRLPOOL, GeneratorKind.PETALS, GeneratorKind.COMETS,
        )
        val FONTS = "5x8 5x8-italic arcade 4x6 lcd-ghost 3x7 garamond garamond-italic book poster rounded techno code terminal smooth-serif shadow".split(" ")
        val APPS = "whatsapp instagram discord telegram messenger signal snapchat x reddit youtube spotify gmail slack github twitch tiktok".split(" ")
        val VARIABLES: List<Pair<String, List<dev.glypher.core.model.Layer>>> = listOf(
            "The time" to listOf(Kit.widget("Clock", WidgetKind.CLOCK_STACKED)),
            "Battery" to listOf(Kit.widget("Fill", WidgetKind.LEVEL_FILL, "value" to "{battery.level}", "wave" to "true", opacity = 0.4f), Kit.widget("Number", WidgetKind.BIG_VALUE, "value" to "{battery.level}")),
            "Song" to listOf(Kit.text("Song", "{media.title} · {media.artist}", 4, TextMode.MARQUEE, font = "5x7", speed = 12f)),
            "Caller" to listOf(Kit.text("Caller", "{call.name} is calling", 3, TextMode.MARQUEE, font = "serif", speed = 12f)),
            "Progress" to listOf(Kit.widget("Ring", WidgetKind.PROGRESS_RING, "value" to "{progress.percent}"), Kit.widget("Number", WidgetKind.BIG_VALUE, "value" to "{progress.percent}", "font" to "3x5")),
            "Volume" to listOf(Kit.widget("Dial", WidgetKind.NEEDLE, "value" to "{volume.percent}")),
            "The day" to listOf(Kit.text("Day", "{time:EEE}", 4, font = "3x5")),
            "Seconds" to listOf(Kit.widget("Seconds", WidgetKind.ROLLING, "value" to "{time:ss}", "y" to "4", "font" to "4x5")),
        )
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
