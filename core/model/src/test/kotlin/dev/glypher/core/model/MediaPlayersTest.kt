package dev.glypher.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPlayersTest {
    @Test
    fun `music players light up, feeds don't, and the user's choice wins`() {
        assertTrue(MediaPlayers.allows("com.spotify.music", emptyMap()))
        assertTrue(MediaPlayers.allows("com.google.android.apps.youtube.music", emptyMap()))
        assertFalse(MediaPlayers.allows("com.google.android.youtube", emptyMap()))
        assertTrue(MediaPlayers.allows("com.google.android.youtube", mapOf("com.google.android.youtube" to true)))
        assertFalse(MediaPlayers.allows("com.spotify.music", mapOf("com.spotify.music" to false)))
        assertTrue(MediaPlayers.allows("some.player", emptyMap()))
        assertFalse(MediaPlayers.allows("some.player", mapOf(MediaPlayers.OTHERS to false)))
        assertTrue(MediaPlayers.allows("com.spotify.music", mapOf(MediaPlayers.OTHERS to false)))
    }
}
