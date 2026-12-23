package io.github.conditionstech.sdm.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
    /** The song's lyrics (timed ones when there are any), or null when LRCLIB has none for it. */
    suspend fun find(title: String, artist: String, album: String, durationMs: Long): Lyrics? = withContext(Dispatchers.IO) {
        val name = cleanTitle(title)
        if (name.isEmpty()) return@withContext null
        val seconds = durationMs / 1000
        val knownArtist = artist.takeUnless { it.isBlank() || it == "Unknown artist" || it == "<unknown>" }
        if (knownArtist != null) {
            if (seconds > 0) {
                val exact = base.newBuilder().addPathSegment("get")
                    .addQueryParameter("track_name", name)
                    .addQueryParameter("artist_name", knownArtist)
                    .apply { if (album.isNotBlank() && album != "Unknown album" && album != "SDM") addQueryParameter("album_name", album) }
                    .addQueryParameter("duration", seconds.toString())
                    .build()
                get(exact)?.let { body -> runCatching { JSONObject(body) }.getOrNull()?.let(::lyricsOf)?.let { return@withContext it } }
            }
            val named = base.newBuilder().addPathSegment("search").addQueryParameter("track_name", name).addQueryParameter("artist_name", knownArtist).build()
            search(named).filter { closeTo(it, seconds, 4) }.sortedWith(bestFirst(seconds)).firstNotNullOfOrNull(::lyricsOf)
                ?.let { return@withContext it }
        }
        // A downloaded video's title ("Song _ Show _ Singer x Singer"): free-text searches built
        // from its parts, all at once so the answer comes quickly.
        val song = SongTitle(name, knownArtist)
        val answers = coroutineScope {
            song.queries().map { query ->
                async { runCatching { search(base.newBuilder().addPathSegment("search").addQueryParameter("q", query).build()) } }
            }.awaitAll()
        }
        val best = answers.flatMap { it.getOrDefault(emptyList()) }
            .filter { closeTo(it, seconds, 30) } // videos have intros, so the length may differ
            .map { it to song.match(it.optString("trackName"), it.optString("artistName")) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<JSONObject, Int>> { it.second }.then(compareBy(bestFirst(seconds)) { it.first }))
            .firstNotNullOfOrNull { (json, _) -> lyricsOf(json)?.let { json to it } }
        if (best == null) {
            answers.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it } // offline is not "no lyrics"
            return@withContext null
        }
        val (json, lyrics) = best
        // A slowed or sped-up version has the same words at other times: show them without timing.
        if (song.retimed && !closeTo(json, seconds, 2)) lyrics.copy(synced = false) else lyrics
    }

    private fun search(url: HttpUrl): List<JSONObject> {
        val body = get(url) ?: return emptyList()
        val results = try { JSONArray(body) } catch (e: JSONException) { throw SubtitleException("LRCLIB sent an answer SDM could not read.") }
        return (0 until minOf(results.length(), 20)).mapNotNull { results.optJSONObject(it) }
    }

    private fun distance(json: JSONObject, seconds: Long) = kotlin.math.abs(json.optDouble("duration", 0.0) - seconds)

    private fun closeTo(json: JSONObject, seconds: Long, slack: Int) = seconds <= 0 || distance(json, seconds) <= slack

    /** Bengali letters before the same song typed in English letters, then timed, then the closest length. */
    private fun bestFirst(seconds: Long): Comparator<JSONObject> = compareBy(
        { json -> (json.optString("syncedLyrics") + json.optString("plainLyrics")).none { it in '\u0980'..'\u09FF' } },
        { json -> json.isNull("syncedLyrics") || json.optString("syncedLyrics").isBlank() },
        { json -> distance(json, seconds) },
    )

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
        const val SOURCE = "LRCLIB"

        /** The same up to SDM 1.2.0, which could save them for the wrong song: looked up once more. */
        const val OLD_SOURCE = "LRCLIB.net"

        /** "Song (Official Video) [HD]" → "Song"; a downloaded file's title often has these. */
        fun cleanTitle(title: String): String = title
            .replace(Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|hd|4k|mv|visualizer)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\.(mp3|m4a|flac|ogg|opus|wav)$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }
}
