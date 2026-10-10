package wtf.mxl.pixmix.shared.platform

internal fun safeDownloadFilename(value: String): String {
    val name = value.substringAfterLast('/').substringAfterLast('\\').trim()
        .replace(Regex("[\\x00-\\x1f<>:\"|?*]"), "_")
        .trimEnd('.', ' ')
    return name.takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "pixmix-image.jpg"
}
