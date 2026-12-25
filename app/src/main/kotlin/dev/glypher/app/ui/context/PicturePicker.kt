package dev.glypher.app.ui.context

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.Choices
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SearchField
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.PortraitPresets
import dev.glypher.engine.GlypherRuntime

private const val COLUMNS = 4

/**
 * A wall of moving pictures to give to a person or an app: animals, faces, app icons… then the glyphs
 * made for [category], the user's own, and everything else. [none] adds a way to choose no glyph.
 */
@Composable
internal fun PicturePickerDialog(
    runtime: GlypherRuntime, title: String, category: SceneCategory, tag: String, selected: String?, onClose: () -> Unit, none: String? = null,
    /** Open on the notification or ringtone animations instead of the pictures. */
    animations: Boolean = false, onPick: (Scene?) -> Unit,
) = FullDialog(onClose) {
    val scenes = LocalScenes.current
    val made = if (category == SceneCategory.CALL) "Ringtones" else "Notifications"
    val tabs = listOf("All pictures") + PortraitPresets.shelves + listOf(made, "My glyphs", "Everything")
    var tab by remember { mutableIntStateOf(if (animations) tabs.indexOf(made) else 0) }
    var query by remember { mutableStateOf("") }
    val ids = remember(scenes) { scenes.mapTo(HashSet()) { it.id } }
    val shown = remember(scenes, tab, query) {
        val words = query.trim()
        ordered(scenes, category, tag).filter { s ->
            val here = when {
                words.isNotEmpty() || tabs[tab] == "Everything" -> true
                tab == 0 -> s.category == SceneCategory.PORTRAIT && BuiltInPresets.isBuiltIn(s.id)
                tab <= PortraitPresets.shelves.size -> s.id != IconIds.THEIRS && PortraitPresets.shelfOf(s) == tabs[tab]
                tabs[tab] == made -> s.category == category
                else -> !dev.glypher.core.model.AppIds.isReadOnly(s.id)
            }
            here && (words.isEmpty() || listOf(s.name, s.description, s.tags.joinToString(" ")).any { it.contains(words, true) })
        }.let { found ->
            if (words.isNotEmpty() || tabs[tab] != "Apps") found
            // Installed apps first, with their own icons; a bundled mark only for an app that isn't here.
            else found.filter { s -> PortraitPresets.brandApp(s.id)?.let { IconIds.of(it) in ids } != true }.sortedBy { !IconIds.isIcon(it.id) }
        }.let { found ->
            val theirs = scenes.firstOrNull { it.id == IconIds.THEIRS }
            if (words.isNotEmpty() || theirs == null || tab != 0 && tabs[tab] != "Apps") found else listOf(theirs) + found.filter { it.id != IconIds.THEIRS }
        }
    }
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    Page(title, onClose, section = tab, actions = { if (none != null) Pill(none) { onPick(null) } }, pinned = {
        Column(Modifier.fillMaxWidth()) {
            SearchField("Search all glyphs", query) { query = it }
            Choices(tabs, tab) { tab = it; query = "" }
        }
    }) {
        if (shown.isEmpty()) item("none") {
            Text(if (query.isBlank()) "Glyphs you make in Studio show up here." else "Nothing called that.", Modifier.padding(24.dp), color = GlypherColors.Muted)
        }
        items(shown.chunked(COLUMNS), key = { it.first().id }) { line ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { s ->
                    val on = s.id == selected
                    Column(
                        Modifier.weight(1f).press(RoundedCornerShape(20.dp), if (on) GlypherColors.White else GlypherColors.Card) { onPick(s) }
                            .semantics(mergeDescendants = true) { contentDescription = s.name }.padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ScenePreview(s, t, ctx, 62.dp, if (on) Modifier.background(GlypherColors.Black, RoundedCornerShape(31.dp)) else Modifier)
                        Text(
                            s.name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                            color = if (on) GlypherColors.Black else GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
