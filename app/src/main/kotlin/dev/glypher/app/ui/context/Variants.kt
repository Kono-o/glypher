package dev.glypher.app.ui.context

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.GlyphEvent
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.RowSurface
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SearchField
import dev.glypher.app.ui.TrashIcon
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.studio.Field
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.LookVariant
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class InstalledApp(val id: String, val name: String, val icon: ImageBitmap)

private val appPictures = java.util.concurrent.ConcurrentHashMap<String, androidx.compose.ui.graphics.ImageBitmap>()

internal fun installedApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    // An app's path changes when it is updated, so a stale icon is never reused.
    fun picture(info: android.content.pm.ResolveInfo) = appPictures.getOrPut(info.activityInfo.applicationInfo.sourceDir + info.activityInfo.packageName) { info.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .distinctBy { it.activityInfo.packageName }.filter { it.activityInfo.packageName != context.packageName }
        .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString(), picture(it)) }
        .sortedBy { it.name.lowercase() }
}

/** Glyphs for particular apps and people. The first match wins, people before apps. */
@Composable
internal fun VariantsPanel(runtime: GlypherRuntime, event: GlyphEvent, variants: List<LookVariant>, save: (List<LookVariant>) -> Unit) {
    val scenes = LocalScenes.current.associateBy { it.id }
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    var pickingApp by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    /** The app or person whose glyph is being chosen. */
    var choosing by remember { mutableStateOf<LookVariant?>(null) }

    fun put(v: LookVariant) = save(variants.filterNot { it.match == v.match && it.value.equals(v.value, ignoreCase = true) } + v)

    Text(
        when {
            event.knowsApp && event.knowsPerson -> "Give an app or a person a glyph of their own. People win over apps; everyone else gets the usual glyph."
            event.knowsPerson -> "Give someone a glyph of their own. Everyone else gets the usual glyph."
            else -> "Give an app a glyph of its own. Everything else gets the usual glyph."
        },
        Modifier.padding(horizontal = 24.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
    )
    if (variants.isNotEmpty()) Group(
        variants.map { v ->
            { shape: Shape ->
                RowSurface(shape, onClick = { choosing = v }, minHeight = 84.dp) {
                    ScenePreview(scenes[v.sceneId], t, ctx, 56.dp)
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(v.label, style = MaterialTheme.typography.titleMedium, color = GlypherColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (v.match == LookVariant.Match.PERSON) "Person · " else "App · ") + (scenes[v.sceneId]?.name ?: "Show nothing"),
                            style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconTap(if (v.sceneId == null) "Show ${v.label} again" else "Show nothing for ${v.label}", { if (v.sceneId == null) choosing = v else put(v.copy(sceneId = null)) }) {
                        Text(if (v.sceneId == null) "Muted" else "Mute", style = MaterialTheme.typography.labelMedium, color = if (v.sceneId == null) GlypherColors.Red else GlypherColors.Muted)
                    }
                    IconTap("Remove ${v.label}", { save(variants - v) }) { TrashIcon() }
                }
            }
        },
        Modifier.padding(vertical = 8.dp),
    )
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (event.knowsApp) Pill("+ App", primary = true) { pickingApp = true }
        if (event.knowsPerson) Pill("+ Person", primary = true) { naming = true }
    }

    if (pickingApp) AppPickerDialog({ pickingApp = false }) { app ->
        pickingApp = false
        choosing = LookVariant(LookVariant.Match.APP, app.id, app.name, null)
    }
    if (naming) PersonDialog({ naming = false }) { name ->
        naming = false
        choosing = LookVariant(LookVariant.Match.PERSON, name, name, null)
    }
    choosing?.let { v ->
        PicturePickerDialog(runtime, "Glyph for ${v.label}", event.category, event.tag, v.sceneId, { choosing = null }) { scene ->
            put(v.copy(sceneId = scene?.id))
            choosing = null
        }
    }
}

@Composable
internal fun AppPickerDialog(onClose: () -> Unit, onPick: (InstalledApp) -> Unit) = FullDialog(onClose) {
    val context = LocalContext.current
    val apps by produceState(emptyList<InstalledApp>()) { value = withContext(Dispatchers.IO) { installedApps(context) } }
    var query by remember { mutableStateOf("") }
    val shown = apps.filter { it.name.contains(query.trim(), true) || it.id.contains(query.trim(), true) }
    Page("Choose an app", onClose, pinned = { Box(Modifier.padding(bottom = 12.dp)) { SearchField("Search apps", query) { query = it } } }) {
        if (shown.isEmpty()) item("none") { Text(if (apps.isEmpty()) "Finding your apps…" else "No app called that.", Modifier.padding(24.dp), color = GlypherColors.Muted) }
        itemsIndexed(shown, key = { _, a -> a.id }) { i, app ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                NavRow(groupShape(i, shown.size), app.name, leading = { Image(app.icon, null, Modifier.size(40.dp)) }) { onPick(app) }
            }
        }
    }
}

/** Contacts are picked in Android's own picker, so Glypher never needs access to them. */
@Composable
private fun PersonDialog(onClose: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    val contacts = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { name = it } }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Who?") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                Field("Name", name) { name = it }
                Pill("From contacts", fill = GlypherColors.Outline) { runCatching { contacts.launch(null) } }
            }
        },
        confirmButton = { Pill("Choose glyph", primary = true) { if (name.isNotBlank()) onPick(name.trim()) } },
        dismissButton = { Pill("Cancel", onClick = onClose) },
    )
}
