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
        val first = shown.show("a", "thread", 0)!!.tag
        val second = shown.show("b", "thread", 0)!!.tag
        assertEquals(first, second)
        assertNull("the replaced one no longer takes the new one down", shown.close("a"))
        assertEquals(second, shown.close("b"))
        assertNull("closed once", shown.close("b"))
    }

    @Test
    fun notificationsWithoutATagStandApart() {
        val shown = Shown()
        val a = shown.show("a", "", 0)!!.tag
        val b = shown.show("b", null, 0)!!.tag
        assertTrue(a != b)
        assertEquals(a, shown.close("a"))
        assertEquals(b, shown.close("b"))
    }

    @Test
    fun aTagNeverMeetsAnId() {
        val shown = Shown()
        assertTrue(shown.show("a", null, 0)!!.tag != shown.show("b", "a", 0)!!.tag)
    }

    @Test
    fun tagsWithTheSameHashOpenTheirOwnNotification() {
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val shown = Shown()
        val a = shown.show("a", "Aa", 0)!!
        val b = shown.show("b", "BB", 0)!!
        assertTrue(a.tag != b.tag)
        assertTrue(a.code != b.code)
        assertTrue("a replacement takes a code of its own too", shown.show("c", "Aa", 0)!!.code != a.code)
    }

    @Test
    fun codesGoOnFromWhereTheyAreToldTo() {
        val before = Shown(7).show("a", null, 0)!!.code
        val after = Shown(9_000).show("b", null, 0)!!.code
        assertEquals(7, before)
        assertEquals("an app started later shares no code with the notifications an earlier one left", 9_000, after)
    }

    @Test
    fun aLongTagIsCut() {
        val shown = Shown()
        val long = shown.show("a", "t".repeat(100_000), 0)!!.tag
        assertTrue(long.length <= Alerts.MAX_TAG + "tag:".length)
        assertEquals("tags alike up to the cut share a place", long, shown.show("b", "t".repeat(Alerts.MAX_TAG) + "other", 0)!!.tag)
    }

    @Test
    fun theOldestLeavesWhenTooManyAreShown() {
        val shown = Shown()
        val places = (0 until Shown.MAX_SHOWN).map { shown.show("n$it", null, it * Shown.BURST_MS)!! }
        assertTrue(places.all { it.dropped == null })
        val late = shown.show("late", null, Shown.MAX_SHOWN * Shown.BURST_MS)!!
        assertEquals(places.first().tag, late.dropped)
        assertNull("the one that left is closed already", shown.close("n0"))
        assertEquals(places[1].tag, shown.close("n1"))
    }

    @Test
    fun aReplacementTakesNoOneDown() {
        val shown = Shown()
        repeat(Shown.MAX_SHOWN) { shown.show("n$it", "tag$it", it * Shown.BURST_MS) }
        assertNull(shown.show("again", "tag3", Shown.MAX_SHOWN * Shown.BURST_MS)!!.dropped)
    }

    @Test
    fun aBurstIsCutShort() {
        val shown = Shown()
        val burst = (0 until 50).map { shown.show("n$it", null, 1_000) }
        assertEquals(Shown.MAX_BURST, burst.count { it != null })
        assertNull("still inside the burst's time", shown.show("soon", null, 1_000 + Shown.BURST_MS - 1))
        assertTrue("the time has passed", shown.show("later", null, 1_000 + Shown.BURST_MS) != null)
        assertNull("one that was refused was never shown", shown.close("n49"))
    }

    @Test
    fun aReplacementInABurstIsShownQuietly() {
        val shown = Shown()
        assertFalse(shown.show("first", "thread", 0)!!.quiet)
        repeat(Shown.MAX_BURST - 1) { shown.show("n$it", null, 0) }
        assertNull("a new one is refused", shown.show("new", null, 0))
        assertNull("a tag not on screen is new", shown.show("other", "elsewhere", 0))
        val again = shown.show("second", "thread", 0)!!
        assertTrue(again.quiet)
        assertNull(again.dropped)
        assertNull("the one replaced is gone", shown.close("first"))
        assertEquals(again.tag, shown.close("second"))
    }

    @Test
    fun quietReplacementsDoNotLengthenTheBurst() {
        val shown = Shown()
        shown.show("first", "thread", 0)
        repeat(Shown.MAX_BURST - 1) { shown.show("n$it", null, 0) }
        repeat(50) { shown.show("again$it", "thread", Shown.BURST_MS - 1) }
        assertFalse(shown.show("later", null, Shown.BURST_MS)!!.quiet)
    }

    @Test
    fun theBridgeTellsWhichNotificationWasRefused() {
        assertEquals("{\"type\":\"refused\",\"id\":\"n1-0\"}", Alerts.refusedMessage("n1-0"))
    }
}
