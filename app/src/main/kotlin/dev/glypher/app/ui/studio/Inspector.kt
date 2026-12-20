package dev.glypher.app.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.Ease
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.TextAlign
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.StampIcons
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Small controls
// ---------------------------------------------------------------------------------------------

@Composable
fun InspectorSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionHeader(title)
    Column(Modifier.padding(horizontal = 16.dp)) { Card(content = content) }
}

/** Slider that only commits when the finger lifts, so one drag is one undo step. */
@Composable
fun CommitSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String, onCommit: (Float) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.weight(1f))
            Text(format(local), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted)
        }
        Slider(
            value = local.coerceIn(range), onValueChange = { local = it }, onValueChangeFinished = { onCommit(local) }, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = GlypherColors.White, activeTrackColor = GlypherColors.White, inactiveTrackColor = GlypherColors.Outline),
        )
    }
}

@Composable
fun <T> PillRow(options: List<Pair<String, T>>, selected: T?, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, v) -> Pill(label, selected = v == selected) { onSelect(v) } }
    }
}

@Composable
fun ToggleLine(label: String, hint: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
        }
        NothingSwitch(checked, onChange)
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.weight(1f))
        Pill("−", onClick = onMinus)
        Text(value, style = MaterialTheme.typography.labelMedium, color = GlypherColors.White, modifier = Modifier.width(44.dp).padding(horizontal = 8.dp))
        Pill("+", onClick = onPlus)
    }
}

@Composable
internal fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GlypherColors.White, unfocusedBorderColor = GlypherColors.Outline,
            focusedLabelColor = GlypherColors.White, cursorColor = GlypherColors.White,
        ),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    )
}

private fun ms(v: Float) = "%.2fs".format(v / 1000f)

// ---------------------------------------------------------------------------------------------
// Layer inspector
// ---------------------------------------------------------------------------------------------

/** Values a template can show, for one-tap insertion into text and gauges. */
val TOKENS = listOf(
    "Time" to "{time:HH:mm}", "Date" to "{time:EEE d}", "Battery %" to "{battery.level}", "Caller" to "{call.name}",
    "Song" to "{media.title}", "Artist" to "{media.artist}", "Progress %" to "{progress.percent}", "Device" to "{bluetooth.name}",
)

@Composable
fun LayerInspector(state: EditorState, layer: Layer) {
    when (val src = layer.source) {
        is FramesSource -> FramesInspector(state, layer, src)
        is TextSource -> TextInspector(state, layer, src)
        is GeneratorSource -> GeneratorInspector(state, layer, src)
        is WidgetSource -> WidgetInspector(state, layer, src)
        else -> Unit
    }
}

