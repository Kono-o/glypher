package dev.glypher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Log
import dev.glypher.core.model.AppIds
import dev.glypher.core.model.AppPack
import dev.glypher.core.model.ConnectedApp
import dev.glypher.core.model.GlyphFile
import dev.glypher.core.model.GlyphFormatException
import dev.glypher.core.model.GlyphJson
import dev.glypher.core.model.Scene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** What the "Your glyphs" page tells about the folder. */
data class VaultState(
    val folder: String = "",
    val glyphs: Int = 0,
    val projects: Int = 0,
    val layers: Int = 0,
    val bytes: Long = 0,
    val savedAt: Long? = null,
    val problem: String? = null,
)

/** How an import went. */
data class Imported(val glyphs: Int, val projects: Int, val same: Int)

/**
 * Keeps a copy of everything the user made as `.glypher` files in a folder of theirs, so it outlives
 * uninstalling Glypher. The database stays what the app works with; files only follow it.
 *
 * Without asking, that folder is Documents/Glypher. Android lets an app write its own files there, but
 * after a reinstall those files belong to nobody we know: the user then points us at the folder once
 * ([adopt]), and we use that permission from there on. The same way they can choose any other folder.
 */
@OptIn(FlowPreview::class)
class GlyphVault(
    private val context: Context,
    private val scope: CoroutineScope,
    private val library: LibraryRepository,
    private val packs: PackRepository,
    private val importProject: (String) -> Unit,
    private val removeProject: (String) -> Unit,
) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val _state = MutableStateFlow(VaultState())
    val state: StateFlow<VaultState> = _state.asStateFlow()

    private class Item(val id: String, val name: String, val text: String, val layers: Int)

    private val mine = combine(
        library.scenes.map { all -> all.filter { isMine(it) } }.distinctUntilChanged(),
        packs.apps.map { all -> all.values.filter { it.isProject } }.distinctUntilChanged(),
        ::Pair,
    )

    fun start() {
        library.onDeleted = { id -> scope.launch(Dispatchers.IO) { drop(id) } }
        packs.onRemoved = { owner -> if (AppIds.isProject(owner)) scope.launch(Dispatchers.IO) { drop(PROJECT + owner) } }
        scope.launch(Dispatchers.IO) { mine.debounce(1_500).collect { (scenes, projects) -> sync(scenes, projects) } }
    }

    // ---- the folder -----------------------------------------------------------------------------------

    private var tree: Uri?
        get() = prefs.getString("tree", null)?.let(Uri::parse)
        set(v) = prefs.edit().putString("tree", v?.toString()).apply()

    /** id → "file name TAB hash of its text", for the files we wrote to the current folder. */
    private fun index(): MutableMap<String, String> = prefs.getStringSet("files", null).orEmpty().mapNotNull { l -> l.split('\n').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap().toMutableMap()
    private fun keep(index: Map<String, String>) = prefs.edit().putStringSet("files", index.map { "${it.key}\n${it.value}" }.toSet()).apply()

    private fun shelf(): Shelf = tree?.let { TreeShelf(context, it) } ?: OwnShelf()

    private suspend fun sync(scenes: List<Scene>, projects: List<ConnectedApp>) = lock.withLock {
        val shelf = shelf()
        val items = scenes.map { s -> Item(s.id, fileName(s.name, s.id), GlyphJson.encode(GlyphFile(scenes = listOf(s), meta = GlyphFile.Meta(title = s.name))), s.layers.size) } +
            projects.map { p -> Item(PROJECT + p.owner, fileName(p.pack.name, PROJECT + p.owner), AppPack.encode(p.pack), p.pack.glyphs.sumOf { it.layers.size }) }
        val index = index()
        var problem: String? = null
        try {
            val there = if (items.isEmpty()) emptySet() else shelf.list()
            for (item in items) {
                val was = index[item.id]?.split('\t')
                val hash = item.text.hashCode().toString()
                if (was != null && was[0].startsWith(item.name) && was[1] == hash && was[0] in there) continue
                val name = try { shelf.write(item.name + EXT, item.text); item.name + EXT } catch (e: IOException) {
                    // A file of an earlier install has that name, and Android won't let us touch it.
                    shelf.write(item.name + " new" + EXT, item.text); item.name + " new" + EXT
                }
                index[item.id] = "$name\t$hash"
                if (was != null && was[0] != name) shelf.delete(was[0])
            }
        } catch (e: Exception) {
            // The folder can be gone, full or no longer allowed; the glyphs themselves are safe in the app.
            Log.w(TAG, "Couldn't save to the folder", e)
            problem = "Glypher can't write to this folder. Choose it again, or another one."
        }
        keep(index)
        _state.value = VaultState(
            shelf.title, scenes.size, projects.size, items.sumOf { it.layers }, items.sumOf { it.text.toByteArray().size.toLong() },
            if (problem == null && items.isNotEmpty()) System.currentTimeMillis() else _state.value.savedAt, problem,
        )
    }

    /** The user deleted it, so the copy goes too. Never called for things that are merely missing. */
    private suspend fun drop(id: String) = lock.withLock {
        val index = index()
        val name = index.remove(id)?.substringBefore('\t') ?: return@withLock
        try { shelf().delete(name) } catch (e: Exception) { Log.w(TAG, "Couldn't delete a file", e) }
        keep(index)
    }

    /** Uses the folder the user picked from now on, after taking in what is there. */
    suspend fun adopt(uri: Uri): Imported = withContext(Dispatchers.IO) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        var sum = Imported(0, 0, 0)
        lock.withLock {
            val shelf = TreeShelf(context, uri)
            for (name in shelf.list()) if (name.endsWith(EXT) || name.endsWith(".glyph")) {
                // What the app has already is newer than its copy. One bad file doesn't spoil the rest.
                val one = try { import(shelf.read(name), keepOurs = true) } catch (e: GlyphFormatException) { Log.w(TAG, "Skipped a file", e); continue } catch (e: IOException) { Log.w(TAG, "Skipped a file", e); continue }
                sum = Imported(sum.glyphs + one.glyphs, sum.projects + one.projects, sum.same + one.same)
            }
            tree = uri
            keep(emptyMap())
        }
        refresh()
        sum
    }

    private suspend fun refresh() = mine.first().let { (s, p) -> sync(s, p) }

    // ---- import, export, wipe ---------------------------------------------------------------------------

    /** Takes in a `.glypher` file: glyphs, or a project. An id that is taken by something else gets a new one, unless [keepOurs]. */
    suspend fun import(text: String, keepOurs: Boolean = false): Imported = withContext(Dispatchers.IO) {
        if (text.length > MAX_CHARS) throw GlyphFormatException("The file is too big")
        if (isPack(text)) {
            val pack = AppPack.decode(text)
            if (packs.apps.value.values.any { it.isProject && (it.pack == pack || keepOurs && it.pack.name == pack.name) }) return@withContext Imported(0, 0, 1)
            importProject(text)
            return@withContext Imported(0, 1, 0)
        }
        val file = GlyphJson.decode(text)
        if (file.scenes.isEmpty()) throw GlyphFormatException("There are no glyphs in this file")
        file.scenes.forEach { s -> if (GlyphJson.encodeScene(s).length > MAX_SCENE) throw GlyphFormatException("“${s.name}” is too big") }
        var new = 0
        for (s in file.scenes) {
            val ours = library.scene(s.id)
            when {
                ours == s || ours != null && keepOurs -> Unit
                else -> { library.saveScene(if (ours != null || AppIds.isReadOnly(s.id) || AppIds.isApp(s.id)) s.copy(id = "user." + java.util.UUID.randomUUID()) else s); new++ }
            }
        }
        Imported(new, 0, file.scenes.size - new)
    }

    /** All of the user's glyphs, or just [ids], as one file. */
    suspend fun export(ids: List<String>? = null): String {
        val all = ids ?: mine.first().first.map { it.id }
        return library.export(all, GlyphFile.Meta(title = if (all.size == 1) library.scene(all[0])?.name.orEmpty() else "My glyphs"))
    }

    /** Deletes everything the user made, here and in the folder. Files we didn't write are left alone. */
    suspend fun wipe() = withContext(Dispatchers.IO) {
        val (scenes, projects) = mine.first()
        scenes.forEach { library.deleteScene(it.id) }
        projects.forEach { removeProject(it.owner) }
        // Copies of glyphs that were gone from the app already.
        index().keys.toList().forEach { drop(it) }
    }

    companion object {
        private const val TAG = "GlyphVault"
        private const val PROJECT = "project:"
        private const val EXT = ".${GlyphFile.EXTENSION}"
        const val MAX_CHARS = 8_000_000
        /** A row of the database has to fit through Android's 2 MB window. */
        private const val MAX_SCENE = 1_500_000
        private val PACK = Regex("\"format\"\\s*:\\s*\"${AppPack.FORMAT}\"")

        fun isPack(text: String) = PACK.containsMatchIn(text)
        fun isMine(s: Scene) = !AppIds.isReadOnly(s.id) && !AppIds.isApp(s.id)

        /** A name people recognise, with a tail that keeps two of the same name apart. */
        fun fileName(name: String, id: String): String =
            (name.filter { it.isLetterOrDigit() || it in " -_" }.trim().take(40).trim().ifEmpty { "Glyph" }) + " " + "%08x".format(id.hashCode())

        const val FOLDER = "Documents/Glypher"

        /** Where the folder picker should open. */
        val START: Uri get() = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$FOLDER")
    }
}

