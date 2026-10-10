package wtf.mxl.pixmix.shared.feature.ranking

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.ui.IllustCollection
import wtf.mxl.pixmix.shared.ui.GalleryHeader
import wtf.mxl.pixmix.shared.ui.GalleryLayoutToggle
import androidx.compose.ui.Alignment
import wtf.mxl.pixmix.shared.ui.FeedActionsHost

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RankingScreen(component: RankingComponent, modifier: Modifier = Modifier) {
    val state by component.state.collectAsState()
    val layout by component.layout.collectAsState()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            // Sticky chips: stay visible at any scroll position. Was a regular Row
            // inside the Column, scrolled away with the feed and forced a return-to-top
            // every time you wanted to switch period.
            Surface(color = MaterialTheme.colorScheme.background) {
              Column {
                GalleryHeader("Лучшее на pixiv", "Работы, которые выбирает сообщество")
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RankingPeriod.entries.forEach { period ->
                            FilterChip(selected = period == state.period,
                                onClick = { component.setPeriod(period) }, label = { Text(period.label()) })
                        }
                    }
                    GalleryLayoutToggle(layout, component::setLayout)
                }
              }
            }
        },
    ) { padding ->
        FeedActionsHost(controller = component.actions) { actions ->
            PullToRefreshBox(
                isRefreshing = state.loading && state.items.isNotEmpty(),
                onRefresh = component::refresh,
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                IllustCollection(
                    items = state.items,
                    layout = layout,
                    loading = state.loading,
                    error = state.error,
                    emptyMessage = "В этом рейтинге пока нет иллюстраций.",
                    hasMore = !state.endReached,
                    onClick = component::openIllust,
                    onLoadMore = component::loadMore,
                    onRetry = component::retryLoad,
                    actions = actions,
                )
            }
        }
    }
}

private fun RankingPeriod.label(): String = when (this) {
    RankingPeriod.Daily -> "За день"
    RankingPeriod.Weekly -> "За неделю"
    RankingPeriod.Monthly -> "За месяц"
    RankingPeriod.Rookie -> "Новые авторы"
    RankingPeriod.Original -> "Оригинальные"
    RankingPeriod.DailyR18 -> "За день · 18+"
    RankingPeriod.WeeklyR18 -> "За неделю · 18+"
}