@Composable
internal fun MotionInspector(state: EditorState, layer: Layer) {
    val pose = state.poseOf(layer)
    val keyed = layer.keyframes.isNotEmpty()
    InspectorSection("Position & motion") {
        Text(
            if (keyed) "Keyframed: moving or fading here edits the keyframe at the playhead (or adds one)." else "Drag on the matrix to move this layer. Add keyframes to animate it.",
            style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
        )
        Stepper("Left / right", "${layer.transform.offsetX + pose.x}", { state.setPose(layer, dx = -1) }, { state.setPose(layer, dx = 1) })
        Stepper("Up / down", "${layer.transform.offsetY + pose.y}", { state.setPose(layer, dy = -1) }, { state.setPose(layer, dy = 1) })
        CommitSlider("Opacity", if (keyed) pose.opacity else layer.opacity, 0f..1f, { "${(it * 100).roundToInt()}%" }) { state.setPose(layer, opacity = it) }
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Add keyframe here", primary = true) { state.addKeyframeHere(layer) }
            if (keyed) Pill("Clear keyframes") { state.updateLayer(layer.id) { it.copy(keyframes = emptyList()) } }
        }
        layer.keyframes.forEach { k ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { state.playing = false; state.playhead = layer.startMs + k.atMs; state.syncFrameToPlayhead() }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("◆", color = GlypherColors.Red, modifier = Modifier.padding(end = 10.dp))
                Text("${ms(k.atMs.toFloat())}  x${k.x} y${k.y}  ${(k.opacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = GlypherColors.White, modifier = Modifier.weight(1f))
                Pill(k.ease.name.lowercase().replaceFirstChar { it.uppercase() }) {
                    val next = Ease.entries[(k.ease.ordinal + 1) % Ease.entries.size]
                    state.updateLayer(layer.id) { l -> l.copy(keyframes = l.keyframes.map { if (it == k) it.copy(ease = next) else it }) }
                }
                Spacer(Modifier.width(6.dp))
                Pill("✕") { state.updateLayer(layer.id) { l -> l.copy(keyframes = l.keyframes - k) } }
            }
        }
        if (keyed) ToggleLine("Loop motion", "Repeat the keyframes while visible", layer.loop) { v -> state.updateLayer(layer.id) { it.copy(loop = v) } }
    }
    InspectorSection("Timing") {
        val length = state.length.toFloat()
        CommitSlider("Appears at", layer.startMs.toFloat(), 0f..length, ::ms) { v ->
            state.updateLayer(layer.id) { it.copy(startMs = v.toLong(), endMs = it.endMs?.coerceAtLeast(v.toLong() + 50)) }
        }
        CommitSlider("Disappears at", (layer.endMs ?: state.length).toFloat(), 0f..length, { if (it >= length - 1) "end" else ms(it) }) { v ->
            state.updateLayer(layer.id) { it.copy(endMs = if (v >= length - 1) null else v.toLong().coerceAtLeast(it.startMs + 50)) }
        }
        ToggleLine("Keep running", "Spinners and scrolling text don't restart when the timeline loops", layer.freeRun) { v ->
            state.updateLayer(layer.id) { it.copy(freeRun = v) }
        }
    }
    InspectorSection("Layer") {
        Field("Name", layer.name) { v -> state.updateLayer(layer.id) { it.copy(name = v) } }
        ToggleLine("Visible", checked = layer.visible) { v -> state.updateLayer(layer.id) { it.copy(visible = v) } }
        Text("Blend", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 6.dp))
        PillRow(
            listOf("Light" to BlendMode.MAX, "Cover" to BlendMode.NORMAL, "Add" to BlendMode.ADD, "Cut out" to BlendMode.SUBTRACT, "Mask" to BlendMode.MASK, "Dim" to BlendMode.MULTIPLY),
            layer.blend,
        ) { b -> state.updateLayer(layer.id) { it.copy(blend = b) } }
    }
}

// ---------------------------------------------------------------------------------------------
// Drawing (frames)
// ---------------------------------------------------------------------------------------------

