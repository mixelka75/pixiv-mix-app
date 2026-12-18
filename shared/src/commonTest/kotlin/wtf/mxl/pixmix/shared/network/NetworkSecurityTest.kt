package wtf.mxl.pixmix.shared.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.http.takeFrom
import io.ktor.util.date.GMTDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import wtf.mxl.pixmix.shared.auth.SessionStore
import wtf.mxl.pixmix.shared.auth.parseSession
import wtf.mxl.pixmix.shared.data.api.PixivAjaxApi
import wtf.mxl.pixmix.shared.network.cookies.PersistentCookiesStorage
import wtf.mxl.pixmix.shared.network.csrf.CsrfTokenProvider
import wtf.mxl.pixmix.shared.network.csrf.extractToken
import wtf.mxl.pixmix.shared.platform.SecureStorage
import wtf.mxl.pixmix.shared.prefs.ProxyConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetworkSecurityTest {
    @Test fun cookieScopesHonorDomainPathHostOnlyAndSecure() = runTest {
        val cookies = PersistentCookiesStorage(MemoryStorage())
        val origin = Url("https://www.pixiv.net/ajax/test")
        cookies.addCookie(origin, Cookie("domain", "yes", domain = ".pixiv.net", path = "/ajax", secure = true))
        cookies.addCookie(origin, Cookie("host", "yes", path = "/"))
        assertTrue(cookies.cookieHeader(origin).contains("domain=yes"))
        assertFalse(cookies.cookieHeader(Url("https://www.pixiv.net/ajax-other")).contains("domain=yes"))
        assertFalse(cookies.cookieHeader(Url("https://accounts.pixiv.net/ajax")).contains("host=yes"))
        assertFalse(cookies.cookieHeader(Url("http://www.pixiv.net/ajax")).contains("domain=yes"))
        for (host in listOf("evilpixiv.net", "pixiv.net.evil.example", "i.pximg.net")) {
            assertEquals("", cookies.cookieHeader(Url("https://$host/ajax")))
        }
    }

    @Test fun expiredCookiesAndMaxAgeDeletionAreNeverSent() = runTest {
        var now = 100_000L
        val cookies = PersistentCookiesStorage(MemoryStorage(), now = { now })
        val url = Url("https://www.pixiv.net/")
        cookies.addCookie(url, Cookie("session", "yes", maxAge = 1, expires = GMTDate(0), path = "/"))
        assertEquals("session=yes", cookies.cookieHeader(url))
        now += 1_001
        assertEquals("", cookies.cookieHeader(url))
        cookies.addCookie(url, Cookie("session", "new", path = "/"))
        cookies.addCookie(url, Cookie("session", "", maxAge = 0, path = "/"))
        assertEquals("", cookies.cookieHeader(url))
    }

    @Test fun cookieDefaultPathAndPersistenceKeepScope() = runTest {
        val storage = MemoryStorage()
        val cookies = PersistentCookiesStorage(storage)
        cookies.addCookie(Url("https://www.pixiv.net/ajax/test"), Cookie("scoped", "yes"))
        val restored = PersistentCookiesStorage(storage)
        assertEquals("", restored.cookieHeader(Url("https://www.pixiv.net/")))
        assertEquals("scoped=yes", restored.cookieHeader(Url("https://www.pixiv.net/ajax/next")))
        assertEquals("", restored.cookieHeader(Url("https://accounts.pixiv.net/ajax/next")))
    }

    @Test fun unrelatedAndInvalidCookiesCannotEnterStore() = runTest {
        val cookies = PersistentCookiesStorage(MemoryStorage())
        cookies.addCookie(Url("https://evil.example/"), Cookie("PHPSESSID", "stolen", domain = ".pixiv.net"))
        cookies.addCookie(PixivHosts.PIXIV_REFERENCE_URL, Cookie("PHPSESSID", "stolen", domain = ".net"))
        cookies.seed("PHPSESSID", "123_good; injected=value")
        assertEquals("", cookies.pixivCookieHeader())
    }

    @Test fun sessionClearingPreservesOtherSecureKeysAndNullUserClearsOldId() {
        val storage = MemoryStorage()
        val session = SessionStore(storage)
        storage.putString("unrelated", "keep")
        session.save("123_abc", "123")
        session.save("456_def", null)
        assertNull(SessionStore(storage).session.value?.userId)
        session.clear()
        assertEquals("keep", storage.getString("unrelated"))
        assertNull(SessionStore(storage).session.value)
        for (value in listOf("1_", "0_abc", "1_a;test=abc", "1_a\nInjected: yes", "abc_value")) assertNull(parseSession(value))
        assertEquals("123", parseSession("123_valid-Session_9")?.userId)
    }

    @Test fun guestRequestsSendNoSessionCookies() = runTest {
        val engine = MockEngine { respond("ok") }
        val client = testClient(engine, PersistentCookiesStorage(MemoryStorage()))
        try {
            client.get("https://www.pixiv.net/ranking.php")
            assertNull(engine.requestHistory.single().headers["Cookie"])
            assertNull(engine.requestHistory.single().headers["X-Pixmix-Cookie"])
        } finally { client.close() }
    }

    @Test fun cookiesNeverTravelToImageOrExternalHostsAndCannotBeSeededByThem() = runTest {
        val cookies = PersistentCookiesStorage(MemoryStorage())
        cookies.seed("PHPSESSID", "123_test")
        val engine = MockEngine { respond("ok", headers = headersOf("Set-Cookie", "PHPSESSID=456_attacker; Path=/; Domain=.pixiv.net")) }
        val client = testClient(engine, cookies)
        try {
            client.get("https://i.pximg.net/test.jpg")
            client.get("https://evil.example/test")
            engine.requestHistory.forEach { assertNull(it.headers["Cookie"]) }
            assertEquals("PHPSESSID=123_test", cookies.pixivCookieHeader())
        } finally { client.close() }
    }

    @Test fun aLateResponseCannotRestoreCookiesAfterLogout() = runTest {
        val cookies = PersistentCookiesStorage(MemoryStorage())
        cookies.seed("PHPSESSID", "123_test")
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val engine = MockEngine {
            started.complete(Unit)
            finish.await()
            respond("ok", headers = headersOf("Set-Cookie", "PHPSESSID=123_restored; Path=/"))
        }
        val client = testClient(engine, cookies)
        try {
            val request = async { client.get("https://www.pixiv.net/ajax/test") }
            started.await()
            cookies.clear()
            finish.complete(Unit)
            request.await()
            assertEquals("", cookies.pixivCookieHeader())
        } finally { client.close() }
    }

    @Test fun proxyPreservesBasePathAndEncodedSegmentsAndOnlyForwardsCookieToPixiv() = runTest {
        val cookies = PersistentCookiesStorage(MemoryStorage())
        cookies.seed("PHPSESSID", "123_test")
        val engine = MockEngine { respond("ok") }
        val cfg = ProxyConfig(enabled = true, baseUrl = "https://proxy.example/base", token = "test-token")
        val client = testClient(engine, cookies, cfg)
        try {
            client.get("https://www.pixiv.net/ajax/search/artworks/a%2Fb?word=a%2Fb")
            client.get("https://i.pximg.net/test.jpg")
            val api = engine.requestHistory[0]
            assertEquals("https://proxy.example/base/pixiv/ajax/search/artworks/a%2Fb?word=a%2Fb", api.url.toString())
            assertEquals("PHPSESSID=123_test", api.headers["X-Pixmix-Cookie"])
            assertEquals("test-token", api.headers["X-Pixmix-Token"])
            assertNull(engine.requestHistory[1].headers["Cookie"])
            assertNull(engine.requestHistory[1].headers["X-Pixmix-Cookie"])
        } finally { client.close() }
    }

    @Test fun unsafeProxyConfigurationCannotSendSession() = runTest {
        val cookies = PersistentCookiesStorage(MemoryStorage())
        cookies.seed("PHPSESSID", "123_test")
        val engine = MockEngine { respond("ok") }
        val client = testClient(engine, cookies, ProxyConfig(true, "http://proxy.example", "token"))
        try {
            assertFailsWith<IllegalArgumentException> { client.get("https://www.pixiv.net/") }
            assertTrue(engine.requestHistory.isEmpty())
        } finally { client.close() }
        for (url in listOf("http://proxy.example", "https://user:pass@proxy.example", "https://proxy.example?token=a", "https://proxy.example#token", "https://www.pixiv.net")) assertNull(parseProxyBaseUrl(url))
        assertNotNull(parseProxyBaseUrl("https://proxy.example/base"))
    }

    @Test fun readRequestsRetryWithoutDuplicatingProxyPathsOrLosingAuthHeaders() = runTest {
        var attempts = 0
        val cookies = PersistentCookiesStorage(MemoryStorage())
        cookies.seed("PHPSESSID", "123_test")
        val engine = MockEngine {
            attempts++
            respond("ok", if (attempts == 1) HttpStatusCode.InternalServerError else HttpStatusCode.OK)
        }
        val client = testClient(engine, cookies, ProxyConfig(true, "https://proxy.example/base", "test-token"))
        try {
            assertEquals("ok", client.get("https://www.pixiv.net/ajax/test").bodyAsText())
            assertEquals(2, engine.requestHistory.size)
            engine.requestHistory.forEach {
                assertEquals("https://proxy.example/base/pixiv/ajax/test", it.url.toString())
                assertEquals("test-token", it.headers["X-Pixmix-Token"])
                assertEquals("PHPSESSID=123_test", it.headers["X-Pixmix-Cookie"])
            }
        } finally { client.close() }
    }

    @Test fun postServerFailureIsNeverReplayed() = runTest {
        val engine = MockEngine { respond("failed", HttpStatusCode.InternalServerError) }
        val client = testClient(engine, PersistentCookiesStorage(MemoryStorage()))
        try {
            assertFailsWith<ServerResponseException> { client.post("https://www.pixiv.net/ajax/illusts/like") }
            assertEquals(1, engine.requestHistory.size)
        } finally { client.close() }
    }

    @Test fun redirectsCannotForwardSessionToExternalOrigin() = runTest {
        val cookies = PersistentCookiesStorage(MemoryStorage())
        cookies.seed("PHPSESSID", "123_test")
        val engine = MockEngine { respond("redirect", HttpStatusCode.Found, headersOf("Location", "https://evil.example/")) }
        val client = testClient(engine, cookies)
        try {
            assertFailsWith<io.ktor.client.plugins.RedirectResponseException> { client.get("https://www.pixiv.net/") }
            assertEquals(1, engine.requestHistory.size)
        } finally { client.close() }
    }

    @Test fun proxyCookieHeadersKeepExpiresCommasAndMultipleCookies() {
        val first = "PHPSESSID=123_test; Path=/"
        val second = "lang=en; Expires=Wed, 21 Oct 2030 07:28:00 GMT; Path=/"
        assertEquals(listOf(first, second), proxySetCookieHeaders("[\"$first\",\"$second\"]"))
        assertEquals(listOf(first, second), proxySetCookieHeaders("$first, $second"))
    }

    @Test fun currentPixivStateAndPublicBookmarkMatchBrowserContract() = runTest {
        val html = """
            <script type="application/json" id="__NEXT_DATA__">
              {"props":{"pageProps":{"serverSerializedPreloadedState":"{\"other\":{\"token\":\"ignore\"},\"api\":{\"token\":\"real-token\"}}"}}}
            </script>
        """.trimIndent()
        assertEquals("real-token", extractToken(html))
        assertNull(extractToken(html.replace("api", "ads")))
        assertNull(extractToken("<script id='__NEXT_DATA__'>{</script>"))
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/" -> respond("", HttpStatusCode.Found, headersOf("Location", "/en/"))
                "/en/" -> respond(html)
                "/ajax/illusts/bookmarks/add" -> {
                    assertEquals("real-token", request.headers["x-csrf-token"])
                    val bytes = (request.body as io.ktor.http.content.OutgoingContent.ByteArrayContent).bytes()
                    assertEquals("""{"illust_id":"17","restrict":0,"comment":"","tags":[]}""", bytes.decodeToString())
                    respond("""{"error":false,"body":{"last_bookmark_id":"987"}}""", headers = headersOf("Content-Type","application/json"))
                }
                else -> error("Unexpected path")
            }
        }
        val client = testClient(engine, PersistentCookiesStorage(MemoryStorage()))
        try {
            val api = PixivAjaxApi(client, CsrfTokenProvider(client))
            assertEquals("987", api.bookmarkAdd("17").body?.last_bookmark_id)
        } finally { client.close() }
    }

    @Test fun csrfTokenFollowsSessionAndSupportsReorderedQuotedAttributes() = runTest {
        var session = "123_first"
        var token = "first-token"
        val engine = MockEngine { respond("<meta content='{&quot;token&quot;:&quot;$token&quot;}' name='global-data'>") }
        val client = HttpClient(engine)
        val csrf = CsrfTokenProvider(client, sessionKey = { session })
        try {
            assertEquals("first-token", csrf.get())
            token = "second-token"
            assertEquals("first-token", csrf.get())
            session = "456_second"
            assertEquals("second-token", csrf.get())
            assertEquals(2, engine.requestHistory.size)
        } finally { client.close() }
        assertEquals("legacy-token", extractToken("<input value='legacy-token' type='hidden' name='tt'>"))
    }

    @Test fun searchKeywordStaysOneEncodedPathSegmentAndQueryValue() = runTest {
        val engine = MockEngine { respond("{\"error\":false,\"body\":{}}", headers = headersOf("Content-Type", "application/json")) }
        val client = testClient(engine, PersistentCookiesStorage(MemoryStorage()))
        val api = PixivAjaxApi(client, CsrfTokenProvider(client))
        try {
            val keyword = "cat/dog?# blue 日本語"
            api.searchArtworks(keyword)
            val request = engine.requestHistory.single()
            assertEquals(keyword, request.url.parameters["word"])
            assertEquals("", request.url.fragment)
            assertTrue(request.url.encodedPath.startsWith("/ajax/search/artworks/cat%2Fdog%3F%23"))
        } finally { client.close() }
    }

    private fun testClient(engine: MockEngine, cookies: PersistentCookiesStorage, config: ProxyConfig = ProxyConfig()): HttpClient =
        buildPixivHttpClient(cookies, proxyConfig = { config }, clientFactory = { configure -> HttpClient(engine) { configure() } })
}

private class MemoryStorage : SecureStorage {
    private val values = mutableMapOf<String, String>()
    override fun getString(key: String): String? = values[key]
    override fun putString(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
    override fun clear() { values.clear() }
}
