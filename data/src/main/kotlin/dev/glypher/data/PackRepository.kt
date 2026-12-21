package dev.glypher.data

import android.util.AtomicFile
import dev.glypher.core.model.ConnectedApp
import dev.glypher.core.model.GlyphJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** One JSON file per connected app in [dir]. Small and few, so all of them are kept in memory. */
class PackRepository(private val dir: File) {
    private val _apps = MutableStateFlow(readAll())
    val apps: StateFlow<Map<String, ConnectedApp>> = _apps.asStateFlow()

    /** Told when an app or project is removed. */
    var onRemoved: (String) -> Unit = {}

    operator fun get(owner: String): ConnectedApp? = _apps.value[owner]

    @Synchronized
    fun put(app: ConnectedApp) {
        if (_apps.value[app.owner] == app) return
        dir.mkdirs()
        val file = AtomicFile(fileOf(app.owner))
        val out = file.startWrite()
        try {
            out.write(GlyphJson.json.encodeToString(ConnectedApp.serializer(), app).toByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out)
            throw e
        }
        _apps.value += app.owner to app
    }

    @Synchronized
    fun edit(owner: String, f: (ConnectedApp) -> ConnectedApp): ConnectedApp? = _apps.value[owner]?.let(f)?.also(::put)

    @Synchronized
    fun remove(owner: String) {
        AtomicFile(fileOf(owner)).delete()
        _apps.value -= owner
        onRemoved(owner)
    }

    private fun fileOf(owner: String): File {
        require(owner.matches(Regex("[A-Za-z0-9_.]+")) && ".." !in owner) { "Not an owner: $owner" }
        return File(dir, "$owner.json")
    }

    private fun readAll(): Map<String, ConnectedApp> = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
        .mapNotNull { f -> runCatching { GlyphJson.json.decodeFromString(ConnectedApp.serializer(), AtomicFile(f).readFully().decodeToString()) }.getOrNull() }
        .associateBy { it.owner }
}
