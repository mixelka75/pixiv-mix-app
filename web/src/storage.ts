import type { Work } from './model'

export function read<T>(key: string, fallback: T): T {
  try {
    return JSON.parse(localStorage.getItem(key) ?? 'null') ?? fallback
  } catch {
    return fallback
  }
}

export function raw(key: string) {
  try { return localStorage.getItem(key) } catch { return null }
}

const sessionKey = 'pixmix_secure.phpsessid'
export type Config = { base: string; token: string; session: string }
export const defaults = {
  base: (import.meta.env.VITE_PROXY_BASE_URL || '').trim().replace(/\/+$/, ''),
  token: (import.meta.env.VITE_PROXY_TOKEN || '').trim(),
}

export function proxyBase(value: string) {
  const clean = value.trim().replace(/\/+$/, '')
  if (!clean) return ''
  const url = URL.parse(clean)
  if (!/^https:\/\//i.test(clean) || !url || url.protocol !== 'https:' || /[\s\\?#]/.test(clean) || url.username || url.password ||
      ['www.pixiv.net', 'i.pximg.net'].includes(url.hostname)) {
    throw new Error('Укажите HTTPS-адрес прокси без логина, пароля и параметров.')
  }
  return url.href.replace(/\/+$/, '')
}

export function parseSession(text: string) {
  const session = text.trim().replace(/^PHPSESSID=/i, '')
  if (!/^[1-9]\d*_[!-~]+$/.test(session) || /[,;"\\]/.test(session) || session.length > 4096) {
    throw new Error('Проверьте значение PHPSESSID. Оно начинается с номера аккаунта и знака _.')
  }
  return session
}

export function loadConfig(): Config {
  let base = defaults.base
  let session = ''
  try { base = proxyBase(raw('proxy_base_url') || base) } catch { return { base: '', session: '', token: '' } }
  try { session = parseSession(raw(sessionKey) ?? '') } catch { /* guest */ }
  const token = raw('proxy_token') ?? (base === defaults.base ? defaults.token : '')
  return { base, token, session }
}

export function setSession(session: string) {
  localStorage.removeItem('pixmix_secure.ktor_cookies_v1')
  localStorage.removeItem('pixmix_secure.user_id')
  if (session) localStorage.setItem(sessionKey, parseSession(session))
  else localStorage.removeItem(sessionKey)
}

export function saveProxy(base: string, token: string) {
  if (base !== loadConfig().base) setSession('')
  localStorage.setItem('proxy_base_url', base)
  localStorage.setItem('proxy_token', token)
}

export type Folder = { name: string; id: string }
export type Library = { folders: Folder[]; items: Record<string, string[]>; works: Work[] }
const libraryKey = 'pixmix.library.v2'

type OldWork = Pick<Work, 'id' | 'title' | 'width' | 'height' | 'pageCount'> & {
  thumbnailUrl: string; authorName: string; authorAvatarUrl: string; authorId: string
  xRestrict: string; kind: string
}

export function loadLibrary(): Library {
  const current = read<Library | null>(libraryKey, null)
  if (current) return current
  const old = read<{ folders: Folder[]; items: Library['items']; saved: Record<string, OldWork> } | null>('local_bookmarks_v1', null)
  if (!old) return { folders: [], items: {}, works: [] }
  const works = Object.values(old.saved ?? {}).reverse().map(w => ({
    ...w, userId: w.authorId, userName: w.authorName, profileImageUrl: w.authorAvatarUrl,
    url: w.thumbnailUrl, tags: [], xRestrict: ['Safe', 'R18', 'R18G'].indexOf(w.xRestrict),
    illustType: ['Illust', 'Manga', 'Ugoira'].indexOf(w.kind),
  }))
  return { folders: old.folders ?? [], items: old.items ?? {}, works }
}

// Store only public display data. Never copy account-specific bookmark IDs,
// descriptions or the original image links into local collections.
export function snapshot(w: Work): Work {
  const { id, title, userId, userName, profileImageUrl, width, height, pageCount, url, tags, illustType, xRestrict } = w
  return { id, title, userId, userName, profileImageUrl, width, height, pageCount, url, tags, illustType, xRestrict }
}

export function saveLibrary(library: Library) {
  localStorage.setItem(libraryKey, JSON.stringify(library))
}

export function assign(library: Library, work: Work, folders: Folder[], selected: string[]): Library {
  const items = { ...library.items }
  const works = library.works.filter(w => w.id !== work.id)
  if (selected.length) {
    items[work.id] = selected
    works.unshift(snapshot(work))
  } else delete items[work.id]
  return { folders, items, works }
}

export function deleteFolder(library: Library, id: string): Library {
  const items: Library['items'] = {}
  for (const [work, ids] of Object.entries(library.items)) {
    const rest = ids.filter(value => value !== id)
    if (rest.length) items[work] = rest
  }
  return { items, folders: library.folders.filter(f => f.id !== id), works: library.works.filter(w => items[w.id]) }
}
