package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.EffectKind.GLOW
import dev.glypher.core.model.EffectKind.SHIMMER
import dev.glypher.core.model.EffectKind.SPARKS
import dev.glypher.core.model.EffectKind.TWINKLE
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.Transition
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.render.Art.fd
import dev.glypher.core.render.Kit.anim
import dev.glypher.core.render.Kit.at
import dev.glypher.core.render.Kit.enter
import dev.glypher.core.render.Kit.exit
import dev.glypher.core.render.Kit.fx
import dev.glypher.core.render.Kit.gen
import dev.glypher.core.render.Kit.icon
import dev.glypher.core.render.Kit.look
import dev.glypher.core.render.Kit.widget
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * More for the moment the phone is plugged in: drawn ones (a socket that smiles, a cable, a hamster
 * wheel, a sprout) and ones built from the particle generators. `#` is full light, `1`…`9` dimmer.
 */
object ChargePresets {
    private const val LEVEL = "{battery.level}"
    private val ON = SceneCategory.CONNECTED

    private fun g(rows: List<String>, dy: Int = 0, dx: Int = 0, v: Int = 255): Frame = Frame.of(
        IntArray(MatrixSpec.CELLS) { i ->
            val c = rows.getOrNull(i / 13 - dy)?.getOrNull(i % 13 - dx) ?: '.'
            val full = if (c == '#') 255 else if (c.isDigit()) (c - '0') * 25 else 0
            if (MatrixSpec.isLit(i)) full * v / 255 else 0
        },
    )
    private infix fun Frame.on(other: Frame) = Frame.of(IntArray(MatrixSpec.CELLS) { maxOf(this[it], other[it]) })
    private fun dots(vararg p: Pair<Int, Int>, v: Int = 255) = Frame.of(
        IntArray(MatrixSpec.CELLS) { i -> if (MatrixSpec.isLit(i) && p.any { (x, y) -> y * 13 + x == i }) v else 0 },
    )
    private fun shape(v: (x: Double, y: Double) -> Double) = Frame.of(
        IntArray(MatrixSpec.CELLS) { i -> if (MatrixSpec.isLit(i)) (v(i % 13 - 6.0, i / 13 - 6.0).coerceIn(0.0, 1.0) * 255).roundToInt() else 0 },
    )

    /** A wall socket with a face: it looks up, blinks, and smiles once it has power. */
    private val socket: List<FrameData> = run {
        val rim = shape { x, y -> if (abs(hypot(x, y) - 5.6) < 0.5) 0.3 else 0.0 }
        val eyes = g(listOf("", "", "", "", "....#...#....", "....#...#....", "....#...#...."))
        val shut = g(listOf("", "", "", "", "", "", "...##...##..."))
        val flat = g(listOf("", "", "", "", "", "", "", "", "", ".....###....."))
        val smile = g(listOf("", "", "", "", "", "", "", "", "...#.....#...", "....#####...."))
        val grin = g(listOf("", "", "", "", "", "", "", "", "...#######...", "....#####....", ".....222....."))
        listOf(
            fd(rim on eyes on flat, 500), fd(rim on shut on flat, 110), fd(rim on eyes on flat, 300),
            fd(rim on eyes on smile, 160), fd(rim on eyes on grin, 220), fd(rim on shut on grin, 140), fd(rim on eyes on grin, 1100),
        )
    }

    /** A cable snaking in from the edge, the plug head arriving in the middle, then charge running down it. */
    private val cable: List<FrameData> = run {
        val path = listOf(0 to 10, 1 to 9, 2 to 8, 3 to 7, 4 to 6, 5 to 6)
        val head = g(listOf("", "", "", "", "", "......###....", "......#####..", "......###...."))
        val reveal = (1..path.size).map { k -> fd(dots(*path.take(k).toTypedArray()), 70) }
        val whole = dots(*path.toTypedArray(), v = 110) on head
        val pulses = (0 until 3).flatMap { (path.indices).map { k -> fd(whole on dots(path[k]), 70) } + fd(whole on g(listOf("", "", "", "", "", "", "...........##")), 90) }
        reveal + fd(dots(*path.toTypedArray()) on head, 260) + pulses + fd(whole, 700)
    }

    /** The battery filling a bar at a time, each new bar flashing as it lands. */
    private val segments: List<FrameData> = run {
        val shell = g(listOf("", "", "", "", ".#########...", ".#.......##..", ".#.......##..", ".#.......##..", ".#########..."))
        fun bar(k: Int, v: Int) = g(List(8) { y -> if (y in 5..7) ".." + ".".repeat(k * 2) + "##" else "" }, v = v)
        val steps = (0 until 4).flatMap { k ->
            val done = (0 until k).fold(shell) { f, j -> f on bar(j, 170) }
            listOf(fd(done on bar(k, 255), 120), fd(done on bar(k, 170), 260))
        }
        val full = (0 until 4).fold(shell) { f, j -> f on bar(j, 170) }
        listOf(fd(shell, 300)) + steps + fd(full on shell, 900)
    }

