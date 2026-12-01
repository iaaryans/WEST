// Settings store: theme mode persistence (dark / light / pure black / system).

import { create } from 'zustand'
import { getSetting, setSetting } from '@/db'

export type ThemeMode = 'dark' | 'light' | 'pureblack' | 'system'

export type Theme = 'dark' | 'light' | 'pureblack'

interface SettingsState {
  themeMode: ThemeMode
  hydrated: boolean
  setThemeMode: (mode: ThemeMode) => void
  hydrate: () => Promise<void>
}

function effectiveTheme(mode: ThemeMode): Theme {
  if (mode === 'system') {
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
  }
  return mode
}

function applyTheme(theme: Theme): void {
  document.documentElement.setAttribute('data-theme', theme)
  const meta = document.querySelector('meta[name="theme-color"]')
  meta?.setAttribute(
    'content',
    theme === 'light' ? '#ffffff' : theme === 'pureblack' ? '#000000' : '#0d0d0f'
  )
}

export const themeFromMode = effectiveTheme

export const useSettings = create<SettingsState>((set, get) => {
  // Follow the OS while in system mode.
  const media = window.matchMedia('(prefers-color-scheme: dark)')
  media.addEventListener('change', () => {
    if (get().themeMode === 'system') applyTheme(effectiveTheme('system'))
  })

  return {
    themeMode: 'dark',
    hydrated: false,
    setThemeMode: (mode) => {
      set({ themeMode: mode })
      applyTheme(effectiveTheme(mode))
      void setSetting('themeMode', mode)
    },
    hydrate: async () => {
      const mode = await getSetting<ThemeMode>('themeMode', 'dark')
      set({ themeMode: mode, hydrated: true })
      applyTheme(effectiveTheme(mode))
    },
  }
})
