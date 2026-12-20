package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.Art.art
import dev.glypher.core.render.Art.cells
import dev.glypher.core.render.Art.circle
import dev.glypher.core.render.Art.disc
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Art.plus
import dev.glypher.core.render.Art.ring
import dev.glypher.core.render.Art.scaled
import dev.glypher.core.render.Art.shifted
import kotlin.math.hypot

/** The particle looks and the more playful ones: at least a few extra for every kind of moment. */
object CreativePresets {

    // ---- building blocks ----------------------------------------------------------------------

    private fun scene(id: String, name: String, c: SceneCategory, about: String, vararg layers: Layer, cycleMs: Long? = null) =
        Scene("builtin.$id", name, layers.toList(), cycleMs = cycleMs, category = c, description = about)

    private fun gen(
        name: String, kind: GeneratorKind, vararg p: Pair<String, Number>, opacity: Float = 1f, seed: Long = 1,
        blend: BlendMode = BlendMode.MAX, startMs: Long = 0, endMs: Long? = null, keys: List<Keyframe> = emptyList(),
    ) = Layer(
        name.lowercase(), name, GeneratorSource(kind, seed, p.associate { it.first to it.second.toDouble() }),
        opacity = opacity, blend = blend, startMs = startMs, endMs = endMs, keyframes = keys, loop = repeats(keys),
    )

    /** Motion that ends dark plays once; otherwise it would light up again before the look is over. */
    private fun repeats(keys: List<Keyframe>) = keys.isEmpty() || keys.last().opacity > 0f

    private fun widget(
        name: String, kind: WidgetKind, vararg p: Pair<String, String>, opacity: Float = 1f, blend: BlendMode = BlendMode.MAX,
        startMs: Long = 0, keys: List<Keyframe> = emptyList(),
    ) = Layer(name.lowercase(), name, WidgetSource(kind, p.toMap()), opacity = opacity, blend = blend, startMs = startMs, keyframes = keys, loop = repeats(keys))

    private fun anim(name: String, list: List<FrameData>, opacity: Float = 1f, once: Boolean = false, blend: BlendMode = BlendMode.MAX, startMs: Long = 0, endMs: Long? = null, keys: List<Keyframe> = emptyList()) =
        Layer(
            name.lowercase(), name, FramesSource(list, if (once) LoopMode.ONCE else LoopMode.LOOP),
            opacity = opacity, blend = blend, startMs = startMs, endMs = endMs, keyframes = keys, loop = repeats(keys),
        )

    private fun still(name: String, frame: Frame, opacity: Float = 1f, blend: BlendMode = BlendMode.MAX, startMs: Long = 0, endMs: Long? = null, keys: List<Keyframe> = emptyList()) =
        anim(name, listOf(fd(frame, 1000)), opacity, blend = blend, startMs = startMs, endMs = endMs, keys = keys)

    private fun text(name: String, template: String, y: Int = 4, mode: TextMode = TextMode.STATIC, font: String = "3x5", speed: Float = 10f, startMs: Long = 0, endMs: Long? = null) =
        Layer(name.lowercase(), name, TextSource(template, font = font, mode = mode, y = y, speed = speed), startMs = startMs, endMs = endMs)

    private const val BATTERY = "{battery.level}"
    private const val PROGRESS = "{progress.percent}"

    /** A number with a dark halo cut out behind it, so it reads clearly over any effect. */
    internal fun number(value: String, small: Boolean = true, startMs: Long = 0, keys: List<Keyframe> = emptyList()): Array<Layer> {
        val font = "font" to if (small) "3x5" else "5x7"
        return arrayOf(
            widget("Halo", WidgetKind.BIG_VALUE, "value" to value, font, "grow" to "1", blend = BlendMode.SUBTRACT, startMs = startMs, keys = keys),
            widget("Number", WidgetKind.BIG_VALUE, "value" to value, font, startMs = startMs, keys = keys),
        )
    }

    /** Opacity keyframes: up over [inMs], hold, then gone by [end]. */
    private fun fade(inMs: Long, outAt: Long, end: Long) =
        listOf(Keyframe(0, opacity = if (inMs == 0L) 1f else 0f), Keyframe(inMs, opacity = 1f), Keyframe(outAt, opacity = 1f), Keyframe(end, opacity = 0f))
            .distinctBy { it.atMs }

    private fun List<FrameData>.play(id: String, name: String, c: SceneCategory, about: String) =
        scene(id, name, c, about, anim(name, this, once = true))

    // ---- art ----------------------------------------------------------------------------------

