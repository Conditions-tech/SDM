package io.github.conditionstech.sdm.engine

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import kotlin.random.Random

/** Video streams are asked for as "bytes 0 to the end" (YouTube is very slow otherwise). */
class WholeFileAsRangeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val data = Random(5).nextBytes(50_000)
    private val server = MockWebServer()
    private val downloader = HttpDownloader(NetworkPolicy(allowLoopback = true), DownloadSettings(backoffBaseMs = 10))

    @Before
    fun setUp() = server.start(InetAddress.getByName("127.0.0.1"), 0)

    @After
    fun tearDown() = server.close()

    private fun get() = runBlocking {
        downloader.download("http://127.0.0.1:${server.port}/s.bin", folder.root, asRange = true)
    }

    private fun reply(code: Int, bytes: ByteArray, range: String? = null) = server.enqueue(
        MockResponse.Builder().code(code).body(Buffer().write(bytes)).apply { range?.let { setHeader("Content-Range", it) } }.build(),
    )

    @Test
    fun aFullRangeIsTheWholeFile() {
        reply(206, data, "bytes 0-49999/50000")
        val result = get()
        assertArrayEquals(data, result.file.readBytes())
        assertEquals("bytes=0-", server.takeRequest().headers["Range"])
    }

    @Test
    fun aServerWithoutRangesStillWorks() {
        reply(200, data)
        assertArrayEquals(data, get().file.readBytes())
    }

    @Test
    fun aPartOfTheFileIsNotTakenForAllOfIt() {
        reply(206, data.copyOf(100), "bytes 0-99/50000")
        reply(200, data)
        assertArrayEquals(data, get().file.readBytes())
        server.takeRequest()
        assertNull(server.takeRequest().headers["Range"])
    }

    @Test
    fun aRefusalCarriesTheServersStatus() {
        reply(403, ByteArray(0))
        assertEquals(403, assertThrows(DownloadException::class.java) { get() }.status)
    }
}
