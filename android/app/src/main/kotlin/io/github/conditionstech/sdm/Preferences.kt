package io.github.conditionstech.sdm

import android.content.Context
import io.github.conditionstech.sdm.library.MediaFilter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** SDM's few settings, kept on the phone. */
class Preferences(context: Context) {
    private val stored = context.getSharedPreferences("sdm", Context.MODE_PRIVATE)

    /** Video pages with yt-dlp (M15b): off until the user turns them on and accepts the notice. */
    var videoPagesEnabled by mutableStateOf(stored.getBoolean(VIDEO_PAGES, false))
        private set

    fun setVideoPages(enabled: Boolean) {
        videoPagesEnabled = enabled
        stored.edit().putBoolean(VIDEO_PAGES, enabled).apply()
    }

    /** M18b: save a video page's English subtitles with the video (on by default). */
    var saveSubtitles by mutableStateOf(stored.getBoolean(SAVE_SUBTITLES, true))
        private set

    /** Light, dark or as the phone (owner's request, 2026-12-04); SDM was always dark before. */
    var theme by mutableStateOf(
        runCatching { io.github.conditionstech.sdm.ui.ThemeMode.valueOf(stored.getString(THEME, null) ?: "DARK") }
            .getOrDefault(io.github.conditionstech.sdm.ui.ThemeMode.DARK),
    )
        private set

    fun changeTheme(mode: io.github.conditionstech.sdm.ui.ThemeMode) {
        theme = mode
        stored.edit().putString(THEME, mode.name).apply()
    }

    /** Which songs and videos Music and Videos show (by size, length and folder). */
    var mediaFilter by mutableStateOf(
        MediaFilter(
            bySize = stored.getBoolean(FILTER_BY_SIZE, false),
            minKb = stored.getInt(FILTER_MIN_KB, 100),
            byLength = stored.getBoolean(FILTER_BY_LENGTH, false),
            minSeconds = stored.getInt(FILTER_MIN_SECONDS, 40),
            hiddenFolders = stored.getStringSet(FILTER_HIDDEN_FOLDERS, emptySet()).orEmpty().toSet(),
        ),
    )
        private set

    fun changeMediaFilter(filter: MediaFilter) {
        val clean = filter.copy(
            minKb = filter.minKb.coerceIn(0, MediaFilter.MAX_KB),
            minSeconds = filter.minSeconds.coerceIn(0, MediaFilter.MAX_SECONDS),
        )
        mediaFilter = clean
        stored.edit()
            .putBoolean(FILTER_BY_SIZE, clean.bySize).putInt(FILTER_MIN_KB, clean.minKb)
            .putBoolean(FILTER_BY_LENGTH, clean.byLength).putInt(FILTER_MIN_SECONDS, clean.minSeconds)
            .putStringSet(FILTER_HIDDEN_FOLDERS, clean.hiddenFolders)
            .apply()
    }

    fun changeSaveSubtitles(enabled: Boolean) {
        saveSubtitles = enabled
        stored.edit().putBoolean(SAVE_SUBTITLES, enabled).apply()
    }

    /** M18c: the user's own OpenSubtitles.com API key (never logged or shown in full). */
    var openSubtitlesKey by mutableStateOf(stored.getString(OS_KEY, "").orEmpty())
        private set

    /** The sign-in token (optional, raises the download limit) and the account name it is for. */
    var openSubtitlesToken by mutableStateOf(stored.getString(OS_TOKEN, null))
        private set
    var openSubtitlesUser by mutableStateOf(stored.getString(OS_USER, null))
        private set

    fun changeOpenSubtitlesKey(key: String) {
        openSubtitlesKey = key.trim()
        stored.edit().putString(OS_KEY, openSubtitlesKey).apply()
    }

    fun setOpenSubtitlesLogin(user: String?, token: String?) {
        openSubtitlesUser = user
        openSubtitlesToken = token
        stored.edit().putString(OS_USER, user).putString(OS_TOKEN, token).apply()
    }

    private companion object {
        const val VIDEO_PAGES = "video_pages_enabled"
        const val THEME = "theme"
        const val SAVE_SUBTITLES = "save_subtitles"
        const val FILTER_BY_SIZE = "filter_by_size"
        const val FILTER_MIN_KB = "filter_min_kb"
        const val FILTER_BY_LENGTH = "filter_by_length"
        const val FILTER_MIN_SECONDS = "filter_min_seconds"
        const val FILTER_HIDDEN_FOLDERS = "filter_hidden_folders"
        const val OS_KEY = "opensubtitles_key"
        const val OS_TOKEN = "opensubtitles_token"
        const val OS_USER = "opensubtitles_user"
    }
}
