package dev.glypher.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.core.model.Profile
import dev.glypher.data.GlypherSettings
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.launch

/** The active profile and a way to save changes to it. */
class ActiveProfile(val profile: Profile?, val save: (Profile) -> Unit)

@Composable
fun rememberActiveProfile(runtime: GlypherRuntime): ActiveProfile {
    val scope = rememberCoroutineScope()
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(GlypherSettings())
    val profiles by runtime.library.profiles.collectAsStateWithLifecycle(emptyList())
    val profile = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()
    return ActiveProfile(profile) { updated ->
        scope.launch { runtime.library.saveProfile(updated, profiles.indexOfFirst { it.id == updated.id }.coerceAtLeast(0)) }
    }
}
