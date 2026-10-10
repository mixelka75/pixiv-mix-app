package wtf.mxl.pixmix.shared.feature.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import wtf.mxl.pixmix.shared.platform.WebViewHost

@Composable
fun LoginScreen(component: LoginComponent, modifier: Modifier = Modifier) {
    val state by component.state.collectAsState()
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (state.mode) {
            LoginComponent.Mode.Form -> FormMode(component, state)
            LoginComponent.Mode.Browser -> BrowserMode(component)
        }
    }
}

@Composable
private fun FormMode(component: LoginComponent, state: LoginComponent.State) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.background, colors.primaryContainer.copy(alpha = 0.22f)))),
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth >= 900.dp
        Row(
            Modifier.widthIn(max = 1120.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) 40.dp else 20.dp, vertical = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (wide) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    BrandMark()
                    Text("Искусство, к которому\nхочется возвращаться.", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    Text("Ваш тихий уголок искусства. Открывайте новое на pixiv и собирайте любимые работы.",
                        style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                    WelcomeFeature(Icons.Filled.Explore, "Следуйте любопытству", "Новые работы, поиск и лучшее за день.")
                    WelcomeFeature(Icons.Filled.BookmarkBorder, "Собирайте своё", "Любимые работы в ваших коллекциях.")
                    WelcomeFeature(Icons.Filled.Devices, "Удобно на любом экране", "На телефоне и компьютере — в вашем ритме.")
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                if (!wide) {
                    BrandMark()
                    Text("Вдохновение — каждый день.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                }
                if (!wide) GuestButton(component, state)
                SignInCard(component, state)
                if (wide) GuestButton(component, state)
                Text("Смотреть можно без входа. Аккаунт понадобится для лайков и закладок на pixiv.",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun GuestButton(component: LoginComponent, state: LoginComponent.State) {
    TextButton(onClick = component::continueWithoutLogin, enabled = !state.submitting,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text("Смотреть без аккаунта")
        Spacer(Modifier.size(8.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(52.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text("P", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
        Column {
            Text("PixMix", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("ИСКУССТВО В ВАШЕМ РИТМЕ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WelcomeFeature(icon: ImageVector, title: String, description: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.size(46.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SignInCard(component: LoginComponent, state: LoginComponent.State) {
    val clipboard = LocalClipboardManager.current
    var sessionVisible by remember { mutableStateOf(false) }
    var showInstructions by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Подключите аккаунт pixiv", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text("Ставьте лайки и синхронизируйте закладки. Локальные коллекции доступны и без входа.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = component::openBrowser, enabled = !state.submitting, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Открыть вход на pixiv")
            }
            OutlinedTextField(
                value = state.sessionInput,
                onValueChange = component::setSessionInput,
                label = { Text("PHPSESSID") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                isError = state.error != null,
                enabled = !state.submitting,
                visualTransformation = if (sessionVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!state.submitting) component.submitSession() }),
                supportingText = state.error?.let { msg -> { Text(msg, color = MaterialTheme.colorScheme.error) } },
                trailingIcon = {
                    Row {
                        IconButton(onClick = { sessionVisible = !sessionVisible }, enabled = !state.submitting) {
                            Icon(if (sessionVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (sessionVisible) "Скрыть сессию" else "Показать сессию")
                        }
                        IconButton(enabled = !state.submitting, onClick = {
                            clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let { component.setSessionInput(it.trim()) }
                        }) { Icon(Icons.Filled.ContentPaste, contentDescription = "Вставить cookie сессии") }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = { showInstructions = !showInstructions }) {
                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (showInstructions) "Скрыть инструкцию" else "Где найти cookie сессии?")
            }
            if (showInstructions) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("1. Войдите на pixiv.net в браузере.\n2. Откройте инструменты разработчика: Application → Cookies → pixiv.net.\n3. Скопируйте PHPSESSID и вставьте выше.",
                            style = MaterialTheme.typography.bodyMedium)
                        Text("На Android можно войти прямо во встроенном браузере через почту и пароль pixiv.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Button(onClick = component::submitSession, enabled = state.sessionInput.isNotBlank() && !state.submitting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp)) {
                if (state.submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.size(8.dp))
                }
                Text(if (state.submitting) "Подключаем…" else "Войти")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text("Сессия хранится на этом устройстве и отправляется только pixiv или вашему прокси.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BrowserMode(component: LoginComponent) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = component::openForm) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                }
                Text("Вход", style = MaterialTheme.typography.titleMedium)
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            WebViewHost(
                url = component.browserUrl,
                modifier = Modifier.fillMaxSize(),
                onCookies = component::onBrowserCookies,
            )
        }
    }
}
