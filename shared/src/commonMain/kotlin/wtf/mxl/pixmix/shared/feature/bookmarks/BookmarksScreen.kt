package wtf.mxl.pixmix.shared.feature.bookmarks

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.data.local.BookmarkFolder
import wtf.mxl.pixmix.shared.data.local.LocalBookmarksData
import wtf.mxl.pixmix.shared.prefs.BookmarkSort
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.ui.FeedActionsHost
import wtf.mxl.pixmix.shared.ui.GalleryHeader
import wtf.mxl.pixmix.shared.ui.GalleryLayoutToggle
import wtf.mxl.pixmix.shared.ui.GalleryEmptyState
import wtf.mxl.pixmix.shared.ui.IllustCollection
import wtf.mxl.pixmix.shared.ui.PixivImage
import wtf.mxl.pixmix.shared.util.toMasterPreviewUrl

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(component: BookmarksComponent, modifier: Modifier = Modifier) {
    val data by component.data.collectAsState()
    val layout by component.layout.collectAsState()
    val selectedFolderId by component.selectedFolderId.collectAsState()
    val openFolder = remember(data, selectedFolderId) {
        selectedFolderId?.let { id -> data.folders.firstOrNull { it.id == id } }
    }
    val currentSort by component.sort.collectAsState()
    val remote by component.remote.collectAsState()
    val active = remote

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
          Column {
            GalleryHeader(
                title = openFolder?.name ?: "Закладки",
                subtitle = if (active != null) "pixiv · " + artworkCount(active.total)
                    else if (openFolder == null) "Локальные коллекции"
                    else "${artworkCount(data.itemsInFolder(openFolder.id))} в коллекции",
                actions = {
                    if (active != null) {
                        IconButton(onClick = { component.loadPixiv(reset = true) }, enabled = !active.loading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Обновить закладки")
                        }
                        GalleryLayoutToggle(layout, component::setLayout)
                    }
                },
                leading = {
                    if (openFolder != null) {
                        IconButton(onClick = { component.back() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад к папкам")
                        }
                    }
                },
            )
            if (openFolder == null && component.userId != null) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(selected = active == null, onClick = { component.back() }, label = { Text("Коллекции") })
                    FilterChip(selected = active?.private == false, onClick = { component.showPixiv(false) }, label = { Text("На pixiv") })
                    FilterChip(selected = active?.private == true, onClick = { component.showPixiv(true) }, label = { Text("Приватные") })
                }
            }
            if (openFolder != null) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Просмотр", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    GalleryLayoutToggle(layout, component::setLayout)
                    SortMenu(current = currentSort, onSelect = component::setSort)
                }
            }
          }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (active != null) {
                val removed by component.store.removed.collectAsState()
                val visible = active.works.filterNot { it.id in removed }
                FeedActionsHost(controller = component.actions) { actions ->
                    key(active.private) {
                        IllustCollection(
                            items = visible, layout = layout, onClick = component::openIllust, actions = actions,
                            loading = active.loading, error = active.error, hasMore = active.nextOffset != null,
                            onLoadMore = component::morePixiv, onRetry = component::retryPixiv,
                            emptyMessage = "Нет доступных закладок pixiv",
                        )
                    }
                }
            } else if (openFolder == null) {
                FolderGrid(
                    data = data,
                    onOpen = component::openFolder,
                    onDelete = component::deleteFolder,
                )
            } else {
                FolderContent(
                    component = component,
                    folder = openFolder,
                    layout = layout,
                    sort = currentSort,
                )
            }
        }
    }
}

@Composable
private fun FolderGrid(
    data: LocalBookmarksData,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<BookmarkFolder?>(null) }

    if (data.folders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            GalleryEmptyState(
                message = "Соберите свою первую коллекцию. Нажмите закладку у понравившейся работы и создайте папку.",
                icon = Icons.Filled.Folder,
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(data.folders, key = { it.id }) { folder ->
            FolderCard(
                folder = folder,
                cover = data.firstCoverUrl(folder.id),
                count = data.itemsInFolder(folder.id),
                onClick = { onOpen(folder.id) },
                onLongPress = { pendingDelete = folder },
            )
        }
    }

    pendingDelete?.let { folder ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить папку «${folder.name}»?") },
            text = {
                Text(
                    "Локальные закладки только в этой папке будут удалены. Иллюстрации в других папках и закладки на pixiv сохранятся.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(folder.id)
                    pendingDelete = null
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Отмена") }
            },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FolderCard(
    folder: BookmarkFolder,
    cover: String?,
    count: Int,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickable(
                onClick = onClick,
                onClickLabel = "Открыть папку",
                onLongClick = onLongPress,
                onLongClickLabel = "Удалить папку",
                role = Role.Button,
            )
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            if (cover != null) {
                PixivImage(
                    url = cover,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.Center).size(48.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(folder.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    artworkCount(count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
            IconButton(onClick = onLongPress, modifier = Modifier.padding(start = 4.dp)) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Удалить папку «${folder.name}»",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
            }
        }
    }
}

@Composable
private fun FolderContent(
    component: BookmarksComponent,
    folder: BookmarkFolder,
    layout: FeedLayout,
    sort: BookmarkSort,
) {
    val data by component.data.collectAsState()
    val items = remember(folder.id, data, sort) {
        val raw = component.store.illustsInFolder(folder.id)
        when (sort) {
            // illustsInFolder preserves underlying map insertion order — newest is last,
            // oldest is first. Reverse for "newest first".
            BookmarkSort.Newest -> raw.asReversed()
            BookmarkSort.Oldest -> raw
            BookmarkSort.Name -> raw.sortedBy { it.title.lowercase() }
        }
    }
    val hydration by component.hydration.collectAsState()
    val hasMissing = remember(data, folder.id) {
        data.items.any { (id, folders) -> folder.id in folders && id !in data.saved }
    }
    FeedActionsHost(controller = component.actions) { actions ->
        key(folder.id) {
            IllustCollection(
                items = items,
                layout = layout,
                onClick = component::openIllust,
                actions = actions,
                loading = hasMissing && hydration.loading,
                error = hydration.error.takeIf { hasMissing },
                emptyMessage = "В этой папке пока пусто. Добавьте иллюстрацию кнопкой закладки в ленте.",
                onRetry = component::hydrateMissing,
            )
        }
    }
}

@Composable
private fun SortMenu(current: BookmarkSort, onSelect: (BookmarkSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Сортировка")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BookmarkSort.entries.forEach { opt ->
                DropdownMenuItem(
                    text = {
                        Text(when (opt) {
                            BookmarkSort.Newest -> "Сначала новые"
                            BookmarkSort.Oldest -> "Сначала старые"
                            BookmarkSort.Name -> "По названию"
                        })
                    },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    },
                    trailingIcon = if (opt == current) {
                        { Text("●", color = MaterialTheme.colorScheme.primary) }
                    } else null,
                )
            }
        }
    }
}

private fun LocalBookmarksData.itemsInFolder(folderId: String): Int =
    items.values.count { folderId in it }

private fun LocalBookmarksData.firstCoverUrl(folderId: String): String? {
    val firstId = items.entries.firstOrNull { folderId in it.value }?.key ?: return null
    val saved = saved[firstId] ?: return null
    return saved.thumbnailUrl.toMasterPreviewUrl()
}

private fun artworkCount(count: Int): String {
    val word = when {
        count % 100 in 11..14 -> "работ"
        count % 10 == 1 -> "работа"
        count % 10 in 2..4 -> "работы"
        else -> "работ"
    }
    return "$count $word"
}
