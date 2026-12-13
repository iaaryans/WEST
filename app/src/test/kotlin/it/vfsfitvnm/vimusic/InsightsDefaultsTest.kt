package it.vfsfitvnm.vimusic

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsDefaultsTest {
    private fun settings(vararg flags: Pair<String, Boolean>): SharedPreferences {
        val entries = flags.toMap()
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            check(method.name == "getBoolean")
            entries[args[0] as String] ?: args[1] as Boolean
        } as SharedPreferences
    }

    @Test fun automaticUnlessExplicitlyDisabled() {
        assertTrue(InsightsSync.canTransfer(settings(), settings()))
        assertFalse(InsightsSync.canTransfer(settings(InsightsSync.ENABLED to false), settings()))
        assertTrue(InsightsSync.canTransfer(settings(InsightsSync.ENABLED to true), settings()))
    }

    @Test fun incognitoPausesEvenIfEnabled() {
        val privatePrefs = settings(InsightsSync.PRIVATE to true)
        assertFalse(InsightsSync.canTransfer(settings(), privatePrefs))
        assertFalse(InsightsSync.canTransfer(settings(InsightsSync.ENABLED to true), privatePrefs))
    }
}
