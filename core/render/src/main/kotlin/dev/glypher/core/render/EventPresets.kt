package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.EffectKind.*
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorKind.CONFETTI
import dev.glypher.core.model.GeneratorKind.WAVEFORM
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode.MARQUEE
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.render.Art.art
import dev.glypher.core.render.Art.cells
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Art.plus
import dev.glypher.core.render.Art.shifted
import dev.glypher.core.render.Kit.anim
import dev.glypher.core.render.Kit.at
import dev.glypher.core.render.Kit.enter
import dev.glypher.core.render.Kit.exit
import dev.glypher.core.render.Kit.flashRing
import dev.glypher.core.render.Kit.fx
import dev.glypher.core.render.Kit.gen
import dev.glypher.core.render.Kit.halo
import dev.glypher.core.render.Kit.icon
import dev.glypher.core.render.Kit.look
import dev.glypher.core.render.Kit.path
import dev.glypher.core.render.Kit.roll
import dev.glypher.core.render.Kit.stroke
import dev.glypher.core.render.Kit.text
import dev.glypher.core.render.Kit.times
import dev.glypher.core.render.Kit.waves
import dev.glypher.core.render.Kit.widget

/**
 * Glyphs for things the phone does (torch, photos, recording, themes, sound modes…), plus firework
 * and particle pieces, live readouts and clocks in the mixed-case fonts.
 */
object EventPresets {
    private val OK = SceneCategory.SUCCESS
    private val ALERT = SceneCategory.ALERT
    private val OFF = SceneCategory.DISCONNECTED
    private val CAM = SceneCategory.CAMERA
    private val REC = SceneCategory.RECORDING
    private val T = SceneCategory.CLOCK
    private val A = SceneCategory.AMBIENT

    /** A flashlight on its side: hollow handle, flared head, pointing right. */
    private val TORCH = art("", "", "", "......#", ".....##", "#######", "#....##", "#######", ".....##", "......#")
    private val RAYS = cells(8 to 6, 9 to 6, 10 to 6, 11 to 6, 12 to 6, 8 to 4, 9 to 3, 10 to 2, 8 to 8, 9 to 9, 10 to 10)
    private val PICTURE = art("", "", ".###########", ".#.........#", ".#.......#.#", ".#..#......#", ".#.###..#..#", ".#.########", ".###########", ".###########")
    private val CORNERS = art("", "", "..###...###", "..#.......#", "..#.......#", "", "", "", "..#.......#", "..#.......#", "..###...###")
    private val CODE = art("", "", "..###.#.###", "..#.#...#.#", "..###.#.###", "......#", "..#.##.#.##", ".....#..#", "..###.##..#", "..#.#..#.#", "..###.#.##")
    private val SCREEN = art("", "...#######", "...#.....#", "...#.....#", "...#.....#", "...#.....#", "...#.....#", "...#.....#", "...#.....#", "...#.....#", "...#######")
    private val DOT = cells(6 to 5, 5 to 6, 6 to 6, 7 to 6, 6 to 7, 5 to 5, 7 to 5, 5 to 7, 7 to 7)
    private val VINYL = Art.circle(5.6, 255).plus(Art.circle(1.6, 255)).plus(cells(3 to 4, 4 to 3, 8 to 9, 9 to 8, v = 150))
    private val EYES = art("", "", "", "", "..###..###", ".##########", ".##########", ".##########", "..###..###")
    private val SPEAKER_LEFT = Icons.SPEAKER.shifted(-1, 0)
    private val VIBRATE = art("", "", ".....###", "..#..#.#..#", ".#...#.#...#", "..#..#.#..#", ".#...#.#...#", "..#..#.#..#", ".....###")
    private val PLANE_UP = Icons.PLANE_DIAGONAL

    private fun beams(name: String = "Light") = gen(name, GeneratorKind.BURST, "periodMs" to 900, "spokes" to 12, opacity = 0.7f)
    private fun flash(at: Long = 0, ms: Long = 420) = icon("Flash", Art.disc(255)).at(at, at + ms).exit(Transition.FADE, (ms - 60).toInt())

