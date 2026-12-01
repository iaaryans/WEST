// WEST Intelligence — TypeScript port of the Android RecommendationEngine.kt.
// Pure, deterministic, bounded recommendation scorer. It uses only information
// WEST already records (favorites, history, play counts, mood plays); it never
// invents genres, moods, BPM or skip counts. Candidates are tracks from the
// user's local library.

import type { MoodPlayEntity, PlayCountEntry } from '@/types'

export interface TasteProfile {
  topArtists: { name: string; strength: number }[]
  topSongs: PlayCountEntry[]
  moodCounts: Record<string, number>
  totalPlays: number
  totalSeconds: number
}

export function buildTasteProfile(counts: PlayCountEntry[], moodPlays: MoodPlayEntity[]): TasteProfile {
  const topSongs = [...counts].sort((a, b) => b.plays - a.plays).slice(0, 12)
  const artistPlays: Record<string, number> = {}
  for (const song of counts) {
    for (const artist of song.authors) {
      const key = artist.trim().toLowerCase()
      if (key) artistPlays[key] = (artistPlays[key] ?? 0) + song.plays
    }
  }
  const moodCounts: Record<string, number> = {}
  for (const play of moodPlays) {
    moodCounts[play.mood] = (moodCounts[play.mood] ?? 0) + 1
  }
  return {
    topArtists: Object.entries(artistPlays)
      .map(([name, strength]) => ({ name, strength }))
      .sort((a, b) => b.strength - a.strength)
      .slice(0, 10),
    topSongs,
    moodCounts,
    totalPlays: counts.reduce((acc, c) => acc + c.plays, 0),
    totalSeconds: counts.reduce((acc, c) => acc + c.totalSec, 0),
  }
}

export interface Candidate {
  id: string
  artist?: string
  totalPlayTimeMs: number
  favorite: boolean
}

export interface Session {
  songId: string
  startedAt: number
  playedMs: number
  counted: boolean
}

export interface Ranked {
  id: string
  score: number
  explanation: string
}

export interface IntelligenceOutput {
  madeForYou: Ranked[]
  rediscover: Ranked[]
}

const DAY_MS = 86_400_000

