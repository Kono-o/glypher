package dev.glypher.data

import dev.glypher.core.model.AppIds
import dev.glypher.core.model.ConnectedApp
import dev.glypher.core.model.GlyphFile
import dev.glypher.core.model.GlyphJson
import dev.glypher.core.model.IconIds
import dev.glypher.core.model.Profile
import dev.glypher.core.model.Scene
import dev.glypher.core.render.BuiltInPresets
import dev.glypher.core.render.Compositor
import dev.glypher.core.render.RenderContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Scenes and profiles, backed by Room. Built-ins are (re)seeded on start and are read-only. */
class LibraryRepository(
    private val db: GlypherDatabase,
    /** Connected apps and projects; their glyphs show up here as `app.<owner>.<glyph>`. */
    private val packs: PackRepository,
    /** Glyphs made on the fly from installed apps' icons: listed with the rest, never stored here. */
    private val icons: StateFlow<List<Scene>> = MutableStateFlow(emptyList()),
    private val clock: () -> Long = System::currentTimeMillis,
    private val compositor: Compositor = Compositor(),
) {
    /** Told when the user deleted one of their glyphs. */
    var onDeleted: (String) -> Unit = {}

    val scenes: Flow<List<Scene>> = combine(
        db.scenes().observeAll().map { list -> list.mapNotNull { decodeScene(it.json) } },
        packs.apps.map { all -> all.values.flatMap(::scenesOf) }.distinctUntilChanged(),
        icons,
    ) { own, theirs, marks -> own + theirs + marks }
    val profiles: Flow<List<Profile>> = db.profiles().observeAll().map { list -> list.mapNotNull { decodeProfile(it.json) } }

    /**
     * Seeds built-ins. Built-in scenes are read-only, so they are always refreshed to the shipped
     * version. The built-in profile is user-editable: it is inserted if missing, and built-in rules
     * added in later versions are merged in once. [seededRuleIds] are the rules offered before
     * (so ones the user deleted stay deleted); returns the updated set to persist.
     */
    suspend fun seedBuiltIns(seededRuleIds: Set<String>): Set<String> {
        val now = clock()
        // Only what changed since the last start: usually nothing.
        val stored = db.scenes().getAll().associate { it.id to it.json }
        BuiltInPresets.scenes.forEach { if (stored[it.id] != GlyphJson.encodeScene(it)) db.scenes().upsert(toEntity(it, builtIn = true, now)) }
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
        // Photos, videos and code scanning happen while the camera is open, so the camera itself has
        // to rank below them. Earlier versions put it near the top.
        if ("builtin.rule.photo" !in offered) {
            val camera = rules.firstOrNull { it.id == "builtin.rule.camera" }
            val below = rules.indexOfLast { it.id in setOf("builtin.rule.photo", "builtin.rule.video", "builtin.rule.qr", "builtin.rule.video.saved", "builtin.rule.video.started") }
            if (camera != null && rules.indexOf(camera) < below) { rules.remove(camera); rules.add(below, camera) }
        }
        if (rules != profile.rules) db.profiles().upsert(toEntity(profile.copy(rules = rules), entity.position, builtIn = true, now))
        return offered + presetIds
    }

    private fun scenesOf(app: ConnectedApp) = if (app.access == ConnectedApp.Access.ASK) emptyList() else app.whole.scenes(app.owner)
    private fun packScene(id: String): Scene? = AppIds.ownerOf(id)?.let(packs::get)?.let(::scenesOf)?.firstOrNull { it.id == id }

    suspend fun scene(id: String): Scene? = when {
        AppIds.isApp(id) -> packScene(id)
        IconIds.isIcon(id) -> icons.value.firstOrNull { it.id == id }
        else -> db.scenes().get(id)?.let { decodeScene(it.json) }
    }
    suspend fun allScenes(): Map<String, Scene> = db.scenes().getAll().mapNotNull { decodeScene(it.json) }.associateBy { it.id }
    suspend fun profile(id: String): Profile? = db.profiles().get(id)?.let { decodeProfile(it.json) }

    suspend fun saveScene(scene: Scene) {
        require(!AppIds.isReadOnly(scene.id)) { "This glyph is read-only; duplicate it first" }
        AppIds.ownerOf(scene.id)?.let { owner ->
            packs.edit(owner) { app ->
                val local = app.pack.local(owner, scene)
                val at = app.pack.glyphs.indexOfFirst { it.id == local.id }
                app.copy(pack = app.pack.copy(glyphs = if (at < 0) app.pack.glyphs + local else app.pack.glyphs.toMutableList().also { it[at] = local }))
            }
            return
        }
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
        if (AppIds.isReadOnly(id)) return
        val owner = AppIds.ownerOf(id)
        if (owner == null) { db.scenes().delete(id); onDeleted(id) }
        else packs.edit(owner) { app ->
            val gone = AppIds.glyphOf(id)
            app.copy(pack = app.pack.copy(
                glyphs = app.pack.glyphs.filterNot { it.id == gone },
                events = app.pack.events.map { e -> e.copy(glyph = if (e.glyph == gone) FALLBACK else e.glyph, intro = e.intro.takeIf { it != gone }, outro = e.outro.takeIf { it != gone }) },
            ))
        }
        val preset = BuiltInPresets.defaultProfile
        // An app's event goes back to the glyph the app gave it.
        val apps = packs.apps.value.values.flatMap { it.whole.rules(it.owner) }
        val fallbackFor = (preset.rules + apps).associate { it.id to it.action.sceneId }
        db.profiles().observeAll().first().forEach { entity ->
            val profile = decodeProfile(entity.json) ?: return@forEach
            val repaired = profile.copy(
                idleSceneId = profile.idleSceneId?.let { if (it == id) preset.idleSceneId else it },
                who = profile.who.map { w -> w.mapScenes { s -> s.takeIf { s != id } } },
                idleShuffle = profile.idleShuffle?.let { s -> s.copy(sceneIds = s.sceneIds - id) }?.takeIf { it.sceneIds.size > 1 },
                // A custom rule whose only look is gone has nothing to show: drop it.
                rules = profile.rules.mapNotNull { rule ->
                    val main = if (rule.action.sceneId == id) rule.action.shuffle?.sceneIds?.firstOrNull { it != id } ?: fallbackFor[rule.id] else rule.action.sceneId
                    main?.let { rule.action.copy(sceneId = it).mapScenes { s -> s.takeIf { s != id } } }?.let { rule.copy(action = it) }
                },
            )
            if (repaired != profile) db.profiles().upsert(toEntity(repaired, entity.position, entity.builtIn, clock()))
        }
    }

    /** Applies [f] to every profile that it changes. */
    suspend fun editProfiles(f: (Profile) -> Profile) = db.profiles().observeAll().first().forEach { entity ->
        val profile = decodeProfile(entity.json) ?: return@forEach
        val next = f(profile)
        if (next != profile) db.profiles().upsert(toEntity(next, entity.position, entity.builtIn, clock()))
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
                idleShuffle = p.idleShuffle?.let { s -> s.copy(sceneIds = s.sceneIds.map { idMap[it] ?: it }) },
                who = p.who.map { w -> w.mapScenes { idMap[it] ?: it } },
                rules = p.rules.map { r -> r.copy(action = r.action.mapScenes { idMap[it] ?: it } ?: r.action) },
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
        const val FALLBACK = "builtin.success.heart"
        val LEGACY_RULE_IDS = setOf(
            "builtin.rule.call", "builtin.rule.camera", "builtin.rule.notification", "builtin.rule.charging", "builtin.rule.music",
        )
    }
}
