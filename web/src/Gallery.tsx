import { useEffect, useRef, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Bookmark, ChevronLeft, ChevronRight, Download, Heart, ImageOff, Layers, LoaderCircle, LockKeyhole, RefreshCw } from 'lucide-react'
import { type Layout, useApp } from './context'
import { preview, type Work } from './model'

function useVisible<T extends HTMLElement>(distance: number) {
  const ref = useRef<T>(null)
  const [visible, setVisible] = useState(false)
  useEffect(() => {
    const observer = new IntersectionObserver(([entry]) => setVisible(entry.isIntersecting), { rootMargin: `${distance}px` })
    if (ref.current) observer.observe(ref.current)
    return () => observer.disconnect()
  }, [distance])
  return [ref, visible] as const
}

type PictureProps = {
  url: string; alt?: string; fallback?: string; eager?: boolean; avatar?: boolean
}

export function Picture(props: PictureProps) {
  const [ref, visible] = useVisible<HTMLSpanElement>(props.avatar ? 50 : 400)
  return <span ref={ref} className={props.avatar ? 'avatar' : 'picture'}>
    {(props.eager || visible) && <VisibleImage key={props.url} {...props}/>}
  </span>
}

// Unmount the query observer for distant cards. A permanently mounted, disabled
// query would pin every blob from a long scroll in the in-memory cache.
function VisibleImage({ url, alt = '', fallback, avatar }: PictureProps) {
  const { api } = useApp()
  const image = useQuery({
    queryKey: ['image', url, fallback],
    enabled: !!url, staleTime: Infinity, gcTime: 45_000,
    queryFn: async ({ signal }) => {
      try { return await api.image(url, signal) }
      catch (error) {
        if (signal.aborted || !fallback || fallback === url) throw error
        return api.image(fallback, signal)
      }
    },
  })
  const [src, setSrc] = useState('')
  useEffect(() => {
    if (!image.data) return
    const value = URL.createObjectURL(image.data)
    setSrc(value)
    return () => URL.revokeObjectURL(value)
  }, [image.data])
  if (src) return <img src={src} alt={alt} decoding="async" draggable={false}/>
  if (avatar) return alt.slice(0, 1)
  if (image.isError || !url) return <ImageOff aria-label="Изображение недоступно"/>
  return <span className="shimmer"/>
}

export function HeartButton({ work, label = false }: { work: Work; label?: boolean }) {
  const app = useApp()
  const bookmark = app.bookmark(work)
  const pending = app.pending(work.id)
  const title = bookmark ? 'Изменить закладку pixiv' : 'Добавить в публичные закладки pixiv'
  return <button aria-pressed={!!bookmark} aria-label={title} title={title} disabled={pending}
    className={`heart ${label ? 'button' : 'icon'} ${bookmark ? 'marked' : ''}`}
    onClick={() => bookmark ? app.overlay({ kind: 'remote', work }) : void app.heart(work)}>
    {pending ? <LoaderCircle className="spin"/> : <Heart fill={bookmark ? 'currentColor' : 'none'}/>}
    {label && (bookmark ? 'В закладках' : 'В закладки')}
    {bookmark?.private && <LockKeyhole size={12}/>}
  </button>
}

export function FolderButton({ work }: { work: Work }) {
  const app = useApp()
  const saved = !!app.library.items[work.id]?.length
  return <button className={`icon folder ${saved ? 'selected' : ''}`} title="В коллекцию" aria-label="В коллекцию"
    onClick={() => app.overlay({ kind: 'folders', work })}><Bookmark fill={saved ? 'currentColor' : 'none'}/></button>
}

export function useSwipe(index: number, count: number, change: (index: number) => void) {
  const start = useRef<{ x: number; y: number } | null>(null)
  return {
    onTouchStart(e: React.TouchEvent) {
      const t = e.touches[0]
      start.current = e.touches.length === 1 ? { x: t.clientX, y: t.clientY } : null
    },
    onTouchEnd(e: React.TouchEvent) {
      if (!start.current) return
      const x = e.changedTouches[0].clientX - start.current.x
      const y = e.changedTouches[0].clientY - start.current.y
      start.current = null
      if (Math.abs(x) > 50 && Math.abs(x) > Math.abs(y) * 1.5) {
        change(Math.max(0, Math.min(count - 1, index + (x < 0 ? 1 : -1))))
      }
    },
  }
}

