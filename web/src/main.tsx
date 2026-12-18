import { useCallback, useEffect, useRef, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import '@fontsource-variable/manrope'
import './styles.css'
import { Pixiv } from './api'
import { AppContext, type Overlay, type State, type Theme } from './context'
import { type Bookmark, type Work } from './model'
import { loadConfig, loadLibrary, raw, read, saveLibrary, snapshot } from './storage'
import { Browse } from './Browse'
import { DetailView } from './Detail'
import { Overlays } from './Overlays'

const api = new Pixiv(loadConfig())
const client = new QueryClient({
  defaultOptions: { queries: { staleTime: 180_000, retry: false, refetchOnWindowFocus: false } },
})
const historyKey = 'pixmix.history.' + (api.user || 'guest')
const likeKey = 'pixmix.likes.' + api.user
const heartKey = 'pixmix.bookmarks.' + api.user

function route() {
  const values = new URLSearchParams(location.hash.slice(1))
  const id = values.get('work') ?? ''
  return {
    id: /^\d+$/.test(id) ? id : '',
    page: Math.max(0, parseInt(values.get('page') || '0', 10) || 0),
    tag: values.get('tag') ?? '', tab: values.get('tab') ?? 'home',
  }
}

function App() {
  const [where, setWhere] = useState(route)
  const [modal, overlay] = useState<Overlay | null>(null)
  const [theme, changeTheme] = useState<Theme>(() => (raw('theme_mode') || 'Dark') as Theme)
  const [library, setLibrary] = useState(loadLibrary)
  const [recent, setRecent] = useState(() => read<Work[]>(historyKey, []))
  const [message, show] = useState('')
  const timer = useRef(0)
  const [pending, setPending] = useState<string[]>([])
  const locks = useRef(new Set<string>())
  const [likes, setLikes] = useState<string[]>(() => {
    const owner = raw('pixmix_secure.user_id')
    const migrated = owner && owner === api.user ? read('local_likes_v1', { ids: [] }).ids : []
    return read(likeKey, migrated ?? [])
  })
  const [hearts, setHearts] = useState<Record<string, Bookmark | null>>({})
  const [known, setKnown] = useState<Record<string, Bookmark>>(() => read(heartKey, {}))

  useEffect(() => {
    const update = () => { overlay(null); setWhere(route()) }
    const syncSession = (event: StorageEvent) => {
      if (!event.key || ['pixmix_secure.phpsessid', 'proxy_base_url', 'proxy_token'].includes(event.key)) {
        api.close()
        location.reload()
      }
    }
    window.addEventListener('storage', syncSession)
    window.addEventListener('hashchange', update)
    return () => {
      window.removeEventListener('storage', syncSession)
      window.removeEventListener('hashchange', update)
    }
  }, [])

  const notify = useCallback((message: string) => {
    window.clearTimeout(timer.current)
    show(message)
    timer.current = window.setTimeout(() => show(''), 3500)
  }, [])
  const store = useCallback((key: string, value: unknown) => {
    try { localStorage.setItem(key, JSON.stringify(value)) }
    catch { notify('Недостаточно места в браузере для сохранения.') }
  }, [notify])
  const remember = useCallback((work: Work) => {
    setRecent(prev => [snapshot(work), ...prev.filter(w => w.id !== work.id)].slice(0, 100))
    if (work.bookmarkData) setKnown(prev => ({ ...prev, [work.id]: work.bookmarkData! }))
    if ('likeData' in work && work.likeData) setLikes(prev => prev.includes(work.id) ? prev : [...prev, work.id])
  }, [])
  useEffect(() => { store(historyKey, recent) }, [store, recent])
  useEffect(() => { if (api.user) store(likeKey, likes) }, [store, likes])
  useEffect(() => { if (api.user) store(heartKey, known) }, [store, known])

  function navigate(tab: string, tag = '') {
    const params = new URLSearchParams({ tab })
    if (tag) params.set('tag', tag)
    if (where.tab === tab && where.tag === tag) window.scrollTo(0, 0)
    location.hash = params.toString()
  }
  function closeWork() {
    if (history.state?.pixmix) history.back()
    else {
      history.replaceState(null, '', '#' + new URLSearchParams({ tab: where.tab, tag: where.tag }))
      setWhere(route())
    }
  }

  async function mutate(work: Work, action: () => Promise<void>, propagate = false) {
    if (!api.user) { overlay({ kind: 'login' }); return }
    if (locks.current.has(work.id)) return
    locks.current.add(work.id)
    setPending([...locks.current])
    try { await action() }
    catch (e) {
      if (propagate) throw e
      notify(e instanceof Error ? e.message : 'Не удалось сохранить изменения.')
    } finally {
      locks.current.delete(work.id)
      setPending([...locks.current])
    }
  }

  function record(id: string, bookmark: Bookmark | null) {
    setHearts(prev => ({ ...prev, [id]: bookmark }))
    setKnown(prev => {
      const next = { ...prev }
      if (bookmark) next[id] = bookmark
      else delete next[id]
      return next
    })
    void client.invalidateQueries({ queryKey: ['feed', 'saved'] })
    void client.invalidateQueries({ queryKey: ['work', id], refetchType: 'none' })
  }

  const app: State = {
    api, library, theme, overlay, notify, remember,
    setTheme(next) { changeTheme(next); localStorage.setItem('theme_mode', next) },
    updateLibrary(next) { saveLibrary(next); setLibrary(next) },
    open(id, index = 0) {
      const params = new URLSearchParams(location.hash.slice(1))
      params.set('work', id)
      params.set('page', String(index))
      history.pushState({ pixmix: true }, '', '#' + params)
      setWhere(route())
    },
    search(tag) { if (tag.trim()) navigate('search', tag.trim()) },
    pending: id => pending.includes(id),
    liked: id => likes.includes(id),
    bookmark(work) {
      if (!api.user) return null
      if (work.id in hearts) return hearts[work.id]
      return work.bookmarkData === undefined ? known[work.id] : work.bookmarkData
    },
    heart(work, hidden = false, tags) {
      return mutate(work, async () => {
        // Ranking and local snapshots have no bookmark metadata. Never
        // overwrite an existing private bookmark just to fill the heart.
        const existing = work.bookmarkData === undefined
          ? (await api.detail(work.id)).bookmarkData : app.bookmark(work)
        const result = existing || await api.bookmark(work.id, hidden, tags)
        record(work.id, result)
        notify(existing ? 'Уже в закладках pixiv' : 'Добавлено в закладки pixiv')
      }, !!tags)
    },
    remove(work) {
      return mutate(work, async () => {
        const previous = app.bookmark(work)
        if (!previous) return
        await api.remove(previous)
        record(work.id, null)
        overlay(null)
        notify('Закладка удалена с pixiv')
      }, true)
    },
    like(work) {
      if (app.liked(work.id)) return
      void mutate(work, async () => {
        await api.like(work.id)
        setLikes(prev => [...prev, work.id])
        notify('Оценка отправлена')
      })
    },
  }
  useEffect(() => {
    document.documentElement.dataset.theme = theme
    document.documentElement.querySelector('meta[name=theme-color]')?.setAttribute('content', theme === 'Light' ? '#fff' : '#111214')
  }, [theme])
  return <AppContext.Provider value={app}>
    <Browse tab={where.tab} tag={where.tag} navigate={navigate} recent={recent} clear={() => setRecent([])}/>
    {where.id && <DetailView key={where.id} id={where.id} start={where.page} close={closeWork}/>}
    {modal && <Overlays key={modal.kind} value={modal}/>}
    {message && <div className="toast" role="status" ref={el => { el?.showPopover?.() }} popover="manual">{message}</div>}
  </AppContext.Provider>
}

createRoot(document.getElementById('root')!).render(<QueryClientProvider client={client}><App/></QueryClientProvider>)
