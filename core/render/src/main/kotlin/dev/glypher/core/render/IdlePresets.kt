package dev.glypher.core.render

import dev.glypher.core.model.GeneratorKind
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.render.Kit.gen
import dev.glypher.core.render.Kit.look
import dev.glypher.core.render.Kit.widget

/** For Idle, when nothing else is going on: the time over something slow, or just something slow. */
object IdlePresets {
    private val C = SceneCategory.CLOCK
    private val A = SceneCategory.AMBIENT

    private fun time() = widget("Time", WidgetKind.CLOCK_STACKED, "font" to "3x5")

    internal val scenes: List<Scene> = listOf(
        look("idle.rain", "Rainy window", C, "The time behind slow rain", gen("Rain", GeneratorKind.RAIN, opacity = 0.3f), time(), tags = "idle"),
        look("idle.aurora", "Northern lights", C, "The time under a drifting aurora", gen("Aurora", GeneratorKind.AURORA, opacity = 0.35f), time(), tags = "idle"),
        look("idle.stars", "Night sky", C, "The time among twinkling stars", gen("Stars", GeneratorKind.SPARKLE, "density" to 0.06, opacity = 0.45f), time(), tags = "idle"),
        look("idle.planets", "Planets", C, "Hours and minutes orbiting, stars behind", gen("Stars", GeneratorKind.SPARKLE, "density" to 0.04, opacity = 0.3f), widget("Orbit", WidgetKind.CLOCK_ORBIT), tags = "idle"),
        look("idle.breathe", "Breathing", A, "A soft glow, in and out", gen("Glow", GeneratorKind.BREATHE, "periodMs" to 5000, opacity = 0.6f), tags = "idle"),
        look("idle.meteors", "Meteor shower", A, "Now and then a meteor", gen("Meteors", GeneratorKind.METEORS, opacity = 0.8f), tags = "idle"),
        look("idle.pulsar", "Pulsar", A, "A slow beacon turning", gen("Pulsar", GeneratorKind.PULSAR, opacity = 0.7f), tags = "idle"),
        look("idle.lava", "Lava lamp", A, "Warm blobs rising and falling", gen("Lava", GeneratorKind.PLASMA, "periodMs" to 9000, opacity = 0.5f), tags = "idle"),
        look("idle.helix", "Helix", A, "A double helix, turning", gen("Helix", GeneratorKind.HELIX, opacity = 0.7f), tags = "idle"),
    )
}
