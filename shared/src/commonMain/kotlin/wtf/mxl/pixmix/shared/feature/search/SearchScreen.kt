package wtf.mxl.pixmix.shared.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.ui.AgeFilter
import wtf.mxl.pixmix.shared.ui.FeedActionsHost
import wtf.mxl.pixmix.shared.ui.GalleryLayoutToggle
import wtf.mxl.pixmix.shared.ui.IllustCollection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(component: SearchComponent, modifier: Modifier = Modifier) {
    val state by component.state.collectAsState()
    val layout by component.layout.collectAsState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val submit = {
        component.submit()
        focusManager.clearFocus()
    }

    // Autofocus the search field when the user lands on the tab and there's no
    // existing query — saves them an extra tap on desktop especially.
    LaunchedEffect(Unit) {
        if (state.query.isBlank()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = component::setQuery,
            shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Поиск по тегам") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                Row {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = component::clearQuery) {
                            Icon(Icons.Filled.Clear, contentDescription = "Очистить")
                        }
                    }
                    IconButton(onClick = submit, enabled = state.query.isNotBlank()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Искать")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp)
                .focusRequester(focusRequester),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AgeFilter(state.mode, component::setMode, modifier = Modifier.weight(1f, fill = false).widthIn(max = 360.dp).fillMaxWidth())
            GalleryLayoutToggle(layout, component::setLayout)
        }
        FeedActionsHost(controller = component.actions) { actions ->
            PullToRefreshBox(
                isRefreshing = state.loading && state.items.isNotEmpty(),
                onRefresh = component::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                IllustCollection(
                    items = state.items,
                    layout = layout,
                    loading = state.loading,
                    error = state.error,
                    emptyMessage = if (state.query.isBlank()) "Введите тег или название"
                        else if (state.mode == FeedMode.R18) "Работ 18+ не найдено. Проверьте тег и настройки показа R-18 на сайте pixiv."
                        else "Ничего не найдено. Попробуйте другой тег или название.",
                    emptyIcon = Icons.Filled.Search,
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
