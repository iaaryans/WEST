// Audio playback engine: HTMLAudioElement + Media Session API.
// Mirrors the Android player service: persistent position, buffering and
// error states, automatic re-resolution when googlevideo URLs expire (403).

import { streamUrl } from '@/api/client'
import type { SongItem } from '@/types'

export type EngineState = 'idle' | 'loading' | 'playing' | 'paused' | 'error'

export interface EngineEvents {
  onStateChange: (state: EngineState, videoId: string | null) => void
  onTime: (positionSec: number, durationSec: number) => void
  onEnded: () => void
  onError: (videoId: string, message: string, fatal: boolean) => void
}

class AudioEngine {
  private audio: HTMLAudioElement
  private currentVideoId: string | null = null
  private retries = 0
  private events: EngineEvents = {
    onStateChange: () => undefined,
    onTime: () => undefined,
    onEnded: () => undefined,
    onError: () => undefined,
  }

  constructor() {
    this.audio = new Audio()
    this.audio.preload = 'auto'
    this.audio.volume = 1
    // Range-requests on the proxy need no credentials; keep the media element plain.
    this.audio.crossOrigin = null
    this.audio.addEventListener('timeupdate', () => {
      this.events.onTime(this.audio.currentTime, this.audio.duration || 0)
    })
    this.audio.addEventListener('waiting', () => {
      if (this.currentVideoId) this.events.onStateChange('loading', this.currentVideoId)
    })
    this.audio.addEventListener('playing', () => {
      if (this.currentVideoId) this.events.onStateChange('playing', this.currentVideoId)
    })
    this.audio.addEventListener('pause', () => {
      if (this.currentVideoId) this.events.onStateChange('paused', this.currentVideoId)
    })
    this.audio.addEventListener('ended', () => {
      this.retries = 0
      this.events.onEnded()
    })
    this.audio.addEventListener('error', () => {
      if (!this.currentVideoId) return
      const code = this.audio.error?.code
      // A re-resolve is only useful for stream/network-ish failures, not aborts.
      if (code === MediaError.MEDIA_ERR_ABORTED) return
      if (this.retries < 2) {
        this.retries += 1
        const id = this.currentVideoId
        const at = this.audio.currentTime
        // Expired googlevideo URL (403) is the most common cause: retry the
        // same videoId; the backend re-resolves when the cache entry is stale.
        void this.load(id, at).catch(() =>
          this.events.onError(id, 'Stream failed after retrying', true)
        )
      } else {
        this.events.onError(this.currentVideoId, 'Stream failed', true)
      }
    })
  }

  bind(events: EngineEvents): void {
    this.events = events
  }

  get videoId(): string | null {
    return this.currentVideoId
  }

  get playing(): boolean {
    return !this.audio.paused && !this.audio.ended && this.audio.readyState > 2
  }

  async load(videoId: string, seekTo = 0): Promise<void> {
    this.currentVideoId = videoId
    this.events.onStateChange('loading', videoId)
    this.audio.src = streamUrl(videoId)
    this.audio.load()
    if (seekTo > 0) {
      const target = seekTo
      this.audio.addEventListener(
        'loadedmetadata',
        () => {
          try {
            this.audio.currentTime = target
          } catch {
            /* seek before ready */
          }
        },
        { once: true }
      )
    }
    try {
      await this.audio.play()
      this.retries = 0
    } catch (err) {
      // Autoplay can be blocked before a user gesture; surface as paused.
      if ((err as DOMException)?.name === 'NotAllowedError') {
        this.events.onStateChange('paused', videoId)
        return
      }
      throw err
    }
  }

  play(): Promise<void> {
    return this.audio.play()
  }

  pause(): void {
    this.audio.pause()
  }

  stop(): void {
    this.currentVideoId = null
    this.audio.pause()
    this.audio.removeAttribute('src')
    this.audio.load()
  }

  seek(sec: number): void {
    this.audio.currentTime = sec
  }

  get positionSec(): number {
    return this.audio.currentTime
  }

  get durationSec(): number {
    return isFinite(this.audio.duration) ? this.audio.duration : 0
  }

  setVolume(v: number): void {
    this.audio.volume = Math.min(1, Math.max(0, v))
  }

  get volume(): number {
    return this.audio.volume
  }

  setMuted(m: boolean): void {
    this.audio.muted = m
  }

  get muted(): boolean {
    return this.audio.muted
  }
}

export const engine = new AudioEngine()

// ---- Media Session integration (OS media keys / lock screen) ----

export function updateMediaSession(song: SongItem, isPlaying: boolean): void {
  if (!('mediaSession' in navigator)) return
  navigator.mediaSession.metadata = new MediaMetadata({
    title: song.title,
    artist: song.authors.join(', '),
    album: song.albumName ?? 'WEST',
    artwork: song.thumbnail
      ? [{ src: song.thumbnail, sizes: '512x512', type: 'image/jpeg' }]
      : undefined,
  })
  navigator.mediaSession.playbackState = isPlaying ? 'playing' : 'paused'
}

export function setMediaSessionHandlers(handlers: {
  play: () => void
  pause: () => void
  next: () => void
  previous: () => void
  seekTo?: (sec: number) => void
}): void {
  if (!('mediaSession' in navigator)) return
  navigator.mediaSession.setActionHandler('play', handlers.play)
  navigator.mediaSession.setActionHandler('pause', handlers.pause)
  navigator.mediaSession.setActionHandler('previoustrack', handlers.previous)
  navigator.mediaSession.setActionHandler('nexttrack', handlers.next)
  if (handlers.seekTo) {
    try {
      navigator.mediaSession.setActionHandler('seekto', (d) => {
        if (d.seekTime != null) handlers.seekTo?.(d.seekTime)
      })
    } catch {
      /* seekto unsupported in some browsers */
    }
  }
}
