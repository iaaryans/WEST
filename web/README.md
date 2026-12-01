# WEST Web

The WEST web player — the same WEST experience as the Android app, in the browser
(desktop and mobile). Built with React + TypeScript + Vite, Zustand, Dexie
(IndexedDB) and the standard HTMLAudioElement / Media Session APIs.

> Straight Outta The Cloud.

## What it does

- **Home** — recents, quick picks, WEST Intelligence recommendations computed
  on-device from your listening history, and mood shortcuts.
- **Search** — the Android app's filtered searches (songs, videos, albums,
  artists, playlists) through the backend proxy, with live suggestions.
- **Moodspace** — the full YouTube Music mood taxonomy, with live mood shelves
  and playlists; plays tag your listening history with the current mood.
- **Player** — persistent bottom bar, immersive full-screen player, queue with
  reordering/removal, shuffle and loop modes, keyboard shortcuts, and OS media
  keys via the Media Session API.
- **Lyrics** — plain lyrics from YouTube Music, with time-synced lines when the
  backend finds them.
- **Library** — favorites, local playlists and full listening history, stored
  only in your browser's IndexedDB (nothing is uploaded anywhere).
- **Stats** — listening totals, a 30-day heatmap, top artists and top songs,
  all computed locally.
- **Themes** — WEST's dark, light and pure-black palettes.

## Architecture

```
web/                       React + TS frontend (this folder)
backend/webapi/            Go proxy: InnerTube search/browse/player/lyrics
                           + Range-aware audio stream relay
backend/ (rest)            Listen Together party server (unchanged)
```

Browsers cannot call YouTube Music directly: CORS blocks the InnerTube API and
googlevideo audio URLs are bound to the requesting client's IP. Every catalog
call and every audio byte therefore goes through the Go backend, which follows
the Android app's client-fallback chain when resolving streams.

## Run it (development)

You need Node.js 18+ and Go 1.22+.

1. **Start the Go backend** (from the repository root):

   ```bash
   cd backend
   JAM_ALLOWED_ORIGINS=http://localhost:5173 go run .
   ```

   It listens on `:8000` by default (`PORT` to change).

2. **Start the web app**:

   ```bash
   cd web
   npm install
   npm run dev
   ```

   Open http://localhost:5173.

The dev server automatically proxies its API calls to `http://localhost:8000`
(or set `VITE_API_BASE` — see `.env.example`).

## Production build

```bash
cd web
npm run build     # tsc --noEmit + vite build → dist/
npm run preview   # serve the built bundle locally
```

Serve `dist/` from any static host and put the Go backend behind a reverse
proxy on the same origin (or set `VITE_API_BASE` at build time to the backend's
public URL, and list that origin in the backend's `JAM_ALLOWED_ORIGINS`).

## Environment

| Variable         | Default (dev)        | Purpose                          |
| ---------------- | -------------------- | -------------------------------- |
| `VITE_API_BASE`  | `http://localhost:8000` | Backend base URL              |

Backend settings (CORS origins, rate limits, ports) are documented in
[`backend/README.md`](../backend/README.md) and set through `JAM_*`
environment variables.

## Browser playback notes

Stream resolution uses the Android app's client chain (VISIONOS → retry with
fresh visitor data → ANDROID_VR). Google gates the player endpoint from some
datacenter IP ranges with `LOGIN_REQUIRED` — on a residential connection (or
`npm run dev` on your own machine) playback resolves normally; from a datacenter
the backend reports it honestly and the player shows an error state. Cached
googlevideo URLs expire after ~6 hours; the stream proxy detects 403/429,
re-resolves and retries automatically, and the audio engine also re-requests on
error.

## Keyboard shortcuts

`Space`/`K` play-pause · `←`/`→` (or `J`/`L`) prev-next · `↑`/`↓` volume ·
`F` full-screen player · `Esc` close.

## License

GPL-3.0, like the rest of WEST. Contains code ported from the WEST Android app
(ViMusic lineage by vfsfitvnm and contributors) — see the repository's
[`LICENSE`](../LICENSE).
