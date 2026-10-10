package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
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
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.domain.model.XRestrict
import wtf.mxl.pixmix.shared.util.toMasterPreviewUrl
import wtf.mxl.pixmix.shared.util.toSmallSquareUrl

@Composable
fun IllustFeed(
    items: List<IllustSummary>,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit,
    onEndReached: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
    actions: FeedActions = FeedActions.Noop,
    /** Hi-res prefetch radius: cards within ±N of the visible window get the
     *  full pixiv master1200 image; the rest stay on the cheap 360px placeholder.
     *  Default is platform-tuned (FEED_HI_RES_RADIUS) — generous on Android/Desktop
     *  where there's a disk cache and OkHttp dedup, tight on web where each fetch
     *  is a real network roundtrip and decoding eats the wasm main thread. */
    hiResRadius: Int = FEED_HI_RES_RADIUS,
) {
    if (onEndReached != null) {
        InfiniteScrollEffect(state = state, threshold = 4, onEndReached = onEndReached)
    }

    val hiResRange by remember(state, hiResRadius) {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) IntRange.EMPTY
            else (visible.minOf { it.index } - hiResRadius)..(visible.maxOf { it.index } + hiResRadius)
        }
    }

    // Silently warm the disk cache for the next few off-screen items below the
    // viewport so they appear instantly when scrolled into the hi-res window.
    val context = LocalPlatformContext.current
    val imageLoader = remember(context) { SingletonImageLoader.get(context) }
    val prefetchRange by remember(state, hiResRadius) {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) IntRange.EMPTY
            // Extend further than the hi-res window so the disk cache is warmed by the
            // time the user scrolls these into the hi-res band.
            else (visible.maxOf { it.index } + hiResRadius + 1)..(visible.maxOf { it.index } + hiResRadius + 10)
        }
    }
    // Skipped entirely on web — the prefetch fires more requests than Coil's
    // memory cache and the browser's HTTP cache can dedupe (profile showed the
    // same URL fetched 8× in parallel during 1 sec of scroll), saturating the
    // wasm main thread with decode work. On Android/Desktop the disk cache and
    // OkHttp dedup absorb the cost.
    if (FEED_PREFETCH_ENABLED) {
        LaunchedEffect(prefetchRange, items) {
            prefetchRange.forEach { idx ->
                if (idx in items.indices) {
                    val url = items[idx].thumbnailUrl.toMasterPreviewUrl()
                    imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
                }
            }
        }
    }

    // Keep the source aspect ratio, capped at the viewport height so portrait work
    // stays fully visible and landscape work leaves room for the following card.
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = androidx.compose.ui.Alignment.TopCenter,
    ) {
        val cardHeight = maxHeight
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.id }) { index, illust ->
                FeedCard(
                    illust = illust,
                    loadFullRes = index in hiResRange,
                    cardHeight = cardHeight,
                    onClick = { onClick(illust.id) },
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun FeedCard(
    illust: IllustSummary,
    loadFullRes: Boolean,
    cardHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    actions: FeedActions,
) {
    val pagerState = if (illust.pageCount > 1)
        rememberPagerState(pageCount = { illust.pageCount }) else null
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val ratio = if (illust.width > 0 && illust.height > 0) {
          (illust.width.toFloat() / illust.height).coerceIn(0.3f, 3f)
      } else 1f
      val imageHeight = ((maxWidth - 24.dp).coerceAtLeast(1.dp) / ratio)
          .coerceAtMost((cardHeight - 84.dp).coerceAtLeast(120.dp))
      Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(imageHeight)
                .clickable(onClickLabel = "Открыть иллюстрацию", role = Role.Button, onClick = onClick),
        ) {
            FeedImageBlock(
                illust = illust,
                loadFullRes = loadFullRes,
                pagerState = pagerState,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onClick),
            ) {
                if (illust.author.avatarUrl.isNotBlank()) {
                    PixivImage(
                        url = illust.author.avatarUrl,
                        contentDescription = illust.author.name,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f).clickable(onClick = onClick),
            ) {
                Text(
                    illust.title.ifBlank { "Без названия" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    illust.author.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FeedCardActions(
                illust = illust,
                actions = actions,
                currentPageIndex = pagerState?.currentPage,
            )
        }
      }
    }
}

@Composable
private fun FeedImageBlock(
    illust: IllustSummary,
    loadFullRes: Boolean,
    pagerState: androidx.compose.foundation.pager.PagerState?,
) {
    val imageMod = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.surfaceVariant)

    if (pagerState == null) {
        Box(modifier = imageMod) {
            LayeredPixivImage(
                placeholderUrl = illust.thumbnailUrl.toSmallSquareUrl(),
                fullUrl = illust.thumbnailUrl.toMasterPreviewUrl(),
                contentDescription = illust.title,
                contentScale = ContentScale.Fit,
                loadFullRes = loadFullRes,
            )
            Badges(illust = illust, modifier = Modifier.fillMaxSize())
        }
    } else {
        // Multi-page: VK-style horizontal swipe between pages of the same post.
        // HorizontalPager itself only renders the current ± neighbouring pages,
        // so non-current pages won't even fetch a placeholder.
        Box(modifier = imageMod) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { i ->
                LayeredPixivImage(
                    placeholderUrl = illust.thumbnailUrl.toSmallSquareUrl(i),
                    fullUrl = illust.thumbnailUrl.toMasterPreviewUrl(pageIndex = i),
                    contentDescription = illust.title,
                    contentScale = ContentScale.Fit,
                    loadFullRes = loadFullRes && i == pagerState.currentPage,
                )
            }
            Badges(illust = illust, modifier = Modifier.fillMaxSize())
            ImagePagerControls(pagerState)
            Surface(
                color = Color(0xCC000000),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp),
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    "${pagerState.currentPage + 1}/${illust.pageCount}",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun Badges(illust: IllustSummary, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        if (illust.xRestrict == XRestrict.R18) Badge("R-18", Modifier.align(Alignment.TopStart))
        if (illust.xRestrict == XRestrict.R18G) Badge("R-18G", Modifier.align(Alignment.TopStart))
        if (illust.pageCount > 1) Badge("${illust.pageCount}", Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Badge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(8.dp),
        color = Color(0xCC000000),
        shape = RoundedCornerShape(4.dp),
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
fun InfiniteScrollEffect(
    state: LazyListState,
    threshold: Int = 4,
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
