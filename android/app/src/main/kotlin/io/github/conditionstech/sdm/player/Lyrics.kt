package io.github.conditionstech.sdm.player

import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.security.MessageDigest

/**
 * A song's lyrics: timed lines (scroll with the music, like karaoke) or plain lines. Any
 * language; text is untrusted and only shown, never run. Plain Kotlin, tested on the PC.
 */
data class Lyrics(val lines: List<Line>, val synced: Boolean, val source: String = "") {
    data class Line(val timeMs: Long, val text: String)

    /** The line being sung at [positionMs], or -1 before the first one (synced lyrics only). */
    fun currentIndex(positionMs: Long): Int {
        if (!synced) return -1
        var found = -1
        for ((index, line) in lines.withIndex()) if (line.timeMs <= positionMs) found = index else break
        return found
    }

    /** True when at least half of the lines are also in [other]: the same song, perhaps corrected or moved. */
    fun sharesWordsWith(other: Lyrics): Boolean {
        val theirs = other.lines.map { it.text.trim() }.toSet()
        return lines.count { it.text.trim() in theirs } * 2 >= lines.size
    }

    /** Every line [ms] later (negative: earlier), for lyrics made for a shorter version. */
    fun shifted(ms: Long): Lyrics = copy(lines = lines.map { it.copy(timeMs = (it.timeMs + ms).coerceAtLeast(0)) })

    /** As an LRC file ("[01:02.30]words"), or plain lines. */
    fun toLrc(): String = lines.joinToString("\n") { line ->
        if (synced) "[%02d:%02d.%02d]%s".format(line.timeMs / 60_000, line.timeMs / 1000 % 60, line.timeMs % 1000 / 10, line.text) else line.text
    }

    companion object {
        const val MAX_CHARS = 256 * 1024
        private const val MAX_LINES = 2000
        private val TIME = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
        private val TAG = Regex("""^\[(ar|ti|al|au|by|length|re|ve|id|offset|#):?[^]]*]$""", RegexOption.IGNORE_CASE)
        private val OFFSET = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
        private val WORD_TIME = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

        /** Reads LRC (timed) or plain text; returns null when there is nothing to show. */
        fun parse(text: String, source: String = ""): Lyrics? {
            val input = text.take(MAX_CHARS).replace("\r\n", "\n").replace('\r', '\n')
            var offset = 0L
            val timed = mutableListOf<Line>()
            val plain = mutableListOf<String>()
            for (raw in input.lineSequence()) {
                val line = raw.trim().filterNot { it.isISOControl() }
                OFFSET.find(line)?.let { offset = it.groupValues[1].toLongOrNull() ?: 0; continue }
                if (TAG.matches(line)) continue
                var rest = line
                val times = mutableListOf<Long>()
                while (true) {
                    val match = TIME.matchAt(rest, 0) ?: break
                    val (m, s, f) = match.destructured
                    val fraction = when (f.length) { 0 -> 0L; 1 -> f.toLong() * 100; 2 -> f.toLong() * 10; else -> f.take(3).toLong() }
                    times += m.toLong() * 60_000 + s.toLong() * 1000 + fraction
                    rest = rest.substring(match.range.last + 1)
                }
                val words = rest.replace(WORD_TIME, "").trim()
                if (times.isNotEmpty()) times.forEach { timed += Line((it - offset).coerceAtLeast(0), words) } else plain += words
            }
            if (timed.isNotEmpty()) {
                val lines = timed.sortedBy { it.timeMs }.take(MAX_LINES)
                return if (lines.any { it.text.isNotEmpty() }) Lyrics(lines, synced = true, source) else null
            }
            val lines = plain.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }.take(MAX_LINES)
            return if (lines.any { it.isNotEmpty() }) Lyrics(lines.map { Line(0, it) }, synced = false, source) else null
        }

        /** Lyrics from timed text (Whisper's pieces): each piece is a line. */
        fun fromCues(cues: List<Captions.Cue>, source: String): Lyrics? =
            cues.filter { it.text.isNotBlank() }.takeIf { it.isNotEmpty() }
                ?.let { list -> Lyrics(list.take(MAX_LINES).map { Line(it.startMs, it.text.replace('\n', ' ').trim()) }, synced = true, source) }
    }
}

/**
 * The lyrics an MP3 carries in its ID3v2 tag (the USLT frame), read from the start of the file.
 * Only reads; sizes are capped so a broken tag can't make SDM read a huge amount.
 */
object Id3Lyrics {
    private const val MAX_TAG = 4 shl 20

