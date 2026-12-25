package dev.glypher.app.ui.context

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.RadioRow
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SearchField
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.AppIds
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.engine.GlypherRuntime

/** A whole-screen sheet over the current page. */
@Composable
internal fun FullDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Grows in from the centre with a fade, like the pages do.
        val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
        androidx.compose.animation.AnimatedVisibility(
            shown,
            enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(220), initialScale = 0.94f) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)),
        ) {
            Column(Modifier.fillMaxSize().background(GlypherColors.Black).systemBarsPadding().imePadding()) { content() }
        }
    }
}

/** Shipped glyphs best suited to an event first: made for it, then its kind, then the rest. */
internal fun ordered(scenes: List<Scene>, category: SceneCategory?, tag: String): List<Scene> {
    val order = BuiltInPresets.scenes.withIndex().associate { it.value.id to it.index }
    return scenes.sortedWith(
        // The many app icons go after everything else.
        compareBy({ IconIds.packageOf(it.id) != null }, { AppIds.isReadOnly(it.id) && !(tag.isNotEmpty() && tag in it.tags) }, { it.category != category }, { order[it.id] ?: -1 }, { it.name.lowercase() }),
    )
}

/** Pick any glyph at all: the suggested ones first, with search. */
@Composable
internal fun GlyphPickerDialog(runtime: GlypherRuntime, title: String, category: SceneCategory?, tag: String, selected: String?, onClose: () -> Unit, onPick: (Scene) -> Unit) = FullDialog(onClose) {
    val scenes = LocalScenes.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    val shown = remember(scenes, query, filter) {
        ordered(scenes, category, tag).filter { s ->
            val mine = !AppIds.isReadOnly(s.id)
            val fits = filter != 0 || query.isNotBlank() || category == null || mine || s.category == category || (category == SceneCategory.CLOCK && s.category == SceneCategory.AMBIENT) || tag in s.tags
            fits && (filter != 1 || mine) && listOf(s.name, s.description, s.tags.joinToString(" ")).any { it.contains(query.trim(), true) }
        }
    }
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    Page(title, onClose, pinned = {
        Column(Modifier.fillMaxWidth()) {
            SearchField("Search all glyphs", query) { query = it }
            Choices(listOf("Suggested", "My glyphs", "Everything"), filter) { filter = it }
        }
    }) {
        itemsIndexed(shown, key = { _, s -> s.id }) { i, s ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                RadioRow(groupShape(i, shown.size), s.name, dev.glypher.app.ui.glyphKind(s.category) + " · " + s.description, s.id == selected, { ScenePreview(s, t, ctx, 58.dp) }) { onPick(s) }
            }
        }
    }
}
