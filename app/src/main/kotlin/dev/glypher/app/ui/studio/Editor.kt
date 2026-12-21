package dev.glypher.app.ui.studio

import androidx.compose.runtime.CompositionLocalProvider
import dev.glypher.app.ui.LocalPillFill
import dev.glypher.app.ui.Tiles
import dev.glypher.app.ui.Deed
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
import androidx.compose.material3.AlertDialog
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
import dev.glypher.app.ui.ArrowIcon
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.EyeIcon
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.UndoIcon
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.LocalAppValues
import dev.glypher.core.model.AppIds
import dev.glypher.app.ui.LocalCompositor
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.Effects
import dev.glypher.core.render.LayerParts
import dev.glypher.core.render.Transitions
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.MatrixChannel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The layer editor: a live matrix you can draw on or drag layers around, transport controls,
 * a timeline of every layer, the selected layer's settings, and the glyph's own settings.
 */
@Composable
fun Editor(runtime: GlypherRuntime, initial: Scene, isNew: Boolean, remix: String? = null, onSaved: suspend (Scene) -> Unit = {}, onClose: () -> Unit) {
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
    val frame = remember(state.scene, state.playhead, state.playing, state.frameIndex, state.onion, state.solo, state.selectedLayerId, ctx.wallClockMs / 500, clock) {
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
        val saved = s.copy(name = s.name.ifBlank { "Untitled" }, description = s.description.ifBlank { "Made in Studio" })
        runtime.library.saveScene(saved)
        onSaved(saved)
        onClose()
    }

    // Drag-to-move for non-drawing layers: remember the last cell under the finger.
    var lastCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var inGesture by remember { mutableStateOf(false) }

    var panel by remember { mutableStateOf(if (isNew && initial.layers.size > 1) 0 else 1) }
    var adding by remember { mutableStateOf(false) }
    var stretch by remember { mutableStateOf(true) }
    if (adding) AddLayerDialog(ctx, { adding = false }) { layers -> state.addLayers(layers); adding = false; panel = 1 }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Save changes?") },
            text = { Text("Discarding removes your changes to this glyph.") },
            confirmButton = { Pill("Save", primary = true) { save() } },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Cancel") { confirmDiscard = false }
                    Pill("Discard") { onClose() }
                }
            },
        )
    }
    Page(
        title = if (remix != null) "Remix" else if (isNew) "New glyph" else "Edit glyph",
        onBack = { close() },
        actions = {
            Pill("Mirror", selected = mirror) { mirror = !mirror }
            Spacer(Modifier.width(8.dp))
            Pill("Save", primary = true) { save() }
        },
        pinned = {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MatrixView(
                    frame,
                    Modifier.size(224.dp),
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

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pill(if (state.playing) "Pause" else "Play", primary = true) { state.playing = !state.playing }
                Spacer(Modifier.width(8.dp))
                Pill("↺") { state.playing = false; state.playhead = 0; state.syncFrameToPlayhead() }
                Spacer(Modifier.width(12.dp))
                Text(
                    "%.1f/%.1fs".format(state.playhead / 1000f, state.length / 1000f),
                    style = DotStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize), color = GlypherColors.White, maxLines = 1, softWrap = false,
                    modifier = Modifier.weight(1f),
                )
                Pill("Solo", selected = state.solo) { state.solo = !state.solo }
                Spacer(Modifier.width(4.dp))
                IconTap("Undo", { state.undo() }) { UndoIcon(state.canUndo, back = true) }
                IconTap("Redo", { state.redo() }) { UndoIcon(state.canRedo, back = false) }
            }
            Choices(listOf("Layers", if (selected?.source is FramesSource) "Draw" else "Settings", "Effects", "Motion", "Glyph"), panel) { panel = it }
        },
        section = panel,
    ) {
        if (panel != 4) item(key = "timeline") { Timeline(state) }

        // ---- layers ------------------------------------------------------------------------
        if (panel == 0 || selected == null && panel != 4) item(key = "layers") {
            val t = rememberPreviewTime()
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp)) {
                Row(Modifier.padding(start = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (remix != null) "“$remix” is made of these. Change any of them." else "Top layers are drawn over lower ones.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                    Pill("+ Add layer", primary = true) { adding = true }
                }
                state.scene.layers.asReversed().forEach { layer ->
                    val sel = layer.id == state.selectedLayerId
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(20.dp))
                            .background(if (sel) GlypherColors.CardPressed else GlypherColors.Card),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable { if (sel) panel = 1 else state.select(layer.id) }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ScenePreview(remember(layer) { soloScene(layer) }, t, ctx, 52.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(layer.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (layer.visible) GlypherColors.White else GlypherColors.Faint)
                                Text(
                                    listOfNotNull(
                                        kindLabel(layer),
                                        layer.effects.takeIf { it.isNotEmpty() }?.joinToString(" + ") { Effects.label(it.kind) },
                                        layer.enter?.let { "in: ${Transitions.label(it.kind)}" }, layer.exit?.let { "out: ${Transitions.label(it.kind)}" },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconTap(if (layer.visible) "Hide ${layer.name}" else "Show ${layer.name}", { state.updateLayer(layer.id) { it.copy(visible = !it.visible) } }) { EyeIcon(layer.visible) }
                        }
                        if (sel) CompositionLocalProvider(LocalPillFill provides GlypherColors.Raised) {
                            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Pill("Edit", Modifier.weight(1f), primary = true) { panel = 1 }
                                    IconTap("Move up", { state.moveSelected(1) }) { ArrowIcon(up = true, enabled = layer != state.scene.layers.last()) }
                                    IconTap("Move down", { state.moveSelected(-1) }) { ArrowIcon(up = false, enabled = layer != state.scene.layers.first()) }
                                }
                                val deeds = listOfNotNull(
                                    Deed("Split into parts") { state.splitSelected() }.takeIf { remember(layer) { LayerParts.split(layer) != null } },
                                    Deed("Turn into drawing") { state.drawSelected(compositor, ctx) }
                                        .takeIf { layer.source !is FramesSource || layer.effects.isNotEmpty() || layer.keyframes.isNotEmpty() },
                                    Deed("Duplicate") { state.duplicateSelected() },
                                    Deed("Delete") { state.deleteSelected() },
                                )
                                Tiles(deeds, if (deeds.size == 3) 3 else 2)
                            }
                        }
                    }
                }
            }
        }

        // ---- selected layer ----------------------------------------------------------------
        if (selected != null && panel in 1..3) item(key = "inspector-$panel-${selected.id}") {
            when (panel) {
                1 -> LayerInspector(state, selected)
                2 -> EffectsInspector(state, selected, ctx)
                else -> MotionInspector(state, selected)
            }
        }

        // ---- glyph ----------------------------------------------------------------------------
        if (panel == 4) item(key = "glyph") {
            val scene = state.scene
            InspectorSection("Length") {
                CommitSlider("One round", state.length.toFloat(), 300f..15_000f, { "%.1fs".format(it / 1000f) }) { v -> state.setLength(((v / 100f).roundToInt() * 100).toLong(), stretch) }
                Tiles(
                    listOf(Deed("Half") { state.setLength(state.length / 2, stretch) }, Deed("Double") { state.setLength(state.length * 2, stretch) }), 2,
                )
                ToggleLine("Stretch everything", if (stretch) "Every layer speeds up or slows down to fit" else "Layers keep their timing; only the end moves", stretch) { stretch = it }
                Text("For one-time events (like Paired) the glyph plays once for this long. Otherwise it repeats.", style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted)
            }
            TryValues(runtime, scene)
            InspectorSection("Glyph") {
                Field("Name", scene.name) { v -> state.updateScene { it.copy(name = v) } }
                Field("Description", scene.description) { v -> state.updateScene { it.copy(description = v) } }
                Text("Use for", style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White, modifier = Modifier.padding(top = 10.dp))
                PillRow(categoryOptions(), scene.category) { c -> state.updateScene { it.copy(category = c) } }
                Text(
                    "Your glyphs can be picked for any event; this just files it under one.",
                    style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted,
                )
            }
            if (!isNew && !AppIds.isReadOnly(scene.id)) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!confirmDelete) Pill("Delete glyph") { confirmDelete = true }
                    else {
                        Pill("Really delete", primary = true) { scope.launch { runtime.library.deleteScene(scene.id); onClose() } }
                        Pill("Cancel") { confirmDelete = false }
                    }
                }
            }
        }
    }
}

