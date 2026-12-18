package wtf.mxl.pixmix.shared.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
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
import kotlinx.serialization.builtins.ListSerializer
import org.jetbrains.skia.EncodedImageFormat
import wtf.mxl.pixmix.shared.RootContent
import wtf.mxl.pixmix.shared.auth.SessionStore
import wtf.mxl.pixmix.shared.data.api.PixivAjaxApi
import wtf.mxl.pixmix.shared.data.api.dto.AjaxEnvelope
import wtf.mxl.pixmix.shared.data.api.dto.DiscoveryBody
import wtf.mxl.pixmix.shared.data.api.dto.IllustThumbnailDto
import wtf.mxl.pixmix.shared.data.api.dto.IllustDetailDto
import wtf.mxl.pixmix.shared.data.api.dto.IllustPageDto
import wtf.mxl.pixmix.shared.data.api.dto.ImageUrls
import wtf.mxl.pixmix.shared.data.api.dto.RecommendInitBody
import wtf.mxl.pixmix.shared.data.api.dto.TagContainer
import wtf.mxl.pixmix.shared.data.api.dto.TagEntry
import wtf.mxl.pixmix.shared.data.api.dto.SearchArtworksBody
import wtf.mxl.pixmix.shared.data.api.dto.SearchSection
import wtf.mxl.pixmix.shared.data.api.dto.ThumbnailsContainer
import wtf.mxl.pixmix.shared.data.local.LocalBookmarkStore
import wtf.mxl.pixmix.shared.data.local.LocalLikeStore
import wtf.mxl.pixmix.shared.data.repository.DiscoveryRepository
import wtf.mxl.pixmix.shared.data.repository.IllustRepository
import wtf.mxl.pixmix.shared.data.repository.RankingRepository
import wtf.mxl.pixmix.shared.data.repository.SearchRepository
import wtf.mxl.pixmix.shared.data.toDomain
import wtf.mxl.pixmix.shared.data.api.BookmarksBody
import wtf.mxl.pixmix.shared.data.api.dto.BookmarkData
import wtf.mxl.pixmix.shared.data.api.dto.RankingItem
import wtf.mxl.pixmix.shared.data.api.dto.RankingResponse
import wtf.mxl.pixmix.shared.feature.main.Tab
import wtf.mxl.pixmix.shared.navigation.RootComponent
import wtf.mxl.pixmix.shared.network.cookies.PersistentCookiesStorage
import wtf.mxl.pixmix.shared.network.csrf.CsrfTokenProvider
import wtf.mxl.pixmix.shared.platform.ImageDownloader
import wtf.mxl.pixmix.shared.platform.SecureStorage
import wtf.mxl.pixmix.shared.prefs.FeedLayout
import wtf.mxl.pixmix.shared.prefs.ThemeMode
import wtf.mxl.pixmix.shared.prefs.UserPrefs
import wtf.mxl.pixmix.shared.ui.PixMixTheme
import wtf.mxl.pixmix.shared.ui.bookmarks.BookmarkFolderSheet
import wtf.mxl.pixmix.shared.ui.download.DownloadSheet
import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Full screens use isolated, synthetic data and a mock transport, including images. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalComposeUiApi::class, DelicateCoilApi::class)
class AppRenderingTest {
    @Test
    fun renderDesktopAndPhoneScreensWithoutRealCredentialsOrNetwork() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            for ((label, width, height) in listOf(Triple("desktop", 1280, 900), Triple("phone", 390, 844))) {
                PreviewFixture(dispatcher, loggedIn = false).use { fixture ->
                    advanceUntilIdle()
                    capture("$label-login", width, height, dispatcher) { RootContent(fixture.root) }
                    val login = assertIs<RootComponent.Child.Login>(fixture.root.stack.value.active.instance).component
                    login.continueWithoutLogin()
                    advanceUntilIdle()
                    val guest = assertIs<RootComponent.Child.Main>(fixture.root.stack.value.active.instance).component
                    assertFalse(fixture.hasSession)
                    capture("$label-guest-home", width, height, dispatcher) { RootContent(fixture.root) }
                    guest.search.setQuery("Свет")
                    guest.search.submit()
                    guest.select(Tab.Search)
                    advanceUntilIdle()
                    guest.home.signIn()
                    runCurrent()
                    val signIn = assertIs<RootComponent.Child.Login>(fixture.root.stack.value.active.instance).component
                    assertFalse(fixture.hasSession)
                    signIn.continueWithoutLogin()
                    advanceUntilIdle()
                    val returned = assertIs<RootComponent.Child.Main>(fixture.root.stack.value.active.instance).component
                    assertSame(guest, returned)
                    assertEquals("Свет", returned.search.state.value.query)
                    assertEquals(Tab.Search, returned.selected.value)
                }
                PreviewFixture(dispatcher, loggedIn = true).use { fixture ->
                    advanceUntilIdle()
                    val main = (fixture.root.stack.value.active.instance as RootComponent.Child.Main).component
                    assertEquals(FeedLayout.Masonry, main.home.layout.value)
                    capture("$label-home-masonry", width, height, dispatcher) { RootContent(fixture.root) }
                    fixture.prefs.setFeedLayout(FeedLayout.Grid)
                    capture("$label-home-grid", width, height, dispatcher) { RootContent(fixture.root) }
                    fixture.prefs.setFeedLayout(FeedLayout.Feed)
                    capture("$label-home-feed", width, height, dispatcher) { RootContent(fixture.root) }
                    fixture.prefs.setFeedLayout(FeedLayout.Grid)
                    main.search.setQuery("Свет")
                    main.search.submit()
                    advanceUntilIdle()
                    main.select(Tab.Search)
                    capture("$label-search", width, height, dispatcher) { RootContent(fixture.root) }
                    if (label == "phone") {
                        capture("phone-search-narrow", 320, 740, dispatcher, fontScale = 1.3f) { RootContent(fixture.root) }
                    }
                    main.search.clearQuery()
                    capture("$label-search-empty", width, height, dispatcher) { RootContent(fixture.root) }
                    main.select(Tab.Bookmarks)
                    capture("$label-bookmarks", width, height, dispatcher) { RootContent(fixture.root) }
                    main.bookmarks.showPixiv(false)
                    advanceUntilIdle()
                    assertTrue(main.bookmarks.remote.value!!.works.isNotEmpty())
                    capture("$label-pixiv-bookmarks", width, height, dispatcher) { RootContent(fixture.root) }
                    main.bookmarks.back()
                    main.bookmarks.openFolder(fixture.folderId)
                    capture("$label-bookmark-folder", width, height, dispatcher) { RootContent(fixture.root) }
                    main.select(Tab.Settings)
                    capture("$label-settings", width, height, dispatcher) { RootContent(fixture.root) }
                    main.select(Tab.Home)
                    fixture.prefs.setThemeMode(ThemeMode.Dark)
                    fixture.prefs.setFeedLayout(FeedLayout.Masonry)
                    capture("$label-home-dark", width, height, dispatcher) { RootContent(fixture.root) }
                    if (label == "phone") {
                        fixture.prefs.setThemeMode(ThemeMode.Light)
                        fixture.failNextDiscovery = true
                        main.home.loadMore()
                        advanceUntilIdle()
                        assertNotNull(main.home.state.value.error)
                        assertTrue(main.home.state.value.items.isNotEmpty())
                        capture("phone-append-error", width, height, dispatcher) { RootContent(fixture.root) }
                        main.home.retryLoad()
                        advanceUntilIdle()
                        capture("phone-narrow-large-text", 320, 844, dispatcher, fontScale = 1.3f) { RootContent(fixture.root) }
                    }
                    fixture.prefs.setThemeMode(ThemeMode.Light)
                    main.home.openIllust("1000")
                    advanceUntilIdle()
                    val original = assertIs<RootComponent.Child.IllustDetail>(fixture.root.stack.value.active.instance).component
                    original.openIllust("1000")
                    advanceUntilIdle()
                    val afterSame = assertIs<RootComponent.Child.IllustDetail>(fixture.root.stack.value.active.instance).component
                    afterSame.openIllust("1001")
                    advanceUntilIdle()
                    val related = assertIs<RootComponent.Child.IllustDetail>(fixture.root.stack.value.active.instance).component
                    related.openIllust("1000")
                    advanceUntilIdle()
                    val configurations = fixture.root.stack.value.backStack.map { it.configuration } + fixture.root.stack.value.active.configuration
                    assertEquals(configurations.size, configurations.distinct().size)
                    val detail = assertIs<RootComponent.Child.IllustDetail>(fixture.root.stack.value.active.instance).component
                    assertNotNull(detail.state.value.detail)
                    assertNull(detail.state.value.error)
                    capture("$label-detail", width, height, dispatcher) { RootContent(fixture.root) }
                    capture("$label-bookmark-sheet", width, height, dispatcher) {
                        PixMixTheme(darkTheme = false) {
                            RootContent(fixture.root)
                            BookmarkFolderSheet(
                                illust = fixture.sample,
                                folders = fixture.folders,
                                initiallySelected = setOf(fixture.folderId),
                                initiallySyncedToPixiv = false,
                                onDismiss = {}, onSave = {},
                            )
                        }
                    }
                    capture("$label-download-sheet", width, height, dispatcher) {
                        PixMixTheme(darkTheme = false) {
                            RootContent(fixture.root)
                            DownloadSheet(fixture.sample, currentPageIndex = 1, onDismiss = {}, onDownload = {})
                        }
                    }
                    detail.openViewer(1)
                    advanceUntilIdle()
                    val viewer = assertIs<RootComponent.Child.IllustViewer>(fixture.root.stack.value.active.instance).component
                    assertEquals(3, viewer.state.value.pages.size)
                    capture("$label-viewer", width, height, dispatcher) { RootContent(fixture.root) }
                    assertTrue(fixture.imageRequests > 0, "Artwork must be loaded through the mock transport")
                }
            }
        } finally {
            SingletonImageLoader.reset()
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.capture(
        name: String,
        width: Int,
        height: Int,
        dispatcher: TestDispatcher,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        val scene = ImageComposeScene(width, height, Density(1f, fontScale), coroutineContext = dispatcher, content = content)
        try {
            // Render bounded frames so transitions, flows and asynchronous image loading settle.
            // Infinite progress animations must not make the test scheduler run forever.
            repeat(30) { frame ->
                runCurrent()
                scene.render(frame * 33_333_333L).close()
                advanceTimeBy(33)
            }
            scene.render(1_000_000_000L).use { image ->
                val data = assertNotNull(image.encodeToData(EncodedImageFormat.PNG))
                val bytes = data.use { it.bytes }
                val decoded = assertNotNull(ImageIO.read(ByteArrayInputStream(bytes)))
                assertEquals(width, decoded.width)
                assertEquals(height, decoded.height)
                val colors = mutableSetOf<Int>()
                for (x in 0 until width step 8) for (y in 0 until height step 8) colors += decoded.getRGB(x, y)
                assertTrue(colors.size > 24, "$name should contain rendered content")
                val working = File(System.getProperty("user.dir"))
                val shared = if (working.name == "shared") working else File(working, "shared")
                val destination = File(shared, "build/reports/ui-preview/$name.png")
                destination.parentFile.mkdirs()
                destination.writeBytes(bytes)
            }
        } finally {
            scene.close()
        }
    }

    private class PreviewFixture(dispatcher: TestDispatcher, loggedIn: Boolean) : AutoCloseable {
        private val lifecycle = LifecycleRegistry().apply { resume() }
        private val storage = MemoryStorage()
        private val settings = MapSettings()
        val prefs = UserPrefs(settings).apply { setThemeMode(ThemeMode.Light) }
        private val session = SessionStore(storage).apply {
            if (loggedIn) save("42_only_a_local_preview_fixture", "42")
        }
        val hasSession: Boolean get() = session.isLoggedIn()
        private val bookmarks = LocalBookmarkStore(settings)
        val folderId: String
        var imageRequests = 0
            private set
        var failNextDiscovery = false
        private val artwork = demoItems()
        val sample get() = artwork.first().toDomain()
        val folders get() = bookmarks.state.value.folders
        private val images = artwork.associate { it.id to landscape(it.id.toInt() - 1000, it.width, it.height) }
        private val client = HttpClient(MockEngine(MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request ->
                when {
                    request.url.host == "i.pximg.net" -> {
                        imageRequests++
                        val key = request.url.encodedPath.substringAfterLast('/').substringBefore('_').substringBefore('.')
                        respond(images[key] ?: images.values.first(), headers = headersOf(HttpHeaders.ContentType, "image/png"))
                    }
                    request.url.encodedPath.startsWith("/ajax/search/") -> respond(
                        Json.encodeToString(
                            AjaxEnvelope.serializer(SearchArtworksBody.serializer()),
                            AjaxEnvelope(body = SearchArtworksBody(illustManga = SearchSection(artwork, artwork.size, 1))),
                        ),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    request.url.encodedPath == "/ranking.php" -> respond(
                        Json.encodeToString(RankingResponse.serializer(), RankingResponse(contents = artwork.map {
                            RankingItem(illust_id = it.id.toLong(), title = it.title, url = it.url, user_name = it.userName,
                                width = it.width, height = it.height, illust_page_count = it.pageCount.toString())
                        })),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    request.url.encodedPath.endsWith("/illusts/bookmarks") -> respond(
                        Json.encodeToString(AjaxEnvelope.serializer(BookmarksBody.serializer()),
                            AjaxEnvelope(body = BookmarksBody(artwork.map { it.copy(bookmarkData = BookmarkData(it.id)) }, artwork.size))),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    request.url.encodedPath.endsWith("/recommend/init") -> respond(
                        Json.encodeToString(
                            AjaxEnvelope.serializer(RecommendInitBody.serializer()),
                            AjaxEnvelope(body = RecommendInitBody(illusts = artwork.drop(1).take(6))),
                        ),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    request.url.encodedPath.startsWith("/ajax/illust/") && request.url.encodedPath.endsWith("/pages") -> respond(
                        Json.encodeToString(
                            AjaxEnvelope.serializer(ListSerializer(IllustPageDto.serializer())),
                            AjaxEnvelope(body = (0..2).map { page ->
                                IllustPageDto(
                                    urls = ImageUrls(
                                        regular = "https://i.pximg.net/img-master/1000_p${page}_master1200.jpg",
                                        original = "https://i.pximg.net/img-original/1000_p$page.png",
                                    ), width = 960, height = 640,
                                )
                            }),
                        ),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    request.url.encodedPath.startsWith("/ajax/illust/") -> respond(
                        Json.encodeToString(
                            AjaxEnvelope.serializer(IllustDetailDto.serializer()),
                            AjaxEnvelope(body = IllustDetailDto(
                                id = request.url.encodedPath.substringAfterLast('/'), title = "Сад под луной — там, где время замедляется", description = "<p>Мягкий свет и тишина летнего вечера.</p><p>Небольшая серия о местах, куда хочется вернуться.</p>",
                                width = 960, height = 640, pageCount = 3, createDate = "2026-10-09T21:40:00+09:00",
                                likeCount = 2183, bookmarkCount = 940, viewCount = 14821, userId = "1", userName = "Mika",
                                tags = TagContainer(listOf(TagEntry("景色"), TagEntry("光"), TagEntry("original"))),
                                urls = ImageUrls(
                                    regular = "https://i.pximg.net/img-master/1000_p0_master1200.jpg",
                                    original = "https://i.pximg.net/img-original/1000_p0.png",
                                ),
                            )),
                        ),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    request.url.encodedPath == "/ajax/discovery/artworks" -> respond(
                        if (failNextDiscovery) {
                            failNextDiscovery = false
                            """{"error":true,"message":"Не удалось загрузить следующую порцию иллюстраций. Проверьте подключение и попробуйте снова.","body":null}"""
                        } else Json.encodeToString(
                            AjaxEnvelope.serializer(DiscoveryBody.serializer()),
                            AjaxEnvelope(body = DiscoveryBody(ThumbnailsContainer(illust = artwork))),
                        ),
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    else -> error("Unexpected preview request: ${request.url.encodedPath}")
                }
            }
        })) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        private val csrf = CsrfTokenProvider(client)
        private val api = PixivAjaxApi(client, csrf)
        private val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
            .components { add(KtorNetworkFetcherFactory(httpClient = client)) }
            .coroutineContext(dispatcher)
            .diskCache(null)
            .crossfade(false)
            .build()
        val root: RootComponent

        init {
            val first = bookmarks.createFolder("Свет и цвет")
            folderId = first.id
            val second = bookmarks.createFolder("Места, куда хочется")
            val third = bookmarks.createFolder("Избранные истории")
            artwork.take(9).forEachIndexed { index, item ->
                val folder = listOf(first, second, third)[index % 3]
                bookmarks.setFolders(item.id, setOf(folder.id), snapshot = item.toDomain())
            }
            SingletonImageLoader.setUnsafe(loader)
            root = RootComponent(
                DefaultComponentContext(lifecycle), session, PersistentCookiesStorage(storage),
                DiscoveryRepository(api), IllustRepository(api, csrf), SearchRepository(api), RankingRepository(api),
                prefs, LocalLikeStore(settings), bookmarks, ImageDownloader(client),
            )
        }

        override fun close() {
            lifecycle.destroy()
            loader.shutdown()
            SingletonImageLoader.reset()
            client.close()
        }
    }

    private class MemoryStorage : SecureStorage {
        private val values = mutableMapOf<String, String>()
        override fun getString(key: String): String? = values[key]
        override fun putString(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun clear() = values.clear()
    }

    companion object {
        private fun demoItems(): List<IllustThumbnailDto> {
            val titles = listOf("Сад под луной", "Тёплый вечер", "Тихая линия моря", "Свет большого города", "Где живут облака", "Ночной экспресс")
            val authors = listOf("Mika", "Aoi", "Nori", "Sora", "Haru", "Yuki")
            return (0 until 18).map { index ->
                val id = (1000 + index).toString()
                IllustThumbnailDto(
                    id = id, title = titles[index % titles.size],
                    width = if (index % 3 == 0) 960 else 640,
                    height = if (index % 3 == 0) 640 else 860,
                    pageCount = if (index % 4 == 0) 3 else 1,
                    userId = (index % 6 + 1).toString(), userName = authors[index % authors.size],
                    url = "https://i.pximg.net/c/250x250_80_a2/img-master/img/2026/10/09/12/00/00/${id}_p0_square1200.jpg",
                    profileImageUrl = "https://i.pximg.net/avatar/$id.png",
                    tags = listOf("景色", "光", "original"),
                )
            }
        }

        /** Test artwork is generated locally; it never downloads or copies a real artist's work. */
        private fun landscape(index: Int, width: Int, height: Int): ByteArray {
            val palettes = listOf(
                listOf(0x172345, 0x9278BA, 0xECBB9D), listOf(0x253C45, 0x85AD9C, 0xE9CEAB),
                listOf(0x173A57, 0x72B7C4, 0xF2DCB7), listOf(0x51335D, 0xD38B95, 0xF0C68E),
                listOf(0x224955, 0x7C9DAD, 0xDBDDD0), listOf(0x283C68, 0x657CC6, 0xD3A4BF),
            )
            val colors = palettes[index % palettes.size].map(::Color)
            val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.paint = GradientPaint(0f, 0f, colors[0], 0f, height.toFloat(), colors[2])
            g.fillRect(0, 0, width, height)
            g.color = Color(255, 232, 191, 205)
            val sun = width / 5
            g.fillOval(width * (2 + index % 3) / 6, height / 5, sun, sun)
            for (layer in 0..3) {
                val path = Path2D.Double()
                path.moveTo(0.0, height.toDouble())
                for (step in 0..12) {
                    val x = width * step / 12.0
                    val wave = kotlin.math.sin(step * 0.8 + layer + index) * height * 0.075
                    val y = height * (0.48 + layer * 0.115) + wave
                    path.lineTo(x, y)
                }
                path.lineTo(width.toDouble(), height.toDouble())
                path.closePath()
                g.color = Color(colors[0].red + layer * 8, colors[0].green + layer * 8, colors[0].blue + layer * 5, 90 + layer * 45)
                g.fill(path)
            }
            g.stroke = BasicStroke(2f)
            g.color = Color(255, 238, 206, 65)
            repeat(14) { line ->
                val y = height * 0.78 + line * height * 0.011
                g.drawLine(width / 4, y.toInt(), width * 3 / 4, y.toInt())
            }
            g.dispose()
            return ByteArrayOutputStream().use { output -> ImageIO.write(image, "png", output); output.toByteArray() }
        }
    }
}
