package wtf.mxl.pixmix.shared.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.ThemeMode
import wtf.mxl.pixmix.shared.ui.icon
import wtf.mxl.pixmix.shared.ui.title

@Composable
fun SettingsScreen(
    component: SettingsComponent,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout by component.layout.collectAsState()
    val proxy by component.proxy.collectAsState()
    val themeMode by component.themeMode.collectAsState()
    var draftProxy by remember(proxy) { mutableStateOf(proxy) }
    var tokenVisible by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val validation = proxyError(draftProxy)
    var confirmLogout by remember { mutableStateOf(false) }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Выйти из pixiv?") },
            text = { Text("Локальные коллекции останутся на этом устройстве.") },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Отмена") } },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Выйти") } },
        )
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 820.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text("Настройки", style = MaterialTheme.typography.headlineMedium)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                wtf.mxl.pixmix.shared.ui.PixMixMark()
                Column(Modifier.weight(1f)) {
                    Text("Аккаунт pixiv", style = MaterialTheme.typography.titleMedium)
                    Text(if (signedIn) "Подключён" else "Гостевой режим", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (signedIn) {
                    TextButton(onClick = { confirmLogout = true }) { Text("Выйти") }
                } else {
                    FilledTonalButton(onClick = onSignIn) { Text("Войти") }
                }
            }
            SettingsSection(Icons.Filled.GridView, "Вид ленты", "Формат работ в ленте, поиске и закладках.") {
                FeedLayout.entries.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = option == layout, role = Role.RadioButton, onClick = { component.setLayout(option) }).heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(option.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(option.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        RadioButton(selected = option == layout, onClick = null)
                    }
                }
            }
            SettingsSection(Icons.Filled.Palette, "Тема", "Авто повторяет оформление устройства.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { option ->
                        ChoiceCard(selected = option == themeMode, onClick = { component.setThemeMode(option) }, modifier = Modifier.weight(1f)) {
                            Icon(when (option) { ThemeMode.System -> Icons.Filled.Contrast; ThemeMode.Light -> Icons.Filled.LightMode; ThemeMode.Dark -> Icons.Filled.DarkMode },
                                contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(when (option) { ThemeMode.System -> "Авто"; ThemeMode.Light -> "Светлая"; ThemeMode.Dark -> "Тёмная" },
                                style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            SettingsSection(Icons.Filled.Wifi, "Подключение", "Свой прокси поможет, если pixiv недоступен.") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Использовать прокси", style = MaterialTheme.typography.titleSmall)
                        Text(if (proxy.enabled) "Сейчас включён" else "Прямое подключение к pixiv", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = draftProxy.enabled, onCheckedChange = { draftProxy = draftProxy.copy(enabled = it); saved = false },
                        modifier = Modifier.semantics { contentDescription = "Использовать прокси" })
                }
                OutlinedTextField(value = draftProxy.baseUrl, onValueChange = { draftProxy = draftProxy.copy(baseUrl = it); saved = false },
                    label = { Text("Адрес прокси") }, placeholder = { Text("https://your-proxy.example") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = draftProxy.enabled && validation != null, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = draftProxy.token, onValueChange = { draftProxy = draftProxy.copy(token = it); saved = false },
                    label = { Text("Токен доступа") }, placeholder = { Text("Выдаётся вашим прокси") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { tokenVisible = !tokenVisible }) {
                        Icon(if (tokenVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (tokenVisible) "Скрыть токен" else "Показать токен")
                    } }, modifier = Modifier.fillMaxWidth())
                if (validation != null) Text(validation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { saved = component.applyProxy(draftProxy) }, enabled = draftProxy != proxy && validation == null,
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.heightIn(min = 48.dp)) { Text("Применить") }
                    if (draftProxy != proxy) TextButton(onClick = { draftProxy = proxy; saved = false }) { Text("Сбросить") }
                    if (saved) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text("Сохранено", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Прокси получает вашу сессию pixiv — выбирайте тот, которому доверяете. Изменения применятся к новым запросам после сохранения.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(icon: ImageVector, title: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(42.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

@Composable
private fun ChoiceCard(selected: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.semantics { this.selected = selected }) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
