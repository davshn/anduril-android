package io.github.davshn.anduril

import java.net.URI

// Which addresses the app opens itself: Nod alone. Everything else goes to the phone's browser.
object Links {
    const val HOST = "nod.davshn.tech"
    const val ORIGIN = "https://$HOST"
    const val HOME = "$ORIGIN/"

    private fun hostOf(url: String): String? = try {
        URI(url).takeIf { it.scheme == "https" }?.host?.lowercase()
    } catch (_: Exception) {
        null
    }

    fun isNod(url: String?): Boolean = url != null && hostOf(url) == HOST
}
