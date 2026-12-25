# Changelog

All notable changes to SDM are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow semantic versioning
while SDM is in 0.x.

## [Unreleased]

## [android-1.3.1] - 2026-12-25

SDM for Android 1.3.1 (fixes from users' reports).

- "Delete file" in Downloads no longer closes SDM. Android's own delete question accepts only songs,
  videos and pictures and threw an error for SDM's downloads; SDM now asks by itself and deletes
  the file it saved.
- A YouTube, Facebook, Instagram... link is never saved as a web page ("supported_browsers.html")
  any more: Download first offers to turn on video pages, then saves 720p, 1080p, MP3 or M4A.
- An error while joining a video or making an MP3 now shows a message with Retry, instead of closing SDM.
- Convert is offered only for video and sound files, and says so when a file isn't one.
- A download that starts just as another one finishes can no longer make Android close SDM.

## [1.5.1] - 2026-12-25

### Fixed

- **A login page saved as your PDF** (the owner's admit card, 2026-12-23): when a site sends a
  web page instead of a PDF, ZIP, video..., SDM says so and saves nothing. If it was a login
  page, the browser downloads that site's files itself for the next 30 days, as it is signed
  in; right-click > Download with SDM still uses SDM (ADR-0031).
- **Stripe invoices and receipts** (the owner's report, 2026-12-25) failed with "interrupted
  by a network error": Stripe sends a security header longer than SDM accepted. The limit is
  now 64 KB a header, and an answer SDM really can't read says so instead of being retried.

## [1.5.0] - 2026-12-23

### Added

- **Moving colours:** large soft clouds of colour drift slowly behind the main
  window, under see-through panels, in the light and dark looks, like SDM for Android. They
  pause while the window is minimised, hidden or not in use. Settings > General > Moving
  colours: Same as Windows (they stand still if Windows' animations are off), On, or Off.

### Changed

- The list redraws only the rows that move, 30 times a second instead of the whole list 60
  times: showing one download took 33 % of a processor core, and now 3 % (13 % with the
  moving colours).
- Status colours and quiet grey text have more contrast.

## [android-1.3.0] - 2026-12-23

SDM for Android 1.3.0 (lyrics in your letters, YouTube downloads fixed).

- Music remembers the last queue, song and place after SDM is closed, and keeps Repeat and Shuffle.
- Lyrics: songs saved from video pages are found much more often (titles with "__", both
  Bangla and English names, "slowed" versions), in Bengali letters when LRCLIB.net has them.
  A song that only shares its name with another no longer gets that song's lyrics.
- Lyrics come sooner: searches run at once, the next song's are looked up while Lyrics is open,
  and Whisper's lines appear as they are heard. "Wrong?" drops lyrics that don't fit.
- Whisper lyrics: choose the song's language (guessed from the title). Nonsense lines (wrong
  letters, one sound repeated) are dropped, and when the song can't be understood, SDM says so instead of showing wrong words.
- Whisper is faster: fewer threads that no longer wait for the phone's slow cores (a test minute with Fast:
  12 s instead of 21 s), no retries on singing it can't understand, and it gives up after a minute
  and a half of nonsense.
- Bangla songs have their own speech model (Bengali.AI's Whisper medium, 540 MB, downloaded only
  when asked), which gets far more words right. SDM cuts the song at quiet moments and
  times each word to build the lines (ADR-0029). Fast and Better still write Bangla without
  it, by listening for Hindi and writing Bengali letters, with many wrong words.
- Skipping songs quickly no longer saves one song's lyrics for the next. Lyrics already saved from
  LRCLIB are checked once more, and replaced when they belong to another song.
- Lyrics in Urdu, Punjabi and every other script are shown in English letters, as Hindi already
  was. Bangla stays in Bengali letters. The next song's lyrics open at their first line.
- Video pages: YouTube downloads no longer crawl at about 30 KB/s (streams are asked for as a byte
  range), and a link YouTube refuses (403) is swapped for a fresh one. yt-dlp 2026.12.12.
- A video link in Add URL offers "Turn on video pages" right there, and a pasted one starts on 720p.
- The third-party notices now include whisper.cpp's licence (MIT).
- The download notification says "Making the MP3…" or "Joining video and sound…" instead of stopping at the last megabyte.
- Writing lyrics no longer says "Downloading the Whisper model" when the model is already there.
- Pausing a download the moment it starts no longer leaves it stuck on "downloading".
- The music notification shows the song's cover (or a tile in the glow's colours), so it isn't plain white.
- The glow is now big clouds of colour that fill the whole screen and blend, brighter and
  quicker on the beat, with see-through cards and bars over them.

## [android-1.2.0] - 2026-12-04

SDM for Android 1.2.0 (M18d Whisper subtitles, lyrics, themes).

- M18d: make English subtitles on the phone (whisper.cpp v1.9.6, built into SDM). The player's
  Subtitles menu offers "Make English subtitles on this phone": the video's speech is decoded
  to 16 kHz mono and turned into English text in 5-minute pieces, saved after each piece, with
  a notification and Cancel. Models download only when asked (base 60 MB "Fast", small 190 MB
  "Better"), are checked against fixed SHA-256 values and can be deleted in Settings. The
  owner checked it on a Japanese video on their phone.
- Song lyrics in Now Playing: timed lines scroll with the music and the sung line lights up
  (tap a line to jump there), in any language. From the song file's own tag, LRCLIB.net (only
  title, artist, album and length are sent), a picked .lrc file, or Whisper on the phone.
