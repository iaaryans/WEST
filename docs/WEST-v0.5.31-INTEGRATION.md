# WEST v0.5.31 review notes

The development branch builds WEST v0.5.31, version code 47.

- Home uses the original WEST launcher artwork and artwork-driven Dynamic backdrop. The 15-day seasonal experience is disabled.
- Settings has section search and an account page. The Home profile menu opens near the top. Sign-out is available in Account settings.
- Onboarding covers languages, artists, moods, and optional songs.
- Search shows songs played from Search for 48 hours. Search pinning is removed. Navigation no longer resets merely because WEST returns from the background.
- Playlist sharing sends a short WEST link when publishing succeeds and a portable file otherwise. Previously shared compressed links remain importable. Together supports branded HTTPS invitations.
- Persistent Queue checkpoints the playing position and shuffle setting. Playback settings display available stream format metadata.
- The test package supports Google sign-in and automatic playlist and favourite sync with WEST Cloud staging. Account settings shows sync status, last successful sync and a reconnect action when necessary. Existing Drive access can support an additional backup.

## Verification and release status

The last application-code CI run passed the Android build, unit tests, lint, and emulator Home smoke test. Physical-phone playback recovery, account switching, and two-device sync are pending. Live sharing previews depend on the website deployment.

Google sign-in and WEST Cloud are scoped to the test APK, whose package ID ends in .winter2026. Production credentials, production Cloud configuration and production release are outside this branch's verified scope.

The west-cloud Worker expects a D1 binding named DB with schema.sql applied and GOOGLE_CLIENT_ID matching the Google token audience. Its local test can be run with node --test cloudflare/west-cloud/library.test.mjs using Node 24.
