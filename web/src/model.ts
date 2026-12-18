export type Bookmark = { id: string; private: boolean }
export type Urls = { regular: string; original: string; small?: string; thumb?: string }
export type Work = {
  id: string
  title: string
  userId: string
  userName: string
  profileImageUrl?: string
  width: number
  height: number
  pageCount: number
  url: string
  tags: string[]
  illustType: number
  xRestrict: number
  isMasked?: boolean
  bookmarkData?: Bookmark | null
  rank?: number
}
export type Detail = Work & {
  urls: Urls
  likeData: boolean
  likeCount: number
  bookmarkCount: number
  viewCount: number
  description: string
}
export type DetailResponse = Omit<Detail, 'tags' | 'url'> & { tags: { tags: { tag: string }[] } }
export type RankingItem = {
  illust_id: number; title: string; user_name: string; profile_img: string; user_id: number
  width: number; height: number; illust_page_count: string; url: string; tags: string[]
  illust_type: string; attr?: string; rank: number; is_masked?: boolean
}
export type Source = 'home' | 'ranking' | 'search' | 'saved' | 'history'
export type Filter = {
  source: Source
  tag: string
  mode: 'safe' | 'all' | 'r18'
  period: string
  content: string
  order: string
  folder: string
}
export type Cursor = { page: number; date?: string }
export type Batch = { works: Work[]; next?: Cursor }

export function fromRanking(item: RankingItem): Work {
  return {
    id: String(item.illust_id), title: item.title, userName: item.user_name,
    userId: String(item.user_id), profileImageUrl: item.profile_img,
    width: item.width, height: item.height, pageCount: Number(item.illust_page_count) || 1,
    tags: item.tags, url: item.url, rank: item.rank, isMasked: item.is_masked,
    xRestrict: item.attr?.includes('R-18G') ? 2 : item.attr?.includes('R-18') ? 1 : 0,
    illustType: Number(item.illust_type),
  }
}

export function preview(url: string, page = 0) {
  return url.replace(/\/c\/[^/]+\//, '/').replace('/custom-thumb/', '/img-master/')
    .replace(/_p\d+_(?:square|custom|master)\d+\./, `_p${page}_master1200.`)
}

export function unique(works: Work[], includeMasked = false) {
  const seen = new Set<string>()
  return works.filter(w => {
    if (!w || (w.isMasked ? !includeMasked : !w.url) || !/^\d+$/.test(w.id) || seen.has(w.id)) return false
    seen.add(w.id)
    return true
  })
}

export const periods = [
  ['daily', 'За день'], ['weekly', 'За неделю'], ['monthly', 'За месяц'],
  ['rookie', 'Новички'], ['original', 'Оригинальные'], ['daily_r18', '18+ за день'], ['weekly_r18', '18+ за неделю'],
]
export const modes = [['safe', 'Без 18+'], ['all', 'Все вместе'], ['r18', 'Только 18+']] as const
export const orders = [['date_d', 'Сначала новые'], ['date', 'Сначала старые'], ['popular_d', 'По популярности']]
export const initialFilter: Filter = {
  source: 'home', mode: 'safe', tag: '', period: 'daily', content: 'all', order: 'date_d', folder: 'local',
}
