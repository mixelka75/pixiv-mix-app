package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.domain.model.IllustSummary

/**
 * Callbacks the feed/tile rows need from their host screen. Bundled because all three
 * feed entry points (Home, Search, Ranking) render the same set of buttons identically.
 */
@Stable
data class FeedActions(
    val isSynced: (IllustSummary) -> Boolean,
    val onHeart: (IllustSummary) -> Unit,
    val likedIds: Set<String>,
    val pending: Set<String> = emptySet(),
    val bookmarkedIds: Set<String>,
    val onLike: (String) -> Unit,
    val onBookmarkClick: (IllustSummary) -> Unit,
    val onDownloadClick: (IllustSummary, currentPageIndex: Int?) -> Unit,
) {
    fun isLiked(id: String) = id in likedIds
    fun isBookmarked(id: String) = id in bookmarkedIds

    companion object {
        val Noop = FeedActions(
            isSynced = { false },
            onHeart = {},
            likedIds = emptySet(),
            bookmarkedIds = emptySet(),
            onLike = {},
            onBookmarkClick = {},
            onDownloadClick = { _, _ -> },
        )
    }
}

/**
 * Compact icon row used inside the metadata strip of a feed card.
 */
@Composable
fun FeedCardActions(
    illust: IllustSummary,
    actions: FeedActions,
    currentPageIndex: Int?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        HeartIcon(illust, actions, overlay = false)
        ActionIcon(
            icon = if (actions.isBookmarked(illust.id)) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
            tinted = actions.isBookmarked(illust.id),
            description = "В коллекцию",
            onClick = { actions.onBookmarkClick(illust) },
        )
        ActionIcon(
            icon = Icons.Filled.Download,
            tinted = false,
            description = "Скачать",
            onClick = { actions.onDownloadClick(illust, currentPageIndex) },
        )
    }
}

/**
 * Variant for tile (grid) overlay — translucent dark background so icons stay legible
 * over arbitrary illust colors.
 */
@Composable
fun TileOverlayActions(
    illust: IllustSummary,
    actions: FeedActions,
    currentPageIndex: Int?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x99000000))
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        OverlayBookmarks(illust, actions)
        OverlayIcon(
            icon = Icons.Filled.Download,
            tinted = false,
            description = "Скачать",
            onClick = { actions.onDownloadClick(illust, currentPageIndex) },
        )
    }
}

@Composable
fun GridActions(
    illust: IllustSummary,
    actions: FeedActions,
    modifier: Modifier = Modifier,
) {
    Row(modifier.clip(RoundedCornerShape(50)).background(Color(0x99000000))) {
        OverlayBookmarks(illust, actions)
    }
}

@Composable
private fun OverlayBookmarks(illust: IllustSummary, actions: FeedActions) {
    HeartIcon(illust, actions, overlay = true)
    val saved = actions.isBookmarked(illust.id)
    OverlayIcon(
        if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
        saved, "В коллекцию",
    ) { actions.onBookmarkClick(illust) }
}

@Composable
private fun HeartIcon(illust: IllustSummary, actions: FeedActions, overlay: Boolean) {
    val synced = actions.isSynced(illust)
    val waiting = illust.id in actions.pending
    val color = when {
        synced -> Color(0xFFFF5876)
        overlay -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    IconButton(
        onClick = { actions.onHeart(illust) },
        enabled = !waiting,
        modifier = Modifier.size(if (overlay) 34.dp else 36.dp),
    ) {
        if (waiting) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = color, strokeWidth = 2.dp)
        else Icon(
            imageVector = if (synced) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = if (synced) "Изменить закладку pixiv" else "В публичные закладки pixiv",
            tint = color,
        )
    }
}

@Composable
private fun ActionIcon(
    icon: ImageVector,
    tinted: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (tinted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun OverlayIcon(
    icon: ImageVector,
    tinted: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (tinted) MaterialTheme.colorScheme.primary else Color.White,
        )
    }
}
