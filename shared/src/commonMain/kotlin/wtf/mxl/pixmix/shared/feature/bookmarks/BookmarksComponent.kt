package wtf.mxl.pixmix.shared.feature.bookmarks

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalBookmarksData
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.feature.actions.FeedActionsController
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.UserPrefs
import wtf.mxl.pixmix.shared.util.mergeUniqueIllusts
import wtf.mxl.pixmix.shared.util.runCoroutineCatching

class BookmarksComponent(
    componentContext: ComponentContext,
    val store: LocalBookmarkStore,
    likeStore: LocalLikeStore,
    private val illustRepo: IllustRepository,
    imageDownloader: ImageDownloader,
    private val prefs: UserPrefs,
    private val onOpenIllust: (String) -> Unit,
    val userId: String? = null,
) : ComponentContext by componentContext {

    val data: StateFlow<LocalBookmarksData> = store.state
    val layout: StateFlow<FeedLayout> = prefs.feedLayout

    fun setLayout(layout: FeedLayout) = prefs.setFeedLayout(layout)
    val sort: StateFlow<wtf.mxl.pixmix.shared.prefs.BookmarkSort> = prefs.bookmarkSort

    fun setSort(s: wtf.mxl.pixmix.shared.prefs.BookmarkSort) = prefs.setBookmarkSort(s)

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    /** null = top-level folder list; otherwise the user is inside that folder. */
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    val actions: FeedActionsController = FeedActionsController(
        likeStore = likeStore,
        bookmarkStore = store,
        repo = illustRepo,
        downloader = imageDownloader,
        scope = scope,
    )

    data class Remote(
        val private: Boolean,
        val works: List<IllustSummary> = emptyList(),
        val total: Int = 0,
        val nextOffset: Int? = 0,
        val loading: Boolean = false,
        val error: String? = null,
    )

    private val _remote = MutableStateFlow<Remote?>(null)
    val remote: StateFlow<Remote?> = _remote.asStateFlow()
    private var remoteJob: Job? = null
    private var failedReset = false

    fun showPixiv(private: Boolean) {
        if (userId == null) return
        remoteJob?.cancel()
        _remote.value = Remote(private)
        folderBack.isEnabled = true
        loadPixiv(reset = true)
    }

    fun retryPixiv() = loadPixiv(reset = failedReset)
    fun morePixiv() = loadPixiv(reset = false)

    fun loadPixiv(reset: Boolean) {
        val user = userId ?: return
        val current = _remote.value ?: return
        if (current.loading) return
        val offset = if (reset) 0 else current.nextOffset ?: return
        failedReset = reset
        _remote.value = current.copy(loading = true, error = null)
        remoteJob = scope.launch {
            val result = illustRepo.bookmarks(user, current.private, offset)
            currentCoroutineContext().ensureActive()
            _remote.value = result.fold(
                onSuccess = { page ->
                    current.copy(
                        works = mergeUniqueIllusts(if (reset) emptyList() else current.works, page.works),
                        total = page.total, nextOffset = page.nextOffset, loading = false, error = null,
                    )
                },
                onFailure = { current.copy(loading = false, error = it.message ?: "Не удалось загрузить закладки") },
            )
        }
    }

    data class HydrationState(val loading: Boolean = false, val error: String? = null)

    private val _hydration = MutableStateFlow(HydrationState())
    val hydration: StateFlow<HydrationState> = _hydration.asStateFlow()
    private var hydrationJob: Job? = null

    /** Intercepts system back / swipe-back gesture so it pops out of the open folder
     *  instead of bubbling up to the StackNavigation (which would jump to Home tab
     *  / close the app). isEnabled flips with [_selectedFolderId]. */
    private val folderBack = BackCallback(isEnabled = false) { back() }

    init {
        backHandler.register(folderBack)
        lifecycle.doOnDestroy {
            backHandler.unregister(folderBack)
            scope.cancel()
        }
        scope.launch {
            store.state.collect { current ->
                val selected = _selectedFolderId.value
                if (selected != null && current.folders.none { it.id == selected }) back()
            }
        }
        scope.launch {
            store.changes.collect {
                val current = _remote.value ?: return@collect
                remoteJob?.cancel()
                _remote.value = current.copy(loading = false)
                loadPixiv(reset = true)
            }
        }
        hydrateMissing()
    }

    /**
     * Bookmarks created before the local snapshot cache existed (or whose snapshot got
     * lost) have no [SavedIllust] — we lazily fetch them from `/ajax/illust/{id}` so the
     * Bookmarks tab still renders covers and titles.
     */
    fun hydrateMissing() {
        if (hydrationJob?.isActive == true) return
        val current = store.state.value
        val missing = current.items.keys - current.saved.keys
        if (missing.isEmpty()) {
            _hydration.value = HydrationState()
            return
        }
        _hydration.value = HydrationState(loading = true)
        hydrationJob = scope.launch {
            var firstError: String? = null
            try {
                missing.forEach { id ->
                    // The bookmark can be removed while an earlier request is pending.
                    if (id !in store.state.value.items) return@forEach
                    val res = runCoroutineCatching {
                        illustRepo.detail(id).getOrThrow()
                    }
                    currentCoroutineContext().ensureActive()
                    if (res.isFailure && firstError == null) {
                        firstError = res.exceptionOrNull()?.message ?: "Не удалось загрузить закладки"
                    }
                    res.onSuccess { detail ->
                        store.cacheSnapshot(
                            IllustSummary(
                                id = detail.id,
                                title = detail.title,
                                kind = detail.kind,
                                xRestrict = detail.xRestrict,
                                width = detail.width,
                                height = detail.height,
                                pageCount = detail.pageCount,
                                thumbnailUrl = detail.previewUrl,
                                tags = detail.tags,
                                author = detail.author,
                                isMasked = false,
                            ),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                firstError = failure.message ?: "Не удалось загрузить закладки"
            } finally {
                _hydration.value = HydrationState(error = firstError)
            }
        }
    }

    fun openFolder(id: String) {
        if (store.state.value.folders.none { it.id == id }) return
        _selectedFolderId.value = id
        folderBack.isEnabled = true
        hydrateMissing()
    }
    fun back(): Boolean {
        if (_selectedFolderId.value == null && _remote.value == null) return false
        remoteJob?.cancel()
        _remote.value = null
        _selectedFolderId.value = null
        folderBack.isEnabled = false
        return true
    }

    fun deleteFolder(id: String) {
        if (_selectedFolderId.value == id) back()
        store.deleteFolder(id)
    }

    fun openIllust(id: String) = onOpenIllust(id)
}
