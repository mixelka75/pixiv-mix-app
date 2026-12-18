package wtf.mxl.pixmix.shared.network.csrf

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import wtf.mxl.pixmix.shared.network.PixivHosts

private const val TTL_MS = 25 * 60 * 1000L

/**
 * Pixiv requires the `x-csrf-token` header on all mutating AJAX calls.
 * Current pages embed api.token in the Next.js state. Older pages use:
 *   <meta name="global-data" content='{...,"token":"<TOKEN>",...}'>
 * or an input named tt.
 */
class CsrfTokenProvider(
    private val client: HttpClient,
    private val sessionKey: () -> String? = { null },
) {

    private val mutex = Mutex()
    private var cached: String? = null
    private var cachedAtMs: Long = 0
    private var cachedSession: String? = null

    suspend fun get(forceRefresh: Boolean = false): String? = mutex.withLock {
        val session = sessionKey()
        if (session != cachedSession) {
            cached = null
            cachedAtMs = 0
            cachedSession = session
        }
        val now = getTimeMillis()
        val current = cached
        if (!forceRefresh && current != null && now - cachedAtMs < TTL_MS) return current

        cached = null
        cachedAtMs = 0
        // Profile pages expose the same API state without the locale redirect.
        // Never follow a server-supplied redirect with the session headers.
        val user = session?.substringBefore('_')?.toLongOrNull()?.takeIf { it > 0 }
        val paths = if (user == null) listOf("/", "/en/") else listOf("/en/users/$user", "/en/", "/")
        var token: String? = null
        for (path in paths) {
            if (sessionKey() != session) return null
            try {
                token = extractToken(client.get("https://${PixivHosts.WEB}$path").bodyAsText())
            } catch (e: ResponseException) {
                val status = e.response.status.value
                if (status !in 300..399 && status != 403 && status != 404) throw e
            }
            if (token != null) break
        }
        if (sessionKey() != session) return null
        if (token != null) {
            cached = token
            cachedAtMs = now
        }
        token
    }

    /** Suspend so the mutated state stays under the same mutex as [get] — without it
     *  Android/Desktop multithreaded dispatchers race on the cached fields. */
    suspend fun invalidate() = mutex.withLock {
        cached = null
        cachedAtMs = 0
    }
}

private val nextData = Regex(
    """<script\b[^>]*\sid\s*=\s*['"]__NEXT_DATA__['"][^>]*>(.*?)</script\s*>""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)

private fun nextToken(raw: String): String? = runCatching {
    val props = Json.parseToJsonElement(raw).jsonObject["props"]?.jsonObject
    val serialized = props?.get("pageProps")?.jsonObject?.get("serverSerializedPreloadedState")
    val state = when (serialized) {
        is JsonPrimitive -> Json.parseToJsonElement(serialized.content).jsonObject
        is JsonObject -> serialized
        else -> return null
    }
    val token = state["api"]?.jsonObject?.get("token") as? JsonPrimitive
    token?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
}.getOrNull()

internal fun extractToken(html: String): String? {
    nextData.find(html)?.let { nextToken(it.groupValues[1]) }?.let { return it }
    val tags = Regex("<(meta|input)\\b[^>]*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    val attributes = Regex("([\\w:-]+)\\s*=\\s*(['\"])(.*?)\\2", RegexOption.DOT_MATCHES_ALL)
    for (tag in tags.findAll(html)) {
        val values = attributes.findAll(tag.value).associate { it.groupValues[1].lowercase() to it.groupValues[3] }
        if (tag.groupValues[1].equals("meta", true) && values["name"] == "global-data") {
            val content = values["content"]?.decodeHtmlAttribute() ?: continue
            Regex("\"token\"\\s*:\\s*\"([^\"]+)\"").find(content)?.groupValues?.get(1)?.let { return it }
        }
        if (tag.groupValues[1].equals("input", true) && values["name"] == "tt") {
            values["value"]?.decodeHtmlAttribute()?.takeIf { it.isNotBlank() }?.let { return it }
        }
    }
    return null
}

private fun String.decodeHtmlAttribute(): String =
    replace("&quot;", "\"").replace("&#34;", "\"")
        .replace("&#x27;", "'").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&amp;", "&")
