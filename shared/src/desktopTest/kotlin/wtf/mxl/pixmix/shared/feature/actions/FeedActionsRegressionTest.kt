package wtf.mxl.pixmix.shared.feature.actions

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
import io.ktor.http.HttpMethod
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import wtf.mxl.pixmix.shared.data.api.PixivAjaxApi
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.domain.model.AuthorSummary
import wtf.mxl.pixmix.shared.domain.model.IllustKind
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.domain.model.XRestrict
import wtf.mxl.pixmix.shared.network.csrf.CsrfTokenProvider
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.ui.bookmarks.BookmarkSheetResult
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FeedActionsRegressionTest {
    @Test fun accountChangesIsolateRemoteStateWithoutLosingFolders() {
        val settings = MapSettings()
        val bookmarks = LocalBookmarkStore(settings)
        val likes = LocalLikeStore(settings)
        bookmarks.useAccount("45")
        likes.useAccount("45")
        val folder = bookmarks.createFolder("Art")
        bookmarks.setFolders(illust.id, setOf(folder.id), illust)
        bookmarks.rememberPixivBookmark(illust.id, "987", private = true)
        likes.markLiked(illust.id)
        bookmarks.useAccount(null)
        likes.useAccount("56")
        assertFalse(likes.isLiked(illust.id))
        assertNull(bookmarks.pixivBookmarkId(illust.id))
        assertEquals(setOf(folder.id), bookmarks.foldersOf(illust.id))
        likes.useAccount("45")
        assertTrue(likes.isLiked(illust.id))
    }

    @Test fun likeWithoutStatusReadsBackTheDetailWithoutReplayingThePost() = withFixture({
        jsonResponse("""{"error":false,"body":[]}""")
    }) { fixture ->
        fixture.controller.like("10")
        advanceUntilIdle()
        assertTrue(fixture.likes.isLiked("10"))
        assertEquals(1, fixture.mutations.size)
        assertEquals("/ajax/illust/10", fixture.engine.requestHistory.last().url.encodedPath)
    }

    @Test fun fastDoubleHeartSavesOnePublicPixivBookmarkAndNoLocalFolder() = withFixture({
        jsonResponse("""{"error":false,"body":{"last_bookmark_id":"987"}}""")
    }) { fixture ->
        fixture.controller.addHeart(illust)
        fixture.controller.addHeart(illust)
        advanceUntilIdle()
        assertEquals("/ajax/illusts/bookmarks/add", fixture.mutations.single().url.encodedPath)
        assertEquals("987", fixture.bookmarks.pixivBookmarkId(illust.id))
        assertTrue(fixture.bookmarks.foldersOf(illust.id).isEmpty())
    }

    @Test fun anUnconfirmedLikeIsNotPersistedAndCanBeRetried() = withFixture({
        jsonResponse("""{"error":false,"body":{"is_liked":false}}""")
    }) { fixture ->
        fixture.controller.like("10")
        advanceUntilIdle()
        assertFalse(fixture.likes.isLiked("10"))
        assertFalse(LocalLikeStore(fixture.settings).isLiked("10"))
        fixture.controller.like("10")
        advanceUntilIdle()
        assertEquals(2, fixture.mutations.size)
    }

    @Test fun repeatedTapsCoalesceWhileLikeIsPendingAndAfterSuccess() {
        val finish = CompletableDeferred<Unit>()
        withFixture({
            finish.await()
            jsonResponse("""{"error":false,"body":{"is_liked":true}}""")
        }) { fixture ->
            fixture.controller.like("10")
            fixture.controller.like("10")
            runCurrent()
            fixture.controller.like("10")
            runCurrent()
            assertEquals(1, fixture.mutations.size)
            finish.complete(Unit)
            advanceUntilIdle()
            assertTrue(fixture.likes.isLiked("10"))
            assertTrue(LocalLikeStore(fixture.settings).isLiked("10"))
            fixture.controller.like("10")
            advanceUntilIdle()
            assertEquals(1, fixture.mutations.size)
        }
    }

    @Test fun failedUnsyncPreservesRemoteIdAndPrivacyForSuccessfulRetry() {
        var attempt = 0
        withFixture({
            attempt++
            jsonResponse(if (attempt == 1) """{"error":true,"message":"offline","body":null}""" else """{"error":false,"body":{}}""")
        }) { fixture ->
            val folder = fixture.bookmarks.createFolder("Saved")
            fixture.bookmarks.setFolders(illust.id, setOf(folder.id), illust)
            fixture.bookmarks.rememberPixivBookmark(illust.id, "987", private = true)
            val removal = BookmarkSheetResult(emptySet(), emptyList(), syncToPixiv = false, pixivPrivate = true)
            fixture.controller.saveBookmark(illust, removal)
            advanceUntilIdle()

            assertTrue(fixture.bookmarks.foldersOf(illust.id).isEmpty())
            assertEquals("987", fixture.bookmarks.pixivBookmarkId(illust.id))
            assertEquals(true, fixture.bookmarks.state.value.pixivPrivate[illust.id])
            val restored = LocalBookmarkStore(fixture.settings)
            assertEquals("987", restored.pixivBookmarkId(illust.id))
            assertEquals(true, restored.state.value.pixivPrivate[illust.id])

            fixture.controller.saveBookmark(illust, removal)
            advanceUntilIdle()
            assertNull(fixture.bookmarks.pixivBookmarkId(illust.id))
            assertNull(fixture.bookmarks.state.value.pixivPrivate[illust.id])
            assertEquals(2, fixture.mutations.size)
            fixture.mutations.forEach {
                assertEquals("application/x-www-form-urlencoded", it.body.contentType.toString().substringBefore(';'))
                assertEquals("bookmark_id=987", (it.body as OutgoingContent.ByteArrayContent).bytes().decodeToString())
            }
        }
    }

    @Test fun privateBookmarkSavePreservesFlagAcrossReloadAndSendsRestrictOne() = withFixture({
        jsonResponse("""{"error":false,"body":{"last_bookmark_id":"987"}}""")
    }) { fixture ->
        val folder = fixture.bookmarks.createFolder("Inspiration")
        fixture.controller.saveBookmark(illust, BookmarkSheetResult(setOf(folder.id), emptyList(), syncToPixiv = true, pixivPrivate = true))
        advanceUntilIdle()
        assertEquals(1, bodyJson(fixture.mutations.single())["restrict"]?.jsonPrimitive?.int)
        assertEquals("987", fixture.bookmarks.pixivBookmarkId(illust.id))
        assertEquals(true, fixture.bookmarks.state.value.pixivPrivate[illust.id])
        assertEquals(true, LocalBookmarkStore(fixture.settings).state.value.pixivPrivate[illust.id])
        assertEquals(setOf(folder.id), fixture.bookmarks.foldersOf(illust.id))
    }

    @Test fun localRemovalAndFolderDeletionDoNotForgetRemoteMetadata() {
        val settings = MapSettings()
        val bookmarks = LocalBookmarkStore(settings)
        val folder = bookmarks.createFolder("Saved")
        bookmarks.setFolders(illust.id, setOf(folder.id), illust)
        bookmarks.rememberPixivBookmark(illust.id, "987", private = true)
        bookmarks.removeFromAllFolders(illust.id)
        assertEquals("987", bookmarks.pixivBookmarkId(illust.id))
        assertEquals(true, bookmarks.state.value.pixivPrivate[illust.id])
        assertTrue(bookmarks.isBookmarked(illust.id))
        bookmarks.setFolders(illust.id, setOf(folder.id), illust)
        bookmarks.deleteFolder(folder.id)
        val restored = LocalBookmarkStore(settings)
        assertEquals("987", restored.pixivBookmarkId(illust.id))
        assertEquals(true, restored.state.value.pixivPrivate[illust.id])
    }

    @Test fun ambiguousMutationIoFailureIsNotRetriedAsCsrf() = withFixture({
        throw IOException("connection lost after POST was sent")
    }) { fixture ->
        assertTrue(fixture.repo.like("10").isFailure)
        assertEquals(1, fixture.mutations.size)
        assertTrue(fixture.repo.bookmark("10", private = true).isFailure)
        assertEquals(2, fixture.mutations.size)
        assertTrue(fixture.repo.unbookmark("987").isFailure)
        assertEquals(3, fixture.mutations.size)
    }

    @Test fun guestRepositoryMutationsNeverStartRequests() = withFixture({
        error("A guest mutation must not reach the network")
    }, isLoggedIn = false) { fixture ->
        assertTrue(fixture.repo.like("10").isFailure)
        assertTrue(fixture.repo.bookmark("10", private = true).isFailure)
        assertTrue(fixture.repo.unbookmark("987").isFailure)
        assertTrue(fixture.engine.requestHistory.isEmpty())
        assertTrue(fixture.mutations.isEmpty())
    }

    private fun withFixture(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        isLoggedIn: Boolean = true,
        block: suspend TestScope.(Fixture) -> Unit,
    ) = runTest {
        val fixture = Fixture(this, handler, isLoggedIn)
        try { block(fixture) } finally { fixture.client.close() }
    }

    private class Fixture(
        scope: TestScope,
        mutationHandler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        isLoggedIn: Boolean,
    ) {
        val mutations = mutableListOf<HttpRequestData>()
        val engine = MockEngine(MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(scope.testScheduler)
            addHandler { request ->
                if (request.url.encodedPath == "/ajax/illust/10") {
                    respond("""{"body":{"id":"10","likeData":true}}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
                } else if (request.method == HttpMethod.Get) {
                    respond("<meta name='global-data' content='{&quot;token&quot;:&quot;test-csrf&quot;}'>")
                } else {
                    mutations += request
                    mutationHandler(request)
                }
            }
        })
        val client = HttpClient(engine) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        val settings = MapSettings()
        val likes = LocalLikeStore(settings)
        val bookmarks = LocalBookmarkStore(settings)
        val csrf = CsrfTokenProvider(client)
        val repo = IllustRepository(PixivAjaxApi(client, csrf), csrf, isLoggedIn = { isLoggedIn })
        val controller = FeedActionsController(likes, bookmarks, repo, ImageDownloader(client), scope)
    }

    private fun MockRequestHandleScope.jsonResponse(body: String): HttpResponseData =
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    private fun bodyJson(request: HttpRequestData) =
        Json.parseToJsonElement((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject

    private val illust = IllustSummary(
        id = "10", title = "Art", kind = IllustKind.Illust, xRestrict = XRestrict.Safe,
        width = 800, height = 600, pageCount = 1, thumbnailUrl = "https://i.pximg.net/img-master/test_p0_master1200.jpg",
        tags = emptyList(), author = AuthorSummary("1", "Artist", ""), isMasked = false,
    )
}
