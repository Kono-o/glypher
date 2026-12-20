package dev.glypher.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.glypher.app.ui.*
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.engine.GlypherRuntime

@Composable
fun MomentsScreen(runtime: GlypherRuntime, nav: Navigator) {
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    val scenes = LocalScenes.current
    val byId = remember(scenes) { scenes.associateBy { it.id } }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val shown = Moment.all(profile).sortedBy { !it.custom }.filter { c ->
        val on = profile?.let(c::isOn) == true
        val ongoing = c.canHaveOutro || c == GlyphContext.CLOCK
        val matches = when (filter) {
            1 -> ongoing
            2 -> !ongoing
            3 -> c.custom
            4 -> !on
            else -> true
        }
        matches && listOf(c.title, c.blurb, byId[profile?.let(c::sceneId)]?.name.orEmpty()).any { it.contains(query.trim(), true) }
    }
    Page("Moments", null, actions = { Pill("+ Rule", primary = true) { nav.go(Routes.NEW_RULE) } }) {
        item("search") { SearchField("Search moments or looks", query) { query = it } }
        item("filters") { Choices(listOf("All", "Ongoing", "Once", "Your rules", "Off"), filter) { filter = it } }
        if (shown.isEmpty()) item { Text(if (filter == 3 && query.isBlank()) "No rules of your own yet. Tap + Rule to make one: shake the phone, lay it face down, get a message from someone…" else "No matching moments", Modifier.padding(24.dp), color = GlypherColors.Muted) }
        itemsIndexed(shown, key = { _, c -> c.key }) { i, c ->
            val scene = byId[profile?.let(c::sceneId)]
            val on = profile?.let(c::isOn) == true
            Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                MomentRow(groupShape(i, shown.size), c.title, if (!on) "Off" else profile.let(c::shuffle)?.let { "${it.sceneIds.size} looks taking turns" } ?: scene?.name ?: "Choose look", on,
                    { v -> profile?.let { active.save(c.setOn(it, v)) } },
                    { ScenePreview(scene, rememberPreviewTime(), rememberPreviewContext(runtime), 50.dp) },
                ) { nav.go(Routes.context(c)) }
            }
        }
    }
}