@Composable
private fun FramesInspector(state: EditorState, layer: Layer, src: FramesSource) {
    ToolBar(state)
    InspectorSection("Frames") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(src.frames) { i, f ->
                val sel = i == state.frameIndex
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MatrixView(
                        Frame.fromBase64OrBlank(f.pixels),
                        Modifier.size(58.dp).clip(CircleShape)
                            .then(if (sel) Modifier.border(BorderStroke(2.dp, GlypherColors.White), CircleShape) else Modifier)
                            .clickable { state.playing = false; state.selectFrame(i) },
                        "Frame ${i + 1}",
                    )
                    Text("${i + 1} · ${f.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = if (sel) GlypherColors.White else GlypherColors.Muted)
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("+ Blank") { state.editFrames { it.add(state.frameIndex + 1, FrameData(Frame.BLANK.toBase64(), it[state.frameIndex].durationMs)) }; state.selectFrame(state.frameIndex + 1) }
            Pill("Duplicate") { state.editFrames { it.add(state.frameIndex + 1, it[state.frameIndex]) }; state.selectFrame(state.frameIndex + 1) }
            Pill("◀") { val i = state.frameIndex; if (i > 0) { state.editFrames { l -> l.add(i - 1, l.removeAt(i)) }; state.selectFrame(i - 1) } }
            Pill("▶") { val i = state.frameIndex; if (i < src.frames.lastIndex) { state.editFrames { l -> l.add(i + 1, l.removeAt(i)) }; state.selectFrame(i + 1) } }
            Pill("Copy") { state.copied = src.frames.getOrNull(state.frameIndex)?.pixels }
            state.copied?.let { px -> Pill("Paste") { state.editFrames { it[state.frameIndex] = it[state.frameIndex].copy(pixels = px) } } }
            if (src.frames.size > 1) {
                Pill("Blend to next") { state.blendToNext() }
                Pill("Reverse all") { state.editFrames { it.reverse() } }
                Pill("Delete") { state.editFrames { if (it.size > 1) it.removeAt(state.frameIndex) } }
            }
        }
        src.frames.getOrNull(state.frameIndex)?.let { f ->
            CommitSlider("Frame length", f.durationMs.toFloat(), 30f..2000f, { "${it.roundToInt()}ms" }) { v ->
                state.editFrames { it[state.frameIndex] = it[state.frameIndex].copy(durationMs = v.roundToInt()) }
            }
            if (src.frames.size > 1) Pill("Use this length for every frame", fill = GlypherColors.Outline) { state.editFrames { l -> l.indices.forEach { i -> l[i] = l[i].copy(durationMs = f.durationMs) } } }
        }
        Text("Playback", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
        PillRow(listOf("Loop" to LoopMode.LOOP, "Once" to LoopMode.ONCE, "Bounce" to LoopMode.PING_PONG), src.loop) { m ->
            state.updateLayer(layer.id) { it.copy(source = src.copy(loop = m)) }
        }
    }
    InspectorSection("Draw") {
        if (state.tool in setOf(Tool.LINE, Tool.RECT, Tool.ELLIPSE)) {
            Text(
                if (state.anchor == null) "Tap the first corner on the matrix" else "Now tap the second corner",
                style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
        }
        CommitSlider("Brightness", state.brush, 16f..255f, { "${(it * 100 / 255).roundToInt()}%" }) { state.brush = it }
        ToggleLine("Onion skin", "Show the previous frame faintly", state.onion) { state.onion = it }
        if (src.frames.size > 1) ToggleLine("Change every frame", "Moves, flips, stamps and clears apply to the whole animation", state.everyFrame) { state.everyFrame = it }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("←") { state.reshape { m -> shift(m, -1, 0) } }
            Pill("↑") { state.reshape { m -> shift(m, 0, -1) } }
            Pill("↓") { state.reshape { m -> shift(m, 0, 1) } }
            Pill("→") { state.reshape { m -> shift(m, 1, 0) } }
            Pill("Flip ↔") { state.reshape { m -> remap(m) { x, y -> 12 - x to y } } }
            Pill("Flip ↕") { state.reshape { m -> remap(m) { x, y -> x to 12 - y } } }
            Pill("Turn 90°") { state.reshape { m -> remap(m) { x, y -> y to 12 - x } } }
            Pill("Dim") { state.reshape { m -> val c = m.toFrame(); for (y in 0 until 13) for (x in 0 until 13) m[x, y] = c[x, y] * 2 / 3 } }
            Pill("Invert") { state.reshape { it.invert() } }
            Pill("Clear") { state.reshape { it.clear() } }
        }
        Text("Stamp an icon", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 8.dp))
        IconShelves { icon ->
            state.reshape { m -> for (i in 0 until MatrixSpec.CELLS) if (icon.frame[i] > 0) m[i % 13, i / 13] = maxOf(m[i % 13, i / 13], icon.frame[i] * state.brush.toInt() / 255) }
        }
    }
}

/** The icon library, one shelf at a time. */
@Composable
internal fun IconShelves(onPick: (StampIcons.Icon) -> Unit) {
    var shelf by remember { mutableStateOf(StampIcons.shelves.first()) }
    PillRow(StampIcons.shelves.map { it to it }, shelf) { shelf = it }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        itemsIndexed(StampIcons.icons.filter { it.shelf == shelf }) { _, icon ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onPick(icon) }) {
                MatrixView(icon.frame, Modifier.size(56.dp), icon.name)
                Text(icon.name, style = MaterialTheme.typography.labelSmall, color = GlypherColors.Muted)
            }
        }
    }
}

private fun remap(m: MutableFrame, from: (Int, Int) -> Pair<Int, Int>) {
    val c = m.toFrame()
    for (y in 0 until 13) for (x in 0 until 13) { val (a, b) = from(x, y); m[x, y] = c[a, b] }
}

