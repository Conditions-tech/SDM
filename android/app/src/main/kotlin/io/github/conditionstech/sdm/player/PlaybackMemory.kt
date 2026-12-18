package io.github.conditionstech.sdm.player

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One song in the player's queue, with what the screens and the notification show. */
data class QueuedSong(val id: String, val uri: String, val title: String, val artist: String, val album: String, val durationMs: Long)

/** The queue as text, to keep it while SDM is closed. Plain Kotlin, tested on the PC. */
object SavedQueue {
    fun toJson(songs: List<QueuedSong>): String = JSONArray(
        songs.map { song ->
            JSONObject().put("id", song.id).put("uri", song.uri).put("title", song.title)
                .put("artist", song.artist).put("album", song.album).put("ms", song.durationMs)
        },
    ).toString()

    fun fromJson(text: String?): List<QueuedSong> = try {
        val array = JSONArray(text.orEmpty().ifEmpty { "[]" })
        (0 until array.length()).mapNotNull { array.optJSONObject(it) }.filter { it.optString("uri").isNotEmpty() }.map {
            QueuedSong(it.optString("id"), it.optString("uri"), it.optString("title"), it.optString("artist"), it.optString("album"), it.optLong("ms"))
        }
    } catch (e: JSONException) {
        emptyList()
    }
}

internal const val SONG_URI = "sdm.song_uri"
internal const val SONG_MS = "sdm.song_ms"

internal fun QueuedSong.toItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(Uri.parse(uri))
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
            .setArtworkUri(Uri.parse(uri)) // the cover inside the file, read by SongCovers
            .setExtras(Bundle().apply { putString(SONG_URI, uri); putLong(SONG_MS, durationMs) })
            .build(),
    )
    .build()

internal fun MediaItem.toSong(): QueuedSong = mediaMetadata.let {
    QueuedSong(
        mediaId,
        it.extras?.getString(SONG_URI).orEmpty(),
        it.title?.toString().orEmpty(),
        it.artist?.toString().orEmpty(),
        it.albumTitle?.toString().orEmpty(),
        it.extras?.getLong(SONG_MS) ?: 0,
    )
}

/**
 * Remembers the queue, the song, the place in it, repeat and shuffle while SDM is closed
 * (owner's request, 2026-12-19). Only on this phone.
 */
class PlaybackMemory(context: Context) {
    private val stored = context.getSharedPreferences("playback", Context.MODE_PRIVATE)

    /** Puts the last queue back, paused and not loaded yet (so no notification appears). */
    fun restore(player: Player) {
        player.repeatMode = stored.getInt(REPEAT, Player.REPEAT_MODE_OFF).takeIf { it in 0..2 } ?: Player.REPEAT_MODE_OFF
        player.shuffleModeEnabled = stored.getBoolean(SHUFFLE, false)
        val songs = SavedQueue.fromJson(stored.getString(QUEUE, null))
        if (songs.isEmpty()) return
        val index = stored.getInt(INDEX, 0).coerceIn(songs.indices)
        player.setMediaItems(songs.map { it.toItem() }, index, stored.getLong(POSITION, 0).coerceAtLeast(0))
    }

    fun saveModes(player: Player) =
        stored.edit().putInt(REPEAT, player.repeatMode).putBoolean(SHUFFLE, player.shuffleModeEnabled).apply()

    fun saveQueue(player: Player) {
        if (player.mediaItemCount == 0) return
        val songs = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() }
        stored.edit().putString(QUEUE, SavedQueue.toJson(songs)).apply()
        savePlace(player)
    }

    fun savePlace(player: Player) {
        if (player.mediaItemCount == 0) return
        stored.edit().putInt(INDEX, player.currentMediaItemIndex).putLong(POSITION, player.currentPosition).apply()
    }

    private companion object {
        const val QUEUE = "queue"
        const val INDEX = "index"
        const val POSITION = "position"
        const val REPEAT = "repeat"
        const val SHUFFLE = "shuffle"
    }
}
