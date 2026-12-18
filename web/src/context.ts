import { createContext, useContext } from 'react'
import type { Pixiv } from './api'
import type { Bookmark, Work } from './model'
import type { Library } from './storage'

export type Overlay =
  | { kind: 'login' | 'settings' }
  | { kind: 'folders' | 'remote'; work: Work }
  | { kind: 'download'; work: Work; index: number }

export type Layout = 'Masonry' | 'Grid' | 'Feed'
export type Theme = 'Dark' | 'Light' | 'System'
export type State = {
  api: Pixiv
  theme: Theme
  setTheme: (theme: Theme) => void
  library: Library
  updateLibrary: (library: Library) => void
  overlay: (overlay: Overlay | null) => void
  notify: (message: string) => void
  open: (id: string, index?: number) => void
  search: (tag: string) => void
  bookmark: (work: Work) => Bookmark | null | undefined
  pending: (id: string) => boolean
  heart: (work: Work, hidden?: boolean, tags?: string[]) => Promise<void>
  remove: (work: Work) => Promise<void>
  like: (work: Work) => void
  liked: (id: string) => boolean
  remember: (work: Work) => void
}

export const AppContext = createContext<State | null>(null)
export function useApp() {
  return useContext(AppContext)!
}
