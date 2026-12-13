# WEST v0.5.31 — The Connected Update

*Your music. Your taste. Your world.*

The development branch builds WEST v0.5.31, version code 47.

- Home uses the original WEST launcher artwork and artwork-driven Dynamic backdrop. The 15-day seasonal experience is disabled.
- Settings has section search and an account page. The Home profile menu opens near the top. Sign-out is available in Account settings.
- Onboarding covers languages, artists, moods, and optional songs.
- Search shows songs played from Search for 48 hours. Search pinning is removed. Navigation no longer resets merely because WEST returns from the background.
- Playlist sharing sends a canonical HTTPS WEST link with a fixed 16-character ID when publishing succeeds and a portable file otherwise. Invalid or legacy outgoing URLs are rejected. The website preview uses validated track artwork with a branded fallback. Previously shared compressed links remain importable. Together supports branded HTTPS invitations.
- Persistent Queue checkpoints the playing position and shuffle setting. Playback settings display available stream format metadata.
- The test package supports Google sign-in and automatic playlist and favourite sync with WEST Cloud staging. Account settings shows sync status, last successful sync and a reconnect action when necessary. Existing Drive access can support an additional backup.

## Verification and release status

Application-code commit `d26181d` passed the [Android CI run 49131539878](https://github.com/adarsh01-cyber/WEST/actions/runs/49131539878), including the build, unit tests, lint and emulator smoke test. Physical-phone playback recovery, account switching, and two-device sync are pending. Live sharing previews depend on the website deployment.

Google sign-in and WEST Cloud are scoped to the test APK, whose package ID ends in .winter2026. Production credentials, production Cloud configuration and production release are outside this branch's verified scope.

The west-cloud Worker expects a D1 binding named DB with schema.sql applied and GOOGLE_CLIENT_ID matching the Google token audience. Its local test can be run with node --test cloudflare/west-cloud/library.test.mjs using Node 24.

## Production release gates

- [x] Configure v0.5.31 / version code 47.
- [x] Verify latest application-code Android CI.
- [x] Finalize release title and document scope (Winter visuals disabled; original icon retained).
- [ ] Deploy Netlify playlist and Together functions, preserve the existing website and verify preview metadata, API round-trip and Android App Links.
- [ ] Verify production Google OAuth client, package/signing certificate, D1 schema and Worker configuration without exposing credentials or modifying Together room infrastructure.
- [ ] Test signed APK on physical phones: guest/login, account isolation, offline edits, cross-device sync, playback resume, share/import and Together join/rejoin.
- [ ] Review upstream changes and obtain maintainer approval before merge.
- [ ] Build and verify the production-signed APK and checksum; publish only after release gates pass.

Do not describe staging-only Cloud functionality as publicly available or claim WhatsApp previews are live before deployment. Keep the current branch name for existing CI and review references.
