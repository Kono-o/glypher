package dev.glypher.app.ui.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.net.Uri
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.context.FullDialog
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.render.ImageRaster
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A still (one frame) or a GIF, kept small enough to re-read on every change of the crop. */
private class Picture(val frames: List<Pair<Bitmap, Int>>)

/**
 * A photo or GIF on its way to becoming a glyph: see it on the matrix, choose how light is read, pinch
 * and drag to crop, then carry on in the Studio.
 */
@Composable
internal fun PictureImportDialog(runtime: GlypherRuntime, uri: Uri, onClose: () -> Unit, onMade: (Scene) -> Unit) = FullDialog(onClose) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val picture by produceState<Picture?>(null, uri) {
        value = withContext(Dispatchers.IO) { runCatching { read(context, uri) }.getOrNull() }
        failed = value == null
    }
    var style by remember { mutableIntStateOf(0) }
    var invert by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    // Where the middle of the crop sits, as a share of the picture's width and height.
    var cx by remember { mutableFloatStateOf(0.5f) }
    var cy by remember { mutableFloatStateOf(0.5f) }
    val frames by produceState(emptyList<Pair<Frame, Int>>(), picture, style, invert, zoom, cx, cy) {
        value = withContext(Dispatchers.Default) {
            picture?.frames.orEmpty().map { (bitmap, ms) -> ImageRaster.frame(crop(bitmap, zoom, cx, cy), ImageRaster.Style.entries[style], invert) to ms }
        }
    }
    var at by remember { mutableIntStateOf(0) }
    LaunchedEffect(frames.size) {
        at = 0
        while (frames.size > 1) {
            delay(frames.getOrNull(at)?.second?.toLong() ?: 100L)
            if (frames.isNotEmpty()) at = (at + 1) % frames.size
        }
    }

    Page("From a picture", onClose, actions = {
        if (frames.any { !it.first.isBlank }) Pill("Open in Studio", primary = true) {
            if (saving) return@Pill
            saving = true
            val scene = sceneOf(frames)
            scope.launch { runtime.library.saveScene(scene); onMade(scene) }
        }
    }) {
        item("preview") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.padding(vertical = 8.dp).pointerInput(picture) {
                        detectTransformGestures { _, pan, pinch, _ ->
                            zoom = (zoom * pinch).coerceIn(1f, 6f)
                            val first = picture?.frames?.firstOrNull()?.first ?: return@detectTransformGestures
                            val side = minOf(first.width, first.height) / zoom
                            // The middle stops where the square meets an edge, so dragging back answers at once.
                            val halfX = side / 2 / first.width
                            val halfY = side / 2 / first.height
                            cx = (cx - pan.x / size.width * side / first.width).coerceIn(halfX, 1f - halfX)
                            cy = (cy - pan.y / size.height * side / first.height).coerceIn(halfY, 1f - halfY)
                        }
                    },
                ) { MatrixView(frames.getOrNull(at)?.first ?: Frame.BLANK, Modifier.size(300.dp), "The picture as a glyph") }
                Text(
                    when {
                        failed -> "That file couldn't be read as a picture."
                        picture == null -> "Reading the picture…"
                        else -> "Drag to move, pinch to zoom." + if (frames.size > 1) " ${frames.size} frames." else ""
                    },
                    Modifier.padding(horizontal = 24.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, textAlign = TextAlign.Center,
                )
            }
        }
        item("style") { Choices(ImageRaster.Style.entries.map { it.label }, style) { style = it } }
        item("options") {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Group(listOf({ shape -> ToggleRow(shape, "Invert", "Light what is dark", invert) { invert = it } }))
            }
        }
    }
}

private fun sceneOf(frames: List<Pair<Frame, Int>>): Scene {
    // Frames that look the same on the matrix become one longer frame.
    val merged = ArrayList<Pair<Frame, Int>>()
    frames.forEach { (frame, ms) ->
        val last = merged.lastOrNull()
        if (last != null && last.first == frame) merged[merged.lastIndex] = frame to last.second + ms else merged += frame to ms
    }
    val data = merged.map { (frame, ms) -> FrameData(frame.toBase64(), if (merged.size == 1) 1_000 else ms) }
    return Scene(
        "user." + java.util.UUID.randomUUID(), "Picture", listOf(Layer("picture", "Picture", FramesSource(data))),
        cycleMs = data.sumOf { it.durationMs.toLong() },
    )
}

private const val SIDE = 416
private const val MAX_GIF_BYTES = 12 * 1024 * 1024
private const val MAX_FRAMES = 60

@Suppress("DEPRECATION") // Movie is still the one way to step through a GIF's frames.
private fun read(context: Context, uri: Uri): Picture {
    if (context.contentResolver.getType(uri) == "image/gif") {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readNBytes(MAX_GIF_BYTES + 1) }
        val movie = if (bytes.size > MAX_GIF_BYTES) null else Movie.decodeByteArray(bytes, 0, bytes.size)
        if (movie != null && movie.duration() > 0 && movie.width() > 0) {
            val step = maxOf(80, (movie.duration() + MAX_FRAMES - 1) / MAX_FRAMES)
            val k = minOf(1f, SIDE.toFloat() / maxOf(movie.width(), movie.height()))
            return Picture(
                (0 until movie.duration() step step).map { time ->
                    val bitmap = createBitmap((movie.width() * k).toInt().coerceAtLeast(1), (movie.height() * k).toInt().coerceAtLeast(1))
                    val canvas = Canvas(bitmap)
                    canvas.scale(k, k)
                    movie.setTime(time)
                    movie.draw(canvas, 0f, 0f)
                    bitmap to minOf(step, movie.duration() - time).coerceAtLeast(40)
                },
            )
        }
    }
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val long = maxOf(info.size.width, info.size.height)
        if (long > SIDE * 3) decoder.setTargetSampleSize(long / (SIDE * 3) + 1)
    }
    return Picture(listOf(bitmap to 1_000))
}

/** The square cut out of [source] as SIDE x SIDE pixels: zoom 1 is the largest square that fits. */
private fun crop(source: Bitmap, zoom: Float, cx: Float, cy: Float): IntArray {
    val side = (minOf(source.width, source.height) / zoom).toInt().coerceAtLeast(1)
    val left = (cx * source.width - side / 2f).toInt().coerceIn(0, source.width - side)
    val top = (cy * source.height - side / 2f).toInt().coerceIn(0, source.height - side)
    val out = createBitmap(130, 130)
    Canvas(out).drawBitmap(
        source, android.graphics.Rect(left, top, left + side, top + side), android.graphics.Rect(0, 0, 130, 130),
        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
    )
    return IntArray(130 * 130).also { out.getPixels(it, 0, 130, 0, 0, 130, 130); out.recycle() }
}
