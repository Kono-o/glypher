package dev.glypher.app.ui.people

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.NothingSwitch
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.Routes
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberConfirmDelete
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.theme.DotStyle
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.WhoRule
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** An app's name and icon, or just its package name when it has been uninstalled. */
internal class AppFace(val name: String, val icon: ImageBitmap?)

private val faces = ConcurrentHashMap<String, AppFace>()

private fun appFace(context: Context, id: String): AppFace = faces.getOrPut(id) {
    val pm = context.packageManager
    runCatching { pm.getApplicationInfo(id, 0).let { AppFace(it.loadLabel(pm).toString(), it.loadIcon(pm).toBitmap(96, 96).asImageBitmap()) } }
        .getOrElse { AppFace(id.substringAfterLast('.').replaceFirstChar(Char::uppercase), null) }
}

@Composable
internal fun rememberAppFace(id: String): AppFace? {
    val context = LocalContext.current
    return produceState(faces[id], id) { value = withContext(Dispatchers.IO) { appFace(context, id) } }.value
}

/** "Sam", "Sam and Alex", "Sam and 2 more". */
internal fun few(names: List<String>, link: String = "and"): String = when (names.size) {
    0 -> ""
    1 -> names[0]
    2 -> "${names[0]} $link ${names[1]}"
    else -> "${names[0]} and ${names.size - 1} more"
}

@Composable
internal fun ruleTitle(rule: WhoRule): String = rule.name.ifBlank {
    if (rule.names.isNotEmpty()) few(rule.names) else if (rule.apps.isNotEmpty()) few(rule.apps.map { rememberAppFace(it)?.name ?: "…" }) else rule.words.firstOrNull()?.let { "“$it”" } ?: "New rule"
}

/** Glyphs for particular people and apps: one card for each rule. */
@Composable
fun PeopleScreen(runtime: GlypherRuntime, nav: Navigator) {
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    val rules = profile?.who.orEmpty()
    val scenes = LocalScenes.current.associateBy { it.id }
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)
    val confirm = rememberConfirmDelete()
    Page("People & apps", nav::back, actions = { Pill("+ New", primary = true) { nav.go(Routes.who(java.util.UUID.randomUUID().toString())) } }) {
        item("about") {
            Text(
                "Give a friend, a group chat or an app its own glyph, for messages and for calls. It works in any app that sends notifications: WhatsApp, Discord, Instagram, Telegram and the rest. Hold a rule to delete it.",
                Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
        }
        if (profile != null) item("icons") {
            Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
                ToggleRow(groupShape(0, 1), "Show which app", "Its icon, after the animation", profile.appIcons) { on -> active.save(profile.copy(appIcons = on)) }
            }
        }
        if (profile != null && rules.isEmpty()) item("none") {
            Box(Modifier.padding(horizontal = 16.dp)) {
                Card {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf("animals.cat", "people.running", "faces.in-love", "symbols.heart-beat").mapNotNull { scenes["builtin.portrait.$it"] }
                            .forEach { ScenePreview(it, t, ctx, 62.dp) }
                    }
                    Text("NOBODY YET", Modifier.fillMaxWidth().padding(top = 18.dp), style = DotStyle, textAlign = TextAlign.Center)
                    Text("Start with the person you never want to miss.", Modifier.fillMaxWidth().padding(top = 4.dp), color = GlypherColors.Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(rules, key = { it.id }) { rule ->
            val title = ruleTitle(rule)
            Column(
                Modifier.animateItem().padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()
                    .press(RoundedCornerShape(28.dp), GlypherColors.Card, onLongClick = {
                        confirm(title, "Their messages and calls go back to the usual glyphs.") { profile?.let { p -> active.save(p.copy(who = p.who.filterNot { it.id == rule.id })) } }
                    }) { nav.go(Routes.who(rule.id)) }.padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ruleTitle(rule), Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleLarge, color = GlypherColors.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    NothingSwitch(rule.enabled, { on -> profile?.let { p -> active.save(p.copy(who = p.who.map { if (it.id == rule.id) it.copy(enabled = on) else it })) } })
                }
                if (rule.isReady) RuleSentence(rule, usualSignal(profile), if (rule.enabled) t else 0, ctx, MaterialTheme.typography.bodyLarge, Modifier.padding(top = 4.dp))
                else Text("Not finished: choose who and a glyph", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Red)
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOfNotNull(rule.messageSceneId ?: rule.signalSceneId, rule.callSceneId).distinct().forEach { ScenePreview(rule.shown(it, scenes), if (rule.enabled) t else 0, ctx, 56.dp) }
                    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(36.dp).background(GlypherColors.Outline))
                    Faces(rule)
                }
            }
        }
    }
}

/** App icons, then people as round initials. */
@Composable
private fun Faces(rule: WhoRule) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    val shown = 5
    val apps = rule.allApps
    apps.take(3).forEach { AppIcon(it, 34) }
    rule.names.take(shown - apps.take(3).size).forEach { Avatar(it, 34) }
    val more = apps.size + rule.names.size - minOf(3, apps.size) - minOf(rule.names.size, shown - minOf(3, apps.size))
    if (more > 0) Text("+$more", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
}

@Composable
internal fun AppIcon(id: String, size: Int) {
    val face = rememberAppFace(id)
    if (face?.icon != null) Image(face.icon, face.name, Modifier.size(size.dp)) else Initial(face?.name ?: " ", size)
}

@Composable
internal fun Initial(name: String, size: Int) = Box(Modifier.size(size.dp).background(GlypherColors.Outline, CircleShape), contentAlignment = Alignment.Center) {
    val first = name.trim().ifEmpty { " " }.let { String(Character.toChars(it.codePointAt(0))) }
    Text(first.uppercase(), style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
}

/** Bumped whenever a picture is saved, so faces on screen look again. */
internal var faceTick by androidx.compose.runtime.mutableIntStateOf(0)

/** Their picture: the one kept for them, else [photo] (e.g. from a notification), else their initial. */
@Composable
internal fun Avatar(name: String, size: Int, photo: android.graphics.Bitmap? = null) {
    val context = LocalContext.current
    val kept = produceState<ImageBitmap?>(null, name, faceTick) {
        value = withContext(Dispatchers.IO) { dev.glypher.engine.Faces.load(context, name)?.asImageBitmap() }
    }.value
    val picture = kept ?: photo?.asImageBitmap()
    if (picture != null) Image(picture, name, Modifier.size(size.dp).clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    else Initial(name, size)
}

/** Keeps a picture for [name] and refreshes the faces on screen. */
internal fun keepFace(context: Context, name: String, photo: android.graphics.Bitmap) {
    runCatching { dev.glypher.engine.Faces.save(context, name, photo) }.onSuccess { faceTick++ }
}
