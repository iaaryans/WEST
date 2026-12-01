// InnerTube-backed catalog calls, served by the WEST backend proxy.
// Mirrors innertube/src/main/kotlin/.../requests/* of the Android app.

import { apiFetch } from './client'
import type {
  ArtistPage,
  Lyrics,
  MoodCategory,
  MoodShelf,
  PlayerResolution,
  PlaylistOrAlbumPage,
  RelatedPage,
  SearchResults,
} from '@/types'

export async function search(query: string): Promise<SearchResults> {
  const q = encodeURIComponent(query)
  return apiFetch<SearchResults>(`/api/ytm/search?q=${q}`)
}

export async function searchMore(query: string, continuation: string): Promise<SearchResults> {
  const q = encodeURIComponent(query)
  const c = encodeURIComponent(continuation)
  return apiFetch<SearchResults>(`/api/ytm/search?q=${q}&continuation=${c}`)
}

export async function searchSuggestions(query: string): Promise<string[]> {
  const q = encodeURIComponent(query)
  return apiFetch<string[]>(`/api/ytm/suggestions?q=${q}`)
}

export async function resolvePlayer(videoId: string): Promise<PlayerResolution> {
  return apiFetch<PlayerResolution>(`/api/ytm/player?videoId=${encodeURIComponent(videoId)}`)
}

export interface BrowseResult {
  kind: 'album' | 'playlist' | 'artist' | 'unknown'
  album?: PlaylistOrAlbumPage
  playlist?: PlaylistOrAlbumPage
  artist?: ArtistPage
}

export async function browse(browseId: string, params?: string, continuation?: string): Promise<BrowseResult> {
  const id = encodeURIComponent(browseId)
  let path = `/api/ytm/browse?browseId=${id}`
  if (params) path += `&params=${encodeURIComponent(params)}`
  if (continuation) path += `&continuation=${encodeURIComponent(continuation)}`
  return apiFetch<BrowseResult>(path)
}

export async function moodCategories(): Promise<MoodCategory[]> {
  return apiFetch<MoodCategory[]>('/api/ytm/moods')
}

export async function moodShelves(category: MoodCategory): Promise<MoodShelf[]> {
  const id = encodeURIComponent(category.browseId)
  let path = `/api/ytm/mood-shelves?browseId=${id}`
  if (category.params) path += `&params=${encodeURIComponent(category.params)}`
  return apiFetch<MoodShelf[]>(path)
}

export async function lyrics(videoId: string, title: string, artists: string[], durationSec: number): Promise<Lyrics> {
  const q = encodeURIComponent(videoId)
  const t = encodeURIComponent(title)
  const a = encodeURIComponent(artists.join(', '))
  return apiFetch<Lyrics>(`/api/ytm/lyrics?videoId=${q}&title=${t}&artists=${a}&durationSec=${Math.round(durationSec)}`)
}

export async function related(videoId: string): Promise<RelatedPage> {
  // Related tracks come from the `next` endpoint, like the Android app.
  return apiFetch<RelatedPage>(`/api/ytm/related?videoId=${encodeURIComponent(videoId)}`)
}