private fun shift(m: MutableFrame, dx: Int, dy: Int) {
    val c = m.toFrame()
    m.clear()
    for (y in 0 until 13) for (x in 0 until 13) if (c[x, y] > 0) m[x + dx, y + dy] = c[x, y]
}

/** Applies the current tool at a tapped cell of the frame being edited. */
fun applyTool(state: EditorState, x: Int, y: Int, dragging: Boolean) {
    val v = state.brush.toInt()
    when (state.tool) {
        Tool.PEN -> state.paintCurrent { m -> m[x, y] = if (!dragging && m[x, y] == v) 0 else v }
        Tool.ERASE -> state.paintCurrent { m -> m[x, y] = 0 }
        Tool.FILL -> if (!dragging) state.paintCurrent { m -> m.floodFill(x, y, v) }
        Tool.LINE, Tool.RECT, Tool.ELLIPSE -> if (!dragging) {
            val a = state.anchor
            if (a == null) state.anchor = x to y
            else {
                state.paintCurrent { m ->
                    when (state.tool) {
                        Tool.LINE -> m.line(a.first, a.second, x, y, v)
                        Tool.RECT -> m.rect(minOf(a.first, x), minOf(a.second, y), maxOf(a.first, x), maxOf(a.second, y), v)
                        else -> m.ellipse(minOf(a.first, x), minOf(a.second, y), maxOf(a.first, x), maxOf(a.second, y), v)
                    }
                }
                state.anchor = null
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Text
// ---------------------------------------------------------------------------------------------

@Composable
private fun TextInspector(state: EditorState, layer: Layer, src: TextSource) {
    fun set(f: (TextSource) -> TextSource) = state.updateLayer(layer.id) { it.copy(source = f(src)) }
    InspectorSection("Text") {
        Field("Text", src.template) { v -> set { it.copy(template = v) } }
        Text("Insert a live value", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
        PillRow(TOKENS, null) { token -> set { it.copy(template = it.template + token) } }
        Text("Size", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 6.dp))
        PillRow(listOf("Small" to "3x5", "Large" to "5x7", "Bold digits" to "4x5"), src.font) { f ->
            set { it.copy(font = f, y = if (f == "5x7") minOf(it.y, 6) else it.y) }
        }
        Text("Motion", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
        PillRow(listOf("Still" to TextMode.STATIC, "Scroll" to TextMode.MARQUEE, "Scroll if long" to TextMode.AUTO), src.mode) { m -> set { it.copy(mode = m) } }
        if (src.mode != TextMode.STATIC) {
            CommitSlider("Speed", src.speed, 2f..30f, { "${it.roundToInt()} px/s" }) { v -> set { it.copy(speed = v) } }
            ToggleLine("Smooth", "Glide between LEDs instead of stepping", src.smooth) { v -> set { it.copy(smooth = v) } }
            CommitSlider("Pause when lined up", src.holdMs.toFloat(), 0f..5_000f, { if (it < 50f) "no pause" else ms(it) }) { v -> set { it.copy(holdMs = (v / 100).roundToInt() * 100) } }
            CommitSlider("Gap between repeats", src.gap.toFloat(), 1f..13f, { "${it.roundToInt()} px" }) { v -> set { it.copy(gap = v.roundToInt()) } }
        } else {
            PillRow(listOf("Left" to TextAlign.START, "Centre" to TextAlign.CENTER, "Right" to TextAlign.END), src.align) { a -> set { it.copy(align = a) } }
        }
        CommitSlider("Row", src.y.toFloat(), 0f..12f, { "${it.roundToInt()}" }) { v -> set { it.copy(y = v.roundToInt()) } }
        CommitSlider("Brightness", src.brightness.toFloat(), 16f..255f, { "${(it * 100 / 255).roundToInt()}%" }) { v -> set { it.copy(brightness = v.roundToInt()) } }
    }
}

// ---------------------------------------------------------------------------------------------
// Spinners and effects
// ---------------------------------------------------------------------------------------------

internal data class ParamSpec(val key: String, val label: String, val range: ClosedFloatingPointRange<Float>, val default: Float, val whole: Boolean = true)

private fun p(key: String, label: String, from: Float, to: Float, default: Float, whole: Boolean = true) = ParamSpec(key, label, from..to, default, whole)

internal val GENERATORS: List<Triple<String, GeneratorKind, List<ParamSpec>>> = listOf(
    Triple("Spinner", GeneratorKind.SPIN, listOf(p("periodMs", "Turn time", 200f, 6000f, 1600f), p("arms", "Arms", 1f, 8f, 1f), p("inner", "Hole", 0f, 6f, 0f, false), p("radius", "Reach", 1f, 6.6f, 6.6f, false), p("trail", "Trail", 0.2f, 4f, 1.6f, false))),
    *listOf(
        "Gravity" to GeneratorKind.GRAVITY, "Fountain" to GeneratorKind.FOUNTAIN,
        "Helix" to GeneratorKind.HELIX, "Meteors" to GeneratorKind.METEORS,
        "Aurora" to GeneratorKind.AURORA, "Pulsar" to GeneratorKind.PULSAR,
        "Warp" to GeneratorKind.WARP, "Rain" to GeneratorKind.RAIN, "Fireworks" to GeneratorKind.FIREWORKS,
    ).map { (name, kind) ->
        Triple(name, kind, listOf(p("periodMs", "Cycle", 400f, 6000f, 2000f), p("count", "Particles", 3f, 36f, 14f)))
    }.toTypedArray(),
    Triple("Waveform", GeneratorKind.WAVEFORM, listOf(p("speed", "Speed", 1f, 20f, 7f, false), p("amp", "Height", 0.1f, 1.2f, 1f, false), p("gap", "Gap between bars", 0f, 2f, 0f))),
    Triple("Spiral", GeneratorKind.SPIRAL, listOf(p("periodMs", "Turn time", 400f, 8000f, 2400f), p("arms", "Arms", 1f, 6f, 2f))),
    Triple("Plasma", GeneratorKind.PLASMA, listOf(p("periodMs", "Drift time", 1000f, 15000f, 6000f))),
    Triple("Snake", GeneratorKind.SNAKE, listOf(p("periodMs", "Lap time", 1500f, 15000f, 5000f), p("tail", "Length", 1f, 30f, 9f))),
    Triple("Confetti", GeneratorKind.CONFETTI, listOf(p("periodMs", "Fall time", 600f, 6000f, 2400f), p("count", "Pieces", 3f, 40f, 16f))),
    Triple("Atom", GeneratorKind.ATOM, listOf(p("periodMs", "Lap time", 500f, 6000f, 1800f), p("count", "Orbits", 1f, 4f, 3f))),
    Triple("Lightning", GeneratorKind.LIGHTNING, listOf(p("periodMs", "Between strikes", 400f, 6000f, 1200f), p("count", "Bolts", 1f, 4f, 1f))),
    Triple("Flame", GeneratorKind.FLAME, listOf(p("periodMs", "Climb time", 50f, 400f, 130f), p("amp", "Height", 0f, 1f, 0.6f, whole = false))),
    Triple("Comet", GeneratorKind.ORBIT, listOf(p("periodMs", "Lap time", 200f, 8000f, 1200f), p("tail", "Tail", 1f, 30f, 8f))),
    Triple("Chase", GeneratorKind.CHASE, listOf(p("periodMs", "Lap time", 200f, 6000f, 1200f), p("segments", "Segments", 1f, 12f, 4f), p("duty", "Lit part", 0.05f, 0.95f, 0.5f, false), p("dim", "Unlit glow", 0f, 120f, 20f))),
    Triple("Ripple", GeneratorKind.RIPPLE, listOf(p("periodMs", "Speed", 300f, 4000f, 1500f), p("width", "Width", 0.5f, 3f, 1.2f, false), p("rings", "Rings", 1f, 4f, 1f))),
    Triple("Breathe", GeneratorKind.BREATHE, listOf(p("periodMs", "Breath", 300f, 6000f, 3000f), p("min", "Low", 0f, 255f, 0f), p("max", "High", 0f, 255f, 255f), p("ring", "Edge only (1)", 0f, 1f, 0f))),
    Triple("Heartbeat", GeneratorKind.HEARTBEAT, listOf(p("periodMs", "Beat", 400f, 3000f, 1400f), p("max", "Strength", 0f, 255f, 255f), p("ring", "Edge only (1)", 0f, 1f, 0f))),
    Triple("Sparkle", GeneratorKind.SPARKLE, listOf(p("density", "Amount", 0.01f, 1f, 0.15f, false), p("fadeMs", "Twinkle", 100f, 3000f, 600f))),
    Triple("Equalizer", GeneratorKind.EQUALIZER, listOf(p("bars", "Bars", 1f, 13f, 6f), p("gap", "Gap", 0f, 2f, 1f), p("speed", "Speed", 0.1f, 4f, 1f, false), p("amp", "Height", 0.1f, 1f, 1f, false))),
    Triple("Bubbles", GeneratorKind.RISE, listOf(p("count", "Bubbles", 1f, 30f, 7f), p("speed", "Speed", 0.5f, 12f, 4f, false))),
    Triple("Scan", GeneratorKind.SCAN, listOf(p("periodMs", "Sweep", 300f, 6000f, 2000f))),
    Triple("Burst", GeneratorKind.BURST, listOf(p("periodMs", "Speed", 300f, 3000f, 900f), p("spokes", "Spokes", 2f, 16f, 8f))),
)

@Composable
private fun GeneratorInspector(state: EditorState, layer: Layer, src: GeneratorSource) {
    InspectorSection("Effect") {
        PillRow(GENERATORS.map { it.first to it.second }, src.kind) { k ->
            state.updateLayer(layer.id) { it.copy(source = GeneratorSource(k, src.seed)) }
        }
        val specs = GENERATORS.firstOrNull { it.second == src.kind }?.third.orEmpty()
        specs.forEach { spec ->
            val value = (src.params[spec.key] ?: spec.default.toDouble()).toFloat()
            CommitSlider(spec.label, value, spec.range, { if (spec.whole) "${it.roundToInt()}" else "%.2f".format(it) }) { v ->
                val stored = if (spec.whole) v.roundToInt().toDouble() else v.toDouble()
                state.updateLayer(layer.id) { it.copy(source = src.copy(params = src.params + (spec.key to stored))) }
            }
        }
        Pill("New random pattern") { state.updateLayer(layer.id) { it.copy(source = src.copy(seed = src.seed + 1)) } }
    }
}

// ---------------------------------------------------------------------------------------------
// Widgets
// ---------------------------------------------------------------------------------------------

internal val WIDGETS = listOf(
    "Clock" to WidgetKind.CLOCK_STACKED, "Rolling digits" to WidgetKind.ROLLING, "Analog" to WidgetKind.CLOCK_ANALOG, "Arcs" to WidgetKind.CLOCK_ARCS, "Planets" to WidgetKind.CLOCK_ORBIT,
    "Binary" to WidgetKind.CLOCK_BINARY, "Hour ring" to WidgetKind.CLOCK_HOUR_RING, "Timer" to WidgetKind.TIMER,
    "Ring" to WidgetKind.PROGRESS_RING, "Fill" to WidgetKind.LEVEL_FILL, "Big number" to WidgetKind.BIG_VALUE, "Bar" to WidgetKind.BAR, "Dots" to WidgetKind.DOT_FILL,
)

@Composable
private fun WidgetInspector(state: EditorState, layer: Layer, src: WidgetSource) {
    fun set(key: String, value: String?) = state.updateLayer(layer.id) {
        it.copy(source = src.copy(params = if (value == null) src.params - key else src.params + (key to value)))
    }
    val p = src.params
    InspectorSection("Widget") {
        PillRow(WIDGETS, src.kind) { k ->
            val keep = p["value"]?.let { mapOf("value" to it) } ?: mapOf("value" to "{battery.level}")
            state.updateLayer(layer.id) { it.copy(source = WidgetSource(k, if (k == WidgetKind.ROLLING) mapOf("value" to "{time:HH}") else keep)) }
        }
        p["part"]?.let { part ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Draws only: $part", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, modifier = Modifier.weight(1f))
                Pill("Draw all of it", fill = GlypherColors.Outline) { set("part", null) }
            }
        }
        when (src.kind) {
            WidgetKind.CLOCK_STACKED -> {
                PillRow(listOf("Bold" to "4x5", "Compact" to "3x5"), p["font"] ?: "4x5") { set("font", it) }
                PillRow(listOf("No seconds" to "none", "Blinking dot" to "blink", "Orbiting seconds" to "ring"), p["seconds"] ?: "none") { set("seconds", it) }
                Text("Digits change by", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(DIGIT_STYLES + ("Cut" to "none"), p["transition"] ?: "roll") { set("transition", it) }
                HourFormat(p["format24"]) { set("format24", it) }
            }
            WidgetKind.ROLLING -> {
                Text("Shows", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(listOf("Hours" to "{time:HH}", "Minutes" to "{time:mm}", "Seconds" to "{time:ss}", "Day" to "{time:dd}", "Month" to "{time:MM}", "Battery" to "{battery.level}", "Progress" to "{progress.percent}"), p["value"]) { set("value", it) }
                PillRow(listOf("Small" to "3x5", "Bold" to "4x5", "Large" to "5x7"), p["font"] ?: "4x5") { set("font", it) }
                Text("Digits change by", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(DIGIT_STYLES, p["style"] ?: "roll") { set("style", it) }
                CommitSlider("Row", p["y"]?.toFloatOrNull() ?: 4f, 0f..12f, { "${it.roundToInt()}" }) { set("y", it.roundToInt().toString()) }
                ToggleLine("Slot machine", "Spin all digits now and then", p["spin"] != null) { set("spin", if (it) "15000" else null) }
                p["spin"]?.toFloatOrNull()?.let { every -> CommitSlider("Spin every", every, 3_000f..60_000f, { "${(it / 1000).roundToInt()} s" }) { set("spin", ((it / 1000).roundToInt() * 1000).toString()) } }
            }
            WidgetKind.CLOCK_ANALOG -> {
                Text("Hands", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(listOf("Lines" to "line", "Dots" to "dots", "Slices" to "sector"), p["hands"] ?: "line") { set("hands", it) }
                Text("Seconds", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(listOf("Dot" to "true", "Ticking hand" to "hand", "Sweeping hand" to "sweep", "None" to "false"), p["seconds"] ?: "true") { set("seconds", it) }
                Text("Marks", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(listOf("Twelve" to "12", "Four" to "4", "Full ring" to "60", "None" to "none"), p["ticks"] ?: "12") { set("ticks", it) }
            }
            WidgetKind.CLOCK_ARCS, WidgetKind.CLOCK_ORBIT -> ToggleLine("Seconds", checked = p["seconds"] != "false") { set("seconds", if (it) null else "false") }
            WidgetKind.CLOCK_BINARY -> Text("Hours and minutes, one column per digit. Follows the 12/24-hour setting.", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
            WidgetKind.CLOCK_HOUR_RING -> HourFormat(p["format24"]) { set("format24", it) }
            WidgetKind.TIMER -> Text("Counts up from when the look starts showing, e.g. how long a call has lasted.", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                .also { PillRow(DIGIT_STYLES, p["style"] ?: "roll") { set("style", it) } }
            else -> {
                Text("Shows", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(listOf("Battery" to "{battery.level}", "Progress" to "{progress.percent}", "Fixed 50" to "50"), p["value"]) { set("value", it) }
                if (src.kind == WidgetKind.PROGRESS_RING) {
                    ToggleLine("Sweep in", checked = p["sweep"] == "true") { set("sweep", if (it) "true" else null) }
                    ToggleLine("Breathing tip", checked = p["pulse"] == "true") { set("pulse", if (it) "true" else null) }
                    CommitSlider("Unlit glow", (p["dim"]?.toFloatOrNull() ?: 24f), 0f..120f, { "${it.roundToInt()}" }) { set("dim", it.roundToInt().toString()) }
                }
                if (src.kind == WidgetKind.LEVEL_FILL) ToggleLine("Liquid surface", checked = p["wave"] == "true") { set("wave", if (it) "true" else null) }
            }
        }
    }
}

private val DIGIT_STYLES = listOf("Roll" to "roll", "Drop" to "drop", "Slide" to "slide", "Flip" to "flip", "Fade" to "fade", "Dust" to "dissolve")

@Composable
private fun HourFormat(value: String?, set: (String?) -> Unit) {
    Text("Hours", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
    PillRow(listOf("Follow setting" to null, "24-hour" to "true", "12-hour" to "false"), value, set)
}
