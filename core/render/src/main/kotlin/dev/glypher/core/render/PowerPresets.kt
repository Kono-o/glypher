package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.EffectKind.GLOW
import dev.glypher.core.model.EffectKind.SPARKS
import dev.glypher.core.model.FrameData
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
import dev.glypher.core.render.Kit.icon
import dev.glypher.core.render.Kit.look
import dev.glypher.core.render.Kit.widget
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Plugging in, by the kind of charger, and battery saver going on and off. In the drawings `#` is full
 * light and `1`…`9` dimmer; rows are the full 13 wide.
 */
object PowerPresets {
    private const val LEVEL = "{battery.level}"

    /** [rows] drawn from row [dy] down (negative starts above the top), dimmed to [v]. */
    private fun g(rows: List<String>, dy: Int = 0, dx: Int = 0, v: Int = 255): Frame = Frame.of(
        IntArray(MatrixSpec.CELLS) { i ->
            val c = rows.getOrNull(i / 13 - dy)?.getOrNull(i % 13 - dx) ?: '.'
            val full = if (c == '#') 255 else if (c.isDigit()) (c - '0') * 25 else 0
            if (MatrixSpec.isLit(i)) full * v / 255 else 0
        },
    )

    private infix fun Frame.on(other: Frame) = Frame.of(IntArray(MatrixSpec.CELLS) { maxOf(this[it], other[it]) })

    private val socket = listOf("2222222222222", "1111111111111")

    /** A plug rising into the socket along the top, then charge running up its cable. */
    private fun pushIn(plug: List<String>, start: Int = 9, end: Int = 1, cable: Int = 6): List<FrameData> {
        val wall = g(socket)
        val rise = (start downTo end).map { fd(g(plug, it) on wall, 70) }
        val home = g(plug, end) on wall
        val pulses = (12 downTo end + plug.size - 3).map { y ->
            fd(home on Frame.of(IntArray(MatrixSpec.CELLS) { if (it == y * 13 + cable && MatrixSpec.isLit(it)) 255 else 0 }), 90)
        }
        return rise + fd(home on g(listOf("3333333333333")), 120) + pulses + fd(home, 900)
    }

    /** The plug sliding out of the socket and down away. */
    private fun pullOut(plug: List<String>, end: Int = 1): List<FrameData> {
        val wall = g(socket)
        val spark = g(listOf("", "....3.#.3....", ".....3.3....."), end - 1)
        return listOf(fd(g(plug, end) on wall, 300), fd(g(plug, end + 1) on wall on spark, 90)) +
            (end + 2..13).map { fd(g(plug, it) on wall, 60) } + fd(wall, 500)
    }

    private val usbC = listOf(
        "....#####....", "....#222#....", "....#####....", "...#######...", "...#######...", "...#######...", "....#####....",
        "......#......", "......#......", "......#......", "......#......",
    )
    private val twoPin = listOf(
        "....#...#....", "....#...#....", "...2#2.2#2...", "..#########..", "..#########..", "..#########..", "...#######...",
        "....#####....", "......#......", "......#......", "......#......",
    )
    private val threePin = listOf(
        "...#..#..#...", "...#..#..#...", "..#########..", "..#########..", "..##33333##..", "..#########..", "...#######...",
        "......#......", "......#......", "......#......",
    )
    private val carPlug = listOf(
        "......#......", ".....###.....", "....#####....", "....#3#3#....", "....#####....", "....#3#3#....", "...#######...",
        "...##222##...", "...#######...", "......#......", "......#......",
    )
    private val phone = listOf("....#####....", "....#222#....", "....#222#....", "....#222#....", "....#222#....", "....#222#....", "....#####....")
    private val pad = listOf("..#########..", "...3333333...")

    /** A phone lowered onto a charging pad, then waves of charge lifting off the pad. */
    private val wireless: List<FrameData> = run {
        val base = g(pad, 10)
        val drop = (-7..3).map { fd(g(phone, it) on base, 70) }
        val waves = listOf("..3.......3..", ".3.........3.", "3...........3").mapIndexed { i, w -> fd(g(phone, 3) on base on g(listOf(w), 9 - i), 160) }
        drop + waves + waves + fd(g(phone, 3) on base, 900)
    }

