package dev.glypher.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import kotlin.math.floor

/**
 * Draws a [Frame] the way the hardware looks: round matrix, 137 square-ish LEDs, unlit cells in
 * Nothing's preview grey. If [onCell] is set, taps and drags report the cell under the finger
 * (cells without an LED are never reported).
 */
@Composable
fun MatrixView(
    frame: Frame,
    modifier: Modifier = Modifier,
    description: String = "Glyph Matrix preview",
    /** Draw the black disc behind the LEDs, as in Nothing's round toy thumbnails. */
    disc: Boolean = true,
    /** 1 = as bright as the glyph; lower dims every LED, for things that are switched off. */
    glow: () -> Float = { 1f },
    onCell: ((x: Int, y: Int, dragging: Boolean) -> Unit)? = null,
    /** Called when a drag ends, so callers can finish a stroke or a move. */
    onRelease: (() -> Unit)? = null,
) {
    // Keep gestures alive across recompositions: read the latest callbacks instead of restarting.
    val cell by rememberUpdatedState(onCell)
    val release by rememberUpdatedState(onRelease)
    val input = if (onCell == null) Modifier else Modifier
        .pointerInput(Unit) { detectTapGestures { pos -> cellAt(pos, size.width.toFloat(), disc)?.let { (x, y) -> cell?.invoke(x, y, false) } } }
        .pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = { release?.invoke() },
                onDragCancel = { release?.invoke() },
            ) { change, _ ->
                cellAt(change.position, size.width.toFloat(), disc)?.let { (x, y) -> cell?.invoke(x, y, true) }
            }
        }
    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics { contentDescription = description }
            .then(input),
    ) {
        // Inset the grid inside the disc so the corner LEDs sit within the circle.
        val margin = if (disc) size.width * 0.07f else 0f
        val pitch = (size.width - 2 * margin) / MatrixSpec.SIZE
        val led = pitch * 0.8f
        val inset = margin + (pitch - led) / 2
        val dim = glow()
        if (disc) drawCircle(GlypherColors.Black, radius = size.width / 2f)
        for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
            if (!MatrixSpec.isLit(x, y)) continue
            val v = frame[x, y] / 255f
            val color = if (v <= 0f) GlypherColors.LedOff else lerp(GlypherColors.LedOff, GlypherColors.LedOn, (0.18f + 0.82f * v) * dim)
            drawRoundRect(
                color = color,
                topLeft = Offset(x * pitch + inset, y * pitch + inset),
                size = androidx.compose.ui.geometry.Size(led, led),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(led * 0.12f),
            )
        }
    }
}

private fun cellAt(pos: Offset, width: Float, disc: Boolean): Pair<Int, Int>? {
    val margin = if (disc) width * 0.07f else 0f
    val pitch = (width - 2 * margin) / MatrixSpec.SIZE
    val x = floor((pos.x - margin) / pitch).toInt()
    val y = floor((pos.y - margin) / pitch).toInt()
    return if (MatrixSpec.isLit(x, y)) x to y else null
}

private fun lerp(a: Color, b: Color, t: Float) = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)
