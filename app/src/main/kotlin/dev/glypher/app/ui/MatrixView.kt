package dev.glypher.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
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
    onCell: ((x: Int, y: Int, dragging: Boolean) -> Unit)? = null,
) {
    val input = if (onCell == null) Modifier else Modifier
        .pointerInput(onCell) { detectTapGestures { pos -> cellAt(pos, size.width.toFloat())?.let { (x, y) -> onCell(x, y, false) } } }
        .pointerInput(onCell) {
            detectDragGestures { change, _ ->
                cellAt(change.position, size.width.toFloat())?.let { (x, y) -> onCell(x, y, true) }
            }
        }
    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics { contentDescription = description }
            .then(input),
    ) {
        val pitch = size.width / MatrixSpec.SIZE
        val led = pitch * 0.78f
        val inset = (pitch - led) / 2
        drawCircle(GlypherColors.Black, radius = size.width / 2f)
        for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
            if (!MatrixSpec.isLit(x, y)) continue
            val v = frame[x, y] / 255f
            val color = if (v <= 0f) GlypherColors.LedOff else lerp(GlypherColors.LedOff, GlypherColors.LedOn, 0.25f + 0.75f * v)
            drawRoundRect(
                color = color,
                topLeft = Offset(x * pitch + inset, y * pitch + inset),
                size = androidx.compose.ui.geometry.Size(led, led),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(led * 0.18f),
            )
        }
    }
}

private fun cellAt(pos: Offset, width: Float): Pair<Int, Int>? {
    val pitch = width / MatrixSpec.SIZE
    val x = floor(pos.x / pitch).toInt()
    val y = floor(pos.y / pitch).toInt()
    return if (MatrixSpec.isLit(x, y)) x to y else null
}

private fun lerp(a: Color, b: Color, t: Float) = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)
