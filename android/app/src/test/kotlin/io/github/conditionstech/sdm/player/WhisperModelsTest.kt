package io.github.conditionstech.sdm.player

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WhisperModelsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val content = "pretend model".toByteArray()
    private fun model(sha: String = "8b7d3ac0d4cb06d1d1b7d7e5f2f3e2b6f3cbbcb9a9b2b1a6f0f3b6d1b4d0e9a1") =
        WhisperModel("test", "Test", "", "https://example.invalid/m.bin", content.size.toLong(), sha)

    private fun models(dir: File, bytes: ByteArray = content) = WhisperModels(dir) { _, into, progress ->
        progress(bytes.size.toLong(), bytes.size.toLong())
        File(into, "m.bin").apply { writeBytes(bytes) }
    }

    @Test
    fun aMatchingDownloadIsKept() = runBlocking {
        val dir = folder.newFolder()
        val good = model(WhisperModels.sha256(File(folder.newFolder(), "x").apply { writeBytes(content) }))
        val store = models(dir)
        assertFalse(store.has(good))
        store.install(good)
        assertTrue(store.has(good))
        assertEquals(listOf("ggml-test.bin"), dir.list()!!.toList())
        store.delete(good)
        assertFalse(store.has(good))
    }

    @Test
    fun aChangedDownloadIsDeleted() {
        val dir = folder.newFolder()
        val store = models(dir, "something else!".toByteArray())
        val error = assertThrows(SubtitleException::class.java) { runBlocking { store.install(model()) } }
        assertEquals("The downloaded model was not the expected file, so SDM deleted it.", error.message)
        assertTrue(dir.list()!!.isEmpty())
    }

    @Test
    fun theSameSizeButOtherBytesIsRefused() {
        val dir = folder.newFolder()
        val store = models(dir, "pretend modeL".toByteArray())
        assertThrows(SubtitleException::class.java) { runBlocking { store.install(model()) } }
        assertTrue(dir.list()!!.isEmpty())
    }

    @Test
    fun theOfferedModelsAreHttpsAndPinned() {
        for (m in WhisperModel.ALL) {
            assertTrue(m.url.startsWith("https://huggingface.co/"))
            assertEquals(64, m.sha256.length)
        }
    }

    @Test
    fun theBanglaModelIsOfferedOnlyForBanglaSongs() {
        assertEquals(WhisperModel.BANGLA, WhisperModel.forSong("bn").first())
        for (language in listOf("auto", "hi", "ur", "en")) assertEquals(WhisperModel.GENERAL, WhisperModel.forSong(language))
    }
}
