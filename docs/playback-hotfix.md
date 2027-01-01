# WEST Playback Hotfix — Technical Documentation

**Branch:** `playback-hotfix` (based on `main`, v0.5.31 / versionCode 47)
**Date:** 30 December 2026
**Scope:** Playback/streaming reliability only. No UI, branding, or feature changes.

---

## TL;DR (Hinglish)

Gaana bajne ka ek hi main reason nikla: **YouTube ab zyada tar anonymous player
requests ko `LOGIN_REQUIRED` ("confirm you're not a bot") se reject kar raha hai.**
WEST ka resolver sirf VISIONOS + ANDROID_VR try karta tha, dono fail hone par song
error pe atak jata tha — koi recovery nahi thi.

Is hotfix mein:
1. Resolver ab **4 anonymous clients** try karta hai (VISIONOS → ANDROID_VR → ANDROID → IOS) + visitorData ke bugs fix kiye.
2. Agar Google account signed-in hai (Settings → WEST account), toh sab fail hone par **signed-in request** (OAuth Bearer) se stream resolve hota hai — bina PO token, bina kisi naye dependency ke.
3. Player ab **errors pe khud recover** karta hai (expired/stale stream URL → fresh URL re-resolve).
4. Ring buffer ab **URL expiry respect** karta hai — purana expire hua URL dobara serve nahi hota.
5. Consent chahiye ho toh notification se ek tap mein Google consent khulta hai.

Kuch bhi remove/rewrite nahi hua. DSP (Studio Audio/EQ) pehle se hi safe tha —
woh chheda nahi gaya.

---

## 1. Audit summary (all 18 branches)

| Branch | Last commit | vs main | Notes |
|---|---|---|---|
| `main` | 2026-12-13 | baseline | v0.5.31 "Winter Wonderland" (versionCode 47) |
| `release/v0.5.32-candidate` | 2026-12-14 | +19 | account/Insights work, **built on top of main** |
| `release/v0.5.32-insights` | 2026-12-14 | +22 | same line, RC4 insights sync |
| `release/v0.5.32-spotify` | 2026-12-14 | +23 | same line, Spotify PKCE imports |
| `west-v0.5.32-account-hotfix` | 2026-12-14 | +17 | same line, sign-in UX fixes |
| `release/v0.5.11` (v0.5.10) | 2026-11-29 | −250 | last "known good" release |
| `release/v0.5.10`, `plugin-write-test` | 2026-11-28 | −276 | icon bump, same content |
| `west-signed-build` | 2026-11-27 | −284 | signed APK build (no code change) |
| `release/v0.5.7-final` | 2026-11-26 | −290 | immersive HD UI |
| `test-write-access` | 2026-11-27 | −277 | share card merge |
| `test-write-perm-check` | 2026-11-26 | −290, +2 | test cleanup only |
| `feature/in-app-self-update` | 2026-11-25 | −328, +1 | updater fix |
| `release/v0.5.5` | 2026-11-25 | −327 | first release line |
| `docs/professional-readme` | 2026-11-29 | −271 | README only |
| `west-cloudflare-v0.5.27` | 2026-12-02 | −96 | Cloudflare gateway experiment |
| `west-together-v0.5.29-android-test` | 2026-12-02 | −86 | Together party test |
| `west-v0.5.29-maintenance-docs` | 2026-12-02 | −75 | config/docs |

### Key structural findings

- **`innertube/` module is byte-identical** between `release/v0.5.11` and `main`
  (`git diff --stat` empty). The VISIONOS resolver shipped in the initial commit
  (2026-10-02) and was never changed.
- The `app/.../audio/` DSP package (`StudioAudioProcessor.kt`, `StudioDspCore.kt`,
  `ImmersiveAudio.kt`) is **new since the working release** (added 2026-12-07…13).
- `PlayerService.kt` changed +261/−70 since v0.5.11 (Together party mode, DSP,
  Winter theme, queue changes).
- The v0.5.32 branches only touch account/sign-in/Insights — **not** playback.

### Conclusion on baseline

`main` is the correct baseline: it is a strict ancestor of all v0.5.32 branches
(ahead:0 behind:0 checks out) and contains no playback-logic regressions versus
the release branches. The breakage is **not** a bad merge; it is server-side.

