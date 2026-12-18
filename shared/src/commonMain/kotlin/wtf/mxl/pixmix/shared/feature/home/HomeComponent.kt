package wtf.mxl.pixmix.shared.feature.home

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import kotlinx.coroutines.CoroutineScope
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
import wtf.mxl.pixmix.shared.auth.SessionStore
import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.DiscoveryRepository
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.data.repository.RankingPage
import wtf.mxl.pixmix.shared.data.repository.RankingRepository
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.feature.actions.FeedActionsController
import wtf.mxl.pixmix.shared.network.cookies.PersistentCookiesStorage
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.UserPrefs
import wtf.mxl.pixmix.shared.util.mergeUniqueIllusts

class HomeComponent(
    componentContext: ComponentContext,
    private val discovery: DiscoveryRepository,
    private val sessionStore: SessionStore,
    private val cookies: PersistentCookiesStorage,
    private val prefs: UserPrefs,
    likeStore: LocalLikeStore,
    bookmarkStore: LocalBookmarkStore,
    illustRepo: IllustRepository,
    imageDownloader: ImageDownloader,
    private val onOpenIllust: (String) -> Unit,
    private val ranking: RankingRepository,
    private val onOpenLogin: () -> Unit = {},
) : ComponentContext by componentContext {

    data class State(
        val mode: FeedMode = FeedMode.Safe,
        val items: List<IllustSummary> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null,
        val endReached: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val layout: StateFlow<FeedLayout> = prefs.feedLayout

    fun setLayout(layout: FeedLayout) = prefs.setFeedLayout(layout)
    val session = sessionStore.session
    fun signIn() = onOpenLogin()

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var loadJob: Job? = null
    private var guestPage: Int = 1
    private var guestDate: String? = null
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
        load(reset = true)
    }

    fun openIllust(id: String) = onOpenIllust(id)

    fun setMode(mode: FeedMode) {
        if (mode == _state.value.mode) return
        _state.value = _state.value.copy(mode = mode, items = emptyList(), endReached = false)
        load(reset = true)
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.error != null || s.endReached) return
        load(reset = false)
    }

    fun refresh() = load(reset = true)

    fun retryLoad() {
        if (_state.value.loading || _state.value.error == null) return
        load(reset = failedReset)
    }

    fun logout() {
        // Order matters: clear cookies *before* sessionStore.clear() — sessionStore.clear()
        // triggers the RootComponent to navigate to Login, and any in-flight request that
        // races with the navigation must use cleared cookies, not the previous user's.
        scope.launch {
            cookies.clear()
            sessionStore.clear()
        }
    }

    private fun load(reset: Boolean) {
        val current = _state.value
        loadJob?.cancel()
        failedReset = reset
        _state.value = current.copy(loading = true, error = null)
        loadJob = scope.launch {
            val guest = !sessionStore.isLoggedIn()
            val result = if (guest) {
                ranking.rankingPage(
                    page = if (reset) 1 else guestPage,
                    date = if (reset) null else guestDate,
                )
            } else {
                discovery.discover(current.mode).map { RankingPage(it, null, null) }
            }
            // If a setMode/refresh fired during the suspend, abort instead of stomping
            // the new state with old-mode results.
            currentCoroutineContext().ensureActive()
            if (_state.value.mode != current.mode) return@launch
            _state.value = result.fold(
                onSuccess = { fresh ->
                    if (guest) {
                        guestPage = fresh.nextPage ?: 1
                        guestDate = fresh.date
                    }
                    val before = if (reset) emptyList() else current.items
                    val merged = mergeUniqueIllusts(before, fresh.items)
                    _state.value.copy(
                        items = merged, loading = false,
                        endReached = if (guest) fresh.nextPage == null else merged.size == before.size,
                    )
                },
                onFailure = { _state.value.copy(error = it.message ?: "unknown error", loading = false) },
            )
        }
    }

}
