package dev.glypher.app.ui.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.SectionLabel
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.matrix.MutableFrame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.RenderContext
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.MatrixChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * M0 studio: a live library and a single-frame pixel editor with "mirror to matrix".
 * The full editor (tools, frames timeline, layers, text/widgets/generators) is milestone M3.
 */
@Composable
fun StudioScreen(runtime: GlypherRuntime, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf<Scene?>(null) }
    val current = editing
    if (current == null) {
        Library(runtime, modifier, onOpen = { editing = it }, onNew = {
            editing = Scene(id = "user." + UUID.randomUUID(), name = "Untitled", layers = emptyList())
        })
    } else {
        BackHandler { editing = null }
        Editor(runtime, current, modifier, onClose = { editing = null })
    }
}

@Composable
private fun Library(runtime: GlypherRuntime, modifier: Modifier, onOpen: (Scene) -> Unit, onNew: () -> Unit) {
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val compositor = remember { Compositor() }
    // Live thumbnails: animated scenes play in the grid.
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(100); t += 100 } }
    val ctx = RenderContext(values = mapOf("battery.level" to "64", "media.title" to "Song", "media.artist" to "Artist", "call.name" to "Sam"), wallClockMs = System.currentTimeMillis())

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 24.dp)) {
            Text("STUDIO", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Button(onClick = onNew) { Text("New") }
        }
        SectionLabel("Library")
        LazyVerticalGrid(
            columns = GridCells.Adaptive(140.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(scenes, key = { it.id }) { scene ->
                Column(Modifier.clickable { onOpen(scene) }) {
                    MatrixView(compositor.render(scene, t, ctx), Modifier.fillMaxWidth(), scene.name)
                    Text(scene.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                    Text(
                        if (BuiltInPresets.isBuiltIn(scene.id)) "PRESET · ${scene.category}" else scene.category.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = GlypherColors.Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun Editor(runtime: GlypherRuntime, scene: Scene, modifier: Modifier, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val builtIn = BuiltInPresets.isBuiltIn(scene.id)
    val initial = remember(scene.id) {
        Compositor().render(scene, 0, RenderContext(wallClockMs = System.currentTimeMillis()))
    }
    var frame by remember(scene.id) { mutableStateOf(initial) }
    var name by remember(scene.id) { mutableStateOf(if (builtIn) "${scene.name} copy" else scene.name) }
    var brush by remember { mutableStateOf(255f) }
    var erase by remember { mutableStateOf(false) }
    var mirror by remember { mutableStateOf(false) }

    // Mirror to the physical matrix while editing (app channel), cleared on exit.
    LaunchedEffect(mirror, frame) { if (mirror) runtime.driver.submit(MatrixChannel.APP, frame) }
    DisposableEffect(mirror) {
        if (mirror) runtime.driver.acquire()
        onDispose {
            if (mirror) { runtime.director.reassert(); runtime.driver.release() }
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 24.dp)) {
            OutlinedButton(onClick = onClose) { Text("Back") }
            Text("EDIT", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).padding(start = 16.dp))
        }
        if (builtIn) {
            Text("Presets are read-only: saving creates a copy. Live layers are flattened to a picture in this early editor.", color = GlypherColors.Muted, modifier = Modifier.padding(top = 8.dp))
        }
        MatrixView(
            frame,
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            "Editable matrix",
            onCell = { x, y, dragging ->
                val m = frame.toMutable()
                val target = if (erase) 0 else brush.toInt()
                m[x, y] = if (!dragging && !erase && frame[x, y] == target) 0 else target
                frame = m.toFrame()
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !erase, onClick = { erase = false }, label = { Text("Draw") })
            FilterChip(selected = erase, onClick = { erase = true }, label = { Text("Erase") })
            FilterChip(selected = false, onClick = { frame = Frame.BLANK }, label = { Text("Clear") })
            FilterChip(selected = false, onClick = { frame = frame.toMutable().apply { invert() }.toFrame() }, label = { Text("Invert") })
            FilterChip(selected = mirror, onClick = { mirror = !mirror }, label = { Text("Mirror") })
        }
        Text("Brightness ${brush.toInt()}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
        Slider(value = brush, onValueChange = { brush = it }, valueRange = 16f..255f, steps = 14)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = {
                val id = if (builtIn) "user." + UUID.randomUUID() else scene.id
                val saved = Scene(
                    id = id,
                    name = name.ifBlank { "Untitled" },
                    category = scene.category,
                    layers = listOf(Layer("frames", "Frames", FramesSource(listOf(FrameData(frame.toBase64(), 1000))))),
                )
                scope.launch { runtime.library.saveScene(saved); onClose() }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        ) { Text("Save") }
    }
}
