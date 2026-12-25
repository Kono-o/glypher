package dev.glypher.data

import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import dev.glypher.core.model.EffectKind
import dev.glypher.core.model.LayerEffect
import dev.glypher.core.model.Transition
import kotlinx.coroutines.flow.catch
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
    /** How one look hands over to the next when a rule doesn't choose its own. */
    val transition: Transition = Transition.FADE,
    /** Length of a hand-over in ms. */
    val transitionMs: Int = 450,
    val clockFormat: ClockFormat = ClockFormat.SYSTEM,
    /** Laid over every glyph unless an event has its own. */
    val effect: LayerEffect? = null,
    val toyHaptics: Boolean = true,
    /** Dim the matrix in the dark and brighten it in daylight, from the light sensor. */
    val autoDim: Boolean = false,
    /** Look for a new version when the app opens, at most once a day. */
    val autoUpdate: Boolean = true,
    /** Media apps switched on or off for the music event, on top of `MediaPlayers`' lists. */
    val mediaApps: Map<String, Boolean> = emptyMap(),
    /** Listen to broadcasts from Tasker and the like, for the user's own projects. */
    val automation: Boolean = false,
    /** The user has seen the page about Nothing's own lights, so it needs no badge any more. */
    val lightsSeen: Boolean = false,
    /** Turn the matrix down, or off, between [quietFrom] and [quietTo] (minutes after midnight). */
    val quiet: Boolean = false,
    val quietFrom: Int = 23 * 60,
    val quietTo: Int = 7 * 60,
    /** Share of the usual brightness during quiet hours; 0 = dark. */
    val quietLevel: Float = 0.2f,
)

/** A toy's chosen options and personal best. */
data class ToyRecord(val options: Map<String, String> = emptyMap(), val best: Int? = null, val lastPlayed: Long = 0)

enum class ClockFormat { SYSTEM, H12, H24 }

class SettingsRepository(private val context: Context) {
    private object Keys {
        val enabled = booleanPreferencesKey("enabled")
        val brightness = floatPreferencesKey("brightness")
        val maxFps = intPreferencesKey("max_fps")
        val activeProfile = stringPreferencesKey("active_profile")
        val previewOnly = booleanPreferencesKey("preview_only")
        val reassertMs = intPreferencesKey("reassert_ms")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val transition = stringPreferencesKey("transition")
        val transitionMs = intPreferencesKey("transition_ms")
        val clockFormat = stringPreferencesKey("clock_format")
        val effect = stringPreferencesKey("effect")
        val toyHaptics = booleanPreferencesKey("toy_haptics")
        val autoDim = booleanPreferencesKey("auto_dim")
        val autoUpdate = booleanPreferencesKey("auto_update")
        val mediaApps = stringPreferencesKey("media_apps")
        val automation = booleanPreferencesKey("automation")
        val lightsSeen = booleanPreferencesKey("lights_seen")
        val quiet = booleanPreferencesKey("quiet")
        val quietFrom = intPreferencesKey("quiet_from")
        val quietTo = intPreferencesKey("quiet_to")
        val quietLevel = floatPreferencesKey("quiet_level")
        val toys = stringPreferencesKey("toys")
        val lookTurns = stringPreferencesKey("look_turns")
    }

    private val seededRulesKey = stringSetPreferencesKey("seeded_builtin_rules")

    /** Built-in rule ids already offered to the user's profile (see LibraryRepository.seedBuiltIns). */
    suspend fun seededBuiltInRules(): Set<String> = context.dataStore.data.first()[seededRulesKey].orEmpty()

    suspend fun setSeededBuiltInRules(ids: Set<String>) {
        context.dataStore.edit { it[seededRulesKey] = ids }
    }

