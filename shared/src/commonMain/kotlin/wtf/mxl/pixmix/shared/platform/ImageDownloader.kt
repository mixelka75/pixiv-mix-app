package wtf.mxl.pixmix.shared.platform

/**
 * Saves images to Pictures/PixMix on Android 10+, app-specific Pictures on Android 8/9,
 * ~/Pictures/PixMix on Desktop, and browser Downloads on Web. Uses the shared [io.ktor.client.HttpClient], so it
 * automatically inherits cookies, the Referer header, and the optional pixiv proxy
 * rewrite — without them, i.pximg.net replies 403.
 */
expect class ImageDownloader {
    /** @return Result with a human-readable destination string on success. */
    suspend fun saveImage(url: String, suggestedFilename: String): Result<String>
}
