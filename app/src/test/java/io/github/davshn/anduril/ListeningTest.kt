package io.github.davshn.anduril

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText().replace(Regex("\\s+"), " ")

    @Test
    fun listensOnlyWhileAndroidLetsTheAppNotify() {
        assertTrue(Listening.shouldListen("granted"))
        assertFalse(Listening.shouldListen("denied"))
        assertFalse(Listening.shouldListen("default"))
    }

    @Test
    fun itsNotificationNeverTakesTheOneOfAReply() {
        assertTrue(Listening.NOTIFICATION != 1)
        assertEquals("listening", Listening.CHANNEL)
    }

    @Test
    fun theServiceRunsAsASpecialUseWithNoTimeLimit() {
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE\""))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE_SPECIAL_USE\""))
        val service = Regex("<service [^>]*android:name=\"\\.NodListener\"[^>]*>(.*?)</service>").find(manifest)
        assertTrue("no NodListener service in the manifest", service != null)
        assertTrue(service!!.value.contains("android:foregroundServiceType=\"specialUse\""))
        assertTrue(service.value.contains("android:exported=\"false\""))
        assertTrue(service.groupValues[1].contains("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
    }
}
