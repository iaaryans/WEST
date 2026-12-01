import { useEffect } from 'react'
import { Navigate, Route, HashRouter as Router, Routes, useLocation } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { HomePage } from '@/pages/Home'
import { SearchPage } from '@/pages/Search'
import { MoodspacePage } from '@/pages/Moodspace'
import { WatchPage } from '@/pages/Watch'
import { BrowsePage } from '@/pages/Browse'
import { LibraryPage } from '@/pages/Library'
import { StatsPage } from '@/pages/Stats'
import { SettingsPage } from '@/pages/Settings'
import { usePlayer } from '@/store/player'
import { useSettings } from '@/store/settings'

/** Global keyboard shortcuts (skipped while typing in inputs):
 *  Space / K — play-pause • J / L or ← / → — prev-next
 *  ↑ / ↓ — volume • F — full-screen player • Esc — close player */
function useKeyboardShortcuts() {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null
      const tag = target?.tagName?.toLowerCase()
      if (tag === 'input' || tag === 'textarea' || tag === 'select' || target?.isContentEditable) {
        return
      }
      const player = usePlayer.getState()

      switch (e.key) {
        case ' ':
        case 'k':
        case 'K':
          e.preventDefault()
          player.togglePlay()
          break
        case 'ArrowRight':
        case 'l':
        case 'L':
          if (e.key === 'ArrowRight') e.preventDefault()
          player.next()
          break
        case 'ArrowLeft':
        case 'j':
        case 'J':
          if (e.key === 'ArrowLeft') e.preventDefault()
          player.previous()
          break
        case 'ArrowUp':
          e.preventDefault()
          player.setVolume(Math.min(1, player.volume + 0.05))
          break
        case 'ArrowDown':
          e.preventDefault()
          player.setVolume(Math.max(0, player.volume - 0.05))
          break
        case 'f':
        case 'F':
          player.setFullscreen(!player.fullscreen)
          break
        case 'Escape':
          if (player.fullscreen) player.setFullscreen(false)
          break
        default:
          break
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])
}

function ScrollToTop() {
  const { pathname } = useLocation()
  useEffect(() => {
    document.getElementById('west-content')?.scrollTo({ top: 0 })
  }, [pathname])
  return null
}

export default function App() {
  const hydrate = useSettings((s) => s.hydrate)
  useKeyboardShortcuts()

  useEffect(() => {
    void hydrate()
  }, [hydrate])

  return (
    <Router>
      <ScrollToTop />
      <Routes>
        <Route element={<AppShell />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/search" element={<SearchPage />} />
          <Route path="/moodspace" element={<MoodspacePage />} />
          <Route path="/moodspace/:browseId" element={<MoodspacePage />} />
          <Route path="/watch" element={<WatchPage />} />
          <Route path="/browse/:browseId" element={<BrowsePage />} />
          <Route path="/library" element={<LibraryPage />} />
          <Route path="/stats" element={<StatsPage />} />
          <Route path="/settings" element={<SettingsPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Route>
      </Routes>
    </Router>
  )
}
