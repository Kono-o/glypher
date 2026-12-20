package dev.glypher.app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.core.model.Scene
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.RenderContext
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.delay

/** One clock for every live thumbnail on screen, so they animate in step and cheaply (20 fps). */
@Composable
fun rememberPreviewTime(): Long {
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        while (true) {
            delay(50)
            t = System.currentTimeMillis() - start
        }
    }
    return t
}

/** Real context values where we have them, believable samples where we don't. */
@Composable
fun rememberPreviewContext(runtime: GlypherRuntime): RenderContext {
    val snapshot by runtime.hub.snapshot.collectAsStateWithLifecycle()
    val values = SAMPLE_VALUES + snapshot.values.filterValues { it.isNotBlank() }
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(dev.glypher.data.GlypherSettings())
    val phone24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val hour24 = when (settings.clockFormat) {
        dev.glypher.data.ClockFormat.H12 -> false
        dev.glypher.data.ClockFormat.H24 -> true
        dev.glypher.data.ClockFormat.SYSTEM -> phone24
    }
    return RenderContext(values = values, wallClockMs = System.currentTimeMillis(), hour24 = hour24)
}

private val SAMPLE_VALUES = mapOf(
    "battery.level" to "72",
    "progress.percent" to "42",
    "media.title" to "Song",
    "media.artist" to "Artist",
    "call.name" to "Sam",
)

val LocalCompositor = staticCompositionLocalOf { Compositor() }

/** Length of one play-through, for looping previews of one-shots. */
fun previewCycle(scene: Scene): Long? = scene.cycleMs ?: scene.layers.mapNotNull { layer ->
    (layer.source as? dev.glypher.core.model.FramesSource)?.takeIf { it.loop == dev.glypher.core.model.LoopMode.ONCE }
        ?.frames?.sumOf { it.durationMs.toLong() }
}.maxOrNull()

/** A scene playing live in a round thumbnail. One-shots replay with a short pause between plays. */
@Composable
fun ScenePreview(scene: Scene?, t: Long, ctx: RenderContext, size: Dp = 64.dp, modifier: Modifier = Modifier) {
    val compositor = LocalCompositor.current
    val frame = remember(scene, t, ctx.wallClockMs / 250) {
        if (scene == null) {
            dev.glypher.core.matrix.Frame.BLANK
        } else {
            val cycle = previewCycle(scene)
            val tt = if (cycle != null) t % (cycle + 700) else t
            compositor.render(scene, tt, ctx.copy(wallClockMs = System.currentTimeMillis()))
        }
    }
    MatrixView(frame, modifier.size(size), scene?.name ?: "Off")
}