    fun read(input: InputStream): String? {
        val header = readUpTo(input, 10)
        if (header.size < 10 || header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) return null
        val version = header[3].toInt()
        if (version !in 2..4) return null
        val flags = header[5].toInt()
        val size = synchsafe(header, 6)
        if (size <= 0 || size > MAX_TAG) return null
        var tag = readUpTo(input, size)
        if (flags and 0x80 != 0 && version < 4) tag = unsynchronise(tag)
        var at = 0
        if (flags and 0x40 != 0 && version >= 3) { // extended header: skip it
            val extended = if (version == 4) synchsafe(tag, 0) else be32(tag, 0) + 4
            at = extended.coerceIn(0, tag.size)
        }
        val idLength = if (version == 2) 3 else 4
        val headerLength = if (version == 2) 6 else 10
        while (at + headerLength <= tag.size) {
            val id = String(tag, at, idLength, Charsets.ISO_8859_1)
            if (id[0] == '\u0000') break
            val frameSize = when (version) {
                2 -> (tag[at + 3].toInt() and 0xff shl 16) or (tag[at + 4].toInt() and 0xff shl 8) or (tag[at + 5].toInt() and 0xff)
                3 -> be32(tag, at + 4)
                else -> synchsafe(tag, at + 4)
            }
            val start = at + headerLength
            if (frameSize <= 0 || start + frameSize > tag.size) break
            if (id == "USLT" || id == "ULT") {
                var frame = tag.copyOfRange(start, start + frameSize)
                if (version == 4 && tag[at + 9].toInt() and 0x02 != 0) frame = unsynchronise(frame)
                return uslt(frame)?.takeIf { it.isNotBlank() }
            }
            at = start + frameSize
        }
        return null
    }

    private fun readUpTo(input: InputStream, count: Int): ByteArray {
        val bytes = ByteArray(count)
        var done = 0
        while (done < count) {
            val read = input.read(bytes, done, count - done)
            if (read < 0) break
            done += read
        }
        return if (done == count) bytes else bytes.copyOf(done)
    }

    /** encoding (1) · language (3) · description (ends with a terminator) · text. */
    private fun uslt(frame: ByteArray): String? {
        if (frame.size < 5) return null
        val encoding = frame[0].toInt()
        val wide = encoding == 1 || encoding == 2
        val charset: Charset = when (encoding) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> return null
        }
        var at = 4
        if (wide) {
            while (at + 1 < frame.size && !(frame[at].toInt() == 0 && frame[at + 1].toInt() == 0)) at += 2
            at += 2
        } else {
            while (at < frame.size && frame[at].toInt() != 0) at++
            at++
        }
        if (at > frame.size) return null
        var text = frame.copyOfRange(at, frame.size)
        // A UTF-16 text without its own byte-order mark uses the description's (little-endian is usual).
        if (encoding == 1 && text.size >= 2 && !(text[0] == 0xFF.toByte() && text[1] == 0xFE.toByte()) && !(text[0] == 0xFE.toByte() && text[1] == 0xFF.toByte())) {
            val bom = frame.copyOfRange(4, 6)
            text = bom + text
        }
        return String(text, charset).trimEnd('\u0000')
    }

    private fun synchsafe(bytes: ByteArray, at: Int): Int =
        (bytes[at].toInt() and 0x7f shl 21) or (bytes[at + 1].toInt() and 0x7f shl 14) or (bytes[at + 2].toInt() and 0x7f shl 7) or (bytes[at + 3].toInt() and 0x7f)

    private fun be32(bytes: ByteArray, at: Int): Int =
        (bytes[at].toInt() and 0xff shl 24) or (bytes[at + 1].toInt() and 0xff shl 16) or (bytes[at + 2].toInt() and 0xff shl 8) or (bytes[at + 3].toInt() and 0xff)

    private fun unsynchronise(bytes: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(bytes.size)
        var i = 0
        while (i < bytes.size) {
            out.write(bytes[i].toInt())
            if (bytes[i] == 0xFF.toByte() && i + 1 < bytes.size && bytes[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }
}

/** Each song's lyrics as an LRC file in the app's own storage, named after the song. */
class LyricsStore(private val directory: File) {
    private fun file(key: String): File = File(directory, sha1(key) + ".lrc")

    fun load(key: String): Lyrics? = file(key).takeIf { it.isFile && it.length() <= Lyrics.MAX_CHARS * 4L }
        ?.readText()?.let { text ->
            val source = text.lineSequence().firstOrNull()?.removePrefix("#source:")?.takeIf { text.startsWith("#source:") }.orEmpty()
            Lyrics.parse(if (source.isEmpty()) text else text.substringAfter('\n'), source)
        }

    fun save(key: String, lyrics: Lyrics) {
        directory.mkdirs()
        val target = file(key)
        val temporary = File(directory, target.name + ".tmp")
        temporary.writeText("#source:${lyrics.source}\n" + lyrics.toLrc())
        if (!temporary.renameTo(target)) {
            target.delete()
            temporary.renameTo(target)
        }
    }

    /** The user said these lyrics are wrong: they are gone and not looked up again by themselves. */
    fun reject(key: String) {
        directory.mkdirs()
        file(key).writeText(REJECTED)
    }

    fun isRejected(key: String): Boolean = file(key).let { it.isFile && it.length() < 64 && it.readText() == REJECTED }

    fun delete(key: String) {
        file(key).delete()
    }

    private companion object {
        const val REJECTED = "#source:rejected\n"
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
