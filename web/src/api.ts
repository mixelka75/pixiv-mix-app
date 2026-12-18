import type { Batch, Bookmark, Cursor, Detail, DetailResponse, Filter, RankingItem, Urls, Work } from './model'
import { fromRanking, unique } from './model'
import type { Config } from './storage'

// Discovery can return ordinary works for mode=r18 when the account
// restricts what can be displayed. Check the actual labels before rendering.
function ageMatches(items: Work[], mode: Filter['mode']) {
  const works = unique(items)
  if (mode === 'all') return works
  return works.filter(w => mode === 'safe' ? w.xRestrict === 0 : w.xRestrict === 1 || w.xRestrict === 2)
}

class StatusError extends Error {
  constructor(public status: number) {
    super(({
      400: 'Pixiv отклонил запрос. Проверьте фильтры и авторизацию.',
      401: 'Сессия истекла. Войдите в pixiv заново.',
      403: 'Доступ запрещён. Проверьте сессию и настройки прокси.',
      404: 'Работа не найдена или скрыта автором.',
      429: 'Слишком много запросов. Попробуйте чуть позже.',
    } as Record<number, string>)[status] || `Pixiv недоступен (HTTP ${status}).`)
  }
}

export function parseHome(html: string) {
  // Parse only the data script. Loading the whole page into a document can
  // accidentally trigger requests to third parties.
  const data = html.match(/<script\b[^>]*\sid\s*=\s*['"]__NEXT_DATA__['"][^>]*>([\s\S]*?)<\/script\s*>/i)?.[1]
  if (data) {
    const raw = JSON.parse(data).props?.pageProps?.serverSerializedPreloadedState
    const state = typeof raw === 'string' ? JSON.parse(raw) : raw
    if (state?.api?.token) return { token: String(state.api.token), id: String(state.userData?.self?.id ?? '') }
  }
  for (const [tag] of html.matchAll(/<(?:meta|input)\b[^>]*>/gi)) {
    const el = new DOMParser().parseFromString(tag, 'text/html').querySelector('meta, input')
    if (el?.getAttribute('name') === 'global-data') {
      const global = JSON.parse(el.getAttribute('content') || '{}')
      if (global.token) return { token: String(global.token), id: String(global.userId || '') }
    }
    if (el?.getAttribute('name') === 'tt') return { token: el.getAttribute('value') || '', id: '' }
  }
  throw new Error('Pixiv не вернул токен. Проверьте сессию и прокси.')
}

export const localProxy = import.meta.env.DEV || ['localhost', '127.0.0.1', '[::1]'].includes(location.hostname)

export class Pixiv {
  readonly user: string
  private token?: Promise<string>
  private expires = 0
  private readonly lifetime = new AbortController()

  constructor(readonly config: Config) {
    this.user = config.session.split('_')[0]
  }
  close() { this.lifetime.abort() }

  private async request(path: string, signal?: AbortSignal, data?: object, csrf?: string) {
    const { base, token, session } = this.config
    if (!base && !localProxy) throw new Error('Укажите адрес прокси в настройках подключения.')
    const headers = new Headers()
    if (token) headers.set('X-Pixmix-Token', token)
    if (path.startsWith('/pixiv/')) {
      if (session) headers.set('X-Pixmix-Cookie', `PHPSESSID=${session}`)
      if (csrf) headers.set('X-CSRF-Token', csrf)
    }
    if (data && !(data instanceof URLSearchParams)) headers.set('Content-Type', 'application/json')
    const signals = [this.lifetime.signal, AbortSignal.timeout(30000)]
    if (signal) signals.push(signal)
    let response: Response
    try {
      response = await fetch(base + path, {
        method: data ? 'POST' : 'GET', headers, body: data instanceof URLSearchParams ? data : JSON.stringify(data),
        signal: AbortSignal.any(signals), credentials: 'omit', redirect: 'manual',
        cache: path.startsWith('/img/') ? 'default' : 'no-store',
      })
    } catch (e) {
      if (e instanceof TypeError) throw new Error('Нет соединения с pixiv. Проверьте интернет и прокси.')
      throw e
    }
    if (response.type === 'opaqueredirect') throw new Error('Pixiv перенаправил запрос. Войдите заново.')
    if (!response.ok) throw new StatusError(response.status)
    return response
  }

  private async json<T>(path: string, signal?: AbortSignal, data?: object, csrf?: string): Promise<T> {
    const response = await this.request('/pixiv/' + path, signal, data, csrf)
    const result = await response.json().catch(() => { throw new Error('Pixiv вернул неожиданный ответ. Проверьте прокси.') })
    if (result?.error) throw new Error(result.message || 'Pixiv отклонил запрос.')
    if (path.startsWith('ranking.php')) return result
    if (!result || (!data && result.body == null)) throw new Error('Нет данных. Попробуйте позже.')
    return result.body
  }

  private async loadToken() {
    if (!this.user) throw new Error('Войдите в pixiv.')
    const paths = ['/pixiv/en/users/' + this.user, '/pixiv/en/']
    for (const path of paths) {
      try {
        const page = await this.request(path)
        const { token, id } = parseHome(await page.text())
        if (!token || id !== this.user) break
        return token
      } catch (error) {
        if (path === paths[1] || this.lifetime.signal.aborted) throw error
      }
    }
    throw new Error('Сессия недействительна. Войдите в pixiv заново.')
  }

  async verify() {
    if (!this.token || Date.now() >= this.expires) {
      this.expires = Date.now() + 25 * 60_000
      this.token = this.loadToken().catch(error => {
        this.token = undefined
        throw error
      })
    }
    return this.token
  }

  private async mutate<T>(action: string, data: object): Promise<T> {
    const path = 'ajax/illusts/' + action
    const csrf = await this.verify()
    try {
      return await this.json<T>(path, undefined, data, csrf)
    } catch (error) {
      // Only retry an explicit rejection. The server may already have applied
      // the change when a response times out or is lost.
      if (!(error instanceof StatusError && [403, 419].includes(error.status)) &&
          !(error instanceof Error && /invalid csrf|csrf.*(?:invalid|expired)/i.test(error.message))) throw error
      this.token = undefined
      return this.json<T>(path, undefined, data, await this.verify())
    }
  }

  async bookmark(id: string, hidden: boolean, tags: string[] = []): Promise<Bookmark> {
    const result = await this.mutate<{ last_bookmark_id: string }>('bookmarks/add', {
      illust_id: id, restrict: hidden ? 1 : 0, comment: '', tags,
    })
    if (!result?.last_bookmark_id) throw new Error('Pixiv не подтвердил закладку.')
    return { id: String(result.last_bookmark_id), private: hidden }
  }
  remove(bookmark: Bookmark) {
    return this.mutate('bookmarks/delete', new URLSearchParams({ bookmark_id: bookmark.id }))
  }
  async like(id: string) {
    const result = await this.mutate<{ is_liked: boolean }>('like', { illust_id: id })
    const confirmed = result?.is_liked ?? (await this.detail(id)).likeData
    if (confirmed !== true) throw new Error('Pixiv не подтвердил оценку.')
  }

  async feed(f: Filter, cursor: Cursor, signal: AbortSignal): Promise<Batch> {
    const { page, date } = cursor
    if (f.source === 'saved') {
      const offset = (page - 1) * 48
      const rest = f.folder === 'private' ? 'hide' : 'show'
      const data = await this.json<{ works: Work[]; total: number }>(
        `ajax/user/${this.user}/illusts/bookmarks?tag=&offset=${offset}&limit=48&rest=${rest}&lang=en`, signal)
      return { works: unique(data.works, true), next: offset + 48 < data.total ? { page: page + 1 } : undefined }
    }
    if (f.source === 'search') {
      const params = new URLSearchParams({
        word: f.tag, order: f.order, mode: f.mode, p: String(page), s_mode: 's_tag', type: f.content, lang: 'en',
      })
      const data = await this.json<{ illustManga: { data: Work[]; total: number; lastPage?: number } }>(
        `ajax/search/artworks/${encodeURIComponent(f.tag)}?${params}`, signal)
      const section = data.illustManga
      const more = page < (section.lastPage || Math.ceil(section.total / 60))
      const works = ageMatches(section.data, f.mode)
      return { works, next: more && works.length ? { page: page + 1 } : undefined }
    }
    if (f.source === 'home' && this.user) {
      const data = await this.json<{ thumbnails: { illust: Work[] } }>(
        `ajax/discovery/artworks?mode=${f.mode}&limit=60&lang=en`, signal)
      const works = ageMatches(data.thumbnails.illust, f.mode)
      return { works, next: works.length ? { page: page + 1 } : undefined }
    }
    const mode = f.source === 'home' ? 'daily' : f.period
    const params = new URLSearchParams({ format: 'json', mode, p: String(page) })
    if (f.content !== 'all') params.set('content', f.content)
    if (date) params.set('date', date)
    const ranking = await this.json<{ contents: RankingItem[]; date: string; next: number | false }>(`ranking.php?${params}`, signal)
    return {
      works: unique(ranking.contents.map(fromRanking)),
      next: ranking.next && ranking.next > page ? { page: Number(ranking.next), date: ranking.date } : undefined,
    }
  }

  async detail(id: string, signal?: AbortSignal): Promise<Detail> {
    const d = await this.json<DetailResponse>(`ajax/illust/${id}?lang=en`, signal)
    return { ...d, tags: d.tags.tags.map(t => t.tag), url: d.urls.regular || d.urls.small || d.urls.thumb || '' }
  }
  pages(id: string, signal?: AbortSignal) {
    return this.json<{ urls: Urls }[]>(`ajax/illust/${id}/pages?lang=en`, signal)
  }
  async related(id: string, signal: AbortSignal) {
    const data = await this.json<{ illusts: Work[] }>(`ajax/illust/${id}/recommend/init?limit=18&lang=en`, signal)
    return unique(data.illusts)
  }

  async image(url: string, signal?: AbortSignal) {
    const parsed = URL.parse(url)
    if (!parsed || parsed.origin !== 'https://i.pximg.net' || parsed.username || parsed.password) {
      throw new Error('Нет доступа к изображению.')
    }
    const response = await this.request('/img' + parsed.pathname + parsed.search, signal)
    const blob = await response.blob()
    if (!/^image\/(jpeg|png|gif|webp|avif)/.test(blob.type)) throw new Error('Не удалось получить изображение.')
    return blob
  }
}
