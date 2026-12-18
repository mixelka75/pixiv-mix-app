package wtf.mxl.pixmix.shared.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.ui.AgeFilter
import wtf.mxl.pixmix.shared.ui.FeedActionsHost
import wtf.mxl.pixmix.shared.ui.GalleryLayoutToggle
import wtf.mxl.pixmix.shared.ui.IllustCollection
import wtf.mxl.pixmix.shared.ui.PixMixMark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(component: HomeComponent, modifier: Modifier = Modifier) {
    val state by component.state.collectAsState()
    val layout by component.layout.collectAsState()
    val session by component.session.collectAsState()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ModeBar(
                current = state.mode,
                onSelect = component::setMode,
                onRefresh = component::refresh,
                onSignIn = component::signIn,
                loggedIn = session != null,
                layout = layout,
                onLayoutChange = component::setLayout,
            )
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
                    emptyMessage = if (state.mode == FeedMode.R18)
                        "Pixiv не вернул работ 18+. Проверьте настройки показа R-18 на сайте pixiv."
                    else "Иллюстраций пока нет. Обновите ленту.",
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

@Composable
private fun ModeBar(
    current: FeedMode,
    onSelect: (FeedMode) -> Unit,
    onRefresh: () -> Unit,
    onSignIn: () -> Unit,
    loggedIn: Boolean,
    layout: FeedLayout,
    onLayoutChange: (FeedLayout) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 680.dp
        val showLogo = !wide && maxWidth >= 350.dp
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (showLogo) {
                    PixMixMark(Modifier.size(32.dp))
                    Spacer(Modifier.size(10.dp))
                }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (loggedIn) "Для вас" else "Лента дня",
                        style = if (wide) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, contentDescription = "Обновить ленту", modifier = Modifier.size(20.dp)) }
                }
                if (wide && loggedIn) AgeFilter(current, onSelect, Modifier.width(320.dp))
                GalleryLayoutToggle(layout, onLayoutChange)
                if (!loggedIn) {
                    FilledTonalButton(onClick = onSignIn) { Text("Войти") }
                }
            }
            if (!wide && loggedIn) AgeFilter(current, onSelect, Modifier.fillMaxWidth())
        }
    }
}
