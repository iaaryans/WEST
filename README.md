<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./app/src/main/res/drawable-nodpi/west_logo_full_light.png" />
    <source media="(prefers-color-scheme: light)" srcset="./app/src/main/res/drawable-nodpi/west_logo_full_dark.png" />
    <img src="./app/src/main/res/drawable-nodpi/west_logo_full_dark.png" width="360" alt="WEST" />
  </picture>

  <p><b>A fast, modern, open-source music client for YouTube Music.<br/>Built with Kotlin and Jetpack Compose.</b></p>

  <p><i>Straight Outta The Cloud.</i></p>

  <p>
    <a href="https://github.com/iaaryans/WEST/releases/latest"><img src="https://img.shields.io/github/v/release/iaaryans/WEST?label=latest%20release" alt="Latest release" /></a>
    <a href="./LICENSE"><img src="https://img.shields.io/badge/license-GPL%20v3-blue" alt="License: GPL v3" /></a>
    <img src="https://img.shields.io/badge/platform-Android%205.0%2B-3DDC84" alt="Android 5.0+" />
    <a href="https://github.com/iaaryans/WEST/actions/workflows/android.yml"><img src="https://github.com/iaaryans/WEST/actions/workflows/android.yml/badge.svg" alt="CI status" /></a>
  </p>
</div>

---

## About

