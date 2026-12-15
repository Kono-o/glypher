package dev.glypher.data

import dev.glypher.core.model.GlyphFile
import dev.glypher.core.model.GlyphJson
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Scene
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.RenderContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Scenes and profiles, backed by Room. Built-ins are (re)seeded on start and are read-only. */
class LibraryRepository(
    private val db: GlypherDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val compositor: Compositor = Compositor(),
) {
    val scenes: Flow<List<Scene>> = db.scenes().observeAll().map { list -> list.mapNotNull { decodeScene(it.json) } }
    val profiles: Flow<List<Profile>> = db.profiles().observeAll().map { list -> list.mapNotNull { decodeProfile(it.json) } }

    /**
     * Seeds built-ins. Built-in scenes are read-only, so they are always refreshed to the shipped
     * version. The built-in profile is user-editable: it is inserted if missing, and built-in rules
     * added in later versions are merged in once. [seededRuleIds] are the rules offered before
     * (so ones the user deleted stay deleted); returns the updated set to persist.
     */
    suspend fun seedBuiltIns(seededRuleIds: Set<String>): Set<String> {
        val now = clock()
        BuiltInPresets.scenes.forEach { db.scenes().upsert(toEntity(it, builtIn = true, now)) }
        val preset = BuiltInPresets.defaultProfile
        db.profiles().insertIfMissing(listOf(toEntity(preset, position = 0, builtIn = true, now)))

        val presetIds = preset.rules.map { it.id }
        // Installs from before rule tracking had exactly the original five rules.
        val offered = seededRuleIds.ifEmpty { LEGACY_RULE_IDS }
        val entity = db.profiles().get(preset.id) ?: return offered + presetIds
        val profile = decodeProfile(entity.json) ?: return offered + presetIds
        // Untouched profile from an earlier version: take the new preset as is (new order included).
        val presetById = preset.rules.associateBy { it.id }
        val untouched = profile.rules.map { it.id } in BuiltInPresets.previousDefaultRuleOrders &&
            profile.rules.all { it == presetById[it.id] }
        if (untouched) {
            db.profiles().upsert(toEntity(profile.copy(rules = preset.rules), entity.position, builtIn = true, now))
            return offered + presetIds
        }
        val rules = profile.rules.toMutableList()
        preset.rules.forEachIndexed { i, rule ->
            if (rule.id in offered || rules.any { it.id == rule.id }) return@forEachIndexed
            // Insert right after the nearest preceding preset rule the user still has.
            val anchor = preset.rules.take(i).asReversed().firstNotNullOfOrNull { prev ->
                rules.indexOfFirst { it.id == prev.id }.takeIf { it >= 0 }
            }
            rules.add(anchor?.plus(1) ?: 0, rule)
        }
        if (rules != profile.rules) db.profiles().upsert(toEntity(profile.copy(rules = rules), entity.position, builtIn = true, now))
        return offered + presetIds
    }

    suspend fun scene(id: String): Scene? = db.scenes().get(id)?.let { decodeScene(it.json) }
    suspend fun allScenes(): Map<String, Scene> = db.scenes().getAll().mapNotNull { decodeScene(it.json) }.associateBy { it.id }
    suspend fun profile(id: String): Profile? = db.profiles().get(id)?.let { decodeProfile(it.json) }

    suspend fun saveScene(scene: Scene) {
        require(!BuiltInPresets.isBuiltIn(scene.id)) { "Built-in scenes are read-only; duplicate it first" }
        db.scenes().upsert(toEntity(scene, builtIn = false, clock()))
    }

    suspend fun saveProfile(profile: Profile, position: Int) {
        db.profiles().upsert(toEntity(profile, position, builtIn = BuiltInPresets.isBuiltIn(profile.id), clock()))
    }

    /**
     * Deletes one of the user's looks. Any moment still using it falls back to its shipped preset
     * (or is left without an intro/outro), so deleting a look never leaves a moment dark.
     */
    suspend fun deleteScene(id: String) {
        if (BuiltInPresets.isBuiltIn(id)) return
        db.scenes().delete(id)
        val preset = BuiltInPresets.defaultProfile
        val fallbackFor = preset.rules.associate { it.id to it.action.sceneId }
        db.profiles().observeAll().first().forEach { entity ->
            val profile = decodeProfile(entity.json) ?: return@forEach
            val repaired = profile.copy(
                idleSceneId = profile.idleSceneId?.let { if (it == id) preset.idleSceneId else it },
                rules = profile.rules.mapNotNull { rule ->
                    val a = rule.action
                    if (a.sceneId != id && a.enterSceneId != id && a.exitSceneId != id) return@mapNotNull rule
                    val main = if (a.sceneId == id) fallbackFor[rule.id] else a.sceneId
                    // A custom rule whose only look is gone has nothing to show: drop it.
                    main ?: return@mapNotNull null
                    rule.copy(
                        action = a.copy(
                            sceneId = main,
                            enterSceneId = a.enterSceneId.takeIf { it != id },
                            exitSceneId = a.exitSceneId.takeIf { it != id },
                        ),
                    )
                },
            )
            if (repaired != profile) db.profiles().upsert(toEntity(repaired, entity.position, entity.builtIn, clock()))
        }
    }

    /** Imports a `.glyph` document; scenes/profiles whose ids collide with built-ins get new ids. */
    suspend fun import(text: String, newId: () -> String): GlyphFile {
        val file = GlyphJson.decode(text)
        val idMap = file.scenes.associate { it.id to if (BuiltInPresets.isBuiltIn(it.id)) newId() else it.id }
        file.scenes.forEach { saveScene(it.copy(id = idMap.getValue(it.id))) }
        file.profiles.forEachIndexed { i, p ->
            val remapped = p.copy(
                id = if (BuiltInPresets.isBuiltIn(p.id)) newId() else p.id,
                idleSceneId = p.idleSceneId?.let { idMap[it] ?: it },
                rules = p.rules.map { r ->
                    val a = r.action
                    r.copy(
                        action = a.copy(
                            sceneId = idMap[a.sceneId] ?: a.sceneId,
                            enterSceneId = a.enterSceneId?.let { idMap[it] ?: it },
                            exitSceneId = a.exitSceneId?.let { idMap[it] ?: it },
                        ),
                    )
                },
            )
            saveProfile(remapped, position = 100 + i)
        }
        return file
    }

    suspend fun export(sceneIds: List<String>, meta: GlyphFile.Meta): String =
        GlyphJson.encode(GlyphFile(scenes = sceneIds.mapNotNull { scene(it) }, meta = meta))

    private fun toEntity(scene: Scene, builtIn: Boolean, now: Long) = SceneEntity(
        id = scene.id,
        name = scene.name,
        category = scene.category.name,
        json = GlyphJson.encodeScene(scene),
        thumbnail = runCatching { compositor.render(scene, 0, RenderContext(wallClockMs = now)).toByteArray() }.getOrNull(),
        builtIn = builtIn,
        updatedAt = now,
    )

    private fun toEntity(profile: Profile, position: Int, builtIn: Boolean, now: Long) = ProfileEntity(
        id = profile.id,
        name = profile.name,
        json = GlyphJson.encodeProfile(profile),
        position = position,
        builtIn = builtIn,
        updatedAt = now,
    )

    private fun decodeScene(json: String): Scene? = runCatching { GlyphJson.decodeScene(json) }.getOrNull()
    private fun decodeProfile(json: String): Profile? = runCatching { GlyphJson.decodeProfile(json) }.getOrNull()

    private companion object {
        val LEGACY_RULE_IDS = setOf(
            "builtin.rule.call", "builtin.rule.camera", "builtin.rule.notification", "builtin.rule.charging", "builtin.rule.music",
        )
    }
}
