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

    val scenes: List<Scene> = listOf(clock, charging, callIncoming, camera, music, notification)

    val defaultProfile = Profile(
        id = "builtin.profile.default",
        name = "Everyday",
        idleSceneId = clock.id,
        rules = listOf(
            Rule("builtin.rule.call", "Incoming call", WhileContext(ContextKey.CALL_RINGING), RuleAction(callIncoming.id)),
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

    private fun blinkingDot(): List<FrameData> {
        val on = MutableFrame().apply { ellipse(4, 4, 8, 8, 255, filled = true) }.toFrame()
        return listOf(FrameData(on.toBase64(), 700), FrameData(Frame.BLANK.toBase64(), 300))
    }
}