    private val HEART = art("", "", "...##...##", "..####.####", "..#########", "..#########", "...#######", "....#####", ".....###", "......#")
    private val HEART_BROKEN = art("", "", "...##...##", "..###..####", "..####..###", "..###..####", "...###..##", "....##.##", ".....#.#", "......#")
    private val SMILE = art("", "", "", "...##...##", "...##...##", "", "", "..#.......#", "...#.....#", "....#####")
    private val SMILE_WINK = art("", "", "", "...##", "...##...###", "", "", "..#.......#", "...#.....#", "....#####")
    private val SAD = art("", "", "", "...##...##", "...##...##", "", "", "....#####", "...#.....#", "..#.......#")
    private val SKULL = art("", "...#######", "..#########", "..#########", "..##..#..##", "..##..#..##", "..#########", "...###.###", "....#####", "....#.#.#", "....#.#.#")
    private val STAR = art("", "......#", "......#", ".....###", ".###########", "..#########", "...#######", "....#####", "...#######", "...###.###", "..##.....##")
    private val TROPHY = art("", "...#######", ".###########", ".#.#######.#", ".#.#######.#", "..##.###.##", ".....###", "......#", "......#", "....#####", "...#######")
    private val GHOST = art("", "....#####", "...#######", "..#########", "..##..#..##", "..##..#..##", "..#########", "..#########", "..#########", "..#########", "..##.###.##", "..#...#...#")
    private val ENVELOPE = art("", "", "", ".###########", ".##.......##", ".#.##...##.#", ".#...###...#", ".#....#....#", ".#.........#", ".###########")
    private val BUBBLE = art("", "...#######", "..#.......#", ".#.........#", ".#.........#", ".#.........#", "..#.......#", "...#######", "....##", "...##")
    private val PIN = art("", "....#####", "...#######", "..###...###", "..##.....##", "..###...###", "...#######", "....#####", ".....###", "......#", "......#")
    private val CAMERA = art("", "", "....####", ".###########", ".#...###...#", ".#..#...#..#", ".#..#.#.#..#", ".#..#...#..#", ".#...###...#", ".###########")
    private val MAGNIFIER = art("", "...####", "..#....#", ".#......#", ".#......#", ".#......#", "..#....#", "...#####", "........##", ".........##", "..........#")
    private val THUMB = art("", "......#", "......##", ".....###", ".....##", "..#.#######", "..#.#######", "..#.######", "..#.######", "..#.#####")
    private val ROCKET = art("", "......#", ".....###", ".....###", "....##.##", "....##.##", "....#####", "...#######", "...#.###.#")
    private val VAN = art("", "", "", "", ".#######", ".#######.##", ".#######.#.#", ".###########", ".###########", "...##...##")
    private val CANDLE = art("", "", "", "", "", "", "......#", ".....###", ".....###", ".....###", ".....###", "....#####")
    private val EYE = art("", "", "", "....#####", "..##.....##", ".#.........#", "#...........#", ".#.........#", "..##.....##", "....#####")
    private val EYE_SHUT = art("", "", "", "", "", "", "#...........#", ".##.......##", "...#######", "..#...#...#")
    private val ZZZ = listOf(
        cells(2 to 8, 3 to 8, 4 to 8, 3 to 9, 2 to 10, 3 to 10, 4 to 10),
        cells(5 to 4, 6 to 4, 7 to 4, 8 to 4, 7 to 5, 6 to 6, 5 to 7, 6 to 7, 7 to 7, 8 to 7),
        cells(8 to 1, 9 to 1, 10 to 1, 9 to 2, 8 to 3, 9 to 3, 10 to 3),
    )

    private fun fill(radius: Double, inside: Boolean, v: Int = 255): Frame = Frame.of(
        IntArray(MatrixSpec.CELLS) { i ->
            val d = hypot(i % 13 - 6.0, i / 13 - 6.0)
            if (!MatrixSpec.isLit(i)) 0 else (v * (if (inside) radius + 0.5 - d else d - radius + 0.5).coerceIn(0.0, 1.0)).toInt()
        },
    )

    /** Rows of [a] swapped for [b] from the middle: an eye or a pair of doors closing. */
    private fun blinkTo(a: Frame, b: Frame, openMs: Int, shutMs: Int) = listOf(fd(a, openMs), fd(b, shutMs))

    // ---- charging: every one shows the level ----------------------------------------------------

    private val C = SceneCategory.CHARGING
    private val charging = listOf(
        scene("charging.gravity", "Gravity well", C, "Sparks spiral into your battery level",
            gen("Sparks", GeneratorKind.GRAVITY, "periodMs" to 2400, "count" to 18), *number(BATTERY)),
        scene("charging.reactor", "Reactor", C, "A pulsing particle ring round a big level",
            gen("Core", GeneratorKind.PULSAR, "periodMs" to 2600, "count" to 30, opacity = 0.75f), *number(BATTERY, small = false)),
        scene("charging.storm", "Storm", C, "Lightning strikes behind the level",
            widget("Level", WidgetKind.PROGRESS_RING, "value" to BATTERY, "dim" to "0", "sweep" to "true", opacity = 0.35f),
            gen("Lightning", GeneratorKind.LIGHTNING, "periodMs" to 1700, "count" to 2, seed = 5), *number(BATTERY)),
        scene("charging.fountain", "Fountain", C, "Energy fountains up and rains back down",
            gen("Fountain", GeneratorKind.FOUNTAIN, "periodMs" to 1900, "count" to 20), *number(BATTERY)),
        scene("charging.warp", "Warp drive", C, "Stars streak past the number",
            gen("Stars", GeneratorKind.WARP, "periodMs" to 1500, "count" to 20), *number(BATTERY)),
        scene("charging.ember", "Furnace", C, "Flames licking up behind the level",
            gen("Fire", GeneratorKind.FLAME, "periodMs" to 120, "amp" to 0.65, opacity = 0.8f), *number(BATTERY)),
        scene("charging.helix", "Helix", C, "Two strands of light winding past the number",
            gen("Strands", GeneratorKind.HELIX, "periodMs" to 2800, "count" to 24, opacity = 0.8f), *number(BATTERY)),
        scene("charging.rain", "Data rain", C, "Drops running down into a rising pool",
            widget("Pool", WidgetKind.LEVEL_FILL, "value" to BATTERY, "wave" to "true", opacity = 0.18f),
            gen("Rain", GeneratorKind.RAIN, "periodMs" to 1700, "count" to 14, opacity = 0.7f), *number(BATTERY)),
        scene("charging.aurora", "Aurora", C, "Northern lights drifting behind the level",
            gen("Lights", GeneratorKind.AURORA, "periodMs" to 5000, "count" to 30, opacity = 0.55f), *number(BATTERY)),
        scene("charging.shimmer", "Shimmer", C, "A big number with light running through it",
            gen("Light", GeneratorKind.SCAN, "periodMs" to 2200),
            widget("Cut-out", WidgetKind.BIG_VALUE, "value" to BATTERY, blend = BlendMode.MASK),
            widget("Number", WidgetKind.BIG_VALUE, "value" to BATTERY, opacity = 0.55f)),
        scene("charging.twin", "Twin comets", C, "Two comets lapping a big level",
            gen("Comet", GeneratorKind.ORBIT, "periodMs" to 1800, "tail" to 12),
            gen("Chaser", GeneratorKind.ORBIT, "periodMs" to 2700, "tail" to 6, opacity = 0.6f),
            widget("Number", WidgetKind.BIG_VALUE, "value" to BATTERY)),
    )

