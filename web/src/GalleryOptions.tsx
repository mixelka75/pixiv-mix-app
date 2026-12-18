import { useEffect, useRef, useState } from 'react'
import { Check, Columns3, GalleryVertical, LayoutGrid, SlidersHorizontal } from 'lucide-react'
import type { Layout } from './context'

const layouts = [
  ['Masonry', 'Мозаика', Columns3], ['Grid', 'Сетка', LayoutGrid], ['Feed', 'По одной', GalleryVertical],
] as const
const types = [['all', 'Все работы'], ['illust', 'Иллюстрации'], ['manga', 'Манга'], ['ugoira', 'Анимация']]

type Options = {
  layout: Layout
  setLayout: (value: Layout) => void
  content?: string
  setContent: (value: string) => void
}

export function GalleryOptions({ layout, setLayout, content, setContent }: Options) {
  const active = content && content !== 'all'
  const [shown, show] = useState(false)
  const root = useRef<HTMLDivElement>(null)
  const trigger = useRef<HTMLButtonElement>(null)
  function close() {
    show(false)
    trigger.current?.focus({ preventScroll: true })
  }
  useEffect(() => {
    if (!shown) return
    function dismiss(event: Event) {
      if (!root.current?.contains(event.target as Node)) show(false)
    }
    function key(event: KeyboardEvent) {
      if (event.key === 'Escape') close()
    }
    document.addEventListener('keydown', key)
    document.addEventListener('pointerdown', dismiss)
    document.addEventListener('focusin', dismiss)
    return () => {
      document.removeEventListener('keydown', key)
      document.removeEventListener('pointerdown', dismiss)
      document.removeEventListener('focusin', dismiss)
    }
  }, [shown])
  return <div className="display-options" ref={root}>
    <button className="options-trigger" ref={trigger} aria-label="Вид ленты и фильтры" aria-expanded={shown}
      title="Вид ленты и фильтры" data-filtered={!!active} onClick={() => show(!shown)}>
      <SlidersHorizontal/><span>{active ? types.find(([key]) => key === content)?.[1] : 'Вид ленты'}</span>
    </button>
    {shown && <div className="options-panel">
      <strong>Вид ленты</strong>
      <div className="layout" role="group" aria-label="Вид ленты">{layouts.map(([value, name, Icon]) =>
        <button key={value} aria-pressed={layout === value} onClick={() => { setLayout(value); close() }}>
          <Icon/>{name}
        </button>)}</div>
      {content && <><strong>Тип работ</strong>
        {types.map(([key, text]) => <button key={key} aria-pressed={content === key}
          onClick={() => { setContent(key); close() }}>{text}{content === key && <Check/>}</button>)}
      </>}
    </div>}
  </div>
}
