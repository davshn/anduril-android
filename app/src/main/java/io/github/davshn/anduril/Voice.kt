package io.github.davshn.anduril

// The widget opens the app with this action; the app then asks the page to press Nod's microphone.
object Voice {
    const val ACTION = "io.github.davshn.anduril.action.VOICE"
    const val START_SCRIPT = "self.andurilStartVoice && self.andurilStartVoice()"

    fun isVoice(action: String?): Boolean = action == ACTION
}
