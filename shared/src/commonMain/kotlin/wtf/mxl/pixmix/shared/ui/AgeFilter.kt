package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.data.api.FeedMode

@Composable
internal fun AgeFilter(current: FeedMode, onSelect: (FeedMode) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceVariant, shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Row(Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            FeedMode.entries.forEach { mode ->
                val active = mode == current
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (active) colors.surface else colors.surfaceVariant,
                    contentColor = if (active) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f).selectable(selected = active, role = Role.Tab, onClick = { onSelect(mode) }),
                ) {
                    BoxWithConstraints(Modifier.heightIn(min = 38.dp).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                        val compact = maxWidth < 70.dp * LocalDensity.current.fontScale
                        Text(when (mode) {
                            FeedMode.Safe -> "Без 18+"
                            FeedMode.All -> if (compact) "Все" else "Все вместе"
                            FeedMode.R18 -> if (compact) "18+" else "Только 18+"
                        }, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