    /** A hamster wheel turning, the runner bobbing at the bottom. */
    private val wheel: List<FrameData> = (0 until 16).map { k ->
        val a = k * PI / 8 / 3
        val f = shape { x, y ->
            val r = hypot(x, y)
            val rim = if (abs(r - 5.4) < 0.5) 0.9 else 0.0
            val th = atan2(y, x)
            val spoke = (0 until 3).maxOf { s -> val d = ((th - a - s * 2 * PI / 3) % (2 * PI) + 3 * PI) % (2 * PI) - PI; if (abs(d) < 0.16 && r < 5) 0.35 else 0.0 }
            maxOf(rim, spoke, if (r < 1) 0.6 else 0.0)
        }
        val bob = if (k % 2 == 0) 0 else 1
        fd(f on g(listOf("......##.", ".....####", "....#.#.."), dy = 7 + bob, dx = 1), 70)
    }

    /** A sprout pushing up from the soil and opening two leaves. */
    private val sprout: List<FrameData> = run {
        val soil = g(listOf("", "", "", "", "", "", "", "", "", "", "", "..#########..", "...3333333..."))
        val stem = (0..5).map { h -> g(List(11) { y -> if (y > 10 - h) "......#......" else "" }) }
        val leaves = listOf(
            g(listOf("", "", "", "", "", ".....#.#.....")),
            g(listOf("", "", "", "", "...##...##...", "....##.##....")),
            g(listOf("", "", "", "..##.....##..", ".####...####.", "..####.####..")),
        )
        stem.map { fd(soil on it, 140) } + leaves.map { fd(soil on stem.last() on it, 200) } + fd(soil on stem.last() on leaves.last(), 900)
    }

