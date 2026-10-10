package wtf.mxl.pixmix.shared.ui.download

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.domain.model.IllustSummary

enum class DownloadQuality(val label: String) {
    Original("Оригинал"), Regular("Оптимальное"), Square("Миниатюра"),
}
enum class DownloadScope { WholePost, OnlyCurrentPage }
data class DownloadSheetResult(val quality: DownloadQuality, val scope: DownloadScope)

@Composable
fun DownloadSheet(illust: IllustSummary, currentPageIndex: Int?, onDismiss: () -> Unit, onDownload: (DownloadSheetResult) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var quality by remember(illust.id) { mutableStateOf(DownloadQuality.Original) }
    val multipage = illust.pageCount > 1
    var scope by remember(illust.id, currentPageIndex) {
        mutableStateOf(if (multipage && currentPageIndex != null) DownloadScope.OnlyCurrentPage else DownloadScope.WholePost)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                    Text("Сохранить себе", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(illust.title.ifBlank { "Без названия" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Качество изображения", style = MaterialTheme.typography.titleSmall)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadQuality.entries.forEach { option ->
                    DownloadOption(option.label, when (option) {
                        DownloadQuality.Original -> "Полное разрешение — каждая деталь"
                        DownloadQuality.Regular -> "Около 1200 px — меньше файл, полное изображение"
                        DownloadQuality.Square -> "Небольшое квадратное превью"
                    }, quality == option, onClick = { quality = option })
                }
            }
            if (multipage) {
                Text("Какие страницы", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DownloadOption("Все страницы (${illust.pageCount})", "Работа целиком", scope == DownloadScope.WholePost,
                        onClick = { scope = DownloadScope.WholePost })
                    if (currentPageIndex != null) DownloadOption("Только страница ${currentPageIndex + 1}", "Страница, которую вы смотрите", scope == DownloadScope.OnlyCurrentPage,
                        onClick = { scope = DownloadScope.OnlyCurrentPage })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Отмена") }
                Button(onClick = { onDownload(DownloadSheetResult(quality, scope)) }, modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (scope == DownloadScope.WholePost && multipage) "Скачать ${illust.pageCount} изображений" else "Скачать изображение")
                }
            }
        }
    }
}

@Composable
private fun DownloadOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
