package dev.glypher.app.ui.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.LocalCompositor
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.MatrixChannel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The layer editor: a live matrix you can draw on or drag layers around, transport controls,
 * a timeline of every layer, the selected layer's settings, and the look's own settings.
 */
@Composable
fun Editor(runtime: GlypherRuntime, initial: Scene, isNew: Boolean, onClose: () -> Unit) {
    val state = remember(initial.id) { EditorState(initial) }
    val scope = rememberCoroutineScope()
    val ctx = rememberPreviewContext(runtime)
    val compositor = LocalCompositor.current
    var mirror by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    /** Free-running clock while playing, so "keep running" layers don't jump at the loop. */
    var clock by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.playing) {
        if (!state.playing) { state.syncFrameToPlayhead(); return@LaunchedEffect }
        val base = state.playhead
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { now ->
                clock = base + (now - start)
                state.playhead = clock % state.length
            }
        }
    }

    val selected = state.selected
    val frames = state.framesOf(selected)
    val frame = remember(state.scene, state.playhead, state.playing, state.frameIndex, state.onion, ctx.wallClockMs / 500, clock) {
        renderCanvas(state, compositor, ctx.copy(wallClockMs = System.currentTimeMillis()), if (state.playing) clock else state.playhead)
    }

    LaunchedEffect(mirror, frame) { if (mirror) runtime.driver.submit(MatrixChannel.APP, frame) }
    DisposableEffect(mirror) {
        if (mirror) runtime.driver.acquire()
        onDispose { if (mirror) { runtime.director.reassert(); runtime.driver.release() } }
    }

    fun close() { if (state.dirty && !confirmDiscard) confirmDiscard = true else onClose() }
    BackHandler { close() }

    fun save() = scope.launch {
        val s = state.scene
        runtime.library.saveScene(s.copy(name = s.name.ifBlank { "Untitled" }, description = s.description.ifBlank { "Made in Studio" }))
        onClose()
    }

    // Drag-to-move for non-drawing layers: remember the last cell under the finger.
    var lastCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var inGesture by remember { mutableStateOf(false) }

    Page(
        title = if (isNew) "New look" else "Edit look",
        onBack = { close() },
        actions = {
            Pill(if (mirror) "On Glyph" else "Show on Glyph", selected = mirror) { mirror = !mirror }
            Spacer(Modifier.width(8.dp))
            Pill("Save", primary = true) { save() }
        },
    ) {
        if (confirmDiscard) item(key = "discard") {
            Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp)).background(GlypherColors.Card).padding(20.dp)) {
                Text("Leave without saving?", style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
                Text("Your changes to this look will be lost.", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Save", primary = true) { save() }
                    Pill("Discard") { onClose() }
                    Pill("Keep editing") { confirmDiscard = false }
                }
            }
        }

        // ---- canvas ------------------------------------------------------------------------
        item(key = "canvas") {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MatrixView(
                    frame,
                    Modifier.size(290.dp),
                    "Editable matrix",
                    onCell = { x, y, dragging ->
                        val layer = state.selected ?: return@MatrixView
                        if (dragging && !inGesture) { state.beginGesture(); inGesture = true }
                        state.playing = false
                        if (layer.source is FramesSource) {
                            val pose = state.poseOf(layer)
                            val lx = x - layer.transform.offsetX - pose.x
                            val ly = y - layer.transform.offsetY - pose.y
                            if (lx in 0 until MatrixSpec.SIZE && ly in 0 until MatrixSpec.SIZE) applyTool(state, lx, ly, dragging)
                        } else if (dragging) {
                            val last = lastCell
                            if (last != null && (last.first != x || last.second != y)) state.setPose(layer, dx = x - last.first, dy = y - last.second)
                            lastCell = x to y
                        }
                    },
                    onRelease = { lastCell = null; if (inGesture) { state.endGesture(); inGesture = false } },
                )
                Text(
                    when {
                        selected == null -> "Add a layer to start"
                        selected.source is FramesSource -> "${selected.name} · frame ${state.frameIndex + 1} of ${frames?.frames?.size ?: 1} · ${state.tool.label}"
                        else -> "${selected.name} · drag to move"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }

        // ---- transport ---------------------------------------------------------------------
        item(key = "transport") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pill(if (state.playing) "Pause" else "Play", primary = true) { state.playing = !state.playing }
                Spacer(Modifier.width(8.dp))
                Pill("⏮") { state.playing = false; state.playhead = 0; state.syncFrameToPlayhead() }
                Spacer(Modifier.width(12.dp))
                Text(
                    "%.2f / %.1fs".format(state.playhead / 1000f, state.length / 1000f),
                    style = DotStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize), color = GlypherColors.White,
                    modifier = Modifier.weight(1f),
                )
                Pill("Undo", selected = false) { if (state.canUndo) state.undo() }
            }
        }
        item(key = "timeline") { Timeline(state) }

        // ---- layers ------------------------------------------------------------------------
        item(key = "layers") {
            SectionHeader("Layers")
            Column(Modifier.padding(horizontal = 16.dp)) {
                state.scene.layers.asReversed().forEach { layer ->
                    val sel = layer.id == state.selectedLayerId
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (sel) GlypherColors.CardPressed else GlypherColors.Card)
                            .clickable { state.selectedLayerId = layer.id; state.frameIndex = 0; state.syncFrameToPlayhead(); state.anchor = null }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(kindLabel(layer), style = MaterialTheme.typography.labelMedium, color = GlypherColors.Muted, modifier = Modifier.width(72.dp))
                        Text(
                            layer.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (layer.visible) GlypherColors.White else GlypherColors.Faint, modifier = Modifier.weight(1f),
                        )
                        if (sel) Text("●", color = GlypherColors.Red)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected != null) {
                        Pill("Up") { state.moveSelected(1) }
                        Pill("Down") { state.moveSelected(-1) }
                        Pill("Duplicate") { state.duplicateSelected() }
                        Pill(if (selected.visible) "Hide" else "Show") { state.updateSelected { it.copy(visible = !it.visible) } }
                        Pill("Delete") { state.deleteSelected() }
                    }
                }
                Text("Add", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NewLayer.entries.forEach { k -> Pill("+ ${k.label}") { state.addLayer(k) } }
                }
            }
        }

        // ---- selected layer ----------------------------------------------------------------
        if (selected != null) item(key = "inspector-${selected.id}") { LayerInspector(state, selected) }

        // ---- look ----------------------------------------------------------------------------
        item(key = "look") {
            val scene = state.scene
            InspectorSection("Look") {
                Field("Name", scene.name) { v -> state.updateScene { it.copy(name = v) } }
                Field("Description", scene.description) { v -> state.updateScene { it.copy(description = v) } }
                CommitSlider("Length", state.length.toFloat(), 500f..10_000f, { "%.1fs".format(it / 1000f) }) { v ->
                    val ms = ((v / 100f).roundToInt() * 100).toLong()
                    state.updateScene { it.copy(cycleMs = ms) }
                    state.playhead = state.playhead.coerceAtMost(ms - 1)
                }
                Text(
                    "Layers set to Loop repeat inside this length. When the look is used for a one-time moment (like Paired), it plays once for this long.",
                    style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted,
                )
                Text("Use for", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 10.dp))
                PillRow(categoryOptions(), scene.category) { c -> state.updateScene { it.copy(category = c) } }
                Text(
                    "Your looks can be picked for any moment; this just files it under one.",
                    style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted,
                )
            }
            if (!isNew && !BuiltInPresets.isBuiltIn(scene.id)) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!confirmDelete) Pill("Delete look") { confirmDelete = true }
                    else {
                        Pill("Really delete", primary = true) { scope.launch { runtime.library.deleteScene(scene.id); onClose() } }
                        Pill("Cancel") { confirmDelete = false }
                    }
                }
            }
        }
    }
}

