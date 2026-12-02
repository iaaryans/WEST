package it.vfsfitvnm.vimusic.together

import android.os.Build
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class RoomCredentialTest {
    @Test fun membershipCanBeRecoveredWithItsDeviceKey() {
        assumeTrue(Build.VERSION.SDK_INT >= 23)
        val member = JSONObject().put("room", "ABC234").put("memberId", "test-member")
        val first = requireNotNull(RoomCredential.seal(member))
        val second = requireNotNull(RoomCredential.seal(member))
        assertNotEquals(first, second)
        assertEquals(member.toString(), RoomCredential.open(first).toString())
    }
}
