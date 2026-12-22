package dev.glypher.app.ui.studio

import dev.glypher.app.ui.LocalAppValues
import dev.glypher.app.ui.Tiles
import dev.glypher.app.ui.Deed
import dev.glypher.app.ui.Segments
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import dev.glypher.core.matrix.FontKind
import dev.glypher.core.matrix.PixelFont
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.Ease
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.TextAlign
import dev.glypher.core.model.TextFlow
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.TextStyle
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
fun <T> PillRow(options: List<Pair<String, T>>, selected: T?, onSelect: (T) -> Unit) = Segments(options, selected, onSelect)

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
    "Time" to "{time:HH:mm}", "Seconds" to "{time:ss}", "Day" to "{time:EEE}", "Date" to "{time:d MMM}", "Greeting" to "{greeting}", "Minutes until 18:00" to "{until:18:00}",
    "Battery %" to "{battery.level}", "Battery °C" to "{battery.temp}", "Volts" to "{battery.volts}", "Watts" to "{battery.watts}", "Time to full" to "{battery.time}",
    "Caller" to "{call.name}", "From" to "{notif.person}", "App" to "{notif.app}", "Unread" to "{notif.count}",
    "Song" to "{media.title}", "Artist" to "{media.artist}", "Progress %" to "{progress.percent}", "Minutes to go" to "{progress.minutes:–}", "Device" to "{bluetooth.name}",
    "Next alarm" to "{alarm.next}", "Alarm in" to "{alarm.in}", "Download speed" to "{net.down}", "Upload speed" to "{net.up}", "Network" to "{net.type}",
    "Volume %" to "{volume.percent}", "Screen %" to "{screen.percent}", "Free GB" to "{storage.free}", "Storage %" to "{storage.percent}", "Memory %" to "{ram.percent}", "Uptime" to "{uptime}",
    "Day %" to "{day.percent}", "Hours left" to "{day.left}", "Day of year" to "{day.number}", "Week" to "{week}", "Year %" to "{year.percent}", "Days left" to "{year.left}", "Moon" to "{moon.name}", "Moon %" to "{moon.percent}",
)

