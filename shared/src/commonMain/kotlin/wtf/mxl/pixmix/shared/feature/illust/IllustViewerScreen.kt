package wtf.mxl.pixmix.shared.feature.illust

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.ui.ErrorState
import wtf.mxl.pixmix.shared.ui.ZoomableImage
import wtf.mxl.pixmix.shared.util.userMessage
import kotlinx.coroutines.launch

@Composable
fun IllustViewerScreen(component: IllustViewerComponent, modifier: Modifier = Modifier) {
    val state by component.state.collectAsState()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        when {
            state.loading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
            )
            state.error != null -> ErrorState(
                message = "Не удалось загрузить страницы:\n${userMessageOf(state.error)}",
                modifier = Modifier.align(Alignment.Center),
                onRetry = component::retry,
            )
            state.pages.isEmpty() -> ErrorState(
                message = "У этой иллюстрации нет доступных страниц",
                modifier = Modifier.align(Alignment.Center),
                onRetry = component::retry,
            )
            else -> {
                val pagerState = rememberPagerState(
                    initialPage = component.initialIndex.coerceIn(0, (state.pages.size - 1).coerceAtLeast(0)),
                    pageCount = { state.pages.size },
                )
                LaunchedEffect(pagerState) { focusRequester.requestFocus() }
                val movePage: (Int) -> Unit = { delta ->
                    val target = (pagerState.currentPage + delta).coerceIn(0, state.pages.lastIndex)
                    scope.launch { pagerState.animateScrollToPage(target) }
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize().focusRequester(focusRequester)
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                                Key.DirectionLeft -> { movePage(-1); true }
                                Key.DirectionRight -> { movePage(1); true }
                                Key.Escape -> { component.back(); true }
                                else -> false
                            }
                        }.focusable(),
                ) { i ->
                    // Pages can briefly become empty during retry — guard against ArrayIndexOOBE.
                    val page = state.pages.getOrNull(i) ?: return@HorizontalPager
                    ZoomableImage(
                        url = page.originalUrl.ifBlank { page.regularUrl },
                        contentDescription = "Иллюстрация, страница ${i + 1} из ${state.pages.size}",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (state.pages.size > 1) {
                    Surface(
                        color = Color(0x88000000),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .safeDrawingPadding()
                            .padding(16.dp),
                    ) {
                        Text(
                            "${pagerState.currentPage + 1} / ${state.pages.size}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Surface(
                        color = Color(0x88000000),
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp),
                    ) {
                        Row {
                            IconButton(
                                onClick = { movePage(-1) },
                                enabled = pagerState.currentPage > 0 && !pagerState.isScrollInProgress,
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Предыдущая страница", tint = Color.White)
                            }
                            IconButton(
                                onClick = { movePage(1) },
                                enabled = pagerState.currentPage < state.pages.lastIndex && !pagerState.isScrollInProgress,
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Следующая страница", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Big tappable circular back button — original 24dp icon was nearly impossible
        // to hit on a phone with a black photo behind it.
        Surface(
            color = Color(0x88000000),
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.TopStart)
                .safeDrawingPadding()
                .padding(12.dp)
                .size(48.dp),
        ) {
            IconButton(onClick = component::back) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
            }
        }
    }
}

private fun userMessageOf(error: String?): String {
    if (error.isNullOrBlank()) return "Неизвестная ошибка"
    return runCatching { Throwable(error).userMessage() }.getOrDefault(error)
}
