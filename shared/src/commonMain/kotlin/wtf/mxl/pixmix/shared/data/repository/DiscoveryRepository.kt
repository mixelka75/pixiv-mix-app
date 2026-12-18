package wtf.mxl.pixmix.shared.data.repository

import wtf.mxl.pixmix.shared.data.api.FeedMode
import wtf.mxl.pixmix.shared.data.api.PixivAjaxApi
import wtf.mxl.pixmix.shared.data.toDomain
import wtf.mxl.pixmix.shared.domain.model.IllustSummary

class DiscoveryRepository(private val api: PixivAjaxApi) {

    suspend fun discover(mode: FeedMode, limit: Int = 60): Result<List<IllustSummary>> = wtf.mxl.pixmix.shared.util.runCoroutineCatching {
        val env = api.discovery(mode, limit)
        if (env.error || env.body == null) error(env.message.ifBlank { "pixiv returned error" })
        env.body.thumbnails.illust.filter { mode.accepts(it.xRestrict) }.map { it.toDomain() }
    }
}
