package io.github.conditionstech.sdm.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/**
 * LRCLIB.net (free, open lyrics database, no account): finds a song's lyrics by its title,
 * artist, album and length. Only those four go out, and only when the user opens Lyrics.
 * [client] must be a [io.github.conditionstech.sdm.engine.policyClient] (network policy).
 */
class Lrclib(
    private val client: OkHttpClient,
    private val userAgent: String = "SDM",
    private val base: HttpUrl = "https://lrclib.net/api/".toHttpUrl(),
) {
    /** Timed lyrics when there are any, else plain ones; null when LRCLIB has none. */
    suspend fun find(title: String, artist: String, album: String, durationMs: Long): Lyrics? = withContext(Dispatchers.IO) {
        val name = cleanTitle(title)
        if (name.isEmpty()) return@withContext null
        val seconds = durationMs / 1000
        val knownArtist = artist.takeUnless { it.isBlank() || it == "Unknown artist" || it == "<unknown>" }
        if (knownArtist != null && seconds > 0) {
            val exact = base.newBuilder().addPathSegment("get")
                .addQueryParameter("track_name", name)
                .addQueryParameter("artist_name", knownArtist)
                .apply { if (album.isNotBlank() && album != "Unknown album" && album != "SDM") addQueryParameter("album_name", album) }
                .addQueryParameter("duration", seconds.toString())
                .build()
            get(exact)?.let { body -> runCatching { JSONObject(body) }.getOrNull()?.let(::lyricsOf)?.let { return@withContext it } }
        }
        search(base.newBuilder().addPathSegment("search").addQueryParameter("track_name", name)
            .apply { if (knownArtist != null) addQueryParameter("artist_name", knownArtist) }.build(), seconds, 4, null)
            ?.let { return@withContext it }
        // A downloaded video's title ("Song _ Show _ Singer x Singer"): free-text search with the
        // song's name and its last part, then the name alone. Only results whose song name is in
        // the title count; the length may differ more (videos have intros), so the closest wins.
        val parts = name.split(Regex("""\s+[_|\-–—]\s+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val words = words(name + " " + (knownArtist ?: ""))
        val queries = listOfNotNull(if (parts.size > 1) parts.first() + " " + parts.last() else null, parts.firstOrNull()).distinct()
        for (query in queries) {
            search(base.newBuilder().addPathSegment("search").addQueryParameter("q", query).build(), seconds, 30, words)
                ?.let { return@withContext it }
        }
        null
    }

    /** The best result of one search: synced first, then the closest length. */
    private fun search(url: HttpUrl, seconds: Long, slack: Int, titleWords: Set<String>?): Lyrics? {
        val body = get(url) ?: return null
        val results = try { JSONArray(body) } catch (e: JSONException) { throw SubtitleException("LRCLIB sent an answer SDM could not read.") }
        val candidates = (0 until minOf(results.length(), 20)).mapNotNull { results.optJSONObject(it) }
            .filter { seconds <= 0 || kotlin.math.abs(it.optDouble("duration", 0.0) - seconds) <= slack }
            .filter { titleWords == null || titleWords.containsAll(words(it.optString("trackName"))) }
            .sortedWith(
                compareBy<JSONObject>({ it.isNull("syncedLyrics") || it.optString("syncedLyrics").isBlank() })
                    .thenBy { kotlin.math.abs(it.optDouble("duration", 0.0) - seconds) },
            )
        return candidates.firstNotNullOfOrNull(::lyricsOf)
    }

    private fun words(text: String): Set<String> =
        text.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }.toSet()

    private fun lyricsOf(json: JSONObject): Lyrics? {
        if (json.optBoolean("instrumental")) return null
        val synced = json.optString("syncedLyrics").takeIf { !json.isNull("syncedLyrics") && it.isNotBlank() }
        val plain = json.optString("plainLyrics").takeIf { !json.isNull("plainLyrics") && it.isNotBlank() }
        return (synced ?: plain)?.let { Lyrics.parse(it, SOURCE) }
    }

    /** The body, or null for "not found". */
    private fun get(url: HttpUrl): String? {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).get().build()
        try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) return null
                if (!response.isSuccessful) throw SubtitleException("LRCLIB answered ${response.code}. Try again later.")
                val bytes = response.body.byteStream().use { Captions.readCapped(it, 2 shl 20) }
                    ?: throw SubtitleException("LRCLIB sent too much data.")
                return String(bytes, Charsets.UTF_8)
            }
        } catch (e: IOException) {
            throw SubtitleException("Couldn't reach LRCLIB. Check the internet connection.")
        } catch (e: JSONException) {
            throw SubtitleException("LRCLIB sent an answer SDM could not read.")
        }
    }

    companion object {
        const val SOURCE = "LRCLIB.net"

        /** "Song (Official Video) [HD]" → "Song"; a downloaded file's title often has these. */
        fun cleanTitle(title: String): String = title
            .replace(Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|hd|4k|mv|visualizer)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\.(mp3|m4a|flac|ogg|opus|wav)$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }
}