    // ---- camera -------------------------------------------------------------------------------

    private val APERTURE = listOf(6.6, 5.6, 4.6, 3.6, 2.6, 1.6, 0.6)
    private fun leader(n: Int) = text("Count $n", "$n", y = 3, font = "5x7", startMs = (3L - n) * 1000, endMs = (4L - n) * 1000)
    private val K = SceneCategory.CAMERA
    private val camera = listOf(
        scene("camera.shutter", "Shutter", K, "Blades close to a point and snap open",
            anim("Blades", listOf(fd(ring(1.0, 120), 1400)) + APERTURE.map { fd(fill(it, inside = false), 45) } + fd(disc(255), 70) + APERTURE.reversed().map { fd(fill(it, inside = false), 45) })),
        scene("camera.leader", "Film leader", K, "3, 2, 1 under a sweeping film-reel hand",
            gen("Sweep", GeneratorKind.SPIN, "periodMs" to 1000, "trail" to 5.5, opacity = 0.28f),
            leader(3), leader(2), leader(1), cycleMs = 3000),
        scene("camera.focus", "Focus hunt", K, "A focus ring hunting, then locking on",
            still("Crosshair", cells(6 to 0, 6 to 1, 6 to 11, 6 to 12, 0 to 6, 1 to 6, 11 to 6, 12 to 6, v = 110)),
            anim("Ring", listOf(5.5, 4.6, 3.6, 2.6, 2.0, 2.8, 3.8, 4.2, 3.6, 3.0).map { fd(circle(it), 90) } + Art.blink(circle(3.0).plus(cells(6 to 6)), 2, 120, 80) + fd(circle(3.0).plus(cells(6 to 6)), 1100))),
        scene("camera.eye", "Watching eye", K, "An eye that looks around and blinks",
            anim("Eye", listOf(0 to 900, -2 to 700, 2 to 700, 0 to 500).map { (dx, ms) -> fd(EYE.plus(fill(1.6, inside = true).shifted(dx, 0)), ms) } + fd(EYE_SHUT, 130))),
        scene("camera.smile", "Say cheese", K, "A grin with a cheeky wink",
            anim("Face", blinkTo(SMILE, SMILE_WINK, 1500, 350))),
        scene("camera.flash", "Paparazzi", K, "A camera that keeps flashing",
            still("Camera", CAMERA, opacity = 0.8f),
            gen("Flash", GeneratorKind.BURST, "periodMs" to 700, "spokes" to 12, startMs = 1100, endMs = 1800), cycleMs = 2200),
        scene("camera.thirds", "Rule of thirds", K, "A framing grid with a subject wandering through it",
            still("Grid", Frame.of(IntArray(MatrixSpec.CELLS) { if (MatrixSpec.isLit(it) && (it % 13 == 4 || it % 13 == 8 || it / 13 == 4 || it / 13 == 8)) 60 else 0 })),
            still("Subject", cells(6 to 6, 5 to 6, 7 to 6, 6 to 5, 6 to 7), keys = listOf(Keyframe(0, -2, -2), Keyframe(900, -2, -2), Keyframe(1600, 2, -2), Keyframe(2500, 2, -2), Keyframe(3200, 2, 2), Keyframe(4100, 2, 2), Keyframe(4800, -2, -2)))),
        scene("camera.reel", "Film strip", K, "Sprocket holes running past a glowing frame",
            anim("Strip", (0 until 3).map { k ->
                val f = MutableFrame()
                for (y in 0 until 13) { if ((y + 3 - k) % 3 != 0) { f[2, y] = 190; f[10, y] = 190 } }
                fd(masked(f), 110)
            }),
            gen("Picture", GeneratorKind.SPARKLE, "density" to 0.6, "fadeMs" to 220, opacity = 0.5f, blend = BlendMode.MAX),
            still("Gate", art("", "..#.......#", "..#.......#").plus(box(4, 3, 8, 9)).plus(box(2, 0, 2, 12)).plus(box(10, 0, 10, 12)), blend = BlendMode.MASK)),
        scene("camera.lens", "Lens flare", K, "Light sliding across coated glass",
            gen("Glass", GeneratorKind.AURORA, "periodMs" to 3600, "count" to 26, opacity = 0.6f),
            still("Barrel", ring(1.0, 170)), gen("Glint", GeneratorKind.ORBIT, "periodMs" to 3600, "tail" to 5)),
        scene("camera.timecode", "Timecode", K, "How long the camera has been rolling",
            widget("Time", WidgetKind.TIMER), gen("Tally", GeneratorKind.HEARTBEAT, "periodMs" to 1000, "ring" to 1, "max" to 90)),
        scene("camera.zoom", "Zoom", K, "Rings rushing past as the lens pushes in",
            gen("Rings", GeneratorKind.RIPPLE, "periodMs" to 1600, "rings" to 3, "width" to 0.9), still("Centre", cells(6 to 6))),
    )

