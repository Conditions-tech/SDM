package io.github.conditionstech.sdm.library

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLibraryTest {
    private fun song(id: Long, title: String, artist: String? = null, album: String? = null, ms: Long = 0, added: Long = 0, size: Long = 0, folder: String = "Music/") =
        MediaEntry(id, "content://media/$id", MediaKind.AUDIO, title, artist, album, ms, size, added, folder)

    private val songs = listOf(
        song(1, "Zebra", "Ayub Bachchu", "Ferari Mon", 200_000, added = 30, size = 5, folder = "Music/"),
        song(2, "apple", "Beyoncé", "Lemonade", 300_000, added = 10, size = 9, folder = "Download/SDM/"),
        song(3, "Éclair", "<unknown>", null, 100_000, added = 20, size = 1, folder = "Music/"),
        song(4, "Banana", "Ayub Bachchu", "Ferari Mon", 250_000, added = 30, size = 7, folder = ""),
    )

    @Test
    fun sortsByTitleIgnoringCaseAndAccents() {
        assertEquals(listOf("apple", "Banana", "Éclair", "Zebra"), MediaLibrary.sorted(songs, SortOrder.TITLE).map { it.title })
    }

    @Test
    fun otherOrders() {
        assertEquals(listOf(1L, 4L, 3L, 2L), MediaLibrary.sorted(songs, SortOrder.NEWEST).map { it.id }) // ties by id
        assertEquals(listOf(2L, 4L, 1L, 3L), MediaLibrary.sorted(songs, SortOrder.LONGEST).map { it.id })
        assertEquals(listOf(2L, 4L, 1L, 3L), MediaLibrary.sorted(songs, SortOrder.LARGEST).map { it.id })
    }

    @Test
    fun groupsPutUnknownLast() {
        val artists = MediaLibrary.artists(songs)
        assertEquals(listOf("Ayub Bachchu", "Beyoncé", "Unknown artist"), artists.map { it.name })
        assertEquals(listOf("Banana", "Zebra"), artists[0].entries.map { it.title })
        assertEquals(450_000L, artists[0].durationMs)
        assertEquals(listOf("Ferari Mon", "Lemonade", "Unknown album"), MediaLibrary.albums(songs).map { it.name })
        assertEquals(listOf("Download/SDM", "Music", "Other"), MediaLibrary.folders(songs).map { it.name })
    }

    @Test
    fun searchMatchesEveryWordAnywhereIgnoringAccents() {
        assertEquals(listOf(2L), MediaLibrary.search(songs, "beyonce").map { it.id })
        assertEquals(listOf(1L, 4L), MediaLibrary.search(songs, "ayub ferari").map { it.id })
        assertEquals(listOf(3L), MediaLibrary.search(songs, "ECLAIR").map { it.id })
        assertEquals(listOf(2L), MediaLibrary.search(songs, "sdm").map { it.id }) // the folder counts
        assertEquals(songs, MediaLibrary.search(songs, "   "))
        assertEquals(emptyList<MediaEntry>(), MediaLibrary.search(songs, "ayub lemonade"))
    }

    @Test
    fun durations() {
        assertEquals("", MediaLibrary.formatDuration(0))
        assertEquals("0:07", MediaLibrary.formatDuration(7_400))
        assertEquals("3:07", MediaLibrary.formatDuration(187_000))
        assertEquals("1:02:03", MediaLibrary.formatDuration(3_723_000))
    }

    @Test
    fun theFilterHidesSmallShortAndChosenFoldersButNeverUnknowns() {
        val ringtone = song(1, "Ring", ms = 12_000, size = 300_000, folder = "Ringtones/")
        val tiny = song(2, "Tiny", ms = 200_000, size = 50_000)
        val tune = song(3, "Song", ms = 200_000, size = 5_000_000)
        val unknown = song(4, "No length or size")
        val voice = song(5, "Voice note", ms = 90_000, size = 900_000, folder = "WhatsApp Audio/")
        val all = listOf(ringtone, tiny, tune, unknown, voice)
        assertEquals(all, MediaFilter().apply(all))
        assertEquals(listOf(ringtone, tune, unknown, voice), MediaFilter(bySize = true, minKb = 100).apply(all))
        assertEquals(listOf(tiny, tune, unknown, voice), MediaFilter(byLength = true, minSeconds = 40).apply(all))
        assertEquals(listOf(ringtone, tiny, tune, unknown), MediaFilter(hiddenFolders = setOf("WhatsApp Audio/")).apply(all))
        assertEquals(listOf(Pair("Music/", 3), Pair("Ringtones/", 1), Pair("WhatsApp Audio/", 1)), MediaFilter.folders(all))
        assertEquals("100 KB", MediaFilter.sizeLabel(100))
        assertEquals("1.5 MB", MediaFilter.sizeLabel(1536))
        assertEquals("2 MB", MediaFilter.sizeLabel(2048))
    }
}
