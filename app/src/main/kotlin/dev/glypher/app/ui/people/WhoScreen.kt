package dev.glypher.app.ui.people

import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.glypher.app.ui.Card
import dev.glypher.app.ui.Group
import dev.glypher.app.ui.IconTap
import dev.glypher.app.ui.LocalScenes
import dev.glypher.app.ui.NavRow
import dev.glypher.app.ui.Navigator
import dev.glypher.app.ui.Page
import dev.glypher.app.ui.Pill
import dev.glypher.app.ui.RadioRow
import dev.glypher.app.ui.RowSurface
import dev.glypher.app.ui.ScenePreview
import dev.glypher.app.ui.SearchField
import dev.glypher.app.ui.SectionHeader
import dev.glypher.app.ui.ToggleRow
import dev.glypher.app.ui.TrashIcon
import dev.glypher.app.ui.context.FullDialog
import dev.glypher.app.ui.context.InstalledApp
import dev.glypher.app.ui.context.PicturePickerDialog
import dev.glypher.app.ui.context.installedApps
import dev.glypher.app.ui.groupShape
import dev.glypher.app.ui.press
import dev.glypher.app.ui.rememberActiveProfile
import dev.glypher.app.ui.rememberConfirmDelete
import dev.glypher.app.ui.rememberPreviewContext
import dev.glypher.app.ui.rememberPreviewTime
import dev.glypher.app.ui.studio.Field
import dev.glypher.app.ui.theme.GlypherColors
import dev.glypher.core.model.ContextKey
import dev.glypher.core.model.EventKey
import dev.glypher.core.model.OnEvent
import dev.glypher.core.model.Scene
import dev.glypher.core.model.SceneCategory
import dev.glypher.core.model.WhoRule
import dev.glypher.core.rules.ContextEvent
import dev.glypher.engine.GlypherRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Asking { PEOPLE, APPS, WORDS, NAME, SIGNAL, MESSAGE, CALL }

/** Apps people talk in, offered first. */
private val CHAT_APPS = listOf(
    "com.whatsapp", "com.whatsapp.w4b", "com.instagram.android", "com.discord", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.facebook.orca",
    "com.snapchat.android", "com.google.android.apps.messaging", "com.google.android.gm", "com.Slack", "com.microsoft.teams", "com.twitter.android", "com.reddit.frontpage",
    "com.google.android.apps.tachyon", "jp.naver.line.android", "com.viber.voip", "com.tencent.mm", "com.skype.raider", "us.zoom.videomeetings", "com.nothing.dialer", "com.google.android.dialer",
)

