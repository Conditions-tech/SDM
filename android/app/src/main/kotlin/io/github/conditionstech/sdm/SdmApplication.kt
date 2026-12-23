package io.github.conditionstech.sdm

import io.github.conditionstech.sdm.engine.SdmException
import io.github.conditionstech.sdm.engine.DownloadListener
import io.github.conditionstech.sdm.player.SubtitleException
import io.github.conditionstech.sdm.player.AndroidSpeechEngine
import io.github.conditionstech.sdm.player.SubtitleMaker
import io.github.conditionstech.sdm.player.WhisperModels
import android.app.Application
import android.content.ContentUris
import android.net.Uri
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import io.github.conditionstech.sdm.downloads.Downloads
import io.github.conditionstech.sdm.downloads.MediaStorePublisher
import io.github.conditionstech.sdm.downloads.SqliteHistory
import io.github.conditionstech.sdm.engine.DownloadSettings
import io.github.conditionstech.sdm.engine.HttpDownloader
import io.github.conditionstech.sdm.engine.policyClient
import io.github.conditionstech.sdm.library.MediaStoreLibrary
import io.github.conditionstech.sdm.library.Playlists
import io.github.conditionstech.sdm.library.SqlitePlaylists
import io.github.conditionstech.sdm.player.MusicPlayer
import io.github.conditionstech.sdm.player.OpenSubtitles
import io.github.conditionstech.sdm.player.SubtitleStore
import io.github.conditionstech.sdm.player.SleepTimer
import io.github.conditionstech.sdm.media.AndroidMediaConverter
import io.github.conditionstech.sdm.media.AndroidVideoTools
import io.github.conditionstech.sdm.media.Conversions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Creates the one download list the screens and the service share. */
class SdmApplication : Application() {
    lateinit var downloads: Downloads
        private set
    lateinit var conversions: Conversions
        private set
    lateinit var preferences: Preferences
        private set
    lateinit var library: MediaStoreLibrary
        private set
    lateinit var musicPlayer: MusicPlayer
        private set
    lateinit var playlists: Playlists
        private set
    lateinit var subtitles: SubtitleStore
        private set
    lateinit var downloader: HttpDownloader
        private set

    lateinit var whisperModels: WhisperModels
        private set
    lateinit var subtitleMaker: SubtitleMaker
        private set
    lateinit var lyrics: io.github.conditionstech.sdm.player.LyricsStore
        private set

    /** LRCLIB.net for song lyrics (free, no key); same network policy as downloads. */
    val lrclib by lazy { io.github.conditionstech.sdm.player.Lrclib(httpClient, userAgent = "SDM v${BuildConfig.VERSION_NAME} (https://github.com/Conditions-tech/SDM)") }

    /** For SDM's small web requests (subtitle searches): the same network policy as downloads. */
    val httpClient by lazy { policyClient() }

    /** OpenSubtitles with the user's key and sign-in, or null until a key is set (M18c). */
    fun openSubtitles(): OpenSubtitles? = preferences.openSubtitlesKey.takeIf { it.isNotBlank() }?.let {
        OpenSubtitles(httpClient, it, preferences.openSubtitlesToken, userAgent = "SDM v${BuildConfig.VERSION_NAME}")
    }

    /** Lives with the app, so it keeps counting while music plays with the screen off (M17b). */
    val sleepTimer = SleepTimer(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

    override fun onCreate() {
        super.onCreate()
        // Python (yt-dlp, LAME) starts once, with the app (ADR-0024).
        if (!Python.isStarted()) Python.start(AndroidPlatform(this))
        Notifications.createChannels(this)
        val latin by lazy { android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII") }
        io.github.conditionstech.sdm.player.Romanize.others = { latin.transliterate(it) }
        preferences = Preferences(this)
        library = MediaStoreLibrary(this, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        musicPlayer = MusicPlayer(this)
        playlists = Playlists(SqlitePlaylists(this))
        val mediaConverter = AndroidMediaConverter(this)
        // Partial files live in the app's own storage; finished files are copied to Download/SDM.
        subtitles = SubtitleStore(File(filesDir, "subtitles"))
        downloader = HttpDownloader(settings = DownloadSettings(userAgent = "SDM/${BuildConfig.VERSION_NAME} (Android)"))
        val work = File(getExternalFilesDir(null) ?: filesDir, "partial").apply { mkdirs() }
        // M18d: Whisper models are fetched by SDM's own downloader (network policy), on request.
        whisperModels = WhisperModels(File(filesDir, "whisper")) { url, into, onProgress ->
            try {
                downloader.download(url, into, object : DownloadListener {
                    override fun onProgress(receivedBytes: Long, totalBytes: Long?) = onProgress(receivedBytes, totalBytes)
                }).file
            } catch (e: SdmException) {
                throw SubtitleException(e.message ?: "The model could not be downloaded.")
            }
        }
        lyrics = io.github.conditionstech.sdm.player.LyricsStore(File(filesDir, "lyrics"))
        subtitleMaker = SubtitleMaker(whisperModels, subtitles, AndroidSpeechEngine(this), CoroutineScope(SupervisorJob() + Dispatchers.Default), lyrics)
        downloads = Downloads(
            store = SqliteHistory(this),
            publisher = MediaStorePublisher(this),
            workDir = work,
            downloader = downloader,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            onActive = { DownloadService.start(this) },
            onFinished = { Notifications.finished(this, it) },
            videoTools = AndroidVideoTools(mediaConverter),
            av1InMp4 = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            wantSubtitles = { preferences.saveSubtitles },
            onSubtitles = { savedUri, cues ->
                runCatching { ContentUris.parseId(Uri.parse(savedUri)) }.getOrNull()?.takeIf { it > 0 }?.let {
                    subtitles.save(SubtitleStore.keyFor(it), cues)
                }
            },
            log = { message, error -> android.util.Log.w("SDM", message, error) },
        )
        conversions = Conversions(
            converter = mediaConverter,
            publisher = MediaStorePublisher(this),
            workDir = work,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            onActive = { DownloadService.start(this) },
            onFinished = { Notifications.converted(this, it) },
            log = { message, error -> android.util.Log.w("SDM", message, error) },
        )
    }
}