    private fun masked(f: MutableFrame): Frame = f.toFrame().let { fr -> Frame.of(IntArray(MatrixSpec.CELLS) { if (MatrixSpec.isLit(it)) fr[it] else 0 }) }

    private fun box(x0: Int, y0: Int, x1: Int, y1: Int, v: Int = 255): Frame =
        Frame.of(IntArray(MatrixSpec.CELLS) { if (MatrixSpec.isLit(it) && it % 13 in x0..x1 && it / 13 in y0..y1) v else 0 })

    // ---- clock --------------------------------------------------------------------------------

    private val clocks = listOf(
        scene("clock.day", "Day and date", SceneCategory.CLOCK, "The weekday over the date",
            text("Day", "{time:EEE}", y = 1), text("Date", "{time:dd}", y = 7)),
        scene("clock.stars", "Night sky", SceneCategory.CLOCK, "Stars twinkling faintly round the time",
            gen("Stars", GeneratorKind.SPARKLE, "density" to 0.1, "fadeMs" to 2400, opacity = 0.3f),
            widget("Clock", WidgetKind.CLOCK_STACKED, "font" to "3x5")),
        scene("clock.aurora", "Aurora clock", SceneCategory.CLOCK, "Bold digits over slow ribbons of light",
            gen("Lights", GeneratorKind.AURORA, "periodMs" to 9000, "count" to 26, opacity = 0.22f),
            widget("Clock", WidgetKind.CLOCK_STACKED)),
        scene("clock.tide", "Minute tide", SceneCategory.CLOCK, "The hour, with a tide that rises through the minutes",
            widget("Tide", WidgetKind.LEVEL_FILL, "value" to "{time:mm}", "wave" to "true", opacity = 0.45f),
            *number("{time:HH}", small = false)),
        scene("clock.hands", "Bare hands", SceneCategory.CLOCK, "Just the hands; no seconds, no fuss",
            widget("Clock", WidgetKind.CLOCK_ANALOG, "seconds" to "false")),
    )

    // ---- calls --------------------------------------------------------------------------------

    private const val CALLER = "{call.name:CALL}"
    private val calls = listOf(
        scene("call.fireworks", "Celebration", SceneCategory.CALL, "Fireworks behind the caller's name",
            gen("Fireworks", GeneratorKind.FIREWORKS, "periodMs" to 1600, opacity = 0.5f), text("Caller", CALLER, mode = TextMode.MARQUEE, speed = 12f)),
        scene("call.storm", "Urgent", SceneCategory.CALL, "Lightning and a phone that won't sit still",
            gen("Lightning", GeneratorKind.LIGHTNING, "periodMs" to 900, "count" to 2, opacity = 0.45f), anim("Phone", Art.rattle(Art.HANDSET.shifted(3, 0), 250))),
        scene("call.warp", "Incoming", SceneCategory.CALL, "The name flying at you out of warp",
            gen("Stars", GeneratorKind.WARP, "periodMs" to 1200, "count" to 16, opacity = 0.55f), text("Caller", CALLER, mode = TextMode.MARQUEE, speed = 13f)),
        scene("call.heart", "Someone special", SceneCategory.CALL, "A beating heart inside soft ripples",
            gen("Ripples", GeneratorKind.RIPPLE, "periodMs" to 1200, opacity = 0.3f),
            anim("Heart", listOf(fd(HEART, 120), fd(HEART.scaled(0.45), 130), fd(HEART, 120), fd(HEART.scaled(0.45), 830)))),
        scene("incall.helix", "Two voices", SceneCategory.IN_CALL, "Two strands winding round each other",
            gen("Voices", GeneratorKind.HELIX, "periodMs" to 3600, "count" to 24)),
        scene("incall.orbit", "Timer orbit", SceneCategory.IN_CALL, "Call length inside a slow comet",
            gen("Comet", GeneratorKind.ORBIT, "periodMs" to 6000, "tail" to 8, opacity = 0.6f), widget("Timer", WidgetKind.TIMER)),
        scene("incall.chat", "Chatting", SceneCategory.IN_CALL, "A speech bubble typing away",
            still("Bubble", BUBBLE, opacity = 0.75f), anim("Dots", (0..3).map { k -> fd(if (k == 0) Frame.BLANK else cells(*(1..k).map { 2 + it * 2 to 4 }.toTypedArray()), 320) })),
        scene("incall.pulsar", "Presence", SceneCategory.IN_CALL, "A quiet ring breathing while you talk",
            gen("Ring", GeneratorKind.PULSAR, "periodMs" to 4200, "count" to 30, opacity = 0.6f)),
    )