/** One rule: who, where, about what, and the glyphs for it. Nothing is stored until something is chosen. */
@Composable
fun WhoScreen(runtime: GlypherRuntime, id: String, nav: Navigator) {
    val active = rememberActiveProfile(runtime)
    val profile = active.profile
    if (profile == null) { Page("", nav::back) {}; return }
    var rule by remember(id) { mutableStateOf(profile.who.firstOrNull { it.id == id } ?: WhoRule(id)) }
    var asking by remember { mutableStateOf<Asking?>(null) }
    val settings by runtime.settings.settings.collectAsStateWithLifecycle(dev.glypher.data.GlypherSettings())
    val scenes = LocalScenes.current.associateBy { it.id }
    val t = rememberPreviewTime()
    val ctx = rememberPreviewContext(runtime)

    fun change(next: WhoRule) {
        rule = next
        active.save(profile.copy(who = if (profile.who.any { it.id == id }) profile.who.map { if (it.id == id) next else it } else profile.who + next))
    }

    val confirm = rememberConfirmDelete()
    val saved = profile.who.any { it.id == id }
    val title = ruleTitle(rule)
    fun deleteRule() = confirm(title, "Their messages and calls go back to the usual glyphs.") {
        active.save(profile.copy(who = profile.who.filterNot { it.id == id })); nav.back()
    }
    Page(title, nav::back, actions = { if (saved) IconTap("Delete $title", ::deleteRule) { TrashIcon() } }) {
        item("sentence") {
            Box(Modifier.padding(horizontal = 16.dp)) {
                Card {
                    if (rule.names.isEmpty() && rule.apps.isEmpty() && rule.words.isEmpty()) Text(sentence(rule), style = MaterialTheme.typography.headlineSmall, color = GlypherColors.White)
                    else RuleSentence(rule, usualSignal(profile), t, ctx, MaterialTheme.typography.headlineSmall)
                    // What their message plays: the notification animation, then their picture.
                    val usual = profile.rules.firstOrNull { it.trigger == OnEvent(EventKey.NOTIFICATION) && !it.id.startsWith(WhoRule.PREFIX) }?.action?.sceneId
                    Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlyphSlot("Notification", rule.shown(rule.signalSceneId ?: usual, scenes), rule.signalSceneId == null, "Usual", t, ctx, Modifier.weight(1f)) { asking = Asking.SIGNAL }
                        GlyphSlot("Then", rule.shown(rule.messageSceneId, scenes), rule.messageSceneId == null, "No picture", t, ctx, Modifier.weight(1f)) { asking = Asking.MESSAGE }
                        GlyphSlot("Calls", rule.shown(rule.callSceneId, scenes), rule.callSceneId == null, "Usual", t, ctx, Modifier.weight(1f)) { asking = Asking.CALL }
                    }
                }
            }
        }
        item("who") {
            SectionHeader("When it's from")
            val apps = rule.apps.map { rememberAppFace(it)?.name ?: "…" }
            Group(
                listOf(
                    { s -> NavRow(s, "People", rule.names.joinToString(", ").ifEmpty { "Anyone" } + if (rule.nameApps.isNotEmpty()) " · some only in certain apps" else "") { asking = Asking.PEOPLE } },
                    { s -> NavRow(s, "Apps", apps.joinToString(", ").ifEmpty { "Any app" }) { asking = Asking.APPS } },
                    { s -> NavRow(s, "Words", rule.words.joinToString(", ").ifEmpty { "Anything. Messages only" }) { asking = Asking.WORDS } },
                ),
            )
        }
        item("more") {
            SectionHeader("Rule")
            Group(
                listOf(
                    { s -> ToggleRow(s, "Linger until seen", "Keep the picture up until the notification is gone", rule.stay, enabled = rule.messageSceneId != null) { change(rule.copy(stay = it)) } },
                    { s -> NavRow(s, "Name", rule.name.ifBlank { "Named after who it's for" }) { asking = Asking.NAME } },
                ),
            )
            SectionHeader("Coming in")
            dev.glypher.app.ui.TransitionPicker(rule.transition, t, ctx, settings.transitionMs.toLong(), includeDefault = true, defaultKind = dev.glypher.core.model.Transition.FADE, to = scenes[rule.signalSceneId ?: usualSignal(profile)], autoLabel = "Usual") { change(rule.copy(transition = it)) }
            if (rule.messageSceneId != null) {
                SectionHeader("Notification to picture")
                dev.glypher.app.ui.TransitionPicker(rule.handover, t, ctx, settings.transitionMs.toLong(), includeDefault = true, defaultKind = dev.glypher.core.model.Transition.FADE, from = scenes[rule.signalSceneId ?: usualSignal(profile)], to = scenes[rule.messageSceneId], autoLabel = "Usual") { change(rule.copy(handover = it)) }
            }
            TryIt(runtime, rule)
            if (saved) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { Pill("Delete rule", onClick = ::deleteRule) }
        }
    }

    val close = { asking = null }
    when (asking) {
        Asking.PEOPLE -> PeopleDialog(runtime, rule, close, ::change)
        Asking.APPS -> AppsDialog(rule.apps, close) { change(rule.copy(apps = it)) }
        Asking.WORDS -> TextDialog("Words", "Only messages with one of these in them, separated by commas.", rule.words.joinToString(", "), close) { text ->
            change(rule.copy(words = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }))
        }
        Asking.NAME -> TextDialog("Rule name", "", rule.name, close) { change(rule.copy(name = it.trim())) }
        Asking.SIGNAL -> PicturePickerDialog(runtime, "Their notification", SceneCategory.NOTIFICATION, "signal", rule.signalSceneId, close, "Usual", animations = true) { change(rule.copy(signalSceneId = it?.id)); close() }
        Asking.MESSAGE -> PicturePickerDialog(runtime, "Then their picture", SceneCategory.NOTIFICATION, "signal", rule.messageSceneId, close, "None") { change(rule.copy(messageSceneId = it?.id)); close() }
        Asking.CALL -> PicturePickerDialog(runtime, "When they call", SceneCategory.CALL, "signal", rule.callSceneId, close, "Usual") { change(rule.copy(callSceneId = it?.id)); close() }
        null -> Unit
    }
}