/** Values that make sense on a gauge, with the range each one covers. */
private val LEVELS = listOf(
    "Battery" to "{battery.level}", "Progress" to "{progress.percent}", "Day" to "{day.percent}", "Year" to "{year.percent}", "Minutes" to "{time:mm}", "Seconds" to "{time:ss}", "Volume" to "{volume.percent}",
    "Screen" to "{screen.percent}", "Memory" to "{ram.percent}", "Storage" to "{storage.percent}", "Battery °C" to "{battery.temp}", "Watts" to "{battery.watts}", "Moon" to "{moon.percent}", "Fixed" to "50",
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
        CommitSlider("Brightness", layer.brightness, 0.1f..2f, { "${(it * 100).roundToInt()}%" }) { v -> state.updateLayer(layer.id) { it.copy(brightness = v) } }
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
        ToggleLine("Play backwards", "Frames, particles and movement run in reverse", layer.reverse) { v ->
            state.updateLayer(layer.id) { it.copy(reverse = v) }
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
        val at = state.frameIndex
        val many = src.frames.size > 1
        Tiles(
            listOf(
                Deed("New") { state.editFrames { it.add(at + 1, FrameData(Frame.BLANK.toBase64(), it[at].durationMs)) }; state.selectFrame(at + 1) },
                Deed("Duplicate") { state.editFrames { it.add(at + 1, it[at]) }; state.selectFrame(at + 1) },
                Deed("Copy") { state.copied = src.frames.getOrNull(at)?.pixels },
                Deed("Paste", state.copied != null) { state.copied?.let { px -> state.editFrames { it[at] = it[at].copy(pixels = px) } } },
                Deed("Earlier", at > 0) { state.editFrames { l -> l.add(at - 1, l.removeAt(at)) }; state.selectFrame(at - 1) },
                Deed("Later", at < src.frames.lastIndex) { state.editFrames { l -> l.add(at + 1, l.removeAt(at)) }; state.selectFrame(at + 1) },
                Deed("Blend on", many) { state.blendToNext() },
                Deed("Delete", many) { state.editFrames { if (it.size > 1) it.removeAt(at) } },
            ),
            4, Modifier.padding(top = 6.dp),
        )
        src.frames.getOrNull(state.frameIndex)?.let { f ->
            CommitSlider("Frame length", f.durationMs.toFloat(), 30f..2000f, { "${it.roundToInt()}ms" }) { v ->
                state.editFrames { it[state.frameIndex] = it[state.frameIndex].copy(durationMs = v.roundToInt()) }
            }
            if (many) Tiles(
                listOf(
                    Deed("Same for every frame") { state.editFrames { l -> l.indices.forEach { i -> l[i] = l[i].copy(durationMs = f.durationMs) } } },
                    Deed("Reverse the order") { state.editFrames { it.reverse() } },
                ),
                2,
            )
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
        Tiles(
            listOf(
                Deed("Left") { state.reshape { m -> shift(m, -1, 0) } },
                Deed("Up") { state.reshape { m -> shift(m, 0, -1) } },
                Deed("Down") { state.reshape { m -> shift(m, 0, 1) } },
                Deed("Right") { state.reshape { m -> shift(m, 1, 0) } },
            ),
            4,
        )
        Tiles(
            listOf(
                Deed("Flip ↔") { state.reshape { m -> remap(m) { x, y -> 12 - x to y } } },
                Deed("Flip ↕") { state.reshape { m -> remap(m) { x, y -> x to 12 - y } } },
                Deed("Turn 90°") { state.reshape { m -> remap(m) { x, y -> y to 12 - x } } },
                Deed("Dim") { state.reshape { m -> val c = m.toFrame(); for (y in 0 until 13) for (x in 0 until 13) m[x, y] = c[x, y] * 2 / 3 } },
                Deed("Invert") { state.reshape { it.invert() } },
                Deed("Clear") { state.reshape { it.clear() } },
            ),
            3,
        )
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
        PillRow(LocalAppValues.current.flatMap { it.tokens } + TOKENS, null) { token -> set { it.copy(template = it.template + token) } }
        Text("Font", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 6.dp))
        FontPicker(src.font, src.template) { f -> set { it.copy(font = f, y = centred(f)) } }
        Text("Style", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 6.dp))
        PillRow(listOf("Plain" to TextStyle.PLAIN, "On a band" to TextStyle.BOXED, "Outline" to TextStyle.OUTLINE, "Shadow" to TextStyle.SHADOW, "Faded edges" to TextStyle.FADED), src.style) { v -> set { it.copy(style = v) } }
        Text("Motion", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
        PillRow(listOf("Still" to TextMode.STATIC, "Scroll" to TextMode.MARQUEE, "Scroll if long" to TextMode.AUTO), src.mode) { m -> set { it.copy(mode = m) } }
        if (src.mode != TextMode.STATIC) {
            PillRow(listOf("← Left" to TextFlow.LEFT, "→ Right" to TextFlow.RIGHT, "↑ Up" to TextFlow.UP, "↓ Down" to TextFlow.DOWN), src.flow) { v -> set { it.copy(flow = v) } }
            CommitSlider("Speed", src.speed, 2f..40f, { "${it.roundToInt()} px/s" }) { v -> set { it.copy(speed = v) } }
            ToggleLine("Smooth", "Glide between LEDs instead of stepping", src.smooth) { v -> set { it.copy(smooth = v) } }
            CommitSlider("Pause when lined up", src.holdMs.toFloat(), 0f..5_000f, { if (it < 50f) "no pause" else ms(it) }) { v -> set { it.copy(holdMs = (v / 100).roundToInt() * 100) } }
            CommitSlider("Gap between repeats", src.gap.toFloat(), 1f..13f, { "${it.roundToInt()} px" }) { v -> set { it.copy(gap = v.roundToInt()) } }
        } else {
            Text("Align", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 4.dp))
            PillRow(listOf("Left" to TextAlign.START, "Centre" to TextAlign.CENTER, "Right" to TextAlign.END), src.align) { a -> set { it.copy(align = a) } }
        }
        CommitSlider("Row", src.y.toFloat(), -4f..12f, { "${it.roundToInt()}" }) { v -> set { it.copy(y = v.roundToInt()) } }
        CommitSlider("Letter spacing", (src.spacing ?: 1).toFloat(), 0f..5f, { if (src.spacing == null && it == 1f) "as designed" else "${it.roundToInt()} px" }) { v -> set { it.copy(spacing = v.roundToInt()) } }
        CommitSlider("Wave", src.wave, 0f..4f, { if (it < 0.1f) "still" else "%.1f px".format(it) }) { v -> set { it.copy(wave = if (v < 0.1f) 0f else v) } }
        CommitSlider("Brightness", src.brightness.toFloat(), 16f..255f, { "${(it * 100 / 255).roundToInt()}%" }) { v -> set { it.copy(brightness = v.roundToInt()) } }
    }
}

