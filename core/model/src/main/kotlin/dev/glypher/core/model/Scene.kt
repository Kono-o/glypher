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
)

@Serializable
enum class SceneCategory { GENERAL, CLOCK, CHARGING, CALL, CAMERA, MUSIC, NOTIFICATION, TIMER, PROGRESS, AMBIENT }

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
)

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

@Serializable
enum class WidgetKind {
    /** Hours above minutes in the 3x5 font. params: format24 ("true"/"false"). */
    CLOCK_STACKED,
    /** Outer ring filled clockwise to a 0..100 value. params: value (template, e.g. "{battery.level}"), dim (0..255 for unfilled). */
    PROGRESS_RING,
    /** Bottom-up fill of the whole disc. params: value (template). */
    LEVEL_FILL,
    /** Vertical bars, e.g. a fake or real equalizer. params: bars, value0..n (templates) or "source=audio". */
    BARS,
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
    /** Whole disc fades in and out. params: periodMs, min, max. */
    BREATHE,
    /** Random twinkling LEDs. params: density (0..1), fadeMs. */
    SPARKLE,
    /** Rings expanding from the centre. params: periodMs, width. */
    RIPPLE,
    /** A comet running around the outer ring. params: periodMs, tail. */
    ORBIT,
}

/** Reserved for the scripting milestone (sandboxed QuickJS). Renders blank until implemented. */
@Serializable
@SerialName("script")
data class ScriptSource(val code: String) : LayerSource
