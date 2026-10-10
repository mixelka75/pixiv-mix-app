package wtf.mxl.pixmix.shared.feature.ranking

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
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.data.repository.RankingRepository
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.feature.actions.FeedActionsController
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.UserPrefs
import wtf.mxl.pixmix.shared.util.mergeUniqueIllusts

enum class RankingPeriod(val wire: String) {
    Daily("daily"),
    Weekly("weekly"),
    Monthly("monthly"),
    Rookie("rookie"),
    Original("original"),
    DailyR18("daily_r18"),
    WeeklyR18("weekly_r18"),
}

class RankingComponent(
    componentContext: ComponentContext,
    private val repo: RankingRepository,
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
        val period: RankingPeriod = RankingPeriod.Daily,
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
    private var loadJob: Job? = null
    private var nextPage: Int? = null
    private var rankingDate: String? = null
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

    fun setPeriod(p: RankingPeriod) {
        if (p == _state.value.period) return
        nextPage = null
        rankingDate = null
        _state.value = _state.value.copy(period = p, items = emptyList(), page = 0, endReached = false)
        load(reset = true)
    }

    fun openIllust(id: String) = onOpenIllust(id)

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.endReached || s.error != null || s.page == 0) return
        load(reset = false)
    }

    fun refresh() = load(reset = true)

    fun retryLoad() {
        if (_state.value.loading || _state.value.error == null) return
        load(reset = failedReset)
    }

    private fun load(reset: Boolean) {
        val s = _state.value
        val page = if (reset) 1 else nextPage ?: return
        val date = if (reset) null else rankingDate
        loadJob?.cancel()
        failedReset = reset
        _state.value = s.copy(loading = true, error = null)
        loadJob = scope.launch {
            val res = repo.rankingPage(mode = s.period.wire, page = page, date = date)
            // Abort if period flipped mid-flight — otherwise old results merge into new period.
            currentCoroutineContext().ensureActive()
            if (_state.value.period != s.period) return@launch
            _state.value = res.fold(
                onSuccess = { fresh ->
                    nextPage = fresh.nextPage
                    rankingDate = fresh.date
                    _state.value.copy(
                        items = mergeUniqueIllusts(if (reset) emptyList() else s.items, fresh.items),
                        loading = false,
                        page = page,
                        endReached = fresh.nextPage == null,
                    )
                },
                onFailure = { _state.value.copy(error = it.message ?: "ranking failed", loading = false) },
            )
        }
    }
}