---

## 2. Root cause (verified with live requests)

The resolver inside `ResolvingDataSource` calls `Innertube.player()`, which used
exactly one client (VISIONOS) and one fallback (ANDROID_VR). Live testing on
2026-12-30 with the exact request the app sends:

| Video | VISIONOS (no visitorData) | VISIONOS (with visitorData) | ANDROID_VR | ANDROID | IOS |
|---|---|---|---|---|---|
| `dQw4w9WgXcQ` | OK (27 formats) | OK | OK | OK | OK |
| `9bZkp7q19f0` | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** |
| `JGwWNGJdvx8` | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** |
| `kXYiU_JCYtU` | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** | **LOGIN_REQUIRED** |

- Normal music videos now answer `LOGIN_REQUIRED` on anonymous requests
  (YouTube bot-check). A small set of heavily-cached videos still works.
- `WEB_REMIX`/`TVHTML5` return formats **without** direct URLs (signatureCipher
  only) — useless for playback, so they are not part of the anonymous chain.
- The only reliable unauthenticated path is the ANDROID-family/IOS/VISIONOS
  clients, and even those are being progressively bot-checked.
- The app's old code only retried visitorData on `LOGIN_REQUIRED` **of the
  primary client**, then went straight to ANDROID_VR and gave up. There was no
  further fallback and no error recovery in `PlayerService` (no
  `onPlayerError`), so a failed song stayed dead until the user tapped another.

Secondary defects found in the same path:

1. `"visitorData": "${visitorData ?: ""}"` serialized an **empty string** into
   the JSON payload when the homepage scrape failed — the endpoint then rejects
   the request outright (empty visitorData is worse than no field).
2. The URL ring buffer in `createDataSourceFactory()` cached `(videoId → url)`
   with **no expiry awareness**. googlevideo URLs expire (~6 h); a retry of the
   same song served the dead URL again until two other songs evicted it.
3. `onPlayerError` was not overridden — no automatic recovery at all.

---

## 3. Fixes implemented

### 3.1 `innertube/src/main/kotlin/it/vfsfitvnm/innertube/requests/Player.kt` (rewritten)

- **Client chain:** VISIONOS (unchanged config) → ANDROID_VR → ANDROID → IOS.
  The client that last succeeded is tried first (kept in a `@Volatile` var).
