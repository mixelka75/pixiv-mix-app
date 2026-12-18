package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import kotlinx.coroutines.flow.distinctUntilChanged
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.domain.model.XRestrict
import wtf.mxl.pixmix.shared.util.toMasterPreviewUrl
import wtf.mxl.pixmix.shared.util.toSmallSquareUrl

@Composable
fun IllustTileFeed(
    items: List<IllustSummary>,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit,
    onEndReached: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    actions: FeedActions = FeedActions.Noop,
    hiResRadius: Int = FEED_HI_RES_RADIUS,
) {
    if (onEndReached != null) {
        StaggeredInfiniteScrollEffect(state = state, threshold = 8, onEndReached = onEndReached)
    }

    val hiResRange by remember(state, hiResRadius) {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) IntRange.EMPTY
            else (visible.minOf { it.index } - hiResRadius)..(visible.maxOf { it.index } + hiResRadius)
        }
    }

    val context = LocalPlatformContext.current
    val imageLoader = remember(context) { SingletonImageLoader.get(context) }
    val prefetchRange by remember(state, hiResRadius) {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) IntRange.EMPTY
            else (visible.maxOf { it.index } + hiResRadius + 1)..(visible.maxOf { it.index } + hiResRadius + 9)
        }
    }
    // Web disables prefetch entirely (see FeedTuning); on Android/Desktop the
    // disk cache and OkHttp dedup absorb the request cost.
    LaunchedEffect(prefetchRange, items) {
        prefetchRange.forEach { idx ->
            if (idx in items.indices) {
                val url = items[idx].thumbnailUrl.toMasterPreviewUrl()
                imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
            }
        }
    }

    val direction = LocalLayoutDirection.current
    val sidePadding = contentPadding.calculateLeftPadding(direction) + contentPadding.calculateRightPadding(direction)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val usableWidth = (maxWidth - sidePadding).coerceAtLeast(1.dp)
        val gutter = if (maxWidth < 600.dp) 10.dp else 18.dp
        val columnsCount = when {
            usableWidth < 262.dp -> 1
            usableWidth < 560.dp -> 2
            usableWidth < 840.dp -> 3
            else -> ((usableWidth + gutter) / (225.dp + gutter)).toInt().coerceIn(3, 8)
        }
        // Width of a single tile column (in dp). Used to compute deterministic tile heights
        // so the staggered grid never leaves vertical gaps mid-column.
        val tileWidth = ((usableWidth - gutter * (columnsCount - 1)) / columnsCount).coerceAtLeast(1.dp)

        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(columnsCount),
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = contentPadding,
            verticalItemSpacing = gutter,
            horizontalArrangement = Arrangement.spacedBy(gutter),
        ) {
            itemsIndexed(items, key = { _, it -> it.id }) { index, illust ->
                Tile(
                    illust = illust,
                    tileWidth = tileWidth,
                    loadFullRes = index in hiResRange,
                    onClick = { onClick(illust.id) },
                    actions = actions,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    illust: IllustSummary,
    tileWidth: androidx.compose.ui.unit.Dp,
    loadFullRes: Boolean,
    onClick: () -> Unit,
    actions: FeedActions,
) {
    // Native source aspect ratio. If the API didn't include dims (width/height == 0),
    // default to a square so the tile doesn't degenerate to 0-height (which manifests as
    // big visual gaps because surrounding tiles try to fill around an invisible item).
    val ratio = if (illust.width <= 0 || illust.height <= 0) 1f
        else (illust.width.toFloat() / illust.height).coerceIn(0.56f, 1.8f)
    // Compute height in dp so the staggered grid measures items deterministically — using
    // Modifier.aspectRatio inside a staggered grid can produce mid-column gaps because the
    // grid pre-allocates space before the modifier resolves.
    val tileHeight = (tileWidth / ratio).coerceAtLeast(if (illust.pageCount > 1) 146.dp else 96.dp)
    val pagerState = if (illust.pageCount > 1)
        rememberPagerState(pageCount = { illust.pageCount }) else null
    val tileMod = Modifier.fillMaxWidth().combinedClickable(
        role = Role.Button, onClickLabel = "Открыть иллюстрацию", onClick = onClick,
        onLongClickLabel = "Скачать", onLongClick = { actions.onDownloadClick(illust, pagerState?.currentPage) },
    )
    Column(modifier = tileMod) {
        Box(modifier = Modifier.fillMaxWidth().height(tileHeight).clip(RoundedCornerShape(15.dp))) {
            if (pagerState == null) {
                LayeredPixivImage(
                    placeholderUrl = illust.thumbnailUrl.toSmallSquareUrl(),
                    fullUrl = illust.thumbnailUrl.toMasterPreviewUrl(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    loadFullRes = loadFullRes,
                    showLoadingBadge = false,
                )
            } else {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { i ->
                    LayeredPixivImage(
                        placeholderUrl = illust.thumbnailUrl.toSmallSquareUrl(i),
                        fullUrl = illust.thumbnailUrl.toMasterPreviewUrl(pageIndex = i),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        loadFullRes = loadFullRes && i == pagerState.currentPage,
                        showLoadingBadge = false,
                    )
                }
            }
            if (illust.xRestrict != XRestrict.Safe) {
                TileBadge(if (illust.xRestrict == XRestrict.R18) "R-18" else "R-18G", Modifier.align(Alignment.TopStart))
            }
            if (pagerState != null) {
                ImagePagerControls(pagerState, compact = true)
                TileBadge("${pagerState.currentPage + 1} / ${illust.pageCount}", Modifier.align(Alignment.TopEnd))
            }
            GridActions(
                illust = illust,
                actions = actions,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            )
        }
        ArtworkCaption(illust, actions)
    }
}

@Composable
private fun TileBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(6.dp),
        color = Color(0xCC000000),
        shape = RoundedCornerShape(8.dp),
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
private fun StaggeredInfiniteScrollEffect(
    state: LazyStaggeredGridState,
    threshold: Int,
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
