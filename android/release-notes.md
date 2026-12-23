# SDM for Android 1.3.1

SDM (Smart Download Manager) for Android: free and open source (Apache-2.0). This version
fixes problems that users reported in 1.3.0. Please update.

## Fixed in 1.3.1

- **"Delete file" no longer closes the app.** SDM asks first, then deletes the file.
- **YouTube links save the video, not a web page.** Paste the link, tap Download, accept the notice
  once, and choose 720p, 1080p, MP3 or M4A. If you have a `supported_browsers.html` file from
  before, delete it and add the link again.
- **Clear messages instead of a sudden close** when a video or MP3 can't be made, with Retry.
- **Convert** appears only for video and sound files.

## New in 1.3.0

- **YouTube downloads work again:** they no longer crawl, and a link YouTube refuses ("403
  Forbidden") is replaced by a fresh one automatically. A video link offers to turn on video pages
  right where you paste it.
- **Lyrics in letters you can read:** Bangla in Bengali letters; Hindi, Urdu, Punjabi and other
  scripts in English letters ("tum mere dil mein ho").
- **The right lyrics for the right song:** many more songs are found, and skipping quickly no longer
  mixes songs up. Lyrics saved before are checked once more.
- **Whisper lyrics, faster:** choose the song's language, and lines appear as they are heard.
- **A Bangla model for Bangla songs:** choose বাংলা and SDM offers a model trained on Bangla
  (540 MB, once). It gets far more words right, but takes up to twice as long as the song.
  Singing is still hard for it: press and hold a line to fix it.
- **Music remembers** your last queue, song, place, repeat and shuffle.
- **A new look:** soft clouds of colour fill the screen and move with the beat, and the music
  notification shows the song's cover.

## Added in 1.2.0

- **Song lyrics** that follow the music: tap a line to jump there. They come from the song file,
  LRCLIB.net, your own .lrc file, or Whisper.
- **English subtitles made on your phone** with Whisper, for videos that have none. The model (60 or
  190 MB) downloads only when you ask, and the sound never leaves your phone.
- **Light and dark themes**, filters for short or small files, and permanent delete.

## What it does

- **Fast downloads:** up to 8 connections per file, pause and resume (also after closing the
  app), a queue (3 at a time), and a history. Finished files go to **Download/SDM**.
- **Share → SDM:** in Chrome or any app, tap Share on a link and choose "Download with SDM".
- **Music and video players:** playlists, sleep timer, background play; swipe gestures, speed,
  English subtitles.
- **Converter:** turn a finished download into MP4 or M4A (no quality loss) or MP3.
- **Video pages (optional, off by default):** save public videos from YouTube, Facebook, Instagram
  and other sites as 720p, 1080p, MP3 or M4A. You are responsible for following each site's terms.
  SDM never uses your accounts, cookies or logins, and can't download DRM-protected or private
  videos.
- **Safe by design:** no downloads from your phone or your Wi-Fi's devices, safe file names,
  nothing overwritten, and SDM never opens or installs what it downloads (it only plays music
  and videos in its own players).

## Install or update

1. Download `SDM-android-1.3.1.apk` below on your phone.
2. Open it. Android asks to allow installs from your browser or Files app: allow it once.
   Updating keeps your download history and settings.
3. Needs **Android 10 or newer** on a **64-bit** phone (nearly all phones from the last 6 years).

To check the file, compare its SHA-256 with the value below.

Third-party software and licences: `THIRD_PARTY_NOTICES.md` below.
