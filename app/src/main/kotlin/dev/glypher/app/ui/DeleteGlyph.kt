package dev.glypher.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.glypher.core.model.Scene
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch

/**
 * Asks before deleting one of the user's own glyphs, saying which events use it. Presets are
 * refused here and again in the repository.
 */
@Composable
fun rememberDeleteGlyph(runtime: GlypherRuntime): (Scene) -> Unit {
    var asking by remember { mutableStateOf<Scene?>(null) }
    val scope = rememberCoroutineScope()
    val profile = rememberActiveProfile(runtime).profile
    asking?.let { scene ->
        val users = if (profile == null) emptyList() else GlyphEvent.all(profile).filter { c ->
            scene.id == c.sceneId(profile) || scene.id in c.action(profile)?.sceneIds.orEmpty() || scene.id in c.shuffle(profile)?.sceneIds.orEmpty()
        }
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Delete “${scene.name}”?") },
            text = {
                Text(
                    if (users.isEmpty()) "This can't be undone."
                    else "Used by ${users.joinToString { it.title }}, which will carry on with another glyph. This can't be undone.",
                )
            },
            confirmButton = {
                Pill("Delete", primary = true) {
                    asking = null
                    scope.launch { runtime.library.deleteScene(scene.id) }
                }
            },
            dismissButton = { Pill("Cancel") { asking = null } },
        )
    }
    return { scene -> if (!BuiltInPresets.isBuiltIn(scene.id)) asking = scene }
}
