package io.github.conditionstech.sdm.player

import io.github.conditionstech.sdm.engine.NetworkPolicy
import io.github.conditionstech.sdm.engine.policyClient
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress

/** Song lyrics: LRC files, MP3 tags, the saved copy and LRCLIB (a local pretend server). */
class LyricsTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val server = MockWebServer()

    @Before
    fun setUp() = server.start(InetAddress.getByName("127.0.0.1"), 0)

    @After
    fun tearDown() = server.close()

    @Test
    fun lrcLinesAreTimedSortedAndShifted() {
        val lyrics = Lyrics.parse("[ar:Someone]\n[offset:+500]\n[00:12.30]আমার সোনার বাংলা\n[00:05.00][00:20]Chorus <00:05.50>line\n\n[01:02.345]Last")!!
        assertTrue(lyrics.synced)
        assertEquals(listOf(4_500L, 11_800L, 19_500L, 61_845L), lyrics.lines.map { it.timeMs })
        assertEquals(listOf("Chorus line", "আমার সোনার বাংলা", "Chorus line", "Last"), lyrics.lines.map { it.text })
        assertEquals(-1, lyrics.currentIndex(1_000))
        assertEquals(1, lyrics.currentIndex(12_000))
        assertEquals(3, lyrics.currentIndex(999_999))
    }

    @Test
    fun plainTextIsShownUntimedAndJunkIsNothing() {
        val plain = Lyrics.parse("\n\nFirst line\nSecond line\n\n")!!
        assertFalse(plain.synced)
        assertEquals(listOf("First line", "Second line"), plain.lines.map { it.text })
        assertEquals(-1, plain.currentIndex(5_000))
        assertNull(Lyrics.parse("   \n[ti:Only a tag]\n"))
    }

    @Test
    fun theStoreKeepsLyricsAndWhereTheyCameFrom() {
        val store = LyricsStore(folder.newFolder("lyrics"))
        val lyrics = Lyrics.parse("[00:01.00]One\n[00:02.50]Two", "LRCLIB.net")!!
        store.save("id:7", lyrics)
        assertEquals(lyrics, store.load("id:7"))
        store.delete("id:7")
        assertNull(store.load("id:7"))
    }

    @Test
    fun whispersPiecesBecomeTimedLines() {
        val lyrics = Lyrics.fromCues(listOf(Captions.Cue(1_000, 3_000, "Hello\nthere"), Captions.Cue(4_000, 5_000, " ")), WHISPER)!!
        assertEquals(listOf(Lyrics.Line(1_000, "Hello there")), lyrics.lines)
    }

    @Test
    fun mp3TagLyricsAreReadInEachEncoding() {
        assertEquals("Line one\nLine two", Id3Lyrics.read(ByteArrayInputStream(id3(3, uslt(0, "desc".toByteArray(Charsets.ISO_8859_1) + 0, "Line one\nLine two".toByteArray(Charsets.ISO_8859_1))))))
        assertEquals("[00:01.00]গান", Id3Lyrics.read(ByteArrayInputStream(id3(4, uslt(3, byteArrayOf(0), "[00:01.00]গান".toByteArray())))))
        val utf16 = "日本語".toByteArray(Charsets.UTF_16) // with a byte-order mark
        assertEquals("日本語", Id3Lyrics.read(ByteArrayInputStream(id3(3, uslt(1, byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0), utf16)))))
        assertNull(Id3Lyrics.read(ByteArrayInputStream("not an mp3 tag".toByteArray())))
        assertNull(Id3Lyrics.read(ByteArrayInputStream(id3(3, frame("TIT2", byteArrayOf(0) + "Title".toByteArray())))))
    }

    private fun uslt(encoding: Int, description: ByteArray, text: ByteArray) =
        frame("USLT", byteArrayOf(encoding.toByte()) + "eng".toByteArray() + description + text)

    private fun frame(id: String, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(id.toByteArray())
        out.write(byteArrayOf((body.size ushr 21 and 0x7f).toByte(), (body.size ushr 14 and 0x7f).toByte(), (body.size ushr 7 and 0x7f).toByte(), (body.size and 0x7f).toByte()))
        out.write(byteArrayOf(0, 0))
        out.write(body)
        return out.toByteArray()
    }

    /** Sizes are small, so synchsafe and plain 32-bit sizes are the same bytes. */
    private fun id3(version: Int, frames: ByteArray): ByteArray {
        val size = frames.size + 20 // a little padding
        return "ID3".toByteArray() + byteArrayOf(version.toByte(), 0, 0) +
            byteArrayOf((size ushr 21 and 0x7f).toByte(), (size ushr 14 and 0x7f).toByte(), (size ushr 7 and 0x7f).toByte(), (size and 0x7f).toByte()) +
            frames + ByteArray(20) + "audio".toByteArray()
    }

    private fun lrclib() = Lrclib(policyClient(NetworkPolicy(allowLoopback = true)), "SDM test", server.url("/api/"))

    private fun reply(code: Int, body: String) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun lrclibExactMatchSendsOnlyTheSongsDetails() = runBlocking {
        reply(200, """{"id":1,"instrumental":false,"plainLyrics":"One\nTwo","syncedLyrics":"[00:01.00]One\n[00:02.00]Two"}""")
        val lyrics = lrclib().find("Song (Official Video)", "Singer", "Album", 200_400)!!
        val request = server.takeRequest()
        assertEquals("/api/get?track_name=Song&artist_name=Singer&album_name=Album&duration=200", request.target)
        assertEquals("SDM test", request.headers["User-Agent"])
        assertTrue(lyrics.synced)
        assertEquals(Lrclib.SOURCE, lyrics.source)
    }

    @Test
    fun lrclibFallsBackToSearchAndPicksTheSameLength() = runBlocking {
        reply(404, """{"code":404}""")
        reply(200, """[{"duration":90,"syncedLyrics":"[00:01.00]Wrong song"},{"duration":201,"syncedLyrics":null,"plainLyrics":"Plain"},{"duration":199,"syncedLyrics":"[00:03.00]Right"}]""")
        val lyrics = lrclib().find("Song", "Singer", "", 200_000)!!
        server.takeRequest()
        assertEquals("/api/search?track_name=Song&artist_name=Singer", server.takeRequest().target)
        assertEquals("Right", lyrics.lines.single().text)
    }

    @Test
    fun aVideoTitleIsSearchedByItsPartsAndAnIntroIsAllowed() = runBlocking {
        reply(200, "[]") // track_name search: the whole title matches nothing
        reply(200, """[{"trackName":"Other song","duration":235,"syncedLyrics":"[00:01.00]No"},
            {"trackName":"Rangeen","duration":221,"syncedLyrics":"[00:10.00]Yes"},{"trackName":"Rangeen","duration":300,"syncedLyrics":"[00:01.00]Too long"}]""")
        val lyrics = lrclib().find("Rangeen _ Coke Studio Nu.WAV _ Hasan Raheem x Izzchughtai x Umair", "<unknown>", "SDM", 235_102)!!
        assertEquals("/api/search?track_name=Rangeen%20_%20Coke%20Studio%20Nu.WAV%20_%20Hasan%20Raheem%20x%20Izzchughtai%20x%20Umair", server.takeRequest().target)
        assertEquals("/api/search?q=Rangeen%20Hasan%20Raheem%20x%20Izzchughtai%20x%20Umair", server.takeRequest().target)
        assertEquals("Yes", lyrics.lines.single().text)
        assertEquals(listOf(9_500L), lyrics.shifted(-500).lines.map { it.timeMs })
    }

    @Test
    fun lrclibNothingOrInstrumentalIsNull() = runBlocking {
        reply(200, """{"instrumental":true,"plainLyrics":null,"syncedLyrics":null}""")
        reply(200, "[]")
        reply(200, "[]") // the free-text search
        assertNull(lrclib().find("Tune", "Band", "", 100_000))
        try {
            reply(500, "oops")
            lrclib().find("Tune", "Unknown artist", "", 0)
            throw AssertionError("expected an error")
        } catch (e: SubtitleException) {
            assertTrue(e.message!!.contains("500"))
        }
    }
}
