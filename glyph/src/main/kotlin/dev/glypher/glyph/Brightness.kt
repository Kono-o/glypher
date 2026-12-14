package dev.glypher.glyph

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import kotlin.math.pow
import kotlin.math.roundToInt

/** Output-stage value mapping, shared by real and fake drivers so the preview matches the hardware. */
object Brightness {
    /** Scales a frame by a global 0..1 brightness. Rounds so a dim but non-zero pixel stays lit. */
    fun apply(frame: Frame, brightness: Float): Frame {
        val b = brightness.coerceIn(0f, 1f)
        if (b >= 0.999f) return frame
        return Frame.of(IntArray(MatrixSpec.CELLS) { i ->
            val v = frame[i]
            if (v == 0) 0 else (v * b).roundToInt().coerceAtLeast(if (b > 0f) 1 else 0)
        })
    }

    /**
     * Maps 0..255 to the 12-bit 0..4095 range with optional gamma. Only used on the raw `int[]`
     * path, which is gated behind an experimental setting until the device spike confirms the range
     * (community reports: Glyph Lab, DotForge). The default path uses the SDK's bitmap pipeline.
     */
    fun toRaw12Bit(frame: Frame, gamma: Double = 1.0): IntArray = IntArray(MatrixSpec.CELLS) { i ->
        val v = frame[i] / 255.0
        (v.pow(gamma) * 4095).roundToInt().coerceIn(0, 4095)
    }
}
