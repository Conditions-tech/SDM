package io.github.conditionstech.sdm

import io.github.conditionstech.sdm.library.MediaKind
import io.github.conditionstech.sdm.library.MediaStoreLibrary
import io.github.conditionstech.sdm.library.MediaFilter
import io.github.conditionstech.sdm.library.MediaLibrary
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Slider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.conditionstech.sdm.player.SubtitleException
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.Manifest
import android.os.Build
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import io.github.conditionstech.sdm.ui.SdmTheme
import io.github.conditionstech.sdm.ui.SdmColors
import io.github.conditionstech.sdm.ui.ScreenTitle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.conditionstech.sdm.library.MusicScreen
import io.github.conditionstech.sdm.player.MiniPlayer
import io.github.conditionstech.sdm.player.VideoPlayerActivity
import androidx.compose.ui.platform.LocalContext
import io.github.conditionstech.sdm.player.NowPlayingScreen
import androidx.activity.compose.BackHandler
import io.github.conditionstech.sdm.library.VideosScreen
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.conditionstech.sdm.downloads.DownloadItem
import io.github.conditionstech.sdm.downloads.DownloadState
import io.github.conditionstech.sdm.downloads.Downloads
import io.github.conditionstech.sdm.downloads.SharedLinks
import io.github.conditionstech.sdm.media.Conversion
import io.github.conditionstech.sdm.media.ConversionState
import io.github.conditionstech.sdm.media.Conversions
import io.github.conditionstech.sdm.media.ConvertFormat
import io.github.conditionstech.sdm.media.ConvertInput
import io.github.conditionstech.sdm.media.VideoChoice
import io.github.conditionstech.sdm.media.canConvert
import io.github.conditionstech.sdm.engine.SdmException
import io.github.conditionstech.sdm.engine.Units

/** The three tabs (M17a): Downloads, Music, Videos. A shared link always opens Downloads. */
@Composable
fun SdmTabs(app: SdmApplication, shared: SharedLink?, onSharedHandled: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(shared) { if (shared != null) tab = 0 }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { app.musicPlayer.reconnect() } // music may still be playing
    if (showPlayer) {
        BackHandler { showPlayer = false }
        NowPlayingScreen(app.musicPlayer, app.sleepTimer, app.playlists) { showPlayer = false }
        return
    }
    fun comingNext() = scope.launch { snackbar.showSnackbar("The video player comes in the next step (M17c).") }
    Surface(Modifier.fillMaxSize(), color = SdmColors.Background) {} // under the glow, which fills the whole screen
    io.github.conditionstech.sdm.ui.MovingGlow(Modifier.fillMaxSize(), beat = io.github.conditionstech.sdm.player.rememberBeat(app.musicPlayer))
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = SdmColors.Text,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
            MiniPlayer(app.musicPlayer) { showPlayer = true }
            NavigationBar(containerColor = SdmColors.Background.copy(alpha = 0.35f)) {
                listOf(
                    Triple("Downloads", R.drawable.ic_tab_downloads, 0),
                    Triple("Music", R.drawable.ic_tab_music, 1),
                    Triple("Videos", R.drawable.ic_tab_video, 2),
                ).forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(painterResource(icon), contentDescription = null) },
                        label = { Text(label) },
                    )
                }
            }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> HomeScreen(app.downloads, app.conversions, app.preferences, app.library, shared, onSharedHandled)
                1 -> TabPage("Music") { MusicScreen(app.library, app.playlists, filter = app.preferences.mediaFilter) { songs, song -> app.musicPlayer.play(songs, song) } }
                else -> TabPage("Videos") { VideosScreen(app.library, filter = app.preferences.mediaFilter) { video -> context.startActivity(VideoPlayerActivity.intent(context, video.uri, video.id, video.title)) } }
            }
        }
    }
}

@Composable
private fun TabPage(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Text(title, style = ScreenTitle, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp))
        content()
    }
}