    /** The sun's rays turning while drops of light fall into a bar along the bottom. */
    private val solar: List<FrameData> = (0 until 18).map { k ->
        val a = k * PI / 18
        val sun = shape { x, y ->
            val dx = x; val dy = y + 2.5
            val r = hypot(dx, dy)
            if (r < 1.6) 1.0 else if (r < 3.4 && abs(((atan2(dy, dx) - a) * 4 / PI % 1 + 1) % 1 - 0.5) < 0.14 && r > 2.4) 0.8 else 0.0
        }
        val drop = dots(4 to 5 + (k % 6), 8 to 5 + ((k + 3) % 6), v = 160)
        val fill = (k * 9 / 17)
        fd(sun on drop on g(listOf("", "", "", "", "", "", "", "", "", "", "", "..${"#".repeat(fill)}"), v = 200), 110)
    }

    private val L = { name: String -> widget(name, WidgetKind.BIG_VALUE, "value" to LEVEL) }

    internal val scenes: List<Scene> = listOf(
        look("charger.socket", "Happy socket", ON, "The socket looks up, blinks and grins", anim("Face", socket, once = true).exit(Transition.FADE), len = 2600, tags = "charger cute"),
        look("charger.cable", "Cable in", ON, "A cable snakes in and charge runs along it", anim("Cable", cable, once = true).exit(Transition.FADE), len = 2400, tags = "charger"),
        look("charger.segments", "Bar by bar", ON, "The battery fills a bar at a time", anim("Battery", segments, once = true).exit(Transition.FADE), len = 2300, tags = "charger"),
        look("charger.hamster", "Hamster power", ON, "A runner gets the wheel turning", anim("Wheel", wheel), len = 2400, tags = "charger cute"),
        look("charger.sprout", "Sprout", ON, "Something green comes up for the charge", anim("Sprout", sprout, once = true).exit(Transition.FADE), len = 2300, tags = "charger nature"),
        look("charger.solar", "Sunshine", ON, "The sun turning, light dropping into a bar", anim("Sun", solar), len = 2400, tags = "charger nature"),
        look("charger.gather", "Gather", ON, "Charge drawn in from every side until it flashes into your level",
            gen("Charge", GeneratorKind.CHARGE, "periodMs" to 1500, "count" to 18).at(0, 1500).exit(Transition.FLASH, 200),
            L("Level").at(1400, 2800).enter(Transition.ZOOM, 300).exit(Transition.FADE), len = 2800, tags = "charger particles"),
        look("charger.current", "Current", ON, "Charge climbing up the wires behind a bolt",
            gen("Current", GeneratorKind.CURRENT, "periodMs" to 1100, "lanes" to 4, opacity = 0.55f), icon("Bolt", Icons.BOLT).enter(Transition.ZAP).fx(GLOW, 0.4f).exit(Transition.FADE), len = 2400, tags = "charger particles"),
        look("charger.shockwave", "Shockwave", ON, "A bolt sending rings out across the matrix",
            gen("Rings", GeneratorKind.PULSE_RINGS, "periodMs" to 1400, "rings" to 2, opacity = 0.85f), icon("Bolt", Icons.BOLT).enter(Transition.ZOOM, 260).exit(Transition.FADE), len = 2200, tags = "charger particles"),
        look("charger.drain", "Whirlpool", ON, "Charge circling in round your level",
            gen("Whirl", GeneratorKind.WHIRLPOOL, "periodMs" to 2400, "count" to 24, opacity = 0.85f), *CreativePresets.number(LEVEL), len = 2600, tags = "charger particles"),
        look("charger.strike", "Strike", ON, "Lightning hits, and leaves a glowing bolt",
            gen("Lightning", GeneratorKind.LIGHTNING, "periodMs" to 600, "count" to 2).at(0, 700),
            icon("Bolt", Icons.BOLT).at(600, 2200).enter(Transition.FLASH, 200).fx(GLOW, 0.6f).fx(TWINKLE, 0.3f, 500).exit(Transition.FADE), len = 2200, tags = "charger"),
        look("charger.fizz", "Fizz", ON, "The level fills like a glass, bubbles rising",
            widget("Fill", WidgetKind.LEVEL_FILL, "value" to LEVEL, "wave" to "true", opacity = 0.55f).enter(Transition.WIPE_UP, 600),
            gen("Bubbles", GeneratorKind.RISE, "count" to 8, "speed" to 5), len = 2600, tags = "charger"),
        look("charger.sweep", "Sweep up", ON, "A ring sweeps round to your level, the number inside",
            widget("Ring", WidgetKind.PROGRESS_RING, "value" to LEVEL, "sweep" to "true", "pulse" to "true", "dim" to "14"), *CreativePresets.number(LEVEL), len = 2400, tags = "charger"),
        look("charger.fuel", "Fuel gauge", ON, "The needle swings from empty to your level",
            widget("Dial", WidgetKind.NEEDLE, "value" to LEVEL, "number" to "false"), len = 2200, tags = "charger"),
        look("charger.tesla", "Tesla coil", ON, "Arcs crackling round a hot core",
            gen("Arcs", GeneratorKind.LIGHTNING, "periodMs" to 380, "count" to 2, opacity = 0.8f), gen("Core", GeneratorKind.PULSE_RINGS, "periodMs" to 900, "rings" to 1, opacity = 0.6f), len = 2200, tags = "charger particles"),
        look("charger.orbit", "In orbit", ON, "Comets swinging round your level",
            gen("Comets", GeneratorKind.COMETS, "periodMs" to 2600, "count" to 3, opacity = 0.9f), *CreativePresets.number(LEVEL), len = 2600, tags = "charger particles"),
        look("charger.weld", "Sparks fly", ON, "The plug goes in in a shower of sparks",
            icon("Plug", Art.PLUG).enter(Transition.PUSH_UP, 300).exit(Transition.FADE), gen("Sparks", GeneratorKind.WELDING, "periodMs" to 800, "count" to 18, opacity = 0.7f).at(200, 1500).exit(Transition.FADE), len = 2000, tags = "charger particles"),
        look("charger.pour", "Pour", ON, "Charge pours in from the top and pools up to your level",
            gen("Pour", GeneratorKind.WATERFALL, "periodMs" to 1200, "count" to 20, "width" to 3, opacity = 0.7f).at(0, 1800).exit(Transition.FADE),
            widget("Pool", WidgetKind.LEVEL_FILL, "value" to LEVEL, "wave" to "true", opacity = 0.45f).enter(Transition.WIPE_UP, 1200), len = 2600, tags = "charger particles"),
        look("charger.warp", "Hyperdrive", ON, "Stars stretch past, and you arrive at a bolt",
            gen("Warp", GeneratorKind.WARP, "periodMs" to 900, "count" to 20).at(0, 1300).exit(Transition.FLASH, 200),
            icon("Bolt", Icons.BOLT).at(1200, 2400).enter(Transition.ZOOM, 260).fx(SHIMMER, 0.5f, 700).exit(Transition.FADE), len = 2400, tags = "charger particles"),
        look("charger.recharge", "Recharge", ON, "Your level arrives the way a battery refills",
            L("Level").enter(Transition.RECHARGE, 900).fx(SPARKS, 0.4f, 600).exit(Transition.FADE), len = 2200, tags = "charger"),
        look("charger.coffee", "Refuel", ON, "A hot cup for the phone",
            icon("Cup", Icons.COFFEE).enter(Transition.BOUNCE, 400).exit(Transition.FADE), gen("Steam", GeneratorKind.SMOKE, "periodMs" to 2200, "count" to 5, "wind" to 0.1, opacity = 0.4f), len = 2400, tags = "charger cute"),
        look("charger.stars", "Starlight", ON, "Shooting stars over your level",
            gen("Stars", GeneratorKind.STARFIELD, "periodMs" to 7000, "count" to 18, opacity = 0.5f), gen("Shooting", GeneratorKind.SHOOTING_STARS, "periodMs" to 1600, "count" to 2, opacity = 1f), *CreativePresets.number(LEVEL), len = 2800, tags = "charger particles"),
    )
}
