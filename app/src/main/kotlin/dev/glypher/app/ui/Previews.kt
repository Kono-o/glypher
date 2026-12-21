package dev.glypher.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
    val apps by runtime.packs.apps.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val samples = apps.values.flatMap { a -> a.pack.values.map { dev.glypher.core.model.AppIds.value(a.owner, it) to it.sampleAt(now) } }
    val values = SAMPLE_VALUES + samples + snapshot.values.filterValues { it.isNotBlank() }
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(dev.glypher.data.GlypherSettings())
    val phone24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
    val hour24 = when (settings.clockFormat) {
        dev.glypher.data.ClockFormat.H12 -> false
        dev.glypher.data.ClockFormat.H24 -> true
        dev.glypher.data.ClockFormat.SYSTEM -> phone24
    }
    return RenderContext(values = values, wallClockMs = System.currentTimeMillis(), hour24 = hour24, lookup = runtime.liveValues)
}

private val SAMPLE_VALUES = mapOf(
    "battery.level" to "72",
    "progress.percent" to "42",
    "progress.minutes" to "12",
    "media.title" to "Song",
    "media.artist" to "Artist",
    "call.name" to "Sam",
    "notif.person" to "Sam",
    "notif.app" to "Messages",
    "notif.count" to "3",
    "bluetooth.name" to "Ear",
)

val LocalCompositor = staticCompositionLocalOf { Compositor() }

/** Length of one play-through, for looping previews of one-shots. */
fun previewCycle(scene: Scene): Long? = scene.cycleMs ?: scene.layers.mapNotNull { layer ->
    (layer.source as? dev.glypher.core.model.FramesSource)?.takeIf { it.loop == dev.glypher.core.model.LoopMode.ONCE }
        ?.frames?.sumOf { it.durationMs.toLong() }
}.maxOrNull()

/** A scene playing live in a round thumbnail. One-shots replay with a short pause between plays. */
@Composable
fun ScenePreview(scene: Scene?, t: Long, ctx: RenderContext, size: Dp = 64.dp, modifier: Modifier = Modifier, glow: () -> Float = { 1f }) {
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
    MatrixView(frame, modifier.size(size), scene?.name ?: "Off", glow = glow)
}

/**
 * The glyph of an event. Switched off, it dims to a still picture; switched on, it lights up and
 * starts moving again. Still ones cost nothing while a long list is on screen.
 */
@Composable
fun EventPreview(scene: Scene?, on: Boolean, ctx: RenderContext, size: Dp) {
    val glow by animateFloatAsState(if (on) 1f else 0.3f, tween(if (on) 240 else 180, easing = FastOutSlowInEasing), label = "glow")
    // A one-shot is blank at both ends, so its still picture is taken partway through.
    var still by remember(scene?.id) { mutableLongStateOf(scene?.let(::previewCycle)?.let { it * 2 / 5 } ?: 1_300L) }
    if (on) {
        val start = remember(scene?.id) { still }
        val t = start + rememberPreviewTime()
        SideEffect { still = t }
        ScenePreview(scene, t, ctx, size) { glow }
    } else ScenePreview(scene, still, ctx, size) { glow }
}
