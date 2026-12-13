# WEST Winter Studio | test guide

Install this APK over the previous SnowSlide test build. It uses the same test package and certificate. Long-press the WEST wordmark on Home during a winter phase. Use the snowflake menu to change preview dates and times. Preview controls do not rewrite listening history, the phone clock or time capsule deadlines.

## Motion and interaction

1. **Sliding snow.** Hold the phone tilted for a moment. The downhill end should break away first.
2. **Snow transfer.** With a song loaded and the player minimized, watch fragments land on the navigation edge. Some fragments miss the edge.
3. **Frosty balance.** Tilt to lean and slip. Return upright to recover.
4. **Wordmark.** Tap WEST to shed snow. Only the red bars pulse during playback.
5. **Weather.** Wind, speed and particle counts change over time.
6. **Reflections.** Look for moving highlights along the glass edges.
7. **Music reaction.** Playback changes the glow and speed. The pulse is decorative and does not measure BPM.
8. **Trails.** Swipe a snowbank to displace snow and leave a fading trail.
9. **Drag.** Drag Frosty sideways along the bottom safe strip. A deliberate upward swipe breaks him apart.
10. **Night.** Select Night to see the moon, stars and aurora.

## Companion and social features

11. **Living island.** Look for snow gathering, a thrown snowball and the lantern at night.
12. **Glass.** Tilt to move highlights. Touch handling is limited to snow edges so playback controls remain usable.
13. **Music weather.** A keyword heuristic uses title, album and artist text. Unmatched music uses the default weather.
14. **Easter eggs.** Tap WEST five times, double-tap Frosty or give the phone a gentle shake. Christmas midnight uses the local festival clock.
15. **Journey.** The passport shows rewards at 15, 30, 60, 120, 300 and 600 minutes. Certain effects can also appear on special dates and during playback.
16. **Together.** The shared snowball relay needs the included Cloudflare worker change. The existing server remains unchanged. The client labels the local fallback and does not send unsupported commands. A compatible server timestamps throws, limits repeat sends and excludes revoked members.
17. **Christmas picks.** A greeting and the Christmas mix use the strongest available artist signal. Starting online recommendations sends a search query to the music provider only after a tap.
18. **Farewell.** On January 2 wait for Frosty to finish forming. After a wave and suitcase sequence, tap the remaining gift to revisit the passport.
19. **Launcher icon.** The original WEST icon stays the same throughout every festival phase.
20. **Sounds.** In Frosty, enable optional effects for snow, glass and gifts. The default is off.

## Listening and sharing

21. **Passport.** A qualifying saved listening event marks its real local date. December 19 through January 2 are inclusive.
22. **Snow globe.** Turn it on in Frosty, open Now Playing, and tilt. Open lyrics to return to the normal reading surface.
23. **Frosty’s picks.** Stars uses local listening duration and artist metadata to suggest music.
24. **Capsule.** Seal one song and message until the next December 25. This is a local date gate, not encrypted or backed up. Use Insights to reopen it outside the festival. Uninstalling or clearing app data loses it. Replay needs the song in the local database and a playable source.
25. **Midnight Club.** Between midnight and 3 AM the Journey tab offers an extra mix. The preview can simulate midnight using January 1.
26. **Constellation.** Numbered stars play up to seven ranked songs. Their artist names appear in the matching list.
27. **Gift a song.** Select a shareable song, add a message in Gifts and use the Android share sheet. Recipients open the HTML attachment in a browser and tap to unwrap. The contents are readable in the file. A share target must accept HTML attachments.
28. **Artwork.** Now Playing uses the current palette, simulated depth and light. Use the dynamic palette for artwork-derived colors.
29. **Wrapped.** Real recorded listening events over 30 seconds supply the summary. Midnight minutes are estimates from the end timestamp and recorded duration. Animated sharing produces an HTML story. After ten hours a separate gold souvenir is available.
30. **Memory.** Scarf choice, bottom position, favourite gesture and completed formation are local preferences. Milestones follow listening history. Clearing history can remove stamps and milestones.

## Validation scope

Run the Kotlin tests for WinterJourney, WinterClock, WinterCycle, SnowSlide, WaveMotion, SearchExpiry, WinterFeed and HomeShelfPolicy. Run node --test *.test.mjs in cloudflare/together-production. The relay tests simulate WebSockets. No deployment is needed for the local preview.

Device installation, launcher behavior, sensor tuning, visual quality, playback and sound mixing, sharing compatibility, cross-device timing and battery cost require device testing. The offline variant uses JobScheduler for update checks. Lint and annotation extraction were skipped because the offline cache lacks the lint dependency.
