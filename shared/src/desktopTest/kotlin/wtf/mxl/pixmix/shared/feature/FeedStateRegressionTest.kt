package wtf.mxl.pixmix.shared.feature

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import wtf.mxl.pixmix.shared.auth.SessionStore
import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.data.api.PixivAjaxApi
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.DiscoveryRepository
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.data.repository.RankingRepository
import wtf.mxl.pixmix.shared.data.repository.SearchRepository
import wtf.mxl.pixmix.shared.feature.bookmarks.BookmarksComponent
import wtf.mxl.pixmix.shared.feature.home.HomeComponent
import wtf.mxl.pixmix.shared.feature.ranking.RankingComponent
import wtf.mxl.pixmix.shared.feature.search.SearchComponent
import wtf.mxl.pixmix.shared.network.cookies.PersistentCookiesStorage
import wtf.mxl.pixmix.shared.network.csrf.CsrfTokenProvider
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.platform.SecureStorage
import wtf.mxl.pixmix.shared.prefs.UserPrefs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FeedStateRegressionTest {
    @Test
    fun clearingAnInFlightSearchStopsLoadingAndRejectsItsResult() {
        val response = CompletableDeferred<Unit>()
        withFixture({
            response.await()
            jsonResponse(searchResult("old"))
        }) { fixture ->
            val search = fixture.search()
            search.setQuery("old")
            search.submit()
            runCurrent()
            assertTrue(search.state.value.loading)

            search.clearQuery()
            response.complete(Unit)
            advanceUntilIdle()

            assertEquals("", search.state.value.query)
            assertFalse(search.state.value.loading)
            assertTrue(search.state.value.items.isEmpty())
            assertNull(search.state.value.error)
        }
    }

    @Test
    fun deletingTextToWhitespaceClearsResultsAndPendingLoading() {
        withFixture({ jsonResponse(searchResult("1")) }) { fixture ->
            val search = fixture.search()
            search.setQuery("cat")
            search.submit()
            advanceUntilIdle()
            assertEquals(listOf("1"), search.state.value.items.map { it.id })

            search.setQuery(" ")
            advanceUntilIdle()

            assertFalse(search.state.value.loading)
            assertTrue(search.state.value.items.isEmpty())
            assertEquals(0, search.state.value.page)
        }
    }

    @Test
    fun manualSubmitCancelsThePendingDebounce() {
        var calls = 0
        withFixture({
            calls++
            jsonResponse(searchResult("1"))
        }) { fixture ->
            val search = fixture.search()
            search.setQuery("cat")
            search.submit()
            advanceUntilIdle()
            advanceTimeBy(500)
            runCurrent()

            assertEquals(1, calls)
        }
    }

    @Test
    fun changingQueryImmediatelyCancelsTheOldSearch() {
        val oldResponse = CompletableDeferred<Unit>()
        withFixture({ request ->
            if (request.url.parameters["word"] == "old") oldResponse.await()
            jsonResponse(searchResult(request.url.parameters["word"]!!))
        }) { fixture ->
            val search = fixture.search()
            search.setQuery("old")
            search.submit()
            runCurrent()

            search.setQuery("new")
            oldResponse.complete(Unit)
            advanceTimeBy(350)
            advanceUntilIdle()

            assertEquals(listOf("new"), search.state.value.items.map { it.id })
            assertFalse(search.state.value.loading)
        }
    }

    @Test
    fun failedFirstSearchRetriesPageOneInsteadOfSkippingIt() {
        val requestedPages = mutableListOf<String>()
        withFixture({ request ->
            requestedPages += requireNotNull(request.url.parameters["p"])
            jsonResponse(if (requestedPages.size == 1) ajaxError() else searchResult("1"))
        }) { fixture ->
            val search = fixture.search()
            search.setQuery("cat")
            search.submit()
            advanceUntilIdle()
            assertNotNull(search.state.value.error)

            search.loadMore()
            advanceUntilIdle()
            assertEquals(listOf("1"), requestedPages)
            search.retryLoad()
            advanceUntilIdle()

            assertEquals(listOf("1", "1"), requestedPages)
            assertEquals(listOf("1"), search.state.value.items.map { it.id })
            assertNull(search.state.value.error)
        }
    }

    @Test
    fun searchDeduplicatesPagesAndStopsAtTheServerLastPage() {
        val requestedPages = mutableListOf<String>()
        withFixture({ request ->
            val page = requireNotNull(request.url.parameters["p"])
            requestedPages += page
            jsonResponse(if (page == "1") searchResult("1", "2", "2", lastPage = 2)
                else searchResult("2", "3", lastPage = 2))
        }) { fixture ->
            val search = fixture.search()
            search.setQuery("cat")
            search.submit()
            advanceUntilIdle()
            search.loadMore()
            advanceUntilIdle()
            search.loadMore()
            advanceUntilIdle()

            assertEquals(listOf("1", "2"), requestedPages)
            assertEquals(listOf("1", "2", "3"), search.state.value.items.map { it.id })
            assertTrue(search.state.value.endReached)
        }
    }

    @Test
    fun appendRetryRequestsTheFailedPageAndPreservesExistingItems() {
        val requestedPages = mutableListOf<String>()
        withFixture({ request ->
            requestedPages += requireNotNull(request.url.parameters["p"])
            jsonResponse(when (requestedPages.size) {
                1 -> searchResult("1", lastPage = 2)
                2 -> ajaxError()
                else -> searchResult("2", lastPage = 2)
            })
        }) { fixture ->
            val search = fixture.search()
            search.setQuery("cat")
            search.submit()
            advanceUntilIdle()
            search.loadMore()
            advanceUntilIdle()
            assertEquals(listOf("1"), search.state.value.items.map { it.id })
            assertNotNull(search.state.value.error)

            search.retryLoad()
            advanceUntilIdle()

            assertEquals(listOf("1", "2", "2"), requestedPages)
            assertEquals(listOf("1", "2"), search.state.value.items.map { it.id })
        }
    }

    @Test
    fun rankingDecodesMixedPageLinksAndPinsTheDateBetweenPages() {
        val requests = mutableListOf<HttpRequestData>()
        withFixture({ request ->
            requests += request
            jsonResponse(if (request.url.parameters["p"] == "1")
                """{"contents":[{"illust_id":1}],"next":2,"prev":false,"date":"20261009","prev_date":"20261008","next_date":false}"""
            else
                """{"contents":[{"illust_id":1},{"illust_id":2}],"next":false,"prev":1,"date":"20261009","prev_date":false,"next_date":null}""")
        }) { fixture ->
            val ranking = fixture.ranking()
            advanceUntilIdle()
            assertNull(ranking.state.value.error, "First ranking page must decode successfully")
            ranking.loadMore()
            advanceUntilIdle()
            ranking.loadMore()
            advanceUntilIdle()

            assertEquals(2, requests.size)
            assertNull(requests[0].url.parameters["date"])
            assertEquals("20261009", requests[1].url.parameters["date"])
            assertEquals(listOf("1", "2"), ranking.state.value.items.map { it.id })
            assertTrue(ranking.state.value.endReached)
            assertNull(ranking.state.value.error)
        }
    }

    @Test
    fun failedRankingRefreshPreservesContentAndRetriesTheFirstPage() {
        val requestedPages = mutableListOf<String>()
        withFixture({ request ->
            requestedPages += requireNotNull(request.url.parameters["p"])
            jsonResponse(if (requestedPages.size == 2) "invalid json" else
                """{"contents":[{"illust_id":1}],"next":false,"prev":false}""")
        }) { fixture ->
            val ranking = fixture.ranking()
            advanceUntilIdle()
            ranking.refresh()
            assertEquals(listOf("1"), ranking.state.value.items.map { it.id })
            advanceUntilIdle()
            assertEquals(listOf("1"), ranking.state.value.items.map { it.id })
            assertNotNull(ranking.state.value.error)

            ranking.retryLoad()
            advanceUntilIdle()
            assertEquals(listOf("1", "1", "1"), requestedPages)
            assertNull(ranking.state.value.error)
        }
    }

    @Test
    fun guestsCanBrowseWithoutCallingPersonalizedDiscovery() {
        withFixture({ request ->
            assertEquals("/ranking.php", request.url.encodedPath)
            jsonResponse("""{"contents":[{"illust_id":7}],"next":false}""")
        }) { fixture ->
            val home = fixture.home(guest = true)
            advanceUntilIdle()
            assertEquals(listOf("7"), home.state.value.items.map { it.id })
            assertTrue(home.state.value.endReached)
        }
    }

    @Test
    fun discoveryChecksAgeLabelsEvenWhenPixivIgnoresTheRequestedMode() {
        val modes = mutableListOf<String?>()
        withFixture({ req ->
            modes += req.url.parameters["mode"]
            val works = if (modes.size == 4) """{"id":"4","xRestrict":0}""" else
                """{"id":"1","xRestrict":0},{"id":"2","xRestrict":1},{"id":"3","xRestrict":2}"""
            jsonResponse("""{"body":{"thumbnails":{"illust":[$works]}}}""")
        }) { fixture ->
            val home = fixture.home()
            advanceUntilIdle()
            assertEquals(listOf("1"), home.state.value.items.map { it.id })
            home.setMode(FeedMode.All)
            advanceUntilIdle()
            assertEquals(listOf("1","2","3"), home.state.value.items.map { it.id })
            home.setMode(FeedMode.R18)
            advanceUntilIdle()
            assertEquals(listOf("2","3"), home.state.value.items.map { it.id })
            home.refresh()
            advanceUntilIdle()
            assertTrue(home.state.value.items.isEmpty())
            assertTrue(home.state.value.endReached)
            assertEquals(listOf("safe","all","r18","r18"), modes.toList())
        }
    }

    @Test
    fun discoveryRejectsMissingBodyAndDeduplicatesTheFirstResponse() {
        var calls = 0
        withFixture({
            calls++
            jsonResponse(if (calls == 1) """{"error":false,"body":null}""" else
                """{"error":false,"body":{"thumbnails":{"illust":[{"id":"1"},{"id":"1"}]}}}""")
        }) { fixture ->
            val home = fixture.home()
            advanceUntilIdle()
            assertNotNull(home.state.value.error)
            assertFalse(home.state.value.endReached)

            home.retryLoad()
            advanceUntilIdle()
            assertEquals(listOf("1"), home.state.value.items.map { it.id })
            assertNull(home.state.value.error)
        }
    }

    @Test
    fun privateBookmarksUseCorrectOffsetAndDoNotMixWithPublicOnSwitch() {
        val requests = mutableListOf<String>()
        withFixture({ req ->
            assertEquals("/ajax/user/42/illusts/bookmarks", req.url.encodedPath)
            val filter = req.url.parameters["rest"]
            val offset = req.url.parameters["offset"]
            requests += "$filter-$offset"
            jsonResponse("""{"body":{"works":[{"id":"$offset","bookmarkData":{"id":"99","private":true}}],"total":2}}""")
        }) { fixture ->
            val bookmarks = fixture.bookmarks("42")
            bookmarks.showPixiv(true)
            advanceUntilIdle()
            bookmarks.morePixiv()
            advanceUntilIdle()
            val state = bookmarks.remote.value!!
            assertEquals(listOf("0","1"), state.works.map { it.id })
            assertTrue(state.works.first().bookmarkPrivate)
            assertNull(state.nextOffset)
            bookmarks.showPixiv(false)
            assertTrue(bookmarks.remote.value!!.works.isEmpty())
            advanceUntilIdle()
            assertEquals(listOf("hide-0","hide-1","show-0"), requests)
            assertTrue(bookmarks.back())
            assertNull(bookmarks.remote.value)
        }
    }

    @Test
    fun deletingTheOpenBookmarkFolderReleasesTheBackHandler() {
        withFixture({ jsonResponse(ajaxError()) }) { fixture ->
            val bookmarks = fixture.bookmarks()
            val folder = fixture.bookmarkStore.createFolder("Art")
            bookmarks.openFolder(folder.id)
            assertTrue(fixture.backHandler.isEnabled)

            bookmarks.deleteFolder(folder.id)

            assertNull(bookmarks.selectedFolderId.value)
            assertFalse(fixture.backHandler.isEnabled)
            bookmarks.openFolder("missing")
            assertNull(bookmarks.selectedFolderId.value)
        }
    }

    @Test
    fun bookmarksExposeHydrationFailureAndRetryTheMissingSnapshot() {
        var calls = 0
        withFixture({
            calls++
            jsonResponse(if (calls == 1) ajaxError() else
                """{"error":false,"body":{"id":"1","title":"Art"}}""")
        }) { fixture ->
            val folder = fixture.bookmarkStore.createFolder("Art")
            fixture.bookmarkStore.setFolders("1", setOf(folder.id))
            val bookmarks = fixture.bookmarks()
            assertTrue(bookmarks.hydration.value.loading)
            advanceUntilIdle()
            assertNotNull(bookmarks.hydration.value.error)

            bookmarks.hydrateMissing()
            advanceUntilIdle()
            assertEquals("Art", fixture.bookmarkStore.state.value.saved["1"]?.title)
            assertFalse(bookmarks.hydration.value.loading)
            assertNull(bookmarks.hydration.value.error)
        }
    }

    private fun withFixture(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: suspend TestScope.(Fixture) -> Unit,
    ) = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val fixture = Fixture(dispatcher, handler)
        try {
            block(fixture)
        } finally {
            fixture.close()
            Dispatchers.resetMain()
        }
    }

    private class Fixture(
        dispatcher: TestDispatcher,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ) {
        private val lifecycle = LifecycleRegistry().apply { resume() }
        val backHandler = BackDispatcher()
        private val context = DefaultComponentContext(lifecycle, backHandler = backHandler)
        private val client = HttpClient(MockEngine(MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler(handler)
        })) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        private val settings = MapSettings()
        private val prefs = UserPrefs(settings)
        private val likeStore = LocalLikeStore(settings)
        val bookmarkStore = LocalBookmarkStore(settings)
        private val csrf = CsrfTokenProvider(client)
        private val api = PixivAjaxApi(client, csrf)
        private val illustRepo = IllustRepository(api, csrf)
        private val downloader = ImageDownloader(client)

        fun search() = SearchComponent(
            context, SearchRepository(api), prefs, likeStore, bookmarkStore, illustRepo, downloader, {},
        )

        fun ranking() = RankingComponent(
            context, RankingRepository(api), prefs, likeStore, bookmarkStore, illustRepo, downloader, {},
        )

        fun home(guest: Boolean = false): HomeComponent {
            val storage = MemorySecureStorage()
            return HomeComponent(
                context, DiscoveryRepository(api), SessionStore(storage).also {
                    if (!guest) it.save("1_test", "1")
                }, PersistentCookiesStorage(storage),
                prefs, likeStore, bookmarkStore, illustRepo, downloader, {}, RankingRepository(api),
            )
        }

        fun bookmarks(userId: String? = null) = BookmarksComponent(
            context, bookmarkStore, likeStore, illustRepo, downloader, prefs, {}, userId,
        )

        fun close() {
            lifecycle.destroy()
            client.close()
        }
    }

    private class MemorySecureStorage : SecureStorage {
        private val values = mutableMapOf<String, String>()
        override fun getString(key: String): String? = values[key]
        override fun putString(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun clear() = values.clear()
    }

    private fun MockRequestHandleScope.jsonResponse(body: String): HttpResponseData =
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    private fun ajaxError() = """{"error":true,"message":"offline","body":null}"""

    private fun searchResult(vararg ids: String, lastPage: Int = 1): String =
        """{"error":false,"body":{"illustManga":{"data":[${ids.joinToString { """{"id":"$it"}""" }}],"lastPage":$lastPage}}}"""
}
