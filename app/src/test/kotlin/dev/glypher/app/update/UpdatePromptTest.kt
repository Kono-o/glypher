package dev.glypher.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePromptTest {
    private val installed = Version(0, 0, 2)
    private val next = Release(Version(0, 0, 3), "- Faster previews", "https://example.com/app.apk", 4000, null)

    @Test
    fun `only automatic checks prompt and preserve the changelog`() {
        assertEquals(UpdateState.Available(next, prompt = true), Updater.releaseResult(installed, next, automatic = true))
        assertEquals(UpdateState.Available(next, prompt = false), Updater.releaseResult(installed, next, automatic = false))
    }

    @Test
    fun `no prompt for missing current or older releases`() {
        for (release in listOf(null, next.copy(version = installed), next.copy(version = Version(0, 0, 1)))) {
            assertEquals(UpdateState.Latest, Updater.releaseResult(installed, release, automatic = true))
        }
    }

    @Test
    fun `a release you said later to stays quiet until the next one`() {
        assertEquals(UpdateState.Available(next, prompt = false), Updater.releaseResult(installed, next, automatic = true, dismissed = next.version))
        val newer = next.copy(version = Version(0, 0, 4))
        assertEquals(UpdateState.Available(newer, prompt = true), Updater.releaseResult(installed, newer, automatic = true, dismissed = next.version))
    }

    @Test
    fun `checks on resume tolerate clock changes and repeated resumes`() {
        assertTrue(Updater.checkDue(null, 100))
        assertFalse(Updater.checkDue(100, 100))
        assertFalse(Updater.checkDue(100, 10_800_099))
        assertTrue(Updater.checkDue(100, 10_800_100))
        assertTrue(Updater.checkDue(100, 99))
    }

    @Test
    fun `a downloaded update stays unless there is something to pop up about`() {
        val newer = next.copy(version = Version(0, 0, 4))
        val ready = UpdateState.Ready(next, java.io.File("glypher.apk"))
        assertEquals(ready, Updater.afterCheck(ready, UpdateState.Available(next, prompt = false)))
        assertEquals(UpdateState.Available(next, prompt = true), Updater.afterCheck(ready, UpdateState.Available(next, prompt = true)))
        assertEquals(UpdateState.Available(newer, prompt = false), Updater.afterCheck(ready, UpdateState.Available(newer, prompt = false)))
        assertEquals(UpdateState.Latest, Updater.afterCheck(ready, UpdateState.Latest))
    }
}
