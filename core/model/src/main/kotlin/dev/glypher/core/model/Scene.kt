package dev.glypher.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A scene is what the matrix shows: a stack of layers composited bottom (index 0) to top.
 * Scenes are the unit users design in the Studio, share as `.glyph` files, and reference from rules.
 */
@Serializable
data class Scene(
    val id: String,
    val name: String,
    val layers: List<Layer> = emptyList(),
    /**
     * Nominal length of one cycle in ms, used for "play N loops" rules and glyphtone export.
     * Null means "derive from the longest frames layer" (or infinite for purely live content).
     */
    val cycleMs: Long? = null,
    val tags: List<String> = emptyList(),
    /** Recommended context, e.g. "charging". Only a hint for the library UI. */
    val category: SceneCategory = SceneCategory.GENERAL,
    /** One line for pickers, e.g. "Digits roll over when the minute changes". */
    val description: String = "",
)

@Serializable
enum class SceneCategory {
    GENERAL, CLOCK, CHARGING, CALL, IN_CALL, CAMERA, MUSIC, NOTIFICATION, TIMER, PROGRESS, AMBIENT,
    /** Looping while something is being looked for or set up: scanning, pairing, connecting. */
    SEARCHING,
    ALARM,
    NAVIGATION,
    RECORDING,
    /** One-shots. */
    SUCCESS,
    FAILURE,
    CONNECTED,
    DISCONNECTED,
    /** One-shot heads-ups: battery low, missed call, silent mode, Do Not Disturb, airplane mode. */
    ALERT,
}

@Serializable
data class Layer(
    val id: String,
    val name: String,
    val source: LayerSource,
    val visible: Boolean = true,
    /** 0.0 .. 1.0 multiplier applied to the layer before blending. */
    val opacity: Float = 1f,
    val blend: BlendMode = BlendMode.MAX,
    val transform: Transform = Transform(),
    /** Where on the scene timeline the layer appears (ms from the start of the scene's cycle). */
    val startMs: Long = 0,
    /** Where it disappears; null = until the end of the cycle. */
    val endMs: Long? = null,
    /**
     * Repeat this layer's keyframed motion for as long as it is visible (true), or play it once
     * and hold the last pose (false). Frames have their own [FramesSource.loop].
     */
    val loop: Boolean = true,
    /**
     * Let the layer's own animation (spinner, marquee, frames) run on continuously instead of
     * restarting every time the scene's timeline loops.
     */
    val freeRun: Boolean = false,
    /** Animated position and opacity, relative to [transform]/[opacity]. Times are from [startMs]. */
    val keyframes: List<Keyframe> = emptyList(),
    /** Applied in order to the layer's finished picture, before it is blended with the ones below. */
    val effects: List<LayerEffect> = emptyList(),
    /** How the layer arrives when its window opens, and leaves before it closes. */
    val enter: LayerTransition? = null,
    val exit: LayerTransition? = null,
    /** Playback speed of the layer's own animation (1 = as made). */
    val speed: Float = 1f,
)

/** Any hand-over effect, used between "nothing" and the layer. */
@Serializable
data class LayerTransition(val kind: Transition = Transition.FADE, val ms: Int = 300)

/** A live effect on a layer. [amount] is 0..1, [periodMs] is how long one round takes. */
@Serializable
data class LayerEffect(val kind: EffectKind, val amount: Float = 0.5f, val periodMs: Int = 1_200)

@Serializable
enum class EffectKind {
    /** Brightness over time. */
    PULSE, BLINK, STROBE, TWINKLE, SHIMMER, RADIATE,
    /** Movement. */
    SHAKE, WOBBLE, BOB, WAVE, SWING, SPIN, ZOOM, SCROLL_X, SCROLL_Y, GLITCH,
    /** Repeats of earlier moments, like a light trail. */
    ECHO,
    /** Reveal and hide. */
    TYPE_ON, SPOTLIGHT, EVAPORATE,
    /** Shape and tone; these don't move by themselves. */
    GLOW, OUTLINE, INVERT, MIRROR, KALEIDOSCOPE, VIGNETTE, SCANLINES, DITHER,
}

@Serializable
data class Keyframe(
    val atMs: Long,
    val x: Int = 0,
    val y: Int = 0,
    /** Multiplies the layer's opacity. */
    val opacity: Float = 1f,
    /** How to move from this keyframe to the next. */
    val ease: Ease = Ease.SMOOTH,
)

