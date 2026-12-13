package io.github.davshn.anduril

// Nod's browser notifications, as Android shows them: notify.js hands each one over the BRIDGE object, and a tap on it
// comes back through the private ReplyEntry alias to run the notification's own click on the page.
object Alerts {
    const val BRIDGE = "andurilNotifications"
    const val ENTRY = "io.github.davshn.anduril.ReplyEntry"
    const val EXTRA_ID = "io.github.davshn.anduril.extra.NOTIFICATION"
    const val MAX_TEXT = 240
    const val MAX_TAG = 64
    private val ID = Regex("[A-Za-z0-9_-]{1,64}")

    fun isReply(component: String?): Boolean = component == ENTRY

    fun isId(id: String?): Boolean = id != null && ID.matches(id)

    fun permission(granted: Boolean, enabled: Boolean): String = when {
        !granted -> "default"
        enabled -> "granted"
        else -> "denied"
    }

    // Android's dialog shows only over the app on screen. A refusal is not remembered: Nod may ask again, and when
    // Android no longer shows the dialog, that one answer is "denied", so Nod tells you to allow it in settings.
    fun shouldAsk(granted: Boolean, onScreen: Boolean): Boolean = !granted && onScreen

    fun permissionMessage(permission: String): String = "{\"type\":\"permission\",\"permission\":\"$permission\"}"

    fun refusedMessage(id: String): String = "{\"type\":\"refused\",\"id\":${PageScript.jsString(id)}}"

    fun text(value: String?): String {
        val text = value.orEmpty().trim()
        return if (text.length > MAX_TEXT) text.take(MAX_TEXT - 1) + "…" else text
    }

    fun clickScript(id: String): String =
        "self.andurilNotificationClicked && self.andurilNotificationClicked(${PageScript.jsString(id)})"
}

// Where a notification goes: the Android tag it takes, a code no other notification's tap shares, the tag of the one
// it pushes out, if any, and whether it is shown without a sound.
class Place(val tag: String, val code: Int, val dropped: String?, val quiet: Boolean)

// The notifications on screen, by the Android tag each one takes: one with a page tag replaces the one before it with
// the same tag, so closing the old one must not take the new one down. The page decides how many it asks for, so only
// so many stay on screen, the oldest leaving first, and only so many are taken in a short time; past that, one that
// replaces another on screen still does, quietly, and a new one is refused. Codes go on from
// firstCode: notifications outlive the app that showed them, so an app started later must not count from the same place.
class Shown(firstCode: Int = 0) {
    private val ids = LinkedHashMap<String, String>()
    private val times = ArrayDeque<Long>()
    private var codes = firstCode

    fun show(id: String, tag: String?, now: Long): Place? {
        while (times.isNotEmpty() && now - times.first() >= BURST_MS) times.removeFirst()
        val key = if (tag.isNullOrEmpty()) "id:$id" else "tag:${tag.take(Alerts.MAX_TAG)}"
        val quiet = times.size >= MAX_BURST
        if (quiet && key !in ids) return null
        if (!quiet) times.addLast(now)
        ids.remove(key)
        val dropped = if (ids.size >= MAX_SHOWN) ids.keys.first().also(ids::remove) else null
        ids[key] = id
        return Place(key, codes++, dropped, quiet)
    }

    fun close(id: String): String? {
        val key = ids.entries.firstOrNull { it.value == id }?.key ?: return null
        ids.remove(key)
        return key
    }

    companion object {
        const val MAX_SHOWN = 20
        const val MAX_BURST = 10
        const val BURST_MS = 10_000L
    }
}