/**
 * What the editor canvas shows. Playing: the whole look. Paused on a drawing: the frame being
 * edited (with the previous frame faintly behind it) composited with everything else.
 */
private fun renderCanvas(state: EditorState, compositor: dev.glypher.core.render.Compositor, ctx: dev.glypher.core.render.RenderContext, t: Long): Frame {
    val scene = state.scene
    val layer = state.selected
    val frames = state.framesOf(layer)
    if (state.playing || layer == null || frames == null) return compositor.render(scene, t, ctx)

    val current = frames.frames.getOrNull(state.frameIndex) ?: return compositor.render(scene, t, ctx)
    // Show the edited frame even if the playhead is outside the layer's window.
    val still = layer.copy(source = FramesSource(listOf(current.copy(durationMs = 1000)), LoopMode.LOOP), startMs = 0, endMs = null, visible = true)
    val others = scene.layers.map { if (it.id == layer.id) still else it }
    val out = compositor.render(others, t, ctx, scene.cycleMs).toMutable()
    if (state.onion && state.frameIndex > 0) {
        val prev = Frame.fromBase64OrBlank(frames.frames[state.frameIndex - 1].pixels)
        val pose = state.poseOf(layer)
        val ox = layer.transform.offsetX + pose.x
        val oy = layer.transform.offsetY + pose.y
        for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
            val v = prev[x, y]
            if (v > 0 && MatrixSpec.isLit(x + ox, y + oy) && out[x + ox, y + oy] == 0) out[x + ox, y + oy] = 40
        }
    }
    return out.toFrame()
}