    private fun only(lit: (Int, Int) -> Boolean) = Frame.of(IntArray(169) { if (dev.glypher.core.matrix.MatrixSpec.isLit(it) && lit(it % 13, it / 13)) 255 else 0 })
    private fun round(radius: Double) = only { x, y -> kotlin.math.hypot(x - 6.0, y - 6.0) <= radius }

    private val torch = listOf(
        look("torch.on", "Click, light", OK, "A flashlight clicks on and throws its beam", icon("Torch", TORCH).exit(Transition.FADE), icon("Rays", RAYS).at(300, 1600).enter(Transition.ZOOM, 260).fx(RADIATE, 0.45f, 700).exit(Transition.FADE), len = 1600, tags = "torchon"),
        look("torch.sunrise", "Floodlight", OK, "The whole matrix opens like an iris", icon("Light", Art.disc(255)).enter(Transition.IRIS, 450).exit(Transition.FADE, 500), len = 1100, tags = "torchon"),
        look("torch.bulb", "Bright idea", OK, "A bulb flickers on and glows", icon("Bulb", Icons.BULB).fx(STROBE, 0.6f, 500).exit(Transition.FADE), gen("Glow", GeneratorKind.SPARKLER, "count" to 12, opacity = 0.6f).at(500, 1400).exit(Transition.FADE), len = 1500, tags = "torchon"),
        look("torch.lighthouse", "Beam", OK, "One turn of a lighthouse lamp", gen("Beam", GeneratorKind.SPIN, "periodMs" to 1300, "arms" to 1, "trail" to 1.2).exit(Transition.FADE), icon("Lamp", DOT), len = 1400, tags = "torchon"),
        look("torch.off", "Lights out", OFF, "The light shrinks to a dot and is gone", anim("Light", listOf(8.0, 6.4, 5.4, 4.4, 3.4, 2.4, 1.4, 0.6, -1.0).map { r -> fd(round(r), 70) }, once = true), len = 800, tags = "torchoff"),
        look("torch.off.tv", "Old telly", OFF, "Collapses to a line, then a dot", anim("Screen", listOf(6, 4, 3, 2, 1, 0).map { k -> fd(only { _, y -> kotlin.math.abs(y - 6) <= k }, 55) } + listOf(6, 5, 4, 3, 2, 1, 0, 0, 0, -1).map { k -> fd(only { x, y -> y == 6 && kotlin.math.abs(x - 6) <= k }, 50) }, once = true), len = 950, tags = "torchoff"),
        look("torch.off.smoke", "Blown out", OFF, "A flame goes out and leaves a wisp of smoke", icon("Flame", Icons.FLAME).at(0, 600).exit(Transition.DISSOLVE, 350), gen("Smoke", GeneratorKind.EMBERS, "periodMs" to 1400, "count" to 9, "wind" to 0.4, opacity = 0.5f).at(450, 1800).exit(Transition.FADE, 500), len = 1800, tags = "torchoff"),
    )

