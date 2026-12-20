package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.Ease
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Keyframe
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LoopMode
import dev.glypher.core.model.Scene
import dev.glypher.core.model.TextAlign
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.Transform
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Looks come from users, imports and older versions, so the renderer must survive anything:
 * hostile parameters, empty data, zero lengths. Thousands of random scenes, none may throw, and
 * every wake-up must be in the future.
 */
class RobustnessTest {
    private val compositor = Compositor()
    private val nasty = listOf(0.0, -1.0, -1e9, 1e12, Double.NaN, Double.POSITIVE_INFINITY, 0.5, 3.0, 1e-9)
    private val nastyStr = listOf("", "abc", "-5", "NaN", "1e99", "{battery.level}", "{nope}", "{", "}", "{time:QQQQ}", "{time:}", "100", "7")
    private val nastyLong = listOf(0L, -1L, 1L, 33L, Long.MAX_VALUE / 4, -100_000L)

    private fun Random.pick(list: List<Double>) = list[nextInt(list.size)]

    private fun layer(r: Random, i: Int): Layer {
        val source = when (r.nextInt(4)) {
            0 -> FramesSource(
                List(r.nextInt(0, 4)) {
                    FrameData(if (r.nextInt(5) == 0) "!!not-base64" else Frame.BLANK.toBase64(), listOf(0, -5, 1, 100, Int.MAX_VALUE)[r.nextInt(5)])
                },
                LoopMode.entries.random(r),
            )
            1 -> TextSource(
                nastyStr.random(r) + nastyStr.random(r), font = listOf("3x5", "5x7", "4x5", "zzz", "").random(r),
                mode = TextMode.entries.random(r), speed = listOf(0f, -10f, Float.NaN, 1e9f, 12f).random(r),
                y = r.nextInt(-20, 30), align = TextAlign.entries.random(r), gap = r.nextInt(-5, 30), brightness = r.nextInt(-100, 600),
            )
            2 -> GeneratorSource(
                GeneratorKind.entries.random(r), r.nextLong(),
                listOf("periodMs", "arms", "inner", "radius", "trail", "tail", "segments", "duty", "dim", "width", "rings", "min", "max", "ring", "density", "fadeMs", "bars", "gap", "speed", "amp", "count", "spokes")
                    .filter { r.nextBoolean() }.associateWith { r.pick(nasty) },
            )
            else -> WidgetSource(
                WidgetKind.entries.random(r),
                listOf("value", "font", "seconds", "transition", "format24", "dim", "sweep", "pulse", "wave", "max", "min", "part", "spin", "x", "y", "style", "hands", "ticks", "brightness")
                    .filter { r.nextBoolean() }.associateWith { nastyStr.random(r) },
            )
        }
        return Layer(
            "l$i", "l$i", source,
            opacity = listOf(0f, 1f, -1f, 5f, Float.NaN, 0.5f).random(r),
            blend = BlendMode.entries.random(r),
            transform = Transform(offsetX = r.nextInt(-40, 40), offsetY = r.nextInt(-40, 40)),
            startMs = nastyLong.random(r).coerceAtLeast(-1000),
            endMs = if (r.nextBoolean()) null else nastyLong.random(r),
            loop = r.nextBoolean(), freeRun = r.nextBoolean(),
            effects = List(r.nextInt(0, 3)) { dev.glypher.core.model.LayerEffect(dev.glypher.core.model.EffectKind.entries.random(r), listOf(0f, 1f, -3f, Float.NaN, 7f).random(r), listOf(0, -9, 1, 900, Int.MAX_VALUE).random(r)) },
            enter = if (r.nextBoolean()) null else dev.glypher.core.model.LayerTransition(dev.glypher.core.model.Transition.entries.random(r), listOf(0, -5, 300, Int.MAX_VALUE).random(r)),
            exit = if (r.nextBoolean()) null else dev.glypher.core.model.LayerTransition(dev.glypher.core.model.Transition.entries.random(r), listOf(0, -5, 300, Int.MAX_VALUE).random(r)),
            speed = listOf(1f, 0f, -2f, Float.NaN, 1e9f, 2.5f).random(r),
            keyframes = List(r.nextInt(0, 4)) {
                Keyframe(nastyLong.random(r), r.nextInt(-50, 50), r.nextInt(-50, 50), listOf(0f, 1f, -2f, Float.NaN, 9f).random(r), Ease.entries.random(r))
            },
        )
    }

    @Test(timeout = 120_000)
    fun `random hostile scenes never throw`() {
        val r = Random(42)
        val ctx = RenderContext(values = mapOf("battery.level" to "abc", "progress.percent" to "-30"), wallClockMs = 1_700_000_000_000)
        repeat(3_000) { n ->
            val scene = Scene("s$n", "s", List(r.nextInt(0, 4)) { layer(r, it) }, cycleMs = listOf(null, 0L, -5L, 1L, 2000L).random(r))
            for (t in listOf(0L, 1L, 999L, 123_456L, 86_400_000L)) {
                try {
                    compositor.render(scene, t, ctx)
                    val next = compositor.nextChangeAt(scene, t, ctx)
                    assertTrue("wake-up $next not after $t for $scene", next == null || next > t)
                } catch (e: Throwable) {
                    throw AssertionError("Scene #$n at t=$t threw: $scene", e)
                }
            }
        }
    }
}