- **visitorData hygiene:** the payload only includes a non-blank visitorData
  value (bug #1 fixed); the same value is also sent as `X-Goog-Visitor-Id`.
- **One visitorData refresh + retry** when a response is not usable, instead of
  the old LOGIN_REQUIRED-only retry.
- **Signed-in fallback (new):** `Innertube.authTokenProvider` (suspend lambda).
  When every anonymous client fails, the resolver calls the provider and retries
  the player request as **WEB_REMIX with `Authorization: Bearer <token>`**, then
  ANDROID with the same token. This is the standard ytmusicapi-style OAuth
  playback path — it needs no PO token and no new dependencies.
- All requests keep the same `X-Goog-FieldMask`, timeouts, and
  `signatureTimestamp = 20717` as before (verified accepted by the endpoint).

### 3.2 `innertube/src/main/kotlin/it/vfsfitvnm/innertube/Innertube.kt`

- Added `var authTokenProvider: (suspend () -> String?)? = null` (default null =
  guest behaviour identical to before).

### 3.3 `app/src/main/kotlin/it/vfsfitvnm/vimusic/service/PlayerService.kt`

- **Token wiring (onCreate):** `Innertube.authTokenProvider` is set from the
  Google account obtained via `GoogleSignIn.getLastSignedInAccount()` (the
  account users already sign into under Settings → WEST account) using
  `GoogleAuthUtil.getToken(context, account, "oauth2:https://www.googleapis.com/auth/youtube")`
  — the exact pattern `GoogleLibrary.kt` already uses for Drive. No new
  dependency, no new sign-in screen.
- **Consent notification:** if Google needs one-time consent for the YouTube
  scope (`UserRecoverableAuthException`), a notification is posted
  (`AuthNotificationId = 1003`); one tap opens Google's consent screen.
- **Expired-URL ring buffer fix (bug #2):** entries now store
  `(videoId, uri, expiry)`; expiry is parsed from the URL's `expire=` parameter
  and entries are only served with a 5-minute safety margin.
- **Automatic error recovery (bug #3):** `onPlayerError()` re-prepares the
  player once per song per 30 s window (bounded map, skipped while a WEST
  Together party is active — party mode has its own recovery). A re-prepare
  re-runs stream resolution, which now walks the full chain for a fresh URL.

### 3.4 Not changed (deliberately)

- `StudioAudioProcessor` / `StudioDspCore`: audited, **already safe** —
  `onConfigure()` returns `AudioFormat.NOT_SET` for anything that is not
  16-bit stereo PCM, so the processor is bypassed for unsupported formats.
  No change needed.
- All UI, Compose screens, Winter/Together/Insights features, database schema,
  manifest, signing, and versioning: untouched.
- No authentication is *required* to play: guests keep the anonymous chain and
  only lose playback on videos where YouTube itself demands a signed-in
  request. The account path is a fallback, not a gate.

---

## 4. Verification


### Build & tests (verified in this sandbox)

| Check | Result |
|---|---|
| `./gradlew :app:assembleDebug` (JDK 17, Gradle 7.4, AGP 7.3.0, compileSdk 34) | **BUILD SUCCESSFUL** (4m 38s) |
| `./gradlew :app:testDebugUnitTest` | **520 unit tests: 0 failed, 0 skipped** |
| Kotlin compilation (`:innertube:compileKotlin`, `:app:compileDebugKotlin`) | clean, no warnings from changed files |
| Debug APK | produced (≈ 39.7 MB), see APK output below |
| AndroidManifest / service config | unchanged — `PlayerService` keeps `foregroundServiceType="mediaPlayback"`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permission already present |
| Dependency changes | **none** (play-services-auth 20.7.0 already provided `GoogleAuthUtil`) |

Live resolver verification (from sandbox, 2026-12-30): the request shapes used
by the new chain were tested directly against
`https://www.youtube.com/youtubei/v1/player`. VISIONOS/ANDROID_VR/ANDROID/IOS
all return `OK` + direct audio URLs for non-bot-checked videos; videos flagged
by the bot-check return `LOGIN_REQUIRED` for every anonymous client, which the
signed-in fallback now covers.

### APK output

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (built from
  `playback-hotfix`, versionName 0.5.31 / versionCode 47 as in `main`).
- Not a release build: signed with the debug key, for testing only. The signed
  release is produced by CI on the version bump (see the v0.5.32 release).

---

## 5. Known limitations / on-device testing checklist

Cannot be verified without a physical device (documented, not claimed fixed):

1. **Signed-in playback:** install APK → Settings → WEST account → sign in with
   Google (one consent tap via notification if prompted) → play any song that
   previously failed. The `logcat` line to look for:
   `PlayerResolver: HTTP 200 from WEB_REMIX-auth`.
2. **Guest playback:** without sign-in, behaviour matches old releases; some
   videos may still be `LOGIN_REQUIRED` (YouTube's decision, not a bug).
3. **Background playback:** play → lock screen → song must continue; check
   media notification and lock-screen controls.
4. **Expired URL recovery:** play a song, force airplane mode ~10 s, disable it
   → `PlayerService: Attempting playback recovery` in logcat, playback resumes.
5. **DSP:** toggle Studio Audio presets while playing — no silence/stutter on
   any format (processor is bypassed for non-16-bit-stereo PCM).

## 6. Recommended next steps

1. Merge `playback-hotfix` → `main` after device verification.
2. Consider a CI job that smoke-tests the player resolver daily (the
   `[PlayerResolver]` log lines make failures visible) so future YouTube-side
   changes are caught within a day.
3. If YouTube tightens the anonymous bot-check further, the next escalation is
   a PO-token provider (needs a JS BotGuard runtime — deliberately not added
   here to avoid new dependencies).
4. The four `v0.5.32-*` branches are commits ahead of `main`; rebase/merge them
   after this hotfix lands so account work continues on a playing app.
