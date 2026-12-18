package io.github.davshn.anduril

// Nod's reply notifications. The page hears from Android whether it may notify over the BRIDGE object that notify.js
// talks to; NodStream finds the replies, and a tap comes back through the private ReplyEntry alias with the bot or the
// message the reply is in.
object Alerts {
    const val BRIDGE = "andurilNotifications"
    const val ENTRY = "io.github.davshn.anduril.ReplyEntry"
    const val EXTRA_BOT = "io.github.davshn.anduril.extra.BOT"
    const val EXTRA_MESSAGE = "io.github.davshn.anduril.extra.MESSAGE"
    const val CHANNEL = "replies"
    const val NOTIFICATION = 1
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

    // Where a tap on a bot's reply goes, as Nod's own notification does.
    fun botAddress(bot: String): String = "${Links.ORIGIN}/bot/$bot"

    // What Nod's own notification does on a tap for a reply in its conversation.
    fun focusScript(message: String): String =
        "window.dispatchEvent(new CustomEvent('nod:focus-message', { detail: { messageId: ${PageScript.jsString(message)} } }))"
}
