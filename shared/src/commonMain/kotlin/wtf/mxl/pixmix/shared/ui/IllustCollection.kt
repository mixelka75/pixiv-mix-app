package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.util.userMessage

/** Keep existing results usable while loading or retrying another page. */
@Composable
fun IllustCollection(
    items: List<IllustSummary>,
    layout: FeedLayout,
    onClick: (String) -> Unit,
    actions: FeedActions,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    error: String? = null,
    emptyMessage: String = "Иллюстраций пока нет",
    emptyIcon: ImageVector = Icons.Filled.Collections,
    hasMore: Boolean = false,
    onLoadMore: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                items.isEmpty() && loading -> IllustGridSkeleton()
                items.isEmpty() && error != null -> ErrorState(
                    message = error.displayMessage(),
                    modifier = Modifier.align(Alignment.Center),
                    onRetry = onRetry,
                )
                items.isEmpty() -> GalleryEmptyState(emptyMessage, modifier = Modifier.align(Alignment.Center), icon = emptyIcon)
                else -> {
                    val loadMore = onLoadMore.takeIf { hasMore && !loading && error == null }
                    when (layout) {
                        FeedLayout.Grid -> IllustGrid(
                            items = items,
                            onClick = onClick,
                            onEndReached = loadMore,
                            actions = actions,
                        )
                        FeedLayout.Feed -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            if (maxWidth >= WIDE_FEED_BREAKPOINT) {
                                IllustTileFeed(
                                    items = items,
                                    onClick = onClick,
                                    onEndReached = loadMore,
                                    actions = actions,
                                )
                            } else {
                                IllustFeed(
                                    items = items,
                                    onClick = onClick,
                                    onEndReached = loadMore,
                                    actions = actions,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (items.isNotEmpty() && (loading || error != null)) {
            Surface(
                color = if (error != null) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    Text(
                        text = error?.displayMessage() ?: "Загрузка иллюстраций…",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (error != null) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSurface,
                    )
                    if (error != null && !loading && onRetry != null) {
                        TextButton(onClick = onRetry) { Text("Повторить") }
                    }
                }
            }
        }
    }
}

private fun String.displayMessage(): String = Throwable(this).userMessage()
