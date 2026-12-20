package dev.glypher.app.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SearchField
import dev.glypher.app.ui.context.FullDialog
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.GeneratorSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.LayerSource
import dev.glypher.core.model.TextMode
import dev.glypher.core.model.TextSource
import dev.glypher.core.model.WidgetKind
import dev.glypher.core.model.WidgetSource
import dev.glypher.core.render.RenderContext
import dev.glypher.core.render.StampIcons

private val SHELVES = listOf("Draw & icons", "Motion", "Clocks", "Text", "Gauges", "From a glyph")

private fun live(name: String, source: LayerSource) = Layer(name, name, source, freeRun = true)
private fun picture(name: String, frame: Frame) = Layer(name, name, FramesSource(listOf(FrameData(frame.toBase64(), 400))))
private fun rolling(name: String, value: String, y: Int = 4, vararg p: Pair<String, String>) = live(name, WidgetSource(WidgetKind.ROLLING, mapOf("value" to value, "y" to "$y", *p)))

private val CLOCKS = listOf(
    live("Digits", WidgetSource(WidgetKind.CLOCK_STACKED, mapOf("seconds" to "blink"))),
    rolling("Hours", "{time:HH}", 1), rolling("Minutes", "{time:mm}", 7), rolling("Seconds", "{time:ss}", 7), rolling("Big hour", "{time:HH}", 3, "font" to "5x7"),
    live("Hands", WidgetSource(WidgetKind.CLOCK_ANALOG, mapOf("ticks" to "none", "seconds" to "false"))),
    live("Hour marks", WidgetSource(WidgetKind.CLOCK_ANALOG, mapOf("part" to "ticks"))),
    live("Full dial", WidgetSource(WidgetKind.CLOCK_ANALOG, mapOf("seconds" to "sweep"))),
    live("Slices", WidgetSource(WidgetKind.CLOCK_ANALOG, mapOf("hands" to "sector", "ticks" to "none"))),
    live("Arcs", WidgetSource(WidgetKind.CLOCK_ARCS)), live("Minute arc", WidgetSource(WidgetKind.CLOCK_ARCS, mapOf("part" to "minute"))), live("Planets", WidgetSource(WidgetKind.CLOCK_ORBIT)), live("Binary", WidgetSource(WidgetKind.CLOCK_BINARY)),
    live("Hour ring", WidgetSource(WidgetKind.CLOCK_HOUR_RING)), live("Timer", WidgetSource(WidgetKind.TIMER)),
    live("Seconds comet", GeneratorSource(dev.glypher.core.model.GeneratorKind.ORBIT, params = mapOf("periodMs" to 60_000.0, "tail" to 4.0))),
)
private val TEXTS = listOf(
    live("Scrolling text", TextSource("HELLO", mode = TextMode.MARQUEE, speed = 10f)), live("Smooth ticker", TextSource("{time:HH:mm}", font = "5x7", y = 3, mode = TextMode.MARQUEE, speed = 12f, smooth = true, holdMs = 1500)),
    live("Word", TextSource("HI", mode = TextMode.STATIC, font = "5x7", y = 3)), live("Caller", TextSource("{call.name:CALL}", mode = TextMode.MARQUEE, speed = 12f)), live("Song", TextSource("{media.title:MUSIC}", mode = TextMode.MARQUEE, speed = 10f)),
    live("Day", TextSource("{time:EEE}", mode = TextMode.STATIC)), live("Date", TextSource("{time:EEE d MMM}", mode = TextMode.MARQUEE, smooth = true)),
    live("Serif word", TextSource("Hi", mode = TextMode.STATIC, font = "serif", y = 3)), live("Serif ticker", TextSource("{time:EEEE}, {time:HH:mm}", font = "serif", y = 3, mode = TextMode.MARQUEE, smooth = true)),
    live("Giant hour", TextSource("{time:H}", mode = TextMode.STATIC, font = "tall", y = 1)), live("Riding a wave", TextSource("WAVE", font = "5x7", y = 3, mode = TextMode.MARQUEE, wave = 1.5f)),
    live("On a band", TextSource("{time:HH:mm}", mode = TextMode.MARQUEE, style = dev.glypher.core.model.TextStyle.BOXED)), live("Credits", TextSource("GLYPHER", mode = TextMode.MARQUEE, flow = dev.glypher.core.model.TextFlow.UP)),
    live("From", TextSource("{notif.person:Someone}", font = "serif", y = 3, mode = TextMode.MARQUEE, smooth = true)), live("Greeting", TextSource("{greeting}", mode = TextMode.MARQUEE, smooth = true)),
    live("Net speed", TextSource("{net.down:0}", mode = TextMode.STATIC)), live("Temperature", TextSource("{battery.temp}°", mode = TextMode.STATIC)), live("Next alarm", TextSource("{alarm.next:--}", mode = TextMode.MARQUEE)),
)
private const val LEVEL = "{battery.level}"
private val GAUGES = listOf(
    live("Ring", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to LEVEL, "sweep" to "true"))), live("Liquid", WidgetSource(WidgetKind.LEVEL_FILL, mapOf("value" to LEVEL, "wave" to "true"))),
    live("Big number", WidgetSource(WidgetKind.BIG_VALUE, mapOf("value" to LEVEL))), live("Small number", WidgetSource(WidgetKind.BIG_VALUE, mapOf("value" to LEVEL, "font" to "3x5"))),
    live("Bar", WidgetSource(WidgetKind.BAR, mapOf("value" to LEVEL))), live("Dots", WidgetSource(WidgetKind.DOT_FILL, mapOf("value" to LEVEL))),
    live("Needle", WidgetSource(WidgetKind.NEEDLE, mapOf("value" to LEVEL, "number" to "true"))), live("Battery", WidgetSource(WidgetKind.BATTERY, mapOf("value" to LEVEL))), live("Steps", WidgetSource(WidgetKind.STEPS, mapOf("value" to LEVEL))),
    live("Hourglass", WidgetSource(WidgetKind.HOURGLASS, mapOf("value" to "{progress.percent:50}"))), live("Cup", WidgetSource(WidgetKind.CUP, mapOf("value" to "{progress.percent:70}"))), live("Tonight's moon", WidgetSource(WidgetKind.MOON)),
    live("Segments", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to LEVEL, "segments" to "8", "thick" to "2"))), live("Spiral fill", WidgetSource(WidgetKind.DOT_FILL, mapOf("value" to LEVEL, "order" to "spiral"))),
    live("Year ring", WidgetSource(WidgetKind.PROGRESS_RING, mapOf("value" to "{year.percent}"))), live("Memory", WidgetSource(WidgetKind.NEEDLE, mapOf("value" to "{ram.percent}"))),
)

