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
        assertTrue(Listening.NOTIFICATION != Alerts.NOTIFICATION)
        assertEquals("listening", Listening.CHANNEL)
    }

    @Test
    fun aReplyShowsOnlyWhenNodWouldShowIt() {
        assertTrue(Listening.shouldNotify(choice = "enabled", quiet = false, onScreen = false))
        assertFalse("Nod's notifications are off on this phone", Listening.shouldNotify(choice = "disabled", quiet = false, onScreen = false))
        assertFalse("never chosen", Listening.shouldNotify(choice = null, quiet = false, onScreen = false))
        assertFalse("quiet hours", Listening.shouldNotify(choice = "enabled", quiet = true, onScreen = false))
        assertFalse("the app is on screen", Listening.shouldNotify(choice = "enabled", quiet = false, onScreen = true))
    }

    @Test
    fun thePageTellsNodsChoicesAndNoLongerHandsOverItsNotifications() {
        val notify = File("src/main/assets/page/notify.js").readText()
        assertTrue(notify.contains("send({ type: 'choices', choices })"))
        assertTrue(notify.contains("nod\\.browser-notifications\\."))
        assertFalse("a reply would show twice", notify.contains("type: 'show'"))
    }

    @Test
    fun thePageToldChoicesAreKeptOnlyWhenPlain() {
        assertEquals(mapOf("local-development" to "enabled"), Listening.choices(mapOf("local-development" to "enabled", "a b" to "enabled", "x" to "y".repeat(40))))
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
