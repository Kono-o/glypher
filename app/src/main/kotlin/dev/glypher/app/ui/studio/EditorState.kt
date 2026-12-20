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
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.model.Transition
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.FramesRenderer
import dev.glypher.core.render.LayerParts
import dev.glypher.core.render.Motion
import dev.glypher.core.render.RenderContext
import dev.glypher.core.render.Transitions
import java.util.UUID

enum class Tool(val label: String) { PEN("Pen"), ERASE("Erase"), LINE("Line"), RECT("Box"), ELLIPSE("Circle"), FILL("Fill") }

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
    private val undone = ArrayDeque<Scene>()
    /** Bumped on every change so buttons that depend on the history redraw. */
    private var revision by mutableIntStateOf(0)
    val canUndo: Boolean get() = revision >= 0 && history.isNotEmpty()
    val canRedo: Boolean get() = revision >= 0 && undone.isNotEmpty()
    /** Show only the selected layer while editing. Never saved. */
    var solo by mutableStateOf(false)
    /** Drawing tools change every frame of the layer, not just the current one. */
    var everyFrame by mutableStateOf(false)
    var copied by mutableStateOf<String?>(null)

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
        undone.clear()
        revision++
        scene = next
        dirty = true
    }

    fun undo() {
        val before = history.removeLastOrNull() ?: return
        undone.addLast(scene)
        restore(before)
    }

    fun redo() {
        val after = undone.removeLastOrNull() ?: return
        history.addLast(scene)
        restore(after)
    }

    private fun restore(to: Scene) {
        scene = to
        dirty = true
        revision++
        if (scene.layers.none { it.id == selectedLayerId }) selectedLayerId = scene.layers.lastOrNull()?.id
        frameIndex = frameIndex.coerceIn(0, (framesOf(selected)?.frames?.lastIndex ?: 0).coerceAtLeast(0))
        playhead = playhead.coerceAtMost(length - 1)
    }

    fun updateScene(f: (Scene) -> Scene) = commit(f(scene))

    fun updateLayer(id: String, f: (Layer) -> Layer) =
        commit(scene.copy(layers = scene.layers.map { if (it.id == id) f(it) else it }))

    fun updateSelected(f: (Layer) -> Layer) { selectedLayerId?.let { updateLayer(it, f) } }

    // ---- layers -------------------------------------------------------------------------------

    private fun freshId() = "layer." + UUID.randomUUID().toString().take(8)

    /** Puts copies of [layers] on top of the stack. */
    fun addLayers(layers: List<Layer>) {
        if (layers.isEmpty()) return
        val fresh = layers.map { it.copy(id = freshId()) }
        commit(scene.copy(layers = scene.layers + fresh))
        select(fresh.last().id)
    }

    fun select(id: String?) {
        selectedLayerId = id
        anchor = null
        frameIndex = 0
        syncFrameToPlayhead()
    }

    private fun replaceSelected(with: List<Layer>) {
        val layer = selected ?: return
        commit(scene.copy(layers = scene.layers.flatMap { if (it.id == layer.id) with.map { p -> p.copy(id = freshId()) } else listOf(it) }))
        select(scene.layers.firstOrNull { l -> with.any { it.name == l.name } }?.id ?: scene.layers.lastOrNull()?.id)
    }

    /** Takes the selected layer apart (a clock into hours, minutes and seconds…). */
    fun splitSelected() { selected?.let(LayerParts::split)?.let(::replaceSelected) }

    /** Turns the selected layer into a drawing, frame by frame. */
    fun drawSelected(compositor: Compositor, ctx: RenderContext) {
        val layer = selected ?: return
        replaceSelected(listOf(LayerParts.rasterize(layer, length, ctx, compositor)))
    }

    /** New length: either everything stretches with it, or only the end moves. */
    fun setLength(ms: Long, stretch: Boolean) {
        val to = ms.coerceIn(200, 30_000)
        commit(if (stretch) LayerParts.retime(scene, length, to) else scene.copy(cycleMs = to))
        playhead = playhead.coerceAtMost(to - 1)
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

    /** Whole-picture changes (move, flip, clear…): this frame, or all of them with [everyFrame] on. */
    fun reshape(f: (MutableFrame) -> Unit) {
        if (!everyFrame) return paintCurrent(f)
        editFrames { list -> list.indices.forEach { i -> list[i] = list[i].copy(pixels = Frame.fromBase64OrBlank(list[i].pixels).toMutable().also(f).toFrame().toBase64()) } }
    }

    /** Fills the jump to the next frame with [steps] blended ones, sharing the current frame's time. */
    fun blendToNext(steps: Int = 3) {
        val frames = framesOf(selected)?.frames ?: return
        if (frames.size < 2) return
        val from = frames[frameIndex]
        val to = Frame.fromBase64OrBlank(frames[(frameIndex + 1) % frames.size].pixels)
        val start = Frame.fromBase64OrBlank(from.pixels)
        val each = (from.durationMs / (steps + 1)).coerceAtLeast(30)
        editFrames { list ->
            list[frameIndex] = from.copy(durationMs = each)
            list.addAll(frameIndex + 1, (1..steps).map { FrameData(Transitions.mix(Transition.FADE, start, to, it / (steps + 1f)).toBase64(), each) })
        }
    }

    companion object {
        const val DEFAULT_LENGTH = 2_000L
    }
}
