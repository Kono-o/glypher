package dev.glypher.core.render

import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.BlendMode
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.DisplayMode
import dev.glypher.core.model.DurationPolicy
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Rule
import dev.glypher.core.model.RuleAction
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WhileContext
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource

/**
 * The presets Glypher ships with. They are ordinary scenes (users can duplicate and edit them) and
 * a default profile wiring them to contexts, so the app does something useful on first launch.
 * Scene ids starting with "builtin." are read-only.
 */
object BuiltInPresets {

    val clock = Scene(
        id = "builtin.clock",
        name = "Stacked clock",
        category = SceneCategory.CLOCK,
        layers = listOf(Layer("clock", "Clock", WidgetSource(WidgetKind.CLOCK_STACKED))),
    )

    val charging = Scene(
        id = "builtin.charging",
        name = "Charging ring",
        category = SceneCategory.CHARGING,
        layers = listOf(
            Layer("ring", "Ring", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to "{battery.level}", "dim" to "20"))),
            Layer("pct", "Percent", TextSource("{battery.level}", mode = TextMode.STATIC, y = 4)),
        ),
    )

    val callIncoming = Scene(
        id = "builtin.call",
        name = "Incoming call",
        category = SceneCategory.CALL,
        layers = listOf(
            Layer("ripple", "Ripple", GeneratorSource(GeneratorKind.RIPPLE, params = mapOf("periodMs" to 1200.0)), opacity = 0.5f),
            Layer("name", "Caller", TextSource("{call.name:CALL}", mode = TextMode.AUTO, speed = 12f), blend = BlendMode.NORMAL),
        ),
    )

    /** A handset with sound waves rippling out of it, for the whole time a call is connected. */
    val callActive = Scene(
        id = "builtin.call.active",
        name = "On a call",
        category = SceneCategory.CALL,
        layers = listOf(Layer("waves", "Handset + waves", FramesSource(callWaves()))),
    )

    val camera = Scene(
        id = "builtin.camera",
        name = "Camera on",
        category = SceneCategory.CAMERA,
        layers = listOf(Layer("dot", "Rec dot", FramesSource(blinkingDot()))),
    )

    val music = Scene(
        id = "builtin.music",
        name = "Now playing",
        category = SceneCategory.MUSIC,
        layers = listOf(
            Layer("orbit", "Orbit", GeneratorSource(GeneratorKind.ORBIT, params = mapOf("periodMs" to 2400.0, "tail" to 10.0))),
            Layer("title", "Title", TextSource("{media.title} - {media.artist}", mode = TextMode.MARQUEE, speed = 9f)),
        ),
    )

    val notification = Scene(
        id = "builtin.notification",
        name = "Ping",
        category = SceneCategory.NOTIFICATION,
        cycleMs = 1_200,
        layers = listOf(Layer("ripple", "Ripple", GeneratorSource(GeneratorKind.RIPPLE, params = mapOf("periodMs" to 1200.0)))),
    )

    val scenes: List<Scene> = listOf(clock, charging, callIncoming, callActive, camera, music, notification)

    val defaultProfile = Profile(
        id = "builtin.profile.default",
        name = "Everyday",
        idleSceneId = clock.id,
        rules = listOf(
            Rule("builtin.rule.call", "Incoming call", WhileContext(ContextKey.CALL_RINGING), RuleAction(callIncoming.id)),
            Rule("builtin.rule.call.active", "On a call", WhileContext(ContextKey.CALL_ACTIVE), RuleAction(callActive.id)),
            Rule("builtin.rule.camera", "Camera in use", WhileContext(ContextKey.CAMERA_IN_USE), RuleAction(camera.id, minDisplayMs = 1_000)),
            Rule(
                "builtin.rule.notification", "Notification ping", OnEvent(EventKey.NOTIFICATION),
                RuleAction(notification.id, mode = DisplayMode.OVERLAY, duration = DurationPolicy.Loops(2), cooldownMs = 3_000),
            ),
            Rule("builtin.rule.charging", "Charging", WhileContext(ContextKey.CHARGING), RuleAction(charging.id)),
            Rule("builtin.rule.music", "Music", WhileContext(ContextKey.MEDIA_PLAYING), RuleAction(music.id)),
        ),
    )

    fun isBuiltIn(id: String): Boolean = id.startsWith("builtin.")

    private fun callWaves(): List<FrameData> {
        // Side-on handset, earpiece top and mouthpiece bottom, facing right.
        val handset = listOf(
            2 to 2, 3 to 2, 4 to 2,
            1 to 3, 2 to 3, 3 to 3, 4 to 3,
            1 to 4, 2 to 4, 1 to 5, 2 to 5, 1 to 6, 2 to 6, 1 to 7, 2 to 7, 1 to 8, 2 to 8,
            1 to 9, 2 to 9, 3 to 9, 4 to 9,
            2 to 10, 3 to 10, 4 to 10,
        )
        val arcs = listOf(
            listOf(6 to 5, 7 to 6, 6 to 7),
            listOf(8 to 4, 9 to 5, 9 to 6, 9 to 7, 8 to 8),
            listOf(10 to 3, 11 to 4, 11 to 5, 11 to 6, 11 to 7, 11 to 8, 10 to 9),
        )
        // Frame k: arc k is the bright wave front, the arcs it already passed fade behind it.
        return (0..arcs.size).map { front ->
            val f = MutableFrame()
            handset.forEach { (x, y) -> f[x, y] = 255 }
            arcs.forEachIndexed { i, arc ->
                val v = when {
                    i == front - 1 -> 255
                    i < front - 1 -> 70
                    else -> 0
                }
                arc.forEach { (x, y) -> f[x, y] = v }
            }
            FrameData(f.toFrame().toBase64(), if (front == arcs.size) 500 else 300)
        }
    }

    private fun blinkingDot(): List<FrameData> {
        val on = MutableFrame().apply { ellipse(4, 4, 8, 8, 255, filled = true) }.toFrame()
        return listOf(FrameData(on.toBase64(), 700), FrameData(Frame.BLANK.toBase64(), 300))
    }
}
