package wtf.mxl.pixmix.shared.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.ui.IllustCollection
import wtf.mxl.pixmix.shared.ui.GalleryHeader
import wtf.mxl.pixmix.shared.ui.GalleryLayoutToggle
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.ui.FeedActionsHost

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
                onLogout = component::logout,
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
    onLogout: () -> Unit,
    onSignIn: () -> Unit,
    loggedIn: Boolean,
    layout: FeedLayout,
    onLayoutChange: (FeedLayout) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            GalleryHeader(
                title = if (loggedIn) "Для вас" else "Популярное сегодня",
                subtitle = if (loggedIn) "Discovery pixiv" else "Войдите для рекомендаций и фильтра 18+",
                actions = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Обновить ленту")
                        }
                        if (loggedIn) {
                            IconButton(onClick = onLogout) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Выйти из аккаунта")
                            }
                        } else {
                            FilledTonalButton(onClick = onSignIn) { Text("Войти") }
                        }
                    }
                },
            )
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (loggedIn) ModeChips(current, onSelect, modifier = Modifier.weight(1f))
                else Text("Дневной рейтинг", modifier = Modifier.weight(1f))
                GalleryLayoutToggle(layout, onLayoutChange)
            }
        }
    }
}

@Composable
private fun ModeChips(current: FeedMode, onSelect: (FeedMode) -> Unit, modifier: Modifier) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FeedMode.entries.forEach { mode ->
            FilterChip(selected = mode == current, onClick = { onSelect(mode) }, label = { Text(mode.label()) })
        }
    }
}

private fun FeedMode.label(): String = when (this) {
    FeedMode.Safe -> "Без 18+"
    FeedMode.All -> "Все"
    FeedMode.R18 -> "18+"
}
