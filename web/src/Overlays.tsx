import { useEffect, useRef, useState } from 'react'
import { Check, Download, ExternalLink, FolderPlus, LoaderCircle, LogOut, Plus } from 'lucide-react'
import { localProxy, Pixiv } from './api'
import { type Overlay, type Theme, useApp } from './context'
import { Dialog } from './Detail'
import { preview, type Work } from './model'
import { assign, defaults, parseSession, proxyBase, saveProxy, setSession } from './storage'

function useOperation() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function run(task: () => void | Promise<void>) {
    if (busy) return
    setBusy(true)
    setError('')
    try { await task() }
    catch (e) { setError(e instanceof Error ? e.message : 'Не удалось сохранить изменения.') }
    finally { setBusy(false) }
  }
  return { busy, run, status: error && <p role="alert" className="error">{error}</p> }
}

function Settings({ login }: { login: boolean }) {
  const { api, overlay, setTheme, theme } = useApp()
  const [base, setBase] = useState(api.config.base)
  const [key, setKey] = useState(api.config.token)
  const [value, setValue] = useState('')
  const op = useOperation()
  const verifying = useRef<Pixiv | null>(null)
  useEffect(() => () => verifying.current?.close(), [])
  const destination = api.config.base || (localProxy ? 'локальный сервер PixMix' : '')
  function logout() {
    api.close()
    setSession('')
    location.replace(location.pathname)
  }
  if (login) return <>
    <div>
      <h2>{api.user ? 'Аккаунт pixiv' : 'Ваша лента pixiv'}</h2>
      {api.user ? <p>Вы вошли как <b>#{api.user}</b></p> :
        <p>Войдите, чтобы видеть рекомендации Discovery, оценивать работы и сохранять закладки.</p>}
    </div>
    <form onSubmit={e => {
      e.preventDefault()
      void op.run(async () => {
        const session = parseSession(value)
        const client = new Pixiv({ ...api.config, session })
        verifying.current = client
        await client.verify()
        api.close()
        setSession(session)
        location.reload()
      })
    }}>
      <label>PHPSESSID<input type="password" autoComplete="off" placeholder="12345678_…" required value={value} onChange={e => setValue(e.target.value)}/></label>
      <details>
        <summary>Где найти PHPSESSID?</summary>
        <p>Войдите на <a target="_blank" rel="noreferrer" href="https://www.pixiv.net/">pixiv.net <ExternalLink size={14}/></a>.
          В инструментах разработчика браузера откройте Cookies для www.pixiv.net и скопируйте значение PHPSESSID.</p>
      </details>
      <p className="hint">{destination ? `Сессия сохранится в этом браузере и будет передаваться через ${destination}. Используйте только доверенный прокси.` : 'Сначала настройте подключение к pixiv.'}</p>
      {op.status}
      <button className="button primary" disabled={!destination || op.busy}>{op.busy && <LoaderCircle className="spin"/>}{api.user ? 'Обновить сессию' : 'Войти'}</button>
      {api.user && <button className="button danger" type="button" onClick={logout}><LogOut/>Выйти из аккаунта</button>}
      <button className="text" type="button" onClick={() => overlay({ kind: 'settings' })}>Настройки подключения</button>
    </form>
  </>
  return <>
    <h2>Настройки</h2>
    <label>Тема<select value={theme} onChange={e => setTheme(e.target.value as Theme)}>
      <option value="Dark">Тёмная</option><option value="Light">Светлая</option><option value="System">Как в системе</option>
    </select></label>
    <form onSubmit={e => {
      e.preventDefault()
      void op.run(() => {
        const address = proxyBase(base)
        if (!address && !localProxy) throw new Error('Для подключения нужен прокси.')
        saveProxy(address, key.trim())
        api.close()
        location.reload()
      })
    }}>
      <label>Адрес прокси<input value={base} placeholder={localProxy ? 'Локальный сервер PixMix' : 'https://proxy.example.com'} onChange={e => { setBase(e.target.value); setKey('') }}/></label>
      <label>Токен прокси<input value={key} type="password" autoComplete="off" onChange={e => setKey(e.target.value)}/></label>
      <p className="hint">Прокси получает доступ к сессии pixiv. При смене адреса потребуется войти заново.</p>
      {op.status}
      <button className="button primary">Сохранить</button>
      <button type="button" className="text" onClick={() => { setBase(defaults.base); setKey(defaults.token) }}>Вернуть исходные настройки</button>
    </form>
  </>
}

function Remote({ work }: { work: Work }) {
  const app = useApp()
  const bookmark = app.bookmark(work)
  const op = useOperation()
  return <>
    <h2>Закладка pixiv</h2>
    <p>{bookmark?.private ? 'Приватная' : 'Публичная'} закладка. Удаление на pixiv сохранит работу в ваших локальных коллекциях.</p>
    {op.status}
    <button className="button" onClick={() => app.overlay({ kind: 'folders', work })}><FolderPlus/>В коллекцию</button>
    <button className="button danger" disabled={op.busy} onClick={() => op.run(() => app.remove(work))}>Удалить из закладок pixiv</button>
  </>
}

