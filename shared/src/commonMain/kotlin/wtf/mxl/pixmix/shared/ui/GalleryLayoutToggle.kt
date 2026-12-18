package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import wtf.mxl.pixmix.shared.prefs.FeedLayout

val FeedLayout.title get() = when (this) {
    FeedLayout.Masonry -> "Мозаика"
    FeedLayout.Grid -> "Сетка"
    FeedLayout.Feed -> "По одной"
}

val FeedLayout.icon get() = when (this) {
    FeedLayout.Masonry -> Icons.Filled.Dashboard
    FeedLayout.Grid -> Icons.Filled.GridView
    FeedLayout.Feed -> Icons.Filled.ViewAgenda
}

@Composable
fun GalleryLayoutToggle(layout: FeedLayout, onChange: (FeedLayout) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.Tune, contentDescription = "Вид ленты, сейчас ${layout.title}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            FeedLayout.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.title) },
                    leadingIcon = { Icon(option.icon, null) },
                    trailingIcon = { if (option == layout) Icon(Icons.Filled.Check, "Выбрано") },
                    onClick = { expanded = false; onChange(option) },
                )
            }
        }
    }
}
