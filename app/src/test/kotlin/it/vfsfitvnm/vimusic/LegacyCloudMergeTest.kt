package it.vfsfitvnm.vimusic
import org.junit.Assert.*
import org.junit.Test
class LegacyCloudMergeTest {
    @Test fun firstLocalFavouriteSurvivesRemoteTombstone() {
        assertTrue(CloudLibrary.initialLocalFavourite("favourite", 0L, true, false, false))
    }
    @Test fun laterSyncDoesNotResurrectDeletedFavourite() {
        assertFalse(CloudLibrary.initialLocalFavourite("favourite", 3L, true, false, true))
        assertFalse(CloudLibrary.initialLocalFavourite("favourite", 0L, true, false, true))
    }
    @Test fun remoteLiveRecordsAndPlaylistsUseNormalMerge() {
        assertFalse(CloudLibrary.initialLocalFavourite("favourite", 0L, true, true, false))
        assertFalse(CloudLibrary.initialLocalFavourite("playlist", 0L, true, false, false))
        assertFalse(CloudLibrary.initialLocalFavourite("favourite", 0L, false, false, false))
    }
}
