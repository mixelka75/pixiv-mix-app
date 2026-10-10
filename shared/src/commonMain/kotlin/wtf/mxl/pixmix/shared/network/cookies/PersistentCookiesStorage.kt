package wtf.mxl.pixmix.shared.network.cookies

import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.renderCookieHeader
import io.ktor.util.date.GMTDate
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import wtf.mxl.pixmix.shared.platform.SecureStorage

private const val KEY_COOKIES = "ktor_cookies_v1"
private const val DOMAIN = "pixiv.net"

/** Persistent Pixiv cookies, matched against the canonical request before proxy rewriting. */
class PersistentCookiesStorage(
    private val storage: SecureStorage,
    private val now: () -> Long = ::getTimeMillis,
) : CookiesStorage {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    // Immutable snapshots let parallel image/API requests read without waiting for
    // persistence. Expiry is still checked on every read, including idle sessions.
    @kotlin.concurrent.Volatile
    private var cookies: List<StoredCookie> = load()

    @kotlin.concurrent.Volatile
    internal var sessionGeneration: Long = 0
        private set

    override suspend fun get(requestUrl: Url): List<Cookie> = matchingCookies(requestUrl).map { it.toKtor() }

    fun cookieHeader(requestUrl: Url): String =
        matchingCookies(requestUrl).joinToString("; ") { renderCookieHeader(it.toKtor()) }

    fun pixivCookieHeader(): String = cookieHeader(Url("https://www.$DOMAIN/"))

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) = storeCookie(requestUrl, cookie, null)

    internal suspend fun addCookieForSession(requestUrl: Url, cookie: Cookie, generation: Long) =
        storeCookie(requestUrl, cookie, generation)

    private suspend fun storeCookie(requestUrl: Url, cookie: Cookie, generation: Long?) {
        if (!isPixivHost(requestUrl.host) || !validCookie(cookie)) return
        val host = requestUrl.host.lowercase()
        val domain = cookie.domain?.removePrefix(".")?.lowercase() ?: host
        if (!isPixivHost(domain) || !domainMatches(host, domain)) return
        val path = cookie.path?.takeIf { it.startsWith('/') } ?: defaultPath(requestUrl.encodedPath)
        val currentTime = now()
        val expires = cookie.maxAge?.let { currentTime + it.toLong() * 1_000L }
            ?: cookie.expires?.timestamp
        mutex.withLock {
            if (generation != null && generation != sessionGeneration) return@withLock
            val remaining = cookies.filterNot {
                it.isExpired(currentTime) || (it.name == cookie.name && it.domain == domain && it.path == path)
            }
            cookies = if (expires != null && expires <= currentTime) remaining else remaining + StoredCookie(
                name = cookie.name,
                value = cookie.value,
                domain = domain,
                path = path,
                expiresEpochMs = expires,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.domain == null,
                encoding = cookie.encoding,
            )
            persist()
        }
    }

    override fun close() = Unit

    suspend fun seed(name: String, value: String) {
        addCookie(
            Url("https://www.$DOMAIN/"),
            Cookie(name = name, value = value, encoding = CookieEncoding.RAW, domain = ".$DOMAIN", path = "/", secure = true),
        )
    }

    suspend fun clear() = mutex.withLock {
        sessionGeneration++
        cookies = emptyList()
        persist()
    }

    private fun matchingCookies(url: Url): List<StoredCookie> {
        if (!isPixivHost(url.host)) return emptyList()
        val currentTime = now()
        return cookies.filter { it.matches(url, currentTime) }.sortedByDescending { it.path.length }
    }

    private fun persist() {
        // A full/disabled browser storage must not turn a successful API response
        // into a crash. Keep the in-memory session without deleting other keys.
        runCatching {
            storage.putString(KEY_COOKIES, json.encodeToString(ListSerializer(StoredCookie.serializer()), cookies))
        }
    }

    private fun load(): List<StoredCookie> = runCatching {
        val raw = storage.getString(KEY_COOKIES) ?: return@runCatching emptyList()
        json.decodeFromString(ListSerializer(StoredCookie.serializer()), raw)
            .filter { isPixivHost(it.domain) && !it.isExpired(now()) && validCookie(it.toKtor()) }
    }.getOrDefault(emptyList())

    @Serializable
    private data class StoredCookie(
        val name: String,
        val value: String,
        val domain: String,
        val path: String,
        val expiresEpochMs: Long?,
        val secure: Boolean,
        val httpOnly: Boolean,
        // Existing persisted cookies were domain cookies; retain that migration.
        val hostOnly: Boolean = false,
        val encoding: CookieEncoding = CookieEncoding.RAW,
    ) {
        fun isExpired(now: Long): Boolean = expiresEpochMs?.let { it <= now } == true

        fun matches(url: Url, now: Long): Boolean {
            val host = url.host.lowercase()
            if (isExpired(now) || (secure && url.protocol != URLProtocol.HTTPS)) return false
            if (hostOnly && host != domain) return false
            if (!domainMatches(host, domain)) return false
            val requestPath = url.encodedPath.ifEmpty { "/" }
            return requestPath == path ||
                (requestPath.startsWith(path) && (path.endsWith('/') || requestPath.getOrNull(path.length) == '/'))
        }

        fun toKtor(): Cookie = Cookie(
            name = name,
            value = value,
            encoding = encoding,
            domain = if (hostOnly) null else ".$domain",
            path = path,
            expires = expiresEpochMs?.let { GMTDate(it) },
            secure = secure,
            httpOnly = httpOnly,
        )
    }
}

private fun isPixivHost(host: String): Boolean = domainMatches(host.lowercase(), DOMAIN)

private fun domainMatches(host: String, domain: String): Boolean = host == domain || host.endsWith(".$domain")

private fun defaultPath(path: String): String =
    if (!path.startsWith('/') || path.count { it == '/' } <= 1) "/" else path.substringBeforeLast('/').ifEmpty { "/" }

private fun validCookie(cookie: Cookie): Boolean {
    if (cookie.name.isEmpty() || cookie.name.any { it <= ' ' || it >= '\u007f' || it in "()<>@,;:\\\"/[]?={}" }) return false
    if (cookie.value.any { it < ' ' || it == '\u007f' }) return false
    if (cookie.encoding == CookieEncoding.RAW && cookie.value.any { it <= ' ' || it >= '\u007f' || it in ",;\\\"" }) return false
    return true
}
