// Library store: favorites, local playlists, listening history and the
// WEST Intelligence taste profile. All local (Dexie), reactive via zustand.

import { create } from 'zustand'
import { db } from '@/db'
import type { HistoryEntry, PlaylistEntity, PlaylistEntryEntity, SongItem } from '@/types'
import { buildTasteProfile } from '@/intelligence/engine'

export interface PlaylistWithSongs {
  playlist: PlaylistEntity
  entries: PlaylistEntryEntity[]
}

interface LibraryState {
  favorites: string[]
  history: HistoryEntry[]
  playlists: PlaylistWithSongs[]
  tasteProfile: ReturnType<typeof buildTasteProfile>
  refresh: () => Promise<void>
  toggleFavorite: (song: SongItem) => Promise<void>
  createPlaylist: (name: string, songs?: SongItem[]) => Promise<number>
  deletePlaylist: (playlistId: number) => Promise<void>
  addToPlaylist: (playlistId: number, songs: SongItem[]) => Promise<void>
  removeFromPlaylist: (playlistId: number, entryId: number) => Promise<void>
}

export function songItemFromEntry(entry: PlaylistEntryEntity): SongItem {
  return {
    kind: 'song',
    videoId: entry.videoId,
    title: entry.title,
    authors: entry.authors,
    thumbnail: entry.thumbnail,
    durationSec: entry.durationSec,
    albumId: entry.albumId,
  }
}

export const useLibrary = create<LibraryState>((set, get) => ({
  favorites: [],
  history: [],
  playlists: [],
  tasteProfile: { topArtists: [], topSongs: [], moodCounts: {}, totalPlays: 0, totalSeconds: 0 },

  refresh: async () => {
    const [favRows, history, playlistRows] = await Promise.all([
      db.favorites.toArray(),
      db.history.orderBy('playedAt').reverse().limit(50).toArray(),
      db.playlists.orderBy('position').toArray(),
    ])
    const playlistIds = playlistRows.map((p) => p.id!)
    const allEntries = playlistIds.length
      ? await db.playlistEntries.where('playlistId').anyOf(playlistIds).toArray()
      : []
    const playlists: PlaylistWithSongs[] = playlistRows.map((playlist) => ({
      playlist,
      entries: allEntries
        .filter((e) => e.playlistId === playlist.id)
        .sort((a, b) => a.position - b.position),
    }))
    const counts = await db.playCounts.toArray()
    const moodRows = await db.moodPlays.toArray()
    set({
      favorites: favRows.map((f) => f.videoId),
      history,
      playlists,
      tasteProfile: buildTasteProfile(counts, moodRows),
    })
  },

  toggleFavorite: async (song) => {
    const { favorites } = get()
    if (favorites.includes(song.videoId)) {
      await db.favorites.delete(song.videoId)
    } else {
      await db.favorites.put({
        videoId: song.videoId,
        title: song.title,
        authors: song.authors,
        thumbnail: song.thumbnail,
        durationSec: song.durationSec,
        plays: 0,
        totalSec: song.durationSec ?? 0,
        lastPlayedAt: Date.now(),
      })
    }
    await get().refresh()
  },

  createPlaylist: async (name, songs) => {
    const { playlists } = get()
    const playlistId = await db.playlists.add({
      name: name.trim() || 'New playlist',
      createdAt: Date.now(),
      position: playlists.length,
    })
    if (songs?.length) {
      await db.playlistEntries.bulkAdd(
        songs.map((song, position) => ({
          playlistId,
          position,
          videoId: song.videoId,
          title: song.title,
          authors: song.authors,
          thumbnail: song.thumbnail,
          durationSec: song.durationSec,
        }))
      )
    }
    await get().refresh()
    return playlistId
  },

  deletePlaylist: async (playlistId) => {
    await db.transaction('rw', db.playlists, db.playlistEntries, async () => {
      await db.playlists.delete(playlistId)
      await db.playlistEntries.where('playlistId').equals(playlistId).delete()
    })
    await get().refresh()
  },

  addToPlaylist: async (playlistId, songs) => {
    const existing = await db.playlistEntries.where('playlistId').equals(playlistId).toArray()
    const known = new Set(existing.map((e) => e.videoId))
    const fresh = songs.filter((song) => !known.has(song.videoId))
    if (!fresh.length) return
    let position = existing.length
    await db.playlistEntries.bulkAdd(
      fresh.map((song) => ({
        playlistId,
        position: position++,
        videoId: song.videoId,
        title: song.title,
        authors: song.authors,
        thumbnail: song.thumbnail,
        durationSec: song.durationSec,
      }))
    )
    await get().refresh()
  },

  removeFromPlaylist: async (_playlistId, entryId) => {
    const entry = await db.playlistEntries.get(entryId)
    await db.playlistEntries.delete(entryId)
    if (entry) {
      // Keep positions gapless — deterministic ordering matters on reload.
      const rest = await db.playlistEntries
        .where('playlistId')
        .equals(entry.playlistId)
        .toArray()
      const sorted = rest.sort((a, b) => a.position - b.position)
      await db.playlistEntries.bulkPut(
        sorted.map((e, i) => ({ ...e, position: i }))
      )
    }
    await get().refresh()
  },
}))