@Serializable
enum class Ease { LINEAR, SMOOTH, HOLD }

@Serializable
data class Transform(
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val rotation: Rotation = Rotation.R0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
)

@Serializable
enum class Rotation { R0, R90, R180, R270 }

@Serializable
enum class BlendMode {
    /** Replace lower layers where this layer is non-zero. */
    NORMAL,
    /** Brighter of the two values (the natural "light" blend; default). */
    MAX,
    /** Sum, clamped to 255. */
    ADD,
    /** Lower minus this layer, clamped to 0. Good for "cut-outs". */
    SUBTRACT,
    /** Multiply (this layer acts as a brightness mask for everything below). */
    MULTIPLY,
    /** Show lower layers only where this layer is lit. */
    MASK,
}

@Serializable
enum class LoopMode { LOOP, ONCE, PING_PONG }

/** Where a layer's pixels come from. */
@Serializable
sealed interface LayerSource

/** Hand-drawn or imported pixel frames. */
@Serializable
@SerialName("frames")
data class FramesSource(
    val frames: List<FrameData>,
    val loop: LoopMode = LoopMode.LOOP,
) : LayerSource

/**
 * One frame: [pixels] is standard Base64 of 169 bytes (row-major 13 x 13, values 0..255).
 * Cells outside the round LED mask are ignored.
 */
@Serializable
data class FrameData(
    val pixels: String,
    val durationMs: Int = 100,
)

/** Text, optionally containing `{variables}` that are resolved live (see docs/ARCHITECTURE.md). */
@Serializable
@SerialName("text")
data class TextSource(
    val template: String,
    val font: String = "3x5",
    val mode: TextMode = TextMode.MARQUEE,
    /** Marquee speed in pixels per second. */
    val speed: Float = 10f,
    /** Top row of the text. 4 centres a 5 px font vertically. */
    val y: Int = 4,
    val align: TextAlign = TextAlign.CENTER,
    /** Scroll between pixels instead of jumping a whole LED at a time. */
    val smooth: Boolean = false,
    /** Marquee pauses this long each time the text lines up with the left edge. */
    val holdMs: Int = 0,
    /** Blank pixels between marquee repetitions. */
    val gap: Int = 6,
    val brightness: Int = 255,
) : LayerSource

@Serializable
enum class TextMode {
    /** Fixed position; text wider than the matrix is clipped. */
    STATIC,
    /** Scrolls right-to-left, repeating. */
    MARQUEE,
    /** Static if it fits, marquee otherwise. */
    AUTO,
}

@Serializable
enum class TextAlign { START, CENTER, END }

/** Data-driven building blocks: clocks, rings, bars. Parameters are documented per [WidgetKind]. */
@Serializable
@SerialName("widget")
data class WidgetSource(
    val kind: WidgetKind,
    val params: Map<String, String> = emptyMap(),
) : LayerSource

/**
 * Every widget made of several pieces takes a `part` param that draws just one of them, so a look
 * can keep each piece on its own layer (see `LayerParts` in :core:render).
 */