    /** How often each moment has started, so "a new look every time" carries on after a restart. */
    suspend fun lookTurns(): Map<String, Long> = context.dataStore.data.first()[Keys.lookTurns].orEmpty().split('\n')
        .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { (k, v) -> v.toLongOrNull()?.let { k to it } } }.toMap()

    suspend fun setLookTurns(turns: Map<String, Long>) {
        context.dataStore.edit { p -> p[Keys.lookTurns] = turns.entries.joinToString("\n") { "${it.key}\t${it.value}" } }
    }

    /** Options, scores and last-played times of toys, one `id TAB key TAB value` line each. */
    val toys: Flow<Map<String, ToyRecord>> = context.dataStore.data
        .catch { e -> if (e is java.io.IOException) emit(emptyPreferences()) else throw e }
        .map { p -> p.toys() }

    private fun Preferences.toys(): Map<String, ToyRecord> = this[Keys.toys].orEmpty().split('\n')
        .mapNotNull { line -> line.split('\t', limit = 3).takeIf { it.size == 3 } }.groupBy { it[0] }
        .mapValues { (_, lines) ->
            val all = lines.associate { it[1] to it[2] }
            ToyRecord(all.filterKeys { !it.startsWith("#") }, all["#best"]?.toIntOrNull(), all["#last"]?.toLongOrNull() ?: 0)
        }

    private suspend fun updateToy(id: String, f: (ToyRecord) -> ToyRecord) {
        context.dataStore.edit { p ->
            val next = p.toys().let { it + (id to f(it[id] ?: ToyRecord())) }
            p[Keys.toys] = next.entries.joinToString("\n") { (toy, r) ->
                (r.options + mapOf("#last" to "${r.lastPlayed}") + listOfNotNull(r.best?.let { "#best" to "$it" }))
                    .entries.joinToString("\n") { (k, v) -> "$toy\t$k\t${v.replace('\n', ' ').replace('\t', ' ')}" }
            }
        }
    }

    suspend fun setToyOption(id: String, key: String, value: String) = updateToy(id) { it.copy(options = it.options + (key to value)) }
    suspend fun toyOpened(id: String, at: Long) = updateToy(id) { it.copy(lastPlayed = at) }
    suspend fun recordScore(id: String, score: Int, lowerIsBetter: Boolean) = updateToy(id) {
        val best = it.best
        it.copy(best = if (best == null) score else if (lowerIsBetter) minOf(best, score) else maxOf(best, score))
    }

    /** Small bookkeeping values the app keeps between starts, such as the last version seen. */
    suspend fun note(key: String): String? = context.dataStore.data.first()[stringPreferencesKey("note_$key")]
    suspend fun setNote(key: String, value: String) { context.dataStore.edit { it[stringPreferencesKey("note_$key")] = value } }

    // A failed read (I/O error) falls back to defaults instead of killing every collector.
    val settings: Flow<GlypherSettings> = context.dataStore.data
        .catch { e -> if (e is java.io.IOException) emit(emptyPreferences()) else throw e }
        .map { p -> p.toSettings() }

    suspend fun activeProfile(): String = settings.first().activeProfileId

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
            p[Keys.transition] = next.transition.takeIf { it != Transition.AUTO }?.name ?: Transition.FADE.name
            p[Keys.transitionMs] = next.transitionMs.coerceIn(0, 3_000)
            p[Keys.clockFormat] = next.clockFormat.name
            val e = next.effect
            if (e == null) p.remove(Keys.effect) else p[Keys.effect] = "${e.kind.name} ${e.amount} ${e.periodMs} ${e.size} ${e.angle}"
            p[Keys.toyHaptics] = next.toyHaptics
            p[Keys.autoDim] = next.autoDim
            p[Keys.autoUpdate] = next.autoUpdate
            p[Keys.automation] = next.automation
            p[Keys.lightsSeen] = next.lightsSeen
            p[Keys.quiet] = next.quiet
            p[Keys.quietFrom] = next.quietFrom.coerceIn(0, 24 * 60 - 1)
            p[Keys.quietTo] = next.quietTo.coerceIn(0, 24 * 60 - 1)
            p[Keys.quietLevel] = next.quietLevel.coerceIn(0f, 1f)
            p[Keys.mediaApps] = next.mediaApps.entries.joinToString("\n") { "${it.key}\t${if (it.value) 1 else 0}" }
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
            transition = this[Keys.transition]?.let { name -> Transition.entries.firstOrNull { it.name == name } }
                ?.takeIf { it != Transition.AUTO } ?: d.transition,
            transitionMs = (this[Keys.transitionMs] ?: d.transitionMs).coerceIn(0, 3_000),
            clockFormat = this[Keys.clockFormat]?.let { name -> ClockFormat.entries.firstOrNull { it.name == name } } ?: d.clockFormat,
            effect = this[Keys.effect]?.split(' ')?.takeIf { it.size == 5 }?.let { (kind, amount, period, size, angle) ->
                EffectKind.entries.firstOrNull { it.name == kind }?.let {
                    LayerEffect(it, amount.toFloatOrNull() ?: 0.5f, period.toIntOrNull() ?: 1_200, size.toFloatOrNull() ?: 0.5f, angle.toIntOrNull() ?: 90)
                }
            },
            toyHaptics = this[Keys.toyHaptics] ?: d.toyHaptics,
            autoDim = this[Keys.autoDim] ?: d.autoDim,
            autoUpdate = this[Keys.autoUpdate] ?: d.autoUpdate,
            automation = this[Keys.automation] ?: d.automation,
            lightsSeen = this[Keys.lightsSeen] ?: d.lightsSeen,
            quiet = this[Keys.quiet] ?: d.quiet,
            quietFrom = this[Keys.quietFrom] ?: d.quietFrom,
            quietTo = this[Keys.quietTo] ?: d.quietTo,
            quietLevel = this[Keys.quietLevel] ?: d.quietLevel,
            mediaApps = this[Keys.mediaApps].orEmpty().split('\n').mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { (k, v) -> k to (v == "1") } }.toMap(),
        )
    }

    private companion object {
        // A corrupt settings file is replaced with defaults rather than crashing on every start.
        val Context.dataStore by preferencesDataStore(
            name = "settings",
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        )
    }
}
