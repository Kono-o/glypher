package dev.glypher.app.ui.studio

import dev.glypher.app.ui.theme.DotStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.TrashIcon
import dev.glypher.app.ui.rememberDeleteGlyph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.ConnectedEvent
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppPack
import dev.glypher.core.model.IconIds
import dev.glypher.app.ui.ExportIcon
import dev.glypher.app.ui.GlyphContext
import dev.glypher.app.ui.hub.rememberExport
import dev.glypher.app.ui.hub.rememberImport
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SearchField
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.engine.GlypherRuntime

/**
 * Studio: every glyph (presets and yours) playing live, filterable by event, and a layer editor
 * with a timeline. Presets can only be remixed: that opens a copy, and the preset itself never changes.
 * [forApp] makes a new glyph part of that project; [forEvent] of that app or project shows the result.
 */
@Composable
fun StudioScreen(runtime: GlypherRuntime, nav: Navigator, openSceneId: String? = null, newCategory: SceneCategory? = null, forApp: String? = null, forEvent: String? = null) {
    // Opened straight into the editor from an event: closing goes back to that event.
    val direct = openSceneId != null || newCategory != null
    var editing by remember { mutableStateOf<Pair<Scene, Boolean>?>(newCategory?.let { (if (forApp == null || !AppIds.isProject(forApp)) newScene(it) else newScene(it).copy(id = AppIds.scene(forApp, freshGlyphId(runtime, forApp)))) to true }) }
    /** Name of the preset a remix started from. */
    var remixOf by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(openSceneId) {
        if (openSceneId == null) return@LaunchedEffect
        // "event:<rule>" is whatever that event shows at the moment.
        val id = if (!openSceneId.startsWith("event:")) openSceneId else openSceneId.removePrefix("event:").let { rule ->
            runtime.library.profile(runtime.settings.activeProfile())?.rules?.firstOrNull { it.id == rule }?.action?.sceneId ?: return@LaunchedEffect nav.back()
        }
        val scene = runtime.library.scene(id) ?: BuiltInPresets.scenes.firstOrNull { it.id == id } ?: return@LaunchedEffect nav.back()
        editing = open(scene)
        remixOf = scene.name.takeIf { AppIds.isReadOnly(scene.id) }
    }
    val current = editing
    when {
        current != null -> Editor(runtime, current.first, current.second, remix = remixOf, onSaved = { saved ->
            val owner = forApp ?: openSceneId?.let(AppIds::ownerOf)
            // Made for an event, or made from an app's own glyph: it goes straight to work.
            if (owner != null && forEvent != null) runtime.apps.chooseGlyph(owner, forEvent, saved.id)
            else if (openSceneId != null && saved.id != openSceneId && AppIds.isApp(openSceneId)) runtime.apps.swapGlyph(openSceneId, saved.id)
        }, onClose = { if (direct) nav.back() else editing = null })
        direct -> Unit // loading
        else -> Library(runtime, nav, onOpen = { nav.go(Routes.studioEdit(it.id)) }, onNew = { nav.go(Routes.studioNew(SceneCategory.GENERAL)) })
    }
}

private fun freshGlyphId(runtime: GlypherRuntime, owner: String) = AppPack.idFor("glyph", runtime.packs[owner]?.whole?.glyphs.orEmpty().map { it.id })

/** Presets open as a fresh copy; your own glyphs open as themselves. */
private fun open(scene: Scene): Pair<Scene, Boolean> =
    if (AppIds.isReadOnly(scene.id)) copyOf(scene) to true else scene to false

