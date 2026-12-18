import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import {
  Bookmark, Compass, History, Moon, Search, Settings, Sun, Trophy, UserRound, X,
} from 'lucide-react'
import { useApp } from './context'
import icon from './icon.svg'

export const tabs = [
  ['home', 'Лента', Compass], ['ranking', 'Рейтинг', Trophy], ['saved', 'Закладки', Bookmark], ['history', 'История', History],
] as const

function TagSearch({ tag }: { tag: string }) {
  const { search } = useApp()
  const input = useRef<HTMLInputElement>(null)
  const [query, setQuery] = useState(tag)
  useEffect(() => { setQuery(tag) }, [tag])
  useEffect(() => {
    function focus(e: KeyboardEvent) {
      if (e.key === '/' && !e.metaKey && !e.ctrlKey && !document.querySelector('dialog[open]') && document.activeElement !== input.current) {
        e.preventDefault()
        input.current?.focus()
      }
    }
    window.addEventListener('keydown', focus)
    return () => window.removeEventListener('keydown', focus)
  }, [])
  function submit(value: string) {
    if (!value.trim()) return input.current?.focus()
    search(value.trim().replace(/^#(?=.)/, ''))
    input.current?.blur()
  }
  return <form className="search" role="search" onSubmit={e => { e.preventDefault(); submit(query) }}
    onKeyDown={e => { if (e.key === 'Escape') { setQuery(tag); input.current?.blur() } }}>
    <button aria-label="Найти"><Search/></button>
    <input ref={input} placeholder="Поиск по тегам" aria-label="Поиск по тегам" autoComplete="off" enterKeyHint="search"
      value={query} onChange={e => setQuery(e.target.value)}/>
    {query ? <button type="button" aria-label="Очистить" onClick={() => { setQuery(''); input.current?.focus() }}><X/></button> : <kbd>/</kbd>}
  </form>
}

function useScrollingDown() {
  const [down, setDown] = useState(false)
  useEffect(() => {
    let last = window.scrollY
    function scroll() {
      const current = Math.max(0, window.scrollY)
      if (current > 0 && Math.abs(current - last) < 14) return
      setDown(current > 120 && current > last)
      last = current
    }
    window.addEventListener('scroll', scroll)
    return () => window.removeEventListener('scroll', scroll)
  }, [])
  return down
}

export function Header({ tab, tag, navigate }: { tab: string; tag: string; navigate: (tab: string) => void }) {
  const { api, overlay, theme, setTheme } = useApp()
  const scrollingDown = useScrollingDown()
  const [systemDark, setSystemDark] = useState(() => matchMedia('(prefers-color-scheme: dark)').matches)
  const dark = theme === 'Dark' || (theme === 'System' && systemDark)
  useEffect(() => {
    const preference = matchMedia('(prefers-color-scheme: dark)')
    const update = () => setSystemDark(preference.matches)
    preference.addEventListener('change', update)
    return () => preference.removeEventListener('change', update)
  }, [])
  useLayoutEffect(() => {
    document.documentElement.dataset.theme = dark ? 'Dark' : 'Light'
    document.querySelector('meta[name=theme-color]')?.setAttribute('content', dark ? '#101113' : '#fff')
  }, [dark])
  const toggleLabel = dark ? 'Включить светлую тему' : 'Включить тёмную тему'
  return <>
    <header data-scrolling-down={scrollingDown}>
      <button className="logo" aria-label="PixMix" onClick={() => navigate('home')}><img src={icon} alt=""/><span>PixMix</span></button>
      <TagSearch tag={tag}/>
      <div className="utility">
        <button className="icon theme" aria-label={toggleLabel} title={toggleLabel} onClick={() => setTheme(dark ? 'Light' : 'Dark')}>
          {dark ? <Sun/> : <Moon/>}
        </button>
        <button className="icon gear" aria-label="Настройки" title="Настройки" onClick={() => overlay({ kind: 'settings' })}><Settings/></button>
        <button className={api.user ? 'account icon' : 'login button primary'} onClick={() => overlay({ kind: 'login' })} aria-label={api.user ? 'Аккаунт' : 'Войти'}>
          <UserRound/>{!api.user && 'Войти'}
        </button>
      </div>
    </header>
    <aside className="sidebar">
      <nav aria-label="Разделы">{tabs.map(([key, title, Icon]) =>
        <button key={key} aria-label={title} aria-current={tab === key ? 'page' : undefined} onClick={() => navigate(key)}>
          <Icon/>{title}
        </button>)}
      </nav>
    </aside>
  </>
}