private fun kindLabel(layer: Layer) = when (layer.source) {
    is FramesSource -> "Drawing"
    is TextSource -> "Text"
    is GeneratorSource -> "Effect"
    is WidgetSource -> "Widget"
    else -> "Layer"
}

/** Every moment category once, in the order moments appear in the app. */
fun categoryOptions(): List<Pair<String, SceneCategory>> {
    val seen = LinkedHashMap<SceneCategory, String>()
    GlyphContext.entries.forEach { seen.putIfAbsent(it.category, it.title) }
    listOf(
        SceneCategory.SUCCESS to "Success", SceneCategory.FAILURE to "Failed", SceneCategory.CONNECTED to "Connected",
        SceneCategory.DISCONNECTED to "Disconnected", SceneCategory.ALERT to "Alert", SceneCategory.GENERAL to "Other",
    ).forEach { (c, t) -> seen.putIfAbsent(c, t) }
    return seen.map { (c, t) -> t to c }
}

/** A brand-new look: one empty drawing layer, two seconds long. */
fun newScene(category: SceneCategory) = Scene(
    id = "user." + java.util.UUID.randomUUID(),
    name = "Untitled",
    category = category,
    cycleMs = EditorState.DEFAULT_LENGTH,
    layers = listOf(Layer("layer.draw", "Drawing", FramesSource(listOf(FrameData(Frame.BLANK.toBase64(), 400))))),
)

/** An editable copy of a preset (or another look). */
fun copyOf(scene: Scene): Scene {
    if (scene.cycleMs != null) return scene.copy(id = "user." + java.util.UUID.randomUUID(), name = "${scene.name} copy")
    // Live looks had no timeline: give them one long enough for their drawings, and keep effects
    // running across it so nothing visibly restarts.
    val drawings = scene.layers.mapNotNull { (it.source as? FramesSource)?.frames?.sumOf { f -> f.durationMs.toLong() } }.maxOrNull()
    return scene.copy(
        id = "user." + java.util.UUID.randomUUID(),
        name = "${scene.name} copy",
        cycleMs = (drawings ?: 4_000L).coerceIn(500L, 10_000L),
        layers = scene.layers.map { if (it.source is FramesSource) it else it.copy(freeRun = true) },
    )
}