export function recommend(
  candidates: Candidate[],
  sessions: Session[],
  now: number,
  discoveryPercent = 35,
  boosted: Set<string> = new Set(),
  muted: Set<string> = new Set(),
  preferredArtists: Set<string> = new Set(),
  preferredSongs: Set<string> = new Set(),
  maxPerSection = 6
): IntelligenceOutput {
  if (candidates.length === 0 || maxPerSection <= 0) {
    return { madeForYou: [], rediscover: [] }
  }

  const recentWindowMs = 90 * DAY_MS
  const bySong = new Map<string, Session[]>()
  for (const session of sessions) {
    if (session.startedAt <= now && session.startedAt >= now - recentWindowMs) {
      const list = bySong.get(session.songId) ?? []
      list.push(session)
      bySong.set(session.songId, list)
    }
  }
  const lastPlayed = new Map<string, number>()
  for (const session of sessions) {
    const current = lastPlayed.get(session.songId) ?? Number.NEGATIVE_INFINITY
    if (session.startedAt > current) lastPlayed.set(session.songId, session.startedAt)
  }

  const artistAffinity = new Map<string, number>()
  for (const song of candidates) {
    const artist = song.artist?.trim().toLowerCase() ?? ''
    if (artist) {
      const count = (bySong.get(song.id) ?? []).filter((s) => s.counted).length
      const strength = (song.favorite ? 2.0 : 0.0) + Math.min(count, 10) * 0.35
      artistAffinity.set(artist, (artistAffinity.get(artist) ?? 0) + strength)
    }
  }

  const discovery = Math.min(Math.max(discoveryPercent, 0), 100) / 100
  const normalize = (value: string) =>
    value.toLowerCase().replace(/[^a-z0-9]/g, '')
  const onboardingArtists = [...preferredArtists].map(normalize).filter(Boolean)
  const boostedArtists = new Set(
    candidates
      .filter((c) => boosted.has(c.id))
      .map((c) => c.artist?.trim().toLowerCase())
      .filter((a): a is string => Boolean(a))
  )

  type Entry = { track: Candidate; ranked: Ranked; daysSincePlay: number | null }
  const entries: Entry[] = []
  const seen = new Set<string>()
  for (const track of candidates) {
    if (muted.has(track.id) || seen.has(track.id)) continue
    seen.add(track.id)

    const plays = bySong.get(track.id) ?? []
    const completed = plays.filter((s) => s.counted).length
    const duration = plays.reduce((acc, s) => acc + Math.max(0, s.playedMs), 0)
    const trackArtist = track.artist?.trim().toLowerCase() ?? ''
    const artistScore = artistAffinity.get(trackArtist) ?? 0
    const last = lastPlayed.get(track.id)
    const daysSincePlay =
      last == null ? null : Math.max(0, Math.floor((now - last) / DAY_MS))
    const chosenArtist = track.artist
      ? onboardingArtists.some((name) => normalize(track.artist!).includes(name))
      : false

    const familiar =
      (preferredSongs.has(track.id) ? 35.0 : 0.0) +
      (chosenArtist ? 18.0 : 0.0) +
      (track.favorite ? 24.0 : 0.0) +
      Math.log(1.0 + Math.max(0, track.totalPlayTimeMs) / 60_000.0) * 5.0 +
      Math.min(completed, 10) * 2.0 +
      Math.log(1.0 + duration / 60_000.0) * 2.0 +
      Math.log(1.0 + artistScore) * 5.0 +
      (boosted.has(track.id) ? 30.0 : 0.0) +
      (trackArtist && boostedArtists.has(trackArtist) ? 6.0 : 0.0)
    const exploration =
      track.totalPlayTimeMs === 0 && completed === 0
        ? 22.0 + Math.log(1.0 + artistScore) * 8.0
        : 5.0 + Math.log(1.0 + artistScore) * 4.0
    const recentPenalty =
      daysSincePlay == null
        ? 0.0
        : daysSincePlay === 0
          ? 22.0
          : daysSincePlay < 3
            ? 13.0
            : daysSincePlay < 7
              ? 5.0
              : 0.0

    const score = familiar * (1.0 - discovery * 0.6) + exploration * discovery - recentPenalty
    const reason =
      boosted.has(track.id)
        ? 'You requested more like this'
        : preferredSongs.has(track.id)
          ? 'Selected during setup'
          : chosenArtist
            ? 'A favorite artist from your setup'
            : track.favorite
              ? 'One of your favorites'
              : completed >= 2
                ? 'Based on your listening'
                : artistScore >= 2.0
                  ? 'Related to artists you enjoy'
                  : track.totalPlayTimeMs === 0
                    ? 'Discover something in your library'
                    : 'From your music library'

    entries.push({
      track,
      ranked: { id: track.id, score, explanation: reason },
      daysSincePlay,
    })
  }

  entries.sort((a, b) => b.ranked.score - a.ranked.score || (a.ranked.id < b.ranked.id ? -1 : 1))

  // Artist diversity is intentionally enforced only via first pass.
  const diverse = (input: Ranked[], limit: number): Ranked[] => {
    const chosen: Ranked[] = []
    const usedArtists = new Set<string>()
    const artistById = new Map(candidates.map((c) => [c.id, c.artist?.trim().toLowerCase() ?? '']))
    for (const entry of input) {
      const artist = artistById.get(entry.id) ?? ''
      if (artist && usedArtists.has(artist)) continue
      chosen.push(entry)
      if (artist) usedArtists.add(artist)
      if (chosen.length >= limit) return chosen
    }
    for (const entry of input) {
      if (!chosen.includes(entry)) chosen.push(entry)
      if (chosen.length >= limit) break
    }
    return chosen
  }

  const main = diverse(
    entries.map((e) => e.ranked),
    maxPerSection
  )
  const mainIds = new Set(main.map((m) => m.id))
  const forgotten = entries
    .filter((e) => e.daysSincePlay != null && e.daysSincePlay >= 21)
    .filter((e) => !mainIds.has(e.ranked.id))
    .sort((a, b) => (b.daysSincePlay ?? 0) - (a.daysSincePlay ?? 0) || b.ranked.score - a.ranked.score)
    .map((e) => ({ ...e.ranked, explanation: 'Not played recently' }))

  return { madeForYou: main, rediscover: diverse(forgotten, maxPerSection) }
}

/** Builds library candidates + sessions from the local database and runs the engine. */
export function recommendFromLibrary(
  counts: PlayCountEntry[],
  favorites: string[],
  history: { videoId: string; playedAt: number; positionSec: number }[]
): IntelligenceOutput {
  const candidates: Candidate[] = counts.map((c) => ({
    id: c.videoId,
    artist: c.authors[0],
    totalPlayTimeMs: c.totalSec * 1000,
    favorite: favorites.includes(c.videoId),
  }))
  const sessions: Session[] = history.map((h) => ({
    songId: h.videoId,
    startedAt: h.playedAt,
    playedMs: h.positionSec * 1000,
    counted: h.positionSec > 30,
  }))
  return recommend(candidates, sessions, Date.now())
}