@Serializable
enum class WidgetKind {
    /**
     * Hours above minutes. params: font ("4x5" bold, default; "3x5"), format24 ("true"/"false"),
     * transition ("roll" digits roll over when they change, default; "none"),
     * seconds ("blink" centre dot, "ring" comet on the outer ring, "none" default).
     */
    CLOCK_STACKED,
    /** Outer ring filled clockwise to a 0..100 value. params: value (template), dim, sweep ("true": fills up on entry), pulse ("true": head breathes). */
    PROGRESS_RING,
    /** Bottom-up fill of the whole disc. params: value (template), wave ("true": animated liquid surface). */
    LEVEL_FILL,
    /** Vertical bars, e.g. a fake or real equalizer. params: bars, value0..n (templates) or "source=audio". */
    BARS,
    /**
     * Hands, tick marks and seconds. params: seconds ("true" dot on the ring, "hand", "sweep",
     * "false"), hands ("line", "dots", "sector"), ticks ("12", "4", "60", "none").
     */
    CLOCK_ANALOG,
    /** Big 5x7 hour in the middle, minutes as a ring that fills over the hour. params: format24. */
    CLOCK_HOUR_RING,
    /** Time since the scene started (e.g. call length), minutes above seconds, rolling digits. */
    TIMER,
    /**
     * A 0..999 value in big 5x7 digits (3 digits fall back to 3x5). params: value (template),
     * font ("5x7" default, "3x5"), grow ("1": digits fattened by one LED; on a SUBTRACT layer this
     * cuts a dark halo so a number stays readable over busy effects).
     */
    BIG_VALUE,
    /** Horizontal progress bar with the number above it. params: value (template). */
    BAR,
    /**
     * Any template in rolling digits: each character animates when it changes, like the call timer.
     * params: value (template), font, y, x (blank = centred), style ("roll", "drop", "slide",
     * "flip", "fade", "dissolve"), spin (ms between slot-machine spins, blank = never).
     */
    ROLLING,
    /** Two or three arcs: hours inside, minutes outside, seconds as a dot. params: seconds. */
    CLOCK_ARCS,
    /** Hour and minute as planets on their own orbits. params: seconds. */
    CLOCK_ORBIT,
    /** Hours and minutes as columns of bits. */
    CLOCK_BINARY,
    /** LEDs light one by one from the bottom; the newest one shimmers. params: value (template). */
    DOT_FILL,
}

/** Procedural animation. [params] are generator-specific numbers. */
@Serializable
@SerialName("generator")
data class GeneratorSource(
    val kind: GeneratorKind,
    val seed: Long = 0,
    val params: Map<String, Double> = emptyMap(),
) : LayerSource

@Serializable
enum class GeneratorKind {
    /** Whole disc (or just the ring, ring=1) fades in and out. params: periodMs, min, max, ring. */
    BREATHE,
    /** Random twinkling LEDs. params: density (0..1), fadeMs. */
    SPARKLE,
    /** Rings expanding from the centre. params: periodMs, width, rings (staggered copies). */
    RIPPLE,
    /** A comet running around the outer ring. params: periodMs, tail. */
    ORBIT,
    /** Mirrored bars bouncing around the middle row. params: bars, gap, speed, amp (0..1). */
    EQUALIZER,
    /** Arms sweeping round the centre with a fading trail. params: periodMs, arms, radius, inner, trail (radians). */
    SPIN,
    /** Ring split into lit/dim segments that rotate. params: periodMs, segments, duty (0..1), dim. */
    CHASE,
    /** Bubbles rising from the bottom. params: count, speed (rows per second). */
    RISE,
    /** A bright line sweeping up and down with a trail. params: periodMs. */
    SCAN,
    /** Two quick beats then a rest, like a pulse. params: periodMs, max, ring. */
    HEARTBEAT,
    /** Spokes shooting out from the centre. params: periodMs, spokes. */
    BURST,
    /** Particles spiralling into the centre. params (all particle effects): periodMs, count. */
    GRAVITY,
    /** Particles thrown up from the bottom edge and falling back. */
    FOUNTAIN,
    /** Two strands winding round each other. */
    HELIX,
    /** Diagonal streaks falling across the matrix. */
    METEORS,
    /** Slow ribbons of light. */
    AURORA,
    /** A ring of particles breathing in and out of shape. */
    PULSAR,
    /** Stars streaking out of the centre, accelerating. */
    WARP,
    /** Drops running down the columns. */
    RAIN,
    /** Rockets that climb and burst. */
    FIREWORKS,
    /** Jagged bolts that strike, flicker and fade. params: periodMs, count (bolts per strike). */
    LIGHTNING,
    /** A voice-like waveform running right to left. params: speed, amp, gap. */
    WAVEFORM,
    /** Arms of light winding out of the centre. params: periodMs, arms. */
    SPIRAL,
    /** Slow interference blobs. params: periodMs. */
    PLASMA,
    /** A snake wandering over the matrix. params: periodMs (per lap), tail. */
    SNAKE,
    /** Scraps tumbling down, swaying. params: periodMs, count. */
    CONFETTI,
    /** Electrons on tilted orbits. params: periodMs, count. */
    ATOM,
    /** Fire licking up from the bottom edge. params: periodMs (per row climbed), amp (height, 0..1). */
    FLAME,
}

/** Reserved for the scripting milestone (sandboxed QuickJS). Renders blank until implemented. */
@Serializable
@SerialName("script")
data class ScriptSource(val code: String) : LayerSource
