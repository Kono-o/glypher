package dev.glypher.core.model

/**
 * Which apps count as "music playing". Music players light it up; video and social apps, whose sound
 * is usually a clip in a feed, don't. The user's own choices win over these lists.
 */
object MediaPlayers {
    /** Key in the user's choices for every app on neither list. */
    const val OTHERS = "*"

    val ALLOWED: List<String> = listOf(
        "com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.amazon.mp3",
        "deezer.android.app", "com.aspiro.tidal", "com.soundcloud.android", "com.jio.media.jiobeats", "com.gaana",
        "com.bsbportal.music", "com.shazam.android", "com.maxmpz.audioplayer", "com.google.android.apps.podcasts",
        "au.com.shiftyjelly.pocketcasts", "com.audible.application", "com.pandora.android", "com.qobuz.music",
        "com.anghami", "com.musicolet", "in.krosbits.musicolet", "org.videolan.vlc", "com.nothing.music",
    )

    val BLOCKED: List<String> = listOf(
        "com.google.android.youtube", "app.revanced.android.youtube", "com.instagram.android", "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill", "com.facebook.katana", "com.snapchat.android", "com.twitter.android",
        "com.reddit.frontpage", "com.whatsapp", "org.telegram.messenger", "com.discord", "com.netflix.mediaclient",
        "com.amazon.avod.thirdpartyclient", "in.startv.hotstar", "com.jio.jioplay.tv", "tv.twitch.android.app",
        "com.android.chrome", "org.mozilla.firefox", "com.brave.browser", "com.google.android.apps.photos",
        "com.google.android.gm", "com.linkedin.android", "com.pinterest",
    )

    /** Does music from [app] light up the music glyph? Apps not chosen and on neither list follow [OTHERS]. */
    fun allows(app: String, choices: Map<String, Boolean>): Boolean =
        choices[app] ?: when (app) {
            in ALLOWED -> true
            in BLOCKED -> false
            else -> choices[OTHERS] ?: true
        }
}
