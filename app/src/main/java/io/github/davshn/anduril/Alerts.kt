package io.github.davshn.anduril

// Nod's browser notifications, as Android shows them: notify.js hands each one over the BRIDGE object, and a tap on it
// comes back through the private ReplyEntry alias to run the notification's own click on the page.
object Alerts {
    const val BRIDGE = "andurilNotifications"
    const val ENTRY = "io.github.davshn.anduril.ReplyEntry"
    const val EXTRA_ID = "io.github.davshn.anduril.extra.NOTIFICATION"
    const val MAX_TEXT = 240
    private val ID = Regex("[A-Za-z0-9_-]{1,64}")

    fun isReply(component: String?): Boolean = component == ENTRY

    fun isId(id: String?): Boolean = id != null && ID.matches(id)

    // A refusal stays "denied" until Android allows notifications, as Android stops asking after a refusal or two.
    fun permission(granted: Boolean, enabled: Boolean, refused: Boolean): String = when {
        granted && enabled -> "granted"
        granted || refused -> "denied"
        else -> "default"
    }

    fun permissionMessage(permission: String): String = "{\"type\":\"permission\",\"permission\":\"$permission\"}"

    fun text(value: String?): String {
        val text = value.orEmpty().trim()
        return if (text.length > MAX_TEXT) text.take(MAX_TEXT - 1) + "…" else text
    }

    fun clickScript(id: String): String =
        "self.andurilNotificationClicked && self.andurilNotificationClicked(${PageScript.jsString(id)})"
}

// The notifications on screen, by the Android tag each one takes: one with a page tag replaces the one before it with
// the same tag, so closing the old one must not take the new one down.
class Shown {
    private val ids = mutableMapOf<String, String>()

    fun show(id: String, tag: String?): String {
        val key = if (tag.isNullOrEmpty()) "id:$id" else "tag:$tag"
        ids[key] = id
        return key
    }

    fun close(id: String): String? {
        val key = ids.entries.firstOrNull { it.value == id }?.key ?: return null
        ids.remove(key)
        return key
    }
}
