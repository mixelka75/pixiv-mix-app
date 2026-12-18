package wtf.mxl.pixmix.shared.feature.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import wtf.mxl.pixmix.shared.ui.PixMixMark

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
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 456.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixMixMark()
                Text("PixMix", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            }
            SignInCard(component, state)
            OutlinedButton(
                onClick = component::continueWithoutLogin,
                enabled = !state.submitting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(15.dp),
            ) {
                Text("Смотреть без аккаунта")
                Spacer(Modifier.size(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SignInCard(component: LoginComponent, state: LoginComponent.State) {
    val clipboard = LocalClipboardManager.current
    var sessionVisible by remember { mutableStateOf(false) }
    var showInstructions by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Text("Войдите, чтобы видеть рекомендации Discovery, оценивать работы и сохранять закладки.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(onClick = component::openBrowser, shape = RoundedCornerShape(15.dp), enabled = !state.submitting, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Открыть pixiv")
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
            Text(if (showInstructions) "Скрыть инструкцию" else "Где найти PHPSESSID?")
        }
        if (showInstructions) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. Войдите на pixiv.net в браузере.\n2. В инструментах разработчика откройте Application → Cookies → pixiv.net.\n3. Скопируйте PHPSESSID и вставьте выше.",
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
            Text(if (state.submitting) "Подключаем…" else "Войти с сессией")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text("Сессия хранится на этом устройстве и отправляется только pixiv или вашему прокси.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
