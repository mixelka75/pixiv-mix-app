package wtf.mxl.pixmix.shared.feature.login

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import wtf.mxl.pixmix.shared.auth.SessionStore
import wtf.mxl.pixmix.shared.auth.parseSession
import wtf.mxl.pixmix.shared.util.runCoroutineCatching
import wtf.mxl.pixmix.shared.network.cookies.PersistentCookiesStorage
import wtf.mxl.pixmix.shared.platform.WebCookie

class LoginComponent(
    componentContext: ComponentContext,
    private val sessionStore: SessionStore,
    private val cookies: PersistentCookiesStorage,
    private val onContinueWithoutLogin: () -> Unit = {},
) : ComponentContext by componentContext {

    enum class Mode { Form, Browser }

    data class State(
        val mode: Mode = Mode.Form,
        val sessionInput: String = "",
        val error: String? = null,
        val submitting: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    init {
        lifecycle.doOnDestroy { scope.cancel() }
    }

    /** Browser-mode WebView target: pixiv login page that, once authenticated, lands on www.pixiv.net. */
    val browserUrl: String =
        "https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F"

    fun setSessionInput(value: String) {
        _state.value = _state.value.copy(sessionInput = value, error = null)
    }

    fun openBrowser() {
        _state.value = _state.value.copy(mode = Mode.Browser, error = null)
    }

    fun openForm() {
        _state.value = _state.value.copy(mode = Mode.Form, error = null)
    }

    fun continueWithoutLogin() {
        if (!_state.value.submitting) onContinueWithoutLogin()
    }

    fun submitSession() {
        if (_state.value.submitting) return
        val parsed = parseSession(_state.value.sessionInput.trim())
        if (parsed == null) {
            _state.value = _state.value.copy(error = "PHPSESSID должен иметь вид: числовой ID пользователя_значение сессии")
            return
        }
        saveSession(parsed.phpSessId, parsed.userId, listOf(WebCookie("PHPSESSID", parsed.phpSessId, ".pixiv.net")))
    }

    /** Accept cookies only from the Pixiv login origin and validate the session value. */
    fun onBrowserCookies(captured: List<WebCookie>) {
        if (_state.value.submitting) return
        val trusted = captured.filter {
            val domain = it.domain?.removePrefix(".")?.lowercase()
            domain == "pixiv.net" || domain == "www.pixiv.net" || domain == "accounts.pixiv.net"
        }
        val parsed = trusted.firstOrNull { it.name == "PHPSESSID" }?.value?.let(::parseSession) ?: return
        saveSession(parsed.phpSessId, parsed.userId, trusted)
    }

    private fun saveSession(phpSessId: String, userId: String?, captured: List<WebCookie>) {
        _state.value = _state.value.copy(submitting = true, error = null)
        scope.launch {
            runCoroutineCatching {
                cookies.clear()
                captured.forEach { cookies.seed(it.name, it.value) }
                sessionStore.save(phpSessId, userId)
            }.onFailure {
                _state.value = _state.value.copy(submitting = false, error = "Не удалось сохранить сессию. Проверьте свободное место и настройки хранения, затем попробуйте снова.")
            }
        }
    }
}
