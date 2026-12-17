package io.github.davshn.anduril

// Android 15 takes the network from an app a few seconds after it leaves the screen, and from the app on screen while
// the phone sleeps. A Nod page that loads then stays broken: the WebView keeps its error page, and Nod never asks again
// for an account or a chat it failed to load. When the network is back, a stuck page is loaded again; one that loaded
// is told it is online, since the page never saw itself go offline.
object Healing {
    const val MIN_RELOAD_MS = 10_000L
    const val STUCK_SCRIPT = "self.andurilStuck ? self.andurilStuck() : false"
    const val ONLINE_SCRIPT = "window.dispatchEvent(new Event('online'))"

    enum class Step { WAIT, RELOAD, NUDGE }

    fun step(usable: Boolean, stuck: Boolean, now: Long, lastReload: Long?): Step = when {
        !usable -> Step.WAIT
        stuck && (lastReload == null || now - lastReload >= MIN_RELOAD_MS) -> Step.RELOAD
        else -> Step.NUDGE
    }

    fun stuck(result: String?): Boolean = result == "true"
}
