package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Give mouse and keyboard users the same page controls as a swipe. */
@Composable
internal fun ImagePagerControls(state: PagerState, modifier: Modifier = Modifier, compact: Boolean = false) {
    val scope = rememberCoroutineScope()
    Box(modifier = modifier.fillMaxSize()) {
        if (state.currentPage > 0) {
            Surface(color = Color.Black.copy(alpha = 0.45f), shape = CircleShape,
                modifier = Modifier.align(Alignment.CenterStart).padding(8.dp)) {
                IconButton(modifier = if (compact) Modifier.size(36.dp) else Modifier, onClick = { scope.launch { state.animateScrollToPage(state.currentPage - 1) } }, enabled = !state.isScrollInProgress) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Предыдущая страница", tint = Color.White)
                }
            }
        }
        if (state.currentPage < state.pageCount - 1) {
            Surface(color = Color.Black.copy(alpha = 0.45f), shape = CircleShape,
                modifier = Modifier.align(Alignment.CenterEnd).padding(8.dp)) {
                IconButton(modifier = if (compact) Modifier.size(36.dp) else Modifier, onClick = { scope.launch { state.animateScrollToPage(state.currentPage + 1) } }, enabled = !state.isScrollInProgress) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Следующая страница", tint = Color.White)
                }
            }
        }
    }
}