    // ---- music --------------------------------------------------------------------------------

    private fun reels(k: Int): Frame {
        val f = box(1, 3, 11, 9).toMutable()
        for (y in 4..8) for (x in 2..10) f[x, y] = 0
        val spoke = if (k % 2 == 0) listOf(0 to 1, 0 to -1) else listOf(1 to 0, -1 to 0)
        for (cx in listOf(4, 8)) { f[cx, 6] = 255; spoke.forEach { (dx, dy) -> f[cx + dx, 6 + dy] = 170 } }
        return f.toFrame()
    }
    private val U = SceneCategory.MUSIC
    private val musics = listOf(
        scene("music.cassette", "Cassette", U, "Two reels turning in a tape deck", anim("Tape", (0..1).map { fd(reels(it), 260) })),
        scene("music.speaker", "Subwoofer", U, "A speaker cone thumping on the beat",
            still("Rim", circle(6.0, 150)), anim("Cone", listOf(3.4, 4.2, 3.8, 3.2, 2.8, 2.8).map { fd(circle(it).plus(fill(1.4, inside = true)), 80) })),
        scene("music.spectrum", "Spectrum", U, "Wall-to-wall bars, no gaps",
            gen("Bars", GeneratorKind.EQUALIZER, "bars" to 13, "gap" to 0, "speed" to 1.7, seed = 4)),
        scene("music.fireworks", "Finale", U, "Fireworks for the big chorus", gen("Fireworks", GeneratorKind.FIREWORKS, "periodMs" to 1500, "count" to 18)),
        scene("music.disco", "Disco ball", U, "Glints sweeping round a mirror ball",
            gen("Glints", GeneratorKind.SPARKLE, "density" to 0.45, "fadeMs" to 420, seed = 3), gen("Beam", GeneratorKind.SPIN, "periodMs" to 2600, "arms" to 4, "trail" to 1.0, blend = BlendMode.MULTIPLY),
            still("Edge", ring(1.0, 70))),
        scene("music.lava", "Lava lamp", U, "Slow light for slow songs", gen("Lava", GeneratorKind.AURORA, "periodMs" to 5200, "count" to 34), gen("Bubbles", GeneratorKind.RISE, "count" to 4, "speed" to 1.6, opacity = 0.5f)),
        scene("music.stage", "Stage fire", U, "Pyro along the front with the title on top",
            gen("Pyro", GeneratorKind.FLAME, "amp" to 0.3, "periodMs" to 90, opacity = 0.7f), text("Title", "{media.title:MUSIC}", y = 2, mode = TextMode.MARQUEE, speed = 9f)),
    )

    // ---- progress -----------------------------------------------------------------------------

    private val P = SceneCategory.PROGRESS
    private val progresses = listOf(
        scene("progress.warp", "Hyperspace", P, "Stars rushing past the percent", gen("Stars", GeneratorKind.WARP, "periodMs" to 1600, "count" to 18), *number(PROGRESS)),
        scene("progress.van", "On its way", P, "A van bouncing along the road, percent on top",
            text("Percent", PROGRESS, y = 0), anim("Van", listOf(0, 1).map { fd(VAN.shifted(0, 1 - it), 220) }, opacity = 0.85f),
            anim("Road", (0..3).map { k -> fd(cells(*(2..10).filter { (it + k) % 4 < 2 }.map { it to 11 }.toTypedArray(), v = 130), 110) })),
        scene("progress.rain", "Filling up", P, "Rain topping up the percent",
            widget("Pool", WidgetKind.LEVEL_FILL, "value" to PROGRESS, "wave" to "true", opacity = 0.3f), gen("Rain", GeneratorKind.RAIN, "periodMs" to 1500, opacity = 0.6f), *number(PROGRESS)),
        scene("progress.orbit", "Spark ring", P, "A ring that fills, with a comet racing over it",
            widget("Ring", WidgetKind.PROGRESS_RING, "value" to PROGRESS, "dim" to "0", "sweep" to "true", opacity = 0.45f),
            gen("Comet", GeneratorKind.ORBIT, "periodMs" to 1500, "tail" to 5), widget("Number", WidgetKind.BIG_VALUE, "value" to PROGRESS)),
        scene("progress.gravity", "Assembling", P, "Pieces falling into place round the percent", gen("Pieces", GeneratorKind.GRAVITY, "periodMs" to 2200, "count" to 16), *number(PROGRESS)),
    )

    // ---- notifications (short, with an end) -------------------------------------------------------

