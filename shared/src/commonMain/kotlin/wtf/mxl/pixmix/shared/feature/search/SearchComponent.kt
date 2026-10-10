package wtf.mxl.pixmix.shared.feature.search

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.data.repository.SearchRepository
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.feature.actions.FeedActionsController
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.UserPrefs
import wtf.mxl.pixmix.shared.util.mergeUniqueIllusts

class SearchComponent(
    componentContext: ComponentContext,
    private val repo: SearchRepository,
    private val prefs: UserPrefs,
    likeStore: LocalLikeStore,
    bookmarkStore: LocalBookmarkStore,
    illustRepo: IllustRepository,
    imageDownloader: ImageDownloader,
    private val onOpenIllust: (String) -> Unit,
) : ComponentContext by componentContext {

    val layout: StateFlow<FeedLayout> = prefs.feedLayout

    fun setLayout(layout: FeedLayout) = prefs.setFeedLayout(layout)


    data class State(
        val query: String = "",
        val mode: FeedMode = FeedMode.Safe,
        val items: List<IllustSummary> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null,
        /** Last successfully loaded page; zero until the first request succeeds. */
        val page: Int = 0,
        val endReached: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var searchJob: Job? = null
    private var debounceJob: Job? = null
    private var nextPage: Int? = null
    private var failedReset: Boolean = true

    val actions: FeedActionsController = FeedActionsController(
        likeStore = likeStore,
        bookmarkStore = bookmarkStore,
        repo = illustRepo,
        downloader = imageDownloader,
        scope = scope,
    )

    init {
        lifecycle.doOnDestroy { scope.cancel() }
    }

    fun setQuery(q: String) {
        if (q == _state.value.query) return
        debounceJob?.cancel()
        searchJob?.cancel()
        nextPage = null
        _state.value = _state.value.copy(
            query = q,
            items = emptyList(),
            loading = q.isNotBlank(),
            error = null,
            page = 0,
            endReached = false,
        )
        if (q.isBlank()) return
        debounceJob = scope.launch {
            delay(350)
            debounceJob = null
            submit()
        }
    }

    fun clearQuery() {
        debounceJob?.cancel()
        searchJob?.cancel()
        nextPage = null
        _state.value = _state.value.copy(
            query = "", items = emptyList(), loading = false, error = null, page = 0, endReached = false,
        )
    }

    fun setMode(m: FeedMode) {
        if (m == _state.value.mode) return
        debounceJob?.cancel()
        searchJob?.cancel()
        nextPage = null
        _state.value = _state.value.copy(
            mode = m, items = emptyList(), loading = false, error = null, page = 0, endReached = false,
        )
        if (_state.value.query.isNotBlank()) submit()
    }

    fun submit() {
        debounceJob?.cancel()
        debounceJob = null
        if (_state.value.query.isBlank()) return
        load(reset = true)
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.query.isBlank() || s.error != null || s.endReached || s.page == 0) return
        load(reset = false)
    }

    fun retryLoad() {
        if (_state.value.loading) return
        if (_state.value.error == null) return
        load(reset = failedReset)
    }

    private fun load(reset: Boolean) {
        val s = _state.value
        if (s.query.isBlank()) return
        val page = if (reset) 1 else nextPage ?: return
        searchJob?.cancel()
        failedReset = reset
        _state.value = s.copy(loading = true, error = null)
        searchJob = scope.launch {
            val res = repo.searchPage(s.query.trim(), page = page, mode = s.mode)
            currentCoroutineContext().ensureActive()
            if (_state.value.query != s.query || _state.value.mode != s.mode) return@launch
            _state.value = res.fold(
                onSuccess = { fresh ->
                    nextPage = fresh.nextPage
                    _state.value.copy(
                        items = mergeUniqueIllusts(if (reset) emptyList() else s.items, fresh.items),
                        loading = false,
                        page = page,
                        endReached = fresh.nextPage == null,
                    )
                },
                onFailure = { _state.value.copy(loading = false, error = it.message ?: "search failed") },
            )
        }
    }

    fun openIllust(id: String) = onOpenIllust(id)

    fun refresh() {
        if (_state.value.query.isNotBlank()) submit()
    }
}
