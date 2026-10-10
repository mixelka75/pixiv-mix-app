package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.flow.distinctUntilChanged
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.domain.model.XRestrict

@Composable
fun IllustGrid(
    items: List<IllustSummary>,
    modifier: Modifier = Modifier,
    minCellSize: Dp = 140.dp,
    onClick: (String) -> Unit,
    onEndReached: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    state: LazyGridState = rememberLazyGridState(),
    actions: FeedActions = FeedActions.Noop,
) {
    if (onEndReached != null) {
        GridInfiniteScrollEffect(state = state, threshold = 6, onEndReached = onEndReached)
    }
    LazyVerticalGrid(
        // Adaptive: number of columns scales with available width — looks right on
        // both phone (3) and desktop window (5–8 depending on size).
        columns = GridCells.Adaptive(minSize = minCellSize),
        modifier = modifier.fillMaxSize(),
        state = state,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items, key = { it.id }) { illust ->
            IllustCell(illust = illust, actions = actions, onClick = { onClick(illust.id) })
        }
    }
}

@Composable
private fun IllustCell(
    illust: IllustSummary,
    actions: FeedActions,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Открыть иллюстрацию", role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant)) {
                PixivImage(url = illust.thumbnailUrl, contentDescription = null, modifier = Modifier.fillMaxSize())
                if (illust.xRestrict == XRestrict.R18) Badge("R-18", Modifier.align(Alignment.TopStart))
                if (illust.xRestrict == XRestrict.R18G) Badge("R-18G", Modifier.align(Alignment.TopStart))
                if (illust.pageCount > 1) Badge("${illust.pageCount} стр.", Modifier.align(Alignment.TopEnd))
                BookmarkOverlayButton(
                    illust = illust,
                    actions = actions,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                )
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(illust.title.ifBlank { "Без названия" }, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(illust.author.name, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Badge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(8.dp),
        color = Color(0xCC000000),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun GridInfiniteScrollEffect(
    state: LazyGridState,
    threshold: Int = 6,
    onEndReached: () -> Unit,
) {
    val currentOnEndReached by rememberUpdatedState(onEndReached)
    val shouldLoadMore by remember(state, threshold) {
        derivedStateOf {
            val total = state.layoutInfo.totalItemsCount
            if (total == 0) return@derivedStateOf false
            val lastVisible = state.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: return@derivedStateOf false
            lastVisible >= total - 1 - threshold
        }
    }
    LaunchedEffect(state, threshold) {
        snapshotFlow { shouldLoadMore to state.layoutInfo.totalItemsCount }
            .distinctUntilChanged()
            .collect { (nearEnd, _) -> if (nearEnd) currentOnEndReached() }
    }
}
