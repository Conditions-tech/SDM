package io.github.conditionstech.sdm.player

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.conditionstech.sdm.DownloadService
import io.github.conditionstech.sdm.SdmApplication
import io.github.conditionstech.sdm.ui.SdmColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface LyricsState {
    data object Looking : LyricsState
    data class Found(val lyrics: Lyrics) : LyricsState
    data class Missing(val reason: String) : LyricsState
}

/**
 * The song's lyrics in Now Playing: timed lines scroll with the music and the line being sung is
 * bright, so you can sing along; tap a line to jump there. Found in this order: saved before, the
 * song file's own lyrics, LRCLIB.net. Otherwise Whisper can write them, or a .lrc file can be
 * picked. Any language (the text is shown as it is).
 */
@Composable
fun LyricsPanel(now: NowPlaying, positionMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as SdmApplication
    val mediaId = now.mediaId
    if (mediaId == null || now.uri == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Play a song to see its lyrics.", color = SdmColors.Muted) }
        return
    }
    val key = SubtitleStore.keyFor(mediaId)
    val scope = rememberCoroutineScope()
    var state by remember(key) { mutableStateOf<LyricsState>(LyricsState.Looking) }
    var reload by remember { mutableIntStateOf(0) }
    var askWhisper by remember { mutableStateOf(false) }
    val job by app.subtitleMaker.job.collectAsState()
    val writing = job?.takeIf { it.forLyrics && it.key == key }

    LaunchedEffect(key, reload) {
        state = withContext(Dispatchers.IO) { findLyrics(app, key, now) }
        // The next song's lyrics too (only while Lyrics is open), so they are there at once.
        val next = app.musicPlayer.upcoming()
        val nextId = next?.mediaId
        if (nextId != null && nextId != mediaId) {
            withContext(Dispatchers.IO) { findLyrics(app, SubtitleStore.keyFor(nextId), next) }
        }
    }
    LaunchedEffect(writing?.savedPieces) {
        if ((writing?.savedPieces ?: 0) > 0) app.lyrics.load(key)?.let { state = LyricsState.Found(it) }
    }
    LaunchedEffect(writing?.phase) {
        val ended = writing?.takeIf { it.phase == SubtitleJob.Phase.FAILED || it.phase == SubtitleJob.Phase.CANCELLED } ?: return@LaunchedEffect
        if (app.lyrics.load(key) == null) state = LyricsState.Missing(ended.message ?: "Whisper stopped.")
    }
    val pickLrc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val picked = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { Captions.readCapped(it, Lyrics.MAX_CHARS * 4) }
                        ?.let { Lyrics.parse(String(it, Charsets.UTF_8), "Your .lrc file") }
                }.getOrNull()
            }
            if (picked != null) {
                app.lyrics.save(key, picked)
                state = LyricsState.Found(picked)
            } else {
                state = LyricsState.Missing("SDM couldn't read lyrics from that file.")
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        writing?.takeIf { it.running }?.let { running ->
            Text(
                if (running.phase == SubtitleJob.Phase.DOWNLOADING_MODEL) "Downloading the Whisper model…" else "Whisper is writing the lyrics… ${(running.progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = SdmColors.Muted,
            )
            LinearProgressIndicator(progress = { running.progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        }
        when (val shown = state) {
            LyricsState.Looking -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Looking for lyrics…", color = SdmColors.Muted)
            }
            is LyricsState.Missing -> Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(shown.reason, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                if (writing?.running != true) TextButton(onClick = { askWhisper = true }) { Text("Write lyrics with Whisper") }
                TextButton(onClick = { pickLrc.launch(arrayOf("*/*")) }) { Text("Load a .lrc file") }
                TextButton(onClick = { app.lyrics.delete(key); state = LyricsState.Looking; reload++ }) { Text("Search again") }
            }
            is LyricsState.Found -> {
                LyricsLines(key, shown.lyrics, positionMs, onSeek, onEdit = { index, text ->
                    val fixed = shown.lyrics.copy(lines = shown.lyrics.lines.toMutableList().also { it[index] = it[index].copy(text = text) })
                    app.lyrics.save(key, fixed)
                    state = LyricsState.Found(fixed)
                }, Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Lyrics: ${shown.lyrics.source}" + if (!shown.lyrics.synced) " · not timed" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = SdmColors.Muted,
                        modifier = Modifier.weight(1f),
                    )
                    if (shown.lyrics.synced) {
                        listOf(-500L to "−0.5 s", 500L to "+0.5 s").forEach { (ms, label) ->
                            TextButton(onClick = {
                                val moved = shown.lyrics.shifted(ms)
                                app.lyrics.save(key, moved)
                                state = LyricsState.Found(moved)
                            }) { Text(label, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    if (writing?.running != true) {
                        TextButton(onClick = { app.lyrics.reject(key); state = LyricsState.Missing("Those lyrics are gone. Try another way:") }) {
                            Text("Wrong?", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
    if (askWhisper) {
        WriteLyricsDialog(
            hasModel = app.whisperModels::has,
            title = now.title,
            onDismiss = { askWhisper = false },
            onStart = { model, language ->
                askWhisper = false
                if (app.subtitleMaker.start(now.uri, key, now.title, model, forLyrics = true, language = language)) {
                    DownloadService.start(context)
                    state = LyricsState.Missing("Lines appear here as they are written.")
                } else {
                    state = LyricsState.Missing("Whisper is busy with another video or song. Try again when it's done.")
                }
            },
        )
    }
}

/** Saved → in the file → LRCLIB; what's found is saved for next time. */
private suspend fun findLyrics(app: SdmApplication, key: String, now: NowPlaying): LyricsState {
    val saved = app.lyrics.load(key)
    if (saved != null && saved.source != OLD_WHISPER && saved.source != Lrclib.OLD_SOURCE) return LyricsState.Found(saved)
    if (app.lyrics.isRejected(key)) return LyricsState.Missing("No lyrics for this song yet.")
    val inFile = runCatching {
        app.contentResolver.openInputStream(Uri.parse(now.uri))?.use { Id3Lyrics.read(it) }
    }.getOrNull()?.let { Lyrics.parse(it, "the song file") }
    if (inFile != null) {
        app.lyrics.save(key, inFile)
        return LyricsState.Found(inFile)
    }
    return try {
        val online = app.lrclib.find(now.title, now.artist, now.album, now.durationMs)
        if (online != null) {
            // The same song's words: keep the saved ones, with the user's own corrections and timing.
            val best = if (saved?.source == Lrclib.OLD_SOURCE && saved.sharesWordsWith(online)) saved.copy(source = online.source) else online
            app.lyrics.save(key, best)
            LyricsState.Found(best)
        } else if (saved?.source == Lrclib.OLD_SOURCE) { // LRCLIB has none for this song: they were another's
            app.lyrics.delete(key)
            LyricsState.Missing("No lyrics found for this song.")
        } else if (saved != null) {
            app.lyrics.save(key, saved.copy(source = WHISPER)) // looked up once more: keep Whisper's
            LyricsState.Found(saved)
        } else {
            LyricsState.Missing("No lyrics found for this song.")
        }
    } catch (e: SubtitleException) {
        if (saved != null) LyricsState.Found(saved) else LyricsState.Missing(e.message ?: "Couldn't search for lyrics.")
    }
}

@Composable
private fun LyricsLines(song: String, lyrics: Lyrics, positionMs: Long, onSeek: (Long) -> Unit, onEdit: (Int, String) -> Unit, modifier: Modifier) {
    val list = remember(song) { LazyListState() } // every song starts at its first line
    var editing by remember(song) { mutableStateOf<Int?>(null) }
    editing?.let { index ->
        var text by remember(index) { mutableStateOf(lyrics.lines[index].text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Fix this line") },
            text = { androidx.compose.material3.OutlinedTextField(text, { text = it.take(300) }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { onEdit(index, text.trim()); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
    val current = lyrics.currentIndex(positionMs)
    LaunchedEffect(current) {
        if (current >= 0) list.animateScrollToItem((current - 2).coerceAtLeast(0))
    }
    LazyColumn(modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 24.dp)) {
        itemsIndexed(lyrics.lines) { index, line ->
            val now = index == current
            val color by animateColorAsState(
                when {
                    !lyrics.synced -> SdmColors.Text
                    now -> SdmColors.Text
                    index < current -> SdmColors.Muted.copy(alpha = 0.6f)
                    else -> SdmColors.Muted
                },
                label = "line",
            )
            Text(
                remember(line.text) { Romanize.toLatin(line.text) }.ifEmpty { "♪" }, // Bangla stays; other scripts in English letters (owner)
                style = if (lyrics.synced) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                fontWeight = if (now) FontWeight.Bold else FontWeight.SemiBold,
                color = color,
                modifier = Modifier.fillMaxWidth()
                    .combinedClickable(onClick = { if (lyrics.synced) onSeek(line.timeMs) }, onLongClick = { editing = index })
                    .padding(vertical = if (lyrics.synced) 10.dp else 4.dp),
            )
        }
    }
}

@Composable
private fun WriteLyricsDialog(hasModel: (WhisperModel) -> Boolean, title: String, onDismiss: () -> Unit, onStart: (WhisperModel, String) -> Unit) {
    var language by remember { mutableStateOf(LyricLanguage.guess(title)) }
    val offered = WhisperModel.forSong(language.code)
    var picked by remember { mutableStateOf<WhisperModel?>(null) }
    // Bangla songs start on the Bangla model even before it is downloaded: the others get the words wrong.
    val model = picked?.takeIf { it in offered } ?: offered.first().takeIf { it.onlyFor != null } ?: offered.firstOrNull(hasModel) ?: WhisperModel.BASE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Write lyrics with Whisper") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Whisper listens to the song on your phone and writes the words in the song's own language, timed to the music. " +
                        "Singing is harder than speech, so some words may be wrong; Better is more accurate. The sound never leaves your phone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Text("The song's language", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LyricLanguage.entries.forEach { option ->
                        FilterChip(selected = language == option, onClick = { language = option }, label = { Text(option.label) })
                    }
                }
                if (language == LyricLanguage.AUTO || language == LyricLanguage.BANGLA) {
                    Text(if (language == LyricLanguage.AUTO) "For a Bangla song choose \u09AC\u09BE\u0982\u09B2\u09BE: it has its own, much better model."
                        else "The Bangla model gets far more words right, but takes up to twice as long as the song. Press and hold a line to fix it.",
                        style = MaterialTheme.typography.bodySmall, color = SdmColors.Muted)
                }
                Spacer(Modifier.height(12.dp))
                offered.forEach { option ->
                    Row(Modifier.fillMaxWidth().clickable { picked = option }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = model == option, onClick = { picked = option })
                        Column {
                            Text(option.label + if (hasModel(option)) " (downloaded)" else " (${option.bytes / 1_000_000} MB, downloads once)", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onStart(model, language.code) }) { Text("Start") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