@Composable
private fun sentence(rule: WhoRule): String {
    val apps = rule.apps.map { rememberAppFace(it)?.name ?: "…" }
    val who = if (rule.names.isEmpty()) "anyone" else few(rule.names, "or")
    val where = if (apps.isEmpty()) "" else " in ${few(apps, "or")}"
    val about = if (rule.words.isEmpty()) "" else " mentioning ${few(rule.words.map { "“$it”" }, "or")}"
    return when {
        rule.names.isEmpty() && apps.isEmpty() && rule.words.isEmpty() -> "Choose people or apps, then a glyph for them."
        rule.messageSceneId == null && rule.signalSceneId == null && rule.callSceneId == null -> "When $who writes or calls$where$about… choose a glyph."
        rule.callSceneId == null -> "When $who sends a message$where$about, this lights up."
        rule.messageSceneId == null && rule.signalSceneId == null -> "When $who calls$where, this lights up."
        else -> "When $who sends a message$where$about, or calls, these light up."
    }
}

@Composable
private fun GlyphSlot(label: String, scene: Scene?, inherited: Boolean, none: String, t: Long, ctx: dev.glypher.core.render.RenderContext, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.press(RoundedCornerShape(24.dp), GlypherColors.Outline, onClick = onClick).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(label, style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
    ScenePreview(scene, t, ctx, 78.dp, Modifier.padding(vertical = 10.dp))
    Text(if (inherited) none else scene?.name ?: none, style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

/** Plays the rule as if it had just happened, on the matrix and on Home. */
@Composable
private fun TryIt(runtime: GlypherRuntime, rule: WhoRule) {
    val scope = rememberCoroutineScope()
    if (!rule.isReady || !rule.enabled) return
    Row(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rule.messageSceneId != null || rule.signalSceneId != null) Pill("Try a message", primary = true) { runtime.scope.launch { runtime.pretendMessage(rule); delay(TRY_MS); runtime.hub.dismiss(TRY_KEY) } }
        if (rule.callSceneId != null && (rule.apps.isNotEmpty() || rule.names.isNotEmpty())) Pill("Try a call", primary = rule.messageSceneId == null && rule.signalSceneId == null) {
            scope.launch {
                try {
                    runtime.hub.simulate(ContextKey.CALL_RINGING, true, rule.callValues())
                    delay(TRY_MS)
                } finally {
                    runtime.hub.simulate(ContextKey.CALL_RINGING, null)
                }
            }
        }
    }
}

private const val TRY_KEY = "glypher.try"
private const val TRY_MS = 8_000L

internal fun GlypherRuntime.pretendMessage(rule: WhoRule) = hub.emitNow { now ->
    ContextEvent(
        EventKey.NOTIFICATION, now, sourcePackage = rule.nameApps[rule.names.firstOrNull()]?.firstOrNull() ?: rule.apps.firstOrNull() ?: "simulator", dismissKey = TRY_KEY,
        attributes = mapOf(ContextEvent.PERSON to (rule.names.firstOrNull() ?: "Sam"), ContextEvent.CHAT to rule.names.firstOrNull().orEmpty(), ContextEvent.TEXT to rule.words.firstOrNull().orEmpty()),
    )
}

internal fun WhoRule.callValues() = mapOf("call.name" to (names.firstOrNull() ?: "Sam"), "call.app" to (nameApps[names.firstOrNull()]?.firstOrNull() ?: apps.firstOrNull()).orEmpty())

@Composable
private fun TextDialog(title: String, hint: String, start: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (hint.isNotEmpty()) Text(hint, color = GlypherColors.Muted, style = MaterialTheme.typography.bodyMedium)
                Field(title, text) { text = it }
            }
        },
        confirmButton = { Pill("Done", primary = true) { onDone(text); onClose() } },
        dismissButton = { Pill("Cancel", onClick = onClose) },
    )
}