    private val N = SceneCategory.NOTIFICATION
    private val notifications = listOf(
        Kit.look("notification.mail", "Envelope", N, "A letter lands", with(Kit) { icon("Envelope", ENVELOPE).enter(Transition.BOUNCE, 420).exit(Transition.FADE, 220) }, len = 1200),
        (Art.fadeIn(BUBBLE, 3) + (1..3).map { k -> fd(BUBBLE.plus(cells(*(1..k).map { 2 + it * 2 to 4 }.toTypedArray())), 150) } + fd(BUBBLE.plus(cells(4 to 4, 6 to 4, 8 to 4)), 300) + Art.fadeOut(BUBBLE, 4))
            .play("notification.bubble", "Message", N, "A speech bubble types out"),
        scene("notification.zap", "Zap", N, "One quick bolt", gen("Bolt", GeneratorKind.LIGHTNING, "periodMs" to 900, "count" to 1, seed = 9), cycleMs = 900),
        scene("notification.meteor", "Meteor", N, "A shower of streaks, gone in a second", gen("Meteors", GeneratorKind.METEORS, "periodMs" to 1000, "count" to 7, keys = fade(100, 700, 1000)), cycleMs = 1000),
        scene("notification.firework", "Firework", N, "One rocket, one bang", gen("Firework", GeneratorKind.FIREWORKS, "periodMs" to 1500, "count" to 16, seed = 6), cycleMs = 1500),
        Kit.look("notification.heart", "Double tap", N, "Two quick heartbeats", with(Kit) { icon("Heart", HEART).fx(EffectKind.PULSE, 0.75f, 300).exit(Transition.FADE, 200) }, len = 800),
    )

    // ---- while something's happening ----------------------------------------------------------------

    private val S = SceneCategory.SEARCHING
    private val ongoing = listOf(
        scene("search.magnifier", "Magnifier", S, "A magnifying glass looking round the room",
            still("Glass", MAGNIFIER, keys = listOf(Keyframe(0, 0, 0), Keyframe(500, 1, 0), Keyframe(1000, 1, 1), Keyframe(1500, 0, 1), Keyframe(2000, 0, 0)))),
        scene("search.wormhole", "Wormhole", S, "Everything spiralling in, looking for a way through", gen("Spiral", GeneratorKind.GRAVITY, "periodMs" to 2200, "count" to 26)),
        scene("search.sonar", "Sonar", S, "Pings going out, echoes twinkling back",
            gen("Ping", GeneratorKind.RIPPLE, "periodMs" to 2200, "width" to 0.8), gen("Echo", GeneratorKind.SPARKLE, "density" to 0.04, "fadeMs" to 900, seed = 8, opacity = 0.8f), still("Ship", cells(6 to 6))),
        scene("search.helix", "Handshake", S, "Two signals twisting together", gen("Signals", GeneratorKind.HELIX, "periodMs" to 1600, "count" to 22)),
        scene("alarm.fireworks", "Good morning", SceneCategory.ALARM, "Fireworks round the time, until you're up",
            gen("Fireworks", GeneratorKind.FIREWORKS, "periodMs" to 1300, "count" to 18, opacity = 0.6f), widget("Clock", WidgetKind.CLOCK_STACKED, "font" to "3x5")),
        scene("alarm.storm", "Thunder", SceneCategory.ALARM, "Hard to sleep through", gen("Thunder", GeneratorKind.LIGHTNING, "periodMs" to 600, "count" to 3)),
        scene("alarm.eyes", "Wakey wakey", SceneCategory.ALARM, "Sleepy eyes snapping open",
            anim("Eyes", listOf(fd(EYE_SHUT, 700), fd(EYE.plus(fill(1.6, inside = true)), 140), fd(EYE_SHUT, 260), fd(EYE.plus(fill(2.2, inside = true)), 900)))),
        scene("alarm.rocket", "Lift-off", SceneCategory.ALARM, "A rocket shaking on its pad",
            gen("Exhaust", GeneratorKind.FLAME, "amp" to 0.22, "periodMs" to 70), anim("Rocket", listOf(0, 1, 0, -1).map { fd(ROCKET.shifted(it, 0), 70) }, blend = BlendMode.NORMAL)),
        scene("timer.candle", "Candle", SceneCategory.TIMER, "A candle flickering while time passes",
            still("Candle", CANDLE, opacity = 0.6f),
            anim("Flame", listOf(
                cells(6 to 5, 6 to 4, 5 to 4, 7 to 4, 6 to 3, 6 to 2), cells(6 to 5, 6 to 4, 7 to 4, 6 to 3, 7 to 2), cells(6 to 5, 6 to 4, 5 to 4, 7 to 4, 6 to 3), cells(6 to 5, 6 to 4, 5 to 4, 6 to 3, 5 to 2),
            ).map { fd(it, 150) })),
        scene("timer.elapsed", "Elapsed", SceneCategory.TIMER, "How long it has been running, inside a tick",
            widget("Time", WidgetKind.TIMER), gen("Tick", GeneratorKind.ORBIT, "periodMs" to 12_000, "tail" to 4, opacity = 0.5f)),
        scene("timer.sand", "Sandstorm", SceneCategory.TIMER, "Grains pouring down the glass", gen("Sand", GeneratorKind.RAIN, "periodMs" to 2600, "count" to 24, opacity = 0.7f)),
        scene("nav.pin", "Map pin", SceneCategory.NAVIGATION, "A pin hopping on the spot",
            anim("Pin", listOf(0, -1, -1, 0).map { fd(PIN.shifted(0, it), 130) } + fd(PIN, 700)), anim("Shadow", listOf(255, 110, 110, 255).map { fd(cells(4 to 12, 5 to 12, 7 to 12, 8 to 12, v = it), 130) } + fd(cells(4 to 12, 5 to 12, 7 to 12, 8 to 12), 700), opacity = 0.45f)),
        scene("nav.warp", "Open road", SceneCategory.NAVIGATION, "The world streaming past", gen("World", GeneratorKind.WARP, "periodMs" to 1900, "count" to 22)),
        scene("nav.radar", "Waypoint", SceneCategory.NAVIGATION, "A beam sweeping over your next stop",
            gen("Beam", GeneratorKind.SPIN, "periodMs" to 2400, "trail" to 1.4, opacity = 0.5f), anim("Stop", Art.breathing(cells(8 to 3, 9 to 3, 8 to 4, 9 to 4), 1200, 0.2)), still("You", cells(6 to 6, 5 to 7, 6 to 7, 7 to 7))),
        scene("rec.vu", "Studio meter", SceneCategory.RECORDING, "Fat level meters, jumping",
            gen("Meter", GeneratorKind.EQUALIZER, "bars" to 3, "gap" to 1, "speed" to 2.2, seed = 21)),
        scene("rec.pulsar", "Voiceprint", SceneCategory.RECORDING, "A ring that ripples like a voice", gen("Voice", GeneratorKind.PULSAR, "periodMs" to 1100, "count" to 34), still("Mic", cells(6 to 5, 6 to 6, 6 to 7))),
        scene("rec.tape", "Tape", SceneCategory.RECORDING, "Reels turning with a tally light", anim("Tape", (0..1).map { fd(reels(it), 200) }, opacity = 0.7f), anim("Tally", Art.breathing(cells(6 to 1, 6 to 0), 1000, 0.0))),
    )

