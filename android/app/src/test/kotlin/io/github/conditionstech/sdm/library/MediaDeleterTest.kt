package io.github.conditionstech.sdm.library

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaDeleterTest {
    /** Users' report: "Delete file" in Downloads closed SDM, because Android's question throws for these. */
    @Test
    fun downloadsAreToldFromSongsVideosAndPictures() {
        for (own in listOf("content://media/external/downloads/12", "content://media/external_primary/downloads/7"))
            assertEquals(own, true, isDownload(own))
        for (other in listOf(
            "content://media/external/audio/media/12", "content://media/external/video/media/3",
            "content://media/external/downloads", "file:///sdcard/Download/SDM/a.mp3", "content://other/external/downloads/1",
        )) assertEquals(other, false, isDownload(other))
    }
}