function Folders({ work }: { work: Work }) {
  const app = useApp()
  const [folders, setFolders] = useState(app.library.folders)
  const [selected, setSelected] = useState(app.library.items[work.id] ?? [])
  const [name, setName] = useState('')
  const [sync, setSync] = useState(false)
  const [hidden, setHidden] = useState(false)
  const op = useOperation()
  function add() {
    const next = [...folders]
    const ids = new Set(selected)
    if (name.trim()) {
      const match = next.find(f => f.name.toLowerCase() === name.trim().toLowerCase())
      const folder = match || { id: crypto.randomUUID(), name: name.trim() }
      if (!match) next.push(folder)
      ids.add(folder.id)
      setFolders(next)
      setSelected([...ids])
      setName('')
    }
    return { next, ids: [...ids] }
  }
  return <>
    <h2>В коллекцию</h2>
    <p className="hint">Коллекции сохраняются в этом браузере.</p>
    <div className="options">{folders.map(f => <label key={f.id}>
      <input type="checkbox" checked={selected.includes(f.id)} onChange={e => setSelected(e.target.checked ? [...selected, f.id] : selected.filter(id => id !== f.id))}/>{f.name}
    </label>)}</div>
    <form className="row" onSubmit={e => { e.preventDefault(); add() }}>
      <input value={name} onChange={e => setName(e.target.value)} placeholder="Новая коллекция" aria-label="Новая коллекция" maxLength={60}/>
      <button className="icon" aria-label="Создать" disabled={!name.trim()}><Plus/></button>
    </form>
    {!!app.api.user && !app.bookmark(work) && <div className="options">
      <label><input type="checkbox" checked={sync} onChange={e => setSync(e.target.checked)}/>Также в закладки pixiv</label>
      {sync && <>
        <label><input type="checkbox" checked={hidden} onChange={e => setHidden(e.target.checked)}/>Приватная закладка</label>
        <small>Названия коллекций станут тегами новой закладки на pixiv.</small>
      </>}
    </div>}
    {op.status}
    <button className="button primary" disabled={op.busy || (!sync && !selected.length && !name.trim() && !app.library.items[work.id])}
      onClick={() => op.run(async () => {
        const { next, ids } = add()
        app.updateLibrary(assign(app.library, work, next, ids))
        if (sync) await app.heart(work, hidden, next.filter(f => ids.includes(f.id)).map(f => f.name))
        app.notify('Коллекции обновлены')
        app.overlay(null)
      })}><Check/>Сохранить</button>
  </>
}

function DownloadForm({ work, index }: { work: Work; index: number }) {
  const { api, overlay } = useApp()
  const [quality, setQuality] = useState('original')
  const [all, setAll] = useState(false)
  const [current, setCurrent] = useState(0)
  const [abort] = useState(() => new AbortController())
  const op = useOperation()
  useEffect(() => () => abort.abort(), [abort])
  async function download() {
    const pages = await api.pages(work.id, abort.signal)
    const files: Record<string, Uint8Array> = {}
    if (!pages.length || (!all && !pages[index])) throw new Error('Нет доступных страниц.')
    const link = document.createElement('a')
    for (const [i, page] of pages.entries()) {
      if (!all && i !== index) continue
      setCurrent(i + 1)
      const url = quality === 'square' ? preview(work.url, i).replace('/img-master/', '/c/360x360_70/img-master/')
        : quality === 'original' ? page.urls.original : page.urls.regular
      const blob = await api.image(url, abort.signal)
      const name = `${work.id}_p${i}.${blob.type.split('/')[1].replace('jpeg', 'jpg')}`
      if (all) files[name] = new Uint8Array(await blob.arrayBuffer())
      else {
        link.href = URL.createObjectURL(blob)
        link.download = name
      }
    }
    if (all) {
      const { zipSync } = await import('fflate')
      abort.signal.throwIfAborted()
      link.href = URL.createObjectURL(new Blob([new Uint8Array(zipSync(files, { level: 0 }))], { type: 'application/zip' }))
      link.download = `${work.id}.zip`
    }
    link.click()
    window.setTimeout(() => URL.revokeObjectURL(link.href), 60000)
    overlay(null)
  }
  return <>
    <h2>Скачать работу</h2>
    <label>Качество<select disabled={op.busy} value={quality} onChange={e => setQuality(e.target.value)}>
      <option value="original">Оригинал</option><option value="regular">До 1200 px</option><option value="square">Миниатюра 360 px</option>
    </select></label>
    {work.pageCount > 1 && <label>Страницы<select value={all ? 'all' : 'one'} disabled={op.busy} onChange={e => setAll(e.target.value === 'all')}>
      <option value="one">Текущая ({index + 1})</option><option value="all">Все ({work.pageCount}) в ZIP</option>
    </select></label>}
    {op.status}
    <button className="button primary" disabled={op.busy} onClick={() => op.run(download)}><Download/>{op.busy ? all ? `${current} / ${work.pageCount}` : 'Загрузка…' : 'Скачать'}</button>
  </>
}

export function Overlays({ value }: { value: Overlay }) {
  const { overlay } = useApp()
  return <Dialog title="PixMix" close={() => overlay(null)} className="sheet">
    {value.kind === 'folders' ? <Folders work={value.work}/> : value.kind === 'download' ?
      <DownloadForm work={value.work} index={value.index}/> : value.kind === 'remote' ?
        <Remote work={value.work}/> : <Settings login={value.kind === 'login'}/>}
  </Dialog>
}
