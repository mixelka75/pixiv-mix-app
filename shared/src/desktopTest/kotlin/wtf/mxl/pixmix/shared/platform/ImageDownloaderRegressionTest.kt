package wtf.mxl.pixmix.shared.platform

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImageDownloaderRegressionTest {
    @Test fun streamedDownloadSavesExactBytesInPicturesFolder() = runTest {
        withTemporaryHome { home ->
            val bytes = ByteArray(150_000) { (it % 251).toByte() }
            val client = HttpClient(MockEngine { respond(bytes, headers = headersOf("Content-Type", "image/png")) })
            try {
                val result = ImageDownloader(client).saveImage("https://i.pximg.net/test.png", "test.png")
                assertTrue(result.isSuccess)
                val saved = File(result.getOrThrow())
                assertEquals(File(home, "Pictures/PixMix/test.png").canonicalPath, saved.canonicalPath)
                assertContentEquals(bytes, saved.readBytes())
                assertTrue(saved.parentFile.listFiles().orEmpty().none { it.extension == "part" })
            } finally { client.close() }
        }
    }

    @Test fun repeatedFilenamePreservesExistingFileAndCreatesUniqueCopy() = runTest {
        withTemporaryHome { home ->
            val dir = File(home, "Pictures/PixMix").apply { mkdirs() }
            val existing = File(dir, "image.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val bytes = byteArrayOf(4, 5, 6)
            val client = HttpClient(MockEngine { respond(bytes) })
            try {
                val saved = File(ImageDownloader(client).saveImage("https://i.pximg.net/test.jpg", "image.jpg").getOrThrow())
                assertContentEquals(byteArrayOf(1, 2, 3), existing.readBytes())
                assertEquals("image (1).jpg", saved.name)
                assertContentEquals(bytes, saved.readBytes())
                assertTrue(dir.listFiles().orEmpty().none { it.extension == "part" })
            } finally { client.close() }
        }
    }

    @Test fun untrustedFilenameCannotEscapeDownloadDirectory() = runTest {
        withTemporaryHome { home ->
            val client = HttpClient(MockEngine { respond(byteArrayOf(1, 2, 3)) })
            try {
                val downloader = ImageDownloader(client)
                for (suggestion in listOf("../../escape.jpg", "C:\\temp\\escape.jpg", "..", "bad:name?.png")) {
                    val result = downloader.saveImage("https://i.pximg.net/test.jpg", suggestion)
                    assertTrue(result.isSuccess)
                    val saved = File(result.getOrThrow())
                    assertEquals(File(home, "Pictures/PixMix").canonicalPath, saved.parentFile.canonicalPath)
                    assertFalse(saved.name.contains(':') || saved.name.contains('?') || saved.name == "..")
                }
                assertFalse(File(home, "escape.jpg").exists())
            } finally { client.close() }
        }
    }

    @Test fun rejectedDownloadCreatesNeitherDestinationNorTemporaryFile() = runTest {
        withTemporaryHome { home ->
            val client = HttpClient(MockEngine { respond("forbidden", HttpStatusCode.Forbidden) })
            try {
                assertTrue(ImageDownloader(client).saveImage("https://i.pximg.net/test.jpg", "test.jpg").isFailure)
                assertTrue(File(home, "Pictures/PixMix").listFiles().orEmpty().isEmpty())
            } finally { client.close() }
        }
    }

    @Test fun failureAfterPartialStreamingRemovesTemporaryAndDestinationFiles() = runTest {
        withTemporaryHome { home ->
            val channel = ByteChannel(autoFlush = true)
            val client = HttpClient(MockEngine { respond(channel, headers = headersOf("Content-Type", "image/png")) })
            try {
                val saved = async(Dispatchers.IO) {
                    ImageDownloader(client).saveImage("https://i.pximg.net/partial.png", "partial.png")
                }
                withContext(Dispatchers.IO) {
                    // Observe the actual temporary output before failing the source,
                    // so this covers cleanup after data has reached the filesystem.
                    withTimeout(5_000) {
                        channel.writeFully(ByteArray(128_000) { 7 })
                        channel.flush()
                        while (File(home, "Pictures/PixMix").listFiles().orEmpty().none { it.extension == "part" && it.length() > 0 }) delay(10)
                    }
                    channel.cancel(IOException("download interrupted after partial data"))
                }
                assertTrue(saved.await().isFailure)
                assertTrue(File(home, "Pictures/PixMix").listFiles().orEmpty().isEmpty())
            } finally {
                channel.cancel(IOException("test finished"))
                client.close()
            }
        }
    }

    private suspend fun <T> withTemporaryHome(block: suspend (File) -> T): T = homeMutex.withLock {
        val previous = System.getProperty("user.home")
        val temporaryHome = Files.createTempDirectory("pixmix-downloader-test-").toFile()
        System.setProperty("user.home", temporaryHome.absolutePath)
        try { block(temporaryHome) } finally {
            if (previous == null) System.clearProperty("user.home") else System.setProperty("user.home", previous)
            temporaryHome.deleteRecursively()
        }
    }

    companion object {
        private val homeMutex = Mutex()
    }
}
