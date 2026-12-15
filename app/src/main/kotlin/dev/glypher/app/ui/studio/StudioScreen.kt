package dev.glypher.app.ui.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.MatrixView
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.TileGrid
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.matrix.Frame
import dev.glypher.core.model.FrameData
import dev.glypher.core.model.FramesSource
import dev.glypher.core.model.Layer
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.RenderContext
import dev.glypher.engine.GlypherRuntime
import dev.glypher.glyph.MatrixChannel
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Studio: every look (presets and yours) playing live, filterable by moment, and a layer editor
 * with a timeline. Opening a preset edits a copy; presets themselves never change.
 */
@Composable
fun StudioScreen(runtime: GlypherRuntime, nav: Navigator, openSceneId: String? = null, newCategory: SceneCategory? = null) {
    // Opened straight into the editor from a moment: closing goes back to that moment.
    val direct = openSceneId != null || newCategory != null
    var editing by remember { mutableStateOf<Pair<Scene, Boolean>?>(newCategory?.let { newScene(it) to true }) }
    LaunchedEffect(openSceneId) {
        if (openSceneId == null) return@LaunchedEffect
        val scene = runtime.library.scene(openSceneId) ?: BuiltInPresets.scenes.firstOrNull { it.id == openSceneId } ?: return@LaunchedEffect
        editing = open(scene)
    }
    val current = editing
    when {
        current != null -> Editor(runtime, current.first, current.second, onClose = { if (direct) nav.back() else editing = null })
        direct -> Unit // loading
        else -> Library(runtime, nav, onOpen = { editing = open(it) }, onNew = { editing = newScene(SceneCategory.GENERAL) to true })
    }
}

/** Presets open as a fresh copy; your own looks open as themselves. */
private fun open(scene: Scene): Pair<Scene, Boolean> =
    if (BuiltInPresets.isBuiltIn(scene.id)) copyOf(scene) to true else scene to false

@Composable
private fun Library(runtime: GlypherRuntime, nav: Navigator, onOpen: (Scene) -> Unit, onNew: () -> Unit) {
    val scenes by runtime.library.scenes.collectAsStateWithLifecycle(emptyList())
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val order = BuiltInPresets.scenes.map { it.id }
    val shown = scenes
        .filter { s -> filter == null || s.category.name == filter }
        .sortedWith(compareBy({ BuiltInPresets.isBuiltIn(it.id) }, { order.indexOf(it.id) }, { it.name }))

    Page(title = "Studio", onBack = nav::back) {
        item(key = "new") {
            Row(Modifier.padding(horizontal = 16.dp)) { Pill("New look", primary = true, onClick = onNew) }
        }
        item(key = "filters") {
            SectionHeader("Library")
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill("All", selected = filter == null) { filter = null }
                GlyphContext.entries.forEach { c ->
                    Pill(c.title, selected = filter == c.category.name) { filter = c.category.name }
                }
            }
        }
        item(key = "grid") {
            Column(Modifier.padding(top = 16.dp)) {
                TileGrid(shown.size) { i, mod ->
                    val scene = shown[i]
                    Column(
                        mod.clip(RoundedCornerShape(28.dp)).background(GlypherColors.Card).clickable { onOpen(scene) }.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ScenePreview(scene, t, ctx, 124.dp)
                        Text(scene.name, style = MaterialTheme.typography.titleMedium, color = GlypherColors.White, modifier = Modifier.padding(top = 12.dp))
                        Text(
                            (if (BuiltInPresets.isBuiltIn(scene.id)) "Preset · " else "Yours · ") + categoryTitle(scene.category),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlypherColors.Muted,
                        )
                    }
                }
            }
        }
    }
}

private fun categoryTitle(c: SceneCategory): String =
    GlyphContext.entries.firstOrNull { it.category == c }?.title ?: c.name.lowercase().replaceFirstChar { it.uppercase() }
