package wtf.mxl.pixmix.shared.feature.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.feature.bookmarks.BookmarksScreen
import wtf.mxl.pixmix.shared.feature.home.HomeScreen
import wtf.mxl.pixmix.shared.feature.ranking.RankingScreen
import wtf.mxl.pixmix.shared.feature.search.SearchScreen
import wtf.mxl.pixmix.shared.feature.settings.SettingsScreen
import wtf.mxl.pixmix.shared.ui.PixMixMark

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
            NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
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
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
            header = { PixMixMark(Modifier.padding(top = 12.dp)) },
        ) {
            Spacer(Modifier.height(16.dp))
            Tab.entries.forEach { tab ->
                NavigationRailItem(
                    selected = selected == tab,
                    onClick = { component.select(tab) },
                    icon = { Icon(tab.icon(), contentDescription = null) },
                    label = { Text(tab.label(), style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            TabContent(component, selected, stateHolder)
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
            Tab.Settings -> {
                val session by component.home.session.collectAsState()
                SettingsScreen(
                    component.settings,
                    signedIn = session != null,
                    onSignIn = component.home::signIn,
                    onLogout = component.home::logout,
                )
            }
        }
    }
}

private fun Tab.label(): String = when (this) {
    Tab.Home -> "Лента"
    Tab.Search -> "Поиск"
    Tab.Bookmarks -> "Закладки"
    Tab.Ranking -> "Рейтинг"
    Tab.Settings -> "Настройки"
}

private fun Tab.compactLabel(): String = when (this) {
    Tab.Settings -> "Опции"
    else -> label()
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.Home -> Icons.Outlined.Explore
    Tab.Search -> Icons.Filled.Search
    Tab.Bookmarks -> Icons.Outlined.BookmarkBorder
    Tab.Ranking -> Icons.Outlined.EmojiEvents
    Tab.Settings -> Icons.Outlined.Settings
}

private fun Tab.shortLabel(): String = when (this) {
    Tab.Home -> "Лента"
    Tab.Bookmarks -> "Папки"
    Tab.Ranking -> "Топ"
    else -> compactLabel()
}
