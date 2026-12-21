package dev.glypher.core.render

import dev.glypher.core.model.AppTimer
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AppValuesTest {
    private val values = mapOf("app.com.x.reps" to "12", "app_live.com.x.rest" to AppTimer.until(0, 90_000))
    private fun ctx(now: Long) = RenderContext(values, wallClockMs = now)

    @Test
    fun `templates read an app's values and timers`() {
        assertEquals("12 reps", Templates.resolve("{app.com.x.reps} reps", ctx(0)))
        assertEquals("1:00 60 66", Templates.resolve("{app_live.com.x.rest} {app_live.com.x.rest.seconds} {app_live.com.x.rest.left}", ctx(30_000)))
        assertEquals("-", Templates.resolve("{app_live.com.y.rest:-}", ctx(0)))
    }

    @Test
    fun `gauges on a timer are drawn again as it runs`() {
        val c = Compositor()
        for (kind in listOf(WidgetKind.PROGRESS_RING, WidgetKind.LEVEL_FILL, WidgetKind.BAR, WidgetKind.ROLLING)) {
            val scene = Scene("s", "s", listOf(Layer("l", "l", WidgetSource(kind, mapOf("value" to "{app_live.com.x.rest.left}")))))
            assertNotNull("$kind sleeps through the countdown", c.nextChangeAt(scene, 0, ctx(400)))
            assertNotEquals(c.render(scene, 0, ctx(1_000)), c.render(scene, 0, ctx(80_000)))
        }
    }
}
