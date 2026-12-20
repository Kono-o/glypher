package dev.glypher.core.toys

import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.matrix.PixelFont
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class Way { LEFT, RIGHT, UP, DOWN }

/**
 * What the player did since the last step, already turned to how the matrix is being looked at:
 * [tiltX] is the pull to the viewer's right and [tiltY] the pull down the matrix, in g.
 */
class ToyInput(
    /** Seconds since the last step, and since the toy was opened. */
    val dt: Double,
    val now: Double,
    val tiltX: Double = 0.0,
    val tiltY: Double = 1.0,
    /** Pull into the matrix: 1 when it lies flat facing up. */
    val tiltZ: Double = 0.0,
    /** Hardest jolt since the last step, in g. Walking is about 0.3, a proper shake 1.5 and up. */
    val shake: Double = 0.0,
    /** Taps on the matrix, in LED coordinates. */
    val taps: List<Pair<Int, Int>> = emptyList(),
    val swipes: List<Way> = emptyList(),
    /** Volume keys, for playing with the phone face down: up is RIGHT, down is LEFT. */
    val keys: List<Way> = emptyList(),
    /** A finger is on the screen. */
    val held: Boolean = false,
    /** Where [tiltY] was when the round began: however the player likes to hold it counts as level. */
    val rest: Double = 0.5,
    /** Looking at the matrix itself rather than at the screen, so left and right are swapped. */
    val fromBack: Boolean = false,
    /** Degrees clockwise from north. */
    val heading: Double? = null,
    val lux: Double? = null,
    /** Magnetic field in microtesla. The Earth's is 25 to 65. */
    val magnet: Double? = null,
    /** Loudness in dB relative to the loudest the microphone can hear, so always 0 or less. */
    val sound: Double? = null,
) {
    /** Leaning away (below 0) or towards you (above 0) from the resting position. */
    val leanY: Double get() = tiltY - rest
    /** The one-button action: a tap anywhere, or a volume key. */
    val act: Boolean get() = taps.isNotEmpty() || keys.isNotEmpty()
    val flick: Boolean get() = shake > 1.1 || act
}

/** Vibrations, from lightest to strongest, then the two patterns. */
enum class Buzz { TICK, CLICK, THUD, WIN, LOSE }

/** One run of a toy. The host calls [step] then [draw], about 30 times a second. */
abstract class Toy(protected val random: Random, private val options: Map<String, String>) {
    private val pending = ArrayList<Buzz>()

    /** A short line under the matrix: a score, an angle, an answer. */
    open val readout: String get() = ""
    /** Points to keep as a personal best once the round is over; null for toys without points. */
    open val finished: Int? get() = null

    abstract fun step(i: ToyInput)
    abstract fun draw(out: MutableFrame)

    protected fun buzz(b: Buzz) { if (pending.size < 4) pending += b }
    fun takeBuzzes(): List<Buzz> = pending.toList().also { pending.clear() }

    protected fun number(key: String, default: Double): Double = options[key]?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: default
    protected fun choice(key: String, default: String): String = options[key] ?: default
}

/** Anything with a score and an end. A tap after the end starts over. */
abstract class Game(random: Random, options: Map<String, String>) : Toy(random, options) {
    protected var score = 0
    private var over = false
    private var overFor = 0.0
    override val readout get() = if (over) "$score · tap to play again" else "$score"
    override val finished get() = if (over) score else null

    protected abstract fun reset()
    protected abstract fun play(i: ToyInput)
    protected abstract fun paint(out: MutableFrame)

    protected fun end() { if (!over) { over = true; overFor = 0.0; buzz(Buzz.LOSE) } }

    final override fun step(i: ToyInput) {
        if (!over) return play(i)
        overFor += i.dt
        if (overFor > 0.7 && i.act) { over = false; score = 0; reset() }
    }

    final override fun draw(out: MutableFrame) {
        // The last picture blinks, then makes way for the score.
        if (!over || overFor < 0.9 && (overFor * 8).toInt() % 2 == 0) paint(out)
        else if (over && overFor >= 0.9) out.number(score)
    }
}

data class ToyOption(val key: String, val label: String, val default: String, val kind: Kind) {
    sealed interface Kind
    data class Range(val from: Int, val to: Int, val step: Int = 1, val unit: String = "") : Kind
    data class Choice(val values: List<Pair<String, String>>) : Kind
    data class Words(val hint: String) : Kind
}

/** Sensors a toy needs beyond the accelerometer, so nothing else is switched on. */
enum class Sense { HEADING, LIGHT, MAGNET, SOUND }

