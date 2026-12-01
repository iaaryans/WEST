// Types mirroring the WEST Android `innertube` module models
// (innertube/src/main/kotlin/it/vfsfitvnm/innertube/Innertube.kt).

export interface SongItem {
  kind: 'song'
  videoId: string
  title: string
  authors: string[]
  albumId?: string
  albumName?: string
  durationText?: string
  durationSec?: number
  thumbnail?: string
}

export interface VideoItem {
  kind: 'video'
  videoId: string
  title: string
  authors: string[]
  viewsText?: string
  durationText?: string
  thumbnail?: string
}

export interface AlbumItem {
  kind: 'album'
  browseId: string
  title: string
  authors: string[]
  year?: string
  thumbnail?: string
}

export interface ArtistItem {
  kind: 'artist'
  browseId: string
  title: string
  subscribersCountText?: string
  thumbnail?: string
}

export interface PlaylistItem {
  kind: 'playlist'
  browseId: string
  title: string
  channel?: string
  songCount?: number
  songCountText?: string
  thumbnail?: string
}

export type MediaItem = SongItem | VideoItem | AlbumItem | ArtistItem | PlaylistItem

export interface ItemsPage<T> {
  items: T[]
  continuation?: string
}

export interface PlaylistOrAlbumPage {
  title: string
  authors: string[]
  year?: string
  thumbnail?: string
  url?: string
  songs: SongItem[]
  songsContinuation?: string
}

export interface ArtistPage {
  name: string
  description?: string
  thumbnail?: string
  shuffleVideoId?: string
  radioVideoId?: string
  songs: SongItem[]
  songsContinuation?: string
  albums: AlbumItem[]
  singles: AlbumItem[]
}

export interface RelatedPage {
  current?: SongItem
  songs: SongItem[]
  albums: AlbumItem[]
  artists: ArtistItem[]
}

export interface SearchResults {
  songs: SongItem[]
  videos: VideoItem[]
  albums: AlbumItem[]
  artists: ArtistItem[]
  playlists: PlaylistItem[]
  continuation?: string
}

export type SearchFilterKind = 'song' | 'video' | 'album' | 'artist' | 'community_playlist' | 'featured_playlist'

export interface SearchResultGroup {
  filter: SearchFilterKind
  items: MediaItem[]
}

export interface MoodCategory {
  title: string
  browseId: string
  params?: string
  stripeColor?: number
  imageUrl?: string
}

export interface MoodPlaylist {
  title: string
  browseId: string
  imageUrl?: string
}

export interface MoodShelf {
  title: string
  playlists: MoodPlaylist[]
}

export interface Lyrics {
  text?: string
  lines?: LyricsLine[]
  source: 'innertube' | 'kugou' | 'none'
}

export interface LyricsLine {
  timeMs: number
  text: string
}

export interface PlayerResolution {
  videoId: string
  status: 'OK' | 'UNPLAYABLE' | 'LOGIN_REQUIRED' | 'ERROR'
  url?: string
  mimeType?: string
  bitrate?: number
  durationSec?: number
  expiresSec?: number
  message?: string
}

// ---- Persistence models (Dexie, mirrors Android Room entities) ----

export interface FormatEntity {
  videoId: string
  title: string
  authors: string[]
  durationSec?: number
  thumbnail?: string
  albumId?: string
  albumName?: string
  views?: number
}

export interface HistoryEntry {
  id?: number
  videoId: string
  title: string
  authors: string[]
  thumbnail?: string
  durationSec?: number
  playedAt: number
  positionSec: number
  totalSec: number
}

export interface PlayCountEntry {
  videoId: string
  title: string
  authors: string[]
  thumbnail?: string
  durationSec?: number
  plays: number
  totalSec: number
  lastPlayedAt: number
  mood?: string
}

export interface PlaylistEntity {
  id?: number
  name: string
  createdAt: number
  position: number
}

export interface PlaylistEntryEntity {
  id?: number
  playlistId: number
  position: number
  videoId: string
  title: string
  authors: string[]
  thumbnail?: string
  durationSec?: number
  albumId?: string
}

export interface MoodPlayEntity {
  id?: number
  mood: string
  videoId: string
  playedAt: number
}

export interface SettingsEntity {
  key: string
  value: unknown
}

export interface ShareCard {
  videoId: string
  title: string
  authors: string[]
  thumbnail?: string
}
