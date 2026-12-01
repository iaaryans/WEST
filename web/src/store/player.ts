// Player store — mirrors the Android player service state:
// persistent queue, index, shuffle order and loop mode, position, buffering
// and error states, statistics recording on natural song end.

import { create } from 'zustand'
import { engine, type EngineState, setMediaSessionHandlers, updateMediaSession } from '@/audio/engine'
import { db, recordPlay } from '@/db'
import type { SongItem } from '@/types'

export type LoopMode = 'off' | 'all' | 'one'

interface PlayerState {
  queue: SongItem[]
  index: number
  /** Shuffle is non-destructive: the queue order stays, a shuffled play order drives next/prev. */
  shuffle: boolean
  shuffleOrder: number[]
  loop: LoopMode
  playing: boolean
  buffering: boolean
  error: string | null
  positionSec: number
  durationSec: number
  volume: number
  muted: boolean
  currentMood: string | null
  fullscreen: boolean
  queuePanelOpen: boolean

  playQueue: (songs: SongItem[], startIndex: number, mood?: string) => void
  enqueue: (songs: SongItem[], playNext?: boolean) => number
  next: (auto?: boolean) => void
  previous: () => void
  jumpTo: (index: number) => void
  removeFromQueue: (index: number) => void
  clearQueue: () => void
  toggleShuffle: () => void
  cycleLoop: () => void
  togglePlay: () => void
  seek: (sec: number) => void
  setVolume: (v: number) => void
  toggleMute: () => void
  setMood: (mood: string | null) => void
  setFullscreen: (open: boolean) => void
  setQueuePanelOpen: (open: boolean) => void
}

function shuffledIndices(length: number, first: number): number[] {
  const rest = Array.from({ length }, (_, i) => i).filter((i) => i !== first)
  for (let i = rest.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[rest[i], rest[j]] = [rest[j], rest[i]]
  }
  return [first, ...rest]
}

