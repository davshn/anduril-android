package io.github.davshn.anduril

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue(Alerts.isId("a3c05588-2815-405c-a462-9c3e2e08c9b7"))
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
    fun aBotsReplyOpensItsPage() {
        assertEquals("https://nod.davshn.tech/bot/a3c05588-2815-405c-a462-9c3e2e08c9b7", Alerts.botAddress("a3c05588-2815-405c-a462-9c3e2e08c9b7"))
    }

    @Test
    fun aReplyInTheConversationIsFocusedAsNodDoes() {
        assertEquals(
            "window.dispatchEvent(new CustomEvent('nod:focus-message', { detail: { messageId: \"m-1\" } }))",
            Alerts.focusScript("m-1"),
        )
    }
}
