package io.github.davshn.anduril

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NodStreamTest {
    private fun read(vararg lines: String): List<String> {
        val events = EventLines()
        return lines.mapNotNull(events::feed)
    }

    @Test
    fun anEventEndsAtABlankLine() {
        assertEquals(listOf("{\"type\":\"refresh\"}"), read("data: {\"type\":\"refresh\"}", ""))
        assertEquals(emptyList<String>(), read("data: {\"type\":\"refresh\"}"))
    }

    @Test
    fun dataOverSeveralLinesIsJoined() {
        assertEquals(listOf("a\nb"), read("data: a", "data:b", ""))
    }

    @Test
    fun commentsAndOtherFieldsAreSkipped() {
        assertEquals(listOf("x"), read(": keep-alive", "", "event: message", "id: 7", "retry: 1000", "data: x", ""))
    }

    @Test
    fun eachEventStartsEmpty() {
        assertEquals(listOf("1", "2"), read("data: 1", "", "data: 2", ""))
    }

    @Test
    fun aRefreshOrAFinishedReplyAsksForTheState() {
        assertTrue(Events.wantsState("refresh", done = false))
        assertTrue(Events.wantsState("delta", done = true))
        assertFalse(Events.wantsState("delta", done = false))
        assertFalse(Events.wantsState("activity", done = false))
        assertFalse(Events.wantsState(null, done = true))
    }

    @Test
    fun onlyNodsOwnAddressesAreAsked() {
        assertEquals("https://nod.davshn.tech/api/events?account=local-development", Events.address("/api/events?account=local-development"))
        assertNull(Events.address("https://elsewhere.example/api/state"))
        assertNull(Events.address("//elsewhere.example/api/state"))
        assertNull(Events.address("api/state"))
    }

    @Test
    fun theAccountGoesInTheAddressAsItIs() {
        assertEquals("/api/events?account=local-development", Events.stream("local-development"))
        assertEquals("/api/events?account=a%20b%26c", Events.stream("a b&c"))
    }

    @Test
    fun waitsLongerAfterEachFailureUpToAMaximum() {
        assertEquals(Events.MIN_WAIT_MS * 2, Events.nextWait(Events.MIN_WAIT_MS))
        assertEquals(Events.MAX_WAIT_MS, Events.nextWait(Events.MAX_WAIT_MS))
    }
}