@Composable
private fun AppsDialog(chosen: List<String>, onClose: () -> Unit, change: (List<String>) -> Unit) = FullDialog(onClose) {
    val context = LocalContext.current
    val apps by produceState(emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) { installedApps(context) }.sortedBy { a -> (if (a.id in chosen) -1 else CHAT_APPS.indexOf(a.id).takeIf { it >= 0 } ?: CHAT_APPS.size) }
    }
    var query by remember { mutableStateOf("") }
    val shown = apps.filter { it.name.contains(query.trim(), true) || it.id.contains(query.trim(), true) }
    Page("Apps", onClose, actions = { Pill("Done", primary = true, onClick = onClose) }, pinned = { Box(Modifier.padding(bottom = 12.dp)) { SearchField("Search apps", query) { query = it } } }) {
        itemsIndexed(shown, key = { _, a -> a.id }) { i, app ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                val on = app.id in chosen
                RadioRow(groupShape(i, shown.size), app.name, null, on, { Image(app.icon, null, Modifier.size(40.dp)) }, multi = true) { change(if (on) chosen - app.id else chosen + app.id) }
            }
        }
    }
}

/**
 * One person under all their names: type one, take one from contacts, or pick somebody who wrote lately.
 * Each name can be tied to the apps it is used in ("lonely mc" on Discord); someone picked from a
 * notification is tied to that app straight away.
 */