    /** A ring of magnets closing in until it clicks. */
    private fun ringAt(r: Double, v: Int = 255): Frame = Frame.of(
        IntArray(MatrixSpec.CELLS) { i -> if (MatrixSpec.isLit(i) && abs(hypot(i % 13 - 6.0, i / 13 - 6.0) - r) < 0.55) v else 0 },
    )
    private val snap: List<FrameData> =
        listOf(6.5, 5.8, 5.1, 4.5, 4.0).map { fd(ringAt(it, 140), 70) } + fd(ringAt(4.0) on ringAt(5.0, 120), 90) + fd(ringAt(4.0), 700)

    /** A power bank, its cable, and charge running to a phone. */
    private val bank: List<FrameData> = run {
        val still = g(listOf("", "", "", "", "..###...####.", "..#3#...#22#.", "..#3#...#22#.", "..#3#...#22#.", "..###...####.", ""))
        (5..7).map { x -> fd(still on Frame.of(IntArray(MatrixSpec.CELLS) { if (it == 6 * 13 + x) 255 else 0 }), 160) } + fd(still, 400)
    }

    /** A needle on a half dial: [from] to [to], 0 is far left and 1 far right. */
    private fun gauge(from: Double, to: Double, steps: Int = 8, ms: Int = 90): List<FrameData> {
        fun needle(t: Double): Frame {
            val a = PI * (1 - t)
            val f = IntArray(MatrixSpec.CELLS)
            for (i in 0 until MatrixSpec.CELLS) {
                val x = i % 13 - 6.0
                val y = 9.0 - i / 13
                val d = hypot(x, y)
                if (y >= 0 && abs(d - 5.5) < 0.55) f[i] = 80
            }
            for (k in 0..10) {
                val r = k * 0.45
                val x = (6 + r * cos(a)).roundToInt()
                val y = (9 - r * sin(a)).roundToInt()
                f[y * 13 + x] = 255
            }
            return Frame.of(IntArray(MatrixSpec.CELLS) { if (MatrixSpec.isLit(it)) f[it] else 0 })
        }
        return (0..steps).map { fd(needle(from + (to - from) * it / steps), ms) } + fd(needle(to), 900)
    }

