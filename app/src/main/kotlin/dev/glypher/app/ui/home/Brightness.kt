package dev.glypher.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glypher.app.ui.press
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val SEGMENTS = 3

/**
 * Matrix brightness in Nothing's manner: a sun whose rays grow with the level, five rounded segments that
 * fill as you tap or drag across them, and an auto button. With auto on, the segments set the most it may
 * reach and a softer fill shows where the room light has it right now.
 */
@Composable
fun BrightnessBar(level: Float, auto: Boolean, room: Float, onLevel: (Float) -> Unit, onAuto: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    var dragging by remember { mutableFloatStateOf(-1f) }
    val shown = if (dragging >= 0) dragging else level
    val fill by animateFloatAsState(shown, spring(dampingRatio = 0.85f, stiffness = if (dragging >= 0) 3000f else 400f), label = "fill")
    val live by animateFloatAsState(if (auto) shown * room else shown, spring(stiffness = 200f), label = "live")
    val autoBg by animateColorAsState(if (auto) GlypherColors.White else GlypherColors.Card, label = "auto")

    Row(modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Sun(live, Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.weight(1f).height(36.dp)
                .semantics { contentDescription = "Matrix brightness"; stateDescription = "${(shown * 100).toInt()}%" }
                .pointerInput(Unit) {
                    detectTapGestures { o -> onLevel(((o.x / size.width) * SEGMENTS).toInt().plus(1).coerceIn(1, SEGMENTS) / SEGMENTS.toFloat()) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> dragging = (o.x / size.width).coerceIn(0.05f, 1f) },
                        onDragEnd = { onLevel(dragging); dragging = -1f },
                        onDragCancel = { dragging = -1f },
                    ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0.05f, 1f) }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val gap = 5.dp.toPx()
                val h = 6.dp.toPx()
                val w = (size.width - gap * (SEGMENTS - 1)) / SEGMENTS
                val y = (size.height - h) / 2
                for (i in 0 until SEGMENTS) {
                    val x = i * (w + gap)
                    val r = CornerRadius(h / 2)
                    drawRoundRect(GlypherColors.Outline, Offset(x, y), Size(w, h), r)
                    // The set level, then what the room light allows, a touch brighter on top.
                    val part = ((fill * SEGMENTS) - i).coerceIn(0f, 1f)
                    if (part > 0f) drawRoundRect(Color(0xFF8A8A8A), Offset(x, y), Size(maxOf(h, w * part), h), r, alpha = if (auto) 0.55f else 1f)
                    val now = ((live * SEGMENTS) - i).coerceIn(0f, 1f)
                    if (now > 0f) drawRoundRect(GlypherColors.White, Offset(x, y), Size(maxOf(h, w * now), h), r)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(40.dp).press(CircleShape, autoBg) { onAuto(!auto) }
                .semantics { contentDescription = "Auto dimming"; stateDescription = if (auto) "on" else "off" },
            contentAlignment = Alignment.Center,
        ) {
            // A half sun with an A beside it: brightness that sets itself.
            AutoIcon(if (auto) GlypherColors.Black else GlypherColors.White, Modifier.size(24.dp))
        }
    }
}

/** Half a sun on a horizon: a filled half-disc, five even rays that lengthen with [k], and a short line under it. */
@Composable
private fun Sun(k: Float, modifier: Modifier, color: Color = GlypherColors.White) = Canvas(modifier) {
    val w = size.width
    val c = Offset(w / 2, size.height * 0.7f)
    val core = w * 0.18f
    val stroke = w * 0.07f
    drawArc(color, 180f, 180f, true, c - Offset(core, core), androidx.compose.ui.geometry.Size(core * 2, core * 2))
    // The horizon sits just under the disc and is no wider than the rays reach.
    drawLine(color, Offset(c.x - core * 1.9f, c.y + stroke * 1.6f), Offset(c.x + core * 1.9f, c.y + stroke * 1.6f), stroke, StrokeCap.Round)
    val inner = core + w * 0.1f
    val outer = inner + w * (0.04f + 0.1f * k)
    for (i in 1..5) {
        val a = PI + i * PI / 6
        val d = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(color.copy(alpha = 0.45f + 0.55f * k), c + d * inner, c + d * outer, stroke, StrokeCap.Round)
    }
}


/** The top half of a sun drawn as a line, three short rays over it, and a small A at its lower right. */
@Composable
private fun AutoIcon(color: Color, modifier: Modifier) = Canvas(modifier) {
    val w = size.width
    val st = w * 0.085f
    val c = Offset(w * 0.4f, w * 0.62f)
    val r = w * 0.2f
    drawArc(color, 180f, 180f, false, c - Offset(r, r), androidx.compose.ui.geometry.Size(r * 2, r * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(st, cap = StrokeCap.Round))
    for (i in 1..3) {
        val a = PI + i * PI / 4
        val d = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(color, c + d * (r + w * 0.11f), c + d * (r + w * 0.22f), st, StrokeCap.Round)
    }
    drawLine(color, Offset(w * 0.12f, c.y), Offset(w * 0.04f, c.y), st, StrokeCap.Round)
    // A lowercase a: a round bowl with its stem on the right.
    val bowl = w * 0.11f
    val bc = Offset(w * 0.79f, w * 0.79f)
    drawCircle(color, bowl, bc, style = androidx.compose.ui.graphics.drawscope.Stroke(st * 0.95f))
    drawLine(color, Offset(bc.x + bowl, w * 0.6f), Offset(bc.x + bowl, w * 0.92f), st * 0.95f, StrokeCap.Round)
}