    // ---- one-shots ----------------------------------------------------------------------------

    private fun burstIn(id: String, name: String, c: SceneCategory, about: String, icon: Frame, effect: GeneratorKind = GeneratorKind.FOUNTAIN) = scene(
        id, name, c, about,
        gen("Sparks", effect, "periodMs" to 1600, "count" to 18, opacity = 0.65f, keys = fade(120, 1100, 1700)),
        still("Halo", thick(icon), blend = BlendMode.SUBTRACT, startMs = 150), still("Icon", icon, startMs = 150, keys = fade(200, 1250, 1650)), cycleMs = 1800,
    )

    /** [icon] fattened by one LED, for cutting a dark halo. */
    private fun thick(icon: Frame): Frame = (-1..1).flatMap { dx -> (-1..1).map { dy -> icon.shifted(dx, dy) } }.reduce { a, b -> a.plus(b) }

    private val successes = listOf(
        scene("success.fireworks", "Fireworks", SceneCategory.SUCCESS, "Worth celebrating", gen("Fireworks", GeneratorKind.FIREWORKS, "periodMs" to 1200, "count" to 18, keys = fade(0, 1900, 2300)), cycleMs = 2300),
        burstIn("success.star", "Gold star", SceneCategory.SUCCESS, "A star in a shower of sparks", STAR),
        burstIn("success.trophy", "Trophy", SceneCategory.SUCCESS, "First place, with confetti", TROPHY),
        Kit.look("success.thumb", "Thumbs up", SceneCategory.SUCCESS, "A thumb pops up", with(Kit) { icon("Thumb", THUMB).enter(Transition.PUSH_UP, 360).exit(Transition.FADE, 270) }, Kit.flashRing(340), len = 1500),
        (Art.fadeIn(SMILE, 4) + fd(SMILE, 450) + fd(SMILE_WINK, 260) + fd(SMILE, 450) + Art.fadeOut(SMILE)).play("success.smile", "Wink", SceneCategory.SUCCESS, "All good, with a wink"),
        Kit.look("success.heart", "Heart", SceneCategory.SUCCESS, "Three happy beats", with(Kit) { icon("Heart", HEART).fx(EffectKind.PULSE, 0.7f, 280).exit(Transition.FADE, 270) }, len = 1200),
    )
    private val failures = listOf(
        scene("fail.storm", "Short circuit", SceneCategory.FAILURE, "Two strikes and it's out", gen("Strikes", GeneratorKind.LIGHTNING, "periodMs" to 700, "count" to 3, seed = 2), cycleMs = 1400),
        Kit.look("fail.skull", "Skull", SceneCategory.FAILURE, "Dead. Very dead.", with(Kit) { icon("Skull", SKULL).enter(Transition.FADE, 120).fx(EffectKind.SHAKE, 0.5f, 1400).exit(Transition.FADE, 270) }, len = 1400),
        (Art.fadeIn(HEART, 3) + fd(HEART, 300) + fd(HEART_BROKEN, 120) + fd(HEART_BROKEN.shifted(0, 1), 120) + fd(HEART_BROKEN, 600) + Art.fadeOut(HEART_BROKEN)).play("fail.heart", "Heartbreak", SceneCategory.FAILURE, "A heart cracks in two"),
        Kit.look("fail.sad", "Sad face", SceneCategory.FAILURE, "A slow, sorry head-shake", with(Kit) { icon("Face", SAD).enter(Transition.FADE, 160).fx(EffectKind.WOBBLE, 0.3f, 600).exit(Transition.FADE, 270) }, len = 1500),
        (APERTURE.map { fd(fill(it, inside = true, v = 220), 45) } + fd(cells(6 to 6), 260) + fd(Frame.BLANK, 120)).play("fail.implode", "Implode", SceneCategory.FAILURE, "Everything collapses to one LED"),
    )
    private val links = listOf(
        scene("connect.surge", "Power surge", SceneCategory.CONNECTED, "Energy rushes in and leaves your battery level",
            gen("Rush", GeneratorKind.GRAVITY, "periodMs" to 900, "count" to 30, endMs = 900), gen("Shockwave", GeneratorKind.BURST, "periodMs" to 600, "spokes" to 14, startMs = 800, endMs = 1400),
            *number(BATTERY, small = false, startMs = 900, keys = fade(150, 1150, 1500)), cycleMs = 2400),
        scene("connect.volt", "Jump start", SceneCategory.CONNECTED, "One bolt, then the battery level",
            gen("Bolt", GeneratorKind.LIGHTNING, "periodMs" to 1000, "count" to 2, seed = 12, endMs = 1000), *number(BATTERY, small = false, startMs = 350, keys = fade(250, 1250, 1650)), cycleMs = 2000),
        scene("connect.helix", "Entangled", SceneCategory.CONNECTED, "Two strands spin up and flash", gen("Strands", GeneratorKind.HELIX, "periodMs" to 900, "count" to 24, keys = fade(250, 1100, 1300)), gen("Flash", GeneratorKind.RIPPLE, "periodMs" to 600, startMs = 1100), cycleMs = 1700),
        scene("connect.warp", "Arrival", SceneCategory.CONNECTED, "Drops out of warp with a ring", gen("Stars", GeneratorKind.WARP, "periodMs" to 700, "count" to 26, keys = fade(0, 700, 900)), anim("Ring", Art.ringComplete(), once = true, startMs = 650), cycleMs = 1900),
        scene("disconnect.drain", "Power down", SceneCategory.DISCONNECTED, "The battery level, burning out",
            gen("Embers", GeneratorKind.FLAME, "amp" to 0.5, opacity = 0.7f, keys = fade(0, 500, 1700)), *number(BATTERY, small = false, keys = fade(0, 1100, 1700)), cycleMs = 1800),
        (listOf(fd(disc(200), 90)) + listOf(4, 3, 2, 1, 0).map { fd(box(0, 6 - it, 12, 6 + it), 40) } + listOf(4, 3, 1).map { fd(box(6 - it, 6, 6 + it, 6), 50) } + fd(cells(6 to 6), 260) + fd(cells(6 to 6, v = 90), 140) + fd(Frame.BLANK, 80))
            .play("disconnect.tv", "TV off", SceneCategory.DISCONNECTED, "The picture collapses to a dot"),
        scene("disconnect.blackhole", "Black hole", SceneCategory.DISCONNECTED, "Swallowed, then silence", gen("Matter", GeneratorKind.GRAVITY, "periodMs" to 1300, "count" to 30, keys = fade(0, 900, 1400)), cycleMs = 1500),
        scene("disconnect.drift", "Drift away", SceneCategory.DISCONNECTED, "Sparks float off the top", gen("Sparks", GeneratorKind.RISE, "count" to 16, "speed" to 9, keys = fade(0, 500, 1400)), cycleMs = 1500),
    )
    private val alerts = listOf(
        scene("alert.level", "Running on empty", SceneCategory.ALERT, "The exact level, blinking over embers",
            gen("Embers", GeneratorKind.FLAME, "amp" to 0.15, opacity = 0.5f),
            *number(BATTERY, small = false, keys = listOf(Keyframe(0, opacity = 1f), Keyframe(420, opacity = 1f), Keyframe(480, opacity = 0.2f), Keyframe(720, opacity = 0.2f), Keyframe(780, opacity = 1f))), cycleMs = 2340),
        (ZZZ.runningFold(Frame.BLANK) { a, z -> a.plus(z) }.drop(1).map { fd(it, 320) } + fd(ZZZ.reduce { a, z -> a.plus(z) }, 500) + Art.fadeOut(ZZZ.reduce { a, z -> a.plus(z) })).play("alert.zzz", "Zzz", SceneCategory.ALERT, "Three sleepy Zs"),
        Kit.look("alert.ghost", "Ghost", SceneCategory.ALERT, "Someone's gone quiet", with(Kit) { icon("Ghost", GHOST).enter(Transition.PUSH_UP, 420).fx(EffectKind.WOBBLE, 0.3f, 900).exit(Transition.DISSOLVE, 400) }, len = 1700),
        scene("alert.siren", "Red alert", SceneCategory.ALERT, "Beams and a warning sign", gen("Beams", GeneratorKind.SPIN, "periodMs" to 700, "arms" to 2, "trail" to 1.2, opacity = 0.55f, keys = fade(80, 1700, 2000)), still("Halo", thick(Art.EXCLAIM), blend = BlendMode.SUBTRACT), still("Sign", Art.EXCLAIM), cycleMs = 2100),
        scene("alert.meteor", "Take-off", SceneCategory.ALERT, "Streaking away into the dark", gen("Streaks", GeneratorKind.METEORS, "periodMs" to 900, "count" to 12, keys = fade(80, 1100, 1500)), cycleMs = 1600),
    )

    val scenes: List<Scene> = clocks + charging + calls + camera + musics + progresses + notifications + ongoing + successes + failures + links + alerts
}
