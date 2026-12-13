# WEST Winter Motion • Android test build

This isolated preview uses it.vfsfitvnm.vimusic.winter2026. It opens on December 19 with accelerated snow growth. It can coexist with the normal WEST app. When updating a preview, compare signing certificates before installing. Removing an older build can erase local playlists and settings.

## Try the motion

1. On Home the WEST letters stay fixed. Play a track to animate the five red bars. Pause playback to restore the original static logo. This is playback-driven animation with no beat detection.
2. Look for the snowflake at the top right. “Off” indicates reduced motion in WEST or disabled Android animations. The app respects those settings.
3. Wait around 14 seconds on Home at 8× growth or select Finish Frosty. Swipe a snowbank to clear it. Tap, double-tap, press and release after half a second, or swipe Frosty. Try playing, pausing, liking and changing the song.
4. The snowflake menu switches dates without changing Android time. Try 24 Dec for lights, 25 Dec for Christmas recommendations and lights, 27 Dec for aurora, 30 Dec for gold, 31 Dec for the ten-second countdown and 1 Jan for fireworks. Try the left edge for a fireworks burst on Dec 31 or Jan 1. Select Jan 2 for farewell and Jan 3 for restoration. Only the preview retains the snowflake button.
5. Open Together and Immersive to see their separate scenes. The December 25 shelf requires successful online search and starts music only on a tap.
6. Insights uses saved listening history from the real calendar. Preview dates never backdate listens. The query filters to at least 30 seconds, and the existing player records events above 30 seconds. The boundaries use the event timestamp, which may be later than the song start. Artist groups use the stored artist text. Clearing history removes the corresponding memories.

## Architecture

WinterClock accepts local time and elapsed time providers. Day zero is Dec 19, 2026 and day 15 is Jan 3, 2027. The non-preview package follows device local time. WinterLayer hosts an Android Canvas overlay from MainActivity. WinterView maintains pooled snow particles, three snow surfaces, preview input, playback state and Frosty reactions. Season shares timing with the Compose Home wordmark. WinterScene draws separate backgrounds in dialogs. Room supplies WinterPlay rows without schema changes. Audio decoding and room synchronization are unchanged.

The compact option enables R8 and resource shrinking. The offline preview uses Android JobScheduler for update checks because WorkManager was unavailable in the build cache. Its schedule may need the next launch after reboot. Standard builds keep the original WorkManager implementation.

## Rebuild

Use JDK 17 and Android SDK 34 with the repository wrapper. Run this from the source root for a preview with the standard update worker.

    bash gradlew -PwestPreview -PwestCompact :app:assembleDebug

To reproduce the offline variant used here, add -PwestOffline and use the cached dependencies. The local run skipped lint and extraction of annotations. A new debug key will differ from the delivered preview.

    bash gradlew --offline -PwestPreview -PwestCompact -PwestOffline -x extractDebugAnnotations -x lintVitalAnalyzeDebug -x lintVitalReportDebug -x lintVitalDebug :app:assembleDebug

## Validation and limits

The two WinterClock JUnit tests cover all 15 days, both edges of each day, midnight rollover and returning to the real clock. A SQLite fixture exercised the actual history query for boundaries, short skips, chronological ordering, duration and deletion. These checks passed. The emulator script in .github/winter-smoke.sh requires adb, ImageMagick and an isolated emulator with motion enabled. It captures phase frames and idle logo crops. Check playback and pause manually. Snow can cross the logo.

No device or emulator was attached. Launch, navigation, playback, networking, layouts, accessibility, battery use, frame rate and phase screenshots remain unverified. The full project test suite and lint have not passed here. The intro is drawn within the app after launch. The OS launch screen is unchanged. No Android widget provider was found. Song cards have a seasonal caption. Other card formats are unchanged. Together uses a simplified greeting character. Frosty is a stylized Canvas drawing. This build is for testing only.

Seven targeted JUnit cases passed against compiled debug Kotlin classes using JUnitCore. The three classes were WinterClockTest, VoiceMusicQueryTest and TimedMixTest.
