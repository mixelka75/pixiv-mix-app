package wtf.mxl.pixmix.shared.feature.actions

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.ui.bookmarks.BookmarkSheetResult
import wtf.mxl.pixmix.shared.ui.download.DownloadQuality
import wtf.mxl.pixmix.shared.ui.download.DownloadScope
import wtf.mxl.pixmix.shared.ui.download.DownloadSheetResult
import wtf.mxl.pixmix.shared.util.toMasterPreviewUrl
import wtf.mxl.pixmix.shared.util.toSmallSquareUrl
import wtf.mxl.pixmix.shared.util.runCoroutineCatching
import wtf.mxl.pixmix.shared.util.userMessage

/**
 * One place where the feed/detail action callbacks become real work — pixiv API hits,
 * MediaStore writes, and local-store mutations. Lives at the Component level so the same
 * instance can be reused across recompositions of its hosting screen.
 */
class FeedActionsController(
    val likeStore: LocalLikeStore,
    val bookmarkStore: LocalBookmarkStore,
    private val repo: IllustRepository,
    private val downloader: ImageDownloader,
    private val scope: CoroutineScope,
) {

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Short status messages — host can render these in a Snackbar. */
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()
    private val _pendingHearts = MutableStateFlow<Set<String>>(emptySet())
    val pendingHearts = _pendingHearts.asStateFlow()
    private val pendingLikes = mutableSetOf<String>()
    private val pendingDownloads = mutableSetOf<String>()

    fun like(illustId: String) {
        if (likeStore.isLiked(illustId) || !pendingLikes.add(illustId)) return
        scope.launch {
            try {
                runCoroutineCatching {
                    check(repo.like(illustId).getOrThrow()) { "pixiv не подтвердил лайк" }
                    likeStore.markLiked(illustId)
                }.onFailure { _toasts.tryEmit("Не удалось поставить лайк: ${it.userMessage()}") }
            } finally {
                pendingLikes.remove(illustId)
            }
        }
    }

    fun canSync() = repo.canSync()

    fun addHeart(illust: IllustSummary) {
        if (!repo.canSync()) {
            _toasts.tryEmit("Войдите в pixiv, чтобы добавлять закладки")
            return
        }
        if (illust.id in _pendingHearts.value) return
        _pendingHearts.value += illust.id
        scope.launch {
            try {
                runCoroutineCatching {
                    bookmarkStore.pixivSyncMutex.withLock {
                        if (bookmarkStore.pixivBookmarkId(illust.id) != null) return@withLock
                        // Ranking entries lack bookmarkData. Avoid overwriting an
                        // existing private bookmark or its tags with public defaults.
                        val detail = repo.detail(illust.id).getOrThrow()
                        val id = detail.bookmarkId ?: repo.bookmark(illust.id).getOrThrow()
                        bookmarkStore.rememberPixivBookmark(illust.id, id, detail.bookmarkPrivate)
                        bookmarkStore.changes.tryEmit(Unit)
                        _toasts.tryEmit(if (detail.bookmarkId == null) "Добавлено в закладки pixiv" else "Уже в закладках pixiv")
                    }
                }.onFailure { _toasts.tryEmit("Не удалось добавить закладку: ${it.userMessage()}") }
            } finally {
                _pendingHearts.value -= illust.id
            }
        }
    }

    fun saveBookmark(
        illust: IllustSummary,
        result: BookmarkSheetResult,
    ) {
        val previousFolders = bookmarkStore.foldersOf(illust.id)
        val localResult = runCatching {
            val newIds = result.newFolderNames.filter { it.isNotBlank() }.map { bookmarkStore.createFolder(it).id }
            val existingIds = bookmarkStore.state.value.folders.map { it.id }.toSet()
            val resolved = result.selectedFolderIds.intersect(existingIds) + newIds
            bookmarkStore.setFolders(illust.id, resolved, snapshot = illust)
            resolved
        }
        val resolvedFolderIds = localResult.getOrElse {
            _toasts.tryEmit("Не удалось сохранить коллекцию: ${it.userMessage()}")
            return
        }
        scope.launch {
            runCoroutineCatching {
                bookmarkStore.pixivSyncMutex.withLock {
                    val previousPixivId = bookmarkStore.pixivBookmarkId(illust.id)
                        ?: illust.bookmarkId?.takeUnless { illust.id in bookmarkStore.removed.value }
                    if (result.syncToPixiv) {
                        val previousPrivate = bookmarkStore.state.value.pixivPrivate[illust.id] ?: illust.bookmarkPrivate
                        if (previousPixivId != null && previousPrivate == result.pixivPrivate && previousFolders == resolvedFolderIds) {
                            return@withLock
                        }
                        val tagNames = bookmarkStore.state.value.folders
                            .filter { it.id in resolvedFolderIds }.map { it.name }
                        val newId = repo.bookmark(illust.id, private = result.pixivPrivate, tags = tagNames).getOrThrow()
                        bookmarkStore.rememberPixivBookmark(illust.id, newId, private = result.pixivPrivate)
                    } else if (previousPixivId != null) {
                        repo.unbookmark(previousPixivId).getOrThrow()
                        bookmarkStore.rememberPixivBookmark(illust.id, null)
                    } else return@withLock
                    bookmarkStore.changes.tryEmit(Unit)
                }
            }.onFailure { _toasts.tryEmit("Не удалось обновить закладку на pixiv: ${it.userMessage()}") }
        }
    }

    fun download(
        illust: IllustSummary,
        currentPageIndex: Int?,
        result: DownloadSheetResult,
    ) {
        if (!pendingDownloads.add(illust.id)) return
        scope.launch {
            try {
                val pages: List<Int> = when (result.scope) {
                    DownloadScope.OnlyCurrentPage -> listOf((currentPageIndex ?: 0).coerceIn(0, illust.pageCount.coerceAtLeast(1) - 1))
                    DownloadScope.WholePost -> (0 until illust.pageCount.coerceAtLeast(1)).toList()
                }

                val urls: List<Pair<Int, String>> = when (result.quality) {
                    DownloadQuality.Original -> {
                        // Original paths are not derivable from the thumbnail — must hit
                        // /ajax/illust/{id}/pages.
                        val pagesRes = repo.pages(illust.id)
                        val real = pagesRes.getOrNull()
                        if (real == null) {
                            _toasts.tryEmit("Не удалось получить original-ссылки")
                            return@launch
                        }
                        if (result.scope == DownloadScope.WholePost) real.mapIndexed { index, page -> index to page.originalUrl }
                        else {
                            val index = (currentPageIndex ?: 0).coerceIn(0, real.lastIndex)
                            listOf(index to real[index].originalUrl)
                        }
                    }
                    DownloadQuality.Regular -> pages.map { idx ->
                        idx to illust.thumbnailUrl.toMasterPreviewUrl(pageIndex = idx)
                    }
                    DownloadQuality.Square -> pages.map { idx ->
                        idx to illust.thumbnailUrl.toSmallSquareUrl(pageIndex = idx)
                    }
                }

                if (urls.isEmpty()) {
                    _toasts.tryEmit("У поста нет доступных страниц для скачивания")
                    return@launch
                }

                _toasts.tryEmit("Скачиваю ${urls.size} стр.…")
                var ok = 0
                urls.forEach { (idx, url) ->
                    val ext = extOf(url)
                    val name = "${illust.id}_p${idx}.${ext}"
                    val res = downloader.saveImage(url, name)
                    if (res.isSuccess) ok++ else _toasts.tryEmit("p$idx: ${res.exceptionOrNull()?.message}")
                }
                _toasts.tryEmit("Готово: $ok из ${urls.size}")
            } finally {
                pendingDownloads.remove(illust.id)
            }
        }
    }

    private fun extOf(url: String): String =
        url.substringBefore('?').substringBefore('#').substringAfterLast('.', "jpg")
            .lowercase().takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif") } ?: "jpg"
}