@Composable
private fun Library(runtime: GlypherRuntime, nav: Navigator, onOpen: (Scene) -> Unit, onNew: () -> Unit) {
    val scenes = LocalScenes.current
    val delete = rememberDeleteGlyph(runtime)
    val import = rememberImport(runtime)
    val export = rememberExport(runtime)
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) }
    var newMenu by remember { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> picked = uri }
    val order = remember { BuiltInPresets.scenes.map { it.id } }
    val shown = remember(scenes, filter, query) {
        // "Their app's icon" stands for whoever sends something: there is nothing in it to edit.
        scenes.filter { it.id != IconIds.THEIRS }.filter { scene ->
            val preset = AppIds.isReadOnly(scene.id)
            val terms = listOf(scene.name, categoryTitle(scene.category), scene.description) + scene.tags +
                GlyphContext.entries.filter { it.category == scene.category }.map { it.title }
            (filter == 0 || (filter == 2) == preset) && terms.any { it.contains(query.trim(), true) }
        }.sortedWith(compareBy({ AppIds.isReadOnly(it.id) }, { IconIds.packageOf(it.id) != null }, { !AppIds.isApp(it.id) }, { order.indexOf(it.id) }, { it.name }))
    }

    Page("Studio", null, actions = {
        Pill("Import", onClick = import)
        Spacer(Modifier.width(8.dp))
        Box {
            Pill("+ New", primary = true) { newMenu = true }
            DropdownMenu(newMenu, { newMenu = false }, containerColor = GlypherColors.Card) {
                DropdownMenuItem({ Text("Blank glyph") }, { newMenu = false; onNew() })
                DropdownMenuItem({ Text("From a photo or GIF") }, {
                    newMenu = false
                    try {
                        pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    } catch (e: android.content.ActivityNotFoundException) {
                        android.util.Log.w("Glypher", "No picture picker", e)
                    }
                })
            }
        }
    }) {
        item("search") { SearchField("Search by glyph or event", query) { query = it } }
        item("filters") { Choices(listOf("All", "My glyphs", "Presets"), filter) { filter = it } }
        item("hint") {
            if (shown.isNotEmpty()) Text("${shown.size} ${if (shown.size == 1) "GLYPH" else "GLYPHS"}", Modifier.padding(start = 22.dp, bottom = 4.dp), style = DotStyle.copy(fontSize = 18.sp), color = GlypherColors.White)
            Text(
                when {
                    shown.isEmpty() && query.isNotBlank() -> "No matching glyphs"
                    shown.isEmpty() -> "Create your first glyph, or remix a preset."
                    filter == 1 -> "Tap a glyph to edit it, the arrow to save it as a file, or the bin to delete it."
                    else -> "Tap a preset to remix it. You get your own copy, taken apart into layers; the preset stays as it is."
                }, Modifier.padding(start = 22.dp, end = 22.dp, bottom = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
        }
        items(shown.chunked(2), key = { it.first().id }) { pair ->
            val t = rememberPreviewTime()
            val ctx = rememberPreviewContext(runtime)
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { scene ->
                    val mine = !AppIds.isReadOnly(scene.id)
                    Box(Modifier.weight(1f)) {
                    Column(
                        Modifier.fillMaxWidth().press(RoundedCornerShape(24.dp), GlypherColors.Card) { onOpen(scene) }.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ScenePreview(scene, t, ctx, 112.dp)
                        dev.glypher.app.ui.KindTag(scene.category, Modifier.padding(top = 8.dp))
                        Text(scene.name, Modifier.padding(top = 10.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                        Text(
                            AppIds.ownerOf(scene.id)?.let { o -> (ConnectedEvent.names[o] ?: o) + if (mine) "" else " · Remix" } ?: if (!mine) "${categoryTitle(scene.category)} · Remix" else "My glyph",
                            style = MaterialTheme.typography.bodySmall, color = GlypherColors.Muted, textAlign = TextAlign.Center,
                        )
                    }
                    // Only your own glyphs can be deleted or saved as a file; presets never show this.
                    if (mine) Box(Modifier.align(Alignment.TopStart).padding(4.dp)) { IconTap("Export ${scene.name}", { export(listOf(scene.id), scene.name.filter { it.isLetterOrDigit() || it in " -_" }.trim().ifEmpty { "Glyph" }) }) { ExportIcon() } }
                    if (mine) Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) { IconTap("Delete ${scene.name}", { delete(scene) }) { TrashIcon() } }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    picked?.let { uri ->
        PictureImportDialog(runtime, uri, { picked = null }) { scene -> picked = null; onOpen(scene) }
    }
}

private fun categoryTitle(c: SceneCategory): String =
    GlyphContext.entries.firstOrNull { it.category == c }?.title ?: c.name.lowercase().replaceFirstChar { it.uppercase() }
