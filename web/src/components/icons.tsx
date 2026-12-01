// WEST icon set — inline SVGs matching the Android app's visual language
// (filled bars, rounded strokes).

interface IconProps {
  size?: number
  className?: string
}

function svg(path: JSX.Element, size = 24, className = 'icon') {
  return (
    <svg
      className={className}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      {path}
    </svg>
  )
}

export const HomeIcon = ({ size, className }: IconProps) =>
  svg(<path d="M3 10.5 12 3l9 7.5V21h-6v-6h-6v6H3z" />, size, className)

export const SearchIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <circle cx="10.5" cy="10.5" r="6.5" />
      <path d="m16 16 5 5" />
    </>,
    size,
    className
  )

export const MoodIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M8.5 14.5c.9 1.2 2.1 1.8 3.5 1.8s2.6-.6 3.5-1.8" />
      <path d="M9 9.5h.01M15 9.5h.01" strokeWidth="2.6" />
    </>,
    size,
    className
  )

export const LibraryIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M4 4h3v16H4zM9 4h3v16H9z" />
      <path d="m14 5 4.5 15" />
    </>,
    size,
    className
  )

export const StatsIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M4 20V10M10 20V4M16 20v-7M22 20H2" />
    </>,
    size,
    className
  )

export const SettingsIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <circle cx="12" cy="12" r="3" />
      <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06A1.65 1.65 0 0 0 4.6 15a1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06A1.65 1.65 0 0 0 9 4.6 1.65 1.65 0 0 0 10 3.09V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z" />
    </>,
    size,
    className
  )

export const PlayIcon = ({ size, className }: IconProps) =>
  svg(<path d="M8 5.5v13l11-6.5z" fill="currentColor" stroke="none" />, size, className)

export const PauseIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <rect x="6" y="5" width="4" height="14" rx="1.2" fill="currentColor" stroke="none" />
      <rect x="14" y="5" width="4" height="14" rx="1.2" fill="currentColor" stroke="none" />
    </>,
    size,
    className
  )

export const NextIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M5 5.5v13l9-6.5z" fill="currentColor" stroke="none" />
      <path d="M18 5v14" />
    </>,
    size,
    className
  )

export const PrevIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M19 5.5v13l-9-6.5z" fill="currentColor" stroke="none" />
      <path d="M6 5v14" />
    </>,
    size,
    className
  )

export const ShuffleIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M2 7h4l4 10h4M2 17h4l2.5-6.2M13.5 13.8 15 17h4" />
      <path d="m15 5 2 2-2 2M19 5l2 2-2 2M17 3v8" />
    </>,
    size,
    className
  )

export const LoopIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M17 3l4 4-4 4" />
      <path d="M21 7H8a4 4 0 0 0-4 4" />
      <path d="M7 21l-4-4 4-4" />
      <path d="M3 17h13a4 4 0 0 0 4-4" />
    </>,
    size,
    className
  )

export const QueueIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M4 6h10M4 12h10M4 18h10" />
      <path d="M18 5.5v13l4-2.5z" fill="currentColor" stroke="none" />
    </>,
    size,
    className
  )

export const HeartIcon = ({ size, className }: IconProps) =>
  svg(
    <path d="M12 21s-7.5-4.7-9.7-9.3C.7 8 2.7 4.5 6 4.5c2.2 0 3.8 1.2 4.7 2.8.9-1.6 2.5-2.8 4.7-2.8 3.3 0 5.3 3.5 3.7 7.2C19.5 16.3 12 21 12 21z" />,
    size,
    className
  )

export const HeartFilledIcon = ({ size, className }: IconProps) =>
  svg(
    <path
      d="M12 21s-7.5-4.7-9.7-9.3C.7 8 2.7 4.5 6 4.5c2.2 0 3.8 1.2 4.7 2.8.9-1.6 2.5-2.8 4.7-2.8 3.3 0 5.3 3.5 3.7 7.2C19.5 16.3 12 21 12 21z"
      fill="currentColor"
    />,
    size,
    className
  )

export const CloseIcon = ({ size, className }: IconProps) =>
  svg(<path d="M6 6l12 12M18 6L6 18" />, size, className)

export const ExpandIcon = ({ size, className }: IconProps) =>
  svg(<path d="M9 4H4v5M15 20h5v-5M20 9V4h-5M4 15v5h5" />, size, className)

export const VolumeIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M11 5 6 9H2v6h4l5 4z" fill="currentColor" stroke="none" />
      <path d="M15.5 8.5a5 5 0 0 1 0 7M18 6a8.3 8.3 0 0 1 0 12" />
    </>,
    size,
    className
  )

export const MutedIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M11 5 6 9H2v6h4l5 4z" fill="currentColor" stroke="none" />
      <path d="m16 9 5 6M21 9l-5 6" />
    </>,
    size,
    className
  )

export const LyricsIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M5 4h14M5 9h14M5 14h8M5 19h6" />
    </>,
    size,
    className
  )

export const PlusIcon = ({ size, className }: IconProps) =>
  svg(<path d="M12 5v14M5 12h14" />, size, className)

export const TrashIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13" />
    </>,
    size,
    className
  )

export const ChevronDownIcon = ({ size, className }: IconProps) =>
  svg(<path d="m6 9 6 6 6-6" />, size, className)

export const ChevronLeftIcon = ({ size, className }: IconProps) =>
  svg(<path d="m15 18-6-6 6-6" />, size, className)

export const AlertIcon = ({ size, className }: IconProps) =>
  svg(
    <>
      <path d="M12 3 2 21h20z" />
      <path d="M12 10v5M12 17.5h.01" strokeWidth="2.4" />
    </>,
    size,
    className
  )

/** The WEST wordmark with its red sound-wave — an SVG rendition of the launcher tile. */
export function WestLogo({ height = 28 }: { height?: number }) {
  return (
    <svg height={height} viewBox="0 0 120 40" fill="none" aria-label="WEST">
      <g fill="currentColor">
        <text x="40" y="29" fontFamily="Arial, Helvetica, sans-serif" fontWeight="800" fontSize="26" letterSpacing="1">
          WEST
        </text>
      </g>
      <g fill="#fa2d48">
        <rect x="2" y="14" width="4" height="12" rx="2" />
        <rect x="9" y="10" width="4" height="20" rx="2" />
        <rect x="16" y="6" width="4" height="28" rx="2" />
        <rect x="23" y="10" width="4" height="20" rx="2" />
        <rect x="30" y="14" width="4" height="12" rx="2" />
      </g>
    </svg>
  )
}