/** Row that puts a font in the middle of the matrix. */
private fun centred(font: String) = (MatrixSpec.SIZE - PixelFont.byId(font).height) / 2

/** Every font, drawn on the matrix with what the layer says, filtered by kind. */
@Composable
internal fun FontPicker(selected: String, text: String, digits: Boolean = false, onPick: (String) -> Unit) {
    val plain = text.replace(Regex("""\{[^\}]*\}"""), "").trim()
    val sample = if (digits) "10" else plain.ifEmpty { "Ag" }
    // Fonts with only digits are no use for words.
    val usable = remember(sample) { PixelFont.ALL.filter { !it.digitsOnly || sample.all { c -> c.isDigit() || c in " :.-" } } }
    val kinds = remember(usable) { usable.map { it.kind }.distinct() }
    var kind by remember { mutableStateOf<FontKind?>(null) }
    val shown = usable.filter { kind == null || it.kind == kind }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (listOf<FontKind?>(null) + kinds).forEach { k ->
            val on = k == kind
            Text(
                k?.label ?: "All",
                Modifier.clip(CircleShape).background(if (on) GlypherColors.White else GlypherColors.Card).clickable { kind = k }.padding(horizontal = 14.dp, vertical = 7.dp),
                style = MaterialTheme.typography.bodySmall, color = if (on) GlypherColors.Black else GlypherColors.White,
            )
        }
    }
    LazyRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), state = rememberLazyListState(shown.indexOfFirst { it.id == selected }.coerceAtLeast(0))) {
        itemsIndexed(shown, key = { _, f -> f.id }) { _, font ->
            val frame = remember(font.id, sample) {
                // As much of the layer's own words as fits, or a sample.
                val fits = (sample.length downTo 1).map(sample::take).firstOrNull { font.measure(it) <= MatrixSpec.SIZE } ?: sample.take(1)
                MutableFrame().also { font.draw(it, fits, (MatrixSpec.SIZE - font.measure(fits)) / 2, (MatrixSpec.SIZE - font.height) / 2, 255) }.toFrame()
            }
            Column(Modifier.clip(RoundedCornerShape(18.dp)).clickable { onPick(font.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                MatrixView(frame, Modifier.size(66.dp).border(BorderStroke(2.dp, if (font.id == selected) GlypherColors.White else GlypherColors.Card), CircleShape).padding(3.dp), font.label)
                Text(font.label, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false, color = if (font.id == selected) GlypherColors.White else GlypherColors.Muted)
            }
        }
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
        "Warp" to GeneratorKind.WARP, "Rain" to GeneratorKind.RAIN,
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
    Triple("Fireworks", GeneratorKind.FIREWORKS, listOf(p("periodMs", "Cycle", 600f, 6000f, 2000f), p("rockets", "Rockets", 1f, 4f, 1f), p("count", "Sparks", 4f, 40f, 16f), p("spread", "Size", 0.4f, 1.8f, 1f, false), p("gravity", "Gravity", 0f, 2f, 1f, false))),
    Triple("Explosion", GeneratorKind.EXPLOSION, listOf(p("periodMs", "Cycle", 400f, 5000f, 1400f), p("count", "Pieces", 6f, 60f, 28f), p("gravity", "Gravity", 0f, 2f, 0.4f, false))),
    Triple("Sparkler", GeneratorKind.SPARKLER, listOf(p("periodMs", "Spark life", 200f, 2000f, 600f), p("count", "Sparks", 4f, 40f, 18f), p("spread", "Size", 0.3f, 1.8f, 1f, false))),
    Triple("Embers", GeneratorKind.EMBERS, listOf(p("periodMs", "Life", 600f, 6000f, 2400f), p("count", "Specks", 3f, 40f, 16f), p("wind", "Wind", -1f, 1f, 0.15f, false))),
    Triple("Snow", GeneratorKind.SNOW, listOf(p("periodMs", "Fall time", 1000f, 12000f, 5000f), p("count", "Flakes", 3f, 40f, 14f), p("wind", "Wind", -1f, 1f, 0f, false), p("pile", "Settled rows", 0f, 6f, 0f))),
    Triple("Volcano", GeneratorKind.VOLCANO, listOf(p("periodMs", "Cycle", 600f, 5000f, 1800f), p("count", "Lava", 4f, 40f, 16f), p("spread", "Width", 0.3f, 2f, 1f, false))),
    Triple("Fireflies", GeneratorKind.FIREFLIES, listOf(p("periodMs", "Wander", 1500f, 12000f, 5000f), p("count", "Fireflies", 1f, 24f, 8f))),
    Triple("Swarm", GeneratorKind.SWARM, listOf(p("periodMs", "Turn time", 1000f, 8000f, 4000f), p("count", "Birds", 3f, 40f, 16f))),
    Triple("Galaxy", GeneratorKind.GALAXY, listOf(p("periodMs", "Turn time", 1500f, 20000f, 8000f), p("count", "Stars", 10f, 90f, 46f), p("arms", "Arms", 1f, 6f, 2f))),
    Triple("Tornado", GeneratorKind.TORNADO, listOf(p("periodMs", "Turn time", 400f, 5000f, 1400f), p("count", "Debris", 8f, 70f, 34f))),
    Triple("Code rain", GeneratorKind.CODE, listOf(p("periodMs", "Fall time", 600f, 6000f, 2200f), p("count", "Columns", 1f, 13f, 9f), p("tail", "Tail", 1f, 12f, 6f))),
    Triple("Lava lamp", GeneratorKind.LAVA, listOf(p("periodMs", "Drift time", 1500f, 15000f, 7000f), p("count", "Blobs", 2f, 8f, 5f))),
    Triple("Balls", GeneratorKind.BALLS, listOf(p("periodMs", "Bounce time", 500f, 6000f, 2400f), p("count", "Balls", 1f, 8f, 3f))),
    Triple("Radar", GeneratorKind.RADAR, listOf(p("periodMs", "Sweep", 600f, 8000f, 2600f), p("count", "Echoes", 0f, 8f, 3f))),
    Triple("Bloom", GeneratorKind.BLOOM, listOf(p("periodMs", "Open and close", 800f, 10000f, 3000f), p("count", "Petals", 2f, 12f, 5f))),
    Triple("Tunnel", GeneratorKind.TUNNEL, listOf(p("periodMs", "Speed", 500f, 8000f, 2400f), p("count", "Sides", 3f, 12f, 4f))),
    Triple("Smoke", GeneratorKind.SMOKE, listOf(p("periodMs", "Rise time", 1000f, 9000f, 3600f), p("count", "Puffs", 2f, 20f, 9f), p("wind", "Wind", -1f, 1f, 0.2f, false))),
    Triple("Starfield", GeneratorKind.STARFIELD, listOf(p("periodMs", "Drift time", 1500f, 20000f, 6000f), p("count", "Stars", 4f, 60f, 24f))),
    Triple("Shooting stars", GeneratorKind.SHOOTING_STARS, listOf(p("periodMs", "Between", 800f, 8000f, 2600f), p("count", "Stars", 1f, 6f, 2f))),
    Triple("Dust", GeneratorKind.DUST, listOf(p("periodMs", "Drift time", 2000f, 20000f, 8000f), p("count", "Motes", 3f, 40f, 16f))),
    Triple("Puddle", GeneratorKind.PUDDLE, listOf(p("periodMs", "Ring time", 500f, 5000f, 1600f), p("count", "Drops", 1f, 8f, 3f))),
    Triple("Gas", GeneratorKind.GAS, listOf(p("periodMs", "Cycle", 1000f, 12000f, 4000f), p("count", "Molecules", 2f, 30f, 10f), p("speed", "Speed", 0.2f, 3f, 1f, false))),
    Triple("Waterfall", GeneratorKind.WATERFALL, listOf(p("periodMs", "Fall time", 500f, 4000f, 1400f), p("count", "Drops", 4f, 50f, 22f), p("width", "Width", 1f, 12f, 5f, false))),
    Triple("Welding", GeneratorKind.WELDING, listOf(p("periodMs", "Spark life", 300f, 3000f, 900f), p("count", "Sparks", 4f, 40f, 20f))),
    Triple("Charge", GeneratorKind.CHARGE, listOf(p("periodMs", "Build time", 500f, 5000f, 1600f), p("count", "Particles", 4f, 40f, 16f))),
    Triple("Current", GeneratorKind.CURRENT, listOf(p("periodMs", "Climb time", 300f, 4000f, 1200f), p("lanes", "Wires", 1f, 7f, 4f))),
    Triple("Whirlpool", GeneratorKind.WHIRLPOOL, listOf(p("periodMs", "Swirl time", 800f, 8000f, 3000f), p("count", "Particles", 4f, 50f, 22f))),
    Triple("Petals", GeneratorKind.PETALS, listOf(p("periodMs", "Fall time", 1500f, 12000f, 5200f), p("count", "Petals", 1f, 20f, 8f), p("wind", "Wind", -1.5f, 1.5f, 0.6f, false))),
    Triple("Comets", GeneratorKind.COMETS, listOf(p("periodMs", "Lap time", 800f, 10000f, 3200f), p("count", "Comets", 1f, 6f, 3f))),
    Triple("Pulse rings", GeneratorKind.PULSE_RINGS, listOf(p("periodMs", "Pulse", 400f, 6000f, 2200f), p("rings", "Rings", 1f, 5f, 3f))),
    Triple("Burst", GeneratorKind.BURST, listOf(p("periodMs", "Speed", 300f, 3000f, 900f), p("spokes", "Spokes", 2f, 16f, 8f))),
)

/** What every animation understands, whatever it draws. */
private val FRAMING = listOf(
    p("bright", "Brightness", 0f, 1f, 1f, false), p("contrast", "Contrast", 0.3f, 3f, 1f, false), p("hole", "Empty middle", 0f, 6f, 0f, false), p("reach", "Visible radius", 1f, 9f, 9f, false),
    p("shiftX", "Left / right", -6f, 6f, 0f), p("shiftY", "Up / down", -6f, 6f, 0f), p("turn", "Turned by", 0f, 360f, 0f),
)

private val BURSTS = listOf("Peony" to 0.0, "Ring" to 1.0, "Willow" to 2.0, "Crackle" to 3.0, "Palm" to 4.0, "All in turn" to 5.0)

@Composable
private fun GeneratorInspector(state: EditorState, layer: Layer, src: GeneratorSource) {
    InspectorSection("Effect") {
        PillRow(GENERATORS.map { it.first to it.second }, src.kind) { k ->
            state.updateLayer(layer.id) { it.copy(source = GeneratorSource(k, src.seed)) }
        }
        if (src.kind == GeneratorKind.FIREWORKS) PillRow(BURSTS, src.params["style"] ?: 0.0) { v -> state.updateLayer(layer.id) { it.copy(source = src.copy(params = src.params + ("style" to v))) } }
        var framing by remember(layer.id) { mutableStateOf(false) }
        val specs = GENERATORS.firstOrNull { it.second == src.kind }?.third.orEmpty() + if (framing) FRAMING else emptyList()
        specs.forEach { spec ->
            val value = (src.params[spec.key] ?: spec.default.toDouble()).toFloat()
            CommitSlider(spec.label, value, spec.range, { if (spec.whole) "${it.roundToInt()}" else "%.2f".format(it) }) { v ->
                val stored = if (spec.whole) v.roundToInt().toDouble() else v.toDouble()
                state.updateLayer(layer.id) { it.copy(source = src.copy(params = src.params + (spec.key to stored))) }
            }
        }
        if (framing) PillRow(listOf("As is" to 0.0, "Mirror ↔" to 1.0, "Mirror ↕" to 2.0, "Both" to 3.0), src.params["mirror"] ?: 0.0) { v -> state.updateLayer(layer.id) { it.copy(source = src.copy(params = src.params + ("mirror" to v))) } }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (framing) "Fewer controls" else "Light & framing", fill = GlypherColors.Outline) { framing = !framing }
            Pill("Shuffle", fill = GlypherColors.Outline) { state.updateLayer(layer.id) { it.copy(source = src.copy(seed = src.seed + 1)) } }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Widgets
// ---------------------------------------------------------------------------------------------

internal val WIDGETS = listOf(
    "Clock" to WidgetKind.CLOCK_STACKED, "Rolling digits" to WidgetKind.ROLLING, "Analog" to WidgetKind.CLOCK_ANALOG, "Arcs" to WidgetKind.CLOCK_ARCS, "Planets" to WidgetKind.CLOCK_ORBIT,
    "Binary" to WidgetKind.CLOCK_BINARY, "Hour ring" to WidgetKind.CLOCK_HOUR_RING, "Timer" to WidgetKind.TIMER,
    "Ring" to WidgetKind.PROGRESS_RING, "Fill" to WidgetKind.LEVEL_FILL, "Big number" to WidgetKind.BIG_VALUE, "Bar" to WidgetKind.BAR, "Dots" to WidgetKind.DOT_FILL,
    "Needle" to WidgetKind.NEEDLE, "Hourglass" to WidgetKind.HOURGLASS, "Cup" to WidgetKind.CUP, "Battery" to WidgetKind.BATTERY, "Steps" to WidgetKind.STEPS, "Moon" to WidgetKind.MOON,
)

@Composable
private fun WidgetInspector(state: EditorState, layer: Layer, src: WidgetSource) {
    fun set(key: String, value: String?) = state.updateLayer(layer.id) {
        it.copy(source = src.copy(params = if (value == null) src.params - key else src.params + (key to value)))
    }
    val p = src.params
    @Composable
    fun slide(key: String, label: String, range: ClosedFloatingPointRange<Float>, default: Float, unit: String = "", whole: Boolean = true) =
        CommitSlider(label, p[key]?.toFloatOrNull() ?: default, range, { (if (whole) "${it.roundToInt()}" else "%.2f".format(it)) + unit }) { v -> set(key, if (whole) "${v.roundToInt()}" else "%.2f".format(java.util.Locale.ROOT, v)) }
    @Composable
    fun flag(key: String, label: String, default: Boolean) = ToggleLine(label, checked = p[key]?.toBooleanStrictOrNull() ?: default) { set(key, if (it == default) null else "$it") }
    @Composable
    fun pick(key: String, label: String, default: String, vararg options: Pair<String, String>) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 6.dp))
        PillRow(options.toList(), p[key] ?: default) { set(key, it) }
    }
    InspectorSection("Widget") {
        PillRow(WIDGETS, src.kind) { k ->
            val keep = if (k == WidgetKind.MOON) emptyMap() else p["value"]?.let { mapOf("value" to it) } ?: mapOf("value" to "{battery.level}")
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
                PillRow(listOf("Rounded" to "round", "Bold" to "4x5", "Compact" to "3x5"), p["font"] ?: "4x5") { set("font", it) }
                slide("brightness", "Brightness", 16f..255f, 255f)
                PillRow(listOf("No seconds" to "none", "Blinking dot" to "blink", "Orbiting seconds" to "ring"), p["seconds"] ?: "none") { set("seconds", it) }
                Text("Digits change by", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(DIGIT_STYLES + ("Cut" to "none"), p["transition"] ?: "roll") { set("transition", it) }
                HourFormat(p["format24"]) { set("format24", it) }
            }
            WidgetKind.ROLLING -> {
                Text("Shows", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                PillRow(listOf("Hours" to "{time:HH}", "Minutes" to "{time:mm}", "Seconds" to "{time:ss}", "Day" to "{time:dd}", "Month" to "{time:MM}", "Battery" to "{battery.level}", "Progress" to "{progress.percent}") + LocalAppValues.current.flatMap { it.tokens }, p["value"]) { set("value", it) }
                FontPicker(p["font"] ?: "4x5", "", digits = true) { f -> state.updateLayer(layer.id) { it.copy(source = src.copy(params = p + mapOf("font" to f, "y" to "${centred(f)}"))) } }
                slide("brightness", "Brightness", 16f..255f, 255f)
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
                slide("hourLength", "Hour hand", 0f..6f, 3.4f, whole = false)
                slide("minuteLength", "Minute hand", 0f..6f, 5.6f, whole = false)
                slide("hourBright", "Hour brightness", 0f..255f, 170f)
                slide("minuteBright", "Minute brightness", 0f..255f, 255f)
            }
            WidgetKind.CLOCK_ARCS, WidgetKind.CLOCK_ORBIT -> ToggleLine("Seconds", checked = p["seconds"] != "false") { set("seconds", if (it) null else "false") }
            WidgetKind.CLOCK_BINARY -> Unit
            WidgetKind.CLOCK_HOUR_RING -> HourFormat(p["format24"]) { set("format24", it) }
            WidgetKind.TIMER -> Unit
                .also { PillRow(DIGIT_STYLES, p["style"] ?: "roll") { set("style", it) } }
            else -> {
                Text("Shows", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                val theirs = LocalAppValues.current.filter { it.gauge != null }
                PillRow(theirs.map { it.label to it.gauge!! } + LEVELS, p["value"]) { v -> theirs.firstOrNull { it.gauge == v }?.let { a -> state.updateLayer(layer.id) { it.copy(source = src.copy(params = p + mapOf("value" to v, "min" to a.range.first, "max" to a.range.second))) } } ?: state.updateLayer(layer.id) { it.copy(source = src.copy(params = p + ("value" to v) + (if (v.startsWith("{time:")) mapOf("min" to "0", "max" to "60") else mapOf("min" to "0", "max" to "100")))) } }
                p["value"]?.toFloatOrNull()?.let { fixed -> CommitSlider("Level", fixed, 0f..100f, { "${it.roundToInt()}" }) { set("value", "${it.roundToInt()}") } }
                if (src.kind != WidgetKind.BIG_VALUE) {
                    slide("min", "Empty at", 0f..100f, 0f)
                    slide("max", "Full at", 1f..200f, 100f)
                }
                when (src.kind) {
                    WidgetKind.PROGRESS_RING -> {
                        flag("sweep", "Sweep in", false); flag("pulse", "Breathing tip", false); flag("ccw", "Anticlockwise", false)
                        slide("start", "Starts at", 0f..360f, 0f, "°"); slide("thick", "Thickness", 1f..4f, 1f); slide("segments", "Segments", 0f..24f, 0f); slide("dim", "Unlit glow", 0f..120f, 24f)
                    }
                    WidgetKind.LEVEL_FILL -> {
                        flag("wave", "Liquid surface", false)
                        pick("from", "Fills from", "bottom", "Bottom" to "bottom", "Top" to "top", "Left" to "left", "Right" to "right", "Middle" to "centre")
                        if (p["wave"] == "true") { slide("height", "Wave height", 0f..4f, 1f, whole = false); slide("speed", "Wave speed", 0f..5f, 1f, whole = false) }
                        slide("dim", "Unlit glow", 0f..120f, 0f)
                    }
                    WidgetKind.BIG_VALUE -> {
                        FontPicker(p["font"] ?: "5x7", "", digits = true) { set("font", it) }
                        slide("y", "Row", -4f..12f, 3f)
                        Field("Unit after the number", p["unit"].orEmpty()) { set("unit", it.take(2).ifEmpty { null }) }
                    }
                    WidgetKind.BAR -> {
                        flag("number", "Number above", true)
                        slide("y", "Row", 0f..12f, 8f); slide("thick", "Thickness", 1f..8f, 2f); slide("dim", "Unlit glow", 0f..120f, 30f)
                    }
                    WidgetKind.DOT_FILL -> {
                        pick("order", "Fills", "bottom", "From the bottom" to "bottom", "In a spiral" to "spiral", "From the middle" to "centre", "At random" to "scatter")
                        slide("dim", "Unlit glow", 0f..120f, 18f)
                    }
                    WidgetKind.NEEDLE -> { flag("number", "Number", false); flag("ticks", "Marks", true); slide("sweep", "Dial", 90f..350f, 240f, "°") }
                    WidgetKind.CUP -> flag("steam", "Steam", true)
                    WidgetKind.BATTERY -> flag("upright", "Upright", false)
                    WidgetKind.STEPS -> slide("bars", "Steps", 2f..6f, 4f)
                    WidgetKind.MOON -> Text("Tonight's moon, unless you give it a level.", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted).also { if (p["value"] != null) Pill("Use tonight's", fill = GlypherColors.Outline) { set("value", null) } }
                    else -> Unit
                }
                slide("bright", "Brightness", 0.05f..1f, 1f, whole = false)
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
