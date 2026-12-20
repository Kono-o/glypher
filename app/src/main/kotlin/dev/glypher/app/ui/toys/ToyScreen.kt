package dev.glypher.app.ui.toys

import dev.glypher.app.ui.theme.DotStyle
import androidx.compose.ui.unit.sp
import android.Manifest
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.PageHeader
import dev.glypher.app.ui.Permissions
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.studio.CommitSlider
import dev.glypher.app.ui.studio.Field
import dev.glypher.app.ui.studio.PillRow
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MatrixSpec
import dev.glypher.core.toys.Sense
import dev.glypher.core.toys.ToyBox
import dev.glypher.core.toys.ToyInfo
import dev.glypher.core.toys.ToyOption
import dev.glypher.core.toys.Way
import dev.glypher.engine.GlypherRuntime
import dev.glypher.engine.ToyHost
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** One toy, running on the matrix and mirrored here. The whole middle of the screen is its touch pad. */
@Composable
fun ToyScreen(runtime: GlypherRuntime, id: String, nav: Navigator) {
    val info = ToyBox.byId(id) ?: return
    val host = runtime.toys
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val records by runtime.settings.toys.collectAsStateWithLifecycle(emptyMap())
    val record = records[id]
    val state by host.state.collectAsStateWithLifecycle()
    var tuning by rememberSaveable { mutableStateOf(false) }
    var mic by remember { mutableStateOf(Permissions.granted(context, Manifest.permission.RECORD_AUDIO)) }

    fun restart() = scope.launch { host.open(id, runtime.settings.toys.first()[id]?.options.orEmpty()) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> mic = ok; if (ok) restart() else if (Permissions.isPermanentlyDenied(context, Manifest.permission.RECORD_AUDIO)) Permissions.openAppDetails(context) }

    LaunchedEffect(id) {
        runtime.settings.toyOpened(id, System.currentTimeMillis())
        // Coming back from a rotation the round is still going.
        if (host.state.value?.info?.id != id) restart()
    }
    val activity = LocalActivity.current
    DisposableEffect(id) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (activity?.isChangingConfigurations != true) host.close()
        }
    }

    // Turned over, the screen dims and leaves the light to the matrix. Never to black: that looks broken if it's ever wrong.
    val shade by animateFloatAsState(if (state?.faceDown == true) 0.3f else 1f, tween(250), label = "shade")
    Column(Modifier.fillMaxSize().background(GlypherColors.Black).alpha(shade)) {
        PageHeader(info.name, nav::back) {
            if (info.options.isNotEmpty()) Pill("Options", selected = tuning) { tuning = !tuning }
            Spacer(Modifier.width(8.dp))
            Pill("Restart") { restart() }
        }
        val readout = state?.readout.orEmpty().ifBlank { " " }
        Text(
            readout, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).heightIn(min = 64.dp),
            // Plain numbers get the dot-matrix face; words stay in the headline serif.
            style = if (NUMBER.matches(readout)) DotStyle.copy(fontSize = 40.sp) else MaterialTheme.typography.headlineSmall,
            color = GlypherColors.White, textAlign = TextAlign.Center,
        )
        TouchPad(info, host, state?.frame ?: Frame.BLANK, Modifier.weight(1f))
        AnimatedVisibility(tuning) {
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Card {
                    info.options.forEach { option ->
                        OptionControl(option, record?.options?.get(option.key) ?: option.default) { v ->
                            scope.launch { runtime.settings.setToyOption(id, option.key, v); restart() }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(top = 12.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (Sense.SOUND in info.senses && !mic) Pill("Allow the microphone", Modifier.padding(bottom = 12.dp), primary = true) { askMic.launch(Manifest.permission.RECORD_AUDIO) }
            record?.best?.let { best -> Text(if (info.lowerIsBetter) "BEST $best MS" else "BEST $best", style = DotStyle.copy(fontSize = 17.sp), color = GlypherColors.White) }
            Text(info.how + ".", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = GlypherColors.Muted, textAlign = TextAlign.Center)
            Text("Play it face down too: the volume keys are buttons.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = GlypherColors.Faint, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TouchPad(info: ToyInfo, host: ToyHost, frame: Frame, modifier: Modifier) {
    BoxWithConstraints(
        modifier.fillMaxWidth().pointerInput(info.id) {
            val swipe = 34.dp.toPx()
            // The matrix is a centred square; touches around it count as its nearest edge.
            fun cell(p: Offset): Pair<Int, Int> {
                val side = minOf(size.width, size.height).toFloat()
                val grid = side / MatrixSpec.SIZE
                val x = (p.x - (size.width - side) / 2) / grid
                val y = (p.y - (size.height - side) / 2) / grid
                return x.toInt().coerceIn(0, 12) to y.toInt().coerceIn(0, 12)
            }
            awaitEachGesture {
                val first = awaitFirstDown()
                host.hold(true)
                if (info.quick) cell(first.position).let { (x, y) -> host.tap(x, y) }
                var from = first.position
                var swiped = false
                while (true) {
                    val event = awaitPointerEvent()
                    event.changes.forEach { c ->
                        if (c.changedToDown() && info.quick) cell(c.position).let { (x, y) -> host.tap(x, y) }
                        if (c.id == first.id && c.positionChanged()) {
                            val d = c.position - from
                            // A long drag counts once per stretch, so a block can be pulled several columns.
                            if (maxOf(abs(d.x), abs(d.y)) > swipe) {
                                host.swipe(if (abs(d.x) > abs(d.y)) (if (d.x > 0) Way.RIGHT else Way.LEFT) else if (d.y > 0) Way.DOWN else Way.UP)
                                swiped = true
                                from = c.position
                            }
                        }
                        if (c.id == first.id && c.changedToUp() && !swiped && !info.quick) cell(c.position).let { (x, y) -> host.tap(x, y) }
                        c.consume()
                    }
                    if (event.changes.none { it.pressed }) break
                }
                host.hold(false)
            }
        },
        contentAlignment = Alignment.Center,
    ) { MatrixView(frame, Modifier.size(minOf(maxWidth, maxHeight) - 24.dp), "${info.name} on the matrix") }
}

@Composable
private fun OptionControl(option: ToyOption, value: String, set: (String) -> Unit) {
    when (val kind = option.kind) {
        is ToyOption.Range -> CommitSlider(option.label, value.toFloatOrNull() ?: kind.from.toFloat(), kind.from.toFloat()..kind.to.toFloat(), { "${(it / kind.step).roundToInt() * kind.step}${kind.unit}" }) { v ->
            set("${((v / kind.step).roundToInt() * kind.step).coerceIn(kind.from, kind.to)}")
        }
        is ToyOption.Choice -> Column(Modifier.padding(vertical = 4.dp)) {
            Text(option.label, style = MaterialTheme.typography.bodyLarge, color = GlypherColors.White)
            PillRow(kind.values.map { (v, label) -> label to v }, value, set)
        }
        is ToyOption.Words -> Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Kept locally while typing; every letter shouldn't restart the toy before the next one lands.
            var text by rememberSaveable(option.key) { mutableStateOf(value) }
            Box(Modifier.weight(1f)) { Field(kind.hint, text) { text = it } }
            Spacer(Modifier.width(8.dp))
            Pill("Show", primary = true) { set(text) }
        }
    }
}

private val NUMBER = Regex("""-?\d[\d.:]*[°%]?( [NESW]{1,2})?""")
