package wtf.mxl.pixmix.shared.platform

import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import wtf.mxl.pixmix.shared.util.runCoroutineCatching
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.FileAlreadyExistsException

actual class ImageDownloader(
    private val httpClient: HttpClient,
) {
    actual suspend fun saveImage(url: String, suggestedFilename: String): Result<String> =
        runCoroutineCatching {
            withContext(Dispatchers.IO) {
                httpClient.prepareGet(url).execute { response: HttpResponse ->
                    if (!response.status.isSuccess()) {
                        error("download failed: HTTP ${response.status.value}")
                    }
                    val home = System.getProperty("user.home") ?: "."
                    val dir = File(home, "Pictures/PixMix")
                    check(dir.isDirectory || dir.mkdirs()) { "Could not create the download folder" }
                    val filename = safeDownloadFilename(suggestedFilename)
                    val temporary = File.createTempFile(".pixmix-", ".part", dir)
                    try {
                        FileOutputStream(temporary).use { out ->
                            val channel = response.bodyAsChannel()
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = channel.readAvailable(buf, 0, buf.size)
                                if (read < 0) break
                                if (read > 0) out.write(buf, 0, read)
                            }
                            out.flush()
                        }
                        currentCoroutineContext().ensureActive()
                        var suffix = 0
                        while (true) {
                            val name = if (suffix == 0) filename else {
                                val stem = filename.substringBeforeLast('.', filename)
                                val extension = filename.substringAfterLast('.', "")
                                "$stem ($suffix)" + if (extension.isEmpty()) "" else ".$extension"
                            }
                            val destination = File(dir, name)
                            try {
                                Files.move(temporary.toPath(), destination.toPath())
                                return@execute destination.absolutePath
                            } catch (_: FileAlreadyExistsException) {
                                suffix++
                            }
                        }
                        @Suppress("UNREACHABLE_CODE")
                        error("Could not save image")
                    } finally {
                        temporary.delete()
                    }
                }
            }
        }
}