@Composable
private fun PeopleDialog(runtime: GlypherRuntime, rule: WhoRule, onClose: () -> Unit, change: (WhoRule) -> Unit) = FullDialog(onClose) {
    val context = LocalContext.current
    val seen by runtime.hub.senders.collectAsStateWithLifecycle()
    var typed by remember { mutableStateOf("") }
    var tying by remember { mutableStateOf<String?>(null) }
    val names = rule.names
    fun add(name: String, photo: android.graphics.Bitmap? = null, app: String? = null, contact: String? = null) {
        val n = name.trim().takeIf { it.isNotEmpty() } ?: return
        val existing = names.firstOrNull { it.equals(n, true) }
        photo?.let { keepFace(context, existing ?: n, it) }
        if (existing == null) change(rule.copy(names = names + n, nameApps = if (app != null) rule.nameApps + (n to listOf(app)) else rule.nameApps, contacts = if (contact != null) rule.contacts + (n to contact) else rule.contacts))
        else if (contact != null) change(rule.copy(contacts = rule.contacts + (existing to contact)))
        if (existing != null && app != null && rule.nameApps[existing]?.isNotEmpty() == true) change(rule.copy(nameApps = rule.nameApps + (existing to (rule.nameApps.getValue(existing) + app).distinct())))
    }
    fun remove(name: String) = change(rule.copy(names = names - name, nameApps = rule.nameApps - name, contacts = rule.contacts - name))
    // Reading contacts lets a renamed contact carry over; without it, picked names just stay as they are.
    val follow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) runtime.followContacts() }
    val contacts = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val (name, key) = context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.LOOKUP_KEY), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) to c.getString(1) else null } ?: (null to null)
            // The picker lets us read this one contact, photo included; nothing else in the address book.
            val photo = runCatching { ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, uri, false)?.use(android.graphics.BitmapFactory::decodeStream) }.getOrNull()
            name?.let { add(it, photo, contact = key) }
            if (key != null && context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) runCatching { follow.launch(android.Manifest.permission.READ_CONTACTS) }
        }
    }
    val lately = seen.filter { s -> names.none { it.equals(s.name, true) && rule.nameApps[it].let { a -> a == null || s.app in a } } }.distinctBy { it.name.lowercase() to it.app }
    Page("People", onClose, actions = { Pill("Done", primary = true) { add(typed); onClose() } }) {
        item("add") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Field("Name, username or chat", typed) { typed = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Add", primary = typed.isNotBlank()) { add(typed); typed = "" }
                    Pill("From contacts") { runCatching { contacts.launch(null) } }
                }
            }
        }
        if (names.isNotEmpty()) item("chosen") {
            SectionHeader("Names")
            Group(names.map { name ->
                { shape ->
                    val only = rule.nameApps[name].orEmpty()
                    RowSurface(shape, onClick = { tying = name }, minHeight = 68.dp) {
                        Avatar(name, 40)
                        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium, color = GlypherColors.White)
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (only.isEmpty()) Text(if (rule.apps.isEmpty()) "Any app" else "In the rule's apps", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted)
                                else { Text("Only in", style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted); only.forEach { AppIcon(it, 20) } }
                            }
                        }
                        IconTap("Remove $name", { remove(name) }) { TrashIcon() }
                    }
                }
            })
        }
        item("lately.title") {
            SectionHeader("Wrote or called lately")
            if (lately.isEmpty()) Text(
                "Nobody since Glypher started. Names show up here as messages come in.",
                Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
        }
        itemsIndexed(lately, key = { _, s -> s.app + "/" + s.name }) { i, s ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 1.5.dp)) {
                NavRow(groupShape(i, lately.size), s.name, rememberAppFace(s.app)?.name, trailing = "Add", leading = {
                    Box {
                        Avatar(s.name, 40, s.photo)
                        Box(Modifier.align(Alignment.BottomEnd)) { AppIcon(s.app, 18) }
                    }
                }) { add(s.name, s.photo, s.app) }
            }
        }
    }
    tying?.let { name ->
        NameAppsDialog(name, rule.nameApps[name].orEmpty(), (rule.allApps + CHAT_APPS).distinct(), { tying = null }) { apps ->
            change(rule.copy(nameApps = if (apps.isEmpty()) rule.nameApps - name else rule.nameApps + (name to apps)))
        }
    }
}

/** Which apps one name counts in. None ticked = the rule's apps (or any). */
@Composable
private fun NameAppsDialog(name: String, chosen: List<String>, offered: List<String>, onClose: () -> Unit, change: (List<String>) -> Unit) = FullDialog(onClose) {
    val context = LocalContext.current
    val installed by produceState(emptyList<InstalledApp>()) { value = withContext(Dispatchers.IO) { installedApps(context) } }
    val list = installed.filter { it.id in offered || it.id in chosen }.sortedBy { a -> if (a.id in chosen) -1 else offered.indexOf(a.id) }
    Page("Where is it “$name”?", onClose, actions = { Pill("Done", primary = true, onClick = onClose) }) {
        item("about") {
            Text(
                "Tick the apps where they go by this name. Tick none and it counts wherever the rule listens.",
                Modifier.padding(horizontal = 24.dp).padding(bottom = 10.dp), style = MaterialTheme.typography.bodyMedium, color = GlypherColors.Muted,
            )
        }
        itemsIndexed(list, key = { _, a -> a.id }) { i, app ->
            Box(Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                val on = app.id in chosen
                RadioRow(groupShape(i, list.size), app.name, null, on, { Image(app.icon, null, Modifier.size(40.dp)) }, multi = true) { change(if (on) chosen - app.id else chosen + app.id) }
            }
        }
    }
}
