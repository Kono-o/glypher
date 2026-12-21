package dev.glypher.app.ui.hub

import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.GlyphFile
import dev.glypher.core.model.GlyphFormatException
import dev.glypher.data.GlyphVault
import dev.glypher.data.Imported
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Lets the user pick `.glypher` files and adds what is in them. */
@Composable
fun rememberImport(runtime: GlypherRuntime): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch(Dispatchers.IO) {
            var sum = Imported(0, 0, 0)
            var problem: String? = null
            for (uri in uris) try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(GlyphVault.MAX_CHARS + 1) } ?: throw IOException("The file can't be opened")
                val one = runtime.vault.import(bytes.decodeToString())
                sum = Imported(sum.glyphs + one.glyphs, sum.projects + one.projects, sum.same + one.same)
            } catch (e: GlyphFormatException) { problem = e.message } catch (e: IOException) { problem = e.message }
            say(context, listOfNotNull(sum.words().takeIf { problem == null || sum.glyphs + sum.projects > 0 }, problem).joinToString(". "))
        }
    }
    return { open.launch(arrayOf("*/*")) }
}

/** Saves glyphs (all of the user's when [ids] is null) as one file, wherever they like. */
@Composable
fun rememberExport(runtime: GlypherRuntime): (ids: List<String>?, name: String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var which by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            say(context, try {
                val text = runtime.vault.export(which)
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } ?: throw IOException("The file can't be written")
                "Saved"
            } catch (e: IOException) { e.message ?: "That didn't work" })
        }
    }
    return { ids, name -> which = ids?.let(::ArrayList); save.launch("$name.${GlyphFile.EXTENSION}") }
}

private suspend fun say(context: android.content.Context, text: String) = withContext(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }

private fun count(n: Int, what: String) = "$n $what${if (n == 1) "" else "s"}"

private fun Imported.words() = listOfNotNull(
    count(glyphs, "glyph").takeIf { glyphs > 0 }, count(projects, "project").takeIf { projects > 0 },
).joinToString(" and ").let { if (it.isEmpty()) if (same > 0) "You have ${if (same == 1) "it" else "them"} already" else "Nothing to add there" else "$it added" }

/** Where the user's glyphs are kept, how many, and what can be done with them. */
@Composable
fun FilesScreen(runtime: GlypherRuntime, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val v by runtime.vault.state.collectAsStateWithLifecycle()
    val import = rememberImport(runtime)
    val export = rememberExport(runtime)
    var wiping by remember { mutableStateOf(false) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            say(context, try { runtime.vault.adopt(uri).words() } catch (e: Exception) { "Android won't let Glypher use that folder" })
        }
    }
    val nothing = v.glyphs + v.projects == 0
    if (wiping) AlertDialog(
        onDismissRequest = { wiping = false },
        title = { Text("Delete everything you made?") },
        text = { Text("${listOfNotNull(count(v.glyphs, "glyph").takeIf { v.glyphs > 0 }, count(v.projects, "project").takeIf { v.projects > 0 }).joinToString(" and ")}, in Glypher and in ${v.folder}. Events that use them go back to a built-in glyph. This can't be undone.") },
        confirmButton = { Pill("Delete all", primary = true) { wiping = false; scope.launch { runtime.vault.wipe(); say(context, "Deleted") } } },
        dismissButton = { Pill("Cancel") { wiping = false } },
    )
    Page("Your glyphs", nav::back) {
        item("about") { Muted("Everything you make is also saved as files in a folder of yours, so it's still there if you uninstall Glypher.") }
        item("stats") {
            Card(Modifier.padding(horizontal = 16.dp)) {
                Text(if (nothing) "NOTHING YET" else listOfNotNull(count(v.glyphs, "glyph"), count(v.projects, "project").takeIf { v.projects > 0 }).joinToString("  ·  ").uppercase(), style = DotStyle, color = GlypherColors.White)
                Stat("Folder", v.folder)
                if (!nothing) {
                    Stat("Layers", "${v.layers}")
                    Stat("Size", Formatter.formatShortFileSize(context, v.bytes))
                    v.savedAt?.let { Stat("Saved", DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()) }
                }
                v.problem?.let { Text(it, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Red) }
            }
        }
        item("move") {
            SectionHeader("In and out")
            Group(listOfNotNull<@Composable (Shape) -> Unit>(
                { s -> NavRow(s, "Import", "Add glyphs or projects from .glypher files") { import() } },
                if (v.glyphs == 0) null else { s -> NavRow(s, "Export all glyphs", "One .glypher file, to share or keep. A single glyph: see its arrow in Studio") { export(null, "My glyphs") } },
            ))
        }
        item("folder") {
            SectionHeader("Folder")
            Group(listOf<@Composable (Shape) -> Unit>(
                { s -> NavRow(s, "Bring back glyphs", "Had Glypher before? Choose its folder, usually ${GlyphVault.FOLDER}, and allow it") { folder.launch(GlyphVault.START) } },
                { s -> NavRow(s, "Use another folder", "What is in it is added, and new glyphs are saved there") { folder.launch(null) } },
            ))
        }
        if (!nothing) item("wipe") {
            SectionHeader("Start over")
            Group(listOf { s: Shape -> NavRow(s, "Delete everything you made", "Your glyphs and projects, here and in the folder. Events and settings stay") { wiping = true } })
        }
    }
}

@Composable
private fun Stat(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
    Text(label, Modifier.weight(0.35f), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
    Text(value, Modifier.weight(0.65f), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.White)
}
