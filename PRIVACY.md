# WEST Privacy Notice

Updated 14 December 2026 — WEST v0.5.32 RC5. This describes the inspected application and repository service design; third-party providers have separate policies and operational retention settings.

## Local data

WEST stores playlists, favorites, listening history, listening statistics, preferences, queue and caches in app-private storage. On-device recommendation ranking uses local preference and listening signals. Normal listening does not require a WEST account. Manual exports are user-initiated. Connected accounts with existing Drive permission may also back up automatically. Files you export or share may persist outside WEST. Clearing app data/uninstalling removes local app data, not previously exported files or server-side copies.

## WEST Cloud and Insights

Google sign-in links a Google account identifier to a WEST Cloud account. WEST verifies the Google ID token and syncs playlists, favourites and song metadata using a Cloudflare Worker and D1. Guest listening does not require sign-in.

In Settings → Privacy & history, **Sync listening history & Insights** starts automatically after sign-in or on opening the update while signed in, unless you already turned it off for this account on this device. It merges existing and future recorded sessions, including song details, artist and album credits, timestamps, listening duration and play-count decisions. Selected moods and genres also sync. Other devices using the same account can restore these data unless sync is disabled there. Charts, streaks and Wrapped are calculated locally. Audio files are not included.

Turning sync off stops new exchanges after any request already in flight. Local plays recorded while sync is off are eligible when it is enabled again. Turning it off, signing out, or uninstalling does not delete the cloud copy. Use Settings → Privacy & history → Incognito listening to exclude private plays from Insights and pause Insights transfers. This does not hide streaming requests from music providers or prevent explicit playlist and favourite updates.

## Network features

| Feature | Data and destination |
| --- | --- |
| Streaming, search and artwork | Catalog queries, media requests and related network metadata are sent to YouTube Music/Google services. |
| Lyrics | Track lookup information may be sent to YouTube Music and KuGou. |
| Spotify import | Public links work without signing in. Optional Spotify sign-in requests read-only access to your library and private playlists. WEST keeps the access token in memory for the session. Track and artist names from the selected collection are sent to the music catalogue to find matches. Confirmed imports become WEST playlists or favourites and follow WEST Cloud sync settings. Disconnecting clears the local session. You can revoke access in Spotify account settings. |
| Updates | GitHub receives release checks and APK/checksum download requests. Installation requires user confirmation. |
| Optional Gemini search | Explicitly submitted search text is sent to the configured backend and Gemini service; successful responses may be cached briefly by the backend. Provider limits and policies apply. |
| Together | Nickname, room/member identifiers, queue metadata, playback state and timing/control messages are exchanged with the production Cloudflare service or legacy Render authority. Network metadata may be processed by providers. Member tokens authorize sessions and are hashed by the v2 server; never share tokens. |
| Online playlist sharing | The selected playlist name and track metadata are uploaded to the configured Netlify service when online publishing succeeds. Anyone with the resulting link can read the unlisted snapshot; it is not private. |

New Together rooms have a six-hour logical lifetime. Membership recovery credentials can be encrypted in Android Keystore on API 23+. The room backend has expiry cleanup; provider logs and backups may have their own retention. The repository's online playlist-sharing function has no explicit expiry or deletion mechanism; do not assume online shared playlists automatically expire. Users should avoid sharing private or sensitive playlist names or metadata.

## Optional analytics and diagnostics

Analytics are off by default. If enabled, WEST sends usage events such as `app_started` and `song_played` to Aptabase (EU endpoint), together with a session identifier, timestamp, Android version, device model, language, app version/build and SDK/debug metadata. The inspected playback and startup event calls do not attach track titles or identifiers. Disabling analytics stops new event submissions; it does not promise deletion of previously transmitted data.

Local crash reporting is also off by default. When enabled it stores a bounded last-crash report (version, exception class and stack frames) on the device. It is not automatically uploaded; sharing is user-initiated. Review diagnostic material before sharing it.

## Controls and questions

Use in-app settings to disable optional analytics, crash reports and automatic update checks, and manage local history/cache or backups. Avoid optional network features if you do not want their associated data transmitted. For privacy questions or deletion requests concerning shared server data, contact a repository maintainer privately; deletion support depends on the service and is not guaranteed by the current app. Do not include private data in public GitHub issues. For vulnerabilities see [SECURITY.md](SECURITY.md).

Third-party services may receive IP addresses and ordinary connection metadata and apply their own policies. This notice does not guarantee zero logging, anonymity, regulatory compliance or a particular third-party retention period.
