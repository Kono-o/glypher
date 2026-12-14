package dev.glypher.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class GlypherSettings(
    /** Master switch: when off, Glypher never lights the matrix. */
    val enabled: Boolean = true,
    /** Global brightness 0..1 applied at the output stage. */
    val brightness: Float = 0.8f,
    /** Upper bound for animated scenes on the app channel. */
    val maxFps: Int = 30,
    val activeProfileId: String = "builtin.profile.default",
    /** Send frames to the preview only (useful on the emulator and for debugging). */
    val previewOnly: Boolean = false,
    /** Re-send the current frame every N ms while showing, to recover after firmware lights. 0 = off. */
    val reassertMs: Int = 3_000,
    val onboardingDone: Boolean = false,
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val brightness = floatPreferencesKey("brightness")
        val maxFps = intPreferencesKey("max_fps")
        val activeProfile = stringPreferencesKey("active_profile")
        val previewOnly = booleanPreferencesKey("preview_only")
        val reassertMs = intPreferencesKey("reassert_ms")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
    }

    private val seededRulesKey = stringSetPreferencesKey("seeded_builtin_rules")

    /** Built-in rule ids already offered to the user's profile (see LibraryRepository.seedBuiltIns). */
    suspend fun seededBuiltInRules(): Set<String> = context.dataStore.data.first()[seededRulesKey].orEmpty()

    suspend fun setSeededBuiltInRules(ids: Set<String>) {
        context.dataStore.edit { it[seededRulesKey] = ids }
    }

    val settings: Flow<GlypherSettings> = context.dataStore.data.map { p -> p.toSettings() }

    suspend fun update(transform: (GlypherSettings) -> GlypherSettings) {
        context.dataStore.edit { p ->
            val next = transform(p.toSettings())
            p[Keys.enabled] = next.enabled
            p[Keys.brightness] = next.brightness.coerceIn(0f, 1f)
            p[Keys.maxFps] = next.maxFps.coerceIn(1, 60)
            p[Keys.activeProfile] = next.activeProfileId
            p[Keys.previewOnly] = next.previewOnly
            p[Keys.reassertMs] = next.reassertMs.coerceAtLeast(0)
            p[Keys.onboardingDone] = next.onboardingDone
        }
    }

    private fun Preferences.toSettings(): GlypherSettings {
        val d = GlypherSettings()
        return GlypherSettings(
            enabled = this[Keys.enabled] ?: d.enabled,
            brightness = this[Keys.brightness] ?: d.brightness,
            maxFps = this[Keys.maxFps] ?: d.maxFps,
            activeProfileId = this[Keys.activeProfile] ?: d.activeProfileId,
            previewOnly = this[Keys.previewOnly] ?: d.previewOnly,
            reassertMs = this[Keys.reassertMs] ?: d.reassertMs,
            onboardingDone = this[Keys.onboardingDone] ?: d.onboardingDone,
        )
    }

    private companion object {
        val Context.dataStore by preferencesDataStore(name = "settings")
    }
}