    private val battery = listOf("", "", "", "", ".#########...", ".#.......##..", ".#.......##..", ".#.......##..", ".#########...")
    private fun cell(fill: Int, v: Int) = g(battery) on g(List(9) { y -> if (y in 5..7) "..${"#".repeat(fill)}" else "" }, v = v)

    private val snail = listOf("", "", "", "", "", ".........#.#.", "...###...#.#.", "..#222#..###.", "..#2#2#..###.", "..#222#.####.", ".###########.")
    private val zs = listOf(listOf(".........###", "..........#.", ".........###"))

    private const val VOL = "{volume.percent}"
    private val A = SceneCategory.ALERT

    /** Shown each time the volume moves: the level, live, the way Nothing's own volume light does it. */
    internal val volume: List<Scene> = listOf(
        look("volume.fill", "Fill", A, "The disc fills to the volume, the number on top",
            widget("Fill", WidgetKind.LEVEL_FILL, "value" to VOL, "from" to "bottom", opacity = 0.45f), *CreativePresets.number(VOL), len = 1600, tags = "volume"),
        look("volume.column", "Column", A, "A plain column rising and falling with the volume",
            widget("Fill", WidgetKind.LEVEL_FILL, "value" to VOL, "from" to "bottom", "speed" to "4"), len = 1600, tags = "volume"),
        look("volume.dial", "Dial", A, "A ring round the number, filled to the volume",
            widget("Ring", WidgetKind.PROGRESS_RING, "value" to VOL, "thick" to "2", "dim" to "20"), *CreativePresets.number(VOL), len = 1600, tags = "volume"),
        look("volume.slider", "Slider", A, "A bar with the volume above it",
            widget("Bar", WidgetKind.BAR, "value" to VOL, "y" to "8", "thick" to "2", "dim" to "25"), len = 1600, tags = "volume"),
        look("volume.knob", "Knob", A, "A needle turning with the volume",
            widget("Dial", WidgetKind.NEEDLE, "value" to VOL, "number" to "false"), len = 1600, tags = "volume"),
        look("volume.speaker", "Speaker", A, "The speaker, with the volume as a ring",
            icon("Speaker", Icons.SPEAKER, opacity = 0.8f), widget("Ring", WidgetKind.PROGRESS_RING, "value" to VOL, "dim" to "20"), len = 1600, tags = "volume"),
        look("volume.rolling", "Counter", A, "Just the number, rolling as it changes",
            widget("Number", WidgetKind.ROLLING, "value" to VOL, "y" to "4", "font" to "4x5"), len = 1600, tags = "volume"),
    )

    private val ON = SceneCategory.CONNECTED
    private val OFF = SceneCategory.DISCONNECTED

    internal val scenes: List<Scene> = volume + listOf(
        look("charger.usbc", "USB-C", ON, "A USB-C plug slots in and charge runs up the cable", anim("Plug", pushIn(usbC), once = true), len = 2200, tags = "charger usb"),
        look("charger.wall", "Wall plug", ON, "A two-pin plug pushed into the wall", anim("Plug", pushIn(twoPin), once = true), len = 2200, tags = "charger wall"),
        look("charger.threepin", "Three-pin", ON, "A chunky three-pin plug goes in", anim("Plug", pushIn(threePin), once = true), len = 2200, tags = "charger wall"),
        look("charger.car", "In the car", ON, "A car charger twisted into the socket", anim("Plug", pushIn(carPlug), once = true), len = 2200, tags = "charger car"),
        look("charger.wireless", "Wireless pad", ON, "The phone set down on a pad, waves of charge rising", anim("Pad", wireless, once = true), len = 2600, tags = "charger wireless"),
        look("charger.magnet", "Magnetic snap", ON, "A ring of magnets closing in until it clicks", anim("Ring", snap, once = true).exit(Transition.FADE), len = 1500, tags = "charger wireless"),
        look("charger.bank", "Power bank", ON, "Charge running from a power bank to the phone", anim("Bank", bank), len = 2400, tags = "charger"),
        look("unplug.usbc", "USB-C out", OFF, "The USB-C plug slides back out", anim("Plug", pullOut(usbC), once = true), len = 1600, tags = "charger usb"),
        look("unplug.wall", "Out of the wall", OFF, "The plug pulled from the wall with a spark", anim("Plug", pullOut(twoPin), once = true), len = 1600, tags = "charger wall"),
        look("unplug.wireless", "Off the pad", OFF, "The phone lifted off its pad", anim("Pad", (3 downTo -7).map { fd(g(phone, it) on g(pad, 10), 60) } + fd(g(pad, 10, v = 90), 500), once = true), len = 1400, tags = "charger wireless"),

        look("saver.snail", "Snail pace", SceneCategory.ALERT, "A snail creeping across", anim("Snail", (-9..2).map { fd(g(snail, dx = it), 160) } + fd(g(snail, dx = 2), 900), once = true), len = 3000, tags = "saver"),
        look("saver.dim", "Dim down", SceneCategory.ALERT, "The battery dims to half", anim("Battery", listOf(255, 210, 165, 120, 90).map { fd(cell(7, it), 220) } + fd(cell(7, 90), 900), once = true), len = 2100, tags = "saver"),
        look("saver.gear", "Low gear", SceneCategory.ALERT, "The needle eases back to slow", anim("Dial", gauge(0.85, 0.2, ms = 120), once = true), len = 2100, tags = "saver"),
        look("saver.sleep", "Battery nap", SceneCategory.ALERT, "The battery dozes off, a Z drifting up",
            icon("Battery", cell(4, 120)).enter(Transition.FADE).exit(Transition.FADE),
            anim("Z", (4 downTo 0).map { fd(g(zs[0], it), 260) }, once = true).at(300, 1900).exit(Transition.FADE), len = 1900, tags = "saver"),
        look("saver.full", "Full beam", SceneCategory.SUCCESS, "The battery goes from dim to blazing", anim("Battery", listOf(90, 140, 200, 255).map { fd(cell(7, it), 140) } + fd(cell(7, 255), 900), once = true).fx(SPARKS, 0.6f, 500), len = 1600, tags = "saver"),
        look("saver.rev", "Rev up", SceneCategory.SUCCESS, "The needle swings back to full speed", anim("Dial", gauge(0.2, 0.95, ms = 60), once = true).fx(GLOW, 0.4f), len = 1500, tags = "saver"),
        look("saver.zoom", "Off the leash", SceneCategory.SUCCESS, "The snail is gone and a bolt takes over",
            icon("Snail", g(snail)).at(0, 600).exit(Transition.PUSH_RIGHT, 300),
            icon("Bolt", Icons.BOLT).at(500, 1800).enter(Transition.ZAP, 350).fx(SPARKS, 0.6f, 500).exit(Transition.FADE),
            widget("Level", WidgetKind.PROGRESS_RING, "value" to LEVEL, "dim" to "16", opacity = 0.4f).at(500, 1800).exit(Transition.FADE), len = 1800, tags = "saver"),
    )
}