- Lyrics: Hindi script is shown in English letters (Bangla and English as they are); long-press
  a line to fix its spelling; ±0.5 s to line them up; songs saved from YouTube are found by the
  parts of their title. Whisper writes lyrics in shorter lines.
- The moving glow pulses with the music's loudness (measured on the phone, no microphone).
- MP3 from a video page: the conversion takes seconds instead of over 30 s.
- Delete permanently: long-press a song or video, or "Delete file" on a finished download;
  Android asks to confirm.
- Light and dark themes (Settings → Look: as the phone, light, dark) and a slow moving glow of
  colours behind the screen titles.
- Music and Videos: a filter like the phone's music app: hide files under a size (0-2 MB) or
  length (0-5 min), and choose which folders show (with counts).
- A calmer now-playing screen: the artwork breathes slowly and the blurred background drifts.
- Video-page downloads say "Joining video and sound…" (or "Making the MP3…", "Saving to
  Download/SDM…") at the end instead of a falling speed.
- yt-dlp 2026.11.23 (2026.10.26 said YouTube videos were "not available").
- Debug builds install beside the release app ("SDM test", package suffix `.debug`).

## [1.4.1] - 2026-12-04

### Added

- **Animations:** progress bars glide instead of jumping; a new download glows blue, a
  finished one green and a failed one red for a moment; the details panel fades in on a new
  selection. Settings > General can turn them off.

## [1.4.0] - 2026-12-04

### Added

- **One-click setup for video downloads and Convert:** SDM now fetches yt-dlp, ffmpeg and
  Deno itself (Tools > Set up video downloads, or offered the first time you choose a video),
  checks each file's published SHA-256 and keeps them in its own folder. No more winget.
  Tools > Update video tools gets newer versions (ADR-0028).

## [android-1.1.0] - 2026-11-24

SDM for Android 1.1.0 (M17 players, M18 subtitles).

- M17a: Music and Videos tabs: the phone's songs (by songs, albums, artists, folders) and
  videos, with search and sorting; Android's media permission is asked from a card, never at
  install.
- M17b: the music player: queue, shuffle, repeat, background play with notification and
  lock-screen controls, playlists (create, rename, delete, add by long-press or from Now
  Playing), and a sleep timer (15-90 minutes, custom 1-1440, end of song; 10 s fade-out).
- M17c: the video player: full screen, swipes for brightness, volume and seeking, double-tap
  to skip 10 s, speed, a touch lock, and resume where you left off.
- M18: English subtitles. The player's Subtitles menu lists subtitles inside the file (English
  is chosen by itself), loads .srt/.vtt files, and finds English subtitles on OpenSubtitles.com
  (your own free API key in Settings). Video-page downloads also save the page's English
  subtitles where the site allows it (YouTube refuses subtitle files without its anti-bot
  token, so not YouTube). Saved subtitles load by themselves and can be moved 0.5 s.
