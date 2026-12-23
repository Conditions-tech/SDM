package io.github.conditionstech.sdm.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunningProgressTest {
    private val item = DownloadItem(url = "https://example.invalid/a", state = DownloadState.DOWNLOADING, receivedBytes = 500, totalBytes = 1_000)

    @Test
    fun makingAnMp3SaysSoInsteadOfLookingStuck() {
        val shown = RunningProgress.of(listOf(item.copy(receivedBytes = 999, stage = "Making the MP3…")))
        assertEquals("Making the MP3…", shown.text)
        assertNull(shown.perMille)
    }

    @Test
    fun bytesAreShownWhileAnythingStillDownloads() {
        val shown = RunningProgress.of(listOf(item.copy(stage = "Making the MP3…"), item.copy(bytesPerSecond = 100.0)))
        assertTrue(shown.text, " of " in shown.text && "/s" in shown.text)
        assertEquals(500, shown.perMille)
    }

    @Test
    fun anUnknownSizeHasNoShare() {
        val shown = RunningProgress.of(listOf(item.copy(totalBytes = null)))
        assertNull(shown.perMille)
        assertTrue(" of " !in shown.text)
    }
}
