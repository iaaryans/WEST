// Local persistence with Dexie/IndexedDB.
// Mirrors the Android Room database (Database.kt): history, play counts,
// playlists + entries, mood plays, settings. Everything stays in the browser.

import Dexie, { type Table } from 'dexie'
import type {
  HistoryEntry,
  MoodPlayEntity,
  PlayCountEntry,
  PlaylistEntryEntity,
  PlaylistEntity,
  SettingsEntity,
} from '@/types'

export class WestDatabase extends Dexie {
  history!: Table<HistoryEntry, number>
  playCounts!: Table<PlayCountEntry, string>
  playlists!: Table<PlaylistEntity, number>
  playlistEntries!: Table<PlaylistEntryEntity, number>
  favorites!: Table<PlayCountEntry, string>
  moodPlays!: Table<MoodPlayEntity, number>
  settings!: Table<SettingsEntity, string>

  constructor() {
    super('west-web')
    this.version(1).stores({
      history: '++id, videoId, playedAt, [videoId+playedAt]',
      playCounts: 'videoId, plays, lastPlayedAt',
      playlists: '++id, name, position',
      playlistEntries: '++id, playlistId, position, videoId, [playlistId+position]',
      favorites: 'videoId',
      moodPlays: '++id, mood, videoId, playedAt, [mood+playedAt]',
      settings: 'key',
    })
  }
}

export const db = new WestDatabase()

// ---- Settings helpers ----

export async function getSetting<T>(key: string, fallback: T): Promise<T> {
  const row = await db.settings.get(key)
  return row ? (row.value as T) : fallback
}

export async function setSetting(key: string, value: unknown): Promise<void> {
  await db.settings.put({ key, value })
}

// ---- History & statistics ----

export async function recordPlay(
  item: { videoId: string; title: string; authors: string[]; thumbnail?: string; durationSec?: number },
  totalSec: number,
  mood?: string
): Promise<void> {
  const now = Date.now()
  await db.transaction('rw', db.history, db.playCounts, db.moodPlays, async () => {
    await db.history.add({
      videoId: item.videoId,
      title: item.title,
      authors: item.authors,
      thumbnail: item.thumbnail,
      durationSec: item.durationSec,
      playedAt: now,
      positionSec: totalSec,
      totalSec,
    })

    const existing = await db.playCounts.get(item.videoId)
    await db.playCounts.put({
      videoId: item.videoId,
      title: item.title,
      authors: item.authors,
      thumbnail: item.thumbnail,
      durationSec: item.durationSec,
      plays: (existing?.plays ?? 0) + 1,
      totalSec: (existing?.totalSec ?? 0) + Math.round(totalSec),
      lastPlayedAt: now,
      mood,
    })

    if (mood) {
      await db.moodPlays.add({ mood, videoId: item.videoId, playedAt: now })
    }
  })
}

export async function recentHistory(limit = 16): Promise<HistoryEntry[]> {
  return db.history.orderBy('playedAt').reverse().limit(limit).toArray()
}

export async function topSongs(limit = 20): Promise<PlayCountEntry[]> {
  const all = await db.playCounts.toArray()
  return all.sort((a, b) => b.plays - a.plays).slice(0, limit)
}

export async function listeningTotals(): Promise<{ plays: number; seconds: number; distinct: number }> {
  const all = await db.playCounts.toArray()
  return {
    plays: all.reduce((acc, e) => acc + e.plays, 0),
    seconds: all.reduce((acc, e) => acc + e.totalSec, 0),
    distinct: all.length,
  }
}
