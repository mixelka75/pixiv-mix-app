package wtf.mxl.pixmix.shared.data.repository

import io.ktor.client.plugins.ClientRequestException
import wtf.mxl.pixmix.shared.data.api.PixivAjaxApi
import wtf.mxl.pixmix.shared.data.toDomain
import wtf.mxl.pixmix.shared.domain.model.IllustDetail
import wtf.mxl.pixmix.shared.domain.model.IllustPage
import wtf.mxl.pixmix.shared.domain.model.IllustSummary
import wtf.mxl.pixmix.shared.network.csrf.CsrfTokenProvider

class IllustRepository(
    private val api: PixivAjaxApi,
    private val csrf: CsrfTokenProvider,
    private val isLoggedIn: () -> Boolean = { true },
) {

    suspend fun detail(id: String): Result<IllustDetail> = wtf.mxl.pixmix.shared.util.runCoroutineCatching {
        val env = api.illust(id)
        if (env.error || env.body == null) error(env.message.ifBlank { "illust not found" })
        env.body.toDomain()
    }

    suspend fun pages(id: String): Result<List<IllustPage>> = wtf.mxl.pixmix.shared.util.runCoroutineCatching {
        val env = api.illustPages(id)
        if (env.error || env.body == null) error(env.message.ifBlank { "no pages" })
        check(env.body.isNotEmpty()) { "У поста нет доступных страниц" }
        env.body.map { it.toDomain() }
    }

    suspend fun related(id: String, limit: Int = 18): Result<List<IllustSummary>> = wtf.mxl.pixmix.shared.util.runCoroutineCatching {
        val env = api.recommendInit(id, limit = limit)
        if (env.error || env.body == null) error(env.message.ifBlank { "no related" })
        env.body.illusts.map { it.toDomain() }
    }

    suspend fun like(id: String): Result<Boolean> = withCsrfRetry {
        val env = api.like(id)
        if (env.error) error(env.message)
        env.body?.is_liked ?: true
    }

    suspend fun bookmark(
        id: String,
        private: Boolean = false,
        tags: List<String> = emptyList(),
    ): Result<String?> = withCsrfRetry {
        val env = api.bookmarkAdd(id, restrict = if (private) 1 else 0, tags = tags)
        if (env.error) error(env.message)
        env.body?.last_bookmark_id
    }

    suspend fun unbookmark(bookmarkId: String): Result<Unit> = withCsrfRetry {
        val env = api.bookmarkRemove(bookmarkId)
        if (env.error) error(env.message)
    }

    /** Pixiv may reject a stale CSRF token. We retry once with a fresh one. The block
     *  invokes a suspend AJAX call; on the second pass [csrf.get] (called from
     *  PixivAjaxApi) re-fetches a fresh token because invalidate cleared the cache. */
    private suspend inline fun <T> withCsrfRetry(crossinline block: suspend () -> T): Result<T> {
        if (!isLoggedIn()) return Result.failure(IllegalStateException("Войдите в pixiv, чтобы ставить лайки и синхронизировать закладки"))
        return try {
            Result.success(block())
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (first: Throwable) {
            val csrfRejected = (first is ClientRequestException && first.response.status.value in setOf(403, 419)) ||
                first.message?.let { "csrf" in it.lowercase() && ("invalid" in it.lowercase() || "expired" in it.lowercase()) } == true
            // A timeout may happen after pixiv has already processed the mutation.
            // Retry only an explicit rejection, never an ambiguous network failure.
            if (!csrfRejected) return Result.failure(first)
            csrf.invalidate()
            wtf.mxl.pixmix.shared.util.runCoroutineCatching { block() }
        }
    }
}
