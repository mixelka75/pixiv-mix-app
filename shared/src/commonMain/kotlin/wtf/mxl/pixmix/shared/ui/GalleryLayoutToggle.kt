package wtf.mxl.pixmix.shared.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import wtf.mxl.pixmix.shared.prefs.FeedLayout

@Composable
fun GalleryLayoutToggle(layout: FeedLayout, onChange: (FeedLayout) -> Unit, modifier: Modifier = Modifier) {
    val next = if (layout == FeedLayout.Grid) FeedLayout.Feed else FeedLayout.Grid
    OutlinedIconButton(onClick = { onChange(next) }, modifier = modifier) {
        Icon(
            imageVector = if (next == FeedLayout.Grid) Icons.Filled.GridView else Icons.Filled.ViewAgenda,
            contentDescription = if (next == FeedLayout.Grid) "Показать галереей" else "Показать лентой",
        )
    }
}
