import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { useInfiniteQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowUp, Bookmark, ChevronDown, History,
  LoaderCircle, LockKeyhole, RefreshCw, Trash2,
} from 'lucide-react'
import { type Layout, useApp } from './context'
import { Failure, Gallery } from './Gallery'
import { initialFilter, modes, orders, periods, unique, type Cursor, type Filter, type Source, type Work } from './model'
import { deleteFolder, raw } from './storage'
import { Header, tabs } from './Navigation'
import { GalleryOptions } from './GalleryOptions'

const names = { home: 'Для вас', ranking: 'Рейтинг', saved: 'Закладки', history: 'История', search: 'Поиск' }

function Select({ label, value, options, change }: { label: string; value: string; options: string[][]; change: (s: string) => void }) {
  return <div className="select">
    <select value={value} aria-label={label} onChange={e => change(e.target.value)}>
      {options.map(([key, text]) => <option key={key} value={key}>{text}</option>)}
    </select><ChevronDown/>
  </div>
}

type Props = { tab: string; tag: string; navigate: (tab: string, tag?: string) => void; recent: Work[]; clear: () => void }

export function Browse({ tab, tag, navigate, recent, clear }: Props) {
  const { api, library, updateLibrary, overlay, notify } = useApp()
  const [layout, setLayout] = useState<Layout>(() => raw('feed_layout') as Layout || 'Masonry')
  const [options, setOptions] = useState<Partial<Record<Source, Partial<Filter>>>>({})
  const [sort, setSort] = useState(() => raw('bookmark_sort') || 'Newest')
  const [top, setTop] = useState(false)
  const client = useQueryClient()
  const source: Source = tag ? 'search' : tabs.find(([key]) => key === tab)?.[0] || 'home'
  const f = { ...initialFilter, ...options[source], source, tag }
  const guest = !api.user
  const remote = source === 'saved' && ['public', 'private'].includes(f.folder)
  const local = source === 'saved' && !remote
  const historyView = source === 'history'
  const personalized = source === 'home' && !guest
  const scrollPositions = useRef(new Map<string, number>())
  useLayoutEffect(() => {
    const key = source + ':' + tag
    window.scrollTo(0, scrollPositions.current.get(key) || 0)
    const save = () => scrollPositions.current.set(key, window.scrollY)
    window.addEventListener('scroll', save)
    return () => window.removeEventListener('scroll', save)
  }, [source, tag])
  const query = personalized ? { ...f, content: 'all' } : f
  const key = ['feed', source, query]
  const feed = useInfiniteQuery({
    queryKey: key, enabled: !local && !historyView,
    initialPageParam: { page: 1 } as Cursor,
    queryFn: ({ pageParam, signal }) => api.feed(query, pageParam, signal),
    getNextPageParam: (last, pages) => {
      if (personalized && pages.length > 1) {
        const previous = new Set(pages.slice(0, -1).flatMap(p => p.works.map(w => w.id)))
        if (last.works.every(w => previous.has(w.id))) return undefined
      }
      return last.next
    },
  })
  const sentinel = useRef<HTMLDivElement>(null)
  const { hasNextPage, fetchNextPage, isFetching, isError } = feed
  // Discovery cannot filter by type on the server. If a batch has no
  // matches, wait for explicit input instead of requesting pages forever.
  const typeMatches = (w: Work) => ['illust', 'manga', 'ugoira'][w.illustType] === f.content
  const autoLoad = !personalized || f.content === 'all' || !!feed.data?.pages.at(-1)?.works.some(typeMatches)
  useEffect(() => {
    if (!autoLoad || !hasNextPage || isFetching || isError) return
    // Measure the current results. A short tab like History may have had
    // its footer in view before switching back to a long Discovery feed.
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting && !document.querySelector('dialog[open]')) void fetchNextPage()
    }, { rootMargin: '600px' })
    observer.observe(sentinel.current!)
    return () => observer.disconnect()
  }, [source, tag, autoLoad, hasNextPage, isFetching, isError, fetchNextPage])
  useEffect(() => {
    const scroll = () => setTop(window.scrollY > 800)
    window.addEventListener('scroll', scroll)
    return () => window.removeEventListener('scroll', scroll)
  }, [])
  const title = source === 'search' ? '#' + tag : guest && source === 'home' ? 'Лента дня' : names[source]
  useEffect(() => { document.title = title + ' · PixMix' }, [title])
  function filter(patch: Partial<Filter>) {
    setOptions(prev => ({ ...prev, [source]: { ...prev[source], ...patch } }))
    window.scrollTo(0, 0)
  }
  let works = historyView ? recent : local ? library.works.filter(w => f.folder === 'local' || library.items[w.id]?.includes(f.folder)) :
    unique(feed.data?.pages.flatMap(p => p.works) || [], remote)
  if (personalized && f.content !== 'all') works = works.filter(typeMatches)
  if (local && sort === 'Name') works.sort((a, b) => a.title.localeCompare(b.title))
  if (local && sort === 'Oldest') works.reverse()
  const folder = library.folders.find(v => v.id === f.folder)
  const chips = [
    ['local', 'Коллекции'], ...(!guest ? [['public', 'На pixiv'], ['private', 'Приватные']] : []),
    ...library.folders.map(v => [v.id, v.name]),
  ]
  const showAge = source === 'home' || source === 'search'
  return <>
    <Header tab={source} tag={tag} navigate={navigate}/>
    <main className="wrap">
      <div className={showAge && !guest ? "heading with-age" : "heading"}>
        <h1 title={title}>{title}</h1>
        {!historyView && !local && <button className="icon refresh" title="Обновить" aria-label="Обновить" disabled={isFetching}
          onClick={() => client.resetQueries({ queryKey: key })}><RefreshCw className={isFetching ? 'spin' : ''}/></button>}
        {historyView && !!recent.length && <button className="icon" aria-label="Очистить историю" onClick={() => { if (confirm('Очистить историю просмотра?')) clear() }}><Trash2/></button>}
        {folder && <button className="icon" aria-label="Удалить коллекцию" onClick={() => {
          if (!confirm(`Удалить коллекцию «${folder.name}»? Закладки на pixiv останутся.`)) return
          try { updateLibrary(deleteFolder(library, f.folder)); filter({ folder: 'local' }) }
          catch { notify('Не удалось удалить коллекцию.') }
        }}><Trash2/></button>}
        <div className="spacer"/>
        {showAge && (guest
          ? <button className="age-login" aria-label="Войти для доступа к фильтру 18+" title="Войти для доступа к фильтру 18+"
              onClick={() => overlay({ kind: 'login' })}><LockKeyhole size={15}/>18+</button>
          : <div className="age-filter" role="group" aria-label="Возраст">
              {modes.map(([mode, label]) => <button key={mode} aria-pressed={mode === f.mode}
                onClick={() => filter({ mode })}>{label}</button>)}
            </div>)}
        <GalleryOptions key={source} layout={layout} setLayout={value => {
          setLayout(value)
          localStorage.setItem('feed_layout', value)
        }} content={source === 'saved' || historyView ? undefined : f.content} setContent={content => filter({ content })}/>
      </div>
      {source !== 'home' && !historyView && <div className="tools">
        {source === 'saved' && <div className="chips">{chips.map(([key, text]) => <button key={key}
          aria-pressed={f.folder === key} onClick={() => filter({ folder: key })}>{text}</button>)}</div>}
        <div className="filters">
          {source === 'ranking' && <Select label="Период" value={f.period} options={guest ? periods.slice(0, 5) : periods} change={period => filter({ period })}/>}
          {source === 'search' && <Select label="Сортировка" value={f.order} options={orders} change={order => filter({ order })}/>}
          {local && <Select label="Сортировка" value={sort} options={[['Newest', 'Сначала новые'], ['Oldest', 'Сначала старые'], ['Name', 'По названию']]}
            change={v => { setSort(v); localStorage.setItem('bookmark_sort', v) }}/>}
          {guest && local && <button className="text" onClick={() => overlay({ kind: 'login' })}>Войти в pixiv</button>}
        </div>
      </div>}
      {works.length ? <Gallery works={works} layout={layout} ranked={source === 'ranking'}/> :
        isFetching ? <div className="skeletons">{Array.from({ length: 10 }, (_, i) => <div key={i} className="shimmer"/>)}</div> :
        !isError && <div className="empty">
          {local ? <><Bookmark size={36}/><strong>В коллекции пока нет работ</strong><span>Нажмите на значок закладки под иллюстрацией, чтобы сохранить её здесь.</span></>
            : historyView ? <><History size={36}/><strong>Здесь появятся просмотренные работы</strong></>
            : showAge && f.mode === 'r18' && !feed.data?.pages.some(p => p.works.length) ? <>
                <strong>Pixiv не вернул работ 18+</strong>
                <a href="https://www.pixiv.net/settings/viewing" target="_blank" rel="noreferrer">Проверить настройки показа R-18 на pixiv</a>
              </> :
              <strong>Работ не найдено</strong>}
          {(local || historyView) && <button className="button primary" onClick={() => navigate('home')}>Перейти в ленту</button>}
        </div>}
      <div className="more" ref={sentinel}>
        {isError ? <Failure error={feed.error} retry={() => feed.isFetchNextPageError ? void fetchNextPage() : void feed.refetch()}/> :
          isFetching ? <LoaderCircle className="spin"/> : hasNextPage && <button className="button" onClick={() => fetchNextPage()}>Загрузить ещё</button>}
      </div>
      {top && <button className="icon top" aria-label="Наверх" onClick={() => window.scrollTo({ top: 0, behavior: 'smooth' })}><ArrowUp/></button>}
    </main>
  </>
}
