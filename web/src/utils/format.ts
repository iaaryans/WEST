// Small formatting helpers shared across the app.

export function formatDuration(sec: number | undefined | null): string {
  if (sec == null || !isFinite(sec) || sec < 0) return '-:--'
  const s = Math.floor(sec % 60)
  const m = Math.floor((sec / 60) % 60)
  const h = Math.floor(sec / 3600)
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  return `${m}:${String(s).padStart(2, '0')}`
}

/** "3.4M subscribers" style counts. */
export function formatCompact(n: number | undefined | null): string {
  if (n == null) return ''
  if (n >= 1_000_000_000) return `${(n / 1_000_000_000).toFixed(1)}B`
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M`
  if (n >= 1_000) return `${(n / 1_000).toFixed(1)}K`
  return String(n)
}

export function formatListLength(totalSec: number, count: number): string {
  const dur = formatDuration(totalSec)
  if (totalSec >= 3600) return `${count} songs • ${dur}`
  return `${count} songs • ${dur}`
}

/** YouTube thumbnails: request the largest square artwork (matches Android 512px use). */
export function artwork(thumbnail?: string, size = 544): string | undefined {
  if (!thumbnail) return undefined
  return thumbnail.replace(/w\d+-h\d+/, `w${size}-h${size}`).replace(/=s\d+/, `=s${size}`)
}

export function parseDurationText(text?: string): number | undefined {
  if (!text) return undefined
  const match = text.match(/^(?:(\d+):(\d+):(\d+)$)|(^(\d+):(\d+)$)/)
  if (!match) return undefined
  if (match[1]) return Number(match[1]) * 3600 + Number(match[2]) * 60 + Number(match[3])
  return Number(match[4]) * 60 + Number(match[5])
}

export function formatDate(ts: number): string {
  return new Date(ts).toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' })
}

export function formatRelative(ts: number): string {
  const diff = Date.now() - ts
  const minutes = Math.floor(diff / 60_000)
  if (minutes < 1) return 'Just now'
  if (minutes < 60) return `${minutes} min ago`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} hr${hours === 1 ? '' : 's'} ago`
  const days = Math.floor(hours / 24)
  if (days < 30) return `${days} day${days === 1 ? '' : 's'} ago`
  return formatDate(ts)
}
