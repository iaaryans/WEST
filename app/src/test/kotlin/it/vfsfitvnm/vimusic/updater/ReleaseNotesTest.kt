package it.vfsfitvnm.vimusic.updater

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseNotesTest {
    @Test fun authoredHighlightsExcludeTechnicalMetadata() {
        val body = """
            ## What's New
            - **Redesigned Listening Insights**
            - Improved artist artwork
            ## Build information
            - **Commit:** abc123
            - **Build variant:** release
            - **APK size:** 6140015 bytes
            - **Application ID:** it.vfsfitvnm.vimusic
            - **License:** GPL-3.0
        """.trimIndent()
        assertEquals(listOf("Redesigned Listening Insights", "Improved artist artwork"), userFacingReleaseNotes(body))
    }

    @Test fun legacyMetadataOnlyReleaseIsEmpty() {
        assertEquals(emptyList<String>(), userFacingReleaseNotes("- **Commit:** abc123\n- **APK size:** 6140015 bytes"))
    }

    @Test fun legacyFeatureBulletsAreRetained() {
        assertEquals(listOf("Faster search"), userFacingReleaseNotes("- Faster search\n- Faster search\n- **License:** GPL-3.0"))
    }

    @Test fun generatedPullRequestListIsNotDisplayed() {
        val body = "## What's Changed\n* Fix UI by @someone in https://github.com/example/repo/pull/1"
        assertEquals(emptyList<String>(), userFacingReleaseNotes(body))
    }
}
