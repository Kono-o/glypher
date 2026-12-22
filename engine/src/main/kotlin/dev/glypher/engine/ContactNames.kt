package dev.glypher.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import dev.glypher.core.model.Profile
import dev.glypher.data.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps names picked from contacts current: rename someone in your contacts (WhatsApp and most messengers
 * show the contact's name) and their People & apps rules follow, so they don't need adding again. Only
 * names that came from the contact picker are followed, and only with permission to read contacts.
 */
internal class ContactNames(private val context: Context, private val scope: CoroutineScope, private val library: LibraryRepository) {
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refresh() }
    }

    private val allowed get() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun start() {
        if (!allowed) return
        safely("watch contacts") { context.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer) }
        refresh()
    }

    fun refresh() {
        if (!allowed) return
        scope.launch {
            safely("contact names") {
                library.profiles.first().forEachIndexed { position, profile ->
                    val updated = renamed(profile)
                    if (updated != profile) library.saveProfile(updated, position)
                }
            }
        }
    }

    private fun renamed(profile: Profile): Profile = profile.copy(
        who = profile.who.map { rule ->
            rule.contacts.entries.fold(rule) { r, (old, key) ->
                val now = nameOf(key)
                if (now == null || now == old) r else {
                    Faces.rename(context, old, now)
                    r.renamed(old, now)
                }
            }
        },
    )

    private fun nameOf(lookupKey: String): String? = runCatching {
        val uri = android.net.Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, lookupKey)
        context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}
