# WEST and BitChord comparison

This is an Android source audit of WEST at 1312f6e and BitChord at 06b6585. It covers the main user flows, service dependencies, and validation gaps. A source or README feature is not evidence that it works on every device.

| Area | WEST | BitChord | What WEST should improve |
|---|---|---|---|
| First launch | Optional Google or guest access followed by explicit language, artist, mood, and song choices | Account-led onboarding, with a guest path | Make WEST's taste choices easier to scan and provide distinct selected, loading, and empty states |
| Account menu | Profile avatar, Google account chooser, separate local libraries, Settings, Insights | Account selector, active channel, add/manage actions and a transition journal | Move Sign out under account settings and test switch cancellation, process death and recovery |
| Sync and backup | Automatic WEST Cloud playlist/favourite sync through staging D1. Optional quiet Drive backup requires existing access | Separate Drive consent, device selection, scheduled backups and explicit restore | Test first login, offline edits and two-device recovery. Add a compact sync status before expanding data types |
| Discovery and Search | Top Picks, Moodspace, taste profiles and a 48-hour played-from-search list | Home, Explore and Radio, plus source and account integrations | Confirm artist artwork resolves on weak networks and keep search fast on resume |
| Player and queue | Media3, smart queue, mini-player, lyrics and Audio Studio | Gapless/crossfade, experimental Automix, queue tooling, animated artwork and multiple lyrics providers | Verify recovery and transitions on real tracks. Put commonly used controls within reach |
| Audio settings | Playback settings and capability-based spatial controls | Separate Wi-Fi/mobile quality, pluggable sources, lossless with compatible sources and USB DAC mode | Consider separate network quality preferences after validating supported streams. Require real hardware evidence for any lossless, Atmos or bit-perfect label |
| Library and offline | Local music, playlists, Spotify playlist import and cache management | Downloads with metadata, local library, Spotify account integration and more sources | Improve storage visibility and test large playlist import, offline playback and restore before expanding integrations |
| Sharing and social | Link/file playlist sharing, branded invites and Together over Durable Objects | Listen Together, with separate Party backend, plus Discord presence and scrobbling | Verify sender/receiver links and room rejoin. Keep optional integrations behind a clear user choice |
| Design and accessibility | WEST branding, floating navigation, Winter effects, Insights and Wrapped | Frosted navigation, artwork themes and broader player UI | Use a shared visual language, stronger selection contrast and consistent Back/Skip actions. Test large fonts, TalkBack and reduced motion |
| Release scope | Android test build plus separate staging services | Android and additional TV, Wear and Web source modules | Keep WEST's Android release focused until login, sync, navigation and playback pass on devices |

## Priority order

1. Improve onboarding and move Sign out into Account settings.
2. Validate login, account isolation, cross-device sync, offline retries and Search resume on physical phones.
3. Improve download controls and expose supported playback settings more clearly.
4. Evaluate audio source extensibility, network-specific quality and queue transition features as independent projects.

## References

- WEST implementation at [1312f6e](https://github.com/adarsh01-cyber/WEST/tree/1312f6e53bc650311ae30a1df8a85697472458e2).
- BitChord's [feature list](https://github.com/kushagrasinghx/BitChord/blob/06b658585891248bb7dafa117000b22540a96673/README.md), [Drive backup implementation](https://github.com/kushagrasinghx/BitChord/tree/06b658585891248bb7dafa117000b22540a96673/app/src/main/java/com/music/bitchord/data/backup) and [account transitions](https://github.com/kushagrasinghx/BitChord/tree/06b658585891248bb7dafa117000b22540a96673/app/src/main/java/com/music/bitchord/auth).
