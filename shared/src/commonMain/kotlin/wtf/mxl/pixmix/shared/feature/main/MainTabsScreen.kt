package wtf.mxl.pixmix.shared.feature.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.feature.bookmarks.BookmarksScreen
import wtf.mxl.pixmix.shared.feature.home.HomeScreen
import wtf.mxl.pixmix.shared.feature.ranking.RankingScreen
import wtf.mxl.pixmix.shared.feature.search.SearchScreen
import wtf.mxl.pixmix.shared.feature.settings.SettingsScreen

private val WIDE_BREAKPOINT = 720.dp

@Composable
fun MainTabsScreen(component: MainTabsComponent, modifier: Modifier = Modifier) {
    val selected by component.selected.collectAsState()
    val stateHolder = rememberSaveableStateHolder()
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth >= WIDE_BREAKPOINT) {
            WideLayout(component = component, selected = selected, stateHolder = stateHolder)
        } else {
            CompactLayout(component = component, selected = selected, stateHolder = stateHolder,
                shortLabels = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.1f)
        }
    }
}

@Composable
private fun CompactLayout(component: MainTabsComponent, selected: Tab, stateHolder: SaveableStateHolder, shortLabels: Boolean) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selected == tab,
                        onClick = { component.select(tab) },
                        icon = { Icon(tab.icon(), contentDescription = null) },
                        label = {
                            Text(
                                if (shortLabels) tab.shortLabel() else tab.compactLabel(),
                                style = if (shortLabels) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabContent(component, selected, stateHolder)
        }
    }
}

@Composable
private fun WideLayout(component: MainTabsComponent, selected: Tab, stateHolder: SaveableStateHolder) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val expanded = maxWidth >= 1040.dp
        Row(modifier = Modifier.fillMaxSize()) {
            if (expanded) {
                Sidebar(component, selected)
            } else {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    header = { BrandMark() },
                ) {
                    Spacer(Modifier.height(16.dp))
                    Tab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = selected == tab,
                            onClick = { component.select(tab) },
                            icon = { Icon(tab.icon(), contentDescription = null) },
                            label = { Text(tab.label()) },
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                TabContent(component, selected, stateHolder)
            }
        }
    }
}

@Composable
private fun Sidebar(component: MainTabsComponent, selected: Tab) {
    Surface(modifier = Modifier.width(224.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BrandMark()
                Column {
                    Text("PixMix", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("ИСКУССТВО РЯДОМ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("ОБЗОР", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
            Tab.entries.forEach { tab ->
                val active = selected == tab
                Surface(
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().semantics { this.selected = active }
                        .clickable(role = Role.Tab, onClick = { component.select(tab) }),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(tab.icon(), contentDescription = null, modifier = Modifier.size(22.dp))
                        Text(tab.label(), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text("Ваша коллекция", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text("Сохраняйте любимое и собирайте работы в папки.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
    }
}

@Composable
private fun BrandMark() {
    Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(13.dp), modifier = Modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text("P", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun TabContent(component: MainTabsComponent, selected: Tab, stateHolder: SaveableStateHolder) {
    // SaveableStateProvider scopes `rememberSaveable` (and therefore the LazyListState
    // / LazyGridState that the feeds use under the hood) per-tab, so scroll position
    // is preserved across tab switches. Without this, the only-currently-selected
    // child enters/leaves composition and `rememberLazyListState()` resets to 0.
    stateHolder.SaveableStateProvider(selected.name) {
        when (selected) {
            Tab.Home -> HomeScreen(component.home)
            Tab.Search -> SearchScreen(component.search)
            Tab.Bookmarks -> BookmarksScreen(component.bookmarks)
            Tab.Ranking -> RankingScreen(component.ranking)
            Tab.Settings -> SettingsScreen(component.settings)
        }
    }
}

private fun Tab.label(): String = when (this) {
    Tab.Home -> "Главная"
    Tab.Search -> "Поиск"
    Tab.Bookmarks -> "Коллекция"
    Tab.Ranking -> "Лучшее"
    Tab.Settings -> "Настройки"
}

private fun Tab.compactLabel(): String = when (this) {
    Tab.Bookmarks -> "Папки"
    Tab.Settings -> "Опции"
    else -> label()
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.Home -> Icons.Filled.Home
    Tab.Search -> Icons.Filled.Search
    Tab.Bookmarks -> Icons.Filled.Bookmark
    Tab.Ranking -> Icons.Filled.Leaderboard
    Tab.Settings -> Icons.Filled.Settings
}

private fun Tab.shortLabel(): String = when (this) {
    Tab.Home -> "Лента"
    Tab.Ranking -> "Топ"
    else -> compactLabel()
}
