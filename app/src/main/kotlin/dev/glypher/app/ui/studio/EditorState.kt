package dev.glypher.app.ui.studio

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.FramesRenderer
import dev.glypher.core.render.Motion
import java.util.UUID

enum class Tool(val label: String) { PEN("Pen"), ERASE("Erase"), LINE("Line"), RECT("Box"), ELLIPSE("Circle"), FILL("Fill") }

/** Kinds of layer the "Add" menu offers. */
enum class NewLayer(val label: String) { DRAWING("Drawing"), TEXT("Text"), SPINNER("Spinner"), EFFECT("Effect"), CLOCK("Clock"), GAUGE("Gauge") }

/**
 * Everything the Studio editor is doing: the scene being built, the selected layer and frame,
 * the playhead, tools, and an undo history. All edits go through [commit] so they can be undone.
 */
class EditorState(initial: Scene) {
    var scene by mutableStateOf(initial)
        private set
    var selectedLayerId by mutableStateOf(initial.layers.lastOrNull()?.id)
    /** Playhead on the scene timeline, ms. */
    var playhead by mutableLongStateOf(0L)
    var playing by mutableStateOf(false)
    var frameIndex by mutableIntStateOf(0)
    var tool by mutableStateOf(Tool.PEN)
    var brush by mutableFloatStateOf(255f)
    var anchor by mutableStateOf<Pair<Int, Int>?>(null)
    var onion by mutableStateOf(true)
    var dirty by mutableStateOf(false)
        private set
    private val history = ArrayDeque<Scene>()
    val canUndo get() = history.isNotEmpty()

    val length: Long get() = scene.cycleMs ?: DEFAULT_LENGTH
    val selected: Layer? get() = scene.layers.firstOrNull { it.id == selectedLayerId }

    /** While a finger is down, a whole stroke or drag is a single undo step. */
    private var gesture = false
    private var gestureSaved = false

    fun beginGesture() { gesture = true; gestureSaved = false }
    fun endGesture() { gesture = false }

    fun commit(next: Scene) {
        if (next == scene) return
        if (!gesture || !gestureSaved) {
            history.addLast(scene)
            if (history.size > 60) history.removeFirst()
            gestureSaved = gesture
        }
        scene = next
        dirty = true
    }

    fun undo() {
        scene = history.removeLastOrNull() ?: return
        dirty = true
        if (scene.layers.none { it.id == selectedLayerId }) selectedLayerId = scene.layers.lastOrNull()?.id
    }

    fun updateScene(f: (Scene) -> Scene) = commit(f(scene))

    fun updateLayer(id: String, f: (Layer) -> Layer) =
        commit(scene.copy(layers = scene.layers.map { if (it.id == id) f(it) else it }))

    fun updateSelected(f: (Layer) -> Layer) { selectedLayerId?.let { updateLayer(it, f) } }

    // ---- layers -------------------------------------------------------------------------------

