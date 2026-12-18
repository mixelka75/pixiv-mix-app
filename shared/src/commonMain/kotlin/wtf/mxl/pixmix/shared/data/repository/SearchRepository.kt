package wtf.mxl.pixmix.shared.data.repository

import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.data.api.PixivAjaxApi
import wtf.mxl.pixmix.shared.data.toDomain
import wtf.mxl.pixmix.shared.domain.model.IllustSummary

data class SearchPage(val items: List<IllustSummary>, val nextPage: Int?)

class SearchRepository(private val api: PixivAjaxApi) {

    suspend fun searchArtworks(
        keyword: String,
        page: Int = 1,
        mode: FeedMode = FeedMode.All,
        order: String = "date_d",
    ): Result<List<IllustSummary>> = searchPage(keyword, page, mode, order).map { it.items }

    suspend fun searchPage(
        keyword: String,
        page: Int = 1,
        mode: FeedMode = FeedMode.All,
        order: String = "date_d",
    ): Result<SearchPage> = wtf.mxl.pixmix.shared.util.runCoroutineCatching {
        val env = api.searchArtworks(keyword, page = page, mode = mode, order = order)
        if (env.error || env.body == null) error(env.message.ifBlank { "search failed" })
        val section = env.body.illustManga
        val matching = section.data.filter { mode.accepts(it.xRestrict) }
        SearchPage(
            items = matching.map { it.toDomain() },
            nextPage = when {
                matching.isEmpty() -> null
                section.lastPage > 0 && page >= section.lastPage -> null
                else -> page + 1
            },
        )
    }
}
