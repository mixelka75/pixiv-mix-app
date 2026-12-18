import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { useInfiniteQuery, useQueryClient } from '@tanstack/react-query'
import {
  ArrowUp, Bookmark, ChevronDown, Columns3, Compass, GalleryVertical, History, LayoutGrid,
  LoaderCircle, LogIn, RefreshCw, Search, Settings, Trash2, Trophy, UserRound, X,
} from 'lucide-react'
import { type Layout, useApp } from './context'
import { Failure, Gallery, useVisible } from './Gallery'
import { initialFilter, modes, orders, periods, unique, type Cursor, type Filter, type Source, type Work } from './model'
import { deleteFolder, raw } from './storage'
import icon from './icon.svg'

const tabs = [
  ['home', 'Лента', Compass], ['ranking', 'Рейтинг', Trophy], ['saved', 'Закладки', Bookmark], ['history', 'История', History],
] as const
const layouts = [['Masonry', 'Мозаика', Columns3], ['Grid', 'Сетка', LayoutGrid], ['Feed', 'Лента по одной', GalleryVertical]] as const
const types = [['all', 'Все работы'], ['illust', 'Иллюстрации'], ['manga', 'Манга'], ['ugoira', 'Анимация']]
const names = { home: 'Для вас', ranking: 'Рейтинг', saved: 'Закладки', history: 'История', search: 'Поиск' }

function Header({ tab, tag, navigate }: { tab: string; tag: string; navigate: (tab: string) => void }) {
  const { api, overlay, search } = useApp()
  const input = useRef<HTMLInputElement>(null)
  const [query, setQuery] = useState(tag)
  useEffect(() => { setQuery(tag) }, [tag])
  useEffect(() => {
    function focus(e: KeyboardEvent) {
      if (e.key === '/' && !document.querySelector('dialog[open]') && document.activeElement !== input.current) {
        e.preventDefault()
        input.current?.focus()
      }
    }
    window.addEventListener('keydown', focus)
    return () => window.removeEventListener('keydown', focus)
  }, [])
  return <header><div className="wrap header-inner">
    <button className="logo" onClick={() => navigate('home')}><img src={icon} alt=""/>Pix<span>Mix</span></button>
    <nav>{tabs.map(([key, title, Icon]) =>
      <button key={key} aria-current={tab === key ? 'page' : undefined} onClick={() => navigate(key)}><Icon/>{title}</button>)}
    </nav>
    <form className="search" role="search" onSubmit={e => { e.preventDefault(); search(query); input.current?.blur() }}>
      <button aria-label="Найти"><Search/></button>
      <input ref={input} placeholder="Поиск по тегам" aria-label="Поиск по тегам" value={query} onChange={e => setQuery(e.target.value)}/>
      {query ? <button type="button" aria-label="Очистить" onClick={() => { setQuery(''); input.current?.focus() }}><X/></button> : <kbd>/</kbd>}
    </form>
    <button className="icon gear" aria-label="Настройки" onClick={() => overlay({ kind: 'settings' })}><Settings/></button>
    <button className={api.user ? 'account icon' : 'login button primary'} onClick={() => overlay({ kind: 'login' })} aria-label={api.user ? 'Аккаунт' : 'Войти'}>
      {api.user ? <UserRound/> : <><LogIn/>Войти</>}
    </button>
  </div></header>
}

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
  const [sentinel, visible] = useVisible<HTMLDivElement>(600)
  const { hasNextPage, fetchNextPage, isFetching, isError } = feed
  // Discovery cannot filter by type on the server. If a batch has no
  // matches, wait for explicit input instead of requesting pages forever.
  const typeMatches = (w: Work) => ['illust', 'manga', 'ugoira'][w.illustType] === f.content
  const autoLoad = !personalized || f.content === 'all' || !!feed.data?.pages.at(-1)?.works.some(typeMatches)
  useEffect(() => {
    if (autoLoad && visible && hasNextPage && !isFetching && !isError && !document.querySelector('dialog[open]')) void fetchNextPage()
  }, [autoLoad, visible, hasNextPage, isFetching, isError, fetchNextPage])
  useEffect(() => {
    const scroll = () => setTop(window.scrollY > 800)
    window.addEventListener('scroll', scroll)
    return () => window.removeEventListener('scroll', scroll)
  }, [])
  const title = source === 'search' ? '#' + tag : guest && source === 'home' ? 'Популярное сегодня' : names[source]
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
  const chips = source === 'saved' ? [
    ['local', 'Коллекции'], ...(!guest ? [['public', 'На pixiv'], ['private', 'Приватные']] : []),
    ...library.folders.map(v => [v.id, v.name]),
  ] : types
  const showAge = source === 'home' || source === 'search'
  return <>
    <Header tab={source} tag={tag} navigate={navigate}/>
    <main className="wrap">
      <div className="heading">
        <h1>{title}</h1>
        {!historyView && !local && <button className="icon refresh" title="Обновить" aria-label="Обновить" disabled={isFetching}
          onClick={() => client.resetQueries({ queryKey: key })}><RefreshCw className={isFetching ? 'spin' : ''}/></button>}
        {historyView && !!recent.length && <button className="icon" aria-label="Очистить историю" onClick={() => { if (confirm('Очистить историю просмотра?')) clear() }}><Trash2/></button>}
        {folder && <button className="icon" aria-label="Удалить коллекцию" onClick={() => {
          if (!confirm(`Удалить коллекцию «${folder.name}»? Закладки на pixiv останутся.`)) return
          try { updateLibrary(deleteFolder(library, f.folder)); filter({ folder: 'local' }) }
          catch { notify('Не удалось удалить коллекцию.') }
        }}><Trash2/></button>}
        <div className="spacer"/>
        <div className="layout">{layouts.map(([value, name, Icon]) =>
          <button key={value} className="icon" title={name} aria-label={name} aria-pressed={layout === value}
            onClick={() => { setLayout(value); localStorage.setItem('feed_layout', value) }}><Icon/></button>)}</div>
      </div>
      {!historyView && <div className="tools">
        <div className="chips">{chips.map(([key, text]) => <button key={key} aria-pressed={(source === 'saved' ? f.folder : f.content) === key}
          onClick={() => filter(source === 'saved' ? { folder: key } : { content: key })}>{text}</button>)}</div>
        <div className="filters">
          {source === 'ranking' && <Select label="Период" value={f.period} options={guest ? periods.slice(0, 5) : periods} change={period => filter({ period })}/>}
          {source === 'search' && <Select label="Сортировка" value={f.order} options={orders} change={order => filter({ order })}/>}
          {showAge && (guest
            ? <button className="text" onClick={() => overlay({ kind: 'login' })}>Войти для доступа к фильтру 18+</button>
            : <div className="age-filter" role="group" aria-label="Возраст">
                {modes.map(([mode, label]) => <button key={mode} aria-pressed={mode === f.mode}
                  onClick={() => filter({ mode })}>{label}</button>)}
              </div>)}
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
