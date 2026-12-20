package dev.glypher.app.ui.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.TransitionPicker
import dev.glypher.app.ui.TrashIcon
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LayerEffect
import dev.glypher.core.model.LayerTransition
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition
import dev.glypher.core.render.Effects
import dev.glypher.core.render.RenderContext
import kotlin.math.roundToInt

/** The layer by itself, forever: what effect tiles play. */
internal fun soloScene(layer: Layer, key: String = layer.id) =
    Scene("solo.$key", layer.name, listOf(layer.copy(startMs = 0, endMs = null, visible = true, keyframes = emptyList(), enter = null, exit = null, blend = dev.glypher.core.model.BlendMode.MAX, opacity = 1f)))

/** Live effects on the selected layer, how it comes and goes, and how fast it runs. */
@Composable
internal fun EffectsInspector(state: EditorState, layer: Layer, ctx: RenderContext) {
    val t = rememberPreviewTime()
    fun set(f: (Layer) -> Layer) = state.updateLayer(layer.id, f)

    SectionHeader("Add an effect")
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(EffectKind.entries, key = { it.name }) { kind ->
            val on = layer.effects.any { it.kind == kind }
            Column(
                Modifier.width(92.dp).press(RoundedCornerShape(22.dp), GlypherColors.Card) {
                    set { l -> l.copy(effects = if (on) l.effects.filterNot { it.kind == kind } else l.effects + starter(kind)) }
                }.border(1.5.dp, if (on) GlypherColors.White else GlypherColors.Card, RoundedCornerShape(22.dp)).padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ScenePreview(soloScene(layer.copy(effects = listOf(starter(kind))), kind.name), t, ctx, 62.dp)
                Text(Effects.label(kind), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = if (on) GlypherColors.White else GlypherColors.Muted, maxLines = 1)
            }
        }
    }
    if (layer.effects.isNotEmpty()) InspectorSection("On this layer, in order") {
        layer.effects.forEachIndexed { i, e ->
            fun edit(f: (LayerEffect) -> LayerEffect) = set { l -> l.copy(effects = l.effects.mapIndexed { k, x -> if (k == i) f(x) else x }) }
            Row(Modifier.fillMaxWidth().padding(top = if (i > 0) 14.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Effects.label(e.kind), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
                if (i > 0) IconTap("Earlier", { set { l -> l.copy(effects = l.effects.toMutableList().apply { add(i - 1, removeAt(i)) }) } }) { Text("↑", color = GlypherColors.White) }
                IconTap("Remove ${Effects.label(e.kind)}", { set { l -> l.copy(effects = l.effects.filterIndexed { k, _ -> k != i }) } }) { TrashIcon() }
            }
            CommitSlider("Strength", e.amount, 0f..1f, { "${(it * 100).roundToInt()}%" }) { v -> edit { it.copy(amount = v) } }
            if (Effects.moves(e.kind)) CommitSlider("One round", e.periodMs.toFloat(), 100f..8_000f, { "%.1fs".format(it / 1000) }) { v -> edit { it.copy(periodMs = v.roundToInt()) } }
        }
    }

    val here = soloScene(layer)
    for (entering in listOf(true, false)) {
        val tr = if (entering) layer.enter else layer.exit
        fun put(next: LayerTransition?) = set { if (entering) it.copy(enter = next) else it.copy(exit = next) }
        SectionHeader(if (entering) "Comes in with" else "Leaves with")
        TransitionPicker(
            tr?.kind ?: Transition.AUTO, t, ctx, (tr?.ms ?: 400).toLong(), includeDefault = true, defaultKind = Transition.CUT,
            from = if (entering) EMPTY else here, to = if (entering) here else EMPTY, autoLabel = "Nothing",
        ) { k -> put(if (k == Transition.AUTO) null else LayerTransition(k, tr?.ms ?: 400)) }
        if (tr != null) Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            CommitSlider("Takes", tr.ms.toFloat(), 60f..3_000f, { "%.2fs".format(it / 1000) }) { v -> put(tr.copy(ms = v.roundToInt())) }
        }
    }

    InspectorSection("Speed") {
        CommitSlider("This layer runs at", layer.speed, 0.1f..4f, { "%.2f×".format(it) }) { v -> set { it.copy(speed = if (v in 0.93f..1.07f) 1f else v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0.5f, 1f, 2f).forEach { k -> Pill(if (k == 0.5f) "½×" else "${k.toInt()}×", selected = layer.speed == k, fill = GlypherColors.Outline) { set { it.copy(speed = k) } } } }
    }
}

private val EMPTY = Scene("solo.empty", "Nothing", emptyList())

private fun starter(kind: EffectKind) = LayerEffect(
    kind,
    amount = when (kind) { EffectKind.SHAKE, EffectKind.BOB, EffectKind.WOBBLE, EffectKind.GLOW -> 0.4f; EffectKind.PULSE, EffectKind.BLINK, EffectKind.STROBE, EffectKind.SPOTLIGHT, EffectKind.SHIMMER, EffectKind.EVAPORATE, EffectKind.INVERT -> 0.9f; else -> 0.6f },
    periodMs = when (kind) { EffectKind.SPIN, EffectKind.SCROLL_X, EffectKind.SCROLL_Y, EffectKind.TYPE_ON, EffectKind.SPOTLIGHT, EffectKind.EVAPORATE -> 2_400; else -> 1_200 },
)

/** Drawing tools as icons. */
@Composable
internal fun ToolBar(state: EditorState) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Tool.entries.forEach { tool ->
            val on = state.tool == tool
            val ink = if (on) GlypherColors.Black else GlypherColors.White
            Column(
                Modifier.weight(1f).press(RoundedCornerShape(18.dp), if (on) GlypherColors.White else GlypherColors.Card) { state.tool = tool; state.anchor = null }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(22.dp)) {
                    val u = size.width / 22
                    val w = 1.8f * u
                    fun seg(x: Float, y: Float, a: Float, b: Float) = drawLine(ink, Offset(x * u, y * u), Offset(a * u, b * u), w, StrokeCap.Round)
                    when (tool) {
                        Tool.PEN -> { seg(3f, 19f, 5f, 14f); seg(5f, 14f, 16f, 3f); seg(16f, 3f, 19f, 6f); seg(19f, 6f, 8f, 17f); seg(8f, 17f, 3f, 19f) }
                        Tool.ERASE -> { seg(4f, 13f, 13f, 4f); seg(13f, 4f, 19f, 10f); seg(19f, 10f, 10f, 19f); seg(10f, 19f, 4f, 13f); seg(8f, 9f, 14f, 15f) }
                        Tool.LINE -> { seg(4f, 18f, 18f, 4f); drawCircle(ink, 2 * u, Offset(4 * u, 18 * u)); drawCircle(ink, 2 * u, Offset(18 * u, 4 * u)) }
                        Tool.RECT -> drawRect(ink, Offset(4 * u, 4 * u), Size(14 * u, 14 * u), style = Stroke(w))
                        Tool.ELLIPSE -> drawCircle(ink, 8 * u, style = Stroke(w))
                        Tool.FILL -> { seg(4f, 12f, 11f, 5f); seg(11f, 5f, 18f, 12f); seg(18f, 12f, 11f, 19f); seg(11f, 19f, 4f, 12f); seg(4f, 12f, 18f, 12f); drawCircle(ink, 1.8f * u, Offset(20 * u, 17 * u)) }
                    }
                }
                Text(tool.label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
            }
        }
    }
}