enum class Shelf(val title: String) { PLAY("Toys"), GAME("Games"), TOOL("Tools") }

data class ToyInfo(
    val id: String,
    val name: String,
    val blurb: String,
    /** How to use it, in one line. */
    val how: String,
    val shelf: Shelf,
    val options: List<ToyOption> = emptyList(),
    val senses: Set<Sense> = emptySet(),
    private val make: (Random, Map<String, String>) -> Toy,
) {
    /** A fresh run, with [chosen] laid over this toy's defaults. */
    fun start(chosen: Map<String, String> = emptyMap(), random: Random = Random.Default): Toy = make(random, options.associate { it.key to it.default } + chosen)

    /** Games keep a best score; for some, less is more. */
    val lowerIsBetter: Boolean get() = id == "reflex"

    /** A tap counts as the finger lands. Elsewhere it waits for the lift, to tell taps from swipes. */
    val quick: Boolean get() = id in QUICK

    private companion object {
        val QUICK = setOf("flap", "stack", "reflex", "tug", "wrap", "launcher", "pond", "sand", "potato", "cradle")
    }
}

// ---- drawing helpers ------------------------------------------------------------------------------

internal typealias Options = Map<String, String>
internal const val N = MatrixSpec.SIZE
internal fun lit(x: Int, y: Int) = MatrixSpec.isLit(x, y)

/** A soft dot at a fractional position. */
/**
 * Squeezes the soft in-between of an edge into a narrow band. On thirteen LEDs full antialiasing
 * reads as blur, and none at all as stutter: shapes sit on whole LEDs and blend only while crossing.
 */
internal fun crisp(cover: Double): Double = ((cover - 0.37) / 0.26).coerceIn(0.0, 1.0)

internal fun MutableFrame.dot(x: Double, y: Double, v: Double = 255.0) {
    val left = floor(x).toInt()
    val top = floor(y).toInt()
    val right = crisp(x - left)
    val low = crisp(y - top)
    for (i in 0..1) for (j in 0..1) {
        val share = (if (i == 0) 1 - right else right) * (if (j == 0) 1 - low else low)
        if (lit(left + i, top + j)) plotMax(left + i, top + j, (v * share).roundToInt().coerceIn(0, 255))
    }
}

internal fun MutableFrame.disc(cx: Double, cy: Double, r: Double, v: Int = 255) {
    for (i in MatrixSpec.ledIndices) {
        val cover = crisp(r + 0.5 - kotlin.math.hypot(i % N - cx, i / N - cy))
        if (cover > 0) plotMax(i % N, i / N, (v * cover).toInt())
    }
}

internal fun MutableFrame.ring(v: Int, from: Double = 0.0, to: Double = 1.0) {
    val ring = MatrixSpec.ringIndices
    for (k in ring.indices) if (k.toDouble() / ring.size in from..to) plotMax(ring[k] % N, ring[k] / N, v)
}

internal fun MutableFrame.ray(cx: Double, cy: Double, turn: Double, from: Double, to: Double, v: Double = 255.0) {
    var r = from
    while (r <= to) { dot(cx + sin(turn) * r, cy - cos(turn) * r, v); r += 0.4 }
}

internal fun MutableFrame.text(s: String, y: Int, font: PixelFont = PixelFont.TINY_3X5, v: Int = 255, x: Int = (N - font.measure(s)) / 2) { font.draw(this, s, x, y, v) }

/** A number as large as fits. */
internal fun MutableFrame.number(n: Int, v: Int = 255) {
    val s = n.toString()
    val font = if (PixelFont.DOT_5X7.measure(s) <= N) PixelFont.DOT_5X7 else PixelFont.TINY_3X5
    text(s, (N - font.height) / 2, font, v)
}

/** Text running right to left; [pos] is pixels travelled. */
internal fun MutableFrame.ticker(s: String, pos: Double, y: Int = 3, font: PixelFont = PixelFont.SERIF, v: Int = 255) {
    val width = font.measure(s) + 8
    font.draw(this, s, N - Math.floorMod(pos.toInt(), width + N), y, v)
}

internal fun MutableFrame.art(vararg rows: String, v: Int = 255, dx: Int = 0, dy: Int = 0) =
    rows.forEachIndexed { y, row -> row.forEachIndexed { x, c -> if (c == '#') plotMax(x + dx, y + dy, v) else if (c == '+') plotMax(x + dx, y + dy, v / 3) } }
