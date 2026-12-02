package it.vfsfitvnm.vimusic.updater

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ApkIntegrityTest {
    @Test fun validatesExactFilenameAndDigest() {
        val hash = "a".repeat(64)
        assertEquals(hash, ApkIntegrity.parseChecksum("$hash  WEST-v0.5.28.apk", "WEST-v0.5.28.apk"))
        assertNull(ApkIntegrity.parseChecksum("$hash  other.apk", "WEST-v0.5.28.apk"))
        assertNull(ApkIntegrity.parseChecksum("invalid", "WEST-v0.5.28.apk"))
    }
    @Test fun rejectsChangedFile() {
        val file = File.createTempFile("west", ".apk")
        try {
            file.writeText("abc")
            val hash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            assertTrue(ApkIntegrity.matches(file, hash))
            file.appendText("d")
            assertFalse(ApkIntegrity.matches(file, hash))
        } finally { file.delete() }
    }
}
