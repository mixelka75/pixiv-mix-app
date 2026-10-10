package wtf.mxl.pixmix.shared.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import wtf.mxl.pixmix.shared.platform.SecureStorage

private const val KEY_PHPSESSID = "phpsessid"
private const val KEY_USER_ID = "user_id"

data class Session(val phpSessId: String, val userId: String?)

class SessionStore(private val storage: SecureStorage) {

    private val _session = MutableStateFlow(load())
    val session: StateFlow<Session?> = _session.asStateFlow()

    fun isLoggedIn(): Boolean = _session.value != null

    fun save(phpSessId: String, userId: String?) {
        require(parseSession(phpSessId) != null) { "Invalid PHPSESSID format" }
        storage.putString(KEY_PHPSESSID, phpSessId)
        if (userId != null) storage.putString(KEY_USER_ID, userId) else storage.remove(KEY_USER_ID)
        _session.value = Session(phpSessId, userId)
    }

    fun clear() {
        storage.remove(KEY_PHPSESSID)
        storage.remove(KEY_USER_ID)
        _session.value = null
    }

    private fun load(): Session? {
        val phpSessId = runCatching { storage.getString(KEY_PHPSESSID) }.getOrNull() ?: return null
        if (parseSession(phpSessId) == null) return null
        return Session(phpSessId, runCatching { storage.getString(KEY_USER_ID) }.getOrNull())
    }
}

/** Reject empty IDs/suffixes and delimiters that could turn into extra Cookie headers. */
internal fun parseSession(value: String): Session? {
    if (value.length > 4096 || value.any { it <= ' ' || it >= '\u007f' || it in ",;\\\"" }) return null
    if ('_' !in value || value.substringAfter('_').isEmpty()) return null
    val userId = value.substringBefore('_')
    if (!userId.all { it in '0'..'9' } || (userId.toLongOrNull() ?: 0L) <= 0L) return null
    return Session(value, userId)
}
