package wtf.mxl.pixmix.shared.network.csrf

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import wtf.mxl.pixmix.shared.network.PixivHosts
import wtf.mxl.pixmix.shared.util.runCoroutineCatching

private const val TTL_MS = 25 * 60 * 1000L

/**
 * Pixiv requires the `x-csrf-token` header on all mutating AJAX calls.
 * The token is rendered into the document head as either:
 *   <meta name="global-data" content='{...,"token":"<TOKEN>",...}'>
 * or, on legacy pages, as an input named `tt`. We try both.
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

        // runCoroutineCatching (vs runCatching) lets cancellation propagate — without
        // it, cancelling the coroutine while we're awaiting the home page would surface
        // as a stale cached token instead of a CancellationException.
        cached = null
        cachedAtMs = 0
        val html = runCoroutineCatching {
            client.get("https://${PixivHosts.WEB}/").bodyAsText()
        }.getOrNull() ?: return null

        if (sessionKey() != session) return null
        val token = extractToken(html)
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

internal fun extractToken(html: String): String? {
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
