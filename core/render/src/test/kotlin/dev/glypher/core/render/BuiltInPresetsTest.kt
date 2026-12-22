package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.WhileContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInPresetsTest {
    private val callFrames = (BuiltInPresets.callActive.layers.single().source as FramesSource).frames
        .map { Frame.fromBase64(it.pixels) }

    @Test
    fun `on-a-call animation stays on the physical LEDs`() {
        callFrames.forEach { frame ->
            for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
                if (frame[x, y] > 0) assertTrue("($x,$y) is off the matrix", MatrixSpec.isLit(x, y))
            }
        }
    }

    @Test
    fun `on-a-call animation keeps the handset and moves the wave front`() {
        assertEquals(4, callFrames.size)
        assertTrue(callFrames.all { it[1, 6] == 255 }) // handset spine in every frame
        assertEquals(0, callFrames[0][7, 6])
        assertEquals(255, callFrames[1][7, 6])
        assertEquals(255, callFrames[3][11, 6])
        assertTrue(callFrames[3][7, 6] in 1..254) // passed arcs fade
    }

    @Test
    fun `call rules ring first then stay while connected`() {
        val rules = BuiltInPresets.defaultProfile.rules
        val ringing = rules.indexOfFirst { (it.trigger as? WhileContext)?.context == ContextKey.CALL_RINGING }
        val active = rules.indexOfFirst { (it.trigger as? WhileContext)?.context == ContextKey.CALL_ACTIVE }
        assertTrue(ringing >= 0 && active == ringing + 1)
        assertEquals(BuiltInPresets.callActive.id, rules[active].action.sceneId)
    }

    @Test
    fun `music and progress outrank charging`() {
        val ids = BuiltInPresets.defaultProfile.rules.map { it.id }
        assertTrue(ids.indexOf("builtin.rule.music") < ids.indexOf("builtin.rule.charging"))
        assertTrue(ids.indexOf("builtin.rule.progress") < ids.indexOf("builtin.rule.charging"))
    }

    @Test
    fun `every rule points at a shipped scene`() {
        val sceneIds = BuiltInPresets.scenes.map { it.id }.toSet()
        BuiltInPresets.defaultProfile.rules.forEach { assertTrue(it.action.sceneId, it.action.sceneId in sceneIds) }
    }

    @Test
    fun `progress scene renders the percent`() {
        val ctx = RenderContext(values = mapOf("progress.percent" to "60"))
        val frame = Compositor().renderStack(listOf(BuiltInPresets.progress to 0L), ctx)
        assertTrue(frame.litCount > 0)
        assertEquals(255, (0 until MatrixSpec.CELLS).maxOf { frame[it] })
    }

    private val ctx = RenderContext(
        values = mapOf(
            "battery.level" to "64", "progress.percent" to "42", "media.title" to "Song", "media.artist" to "Band", "call.name" to "Sam", "volume.percent" to "55",
        ),
        wallClockMs = 1_797_291_223_957L,
        zone = java.time.ZoneOffset.UTC,
    )

    @Test
    fun `every context has at least three looks`() {
        val byCategory = BuiltInPresets.scenes.groupBy { it.category }
        listOf(
            SceneCategory.CLOCK, SceneCategory.CHARGING, SceneCategory.CALL, SceneCategory.IN_CALL,
            SceneCategory.CAMERA, SceneCategory.MUSIC, SceneCategory.PROGRESS, SceneCategory.NOTIFICATION,
            SceneCategory.SEARCHING, SceneCategory.ALARM, SceneCategory.TIMER, SceneCategory.NAVIGATION, SceneCategory.RECORDING,
            SceneCategory.SUCCESS, SceneCategory.FAILURE, SceneCategory.CONNECTED, SceneCategory.DISCONNECTED, SceneCategory.ALERT,
        ).forEach { c -> assertTrue("$c has ${byCategory[c]?.size ?: 0}", (byCategory[c]?.size ?: 0) >= 3) }
        assertEquals(BuiltInPresets.scenes.size, BuiltInPresets.scenes.map { it.id }.toSet().size)
        assertTrue(BuiltInPresets.scenes.all { it.description.isNotBlank() })
    }

    @Test
    fun `every preset draws something, only on real LEDs, and stays awake while animating`() {
        val compositor = Compositor()
        BuiltInPresets.scenes.forEach { scene ->
            val frames = listOf(0L, 250L, 700L, 1_300L, 2_900L).map { t -> compositor.render(scene, t, ctx) }
            assertTrue("${scene.id} is blank", frames.any { it.litCount > 0 })
            frames.forEach { f ->
                for (y in 0 until MatrixSpec.SIZE) for (x in 0 until MatrixSpec.SIZE) {
                    if (f[x, y] > 0) assertTrue("${scene.id} lights ($x,$y)", MatrixSpec.isLit(x, y))
                }
            }
            val animated = frames.toSet().size > 1
            if (animated) assertTrue("${scene.id} never wakes", compositor.nextChangeAt(scene, 0, ctx) != null)
        }
    }

    @Test
    fun `notification looks have a finite cycle so they can play twice`() {
        BuiltInPresets.scenes.filter { it.category == SceneCategory.NOTIFICATION }.forEach { scene ->
            val frames = scene.layers.mapNotNull { (it.source as? FramesSource)?.frames?.sumOf { f -> f.durationMs.toLong() } }
            assertTrue(scene.id, scene.cycleMs != null || frames.isNotEmpty())
        }
    }

    @Test
    fun `digital clock rolls its digits at the minute`() {
        val c = Compositor()
        val minute = 1_797_291_180_000L // exact minute boundary
        val at = { ms: Long -> c.render(BuiltInPresets.clock, 0, ctx.copy(wallClockMs = ms)) }
        val mid = at(minute + 200)
        assertTrue(mid != at(minute - 1_000) && mid != at(minute + 1_000))
        assertEquals(WidgetRenderer.FRAME_MS, c.nextChangeAt(BuiltInPresets.clock, 0, ctx.copy(wallClockMs = minute + 100)))
    }

    @Test
    fun `one-shot rules point at looks with a finite length`() {
        val byId = BuiltInPresets.scenes.associateBy { it.id }
        BuiltInPresets.defaultProfile.rules.filter { it.action.duration is dev.glypher.core.model.DurationPolicy.Loops }.forEach { rule ->
            val scene = byId.getValue(rule.action.sceneId)
            val frames = scene.layers.mapNotNull { (it.source as? FramesSource)?.frames?.sumOf { f -> f.durationMs.toLong() } }.maxOrNull()
            val length = scene.cycleMs ?: frames
            assertTrue("${rule.id} -> ${scene.id}", length != null && length in 300..6_000)
        }
    }

    @Test
    fun `every charging look shows the battery level`() {
        val c = Compositor()
        val low = ctx.copy(values = ctx.values + ("battery.level" to "11"))
        BuiltInPresets.scenes.filter { it.category == SceneCategory.CHARGING }.forEach { scene ->
            val usesLevel = scene.layers.any { l ->
                when (val s = l.source) {
                    is dev.glypher.core.model.WidgetSource -> s.kind == dev.glypher.core.model.WidgetKind.BIG_VALUE && "{battery.level}" in s.params["value"].orEmpty()
                    is dev.glypher.core.model.TextSource -> "{battery.level}" in s.template
                    else -> false
                }
            }
            assertTrue("${scene.id} has no number", usesLevel)
            assertTrue(scene.id, c.render(scene, 2_600, low) != c.render(scene, 2_600, ctx))
        }
    }

    @Test
    fun `looks for one-off moments and notifications end by themselves`() {
        val oneOff = setOf(
            SceneCategory.SUCCESS, SceneCategory.FAILURE, SceneCategory.CONNECTED, SceneCategory.DISCONNECTED,
            SceneCategory.ALERT, SceneCategory.NOTIFICATION,
        )
        BuiltInPresets.scenes.filter { it.category in oneOff }.forEach { scene ->
            assertTrue("${scene.id}: ${SceneTiming.onceLength(scene, -1)}", SceneTiming.onceLength(scene, -1) in 300..6_000)
        }
    }

    @Test
    fun `layer ids are unique within a look`() {
        BuiltInPresets.scenes.forEach { s -> assertEquals(s.id, s.layers.size, s.layers.map { it.id }.toSet().size) }
    }
}