    private fun shot(id: String, name: String, about: String, len: Long, vararg layers: Layer) = look("photo.$id", name, OK, about, *layers, len = len, tags = "photo")
    private val photos = listOf(
        shot("flash", "Flash!", "Corners close in, then a white flash", 900, icon("Corners", CORNERS).at(0, 260).enter(Transition.ZOOM, 200), flash(240)),
        shot("shutter", "Shutter", "Blades close and open again", 900, icon("Blades", Art.disc(255)).at(0, 420).enter(Transition.IRIS, 380), icon("Open", Art.disc(255)).at(400, 900).exit(Transition.VORTEX, 480)),
        shot("polaroid", "Instant print", "The picture slides out of the camera", 1900, icon("Picture", PICTURE).enter(Transition.PUSH_DOWN, 900).fx(SHIMMER, 0.4f, 900).exit(Transition.FADE, 300)),
        shot("pop", "Got it", "A camera jumps as it fires", 1100, icon("Camera", Icons.CAMERA).enter(Transition.BOUNCE, 350).exit(Transition.FADE), flash(330, 300)),
        shot("star", "Starburst", "A glint runs out to the edge", 1000, gen("Burst", GeneratorKind.EXPLOSION, "periodMs" to 1000, "count" to 24, "gravity" to 0).exit(Transition.FADE, 250)),
        shot("smile", "Cheese", "A grin, then a flash", 1300, icon("Smile", Icons.SMILE).at(0, 900).enter(Transition.WIPE_UP, 300), flash(820, 460)),
        shot("firework", "Fireworks", "Every picture is a celebration", 1300, gen("Firework", GeneratorKind.FIREWORKS, "periodMs" to 1300, "rockets" to 1, "count" to 22, "style" to 1).exit(Transition.FADE, 250)),
        shot("film", "Film advance", "One frame slides off, the next slides in", 1300, icon("Old", PICTURE).at(0, 620).exit(Transition.PUSH_LEFT, 420), icon("New", PICTURE).at(420, 1300).enter(Transition.PUSH_LEFT, 420).exit(Transition.FADE, 250)),
        shot("heart", "Love it", "A heart thumps once", 1100, icon("Heart", Icons.HEART).fx(HEARTBEAT, 1f, 1000).enter(Transition.ZOOM, 200).exit(Transition.STARDUST, 350)),
        shot("pixels", "Develop", "The picture comes up out of big pixels", 1300, icon("Picture", PICTURE).enter(Transition.PIXELATE, 700).exit(Transition.FADE, 250)),
        look("video.start", "Action!", OK, "A red-light dot swells and a ring closes round it", icon("Dot", DOT).enter(Transition.ZOOM, 350), icon("Ring", Art.ring()).enter(Transition.SWEEP, 800).exit(Transition.FADE), len = 1300, tags = "video"),
        look("video.saved", "That's a wrap", OK, "The dot squares up, then a tick", icon("Stop", art("", "", "", "", "....#####", "....#####", "....#####", "....#####", "....#####")).at(0, 600).exit(Transition.FLIP, 250), stroke("Tick", Art.CHECK_PATH).at(600, 1600).exit(Transition.FADE), flashRing(800), len = 1600, tags = "video"),
        look("video.reel", "Reel", OK, "A film reel spins down", icon("Reel", Art.circle(5.4, 255).plus(cells(6 to 3, 6 to 9, 3 to 6, 9 to 6, 6 to 6))).fx(SPIN, 1f, 700).exit(Transition.FADE, 400), len = 1500, tags = "video"),
        look("screenshot", "Snip", OK, "Corners snap shut on the screen", icon("Screen", SCREEN, opacity = 0.5f).exit(Transition.PUSH_UP, 350), icon("Corners", CORNERS).enter(Transition.ZOOM, 350).exit(Transition.FADE), flash(320, 260), len = 1200, tags = "screenshot"),
        look("screenshot.copy", "Copied", OK, "The screen lifts off and flies up", icon("Screen", SCREEN).fx(SHIMMER, 0.8f, 700).exit(Transition.PUSH_UP, 500), len = 1200, tags = "screenshot"),
        // While the camera is open.
        look("camera.eyes", "I see you", CAM, "Two eyes that look around and blink", icon("Eyes", EYES).fx(STROBE, 0f), icon("Left pupil", cells(3 to 6, 4 to 6), blend = dev.glypher.core.model.BlendMode.SUBTRACT).fx(WOBBLE, 0.25f, 3200), icon("Right pupil", cells(8 to 6, 9 to 6), blend = dev.glypher.core.model.BlendMode.SUBTRACT).fx(WOBBLE, 0.25f, 3200),
            icon("Lids", EYES, blend = dev.glypher.core.model.BlendMode.SUBTRACT).at(2700, 2860), len = 3200),
        look("camera.hunt", "Hunting for focus", CAM, "Corners breathe in and out round a dot", icon("Corners", CORNERS).fx(ZOOM, 0.35f, 2200), icon("Dot", cells(6 to 6)).fx(PULSE, 0.8f, 1100)),
        look("camera.radar", "Finder", CAM, "A sweep that catches the subject", gen("Radar", GeneratorKind.RADAR, "periodMs" to 2400, "count" to 2)),
    )

    private val scanning = SceneCategory.SEARCHING
    private val codes = listOf(
        look("qr.scan", "Reading code", scanning, "A scan line runs over a code", icon("Code", CODE, opacity = 0.55f), gen("Line", GeneratorKind.SCAN, "periodMs" to 1500), tags = "qr"),
        look("qr.corners", "Frame it", scanning, "Corners close in on a code again and again", icon("Corners", CORNERS).fx(ZOOM, 0.3f, 1200), icon("Code", CODE, opacity = 0.8f).fx(RAIN_LIT, 0.6f, 1300), tags = "qr"),
        look("qr.build", "Bit by bit", scanning, "A code crumbles and puts itself back together", icon("Code", CODE).fx(CRUMBLE, 0.9f, 2400), tags = "qr"),
    )