/** Sliders for the app values this glyph uses, to see it at 3, 12 and 100 without the app. */
@Composable
private fun TryValues(runtime: GlypherRuntime, scene: Scene) {
    val used = LocalAppValues.current.filter { v ->
        scene.layers.any { l -> when (val s = l.source) { is TextSource -> v.name in s.template; is WidgetSource -> s.params.values.any { v.name in it }; else -> false } }
    }
    if (used.isEmpty()) return
    InspectorSection("Try values") {
        used.forEach { v -> dev.glypher.app.ui.connect.TryValue(runtime, v.owner, v.value) }
    }
}

/**
 * What the editor canvas shows. Playing: the whole glyph. Paused on a drawing: the frame being
 * edited (with the previous frame faintly behind it) composited with everything else.
 */
private fun renderCanvas(state: EditorState, compositor: dev.glypher.core.render.Compositor, ctx: dev.glypher.core.render.RenderContext, t: Long): Frame {
    val scene = state.scene
    val layer = state.selected
    val frames = state.framesOf(layer)
    if (state.solo && layer != null && (state.playing || frames == null)) return compositor.render(scene.copy(layers = listOf(layer.copy(visible = true, blend = BlendMode.MAX))), t, ctx)
    if (state.playing || layer == null || frames == null) return compositor.render(scene, t, ctx)

    val current = frames.frames.getOrNull(state.frameIndex) ?: return compositor.render(scene, t, ctx)
    // Show the edited frame even if the playhead is outside the layer's window.
    val still = layer.copy(enter = null, exit = null, source = FramesSource(listOf(current.copy(durationMs = 1000)), LoopMode.LOOP), startMs = 0, endMs = null, visible = true)
    val others = if (state.solo) listOf(still.copy(blend = BlendMode.MAX)) else scene.layers.map { if (it.id == layer.id) still else it }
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

/** Every event category once, in the order events appear in the app. */
fun categoryOptions(): List<Pair<String, SceneCategory>> {
    val seen = LinkedHashMap<SceneCategory, String>()
    GlyphContext.entries.forEach { seen.putIfAbsent(it.category, it.title) }
    listOf(
        SceneCategory.SUCCESS to "Success", SceneCategory.FAILURE to "Failed", SceneCategory.CONNECTED to "Connected",
        SceneCategory.DISCONNECTED to "Disconnected", SceneCategory.ALERT to "Alert", SceneCategory.PORTRAIT to "People & apps", SceneCategory.AMBIENT to "Fun", SceneCategory.GENERAL to "Other",
    ).forEach { (c, t) -> seen.putIfAbsent(c, t) }
    return seen.map { (c, t) -> t to c }
}

/** A brand-new glyph: one empty drawing layer, two seconds long. */
fun newScene(category: SceneCategory) = Scene(
    id = "user." + java.util.UUID.randomUUID(),
    name = "Untitled",
    category = category,
    cycleMs = EditorState.DEFAULT_LENGTH,
    layers = listOf(Layer("layer.draw", "Drawing", FramesSource(listOf(FrameData(Frame.BLANK.toBase64(), 400))))),
)

/** An editable copy of a preset (or another glyph). */
fun copyOf(scene: Scene): Scene {
    if (scene.cycleMs != null) return scene.copy(id = "user." + java.util.UUID.randomUUID(), name = "${scene.name} remix")
    // Live glyphs had no timeline: give them one long enough for their drawings, and keep effects
    // running across it so nothing visibly restarts.
    val drawings = scene.layers.mapNotNull { (it.source as? FramesSource)?.frames?.sumOf { f -> f.durationMs.toLong() } }.maxOrNull()
    return scene.copy(
        id = "user." + java.util.UUID.randomUUID(),
        name = "${scene.name} remix",
        cycleMs = (drawings ?: 4_000L).coerceIn(500L, 10_000L),
        layers = scene.layers.map { if (it.source is FramesSource) it else it.copy(freeRun = true) },
    )
}