/** A flat folder of files. */
private interface Shelf {
    val title: String
    fun list(): Set<String>
    fun read(name: String): String
    fun write(name: String, text: String)
    fun delete(name: String)
}

/** Documents/Glypher by path: allowed for files this install made itself. */
private class OwnShelf : Shelf {
    private val dir = File(Environment.getExternalStorageDirectory(), GlyphVault.FOLDER)
    override val title = GlyphVault.FOLDER
    override fun list() = dir.list().orEmpty().toSet()
    override fun read(name: String) = File(dir, name).readText()
    override fun write(name: String, text: String) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Can't make $dir")
        File(dir, name).writeText(text)
    }
    override fun delete(name: String) { File(dir, name).delete() }
}

/** A folder the user picked. */
private class TreeShelf(context: Context, private val tree: Uri) : Shelf {
    private val resolver = context.contentResolver
    private val root = DocumentsContract.getTreeDocumentId(tree)
    override val title = root.substringAfter(':').ifEmpty { "Storage" }

    private fun files(): Map<String, Uri> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        val out = HashMap<String, Uri>()
        val cursor = resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null) ?: throw IOException("The folder can't be read")
        cursor.use { while (it.moveToNext()) out[it.getString(1) ?: continue] = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0)) }
        return out
    }

    override fun list() = files().keys
    override fun read(name: String) = resolver.openInputStream(files()[name] ?: throw IOException("$name is gone"))?.use { it.readNBytes(GlyphVault.MAX_CHARS + 1).decodeToString() } ?: throw IOException("$name can't be read")
    override fun write(name: String, text: String) {
        val uri = files()[name] ?: DocumentsContract.createDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, root), "application/octet-stream", name) ?: throw IOException("$name can't be made")
        resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } ?: throw IOException("$name can't be written")
    }
    override fun delete(name: String) { files()[name]?.let { DocumentsContract.deleteDocument(resolver, it) } }
}
