package wtf.mxl.pixmix.shared.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.parseServerSetCookieHeader
import io.ktor.http.setCookie
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.AttributeKey
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import wtf.mxl.pixmix.shared.network.cookies.PersistentCookiesStorage
import wtf.mxl.pixmix.shared.prefs.ProxyConfig

object PixivHosts {
    const val WEB = "www.pixiv.net"
    const val IMAGE = "i.pximg.net"
    val PIXIV_REFERENCE_URL = Url("https://$WEB/")
}

const val PIXIV_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

val pixivJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
    explicitNulls = false
}

private val canonicalUrlKey = AttributeKey<Url>("PixmixCanonicalRequestUrl")

fun buildPixivHttpClient(
    cookies: PersistentCookiesStorage,
    proxyConfig: () -> ProxyConfig,
    enableLogging: Boolean = false,
    clientFactory: (HttpClientConfig<*>.() -> Unit) -> HttpClient = ::platformHttpClient,
): HttpClient {
    val client = clientFactory {
        expectSuccess = true
        // Redirects can lead to a login page or another origin; never forward
        // session/custom proxy headers to a redirect destination automatically.
        followRedirects = false
        install(ContentNegotiation) { json(pixivJson) }
        install(HttpRequestRetry) {
            maxRetries = 2
            retryIf { request, response -> request.method.isReadOnly() && response.status.value in 500..599 }
            retryOnExceptionIf { request, cause ->
                request.method.isReadOnly() && cause !is CancellationException &&
                    cause !is ResponseException && cause !is IllegalArgumentException
            }
            exponentialDelay()
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }
        if (enableLogging) {
            install(Logging) {
                level = LogLevel.INFO
                sanitizeHeader { name -> name.equals(HttpHeaders.Cookie, true) || name.equals(HttpHeaders.SetCookie, true) || name.startsWith("X-Pixmix-", true) || name.equals("X-CSRF-Token", true) }
            }
        }
        defaultRequest {
            url {
                protocol = URLProtocol.HTTPS
                if (host.isEmpty()) host = PixivHosts.WEB
            }
            header(HttpHeaders.UserAgent, PIXIV_USER_AGENT)
            header(HttpHeaders.AcceptLanguage, "en-US,en;q=0.9,ja;q=0.8")
            header(HttpHeaders.Referrer, "https://${PixivHosts.WEB}/")
        }
    }

    client.plugin(HttpSend).intercept { request ->
        val canonicalUrl = request.attributes.getOrNull(canonicalUrlKey)
            ?: request.url.build().also { request.attributes.put(canonicalUrlKey, it) }
        // HttpSend may be entered again by retry plugins. Always rewrite from the
        // canonical URL, so credentials and /pixiv prefixes cannot accumulate.
        request.url.takeFrom(canonicalUrl)
        request.headers.remove(HttpHeaders.Cookie)
        request.headers.remove("X-Pixmix-Cookie")
        request.headers.remove("X-Pixmix-Token")
        val isPixiv = canonicalUrl.host.equals(PixivHosts.WEB, ignoreCase = true)
        val isImage = canonicalUrl.host.equals(PixivHosts.IMAGE, ignoreCase = true)
        if (!isPixiv) request.headers.remove("X-CSRF-Token")
        val sessionGeneration = cookies.sessionGeneration
        val cookieHeader = if (isPixiv) cookies.cookieHeader(canonicalUrl) else ""
        if (cookieHeader.isNotEmpty()) request.header(HttpHeaders.Cookie, cookieHeader)

        val cfg = proxyConfig()
        val proxyApplied = if (cfg.enabled && (isPixiv || isImage)) {
            requireNotNull(parseProxyBaseUrl(cfg.baseUrl)) { "Proxy URL must be a valid HTTPS URL without credentials, query, or fragment" }
            applyProxyRewrite(request, cfg)
        } else false
        if (proxyApplied && cookieHeader.isNotEmpty()) request.header("X-Pixmix-Cookie", cookieHeader)

        val call = execute(request)
        if (isPixiv) {
            // Preserve each cookie's original Domain/Path instead of upgrading it
            // to a domain-wide cookie. External/image responses cannot seed auth.
            call.response.setCookie().forEach { cookies.addCookieForSession(canonicalUrl, it, sessionGeneration) }
            if (proxyApplied) {
                call.response.headers.getAll("X-Pixmix-Set-Cookie")?.forEach { raw ->
                    proxySetCookieHeaders(raw).forEach { line ->
                        runCatching { parseServerSetCookieHeader(line) }.getOrNull()?.let {
                            cookies.addCookieForSession(canonicalUrl, it, sessionGeneration)
                        }
                    }
                }
            }
        }
        call
    }
    return client
}

private fun HttpMethod.isReadOnly(): Boolean = this == HttpMethod.Get || this == HttpMethod.Head

/** Shared by settings validation and the transport: credentials only travel over HTTPS. */
fun parseProxyBaseUrl(value: String): Url? {
    val raw = value.trim()
    if (!raw.startsWith("https://", ignoreCase = true) || raw.any { it.isWhitespace() || it < ' ' } || '\\' in raw) return null
    val url = runCatching { Url(raw) }.getOrNull() ?: return null
    if (url.protocol != URLProtocol.HTTPS || url.host.isBlank() || url.port !in 1..65535 ||
        url.user != null || url.password != null || url.parameters.names().isNotEmpty() || url.trailingQuery || url.fragment.isNotEmpty() || '#' in raw) return null
    if (url.host.equals(PixivHosts.WEB, true) || url.host.equals(PixivHosts.IMAGE, true)) return null
    return url
}

internal fun applyProxyRewrite(request: HttpRequestBuilder, cfg: ProxyConfig): Boolean {
    val pathPrefix = when (request.url.host.lowercase()) {
        PixivHosts.WEB -> "pixiv"
        PixivHosts.IMAGE -> "img"
        else -> return false
    }
    val proxy = parseProxyBaseUrl(cfg.baseUrl) ?: return false
    request.url.protocol = proxy.protocol
    request.url.host = proxy.host
    request.url.port = proxy.port
    // Keep encoded segments so slashes inside a search keyword stay one segment.
    val base = proxy.encodedPath.trim('/').split('/').filter { it.isNotEmpty() }
    val existing = request.url.encodedPathSegments.dropWhile { it.isEmpty() }
    request.url.encodedPathSegments = listOf("") + base + pathPrefix + existing.ifEmpty { listOf("") }
    if (cfg.token.isNotBlank()) request.header("X-Pixmix-Token", cfg.token)
    return true
}

/** New workers emit a JSON array; accept legacy newline/comma joined Set-Cookie too. */
internal fun proxySetCookieHeaders(raw: String): List<String> {
    if (raw.trimStart().startsWith('[')) {
        return runCatching { pixivJson.decodeFromString(ListSerializer(String.serializer()), raw) }.getOrDefault(emptyList())
    }
    return raw.split(Regex("\\r?\\n|,(?=\\s*[^\\s;,=]+\\s*=)"))
        .map { it.trim() }.filter { it.isNotEmpty() }
}
