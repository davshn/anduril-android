package io.github.davshn.anduril

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class RepliesTest {
    private fun state(vararg messages: Pair<String, String>, bots: Map<String, String?> = emptyMap(), thread: String = "t1") =
        Snapshot(thread, messages.map { (id, role) -> Snapshot.Message(id, role) }, bots.map { (id, at) -> Snapshot.Bot(id, at) })

    @Test
    fun theFirstStateOnlyRemembersWhatIsThere() {
        val replies = Replies()
        assertEquals(emptyList<Reply>(), replies.take(state("m1" to "assistant", bots = mapOf("b1" to "2026-12-18T01:00:00Z"))))
        assertEquals(emptyList<Reply>(), replies.take(state("m1" to "assistant", bots = mapOf("b1" to "2026-12-18T01:00:00Z"))))
    }

    @Test
    fun aNewAssistantMessageIsAReplyInItsConversation() {
        val replies = Replies()
        replies.take(state("m1" to "user"))
        assertEquals(listOf(Reply("thread:t1", bot = null, message = "m2")), replies.take(state("m1" to "user", "m2" to "assistant")))
    }

    @Test
    fun theOwnersMessagesAreNotReplies() {
        val replies = Replies()
        replies.take(state())
        assertEquals(emptyList<Reply>(), replies.take(state("m1" to "user")))
    }

    @Test
    fun onlyTheLastNewAssistantMessageNotifies() {
        val replies = Replies()
        replies.take(state())
        assertEquals(listOf(Reply("thread:t1", bot = null, message = "m3")), replies.take(state("m2" to "assistant", "m3" to "assistant")))
    }

    @Test
    fun aMessageNeverNotifiesTwice() {
        val replies = Replies()
        replies.take(state())
        replies.take(state("m1" to "assistant"))
        assertEquals(emptyList<Reply>(), replies.take(state("m1" to "assistant")))
        assertEquals(emptyList<Reply>(), replies.take(state("m1" to "assistant", thread = "t2")))
    }

    @Test
    fun aBotWhoseLatestReplyGrewIsAReply() {
        val replies = Replies()
        replies.take(state(bots = mapOf("b1" to "2026-12-18T01:00:00Z", "b2" to "2026-12-18T01:00:00Z")))
        val next = replies.take(state(bots = mapOf("b1" to "2026-12-18T02:00:00Z", "b2" to "2026-12-18T01:00:00Z")))
        assertEquals(listOf(Reply("bot:b1", bot = "b1", message = null)), next)
        assertEquals(emptyList<Reply>(), replies.take(state(bots = mapOf("b1" to "2026-12-18T02:00:00Z", "b2" to "2026-12-18T00:00:00Z"))))
    }

    @Test
    fun aBotThatAppearsWithAReplyIsAReply() {
        val replies = Replies()
        replies.take(state(bots = mapOf("b1" to null)))
        assertEquals(listOf(Reply("bot:b2", bot = "b2", message = null)), replies.take(state(bots = mapOf("b1" to null, "b2" to "2026-12-18T02:00:00Z"))))
    }

    @Test
    fun rememberedMessagesStayBounded() {
        val replies = Replies(remembered = 2)
        replies.take(state())
        replies.take(state("m1" to "assistant", "m2" to "assistant"))
        replies.take(state("m3" to "assistant", "m4" to "assistant"))
        assertEquals("the oldest gone from the state was forgotten", listOf(Reply("thread:t1", bot = null, message = "m1")), replies.take(state("m1" to "assistant")))
    }

    @Test
    fun aStateLongerThanTheMemoryIsNotToldAgain() {
        val replies = Replies(remembered = 2)
        val long = state("m1" to "assistant", "m2" to "assistant", "m3" to "assistant", "m4" to "assistant")
        replies.take(long)
        assertEquals(emptyList<Reply>(), replies.take(long))
    }

    @Test
    fun quietHoursCanRunOverMidnight() {
        val night = Quiet(enabled = true, start = "22:00", end = "08:00", zone = "America/Bogota")
        assertTrue(night.covers(Instant.parse("2026-12-18T04:00:00Z")))
        assertTrue(night.covers(Instant.parse("2026-12-18T03:00:00Z")))
        assertTrue("21:59 in Bogota is awake, 22:00 is quiet", !night.covers(Instant.parse("2026-12-18T02:59:00Z")) && night.covers(Instant.parse("2026-12-18T03:00:00Z")))
        assertFalse("08:00 in Bogota is awake", night.covers(Instant.parse("2026-12-18T13:00:00Z")))
    }

    @Test
    fun quietHoursWithinOneDay() {
        val day = Quiet(enabled = true, start = "09:00", end = "17:00", zone = "UTC")
        assertTrue(day.covers(Instant.parse("2026-12-18T09:00:00Z")))
        assertFalse(day.covers(Instant.parse("2026-12-18T17:00:00Z")))
        assertFalse(day.covers(Instant.parse("2026-12-18T08:59:00Z")))
    }

    @Test
    fun noQuietHoursWhenOffOrEmpty() {
        val at = Instant.parse("2026-12-18T04:00:00Z")
        assertFalse(Quiet(enabled = false, start = "22:00", end = "08:00", zone = "America/Bogota").covers(at))
        assertFalse(Quiet(enabled = true, start = "22:00", end = "22:00", zone = "America/Bogota").covers(at))
    }

    @Test
    fun anUnknownZoneFallsBackToThePhones() {
        val at = Instant.parse("2026-12-18T12:00:00Z")
        val phone = Quiet(enabled = true, start = "10:00", end = "14:00", zone = ZoneId.systemDefault().id).covers(at)
        assertEquals(phone, Quiet(enabled = true, start = "10:00", end = "14:00", zone = "Nowhere/Land").covers(at))
        assertEquals(phone, Quiet(enabled = true, start = "10:00", end = "14:00", zone = "").covers(at))
    }
}