export const usePlayer = create<PlayerState>((set, get) => {
  const loadCurrent = async (): Promise<void> => {
    const { queue, index } = get()
    const song = queue[index]
    if (!song) return
    set({ error: null, buffering: true, positionSec: 0, durationSec: song.durationSec ?? 0 })
    updateMediaSession(song, true)
    try {
      await engine.load(song.videoId)
    } catch {
      set({
        buffering: false,
        playing: false,
        error: 'Could not start playback. Check that the WEST backend is running.',
      })
    }
  }

  // Wire engine events into the store.
  engine.bind({
    onStateChange: (state: EngineState) => {
      if (state === 'playing') set({ playing: true, buffering: false, error: null })
      else if (state === 'loading') set({ buffering: true })
      else if (state === 'paused') set({ playing: false })
      else if (state === 'error') set({ playing: false, buffering: false })
    },
    onTime: (pos, dur) => set({ positionSec: pos, durationSec: dur || get().durationSec }),
    onEnded: () => {
      const state = get()
      // Count a play once it reached the end (or 80% for very long tracks).
      const song = state.queue[state.index]
      if (song) {
        void recordPlay(
          {
            videoId: song.videoId,
            title: song.title,
            authors: song.authors,
            thumbnail: song.thumbnail,
            durationSec: song.durationSec,
          },
          state.durationSec || song.durationSec || 0,
          state.currentMood ?? undefined
        )
      }
      if (state.loop === 'one' && song) {
        engine.seek(0)
        void engine.play()
        return
      }
      get().next(true)
    },
    onError: (_videoId, message, fatal) => {
      if (fatal) {
        set({ error: message, buffering: false, playing: false })
      } else {
        set({ error: message, buffering: true })
      }
    },
  })

  setMediaSessionHandlers({
    play: () => void get().togglePlay(),
    pause: () => void get().togglePlay(),
    next: () => get().next(true),
    previous: () => get().previous(),
    seekTo: (sec) => get().seek(sec),
  })

  // Restore last volume from settings on boot.
  void db.settings
    .get('volume')
    .then((row) => {
      if (row && typeof row.value === 'number') {
        engine.setVolume(row.value as number)
        set({ volume: row.value as number })
      }
    })
    .catch(() => undefined)

  return {
    queue: [],
    index: -1,
    shuffle: false,
    shuffleOrder: [],
    loop: 'off',
    playing: false,
    buffering: false,
    error: null,
    positionSec: 0,
    durationSec: 0,
    volume: engine.volume,
    muted: false,
    currentMood: null,
    fullscreen: false,
    queuePanelOpen: false,

    playQueue: (songs, startIndex, mood) => {
      if (!songs.length) return
      set({
        queue: songs,
        index: startIndex,
        shuffleOrder: get().shuffle ? shuffledIndices(songs.length, startIndex) : [],
        currentMood: mood ?? get().currentMood,
      })
      void loadCurrent()
    },

    enqueue: (songs, playNextFlag) => {
      const { queue, index } = get()
      if (!songs.length) return 0
      const newQueue = [...queue]
      if (playNextFlag) {
        newQueue.splice(index + 1, 0, ...songs)
      } else {
        newQueue.push(...songs)
      }
      set({ queue: newQueue })
      return songs.length
    },

    next: (auto = false) => {
      const { queue, index, shuffle, shuffleOrder, loop } = get()
      if (!queue.length) return
      let nextIndex = -1
      if (shuffle) {
        const pos = shuffleOrder.indexOf(index)
        if (pos >= 0 && pos + 1 < shuffleOrder.length) nextIndex = shuffleOrder[pos + 1]
        else if (loop === 'all' || !auto) nextIndex = shuffleOrder[0]
      } else {
        if (index + 1 < queue.length) nextIndex = index + 1
        else if (loop === 'all' || !auto) nextIndex = 0
      }
      if (nextIndex >= 0 && nextIndex !== index) {
        set({ index: nextIndex })
        void loadCurrent()
      } else if (auto) {
        // End of queue with loop off: stop, stay on the last song.
        engine.pause()
        set({ playing: false })
      }
    },

    previous: () => {
      const { positionSec } = get()
      if (positionSec > 3) {
        engine.seek(0)
        return
      }
      const { queue, index, shuffle, shuffleOrder } = get()
      if (!queue.length) return
      let prevIndex = index
      if (shuffle) {
        const pos = shuffleOrder.indexOf(index)
        if (pos > 0) prevIndex = shuffleOrder[pos - 1]
        else prevIndex = shuffleOrder[shuffleOrder.length - 1]
      } else {
        prevIndex = index > 0 ? index - 1 : queue.length - 1
      }
      if (prevIndex !== index) {
        set({ index: prevIndex })
        void loadCurrent()
      }
    },

    jumpTo: (index) => {
      const { queue } = get()
      if (index < 0 || index >= queue.length) return
      set({ index })
      void loadCurrent()
    },

    removeFromQueue: (index) => {
      const { queue, index: current } = get()
      const song = queue[index]
      if (!song) return
      const newQueue = queue.filter((_, i) => i !== index)
      let newIndex = current
      if (index < current) newIndex -= 1
      if (index === current) {
        // Removing the playing song: stop it and play the next in place.
        engine.stop()
        if (newQueue.length === 0) {
          set({ queue: [], index: -1, playing: false, buffering: false, positionSec: 0, durationSec: 0 })
          return
        }
        newIndex = Math.min(current, newQueue.length - 1)
        set({ queue: newQueue, index: newIndex })
        void loadCurrent()
        return
      }
      set({ queue: newQueue, index: newIndex })
    },

    clearQueue: () => {
      engine.stop()
      set({ queue: [], index: -1, playing: false, buffering: false, positionSec: 0, durationSec: 0, error: null })
    },

    toggleShuffle: () => {
      const { queue, index, shuffle } = get()
      const newShuffle = !shuffle
      set({
        shuffle: newShuffle,
        shuffleOrder: newShuffle ? shuffledIndices(queue.length, index) : [],
      })
    },

    cycleLoop: () => {
      const modes: LoopMode[] = ['off', 'all', 'one']
      const current = get().loop
      set({ loop: modes[(modes.indexOf(current) + 1) % modes.length] })
    },

    togglePlay: () => {
      const { queue, index, playing } = get()
      if (index < 0 || !queue[index]) return
      if (playing) {
        engine.pause()
        set({ playing: false })
      } else {
        // If the engine has no src yet (first gesture after autoplay block), load it.
        if (!engine.videoId) {
          void loadCurrent()
        } else {
          void engine.play()
          set({ playing: true })
        }
      }
      updateMediaSession(queue[index], !playing)
    },

    seek: (sec) => {
      engine.seek(sec)
      set({ positionSec: sec })
    },

    setVolume: (v) => {
      const volume = Math.min(1, Math.max(0, v))
      engine.setVolume(volume)
      engine.setMuted(false)
      set({ volume, muted: false })
      void db.settings.put({ key: 'volume', value: volume }).catch(() => undefined)
    },

    toggleMute: () => {
      const muted = !get().muted
      engine.setMuted(muted)
      set({ muted })
    },

    setMood: (mood) => set({ currentMood: mood }),
    setFullscreen: (open) => set({ fullscreen: open }),
    setQueuePanelOpen: (open) => set({ queuePanelOpen: open }),
  }
})
