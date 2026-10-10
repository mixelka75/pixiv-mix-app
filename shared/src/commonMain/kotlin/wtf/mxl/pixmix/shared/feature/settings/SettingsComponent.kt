package wtf.mxl.pixmix.shared.feature.settings

import com.arkivanov.decompose.ComponentContext
import kotlinx.coroutines.flow.StateFlow
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.ProxyConfig
import wtf.mxl.pixmix.shared.prefs.ThemeMode
import wtf.mxl.pixmix.shared.prefs.UserPrefs
import wtf.mxl.pixmix.shared.network.parseProxyBaseUrl

class SettingsComponent(
    componentContext: ComponentContext,
    private val prefs: UserPrefs,
) : ComponentContext by componentContext {

    val layout: StateFlow<FeedLayout> = prefs.feedLayout
    val proxy: StateFlow<ProxyConfig> = prefs.proxy
    val themeMode: StateFlow<ThemeMode> = prefs.themeMode

    fun setLayout(layout: FeedLayout) = prefs.setFeedLayout(layout)
    fun setThemeMode(mode: ThemeMode) = prefs.setThemeMode(mode)
    fun setProxyEnabled(value: Boolean) = prefs.setProxyEnabled(value)
    fun setProxyBaseUrl(value: String) = prefs.setProxyBaseUrl(value)
    fun setProxyToken(value: String) = prefs.setProxyToken(value)

    fun applyProxy(config: ProxyConfig): Boolean {
        if (proxyError(config) != null) return false
        prefs.setProxyConfig(config)
        return true
    }
}

fun proxyError(config: ProxyConfig): String? = when {
    config.enabled && config.baseUrl.isBlank() -> "Укажите адрес прокси перед включением."
    config.enabled && parseProxyBaseUrl(config.baseUrl) == null ->
        "Нужен HTTPS-адрес без логина, пароля, параметров и фрагмента."
    config.token.any { it == '\r' || it == '\n' || it.isISOControl() } -> "В токене есть недопустимые символы."
    else -> null
}