/** The download list and Add URL (M14d). */
class MainActivity : ComponentActivity() {
    /** A link another app shared (Share → SDM), waiting for the user to confirm it. */
    private var shared by mutableStateOf<SharedLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Transparent bars; SdmTheme sets light or dark icons to match the theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val app = application as SdmApplication
        if (savedInstanceState == null) takeShared(intent)
        setContent {
            SdmTheme(app.preferences.theme) { SdmTabs(app, shared, onSharedHandled = { shared = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeShared(intent)
    }

    private fun takeShared(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        // A share with no usable link still opens the dialog, saying why.
        shared = SharedLink(SharedLinks.firstLink(text))
    }
}

/** [url] is null when the shared text had no address SDM can download. */
class SharedLink(val url: String?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    downloads: Downloads,
    conversions: Conversions,
    preferences: Preferences,
    library: MediaStoreLibrary,
    shared: SharedLink? = null,
    onSharedHandled: () -> Unit = {},
) {
    val items by downloads.items.collectAsState()
    val converting by conversions.items.collectAsState()
    var converts by remember { mutableStateOf<DownloadItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var prefill by remember { mutableStateOf("") }
    var prefillError by remember { mutableStateOf<String?>(null) }
    var prefillChoice by remember { mutableStateOf<VideoChoice?>(null) }
    LaunchedEffect(shared) {
        if (shared != null) {
            prefill = shared.url.orEmpty()
            prefillError = if (shared.url == null) "The shared text has no http:// or https:// link." else null
            // M15c: a shared video page starts on 720p, or says how to get videos.
            val videoPage = shared.url != null && SharedLinks.looksLikeVideoPage(shared.url)
            prefillChoice = if (videoPage && preferences.videoPagesEnabled) VideoChoice.P720 else null
            adding = true
            onSharedHandled()
        }
    }
    // Android 13+ asks before an app may show notifications; downloads work either way.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = Color.Transparent, // the moving glow shows through
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("Downloads", style = ScreenTitle) },
                actions = {
                    TextButton(onClick = { showSettings = true }) { Text("Settings") }
                    TextButton(onClick = { showAbout = true }) { Text("About") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(containerColor = SdmColors.Indigo, contentColor = Color.White, onClick = {
                prefill = ""
                prefillError = null
                prefillChoice = null
                adding = true
            }) { Text("Add URL") }
        },
    ) { padding ->
        if (items.isEmpty() && converting.isEmpty()) {
            EmptyList(Modifier.padding(padding))
        } else {
            LazyColumn(
                // Below the title bar: it is see-through now (the glow), so rows must not slide under it.
                modifier = Modifier.padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(converting, key = { "c" + it.id }) { conversion -> ConversionRow(conversion, conversions) }
                items(items, key = { it.id }) { item -> DownloadRow(item, downloads, onConvert = { converts = item }) }
            }
        }
    }
    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
    if (showSettings) SettingsDialog(preferences, library, onDismiss = { showSettings = false })
    converts?.let { item ->
        ConvertDialog(item, onDismiss = { converts = null }) { format ->
            conversions.start(ConvertInput(item.savedUri!!, item.savedName ?: item.fileName ?: "download"), format)
            converts = null
        }
    }
    if (adding) {
        AddUrlDialog(
            initialUrl = prefill,
            initialError = prefillError,
            initialChoice = prefillChoice,
            onVideoPages = { preferences.setVideoPages(true) },
            videoPages = preferences.videoPagesEnabled,
            onDismiss = { adding = false },
            onAdd = { url, choice ->
                downloads.add(url, choice) // throws for a bad address: the dialog shows why
                adding = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
        )
    }
}

@Composable
private fun EmptyList(modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.sdm_logo), contentDescription = null, modifier = Modifier.size(96.dp))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.app_full_name), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_list),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AddUrlDialog(
    initialUrl: String,
    initialError: String?,
    initialChoice: VideoChoice?,
    onVideoPages: () -> Unit,
    videoPages: Boolean,
    onDismiss: () -> Unit,
    onAdd: (String, VideoChoice?) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    // The clipboard is read only when the user taps Paste: reading it by itself would show
    // Android's "SDM accessed the clipboard" notice (seen on the owner's phone, Android 16).
    var url by remember { mutableStateOf(initialUrl) }
    var error by remember { mutableStateOf(initialError) }
    var choice by remember { mutableStateOf(initialChoice) } // null: the file itself
    var notice by remember { mutableStateOf(false) }
    val videoLink = remember(url) { SharedLinks.looksLikeVideoPage(url.trim()) }
    // On these sites "File" would only save the web page itself (users' report: a YouTube link
    // became supported_browsers.html), so it is never used for them.
    val videoSite = remember(url) { SharedLinks.isVideoSite(url.trim()) }
    val chosen = choice ?: if (videoSite) VideoChoice.P720 else null
    if (notice) {
        VideoPagesNotice(onDismiss = { notice = false }) { onVideoPages(); choice = choice ?: VideoChoice.P720; notice = false }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add URL") },
        text = {
            Column {
            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    error = null
                },
                label = { Text("Address of the file") },
                isError = error != null,
                supportingText = { error?.let { Text(it) } },
                trailingIcon = {
                    TextButton(onClick = {
                        url = clipboard.getText()?.text?.trim().orEmpty()
                        error = null
                        if (videoPages && choice == null && SharedLinks.looksLikeVideoPage(url)) choice = VideoChoice.P720
                    }) { Text("Paste") }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (videoLink && !videoPages) { // off until turned on, also after a reinstall
                Text("This looks like a video page. SDM can save the video or its sound once video pages are on.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { notice = true }) { Text("Turn on video pages") }
            }
            if (videoPages) {
                // Download as (M15b): the file at this address, or a video page read by yt-dlp.
                Text("Download as", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!videoSite) FilterChip(selected = chosen == null, onClick = { choice = null }, label = { Text("File") })
                    for (option in VideoChoice.entries) {
                        FilterChip(selected = chosen == option, onClick = { choice = option }, label = { Text(option.label) })
                    }
                }
            }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (videoSite && !videoPages) { // ask first, then the user picks video or MP3
                    notice = true
                    return@TextButton
                }
                try {
                    onAdd(url, chosen)
                } catch (e: SdmException) {
                    error = e.message
                }
            }) { Text("Download") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DownloadRow(item: DownloadItem, downloads: Downloads, onConvert: () -> Unit) {
    val app = LocalContext.current.applicationContext as SdmApplication
    val deleteFile = io.github.conditionstech.sdm.library.rememberMediaDeleter { downloads.remove(item.id); app.library.refresh() }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = SdmColors.Glass, contentColor = SdmColors.Text)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                item.savedName ?: item.fileName ?: item.url,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                statusLine(item),
                style = MaterialTheme.typography.bodySmall,
                color = if (item.state == DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (item.state == DownloadState.DOWNLOADING || item.state == DownloadState.PAUSED) {
                Spacer(Modifier.height(8.dp))
                val total = item.totalBytes
                if (total != null && total > 0) {
                    LinearProgressIndicator(
                        progress = { (item.receivedBytes.toFloat() / total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                    )
                } else if (item.state == DownloadState.DOWNLOADING) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = 8.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                when (item.state) {
                    DownloadState.QUEUED, DownloadState.DOWNLOADING -> {
                        TextButton(onClick = { downloads.pause(item.id) }) { Text("Pause") }
                        TextButton(onClick = { downloads.cancel(item.id) }) { Text("Cancel") }
                    }
                    DownloadState.PAUSED -> {
                        TextButton(onClick = { downloads.resume(item.id) }) { Text("Resume") }
                        TextButton(onClick = { downloads.cancel(item.id) }) { Text("Cancel") }
                    }
                    DownloadState.FAILED -> {
                        TextButton(onClick = { downloads.resume(item.id) }) { Text("Retry") }
                        TextButton(onClick = { downloads.remove(item.id) }) { Text("Remove") }
                    }
                    DownloadState.COMPLETED -> {
                        if (item.savedUri != null && canConvert(item.savedName ?: item.fileName.orEmpty())) TextButton(onClick = onConvert) { Text("Convert") }
                        TextButton(onClick = { downloads.remove(item.id) }) { Text("Remove") }
                        item.savedUri?.let { uri ->
                            TextButton(onClick = { deleteFile(io.github.conditionstech.sdm.library.DeleteTarget(uri, item.savedName ?: item.fileName.orEmpty())) }) {
                                Text("Delete file", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    DownloadState.CANCELLED ->
                        TextButton(onClick = { downloads.remove(item.id) }) { Text("Remove") }
                }
            }
        }
    }
}

/** "Downloading · 4 connections · 1.2 MB of 5.0 MB · 300.0 KB/s", and so on. */
internal fun statusLine(item: DownloadItem): String {
    val size = buildString {
        append(Units.formatSize(item.receivedBytes.toDouble()))
        item.totalBytes?.let { append(" of ").append(Units.formatSize(it.toDouble())) }
    }
    return when (item.state) {
        DownloadState.QUEUED -> "Waiting"
        DownloadState.DOWNLOADING -> if (item.stage != null) "${item.stage} · $size" else if (item.videoChoice != null && item.fileName == null) "Reading the video page…" else buildList {
            add(if (item.connections > 1) "Downloading · ${item.connections} connections" else "Downloading")
            add(size)
            item.bytesPerSecond?.takeIf { it > 0 }?.let { add(Units.formatSpeed(it)) }
        }.joinToString(" · ")
        DownloadState.PAUSED -> "Paused · $size"
        DownloadState.COMPLETED -> buildString {
            append("Completed · ").append(Units.formatSize(item.receivedBytes.toDouble())).append(" · in Download/SDM")
            if (item.unconfirmedSize) append(" · the server didn't say the size, so completeness can't be confirmed")
        }
        DownloadState.FAILED -> item.error ?: "Failed"
        DownloadState.CANCELLED -> "Cancelled"
    }
}

/** About: the app's name and version only (owner's choice). Licences are in the release's NOTICE. */
@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_full_name)) },
        text = { Text("Version ${BuildConfig.VERSION_NAME}") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Converting a finished download (M15a): the three formats, explained. */
@Composable
private fun ConvertDialog(item: DownloadItem, onDismiss: () -> Unit, onChoose: (ConvertFormat) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Convert") },
        text = {
            Column {
                Text(item.savedName ?: item.fileName.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                for (format in ConvertFormat.entries) {
                    TextButton(onClick = { onChoose(format) }, modifier = Modifier.fillMaxWidth()) {
                        Text(format.label, modifier = Modifier.fillMaxWidth())
                    }
                }
                Text(
                    "The result goes to Download/SDM; the original stays as it is.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConversionRow(conversion: Conversion, conversions: Conversions) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = SdmColors.Glass, contentColor = SdmColors.Text)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                conversion.savedName ?: conversion.targetName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp),
            )
            Spacer(Modifier.height(4.dp))
            val line = when (conversion.state) {
                ConversionState.RUNNING -> "Converting to ${conversion.format.name} · ${(conversion.progress * 100).toInt()}%"
                ConversionState.COMPLETED -> "Converted · in Download/SDM"
                ConversionState.FAILED -> conversion.error ?: "Conversion failed"
                ConversionState.CANCELLED -> "Conversion cancelled"
            }
            Text(
                line,
                style = MaterialTheme.typography.bodySmall,
                color = if (conversion.state == ConversionState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (conversion.state == ConversionState.RUNNING) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { conversion.progress }, modifier = Modifier.fillMaxWidth().padding(end = 8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (conversion.state == ConversionState.RUNNING) {
                    TextButton(onClick = { conversions.cancel(conversion.id) }) { Text("Cancel") }
                } else {
                    TextButton(onClick = { conversions.dismiss(conversion.id) }) { Text("Dismiss") }
                }
            }
        }
    }
}

/** Settings: video pages (M15b), off until the user accepts the notice. */
@Composable
private fun SettingsDialog(preferences: Preferences, library: MediaStoreLibrary, onDismiss: () -> Unit) {
    var notice by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SettingSwitch(
                    "Download from video pages",
                    "Adds 720p, 1080p, MP3 and M4A to Add URL, using the yt-dlp built into SDM.",
                    preferences.videoPagesEnabled,
                ) { on -> if (on) notice = true else preferences.setVideoPages(false) }
                Spacer(Modifier.height(16.dp))
                SettingSwitch(
                    "Save English subtitles with videos",
                    "When a video page has English subtitles (YouTube can translate them), the player shows them.",
                    preferences.saveSubtitles,
                    preferences::changeSaveSubtitles,
                )
                Spacer(Modifier.height(16.dp))
                Text("Look", style = MaterialTheme.typography.titleMedium, color = SdmColors.Sky)
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val modes = io.github.conditionstech.sdm.ui.ThemeMode.entries
                    modes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = preferences.theme == mode,
                            onClick = { preferences.changeTheme(mode) },
                            shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(index, modes.size),
                            icon = {},
                        ) { Text(mode.label, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                MediaFilterSettings(preferences, library)
                Spacer(Modifier.height(16.dp))
                WhisperSettings()
                Spacer(Modifier.height(16.dp))
                OpenSubtitlesSettings(preferences)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    if (notice) {
        VideoPagesNotice(onDismiss = { notice = false }) { preferences.setVideoPages(true); notice = false }
    }
}

/** What to know before turning video pages on (M15b): from Settings, or from a video link in Add URL. */
@Composable
private fun VideoPagesNotice(onDismiss: () -> Unit, onAccept: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Before you turn this on") },
        text = {
            Text(
                "Video pages are read with yt-dlp, built into SDM. You are responsible for following each " +
                    "site's terms and for having the right to download what you save.\n\n" +
                    "SDM never uses your accounts, cookies or logins, and can't download DRM-protected " +
                    "videos or anything behind a paywall.",
            )
        },
        confirmButton = { TextButton(onClick = onAccept) { Text("I understand, turn on") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SettingSwitch(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * M18c: the user's own OpenSubtitles.com API key, and an optional sign-in for more downloads a
 * day. The password is sent once to OpenSubtitles and never stored; only the token is kept.
 */
@Composable
private fun OpenSubtitlesSettings(preferences: Preferences) {
    val app = LocalContext.current.applicationContext as SdmApplication
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(preferences.openSubtitlesKey) }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Text("OpenSubtitles (find subtitles online)", style = MaterialTheme.typography.titleSmall)
    Text(
        "Create a free account and API key at opensubtitles.com (Profile, API consumers), then paste the key here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = key,
        onValueChange = { key = it.trim(); preferences.changeOpenSubtitlesKey(it) },
        label = { Text("API key") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    val signedIn = preferences.openSubtitlesUser
    if (signedIn != null) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Signed in as $signedIn", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { preferences.setOpenSubtitlesLogin(null, null) }) { Text("Sign out") }
        }
    } else {
        Text(
            "Optional: sign in for more downloads a day. SDM keeps the sign-in, not the password.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            password,
            { password = it },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(
            enabled = !busy && key.isNotBlank() && user.isNotBlank() && password.isNotEmpty(),
            onClick = {
                busy = true
                status = null
                scope.launch {
                    try {
                        val client = app.openSubtitles() ?: throw SubtitleException("Paste your API key first.")
                        val token = client.login(user.trim(), password)
                        preferences.setOpenSubtitlesLogin(user.trim(), token)
                        password = ""
                    } catch (e: SubtitleException) {
                        status = e.message
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text(if (busy) "Signing in…" else "Sign in") }
    }
    status?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}

/** "Filter audio files" (like Mi Music): by size, by length and by folder, for Music and Videos. */
@Composable
private fun MediaFilterSettings(preferences: Preferences, library: MediaStoreLibrary) {
    val filter = preferences.mediaFilter
    var choosingFolders by remember { mutableStateOf(false) }
    Text("Filter audio and video files", style = MaterialTheme.typography.titleMedium, color = SdmColors.Sky)
    Spacer(Modifier.height(8.dp))
    SettingSwitch("By size", "Filter out small audio and video files", filter.bySize) {
        preferences.changeMediaFilter(filter.copy(bySize = it))
    }
    if (filter.bySize) {
        var kb by remember { mutableFloatStateOf(filter.minKb.toFloat()) }
        Text("Hide files smaller than ${MediaFilter.sizeLabel(kb.toInt())}", style = MaterialTheme.typography.bodyMedium)
        SliderRow("0 KB", "2 MB") {
            Slider(
                kb, { kb = it }, Modifier.weight(1f), valueRange = 0f..MediaFilter.MAX_KB.toFloat(),
                onValueChangeFinished = { preferences.changeMediaFilter(preferences.mediaFilter.copy(minKb = kb.toInt())) },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    SettingSwitch("By length", "Filter out short audio and video files", filter.byLength) {
        preferences.changeMediaFilter(filter.copy(byLength = it))
    }
    if (filter.byLength) {
        var seconds by remember { mutableFloatStateOf(filter.minSeconds.toFloat()) }
        Text("Hide files shorter than ${MediaLibrary.formatDuration(seconds.toLong() * 1000).ifEmpty { "0:00" }}", style = MaterialTheme.typography.bodyMedium)
        SliderRow("0 sec", "5 mins") {
            Slider(
                seconds, { seconds = it }, Modifier.weight(1f), valueRange = 0f..MediaFilter.MAX_SECONDS.toFloat(),
                onValueChangeFinished = { preferences.changeMediaFilter(preferences.mediaFilter.copy(minSeconds = seconds.toInt())) },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { choosingFolders = true }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("By folder", style = MaterialTheme.typography.bodyLarge)
            val hidden = filter.hiddenFolders.size
            Text(
                if (hidden == 0) "Choose folders to display" else "$hidden hidden",
                style = MaterialTheme.typography.bodySmall,
                color = SdmColors.Muted,
            )
        }
        Text("\u203A", style = MaterialTheme.typography.headlineSmall, color = SdmColors.Muted)
    }
    if (choosingFolders) {
        // The lists load when Music or Videos is first opened; Settings may come first. Without
        // access SDM sees only its own files, so the chooser asks for it (once, like the tabs).
        val missing = MediaKind.entries.filter { library.access(it) == MediaStoreLibrary.Access.OWN_FILES }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { library.refresh() }
        LaunchedEffect(Unit) {
            library.refresh()
            if (missing.isNotEmpty()) ask.launch(missing.flatMap { library.permissionsFor(it).toList() }.toTypedArray())
        }
        val songs by library.songs.collectAsState()
        val videos by library.videos.collectAsState()
        FolderChooser(MediaFilter.folders(songs + videos), filter.hiddenFolders, onDismiss = { choosingFolders = false }) { hidden ->
            preferences.changeMediaFilter(preferences.mediaFilter.copy(hiddenFolders = hidden))
            choosingFolders = false
        }
    }
}

@Composable
private fun SliderRow(start: String, end: String, slider: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(start, style = MaterialTheme.typography.bodySmall, color = SdmColors.Muted)
        slider()
        Text(end, style = MaterialTheme.typography.bodySmall, color = SdmColors.Muted)
    }
}

private val FOLDER_COLOURS = listOf(Color(0xFF9B30FF), Color(0xFFFF3D6E), Color(0xFFF5A623), Color(0xFF2EC4B6), Color(0xFF4F8EF7))

/** Every folder with music or videos; untick one to hide it. Nothing changes until the tick (top right). */
@Composable
private fun FolderChooser(folders: List<Pair<String, Int>>, hidden: Set<String>, onDismiss: () -> Unit, onDone: (Set<String>) -> Unit) {
    var hiding by remember { mutableStateOf(hidden) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = SdmColors.Background, contentColor = SdmColors.Text) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Text("\u2039", style = MaterialTheme.typography.headlineMedium) }
                    Text("Choose folders to display", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    // Folders that no longer exist are dropped from the hidden list.
                    TextButton(onClick = { onDone(hiding.intersect(folders.map { it.first }.toSet())) }) { Text("Done") }
                }
                if (folders.isEmpty()) {
                    Text("No music or videos found. If SDM may not see your media, allow it in Android's settings for SDM (Permissions, Music and audio, Photos and videos).", Modifier.padding(24.dp), color = SdmColors.Muted)
                }
                LazyColumn {
                    itemsIndexed(folders) { index, (folder, count) ->
                        val shown = folder !in hiding
                        Row(
                            Modifier.fillMaxWidth().clickable { hiding = if (shown) hiding + folder else hiding - folder }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(FOLDER_COLOURS[index % FOLDER_COLOURS.size]),
                                contentAlignment = Alignment.Center,
                            ) { Icon(painterResource(R.drawable.ic_folder), null, tint = Color.White) }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(folder.trimEnd('/').substringAfterLast('/').ifEmpty { "Phone storage" }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("$count", style = MaterialTheme.typography.bodySmall, color = SdmColors.Muted)
                                Text("/storage/emulated/0/$folder", style = MaterialTheme.typography.bodySmall, color = SdmColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(checked = shown, onCheckedChange = { hiding = if (it) hiding - folder else hiding + folder })
                        }
                    }
                }
            }
        }
    }
}

/** M18d: the downloaded Whisper models, each with Delete (they are 60 and 190 MB). */
@Composable
private fun WhisperSettings() {
    val app = LocalContext.current.applicationContext as SdmApplication
    var installed by remember { mutableStateOf(app.whisperModels.installed()) }
    val job by app.subtitleMaker.job.collectAsState()
    Text("Subtitles made on this phone (Whisper)", style = MaterialTheme.typography.titleMedium)
    if (installed.isEmpty()) {
        Text(
            "No model downloaded. In the video player, Subtitles, “Make English subtitles on this phone” downloads one when you first use it.",
            style = MaterialTheme.typography.bodySmall,
            color = SdmColors.Muted,
        )
    }
    installed.forEach { model ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${model.label} model", style = MaterialTheme.typography.bodyLarge)
                Text(MediaFilter.sizeLabel((model.bytes / 1024).toInt()), style = MaterialTheme.typography.bodySmall, color = SdmColors.Muted)
            }
            TextButton(
                enabled = job?.running != true,
                onClick = { app.whisperModels.delete(model); installed = app.whisperModels.installed() },
            ) { Text("Delete") }
        }
    }
}

