package dev.glypher.app.ui.toys

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.press
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.toys.Shelf
import dev.glypher.core.toys.ToyBox
import dev.glypher.core.toys.ToyInfo
import dev.glypher.core.toys.ToyInput
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Everything that can be played with, each one playing by itself. */
@Composable
fun ToysScreen(runtime: GlypherRuntime, nav: Navigator) {
    val records by runtime.settings.toys.collectAsStateWithLifecycle(emptyMap())
    var shelf by rememberSaveable { mutableIntStateOf(0) }
    val recent = remember(records) { records.entries.filter { it.value.lastPlayed > 0 }.sortedByDescending { it.value.lastPlayed }.mapNotNull { ToyBox.byId(it.key) }.take(3) }
    Page("Toys", null, actions = { Pill("Surprise me", primary = true) { nav.go(Routes.toy(ToyBox.all.filter { it.shelf != Shelf.TOOL }.random().id)) } }) {
        item("shelves") { Choices(listOf("All") + Shelf.entries.map { it.title }, shelf) { shelf = it } }
        @Composable
        fun rowOf(row: List<ToyInfo>) = Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { info -> ToyTile(info, records[info.id]?.best, Modifier.weight(1f)) { nav.go(Routes.toy(info.id)) } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        if (shelf == 0 && recent.isNotEmpty()) {
            item("recent.title") { SectionHeader("Played lately") }
            item("recent") { rowOf(recent) }
        }
        Shelf.entries.filter { shelf == 0 || it.ordinal == shelf - 1 }.forEach { s ->
            if (shelf == 0) item("title.$s") { SectionHeader(s.title) }
            items(ToyBox.all.filter { it.shelf == s }.chunked(3), key = { it.first().id }) { row -> rowOf(row) }
        }
    }
}

@Composable
private fun ToyTile(info: ToyInfo, best: Int?, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.press(RoundedCornerShape(24.dp), GlypherColors.Card, onClick = onClick).semantics { contentDescription = info.name }.padding(horizontal = 6.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ToyDemo(info, 76.dp)
        Text(info.name, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.White, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (best != null) if (info.lowerIsBetter) "BEST $best MS" else "BEST $best" else " ",
            style = DotStyle.copy(fontSize = 12.sp, letterSpacing = 0.sp), color = GlypherColors.Muted, maxLines = 1,
        )
    }
}

/** The toy itself with an invisible player tilting, shaking and tapping it. */
@Composable
internal fun ToyDemo(info: ToyInfo, size: Dp) {
    var frame by remember(info.id) { mutableStateOf(Frame.BLANK) }
    LaunchedEffect(info.id) {
        val random = Random(info.id.hashCode())
        val toy = info.start(random = random)
        var k = 0
        val step = 1 / 20.0
        while (true) {
            val t = k * step
            val tap = k % 29 == 12
            toy.step(
                ToyInput(
                    step, t, tiltX = 0.34 * sin(t * 1.35), tiltY = 0.62 + 0.18 * cos(t * 0.8), tiltZ = 0.4, shake = if (k % 110 == 24) 1.7 else 0.0,
                    taps = if (tap) listOf(3 + random.nextInt(7) to 3 + random.nextInt(7)) else emptyList(),
                    heading = 30 + 50 * sin(t * 0.5), lux = 200 + 190 * sin(t), magnet = 45 + 60 * (1 + sin(t)), sound = -45 + 22 * sin(t * 2.6),
                ),
            )
            toy.takeBuzzes()
            frame = MutableFrame().also(toy::draw).toFrame()
            k++
            delay(50)
        }
    }
    MatrixView(frame, Modifier.size(size), info.name)
}