WEST is a free, ad-free Android music client that streams from YouTube Music. It started as a rework of [ViMusic](https://github.com/vfsfitvnm/ViMusic) and grew into its own player: reliable playback, a personalized Home, mood-based discovery, listening statistics with a Wrapped-style annual summary, Spotify playlist import, branded song share cards, and a built-in updater that fetches new versions straight from GitHub Releases.

No account is required. Your local playlists and listening history stay on the device. Optional analytics are off by default in v0.5.28; Gemini sends explicitly submitted search text to the configured service. Together transmits room and playback information to its backend.

The 0.5.29 candidate adds Together rooms with six-character invitations and a synchronized queue. See the [candidate verification notes](docs/together-production-candidate.md) for its rollout status.

## Download

| | |
| --- | --- |
| **Latest release** | [**WEST v0.5.27**](https://github.com/iaaryans/WEST/releases/latest) — 2 December 2026 |
| **Direct APK** | [`WEST-v0.5.27.apk`](https://github.com/iaaryans/WEST/releases/download/v0.5.27/WEST-v0.5.27.apk) (~6 MB, signed, R8-optimized) |
| **Checksum** | [`SHA256-v0.5.27.txt`](https://github.com/iaaryans/WEST/releases/download/v0.5.27/SHA256-v0.5.27.txt) |
| **Requires** | Android 5.0 (API 21) or newer |

**Install:**

1. Download `WEST-v0.5.27.apk` from the release page.
2. Open it on your device and allow installs from that source when Android asks.
3. Launch WEST and start listening.

Already installed? The in-app updater detects new releases automatically — see [Updating](#updating).

## Features

### Discovery and browsing

- **Home** — quick picks, recents, personalized shelves and shortcuts to artists, albums and playlists.
- **Moodspace** — a dedicated tab for mood-based listening: Happy, Chill, Focus, Workout, Night Drive and more, with live shelves and fallback categories.
- **WEST Intelligence** — on-device recommendations built from your taste profile, listening history, favorites and feedback. No cloud model, no account, nothing leaves your phone.
- **First-launch personalization** — pick languages, favorite artists, songs and moods to cold-start your recommendations (fully skippable, editable later).
- **Timed mixes** — duration-bounded mixes assembled from your library, with remix and ending options.
- **Search** — online catalog search with suggestions, saved and pinned queries, library and listening-history search, and voice input.

### Playback

- Media3/ExoPlayer streaming with background playback and notification controls.
- Persistent queue that survives restarts, with reordering, shuffle and loop modes.
- **Hybrid Smart Queue** — playing a search result seeds a full queue and asynchronously discovers related tracks, ranked to your taste.
- Sleep timer, skip silence and volume normalization.
- **Immersive player** — expanded view with HD artwork (800–1440 px) shared between backdrop and cover, animated controls and reduced-motion support.
- Lyrics from YouTube Music plus synchronized lyrics from KuGou, with manual edits.

### Library and sharing

- Favorites, local playlists, albums and artists, with drag-to-reorder.
- **Spotify playlist import** — paste a public playlist link and WEST matches every track to YouTube Music automatically.
- **Branded song share cards** — every share generates a 1080 × 1350 PNG card with artwork, title, artist and a public track link.
- **Playlist sharing** — send the full track list with YouTube Music links via the Android share sheet.
- Full database backup and restore from Settings.

### Insights and Wrapped

- **Listening statistics** — trends, streaks, top songs, artists and albums, and a calendar heatmap.
- **WEST Wrapped** — a shareable annual summary card with the official WEST wordmark.

### Platform

- Light, dark and dynamic (Material You) themes — Dynamic is the default.
- Audio cache with offline playback of fully cached tracks.
- In-app updater with background release notifications.
- Android TV launcher support and Android Auto media browser integration.
- TalkBack accessibility, reduced-motion mode and hardware-keyboard search support.

## Updating

WEST checks for new releases on launch and resume, polls while the app is in the foreground, and can run periodic background checks with a notification when a new version drops. Updates are downloaded through the app and installed with your confirmation — nothing is installed silently. A manual check is always available in **Settings → About → Check for updates**.

## Together, privacy and reliability

- Together uses a single Render room authority. Cloudflare optionally proxies room previews and WebSockets, with direct Render fallback. Rooms are not yet durable across Render restarts.
- Optional Gemini search refines catalog queries. Provider quotas apply; the backend uses a small short-lived memory cache of successful results.
- From v0.5.28, usage analytics are opt-in. Local crash reports are opt-in and shared only by the user. Storage presets preserve manual choice. The updater verifies SHA-256 and the installed signing certificate before handing the APK to Android.
- A release build requires the existing signing key and the configured `WEST_GATEWAY_URL` repository variable for Cloudflare activation.

## Technology

| | |
| --- | --- |
| Language | Kotlin |
| UI | Jetpack Compose |
| Playback | Media3 / ExoPlayer |
| Storage | Room |
| Networking | Ktor |
| Images | Coil |
| Scheduling | WorkManager |
| Min / target SDK | 21 / 34 |
| Build | JDK 17, Android Gradle Plugin 7.3 |

## Building from source

```bash
git clone https://github.com/iaaryans/WEST.git
cd WEST
./gradlew --no-daemon -PwestPreview :app:testDebugUnitTest :innertube:test :kugou:test :app:lintDebug :app:assembleDebug
```

The debug APK lands in `app/build/outputs/apk/debug/`. `-PwestPreview` builds the preview variant (`.preview` application-ID suffix); omit it for the standard debug variant.

Release APKs are built and signed by GitHub Actions: every push runs the JVM test suite, Android lint, APK compilation and verification, and every published release tag produces a signed, R8-minified APK attached to its GitHub Release.

## Release history

| Version | Released | Highlights |
| --- | --- | --- |
| [v0.5.27](https://github.com/iaaryans/WEST/releases/tag/v0.5.27) | 28 Nov 2026 | New launcher icon, update reliability, Dynamic theme default |
| [v0.5.9](https://github.com/iaaryans/WEST/releases/tag/v0.5.9) | 27 Nov 2026 | Automated signed release pipeline |
| [v0.5.8](https://github.com/iaaryans/WEST/releases/tag/v0.5.8) | 27 Nov 2026 | Branded song share cards |
| [v0.5.7](https://github.com/iaaryans/WEST/releases/tag/v0.5.7) | 26 Nov 2026 | Immersive HD artwork + the big feature wave (see below) |
| v0.5.6 | Nov 2026 | Live release detection updater — shipped in v0.5.7 |
| v0.5.5 | Nov 2026 | WEST Wrapped wordmark — shipped in v0.5.7 |
| [v0.5.4](https://github.com/iaaryans/WEST/releases/tag/v0.5.4) | 01 Oct 2026 | First public release |

### v0.5.27 — Fresh look and update reliability (28 November 2026)

- New WEST launcher icon: white rounded-square tile with the red sound-wave, including an adaptive icon and a monochrome layer for Android 13+ themed icons.
- Fixed repeated update prompts: the updater now validates the package ID, release version and increasing version code before offering an update.
- CI now rejects tag/APK version mismatches, so a release always matches its tag.
- Dynamic (Material You) theme is now the default; existing theme choices are preserved.
- Home recommendation rows simplified, and Now Playing uses themed, accessible play/pause icons.
- ([Full changelog](https://github.com/iaaryans/WEST/compare/v0.5.9...v0.5.27) · [PR #10](https://github.com/iaaryans/WEST/pull/10))

### v0.5.9 — Automated signed releases (27 November 2026)

- First release produced end-to-end by the automated signed-release pipeline: R8-minified, resource-shrunk, ~6 MB, signed with the production key.
- Ships the v0.5.8 feature set.
- ([Full changelog](https://github.com/iaaryans/WEST/compare/v0.5.8...v0.5.9))

### v0.5.8 — Song share cards (27 November 2026)

- Every song share generates a branded 1080 × 1350 card with album artwork, title, artist and a public track link — no plain-text fallback.
- Local playlists became shareable through the Android share sheet with valid YouTube Music links.
- Signed, optimized release build configuration.
- ([PR #9](https://github.com/iaaryans/WEST/pull/9))

### v0.5.7 — Immersive HD artwork and the feature wave (26 November 2026)

- Immersive player backdrop and cover now share one size-aware 800–1440 px artwork request for sharper visuals and better cache reuse.
- This release also carried the full run of earlier milestones ([PRs #1–#7](https://github.com/iaaryans/WEST/releases/tag/v0.5.7)):
  - **Spotify import** with automatic track matching
  - **Listening statistics** and the **WEST Wrapped** annual summary
  - **WEST Intelligence** recommendations and first-launch personalization
  - **Moodspace** mood-based discovery
  - **Hybrid Smart Queue** and Home Fluid 6.0 rendering work
  - The **in-app self-updater** with live release detection (v0.5.5 + v0.5.6 milestones)
- ([Full changelog](https://github.com/iaaryans/WEST/compare/v0.5.4...v0.5.7))

### v0.5.4 — First public release (1 October 2026)

- The debut release: WEST branding, reworked stream resolution with client fallbacks for reliable playback, updated YouTube Music parsers, Android 13+ compatibility and targetSdk 34.
- ([Release notes](https://github.com/iaaryans/WEST/releases/tag/v0.5.4))

## Privacy

- Playlists, queue, history, statistics and caches are stored locally in the app's private storage.
- Streaming connects directly to YouTube Music, lyrics to KuGou, playlist import to Spotify, and update checks to GitHub.
- Anonymous usage events (`app_started`, `song_played`) are sent to Aptabase (EU region). To build a completely telemetry-free variant, remove the `WestAnalytics.initialize(...)` call in `MainApplication.kt`.

## Contributing

1. Fork the repository and create a focused branch (`git checkout -b fix/short-description`).
2. Run the JVM tests, lint and a debug build before opening a PR.
3. State the device and Android version you tested on.
4. Open a pull request — contributions are accepted under GPL-3.0.

Bug reports use the issue templates in `.github/ISSUE_TEMPLATE/`.

## Acknowledgements

- [ViMusic](https://github.com/vfsfitvnm/ViMusic) by vfsfitvnm and contributors — the foundation of this project.
- All libraries listed under [Technology](#technology).
- Home and Moodspace visual attributions are documented in `HOME-EXPLORE-ATTRIBUTION.txt` and `MOODSPACE-EXPLORE-ATTRIBUTION.txt`.

## License

WEST is distributed under the **GNU General Public License v3.0** — see [`LICENSE`](./LICENSE). It contains code by vfsfitvnm and ViMusic contributors, whose copyrights remain with them.

## Disclaimer

WEST is an independent project and is not affiliated with or endorsed by YouTube, YouTube Music, Google LLC or Spotify. All trademarks belong to their respective owners.