    private val recording = listOf(
        look("screenrec.dot", "Screen recording", REC, "A phone with a beating record dot", icon("Screen", SCREEN), icon("Dot", cells(6 to 5, 5 to 5, 5 to 6, 6 to 6, 7 to 5, 7 to 6)).fx(PULSE, 0.9f, 1200), tags = "screenrec"),
        look("screenrec.ring", "On air", REC, "A ring of light going round a steady dot", gen("Ring", GeneratorKind.ORBIT, "periodMs" to 1600, "tail" to 14), icon("Dot", DOT).fx(PULSE, 0.4f, 1600), tags = "screenrec"),
        look("screenrec.timer", "Tape counter", REC, "How long you've been recording, with a tally light", widget("Timer", WidgetKind.TIMER), icon("Tally", cells(6 to 0)).fx(BLINK, 1f, 1000), tags = "screenrec timer"),
        look("screenrec.scan", "Scan lines", REC, "Lines rolling down an old monitor", icon("Screen", SCREEN), gen("Lines", GeneratorKind.CODE, "periodMs" to 1500, "count" to 5, "reach" to 4.2, opacity = 0.6f), tags = "screenrec"),
        look("video.roll", "Rolling", REC, "A film reel turning while you shoot", icon("Reel", Art.circle(5.4, 255).plus(cells(6 to 3, 6 to 9, 3 to 6, 9 to 6))).fx(SPIN, 1f, 2400), icon("Dot", cells(6 to 6)).fx(BLINK, 1f, 1000), tags = "video"),
        look("video.clap", "Take one", REC, "Minutes and seconds under a recording dot", widget("Timer", WidgetKind.TIMER, "style" to "drop"), gen("Dot", GeneratorKind.ORBIT, "periodMs" to 60000, "tail" to 2, opacity = 0.6f), tags = "video timer"),
    )