/** Everything that can become a layer, each playing live. */
@Composable
internal fun AddLayerDialog(ctx: RenderContext, onClose: () -> Unit, onAdd: (List<Layer>) -> Unit) = FullDialog(onClose) {
    val scenes = LocalScenes.current
    val t = rememberPreviewTime()
    var shelf by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    val tiles: List<Pair<String, List<Layer>>> = remember(shelf, query, scenes) {
        when (shelf) {
            0 -> listOf("Blank drawing" to listOf(picture("Drawing", Frame.BLANK))) + StampIcons.icons.map { it.name to listOf(picture(it.name, it.frame)) }
            1 -> GENERATORS.map { (name, kind, _) -> name to listOf(live(name, GeneratorSource(kind))) }
            2 -> CLOCKS.map { it.name to listOf(it) }
            3 -> TEXTS.map { it.name to listOf(it) }
            4 -> GAUGES.map { it.name to listOf(it) }
            else -> scenes.map { it.name to it.layers }
        }.filter { it.first.contains(query.trim(), true) }
    }
    Page("Add a layer", onClose, pinned = {
        Column(Modifier.fillMaxWidth()) {
            SearchField("Search ${SHELVES[shelf].lowercase()}", query) { query = it }
            Choices(SHELVES, shelf) { shelf = it }
        }
    }) {
        if (shelf == 5) item("hint") { Text("Adds every layer of that glyph on top of yours.", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted) }
        items(tiles.chunked(3)) { row ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, layers) ->
                    Column(
                        Modifier.weight(1f).press(RoundedCornerShape(22.dp), GlypherColors.Card) { onAdd(layers) }.padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val scene = remember(layers) { dev.glypher.core.model.Scene("add.$name", name, layers) }
                        ScenePreview(scene, t, ctx, 72.dp)
                        Text(name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = GlypherColors.White, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (tiles.isEmpty()) item("none") { Box(Modifier.padding(24.dp)) { Text("Nothing by that name", color = GlypherColors.Muted) } }
    }
}