    fun addLayer(kind: NewLayer) {
        val id = "layer." + UUID.randomUUID().toString().take(8)
        val count = scene.layers.size + 1
        val layer = when (kind) {
            NewLayer.DRAWING -> Layer(id, "Drawing $count", FramesSource(listOf(FrameData(Frame.BLANK.toBase64(), 400))))
            NewLayer.TEXT -> Layer(id, "Text $count", TextSource("HELLO", mode = TextMode.MARQUEE, speed = 10f))
            NewLayer.SPINNER -> Layer(id, "Spinner $count", GeneratorSource(GeneratorKind.SPIN, params = mapOf("periodMs" to 1000.0, "inner" to 4.6, "trail" to 2.4)))
            NewLayer.EFFECT -> Layer(id, "Effect $count", GeneratorSource(GeneratorKind.RIPPLE, params = mapOf("periodMs" to 1400.0)))
            NewLayer.CLOCK -> Layer(id, "Clock $count", WidgetSource(WidgetKind.CLOCK_STACKED, mapOf("seconds" to "blink")))
            NewLayer.GAUGE -> Layer(id, "Gauge $count", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to "{battery.level}", "sweep" to "true")))
        }
        // Effects, text and gauges keep running across the loop point unless the user says otherwise.
        val placed = if (kind == NewLayer.DRAWING) layer else layer.copy(freeRun = true)
        commit(scene.copy(layers = scene.layers + placed))
        selectedLayerId = id
        frameIndex = 0
    }

    fun deleteSelected() {
        val id = selectedLayerId ?: return
        val idx = scene.layers.indexOfFirst { it.id == id }
        commit(scene.copy(layers = scene.layers.filterNot { it.id == id }))
        selectedLayerId = scene.layers.getOrNull((idx - 1).coerceAtLeast(0))?.id
    }

    fun duplicateSelected() {
        val layer = selected ?: return
        val copy = layer.copy(id = "layer." + UUID.randomUUID().toString().take(8), name = layer.name + " copy")
        val idx = scene.layers.indexOf(layer)
        commit(scene.copy(layers = scene.layers.toMutableList().apply { add(idx + 1, copy) }))
        selectedLayerId = copy.id
    }

    /** Moves the selected layer towards the top (+1) or bottom (-1) of the stack. */
    fun moveSelected(delta: Int) {
        val layer = selected ?: return
        val idx = scene.layers.indexOf(layer)
        val to = idx + delta
        if (to !in scene.layers.indices) return
        commit(scene.copy(layers = scene.layers.toMutableList().apply { add(to, removeAt(idx)) }))
    }

    // ---- position / opacity, keyframe-aware ---------------------------------------------------

    /** Time on the selected layer's own clock that corresponds to the playhead. */
    fun relTime(layer: Layer) = (playhead - layer.startMs).coerceAtLeast(0)

    fun poseOf(layer: Layer): Motion.Pose = Motion.pose(layer, relTime(layer))

    /**
     * Moves/fades a layer. Without keyframes this edits the layer itself; with keyframes it edits
     * (or creates) the keyframe under the playhead, like auto-key in an animation tool.
     */
    fun setPose(layer: Layer, dx: Int = 0, dy: Int = 0, opacity: Float? = null) {
        if (layer.keyframes.isEmpty()) {
            updateLayer(layer.id) {
                it.copy(
                    transform = it.transform.copy(offsetX = it.transform.offsetX + dx, offsetY = it.transform.offsetY + dy),
                    opacity = opacity ?: it.opacity,
                )
            }
            return
        }
        val rel = relTime(layer)
        val pose = poseOf(layer)
        val existing = layer.keyframes.firstOrNull { kotlin.math.abs(it.atMs - rel) <= 15 }
        val key = (existing ?: Keyframe(rel, pose.x, pose.y, pose.opacity)).let {
            it.copy(x = it.x + dx, y = it.y + dy, opacity = opacity ?: it.opacity)
        }
        updateLayer(layer.id) { l -> l.copy(keyframes = (l.keyframes - setOfNotNull(existing) + key).sortedBy { it.atMs }) }
    }

    fun addKeyframeHere(layer: Layer) {
        val rel = relTime(layer)
        if (layer.keyframes.any { kotlin.math.abs(it.atMs - rel) <= 15 }) return
        val pose = poseOf(layer)
        updateLayer(layer.id) { l -> l.copy(keyframes = (l.keyframes + Keyframe(rel, pose.x, pose.y, pose.opacity)).sortedBy { it.atMs }) }
    }

    // ---- frames -------------------------------------------------------------------------------

    fun framesOf(layer: Layer?): FramesSource? = layer?.source as? FramesSource

    /** Selects the frame showing at the playhead on the selected drawing layer. */
    fun syncFrameToPlayhead() {
        val layer = selected ?: return
        val frames = framesOf(layer) ?: return
        val (index, _) = FramesRenderer().position(frames, relTime(layer))
        if (index >= 0) frameIndex = index
    }

    /** Moves the playhead to the start of frame [index] of the selected drawing layer. */
    fun selectFrame(index: Int) {
        val layer = selected ?: return
        val frames = framesOf(layer) ?: return
        frameIndex = index.coerceIn(0, frames.frames.lastIndex)
        val start = frames.frames.take(frameIndex).sumOf { it.durationMs.toLong() }
        playhead = (layer.startMs + start).coerceIn(0, length - 1)
    }

    fun currentFrame(): Frame? {
        val frames = framesOf(selected) ?: return null
        return frames.frames.getOrNull(frameIndex)?.let { Frame.fromBase64OrBlank(it.pixels) }
    }

    fun editFrames(f: (MutableList<FrameData>) -> Unit) {
        val layer = selected ?: return
        val frames = framesOf(layer) ?: return
        val list = frames.frames.toMutableList()
        f(list)
        if (list.isEmpty()) list += FrameData(Frame.BLANK.toBase64(), 400)
        frameIndex = frameIndex.coerceIn(0, list.lastIndex)
        updateLayer(layer.id) { it.copy(source = frames.copy(frames = list)) }
    }

    fun paintCurrent(f: (MutableFrame) -> Unit) {
        val frame = currentFrame() ?: return
        val m = frame.toMutable()
        f(m)
        editFrames { list -> list[frameIndex] = list[frameIndex].copy(pixels = m.toFrame().toBase64()) }
    }

    companion object {
        const val DEFAULT_LENGTH = 2_000L
    }
}