    private val modes = listOf(
        look("dark.on", "Nightfall", ALERT, "The sun sets and the moon comes up", icon("Sun", Icons.SUN).at(0, 800).exit(Transition.PUSH_DOWN, 600), icon("Moon", Art.MOON).at(600, 2000).enter(Transition.PUSH_DOWN, 600).exit(Transition.FADE), gen("Stars", GeneratorKind.SPARKLE, "density" to 0.08, opacity = 0.5f).at(900, 2000).exit(Transition.FADE), len = 2000, tags = "dark"),
        look("dark.eclipse", "Eclipse", ALERT, "A shadow slides over the light", icon("Light", Art.disc(230)).exit(Transition.SWEEP, 700), icon("Rim", Art.ring()).at(500, 1500).enter(Transition.FADE, 200).exit(Transition.FADE, 500), len = 1500, tags = "dark"),
        look("dark.blinds", "Blinds down", ALERT, "Slats close one after another", icon("Light", Art.disc(220)).exit(Transition.BLINDS, 900), len = 1100, tags = "dark"),
        look("light.on", "Daybreak", OK, "The moon sinks and the sun climbs", icon("Moon", Art.MOON).at(0, 700).exit(Transition.PUSH_UP, 500), icon("Sun", Icons.SUN).at(500, 1900).enter(Transition.PUSH_UP, 600).fx(PULSE, 0.3f, 700).exit(Transition.FADE), len = 1900, tags = "light"),
        look("light.blinds", "Blinds up", OK, "Slats open and let the day in", icon("Light", Art.disc(230)).enter(Transition.BLINDS, 800).exit(Transition.FADE, 350), len = 1300, tags = "light"),
        look("light.bloom", "Bloom", OK, "A flower of light opens", gen("Flower", GeneratorKind.BLOOM, "periodMs" to 2000, "count" to 6).exit(Transition.FADE, 350), len = 1300, tags = "light"),
        look("saver.on", "Easy does it", ALERT, "A leaf drifts down onto the battery", icon("Battery", Art.BATTERY_SHELL, opacity = 0.6f).exit(Transition.FADE), icon("Leaf", Icons.LEAF).path(Keyframe(0, 0, -12), Keyframe(900, 0, 0)).copy(loop = false).fx(SWING, 0.35f, 900).exit(Transition.FADE), len = 1700, tags = "saver"),
        look("saver.off", "Full power", OK, "A bolt strikes and the battery fills", icon("Bolt", Icons.BOLT).enter(Transition.ZAP, 450).fx(SPARKS, 0.8f, 500).exit(Transition.FADE), flashRing(450), len = 1300, tags = "saver"),
        look("location.on", "You are here", OK, "A pin drops and rings spread out", icon("Pin", Icons.PIN).enter(Transition.BOUNCE, 500).exit(Transition.FADE), gen("Rings", GeneratorKind.RIPPLE, "periodMs" to 900, opacity = 0.35f).at(450, 1400), len = 1600, tags = "location"),
        look("location.off", "Off the map", OFF, "The pin blows away like dust", icon("Pin", Icons.PIN).fx(DUST, 0.8f, 700).exit(Transition.STARDUST, 600), len = 1300, tags = "location"),
        look("vibrate.on", "Buzz", ALERT, "The phone buzzes on the spot", icon("Phone", VIBRATE).fx(SHAKE, 0.1f, 420).exit(Transition.FADE), len = 1300, tags = "vibrate silent"),
        look("vibrate.shock", "Rattle", ALERT, "A buzz that shakes the whole matrix", gen("Buzz", GeneratorKind.WAVEFORM, "speed" to 20, "gap" to 1).fx(SHAKE, 0.4f, 300).enter(Transition.SPLIT, 200).exit(Transition.SPLIT, 350), len = 1100, tags = "vibrate silent"),
        look("silent.fade", "Turned down", ALERT, "The sound waves shrink back into the speaker", icon("Speaker", SPEAKER_LEFT).exit(Transition.FADE), icon("Loud", cells(8 to 4, 9 to 5, 9 to 6, 9 to 7, 8 to 8, 10 to 3, 11 to 4, 11 to 5, 11 to 6, 11 to 7, 11 to 8, 10 to 9)).at(0, 700).exit(Transition.CURTAIN, 500), len = 1500, tags = "silent"),
        look("silent.swing", "Hush", ALERT, "A bell swings to a stop", icon("Bell", Art.BELL).at(0, 900).fx(SWING, 0.5f, 450).exit(Transition.FADE, 200), icon("Muted", Art.BELL_SLASH).at(800, 1800).enter(Transition.DIAGONAL, 300).exit(Transition.FADE), len = 1800, tags = "silent"),
        look("sound.waves", "Turned up", OK, "Waves roll out of the speaker", icon("Speaker", SPEAKER_LEFT).exit(Transition.FADE), waves("Waves", 5.0, 6.0, 0.0, listOf(3.0, 4.6, 6.2), 44.0, 170, 300), len = 1500, tags = "soundon"),
        look("sound.party", "Make some noise", OK, "A burst of bars and confetti", gen("Bars", GeneratorKind.EQUALIZER, "bars" to 7, "speed" to 2).exit(Transition.FADE, 300), gen("Confetti", CONFETTI, "periodMs" to 1300, opacity = 0.8f).exit(Transition.FADE, 300), len = 1500, tags = "soundon"),
        look("dnd.busy", "Busy", ALERT, "Says it plainly", text("BU", "BU", 1, font = "4x5").copy(source = dev.glypher.core.model.TextSource("BU", font = "3x5", mode = dev.glypher.core.model.TextMode.STATIC, y = 1)), text("SY", "SY", 7), gen("Ring", GeneratorKind.ORBIT, "periodMs" to 1500, "tail" to 10, opacity = 0.6f).exit(Transition.FADE), len = 2200, tags = "dnd"),
        look("dnd.zen", "Deep breath", ALERT, "One slow breath in and out", gen("Breath", GeneratorKind.BLOOM, "periodMs" to 2600, "count" to 8, "contrast" to 1.6), len = 2600, tags = "dnd"),
        look("dnd.off.wake", "Back with you", OK, "Two eyes open and look round", icon("Eyes", EYES).enter(Transition.SHUTTER, 450).exit(Transition.FADE), icon("Pupils", cells(3 to 6, 4 to 6, 8 to 6, 9 to 6), blend = dev.glypher.core.model.BlendMode.SUBTRACT).at(350, 1500).fx(WOBBLE, 0.25f, 900), len = 1500, tags = "dndoff"),
        look("airplane.touchdown", "Landing lights", OK, "The plane slides down the runway", icon("Runway", cells(*(0..12).filter { it % 3 != 1 }.map { it to 10 }.toTypedArray()), opacity = 0.6f).fx(SCROLL_X, 1f, 500).exit(Transition.FADE), icon("Plane", Art.PLANE).path(Keyframe(0, -10, -9), Keyframe(900, 0, -1), Keyframe(1400, 0, -1)).copy(loop = false).exit(Transition.FADE), len = 1800, tags = "landed"),
        look("airplane.signal", "Signal's back", OK, "Waves reach the phone again", icon("Phone", Icons.PHONE_SMALL).exit(Transition.FADE), waves("Signal", 4.0, 8.0, 45.0, listOf(4.0, 5.8, 7.6), 40.0, 160, 400), len = 1600, tags = "landed"),
        look("airplane.trail", "Vapour trail", ALERT, "A plane crosses and leaves dust behind", icon("Plane", PLANE_UP).path(Keyframe(0, -13, 13), Keyframe(1500, 13, -13)).copy(loop = false).fx(DUST, 0.9f, 600).fx(ECHO, 0.4f, 900), len = 1600, tags = "airplane"),
        look("lock.snap", "Snap", ALERT, "The shackle drops shut", icon("Open", Art.LOCK_OPEN).at(0, 420), icon("Lock", Art.LOCK).at(420, 1200).fx(SHAKE, 0.1f, 700).exit(Transition.FADE), len = 1200, tags = "lock"),
        look("lock.curtain", "Good night", ALERT, "The light closes from both sides", icon("Light", Art.disc(160)).exit(Transition.CURTAIN, 600), len = 750, tags = "lock"),
        look("alarm.stopped", "Morning", OK, "The sun comes up once the bell stops", icon("Bell", Art.BELL).at(0, 600).fx(SWING, 0.5f, 300).exit(Transition.PUSH_UP, 350), icon("Sun", Icons.SUN).at(450, 2000).enter(Transition.PUSH_UP, 500).fx(PULSE, 0.3f, 900).exit(Transition.FADE), len = 2000, tags = "morning"),
    )