- Video pages: the original audio track is always chosen over dubbed ones (a YouTube MP3 came
  out dubbed).
- A new dark design led by album art (the owner's choice); fixed dark-on-dark text in Now
  Playing, dimmed download titles and the Add URL button's text.

## [android-1.0.0] - 2026-11-23

SDM for Android 1.0.0, the first Android release (M14, M15). The entries below record how it
was built.

- M14 started: SDM for Android (ADR-0023). M14a: the `android/` Gradle project (Kotlin,
  Jetpack Compose, Android 10+) with the hexagon logo; a debug APK builds and GitHub Actions
  builds it on every push.
- M14b: the Android download engine: the same URL, network-policy and file-name rules as
  the Windows app, a single-connection download with retries and cancel, 39 tests.
- M14c: the Android engine resumes (Range + If-Range, never stitching two versions) and
  splits big files over up to 8 connections, with fallback, per-part retries and dynamic
  splitting; 69 tests.
- M14d: the Android app's download list: Add URL, pause, resume, cancel, remove, a progress
  notification while downloads run in the background, the history, and finished files in
  Download/SDM.
- M14e: "Download with SDM" in Android's share menu opens Add URL with the shared link; at
  most 3 downloads run at once and the rest wait their turn.
- M15a: the Android converter: Convert a finished download to MP4 or M4A (no quality loss) or
  MP3 (LAME), with progress, Cancel and notifications; Python 3.13, yt-dlp and LAME are now
  inside the app (About lists them and their licences).
- M15b: video pages on Android (Settings, off by default, with a terms notice): 720p, 1080p,
  MP3 or M4A from a page's address; yt-dlp lists the streams and SDM's own engine downloads
  them, then Android joins them.
- Video pages: Facebook and Instagram videos now download (their ready-made MP4s were being
  skipped), AV1 video on Android 14+, and "720p" works for portrait videos.
- M14f: SDM for Android 1.0.0 is prepared for release (signed APK from GitHub Actions on an
  `android-v*` tag); About shows the name and version only; a conversion whose original was
  deleted says so.
- M15c: sharing a video page to SDM starts Add URL on 720p (or says how to turn video pages on).

## [1.3.3] - 2026-11-22

### Fixed

- **Selecting with the mouse:** press in the empty space under the list and drag to draw a
  box, as in File Explorer; every row it touches is selected (Ctrl or Shift adds to the
  selection).

## [1.3.2] - 2026-11-22

### Added

- **HTTP proxy (optional, off by default):** Settings > Connections can send downloads and
  video pages through a proxy you trust, such as a BDIX proxy from your ISP. SDM still checks
  every destination itself (ADR-0022).
- **Select several downloads** (Ctrl- or Shift-click, Ctrl+A or Downloads > Select all) and
  remove them together; choose **Remove from list** (files stay) or **Remove and delete
  files** (finished files go to the Recycle Bin).

### Fixed

- The Status column was cut off at the window's edge; it now has a fixed, readable width.
- A video converting to MP3 (or merging) looked stuck at its last speed; its status now says
  "Converting to MP3…" or "Merging video and audio…".

## [1.3.1] - 2026-11-22

### Changed

- **One download:** each release is a single `SDM-<version>.zip` holding the installer, the
  Chromium extension and their checksums.

### Fixed

- **Facebook feed videos** (the owner's report, 2026-11-22): the SDM button sent
  `facebook.com/`, which holds no single video. It now finds the post's own address
  (`/posts/`, `/videos/`, `/share/v/`, `permalink.php`); on a home feed with no post nearby it
  says "Open the video first" instead of sending a download that can only fail.

## [1.3.0] - 2026-11-22

### Added

- **Download images with SDM:** right-click any picture (Instagram, Pinterest, any page) and
  choose Download with SDM; a picture inside a link sends the picture.
- **Login for video pages (optional, off by default):** Settings > Media can let yt-dlp use one
  browser's login (Firefox works best) for videos that need it, such as Facebook and Instagram
  posts. SDM explains when a browser is open or protects its login on Windows.
- **The SDM button on feeds** (TikTok, Pinterest boards, profiles) sends the clicked video's own
  post instead of the feed's address.
- A clear hint when YouTube needs yt-dlp's helper: `winget install DenoLand.Deno`.
- The Edge Add-ons kit: a privacy policy (`PRIVACY.md`), store texts and images.

### Fixed

- **MP3 chosen, a .webm marked Completed** (the owner's report, 2026-11-22): when yt-dlp can't
  convert the audio (no ffmpeg), SDM now says so and Retry converts it after installing ffmpeg.

- **Telegram Web downloads failed in SDM** (reported by the owner, 2026-10-28). Telegram Web
  builds each file inside its open tab and gives the browser an address only that tab can
  answer; asked directly, `web.telegram.org/k/d/...` redirects to the app's HTML page. The
  extension now leaves downloads from `web.telegram.org` to the browser.
- **A plain reason when a page has no video** (reported by the owner with Facebook's feed and
  a story, 2026-10-28). The video button sends the address of the page it is on; on a feed
  that is the feed's address, and yt-dlp finds no video there ("Unsupported URL"). SDM now
  says to open the video on its own page, and that stories and private posts need a login,
  instead of "yt-dlp doesn't know how to download from this page".

## [1.2.1] - 2026-10-27

### Fixed

- **"Add to Chrome" seemed to do nothing** (reported by the owner, 2026-10-27). The button
  opens the browser and copies the extension's folder, but the browser showed a blank new tab:
  Chrome and Edge refuse to open their own extensions page for another program. The steps now
  start with typing `chrome://extensions` (or `edge://`, `brave://`) in the address bar, and no
  longer say the page opened.
- **"Specified native messaging host not found" after reinstalling SDM** (reported by the
  owner and some users, 2026-10-27). Uninstalling SDM removes its browser registration, and
  reinstalling never put it back: the welcome assistant runs only once and its "done" flag
  survives the uninstall. SDM now remembers which browsers you connected and, at every start,
  re-registers any whose registration is missing or points at a program that isn't there. An
  SDM upgraded from 1.2.0 adopts what is registered, or asks once (the assistant's browsers
  page) if nothing is. The extension's message now says to open SDM or run Help > Setup
  assistant, instead of only "quit Chrome completely".

### Changed
- M13 marked done: the owner reported the 1.2.0 checks done (install, the new icon, adding
  the extension with the assistant, the button over videos, a normal link opening SDM). This
  also closes the install checks left open in M11 and M12 (roadmap).

## [1.2.0] - 2026-10-26

### Added

- **The SDM button over videos:** a small SDM button at the top-right of a playing or hovered
  video; click it and SDM asks the quality. Turn it on in the extension's panel ("Show the
  SDM button on videos"); the browser asks for page access first.
- **The extension comes with SDM:** the installer puts it in `SDM\extension`, and the welcome
  assistant's "Add to Chrome / Edge / Brave" opens the browser's extensions page, copies the
  folder and shows three steps. Help > Add the browser extension. Updating SDM also updates
  the extension after the browser restarts.

### Changed

- **SDM's own logo** (a download arrow on a blue hexagon) for SDM.exe, the installer, the
  window, the tray and the extension, instead of the Python icon.
- **A refreshed window:** toolbar icons with labels, a sidebar (All, Downloading, Finished,
  Unfinished and each file type, with counts) instead of the category box, a file-type icon
  per download, coloured status, a two-column details panel, and a cleaner Add URL with
  quality buttons (720p, 1080p, 4K, MP3, M4A) and the rarely used options folded away.
- The Firefox package needs Firefox 128 or newer (for the video button's permission).

- M12 (media) marked done; the owner's install check of 1.1.0 and "Download this video" in a
  real browser are still to be recorded (roadmap).

## [1.1.0] - 2026-10-26

### Added

- **Download this video with SDM** in the browser extension (right-click on a page or a
  video, or the toolbar panel's button): sends the page to SDM, which opens Add URL ready for
  a video at the quality you chose last time. New permission `activeTab` (no install warning).
- M12b: optional **video-page downloads** with yt-dlp (off until turned on in Settings > Media,
  after a notice): Add URL can download a page as 720p, 1080p or 4K MP4, or as MP3/M4A audio.
  They appear in the list with pause, resume and cancel. yt-dlp is installed separately
  (`winget install yt-dlp.yt-dlp`). History schema version 7. ADR-0020.
- M12a: **Convert** a file to MP3, M4A or MP4 with ffmpeg (Tools > Convert file…, or
  Convert… on a finished download): a new file next to the original, with progress and
  Cancel. ffmpeg is installed separately (`winget install Gyan.FFmpeg`) and found
  automatically, or set in Settings > Media. ADR-0020.
- M11 (open-source release) marked done; the owner's 1.0.2 upgrade and click-to-SDM checks in
  Chrome and Edge are still to be recorded (roadmap).

## [1.0.2] - 2026-10-25

### Fixed

- After installing an update over an older SDM, Help > About showed the old version: the
  installer kept the previous version's program files. It now removes them first (your
  downloads and settings are kept). Found by the owner when installing 1.0.1 over 1.0.0.

## [1.0.1] - 2026-10-25

### Changed

- The browser extension sends downloads to SDM from the moment it is installed: clicking a
  download opens SDM's dialog instead of the browser's Save As. It now asks for the
  "Manage your downloads" permission at install; the switch in its toolbar panel turns
  capture off (downloads then stay in the browser) and on again. Owner's choice; ADR-0015.

## [1.0.0] - 2026-10-25

### Added

- M11d: GitHub Actions checks on every push and pull request, and a release workflow that
  publishes the installer and extension packages with SHA-256 checksums when a version is tagged.
- M11c: the extension works in Chrome, Edge, Brave and Firefox, with a fixed extension ID, so
  SDM registers itself for every browser without typing anything; extension packages for
  GitHub, Edge Add-ons and Firefox Add-ons (`scripts/build_extensions.py`).
- M11b: light and dark themes (following Windows), progress bars, a details panel and a
  welcome assistant (download folder, appearance, browsers).
- M11a, open source: Apache License 2.0 (`LICENSE`, `NOTICE`), version 1.0.0, a public
  README, `CONTRIBUTING.md` and `SECURITY.md`.
- M10 done: the owner installed SDM 0.1.0 with the per-user installer, verified a download,
  captured one from Chrome through the installed helper, and uninstalled it cleanly.
- SDM warns at startup when it runs as administrator (Chrome's helper can't reach it then),
  and the browser helper writes its warnings to `%LOCALAPPDATA%\SDM\logs\bridge-host.log`.
- M10c, packaging: `scripts/build_release.py` builds `dist\SDM` with PyInstaller (SDM.exe,
  sdm-bridge-host.exe, THIRD-PARTY-NOTICES.txt) and, with `--installer`, a per-user Inno
  Setup installer (`packaging\sdm.iss`). Help > Set up / Remove Chrome integration registers
  the installed host. ADR-0018.
- M10b: `scripts/check_all.py` (every check, one summary) and `scripts/perf/measure.py`
  (local performance measurements, results in docs/research/performance-m10.md).
- M10a, hardening: fuzz tests for every parser of untrusted data; a log file
  (`%LOCALAPPDATA%\SDM\logs\sdm.log`, rotated, addresses redacted); a crash safety net;
  Help > Open log folder and About SDM. ADR-0017.
- M9 done: in the owner's own SDM, a python.org download held to 1 MB/s finished "Completed ·
  verified" with a matching SHA-256, a Windows notification and a working Show in folder.
- M9b, the window: Tools > Settings (default folder, remember the last folder, connections
  per download, speed limit, notifications, keep running in the tray), a SHA-256 box in Add
  URL, a tray icon with Pause all / Resume all / Quit, Windows notifications, a right-click
  menu with Show in folder, Copy address and Verify checksum, total speed in the status bar,
  and a remembered window layout. No "Open file", by design.
- M9a, the engine: one speed limit shared by every download and connection, connections per
  download, SHA-256 checks of finished files (history schema version 6), saved preferences.
  ADR-0016, spec FEAT-008; 58 new tests (628 in total).
- M8 done: in the owner's own Chrome, a captured python.org download went to SDM with the
  browser's name and page, and matched python.org's SHA-256.
- M8b, the browser: opt-in automatic capture from the extension's toolbar panel (asks
  Chrome for the `downloads` permission when turned on), a minimum size, hand-back to
  Chrome when SDM can't take a download, right-click on video and audio players, and the
  Add URL dialog showing the browser's name, size, type and page host.
- M8a, the engine: message version 2 with optional referrer, file name, size, type and
  source; the Referer sent the way browsers do on every request; the browser's name used
  when the server gives none; history schema version 5. ADR-0015, spec FEAT-007;
  85 new Python tests (570 in total) and 36 extension tests.

- M7 done: the owner's Chrome check passed (a handoff started SDM when it was closed, and a
  python.org download sent from Chrome completed). Setup guidance now says to restart
  Chrome completely after registering, and `scripts/chrome_bridge_check/check.mjs` checks
  the registration in a throwaway headless Chrome.
- M7, browser handoff: a Chrome extension (Manifest V3, `contextMenus` and
  `nativeMessaging` only) adds "Download with SDM" to links. A native messaging host
  (`com.sdm.bridge`) checks the message against a strict schema and passes it to SDM over a
  named pipe authenticated with a per-user key, starting SDM if needed. SDM opens Add URL
  filled in for the user to confirm, and now runs as a single instance.
  `python -m sdm.bridge.install` registers the host for one extension ID. ADR-0014, spec
  FEAT-006; 90 new Python tests (485 in total) and 12 extension tests.
- M6b, the window: Queue menu (Start now, Move to top/up/down/bottom), Scheduler dialog
  (downloads at once, times and days, category subfolders), "Start the download now" in
  Add URL, a Category column and a category filter. Upgrading to schema 4 labels existing
  entries by file name. Spec FEAT-005; 6 new tests (395 in total).
- M6a, the queue: a pure planner (`sdm.scheduler.queue`) decides which waiting downloads start
  and which go back to waiting: queue order, a limit of 1-8 (default 3), a schedule (start and
  stop times, days, overnight windows), Start now, and automatic retries for temporary
  failures after about 1, 5 and 15 minutes. Categories by file type, with optional IDM-style
  subfolders (off by default). History schema version 4 (queue columns, settings table).
  The controller's `pump()` is now the only place that starts downloads (ADR-0013).
  46 new tests (389 in total).
- M5b: dynamic splitting (a free connection takes over half of the part with the most left;
  `DownloadSettings.dynamic_splitting`), and the connection count in the window's status
  ("Downloading · 8 connections"). Spec FEAT-004; 6 new tests (343 in total).
- M5a, segmented downloads: big files from servers that support ranges and give a version tag
  are downloaded over up to 8 connections at once (parts of at least 1 MiB, files of at least
  2 MiB). Parts are accepted only from exact `206` replies; doubt falls back to one connection;
  a dropped part retries only its own range. One pre-sized, sparse partial file. The parts map
  is saved (history schema version 3) after an off-thread `fsync`, so split downloads pause,
  survive a crash, and resume part by part (ADR-0012). New `sdm.core.segments` and
  `sdm.engine.segmented`.
- `MockServer.ranged`: bounded ranges, per-connection `rate`, `wrong_range_at`, `cut_once`,
  `changed_after`. 44 new tests (337 in total).
- M4b, the window: Pause, Resume (Retry for failed downloads), Resume all, and Cancel for
  paused entries. A question before pausing on a server that can't resume. Status tooltips
  say whether Resume continues or starts over. The status bar counts paused downloads.
  Spec FEAT-003; 5 new tests (293 in total).
- Tests: `no_blocking_dialogs` fixture (an unexpected message box fails instead of hanging).
- M4a, resume: downloads continue from their partial file with `Range` + `If-Range` (ETag or
  Last-Modified), or a 64-byte overlap check when the server gives no version tags. Only an
  exact `206` continues; anything else restarts cleanly (ADR-0011). Retries continue instead
  of restarting. New `paused` state; pause keeps the partial file, cancel deletes it, quitting
  pauses. Interrupted, paused and failed entries can be resumed. History schema version 2
  (partial-file path, version tags, resumable), upgraded in place. Controller `pause`,
  `resume`, `resume_all`; manager `pause` and `PartialSaved`/`Paused` events.
- `MockServer.ranged` test route; 45 new tests (288 in total).
- M3b, the window: Add URL dialog (Ctrl+N) with a "you downloaded this before" warning, a
  live download table (name, size, percent, speed, time left, status), Cancel, Remove from
  list (keeps the file), a status bar summary, a question before quitting with downloads
  running, and startup notices for interrupted entries or a recovered history. New
  modules: `sdm.ui.controller`, `sdm.ui.download_model`, `sdm.ui.add_url_dialog` and
  `sdm.ui.engine_adapter`. `sdm.app` now opens the history and starts the engine. Spec
  FEAT-002; 25 new tests (234 in total).
- M3a, downloads in the background with a history: `DownloadManager`
  (`sdm.engine.manager`) runs downloads on its own thread with an asyncio loop. At most 3 run
  at once, and it reports `Started`, `FileInfo`, `Progress`, `Finished`, `Failed` and
  `Cancelled` events (ADR-0009). The SQLite history (`sdm.storage.database`) lives in
  `%LOCALAPPDATA%\SDM\sdm.db`, with schema versions, a set-aside for corrupted files, and
  crash leftovers marked interrupted (ADR-0010, data-model.md). There is also a speed and
  time-left calculator (`sdm.core.progress`) and download states (`sdm.core.downloads`).
- `download(..., on_file_info=)` reports the file name and size as soon as the server
  answers.
- `MockServer.trickle` test route; 53 new tests (209 in total).
- Scenario server (`scripts/idm_scenarios/server.py`), for re-running the IDM comparison with
  precise evidence: each log line now also has `start` and `end` (date, time and
  milliseconds), `duration_s`, a connection number `conn`, the client's port and
  `disconnected`. New route `/slow-stream.bin`: 3 MiB with no `Content-Length` over about
  90 s, to watch a download's progress. The six M2 routes send byte-for-byte the same
  responses. Planned re-runs R1 (Scenario 5 with the slow stream) and R2 (Scenario 6, every
  click written down) are in `docs/research/behavior-observations.md`. 11 new tests (156 in
  total).
- M2 IDM comparison: OBS-001 to OBS-006 in `docs/research/behavior-observations.md`, with an
  evidence table, request-log analysis, an IDM vs SDM table, findings and missing-evidence
  notes. The parity matrix, IDM feature inventory, FEAT-001, ADR-0008 and roadmap are updated
  from it, and M2 is marked done.
- `DownloadResult.verified_complete`: `False` when only the connection closing marked the end
  of the download, so a cut can't be told apart from success. `sdm-get` prints a warning in
  that case (from OBS-005), and `run_sdm.py` reports it.
- `MockServer.chunked` route for tests, and 6 new tests (145 in total).
- M2 single-connection downloader (`sdm.engine.http_download`), built on aiohttp: http/https
  only, manual redirects (at most 10, each re-checked), 200-only success, 3 attempts with
  backoff and `Retry-After`, `Accept-Encoding: identity`, size verification, free-space check,
  `.sdmpart` temporary files, and cleanup on failure or cancellation.
- Network policy (`sdm.engine.policy`): blocks this computer, link-local/metadata, multicast
  and reserved addresses; private networks only with `--allow-local-network`. Hostnames are
  checked after DNS, inside aiohttp's resolver.
- Safe Windows filenames (`sdm.core.filenames`): `Content-Disposition` (`filename*` too), URL
  fallback, path traversal and device names neutralized, bidi spoofing removed, path-length
  limit respected. Never overwrites: `name (1).ext`.
- Readable errors (`sdm.core.errors`), including Controlled Folder Access's misleading
  "file not found".
- `sdm-get` command: `uv run sdm-get URL [--dest FOLDER] [--allow-local-network] [-v]`.
- Local scriptable mock HTTP server for tests; 135 new unit, integration and security tests
  (139 in total).
- `scripts/bench_http_clients/`: the reproducible httpx vs aiohttp evaluation (ADR-0006).
- Docs: ADR-0006 to 0008, spec FEAT-001, and updated security model, architecture, test
  strategy, parity matrix and roadmap.

- M1 project skeleton: `src/sdm` packages (`core`, `engine`, `storage`, `scheduler`, `bridge`,
  `ui`), a `pyproject.toml` managed with uv, and Python 3.12 as the minimum version.
- Main window with an empty download list (file name, size, progress, speed, time left,
  status), a File → Exit menu and a status bar. It can't download anything yet.
- pytest + pytest-qt smoke tests running off-screen, and ruff lint/format configuration.
- Project documentation: brief, roadmap, feature-parity matrix, architecture, security model,
  test strategy, decision records, and the M0 environment report.

### Changed

- Help > Set up Chrome integration became Help > Setup assistant; Help > Remove browser
  integration disconnects every browser.
- Fixed (M11b, found by a test): changing the theme while the welcome assistant was open
  crashed SDM.
- Fixed (M10b, found by measuring): starting a split download wrote its whole partial file as
  zeros first (Python's truncate() on Windows), on the thread all connections share; a 1 GiB
  file stalled every connection for seconds. Pre-sizing now writes nothing.
- Security (M10a): IPv4 addresses hidden in NAT64 and 6to4 IPv6 addresses are now checked as
  IPv4; the browser pipe refuses clients on other computers.
- Fixed (found by fuzzing, M10a): a browser message with a list as `source`, file names with
  lone UTF-16 surrogates, and malformed addresses such as `http://[` (in Add URL, the
  https-to-http check and redirects) caused unexpected errors instead of clean refusals.
- Fixed (M9 demo): the status bar went blank after the mouse passed over a toolbar button or
  menu item; the status now stays in a permanent label.
- Extension 0.2.1: capture runs before Chrome's Save As, a download handed back to Chrome is
  never captured again (0.2.0 could make Save As reappear in a loop), and the toolbar panel
  shows the last problem.
- Docs: the M7 "host not found" was caused by registering from Claude's sandboxed shell, not by
  Chrome needing a restart; the owner registers the host from their own terminal.
- Every download now refuses a redirect from https to http, as browsers do (M8).
- Resume puts an entry back in the queue (it starts when there's room) instead of starting it
  at once; Start now starts it at once. A temporary failure now waits for an automatic retry
  instead of staying Failed.
- Fixed: a part's reply is checked against the range it requested, not its end after a
  dynamic split (a correct reply used to look wrong and restart the file).
- The quit question now says "Quit and pause them?" (it said partial files would be
  deleted, untrue since M4a). The startup notice for interrupted downloads points to Resume.
- Quitting with downloads running now pauses them (partial files kept, resumable next time)
  instead of cancelling them (M4, ADR-0011).
- An interrupted transfer now says how much arrived: "The download was interrupted after
  2.0 MB of 4.0 MB." (from OBS-006).
- `format_size` moved to `sdm.core.units`, next to new `format_speed` and `format_duration`.
- Scenario server log: when the client hangs up, the line now shows the status that was sent
  and the body bytes really sent, plus `disconnected: true`, instead of `status: 0` and
  `bytes_sent: 0`. Old lines in `logs/idm-requests.jsonl` keep their old meaning.
- 404 and 410 responses now say "The file was not found on the server (...)" instead of
  "The server refused the download (...)" (from OBS-003). Other 4xx errors are unchanged.
