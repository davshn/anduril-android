package io.github.davshn.anduril

import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// What /api/state tells of Nod's conversation and bots, as far as a reply notification needs it.
class Snapshot(val thread: String, val messages: List<Message>, val bots: List<Bot>) {
    class Message(val id: String, val role: String)

    class Bot(val id: String, val latestReplyAt: String?)
}

// A reply to tell of: in Nod's conversation, by its message, or from one of its bots. The tag is the conversation's, so
// a newer reply takes the place of the one before it.
data class Reply(val tag: String, val bot: String?, val message: String?)

// Nod's own rule, as its page applies it: a reply is an assistant message not seen before, only the last one of a read,
// or a bot whose latest reply grew. The first read only remembers what is there. Past `remembered`, the oldest messages
// the state no longer holds are forgotten; one it still holds never is, or it would be told again.
class Replies(private val remembered: Int = REMEMBERED) {
    private val seen = LinkedHashSet<String>()
    private var latest: Map<String, String>? = null

    fun take(state: Snapshot): List<Reply> {
        val before = latest
        var last: Snapshot.Message? = null
        for (message in state.messages) {
            if (before != null && message.id !in seen && message.role == ASSISTANT) last = message
            seen.add(message.id)
        }
        val current = state.messages.mapTo(HashSet()) { it.id }
        val oldest = seen.iterator()
        while (seen.size > remembered && oldest.hasNext()) if (oldest.next() !in current) oldest.remove()
        val now = state.bots.mapNotNull { bot -> bot.latestReplyAt?.let { bot.id to it } }.toMap()
        latest = now
        if (before == null) return emptyList()
        val replies = mutableListOf<Reply>()
        last?.let { replies.add(Reply("thread:${state.thread}", bot = null, message = it.id)) }
        now.forEach { (bot, at) -> if ((before[bot] ?: "") < at) replies.add(Reply("bot:$bot", bot = bot, message = null)) }
        return replies
    }

    companion object {
        const val REMEMBERED = 1000
        private const val ASSISTANT = "assistant"
    }
}

// Nod's quiet hours, from /api/preferences: from start to end, by the clock of the zone, over midnight when start is
// later than end. A zone Java does not know reads the phone's clock.
class Quiet(val enabled: Boolean, val start: String, val end: String, val zone: String?) {
    fun covers(at: Instant): Boolean {
        if (!enabled || start == end) return false
        val now = CLOCK.withZone(zoneId()).format(at)
        return if (start < end) now >= start && now < end else now >= start || now < end
    }

    private fun zoneId(): ZoneId = try {
        if (zone.isNullOrEmpty()) ZoneId.systemDefault() else ZoneId.of(zone)
    } catch (_: DateTimeException) {
        ZoneId.systemDefault()
    }

    companion object {
        private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
    }
}