export function Pager({ index, count, change }: { index: number; count: number; change: (i: number) => void }) {
  if (count < 2) return null
  return <>
    <span className="pages"><Layers/>{index ? `${index + 1} / ${count}` : count}</span>
    {index > 0 && <button className="icon prev" aria-label="Предыдущая страница" onClick={() => change(index - 1)}><ChevronLeft/></button>}
    {index < count - 1 && <button className="icon next" aria-label="Следующая страница" onClick={() => change(index + 1)}><ChevronRight/></button>}
  </>
}

function ratio(w: Work, layout: Layout) {
  if (layout === 'Grid') return 1
  const aspect = w.width && w.height ? w.width / w.height : 1
  return layout === 'Feed' ? Math.max(.45, aspect) : Math.max(.62, Math.min(1.75, aspect))
}

function Card({ work, layout, ranked }: { work: Work; layout: Layout; ranked: boolean }) {
  const [index, setIndex] = useState(0)
  const { open, overlay } = useApp()
  const swipe = useSwipe(index, work.pageCount, setIndex)
  if (work.isMasked) return <article>
    <div className="media masked" style={{ aspectRatio: 1 }}><LockKeyhole/>Скрыто на pixiv<HeartButton work={work}/></div>
  </article>
  const title = work.title || 'Без названия'
  const original = preview(work.url, index)
  const useThumb = !index && layout !== 'Feed' && work.url.includes('/c/480x960/')
  const src = useThumb ? work.url : original
  return <article>
    <div className="media" style={{ aspectRatio: ratio(work, layout) }} {...swipe}>
      <button className="cover" onClick={() => open(work.id, index)} aria-label={title}>
        <Picture url={src} alt={title} fallback={index ? undefined : useThumb ? original : work.url}/>
      </button>
      {(ranked || work.xRestrict > 0) && <div className="badges">
        {ranked && <span className="rank">#{work.rank}</span>}
        {work.xRestrict > 0 && <span className="age">18+</span>}
      </div>}
      <Pager index={index} count={work.pageCount} change={setIndex}/>
      <button className="icon save-file" aria-label="Скачать" title="Скачать" onClick={() => overlay({ kind: 'download', work, index })}><Download/></button>
      <HeartButton work={work}/>
    </div>
    <div className="caption">
      <button className="credit" onClick={() => open(work.id, index)}>
        <Picture avatar url={work.profileImageUrl || ''} alt={work.userName}/>
        <span><b>{title}</b><small>{work.userName}</small></span>
      </button>
      <FolderButton work={work}/>
    </div>
  </article>
}

// Distribute by measured column height, keeping earlier cards in place on append.
// The API's aspect ratios reserve space before offscreen images are requested.
export function Gallery({ works, layout, ranked = false }: { works: Work[]; layout: Layout; ranked?: boolean }) {
  const ref = useRef<HTMLDivElement>(null)
  const [width, setWidth] = useState(window.innerWidth - 80)
  useEffect(() => {
    const observer = new ResizeObserver(([entry]) => setWidth(entry.contentRect.width))
    observer.observe(ref.current!)
    return () => observer.disconnect()
  }, [])
  const count = layout === 'Feed' ? 1 : Math.max(2, Math.min(7, Math.floor((width + 30) / 255)))
  const gap = width < 600 ? 12 : 20
  const column = (width - (count - 1) * gap) / count
  const cells = Array.from({ length: count }, () => ({ height: 0, works: [] as Work[] }))
  for (const work of works) {
    const cell = cells.reduce((a, b) => a.height <= b.height ? a : b)
    cell.works.push(work)
    cell.height += column / ratio(work, layout) + 52 + gap
  }
  return <div ref={ref} className={`gallery ${layout}`} style={{ gap }}>
    {cells.map((cell, i) => <div className="column" key={i} style={{ gap }}>
      {cell.works.map(work => <Card key={work.id} work={work} layout={layout} ranked={ranked}/>)}
    </div>)}
  </div>
}

export function Failure({ error, retry }: { error: Error; retry: () => void }) {
  const { overlay } = useApp()
  return <div className="empty" role="alert">
    <ImageOff size={32}/><strong>{error.message}</strong>
    <div className="row"><button className="button" onClick={retry}><RefreshCw/>Повторить</button>
    <button className="button" onClick={() => overlay({ kind: 'settings' })}>Настройки</button></div>
  </div>
}
