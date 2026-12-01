import { Link } from 'react-router-dom'
import { HeartFilledIcon, HeartIcon, PlayIcon } from '@/components/icons'
import { useLibrary } from '@/store/library'
import { usePlayer } from '@/store/player'
import { formatDuration } from '@/utils/format'
import type { SongItem } from '@/types'
import styles from './SongRow.module.css'

interface SongRowProps {
  song: SongItem
  queue?: SongItem[]
  queueIndex?: number
  showIndex?: number
  mood?: string
}

export function SongRow({ song, queue, queueIndex, showIndex, mood }: SongRowProps) {
  const playQueue = usePlayer((s) => s.playQueue)
  const current = usePlayer((s) => s.queue[s.index])
  const playing = current?.videoId === song.videoId
  const favorites = useLibrary((s) => s.favorites)
  const toggleFavorite = useLibrary((s) => s.toggleFavorite)
  const liked = favorites.includes(song.videoId)

  const onPlay = () => {
    const context = queue ?? [song]
    const start = queueIndex ?? context.indexOf(song)
    playQueue(context, Math.max(start, 0), mood)
  }

  return (
    <div className={`${styles.row}${playing ? ` ${styles.rowPlaying}` : ''}`}>
      {showIndex != null && <span className={styles.index}>{showIndex}</span>}
      <button className={styles.coverButton} onClick={onPlay} title={`Play ${song.title}`}>
        <img className={styles.thumb} src={song.thumbnail} alt="" loading="lazy" />
        <span className={styles.playOverlay}>
          <PlayIcon size={18} />
        </span>
      </button>
      <button className={styles.meta} onClick={onPlay} style={{ textAlign: 'left' }}>
        <span className={`${styles.title} ellipsis`}>{song.title}</span>
        <span className={`${styles.authors} ellipsis`}>{song.authors.join(', ')}</span>
      </button>
      <span className={styles.duration}>{formatDuration(song.durationSec)}</span>
      <button
        className={`${styles.likeButton}${liked ? ` ${styles.liked}` : ''}`}
        onClick={() => void toggleFavorite(song)}
        title={liked ? 'Remove from favorites' : 'Add to favorites'}
        aria-pressed={liked}
      >
        {liked ? <HeartFilledIcon size={18} /> : <HeartIcon size={18} />}
      </button>
    </div>
  )
}

export function ArtistLink({ name }: { name: string }) {
  return <Link to={`/search?q=${encodeURIComponent(name)}`}>{name}</Link>
}
