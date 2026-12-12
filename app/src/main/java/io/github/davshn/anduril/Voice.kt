package io.github.davshn.anduril

// The widget opens the app through VoiceEntry, an alias of the main activity no other app may start, so only the
// widget can ask for a voice message. A request waits for Nod's page at most WAIT_MS.
object Voice {
    const val ENTRY = "io.github.davshn.anduril.VoiceEntry"
    const val START_SCRIPT = "self.andurilStartVoice && self.andurilStartVoice()"
    const val WAIT_MS = 30_000L

    fun isVoice(component: String?): Boolean = component == ENTRY

    fun isFresh(requestedAt: Long, now: Long): Boolean = now - requestedAt in 0..WAIT_MS
}
