package io.github.davshn.anduril

// Nod's replies reach Android through Nod's own page, which hears them over its event stream. Android 15 takes the
// network from an app a few seconds after it leaves the screen, so the app keeps a foreground service while Android
// lets it notify: the page keeps listening, and a reply shows while the app is in the background.
object Listening {
    const val CHANNEL = "listening"
    const val NOTIFICATION = 2

    fun shouldListen(permission: String): Boolean = permission == "granted"
}
