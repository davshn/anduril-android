package io.github.davshn.anduril

import java.net.URI

// Which addresses the app opens itself: Nod alone. Web, mail and phone links go to the apps that open them; any other
// scheme is dropped, so a page cannot launch an arbitrary app.
object Links {
    const val HOST = "nod.davshn.tech"
    const val ORIGIN = "https://$HOST"
    const val HOME = "$ORIGIN/"
    private val OUTSIDE_SCHEMES = setOf("https", "http", "mailto", "tel")

    private fun uriOf(url: String): URI? = try {
        URI(url)
    } catch (_: Exception) {
        null
    }

    fun isNod(url: String?): Boolean = url != null && uriOf(url)?.takeIf { it.scheme == "https" }?.host?.lowercase() == HOST

    fun canGoOut(url: String?): Boolean = url != null && uriOf(url)?.scheme?.lowercase() in OUTSIDE_SCHEMES
}
