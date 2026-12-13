package io.github.davshn.anduril

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsTest {
    @Test
    fun onlyTheNotificationsEntryOpensAReply() {
        assertTrue(Alerts.isReply("io.github.davshn.anduril.ReplyEntry"))
        assertFalse(Alerts.isReply("io.github.davshn.anduril.MainActivity"))
        assertFalse(Alerts.isReply(null))
    }

    @Test
    fun aNotificationIdIsShortAndPlain() {
        assertTrue(Alerts.isId("n1a2b-0"))
        assertFalse(Alerts.isId(""))
        assertFalse(Alerts.isId(null))
        assertFalse(Alerts.isId("a'); alert(1); ('"))
        assertFalse(Alerts.isId("x".repeat(65)))
    }

    @Test
    fun thePageHearsWhatAndroidAllows() {
        assertEquals("default", Alerts.permission(granted = false, enabled = false))
        assertEquals("default", Alerts.permission(granted = false, enabled = true))
        assertEquals("granted", Alerts.permission(granted = true, enabled = true))
        assertEquals("denied", Alerts.permission(granted = true, enabled = false))
        assertEquals("{\"type\":\"permission\",\"permission\":\"granted\"}", Alerts.permissionMessage("granted"))
    }

    @Test
    fun androidsDialogOpensOnlyForAMissingPermissionWithTheAppOnScreen() {
        assertTrue(Alerts.shouldAsk(granted = false, onScreen = true))
        assertFalse("a page in the background hears where things stand", Alerts.shouldAsk(granted = false, onScreen = false))
        assertFalse(Alerts.shouldAsk(granted = true, onScreen = true))
        assertFalse(Alerts.shouldAsk(granted = true, onScreen = false))
    }

    @Test
    fun longTextIsCut() {
        assertEquals("Nod has a new reply for you.", Alerts.text("  Nod has a new reply for you. "))
        assertEquals("", Alerts.text(null))
        val cut = Alerts.text("x".repeat(500))
        assertEquals(Alerts.MAX_TEXT, cut.length)
        assertTrue(cut.endsWith("…"))
    }

    @Test
    fun theClickScriptCallsWhatNotifyJsDefines() {
        assertEquals(
            "self.andurilNotificationClicked && self.andurilNotificationClicked(\"n1-0\")",
            Alerts.clickScript("n1-0"),
        )
    }

    @Test
    fun aNotificationWithATagReplacesTheOneBefore() {
        val shown = Shown()
        val first = shown.show("a", "thread")
        val second = shown.show("b", "thread")
        assertEquals(first, second)
        assertNull("the replaced one no longer takes the new one down", shown.close("a"))
        assertEquals(second, shown.close("b"))
        assertNull("closed once", shown.close("b"))
    }

    @Test
    fun notificationsWithoutATagStandApart() {
        val shown = Shown()
        val a = shown.show("a", "")
        val b = shown.show("b", null)
        assertTrue(a != b)
        assertEquals(a, shown.close("a"))
        assertEquals(b, shown.close("b"))
    }

    @Test
    fun aTagNeverMeetsAnId() {
        val shown = Shown()
        assertTrue(shown.show("a", null) != shown.show("b", "a"))
    }
}
