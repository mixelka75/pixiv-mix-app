package wtf.mxl.pixmix.shared.feature.illust

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.domain.model.IllustDetail
import wtf.mxl.pixmix.shared.domain.model.IllustPage
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.feature.actions.FeedActionsController
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.UserPrefs

class IllustDetailComponent(
    componentContext: ComponentContext,
    val illustId: String,
    private val repo: IllustRepository,
    prefs: UserPrefs,
    likeStore: LocalLikeStore,
    private val bookmarkStore: LocalBookmarkStore,
    imageDownloader: ImageDownloader,
    private val onOpenViewer: (illustId: String, startIndex: Int) -> Unit,
    private val onOpenIllust: (String) -> Unit,
    private val onOpenTagSearch: (String) -> Unit,
    private val onBack: () -> Unit,
) : ComponentContext by componentContext {

    data class State(
        val detail: IllustDetail? = null,
        val pages: List<IllustPage> = emptyList(),
        val related: List<IllustSummary> = emptyList(),
        val loading: Boolean = true,
        val loadingRelated: Boolean = false,
        val error: String? = null,
        val relatedError: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val layout: StateFlow<FeedLayout> = prefs.feedLayout

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var loadJob: Job? = null
    private var relatedJob: Job? = null

    val actions: FeedActionsController = FeedActionsController(
        likeStore = likeStore,
        bookmarkStore = bookmarkStore,
        repo = repo,
        downloader = imageDownloader,
        scope = scope,
    )

    init {
        lifecycle.doOnDestroy { scope.cancel() }
        load()
    }

    fun toIllustSummary(): IllustSummary? {
        val d = _state.value.detail ?: return null
        return IllustSummary(
            id = d.id,
            title = d.title,
            kind = d.kind,
            xRestrict = d.xRestrict,
            width = d.width,
            height = d.height,
            pageCount = d.pageCount,
            thumbnailUrl = d.previewUrl,
            tags = d.tags,
            author = d.author,
            isMasked = false,
        )
    }

    fun retry() = load()
    fun retryRelated() = loadRelated()
    fun back() = onBack()
    fun openViewer(index: Int) = onOpenViewer(illustId, index)
    fun openIllust(id: String) = onOpenIllust(id)
    fun openTag(tag: String) = onOpenTagSearch(tag)

    private fun load() {
        loadJob?.cancel()
        relatedJob?.cancel()
        loadJob = scope.launch {
            _state.value = _state.value.copy(loading = true, error = null, loadingRelated = false, relatedError = null)
            val detailRequest = async { repo.detail(illustId) }
            val pagesRequest = async { repo.pages(illustId) }
            val detailRes = detailRequest.await()
            val pagesRes = pagesRequest.await()
            currentCoroutineContext().ensureActive()
            detailRes.getOrNull()?.let { detail ->
                if (detail.isLiked) actions.likeStore.markLiked(illustId)
                detail.bookmarkId?.let { bookmarkStore.rememberPixivBookmark(illustId, it, detail.bookmarkPrivate) }
            }
            _state.value = when {
                detailRes.isSuccess && pagesRes.isSuccess -> _state.value.copy(
                    detail = detailRes.getOrThrow(),
                    pages = pagesRes.getOrThrow(),
                    loading = false,
                )
                else -> _state.value.copy(
                    loading = false,
                    error = (detailRes.exceptionOrNull() ?: pagesRes.exceptionOrNull())?.message
                        ?: "load failed",
                )
            }
            if (_state.value.error == null) loadRelated()
        }
    }

    private fun loadRelated() {
        relatedJob?.cancel()
        relatedJob = scope.launch {
            _state.value = _state.value.copy(loadingRelated = true, relatedError = null)
            val result = repo.related(illustId)
            currentCoroutineContext().ensureActive()
            _state.value = result.fold(
                onSuccess = { _state.value.copy(loadingRelated = false, related = it.distinctBy { item -> item.id }) },
                onFailure = { _state.value.copy(loadingRelated = false, relatedError = it.message ?: "Не удалось загрузить похожие работы") },
            )
        }
    }
}
