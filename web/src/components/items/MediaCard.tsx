import { Link } from 'react-router-dom'
import { PlayIcon } from '@/components/icons'
import type { AlbumItem, ArtistItem, PlaylistItem, SongItem, VideoItem } from '@/types'
import styles from './MediaCard.module.css'

type Media =
  | (SongItem & { kind: 'song' })
  | (VideoItem & { kind: 'video' })
  | (AlbumItem & { kind: 'album' })
  | (ArtistItem & { kind: 'artist' })
  | (PlaylistItem & { kind: 'playlist' })

function target(item: Media): string {
  switch (item.kind) {
    case 'song':
      return `/watch?v=${item.videoId}`
    case 'video':
      return `/watch?v=${item.videoId}`
    case 'album':
      return `/browse/${item.browseId}`
    case 'artist':
      return `/browse/${item.browseId}`
    case 'playlist':
      return `/browse/${item.browseId}`
  }
}

function subtitle(item: Media): string {
  switch (item.kind) {
    case 'song':
      return (item.authors ?? []).join(', ')
    case 'video':
      return (item.authors ?? []).join(', ')
    case 'album':
      return [item.year, ...(item.authors ?? [])].filter(Boolean).join(' • ')
    case 'artist':
      return item.subscribersCountText ?? 'Artist'
    case 'playlist':
      return item.songCountText ?? `${item.songCount ?? 0} songs`
  }
}

export function MediaCard({ item }: { item: Media }) {
  const round = item.kind === 'artist'
  return (
    <Link to={target(item)} className={styles.card} title={item.title}>
      <div className={styles.coverWrap}>
        <img
          className={`${styles.cover}${round ? ` ${styles.coverRound}` : ''}`}
          src={item.thumbnail}
          alt=""
          loading="lazy"
        />
        {(item.kind === 'song' || item.kind === 'video') && (
          <span className={styles.playOverlay}>
            <PlayIcon size={26} />
          </span>
        )}
      </div>
      <div className={`${styles.title} ellipsis`}>{item.title}</div>
      <div className={`${styles.subtitle} ellipsis`}>{subtitle(item)}</div>
    </Link>
  )
}
