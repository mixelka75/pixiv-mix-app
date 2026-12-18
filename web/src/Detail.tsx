import { useEffect, useRef, useState, type ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Download, ExternalLink, Eye, Heart, Maximize, Smile, X, ZoomIn, ZoomOut } from 'lucide-react'
import { useApp } from './context'
import { Failure, FolderButton, Gallery, HeartButton, Pager, Picture, useSwipe } from './Gallery'
import { preview } from './model'

export function Dialog({ title, children, close, className = '' }: {
  title: string; children: ReactNode; close: () => void; className?: string
}) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const node = ref.current!
    node.showModal()
    return () => node.close()
  }, [])
  return <dialog ref={ref} className={className} aria-label={title} onCancel={e => { e.preventDefault(); close() }}
    onClick={e => { if (e.target === e.currentTarget) close() }}>
    <section>
      <button className="icon close" onClick={close} aria-label="Закрыть"><X/></button>
      {children}
    </section>
  </dialog>
}

const format = new Intl.NumberFormat('ru', { notation: 'compact' })
function strip(html: string) {
  const clean = html.replace(/<br\s*\/?>/gi, '\n').replace(/<[^>]+>/g, '')
  return clean.replaceAll('&amp;', '&').replaceAll('&quot;', '"').replaceAll('&#39;', "'").replaceAll('&lt;', '<').replaceAll('&gt;', '>')
}

export function DetailView({ id, start, close }: { id: string; start: number; close: () => void }) {
  const app = useApp()
  const { api, remember } = app
  const [page, setPage] = useState(start)
  const [full, setFull] = useState(false)
  const [zoom, setZoom] = useState(false)
  const detail = useQuery({ queryKey: ['work', id], queryFn: ({ signal }) => api.detail(id, signal) })
  const w = detail.data
  const pages = useQuery({
    queryKey: ['pages', id], queryFn: ({ signal }) => api.pages(id, signal), enabled: !!w && w.pageCount > 1,
  })
  const related = useQuery({
    queryKey: ['related', id], queryFn: ({ signal }) => api.related(id, signal), enabled: !!w,
  })
  useEffect(() => { if (w) remember(w) }, [remember, w])
  const count = pages.data?.length || w?.pageCount || 1
  const index = Math.min(page, count - 1)
  const swipe = useSwipe(index, count, setPage)
  useEffect(() => {
    function arrows(e: KeyboardEvent) {
      if (e.defaultPrevented || document.querySelector('dialog:not(.detail):not(.viewer)[open]')) return
      if (e.key === 'ArrowRight') setPage(Math.min(count - 1, index + 1))
      if (e.key === 'ArrowLeft') setPage(Math.max(0, index - 1))
    }
    window.addEventListener('keydown', arrows)
    return () => window.removeEventListener('keydown', arrows)
  }, [count, index])
  const urls = pages.data?.[index]?.urls ?? (!index ? w?.urls : undefined)
  const url = urls?.regular || preview(w?.url || '', index)
  const liked = !!w && (app.liked(id) || w.likeData)
  return <Dialog title={w?.title || 'Иллюстрация'} close={close} className="detail">
    {detail.isError ? <Failure error={detail.error} retry={detail.refetch}/> : !w ? <div className="empty">Загрузка…</div> : <>
      <div className="artwork">
        <div className="stage" {...swipe}>
          <button className="cover" onClick={() => setFull(true)} aria-label="На весь экран">
            <Picture url={url} alt={w.title} eager/>
            <Maximize/>
          </button>
          <Pager count={count} index={index} change={setPage}/>
        </div>
        <div className="info">
          <h2>{w.title || 'Без названия'}</h2>
          <a className="artist" target="_blank" rel="noreferrer" href={`https://www.pixiv.net/users/${w.userId}`}>
            <Picture avatar url={w.profileImageUrl || ''} alt={w.userName}/>
            {w.userName} <ExternalLink size={14}/>
          </a>
          <div className="stats">
            <span title="Просмотры"><Eye/>{format.format(w.viewCount)}</span>
            <span title="Закладки"><Heart/>{format.format(w.bookmarkCount + Number(!!app.bookmark(w)) - Number(!!w.bookmarkData))}</span>
            <span title="Оценки"><Smile/>{format.format(w.likeCount + Number(liked && !w.likeData))}</span>
          </div>
          <div className="row"><HeartButton work={w} label/><FolderButton work={w}/>
            <button className="icon" title="Скачать" aria-label="Скачать" onClick={() => app.overlay({ kind: 'download', work: w, index })}><Download/></button>
          </div>
          <button className="button feedback" disabled={liked || app.pending(id)} onClick={() => app.like(w)}>
            <Smile/>{liked ? 'Вы оценили работу' : 'Нравится'}
          </button>
          <div className="tags">{w.tags.map(tag => <button key={tag} onClick={() => app.search(tag)}>#{tag}</button>)}</div>
          {w.description && <p className="description">{strip(w.description)}</p>}
          <a className="external" href={`https://www.pixiv.net/artworks/${w.id}`} target="_blank" rel="noreferrer">Открыть на pixiv <ExternalLink size={14}/></a>
        </div>
      </div>
      {related.isError ? <Failure error={related.error} retry={related.refetch}/> :
        !!related.data?.length && <div className="related"><h3>Похожие работы</h3><Gallery works={related.data} layout="Masonry"/></div>}
    </>}
    {full && w && <Dialog title="На весь экран" className="viewer" close={() => { setFull(false); setZoom(false) }}>
      <div className={`zoom ${zoom ? 'large' : ''}`} {...(zoom ? {} : swipe)} onClick={() => setZoom(!zoom)}>
        <Picture url={urls?.original || url} fallback={url} alt={w.title} eager/>
      </div>
      <Pager count={count} index={index} change={setPage}/>
      <button className="icon scale" aria-label="Масштаб" onClick={() => setZoom(!zoom)}>{zoom ? <ZoomOut/> : <ZoomIn/>}</button>
    </Dialog>}
  </Dialog>
}
