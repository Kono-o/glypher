package dev.glypher.app.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.app.ui.theme.NothingFonts
import dev.glypher.core.model.FramesSource

/**
 * The scene timeline: a ruler (tap or drag to scrub) and one track per layer, top layer first,
 * showing when it is visible, its keyframes (diamonds) and, for drawings, its frame boundaries.
 * Tap a track to select its layer.
 */
@Composable
fun Timeline(state: EditorState, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val layers = state.scene.layers.asReversed()
    val rulerH = 30.dp
    val rowH = 40.dp
    val labelW = 96.dp
    val height = rulerH + rowH * layers.size.coerceAtLeast(1) + 8.dp
    val length = state.length

    fun scrub(x: Float, width: Float, labelPx: Float) {
        val f = ((x - labelPx) / (width - labelPx)).coerceIn(0f, 1f)
        state.playing = false
        state.playhead = (f * length).toLong().coerceIn(0, length - 1)
        state.syncFrameToPlayhead()
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(GlypherColors.Card)
            .height(height)
            .pointerInput(layers.map { it.id }, length) {
                detectTapGestures { pos ->
                    val labelPx = labelW.toPx()
                    if (pos.y < rulerH.toPx()) scrub(pos.x, size.width.toFloat(), labelPx)
                    else {
                        val row = ((pos.y - rulerH.toPx()) / rowH.toPx()).toInt()
                        layers.getOrNull(row)?.let {
                            state.selectedLayerId = it.id
                            if (pos.x > labelPx) scrub(pos.x, size.width.toFloat(), labelPx) else state.syncFrameToPlayhead()
                        }
                    }
                }
            }
            .pointerInput(length) {
                detectDragGestures { change, _ -> scrub(change.position.x, size.width.toFloat(), labelW.toPx()) }
            },
    ) {
        val labelPx = labelW.toPx()
        val trackW = size.width - labelPx - 12.dp.toPx()
        fun xOf(ms: Long) = labelPx + trackW * (ms.toFloat() / length)
        val rulerPx = rulerH.toPx()
        val rowPx = rowH.toPx()
        val small = TextStyle(fontFamily = NothingFonts.mono, fontSize = 10.sp, color = GlypherColors.Muted)

        // Ruler: a tick every 250 ms, labels every second.
        var ms = 0L
        while (ms <= length) {
            val x = xOf(ms)
            val major = ms % 1000 == 0L
            drawLine(if (major) GlypherColors.Muted else GlypherColors.Outline, Offset(x, rulerPx - (if (major) 12f else 6f).dp.toPx()), Offset(x, rulerPx - 2.dp.toPx()), 1.dp.toPx())
            if (major && x + 28.dp.toPx() < size.width) {
                drawText(measurer, "${ms / 1000}s", Offset(x + 3.dp.toPx(), 4.dp.toPx()), small)
            }
            ms += 250
        }

        layers.forEachIndexed { row, layer ->
            val top = rulerPx + row * rowPx
            val selected = layer.id == state.selectedLayerId
            val name = layer.name.take(11)
            drawText(
                measurer, name, Offset(14.dp.toPx(), top + rowPx / 2 - 8.dp.toPx()),
                TextStyle(fontFamily = NothingFonts.body, fontSize = 13.sp, color = if (selected) GlypherColors.White else GlypherColors.Muted),
            )
            val start = xOf(layer.startMs)
            val end = xOf(layer.endMs ?: length)
            val barColor = when {
                !layer.visible -> GlypherColors.Outline
                selected -> GlypherColors.White
                else -> Color(0xFF4A4A4A)
            }
            drawRoundRect(barColor, Offset(start, top + 10.dp.toPx()), Size((end - start).coerceAtLeast(3f), rowPx - 20.dp.toPx()), CornerRadius(8.dp.toPx()))
            // Frame boundaries for drawings (repeating if the frames loop).
            (layer.source as? FramesSource)?.let { frames ->
                val total = frames.frames.sumOf { it.durationMs.toLong() }.coerceAtLeast(1)
                var acc = layer.startMs
                var i = 0
                while (frames.frames.isNotEmpty() && acc < (layer.endMs ?: length) && i < 400) {
                    val x = xOf(acc)
                    drawLine(if (selected) GlypherColors.Black else GlypherColors.Card, Offset(x, top + 12.dp.toPx()), Offset(x, top + rowPx - 12.dp.toPx()), 1.5.dp.toPx())
                    acc += frames.frames[i % frames.frames.size].durationMs.coerceAtLeast(1)
                    i++
                    if (frames.loop == dev.glypher.core.model.LoopMode.ONCE && i >= frames.frames.size) break
                    if (total <= 0) break
                }
            }
            // Keyframes.
            layer.keyframes.forEach { k ->
                val x = xOf(layer.startMs + k.atMs)
                val cy = top + rowPx / 2
                val r = 6.dp.toPx()
                val diamond = Path().apply { moveTo(x, cy - r); lineTo(x + r, cy); lineTo(x, cy + r); lineTo(x - r, cy); close() }
                drawPath(diamond, GlypherColors.Red)
            }
        }
        // Playhead.
        val px = xOf(state.playhead)
        drawLine(GlypherColors.Red, Offset(px, 2.dp.toPx()), Offset(px, size.height - 4.dp.toPx()), 2.dp.toPx())
        drawCircle(GlypherColors.Red, 4.dp.toPx(), Offset(px, 4.dp.toPx()))
    }
}
