package io.github.conditionstech.sdm.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** A Whisper model SDM offers (M18d-3). The SHA-256 values are from the speed test (M18d-0). */
data class WhisperModel(
    val id: String,
    val label: String,
    val detail: String,
    val url: String,
    val bytes: Long,
    val sha256: String,
    /** The only language it knows, for a model that writes lyrics and gives word times ([SungWords]). */
    val onlyFor: String? = null,
) {
    val fileName: String get() = "ggml-$id.bin"

    companion object {
        private const val BASE_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/"

        val BASE = WhisperModel(
            "base-q5_1", "Fast", "60 MB, about 45 min for a 2-hour film",
            BASE_URL + "ggml-base-q5_1.bin", 59_707_625,
            "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898",
        )
        val SMALL = WhisperModel(
            "small-q5_1", "Better", "190 MB, better translations, about 70 min for a 2-hour film",
            BASE_URL + "ggml-small-q5_1.bin", 190_085_487,
            "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
        )

        /** Bengali.AI's Whisper medium (Apache-2.0), in whisper.cpp's format; measured in ADR-0029. */
        val BANGLA = WhisperModel(
            "bangla-medium-q5_0", "Bangla", "540 MB, only for Bangla songs. Slow: up to twice as long as the song",
            "https://huggingface.co/winshades/bengaliai-whisper-medium-ggml/resolve/11cf5cbd282e0e46a761093939952f74906ddce1/ggml-bengaliai-whisper-medium-q5_0.bin", 539_257_671,
            "2c64c7f1e2c8f2417ed1fe5b78c7238933c00a2cdc2ef33e7087a95475256605", onlyFor = "bn",
        )

        /** Models for any language, which can also translate to English. */
        val GENERAL = listOf(BASE, SMALL)
        val ALL = GENERAL + BANGLA

        /** What to offer for a song in [language] ("bn"), the best first. */
        fun forSong(language: String): List<WhisperModel> = ALL.filter { it.onlyFor == language } + GENERAL
    }
}

/**
 * The downloaded models, in the app's private folder. A model is downloaded only when the user
 * asks, by SDM's own downloader (network policy), and kept only if its size and SHA-256 match:
 * whisper.cpp reads it as trusted input, so a changed file must never be loaded.
 */
class WhisperModels(
    private val directory: File,
    private val download: suspend (url: String, into: File, onProgress: (Long, Long?) -> Unit) -> File,
) {
    fun file(model: WhisperModel): File = File(directory, model.fileName)

    fun has(model: WhisperModel): Boolean = file(model).let { it.isFile && it.length() == model.bytes }

    fun installed(): List<WhisperModel> = WhisperModel.ALL.filter(::has)

    fun delete(model: WhisperModel) {
        file(model).delete()
    }

    /** Downloads and checks [model]; throws [SubtitleException] with a message fit to show. */
    suspend fun install(model: WhisperModel, onProgress: (Long, Long?) -> Unit = { _, _ -> }) {
        if (has(model)) return
        val work = File(directory, "download-${model.id}").apply { deleteRecursively(); mkdirs() }
        try {
            val downloaded = download(model.url, work, onProgress)
            withContext(Dispatchers.IO) {
                if (downloaded.length() != model.bytes || sha256(downloaded) != model.sha256) {
                    throw SubtitleException("The downloaded model was not the expected file, so SDM deleted it.")
                }
                if (!downloaded.renameTo(file(model))) throw SubtitleException("SDM could not save the model.")
            }
        } finally {
            work.deleteRecursively()
        }
    }

    companion object {
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
