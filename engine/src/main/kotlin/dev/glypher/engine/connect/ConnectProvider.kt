package dev.glypher.engine.connect

import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import dev.glypher.core.rules.AppReply
import dev.glypher.engine.GlypherRuntime

/**
 * The door other apps knock on. Everything goes through [call]: the system tells us who is calling
 * (so nobody can speak for another app), Glypher is started if it wasn't running, and there is an
 * answer. See the guide's "Without the library" page for the wire format; it is a public promise.
 */
class ConnectProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = callingPackage ?: return reply(AppReply.DENIED)
        val runtime = GlypherRuntime.get(requireNotNull(context))
        val link = runtime.apps
        val refused = link.refusal(app)
        when (method) {
            "hello" -> return reply(refused ?: AppReply.OK).apply {
                putInt("protocol", PROTOCOL)
                putBoolean("live", runtime.toyBound.value)
            }
            // Pages the user acts on. Made here, so the page knows for certain which app sent them.
            "ask" -> return if (refused == AppReply.NO_PACK) reply(refused) else page(app, "ask", null)
            "open", "edit", "create" -> {
                if (refused != null) return reply(refused)
                if (method != "open" && runtime.packs[app]?.whole?.event(arg.orEmpty()) == null) return reply(AppReply.UNKNOWN_EVENT)
                return page(app, method, arg)
            }
        }
        if (refused != null) return reply(refused)
        val values = extras?.getBundle("values")?.let { b -> b.keySet().take(64).associateWith { b.getString(it).orEmpty() } }.orEmpty()
        return reply(
            when (method) {
                "moment" -> link.desk.moment(app, arg.orEmpty(), values)
                "start" -> link.desk.start(app, arg.orEmpty(), values)
                "update" -> link.desk.update(app, values)
                "stop" -> link.desk.stop(app, arg)
                "glyph" -> link.make(app, extras?.getString("glyph").orEmpty())
                else -> AppReply.UNKNOWN_CALL
            },
        )
    }

    private fun reply(r: AppReply) = Bundle().apply { putString("reply", r.code) }

    private fun page(app: String, what: String, event: String?) = reply(AppReply.OK).apply {
        val intent = Intent(PAGE).setPackage(requireNotNull(context).packageName)
            .setData(Uri.Builder().scheme("glypher").authority(what).appendPath(app).apply { event?.let(::appendPath) }.build())
        putParcelable("page", PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        const val PROTOCOL = 1
        /** The app's own activity for these pages; not exported, only reached through the PendingIntents made here. */
        const val PAGE = "dev.glypher.connect.PAGE"
    }
}