    private const val BATTERY = "{battery.level}"
    private val more = listOf(
        look("alarm.sun", "Sunrise", SceneCategory.ALARM, "Fire licking up while a bell swings", gen("Dawn", GeneratorKind.FLAME, "periodMs" to 160, "amp" to 0.4, opacity = 0.45f), icon("Bell", Art.BELL).fx(SWING, 0.45f, 420)),
        look("alarm.blast", "Blast off", SceneCategory.ALARM, "Explosions behind the time", gen("Blast", GeneratorKind.EXPLOSION, "periodMs" to 1100, "count" to 22, opacity = 0.55f), widget("Digits", WidgetKind.CLOCK_STACKED).fx(PULSE, 0.4f, 1100)),
        look("alarm.shock", "Shockwaves", SceneCategory.ALARM, "The clock face buckles with every ring", widget("Digits", WidgetKind.CLOCK_STACKED).fx(SHOCKWAVE, 0.8f, 900)),
        look("timer.glass", "Egg timer", SceneCategory.TIMER, "Sand running through a glass", widget("Glass", WidgetKind.HOURGLASS, "value" to "{progress.percent:50}")),
        look("timer.tea", "Tea's ready soon", SceneCategory.TIMER, "A steaming cup", widget("Cup", WidgetKind.CUP, "value" to "{progress.percent:80}")),
        look("music.record", "Record", SceneCategory.MUSIC, "A record turning under a light", icon("Record", VINYL).fx(SPIN, 1f, 1800), gen("Shine", GeneratorKind.SPIN, "periodMs" to 6000, "arms" to 2, "inner" to 2.4, "radius" to 5, "trail" to 0.8, opacity = 0.3f)),
        look("music.skyline", "Skyline", SceneCategory.MUSIC, "The title over bars like a city at night", gen("Bars", GeneratorKind.EQUALIZER, "bars" to 9, "gap" to 0, "shiftY" to 6, "amp" to 0.7, opacity = 0.75f), text("Title", "{media.title:MUSIC}", 1, MARQUEE, speed = 9f)),
        look("music.swarm", "Murmuration", SceneCategory.MUSIC, "A flock turning to the music", gen("Flock", GeneratorKind.SWARM, "periodMs" to 3600, "count" to 20)),
        look("music.lyrics", "In print", SceneCategory.MUSIC, "The title in serif type", text("Title", "{media.title:Music} · {media.artist}", 3, MARQUEE, "serif", 11f, smooth = true)),
        look("call.serif", "By name", SceneCategory.CALL, "The caller in serif type, big and calm", text("Caller", "{call.name:Calling}", 3, MARQUEE, "serif", 12f, smooth = true), tags = "phone"),
        look("call.beloved", "Someone you love", SceneCategory.CALL, "A heart beating to the ring", icon("Heart", Icons.HEART).fx(HEARTBEAT, 0.8f, 1000).fx(SPARKS, 0.5f, 900)),
        look("charging.watts", "Power meter", SceneCategory.CHARGING, "A needle for the level over glowing embers", gen("Embers", GeneratorKind.EMBERS, "count" to 12, opacity = 0.35f), widget("Dial", WidgetKind.NEEDLE, "value" to BATTERY, "number" to "false", opacity = 0.75f), *CreativePresets.number(BATTERY)),
        look("charging.volcano", "Eruption", SceneCategory.CHARGING, "Sparks thrown up behind the number", gen("Lava", GeneratorKind.VOLCANO, "periodMs" to 1600, "count" to 14, opacity = 0.5f), *CreativePresets.number(BATTERY)),
        look("charging.galaxy", "Galaxy", SceneCategory.CHARGING, "Stars wheeling behind the number", gen("Galaxy", GeneratorKind.GALAXY, "periodMs" to 7000, opacity = 0.5f), *CreativePresets.number(BATTERY)),
        look("charging.tornado", "Twister", SceneCategory.CHARGING, "A funnel of charge", gen("Twister", GeneratorKind.TORNADO, "periodMs" to 1200, opacity = 0.5f), *CreativePresets.number(BATTERY)),
        note("rocket", "Skyrocket", "One rocket, one bang", 1500, gen("Rocket", GeneratorKind.FIREWORKS, "periodMs" to 1500, "rockets" to 1, "count" to 20, "style" to 0).exit(Transition.FADE, 250)),
        note("willow", "Golden willow", "A burst that hangs in the air and falls", 2000, gen("Willow", GeneratorKind.FIREWORKS, "periodMs" to 2000, "rockets" to 1, "count" to 12, "style" to 2).exit(Transition.FADE, 300)),
        note("crackle", "Crackle", "Sparks that go off twice", 1600, gen("Crackle", GeneratorKind.FIREWORKS, "periodMs" to 1600, "rockets" to 1, "count" to 18, "style" to 3).exit(Transition.FADE, 250)),
        note("boom", "Boom", "A blast with a ring of pressure", 1100, gen("Blast", GeneratorKind.EXPLOSION, "periodMs" to 1100).exit(Transition.FADE, 200)),
        note("sparkler", "Sparkler", "Spits light for a second", 1300, gen("Sparkler", GeneratorKind.SPARKLER).enter(Transition.ZOOM, 150).exit(Transition.FADE, 350)),
        note("bloom", "Bloom", "A flower opens and folds away", 1500, gen("Flower", GeneratorKind.BLOOM, "periodMs" to 1500, "count" to 5)),
        note("sender", "From…", "Says who it's from in serif type", 3200, text("Sender", "{notif.person:Hello}", 3, MARQUEE, "serif", 13f, smooth = true).exit(Transition.FADE, 300)),
        // Standing pieces.
        look("ambient.galaxy", "Galaxy", A, "Stars turning round a bright core", gen("Galaxy", GeneratorKind.GALAXY)),
        look("ambient.lava", "Lava lamp", A, "Blobs that merge and part", gen("Lava", GeneratorKind.LAVA)),
        look("ambient.fireflies", "Fireflies", A, "A summer night", gen("Fireflies", GeneratorKind.FIREFLIES)),
        look("ambient.snow", "Snowfall", A, "Snow settling at the bottom", gen("Snow", GeneratorKind.SNOW, "pile" to 2)),
        look("ambient.code", "Code rain", A, "Columns of falling code", gen("Code", GeneratorKind.CODE)),
        look("ambient.fireworks", "Display", A, "Every kind of firework in turn", gen("Fireworks", GeneratorKind.FIREWORKS, "periodMs" to 2400, "rockets" to 2, "style" to 5, "count" to 18)),
        look("ambient.campfire", "Campfire", A, "Flames and embers", gen("Fire", GeneratorKind.FLAME, "periodMs" to 150, "amp" to 0.45), gen("Embers", GeneratorKind.EMBERS, "count" to 10, opacity = 0.8f)),
        look("ambient.tunnel", "Tunnel", A, "Falling down a square tunnel", gen("Tunnel", GeneratorKind.TUNNEL)),
        look("ambient.moon", "Tonight's moon", A, "The moon as it looks tonight", widget("Moon", WidgetKind.MOON), gen("Stars", GeneratorKind.SPARKLE, "density" to 0.05, "hole" to 5.6, opacity = 0.6f)),
        look("ambient.speed", "Network speed", A, "Download speed over a running waveform", gen("Data", WAVEFORM, "speed" to 10, opacity = 0.2f), text("Speed", "{net.down:0}", 4)),
        look("ambient.ram", "Memory", A, "A needle for how full the memory is", widget("Dial", WidgetKind.NEEDLE, "value" to "{ram.percent}", "number" to "true")),
        // Clocks.
        look("clock.serif", "Serif", T, "The time in serif type, gliding by", text("Time", "{time:HH:mm}", 3, MARQUEE, "serif", 8f, 2200, true)),
        look("clock.words", "Good evening", T, "A greeting, the day and the time", text("Words", "{greeting}. {time:EEEE}, {time:HH:mm}", 3, MARQUEE, "serif", 10f, smooth = true)),
        look("clock.giant", "Giant hour", T, "The hour as big as it goes; minutes round the rim", text("Hour", "{time:H}", 1, font = "tall").copy(source = dev.glypher.core.model.TextSource("{time:H}", font = "tall", mode = dev.glypher.core.model.TextMode.STATIC, y = 2)), gen("Comet", GeneratorKind.ORBIT, "periodMs" to 60000, "tail" to 6, opacity = 0.7f)),
        look("clock.moon", "Moonlit", T, "The time over tonight's moon", widget("Moon", WidgetKind.MOON, opacity = 0.28f), widget("Digits", WidgetKind.CLOCK_STACKED, "font" to "3x5", "seconds" to "blink")),
        look("clock.year", "Year so far", T, "The date inside a ring for how much of the year has gone", widget("Year", WidgetKind.PROGRESS_RING, "value" to "{year.percent}", "dim" to "20"), text("Month", "{time:dd}", 4)),
        look("clock.daylight", "Day so far", T, "The day drains away behind the time", widget("Day", WidgetKind.LEVEL_FILL, "value" to "{day.percent}", "wave" to "true", opacity = 0.25f), widget("Digits", WidgetKind.CLOCK_STACKED)),
        look("clock.snow", "Winter clock", T, "Snow falling past the digits", gen("Snow", GeneratorKind.SNOW, "count" to 10, opacity = 0.45f), widget("Digits", WidgetKind.CLOCK_STACKED)),
        look("clock.stripe", "Seconds line", T, "Hours over minutes with the seconds running between them", widget("Digits", WidgetKind.CLOCK_STACKED, "font" to "3x5"), widget("Seconds", WidgetKind.BAR, "value" to "{time:ss}", "max" to "59", "number" to "false", "thick" to "1", "y" to "6", "dim" to "16")),
    )

    private fun note(id: String, name: String, about: String, len: Long, vararg layers: Layer) = look("notification.$id", name, SceneCategory.NOTIFICATION, about, *layers, len = len)

    val scenes: List<Scene> = torch + photos + codes + recording + modes + more

    /** The looks a fresh install takes turns with, so no two photos in a row play the same one. */
    val photoDeck: List<String> = photos.filter { "photo" in it.tags }.map { it.id }
}
