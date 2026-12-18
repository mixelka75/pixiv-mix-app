package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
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
fun GridActions(illust: IllustSummary, actions: FeedActions, modifier: Modifier = Modifier) {
    Row(modifier.clip(CircleShape).background(Color(0x99000000))) {
        HeartIcon(illust, actions, overlay = true)
    }
}

@Composable
internal fun ArtworkCaption(illust: IllustSummary, actions: FeedActions) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val showAvatar = maxWidth >= 200.dp && illust.author.avatarUrl.isNotBlank()
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showAvatar) {
                PixivImage(url = illust.author.avatarUrl, contentDescription = null, modifier = Modifier.size(32.dp).clip(CircleShape))
            }
            Column(Modifier.weight(1f)) {
                Text(illust.title.ifBlank { "Без названия" }, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(illust.author.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val saved = actions.isBookmarked(illust.id)
            ActionIcon(if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, saved, "В коллекцию") {
                actions.onBookmarkClick(illust)
            }
        }
    }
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
        modifier = Modifier.size(if (overlay) 38.dp else 36.dp),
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
            modifier = Modifier.size(20.dp),
            tint = if (tinted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        )
    }
}
